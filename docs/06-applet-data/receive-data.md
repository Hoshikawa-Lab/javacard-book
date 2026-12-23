---
description: "アプレットで、APDUのデータを受け取って返す方法を説明します。送られたデータをそのまま返すエコーアプレットを作り、setIncomingAndReceive、receiveBytes、sendBytesLongの使い方を、jCardSimと開発用カードで確かめます。"
sidebar_position: 1
---

# APDUのデータを受け取る

:::tip[このページで分かること]

- APDUのデータを、アプレットで受け取る方法
- データが長いときの受け取り方
- 受け取ったデータを、応答データとして返す方法

:::

[第4章](../04-first-applet/hello-applet.md)のHello Worldアプレットは、決まった文字列を返すだけで、APDUのデータは受け取っていませんでした。このページでは、PCから送られたデータを受け取って、そのまま返すアプレットを作ります。

## エコーアプレット

このページで作るアプレットは、次の2つのコマンドを受け付けます。

| INS | 処理 |
|---|---|
| `10` | 受け取ったデータを、そのまま返す |
| `20` | APDUバッファの長さを、2バイトで返す |

受け取ったデータをそのまま返すため、**エコーアプレット**と呼ぶことにします。コードは次のとおりです。完全なサンプルコードは、[samples/echo-applet](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/echo-applet)に置いてあります。

```java title="EchoApplet.java"
package com.example.echo;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.framework.JCSystem;
import javacard.framework.Util;

public class EchoApplet extends Applet {
    private static final byte INS_ECHO = (byte) 0x10;
    private static final byte INS_BUFFER_LENGTH = (byte) 0x20;

    // ふつうのAPDUのデータは、最大255バイト
    private static final short MAX_DATA = 255;

    private final byte[] data;

    private EchoApplet() {
        // 一時的なデータなので、トランジェント配列（RAM）に置く
        // アプレットの選択が外れると、中身は0に戻る
        data = JCSystem.makeTransientByteArray(MAX_DATA, JCSystem.CLEAR_ON_DESELECT);
    }

    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new EchoApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
    }

    public void process(APDU apdu) {
        if (selectingApplet()) {
            return;
        }

        byte[] buf = apdu.getBuffer();
        switch (buf[ISO7816.OFFSET_INS]) {
            case INS_ECHO:
                echo(apdu);
                break;
            case INS_BUFFER_LENGTH:
                // APDUバッファの長さを2バイトにして、APDUバッファの先頭に書いて返す
                Util.setShort(buf, (short) 0, (short) buf.length);
                apdu.setOutgoingAndSend((short) 0, (short) 2);
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    private void echo(APDU apdu) {
        byte[] buf = apdu.getBuffer();

        // データを受け取る。戻り値は、APDUバッファに入ったバイト数
        short received = apdu.setIncomingAndReceive();
        // データが入っている位置（ふつうのAPDUでは5）
        short offset = apdu.getOffsetCdata();

        // 受け取ったデータを、dataにためていく
        short total = 0;
        while (received > 0) {
            Util.arrayCopyNonAtomic(buf, offset, data, total, received);
            total += received;
            // APDUバッファに入りきらなかった続きを受け取る
            // offsetの位置に上書きされるため、先にdataへコピーしておく
            // 受け取りきると0が返り、ループが終わる
            received = apdu.receiveBytes(offset);
        }

        // dataにためたデータを、そのまま返す
        apdu.setOutgoing();                          // 応答データを返すことを伝える
        apdu.setOutgoingLength(total);               // 返す長さを伝える
        apdu.sendBytesLong(data, (short) 0, total);  // APDUバッファ以外の配列から送る
    }
}
```

- `data`は、受け取ったデータをためておく配列です。一時的なデータなので、[トランジェント配列](../03-javacard-architecture/jcvm-and-jcre.md#オブジェクトは電源を切っても残る)で作っています。

## データを受け取る

APDUのデータは、`process`が呼ばれた時点では、まだAPDUバッファに入っていないことがあります。データを受け取るには、`setIncomingAndReceive`を呼びます。

```java
short received = apdu.setIncomingAndReceive();
short offset = apdu.getOffsetCdata();
```

- `setIncomingAndReceive`は、APDUバッファに入るだけのデータを受け取り、受け取ったバイト数を返します。
- データは、APDUバッファのヘッダー（CLA、INS、P1、P2、Lc）のあとに入ります。`getOffsetCdata`は、データが始まる位置を返します。ふつうのAPDUでは`5`です。

## データが長いとき

APDUバッファの長さは、カードによって違います。Java Card APIの説明では、APDUバッファの長さについて、次のように決められています。

> The buffer length must be at least 133 bytes ( 5 bytes of header and 128 bytes of data ).
>
> — Java Card API, Classic Edition 3.2「Class APDU」

133バイトのバッファでは、データは128バイトまでしか入りません。それより長いデータは、1回の`setIncomingAndReceive`では受け取りきれないことがあります。残りのデータは、`receiveBytes`で受け取ります。

```java
short total = 0;
while (received > 0) {
    Util.arrayCopyNonAtomic(buf, offset, data, total, received);
    total += received;
    received = apdu.receiveBytes(offset);
}
```

- 受け取ったデータを`data`にコピーしてから、`receiveBytes`で続きを受け取ります。`receiveBytes`も、受け取ったバイト数を返します。
- `receiveBytes(offset)`は、APDUバッファの`offset`の位置にデータを書きます。前に受け取ったデータは上書きされるため、先に`data`へコピーしておきます。
- データを受け取りきると、`receiveBytes`は`0`を返し、ループが終わります。

## データを返す

`data`にためたデータは、次の3つのメソッドで返します。

```java
apdu.setOutgoing();
apdu.setOutgoingLength(total);
apdu.sendBytesLong(data, (short) 0, total);
```

| メソッド | 処理 |
|---|---|
| `setOutgoing` | これから応答データを返すことをJCREに伝える |
| `setOutgoingLength` | 返す応答データの長さを伝える |
| `sendBytesLong` | 配列のデータを、応答データとして送る |

Hello Worldアプレットで使った`setOutgoingAndSend`は、APDUバッファの中のデータを返すメソッドです。今回は、APDUバッファではなく`data`の中身を返すため、`sendBytesLong`を使います。

### 1つでも欠けると

3つのメソッドは、この順番で呼ぶ必要があります。1つでも欠けると、応答データを正しく返せません。Java Card APIの説明では、次のように決められています。

- `setOutgoing`を呼ばずに`setOutgoingLength`を呼ぶと、`APDUException`（理由は`ILLEGAL_USE`）が投げられる
- `setOutgoingLength`を呼ばずに`sendBytesLong`を呼ぶと、同じく`APDUException`（`ILLEGAL_USE`）が投げられる

`process`の中でISOException以外の例外が投げられると、JCREは`6F 00`を返します。`sendBytesLong`を省いたときに例外が投げられるとは、APIの説明には書かれていません。

1つずつ省いたアプレットを作って、筆者のカードとjCardSimで試したところ、次の応答が返ってきました。返すデータは`01 02 03`です。

| 省いたメソッド | 筆者のカード | jCardSim |
|---|---|---|
| なし | `01 02 03 90 00` | `01 02 03 90 00` |
| `setOutgoing` | `6F 00` | `00 01` |
| `setOutgoingLength` | `6F 00` | `00 01` |
| `sendBytesLong` | `00 00 00 90 00` | `90 00` |

- `setOutgoing`か`setOutgoingLength`を省くと、筆者のカードは`6F 00`を返しました。jCardSimは`ILLEGAL_USE`の値（`1`）を、そのままステータスワードにして返しました。
- `sendBytesLong`を省くと、筆者のカードは、伝えた長さの分だけ`00`を返しました。jCardSimは、応答データを返さずに`90 00`だけを返しました。どちらも、エラーにはならずに成功のステータスワードが返るため、気づきにくい間違いです。

## jCardSimで動かす

[samples/echo-applet](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/echo-applet)には、jCardSimで動かすテストも入れてあります。3バイトと200バイトのデータを送り、同じデータが返ってくるかを確かめます。

```powershell
cd samples/echo-applet
mvn test
```

```text
>> 00 10 00 00 03 01 02 03 00          ← INS 10：3バイトのデータを送る
<< 01 02 03 90 00                     ← 成功（送ったデータと同じ）
200バイト << 長さ 200、最後 C7 90 00   ← INS 10で200バイトを送ったときの応答。成功
APDUバッファの長さ << 01 04 90 00     ← INS 20の応答。成功（260バイト）
[INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0
```

jCardSimのAPDUバッファは、`01 04`（260バイト）でした。

## 開発用カードで動かす

開発用カードには、[第4章](../04-first-applet/load-to-card.md)と同じ手順で入れます。AIDは、Hello Worldアプレットと重ならないように、パッケージを`F0 00 00 00 02`、アプレットを`F0 00 00 00 02 00`にしています。

```powershell
javac --release 7 -cp "$env:JC_HOME\lib\api_classic-3.0.4.jar" `
  -d target\jc-classes src\main\java\com\example\echo\EchoApplet.java

& "$env:JC_HOME\bin\converter.bat" -classdir target\jc-classes `
  -applet 0xF0:0x00:0x00:0x00:0x02:0x00 com.example.echo.EchoApplet `
  -out CAP -d target\cap -target 3.0.4 `
  com.example.echo 0xF0:0x00:0x00:0x00:0x02 1.0

java -jar gp.jar -r "Generic Smart Card Reader Interface 0" `
  --key-enc <ENCの鍵> --key-mac <MACの鍵> --key-dek <DEKの鍵> `
  --bs 128 --install target\cap\com\example\echo\javacard\echo.cap
```

別のセキュリティドメインで認証するカードでは、第4章と同じように`--connect`も付けます。インストールしたら、`send_echo.py`でAPDUを送ります。

```powershell
python send_echo.py 0
```

```text
>> 00 A4 04 00 06 F0 00 00 00 02 00 00                ← SELECT：エコーアプレットを選ぶ
<< 90 00                                              ← 成功
>> 00 20 00 00 02                                     ← INS 20：APDUバッファの長さを聞く
<< 02 05 90 00                                        ← 成功
APDUバッファの長さ: 517 バイト
>> 00 10 00 00 C8 00 01 02 … C5 C6 C7 00（206バイト）  ← INS 10：200バイトのデータを送る
<< 61 C8                                              ← 応答データが200バイト残っている
>> 00 C0 00 00 C8                                     ← GET RESPONSE：残りの応答データを受け取る
<< 00 01 02 03 04 05 06 07 … C6 C7 90 00（202バイト）  ← 成功
送ったデータと一致しました
```

長いAPDUは、先頭の8バイトと最後の4バイトだけを表示しています。INS `10`のAPDUは、次のように読みます。

| バイト | 意味 |
|---|---|
| `00 10 00 00` | CLA、INS、P1、P2 |
| `C8` | Lc（データの長さ：200バイト） |
| `00 01 02 … C5 C6 C7` | PCが送るデータ（`00`から`C7`までの200バイト） |
| 最後の`00` | Le |

筆者のカードのAPDUバッファは、`02 05`（517バイト）でした。jCardSimも筆者のカードも、APDUバッファが255バイトより長いため、`receiveBytes`のループは回らずに、1回でデータを受け取れています。ほかのカードでも動くように、ループは残しておきます。

200バイトのデータを送ると、`61 C8`が返ってきました。T=0のカードでは、データを送って応答データも受け取るコマンドに対して、カードは応答データをすぐには返せません。そのため、[SELECTを送ってみる](../02-apdu/send-select.md)と同じように、GET RESPONSEで応答データを受け取ります。jCardSimでは、すぐに応答データが返ってきました。

## まとめ

- データは`setIncomingAndReceive`で受け取る。データは`getOffsetCdata`の位置から入っている。
- APDUバッファに入りきらないデータは、`receiveBytes`で続きを受け取る。
- APDUバッファ以外の配列のデータを返すときは、`setOutgoing`、`setOutgoingLength`、`sendBytesLong`を使う。

## 参考資料

- Oracle: [Java Card API, Classic Edition 3.2](https://docs.oracle.com/en/java/javacard/3.2/jcapi/api_classic/index.html)（`javacard.framework.APDU`）
