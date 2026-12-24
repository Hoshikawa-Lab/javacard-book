---
description: "アプレットでAESの暗号化と復号をする方法を説明します。Java Card APIのAESKeyとCipherを使い、NISTの資料にある例と同じ暗号文になることを、jCardSimと開発用カードで確かめます。"
sidebar_position: 3
---

# AESで暗号化する

:::tip[このページで分かること]

- カードの中にAESの鍵を作る方法
- AESで暗号化と復号をする方法

:::

このページでは、カードの中にAESの鍵を作り、データを暗号化と復号します。

## 共通鍵暗号とAES

**AES**は、暗号化と復号に同じ鍵を使う**共通鍵暗号**です。データを16バイトのブロックに分けて暗号化します。鍵の長さは、16バイト（AES-128）、24バイト、32バイトのどれかです。このページでは、AES-128を使います。

ブロックのつなぎ方には、いくつかのモードがあります。

| モード | 暗号化のしかた |
|---|---|
| ECB | ブロックを1つずつ、別々に暗号化する。同じ平文のブロックは、同じ暗号文になる。 |
| CBC | 1つ前のブロックの暗号文を、次のブロックに混ぜてから暗号化する |

![ECBとCBCの違い。ECBでは、平文1から平文3を、それぞれ別々にAESで暗号化して、暗号文1から暗号文3にする。CBCでは、平文1をIVとXORしてから暗号化して暗号文1にし、平文2は暗号文1と、平文3は暗号文2とXORしてから暗号化する](/img/ch07/ecb-cbc.svg)

CBCでは、最初のブロックに混ぜる16バイトを、**IV**（Initial Vector、初期ベクトル）として別に指定します。このページでは、CBCを使います。

## 鍵を作る

鍵は、`KeyBuilder.buildKey`で作り、`AESKey`の`setKey`で値を入れます。

```java
AESKey key = (AESKey) KeyBuilder.buildKey(KeyBuilder.TYPE_AES, KeyBuilder.LENGTH_AES_128, false);
key.setKey(buf, offset);
```

`buildKey`の1つ目の引数で、鍵の値をどこに置くかを指定します。

| 定数 | 鍵の値の置き場所 |
|---|---|
| `TYPE_AES` | 永続メモリ。カードの電源を切っても残る。 |
| `TYPE_AES_TRANSIENT_DESELECT` | 一時メモリ。アプレットの選択が外れると消える。 |
| `TYPE_AES_TRANSIENT_RESET` | 一時メモリ。カードがリセットされると消える。 |

このページのアプレットでは、一度設定した鍵を使い続けるため、`TYPE_AES`を使います。

`buildKey`で作ったばかりの鍵には、値が入っていません。値を入れる前に使うと、`CryptoException`が投げられます。値が入っているかどうかは、`isInitialized`で確かめられます。

## Cipher

暗号化と復号には、`javacardx.crypto.Cipher`クラスを使います。

```java
Cipher cipher = Cipher.getInstance(Cipher.ALG_AES_BLOCK_128_CBC_NOPAD, false);
cipher.init(key, Cipher.MODE_ENCRYPT, iv, (short) 0, (short) 16);
short outLength = cipher.doFinal(in, inOffset, inLength, out, outOffset);
```

- `getInstance`で、アルゴリズムを指定してインスタンスを作ります。`ALG_AES_BLOCK_128_CBC_NOPAD`は、CBCモードで、**パディング**をしないAESです。パディングは、データの長さを16バイトの倍数にそろえるために、データの後ろにバイトを足すことです。
- `init`で、鍵とIVを指定します。2つ目の引数には、暗号化なら`MODE_ENCRYPT`、復号なら`MODE_DECRYPT`を指定します。
- `doFinal`で、データを暗号化または復号します。

パディングをしないため、データの長さは16バイトの倍数にします。16バイトの倍数でないと、`doFinal`で`CryptoException`が投げられます。

:::note[筆者のカードで使えたアルゴリズム]

Java Card 3.0.4のAPIにある、AES-128のアルゴリズムを試しました。筆者のカードでは、パディングなしのECBとCBC、ISO 9797のパディングを使うECBとCBCが使えました。PKCS#5のパディングを使う`ALG_AES_CBC_PKCS5`と`ALG_AES_ECB_PKCS5`は使えず、`CryptoException`（`NO_SUCH_ALGORITHM`）が投げられました。

:::

## 暗号化と復号をするアプレット

鍵を設定し、送ったデータを暗号化または復号して返すアプレットを作ります。完全なサンプルコードは、[samples/aes-applet](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/aes-applet)に置いてあります。

| INS | データ | 処理 |
|---|---|---|
| `10` | 鍵（16バイト） | 鍵を設定する |
| `20` | IV（16バイト）+ 平文 | 暗号化して、暗号文を返す |
| `30` | IV（16バイト）+ 暗号文 | 復号して、平文を返す |

```java title="AesApplet.java"
package com.example.aes;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.security.AESKey;
import javacard.security.KeyBuilder;
import javacardx.crypto.Cipher;

public class AesApplet extends Applet {
    private static final byte INS_SET_KEY = (byte) 0x10;  // 鍵を設定する
    private static final byte INS_ENCRYPT = (byte) 0x20;  // 暗号化する
    private static final byte INS_DECRYPT = (byte) 0x30;  // 復号する

    private static final short BLOCK = 16;

    private final AESKey key;
    private final Cipher cipher;

    private AesApplet() {
        // 鍵とCipherは、インストールのときに1回だけ作る
        key = (AESKey) KeyBuilder.buildKey(KeyBuilder.TYPE_AES, KeyBuilder.LENGTH_AES_128, false);
        cipher = Cipher.getInstance(Cipher.ALG_AES_BLOCK_128_CBC_NOPAD, false);
    }

    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new AesApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
    }

    public void process(APDU apdu) {
        if (selectingApplet()) {
            return;
        }

        byte[] buf = apdu.getBuffer();
        switch (buf[ISO7816.OFFSET_INS]) {
            case INS_SET_KEY:
                setKey(apdu);
                break;
            case INS_ENCRYPT:
                crypt(apdu, Cipher.MODE_ENCRYPT);
                break;
            case INS_DECRYPT:
                crypt(apdu, Cipher.MODE_DECRYPT);
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    private void setKey(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        short length = apdu.setIncomingAndReceive();
        if (length != BLOCK) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }
        // 受け取った16バイトを、AES-128の鍵として設定する
        key.setKey(buf, apdu.getOffsetCdata());
    }

    private void crypt(APDU apdu, byte mode) {
        byte[] buf = apdu.getBuffer();
        short length = apdu.setIncomingAndReceive();
        short offset = apdu.getOffsetCdata();

        // 鍵を設定する前に使うとinitで例外が起きて6F 00になるため、先に確かめる
        if (!key.isInitialized()) {
            ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
        }
        // データは「IV（16バイト）+ 16バイトの倍数のデータ」なので、長さを確かめる
        short dataLength = (short) (length - BLOCK);
        if (dataLength <= 0 || dataLength % BLOCK != 0) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        // 先頭16バイトをIVにして、暗号化か復号かを決める
        cipher.init(key, mode, buf, offset, BLOCK);
        // IVのあとのデータを、同じ場所に上書きして計算する
        short dataOffset = (short) (offset + BLOCK);
        short outLength = cipher.doFinal(buf, dataOffset, dataLength, buf, dataOffset);
        apdu.setOutgoingAndSend(dataOffset, outLength);
    }
}
```

- 鍵と`Cipher`のインスタンスは、コンストラクターで1回だけ作ります。
- `doFinal`では、入力と出力に、APDUバッファの同じ位置を指定しています。暗号化した結果で、受け取ったデータを上書きします。
- 次の2つは、`CryptoException`が投げられて`6F 00`になる前に確かめます。
  - 鍵を設定する前なら、`69 85`を返す
  - データが16バイトの倍数でなければ、`67 00`を返す

:::warning[鍵をAPDUで送らない]

このアプレットは、試しやすいように、鍵をそのままAPDUで送っています。そのため、カードとPCの間の通信を見れば、鍵が分かってしまいます。実際のアプレットでは、鍵をカードの中で作るか、[セキュアチャネル](../05-globalplatform/secure-channel.md)で暗号化して送ります。

:::

## jCardSimで動かす

[samples/aes-applet](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/aes-applet)には、jCardSimで動かすテストも入れてあります。NIST SP 800-38Aの例と同じ暗号文になることと、鍵を設定する前やデータの長さが合わないときのステータスワードを確かめます。

```powershell
cd samples/aes-applet
mvn test
```

## 開発用カードで動かす

開発用カードには、[第4章](../04-first-applet/load-to-card.md)と同じ手順で入れます。AIDは、パッケージを`F0 00 00 00 08`、アプレットを`F0 00 00 00 08 00`にしています。

```powershell
javac --release 7 -cp "$env:JC_HOME\lib\api_classic-3.0.4.jar" `
  -d target\jc-classes src\main\java\com\example\aes\AesApplet.java

& "$env:JC_HOME\bin\converter.bat" -classdir target\jc-classes `
  -applet 0xF0:0x00:0x00:0x00:0x08:0x00 com.example.aes.AesApplet `
  -out CAP -d target\cap -target 3.0.4 `
  com.example.aes 0xF0:0x00:0x00:0x00:0x08 1.0

java -jar gp.jar -r "Generic Smart Card Reader Interface 0" `
  --key-enc <ENCの鍵> --key-mac <MACの鍵> --key-dek <DEKの鍵> `
  --bs 128 --install target\cap\com\example\aes\javacard\aes.cap
```

別のセキュリティドメインで認証するカードでは、第4章と同じように`--connect`も付けます。インストールしたら、`send_aes.py`でAPDUを送ります。

このスクリプトは、[NIST SP 800-38Aの付録F.2.1（CBC-AES128.Encrypt）](https://nvlpubs.nist.gov/nistpubs/Legacy/SP/nistspecialpublication800-38a.pdf#page=34)にある鍵、IV、平文を送ります。平文は、資料にある4ブロックのうち、最初の2ブロック（32バイト）です。カードが返した値は、資料に載っている暗号文と比べます。

```powershell
python send_aes.py 0
```

```text
>> 00 A4 04 00 06 F0 00 00 00 08 00 00            ← SELECT
<< 90 00
>> 00 10 00 00 10 2B 7E 15 … 09 CF 4F 3C（21バイト）   ← INS 10：鍵を設定する
<< 90 00
>> 00 20 00 00 30 00 01 02 … AF 8E 51 00（54バイト）   ← INS 20：IVと平文を送って暗号化する
<< 61 20
>> 00 C0 00 00 20                                 ← GET RESPONSE
<< 76 49 AB AC 81 19 B2 46 CE E9 8E 9B 12 E9 19 7D 50 86 CB 9B 50 72 19 EE 95 DB 11 3A 91 76 78 B2 90 00
資料の暗号文:
   76 49 AB AC 81 19 B2 46 CE E9 8E 9B 12 E9 19 7D 50 86 CB 9B 50 72 19 EE 95 DB 11 3A 91 76 78 B2
一致しました
>> 00 30 00 00 30 00 01 02 … 76 78 B2 00（54バイト）   ← INS 30：IVと暗号文を送って復号する
<< 61 20
>> 00 C0 00 00 20                                 ← GET RESPONSE
<< 6B C1 BE E2 2E 40 9F 96 E9 3D 7E 11 73 93 17 2A AE 2D 8A 57 1E 03 AC 9C 9E B7 6F AC 45 AF 8E 51 90 00
資料の平文:
   6B C1 BE E2 2E 40 9F 96 E9 3D 7E 11 73 93 17 2A AE 2D 8A 57 1E 03 AC 9C 9E B7 6F AC 45 AF 8E 51
一致しました
```

- INS `20`のデータは、IVの16バイトと平文の32バイトで、合わせて48バイト（`30`）です。返った32バイトは、資料の暗号文と同じでした。
- INS `30`で暗号文を送ると、元の平文が返りました。

長いAPDUは、先頭の8バイトと最後の4バイトだけを表示しています。

### IVは毎回変える

このページでは、資料と比べるために、決まったIVを使いました。しかし、同じ鍵と同じIVで同じ平文を暗号化すると、いつも同じ暗号文になります。そのため、暗号文を見るだけで、同じデータを送ったことが分かってしまいます。

実際に使うときは、暗号化のたびに、[乱数](./random.md)でIVを作ります。

## まとめ

- 鍵は`KeyBuilder.buildKey`で作り、`AESKey`の`setKey`で値を入れる
- 暗号化と復号には`Cipher`を使い、`init`で鍵とモードとIVを指定してから、`doFinal`を呼ぶ
- パディングをしないアルゴリズムでは、データの長さを16バイトの倍数にする

## 参考資料

- Oracle: [Java Card API, Classic Edition 3.2](https://docs.oracle.com/en/java/javacard/3.2/jcapi/api_classic/index.html)（`javacardx.crypto.Cipher`、`javacard.security.AESKey`、`javacard.security.KeyBuilder`）
- NIST: [SP 800-38A](https://csrc.nist.gov/pubs/sp/800/38/a/final)（付録F.2.1 CBC-AES128.Encrypt）
