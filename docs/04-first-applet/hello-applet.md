---
description: "Java CardでHello Worldアプレットを書き、シミュレータのjCardSimで動かします。Mavenでプロジェクトを作り、テストコードからアプレットをインストールしてAPDUを送り、応答データを読みます。"
sidebar_position: 1
---

# Hello Worldアプレット

:::tip[このページで分かること]

- Java CardのアプレットをMavenのプロジェクトとして作る方法
- シミュレータのjCardSimで、アプレットをインストールしてAPDUを送る方法
- アプレットが返した応答データの読み方

:::

このページでは、INSが`01`のAPDUを受け取ると「Hello, World!」を返すアプレットを書きます。書いたアプレットは、実カードではなく、PCの上のシミュレータで動かします。

## 用意するもの

- **[JDK（Java Development Kit）](https://www.oracle.com/jp/java/technologies/downloads/)**: Javaのプログラムをコンパイルして動かすためのツール
- **[Maven](https://maven.apache.org/)**: Javaのプログラムをビルドし、必要なライブラリをインターネットから取ってくるツール

このページの手順は、次の環境で確かめています。

| ツール | バージョン |
|---|---|
| OS | Windows 11 |
| JDK | Oracle JDK 23.0.1、Eclipse Temurin 21.0.5、Amazon Corretto 17.0.13 |
| Maven | 3.9.9 |

JDKとMavenを入れたら、ターミナルで次の2つのコマンドを実行し、バージョンが表示されることを確かめます。

```powershell
java -version
mvn -v
```

### jCardSim

アプレットを動かすシミュレータには、**jCardSim**を使います。jCardSimは、PCの上でJCREの動きを再現するオープンソースのシミュレータです。[前のページ](../03-javacard-architecture/applet-lifecycle.md)で紹介した`install`や`process`も、jCardSimが呼び出します。

jCardSimは、Mavenが自動で取ってくるため、自分で入れる必要はありません。このページでは、Maven Centralで公開されているjCardSim 2.2.2を使います。

## プロジェクトの構成

プロジェクトは、次の3つのファイルでできています。完全なサンプルコードは、[samples/hello-applet](https://github.com/Hoshikawa-Lab/javacard-book/tree/main/samples/hello-applet)に置いてあります。

```text
hello-applet/
├── pom.xml
└── src/
    ├── main/java/com/example/hello/HelloApplet.java
    └── test/java/com/example/hello/HelloAppletTest.java
```

| ファイル | 中身 |
|---|---|
| `pom.xml` | Mavenの設定 |
| `HelloApplet.java` | アプレット |
| `HelloAppletTest.java` | jCardSimでアプレットを動かすテスト |

## pom.xml

`pom.xml`には、使うライブラリを書きます。

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <groupId>com.example</groupId>
  <artifactId>hello-applet</artifactId>
  <version>1.0</version>
  <properties>
    <maven.compiler.release>8</maven.compiler.release>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
  </properties>
  <dependencies>
    <dependency><groupId>com.licel</groupId><artifactId>jcardsim</artifactId><version>2.2.2</version></dependency>
    <dependency><groupId>junit</groupId><artifactId>junit</artifactId><version>4.13.2</version><scope>test</scope></dependency>
  </dependencies>
</project>
```

- `jcardsim`には、シミュレータのほかに、`javacard.framework`などのJava CardのAPIも入っています。そのため、アプレットのコンパイルにも使えます。
- `junit`は、テストを書いて動かすためのライブラリです。

## アプレットを書く

アプレットのコードは、次のとおりです。

```java
package com.example.hello;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.framework.Util;

public class HelloApplet extends Applet {
    private static final byte INS_HELLO = (byte) 0x01;
    private static final byte[] HELLO = {
        'H', 'e', 'l', 'l', 'o', ',', ' ', 'W', 'o', 'r', 'l', 'd', '!'
    };

    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new HelloApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
    }

    public void process(APDU apdu) {
        if (selectingApplet()) {
            return;
        }

        byte[] buf = apdu.getBuffer();
        if (buf[ISO7816.OFFSET_INS] != INS_HELLO) {
            ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }

        short length = (short) HELLO.length;
        Util.arrayCopyNonAtomic(HELLO, (short) 0, buf, (short) 0, length);
        apdu.setOutgoingAndSend((short) 0, length);
    }
}
```

- `HELLO`は、返す文字を並べた`byte`の配列です。Java Cardでは`String`を使えないため、文字列は`byte`の配列で持ちます。`'H'`のように書いた文字は、コンパイルのときに1バイトの数（`'H'`なら`0x48`）になります。
- `install`は、アプレットのインスタンスを作り、`register`でJCREに登録します。
- `select`と`deselect`は、することがないため省略しています。
- `apdu.getBuffer()`で受け取る`buf`は、APDUのコピーではなく、APDUが入っている配列そのものです。応答データも、この配列に書いて送ります。
- `process`は、INSが`01`でなければ`6D 00`を返します。`01`のときは、`Util.arrayCopyNonAtomic`で`HELLO`の中身を`buf`にコピーし、`setOutgoingAndSend`で応答データとして返します。

## テストからAPDUを送る

アプレットを動かすテストのコードは、次のとおりです。jCardSimの`Simulator`クラスを使って、アプレットをインストールし、APDUを送ります。

```java
package com.example.hello;

import static org.junit.Assert.assertEquals;

import com.licel.jcardsim.base.Simulator;
import javacard.framework.AID;
import org.junit.Test;

public class HelloAppletTest {
    private static final byte[] AID_BYTES = {(byte) 0xF0, 0x00, 0x00, 0x00, 0x01, 0x00};

    @Test
    public void hello() {
        Simulator sim = new Simulator();

        // アプレットをインストールする
        AID aid = new AID(AID_BYTES, (short) 0, (byte) AID_BYTES.length);
        byte[] params = new byte[AID_BYTES.length + 1];
        params[0] = (byte) AID_BYTES.length;
        System.arraycopy(AID_BYTES, 0, params, 1, AID_BYTES.length);
        sim.installApplet(aid, HelloApplet.class, params, (short) 0, (byte) params.length);

        // アプレットを選ぶ
        byte[] selectResponse = sim.selectAppletWithResult(aid);
        System.out.println("SELECT  << " + hex(selectResponse));
        assertEquals("90 00", hex(selectResponse));

        // INS 01 を送る
        byte[] command = {0x00, 0x01, 0x00, 0x00, 0x00};
        byte[] response = sim.transmitCommand(command);
        System.out.println(">> " + hex(command));
        System.out.println("<< " + hex(response));
        System.out.println(new String(response, 0, response.length - 2));
        assertEquals("48 65 6C 6C 6F 2C 20 57 6F 72 6C 64 21 90 00", hex(response));
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(String.format("%02X", b));
        }
        return sb.toString();
    }
}
```

テストはPCの上で動く普通のJavaのプログラムなので、`String`も使えます。

- `installApplet`で、アプレットをAID`F0 00 00 00 01 00`でインストールします。`params`には、AIDの長さとAIDを並べて渡します。この値が、アプレットの`install`の`bArray`に入ります。
- `selectAppletWithResult`で、アプレットを選びます。返り値はSELECTへの応答です。
- `transmitCommand`で、APDUを送ります。送るAPDUは`00 01 00 00 00`です。INSが`01`、最後の`00`は、応答データを最大256バイトまで受け取る指定（Le）です。
- `assertEquals`で、応答が期待どおりかを確かめます。違っていると、テストが失敗します。

## 動かす

ターミナルでプロジェクトのフォルダに移動し、`mvn test`を実行します。

```powershell
cd samples/hello-applet
mvn test
```

初めて実行するときは、MavenがjCardSimなどのライブラリを取ってくるため、少し時間がかかります。成功すると、次のように表示されます（一部を抜き出しています）。

```text
SELECT  << 90 00
>> 00 01 00 00 00
<< 48 65 6C 6C 6F 2C 20 57 6F 72 6C 64 21 90 00
Hello, World!
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
...
[INFO] BUILD SUCCESS
```

応答の`48 65 6C 6C 6F 2C 20 57 6F 72 6C 64 21`が、アプレットが返した応答データです。1バイトずつ文字に直すと「Hello, World!」になります。最後の`90 00`は、成功を表すステータスワードです。

JDK 21以降では、「ソース値8は廃止されていて」という警告も表示されます。`BUILD SUCCESS`と表示されていれば、この警告は気にしなくてかまいません。

## まとめ

- jCardSimを使うと、実カードがなくても、PCの上でアプレットを動かせる。
- jCardSimには、Java CardのAPIも入っているため、Mavenの設定に1行足すだけでアプレットを書き始められる。
- テストから`installApplet`でインストールし、`selectAppletWithResult`で選び、`transmitCommand`でAPDUを送る。

## 参考資料

- [jCardSim（GitHub）](https://github.com/licel/jcardsim)
- Oracle: [Java Card API, Classic Edition 3.2](https://docs.oracle.com/en/java/javacard/3.2/jcapi/api_classic/index.html)
