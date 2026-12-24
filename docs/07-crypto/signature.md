---
description: "アプレットで署名を作る方法を説明します。カードの中でECDSAの鍵ペアを作り、Java Card APIのSignatureで署名し、PCで公開鍵を使って署名を確かめます。"
sidebar_position: 4
---

# 署名を作る

:::tip[このページで分かること]

- カードの中で、公開鍵暗号の鍵ペアを作る方法
- カードの中で署名を作り、PCで確かめる方法

:::

このページでは、カードの中で鍵ペアを作り、データに署名します。署名は、カードが返した公開鍵を使って、PCで確かめます。

## 署名とは

**署名**は、データを作った人が、そのデータに付ける値です。署名には、2つで1組の鍵を使います。この組を**鍵ペア**と呼びます。

| 鍵 | 使う場面 | 持つ人 |
|---|---|---|
| **秘密鍵** | 署名を作る | 署名する人だけ |
| **公開鍵** | 署名を確かめる | 誰でも |

署名を確かめると、次の2つが分かります。

- データが、秘密鍵を持つ人に署名されたこと
- 署名されたあとで、データが書き換えられていないこと

[AESで暗号化する](./aes.md)の共通鍵暗号では、両方が同じ鍵を持っていました。署名では、確かめる側は公開鍵だけを持ち、秘密鍵を知りません。

スマートカードでは、鍵ペアをカードの中で作り、秘密鍵をカードの外に出しません。そのため、署名を作れるのは、そのカードを持っている人だけです。

署名のアルゴリズムには、いくつか種類があります。このページでは、楕円曲線を使う**ECDSA**を使います。ECDSAでは、データの[ハッシュ](./hash.md)を計算してから署名します。

## 鍵ペアを作る

鍵ペアは、`javacard.security.KeyPair`クラスで作ります。

```java
KeyPair keyPair = new KeyPair(KeyPair.ALG_EC_FP, KeyBuilder.LENGTH_EC_FP_256);
keyPair.genKeyPair();
```

- コンストラクターで、鍵の種類と長さを指定します。`ALG_EC_FP`は楕円曲線の鍵、`LENGTH_EC_FP_256`は256ビットの鍵です。
- `genKeyPair`で、秘密鍵と公開鍵を作ります。作った鍵は、`getPrivate`と`getPublic`で取り出せます。

### 曲線のパラメーターを設定する

ECDSAでは、どの楕円曲線を使うかを、曲線のパラメーターで決めます。このページでは、広く使われている**P-256**（secp256r1）という曲線を使います。

筆者のカードでは、パラメーターを設定しないで`genKeyPair`を呼ぶと、`CryptoException`（`ILLEGAL_VALUE`）が投げられました。そのため、`genKeyPair`の前に、P-256のパラメーターを公開鍵と秘密鍵の両方に設定します。

```java
ECKey key = (ECKey) keyPair.getPublic();
key.setFieldFP(P, (short) 0, (short) P.length);  // 素数p
key.setA(A, (short) 0, (short) A.length);        // 係数a
key.setB(B, (short) 0, (short) B.length);        // 係数b
key.setG(G, (short) 0, (short) G.length);        // ベースポイントG
key.setR(N, (short) 0, (short) N.length);        // Gの位数n
key.setK((short) 1);                             // 余因子h
```

パラメーターの値は、[SEC 2](https://www.secg.org/sec2-v2.pdf)のsecp256r1に書かれています。サンプルでは、値を`P256.java`にまとめています。

## Signature

署名には、`javacard.security.Signature`クラスを使います。

```java
Signature signature = Signature.getInstance(Signature.ALG_ECDSA_SHA_256, false);
signature.init(keyPair.getPrivate(), Signature.MODE_SIGN);
short sigLength = signature.sign(in, inOffset, inLength, sigBuf, sigOffset);
```

- `getInstance`で、アルゴリズムを指定してインスタンスを作ります。`ALG_ECDSA_SHA_256`は、データのSHA-256を計算してから、ECDSAで署名します。
- `init`で、秘密鍵を指定します。2つ目の引数には、署名を作るときは`MODE_SIGN`を指定します。
- `sign`で、データに署名し、署名の長さを返します。

ECDSAの署名は、`r`と`s`という2つの数でできています。`sign`は、この2つを**DER**という形式にまとめて返します。DERでは、数の先頭のビットによって`00`が足されるため、署名の長さは毎回少し変わります。筆者のカードでは、70〜72バイトでした。

:::note[筆者のカードで使えたアルゴリズム]

Java Card 3.0.4のAPIにある署名のアルゴリズムを試しました。筆者のカードでは、ECDSA（SHA-1、SHA-256、SHA-384、SHA-512）、RSA（SHA-256、PKCS#1とPSS）、HMAC-SHA-256が使えました。

:::

## 署名を返すアプレット

公開鍵と、送ったデータの署名を返すアプレットを作ります。完全なサンプルコードは、[samples/signature-applet](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/signature-applet)に置いてあります。

| INS | データ | 処理 |
|---|---|---|
| `10` | なし | 公開鍵を返す |
| `20` | 署名するデータ | データに署名して、署名を返す |

```java title="SignatureApplet.java"
package com.example.signature;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.framework.JCSystem;
import javacard.framework.Util;
import javacard.security.ECKey;
import javacard.security.ECPublicKey;
import javacard.security.KeyBuilder;
import javacard.security.KeyPair;
import javacard.security.Signature;

public class SignatureApplet extends Applet {
    private static final byte INS_GET_PUBLIC_KEY = (byte) 0x10;  // 公開鍵を返す
    private static final byte INS_SIGN = (byte) 0x20;            // 送ったデータに署名する

    private static final short MAX_SIGNATURE = 72;  // ECDSA P-256の署名の最大の長さ

    private final KeyPair keyPair;
    private final Signature signature;
    private final byte[] signatureBuffer;

    private SignatureApplet() {
        keyPair = new KeyPair(KeyPair.ALG_EC_FP, KeyBuilder.LENGTH_EC_FP_256);
        // 曲線のパラメーターを設定しないとgenKeyPairで例外が起きるため、P-256の値を入れる
        P256.setCurve((ECKey) keyPair.getPublic());
        P256.setCurve((ECKey) keyPair.getPrivate());
        // 鍵ペアはインストールのときに1回だけ作り、秘密鍵はカードの外に出さない
        keyPair.genKeyPair();

        signature = Signature.getInstance(Signature.ALG_ECDSA_SHA_256, false);
        signature.init(keyPair.getPrivate(), Signature.MODE_SIGN);
        signatureBuffer = JCSystem.makeTransientByteArray(MAX_SIGNATURE, JCSystem.CLEAR_ON_DESELECT);
    }

    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new SignatureApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
    }

    public void process(APDU apdu) {
        if (selectingApplet()) {
            return;
        }

        byte[] buf = apdu.getBuffer();
        switch (buf[ISO7816.OFFSET_INS]) {
            case INS_GET_PUBLIC_KEY:
                // 公開鍵（04 + X + Yの65バイト）をAPDUバッファに書いて返す
                short length = ((ECPublicKey) keyPair.getPublic()).getW(buf, (short) 0);
                apdu.setOutgoingAndSend((short) 0, length);
                break;
            case INS_SIGN:
                sign(apdu);
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    private void sign(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        short length = apdu.setIncomingAndReceive();

        // データのSHA-256を計算して署名し、署名の長さを受け取る
        short sigLength = signature.sign(buf, apdu.getOffsetCdata(), length, signatureBuffer, (short) 0);
        Util.arrayCopyNonAtomic(signatureBuffer, (short) 0, buf, (short) 0, sigLength);
        apdu.setOutgoingAndSend((short) 0, sigLength);
    }
}
```

- 鍵ペアは、インストールのときに1回だけ作ります。秘密鍵を返すコマンドはないため、秘密鍵はカードの外に出ません。
- 公開鍵は、`getW`で取り出します。`04`のあとに、点のX座標とY座標が32バイトずつ続く、65バイトの値です。
- 署名は、いったんトランジェント配列に書いてから、APDUバッファにコピーして返します。

:::note[補足：jCardSimでは動かない]

このページのアプレットは、jCardSim 2.2.2では動きません。jCardSim 2.2.2のAPIには`ALG_ECDSA_SHA_256`と`LENGTH_EC_FP_256`がなく、コンパイルできません。値を数字で書いてコンパイルしても、`Signature.getInstance`で`NO_SUCH_ALGORITHM`が投げられました。そのため、このページのサンプルには、jCardSimのテストを入れていません。

:::

## 開発用カードで動かす

開発用カードには、[第4章](../04-first-applet/load-to-card.md)と同じ手順で入れます。AIDは、パッケージを`F0 00 00 00 0A`、アプレットを`F0 00 00 00 0A 00`にしています。このサンプルは2つのファイルでできているため、`javac`には両方を指定します。

```powershell
javac --release 7 -cp "$env:JC_HOME\lib\api_classic-3.0.4.jar" `
  -d target\jc-classes src\main\java\com\example\signature\*.java

& "$env:JC_HOME\bin\converter.bat" -classdir target\jc-classes `
  -applet 0xF0:0x00:0x00:0x00:0x0A:0x00 com.example.signature.SignatureApplet `
  -out CAP -d target\cap -target 3.0.4 `
  com.example.signature 0xF0:0x00:0x00:0x00:0x0A 1.0

java -jar gp.jar -r "Generic Smart Card Reader Interface 0" `
  --key-enc <ENCの鍵> --key-mac <MACの鍵> --key-dek <DEKの鍵> `
  --bs 128 --install target\cap\com\example\signature\javacard\signature.cap
```

別のセキュリティドメインで認証するカードでは、第4章と同じように`--connect`も付けます。

インストールしたら、`send_sign.py`でAPDUを送ります。このスクリプトは、次の順に処理します。

1. INS `10`を送り、カードから公開鍵（65バイト）を受け取る
2. INS `20`で「Hello, Java Card!」という17バイトの文字列を送り、カードの秘密鍵で作った署名を受け取る
3. PCで、1の公開鍵を使って、2の署名が「Hello, Java Card!」の署名かどうかを確かめる
4. データが書き換えられたときに失敗することを見るため、最後の1文字を変えた「Hello, Java Card?」でも、同じ署名を確かめる

署名を確かめるのには、Pythonの`cryptography`を使います。

```powershell
pip install cryptography
python send_sign.py 0
```

```text
>> 00 A4 04 00 06 F0 00 00 00 0A 00 00          ← SELECT
<< 90 00
--- 公開鍵を受け取る ---
>> 00 10 00 00 41                               ← INS 10：公開鍵を求める
<< 04 6C F1 9D 83 92 24 BA BB 11 CF 9E FF CE 6C D5 50 79 B8 EF 61 DB 39 AA 62 F1 42 5C 9A 88 F9 B6 29 51 8B BC 76 1F AE AC 11 80 17 7C A2 29 7D 20 14 96 31 ED E3 76 25 3D 40 D3 0D 12 7F 55 5F EB B0 90 00
--- 署名を受け取る ---
>> 00 20 00 00 11 48 65 6C 6C 6F 2C 20 4A 61 76 61 20 43 61 72 64 21 00 ← INS 20：データに署名させる
<< 61 46
>> 00 C0 00 00 46                               ← GET RESPONSE
<< 30 44 02 20 45 29 D9 3E 7E EA 10 02 77 F1 08 54 F0 B8 2F 35 AD 38 35 C4 B1 80 03 8D 40 09 B9 42 B6 05 E3 B2 02 20 28 13 7E CB DD DC B2 FA 3F 45 29 4D 1B 9A 6A 3A A8 78 F6 3F A6 68 A8 ED 3F 6C E3 CD 93 8B 44 0C 90 00
--- PCで署名を確かめる ---
「Hello, Java Card!」の署名として確かめられました
「Hello, Java Card?」の署名としては確かめられません
```

- INS `10`では、65バイト（`41`）の公開鍵が返りました。先頭が`04`です。
- INS `20`では、「Hello, Java Card!」の17バイトを送りました。返った署名は70バイト（`46`）です。
- 署名は`30 44`で始まります。`30`がDERのまとまり、`44`がその長さ（68バイト）です。そのあとに、`02 20`に続いて`r`の32バイト、`02 20`に続いて`s`の32バイトが入っています。
- PCでは、カードが返した公開鍵で、署名を確かめられました。データの最後の1文字を変えると、同じ署名では確かめられなくなりました。

鍵ペアはインストールのたびに作られるため、公開鍵の値はインストールごとに違います。署名の値も、同じデータに署名するたびに変わります。

## まとめ

- 鍵ペアは`KeyPair`で作る。楕円曲線の鍵では、`genKeyPair`の前に曲線のパラメーターを設定する
- 署名は、`Signature`の`init`で秘密鍵を指定し、`sign`で作る
- 秘密鍵はカードの外に出さず、公開鍵だけを返す。署名は、PCで公開鍵を使って確かめる

## 参考資料

- Oracle: [Java Card API, Classic Edition 3.2](https://docs.oracle.com/en/java/javacard/3.2/jcapi/api_classic/index.html)（`javacard.security.Signature`、`javacard.security.KeyPair`、`javacard.security.ECKey`）
- SECG: [SEC 2: Recommended Elliptic Curve Domain Parameters, Version 2.0](https://www.secg.org/sec2-v2.pdf)（secp256r1）
- [cryptography](https://cryptography.io/)
