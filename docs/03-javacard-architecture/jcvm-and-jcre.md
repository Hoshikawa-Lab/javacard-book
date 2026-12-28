---
description: "Java Cardの仮想マシン（JCVM）と実行環境（JCRE）の役割、JavaのソースコードがCAPファイルになってカードに載るまでの流れ、普通のJavaとの違い（使える型やクラス、電源を切っても残るオブジェクト）を解説します。"
sidebar_position: 1
---

# JCVMとJCRE

:::tip[このページで分かること]

- JCVMとJCREの役割
- Javaのソースコードが、CAPファイルになってカードに載るまでの流れ
- 普通のJavaとの違い（使える型やクラス、オブジェクトの寿命）

:::

[第1章](../01-smartcard-world/what-is-smartcard.md#カードosとjava-card)では、Java Cardを使うカードが、アプレット・Java Card API・Java Card実行環境・カードOSの層でできていることを紹介しました。この章では、アプレットを動かしている実行環境の中身を見ていきます。

## JCVMとJCREの役割

**JCVM**（Java Card Virtual Machine）は、アプレットのプログラムを実行する仮想マシンです。普通のJavaのJVMにあたります。

**JCRE**（Java Card Runtime Environment）は、JCVMに、Java Card APIのクラスと、カードの上でアプレットを動かすためのサービスを加えた全体を指します。第1章の表では、Java Card APIと実行環境を別の層として書きましたが、仕様ではAPIのクラスもJCREに含まれます。

JCREが受け持つ主な仕事は、次のとおりです。

- 仮想マシンの起動と停止
- アプレットのインストールと削除
- 届いたAPDUに応じて、アプレットを選んだり呼び出したりすること
- オブジェクトの保存と、トランザクション（複数の書き込みを、すべて行うか、まったく行わないかのどちらかにする仕組み）
- アプレット同士が互いのデータに勝手にアクセスできないようにする、ファイアウォール

アプレットが呼び出される流れや、ファイアウォール、トランザクションは、[次のページ](./applet-lifecycle.md)で扱います。

これらの仕組みは、Oracleが公開している3つの仕様で決められています。このサイトでは、執筆時点で最新のバージョン3.2（Classic Edition）を元にしています。

| 仕様 | 内容 |
|---|---|
| Virtual Machine Specification | JCVMが扱う言語の範囲、命令、CAPファイルの形式 |
| Runtime Environment Specification | JCREの動き |
| Application Programming Interface | Java Card APIのクラス |

## ソースコードからカードに載るまで

アプレットは、普通のJavaと同じようにソースコードを書くところから始まります。ただし、できたクラスファイルをそのままカードに載せるのではなく、カード向けの形式に変換してから送ります。

![アプレットがカードに載るまでの流れ。PCで、ソースコード（.java）をjavacでクラスファイル（.class）にし、エクスポートファイル（.exp）とともにコンバーターに渡してCAPファイル（.cap）を作る。インストールツールがCAPファイルをAPDUでカードに送り、カードの中のインストーラーが受け取ったプログラムをJCVMが実行する](/img/ch03/build-and-install.svg)

1. Javaのソースコードを書き、普通のJavaコンパイラ（`javac`）でクラスファイルにする。
2. **コンバーター**（Java Card Converter）で、クラスファイルを**CAPファイル**に変換する。
3. PCのインストールツールが、CAPファイルをAPDUに分けてカードへ送る。
4. カードの中のインストーラーがCAPファイルを受け取り、アプレットを動かせる状態にする。

JCVMは、CAPファイルを自分で読み込まず、インストーラーがカードに書き込んだプログラムを実行するだけです。仕様では、このように役割を分けることで、JCVMとインストーラーの両方を小さく保てるとしています。

### CAPファイル

CAPファイル（Converted APplet）は、アプレットやライブラリのクラスを、カード向けの形にまとめたファイルです。普通のJavaでいうクラスファイルにあたり、どのJava Cardでも同じCAPファイルを使えます。

CAPファイルの中身はJARファイルです。`javacard`という名前のディレクトリの中に、Header、Class、Methodといった**コンポーネント**が、それぞれ1つのファイルとして入っています。

コンバーターには、クラスファイルのほかに**エクスポートファイル**も渡します。エクスポートファイルには、アプレットが使うほかのパッケージ（Java Card APIなど）の名前と、リンクするための情報が入っています。

### パッケージとアプレットの名前

普通のJavaでは、パッケージやクラスを`com.example.hello`のような文字列の名前で区別します。Java Cardでは文字列（`String`）を使えないため、パッケージやアプレットを、[第1章](../01-smartcard-world/cards-around-you.md#カードの中のアプリケーション)で紹介したAID（`A0 00 00 01 51 00 00 00`のようなバイト列）で区別します。

## 普通のJavaとの違い

Java Cardでは、カードの小さなCPUとメモリで動かすために、Javaの機能の一部だけを使えます。

### 使えない型

| 型 | Java Cardでの扱い |
|---|---|
| `boolean`、`byte`、`short` | 使える |
| `int` | 仕様ではオプション。カードによっては使えない。 |
| `long`、`float`、`double`、`char` | 使えない |
| 1次元の配列 | 使える |
| 2次元以上の配列 | 使えない |

そのため、計算には主に`byte`と`short`を、配列の添字には`short`を使います。

### `byte`と`short`の計算

`int`を使わずに`byte`と`short`で計算するため、アプレットのコードには、普通のJavaではあまり見ない書き方が出てきます。よく出てくるのは次の3つです。

#### `(short)`や`(byte)`を付ける

Javaでは、`byte`や`short`どうしを計算しても、結果は`int`になります。`0`のような数も`int`として扱われます。そのため、`short`の変数に入れたり、`short`を受け取るメソッドに渡したりするときは、`(short)`を付けて型を変えます。

```java
short next = (short) (offset + 1);        // 計算した結果をshortに戻す
apdu.setOutgoingAndSend((short) 0, (short) 2);  // 0と2をshortとして渡す
```

`balance += points`のような書き方では、自動で元の型に戻されるため、`(short)`は要りません。

#### `& 0xFF`で0〜255の数にする

`byte`は、-128から127までの数を表す型です。カードに届いた`C8`は200のつもりでも、`byte`のまま計算に使うと-56になります。`& 0xFF`を付けると、0から255までの数として読めます。

```java
byte b = (byte) 0xC8;
short wrong = b;                  // -56
short right = (short) (b & 0xFF); // 200
```

#### `>> 8`で2バイトに分ける

APDUのデータは1バイトずつ並べるため、2バイトの`short`は、上の1バイトと下の1バイトに分けて書きます。`>> 8`は、値を8ビット（1バイト）分だけ右にずらして、上の1バイトを取り出す書き方です。

```java
short balance = 300;              // 16進数では01 2C
buf[0] = (byte) (balance >> 8);   // 上の1バイト：01
buf[1] = (byte) balance;          // 下の1バイト：2C
```

Java Card APIの`Util.setShort(buf, (short) 0, balance)`でも、同じように書き込めます。

### 使えないクラス

`java.lang`などのJavaの標準クラスは、ほとんど使えません。`Object`と`Throwable`（例外の親クラス）は使えますが、メソッドの多くは省かれています。

| 使えないクラス | 代わりになるもの |
|---|---|
| `String` | `byte`の配列 |
| `Integer`、`Boolean`などのラッパークラス | なし |
| `System` | `javacard.framework.JCSystem` |
| `Thread` | なし |

### 使えない機能

- スレッド（`synchronized`も使えない）
- 実行中にクラスを読み込むこと（動的クラスロード）
- `finalize()`による後始末
- `clone()`によるオブジェクトの複製
- `enum`、拡張for文、可変長引数、`assert`
- リフレクション（実行時にクラスの情報を調べること）

キーワードでは、`native`、`strictfp`、`synchronized`、`enum`、`transient`、`assert`、`volatile`が使えません。

### ガベージコレクションを当てにしない

普通のJavaでは、使わなくなったオブジェクトは**ガベージコレクション**で自動的に消され、そのメモリはまた使えるようになります。

Java Cardでも、`new`でオブジェクトを作ることはできます。しかし、仕様ではガベージコレクションは必須ではないため、カードによっては、使わなくなったオブジェクトがメモリに残り続けます。

そのため、アプレットでは、必要なオブジェクトをインストールのときにまとめて作り、APDUを処理するたびに`new`しないように書きます。

### オブジェクトは電源を切っても残る

普通のJavaでは、プログラムを終了すると、作ったオブジェクトはすべて消えます。

Java Cardでは、仮想マシンの寿命はカードの寿命と同じです。[第1章](../01-smartcard-world/what-is-smartcard.md)で見たとおり、カードはリーダーから電力を受けている間しか動きません。それでも、カードを抜くと仮想マシンは一時的に止まるだけで、次に電源が入ると前のオブジェクトをそのまま使って動き始めます。

これは、アプレットが作ったオブジェクトが、不揮発メモリ（EEPROMやフラッシュメモリ）に保存されるからです。こうしたオブジェクトを**永続オブジェクト**と呼びます。アプレットのフィールドに入れたオブジェクトは、永続オブジェクトになります。

一方で、暗号の計算の途中のデータのように、カードの外に残したくない一時的なデータもあります。こうしたデータには、**トランジェント配列**を使います。トランジェント配列は`JCSystem.makeTransientByteArray()`などで作り、中身はRAMに置かれて、不揮発メモリには書き込まれません。

トランジェント配列の中身がいつまで残るかは、作るときに次のどちらかで指定します。期間が過ぎると、中身は0に戻されます。

| 指定 | 中身が残る期間 |
|---|---|
| `CLEAR_ON_RESET` | カードがリセットされるまで |
| `CLEAR_ON_DESELECT` | アプレットの選択が外れるまで |

0に戻るのは中身だけで、配列そのものと長さは残ります。また、RAMへの書き込みは不揮発メモリより速いため、何度も書き換えるデータもトランジェント配列に置きます。

## まとめ

- JCVMは、アプレットのプログラムを実行する仮想マシン。JCREは、JCVMとJava Card API、アプレットを動かすためのサービスを合わせた全体。
- アプレットは、`javac`でクラスファイルにしたあと、コンバーターでCAPファイルに変換してからカードに送る。
- Java Cardでは、`long`・`float`・`double`・`char`、`String`、スレッドなどは使えない。
- ガベージコレクションは当てにできないため、オブジェクトはインストールのときにまとめて作る。
- アプレットのオブジェクトは不揮発メモリに保存され、電源を切っても残る。一時的なデータは、RAMに置かれるトランジェント配列に入れる。

次のページでは、JCREがアプレットをインストールし、APDUに応じて呼び出す流れを見ていきます。

## 参考資料

- Oracle: [Java Card Platform Virtual Machine Specification, Classic Edition, Version 3.2](https://docs.oracle.com/en/java/javacard/3.2/jc-vm-spec/)（1.2 The Java Card Virtual Machine、2.2 Java Card Platform Language Subset、4.1 Java Card Platform File Formats）
- Oracle: [Java Card Platform Runtime Environment Specification, Classic Edition, Version 3.2](https://docs.oracle.com/en/java/javacard/3.2/jc-re-spec/)（1 Introduction、2 Lifetime of the Java Card Virtual Machine、5.1 Transient Objects）
- Oracle: [Java Card API, Classic Edition 3.2](https://docs.oracle.com/en/java/javacard/3.2/jcapi/api_classic/index.html)
