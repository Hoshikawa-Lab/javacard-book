---
description: "アプレットが返すステータスワードの決め方を説明します。Java Card APIのISO7816の定数を使い、どのエラーにどの値を返すかを、ポイントカードを例に整理します。"
sidebar_position: 4
---

# ステータスワードの決め方

:::tip[このページで分かること]

- アプレットが返すステータスワードを、どう選ぶか
- Java Card APIのISO7816の定数の使い方
- 例外を投げたときに返るステータスワード

:::

アプレットは、エラーのときにステータスワードを返して、何が起きたかをPCに伝えます。カードの中で動くアプレットはログを出せず、PCから見えるのは応答データとステータスワードだけです。そのため、エラーごとにステータスワードを決めておかないと、うまく動かないときに原因を探せません。

このページでは、どのエラーにどのステータスワードを返すかを決める方法を、ポイントカードを例に説明します。

## ここまでに返してきたステータスワード

ここまでのページで作ったアプレットは、次のステータスワードを返していました。

| SW1 SW2 | 返したとき |
|---|---|
| `67 00` | データの長さが違う |
| `69 82` | PINを照合していないのに、ポイントを使おうとした |
| `69 83` | PINがブロックされている |
| `69 85` | 残高が足りない |
| `6A 80` | 足すと残高の上限を超える |
| `6D 00` | 対応していないINS |
| `63 CX` | PINが違う（`X`は残りの回数） |
| `6F 00` | `ISOException`以外の例外が起きた |

`6F 00`のほかは、アプレットが自分で選んで返した値です。

## ISO7816の定数から選ぶ

ステータスワードは、自分で新しい値を作らずに、Java Card APIの`ISO7816`の定数から選びます。定数の値は、ISO/IEC 7816-4で決められています。PC側のプログラムやツールは、この決まりに沿って意味を読むため、決まった値を返すと、PC側でもエラーの意味が分かります。

よく使う定数は次のとおりです。意味は、Java Card APIの説明を訳したものです。

| 定数 | 値 | 意味 |
|---|---|---|
| `SW_NO_ERROR` | `90 00` | エラーなし |
| `SW_WRONG_LENGTH` | `67 00` | 長さが違う |
| `SW_SECURITY_STATUS_NOT_SATISFIED` | `69 82` | セキュリティの条件を満たしていない |
| `SW_DATA_INVALID` | `69 84` | データが無効 |
| `SW_CONDITIONS_NOT_SATISFIED` | `69 85` | 使う条件を満たしていない |
| `SW_WRONG_DATA` | `6A 80` | データが違う |
| `SW_FUNC_NOT_SUPPORTED` | `6A 81` | 機能に対応していない |
| `SW_INCORRECT_P1P2` | `6A 86` | P1・P2が違う |
| `SW_INS_NOT_SUPPORTED` | `6D 00` | INSに対応していない |
| `SW_CLA_NOT_SUPPORTED` | `6E 00` | CLAに対応していない |
| `SW_UNKNOWN` | `6F 00` | 原因を特定できない |

`63 CX`のように、下の桁に数を入れる値には定数がありません。[PINで守る](protect-with-pin.md)のように、`0x63C0`に数を足して組み立てます。

## 例外とステータスワード

[第3章](../03-javacard-architecture/applet-lifecycle.md#processapduが届いたとき)で説明したとおり、`process`の中で`ISOException`以外の例外が起きると、JCREは`6F 00`を返します。`6F 00`は「原因を特定できない」という意味なので、PC側では何が悪かったのかが分かりません。

起きそうな例外は、前もって条件を確かめて、`ISOException`に置き換えます。このページのサンプルでは、ポイントカードに、最大8バイトのニックネームを書き込むコマンド（INS `50`）を足しました。

```java
private void setNickname(APDU apdu) {
    byte[] buf = apdu.getBuffer();
    short length = apdu.setIncomingAndReceive();

    // 9バイト以上のときにコピーで例外が起きて6F 00にならないように、長さを確かめる
    if (length == 0 || length > MAX_NICKNAME) {
        ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
    }

    // ニックネームと長さを、まとめて書き込む
    JCSystem.beginTransaction();
    Util.arrayCopy(buf, apdu.getOffsetCdata(), nickname, (short) 0, length);
    nicknameLength = length;
    JCSystem.commitTransaction();
}
```

9バイトのニックネームを送ると、`67 00`（長さが違う）が返ります。長さを確かめる`if`を消したアプレットでも試したところ、`Util.arrayCopy`で例外が起き、`6F 00`が返りました。jCardSimでも、筆者のカードでも同じでした。

## CLAとP1・P2を確かめる

ここまでのアプレットは、INSだけを見て、CLAとP1・P2は見ていませんでした。そのため、CLAやP1・P2が違うコマンドでも、そのまま処理していました。

このページのサンプルでは、`process`の最初で、CLAとP1・P2を確かめます。

```java
// このアプレットはCLA 00だけを受け付けるため、CLAを確かめる
if (buf[ISO7816.OFFSET_CLA] != CLA) {
    ISOException.throwIt(ISO7816.SW_CLA_NOT_SUPPORTED);
}
// このアプレットのコマンドは、どれもP1・P2が00なので、P1・P2を確かめる
if (buf[ISO7816.OFFSET_P1] != 0 || buf[ISO7816.OFFSET_P2] != 0) {
    ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
}
```

P1・P2が違うときの定数には、`SW_INCORRECT_P1P2`（`6A 86`）と`SW_WRONG_P1P2`（`6B 00`）の2つがあります。Java Card APIの説明は、どちらも「Incorrect parameters (P1,P2)」で同じです。このページでは`6A 86`を使っています。

## 開発用カードで動かす

完全なサンプルコードは、[samples/point-card-sw](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/point-card-sw)に置いてあります。jCardSimで動かすテストも入れてあります。

開発用カードには、[第4章](../04-first-applet/load-to-card.md)と同じ手順で入れます。AIDは、パッケージを`F0 00 00 00 05`、アプレットを`F0 00 00 00 05 00`にしています。

```powershell
javac --release 7 -cp "$env:JC_HOME\lib\api_classic-3.0.4.jar" `
  -d target\jc-classes src\main\java\com\example\pointcard\PointCardApplet.java

& "$env:JC_HOME\bin\converter.bat" -classdir target\jc-classes `
  -applet 0xF0:0x00:0x00:0x00:0x05:0x00 com.example.pointcard.PointCardApplet `
  -out CAP -d target\cap -target 3.0.4 `
  com.example.pointcard 0xF0:0x00:0x00:0x00:0x05 1.0

java -jar gp.jar -r "Generic Smart Card Reader Interface 0" `
  --key-enc <ENCの鍵> --key-mac <MACの鍵> --key-dek <DEKの鍵> `
  --bs 128 --install target\cap\com\example\pointcard\javacard\pointcard.cap
```

別のセキュリティドメインで認証するカードでは、第4章と同じように`--connect`も付けます。インストールしたら、`send_sw.py`でAPDUを送ります。

```powershell
python send_sw.py 0
```

```text
>> 00 A4 04 00 06 F0 00 00 00 05 00 00          ← SELECT
<< 90 00
>> 00 30 00 00 02                               ← 残高を読む
<< 00 00 90 00
>> 80 30 00 00 02                               ← CLAを80にする
<< 6E 00
>> 00 30 01 00 02                               ← P1を01にする
<< 6A 86
>> 00 77 00 00                                  ← 対応していないINS
<< 6D 00
>> 00 50 00 00 04 41 42 43 44                   ← 4バイトのニックネーム
<< 90 00
>> 00 50 00 00 09 41 42 43 44 45 46 47 48 49    ← 9バイトのニックネーム
<< 67 00
```

jCardSimでも、同じステータスワードが返りました。

## まとめ

- ステータスワードは、`ISO7816`の定数から選ぶ
- 起きそうな例外は前もって条件を確かめ、`ISOException`に置き換える。そうしないと`6F 00`になり、PC側で原因が分からない
- CLAとP1・P2も確かめ、違うときは`6E 00`や`6A 86`を返す

## 参考資料

- Oracle: [Java Card API, Classic Edition 3.2](https://docs.oracle.com/en/java/javacard/3.2/jcapi/api_classic/index.html)（`ISO7816`、`ISOException`）
- Oracle: [Java Card Platform Runtime Environment Specification, Classic Edition, Version 3.2](https://docs.oracle.com/en/java/javacard/3.2/jc-re-spec/)（3.3 process Method）
