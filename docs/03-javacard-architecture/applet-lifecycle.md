---
description: "Java CardのアプレットがJCREからいつ呼び出されるかを、install・select・process・deselectの4つのメソッドで解説します。電源が切れたときの動き、アプレット同士を分けるファイアウォール、トランザクションも扱います。"
sidebar_position: 2
---

# アプレットのライフサイクル

:::tip[このページで分かること]

- アプレットがインストールされてから、APDUを処理するまでの流れ
- install・select・process・deselectの4つのメソッドが呼ばれるタイミング
- アプレット同士のデータを分けるファイアウォール
- 書き込みの途中で電源が切れても、データを壊さないためのトランザクション

:::

[前のページ](./jcvm-and-jcre.md)では、JCREがアプレットを選んだり呼び出したりすると紹介しました。このページでは、JCREがアプレットのどのメソッドを、いつ呼び出すのかを見ていきます。

## JCREが呼び出す4つのメソッド

アプレットは、`javacard.framework.Applet`クラスを継承して作ります。アプレットが自分から動き出すことはなく、JCREが次のメソッドを呼び出したときだけ動きます。

| メソッド | JCREが呼び出すとき |
|---|---|
| `install` | アプレットをインストールしたとき |
| `select` | SELECTでアプレットが選ばれたとき |
| `deselect` | ほかのアプレットが選ばれて、選択が外れるとき |
| `process` | 選ばれているアプレットにAPDUが届いたとき |

アプレットを作る人は、これらのメソッドに処理を書きます。どのメソッドも、カードに届いたAPDUがきっかけで呼び出されます。

このページでは、ポイントカードのアプレットを例にして、それぞれのメソッドを見ていきます。このアプレットは、次の3つの命令を受け付けます。

| INS | 処理 |
|---|---|
| `10` | データの1バイトの数だけ、ポイントを足す |
| `20` | データの1バイトの数だけ、ポイントを使う |
| `30` | ポイントの残高を、2バイトで返す |

## install：インストールのとき

`install`は、アプレットをカードにインストールしたときに、1回だけ呼び出されます。

`install`の仕事は、アプレットのインスタンス（オブジェクト）を作り、`register`メソッドでJCREに登録することです。

```java
public static void install(byte[] bArray, short bOffset, byte bLength) {
    new PointCardApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
}
```

引数の`bArray`には、インストールのときに指定したアプレットのAIDなどが入っています。`bOffset`は、そのデータが始まる位置です。AIDが`F0 00 00 00 01 01`なら、配列には次の順で1バイトずつ入っています。

| 配列の位置 | 値 | 意味 |
|---|---|---|
| `bOffset` | `06` | AIDの長さ（このあとの6バイトがAID） |
| `bOffset + 1` | `F0` | AIDの1バイト目 |
| `bOffset + 2` | `00` | AIDの2バイト目 |
| … | … | … |
| `bOffset + 6` | `01` | AIDの6バイト目 |

`register`には、次の3つを渡しています。`+ 1`は、先頭にある長さの1バイトを飛ばすためのものです。

| 引数 | 意味 |
|---|---|
| `bArray` | AIDが入っている配列 |
| `(short) (bOffset + 1)` | AIDが始まる位置 |
| `bArray[bOffset]` | AIDの長さ |

つまり、「`bArray`の`bOffset + 1`番目から、`bArray[bOffset]`バイト分（ここでは6バイト）をAIDとして登録する」という意味になります。

AIDの後ろにはほかのデータも続きますが、このサイトのアプレットでは使いません。この`register`の書き方は、以降のアプレットでも同じです。

`register`にAIDを渡すと、アプレットはそのAIDで登録されます。リーダーは、このAIDを指定したSELECTで、アプレットを選びます。

`register`を呼ばずに`install`が終わったり、途中で例外が起きたりすると、インストールは失敗します。このとき、`install`の中で書き込んだデータは、JCREが元に戻します。

[前のページ](./jcvm-and-jcre.md#ガベージコレクションを当てにしない)で紹介したとおり、アプレットが使うオブジェクトは、この`install`の中（アプレットのコンストラクタの中）でまとめて作っておきます。

## select・deselect：選ばれたときと外れたとき

インストールが終わっても、アプレットはすぐには動きません。リーダーがそのアプレットのAIDを指定したSELECTを送ると、初めて選ばれた状態になります。

SELECTが届くと、JCREは次の順に処理します。

1. それまで選ばれていたアプレットがあれば、その`deselect`を呼び出す。
2. 新しく選ばれたアプレットの`select`を呼び出す。
3. `select`が`true`を返したら、届いたSELECTのAPDUを`process`に渡す。

`select`には、選ばれたときの準備を書きます。`select`が`false`を返すと、アプレットは選ばれず、選択に失敗したことを表すステータスワードがリーダーに返されます。

`deselect`には、ほかのアプレットに切り替わる前の後片付けを書きます。

### 書かずに省略できる

`select`と`deselect`は、どちらも省略できます。省略したときは、`Applet`クラスに最初から入っているメソッドが呼び出されます。

| メソッド | 省略したときの動き |
|---|---|
| `select` | `true`を返し、アプレットが選ばれる |
| `deselect` | 何もしない |

ポイントカードには、選ばれたときの準備も、後片付けもありません。そのため、コード例は省略します。

## process：APDUが届いたとき

アプレットが選ばれたあとは、届いたAPDUがすべて、そのアプレットの`process`に渡されます。アプレットは、`process`の中でCLAやINSを見て、何をするかを決めます。

アプレットを選んだSELECTのAPDUも、`process`に渡されます。そのため、アプレットはSELECTへの応答として、データを返すこともできます。[SELECTを送ってみる](../02-apdu/send-select.md#応答データ)で、カードマネージャーが応答データ（FCI）を返したのは、このしくみによるものです。

`process`が終わったときにリーダーへ返されるステータスワードは、終わり方によって決まります。

| `process`の終わり方 | 返されるステータスワード |
|---|---|
| 普通に終わった | `90 00` |
| `ISOException`を投げた | 例外に指定したステータスワード |
| それ以外の例外が起きた | `6F 00` |

`90 00`は、アプレットが自分で返さなくても、JCREが付け足します。エラーを返したいときは、`ISOException`にステータスワードを指定して投げます。

ポイントカードの`process`は、次のようになります。残高は、クラスの中で宣言した変数（フィールド）の`balance`に入れています。

```java
private short balance;

public void process(APDU apdu) {
    if (selectingApplet()) {
        return;
    }

    byte[] buf = apdu.getBuffer();
    switch (buf[ISO7816.OFFSET_INS]) {
    case INS_ADD:
        addPoints(apdu);
        return;
    case INS_USE:
        usePoints(apdu);
        return;
    case INS_BALANCE:
        buf[0] = (byte) (balance >> 8);
        buf[1] = (byte) balance;
        apdu.setOutgoingAndSend((short) 0, (short) 2);
        return;
    default:
        ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
    }
}
```

- `selectingApplet()`は、届いたAPDUがこのアプレットを選んだSELECTのときに`true`を返します。ポイントカードは、SELECTには何も返さずに終わるため、`90 00`だけが返されます。
- `apdu.getBuffer()`で、届いたAPDUが入った配列を受け取ります。`ISO7816.OFFSET_INS`は、配列の中でINSがある位置です。
- INSが`30`のときは、配列の先頭2バイトに残高を書き、`setOutgoingAndSend`で応答データとして返します。`>> 8`や`(byte)`の意味は、[前のページ](./jcvm-and-jcre.md#byteとshortの計算)で説明しています。
- 対応していないINSが届いたときは、`ISO7816.SW_INS_NOT_SUPPORTED`（`6D 00`）を指定して`ISOException`を投げます。

ポイントを使う`usePoints`では、残高が足りないときに`ISOException`を投げます。

```java
private void usePoints(APDU apdu) {
    short points = readPoints(apdu);
    if (points > balance) {
        ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
    }
    balance -= points;
}
```

`readPoints`は、データの1バイトを読み出して、0〜255の数として返すメソッドです。ポイントを足す`addPoints`も、同じように作ります。

jCardSimで、このアプレットにAPDUを送った結果は次のとおりです。`>>`は送ったコマンド、`<<`は返ってきた応答です。アプレットのAIDは`F0 00 00 00 01 01`にしています。

```text
>> 00 A4 04 00 06 F0 00 00 00 01 01    アプレットを選ぶ
<< 90 00                               成功
>> 00 10 00 00 01 64                   100ポイント足す
<< 90 00                               成功
>> 00 20 00 00 01 1E                   30ポイント使う
<< 90 00                               成功
>> 00 30 00 00 02                      残高を見る
<< 00 46 90 00                         残高は00 46（70ポイント）、成功
>> 00 20 00 00 01 C8                   200ポイント使う
<< 69 85                               エラー（残高が足りない）
>> 00 77 00 00                         対応していないINSを送る
<< 6D 00                               エラー（INSに対応していない）
```

`90 00`は、成功を表すステータスワードです。残高より多いポイントを使おうとすると、`usePoints`で`ISOException`に指定した`69 85`が返されます。

完全なサンプルコードは、[samples/point-card](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/point-card)に置いてあります。

## 電源が切れたとき

[第1章](../01-smartcard-world/what-is-smartcard.md#電池を持たない)で見たとおり、カードは処理の途中でも電源が切れることがあります。接触型のカードならリーダーから抜いたとき、非接触型のカードならリーダーから離したときです。電源が切れたあと、次に電源が入ったり、カードがリセットされたりすると、JCREは次のように処理します。

- トランジェント配列の中身を0に戻す。
- 途中だったトランザクション（後で説明します）を取り消す。
- 選ばれていたアプレットの選択を外す。このとき、`deselect`は呼び出されない。

`deselect`が呼ばれないまま選択が外れることがあるため、アプレットは、後片付けを`deselect`だけに頼らないように作ります。

## ファイアウォール

1枚のカードには、複数のアプレットが入ります。たとえば、ある会社の決済のアプレットと、別の会社のポイントのアプレットが、同じカードに入ることがあります。このとき、片方のアプレットが、もう片方の鍵や残高を読み書きできては困ります。

そこでJCREは、アプレットごとにオブジェクトの持ち主を記録し、ほかのアプレットのオブジェクトへの読み書きを止めます。この仕組みを**ファイアウォール**と呼びます。

- オブジェクトは、それを作ったアプレットのものになる。
- ほかのアプレットのオブジェクトを読み書きしようとすると、`SecurityException`が起きる。
- この確認は、プログラムを実行するたびにJCVMが行う。

ファイアウォールで分けられる単位は、正確にはアプレットではなくCAPファイルです。同じCAPファイルに入っているアプレット同士は、互いのオブジェクトを読み書きできます。

アプレット同士でデータをやりとりしたいときのために、決められた窓口（Shareableインターフェース）を通してだけ呼び出しを許す仕組みもあります。

## トランザクション

[第1章](../01-smartcard-world/what-is-smartcard.md#電池を持たない)で見たとおり、カードは書き込みの途中でも電源が切れることがあります。たとえば、残高を減らしてから利用履歴を書く処理の途中で電源が切れると、残高だけが減って履歴が残らない、ということが起こりえます。

Java Cardでは、1つのフィールドや配列の1つの要素に書き込んでいる途中で電源が切れても、中途半端な値にはなりません。値は、書き込む前か書き込んだ後のどちらかになります。

複数の書き込みを、すべて行うか、まったく行わないかのどちらかにしたいときは、**トランザクション**を使います。

| メソッド | 処理 |
|---|---|
| `JCSystem.beginTransaction()` | トランザクションを始める |
| `JCSystem.commitTransaction()` | それまでの書き込みを確定する |
| `JCSystem.abortTransaction()` | それまでの書き込みを取り消す |

`beginTransaction`から`commitTransaction`までの間に電源が切れると、次に電源が入ったときに、JCREがその間の書き込みをすべて元の値に戻します。

残高を減らしてから履歴を書く処理を、トランザクションで囲んだ例で、3つの場合を比べます。

![トランザクションの3つの場合。1：beginTransactionのあと、残高を減らし、履歴を書き、commitTransactionまで進むと、両方が確定し、残高は減って履歴が残る。2：beginTransactionのあと、残高を減らしたところで電源が切れると、次に電源が入ったときにJCREが元に戻し、残高は元のまま、履歴はない。3：beginTransactionのあと、残高を減らしてからabortTransactionを呼ぶと、すぐにJCREが元に戻し、残高は元のまま、履歴はない](/img/ch03/transaction.svg)

トランザクションを使うときは、次の点に気をつけます。

- 戻されるのは、永続オブジェクトへの書き込みだけで、トランジェント配列への書き込みは戻されない。
- トランザクションの中で書き込める量には、カードごとに上限がある。
- トランザクションの中で、もう1つトランザクションを始めることはできない。
- `commitTransaction`を呼ばずに`process`などのメソッドが終わると、JCREがトランザクションを取り消す。

## まとめ

- アプレットは自分からは動かず、JCREが`install`・`select`・`process`・`deselect`を呼び出したときだけ動く。
- `install`はインストールのときに1回だけ呼ばれ、アプレットを作ってAIDで登録する。
- SELECTで選ばれると`select`が呼ばれ、そのあとに届いたAPDUはすべて`process`に渡される。
- `process`が普通に終わると、JCREが`90 00`を付け足す。エラーは`ISOException`で返す。
- ファイアウォールが、ほかのアプレットのオブジェクトへの読み書きを止める。
- 複数の書き込みをまとめて確定したいときは、トランザクションを使う。

次の章では、実際にアプレットを書いて、シミュレータで動かします。

## 参考資料

- Oracle: [Java Card Platform Runtime Environment Specification, Classic Edition, Version 3.2](https://docs.oracle.com/en/java/javacard/3.2/jc-re-spec/)（3 Java Card Applet Lifetime、6.1 Applet Firewall、7 Transactions and Atomicity）
- Oracle: [Java Card API, Classic Edition 3.2](https://docs.oracle.com/en/java/javacard/3.2/jcapi/api_classic/index.html)
