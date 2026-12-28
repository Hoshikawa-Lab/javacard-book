---
description: "Hello Worldアプレットを開発用のJava Cardに入れて動かします。ConverterでCAPファイルを作り、GlobalPlatformProでカードにインストールし、pyscardでAPDUを送ります。"
sidebar_position: 2
---

# 開発用カードに載せる

:::tip[このページで分かること]

- アプレットを、カードに入れられるCAPファイルにする方法
- GlobalPlatformProで、CAPファイルをカードにインストールする方法
- カードに入れたアプレットに、PCからAPDUを送る方法

:::

[前のページ](./hello-applet.md)では、Hello WorldアプレットをシミュレータのjCardSimで動かしました。このページでは、いよいよ同じアプレットを開発用のカードに入れて動かします。

作業は、次の3つの手順で進めます。

1. アプレットをコンパイルして、CAPファイルを作る
2. CAPファイルをカードにインストールする
3. PCからアプレットにAPDUを送る

:::danger[開発用のカードだけを使う]

カードにアプレットを入れるには、カードの鍵で認証します。違う鍵で認証に何度も失敗すると、カードがロックされ、アプレットを入れられなくなります。鍵が分かっている開発用のカードだけを使ってください。

:::

## 用意するもの

- **開発用のJava Card**: GlobalPlatformに対応していて、アプレットを入れるための鍵が分かっているもの
- **PC/SCに対応したカードリーダー**
- **JDK 17**: アプレットのコンパイルに使う
- **[Java Card Development Kit Tools](https://www.oracle.com/java/technologies/javacard-downloads.html)**: CAPファイルを作るConverterが入っている
- **[GlobalPlatformPro](https://github.com/martinpaljak/GlobalPlatformPro/releases)**: カードにアプレットをインストールするツール
- **Python 3とpyscard**: 入れ方は[SELECTを送ってみる](../02-apdu/send-select.md#環境を整える)で紹介

このページの手順は、次の環境で確かめています。

| ツール | バージョン |
|---|---|
| OS | Windows 11 |
| JDK | Amazon Corretto 17.0.13 |
| Java Card Development Kit Tools | 3.1.0 |
| GlobalPlatformPro | v25.10.20 |
| Python | 3.13.2（pyscard 2.3.1） |
| カード | GlobalPlatform 2.2、Java Card 3.0、T=0で通信 |

## CAPファイルを作る

カードには、Javaの`.class`ファイルをそのまま入れられません。**CAPファイル**という、カードに入れるための形式に変えてから入れます。CAPファイルは、Java Card Development Kit Toolsに入っている**Converter**で作ります。

[samples/hello-applet](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/hello-applet)のディレクトリで、次のコマンドを実行します。`JC_HOME`には、Java Card Development Kit Toolsを置いたディレクトリを指定します。

```powershell
$env:JC_HOME = "C:\java_card_tools"

javac --release 7 -cp "$env:JC_HOME\lib\api_classic-3.0.4.jar" `
  -d target\jc-classes src\main\java\com\example\hello\HelloApplet.java

& "$env:JC_HOME\bin\converter.bat" -classdir target\jc-classes `
  -applet 0xF0:0x00:0x00:0x00:0x01:0x00 com.example.hello.HelloApplet `
  -out CAP -d target\cap -target 3.0.4 `
  com.example.hello 0xF0:0x00:0x00:0x00:0x01 1.0
```

- `javac`の`--release 7`は、Java 7の形式で`.class`ファイルを作る指定です。Converter 3.1.0は、Java 8以降の形式の`.class`ファイルを読めません。JDK 20以降では`--release 7`を使えないため、JDK 17を使います。
- `-cp`には、Java CardのAPIが入ったjarを指定します。カードが対応しているJava Cardのバージョンより新しいAPIを選ぶと、カードに入れられないことがあります。筆者のカードはJava Card 3.0のため、3.0.4のAPIを使い、Converterにも`-target 3.0.4`を指定しています。
- `-applet`には、アプレットのAID`F0 00 00 00 01 00`とクラス名を指定します。
- 最後の行は、パッケージ名、パッケージのAID`F0 00 00 00 01`、バージョンです。CAPファイルは、パッケージの単位で作られます。

`javac`は「ソース値7は廃止されていて」という警告を表示しますが、`.class`ファイルは作られます。Converterが成功すると、次のように表示されます。

```text
[ INFO: ] Converter [v3.1.0]
[ INFO: ] conversion completed with 0 errors and 0 warnings.
```

CAPファイルは、`target\cap\com\example\hello\javacard\hello.cap`にできます。

## カードにインストールする

CAPファイルは、GlobalPlatformProでカードに入れます。GlobalPlatformProは、カードの鍵で認証してから、CAPファイルをカードに送ります。鍵は、ENC、MAC、DEKの3つです。開発用のカードでは、カードを買ったときの資料などに書かれています。

```powershell
java -jar gp.jar -r "Generic Smart Card Reader Interface 0" `
  --key-enc <ENCの鍵> --key-mac <MACの鍵> --key-dek <DEKの鍵> `
  --bs 128 --install target\cap\com\example\hello\javacard\hello.cap
```

- `-r`には、リーダーの名前を指定します。
- `--key-enc`、`--key-mac`、`--key-dek`には、それぞれの鍵を16進で指定します。
- `--bs 128`は、CAPファイルを128バイトずつに分けて送る指定です。筆者のカードでは、指定しないで255バイトずつ送ると、途中で通信が切れました。
- `--install`は、CAPファイルをカードに送り、アプレットのインスタンスを作ります。

成功すると、次のように表示されます。

```text
target\cap\com\example\hello\javacard\hello.cap loaded: com.example.hello F000000001
```

:::note[カードマネージャーで認証できないとき]

**セキュリティドメイン**は、鍵を持ち、アプレットの出し入れを受け付ける、カードの中の管理用のアプレットです。第2章でSELECTを送ったカードマネージャーも、セキュリティドメインの1つです。詳しくは[第5章](../05-globalplatform/what-is-globalplatform.md#セキュリティドメイン)で説明します。

カードによっては、カードマネージャーにアプレットを入れる権限がなく、別のセキュリティドメインで認証します。筆者のカードはこの形で、カードマネージャーで認証しようとすると`6D 00`が返りました。

このときは、`--connect`にセキュリティドメインのAIDを16進で指定します。gpは、カードマネージャーの代わりにこのAIDをSELECTで選び、認証します。AIDと鍵は、カードの資料に書かれています。

```powershell
java -jar gp.jar -r "Generic Smart Card Reader Interface 0" `
  --connect <セキュリティドメインのAID> `
  --key-enc <ENCの鍵> --key-mac <MACの鍵> --key-dek <DEKの鍵> `
  --bs 128 --install target\cap\com\example\hello\javacard\hello.cap
```

:::

`--install`の代わりに`-l`を付けて実行すると、カードに入っているアプレットの一覧を表示できます。一覧に、次の2行が増えていれば、インストールできています。

```text
APP: F00000000100 (SELECTABLE)
PKG: F000000001 (LOADED)
```

`APP`はアプレットのインスタンス、`PKG`はパッケージです。

## APDUを送る

カードに入れたアプレットに、pyscardでAPDUを送ります。このスクリプトは、[samples/hello-applet](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/hello-applet)に置いてあります。

```python title="send_hello.py"
"""カードに入れたHello Worldアプレットを選び、INS 01を送る。

使い方:
    python send_hello.py          # リーダーの一覧を表示する
    python send_hello.py 0        # 0番のリーダーのカードにAPDUを送る
"""

import sys

from smartcard.System import readers
from smartcard.util import toBytes, toHexString

HELLO_AID = toBytes("F0 00 00 00 01 00")


def transmit(connection, apdu: list[int]) -> tuple[list[int], int, int]:
    print(">>", toHexString(apdu))
    data, sw1, sw2 = connection.transmit(apdu)
    print("<<", toHexString(data + [sw1, sw2]))

    # T=0でLeが合わないときは、カードが返した長さで送り直す
    if sw1 == 0x6C:
        apdu = apdu[:-1] + [sw2]
        print(">>", toHexString(apdu))
        data, sw1, sw2 = connection.transmit(apdu)
        print("<<", toHexString(data + [sw1, sw2]))

    return data, sw1, sw2


def main() -> None:
    reader_list = readers()
    if not reader_list:
        sys.exit("リーダーが見つかりません。")

    if len(sys.argv) < 2:
        for i, r in enumerate(reader_list):
            print(f"{i}: {r}")
        return

    connection = reader_list[int(sys.argv[1])].createConnection()
    connection.connect()

    # アプレットを選ぶ
    select = [0x00, 0xA4, 0x04, 0x00, len(HELLO_AID)] + HELLO_AID + [0x00]
    _, sw1, sw2 = transmit(connection, select)
    if (sw1, sw2) != (0x90, 0x00):
        sys.exit("アプレットを選べませんでした。")

    # INS 01 を送る
    data, sw1, sw2 = transmit(connection, [0x00, 0x01, 0x00, 0x00, 0x00])
    if (sw1, sw2) == (0x90, 0x00):
        print(bytes(data).decode("ascii"))


if __name__ == "__main__":
    main()
```

- SELECTで、AID`F0 00 00 00 01 00`のアプレットを選びます。
- アプレットを選べたら、jCardSimのときと同じ`00 01 00 00 00`を送ります。
- `transmit`は、`6C XX`が返ってきたら、Leを`XX`に変えて送り直します。

リーダーの番号を指定して実行します。

```powershell
python send_hello.py 0
```

```text
>> 00 A4 04 00 06 F0 00 00 00 01 00 00
<< 90 00                                          ← 成功
>> 00 01 00 00 00
<< 6C 0D                                          ← エラー（Leが違う）
>> 00 01 00 00 0D
<< 48 65 6C 6C 6F 2C 20 57 6F 72 6C 64 21 90 00   ← 成功
Hello, World!
```

INS 01に`00`をLeとして送ると、`6C 0D`が返ってきます。`6C XX`は、Leが違っていて、正しい長さは`XX`バイトだという意味です。このカードはT=0で通信するため、応答データの長さとLeが合っていないと、応答データを返せません。Leを`0D`（13バイト）にして送り直すと、「Hello, World!」が返ってきます。

jCardSimでは、Leが`00`のままでも応答データが返ってきました。カードで動かすと、このように通信方式による違いが出ることがあります。

## アプレットを消す

試し終わったら、アプレットをカードから消します。`--install`の代わりに`--uninstall`を付けて実行します。

```powershell
java -jar gp.jar -r "Generic Smart Card Reader Interface 0" `
  --key-enc <ENCの鍵> --key-mac <MACの鍵> --key-dek <DEKの鍵> `
  --uninstall target\cap\com\example\hello\javacard\hello.cap
```

成功すると、次のように表示されます。パッケージと一緒に、アプレットのインスタンスも消されます。

```text
F000000001 deleted.
```

## まとめ

- カードには、ConverterでCAPファイルに変えてから入れる。
- GlobalPlatformProは、カードの鍵で認証してから、CAPファイルをカードに送る。
- T=0のカードでは、Leが応答データの長さと合っていないと`6C XX`が返ってくる。

ここまでで、アプレットを書いてカードで動かすまでの流れをひととおり体験しました。以降の章では、カードを管理する仕組みや、PIN、トランザクション、暗号といったJava Cardの機能を1つずつ説明します。すべてを理解しながら進まなくても、「そういうものもあるんだ」と眺めるくらいでかまいません。

## 参考資料

- Oracle: [Java Card Downloads](https://www.oracle.com/java/technologies/javacard-downloads.html)
- [GlobalPlatformPro（GitHub）](https://github.com/martinpaljak/GlobalPlatformPro)
- Oracle: [Java Card API, Classic Edition 3.2](https://docs.oracle.com/en/java/javacard/3.2/jcapi/api_classic/index.html)
