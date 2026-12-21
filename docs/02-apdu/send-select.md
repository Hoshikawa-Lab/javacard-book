---
description: "PC/SCリーダーとPythonのpyscardを使って、開発用のJava CardにSELECTコマンドを送ります。リーダーの確認、カードへの接続、応答データとステータスワードの読み方、61 XXが返ってきたときの対処を扱います。"
sidebar_position: 2
---

# SELECTを送ってみる

{/* 書き上げたら、このhead（検索エンジンに登録しない指定）を消す */}
<head>
  <meta name="robots" content="noindex" />
</head>

:::info[執筆中]

このページは準備中です。

:::

:::tip[このページで分かること]

- PC/SCとpyscardで、PCからカードにつなぐ方法
- SELECTを送って、応答データとステータスワードを受け取る方法
- `61 XX`や`6A 82`が返ってきたときの対処

:::

[前のページ](./apdu-structure.md#selectコマンドを読む)では、カードマネージャーを選ぶSELECTコマンドを1バイトずつ読みました。このページでは、このコマンドをPCから実際にカードへ送ります。

```text
00 A4 04 00 08 A0 00 00 01 51 00 00 00 00
```

## 用意するもの

- **PC/SCに対応したカードリーダー**: このページでは接触型のリーダーを使います。
- **開発用のJava Card**: GlobalPlatformに対応していて、カードマネージャーが入っているものを使います。
- **Python 3とpyscard**: pyscardは、PythonからPC/SCを使うためのライブラリです。

:::danger[実カードには送らない]

ここで送るSELECTは、カードの中身を書き換えません。それでも、手を動かすときは開発用のカードを使ってください。マイナンバーカードやクレジットカードを扱うときの注意は、[はじめに](../intro.md#やってはいけないこと)にまとめています。

:::

## 環境を整える

### PC/SC

**PC/SC**は、PCのアプリケーションからスマートカードリーダーを使うための標準のしくみです。アプリケーションがPC/SCの関数を呼ぶと、PC/SCがリーダーのドライバを通して、APDUをカードに届けます。PC/SCのおかげで、アプリケーションはリーダーのメーカーや機種を気にせずにカードにAPDUを送れます。

PC/SCは、OSごとに次のように用意されています。

| OS | PC/SCの実装 |
|---|---|
| Windows | 標準で入っている |
| macOS | 標準で入っている |
| Linux | pcsc-liteを入れて、pcscdを起動する |

### pyscard

pyscardは、pipで入れます。

```bash
pip install pyscard
```

Linuxでは、pyscardのビルドにswigと、pcsc-liteの開発用パッケージ（Debian系ならlibpcsclite-dev）が必要になることがあります。

このページの手順は、Windows 11、Python 3.13.2、pyscard 2.3.1で確かめています。

## サンプルコード

このページでは、次のスクリプトを使います。[GitHubのsamples/apdu-python](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/apdu-python)にも置いてあります。

```python title="select_card_manager.py"
"""GlobalPlatformのカードマネージャーにSELECTを送る。

使い方:
    python select_card_manager.py          # リーダーの一覧を表示する
    python select_card_manager.py 0        # 0番のリーダーのカードにSELECTを送る
"""

import sys

from smartcard.System import readers
from smartcard.util import toBytes, toHexString

CARD_MANAGER_AID = toBytes("A0 00 00 01 51 00 00 00")


def build_select(aid: list[int]) -> list[int]:
    # CLA INS P1 P2 Lc データ Le
    return [0x00, 0xA4, 0x04, 0x00, len(aid)] + aid + [0x00]


def main() -> None:
    reader_list = readers()
    if not reader_list:
        sys.exit("リーダーが見つかりません。")

    if len(sys.argv) < 2:
        for i, r in enumerate(reader_list):
            print(f"{i}: {r}")
        return

    reader = reader_list[int(sys.argv[1])]
    connection = reader.createConnection()
    connection.connect()
    print("リーダー:", reader)
    print("ATR:", toHexString(connection.getATR()))

    apdu = build_select(CARD_MANAGER_AID)
    print(">>", toHexString(apdu))
    data, sw1, sw2 = connection.transmit(apdu)

    # T=0で応答データが残っているときは、GET RESPONSEで受け取る
    if sw1 == 0x61:
        print(f"<< {sw1:02X} {sw2:02X}")
        get_response = [0x00, 0xC0, 0x00, 0x00, sw2]
        print(">>", toHexString(get_response))
        data, sw1, sw2 = connection.transmit(get_response)

    print("<<", toHexString(data), f"{sw1:02X} {sw2:02X}")


if __name__ == "__main__":
    main()
```

ここからは、このスクリプトを順に動かしながら説明します。出力の`>>`はPCからカードへ送ったコマンドAPDU、`<<`はカードから返ってきたレスポンスAPDUを表します。

## リーダーを確かめる

まず、引数を付けずに実行して、PCにつながっているリーダーの一覧を表示します。

```text
> python select_card_manager.py
0: Generic Smart Card Reader Interface 0
1: Windows Hello for Business 1
```

`readers()`は、PC/SCが認識しているリーダーの一覧を返します。一覧が空のときは、リーダーがつながっていないか、PC/SCが動いていません。

リーダーが1台でも、一覧に2つ以上出ることがあります。上の例の`Windows Hello for Business 1`は、Windowsが作る仮想のリーダーで、実物のリーダーではありません。このため、サンプルでは1つ目のリーダーを決め打ちにせず、使うリーダーを番号で選ぶようにしています。

## カードにつなぐ

開発用のカードをリーダーに差し込み、リーダーの番号を付けて実行します。このページの例では、`0`番のリーダーを使います。

```text
> python select_card_manager.py 0
リーダー: Generic Smart Card Reader Interface 0
ATR: 3B 9F 96 80 1F C7 80 31 E0 73 FE 21 1B 64 41 68 11 00 82 90 00 F9
```

カードにつなぐ処理は、次の2行です。

```python
connection = reader.createConnection()
connection.connect()
```

`connect()`を呼ぶと、リーダーがカードに電源を入れます。すると、カードは最初に**ATR**（Answer To Reset）と呼ばれるバイト列を返します。ATRには、カードが対応している通信方式などが書かれていて、リーダーはATRをもとに通信方式を決めます。`getATR()`で、このバイト列を取り出せます。

接触型のカードの通信方式には、次の2つがあります。

- **T=0**: 1バイトずつ送る方式。
- **T=1**: データをブロックにまとめて送る方式。

今回のカードは、T=0で通信しています。

<details>
<summary>ATRから通信方式を読む（補足）</summary>

ATRの形は、ISO/IEC 7816-3で決められています。カードがどちらの方式に対応しているかは、ATRの先頭にある次のバイトを見ると分かります。

- **TS**（1バイト目）: ビットの並び方を表す。
- **T0**（2バイト目）: 上位4ビットの各ビットが、後ろにTA1・TB1・TC1・TD1が続くかどうかを表す。下位4ビットは、ATRの最後のほうにあるヒストリカルバイト（カードの種類などを表すバイト）の数。
- **TD1、TD2、…**: 下位4ビットが通信方式の番号（0ならT=0、1ならT=1）。上位4ビットは、T0と同じように、後ろに次の番号のTA・TB・TC・TD（TD1ならTA2〜TD2）が続くかどうかを表す。

上位4ビットは、下のビットから順にTA・TB・TC・TDに対応します。たとえば`9`（2進数で`1001`）なら、TAとTDが続き、TBとTCは続きません。

今回のATRを、この決まりに沿って読むと次のようになります。

```text
3B  TS
9F  T0   上位 9 = 1001 → TA1とTD1が続く
96  TA1  通信速度の設定
80  TD1  下位 0 → T=0。上位 8 = 1000 → TD2が続く
1F  TD2  下位 F → T=15。上位 1 = 0001 → TA3が続く
...
```

TDに出てくる番号は0と15です。15は通信方式ではなく、カード全体の設定が後ろに続くことを表す特別な番号です。そのため、このカードが対応している通信方式はT=0だけだと分かります。

</details>

## SELECTを送る

APDUを送るのは`transmit()`です。送りたいバイト列を整数のリストで渡すと、応答データ、SW1、SW2の3つが返ってきます。

```python
data, sw1, sw2 = connection.transmit(apdu)
```

送るバイト列は、`build_select()`で作っています。前のページで読んだとおり、CLA、INS、P1、P2、Lc、データ（AID）、Leの順に並べています。

```python
return [0x00, 0xA4, 0x04, 0x00, len(aid)] + aid + [0x00]
```

実行すると、カードとのやりとりが次のように表示されます。

```text
>> 00 A4 04 00 08 A0 00 00 01 51 00 00 00 00
<< 61 42
>> 00 C0 00 00 42
<< 6F 40 84 08 A0 00 00 01 51 00 00 00 A5 34 73 2E 06 07 2A 86 48 86 FC 6B 01 60 0B 06 09 2A 86 48 86 FC 6B 02 02 02 63 09 06 07 2A 86 48 86 FC 6B 03 64 0B 06 09 2A 86 48 86 FC 6B 04 80 00 9F 65 01 FF 90 00
```

SELECTを送ったのに、応答データではなく`61 42`が返ってきています。次の節で、この意味を説明します。

## 61 XXが返ってきたら

`61 XX`は、「応答データがまだ`XX`バイト残っている」という意味のステータスワードです。今回は`61 42`なので、66バイト（16進数の`42`）の応答データが残っています。

これは、T=0という通信方式の制約によるものです。[カードにつなぐ](#カードにつなぐ)で見たとおり、今回のカードはT=0で通信しています。T=0では、データを渡して受け取るケース4のコマンドに対して、カードは応答データをそのまま返せません。そこで、カードはいったん`61 XX`を返し、PC側がGET RESPONSE（`00 C0 00 00 XX`）を送って、残りのデータを受け取ります。

サンプルでは、SW1が`61`のときに、SW2の値をLeにしてGET RESPONSEを送っています。

```python
if sw1 == 0x61:
    get_response = [0x00, 0xC0, 0x00, 0x00, sw2]
    data, sw1, sw2 = connection.transmit(get_response)
```

リーダーのドライバやライブラリによっては、この手順を自動で行うものもあります。その場合は、`61 XX`は表示されず、最初の`transmit()`で応答データと`90 00`が返ってきます。どちらになっても動くように、サンプルではSW1を見て分けています。

## 応答を読む

GET RESPONSEの応答は、66バイトの応答データと、ステータスワード`90 00`でした。`90 00`なので、カードマネージャーを選べています。

### 応答データ

SELECTの応答データは、**FCI**（File Control Information）と呼ばれる、選んだアプリケーションの情報です。FCIは、タグ・長さ・値を並べたTLVという形で書かれています。たとえば`84 08 A0 00 00 01 51 00 00 00`は、タグが`84`、長さが8バイト、値が`A0 00 00 01 51 00 00 00`という意味です。

今回の応答データを、タグごとに分けると次のようになります。

```text
6F 40                               FCI（中身は64バイト）
   84 08 A0 00 00 01 51 00 00 00    選ばれたアプリケーションのAID
   A5 34                            アプリケーション固有のデータ（中身は52バイト）
      73 2E ...                     セキュリティドメインの管理データ
      9F 65 01 FF                   カードが1回のコマンドで受け取れるデータの最大の長さ（255バイト）
```

`84`には、送ったAIDと同じ`A0 00 00 01 51 00 00 00`が入っていて、カードマネージャーが選ばれたことが分かります。`73`の中には、GlobalPlatformの仕様で決められた情報が、`2A 86 48 86 FC 6B`で始まるオブジェクト識別子（OID）の形で並んでいます。カードが対応しているGlobalPlatformの版や、カードを管理するときの通信の方式などが、ここに書かれています。このページでは、OIDの中身までは読みません。

FCIに入る情報の種類や順番は、カードによって違います。同じコマンドを送っても、手元のカードではこの例と違う応答が返ってくることがあります。

### 6A 82が返ってきたら

`6A 82`だけが返ってきたときは、指定したAIDのアプリケーションがカードに見つからなかったという意味です。古いカードでは、カードマネージャーのAIDが`A0 00 00 00 03 00 00 00`になっていることがあります。サンプルの`CARD_MANAGER_AID`をこのAIDに書き換えて、もう一度試してください。

```python
CARD_MANAGER_AID = toBytes("A0 00 00 00 03 00 00 00")
```

## うまくいかないとき

| 症状 | 考えられる原因 |
|---|---|
| 「リーダーが見つかりません。」と表示される | リーダーがつながっていない。Windowsでは「スマートカード」サービス（SCardSvr）、Linuxではpcscdが止まっている。 |
| `connect()`で`NoCardException`が出る | 選んだリーダーにカードが入っていない。リーダーの番号が違う。 |
| `connect()`で`CardConnectionException`が出る | ほかのアプリケーションがカードを専用で使っている。カードを使うアプリケーションを閉じてから試す。 |
| `6A 82`が返ってくる | 指定したAIDが違う。[前の節](#6a-82が返ってきたら)を見る。 |

## まとめ

- PCからカードにAPDUを送るときは、PC/SCを使う。Pythonでは、pyscardでPC/SCを使える。
- `connect()`でカードにつなぐと、カードは最初にATRを返す。
- `transmit()`にAPDUを渡すと、応答データとステータスワードが返ってくる。
- T=0で`61 XX`が返ってきたら、GET RESPONSEを送って残りの応答データを受け取る。
- SELECTの応答データは、選んだアプリケーションの情報（FCI）で、TLVの形で書かれている。

次の章では、カードの中でアプレットを動かすJava Cardのしくみを見ていきます。

## 参考資料

- pyscard: [pyscard - Python smart card library](https://pyscard.sourceforge.io/)
- Microsoft: [Smart Card Architecture](https://learn.microsoft.com/en-us/windows/security/identity-protection/smart-cards/smart-card-architecture)
- PC/SC Workgroup: [PC/SC Specifications](https://pcscworkgroup.com/specifications/)
- GlobalPlatform: [Card Specification](https://globalplatform.org/specs-library/card-specification-v2-3-1/)
- ISO: [ISO/IEC 7816-3:2006](https://www.iso.org/standard/38770.html)
- ISO: [ISO/IEC 7816-4:2020](https://www.iso.org/standard/77180.html)
