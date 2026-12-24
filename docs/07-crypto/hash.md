---
description: "アプレットでハッシュを計算する方法を説明します。Java Card APIのMessageDigestを使って、カードの中でSHA-256を計算し、PCで計算した値と同じになることを確かめます。"
sidebar_position: 2
---

# ハッシュを計算する

:::tip[このページで分かること]

- カードの中でハッシュを計算する方法
- 長いデータのハッシュを、何回かに分けて計算する方法

:::

このページでは、カードの中でデータのハッシュを計算します。計算したハッシュは、PCのPythonで計算した値と比べて、同じになることを確かめます。

## ハッシュとは

**ハッシュ**は、データから決まった長さの値を計算する処理です。計算した値も、ハッシュと呼びます。ハッシュには、次の特徴があります。

- 同じデータからは、いつも同じ値が計算される
- データが1バイトでも違えば、まったく違う値になる
- 計算した値から、元のデータには戻せない

この特徴を使うと、データが書き換えられていないかを確かめられます。また、署名を作るときも、データそのものではなく、データのハッシュに署名します。

## MessageDigest

Java Cardでは、`javacard.security.MessageDigest`クラスでハッシュを計算します。

| メソッド | 処理 |
|---|---|
| `getInstance(アルゴリズム, false)` | アルゴリズムを指定して、インスタンスを作る |
| `doFinal` | データを足して、ハッシュを計算する。計算したあとは、最初の状態に戻る。 |
| `update` | データを足していく。ハッシュはまだ計算しない。 |
| `reset` | 足したデータを捨てて、最初の状態に戻す |

データが1つの配列にそろっているときは、`doFinal`だけで計算します。APDU 1つに入りきらないような長いデータは、`update`で少しずつ足していき、最後に`doFinal`で計算します。

`getInstance`の2つ目の引数は、ほかのアプレットからこのインスタンスを使うかどうかです。このページでは、自分のアプレットの中だけで使うため、`false`にしています。

このページでは、SHA-256（`ALG_SHA_256`）を使います。SHA-256のハッシュは32バイトです。

:::note[筆者のカードで使えたアルゴリズム]

`getInstance`で、Java Card 3.0.4のAPIにある7つのアルゴリズムを試しました。筆者のカードでは、SHA-1、MD5、SHA-224、SHA-256、SHA-384、SHA-512が使えました。RIPEMD-160は使えず、`CryptoException`（`NO_SUCH_ALGORITHM`）が投げられました。jCardSim 2.2.2では、SHA-224が使えませんでした。

:::

## ハッシュを返すアプレット

送ったデータのSHA-256を返すアプレットを作ります。完全なサンプルコードは、[samples/hash-applet](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/hash-applet)に置いてあります。

| INS | 処理 |
|---|---|
| `10` | 送ったデータのハッシュを、1回で計算して返す |
| `20` | 送ったデータを足していく |
| `30` | 送ったデータを足して、それまでに足したデータ全体のハッシュを返す |

```java title="HashApplet.java"
package com.example.hash;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.security.MessageDigest;

public class HashApplet extends Applet {
    private static final byte INS_HASH = (byte) 0x10;    // データのハッシュを1回で計算する
    private static final byte INS_UPDATE = (byte) 0x20;  // データを足していく
    private static final byte INS_FINAL = (byte) 0x30;   // 最後のデータを足して、ハッシュを返す

    private final MessageDigest sha256;

    private HashApplet() {
        // ハッシュを計算するオブジェクトは、インストールのときに1回だけ作る
        sha256 = MessageDigest.getInstance(MessageDigest.ALG_SHA_256, false);
    }

    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new HashApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
    }

    public void process(APDU apdu) {
        if (selectingApplet()) {
            return;
        }

        byte[] buf = apdu.getBuffer();
        switch (buf[ISO7816.OFFSET_INS]) {
            case INS_HASH:
                // 途中まで足したデータがあれば、捨ててから計算する
                sha256.reset();
                sendHash(apdu);
                break;
            case INS_UPDATE:
                short length = apdu.setIncomingAndReceive();
                sha256.update(buf, apdu.getOffsetCdata(), length);
                break;
            case INS_FINAL:
                sendHash(apdu);
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    private void sendHash(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        short length = apdu.setIncomingAndReceive();

        // 受け取ったデータを足してハッシュを計算し、APDUバッファの先頭に書く
        short hashLength = sha256.doFinal(buf, apdu.getOffsetCdata(), length, buf, (short) 0);
        apdu.setOutgoingAndSend((short) 0, hashLength);
    }
}
```

- `doFinal`では、入力と出力に同じAPDUバッファを指定しています。Java Card APIの説明では、入力と出力の配列は重なってもよいとされています。
- INS `10`では、`doFinal`の前に`reset`を呼んでいます。INS `20`で足しかけのデータが残っていても、それを捨ててから計算するためです。

## jCardSimで動かす

[samples/hash-applet](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/hash-applet)には、jCardSimで動かすテストも入れてあります。「abc」のハッシュと、600バイトのデータを200バイトずつ3回に分けて送ったときのハッシュを、Javaの`java.security.MessageDigest`で計算した値と比べます。

```powershell
cd samples/hash-applet
mvn test
```

## 開発用カードで動かす

開発用カードには、[第4章](../04-first-applet/load-to-card.md)と同じ手順で入れます。AIDは、パッケージを`F0 00 00 00 07`、アプレットを`F0 00 00 00 07 00`にしています。

```powershell
javac --release 7 -cp "$env:JC_HOME\lib\api_classic-3.0.4.jar" `
  -d target\jc-classes src\main\java\com\example\hash\HashApplet.java

& "$env:JC_HOME\bin\converter.bat" -classdir target\jc-classes `
  -applet 0xF0:0x00:0x00:0x00:0x07:0x00 com.example.hash.HashApplet `
  -out CAP -d target\cap -target 3.0.4 `
  com.example.hash 0xF0:0x00:0x00:0x00:0x07 1.0

java -jar gp.jar -r "Generic Smart Card Reader Interface 0" `
  --key-enc <ENCの鍵> --key-mac <MACの鍵> --key-dek <DEKの鍵> `
  --bs 128 --install target\cap\com\example\hash\javacard\hash.cap
```

別のセキュリティドメインで認証するカードでは、第4章と同じように`--connect`も付けます。インストールしたら、`send_hash.py`でAPDUを送ります。このスクリプトは、カードが返したハッシュを、Pythonのhashlibで計算した値と比べます。

```powershell
python send_hash.py 0
```

```text
>> 00 A4 04 00 06 F0 00 00 00 07 00 00            ← SELECT
<< 90 00
--- 「abc」のハッシュ ---
>> 00 10 00 00 03 61 62 63 00                     ← INS 10：abcのハッシュを求める
<< 61 20
>> 00 C0 00 00 20                                 ← GET RESPONSE
<< BA 78 16 BF 8F 01 CF EA 41 41 40 DE 5D AE 22 23 B0 03 61 A3 96 17 7A 9C B4 10 FF 61 F2 00 15 AD 90 00
hashlibの値:
   BA 78 16 BF 8F 01 CF EA 41 41 40 DE 5D AE 22 23 B0 03 61 A3 96 17 7A 9C B4 10 FF 61 F2 00 15 AD
一致しました
--- 600バイトのデータのハッシュ ---
>> 00 20 00 00 C8 00 01 02 … C4 C5 C6 C7（205バイト）  ← INS 20：1〜200バイト目を足す
<< 90 00
>> 00 20 00 00 C8 C8 C9 CA … 8C 8D 8E 8F（205バイト）  ← INS 20：201〜400バイト目を足す
<< 90 00
>> 00 30 00 00 C8 90 91 92 … 55 56 57 00（206バイト）  ← INS 30：残りを足してハッシュを求める
<< 61 20
>> 00 C0 00 00 20                                 ← GET RESPONSE
<< E3 C8 40 FB 06 1A D0 28 52 C9 C4 F8 E6 5F 79 6B 4F D6 84 D1 5A 38 E1 98 A5 CA 8F 70 67 B2 D4 8D 90 00
hashlibの値:
   E3 C8 40 FB 06 1A D0 28 52 C9 C4 F8 E6 5F 79 6B 4F D6 84 D1 5A 38 E1 98 A5 CA 8F 70 67 B2 D4 8D
一致しました
```

- 「abc」の文字コードは`61 62 63`です。カードが返した32バイトは、hashlibで計算した値と同じでした。
- 600バイトのデータは、200バイト（`C8`）ずつ3回に分けて送りました。3回目のINS `30`で返ったハッシュも、600バイト全体をhashlibで計算した値と同じでした。

長いAPDUは、先頭の8バイトと最後の4バイトだけを表示しています。

## まとめ

- ハッシュは、`MessageDigest`の`getInstance`でインスタンスを作り、`doFinal`で計算する
- 長いデータは、`update`で少しずつ足し、最後に`doFinal`で計算する
- `doFinal`のあと、インスタンスは最初の状態に戻る

## 参考資料

- Oracle: [Java Card API, Classic Edition 3.2](https://docs.oracle.com/en/java/javacard/3.2/jcapi/api_classic/index.html)（`javacard.security.MessageDigest`）
