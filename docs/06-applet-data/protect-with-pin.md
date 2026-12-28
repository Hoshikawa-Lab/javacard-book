---
description: "アプレットの処理をPINで守る方法を説明します。ポイントカードに、PINを照合するまでポイントを使えないしくみを足し、OwnerPINの使い方と試行回数の扱いを、jCardSimと開発用カードで確かめます。"
sidebar_position: 3
---

# PINで守る

:::tip[このページで分かること]

- アプレットで、PINを照合する方法
- PINを間違えられる回数と、使い切ったときの動き
- 照合した状態が、いつ取り消されるか

:::

ここまでのポイントカードは、カードを持っている人なら誰でもポイントを使えました。このページでは、**PIN**（暗証番号）を照合するまで、ポイントを使えないようにします。

:::warning

このページでVERIFYを送る相手は、自分で開発用カードに入れたアプレットだけです。[はじめに](../intro.md#暗証番号を試さない)で書いたとおり、マイナンバーカードやクレジットカードなど、普段使っているカードにはVERIFYを送らないでください。

:::

## PINを照合するまで使えないようにする

PINで守ったポイントカードは、次のコマンドを受け付けます。

| INS | 処理 | PINの照合 |
|---|---|---|
| `10` | ポイントを足す | いらない |
| `20` | PINを照合する（VERIFY） | − |
| `30` | 残高を読む | いらない |
| `40` | ポイントを使う | いる |

PINの照合には、[APDUの構造](../02-apdu/apdu-structure.md#ins)で紹介したVERIFYと同じINS`20`を使います。これまでのポイントカードでは、ポイントを使うコマンドが`20`だったため、`40`に変えました。

コードは次のとおりです。完全なサンプルコードは、[samples/point-card-pin](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/point-card-pin)に置いてあります。

```java title="PointCardApplet.java"
package com.example.pointcard;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.framework.OwnerPIN;
import javacard.framework.Util;

public class PointCardApplet extends Applet {
    private static final byte INS_ADD = (byte) 0x10;
    private static final byte INS_VERIFY = (byte) 0x20;  // ISO 7816-4のVERIFYと同じINS
    private static final byte INS_BALANCE = (byte) 0x30;
    private static final byte INS_USE = (byte) 0x40;     // VERIFYと重ならないように、20から40に変えた
    private static final short MAX_BALANCE = 10000;

    private static final byte PIN_TRY_LIMIT = 3;  // PINを間違えられる回数
    private static final byte PIN_MAX_SIZE = 8;   // PINの最大の長さ（バイト）
    // サンプルなので、PINの初期値をコードに書いている（「1234」）
    private static final byte[] DEFAULT_PIN = {0x31, 0x32, 0x33, 0x34};

    // Java Card 3.0.4のAPIには定数がないため、自分で決める（認証方法がブロックされている）
    private static final short SW_PIN_BLOCKED = (short) 0x6983;

    private final OwnerPIN pin;
    private short balance;

    private PointCardApplet() {
        pin = new OwnerPIN(PIN_TRY_LIMIT, PIN_MAX_SIZE);
        pin.update(DEFAULT_PIN, (short) 0, (byte) DEFAULT_PIN.length);
    }

    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new PointCardApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
    }

    public void deselect() {
        // 選択が外れたら、照合した状態を取り消す
        pin.reset();
    }

    public void process(APDU apdu) {
        if (selectingApplet()) {
            return;
        }

        byte[] buf = apdu.getBuffer();
        switch (buf[ISO7816.OFFSET_INS]) {
            case INS_ADD:
                addPoints(apdu);
                break;
            case INS_VERIFY:
                verify(apdu);
                break;
            case INS_BALANCE:
                Util.setShort(buf, (short) 0, balance);
                apdu.setOutgoingAndSend((short) 0, (short) 2);
                break;
            case INS_USE:
                usePoints(apdu);
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    private void verify(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        short length = apdu.setIncomingAndReceive();

        // 間違えられる回数を使い切っていたら、照合しない
        if (pin.getTriesRemaining() == 0) {
            ISOException.throwIt(SW_PIN_BLOCKED);
        }
        // 合っていれば照合済みになり、回数が3に戻る。違っていれば回数が1つ減る
        if (!pin.check(buf, apdu.getOffsetCdata(), (byte) length)) {
            // 63 CX（Xは残りの回数）を返す
            ISOException.throwIt((short) (0x63C0 | pin.getTriesRemaining()));
        }
    }

    private void addPoints(APDU apdu) {
        short points = readPoints(apdu);
        if (points > (short) (MAX_BALANCE - balance)) {
            ISOException.throwIt(ISO7816.SW_WRONG_DATA);
        }
        balance += points;
    }

    private void usePoints(APDU apdu) {
        // PINを照合していなければ、ポイントを使えない
        if (!pin.isValidated()) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }
        short points = readPoints(apdu);
        if (points > balance) {
            ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
        }
        balance -= points;
    }

    private short readPoints(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        if (apdu.setIncomingAndReceive() != 1) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }
        return (short) (buf[ISO7816.OFFSET_CDATA] & 0xFF);
    }
}
```

## OwnerPIN

PINの照合には、Java Card APIの`OwnerPIN`クラスを使います。`OwnerPIN`は、PINの値と、間違えられる残りの回数と、照合済みかどうかを持っています。

| メソッド | 処理 |
|---|---|
| `new OwnerPIN(tryLimit, maxPINSize)` | 間違えられる回数と、PINの最大の長さを決めて作る |
| `update` | PINの値を設定する。残りの回数は`tryLimit`に戻る。 |
| `check` | PINを照合する。合っていれば照合済みになり、残りの回数が`tryLimit`に戻る。違っていれば、残りの回数が1つ減る。 |
| `isValidated` | 照合済みかどうかを返す |
| `getTriesRemaining` | 残りの回数を返す |
| `reset` | 照合済みの状態を取り消す |

コードでは、次のように使っています。

- コンストラクターで、間違えられる回数を3回、PINの最大の長さを8バイトにして`OwnerPIN`を作り、`update`でPINを「1234」にしています。
- `verify`では、送られたデータを`check`に渡します。違っていたときは、`63 CX`を返します。`X`は残りの回数です。`0x63C0 | 残りの回数`と書くと、`63 C0`の最後の桁に残りの回数が入ります。
- `usePoints`では、`isValidated`が`false`なら`69 82`を返し、ポイントを使わせません。
- `readPoints`の`& 0xFF`は、受け取った1バイトを0〜255の数として読むためのものです（[第3章](../03-javacard-architecture/jcvm-and-jcre.md#byteとshortの計算)）。

PINの初期値をコードに書いているのは、サンプルだからです。実際のカードでは、カードを発行するときに、カードごとに違うPINを設定します。

## 間違えられる回数

`check`でPINを間違えるたびに、残りの回数が1つ減ります。0になると、PINはブロックされます。ブロックされたPINは、正しい値を送っても照合できません。

このアプレットでは、残りの回数が0のときは`check`を呼ばずに`69 83`を返します。Java Card 3.2のAPIには、`69 83`を表す定数`ISO7816.SW_AUTHENTICATION_METHOD_BLOCKED`があります。開発用カードに入れるCAPファイルを作るときに使っている、Java Card 3.0.4のAPIにはないため、`SW_PIN_BLOCKED`として自分で決めています。

## 照合した状態が取り消されるとき

照合済みの状態は、カードのリセットか`reset`の呼び出しで取り消されます。

このアプレットでは、`deselect`で`reset`を呼んでいます。そのため、ほかのアプレットが選ばれたときや、同じアプレットが選び直されたときにも、照合済みの状態が取り消されます。

## jCardSimで動かす

[samples/point-card-pin](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/point-card-pin)には、jCardSimで動かすテストも入れてあります。

```powershell
cd samples/point-card-pin
mvn test
```

テストでは、次の4つを確かめています。結果は、次の節の開発用カードと同じでした。

- PINを照合する前はポイントを使えず、照合したあとは使える
- PINを間違えると`63 C2`、`63 C1`が返り、正しいPINを照合すると回数が戻る
- アプレットを選び直すと、照合済みの状態が取り消される
- 3回間違えると、正しいPINを送っても`69 83`が返る

## 開発用カードで動かす

開発用カードには、[第4章](../04-first-applet/load-to-card.md)と同じ手順で入れます。AIDは、パッケージを`F0 00 00 00 04`、アプレットを`F0 00 00 00 04 00`にしています。

```powershell
javac --release 7 -cp "$env:JC_HOME\lib\api_classic-3.0.4.jar" `
  -d target\jc-classes src\main\java\com\example\pointcard\PointCardApplet.java

& "$env:JC_HOME\bin\converter.bat" -classdir target\jc-classes `
  -applet 0xF0:0x00:0x00:0x00:0x04:0x00 com.example.pointcard.PointCardApplet `
  -out CAP -d target\cap -target 3.0.4 `
  com.example.pointcard 0xF0:0x00:0x00:0x00:0x04 1.0

java -jar gp.jar -r "Generic Smart Card Reader Interface 0" `
  --key-enc <ENCの鍵> --key-mac <MACの鍵> --key-dek <DEKの鍵> `
  --bs 128 --install target\cap\com\example\pointcard\javacard\pointcard.cap
```

別のセキュリティドメインで認証するカードでは、第4章と同じように`--connect`も付けます。インストールしたら、`send_pin.py`でAPDUを送ります。

```powershell
python send_pin.py 0
```

```text
>> 00 A4 04 00 06 F0 00 00 00 04 00 00 ← SELECT
<< 90 00
>> 00 10 00 00 01 64              ← 100ポイントを足す
<< 90 00
--- PINを照合する前と後 ---
>> 00 40 00 00 01 1E              ← 30ポイントを使う
<< 69 82
>> 00 20 00 00 04 31 32 33 34     ← PIN 1234を照合する
<< 90 00
>> 00 40 00 00 01 1E              ← 30ポイントを使う
<< 90 00
--- PINを間違える ---
>> 00 20 00 00 04 30 30 30 30     ← PIN 0000を照合する
<< 63 C2
>> 00 20 00 00 04 30 30 30 30     ← PIN 0000を照合する
<< 63 C1
>> 00 20 00 00 04 31 32 33 34     ← PIN 1234を照合する
<< 90 00
--- 選び直す ---
>> 00 A4 04 00 06 F0 00 00 00 04 00 00 ← SELECT
<< 90 00
>> 00 40 00 00 01 1E              ← 30ポイントを使う
<< 69 82
```

- PINを照合する前は、ポイントを使うと`69 82`（セキュリティの条件を満たしていない）が返りました。
- PINを2回間違えたあとに正しいPINを照合すると、`90 00`が返りました。このとき、残りの回数は3回に戻っています。
- アプレットを選び直すと、`deselect`で照合済みの状態が取り消され、また`69 82`が返りました。

カードをリセットしたあとも、同じように`69 82`が返ることを確かめました。

`--block`を付けると、最後にPINを3回間違えます。

```powershell
python send_pin.py 0 --block
```

```text
--- 回数を使い切る ---
>> 00 20 00 00 04 30 30 30 30     ← PIN 0000を照合する
<< 63 C2
>> 00 20 00 00 04 30 30 30 30     ← PIN 0000を照合する
<< 63 C1
>> 00 20 00 00 04 30 30 30 30     ← PIN 0000を照合する
<< 63 C0
>> 00 20 00 00 04 31 32 33 34     ← PIN 1234を照合する
<< 69 83
```

3回目の`63 C0`で、PINがブロックされました。そのあとは、正しいPINを送っても`69 83`が返ります。カードをリセットしても、ブロックは解除されませんでした。

このアプレットには、ブロックを解除するコマンドがありません。元に戻すには、GlobalPlatformProでアプレットを削除して、入れ直します。

## まとめ

- PINの照合には、`OwnerPIN`を使う
- `check`でPINを間違えるたびに残りの回数が減り、0になるとPINがブロックされる
- PINで守りたい処理では、`isValidated`で照合済みかを確かめる
- 照合済みの状態は、カードのリセットで取り消される。選び直したときにも取り消したいときは、`deselect`で`reset`を呼ぶ

## 参考資料

- Oracle: [Java Card API, Classic Edition 3.2](https://docs.oracle.com/en/java/javacard/3.2/jcapi/api_classic/index.html)（`OwnerPIN`、`ISO7816`）
