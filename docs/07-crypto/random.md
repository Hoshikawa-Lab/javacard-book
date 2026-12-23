---
description: "アプレットで乱数を作る方法を説明します。Java Card APIのRandomDataを使って、カードの中で乱数を作り、jCardSimと開発用カードで確かめます。"
sidebar_position: 1
---

# 乱数を作る

:::tip[このページで分かること]

- カードの中で乱数を作る方法
- 乱数の種類と、どれを使うか

:::

この章では、アプレットの中で暗号の処理をします。最初のページでは、暗号の処理でいちばん土台になる乱数を、カードの中で作ります。

## 乱数が要る場面

[セキュアチャネルと鍵](../05-globalplatform/secure-channel.md#認証の流れ)では、カードがカードチャレンジという乱数を作り、リプレイ攻撃を防いでいました。ほかにも、鍵を作るときや、暗号化のたびに変える値を作るときに、乱数を使います。

乱数が予測できると、こうした仕組みは役に立ちません。前に使った値と同じ値が出るなら、リプレイ攻撃を防げないためです。そのため、暗号に使う乱数は、予測できないものでなければなりません。

## RandomData

Java Cardでは、`javacard.security.RandomData`クラスで乱数を作ります。

```java
RandomData random = RandomData.getInstance(RandomData.ALG_SECURE_RANDOM);
random.generateData(buf, (short) 0, (short) 16);
```

- `getInstance`で、乱数のアルゴリズムを指定してインスタンスを作ります。
- `generateData`で、配列の指定した位置に、指定した長さの乱数を書きます。

開発用カードに入れるCAPファイルを作るときに使っている、Java Card 3.0.4のAPIには、次の2つのアルゴリズムがあります。

| 定数 | Java Card APIの説明 |
|---|---|
| `ALG_PSEUDO_RANDOM` | 汎用の疑似乱数 |
| `ALG_SECURE_RANDOM` | 暗号に使える安全な乱数 |

暗号に使う乱数には、`ALG_SECURE_RANDOM`を使います。

Java Card 3.0.5からは、`ALG_TRNG`や`ALG_KEYGENERATION`などのアルゴリズムと、`generateData`に代わる`nextBytes`が加わりました。この2つは3.0.4のAPIにないため、このページでは使いません。

### 疑似乱数は同じ値を返すことがある

筆者のカードで、`getInstance`で作ったばかりのインスタンスに、8バイトの乱数を何回か求めました。`ALG_PSEUDO_RANDOM`では、インスタンスを作り直すたびに、同じ値が返りました。`ALG_SECURE_RANDOM`では、毎回違う値が返りました。

Java Card APIの説明では、`ALG_PSEUDO_RANDOM`の安全性は実装によって違うとされています。筆者のカードでは、インストールのたびに同じ乱数の並びになってしまうため、暗号には使えません。

## 乱数を返すアプレット

P1で指定した長さの乱数を返すアプレットを作ります。完全なサンプルコードは、[samples/random-applet](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/random-applet)に置いてあります。

```java title="RandomApplet.java"
package com.example.random;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.security.RandomData;

public class RandomApplet extends Applet {
    private static final byte INS_RANDOM = (byte) 0x10;

    private final RandomData random;

    private RandomApplet() {
        // 乱数を作るオブジェクトは、インストールのときに1回だけ作る
        random = RandomData.getInstance(RandomData.ALG_SECURE_RANDOM);
    }

    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new RandomApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
    }

    public void process(APDU apdu) {
        if (selectingApplet()) {
            return;
        }

        byte[] buf = apdu.getBuffer();
        switch (buf[ISO7816.OFFSET_INS]) {
            case INS_RANDOM:
                sendRandom(apdu);
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    private void sendRandom(APDU apdu) {
        byte[] buf = apdu.getBuffer();

        // 返す乱数の長さは、P1で受け取る（1〜255バイト）
        short length = (short) (buf[ISO7816.OFFSET_P1] & 0xFF);
        // 長さが0だとgenerateDataで例外が起きて6F 00になるため、先に確かめる
        if (length == 0) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }

        // APDUバッファに乱数を書いて、そのまま返す
        random.generateData(buf, (short) 0, length);
        apdu.setOutgoing();
        apdu.setOutgoingLength(length);
        apdu.sendBytes((short) 0, length);
    }
}
```

- `RandomData`のインスタンスは、コンストラクターで1回だけ作ります。[第3章](../03-javacard-architecture/jcvm-and-jcre.md#ガベージコレクションを当てにしない)で説明したとおり、`process`の中で毎回作ると、使わなくなったインスタンスがメモリに残り続けることがあるためです。
- 返す長さは、P1で受け取ります。0のときは、`generateData`が例外を投げて`6F 00`になるため、先に確かめて`6A 86`を返します。

## jCardSimで動かす

[samples/random-applet](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/random-applet)には、jCardSimで動かすテストも入れてあります。16バイトの乱数を2回求めて、違う値が返ることを確かめます。

```powershell
cd samples/random-applet
mvn test
```

:::note[補足：jCardSimの乱数は毎回同じ]

jCardSim 2.2.2では、テストを動かすたびに、1回目に返る乱数が同じ値になりました。`ALG_SECURE_RANDOM`でも同じです。同じインスタンスに2回求めると、1回目と2回目は違う値になります。

:::

## 開発用カードで動かす

開発用カードには、[第4章](../04-first-applet/load-to-card.md)と同じ手順で入れます。AIDは、パッケージを`F0 00 00 00 06`、アプレットを`F0 00 00 00 06 00`にしています。

```powershell
javac --release 7 -cp "$env:JC_HOME\lib\api_classic-3.0.4.jar" `
  -d target\jc-classes src\main\java\com\example\random\RandomApplet.java

& "$env:JC_HOME\bin\converter.bat" -classdir target\jc-classes `
  -applet 0xF0:0x00:0x00:0x00:0x06:0x00 com.example.random.RandomApplet `
  -out CAP -d target\cap -target 3.0.4 `
  com.example.random 0xF0:0x00:0x00:0x00:0x06 1.0

java -jar gp.jar -r "Generic Smart Card Reader Interface 0" `
  --key-enc <ENCの鍵> --key-mac <MACの鍵> --key-dek <DEKの鍵> `
  --bs 128 --install target\cap\com\example\random\javacard\random.cap
```

別のセキュリティドメインで認証するカードでは、第4章と同じように`--connect`も付けます。インストールしたら、`send_random.py`でAPDUを送ります。

```powershell
python send_random.py 0
```

```text
>> 00 A4 04 00 06 F0 00 00 00 06 00 00  ← SELECT
<< 90 00
>> 00 10 10 00 10                       ← 16バイトの乱数を求める
<< D9 8A 4E 40 E1 4A 22 58 49 52 7E BA 15 9F 14 07 90 00
>> 00 10 10 00 10                       ← 16バイトの乱数を求める
<< 22 06 A6 B8 C7 AC AF 75 01 A6 F6 18 3A A5 90 F2 90 00
```

P1とLeの両方に、16バイトを表す`10`を入れています。

応答の`<<`の行のうち、最後の`90 00`を除いた16バイトが乱数です。1回目は`D9 8A 4E 40 …`、2回目は`22 06 A6 B8 …`で、同じコマンドを送っても違う値が返りました。

## まとめ

- 乱数は、`RandomData`の`getInstance`でインスタンスを作り、`generateData`で作る
- 暗号に使う乱数には、`ALG_SECURE_RANDOM`を使う
- `RandomData`のインスタンスは、インストールのときに1回だけ作る

## 参考資料

- Oracle: [Java Card API, Classic Edition 3.2](https://docs.oracle.com/en/java/javacard/3.2/jcapi/api_classic/index.html)（`javacard.security.RandomData`）
