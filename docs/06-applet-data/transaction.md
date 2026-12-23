---
description: "トランザクションを使うと、途中で失敗しても書き込みが元に戻ることを、ポイントカードのアプレットで確かめます。トランザクションを使わないときとの違いを、開発用カードで比べます。"
sidebar_position: 2
---

# トランザクションを試す

:::tip[このページで分かること]

- トランザクションの途中で失敗したときに、書き込みが元に戻ること
- トランザクションを使わないと、どうなるか

:::

[第3章](../03-javacard-architecture/applet-lifecycle.md#トランザクション)では、トランザクションの途中で失敗すると、それまでの書き込みが元に戻ると説明しました。このページでは、第3章のポイントカードを使って、本当に元に戻るかを開発用カードで確かめます。

## 利用履歴を足したポイントカード

第3章のポイントカードは、残高を1つ持っているだけでした。このページでは、ポイントを使った回数（利用履歴）も持たせます。ポイントを使うときは、次の2つを書き込みます。

1. 残高を減らす
2. 使った回数を1つ増やす

この2つは、両方書き込まれるか、どちらも書き込まれないかのどちらかでないと困ります。残高だけが減って回数が増えていないと、どこでポイントを使ったのか分からなくなるためです。

コードは次のとおりです。完全なサンプルコードは、[samples/point-card-transaction](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/point-card-transaction)に置いてあります。

```java title="PointCardApplet.java"
package com.example.pointcard;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.framework.JCSystem;
import javacard.framework.Util;

public class PointCardApplet extends Applet {
    private static final byte INS_ADD = (byte) 0x10;
    private static final byte INS_USE = (byte) 0x20;
    private static final byte INS_BALANCE = (byte) 0x30;
    private static final short MAX_BALANCE = 10000;

    // usePointsの動きを、P1とP2で切り替える（試すためだけのもの）
    private static final byte P1_FAIL = (byte) 0x01;            // 途中でわざと失敗する
    private static final byte P2_NO_TRANSACTION = (byte) 0x01;  // トランザクションを使わない

    private short balance;   // 残高
    private short useCount;  // ポイントを使った回数（利用履歴）

    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new PointCardApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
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
            case INS_USE:
                usePoints(apdu);
                break;
            case INS_BALANCE:
                // 残高と、使った回数を2バイトずつ返す
                Util.setShort(buf, (short) 0, balance);
                Util.setShort(buf, (short) 2, useCount);
                apdu.setOutgoingAndSend((short) 0, (short) 4);
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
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
        byte[] buf = apdu.getBuffer();
        boolean fail = buf[ISO7816.OFFSET_P1] == P1_FAIL;
        boolean useTransaction = buf[ISO7816.OFFSET_P2] != P2_NO_TRANSACTION;

        short points = readPoints(apdu);
        if (points > balance) {
            ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
        }

        if (useTransaction) {
            JCSystem.beginTransaction();
        }

        balance -= points;   // 1つ目の書き込み：残高を減らす

        if (fail) {
            // 1つ目と2つ目の書き込みの間で、わざと失敗する
            ISOException.throwIt(ISO7816.SW_UNKNOWN);
        }

        useCount++;          // 2つ目の書き込み：利用履歴を増やす

        if (useTransaction) {
            JCSystem.commitTransaction();
        }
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

第3章のポイントカードから、次の点を変えています。

- `useCount`（使った回数）を足しました。INS `30`では、残高と使った回数を2バイトずつ返します。
- `usePoints`で、残高を減らしたあとに`useCount`を増やします。
- 試すために、`usePoints`の動きをP1とP2で切り替えられるようにしました。

| P1 | P2 | 動き |
|---|---|---|
| `00` | `00` | トランザクションを使い、最後まで書き込む |
| `01` | `00` | トランザクションを使い、残高を減らしたあとで失敗する |
| `01` | `01` | トランザクションを使わずに、残高を減らしたあとで失敗する |

失敗は、`ISOException`で`6F 00`を投げて起こします。実際のアプレットでは、P1やP2でわざと失敗させることはしません。ここでは、途中で失敗したときの動きを見るためだけに入れています。

## 開発用カードで動かす

開発用カードには、[第4章](../04-first-applet/load-to-card.md)と同じ手順で入れます。AIDは、パッケージを`F0 00 00 00 03`、アプレットを`F0 00 00 00 03 00`にしています。

```powershell
javac --release 7 -cp "$env:JC_HOME\lib\api_classic-3.0.4.jar" `
  -d target\jc-classes src\main\java\com\example\pointcard\PointCardApplet.java

& "$env:JC_HOME\bin\converter.bat" -classdir target\jc-classes `
  -applet 0xF0:0x00:0x00:0x00:0x03:0x00 com.example.pointcard.PointCardApplet `
  -out CAP -d target\cap -target 3.0.4 `
  com.example.pointcard 0xF0:0x00:0x00:0x00:0x03 1.0

java -jar gp.jar -r "Generic Smart Card Reader Interface 0" `
  --key-enc <ENCの鍵> --key-mac <MACの鍵> --key-dek <DEKの鍵> `
  --bs 128 --install target\cap\com\example\pointcard\javacard\pointcard.cap
```

別のセキュリティドメインで認証するカードでは、第4章と同じように`--connect`も付けます。インストールしたら、`send_transaction.py`でAPDUを送ります。このスクリプトは、100ポイントを足したあと、トランザクションを使わないときと使うときの順に、途中で失敗する`usePoints`を送ります。

```powershell
python send_transaction.py 0
```

```text
>> 00 A4 04 00 06 F0 00 00 00 03 00 00 ← SELECT
<< 90 00
>> 00 10 00 00 01 64        ← 100ポイントを足す
<< 90 00
>> 00 30 00 00 04           ← 残高と使った回数を読む
<< 00 64 00 00 90 00
残高: 100 ポイント、使った回数: 0 回
--- トランザクションを使わない ---
>> 00 20 01 01 01 1E        ← 30ポイントを使う（途中で失敗する）
<< 6F 00
>> 00 30 00 00 04           ← 残高と使った回数を読む
<< 00 46 00 00 90 00
残高: 70 ポイント、使った回数: 0 回
--- トランザクションを使う ---
>> 00 20 01 00 01 1E        ← 30ポイントを使う（途中で失敗する）
<< 6F 00
>> 00 30 00 00 04           ← 残高と使った回数を読む
<< 00 46 00 00 90 00
残高: 70 ポイント、使った回数: 0 回
```

- トランザクションを使わないときは、残高が100から70に減りました。使った回数は0のままです。残高を減らした書き込みだけが残っています。
- トランザクションを使うときは、残高が70のままでした。残高を減らした書き込みが、元に戻されています。

`usePoints`の中では、`abortTransaction`を呼んでいません。JCREの仕様では、トランザクションの途中で`process`から例外が出ると、JCREがトランザクションを取り消すと決められています。今回の`ISOException`もこれに当たるため、JCREが書き込みを元に戻しました。応答のステータスワードは、`ISOException`に指定した`6F 00`です。

:::note[補足：jCardSimでは元に戻らない]

同じことをjCardSim 2.2.2で試すと、トランザクションを使っても、残高は100から70に減ったままでした。`abortTransaction`を呼んだときと、`commitTransaction`を呼ばずに`process`が終わったときも、書き込みは元に戻りませんでした。jCardSim 2.2.2は、トランザクションで書き込みを元に戻す動きを再現していません。

そのため、[samples/point-card-transaction](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/point-card-transaction)のjCardSimのテストには、トランザクションを使わないときと、失敗しないときだけを入れています。

:::

## トランザクションで元に戻らないもの

[第3章](../03-javacard-architecture/applet-lifecycle.md#トランザクション)で説明したとおり、トランジェント配列への書き込みは、トランザクションで元に戻りません。

もう1つ、`Util.arrayCopyNonAtomic`と`Util.arrayFillNonAtomic`にも注意が必要です。この2つのメソッドで書き込んだ配列は、トランザクションが取り消されたときに、元に戻るとは限りません。JCREの仕様でも、取り消したあとの中身は決められていません。筆者のカードでは、コピーした値がそのまま残りました。

そのため、トランザクションの中で永続オブジェクトの配列にコピーするときは、`Util.arrayCopy`を使います。

## まとめ

- トランザクションの途中で`process`から例外が出ると、JCREがトランザクションを取り消し、書き込みを元に戻す
- トランザクションを使わないと、例外が出る前の書き込みだけが残る
- トランザクションの中で配列をコピーするときは、`arrayCopyNonAtomic`ではなく`arrayCopy`を使う

## 参考資料

- Oracle: [Java Card Platform Runtime Environment Specification, Classic Edition, Version 3.2](https://docs.oracle.com/en/java/javacard/3.2/jc-re-spec/)（3.3 process Method、7.1 Atomicity、7.5 Tear or Reset Transaction Failure、7.6 Aborting a Transaction）
- Oracle: [Java Card API, Classic Edition 3.2](https://docs.oracle.com/en/java/javacard/3.2/jcapi/api_classic/index.html)（`JCSystem`、`Util`）
