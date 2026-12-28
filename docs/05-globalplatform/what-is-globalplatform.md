---
description: "GlobalPlatformは、カードにアプレットを入れたり消したりする手順をそろえるための仕様です。セキュリティドメインの役割と、パッケージとアプレットの状態を、GlobalPlatformProの出力を見ながら説明します。"
sidebar_position: 1
---

# GlobalPlatformとは

:::tip[このページで分かること]

- GlobalPlatformが決めていること
- セキュリティドメインの役割
- アプレットがカードに入るまでの流れと、GlobalPlatformProの一覧に出てくる状態の読み方

:::

[前の章](../04-first-applet/load-to-card.md)では、GlobalPlatformProでHello Worldアプレットをカードに入れました。このとき、GlobalPlatformProはカードの鍵で認証してから、CAPファイルを送っていました。この章では、その裏で使われている**GlobalPlatform**のしくみを説明します。

## GlobalPlatformが決めていること

Java Cardの仕様は、アプレットの書き方と、カードの中でアプレットが動くしくみを決めています。ところが、アプレットをカードに入れるときに送るAPDUは決めていません。JCREの仕様書には、インストーラーのAPDUは決めておらず、JCREを作るメーカーが自由に選べると書かれています。

このままでは、カードのメーカーごとに、アプレットを入れる手順が違ってしまいます。この手順をそろえているのがGlobalPlatformです。GlobalPlatformは、カードの中身を管理するコマンドと、管理してよい相手を確かめる方法を決めています。GlobalPlatformに対応したカードなら、メーカーが違っても、同じコマンドでアプレットを入れたり消したりできます。

## セキュリティドメイン

カードの中で、アプレットの出し入れを受け付けるのは**セキュリティドメイン**です。セキュリティドメインは、カードの外にいる管理者の代わりをするアプレットで、管理者と同じ鍵を持っています。カードの外から、この鍵でセキュリティドメインに認証すると、カードの中身を変えられます。

セキュリティドメインには、主に次の2種類があります。

| 種類 | 何の代わりをするか | 数 |
|---|---|---|
| ISD（Issuer Security Domain） | カードの発行者 | どのカードにも1つある |
| SSD（Supplementary Security Domain） | アプリの提供者など | なくてもよい。複数あってもよい。 |

ISDのAIDは、仕様書で`A0 00 00 01 51 00 00 00`と決められています。[第2章](../02-apdu/send-select.md)でSELECTを送ったカードマネージャーは、このISDです。日本語では、発行者セキュリティドメインと呼びます。古い版の仕様書では、ISDなどをまとめてカードマネージャーと呼んでいました。今でもISDのことを、カードマネージャーと呼ぶことがあります。

### 権限

セキュリティドメインに何ができるかは、**権限**（privilege）で決まります。たとえば、Authorized Managementという権限を持つセキュリティドメインは、アプレットを読み込んで、インストールできます。

筆者のカードでは、アプレットを入れる権限を持っているのはISDではなくSSDでした。そのため、[前の章](../04-first-applet/load-to-card.md#カードにインストールする)では`--connect`でSSDを選んでから認証しました。GlobalPlatformProの一覧では、SSDは次のように表示されます。

```text
DOM: <SSDのAID> (PERSONALIZED)
     Privs:    SecurityDomain, TrustedPath, AuthorizedManagement
```

`DOM`はセキュリティドメイン、`Privs`は権限の一覧です。

## アプレットが入るまで

GlobalPlatformでは、Java Cardとは違う言葉で、カードの中身を呼びます。

| Java Card | GlobalPlatform |
|---|---|
| カードに送るCAPファイル | Load File |
| カードに入ったパッケージ | Executable Load File |
| パッケージの中のアプレットのクラス | Executable Module |
| アプレットのインスタンス | Application |

アプレットは、次の2つの手順でカードに入ります。

1. **読み込み**: CAPファイルをカードに送る。カードには、パッケージ（Executable Load File）が残る
2. **インストール**: パッケージの中のアプレットのクラスから、インスタンス（Application）を作る

![アプレットがカードに入るまで。1の読み込みでは、PCのGlobalPlatformProが、INSTALL [for load]とLOADでhello.capをカードに送り、カードにパッケージ（F0 00 00 00 01、LOADED）ができる。パッケージにはアプレットのクラスが入っている。2のインストールでは、INSTALL [for install and make selectable]を送ると、アプレットのクラスからインスタンス（F0 00 00 00 01 00、SELECTABLE）が作られる](/img/ch05/load-and-install.svg)

前の章でGlobalPlatformProが送ったAPDUを見ると、この2つの手順が分かります。

| 送ったAPDU | コマンド | すること |
|---|---|---|
| `84 E6 02 00 …` | INSTALL [for load] | これから読み込むことをカードに伝える |
| `84 E8 …`（何回か） | LOAD | CAPファイルを分けて送る |
| `84 E6 0C 00 …` | INSTALL [for install and make selectable] | インスタンスを作り、選べる状態にする |

INSTALLは、P1の値で何をするかが変わります。P1が`02`なら読み込みの準備、`0C`ならインストールと、選べる状態にすることの両方です。

アプレットを消すときは、DELETE（INSが`E4`）を送ります。

## カードの中身の一覧を読む

GlobalPlatformProに`-l`を付けて実行すると、カードに入っているパッケージとアプレットの一覧が表示されます。前の章でHello Worldアプレットを入れたあとの一覧を、もう一度見てみます。

```text
APP: F00000000100 (SELECTABLE)

PKG: F000000001 (LOADED)
     Applet:   F00000000100
```

`APP`はアプレットのインスタンス、`PKG`はパッケージです。かっこの中は、それぞれの状態です。GlobalPlatformでは、次の状態が決められています。

| 状態 | 何の状態か | 意味 |
|---|---|---|
| LOADED | パッケージ | カードに読み込まれている |
| INSTALLED | アプレット | インストールされたが、まだ選べない |
| SELECTABLE | アプレット | SELECTで選べて、コマンドを受け取れる |
| LOCKED | アプレット | 選べないように止められている |
| PERSONALIZED | セキュリティドメイン | 使うための鍵やデータがそろっている |

Hello Worldアプレットは、INSTALL [for install and make selectable]でインストールしたため、すぐにSELECTABLEになっています。

## まとめ

- Java Cardの仕様は、アプレットを入れるAPDUを決めていない。その手順をそろえているのがGlobalPlatform。
- アプレットの出し入れは、セキュリティドメインに認証してから行う。何ができるかは、セキュリティドメインの権限で決まる。
- アプレットは、読み込み（LOAD）とインストール（INSTALL）の2つの手順でカードに入る。

## 参考資料

- GlobalPlatform: [Card Specification v2.4](https://globalplatform.org/specs-library/card-specification-v2-3-1/)（3.1 Security Domains、5 Life Cycle Models、11.5 INSTALL Command、Appendix H）
- Oracle: Runtime Environment Specification, Java Card Platform, Version 3.2, Classic Edition（11.1.3 Installer APDUs）
- [GlobalPlatformPro（GitHub）](https://github.com/martinpaljak/GlobalPlatformPro)
