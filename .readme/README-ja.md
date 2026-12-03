<!--suppress HtmlDeprecatedAttribute, HttpUrlsUsage -->

<div align="center">
  <p>
    <img src="https://s1.imagehub.cc/images/2023/03/07/af8ed087c9d354b9ab6142aae7bbafb6.png" alt="autojs6-banner_800×224" border="0" width="704" />
  </p>

  <p>アクセシビリティサービスをサポートする Android プラットフォーム用の JavaScript 自動化ツール</p>

  <p>
    <a href="https://github.com/SuperMonster003/AutoJs6/releases"><img alt="GitHub release (latest by date)" src="https://img.shields.io/github/v/release/SuperMonster003/AutoJs6?label=Release"/></a>
    <a href="https://github.com/SuperMonster003/AutoJs6/issues"><img alt="GitHub closed issues" src="https://img.shields.io/github/issues/SuperMonster003/AutoJs6?color=A24232&label=Issues"/></a>
    <a href="https://github.com/SuperMonster003/AutoJs6/commit/99a1d8490fac5b6d55f6f183db59ad833a2064ed"><img alt="Created" src="https://img.shields.io/date/1636632233?color=2e7d32&label=Created"/></a>
    <br>
    <a href="https://developer.android.com/studio/archive"><img alt="Android Studio" src="https://img.shields.io/badge/Android%20Studio-2023.3+-B64FC8"/></a>
    <a href="https://www.jetbrains.com/idea/download/other.html"><img alt="IntelliJ IDEA" src="https://img.shields.io/badge/IntelliJ%20IDEA-2023.3+-EE4677"/></a>
    <br>
    <a href="https://github.com/mozilla/rhino"><img alt="Rhino" src="https://img.shields.io/badge/Rhino-2.0.0--SNAPSHOT-795548"/></a>
    <a href="https://www.jetbrains.com/?from=AutoJs6"><img alt="JetBrains supporter" src="https://img.shields.io/badge/Supporter-JetBrains-AA2786"/></a>
    <a href="https://github.com/SuperMonster003/AutoJs6/blob/master/LICENSE"><img alt="GitHub License" src="https://img.shields.io/github/license/SuperMonster003/AutoJs6?color=534BAE&label=License"/></a>
  </p>
</div>

******

### 言語

******

現在の README.md ファイルは以下の言語に対応しています:

 - [简体中文 [zh-Hans]](https://github.com/SuperMonster003/AutoJs6/blob/master/.readme/README-zh-Hans.md)
 - [繁體中文 (香港) [zh-Hant-HK]](https://github.com/SuperMonster003/AutoJs6/blob/master/.readme/README-zh-Hant-HK.md)
 - [繁體中文 (台灣) [zh-Hant-TW]](https://github.com/SuperMonster003/AutoJs6/blob/master/.readme/README-zh-Hant-TW.md)
 - [English [en]](https://github.com/SuperMonster003/AutoJs6/blob/master/.readme/README-en.md)
 - [Français [fr]](https://github.com/SuperMonster003/AutoJs6/blob/master/.readme/README-fr.md)
 - [Español [es]](https://github.com/SuperMonster003/AutoJs6/blob/master/.readme/README-es.md)
 - 日本語 [ja] # 現在
 - [한국어 [ko]](https://github.com/SuperMonster003/AutoJs6/blob/master/.readme/README-ko.md)
 - [Русский [ru]](https://github.com/SuperMonster003/AutoJs6/blob/master/.readme/README-ru.md)
 - [العربية [ar]](https://github.com/SuperMonster003/AutoJs6/blob/master/.readme/README-ar.md)

******

### 紹介

******

[Auto.js](https://github.com/hyb1996/Auto.js) は Android プラットフォーム用の [アクセシビリティサービス](https://developer.android.com/guide/topics/ui/accessibility/service?hl=zh-cn) をサポートする JavaScript 自動化ツールです.

Auto.js は [hyb1996](https://github.com/hyb1996) によって `2017/01/27` に初めてリリースされ, `2020/03/13` にメンテナンスを停止しました. 最終バージョンの名前は `4.1.1 Alpha2` で, ビルドバージョンは `461` です.

AutoJs6 は `2021/12/01` に Auto.js 最終プロジェクトを基に二次開発され, 引き続きオープンソースとして無料で提供されています.

AutoJs6 は `2026/12/02` にメンテナンスの永久終了を発表しました ([#603](https://github.com/SuperMonster003/AutoJs6/issues/603)). 最終バージョンの名前は `6.8.1` です. ソースコード, ドキュメント, 過去の議論は GitHub に残り, リポジトリは `2027/01/20` 前後に読み取り専用としてアーカイブされます. ドメイン autojs6.com は `2027/03/23` の期限切れ後は本プロジェクトのものではなくなり, 旧バージョン内のオンラインドキュメントと短縮リンクはその時点で無効になるため, GitHub 上のアドレスを使用してください (ドキュメント: [supermonster003.github.io/AutoJs6-Documentation](https://supermonster003.github.io/AutoJs6-Documentation/)). MPL-2.0 ライセンスが認める範囲で, 本プロジェクトを自由にフォークしてください.

以下の表には, Auto.js に関連するプロジェクトの一部が記載されています:

| <span style="word-break:keep-all;white-space:nowrap">プロジェクト</span> | <span style="word-break:keep-all;white-space:nowrap">アプリ名</span> | <span style="word-break:keep-all;white-space:nowrap">主要開発者</span> | <span style="word-break:keep-all;white-space:nowrap">作成日</span> | <span style="word-break:keep-all;white-space:nowrap">最終アクティブ</span> | <span style="word-break:keep-all;white-space:nowrap">アクティブメンテナンス期間 (年)</span> |
|:------:|:------:|:------:|:------:|:------:|:------:|
| <span style="word-break:keep-all;white-space:nowrap">[AutoJs6](https://github.com/SuperMonster003/AutoJs6)</span> | <span style="word-break:keep-all;white-space:nowrap">[AutoJs6](https://github.com/SuperMonster003/AutoJs6/blob/a8ce1b9acb541e9736c33134be3194c3148a15a3/common/src/main/res/values/strings.xml#L27)</span> | <span style="word-break:keep-all;white-space:nowrap">[SuperMonster003](https://github.com/SuperMonster003)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2021/12/01`](https://github.com/SuperMonster003/AutoJs6/commit/99a1d8490fac5b6d55f6f183db59ad833a2064ed)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2026/11/21`](https://github.com/SuperMonster003/AutoJs6/releases/tag/v6.8.1)</span> | <span style="word-break:keep-all;white-space:nowrap">4.98</span> |
| <span style="word-break:keep-all;white-space:nowrap">[AutoX](https://github.com/aiselp/AutoX)</span> | <span style="white-space:pre">[Autox.js&#160;v7](https://github.com/aiselp/AutoX/blob/484491fd5fe12b8203d0b09c181eb0f471c0ea9f/app/build.gradle.kts#L124)</span> | <span style="word-break:keep-all;white-space:nowrap">[aiselp](https://github.com/aiselp)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2024/04/21`](https://github.com/aiselp/AutoX/commit/c76e80b0d049947b0f3ac49ada2d16d0b10c2800)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2026/10/09`](https://github.com/aiselp/AutoX/commit/54d2638fec07c0bd79663e286e8e426a6e28511e)</span> | <span style="word-break:keep-all;white-space:nowrap">2.47</span> |
| <span style="word-break:keep-all;white-space:nowrap">[Autoxjs_v6_ozobi](https://github.com/ozobiozobi/Autoxjs_v6_ozobi)</span> | <span style="white-space:pre">[Autox.js&#160;v6_ozobi](https://github.com/ozobiozobi/Autoxjs_v6_ozobi/blob/a651d02246e09cfbbfa87e6eaccf900fab/app/build.gradle.kts#L143)</span> | <span style="word-break:keep-all;white-space:nowrap">[ozobiozobi](https://github.com/ozobiozobi)</span> | <span style="word-break:keep-all;white-space:nowrap">`2024/10/01`</span> | <span style="word-break:keep-all;white-space:nowrap">[`2026/04/16`](https://github.com/ozobiozobi/Autoxjs_v6_ozobi/commit/e8563000af8068f07f821a4a8b23d4457167c1ab)</span> | <span style="word-break:keep-all;white-space:nowrap">1.54</span> |
| <span style="word-break:keep-all;white-space:nowrap">[AutoJs4](https://github.com/SuperMonster003/AutoJs4)</span> | <span style="word-break:keep-all;white-space:nowrap">[AutoJs4](https://github.com/SuperMonster003/AutoJs4/blob/a6b952704b8305aed1bb6265f40acb3598ac80df/app/src/main/res/values/strings.xml#L2)</span> | <span style="word-break:keep-all;white-space:nowrap">[SuperMonster003](https://github.com/SuperMonster003)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2023/04/11`](https://github.com/SuperMonster003/AutoJs4/commit/8de11699b608be1c1f49f0f10e2e2826f8c77978)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2026/03/15`](https://github.com/SuperMonster003/AutoJs4/commit/3fb08269198ebd49a880ab3ca2621383eaa10443)</span> | <span style="word-break:keep-all;white-space:nowrap">2.93</span> |
| <span style="word-break:keep-all;white-space:nowrap">[AutoX](https://github.com/autox-community/AutoX)</span> | <span style="white-space:pre">[Autox.js&#160;v6](https://github.com/autox-community/AutoX/blob/8b6776cff8b0fca4be4a52719b7d7d07c0a058f3/app/build.gradle#L130)</span> | <span style="word-break:keep-all;white-space:nowrap">[autox-community](https://github.com/autox-community)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2025/03/30`](https://github.com/autox-community/AutoX/commit/696181012293d6fc6c6d6333b80bc5be6c2b442d)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2025/11/29`](https://github.com/autox-community/AutoX/commit/4dca21b4af5e17e3f6c372d8b74d9700a3c8fa5a)</span> | <span style="word-break:keep-all;white-space:nowrap">0.67</span> |
| <span style="word-break:keep-all;white-space:nowrap">[Auto.js](https://github.com/TonyJiangWJ/Auto.js)</span> | <span style="word-break:keep-all;white-space:nowrap">[Auto.js&#160;M](https://github.com/TonyJiangWJ/Auto.js/blob/268ec8895bbfa28fc7715154eb15b1c1eaaefd14/app/src/main/res/values/strings.xml#L2)</span> | <span style="word-break:keep-all;white-space:nowrap">[TonyJiangWJ](https://github.com/TonyJiangWJ)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2019/11/21`](https://github.com/TonyJiangWJ/Auto.js/commit/dbd71b8c0ab0737b2666f2cc1dc5ecd3c82f83fd)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2025/08/22`](https://github.com/TonyJiangWJ/Auto.js/commit/2fd2cd000e5d9dff2f584ecbb3bf6980bbcba64b)</span> | <span style="word-break:keep-all;white-space:nowrap">5.76</span> |
| <span style="word-break:keep-all;white-space:nowrap">[AutoX](https://github.com/kkevsekk1/AutoX)</span> | <span style="white-space:pre">[Autox.js](https://github.com/kkevsekk1/AutoX/blob/8143e4ed893d4af05d22aa791b83a962f9959873/app/src/main/res/values/strings.xml#L2)</span> | <span style="word-break:keep-all;white-space:nowrap">[kkevsekk1](https://github.com/kkevsekk1)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2020/07/24`](https://github.com/aiselp/AutoX/commit/3f99d7a3457aaa7eb733a30a0c8ba487d352ebf1)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2024/11/14`](https://github.com/aiselp/AutoX/commit/e71906d87e33f7ae932bb81622bbce84d6372b7a)</span> | <span style="word-break:keep-all;white-space:nowrap">4.31</span> |
| <span style="word-break:keep-all;white-space:nowrap">[AutoX](https://github.com/kkevsekk1/AutoX)</span> | <span style="white-space:pre">[Autox.js&#160;v6](https://github.com/kkevsekk1/AutoX/blob/8b6776cff8b0fca4be4a52719b7d7d07c0a058f3/app/build.gradle#L130)</span> | <span style="word-break:keep-all;white-space:nowrap">[wilinz](https://github.com/wilinz) / [aiselp](https://github.com/aiselp)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2022/05/26`](https://github.com/aiselp/AutoX/commit/a8c3ebf26d1c5bf0f912b10889efce24261c52ac)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2024/06/27`](https://github.com/aiselp/AutoX/commit/015f4f3278ebcb7da6604b41ec0dc69505423e75)</span> | <span style="word-break:keep-all;white-space:nowrap">2.09</span> |
| <span style="word-break:keep-all;white-space:nowrap">[autojs4](https://github.com/blackcd318/autojs4)</span> | <span style="word-break:keep-all;white-space:nowrap">Auto.js</span> | <span style="word-break:keep-all;white-space:nowrap">[blackcd318](https://github.com/blackcd318)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2021/12/15`](https://github.com/blackcd318/autojs4/commit/64828428dac44f66360b107be177e177b7e449fa)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2023/07/31`](https://github.com/blackcd318/autojs4/commit/fabfb0bab6c95166afabe9ed56cf7912b34b3a68)</span> | <span style="word-break:keep-all;white-space:nowrap">1.62</span> |
| <span style="word-break:keep-all;white-space:nowrap">[openautojs](https://github.com/openautojs/openautojs)</span> | <span style="white-space:pre">[OpenAuto.js](https://github.com/openautojs/openautojs/blob/a11feaad025154de9b453ba70b49e94a6ca8b48a/app/src/main/res-i18n/values/strings.xml#L2)</span> | <span style="word-break:keep-all;white-space:nowrap">[openautojs](https://github.com/openautojs)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2023/02/17`](https://github.com/openautojs/openautojs/commit/29adb5d1953a56c825decff30fc20de831092f38)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2023/04/16`](https://github.com/openautojs/openautojs/commit/f23289d25edbcb1b1b73248006a46462d437f826)</span> | <span style="word-break:keep-all;white-space:nowrap">0.16</span> |
| <span style="word-break:keep-all;white-space:nowrap">[Auto.js Pro 9](https://pro.autojs.org/)</span> | <span style="word-break:keep-all;white-space:nowrap">AutoJsPro</span> | <span style="word-break:keep-all;white-space:nowrap">[hyb1996](https://github.com/hyb1996)</span> | <span style="word-break:keep-all;white-space:nowrap">`2021/03/28`</span> | <span style="word-break:keep-all;white-space:nowrap">`2023/02/09`</span> | <span style="word-break:keep-all;white-space:nowrap">1.87</span> |
| <span style="word-break:keep-all;white-space:nowrap">Auto.js Pro 8</span> | <span style="word-break:keep-all;white-space:nowrap">AutoJsPro</span> | <span style="word-break:keep-all;white-space:nowrap">[hyb1996](https://github.com/hyb1996)</span> | <span style="word-break:keep-all;white-space:nowrap">`2019/10/13`</span> | <span style="word-break:keep-all;white-space:nowrap">`2021/07/24`</span> | <span style="word-break:keep-all;white-space:nowrap">1.78</span> |
| <span style="word-break:keep-all;white-space:nowrap">[Auto.js](https://github.com/hyb1996/Auto.js)</span> | <span style="word-break:keep-all;white-space:nowrap">[Auto.js](https://github.com/SuperMonster003/AutoJs6/blob/ab2ad906e767f188c70c33e22224104b5c2c0135/app/src/main/res/values/strings.xml#L2)</span> | <span style="word-break:keep-all;white-space:nowrap">[hyb1996](https://github.com/hyb1996)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2017/01/27`](https://github.com/SuperMonster003/AutoJs6/commit/307dbe8859692c48f1d3594d99077c0a2638bb39)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2020/03/13`](https://github.com/SuperMonster003/AutoJs6/commit/483c6492b7fa8aaf3f29544fbb9b55c46c3dc9e0)</span> | <span style="word-break:keep-all;white-space:nowrap">3.13</span> |
| <span style="word-break:keep-all;white-space:nowrap">Auto.js Pro 7</span> | <span style="word-break:keep-all;white-space:nowrap">Auto.js</span> | <span style="word-break:keep-all;white-space:nowrap">[hyb1996](https://github.com/hyb1996)</span> | <span style="word-break:keep-all;white-space:nowrap">`2019/03/13`</span> | <span style="word-break:keep-all;white-space:nowrap">`2019/07/08`</span> | <span style="word-break:keep-all;white-space:nowrap">0.32</span> |

データは 2026 年 10 月 9 日 に更新されました.

データ項目は `最終アクティブ` の降順で並べ替えられます.

表の日付は推定値であり, 実際とは異なる場合があります.

表の Auto.js Pro 7/8/9 は有料バージョンです. その他は無料のオープンソースバージョンです.

******

### 関連プロジェクト

******

[AutoJs4](https://github.com/SuperMonster003/AutoJs4) は Auto.js の最終オープンソース版 `4.1.1 Alpha2` のクローンプロジェクトで, 元のソースコードを保存し, 新しい Android で正常にビルドおよび実行できるように必要な更新のみを行っています.

AutoJs4 は AutoJs6 の動作基準でもあります. 一部の特定の場合を除き, AutoJs4 で正常に動作するスクリプトは AutoJs6 でも正常に動作し, 効果と結果が完全に一致する必要があります.

[AutoJs4-Documentation](https://github.com/SuperMonster003/AutoJs4-Documentation) と [AutoJs6-Documentation](https://github.com/SuperMonster003/AutoJs6-Documentation) の関係も同様で, 前者は Auto.js `4.1.0` ドキュメントの最終ソースを保存し, 後者の参照基準となります.

以下の表はこれらのプロジェクトと相互の関係を示しており, 直接ジャンプできます:

| <span style="word-break:keep-all;white-space:nowrap">プロジェクト</span> | <span style="word-break:keep-all;white-space:nowrap">説明</span> | <span style="word-break:keep-all;white-space:nowrap">関連リンク</span> |
|:------:|:------|:------:|
| <span style="word-break:keep-all;white-space:nowrap">[AutoJs6](https://github.com/SuperMonster003/AutoJs6)</span> | Android 向け JavaScript 自動化ツール, Auto.js の二次開発プロジェクト (現在のプロジェクト) | <span style="word-break:keep-all;white-space:nowrap">[ドキュメントプロジェクト](https://github.com/SuperMonster003/AutoJs6-Documentation) / [オンラインで読む](https://supermonster003.github.io/AutoJs6-Documentation)</span> |
| <span style="word-break:keep-all;white-space:nowrap">[AutoJs4](https://github.com/SuperMonster003/AutoJs4)</span> | Auto.js `4.1.1 Alpha2` のクローンプロジェクト, 元のソースコードを保存し AutoJs6 の動作基準となる | <span style="word-break:keep-all;white-space:nowrap">[ドキュメントプロジェクト](https://github.com/SuperMonster003/AutoJs4-Documentation)</span> |
| <span style="word-break:keep-all;white-space:nowrap">[AutoJs6-Documentation](https://github.com/SuperMonster003/AutoJs6-Documentation)</span> | AutoJs6 アプリケーションドキュメント, オンラインサイトとオフラインドキュメントプラグインは同じコンテンツソースを共有 | <span style="word-break:keep-all;white-space:nowrap">[アプリケーションプロジェクト](https://github.com/SuperMonster003/AutoJs6) / [オンラインで読む](https://supermonster003.github.io/AutoJs6-Documentation)</span> |
| <span style="word-break:keep-all;white-space:nowrap">[AutoJs4-Documentation](https://github.com/SuperMonster003/AutoJs4-Documentation)</span> | Auto.js `4.1.0` ドキュメントのクローンプロジェクト, 元のドキュメントを保存し AutoJs6 ドキュメントの参照基準となる | <span style="word-break:keep-all;white-space:nowrap">[アプリケーションプロジェクト](https://github.com/SuperMonster003/AutoJs4)</span> |
| <span style="word-break:keep-all;white-space:nowrap">[AutoJs6-Plugin-AutoJs4-Runtime](https://github.com/SuperMonster003/AutoJs6-Plugin-AutoJs4-Runtime)</span> | AutoJs4 エンジンを内蔵した AutoJs6 プラグイン, オリジナルのエンジンでスクリプトを実行し AutoJs6 と結果を比較 | <span style="word-break:keep-all;white-space:nowrap">[アプリケーションプロジェクト](https://github.com/SuperMonster003/AutoJs6) / [AutoJs4](https://github.com/SuperMonster003/AutoJs4)</span> |

******

### 機能

******

* JavaScript IDEとして使用可能 (コード補完/変数リネーム/コードフォーマッティング)
* 無障害サービスに基づく自動化操作をサポート ([AccessibilityService](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService))
* 浮動ボタンのクイックアクションをサポート (スクリプトの録画および再生/パッケージの表示/レイアウト分析)
* セレクタAPIをサポートし, コントロールのトラバース/情報の取得/コントロール操作を提供 (UiAutomatorに類似: [UiAutomator](https://developer.android.com/training/testing/ui-automator))
* レイアウトインターフェイスの分析をサポート (Android StudioのLayoutInspectorに類似)
* 録画機能および録画再生機能をサポート
* スクリーンショット/スクリーン保存/画像検索/画像マッチングをサポート
* E4X (ECMAScript for XML)の記述インターフェースをサポート ([E4X](https://ja.wikipedia.org/wiki/E4X))
* スクリプトファイルまたはプロジェクトをAPKファイルにパッケージ化する機能をサポート
* ルート権限を使用して機能を拡張 (スクリーンのクリック/スワイプ/録画/Shell)
* Taskerプラグインとして使用可能
* VS Code拡張機能との連携をサポート (AutoJs6-VSCode-Extensionプラグインが必要です: [AutoJs6-VSCode-Extension](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension))

プラグインセンターが公式インデックスとインストール済み manifest のページアラインメントを読み取り, 16 KB デバイスで非対応バージョンをインストールまたは有効化する前に警告. [16 KB roadmap](https://github.com/SuperMonster003/AutoJs6/blob/master/docs/dev/page-size-16kb-roadmap.md)

******

### 環境

******

- Androidオペレーティングシステム
- [API](https://developer.android.com/guide/topics/manifest/uses-sdk-element#ApiLevels) [24](https://developer.android.com/reference/android/os/Build.VERSION_CODES#N) ([7.0](https://ja.wikipedia.org/wiki/Android_Nougat)) [[N](https://developer.android.com/reference/android/os/Build.VERSION_CODES#N)] 以上

各バージョンの [リリースページ](https://github.com/SuperMonster003/AutoJs6/releases) には機能が同じ 5 つの APK があり, 違いはファイル名の ABI (同梱されるネイティブライブラリの CPU アーキテクチャ) だけです:

- `arm64-v8a`: 64 ビット ARM デバイス. 近年のほぼすべてのスマートフォンとタブレットが該当します
- `armeabi-v7a`: 32 ビット ARM デバイス. 主に古いスマートフォン, または 32 ビットアプリのみを実行するシステム
- `x86_64` / `x86`: x86 デバイス. 主にパソコン上の Android エミュレータ (x86_64 は 64 ビット, x86 は 32 ビット)
- `universal`: 上記すべての ABI を含み, どのデバイスにもインストールできます. サイズは単一 ABI 版よりわずかに大きいだけです (6.8.0 では約 1.2 MB 増)

迷ったときはファイル名に `universal` を含む APK をダウンロードしてください. すべての APK は署名とバージョンコードが同じなので, 後から相互に上書きインストールできます.

******

### マニュアル

******

* [アプリケーションドキュメント](https://supermonster003.github.io/AutoJs6-Documentation)
* [トラブルシューティング](https://supermonster003.github.io/AutoJs6-Documentation/#/qa)
* [プロジェクトのコンパイルとビルド](#project-compilation-and-build)
* [スクリプト開発アシスト](#script-development-assistance)

******

### 主な変更

******

Auto.js の最終オープンソースバージョン `4.1.1 Alpha2` と比較して, AutoJs6 は以下のアップグレードまたは変更を行いました:

* [Shizuku](https://shizuku.rikka.app/introduction/) 経由でADB特権を取得し, システムAPIを使用可能
* [WebSocket](https://supermonster003.github.io/AutoJs6-Documentation/#/webSocketType)インスタンスの作成, および[WebSocketプロトコル](https://ja.wikipedia.org/wiki/WebSocket)に基づくネットワークリクエストの処理をサポート
* 新モジュール [ [base64](https://supermonster003.github.io/AutoJs6-Documentation/#/base64) / [crypto](https://supermonster003.github.io/AutoJs6-Documentation/#/crypto) / [sqlite](https://supermonster003.github.io/AutoJs6-Documentation/#/sqlite) / [i18n](https://supermonster003.github.io/AutoJs6-Documentation/#/i18n) / [notice](https://supermonster003.github.io/AutoJs6-Documentation/#/notice) / [ocr](https://supermonster003.github.io/AutoJs6-Documentation/#/ocr) / [opencc](https://supermonster003.github.io/AutoJs6-Documentation/#/opencc) / [qrcode](https://supermonster003.github.io/AutoJs6-Documentation/#/qrcode) / [shizuku](https://supermonster003.github.io/AutoJs6-Documentation/#/shizuku) / ... ]
* 多言語対応 [ 西 / 仏 / 露 / 阿 / 日 / 韓 / 英 / 簡中 / 繁中 / ... ]
* テーマカラーの適応 [ グループ化 / ロケーション / 検索 / 履歴 / 明るさとコントラストの自動適応 / ... ]
* ナイトモード対応 [ 設定ページ / ドキュメントページ / レイアウト分析ページ / 浮動ウィンドウ / ... ]
* [VSCodeプラグイン](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension)がクライアント (LAN)とサーバ (LAN/ADB) 接続方法をサポート
* [Rhino](https://github.com/mozilla/rhino/)エンジンが [v1.7.7.2](https://github.com/mozilla/rhino/releases/tag/Rhino1_7_7_2_Release) から [v2.0.0-SNAPSHOT](https://github.com/SuperMonster003/Rhino-For-AutoJs6/blob/master/gradle.properties#L3) (2026 年 11 月 3 日 更新) にアップグレードされました
    * Unicode [コードポイント](https://developer.mozilla.org/ja/docs/Glossary/Code_point)エスケープのサポート [補助平面](https://ja.wikipedia.org/wiki/多言語面#補助平面) 文字
       ```js
       '\u{1D160}'; /* を表します "𝅘𝅥𝅮", 従来の方法: '\uD834\uDD60'. */
       ```
    * [Object.values()](https://developer.mozilla.org/ja/docs/Web/JavaScript/Reference/Global_Objects/Object/values)のサポート
       ```js
       Object.values({name: 'Max', age: 4}); // ['max', 4]
       ```
    * [Array.prototype.includes()](https://developer.mozilla.org/ja/docs/Web/JavaScript/Reference/Global_Objects/Array/includes)のサポート
       ```js
       [10, 20, NaN].includes(20); // true
       ```
    * [BigInt](https://developer.mozilla.org/ja/docs/Web/JavaScript/Reference/Global_Objects/BigInt)のサポート
       ```ts
       typeof 567n === 'bigint'; // true
       ```
    * [テンプレート文字列](https://developer.mozilla.org/ja/docs/Web/JavaScript/Reference/Template_literals)のサポート
       ```js
       `Lucky number: ${(Math.random() * 100).toFixed(0)}`
       ```
    * Rhinoエンジンの[新機能](https://github.com/SuperMonster003/AutoJs6/blob/master/app/src/main/assets-app/doc/RHINO.md)を見る
    * Rhinoエンジンの[互換リスト](https://mozilla.github.io/rhino/compat/engines.html)を見る

******

### リリース履歴

******

# v6.8.1

###### 2026/11/21

* `新機能` "プラグインが必要です" ダイアログ, プラグインが不足しているためにスクリプトが失敗したとき (OpenCV プラグインをインストールせずに images モジュールの色検索メソッドを呼び出した場合など) に不足しているプラグインを一覧表示し, "インストール" をタップするとそれらのプラグインを選択済みの状態でプラグインインストールウィザードを開く; フォアグラウンドの画面がない場合 (バックグラウンドでスクリプトを実行している場合など) は代わりに通知を送り, ログに "インストール" リンク付きのメッセージを出力
* `新機能` プラグインセンターとホームのプラグインタブのプラグイン一覧がカテゴリーによる絞り込みに対応, 一覧上部のタグ行に "すべて" とプラグインのあるカテゴリーをプラグイン数とともに表示し, 検索, フィルター, 並べ替えと併用可能 (カテゴリーはプラグインインストールウィザードと同じで, AutoJs4 Runtime は "その他" から "スクリプトランタイム" に, Bundled Libraries と Java Libraries は新しい "スクリプトライブラリ" に移動; 毎回 "すべて" から開始; "サードパーティープラグインライブラリ" と "その他のプラグインバリアント" のページにはタグ行を表示しない)
* `新機能` プラグインセンター, ホームのプラグインタブ, プラグインインストールウィザードのプラグイン一覧が複数列の表示に対応, 一覧の幅が 600dp 以上で 320dp ごとに 1 列で, 縦向きと横向きで個別に固定の列数にも設定可能, 固定の列数は画面に収まる列数を超えず (1 列あたり 180dp 以上, 例えば幅 418dp のスマートフォンでは縦向き最大 2 列, 横向き最大 5 列), 一覧が狭いとき (分割画面など) は減少 (既定は自動; 一覧の幅が高さより大きい場合は横向きとして扱い, 画面の回転や分割画面に合わせて列数を調整; "マルチカラム表示" ダイアログではその向きの上限を超える列数をグレー表示; 複数列では区切り線の両端に余白を設け; プラグインセンターとプラグインタブでは列の幅が 340dp 未満の場合, プラグインのアイコンの代わりに名前の前に小さなアイコンを表示し, 260dp 未満の場合はさらにインストールボタンと有効化スイッチを "その他" メニューに移し, "更新あり", "新規インストール", "ダウンロード済み" などの表示とダウンロードの進捗を文字では表示せず, 名前の色と名前の右端のアイコンで状態を表し (アイコンをタップするとダウンロード, ダウンロードの取り消し, インストール, 失敗の原因の確認が可能), 無効のプラグインは項目全体を淡く表示し, バージョン番号のリリース日を省き, 収まらないバージョンと作者は省略して表示; ウィザードは広い画面では幅を広げ, その中の一覧の幅で計算し, カテゴリーの見出しは行全体を使用) (場所: プラグインセンターのメニュー > マルチカラム表示, プラグインセンターのメニュー > グローバル設定 > マルチカラム表示)
* `新機能` "保留中のプラグイン" ページ, 最新リリースが公開済みの AutoJs6 より新しいバージョンを必要とするため, まだインストールできない公式プラグインを一覧表示します. AutoJs6 の新しいバージョンが公開されると, それらはプラグイン一覧に戻ります (ページは "公式プラグインライブラリ" と同様で, 各プラグインが必要とする AutoJs6 の versionCode と端末にインストール済みのバージョンを表示し, 詳細とリリース履歴を確認できますが, インストールボタンはグレー表示; メニュー項目にはプラグイン数を表示し, 保留中のプラグインがない場合は使用不可) (場所: プラグインセンターのメニュー > 保留中のプラグイン)
* `新機能` プラグインセンターで更新可能なプラグインをまとめて更新できるように: 更新がある間, プラグインセンターとホームのプラグインタブのプラグイン一覧の上部に, 更新できるプラグインの数と合計サイズを示すバナーを表示し, そこの "すべて更新" またはプラグインセンターのメニューの "すべて更新 (N)" でチェックリストを開いて各プラグインのバージョンの変化とサイズを確認し, 確定するとチェックしたプラグインを順にダウンロードしてインストール (このデバイスに適合しない可能性がある更新は別に表示し, 既定ではチェックしない; 無効にされたプラグインは既定でチェックして目印を付け, 更新後も無効のまま; 途中で更新を停止でき, ダウンロード済みのインストールパッケージは次回のために保持; "プラグイン更新を自動確認" をオフにしたプラグインと, 先にアンインストールが必要な低いバージョンの対応版は一覧に含めない)
* `新機能` プラグインセンターとホームのプラグインタブのプラグイン一覧で長押しによる複数選択に対応 (1 列でも複数列でも可): プラグインを長押しすると選択を開始し, タップで選択を切り替え, すべて選択もでき, 戻るキーまたは "終了" で選択を終了; 下部のツールバーから選択したプラグインをまとめて有効化, 無効化, 更新, インストール, アンインストールでき, "詳細" メニューではランチャーアイコンの表示 / 非表示, プラグインを隠す, 更新の自動確認のオン / オフもまとめて設定可能; 各操作は選択したプラグインのうち該当するものだけに適用し, 該当するものがないボタンはグレー表示, 完了後に処理した数とスキップした数を表示し, 失敗があれば失敗したプラグインを一覧表示; まとめて更新は "すべて更新" のチェックリストを選択したプラグインだけをチェックした状態で開き, まとめてインストールは 1 つずつバックグラウンドのダウンロードに追加し, まとめてアンインストールは一度確認した後システムのアンインストール確認を順に表示, まとめて隠す場合も一度確認 (どちらの確認も "再表示禁止" にチェックすると以後表示せず, それぞれ別に記憶) (プラグインアイコンの長押しは従来どおりプラグインの起動画面を開く; "保留中のプラグイン" ページは複数選択に非対応)
* `新機能` プラグインセンターのグローバル設定ページに "更新パッケージを事前にダウンロード" スイッチを追加, オンにすると従量制でないネットワークで電池と空き容量が少なくないときに, 毎日の更新確認に合わせてインストール済みプラグインの新しいバージョンをダウンロードし, 更新時にダウンロードを待つ必要がない ("プラグイン更新を自動確認" がオンであることが必要) (場所: プラグインセンターのメニュー > グローバル設定)
* `新機能` プラグインセンターのグローバル設定ページに "パッケージキャッシュ" オプションを追加, ダウンロードしたプラグインのインストールパッケージの使用量を確認して削除 (使用中または 5 分以内に使われたパッケージは保持) (場所: プラグインセンターのメニュー > グローバル設定)
* `新機能` プラグインセンターのプラグイン設定ページの "アップデート" グループに "リリース履歴" オプションを追加, インストール済みプラグインの各バージョンの変更内容を表示 (これまではアップデートがあるときにアップデートダイアログからのみ開けました; 表示できるリリース履歴がないプラグインではこのオプションは使用できません)
* `新機能` プラグインセンターのプラグイン設定ページの "について" グループに "プラグインと開発者について" オプションを追加, プラグインのバージョン, パッケージ名, 開発者を表示し, プラグインの GitHub プロジェクトページ, 問題の報告, リリース履歴, 詳細情報を開けます (GitHub リポジトリを特定できないサードパーティのプラグインではプロジェクトページと問題の報告は表示されません)
* `新機能` プラグインセンターのプラグイン詳細ダイアログのメニューに "ABI を選んでダウンロードしてインストール" を追加, プラグインインデックスにあるそのプラグインの ABI ごとのパッケージとユニバーサルパッケージを一覧表示し, いずれかを手動で選べる: 端末が対応していないもの, このバージョンにないもの, AutoJs6 プロセス内で読み込まれるプラグインで AutoJs6 プロセスの ABI と一致しないものはグレー表示され, 理由が示される. AutoJs6 プロセスの ABI と端末の優先 ABI が同じときはその項目に "推奨" と表示し, 異なるときはそれぞれ "AutoJs6 プロセスの ABI" と "端末の優先 ABI" と表示する. 選択した ABI はプラグインごとに記憶されてプラグイン詳細の "選択した ABI" 行に表示され, 以降の更新, "すべて更新" と更新パッケージの事前ダウンロードでも使われ, "自動" に戻すこともできる. 新しいバージョンに選択した ABI のパッケージがない場合は今回は自動で選択し, プラグイン詳細, 更新ダイアログと "すべて更新" でその旨を知らせ, "すべて更新" ダイアログの上部にはそれらのプラグインも一覧表示する (場所: プラグインセンター > プラグイン詳細 > メニュー > ABI を選んでダウンロードしてインストール)
* `新機能` MCP Server, 3-Shell Terminal, 3-Stove Agent の設定ページの右上のメニューから, プラグインセンターにあるそのプラグインのプラグイン設定ページを直接開けるようになりました (それぞれ MCP Server 1.3.1, 3-Shell Terminal 1.2.0, 3-Stove Agent 1.4.1 以降が必要); プラグイン設定ページの "プラグインの設定ページを開く" との間を行き来する際は既に開いているページに戻り, ページが重なりません (参照: プロジェクト文書 > [プラグイン設定ページの入口](https://supermonster003.github.io/AutoJs6-Documentation/#/plugins?id=%e6%8f%92%e4%bb%b6%e8%ae%be%e7%bd%ae%e9%a1%b5%e5%85%a5%e5%8f%a3))
* `新機能` 公式プラグインがエクスポートする Java クラスを 6.8.0 より前と同じ書き方でスクリプトから再び直接使用可能 (現在は Pinyin4j プラグイン 1.4.0 以降の Pinyin4j, 例: net.sourceforge.pinyin4j.PinyinHelper; Java Libraries プラグイン 1.0.0 以降の Apache Commons Lang3, Commons IO, Jackson, 例: org.apache.commons.lang3.StringUtils, org.apache.commons.io.IOUtils, com.fasterxml.jackson.databind.ObjectMapper)
* `新機能` パッケージ化アプリにスクリプトが使用する公式プラグインの Java パッケージ (現在は Pinyin4j と Java Libraries プラグインがエクスポートするパッケージ) を同梱可能になり, パッケージ化アプリを実行する端末にこれらのプラグインをインストールする必要がなくなる (ビルド時にクラス名でスクリプトをスキャンし, クラス名の文字列連結などスキャンで検出できない書き方には Java Libraries のライブラリを選択可能; ビルドする端末に対応するプラグインのインストールと有効化が必要で, 同梱できなかった場合は "ビルドに成功しました" ダイアログに理由と対処法を表示)
* `新機能` alarms モジュール, アラームの作成, 変更, 削除, 照会 (ユーザーがプラグイン画面で作成したアラームを含む), および鳴動中のアラームの操作に対応 (3-Chime Alarm プラグインが必要, 各機能を利用できるかはプラグインのバージョンによる)
* `新機能` alarms モジュールがスクリプトとの連携に対応: alarms.bind でアラームにスクリプトを関連付けると, 鳴動, スヌーズ, 停止などのイベント発生時に自動実行 (イベント内容は engines.myEngine().execArgv.alarm を参照, 端末の初回ロック解除前は実行しない), alarms.on で実行中のスクリプト内からアラームとタイマーのイベントを監視 (3-Chime Alarm プラグインが必要)
* `新機能` alarms.timers と alarms.stopwatch, タイマー (複数を同時に実行可能, 時間は "25m" や "1h30m" などと記述可能, 一時停止, 再開, 時間の追加, リセット, キャンセルに対応し, スクリプトの関連付けも可能) とストップウォッチ (ラップ計測に対応) の利用に対応 (3-Chime Alarm 1.1.0 以降が必要, プラグインのバージョンが古い場合はアップデートを促すメッセージを表示)
* `新機能` alarms.holidays, 祝日の照会 (ある日が祝日か勤務日かの判定, 1 年分の祝日と振替出勤日の一覧, 祝日データの確認と更新) に対応; アラームは祝日をスキップする, 祝日だけ鳴らす, 毎勤務日 (振替出勤日を含む) に鳴らすことが可能 (アラームの作成や変更時の holidays オプション); スクリプトはアラームが鳴る前に beforeRing イベントを受け取り, 今回をスキップするか通常どおり鳴らすかを決められ, 今回に限りラベル, 着信音, 読み上げ, バイブレーションを変更可能 (3-Chime Alarm 1.2.0 以降が必要, プラグインのバージョンが古い場合はアップデートを促すメッセージを表示; 振替出勤日の正確さは祝日データによる)
* `新機能` alarms モジュールがアラームの停止チャレンジに対応: アラームの作成や変更時の dismiss オプションで, 計算問題に正解する, 端末を振る, 指定の文字列を入力する, またはスクリプトが alarms.dismiss を呼び出すまでアラームを止められないように設定可能 (スクリプトを実行できない場合は予備のチャレンジを使用); 誰も操作しない場合は 30 分以上たつと自動で鳴り止み, 4 秒以内に音量キーを 5 回押すと緊急停止 (3-Chime Alarm 1.3.0 以降が必要, プラグインのバージョンが古い場合はアップデートを促すメッセージを表示)
* `新機能` alarms.system, システムの時計アプリを通じたアラームとタイマーの設定, アラームまたはタイマー一覧の表示, 鳴動中のアラームの停止またはスヌーズ, システムの次のアラームの照会に対応 (プラグイン不要, 実際の動作はシステムの時計アプリによる)
* `新機能` camera モジュール, カメラの一覧表示, ui レイアウトや浮動ウィンドウでのプレビュー, フレームごとの解析 (フレームは画像オブジェクトで, ocr, barcode などのモジュールにそのまま渡して認識可能; コールバックの実行中のみ有効で, 保持する場合は clone でコピー), 写真撮影 (プラグインのファインダー画面を開いてユーザーが撮影することも可能), およびフラッシュ, ズーム, 露出, フォーカスの制御に対応 (指定しないカメラ, 解析サイズ, フレームレートはプラグインの設定画面の既定値を使用) (ui スクリプトでは camera.open がすぐに戻ってバックグラウンドで接続し, camera.list / capabilities / isAvailable / requestPermission は UI スレッドで Promise を返し, コールバックも渡せる) (3-Prism Camera プラグインが必要) (参照: サンプルコード > 3-Prism Camera)
* `新機能` video / audio モジュール ($video / $audio とも表記可能), 動画と音声のトリミング, 結合, 速度変更, トランスコード, 画面の変形, 音声トラックの抽出または削除, フレームの切り出し, GIF の作成, タイムライン合成, 字幕, ミキシング, 音量調整などの加工に対応; 進捗コールバックとキャンセルに対応し, 各メソッドには Promise を返す Async 版がある (3-Slate Studio プラグインが必要, 各加工を利用できるかはプラグインのバージョンによる) (参照: サンプルコード > 3-Slate Studio)
* `新機能` video.record / audio.record, 画面の録画 (マイクまたは端末で再生中の音声も同時に録音可能) と録音に対応 (プラグイン不要; 画面または端末で再生中の音声を録音する前に images.requestScreenCapture の呼び出しが必要; マイク権限がない状態で音声を録音すると先にシステムの権限ダイアログを表示し, 拒否された場合や AutoJs6 がバックグラウンドにあって表示できない場合はシステム設定で AutoJs6 に権限を付与する必要がある; ファイルは録画の停止後に目的のパスへ保存され, キャンセルや失敗時にはファイルが残らない)
* `新機能` Node.js / Bun スクリプトで video / audio モジュールに対応, 使い方は AutoJs6 のスクリプトと同じ (Bun スクリプトでは Bun Runtime プラグインの設定で "Bun 動画と音声" をオンにする必要があり, 録画にはさらに対応する画面キャプチャと画面録画の許可が必要)
* `新機能` xlsx モジュール ($xlsx とも表記可能), xlsx/xlsm/xls/csv/tsv のスプレッドシートファイルの読み取り, 書き込み, 追記, 変換, 結合, 分割, 重複削除, 暗号化, 大きなスプレッドシートの行単位の読み書き, セル単位のワークシート編集 (スタイル, セルの結合, 数式など), ビューアーでのスプレッドシートの表示に対応し, 各メソッドには Promise を返す Async 版がある (3-Tally Sheet プラグインが必要) (参照: サンプルコード > 3-Tally Sheet)
* `新機能` xlsx.fill/renderImage メソッド, スプレッドシートファイルをテンプレートとしてプレースホルダーにデータを埋め込んだレポートの作成 (行と列の繰り返し, 条件ブロック, 項目ごとのワークシート生成, 画像の挿入に対応), およびスプレッドシートファイルやデータ行の画像化 (png/jpg/webp ファイルとして保存するか Image オブジェクトとして取得でき, 内容が多い場合は複数ページの画像に自動で分割可能) に対応; ワークシートオブジェクトに renderImage メソッドと, グラフ (縦棒, 折れ線, 円など 8 種類) の追加, 読み取り, 削除, 変更を行う addChart/charts/removeChart/updateChart メソッドを追加し, xlsx.createWriter が返すライターに addChart メソッドを追加 (各メソッドには Promise を返す Async 版がある); xlsx モジュールの既存メソッドも ods のスプレッドシートファイルを扱えるように (xlsx.createWriter を除く) (3-Tally Sheet プラグイン 1.1.0 以降が必要, 古いバージョンでは更新を促すメッセージが表示される)
* `新機能` pdf モジュール ($pdf とも表記可能), PDF ファイルの情報, テキスト, 目次の読み取り, キーワード検索, ページの画像へのレンダリング, 含まれる画像の書き出し, 結合, 分割, ページの抽出, 削除, 並べ替え, 回転, 画像, テキスト, HTML からの PDF 作成, 暗号化と復号, およびプラグインのビューアーでのファイル表示, 指定ページへの移動, ページ移動と終了のイベントの受信に対応 (テキスト層のないスキャンページは OCR プラグインに渡して文字認識が可能; 各メソッドには Promise を返す Async 版がある) (3-Paper PDF プラグインが必要) (参照: サンプルコード > 3-Paper PDF)
* `新機能` pdf.forms/fillForm/watermark/stamp/addTextLayer/compress/setInfo/setOutline メソッド, PDF フォームの読み取りと入力, テキストまたは画像の透かし, ページ番号, ヘッダーとフッターの追加, 文字認識の結果を見えないテキスト層として書き込み (スキャンした文書でも検索とテキストのコピーが可能になる), PDF ファイルの圧縮 (3 段階の圧縮レベルから選択可能), およびタイトルや作成者などの文書プロパティと目次の変更に対応 (開いている PdfDocument オブジェクトにも同じメソッドがある; 各メソッドには Promise を返す Async 版がある) (3-Paper PDF プラグイン 1.1.0 以降が必要, 古いバージョンでは更新を促すメッセージが表示される)
* `新機能` pdf.makeSearchable メソッド, スキャンした PDF に文字認識をかけ, テキストの検索とコピーができる PDF を作成 (テキストのないページだけを処理し, 全ページの強制処理も可能; 開いている PdfDocument オブジェクトにも同じメソッドがあり, Promise を返す Async 版もある) (3-Paper PDF プラグイン 1.1.0 以降と任意の OCR プラグインが必要)
* `新機能` パッケージ化アプリが xlsx モジュールに対応, 実行時に 3-Tally Sheet プラグインが必要 (必要な権限はパッケージ化時に自動で追加; Node.js プロジェクトは files 機能の宣言, Bun プロジェクトは hostCapabilities での xlsx.control の宣言が必要)
* `新機能` パッケージ化アプリが pdf モジュールに対応, 実行時に 3-Paper PDF プラグインが必要 (必要な権限はパッケージ化時に自動で追加; Node.js プロジェクトは files 機能の宣言, Bun プロジェクトは hostCapabilities での pdf.control の宣言が必要)
* `新機能` Node.js / Bun スクリプトの pdf モジュールで 32 KiB を超える引数を渡せるようになり, 長い目次の書き戻しや長いテキストからの PDF 作成が可能, 最大約 16 MiB (Node.js Runtime プラグイン 2.2.0 または Bun Runtime プラグイン 0.23.0 以降が必要)
* `新機能` "APK のビルド" ページに "残す言語" オプションを追加, 一部の画面言語だけを残してパッケージ化されたアプリを小さくできる (1 言語あたり約 0.08 - 0.17 MB, 英語は常に残る), 既定ではすべての言語を残す (APK Builder Template プラグイン 1.3.0 以降が必要)
* `新機能` "APK のビルド" ページに "システムサービス" オプションを追加, パッケージ化されたアプリがアクセシビリティサービスや通知リスナーサービスを宣言しないようにでき, その場合アプリはシステムのアクセシビリティ設定や通知へのアクセスの一覧に表示されず, スクリプトが自動操作 (auto, セレクター, ジェスチャー) や通知イベントを使うと明確なエラーになる; 既定では両方とも宣言する (APK Builder Template プラグイン 1.3.0 以降が必要)
* `新機能` プロジェクト設定画面のメニューに "正規のキー名を使用" を追加. project.json で別名や別の書き方で書いたキー (package, version_code, AutoX の splashText, 節名 launch など) を一度に正規のキー名に変更し, 反転する別名は名前を変えるときに値を反転する (例: "hideLogs": true は "logsVisible": false になる) ため, 各設定は変わらない; このようなキーがある場合にのみ表示され, それ以外の保存とパッケージ化では引き続き元のキー名を保持 (参照: プロジェクト文書 > [正規のキー名を使用](https://supermonster003.github.io/AutoJs6-Documentation/#/projectConfig?id=%e6%94%b9%e7%94%a8%e8%a7%84%e8%8c%83%e9%94%ae%e5%90%8d)) _[`issue #598`](https://github.com/SuperMonster003/AutoJs6/issues/598)_
* `新機能` 公式プラグインが生成したコードを AutoJs6 のエディターで未保存の新規スクリプトとして開く機能に対応 (保存はユーザーが確認して行う; コードは直接渡す場合 512 KB かつ 200000 文字まで, プラグインが共有するファイルで渡す場合 4 MB まで; 既存のスクリプトと同名の場合はファイル名に連番を付加)
* `新機能` "AutoJs6 の設定を管理" ページのエクスポート/インポートが公式プラグインの設定に対応: ウィザードはアプリ設定のカテゴリの後にインストール済みで有効な公式プラグインを表示し, キーやトークンを含むプラグインは既定で未選択, 選択すると認証情報と同様に暗号化して保存; インポートするファイルにこの端末で未インストールまたは無効のプラグインが含まれる場合, ウィザードからプラグインセンターでインストールまたは有効化してインポートを続行可能; "前回のインポートを元に戻す" でもプラグイン設定を復元し, 定期バックアップにもプラグイン設定を含む (キーやトークンを含むプラグインを除く); プラグインが実行されておらず, システムが直接の起動を許可しない場合 (ColorOS など) はプラグインを起こしてから設定を読み書きし, AutoJs6 がバックグラウンドにあり浮動ウィンドウの権限がない場合は起こせないため, 定期バックアップにそのプラグインは含まれない (プラグイン側の対応が必要, 最初の対応版は 3-Macaw Speech 1.5.0, MCP Server 1.3.0, 3-Stove Agent 1.4.0 以降)
* `新機能` コンパニオンパック (.aj6pack ファイル), 公式プラグイン, 設定 (プラグインの設定を含む), 権限の構成, 作業ディレクトリのスクリプトとプロジェクトを 1 つのファイルにまとめ, 新しくインストールした AutoJs6 でプラグインのインストール, 設定のインポート, 権限の申請, ファイルの書き込みを一度に行うためのもの: プラグインは APK を埋め込むか, バージョンだけを記録 (適用時に公式プラグインインデックスからダウンロード, "最新版を使う" も可能); 認証情報とキーを含むプラグイン設定は暗号化され, 別の端末で適用するときはエクスポート時に設定したパスワードが必要; 適用前に整合性を検査し, 概要と確認のページを経由; 同じかより新しいバージョンがインストール済みのプラグインはスキップし, 同名ファイルはスキップまたは上書き (古いファイルはごみ箱へ) を選択でき, 途中で停止しても再度適用可能; 特権がない場合はプラグインごとにシステムの画面で 1 回確認し, 3-Setup Installer が Shizuku, Root または Dhizuku で許可されている場合はサイレントインストール (場所: 設定 > AutoJs6 の設定を管理 > コンパニオンパックをエクスポート / コンパニオンパックを適用; ファイルマネージャーで .aj6pack ファイルを AutoJs6 で開く; 初回起動時にダウンロードフォルダなどでパックが見つかると案内) (参照: プロジェクト文書 > [Companion Pack](https://supermonster003.github.io/AutoJs6-Documentation/#/companionPack))
* `新機能` コンパニオンパックの無人インポート入口, PC から adb 経由で 1 台または複数の端末へコンパニオンパックを展開するためのもの: PC 用コマンドライン autojs6-companion (npm パッケージ) と組み合わせ, 1 つのコマンドで AutoJs6 とプラグインのインストール, 権限の事前付与, 設定のインポート, ファイルの書き込みを行い, 端末での操作は通常不要 (ColorOS では端末になかったプラグインごとにシステムのインストール確認が 1 回必要); 入口を呼び出せるのは adb shell と Root のみ; パスワードはコマンドライン引数やログに現れず, 端末上のパスワードファイルは読み込み直後に削除; インポートした設定は "前回のインポートを元に戻す" で元に戻すことも可能 (USB デバッグが必要) (参照: プロジェクト文書 > [Companion Pack](https://supermonster003.github.io/AutoJs6-Documentation/#/companionPack?id=从电脑部署))
* `新機能` デベロッパーオプションページに "プラグインセンターのキャッシュを削除" オプションを追加, オンラインインデックス, インストール済みプラグイン情報, ダウンロードしたインストールパッケージ, アイコンキャッシュを削除し, 必要なときに再取得 (削除前に各項目の使用量を表示; 5 分以内にダウンロードまたは変更されたインストールパッケージは保持; アイコンと画像のキャッシュはスクリプト画面の画像にも使用) (場所: 設定 > 開発者 > デベロッパーオプション > キャッシュとリセット)
* `新機能` 設定ページに "画面キャプチャの範囲" オプションを追加, Android 14 以降の画面キャプチャ権限ダイアログで単一アプリまたは画面全体を選択可能 (デフォルトは画面全体; 単一アプリのキャプチャでは他のアプリのフローティングウィンドウがスクリーンショットに入らないが, 座標が画面の座標と異なる場合があり, 選択したアプリが非表示の間はフレームの更新が停止する場合がある; 次回の画面キャプチャ権限の申請から適用) (場所: 設定 > スクリプトの実行) _[`issue #591`](https://github.com/SuperMonster003/AutoJs6/issues/591)_
* `新機能` "スクリーンキャプチャーのフォアグラウンドサービス" の通知に "停止" ボタンを追加, すべての画面キャプチャセッションを終了できる (HyperOS など, 画面キャプチャを停止する手段がないシステム向け); キャプチャ中のスクリプトはコンソールで通知を受け, 次回のキャプチャ時に画面キャプチャを再要求する ("プロジェクトメディアアクセス" が許可されている場合は確認不要)
* `新機能` 設定ページに "応答しないときに自動再起動" オプションを追加, AutoJs6 のメインスレッドが選択した時間応答しない状態が続いた場合 (UI スレッドでスクリプトが無限ループしている場合など) に AutoJs6 を自動的に再起動し, "AutoJs6 が起動したとき" に実行されるタスクを再実行 (30 秒, 60 秒, 120 秒またはオフを選択可能, デフォルトは 60 秒; 再起動の前に無応答レポートを書き込む; 10 分以内の自動再起動は最大 2 回で, それ以降はレポートの書き込みのみ; 再起動後, 次に AutoJs6 を開いたときに一度だけ通知) (場所: 設定 > スクリプトの実行)
* `新機能` デベロッパーオプションページに "無応答レポート" オプションを追加, メインスレッドが 10 秒以上応答しなかったときに書き込まれるレポート (全スレッドの呼び出しスタック, 実行中のスクリプト, 最後のログの時刻を含む) と, AutoJs6 がシステムによってフリーズされた記録を表示, コピー, 共有可能 (レポートは最大 5 件保持) (場所: 設定 > 開発者 > デベロッパーオプション > 診断レポート)
* `新機能` 3-Probe Debugger プラグイン経由で, VS Code などデバッグアダプタープロトコル (DAP) に対応したデバッガーでスクリプトをデバッグ可能: AutoJs6 スクリプト (.ts/.tsx を含み, ブレークポイントは TypeScript ソースの行番号に従う) は, ブレークポイント (条件付きブレークポイント, ヒット回数ブレークポイント, ログポイントを含む), ステップ実行, 一時停止, コールスタック, 変数の表示と変更, 式の評価と補完, 例外時の一時停止に対応し, デバッガーはデバッグサービスをオンにした後に開始したスクリプトにアタッチでき, engines.execScript/execScriptFile で起動した子スクリプトも一緒にデバッグ可能; Node.js スクリプト (.ts/.mts/.cts のエントリーと Node プロジェクトを含む) は Node.js 組み込みのデバッガーでデバッグし, ブレークポイントと一時停止の行番号はディスク上のファイルと一致し, engines で起動した AutoJs6 の子スクリプトも子ターゲットとしてデバッグ可能 (3-Probe Debugger プラグイン 1.0.0 以降が必要; VS Code でのデバッグには VSCode プラグイン 1.3.0 以降が必要; Node.js スクリプトのデバッグには Node.js Runtime プラグイン 2.2.0 以降も必要) _[`issue #62`](https://github.com/SuperMonster003/AutoJs6/issues/62)_
* `新機能` 3-Probe Debugger プラグイン経由で AutoJs6 スクリプトをデバッグする際にデータブレークポイントに対応: デバッガーの変数ビューからオブジェクトのプロパティ, 配列の要素, ローカル変数, クロージャ変数, グローバル変数を監視でき, 値が書き込まれると書き込んだ文の次の文で一時停止し, 新しい値と書き込んだ行を表示; 条件 (新しい値は $newValue で参照可能) とヒット回数に対応し, スクリプトごとに最大 32 個; ローカル変数の関数が戻る, プロパティが削除される, 配列が短くなるといった場合はデータブレークポイントが無効になる; デバッグ中のスクリプトに属さないスレッド (他のスクリプトなど) による書き込みでは一時停止せず, デバッグコンソールに通知のみを表示 (3-Probe Debugger プラグイン 1.1.0 以降が必要)
* `新機能` ホームドロワーに "デバッグサービス" スイッチを追加, 3-Probe Debugger プラグインのデバッグサービスを開始または停止し, VS Code などのデバッガーから接続してスクリプトをデバッグ可能 (実行中はポートと, "バックグラウンドの動作が制限されています" などのプラグインの警告を表示; プラグインが未インストール, 未有効化, または互換性がない場合は案内を表示; スイッチがオンの間にプラグインがシステムに強制停止されると自動で起こして再接続し, すぐに復帰できない場合は "強制停止済み, アクティベーションが必要" と表示; バックグラウンド制限時と強制停止時はこの項目からプラグインのアプリ情報を開ける); "クライアントモード" と "サーバーモード" のダイアログに "開発接続でデバッグサービスを自動開始" オプションを追加 (既定でオン; デバッグサービスを手動で停止すると, 再び開始するまで自動では開始しない) (3-Probe Debugger プラグインが必要)
* `新機能` ファイルマネージャーのスクリプトメニューとエディターの "デバッグ" メニューに "デバッグ実行" を追加, .js/.ts/.tsx スクリプトをデバッガーの接続を待ってから実行 (待機中は残り時間を表示し, キャンセルまたはそのまま実行が可能; デバッグ中のスクリプトが engines.execScript/execScriptFile で起動した子スクリプトも一緒にデバッグ可能) (3-Probe Debugger プラグインが必要)
* `新機能` コードエディターでデバッグ中に下部にデバッグパネルを表示, サマリー行, 画面の半分, 画面の大部分の三段階にドラッグで切り替え可能 (サマリー行には停止した位置, スレッド, 理由を表示; キーボード表示中は一時的に折りたたみ), "変数", "監視", "コールスタック", "ブレークポイント" の四ページ構成: 変数はローカル, クロージャ, グローバルに分けて階層ごとに展開 (大きな配列はインデックスの範囲ごとにまとめる), 長押しで値のコピーや変更が可能; 監視式は追加, 編集, 削除が可能で, 一時停止のたびに更新し, 先頭行には常にカーソル位置の値を表示; コールスタックは各スレッドの状態と呼び出しフレームを一覧表示し, スレッドやフレームをタップするとその位置へ移動して変数を切り替え (別ファイルのフレームはそのファイルを読み取り専用で表示, 内部フレームはグレー表示); ブレークポイントページではブレークポイントの有効化, 無効化, 削除, その行への移動が可能で, ブレークポイントには条件とヒット回数を設定でき, 停止せずにログだけを出力するログポイントにもできる ("デバッグ" メニューの "ブレークポイントを編集..." から, 行番号の長押しでも可; Ace エンジンでは Ace Editor プラグイン 2.51.0 以降が必要で, マウスでは行番号を右クリック); ブレークポイントと監視式はファイルごとに保存され, ファイルを開き直しても残る (従来の下部デバッグバーはパネルに統合)
* `新機能` コードエディターのデバッグパネルでデータブレークポイントに対応: "変数" ページで変数を長押しして "値が変わったら一時停止..." を選ぶと, 値が書き込まれたときに書き込んだ文の次の文で一時停止し, 条件 (新しい値は $newValue で参照可能) とヒット回数も設定可能; 監視できない変数 (getter / setter プロパティ, 配列の length, Java オブジェクトなど) はその理由を表示; "ブレークポイント" ページではデータブレークポイントを別グループで一覧表示し, 有効化, 無効化, 編集, 削除が可能で, 無効になった場合 (ローカル変数の関数が戻った場合など) は理由を表示; データブレークポイントで一時停止するとサマリー行に変更された場所, 新しい値, 書き込んだ行を表示; データブレークポイントは今回のデバッグでのみ有効で, ファイルとともに保存されず, 最大 32 個
* `新機能` debugging モジュール ($debugging とも表記可能), スクリプトが自身がデバッグ中かどうかを知るためのもの: isAttached はデバッガー (エディター, または 3-Probe Debugger プラグイン経由で接続したデバッガー) がアタッチされているかを判定, waitForAttach はデバッガーがアタッチされてブレークポイントが設定されるまで待ってから続行, breakpoint はアタッチ中に呼び出し位置で一時停止, on/once/off はアタッチ, デタッチ, 一時停止, 再開を監視 (AutoJs6 スクリプトのみ, Node.js スクリプトは inspector モジュールを使用可能; デバッグが無効またはプラグイン未インストールの場合, waitForAttach はタイムアウト後に false を返し, ほかのメソッドは何もしない; パッケージアプリでは常に未アタッチとして扱う) (参照: サンプルコード > 3-Probe Debugger)
* `新機能` speech.prepare/prepareAsync/release メソッド, 最初の音声認識やウェイクワードの前に音声エンジンを読み込んでスクリプト終了まで保持し, その後のモデル読み込み待ちをなくすために使用; speech.listen/wake メソッドが keepLoaded オプションに対応, セッション終了後もエンジンを保持; speech.wake メソッドが background オプションに対応, ウェイクワードセッションを常時ウェイクワードと一緒にバックグラウンドで動かし, ほかの音声認識の間は一時停止して終了後に再開 (paused/resumed イベント); speech.resident オブジェクト, 常時ウェイクワードのウェイクワードと動作の読み書き, オンとオフの切り替え, すべての検出の受け取りに使用 (3-Macaw Speech 1.6.0 以降が必要) (参照: プロジェクト文書 > [音声](https://supermonster003.github.io/AutoJs6-Documentation/#/speech))
* `新機能` 3-Macaw Speech プラグインの常時ウェイクワードに "スクリプトを実行" を設定可能に: ウェイクワードを検出すると, バックグラウンドやロック中でも AutoJs6 が指定のスクリプトをそのまま実行し, スクリプトは engines.myEngine().execArgv (keyword, matchedText, arguments, timeMillis, source) からウェイクワードなどの情報を読み取れます (3-Macaw Speech 1.6.0 以降が必要)
* `新機能` speech.recognize/recognizeAsync/listen メソッドが timestamps オプションに対応 (speech.wake メソッドでは thenListen 内で指定), 認識結果の各セグメントと final イベントで単語ごとの開始時刻と終了時刻 (words) を取得し, 字幕の作成などに使用 (3-Macaw Speech 1.7.0 以降が必要, プラグインが古い場合は通常どおり認識して警告を表示) (参照: プロジェクト文書 > [音声](https://supermonster003.github.io/AutoJs6-Documentation/#/speech))
* `新機能` speech.wake メソッドが autoYield オプションに対応, ほかのアプリ (録音アプリやキーボードの音声入力など) が録音している間はマイクを譲り, 録音が終わると再開; ウェイクワードセッションの pause/resume メソッドと speech.resident オブジェクトの pause/resume メソッドおよび paused プロパティ, ウェイクワードの検出を一時停止してマイクを解放するために使用; speech.resident.set メソッドが autoYield に対応, ほかのアプリの録音中に常時ウェイクワードがマイクを譲るかどうかを設定; ほかのアプリが録音していてプラグインがマイクを開けない, または無音しか受け取れない場合のエラーコードは MICROPHONE_BUSY (3-Macaw Speech 1.7.0 以降が必要) (参照: プロジェクト文書 > [音声](https://supermonster003.github.io/AutoJs6-Documentation/#/speech))
* `新機能` ファイルマネージャーにお気に入りを追加, よく使うディレクトリとファイルを固定可能: パスメニューの "お気に入り" で開き, 項目にはファイル一覧と同じボタンとメニューを表示, 長押しでドラッグして並べ替え, 右にスワイプでピン留め, 左にスワイプで削除 (いずれも元に戻せる), ページのメニューから現在のディレクトリの追加やお気に入りのクリアが可能; パスメニューの "お気に入り追加" とホームのファイルタブの浮動ボタンメニューの "お気に入りに追加" で現在のディレクトリを追加し, 追加済みのときはお気に入りの解除に切り替わる (最大 50 件で, 上限に達するとピン留めしていない最初の項目と置き換え; パスが存在しなくなった項目はグレー表示で残る; お気に入りは設定と一緒にエクスポート) (場所: ファイル / ディレクトリのメニュー > お気に入りに追加, パスメニュー > お気に入り追加 / お気に入り, ホームのファイルタブの浮動ボタンメニュー > お気に入りに追加)
* `新機能` ファイルマネージャーに最近使用した項目を追加, 最近開いたファイルと移動したディレクトリを表示: パスメニューの "最近使用" で開き, 並べ替え, ピン留め, 削除はお気に入りと同じ (ファイルとディレクトリを各 10 件まで保持し, ピン留めした項目は数えない; ディレクトリには "フォルダーを記録" が必要で既定はオフ; メイン画面のファイルページとフローティングウィンドウのスクリプト一覧で記録を共有し, ファイル選択ダイアログでは記録しない; パスが存在しなくなった項目は自動で削除; 記録は設定と一緒にエクスポート) (場所: 設定 > ファイルエクスプローラー > 最近使用した項目を記録 / フォルダーを記録)
* `新機能` ファイルマネージャーにお気に入りと最近使用のタップ動作の設定を追加, 項目をタップしたときの動作を既定の動作 (ディレクトリまたはファイルを開く), ファイルの場所へ移動 (項目のあるディレクトリを開き, その項目までスクロールして強調表示), 毎回確認する (既定; "今後確認しない" をオンにすると選択を記憶) から選択可能 (場所: 設定 > ファイルエクスプローラー > お気に入りと最近使用のタップ動作, お気に入り / 最近使用ページのメニュー > タップ動作)
* `新機能` ファイルマネージャーのファイル一覧が複数列での表示に対応: 一覧の幅が 600dp 以上になると自動的に 300dp ごとに 1 列 (カテゴリの見出しは行全体を使用; 画面の回転や分割画面に合わせて列数を調整); メイン画面のファイルページでは "マルチカラム表示" で縦向きと横向きの固定の列数を個別に設定することも可能 (既定は自動; 固定の列数は画面に収まる列数を超えず, 1 列あたり 90dp 以上で, 例えば幅 418dp のスマートフォンでは縦向き最大 4 列, 横向き最大 10 列, 一覧が狭いとき (分割画面など) は減少し, "マルチカラム表示" ダイアログではその向きの上限を超える列数をグレー表示; 一覧の幅が高さより大きい場合は横向きとして扱い, 分割画面でも同様; 列が狭いと行のボタンは詳細メニューに移り, アイコン, 更新日時, サイズの順に非表示になるが, ファイル名は常に表示; ファイル選択ダイアログとフローティングウィンドウのスクリプト一覧は自動の列数のみ) (場所: パスメニュー > マルチカラム表示, 設定 > ファイルエクスプローラー > マルチカラム表示)
* `新機能` ファイルマネージャーのメイン画面のファイルページ, プラグインセンター, ホームのプラグインタブの一覧がピンチに対応: ピンチインで 1 列増え, ピンチアウトで 1 列減り ("分割" ではペイン数, "分割 + タイル" ではペインごとの列数が増減; "マルチカラム表示" ダイアログの "2 本の指を広げたとき" で逆の方向に変更でき, ファイルマネージャーとプラグインセンターで共通), 一覧は 2 本の指の下の項目を中心にすぐに並び直され, 指を離すと現在の向き (縦向きまたは横向き) の設定として保存; ピンチ中は一覧の下部にフローティングバーが表示され, そこで表示モード ("タイル", "分割", "分割 + タイル") を切り替えたり, スライダーで現在のモードの数 (列数は "自動" を含み, ペイン数は含まない) を調整したり, ボタンで "マルチカラム表示" ダイアログを開いたりでき, 約 3 秒操作がないと自動的に非表示になり, システムのユーザー補助設定で操作に必要な時間が長く設定されている場合はそれに合わせて延長 (数はその向きに収まる上限を超えない; ピンチ後に元の数に戻した場合は "自動" の設定を維持; フローティングバーは浮動ボタンと複数選択ツールバーの上に表示; 一覧の更新中はピンチに反応せず, ピンチによってプルして更新, ページの切り替え, 長押しによる複数選択が起動することはない)
* `新機能` ファイルマネージャーのメイン画面のファイルページがペインの分割に対応: "マルチカラム表示" ダイアログの表示モードに "分割" と "分割 + タイル" を追加し, ファイルページに複数のペインを並べて表示でき, 各ペインはそれぞれのディレクトリ, パスバー, パスメニュー, スクロール位置, 戻る / 進むの履歴を持ち, あるペインがアーカイブ内にあるときや Shizuku / Root でディレクトリにアクセスしているときも他のペインは通常どおり使用可能; 最後に触れたペインがアクティブなペインとなり (複数のペインがあるときはそのパスの行をテーマカラーで表示), 浮動ボタン, ツールバーの検索, 戻るキーはアクティブなペインに作用; ペイン数は縦向きと横向きで個別に設定でき, 1 ペインあたり 180dp 以上で (例えば幅 418dp のスマートフォンでは縦向き最大 2, 横向き最大 5), ページが狭いとき (分割画面など) は減少し, 広くなると減らしたペインがディレクトリごと戻る; "分割 + タイル" では各ペインをさらに "ペインごとの列数" で分割; 複数選択できるのは同時に 1 つのペインのみで, 複数のペインがあるときは複数選択ツールバーをページ全体の幅で表示; "2 番目以降のペインの起動時ディレクトリ" の設定で, AutoJs6 の再起動後に 2 番目以降の各ペインが開くディレクトリを "作業ディレクトリ" (既定), "前回のディレクトリ", ペインごとに設定する "カスタムディレクトリ" から選択可能 (設定がない場合やディレクトリが存在しない, 読み取れない場合は作業ディレクトリを開き, 1 番目のペインは常に作業ディレクトリを開く); 画面の回転などでページが再作成されても各ペインは元のディレクトリを維持 (隠しファイル, ファイル拡張子, 並べ替えなどの表示設定はすべてのペインに適用; ファイル選択ダイアログとフローティングウィンドウのスクリプト一覧は分割しない) (場所: パスメニュー > マルチカラム表示, 設定 > ファイルエクスプローラー > マルチカラム表示 / 2 番目以降のペインの起動時ディレクトリ)
* `新機能` ファイルマネージャーのメイン画面のファイルページを分割しているとき, ペイン間で直接コピーと移動が可能: ファイルメニューとフォルダーメニューの "コピー先" / "移動先" の後に "別のペインにコピー" / "別のペインに移動" を追加し, 複数選択ツールバーの主なボタンを "別のペインにコピー", "別のペインに移動", "削除" に変更 (従来の "コピー先" / "移動先" は "詳細" に移動); フォルダー選択ダイアログを表示せず, もう一方のペインの現在のディレクトリへ直接コピーまたは移動し, 完了後は両方のペインを更新; ペインが 3 つ以上のときは先に対象のペインを選択; 対象のペインのディレクトリが開いている途中, 開けなかった, アーカイブを閲覧中, サンプルディレクトリ, 書き込めないのいずれかの場合はボタンを淡色表示し, タップすると理由を表示; 両方のペインが同じディレクトリのときはコピーでは番号付きの名前を使い, 移動は行わない; 対象に同名のファイルがある場合は先に上書きを確認し, 上書き前に通常どおりバージョンのスナップショットを保存; Shizuku / Root でディレクトリにアクセスしているペインもコピー / 移動の元または先にできる; 新しいメニュー項目は 2 つ以上のペインに分割しているときのみ表示し, "メニュー項目のカスタマイズ" で並べ替えと非表示が可能 (場所: ファイル / フォルダーメニュー > 別のペインにコピー / 別のペインに移動, 複数選択ツールバー)
* `新機能` プラグインセンターとホームのプラグインタブのプラグイン一覧が分割表示に対応: "マルチカラム表示" ダイアログまたはピンチ中のフローティングバーで "分割" を選ぶと, 一覧が複数のペインに分かれて横に並び (既定は 2 つ, 縦向きと横向きで個別に設定可能), 各ペインがそれぞれのカテゴリー, フィルター, 並べ替え, 検索, スクロール位置を持つため見比べに便利; "分割 + タイル" を選ぶと各ペインがさらに "ペインごとの列数" で列に分かれる (既定は自動). ツールバーの検索, フィルター, 並べ替えは最後に触れたペインに作用し, そのペインの上端にテーマカラーの細い帯が表示され, 検索欄にはそのペインの検索キーワードが表示 (ペインの幅は 1 つあたり 180dp 以上, 例えば幅 418dp のスマートフォンでは縦向き最大 2 ペイン, 一覧が狭いときはペイン数を減少; 検索を閉じるとすべてのペインの検索キーワードを消去; 一覧上部の案内 (更新できるプラグインの数など), プルして更新, 長押しによる複数選択は各ペインで共通で, 選択したプラグインはどのペインでも選択済みとして表示; 画面を回転してもペインはそのまま; 右から左に書く言語ではペインの左右が入れ替わる; "保留中のプラグイン" ページとプラグインインストールウィザードは分割されない) (場所: プラグインセンターのメニュー > マルチカラム表示, プラグインセンターのメニュー > グローバル設定 > マルチカラム表示)
* `新機能` ファイルマネージャーに "メニュー項目のカスタマイズ" ページを追加, ファイルメニューとフォルダーメニューの項目の並び順, 表示, グループを調整可能 (長押ししてドラッグで並べ替え; グループは最大 3 階層のサブメニューで, 作成, 名前の変更, 削除が可能, "その他" はプリセットグループ; プラグインの項目には提供元プラグインの名前とアイコンを表示; 2 つのメニューは 1 つのレイアウトを共有し, ワンタップで既定に戻せる; レイアウトは設定と一緒にエクスポート) (場所: ファイル / フォルダーメニュー > その他 > メニュー項目のカスタマイズ, 設定 > ファイルエクスプローラー > メニュー項目のカスタマイズ)
* `新機能` ファイルメニューとフォルダーメニューにプラグインごとの最上位メニューを追加し, プラグインのアクションをその中にまとめた (メニュー名はプラグインが指定し, 指定がない場合はプラグイン名; プラグインをアンインストールしてもメニューのレイアウトは保持され, 再インストールすると元に戻る; "AutoJs4 で実行" と "AutoJs4 で実行して比較" は "AutoJs4" メニューにまとめ, AutoJs4 Runtime プラグインがインストールされている場合のみ表示; 複数選択ツールバーのプラグインアクションはボタンを使わず, すべて "詳細" に並べる, 同名の項目にはプラグイン名を付ける)
* `新機能` ファイルマネージャーが 3-Tally Sheet プラグインによる xlsx/xlsm/xls/csv/tsv のスプレッドシートファイルの表示に対応 (アーカイブ内の 256 MB 以下のスプレッドシートは読み取り専用で開く; プラグインが未インストールの場合はプラグインセンターでのインストールを案内し, 他のアプリで開くことも可能; プラグインインストールウィザードの "ファイルマネージャー" カテゴリーにこのプラグインを表示)
* `新機能` ファイルマネージャーが 3-Tally Sheet プラグインによる ods のスプレッドシートファイルの表示と, スプレッドシートツール (xlsx, csv または画像への変換, ワークシートごとの分割と結合) の使用に対応 (3-Tally Sheet プラグイン 1.1.0 以降が必要; プラグインのバージョンが古い場合, ods ファイルは他のアプリで開く)
* `新機能` ファイルマネージャーが 3-Paper PDF プラグインによる PDF ファイルの表示に対応 (PDF ファイルをタップするとプラグインのビューアーで開き, アーカイブ内の 512 MB 以下の PDF ファイルも直接開ける; プラグインが未インストールまたは無効の場合はプラグインセンターでのインストールを案内し, 他のアプリで開くことも可能; プラグインインストールウィザードの "ファイルマネージャー" カテゴリーにこのプラグインを表示)
* `新機能` ファイルマネージャーで PDF ファイルの "3-Paper PDF" メニューに "検索可能な PDF を作成" を追加, スキャンした PDF に文字認識をかけ, テキストの検索とコピーができるコピーを同じフォルダーに保存 (ページ範囲, 認識解像度, 認識エンジンを選択可能, ページごとの進捗を表示し, いつでもキャンセル可能; パスワード付きの PDF もフォームでそのままパスワードを入力でき, コピーはパスワードなしで保存; OCR プラグインがない場合はプラグインセンターでのインストールを案内) (3-Paper PDF プラグイン 1.1.0 以降と任意の OCR プラグインが必要)
* `修正` 必要なプラグインの案内, プラグイン更新などのダイアログでボタンの文字と背景のコントラストが不足する問題 (ダイアログの明暗テーマとシステムリソースのモードが異なる場合を含む); 既定およびリソース由来のボタン色を実際の背景に合わせて自動調整し, スクリプトが明示的に指定したボタン色は維持
* `修正` "署名キーを生成", "キーストアを確認", "AutoJs6 の設定を管理" ページのエクスポート時の "認証情報のパスワード", ファイルマネージャーの "検索可能な PDF を作成" などのダイアログで, エラーメッセージを表示している入力欄の下線がテーマカラーのままで, エラー色になったラベルやメッセージと揃わない問題
* `修正` アプリアイコンのショートカットメニューで "プラグイン" が "ショートカットのバックアップ" に置き換わる問題, プラグインセンターへの入口を復元し, アイコンとラベルのスタイルを統一
* `修正` ライトテーマでツールバー右上のメニューの使用できない項目が使用できる項目と同じ色で表示され, 区別しにくい問題 (更新できるプラグインがないときのプラグインセンターのメニューの "すべて更新 (0)" など)
* `修正` 夜間モードが "システムに従う" のとき, AutoJs6 が実行されていない間にシステムの明暗テーマを切り替えてから AutoJs6 を開くと, プラグインセンターなどの画面の一部のアイコンと色が切り替え前のテーマのまま表示される問題
* `修正` 設定画面, デベロッパーオプションなどの画面とパッケージ化されたアプリの設定画面で, RTL レイアウトに英語など左から右に書く文字を表示するとカテゴリの見出し (例: "外観") が左寄せになり, 設定項目と揃える方向が逆になる問題 (AutoJs6 が翻訳されていないヘブライ語などの RTL 言語をシステム言語にした場合や, パッケージ化時の "残す言語" にアラビア語を含めず端末の言語がアラビア語の場合など)
* `修正` RunIntentActivity で file:// 接頭辞のないローカルパスからスクリプトを起動するとファイルを処理できない問題 _[`issue #587`](https://github.com/SuperMonster003/AutoJs6/issues/587)_
* `修正` app.startActivity / app.intent / app.intentToShell の data, action, flags, extras オプションに実行時に連結した文字列 (例: "mqqwpa://im/chat?uin=" + uin) を渡すと無視されるかエラーになり, 対象アプリが開くだけで指定したページに移動できない問題 _[`issue #587`](https://github.com/SuperMonster003/AutoJs6/issues/587)_
* `修正` events モジュールのキー / タッチ / ジェスチャー / 通知 / Toast イベントリスナーがスクリプトのメインスレッドではなく UI スレッドで実行され, リスナー内で click を呼び出すとアプリが応答しなくなり, findOne などのブロッキングメソッドがエラーになる問題 _[`issue #590`](https://github.com/SuperMonster003/AutoJs6/issues/590)_
* `修正` Java インターフェースとして渡された JS の関数やオブジェクト (view.setOnClickListener(function ...) のリスナー, new java.lang.Runnable でラップしてメインスレッドの Handler に渡したタスクなど) が UI スレッドで例外をスローすると AutoJs6 がクラッシュし, 有効になっていたアクセシビリティサービスもオフになる問題; そのオブジェクトを作成したスクリプトだけを終了し, そのスクリプトのコンソールに例外を出力するようになりました (プロセスと他のスクリプトは実行を続けます)
* `修正` ランチャーに戻った後, または最近のタスクからアプリに戻った後, currentPackage / currentActivity / currentComponent がしばらく以前のアプリやランチャーを返し続ける問題 _[`issue #585`](https://github.com/SuperMonster003/AutoJs6/issues/585)_
* `修正` Shizuku のユーザーサービスが予期せず終了した後 (システムに終了された場合など), currentPackage / currentActivity / currentComponent が DeadObjectException などの例外をスローしてスクリプトが中断する問題; デフォルトの自動モード (Shizuku, Root, アクセシビリティサービスの順に試す) はエラーになったソースをスキップして次のソースを試し, どれからも値を取得できない場合は空文字列を返すようになりました (モードを明示的に指定した場合は引き続き例外をスローする)
* `修正` リスナーの実行時間がイベントの到着間隔より長いとき (出力し続ける shell.spawn のプロセスに対する遅い output イベントリスナー, files.batchRename の進捗コールバックなど), setTimeout / setInterval タイマーがいつまでも実行されない問題
* `修正` 複数のスクリプトやエンジン (engines.execScript で起動した子スクリプト, Node.js / Bun スクリプト, web.enableDisplayCapture で getDisplayMedia を有効にした Web ページ, およびアクセシビリティのスクリーンショットが使えないときの MCP Server / 3-Stove Agent の画面キャプチャを含む) が同時に画面をキャプチャすると互いに中断し合い, キャプチャが失敗して画面キャプチャ権限ダイアログが何度も表示される問題 _[`issue #551`](https://github.com/SuperMonster003/AutoJs6/issues/551)_
* `修正` 一部のシステム (HyperOS など) で, 画面キャプチャの開始後に別の画面ミラーリングや画面録画 (scrcpy など) が開始, 終了, または画面回転時にディスプレイを再作成すると, captureScreen が毎回約 10 秒待ってから古い画面を返す問題 (フレームが止まってから約 2.5 秒以内にセッションを終了し, 同じキャプチャで画面キャプチャを再要求するようになりました. "プロジェクトメディアアクセス" が許可されている場合は確認不要)
* `修正` 非同期の画面キャプチャ (requestScreenCapture の isAsync オプション) を停止したとき, 画面が回転したとき, または別の画面キャプチャ要求に置き換えられたときに, AutoJs6 がまれにクラッシュする問題
* `修正` Shizuku が実行中で AutoJs6 に権限を付与しているのに, 最初の shizuku コマンドを実行するまで shizuku.state の hasService が false のままになることがある問題 (AutoJs6 を終了して再度開いた後や, Shizuku が AutoJs6 より後に起動した場合など); 現在は shizuku.state, hasService または isOperational を読み取るとバックグラウンドで Shizuku ユーザーサービスをバインドし, ユーザーサービスのプロセスが起動すると (通常約 2 秒) hasService は true になる
* `修正` Shizuku が AutoJs6 にまだ接続していないとき (AutoJs6 の起動直後や Shizuku が実行されていないときなど) に shizuku コマンドを実行すると "Shizuku にアクセスする権限がありません" と報告されていた問題 (現在は接続を最大 3 秒待ち, それでも接続されない場合は "Shizuku が実行されていないか, まだ接続されていません" と表示); ホームのドロワーにある "Shizuku のパーミッション" 項目にはこのとき "実行されていないか, まだ接続されていません" と表示
* `修正` "使用統計へのアクセス" が付与済みでも app op が既定のままの場合 (adb の pm grant コマンドで付与した場合など), ホームのドロワーと権限ウィザードで未付与と表示され, auto.setFlags で useUsageStats を有効にすると権限がないと報告して設定ページを開いていた問題
* `修正` システムのプロキシをオン, オフまたは変更した後も http モジュールのリクエストが以前に確立した接続を使い続け, 直接接続または元のプロキシ経由で送信され続ける問題, および client.proxy を null にするとシステムのプロキシに従わず直接接続する問題
* `修正` Rhino エンジンで async 関数内の Error オブジェクトの呼び出しスタック (new Error().stack など) を読み取ると ArrayIndexOutOfBoundsException が発生することがある問題 (主に最初の await より前)
* `修正` Node.js プロジェクトの実行中にエディターで保存したソースファイルが, 実行終了後に実行開始時の内容へ戻されていた問題 (現在は実行終了時にスクリプト自身が変更したファイルだけを書き戻し, 実行中に外部で変更されたファイルは書き戻さずにログに一覧表示)
* `修正` プラグインセンターとそのサブページでアイコンからリストのスクロールやホームタブの切り替えを開始すると, 長押し操作が誤って発動する問題
* `修正` ホームのプラグインタブの浮動ボタンメニューで "プラグインセンター" のアイコンが他の項目のアイコンより明らかに小さい問題
* `修正` ホームのファイルタブとプラグインタブの浮動ボタンメニューで, 閉じている途中に浮動ボタンを再びタップして開くと, メニューの項目が表示されずタップもできない問題
* `修正` ホームを開いた直後にプラグインタブに切り替えると (ホームを開いた直後にタブを切り替えるスクリプトなど), AutoJs6 がクラッシュすることがある問題
* `修正` ホームがプラグインタブで再作成された後 (夜間モードの切り替え後など), 他のタブに切り替えても浮動ボタンを長押しするとプラグインセンターが開く問題
* `修正` ホーム画面に歓迎メッセージが表示されている間, 画面が再描画され続け (約 60 フレーム/秒), 電池の消費が増える問題
* `修正` プラグインセンターで新しくインストールしたプラグインのスイッチが自動有効化の完了前にオフと表示され, その間に AutoJs6 が終了する (強制停止やシステムによる回収など) と, そのプラグインがその後ずっとオフのままになる問題
* `修正` プラグインセンターでプラグインのスイッチをオンにした直後に AutoJs6 がシステムに終了されると, プラグインの有効状態が保存されなかった問題
* `修正` プラグインの署名を一時的に読み取れないとき (上書きインストール中など), プラグインセンターが有効なプラグインを恒久的に無効にしていた問題
* `修正` プラグインセンターが一時的にプラグインに接続できなかった後 (システムがバックグラウンドで起動したプラグインのプロセスを終了した場合など), スクリプトからそのプラグインを呼び出すと "プラグインセンターで有効になっていない" と報告され続け, プラグインセンターを開き直すまで回復しなかった問題 (現在はスクリプトの呼び出し時にまずプラグインへ再接続し, 応答があれば有効に戻す. それでも接続できない場合は, プラグインセンターが一時的に無効にしたことと対処方法を表示)
* `修正` プラグインセンターが, より新しいバージョンの AutoJs6 を必要とするプラグイン更新を提示し, 更新後にプラグインを有効にできなくなる問題 (現在は AutoJs6 のバージョンが要件を満たすまでこうした更新を提示せず, "すべて更新" と更新パッケージの事前ダウンロードにも含めない. こうしたプラグインをインストールする前には必要なバージョンを示して確認し, プラグインインストールウィザードでは選択不可)
* `修正` pinyin や opencc などのモジュールで, プラグインがインストール済みかつ有効なのに接続できないとき, プラグインが見つからないと報告されていた問題 (現在は利用可能な有効なプラグインが見つからないことを接続エラーとともに表示)
* `修正` ARM バイナリ変換に対応した x86_64 エミュレーター (MuMu Player など) で, images.initOpenCvIfNeeded() や画像検索など OpenCV を使う機能が "Unable to load the OpenCV plugin runtime" で失敗する問題 (現在は OpenCV のランタイムとプラグインセンターがダウンロードするプラグインのパッケージで AutoJs6 プロセスの ABI を優先し, スマートフォンでの動作は変わらない. それでも読み込みに失敗した場合は元のエラー, プロセスの ABI, 端末の ABI 一覧, 選択した ABI をエラーに示し, インストールされた AutoJs6 のパッケージがエミュレーターのネイティブ ABI と一致しないときは対応する ABI の AutoJs6 パッケージのインストールを案内)
* `修正` ARM バイナリ変換に対応した x86_64 エミュレーターで, ImageQuant と 3-Block Compose プラグインが AutoJs6 プロセスの ABI ではなく端末の ABI の順序でネイティブライブラリを選ぶため, AutoJs6 が ARM 版として動作しているとき (arm64-v8a の AutoJs6 パッケージをインストールした場合など) にプラグインを読み込めない問題 (現在は AutoJs6 プロセスの ABI を優先し, スマートフォンでの動作は変わらない. プラグインセンターと "すべて更新" も, AutoJs6 プロセス内で読み込まれるプラグインが本機に適しているかをプロセスの ABI で判断し, ダウンロードや有効化の前にプロセスの ABI と共通するものがない場合は理由を示す)
* `修正` プラグインインストールウィザードで, プラグインのインストールが完了する直前に "インストールを停止" をタップすると, 実際にはインストールされたプラグインが結果でキャンセル扱いになる問題
* `修正` 端末に APK のインストーラーとして登録された別のアプリ (アプリの凍結ツールや MT Manager など) があると, プラグインインストールウィザード, プラグインセンター, ファイルマネージャーなどからシステムのインストーラーで APK をインストールするたびに, 先にアプリの選択画面が表示される問題 (システム標準のインストーラーに直接渡すように変更)
* `修正` プラグイン更新の詳細がアプリの言語で読み込まれず Markdown が整形されない問題, およびリリース履歴の内容が空になるか一部のバージョンが表示されない問題
* `修正` MCP サーバーのスイッチをオンにした後, 起動完了前にオフにすると MCP Server プラグインがサービスを実行し続け, その後 AutoJs6 を再起動するまで再びオンにしても毎回起動に失敗する問題
* `修正` MCP サーバーのスイッチがオンのときに MCP Server プラグインがシステムに強制停止されると (ColorOS などのシステムが最近のタスクやバックグラウンドアプリを消去したときなど), スイッチがオフになり "アクティベーションが必要" と表示される問題; AutoJs6 がプラグインを自動で起こして再接続するように変更 (続けて停止された場合は間隔を毎回延ばし, 最長 30 分; AutoJs6 がバックグラウンドにあり浮動ウィンドウの権限がない場合は, フォアグラウンドに戻ったときに復帰), 復帰できない間は "強制停止済み, アクティベーションが必要" と表示し, スイッチをタップすると理由と実行を維持するための設定の案内を表示して MCP Server のアプリ情報ページを直接開ける; AutoJs6 で手動でオフにしたスイッチは自動で復帰しない
* `修正` ホームのドロワーの MCP サーバー項目やプラグインセンターから MCP Server の設定を開くと, プラグインセンターでそのプラグインのスイッチを一度も切り替えていない場合, MCP Server 自身の設定ページではなくプラグインセンターのプラグイン設定ページが開く問題 _[`MCP Server #3`](https://github.com/SuperMonster003/AutoJs6-Plugin-MCP-Server/issues/3)_
* `修正` システムが AutoJs6 と MCP Server プラグインの接続をブロックしたため (vivo, ColorOS, Flyme などのシステムの関連起動の制限など) MCP サーバーのスイッチの起動に失敗したとき, プラグインセンターでプラグインの状態を確認することと設定でポートを確認することしか案内しない問題; "システムが接続をブロック" と表示し, システム設定で他のアプリによる MCP Server の起動 (関連起動) とバックグラウンド実行を許可する必要があることを説明して, MCP Server のアプリ情報ページを直接開けるように変更 (Flyme では "スマホマネージャー > 権限管理 > バックグラウンド管理" で MCP Server を "バックグラウンド実行を許可" に設定するよう案内し, そのページを直接開く) _[`MCP Server #3`](https://github.com/SuperMonster003/AutoJs6-Plugin-MCP-Server/issues/3)_
* `修正` ホームのドロワーの MCP サーバースイッチが MCP Server プラグインの有効化を案内したとき, Flyme で最初に "有効化" をタップしてもプラグインが動作せず, もう一度タップする必要がある問題 (システムが一度も起動したことのないアプリの初回起動前に権限確認ページを挟み, その後の起動をブロックする); 有効化から約 1 秒後にプラグインがまだ動作していない場合は自動でもう一度起こすように変更 ("デバッグサービス" スイッチの "有効化" も同様) _[`MCP Server #3`](https://github.com/SuperMonster003/AutoJs6-Plugin-MCP-Server/issues/3)_
* `修正` システムが公式プラグインへの接続を直接拒否したとき (一部のシステムやファイアウォールのルールがアプリ間の接続をブロックする場合), プラグインのプロセスが動作していないときのようにプラグインを起こしてから再接続せず, すぐに接続失敗を表示する問題; プラグインを起こして一度だけ再接続し, それでも拒否された場合にのみ原因を表示するように変更 (サードパーティ製プラグインは変更なし)
* `修正` システムが公式プラグインへの接続をブロックしたとき (Flyme でプラグインが "バックグラウンド実行を許可" に設定されていない場合など), スイッチ (ホームのドロワーの MCP サーバースイッチなど) を一度タップするとプラグインを二度起こし, 約 6 秒後にようやく原因を表示する問題; 効果のなかった起動から 5 秒以内はそのプラグインを再び起こさず, 一度のタップで一度だけ起こすように変更 (ColorOS などプラグインのプロセスが動作していないときに接続を拒否するシステムでは起動が有効なため影響なし)
* `修正` プラグインセンターで公式プラグインを有効にするとき, システムが AutoJs6 とプラグインの接続をブロックすると (vivo, ColorOS, Flyme などのシステムの関連起動とバックグラウンドの制限など), エラーダイアログにプラグインへ権限の宣言を求める英語の文言, またはプラグインの有効化を勧める案内しか表示されない問題; システムが示したブロックの理由を表示し, システム設定で他のアプリによるプラグインの起動 (関連起動) とバックグラウンド実行を許可する必要があることを説明して (Flyme では "スマホマネージャー > 権限管理 > バックグラウンド管理" の "バックグラウンド実行を許可"), プラグインのバックグラウンド設定を直接開けるように変更 (Flyme ではバックグラウンド管理ページ, その他のシステムではアプリ情報ページ); システムが接続を拒否し, プラグインを起こせる場合は, まず "有効化" をタップしてプラグインを一度有効化するよう案内し, 有効化しても失敗したときに設定を開けるようにする (サードパーティ製プラグインは従来の文言のまま)
* `修正` 接続できないためにプラグインセンターがプラグインを一時的に無効にした後, リストにはスイッチがオフと表示されるだけで, 手動でオフにした場合と区別できない問題; その項目に "一時的に無効: システムが接続をブロック" または "一時的に無効: 接続できません" と表示し (列の幅が 260dp 未満の場合は名前の右端の警告アイコンで表示), タップすると理由と例外の詳細を確認でき (システムにブロックされた公式プラグインはバックグラウンド設定も直接開ける), プラグインが再び有効になるまで (手動でスイッチをオンにするか, 後で接続に成功して自動的にオンになるまで) 表示し続け, AutoJs6 の再起動後も保持するように変更; 手動でオフにしたプラグインには表示しない
* `修正` 3-Adapt A11y などのユーザー補助コンパニオンプラグインを AutoJs6 に追従する設定にしている場合, プラグインがシステムに強制停止されるかプロセスが終了されると, そのユーザー補助サービスがオフになるか動作しなくなり, プラグインを開くかシステムのユーザー補助設定で再度オンにする必要があった問題; AutoJs6 は実行中, 自身の Root, "セキュリティ設定の変更" または Shizuku の権限でサービスを再度オンにするようになり, これらの権限がない場合はプラグイン自身の権限で復帰するようまずプラグインに依頼し, 約 10 秒後もサービスが停止したままなら通知を表示して, タップでプラグインを開いて復帰できるようにする (プロセス終了後の自動復帰には Android 13 以降が必要; システム設定で手動でオフにしたプラグインのサービスは再度オンにしない)
* `修正` 3-Stove Agent が接続完了前に切断されたとき, 圧縮ファイルの閲覧で読み込み完了前に戻ったとき, またはアプリのパッケージ化を中止したときに, プラグインがその後に開いたセッションが閉じられず, AutoJs6 とプラグインの接続が解放されないままになる問題
* `修正` 3-Stove Agent プラグインで設定したスクリプトディレクトリが要件を満たさない場合 (ディレクトリが存在しない, 共有ストレージ外にある, 作業ディレクトリの親ディレクトリであるなど), 初回接続では理由を示さず 15 秒のタイムアウトだけが表示され, 接続済みの状態でディレクトリを変更したときにしか受け付けられなかったことが表示されない問題; 接続要求を受け取った時点でディレクトリを検証して理由をプラグインに返し, グローバルログにディレクトリの要件を出力するように; 作業ディレクトリそのものをスクリプトディレクトリに設定しても拒否されないように _[`issue #589`](https://github.com/SuperMonster003/AutoJs6/issues/589)_
* `修正` プラグインを呼び出す操作がプラグインの接続完了と同時にキャンセルされる (スクリプトの停止など) と, その後 AutoJs6 とプラグインの接続がアイドル時に切断されなくなる問題
* `修正` アプリのパッケージ化中に APK Builder プラグインのプロセスがシステムに一時停止される (バックグラウンドでのフリーズなど) と, パッケージ化ダイアログが現在のステップ ("未署名 APK を作成中" など) のまま何の通知もなく止まり, 12 分後にようやく失敗する問題; パッケージ化中はプラグインのプロセスがパッケージ化画面とともにフォアグラウンドの優先度を保つようになり, あるステップで 90 秒間進捗がないとダイアログに現在のステップと待機時間を表示し, 権限とシステムのバックグラウンド制限を確認するよう案内する; 署名など時間のかかるステップの実行中は, ダイアログにそのステップの経過時間と書き込み済みのサイズを表示し続け, 正常に進んでいる間は進捗なしの通知を表示しない (APK Builder Template プラグイン 1.3.0 以降が必要)
* `修正` アプリのパッケージ化を署名ステップ中にキャンセルすると, キャンセル済みと表示されず, ログに ClosedByInterruptException のエラーが出力されてパッケージ化の失敗として扱われる問題; キャンセルすると署名をすぐに中断して未完成の出力を削除し, キャンセル済みと表示するようになり, すぐに再度パッケージ化できる (APK Builder Template プラグイン 1.3.0 以降が必要)
* `修正` コードエディターで Ace エンジンを使用しているとき, エンジンの応答が遅いと変更前のテキストが保存または実行されることがあった問題 (現在はエンジンが長時間応答しない場合に "エディターエンジンが応答しません" と表示し, 今回の保存または実行を取り消す)
* `修正` AutoJs6 の実行中に Ace Editor プラグインを更新または再インストールすると, コードエディターでファイルを開くたびに Ace エンジンが 2 回読み込まれ, エディターがダークテーマを使用していてシステムの夜間モードがオフの場合は画面が一瞬白く表示されていた問題 (これまでは AutoJs6 を再起動するまで続いていた)
* `修正` Android 7.x でコードエディターが JsDroidEditor エンジンを使用しているとき, テキスト領域をタップしてもソフトキーボードが表示されなかった問題 (エディターを閉じて再度開いた場合を含む)
* `修正` Android 7.x でコードエディターのスクリプト保存時に fchmod EPERM が発生し, 外部ストレージへの名前を付けて保存もできなかった問題
* `修正` コードエディターに大量の未保存の変更があるとき, バックグラウンドに切り替えたりログページなど別のページを開いたりするとアプリがクラッシュした問題
* `修正` コードエディターが JsDroidEditor エンジンを使用しているとき, "コードを整形" がどのコードに対しても "フォーマット失敗" と表示していた問題 (6.8.0 以降), および整形で数値区切り文字 (1_000_000 など), BigInt リテラル (10n など), クラスのプライベートメンバー (#count など) が分割され, スクリプトが構文エラーになっていた問題
* `修正` ログページの "コピー" で, ログが多いとき (長いログが数千件ある場合など) に画面が固まり, 一部の端末 (Android 9 など) では何もコピーされず何も表示されない問題; 最新のログからさかのぼってクリップボードに収まる分 (約 256 KB) をコピーするように変更し, すべてをコピーできなかったときは "最新のログ N 件をコピーしました (全 M 件)" と表示して "共有" (全ログをファイルとして共有) と "ファイルにエクスポート" を選択可能
* `修正` Android 17 以降の端末でホームのドロワーにあるサーバーモードをオンにすると, スイッチが何の表示もなくすぐにオフに戻る問題 ("ローカルネットワーク" 権限がない場合は説明を表示するようになり, "許可" をタップしてシステムの案内に従って許可するとオンにできる; 一部のシステムではこの権限が "付近のデバイス" の下にある)
* `修正` LAN 検出の起動に失敗するとサーバーモードもオンにできなくなる問題 (現在は一度だけ通知し, サーバーは通常どおり待ち受ける)
* `修正` サーバーモードの実行中に端末が別のネットワーク (別の Wi-Fi など) に切り替わっても, ホームのドロワーのサーバーモードに表示されるアドレスが更新されなかった問題 (ネットワークの切り替え後に LAN 検出も登録し直すようになり, サーバーモードに表示するアドレスは Wi-Fi またはイーサネットのアドレスを優先する) _[`issue #600`](https://github.com/SuperMonster003/AutoJs6/issues/600)_
* `修正` 接続が遅いとき, VSCode または JetBrains プラグインとの間で大きなデータを転送している途中 (大きなプロジェクトの実行や保存など, 1 回の転送が約 60 秒を超える場合) に, 相手が応答していないと AutoJs6 が誤って判断して接続を切断する問題 (データの送受信が続いている間は接続を維持するように変更)
* `修正` VSCode プラグインからプロジェクトを実行するとき, project.json に packageName, versionName または versionCode が記入されていないプロジェクトが無効なプロジェクトと判定されて実行できなかった問題
* `修正` VSCode プラグインから実行したスクリプトの終了後にランタイムが回収されず, ログに "ランタイムが回収されていません" という警告が出る問題 (別のファイルとして実行したスクリプトごとに 1 つずつ残り, AutoJs6 の終了まで解放されなかった) _[`issue #597`](https://github.com/SuperMonster003/AutoJs6/issues/597)_
* `修正` 多言語 UI の一部のボタン, 権限, ログ, デバッグの文言が誤訳され, ログの復元, サーバーモード, ユーザー補助の制限付き設定, プラグイン案内などのメッセージに翻訳がなかった問題
* `修正` AI プラグイン (3-Stone AI など) を呼び出すスクリプトと 3-Stove Agent のタスクで, プラグインのプロセスが AutoJs6 に接続できない場合 (システムのバックグラウンド制限に阻まれた場合など) にリクエストのタイムアウト全体を待ってから TIMED_OUT で失敗していた問題 (3-Stove Agent のタスクでは 5 分で, モデルのタイムアウトとして表示). 現在は接続とモデルカタログの取得がそれぞれ最長 20 秒で打ち切られて直ちに失敗し, 3-Stove Agent のタスクではモデルのタイムアウトではなくモデルソースが利用できない (理由 PROVIDER_UNREACHABLE) と表示されます _[`issue #589`](https://github.com/SuperMonster003/AutoJs6/issues/589)_
* `修正` project.json の launchConfig で hideLogs, hideSplash, hideLauncher, hideLogShortcut, hideSettingsShortcut と書いたオプションが, パッケージ化されたアプリでは設定と逆に働き, プロジェクト設定を保存するたび (パッケージ化時やプロジェクト設定画面での保存など) に project.json の値が反転する (例: "hideLogs": true が false になる) 問題; すでに反転した値は自動では戻らないため, 一度確認するか, logsVisible などの書き方に変更してください _[`issue #596`](https://github.com/SuperMonster003/AutoJs6/issues/596)_
* `修正` project.json に自動では修復できない書式エラーがある場合, 一部のキー名 (launchConfig の showLogs, トップレベルの version と mainScript, build の id など) または単一引用符で書いたオプションが無視されて既定値として扱われ, node, bun, agent 内の同名のキーがプロジェクト設定として読み取られる問題 (参照: プロジェクト文書 > [キー名と読み取りの規則](https://supermonster003.github.io/AutoJs6-Documentation/#/projectConfig?id=%e9%94%ae%e5%90%8d%e4%b8%8e%e8%af%bb%e5%8f%96%e8%a7%84%e5%88%99))
* `修正` project.json に自動では修復できない書式エラーがある場合, 文字列内のエスケープ (`\"` など) が復元されず, launch や buildInfo などで書いたセクション名が保存時に launchConfig や build に変わる問題
* `修正` project.json に自動では修復できない書式エラーがある場合, キー名やセクション名をエスケープで書いた (`"\u006eame"` など), キー, 文字列値, リスト項目, セクション名を引用符なしで書いた (`name: My_App`, `assets: [a.js, b.js]` など), またはリストにコメント, セミコロン, 末尾の余分なカンマがあるオプションが無視されて既定値として扱われる問題
* `修正` プロジェクト設定画面で保存した後, ファイルマネージャーでプロジェクトの親ディレクトリに戻ると, プロジェクトフォルダーが不明な種類のファイル (疑問符のアイコンとサイズが表示され, "実行" と "編集する" ボタンがない) として表示される問題
* `修正` AutoJs6 の表示言語を切り替えた後, ファイルマネージャーのメニューにあるプラグインのアクション (3-Paper PDF の "PDF を圧縮" など) が以前の言語の名前のまま表示される問題 (これまでは AutoJs6 を再起動するまで更新されなかった), およびプラグイン一覧の更新中に開いたメニュー (プラグインを更新または有効にした直後など) でプラグインのアクションをタップすると, 実行されずにメッセージだけが表示される問題
* `修正` ファイルマネージャーでアーカイブを閲覧中に表示される "ファイルのエンコーディング" ダイアログのラジオボタンが青色のままで, テーマカラーに従わない問題
* `修正` ファイルマネージャーの "コピー先" でディレクトリをそれ自身またはそのサブディレクトリにコピーすると, 際限なく入れ子のコピーが続く問題 (このようなコピーや移動はできない旨を表示するように変更)
* `修正` ファイルマネージャーとプラグインセンターで複数選択中に, ページ下部に表示されるメッセージ (コピーや移動の完了時の "完了", "別のペインにコピー" などのボタンがグレー表示のときの理由の説明, ホームの歓迎メッセージ, 権限のリマインダー, 新しいバージョンのお知らせなど) が複数選択ツールバーを覆い, 表示中はツールバーのボタンをタップできない問題 (複数選択ツールバーの表示中はこれらのメッセージをツールバーの上に表示し, ツールバーが閉じると下部に戻るように変更)
* `修正` ファイルマネージャーで前のディレクトリに戻った後, 分割画面の開始や終了の後, またはシステムによるページの再作成の後, 一覧の先頭に一部だけ表示されていた項目が表示範囲の外に移動する (一覧が次の項目の先頭で止まる) 問題, およびページの再作成後に現在のディレクトリで折りたたんだフォルダーまたはファイルのカテゴリが再び展開される問題
* `修正` ファイルマネージャー, "特権編集のバックアップ", コードエディター, ホームのドロワーの "Shizuku のパーミッション" 項目, アクセシビリティサービスマネージャー, ユーザー補助の制限付き設定の案内で Shizuku の使用を選択した後, 許可ダイアログで拒否しても何も説明されない問題, および今後は確認しないを選んで拒否した (Sui などにある選択肢) 後に再び選択しても何も起こらない問題 (許可が拒否されたことと次の手順を表示するように変更; パッケージ化されたアプリではそのアプリの名前を表示)
* `修正` ファイルマネージャーで Shizuku または Root による Android/data などの制限されたディレクトリの読み取りに失敗したとき, ページに Shizuku または Root の使用を勧めるだけで失敗の原因が表示されない問題
* `修正` ある入力欄のカーソルと選択ハンドルにテーマカラーを適用すると, その後に開いたほかの入力欄 (スクリプトの UI の入力欄など) のカーソルと選択ハンドルもその色になる問題 (Android 10 以降)
* `修正` project.json の permissions にフォアグラウンドサービスの権限が含まれていない場合, パッケージ化されたアプリの設定画面で "フォアグラウンドサービス" をオンにするとクラッシュする問題; パッケージ化時に FOREGROUND_SERVICE と FOREGROUND_SERVICE_SPECIAL_USE の 2 つの権限を常に保持し (パッケージ化画面ではこの 2 項目を常にチェック), これらの権限がないアプリではフォアグラウンドサービスを開始せずに理由を表示するようになりました _[`issue #594`](https://github.com/SuperMonster003/AutoJs6/issues/594)_
* `修正` project.json の permissions に FOREGROUND_SERVICE_MEDIA_PROJECTION が含まれていない場合でも, パッケージ化されたアプリが Android 14 以降で images.requestScreenCapture を呼び出すと画面キャプチャの許可ダイアログが表示され, 許可した後にシステムがフォアグラウンドサービスの開始を拒否して失敗する問題; この権限がない場合は許可ダイアログを表示せず, images.requestScreenCapture が不足している権限を明記した例外をスローするようになりました; パッケージ化済みのアプリは 6.8.1 以降の APK Builder Template プラグインで再度パッケージ化する必要があります _[`issue #594`](https://github.com/SuperMonster003/AutoJs6/issues/594)_
* `修正` Android 11 以上でパッケージ化されたアプリから他のアプリが見えず, app.launch / launchPackage / launchApp がインストール済みのアプリに対して false を返して画面を開かず, app.isInstalled や app.getPackageName なども未インストールとして扱う問題 (パッケージ化時に QUERY_ALL_PACKAGES 権限をチェックしていない場合); パッケージ化されたアプリからランチャーアイコンのあるアプリが見えるようになりました (ランチャーアイコンのないアプリを操作する場合は引き続きこの権限が必要); パッケージ化済みのアプリは 6.8.1 以降の APK Builder Template プラグインで再度パッケージ化する必要があります
* `修正` 同じ名前のアプリが複数あり最初のアプリに起動エントリがない場合 (MIUI の英語表示での "Settings" など), app.launchApp が false を返し, 起動エントリのあるアプリを起動しない問題; 起動エントリのあるアプリを優先して起動するようになりました (app.getPackageName は引き続き最初に一致したパッケージ名を返します) (参照: プロジェクト文書 > [app.launchApp](https://supermonster003.github.io/AutoJs6-Documentation/#/app?id=app-launchapp-appname))
* `修正` パッケージ化されたアプリのユーザー補助サービスがオフのとき, auto() などがユーザー補助設定を開いた後に AutoJs6 を選ぶよう案内するが, オンにすべきなのはパッケージ化されたアプリ自身のサービス (一覧ではパッケージ化されたアプリの名前で表示) である問題; 案内に現在のアプリの名前を使うようになりました. パッケージ化済みのアプリは 6.8.1 以降の APK Builder Template プラグインで再度パッケージ化する必要があります; 簡体字中国語と繁体字中国語の "ユーザー補助サービスが無効" のエラーに "スクリプトは停止しました" を追加 (参照: プロジェクト文書 > [auto.waitFor](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=auto-waitfor))
* `修正` パッケージ化されたアプリが project.json の useFeatures を読み込まず, アプリ内のスクリプトで continuation を使えない (continuation.enabled が false になり, await が例外をスローする) 問題; パッケージ化済みのアプリは 6.8.1 以降の APK Builder Template プラグインで再度パッケージ化する必要があります
* `修正` "起動に共有ストレージへのアクセスが必要" (project.json の launchConfig の requiresSharedStorage) をオンにしたパッケージ化されたアプリで, ストレージへのアクセスがまだ許可されておらず起動時にスプラッシュ画面を表示する場合, ストレージアクセスのダイアログが表示された瞬間にクラッシュする問題; Android 10 以前では, このダイアログはそのバージョンにない "すべてのファイルへのアクセス" に触れなくなりました; パッケージ化済みのアプリは 6.8.1 以降の APK Builder Template プラグインで再度パッケージ化する必要があります
* `改善` 公式プラグインが提供する Java クラスをスクリプトが使用し, そのプラグインが未インストール, 未承認, 無効, またはエクスポートに対応しない古いバージョンの場合, エラーメッセージの後に対応するインストールまたは有効化の案内を表示
* `改善` AutoJs6 6.8.0 以降同梱されなくなった Java ライブラリ (JavaMail, OpenCC, ML Kit, Jieba Analysis, ICU4J など) のクラスをスクリプトが使用した場合, エラーメッセージの後にそのライブラリが同梱されなくなったことと, 代替モジュールがあればそのモジュールと必要なプラグインを表示
* `改善` runtime.loadDex / loadJar / loadAar でファイルを読み込んだ後, Java パッケージ名の検索で見つからない名前ごとにスタックトレースを出力しなくなり, Java パッケージとクラスへの初回アクセスにかかる時間が大幅に短縮
* `改善` JavaAdapter や Java クラスを継承する class など実行時に生成される Java クラスは, すべての Android バージョンでまず内蔵の旧版 dx によって DEX に変換 (以前は Android 8.0 以降で D8 を使用; 旧版 dx が対応しないクラスファイルは引き続き D8 で変換), プロセス内で最初にこうしたオブジェクトを作成する時間が大幅に短縮
* `改善` Node.js / Bun スクリプトの recorder モジュールは録音の停止後にファイルを目的のパスへ保存するようになり, キャンセルや失敗時に不完全なファイルが残らない; エラー時の停止理由は recorder-error に統一
* `改善` 画面キャプチャセッションを AutoJs6 プロセス内で共有: スクリプト, 子スクリプト, Node.js / Bun スクリプト, Web ページ, MCP Server / 3-Stove Agent の画面キャプチャが 1 回の権限許可を共用し, オプションに互換性のある後続の要求はそのまま参加, 最後の利用者が終了するとすぐに解放される; 異なる向きやサイズを明示的に指定した, または isAsync を使う要求元は独自のセッションを作成してコンソールに理由を表示し, 以前のセッションはシステムによって停止され, その利用者は次回のキャプチャ時に自動で再要求する; Node.js / Bun スクリプトの requireExistingPermission も他のスクリプトが持つ互換セッションに参加できる (設定でオフにでき, デフォルトはオン) (場所: 設定 > スクリプトの実行 > 画面キャプチャセッションの共有)
* `改善` 複数のスクリプトが画面キャプチャセッションを共有している間, 同時に実行できる画面録画は 1 つだけになり (video.record と Node.js / Bun スクリプトの screen_recorder.start), 他のスクリプトが録画を開始すると待機せずに録画中の相手を示すエラーになる (video.record のエラーコードは LIMIT_EXCEEDED); 録画中は他のスクリプトの captureScreen が録画中の画面を返す
* `改善` images.getScreenCaptureOptions の戻り値に isShared と participants を追加, スクリプトが他のスクリプトやエンジンと画面キャプチャセッションを共有しているかどうかと, セッションの現在の参加者数を示す (Node.js / Bun スクリプトでは shared と participants プロパティ)
* `改善` images.captureScreen の所要時間: 画面キャプチャセッションが最新のフレームを保持するため, 静止画面では毎回約 0.3 秒待たずに約 2 リフレッシュ周期以内にそのフレームを返し, 画面が変化し続けている間も 1 枚ごとに約 60 ミリ秒余分に待たなくなった; 一部のデバイスではキャプチャごとに画面全体のコピーが一回減り, 約 10 - 15 ミリ秒速くなった; 新しいフレームを取得できない場合 (画面オフ時など) は最大約 2.4 秒 (以前は約 10 秒) で前回のスクリーンショットを返す; Node.js / Bun スクリプトのキャプチャにも同様に適用 (フレームを取得できない場合はエラーになる)
* `改善` 複数のスクリプトが同時に画面をキャプチャする際に順番待ちしなくなった: 画面キャプチャセッションを共有するスクリプト (Node.js / Bun スクリプトを含む) はセッションの最新フレームを直接取得してそれぞれ同時にコピーする; 画面が変化し続けている間, 2 つのスクリプトが同時に連続キャプチャすると 1 枚あたりの所要時間は単独のスクリプトの約 1 - 1.6 倍, 4 つでは約 1 - 2.5 倍 (デバイスにより異なる; あるタブレットでは単一のスクリプトでキャプチャごとに約 9 - 14 ミリ秒, 4 つのスクリプトで約 21 - 26 ミリ秒), 静止画面では単独のスクリプトとほぼ同じ
* `改善` images.captureScreen がバックグラウンドスレッドで行う画面キャプチャの自動要求が拒否またはタイムアウトになった後, 同じスクリプトの実行中は許可ダイアログを繰り返し表示しなくなった: 以降の captureScreen は理由 (拒否またはタイムアウト) を示す例外をスローし, images.requestScreenCapture を明示的に呼び出すと再要求でき, 許可されると自動要求も再開する; スクリプトを再度実行すると自動要求は再び許可される _[`issue #601`](https://github.com/SuperMonster003/AutoJs6/issues/601)_
* `改善` "スクリーンキャプチャーのフォアグラウンドサービス" の通知に現在のキャプチャ元 (スクリプトのファイル名, Web ページのタイトル, MCP クライアント名またはプラグイン名; 複数の場合は最初の 1 つと合計数, 例: "キャプチャ中: main.js ほか (計 3 件)") を表示し, キャプチャ元が変わると再通知せずに内容を更新する; "プロジェクトメディアアクセス" が許可されていて許可ダイアログが表示されない場合でも, 誰が画面をキャプチャしているか分かる _[`issue #601`](https://github.com/SuperMonster003/AutoJs6/issues/601)_
* `改善` ai.agent.status メソッドの戻り値に reason プロパティを追加し, 3-Stove Agent に接続できなかった理由 (未インストール, 未信頼, 無効化済み, バージョン非互換など) を示すように; プラグインからの接続要求を完了できなかった場合は, グローバルログに理由と対処方法を出力
* `改善` プロジェクトのメインスクリプトがプロジェクトのルートディレクトリにない場合 (project.json の main が /src/main.js の場合など), メインスクリプト内で相対パスで require したモジュールをまずプロジェクトのルートディレクトリで探し, 見つからなければメインスクリプトのあるディレクトリで探し, どちらにもない場合はエラーメッセージに両方のディレクトリを表示
* `改善` currentPackage / currentActivity のアクセシビリティモードがシステムのウィンドウ一覧のフォーカス変化に追従: 以前に記録したウィンドウにフォーカスが戻ったとき (ランチャーに戻る, 最近のタスクからアプリに戻る, ダイアログを閉じてページに戻るなど), そのウィンドウのパッケージ名と Activity を即座に復元し, ウィンドウイベントの再送を待たない; 初めて現れたウィンドウはまずパッケージ名を与え, Activity はそのウィンドウイベントの到着後に補完 (参照: プロジェクト文書 > [フォアグラウンドアプリの判定](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=%e5%89%8d%e5%8f%b0%e5%ba%94%e7%94%a8%e7%9a%84%e5%88%a4%e5%ae%9a-foreground-app)) _[`issue #585`](https://github.com/SuperMonster003/AutoJs6/issues/585)_
* `改善` auto.registerEvent のリスナー内で currentPackage / currentActivity を呼び出すと, リスナーを起動したウィンドウイベントがすでに結果に反映される (以前は直前のイベントの結果) _[`issue #585`](https://github.com/SuperMonster003/AutoJs6/issues/585)_
* `改善` app.launch / launchPackage / launchApp は, 起動に失敗したときやシステムに阻止される可能性があるときにコンソールへ警告を出力し, 理由 (未インストール, 現在のアプリから見えない, 起動エントリがない, システムが起動を拒否, バックグラウンドからの起動は阻止される可能性がある) と対処方法を示すようになりました (戻り値は変わりません); バックグラウンドから起動するときは, 不足している権限 ("他のアプリの上に表示", MIUI / HyperOS の "バックグラウンドで実行中にポップアップウィンドウを表示") とシステム設定での付与場所を項目ごとに示し, SYSTEM_ALERT_WINDOW を宣言していないパッケージ化したアプリにはパッケージ化画面でチェックしてから再度パッケージ化するよう案内; パッケージ化画面の QUERY_ALL_PACKAGES 権限の説明に用途 (ランチャーアイコンのないアプリを操作する場合にチェック) を追記し, SYSTEM_ALERT_WINDOW 権限の説明に "スクリプトがバックグラウンドから他のアプリを起動する場合はこの権限が必要です" を追記 (参照: プロジェクト文書 > [起動の失敗と画面が開かない場合](https://supermonster003.github.io/AutoJs6-Documentation/#/app?id=%e5%90%af%e5%8a%a8%e5%a4%b1%e8%b4%a5%e6%88%96%e7%95%8c%e9%9d%a2%e6%9c%aa%e6%89%93%e5%bc%80-launch-failures))
* `改善` http モジュールの client.proxy は java.net.Proxy オブジェクトに加えて "host:port", "socks5://host:port", "direct" などの文字列と { host, port, type } オブジェクトを受け付け, null でシステムのプロキシに戻る; 現在のリクエストにだけ適用され, client に保存したプロキシを変えないリクエストオプション proxy を追加; プロキシの値が正しくないときはリクエストを送信せず, 使える書き方を列挙したエラーを出す (参照: プロジェクト文書 > [HttpRequestBuilderOptions](https://supermonster003.github.io/AutoJs6-Documentation/#/httpRequestBuilderOptionsType?id=p-proxy))
* `改善` gallery.convert の targetBytes オプションが PNG 出力でも使用可能に (以前は format が "png" のときエラー); PNG 出力で quality または targetBytes を指定すると非可逆圧縮の PNG になり, どちらも指定しなければ従来どおり可逆 (3-Maple Image 3.5.0 以降が必要; それより前のプラグインは PNG の quality を無視し, targetBytes を拒否する)
* `改善` プラグインセンターとプラグインインストールウィザードがプラグイン一覧を取得するとき, raw.githubusercontent.com に接続できない場合は jsDelivr のミラーから取得; すべての取得元で失敗した場合は前回取得したプラグイン一覧を保持し, 取得元ごとのエラーを表示
* `改善` プラグインのダウンロードが中断されたときに自動で再試行し, 再試行や後からのダウンロードは中断した位置から続行 (レジューム), それでも失敗した場合は HTTP ステータスコードなどの失敗の詳細を表示して, "ダウンロードリンクをコピー", "ブラウザでダウンロード", "システムのダウンロードマネージャーでダウンロード" を提供 (ダウンロード完了後に自動でインストールを続行); プラグインインストールウィザードの結果概要でも同じ選択肢を提供
* `改善` プラグインのダウンロード進行状況ダイアログに選択とコピーが可能な完全なダウンロード URL を表示し, 自動再試行中やシステムのダウンロードマネージャー使用時にも確認可能
* `改善` プラグインのインストール前にインストールパッケージのサイズ, パッケージ名, バージョン番号, 署名を照合し, 一致しない場合はシステムのインストール画面を開かずに理由を直接表示 (ダウンロードが不完全, 署名証明書がプラグインインデックスで宣言されたものでない, インストール済みプラグインと署名が異なるなど); インストールに失敗した場合は, システムが示した失敗理由をわかりやすく説明
* `改善` プラグインセンターとプラグインインストールウィザードでダウンロードしたインストールパッケージを検証後に保持し, インストールをキャンセルしたり失敗したりした後に再びインストールするときは再検証だけで使え, 再ダウンロードは不要 (インストールに成功したとき, プラグインインデックスに新しいバージョンが出たとき, 7 日間使われなかったときに削除; ダウンロード途中の部分は 3 日間保持; 合計が 2 GiB を超えると最も長く使われていないものから削除)
* `改善` プラグインセンターでプラグインをインストールまたは更新するときのダウンロードをバックグラウンドで行い, 進行状況をそのプラグインのリスト項目に表示し, 複数のプラグインを同時にダウンロードできるように; ダウンロード中にボタンをもう一度タップするとキャンセルし, さらにタップすると中断した位置から再開; 画面を回転したりプラグインセンターから離れたりしてもダウンロードは中断されず, 完了時にプラグインセンターが表示されていればすぐにインストールし, そうでなければインストールパッケージを保持; "公式プラグインライブラリ" のプラグインはインストールパッケージ情報ダイアログでの確認を省き, ダウンロードと検証の後に直接 3-Setup Installer またはシステムのインストーラーに渡す ("サードパーティープラグインライブラリ" のプラグインは引き続き先にダイアログを表示); インストールがキャンセルされたり失敗したりした場合はリスト項目に "ダウンロード済み" と理由を表示し, もう一度タップすると再ダウンロードなしでインストール; ダウンロードの失敗も理由をリスト項目に表示し, ボタンをタップすると詳細の確認や再試行が可能; より低い対応バージョンに入れ替えるためにアンインストールが必要な場合は, インストールパッケージをダウンロードして検証してからアンインストールを求め, アンインストールの完了後すぐにインストール
* `改善` プラグインセンターのリスト項目で "アンインストール", "更新", "設定", "詳細" の操作ボタンを別の行に表示しなくなり, 代わりに右側にメイン操作と "その他" の 2 つのボタンを常に表示し, リスト項目がコンパクトになり 1 画面により多くのプラグインを表示: メイン操作は未インストールのプラグインではインストールボタン, インストール済みのプラグインでは有効化スイッチ; "その他" メニューには "設定" (プラグインに設定ページがある場合), "更新" (プラグインに更新がある場合), "詳細", "アンインストール" があり, 未インストールのプラグインは "詳細" のみ; 更新のあるプラグインは新しいバージョン番号の後に "更新" ボタンを表示 (同じ行に収まらない場合は非表示), 新旧のバージョン番号または "更新あり" の表示をタップしても更新可能; プラグイン名の色で状態を表示: 新規インストールはテーマカラー, 有効化の失敗は警告色 (テーマカラーに近い場合は別の色に自動で切り替え), 無効の場合は淡く表示; 項目内のボタン以外の場所 (複数列で名前の下にできる空白を含む) をタップすれば詳細を表示し, 押したときの効果は項目全体に表示
* `改善` プラグインセンターとホームのプラグインタブのプラグインリスト, およびプラグインの詳細で, 無効のプラグインのアイコンをライトテーマでより濃く表示し, 背景とのコントラストを向上
* `改善` プラグインセンターで, 端末にインストール済みだがプラグインインデックスに収録されていない旧 SDK プラグイン (Auto.js Pro 時代のプラグインなど) の説明欄に "[ 不明な説明 ]" ではなく "[ 旧 SDK プラグイン ]" と表示
* `改善` プラグインセンターのプラグイン設定ページの "起動" グループに "プラグインの設定ページを開く" 項目を追加し, プラグイン自身の設定ページ (MCP Server のポート, ネットワークアクセス, トークン, ツールグループなど) を開けるようにしたため, MCP Server など起動ページのないプラグインで "現在のプラグインには起動ページがありません" だけが表示されることはなくなりました; サードパーティのプラグインはマニフェストの meta-data `org.autojs.plugin.SETTINGS_ACTION` で自身の設定ページを宣言可能 (参照: プロジェクト文書 > [プラグイン設定ページの入口](https://supermonster003.github.io/AutoJs6-Documentation/#/plugins?id=%e6%8f%92%e4%bb%b6%e8%ae%be%e7%bd%ae%e9%a1%b5%e5%85%a5%e5%8f%a3))
* `改善` プラグインセンターのプラグイン設定ページで, ランチャーのエントリーがないプラグインの "ランチャーアイコンを表示" はオフかつ使用不可となり, ランチャーアイコンがない旨を表示します; "プラグインを非表示" は "プラグインを表示" スイッチに変わりました (非表示にしたプラグインはオフと表示); "バリアント優先度" を "アップデート" の前に移し, "アップデート" と "について" の 2 つのグループが最後に並びます
* `改善` プラグインセンターのプラグイン設定ページで, 3-Adapt A11y の "高度な保護" を "高度な保護 (Android 17+)" に改名し, Android 17 以降でのみ新しい "セキュリティ" グループに表示します; 現在の状態は項目のすぐ下に表示し, 説明はタップしてダイアログで確認します
* `改善` プラグイン使用説明ページのコピーボタンをメニューの "内容をコピー", "Markdown をコピー", "コードをコピー" に変更し, コードをコピーする際はコピーするコードブロックを選べるようにしました (JavaScript コードに限りません)
* `改善` プラグインのリリース履歴ページは "リリース履歴" をタイトル, プラグイン名をサブタイトルとして表示し, オフライン時はプラグインに同梱されたリリース履歴を表示します
* `改善` プラグインセンターで無効にされたプラグインをスクリプトから呼び出したときのエラーを "プラグインセンターで有効になっていません" から "プラグインセンターで無効にされています" に変更し, 接続できないためにプラグインセンターが一時的に無効にした場合の表示と区別
* `改善` TypeScript Engine プラグインがコンパイルを拒否したとき (システムの WebView が古い場合など), コンソールの先頭行と toast にプラグインが示す理由を表示し, 一律に TypeScript コンパイラープラグインを利用できないとは表示しないように変更
* `改善` プラグインインストールウィザードに初期状態で有効な説明表示オプションを追加し選択を記憶, アイコンのタップで閉じるボタンのみの詳細を表示, 長押しでは操作を実行しない
* `改善` プラグインインストールウィザードでは任意のプリセットから他のインストール可能なプラグインを直接選択でき, 選択を手動で変更すると "カスタム" と表示され, インストール済みプラグインは常に選択済みで変更不可
* `改善` プラグインセンターのメニューとプラグインインストールウィザードに "6.7 から 6.8 へのアップグレード" オプションを追加し, プロジェクトドキュメントのアップグレードガイド (プラグインが提供するようになった機能と対応するプラグイン, よくあるエラーの意味, プラグインのインストールに失敗したときの対処方法など) を開けるように
* `改善` AutoJs6 の更新のダウンロードが中断されたときに自動で再試行し, 再試行や後からのダウンロードは中断した位置から続行 (レジューム), ダウンロード後にインストールパッケージの完全性, パッケージ名, 署名証明書, バージョン番号を照合し, 一致しない場合はパッケージを削除して理由を表示; ダウンロード進行状況ダイアログに "バックグラウンド" ボタンを追加し, ダイアログを閉じてもダウンロードを続行, 完了時に AutoJs6 が前面にあればそのままインストールし, そうでなければパッケージを保持, "について" ページの "更新情報" ボタンにダウンロードの進行状況または "今すぐ更新" を表示; ダウンロード済みのパッケージは再びインストールするときに再ダウンロード不要 (インストールに成功したとき, 新しいバージョンが出たとき, 7 日間使われなかったときに削除; ダウンロード途中の部分は 3 日間保持), 更新ダイアログのメニューから Download フォルダに保存することも可能; ダウンロードに失敗した場合は HTTP ステータスコードなどの失敗の詳細を表示して, "再試行" (中断した位置から続行) と "ブラウザでダウンロード" を提供
* `改善` コード生成モデルとエディターフォントのダウンロードが中断されたときに自動で再試行し, 再試行やキャンセル後の再ダウンロードは中断した位置から続行 (レジューム); ダウンロード URL の一つが失敗したときは次の URL に切り替え, ダウンロード済みの部分は再ダウンロードしない
* `改善` settings.categories と settings.export が公式プラグインの設定に対応: categories はインストール済みで有効な公式プラグインごとに `plugin:<packageName>` カテゴリを返し (項目数, キーやトークンを含むかどうか, 現在利用可能かどうかを含む), export は `plugin:<packageName>` を指定してそのプラグインの設定をエクスポート可能, カテゴリ未指定時はプラグインを含まず, キーやトークンを含むプラグインと利用できないプラグインは書き出さずに戻り値の skipped に記録 (参照: プロジェクト文書 > [設定](https://supermonster003.github.io/AutoJs6-Documentation/#/settings))
* `改善` 色が個別に指定されていないダイアログのボタン, チェックボックス, ラジオボタン, 入力欄, 進捗バー, リンクがテーマカラーに従い (これまでは常に青), ダイアログの背景に合わせて見やすい色に自動調整されるように変更 (これまでテーマカラーに従っていたチェックボックス, ラジオボタン, スイッチ, スライダー, 入力欄, 進捗バー, 文字, アイコンも同様に調整); ほかのボタンと並ぶ "取消" は引き続き青で, スクリプトが dialogs モジュールで作成するダイアログは変更なし
* `改善` 設定ページに "開発者" カテゴリを追加し, これまで非表示だった "デベロッパーオプション" の入口を表示 ("について" ページでアプリアイコンを長押ししても引き続き開ける); デベロッパーオプションページを "スクリプトのデバッグ", "メモリ診断", "診断レポート", "JAR のコンパイル", "アップデート", "キャッシュとリセット" に再分類し, "AI サービス設定" と "メール設定" の入口を削除 (3-Stone AI と 3-Stamp Mail プラグイン自身の画面で設定), "GitHub Token" を プラグインセンター設定 > オンラインプラグインソース に移動
* `改善` アプリを開いた際に Shizuku または Root でユーザー補助の設定制限を自動解除し, 成功を確認して通知; ユーザー補助サービス管理画面は確認済みの制限だけを強調表示し, タップすると権限を再確認して解除を試行, 解除できない場合は短い説明と手動の対処方法を表示; 制限なしまたは確認不能の場合は状態を非表示にし, 制限解除だけではユーザー補助サービスを有効にしない
* `改善` auto(mode) (auto("fast") など) は auto() と同じくユーザー補助サービスが有効であることを確認するようになりました: サービスがオフで自動的にオンにできない場合はユーザー補助設定を開いてその行でスクリプトを停止し, オンの場合はモードを設定して実行を続けます (以前はモードを設定するだけで, ウィジェットの検索などユーザー補助サービスが必要な最初の操作で停止していました) (参照: プロジェクト文書 > [auto](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=auto-mode))
* `改善` ログページのログをアプリの再起動後やバックグラウンドでシステムに終了された後も確認できるようにし, システムに終了された後に戻ると一覧の上に "システムがバックグラウンドで AutoJs6 を終了する前のログを復元しました" と表示 (最近のログのみ保持し, アプリ専用のキャッシュに保存, ログを消去すると併せて削除)
* `改善` ログページがシステムによって再作成された後 (バックグラウンドでシステムに回収された後に戻った場合など) も, スクロール位置, ピンチ操作で変更した文字サイズ, 入力欄のコマンドを保持
* `改善` ログページでログ項目を長押しすると複数選択になり, タップで選択項目を増減, "全て選択", "コピー", "共有" に対応 (コピーにも同じクリップボードの容量制限がある), 戻るキーで終了, 複数選択中に新しいログが届いても選択項目は変わらない; 1 件のログ内の文字はダブルタップで選択するように変更 (以前は長押し)
* `改善` ログの "ランタイムが回収されていません" という警告にメモリ診断ページの場所 (設定 > 開発者 > デベロッパーオプション > メモリ診断) を記載し, そのパスをタップすると直接開く; パッケージ化されたアプリにはこのページがないため, 警告は AutoJs6 で同じスクリプトを実行してメモリ診断を確認するよう案内する
* `改善` サーバーモードをオンにできない場合に説明ダイアログを表示: ポートが使用中の場合はポート番号, よくある原因, "再試行" ボタンを表示し, それ以外の場合はエラーメッセージを表示; サーバーモードマネージャーの状態欄に直近の失敗の原因を表示
* `改善` VSCode プラグインからプロジェクトを実行するとき, AutoJs6 がプロジェクトの展開に失敗した理由を VSCode の出力に表示
* `改善` クライアントモードとサーバーモードが AutoJs6 JetBrains プラグイン (IntelliJ IDEA, WebStorm などの JetBrains IDE 用) を識別: 接続, 切断, 承認待ちの通知と両モードのマネージャーにクライアントの種類, IDE 名, バージョンを表示し, JetBrains IDE には専用のアイコンを使用; プラグインが古くて接続できない場合は, 説明にそのプラグインの最小バージョンとリポジトリ URL を表示
* `改善` クライアントモードとサーバーモードが, IDE から実行したスクリプトの開始と終了 (完了, エラー, 停止) を IDE に通知できるように: AutoJs6 JetBrains プラグインはこれにより実行セッションをスクリプトの終了まで保ち, IDE の停止ボタンでスクリプトを停止できる (クライアント側の対応が必要; VSCode プラグインの動作は変わらない)
* `改善` コードエディターのデバッグ機能が, 子スレッド (threads.start で起動したスレッドなど) とタイマーのコールバック (setTimeout, setInterval など) 内のブレークポイントで停止するように改善; UI スレッド (ui スクリプトとその UI イベントのコールバックなど) 上のブレークポイントでは, エディターが固まらないよう自動的に続行してヒントを表示 (エディター自体が UI スレッドで動作するため), この部分のコードは 3-Probe Debugger プラグインでデバッグ可能; 同じスクリプトが別のデバッガー (3-Probe Debugger プラグイン経由で接続した VS Code など) でデバッグ中の場合, エディターでデバッグを始める前に確認を表示し, 別の実行として開始するかキャンセルするかを選択可能
* `改善` コードエディターの "コードを整形" が失敗したとき (JsDroidEditor と Ace エンジン), メッセージに原因 (メモリ不足, 整形結果で構文エラーになる行など) を表示し, 完全なエラーをログページに記録するように改善, コードとカーソルは元のまま; JsDroidEditor エンジンでは, 構文チェックを通らない整形結果でコードを置き換えなくなった
* `改善` アプリのパッケージ化の前に必要な権限を確認する: プロジェクトまたは出力先が共有ストレージ (/storage/emulated/0 など) にあり, AutoJs6 に "全ファイルアクセス" が許可されていない場合, 入力チェックの失敗だけを表示するのではなく説明ダイアログを表示し, "許可" でシステムの許可画面を開く; 許可されるまでパッケージ化は開始しない
* `改善` "APK のビルド" ページの "署名スキーム" で "V1" を選択した場合, パッケージ化失敗のダイアログに理由を表示する: V1 署名のみのアプリは Android 11 以降にインストールできない (パッケージ化されたアプリの targetSdk は 30 以上で, 少なくとも V2 署名が必要) ため, V2 を含むスキーム ("V1 + V2" など) を選び直すよう案内する; 以前は漠然とした署名検証の失敗だけを表示していた
* `改善` project.json の launchConfig.runOnBoot が true の場合, パッケージ化時に RECEIVE_BOOT_COMPLETED 権限を常に保持 (以前はカスタムの permissions にこの権限が含まれていないと, パッケージ化されたアプリは起動時に実行されず, 何も表示されなかった); この権限を宣言していないパッケージ化されたアプリでは, 設定画面の "起動したとき" スイッチが使用できず, 理由を表示
* `改善` パッケージ化されたアプリは, ホーム画面のウィジェット一覧, Tasker のプラグイン一覧, zip ファイルの "アプリで開く" の候補に表示されなくなり, AutoJs6 本体のページと入口 (ホーム, 設定, エディター, プラグインセンター, ショートカットなど) を宣言せず, Tasker プラグインのライブラリも含まなくなった
* `改善` パッケージ化されたアプリでは, app.startActivity, app.startDualActivity と通知の intent オプションで使えるページ略称が settings / preferences / pref と console / log の 2 組だけになり, それぞれパッケージ化されたアプリ自身の設定ページとログページを開く; その他の略称 (homepage, documentation, about, build など) はその略称を含むエラーを投げる (以前は AutoJs6 本体のページを開こうとしていた)
* `改善` パッケージ化されたアプリでは, レイアウト分析のメニューに "コード生成" が表示されなくなった (この機能は AutoJs6 本体でのみ利用できる); レイアウト分析のその他の機能は変わらない
* `改善` パッケージ化されたアプリは DEX コンパイラー (R8) を含まなくなり, サイズが約 6 MB 小さくなった: プロジェクト内の jar と aar はパッケージ化の際に DEX に変換され, 実行時はこれまでどおり読み込める; スクリプトが実行時に初めて得る class jar (ダウンロードしたもの, スクリプトが書き出したもの) には "APK のビルド" ページで新しい "実行時 DEX コンパイル" オプションの選択が必要で, 選択しないと読み込み時に対処方法を説明するエラーになる; パッケージ化の前に, プロジェクトのソースが loadJar / loadAar / loadDex を呼び出しているのにこのオプションが選択されていない場合はヒントを表示
* `改善` パッケージ化されたアプリは AutoJs6 だけが使う UI のコード, リソース, テキスト (ホーム, 設定, エディター, プラグインセンターなど) を含まなくなり, サイズが約 5 MB 小さくなった; DEX コンパイラーを含まなくなったことや以下の項目と合わせて, パッケージ化されたアプリは以前より合計で約 17 MB 小さく, 各画面言語のテキストもおよそ 3 分の 1 になった; スクリプトがこれらの AutoJs6 の UI クラスをクラス名で参照すると Java パッケージオブジェクトが得られる (参照: プロジェクト文書 > [パッケージ化されたアプリにない AutoJs6 のページとクラス](https://supermonster003.github.io/AutoJs6-Documentation/#/qa?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%ad%e6%b2%a1%e6%9c%89%e7%9a%84-autojs6-%e9%a1%b5%e9%9d%a2%e4%b8%8e%e7%b1%bb))
* `改善` パッケージ化されたアプリは AutoJs6 だけが使うコンパニオンパックのコードと, AutoJs6 自身のページだけが使うライブラリ (ZXing, ZXing Android Embedded, LicensesDialog, JDeferred, ColorPicker, AnimatedSvgView) を含まなくなり, サイズが約 0.6 MB 小さくなった; パッケージ化されたアプリのスクリプトがこれらのライブラリのクラスを使うと, エラーメッセージの後にそのライブラリは AutoJs6 でのみ使えるという説明が続き, ZXing には代替手段 (コア jar をプロジェクトに入れて runtime.loadJar で読み込む) も示される (参照: プロジェクト文書 > [パッケージ化されたアプリに含まれないライブラリ](https://supermonster003.github.io/AutoJs6-Documentation/#/scriptingJava?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%8d%e5%8c%85%e5%90%ab%e7%9a%84%e5%ba%93))
* `改善` パッケージ化されたアプリは AutoJs6 だけが使うファイルマネージャー, バージョン履歴とゴミ箱のページ, 設定のインポートとバックアップ (自動バックアップを含む) のコードと, 時間指定タスクの設定ページが使う日時ピッカーライブラリ (Material Date Time Picker) を含まなくなり, サイズが約 0.5 MB 小さくなった; パッケージ化されたアプリのスクリプトのファイル操作 (Shizuku / Root による特権ファイルアクセスを含む) は影響を受けない; パッケージ化されたアプリのスクリプトが Material Date Time Picker のクラスを使うと, 同様にエラーメッセージの後にそのライブラリは AutoJs6 でのみ使えるという説明が続く (参照: プロジェクト文書 > [パッケージ化されたアプリに含まれないライブラリ](https://supermonster003.github.io/AutoJs6-Documentation/#/scriptingJava?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%8d%e5%8c%85%e5%90%ab%e7%9a%84%e5%ba%93))
* `改善` パッケージ化されたアプリは AutoJs6 だけが使うパッケージ化と実行時コンパイルのコード (ApkBuilder のパッケージ化のコード, TypeScript コンパイラーと R8 コンパイラーのプラグインに接続するコード, apksig と ApkSigner keystore reader ライブラリ) を含まなくなり, サイズが約 0.9 MB 小さくなった; パッケージ化されたアプリのスクリプトが ApkBuilder でパッケージ化する, runtime.loadJarWithR8 や runtime.retraceR8Stack を呼び出す, または実行時に TypeScript をコンパイルすると, その機能は AutoJs6 でのみ使えることと代替手段 (プロジェクト内の TypeScript はパッケージ化の際に JavaScript にコンパイルされる; プロジェクト内の jar はパッケージ化の際に DEX に変換され, runtime.loadJar で読み込む) を説明する例外が投げられる; "実行時 DEX コンパイル" を選択したパッケージ化されたアプリはこれまでどおり jar を読み込める (参照: プロジェクト文書 > [パッケージ化されたアプリにない AutoJs6 のページとクラス](https://supermonster003.github.io/AutoJs6-Documentation/#/qa?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%ad%e6%b2%a1%e6%9c%89%e7%9a%84-autojs6-%e9%a1%b5%e9%9d%a2%e4%b8%8e%e7%b1%bb))
* `改善` パッケージ化されたアプリは Python Runtime, Lua Runtime, QuickJS Runtime, AutoJs4 Runtime プラグインのクライアントコードを含まなくなり, サイズが約 0.3 MB 小さくなった; パッケージ化されたアプリで .py または .lua ファイル, あるいは "quickjs" ディレクティブで始まるスクリプトを実行すると, その機能は AutoJs6 でのみ使えるというエラーになり, パッケージ化されたアプリと関係のない案内 (プラグインセンターから Lua Runtime プラグインをインストールするなど) は表示されなくなった
* `改善` パッケージ化されたアプリは Java Runtime, Kotlin Runtime プラグインのクライアントコード (JVM ソースエンジン) を含まなくなり, サイズが約 0.2 MB 小さくなった; パッケージ化されたアプリで .java または .kt ファイルを実行すると, その機能は AutoJs6 でのみ使えるというエラーになり, パッケージ化されたアプリと関係のない案内 (実行前に Java Runtime プラグインをインストールするなど) は表示されなくなった
* `改善` パッケージ化されたアプリは AutoJs6 だけが使うプラグインセンター (プラグイン一覧, プラグインインストールウィザード, プラグイン設定ページなど) と AutoJs6 のアップデート確認, MCP Server, 3-Color Picker, Offline Docs プラグインとの接続コード, およびこれらの機能だけが使うライブラリ (Markwon, Prism4j, Retrofit, CommonMark) を含まなくなり, サイズが約 1.5 MB 小さくなった; 実行時に必要なプラグイン (3-Paper PDF など) はこれまでどおり使える; パッケージ化されたアプリのスクリプトがこれらのライブラリのクラスを使うと, 同様にエラーメッセージの後にそのライブラリは AutoJs6 でのみ使えるという説明が続く (参照: プロジェクト文書 > [パッケージ化されたアプリに含まれないライブラリ](https://supermonster003.github.io/AutoJs6-Documentation/#/scriptingJava?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%8d%e5%8c%85%e5%90%ab%e7%9a%84%e5%ba%93))
* `改善` パッケージ化されたアプリは camera, gallery, terminal, yolo, installer モジュールとプラグインツール (plugins.tools) のクライアントコードを含まなくなり, サイズが約 0.6 MB 小さくなった; これらのモジュールはパッケージ化されたアプリにも存在するが, デバイスに対応するプラグイン (3-Prism Camera, 3-Maple Image, 3-Shell Terminal, YOLO プラグイン, 3-Setup Installer) がインストールされているかどうかに関係なく, 状態の問い合わせは使用不可を返し (isAvailable などは false, terminal.state は "unavailable", installer.status の available は false, installer.authorizer.available と plugins.tools.list / providers は空の配列), その他の呼び出しは, その機能は AutoJs6 でのみ使えることを示すコード PACKAGED_APP_UNAVAILABLE のエラーを投げる; Node.js と Bun のスクリプトでも, その他の呼び出しは同じエラーで失敗する (参照: プロジェクト文書 > [パッケージ化されたアプリにない AutoJs6 のページとクラス](https://supermonster003.github.io/AutoJs6-Documentation/#/qa?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%ad%e6%b2%a1%e6%9c%89%e7%9a%84-autojs6-%e9%a1%b5%e9%9d%a2%e4%b8%8e%e7%b1%bb))
* `改善` パッケージ化されたアプリは alarms, video, audio モジュール, files.batchRename および Rhino スクリプトの ai.agent のうちプラグインが必要な部分のクライアントコードを含まなくなり, サイズが約 0.4 MB 小さくなった; これらのモジュールはパッケージ化されたアプリにも存在し, プラグインが不要な部分はこれまでどおり使える (alarms.system, video.record, audio.record は AutoJs6 と同じで, Node.js と Bun のスクリプトの ai.agent は引き続きインストール済みの AutoJs6 に委任される) が, プラグインが必要な部分は, デバイスに対応するプラグイン (3-Chime Alarm, 3-Slate Studio, Batch Rename, 3-Stove Agent) がインストールされているかどうかに関係なく使えない: 状態の問い合わせは使用不可を返し (isAvailable などは false, alarms.currentEvent は null, ai.agent.status の state は "detached", errorCode は PACKAGED_APP_UNAVAILABLE), files.batchRename の履歴は空の履歴として応答し (history は空の配列, undo は UNDO_UNAVAILABLE を投げる), その他の呼び出しは, その機能は AutoJs6 でのみ使えることを示すコード PACKAGED_APP_UNAVAILABLE のエラーを投げる (参照: プロジェクト文書 > [パッケージ化されたアプリにない AutoJs6 のページとクラス](https://supermonster003.github.io/AutoJs6-Documentation/#/qa?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%ad%e6%b2%a1%e6%9c%89%e7%9a%84-autojs6-%e9%a1%b5%e9%9d%a2%e4%b8%8e%e7%b1%bb))
* `改善` サンプルコードのレイアウトの 3 つのプロジェクトの project.json を正規のキー名に変更 (例: "hideLogs": true を "logsVisible": false に, splashText を slug に) し, 効果のない stableMode と scripts を削除 (by [X-SCI-TECH](https://github.com/X-SCI-TECH)) _[`issue #598`](https://github.com/SuperMonster003/AutoJs6/issues/598)_ _[`pr #599`](https://github.com/SuperMonster003/AutoJs6/pull/599)_
* `改善` プロジェクト設定画面から効果のない "安定モード" チェックボックスを削除 (by [X-SCI-TECH](https://github.com/X-SCI-TECH)) _[`issue #598`](https://github.com/SuperMonster003/AutoJs6/issues/598)_ _[`pr #599`](https://github.com/SuperMonster003/AutoJs6/pull/599)_
* `改善` プロジェクト設定画面で編集できる項目を追加: プロジェクトの種類, 継続 (continuation), 実行設定 (起動時にスクリプトを実行, 起動時にログとスプラッシュ画面を表示, ランチャーにアプリアイコンを表示, 起動に共有ストレージへのアクセスが必要 など) とスプラッシュ標語テキスト, および既定で折りたたまれた "APK のビルドオプション" (ABI, ライブラリー, 必要な権限, 署名スキーム, 残す言語, 除外ディレクトリ, システムサービス); project.json 内の画面が認識しない値 (手書きの権限名など) は保持され, チェック済みとして表示
* `改善` プロジェクト設定画面のメニューに "project.json を編集" を追加し, 画面を保存してからエディターでファイルを開くように; エディターでファイルが変更された場合, 戻ったときに画面がファイルを読み直して新しい内容を表示
* `改善` プロジェクト設定画面とパッケージ化画面で project.json を保存する際 (パッケージ化後のパッケージ情報の書き戻しと "正規のキー名を使用" を含む), 画面が扱わないキー (Python プロジェクトの entryMode や他のツールが追加したキーなど) とキーの順序を保持し, 削除しないように
* `改善` project.json の abis に書いた arm64 を arm64-v8a として認識し, パッケージ化画面とプロジェクト設定画面で無効な ABI として扱わないように
* `改善` 既定のスクリプト作業ディレクトリ (/storage/emulated/0/Scripts など) を, ストレージの権限がある場合に自動で作成し (起動時, 権限の付与後, ファイルマネージャーが作業ディレクトリの欠落を検出したとき), "ディレクトリが存在しない" と表示しないように; 権限がない場合はファイルマネージャーに必要な権限の説明と "権限を付与" ボタンを表示し, 付与して戻るとディレクトリを作成して一覧を表示するため, "ディレクトリへのアクセス" ダイアログを繰り返し開く必要がなくなった (Android 11 以降は全ファイルアクセス, Android 10 以前はストレージの権限)
* `改善` ファイルマネージャーの "ディレクトリへのアクセス" ダイアログをアイコン付きの選択肢一覧に変更し, 各項目に 1 行の説明と状態 (現在, 許可済み, 未許可, Shizuku 未インストール, Shizuku 停止中, Root が検出されません など) を表示; 現在のアクセス方法を強調表示し, 利用できない選択肢はグレー表示でタップすると理由を説明; 現在のディレクトリのパスは独立した行に表示し, タップでコピー
* `改善` ファイルマネージャーのパスメニューから "ストレージ" と "表示設定" の見出しを削除し, Android/data, Android/obb と特権編集のバックアップを既定で折りたたまれた "その他" にまとめた (展開状態を記憶し, 展開するとメニューを末尾までスクロール); "すべての設定" ボタンは "その他" 内の "ファイルエクスプローラーの設定" に変わり, 設定ページの "ファイルエクスプローラー" カテゴリを直接表示
* `改善` ファイルマネージャーのパスメニューのボタンを 2 段にしてラベルを短縮: 戻る, 進む, ホーム, 上へ, 更新 は 1 段目に均等に配置し, パスをコピー, 作業ディレクトリに, お気に入り追加, お気に入り, 最近使用 は 2 段目に 1 段目のボタンと 1 つずつ揃えて配置 (文字は最大 2 行)
* `改善` ファイルマネージャーのパスメニューは, そこから開いたダイアログや設定ページ (アクセス方法, ファイル拡張子, マルチカラム表示, 作業ディレクトリに設定する, 特権編集のバックアップ, ファイルエクスプローラーの設定 など) の表示中も開いたままで, その後も "その他" の展開状態, スクロール位置, 表示中のページを維持
* `改善` ファイルマネージャー上部のパスバーでいずれかの区切りを長押しすると, ルートからその区切りまでの完全なパスをコピー
* `改善` ファイルマネージャーのパスメニューはワイド画面では幅を 360dp までに制限し, パスバーの末尾側に表示
* `改善` ファイルマネージャーの "編集バックアップ" を "特権編集のバックアップ" に改名して用途 (Shizuku / Root で編集する前に自動保存されたコピー) を説明し, Shizuku も Root も許可されていない場合はパスメニューの項目をグレー表示して理由を表示; バックアップダイアログは上部に用途と現在の保持ルールを表示し, 従来の "保持ルール", "古いバックアップを整理", "リフレッシュ" ボタンをタイトルバー右側のその他メニューに移動, 本文の余白, 文字サイズ, 行間を他のダイアログと統一
* `改善` ファイルマネージャーのファイルメニューとフォルダーメニューを簡素化し, "バージョン履歴", "送信する", "他のアプリで開く" を末尾の "その他" サブメニューに移動; "AutoJs4 Runtime をインストール" 項目を削除 (プラグインセンターからインストール可能)
* `改善` ファイルマネージャーでパッケージ (.apk/.apks/.apkm/.apkz/.xapk/.aab), 画像, 音声 / 動画ファイルをタップすると情報ダイアログを表示 (行の "インフォメーション" ボタンと同じ); 表示と再生には行の "表示" と "再生" ボタンを使用 (プレイリストとその他のファイルのタップ動作は変更なし)
* `改善` ファイルマネージャーのファイル行にプラグインアイコンを表示しないように変更, プラグインのアクション (APK Inspector の "Androidパッケージを検査" など) はファイルメニューにのみ表示 (プラグインのビューアーとプレーヤーは引き続き行の "表示" と "再生" ボタンから開く)
* `改善` ファイルマネージャーでプラグインのアクションを開始できないとき, およびプラグインで開いたアーカイブの展開, 編集, ファイル名のエンコーディング変更に失敗したとき (プラグインがプラグインセンターで無効にされている, 許可されていない, 選択したファイルやアーカイブが変更された, アーカイブプラグインとの接続が切れたなど) の表示を, 英語の内部エラーメッセージやプラグインからの診断情報から表示言語による原因と対処方法の説明に変更
* `改善` ファイルマネージャーで, プラグインで開いたアーカイブ内のフォルダーを読み取れないとき (システムがプラグインのプロセスを終了した後など) のパネルを, 内部パスと英語のエラーメッセージから "アーカイブ内のこのフォルダーを読み取れません", アーカイブ内の場所と原因の表示に変更し, ボタンを "アーカイブを開き直す" (元のフォルダーに戻る) と "戻る" に変更
* `改善` ファイルマネージャーでプラグインがアーカイブを開く, 展開する, 編集するのに失敗し, 具体的な原因 (アーカイブの破損, ストレージの空き容量不足, 同じ名前のファイルやフォルダーがあるなど) を示した場合は, その説明を表示するように変更; 示さない場合は従来どおり原因に応じた AutoJs6 のメッセージを表示
* `改善` ファイルマネージャーの画像ファイルの行にある "インフォメーション" ボタンを "編集する" ボタンに変更し, 他のアプリで画像を編集可能に (画像をタップすると情報を表示)
* `改善` ファイルマネージャーのプロジェクトフォルダーの行に "実行" と "編集する" ボタンを追加し, フォルダーを開かずにプロジェクトを実行したりプロジェクト設定を編集したりできるように (Python プロジェクトは "実行" のみ; 行が狭い場合はボタンを "詳細" メニューに格納)
* `改善` ファイルマネージャーのフォルダー行の "詳細" ボタンを, ファイル行と上部パスバーの "詳細" ボタンに揃えて配置

# v6.8.0

###### 2026/11/03 - 一部機能をプラグイン化, 更新時は注意

* `ヒント` 一部の組み込み機能 (OCR, バーコード認識, OpenCV, OpenCC, Pinyin, MediaInfo, ターミナル, オフライン文書など) を独立したプラグインで提供, 使用前にプラグインセンターで対応プラグインのインストールと有効化が必要
* `ヒント` Rhino エンジンの Promise と一部の構文の動作を ECMAScript 仕様に準拠 (Promise コールバックをマイクロタスクで実行, const 変数への再代入で TypeError をスローなど), 旧動作に依存するスクリプトは調整が必要な場合あり
* `ヒント` console 要素と浮動コンソールは現在のスクリプトのログを表示し, グローバルログは globalconsole 要素またはログページで確認
* `ヒント` パッケージ化アプリの対象 SDK を 29 から 37 に変更, 共有ストレージとローカルネットワークへのアクセスにはシステム要件に従う許可が必要
* `ヒント` パッケージ化アプリで images など OpenCV に依存する機能を使用する場合, パッケージ作成時に OpenCV プラグインの選択が必要
* `新機能` 設定ウィザード, 初回使用時に権限申請とプラグインインストールを順に完了し, 初回起動後はホーム画面の歓迎メッセージから利用可能 (場所: 設定 > 構成 > 設定ウィザード)
* `新機能` プラグインインストールウィザード, 公式プラグインをカテゴリ別に選択して一括インストールし, Shizuku/Root/Dhizuku の権限がある場合は 3-Setup Installer プラグインでサイレントインストール (場所: 設定ウィザード/ホームのプラグインタブの浮動ボタンメニュー/プラグインセンターの "+" メニュー)
* `新機能` 権限申請ウィザード, 必要な権限を選択して順に申請し, "標準"/"最小"/"すべて" の組み込みプロファイルとカスタムプロファイルに対応 (場所: 設定ウィザード/ホームドロワーの "権限" グループ見出しボタン)
* `新機能` Rhino エンジンが class 構文に対応し, フィールド, 静的ブロック, プライベートメンバー, Error/Array/Map などの組み込み型の継承, Java クラスとインターフェースの継承をサポート (参照: プロジェクト文書 > [クラス構文](https://supermonster003.github.io/AutoJs6-Documentation/#/classSyntax))
* `新機能` Rhino エンジンが async/await に対応し, async 関数, async アロー関数, async メソッド, async ジェネレーター, for await をサポート (参照: プロジェクト文書 > [async/await と continuation](https://supermonster003.github.io/AutoJs6-Documentation/#/asyncAwait))
* `新機能` Node.js Runtime と Bun Runtime プラグイン, Node.js と Bun のスクリプトやプロジェクトを実行し, 自動化, 画像, UI, ファイルなど AutoJs6 の大部分のスクリプト機能を利用可能
* `新機能` Python Runtime, Lua Runtime, QuickJS Runtime プラグイン, Python, Lua, QuickJS (JavaScript) のスクリプトを実行
* `新機能` Java Runtime と Kotlin Runtime プラグイン, Java/Kotlin ソースをコンパイルして実行 (Java は Android 7+, Kotlin は Android 8+ が必要)
* `新機能` TypeScript Engine プラグイン, TypeScript ファイルとプロジェクトをコンパイルして実行し, 型チェックと UI モードの TSX レイアウトに対応, 定期タスク, ショートカット, ログページからも TypeScript を実行可能
* `新機能` ai モジュール, AI プロバイダープラグイン (3-Stone AI など) を通じてローカルまたはオンラインのモデルを呼び出し, ストリーミング出力, 永続セッション, 構造化 JSON 結果に対応 (参照: サンプルコード > ai)
* `新機能` ai.agent スクリプト API, 3-Stove Agent のタスク (プランモードとバックグラウンドタスクを含む) を開始, 制御し, スクリプトをエージェントから呼び出せるよう登録可能 (3-Stove Agent プラグインが必要) (参照: サンプルコード > agent)
* `新機能` MCP Server プラグイン, MCP クライアントから AutoJs6 のスクリプト, ファイルとデバイス操作を利用 (場所: ホームドロワー/プラグインセンター)
* `新機能` compose モジュール, Jetpack Compose で UI, 浮動ウィンドウ, ダイアログを構築し, コードエディターから 3-Block Compose ビジュアルデザイナーで UI を開いて編集可能 (3-Block Compose プラグインが必要) (参照: サンプルコード > 3-Block Compose)
* `新機能` speech モジュール, オフライン音声認識, ウェイクワード検出, 音声合成, 話者認識, 音声分析を提供 (3-Macaw Speech プラグインが必要) (参照: サンプルコード > 3-Macaw Speech)
* `新機能` 3-Shell Terminal プラグイン, アプリ内でターミナルを使用し, スクリプトから terminal グローバルオブジェクトでターミナルセッションを管理 (場所: ホームドロワー/プロジェクトツールバー/ファイルマネージャーのフォルダーメニュー) (参照: サンプルコード > ターミナル)
* `新機能` installer モジュール, アプリのインストール, 更新, アンインストールを行い, Shizuku/Root/Dhizuku によるサイレント操作に対応 (3-Setup Installer プラグインが必要) (参照: プロジェクト文書 > [インストーラー](https://supermonster003.github.io/AutoJs6-Documentation/#/installer))
* `新機能` mail モジュール, メールの送受信, 検索, 添付ファイルのダウンロード, 新着メールの監視に対応 (3-Stamp Mail プラグインが必要) (参照: プロジェクト文書 > [メール](https://supermonster003.github.io/AutoJs6-Documentation/#/mail))
* `新機能` epub モジュール, 電子書籍の内容の読み取りとリーダーの起動に対応 (3-Folio EPUB プラグインが必要) (参照: プロジェクト文書 > [電子書籍](https://supermonster003.github.io/AutoJs6-Documentation/#/epub))
* `新機能` gallery モジュール, 画像の選択, 表示, 編集, 変換に対応 (3-Maple Image プラグインが必要) (参照: プロジェクト文書 > [ギャラリー](https://supermonster003.github.io/AutoJs6-Documentation/#/gallery))
* `新機能` imgui グローバルオブジェクト, Dear ImGui で浮動ウィンドウと全画面 UI を構築 (ImGui プラグインが必要)
* `新機能` yolo モジュール, YOLO プラグインによる物体検出 (参照: プロジェクト文書 > [YOLO](https://supermonster003.github.io/AutoJs6-Documentation/#/yolo))
* `新機能` files.batchRename メソッド, 検索と置換, 正規表現, カウンター, 日付などのルールでファイルを一括リネームし, プレビューと元に戻すに対応 (Batch Rename プラグインが必要) (参照: プロジェクト文書 > [ファイル](https://supermonster003.github.io/AutoJs6-Documentation/#/files))
* `新機能` plugins.tools モジュール, プラグインが提供するツールの一覧取得と呼び出し (ツールを提供するプラグインが必要) (参照: プロジェクト文書 > [プラグイン](https://supermonster003.github.io/AutoJs6-Documentation/#/plugins))
* `新機能` images.quantize/quantizeToFile メソッドと images.save などの量子化オプション, PNG 画像を圧縮 (Image Quantization プラグインが必要)
* `新機能` flow モジュールと waitAsync グローバルメソッド, 待機と操作をチェーン形式で組み立て, 分岐, ループ, タイムアウト, 再試行, キャンセルに対応 (参照: プロジェクト文書 > [フロー](https://supermonster003.github.io/AutoJs6-Documentation/#/flow))
* `新機能` smartClick/scrollUntil/typeInto/launchAndWait などの自動化メソッドと waitForIdle/waitForToast などの待機メソッド, ウィジェットのクリック, スクロール検索, テキスト入力, アプリ切り替えに対応 (Flow のチェーン呼び出しに対応)
* `新機能` select メソッドが文字列セレクター構文に対応し, 属性, 正規表現, 真偽条件を組み合わせ可能
* `新機能` UiObject とウィジェットコレクションに isStale/waitUntilGone/toJSON/first/last/clickEach などのメソッドを追加, ノード状態の待機, シリアライズ, ウィジェットごとの操作に対応
* `新機能` auto.findWindows/explain/dump メソッド, 条件によるウィンドウの取得, セレクターの診断, ノードツリーのダンプに対応
* `新機能` shell.spawn/shizuku.spawn メソッド, コマンドをプロセスとして実行して出力をリアルタイムに読み取り, 入力の書き込み, 疑似端末, プロセスの終了に対応 (adb オプションと shizuku.spawn は Shizuku, root オプションは Root 権限が必要)
* `新機能` Shell コンストラクターが { cmd, root, adb, pty, env, cwd } オプションオブジェクトに対応し, $shell.setDefaultOptions/checkAccess などのメソッドを追加 (Auto.js Pro 互換)
* `新機能` settings モジュール, アプリ設定の読み取り, 変更, カテゴリ別エクスポートに対応 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (参照: プロジェクト文書 > [設定](https://supermonster003.github.io/AutoJs6-Documentation/#/settings))
* `新機能` work_manager モジュール, 定期タスクとブロードキャストタスクを管理 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (参照: プロジェクト文書 > [Work Manager](https://supermonster003.github.io/AutoJs6-Documentation/#/workManager))
* `新機能` power_manager モジュール, バッテリー最適化除外の確認と申請に使用 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (参照: プロジェクト文書 > [Power Manager](https://supermonster003.github.io/AutoJs6-Documentation/#/powerManager))
* `新機能` memory モジュール, スクリプトから AutoJs6 のメモリ診断データ (メモリスナップショット, 回収されていないスクリプトランタイム, hprof ヒープダンプなど) を読み取り (参照: プロジェクト文書 > [メモリ](https://supermonster003.github.io/AutoJs6-Documentation/#/memory)) _[`issue #452`](https://github.com/SuperMonster003/AutoJs6/issues/452)_
* `新機能` tts モジュール, テキスト読み上げに使用 (参照: プロジェクト文書 > [テキスト読み上げ](https://supermonster003.github.io/AutoJs6-Documentation/#/tts))
* `新機能` pangu グローバルオブジェクト, 中国語と欧文の混在時の空白処理と検査に使用 (参照: プロジェクト文書 > [テキスト間隔](https://supermonster003.github.io/AutoJs6-Documentation/#/pangu))
* `新機能` colors モジュールに distance/blend/contrast/harmony などのメソッドと colors.theme オブジェクトを追加, 色の計算, 配色の生成, OKLab/OKLCH 色空間の変換, アプリのテーマカラーの変更に対応 (参照: サンプルコード > 画像と色)
* `新機能` images.countPointsByColor/getMeanColor メソッド, 一致する色の画素数と平均色を取得
* `新機能` device.getMarketName メソッドと device.pageSize プロパティ (getter), デバイスの市場名とシステムのメモリページサイズを取得 _[`issue #513`](https://github.com/SuperMonster003/AutoJs6/issues/513)_
* `新機能` console.setTimeVisible/setTimeFormat/setColorful/setAvoidStatusBar/setInputVisible メソッドと対応する console.build オプション
* `新機能` runtime.loadAar/loadJarWithR8 メソッド, AAR ファイルの動的読み込みと R8 Compiler プラグインによる JAR ファイルの読み込みに対応 (後者は実験的)
* `新機能` UI レイアウトがプロジェクトの res ディレクトリの文字列, 色, スタイル, 画像などのリソースに対応し, ナイトモード, 言語, 画面の向きなどに応じた修飾子ディレクトリを選択 (参照: プロジェクト文書 > [ユーザーインターフェース](https://supermonster003.github.io/AutoJs6-Documentation/#/ui))
* `新機能` ネイティブ Android XML レイアウトがより多くのウィジェット属性, ConstraintLayout/CoordinatorLayout レイアウト, Material コンポーネントに対応 (参照: プロジェクト文書 > [Android XML 属性](https://supermonster003.github.io/AutoJs6-Documentation/#/uiAndroidAttributes))
* `新機能` ui.useAndroidLayout メソッド, Android ネイティブレイアウト要素の対応を有効化
* `新機能` UI モードの globalconsole 要素でグローバルログを表示し, console 系要素でタイトル, スタイルと入力欄の設定に対応
* `新機能` UI モードのイベントリスナーがコルーチンの中断 (dialogs.confirm(...).await() など) に対応し, スクリプトプロジェクトで continuation 機能の有効化が必要 (参照: プロジェクト文書 > [継続](https://supermonster003.github.io/AutoJs6-Documentation/#/continuation))
* `新機能` sqlite モジュールのデータベースコールバックが onDowngrade メソッドに対応し, データベースのバージョンダウンを処理 (参照: プロジェクト文書 > [SQLite](https://supermonster003.github.io/AutoJs6-Documentation/#/sqlite))
* `新機能` "AutoJs6 設定の管理" ページ, アプリ設定のカテゴリ別エクスポート/インポート, 既定値への復元, 直前の操作の取り消しに対応し, 認証情報の暗号化保存と自動バックアップをサポート (場所: 設定 > 構成 > AutoJs6 設定の管理)
* `新機能` ショートカットバックアップ機能, ホーム画面のショートカットを自動保存し, エクスポート/インポートと一括復元に対応 (場所: 設定 > 構成 > ショートカットバックアップ)
* `新機能` アクセシビリティサービスマネージャー, サービスの開始/停止, キャッシュ削除, 自己検査, イベント監視と診断情報のコピーに対応 (場所: ホームドロワーのアクセシビリティサービス項目)
* `新機能` ファイルマネージャーが複数ファイルの選択と一括コピー/移動/削除に対応し, パスバーを追加して親フォルダーへの移動, 戻る/進む, SD カードへの切り替えに対応
* `新機能` ファイルマネージャーが Shizuku または Root による制限付きフォルダーの閲覧とファイルの編集に対応 (対応する権限が必要, アクセス可能な範囲はシステムによる)
* `新機能` ファイルマネージャーのスクリプトメニューに "浮動実行", 浮動ツールバーでスクリプトの実行/停止, 編集とログ確認に対応
* `新機能` ファイルマネージャーが対応するプラグインを通じて, アーカイブの閲覧, Markdown/HTML ファイルのプレビュー, 画像の表示, 音声と動画の再生, 電子書籍の表示に対応
* `新機能` ファイルマネージャーが APK/APKS/XAPK/AAB などのインストールパッケージの情報とマニフェストの表示に対応
* `新機能` ファイルマネージャーが Batch Rename プラグインによるファイルとフォルダーの一括リネームに対応し, 新しい名前のプレビュー, 元に戻す, リネーム履歴をサポート (場所: 複数選択ツールバー/フォルダーメニュー/リネームダイアログの "その他" メニュー)
* `新機能` ファイルマネージャーのスクリプトメニューに "AutoJs4 で実行" と "AutoJs4 で実行して比較" を追加, AutoJs4 エンジンでスクリプトを実行して結果を比較 (AutoJs4 Runtime プラグインが必要)
* `新機能` コードエディターが Ace Editor プラグインによる Ace エディターに対応し, コード補完, 引数ヒント, ホバー文書, 診断, ショートカットパネルを提供, 設定でエディターエンジンを選択可能
* `新機能` コードエディター内で ui モードスクリプトのレイアウトをプレビューでき, プレビュー内のウィジェットをタップすると対応するソースコードへ移動 (場所: ツールバーの "プレビュー" スイッチ)
* `新機能` コードエディターの下部ログパネル, スクリプトの開始/停止とスタックフレームのソースへの移動に対応 (by [M17764017422](https://github.com/M17764017422)) _[`pr #502`](https://github.com/SuperMonster003/AutoJs6/pull/502)_
* `新機能` コードエディターが専用の設定ページ, 没入型全画面モード, ファイルエンコーディングの変換に対応し, 情報バーにカーソル位置とエンコーディングを表示
* `新機能` レイアウト分析に検索バーと "セレクターとしてコピー" を追加し, ノードツリーの保存とオフライン分析に対応, "コード生成" がより多くの待機方式, 操作, Flow スタイルに対応
* `新機能` テーマカラーがカスタムカラーライブラリに対応し, 新規作成, 複製, インポート/エクスポートとライブラリ内の色の管理が可能
* `新機能` スマートカラーライブラリ, ナイトモード, 時間帯, 日の出/日の入り, バッテリー残量などの状態に応じてテーマカラーを自動で切り替え, "壁紙に従う" などのプリセットを内蔵
* `新機能` バージョン履歴がプレビュー, 差分比較, 手動スナップショット, バージョンの固定に対応し, ごみ箱が一括復元と内容のプレビューに対応, どちらも保持ポリシーを設定可能
* `新機能` 定期タスクで月次/年次/カウントダウンと繰り返し終了条件に対応 _[`issue #294`](https://github.com/SuperMonster003/AutoJs6/issues/294)_ _[`issue #537`](https://github.com/SuperMonster003/AutoJs6/issues/537)_
* `新機能` プロジェクトフォルダーで定期タスクとブロードキャストタスクを作成でき, ブロードキャストタスクに "メール受信時" タイプを追加 (3-Stamp Mail プラグインが必要)
* `新機能` ホームドロワーの "画面の色を取得" ツール (3-Color Picker プラグインが必要)
* `新機能` 開発者オプションに "メモリ診断" ページを追加, メモリ使用量と終了後も回収されていないスクリプトを表示し, hprof ヒープダンプのエクスポートに対応 (場所: 開発者オプション > メモリ診断)
* `新機能` 開発者オプションでプロセス終了記録を表示可能 (Android 11+), また Node.js スクリプトをブレークポイントでデバッグするための "Node.js スクリプトで Inspector を許可" スイッチを追加
* `新機能` コード生成モデルの管理ページ, ローカルからのインポート, 必要に応じたダウンロード, 複数バージョンの管理, 公式モデルの更新に対応 (場所: 設定 > アクセシビリティサービス > コード生成モデル)
* `新機能` パッケージ化アプリが Node.js プロジェクトとスクリプトに対応, 実行時に Node.js Runtime プラグインが必要
* `新機能` パッケージ化アプリがビルド時の TypeScript プロジェクトのコンパイルに対応し, コンパイル結果の暗号化も可能
* `新機能` パッケージ設定でログの表示/非表示とランチャーショートカットの設定に対応 _[`issue #550`](https://github.com/SuperMonster003/AutoJs6/issues/550)_
* `新機能` VSCode プラグイン接続で QR スキャン, ペアリング確認と LAN 検出に対応 (VSCode プラグイン 1.1.0+ が必要)
* `新機能` VSCode プラグインからのリモートファイル管理とデバイス上でのスクリプト実行に対応 (VSCode プラグイン 1.1.0+ が必要)
* `新機能` クライアントモードとサーバーモードに接続マネージャーを追加し, クライアントモードで予期しない切断後の自動再接続に対応
* `修正` スクリプトの終了後や一部のページを閉じた後にメモリが解放されず, 繰り返し実行するとメモリ使用量が増え続ける問題 (threads.start, タイマー, WebSocket, webview ウィジェット, runtime.loadDex を使うスクリプトなど) _[`issue #548`](https://github.com/SuperMonster003/AutoJs6/issues/548)_
* `修正` 新しいバージョンが書き込んだデータ (ダウングレードインストール後など) があると AutoJs6 とパッケージ化アプリが起動時にクラッシュする, またはバージョン履歴やごみ箱などのデータを開けない問題
* `修正` Android 14+ で画面キャプチャ権限申請時にフォアグラウンドサービス起動の異常でアプリがクラッシュする場合がある問題 _[`issue #516`](https://github.com/SuperMonster003/AutoJs6/issues/516)_
* `修正` Android 14+ で画面の回転後や画面が静止した後に images.captureScreen が SecurityException をスローする問題
* `修正` 複数のスレッドやファイルから OCR を繰り返し呼び出すと画面キャプチャ権限を何度も申請する場合がある問題 _[`issue #551`](https://github.com/SuperMonster003/AutoJs6/issues/551)_
* `修正` Paddle OCR プラグインのサービスが切断後に回復しない, または未実行時に自動で起動しない問題 _[`issue #515`](https://github.com/SuperMonster003/AutoJs6/issues/515)_ _[`issue #525`](https://github.com/SuperMonster003/AutoJs6/issues/525)_ _[`issue #517`](https://github.com/SuperMonster003/AutoJs6/issues/517)_
* `修正` 一部のシステム (ColorOS など) で未実行のプラグインに接続できず, プラグインセンターで手動で有効化する必要があった問題
* `修正` パッケージ化アプリで Paddle OCR と Rapid OCR を順に使うとクラッシュする場合がある問題, および複数バージョンの Paddle OCR プラグインを同時に選択すると OCR を使えない問題
* `修正` app.isInstalled/kill などでパッケージ名引数を正常に使えない問題 _[`issue #495`](https://github.com/SuperMonster003/AutoJs6/issues/495)_
* `修正` dialogs.multiChoice の複数選択結果が誤って文字列に変換される問題 _[`issue #518`](https://github.com/SuperMonster003/AutoJs6/issues/518)_
* `修正` ループ本体の const 宣言が反復ごとに再代入されない問題 (for/while ループ本体の `const item = list[i]` が常に最初の値のままになるなど)
* `修正` Rhino エンジンのスコープ, 引数変換, 一部の組み込みメソッド (Object.fromEntries, Object.defineProperty など) の動作が正しくない問題 _[`Rhino #2518`](https://github.com/mozilla/rhino/issues/2518)_
* `修正` Android 7.x で Unicode プロパティエスケープを使う正規表現が例外をスローする問題
* `修正` runtime.loadJar が新しい Java バージョンでコンパイルされた class ファイルを読み込めない問題, および Android 7.x で runtime.loadDex/loadJar が失敗する場合がある問題
* `修正` コルーチン内の await が拒否時にエラーをスローしない, 再開後に再び中断するとスクリプトが終了する, Promise の wait メソッドがスクリプトスレッドでブロックし続ける問題
* `修正` Root 権限のないデバイスで shell 関連のメソッドを呼び出すとフリーズする場合がある問題
* `修正` スレッドの終了時にスクリプトのダイアログが閉じる場合や, スクリプトの停止時に子スレッドが画像を処理中の場合にアプリがクラッシュする場合がある問題
* `修正` 子スレッドやタイマーの終了後にスクリプトがまれに自動終了しない問題, および setInterval タイマーを持つスクリプトの停止時にまれにエラーになる問題
* `修正` ui.run, threads.disposable, ブロッキングダイアログ, ジェスチャーなどのメソッドが他のスレッドの結果を待つ際にまれに早く戻る, またはブロックし続ける問題
* `修正` 浮動コンソールの位置とサイズの設定が呼び出し順の影響を受ける問題, およびタイトルバーのドラッグが効かなくなる場合がある問題
* `修正` console.log などでオブジェクトや配列を出力すると文字列値が単一引用符で囲まれず, Auto.js 4 の形式と異なる問題
* `修正` http リクエストの insecure オプションにより後続のリクエストが証明書の検証をスキップする場合がある問題, およびリリース版の HTTP リクエストがネットワークセキュリティ構成により予期せずブロックされる場合がある問題
* `修正` http.getAsync などが返す Promise の then コールバックでレスポンス本文を読み取ると NetworkOnMainThreadException がスローされる問題
* `修正` UI モードの WebView ウィジェットでファイル選択画面を開けない問題
* `修正` UI モードの list/grid ウィジェットのアイテムテンプレート内の式が現在のアイテムにアクセスできず, リスト項目が空白になる問題
* `修正` UI レイアウトで RelativeLayout の配置, paddingHorizontal/paddingVertical, scrollbars などの属性が効かない, またはレイアウトの読み込みに失敗する問題, および UI スクリプトが分割画面で予期せず終了する場合がある問題
* `修正` セレクターの正規表現引数, contains 系セレクター, 結果数の上限が正しく動作しない問題, およびグローバルセレクターメソッドがスローした例外を try/catch で捕捉できない問題
* `修正` UiObject#child/parent などのメソッドが無限に再帰する, UiObject#clickBounds がスクリプトのイベントループを予期せず終了させる, findOnUiThread 有効時にウィジェット検索が永久に待機する場合がある問題
* `修正` アクセシビリティサービスの再起動後にセレクターのクエリが空の結果を返しイベントコールバックが動作しなくなる問題, およびサービスの状態と開始/停止がホームドロワーのスイッチと一致しない問題
* `修正` back などの操作を連続して実行するとアクセシビリティサービスが予期せず中断される場合がある問題 _[`issue #527`](https://github.com/SuperMonster003/AutoJs6/issues/527)_
* `修正` automator のグローバル操作の初回呼び出しで NullPointerException が発生する場合がある問題, およびジェスチャーの縦座標のスケーリングが正しくない問題
* `修正` 通知オブザーバーがシステム通知をトーストとして報告し, 通知イベントを取りこぼす問題
* `修正` currentPackage/currentActivity が既に閉じたウィンドウ (システム UI やランチャーなど) のパッケージ名と Activity を返す場合がある問題 (by [DeanTMaxim](https://github.com/DeanTMaxim)) _[`issue #570`](https://github.com/SuperMonster003/AutoJs6/issues/570)_ _[`pr #571`](https://github.com/SuperMonster003/AutoJs6/pull/571)_
* `修正` images の一部のメソッドが画像を早期に回収する, ネイティブメモリをリークする, 不正な引数でアプリをクラッシュさせる場合がある問題
* `修正` images.findImage/matchTemplate/matchFeatures の一致結果, 座標精度, 並び順が正しくない問題, および images.invert/clip などのメソッドの処理結果が誤っている問題
* `修正` colors.isSimilar/images.detectColor の hs アルゴリズムの結果が誤っている問題, および colors.rgb/rgba が小数やパーセントの成分を正しく処理できない問題
* `修正` 外部 URI, バックグラウンド, Tasker からスクリプトを実行すると元のパスや拡張子が失われる, または実行できない問題 _[`issue #545`](https://github.com/SuperMonster003/AutoJs6/issues/545)_ _[`issue #501`](https://github.com/SuperMonster003/AutoJs6/issues/501)_
* `修正` /sdcard のリンクがないデバイス (Fire OS など) で, インテントから /sdcard パスで起動したスクリプトが見つからない問題 (by [djbclark](https://github.com/djbclark)) _[`pr #558`](https://github.com/SuperMonster003/AutoJs6/pull/558)_
* `修正` ファイルマネージャー, 定期タスク, 外部インテントから実行した auto ファイルが JavaScript スクリプトとして実行される問題
* `修正` スクリプトプロジェクトが project.json で指定したエントリーで実行されない問題, および BOM 付きのスクリプトが実際のエンコーディングで読み込まれない問題
* `修正` 外部 URI からのインポートで, ファイル名の処理が不適切なため対象フォルダーの外に書き込む, または同名のファイルを上書きする場合がある問題
* `修正` ファイルマネージャーが読み取りの失敗を空のフォルダーとして表示する, ページに戻るとちらつく, またはスクロール位置がリセットされる, 項目に灰色の背景が残り続ける問題
* `修正` バージョン履歴やごみ箱からの復元で既存の内容が失われる場合がある, ファイルの移動後にバージョン履歴が追従しない, マルチユーザー環境でアクセスできない問題
* `修正` ページの再作成後にコードエディターがカーソル, 選択範囲, 未保存の内容を失う場合がある問題, およびソフトキーボードがコンテンツ領域を覆う問題
* `修正` 狭い画面でホームドロワーのコントロールが切れる問題, およびホーム画面を閉じたときやマルチタッチ時にアプリがクラッシュする場合がある問題
* `修正` ホームドロワーの "フォアグラウンドの時に画面を表示し続ける" の保存値が無効な場合にホーム画面がクラッシュする場合がある問題 (by [djbclark](https://github.com/djbclark)) _[`pr #557`](https://github.com/SuperMonster003/AutoJs6/pull/557)_
* `修正` 浮動ボタンメニューに表示される最近のアプリのパッケージ名と Activity 情報が正しくない問題 _[`issue #529`](https://github.com/SuperMonster003/AutoJs6/issues/529)_
* `修正` 浮動ボタンの "スクリプト実行" ダイアログを最小化すると復元できない場合がある問題 (試験的修正) _[`issue #500`](https://github.com/SuperMonster003/AutoJs6/issues/500)_
* `修正` プラグインセンターの更新時にインストール済みのプラグインが消える, 空のリストが表示される, 誤ったバリアントをインストールする (x86 デバイスで x86_64 パッケージを選ぶなど) 場合がある問題
* `修正` 権限の付与後や一時的な接続失敗後にプラグインを有効化できない問題, および Offline Docs プラグインをオフにした後に再び有効化できない問題
* `修正` AutoJs6 の更新後, 初めて Shizuku 関連の機能を使うと Shizuku サービスを使用できないと報告される問題
* `修正` AutoJs6 の強制停止後も Shizuku で起動したコマンド (音量キーの監視など) がバックグラウンドで動作し続け, 蓄積していく問題 _[`issue #474`](https://github.com/SuperMonster003/AutoJs6/issues/474)_
* `修正` Shizuku 権限のみの場合に RootAutomator を作成できない問題, およびスクリプトの記録終了後に入力イベント監視プロセスが終了しない問題
* `修正` 設定の "'音量+' キーでスクリプトの実行を制御" スイッチがアプリを再起動しないと反映されない問題
* `修正` APK のパッケージ化をキャンセルするとビルド失敗と報告される問題, および署名証明書の検証と Android 9-11 での署名の認識が正しくない問題
* `修正` ランタイムコンポーネントのないパッケージ化アプリで shell のネイティブライブラリが見つからずクラッシュする場合がある問題, およびパッケージ化した UI スクリプトが起動時にまれに空白ページを表示して終了する問題
* `修正` バックグラウンドで APK をインストールする際にインストールの確認を続行できない問題
* `修正` VSCode プラグインからプロジェクトを保存すると削除済みのファイルがデバイスに残る問題 _[`vscode-ext issue #29`](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension/issues/29)_
* `修正` VSCode プラグインでプロジェクトアーカイブ受信時にログ処理でメモリ不足になる場合がある問題 _[`issue #523`](https://github.com/SuperMonster003/AutoJs6/issues/523)_
* `修正` 無効になった VSCode プラグイン接続がログの送信をブロックし, 新しい接続がログを受信できない問題 _[`issue #385`](https://github.com/SuperMonster003/AutoJs6/issues/385)_
* `修正` 更新の確認時にデバイスの ABI の優先順位でインストールパッケージを選択しない問題
* `修正` 画面座標の換算 (cXy/cYx/setScaleBases) が正しくない問題, および自然な向きが横向きのデバイスで device.width/height が入れ替わる問題
* `修正` タイムアウトを指定しない device.keepAwake/keepScreenOn/keepScreenDim のウェイクロックがスクリプトの終了後も解放されない問題
* `修正` IntelliJ IDEA/Gradle でプロジェクトをビルドする際にモジュールの依存関係, SDK, パッケージ化テンプレートのパスが正しく解決されない問題
* `改善` 重要でない部品の初期化を遅延し, アプリ起動を高速化
* `改善` アプリ起動時の自動権限ダイアログを廃止し, 全ファイル管理権限がない場合はホームに直接許可できる通知を表示
* `改善` アプリとパッケージ化アプリを Android 17 と 16 KB メモリページのデバイスに対応
* `改善` インストールパッケージ内の依存関係, 言語リソース, 画像リソースを削減してサイズを縮小
* `改善` UI, 例外メッセージ, エンジンのエラーメッセージの多言語表示を改善
* `改善` 更新の確認で GitHub REST API を通じてバージョンとインストールパッケージの情報を取得
* `改善` アプリに簡体字中国語と英語のリリース履歴を内蔵し, その他の言語はオンラインで取得してキャッシュ
* `改善` オフラインのプロジェクト文書をプラグイン化 (Offline Docs プラグイン), 個別のインストールと更新に対応
* `改善` パッケージ化テンプレートをプラグイン化 (APK Builder Template プラグイン), パッケージ化時にテンプレートの互換性を検証
* `改善` ML Kit OCR/ML Kit Barcode/Rapid OCR/OpenCV/Image Quantization 関連機能をプラグイン化
* `改善` OpenCC/Pinyin/Pinyin4j/MediaInfo 関連機能をプラグイン化
* `改善` APK のインストールは 3-Setup Installer プラグインのインストールダイアログを使用し, プラグインを使用できない場合はシステムのインストーラーを使用, APKS/XAPK などの分割 APK コンテナのインストールにはこのプラグインが必要
* `改善` プラグインセンターのオンラインインストールと更新, バリアントの選択, 並べ替え, プラグイン設定, リリース履歴の表示を改善し, リストの読み込みと更新をよりスムーズに
* `改善` 公式プラグインはインストール後に既定で有効になり, テーマカラー, ナイトモード, 言語は AutoJs6 の設定に従う
* `改善` プラグインセンターで新しくインストールしたプラグインを一時的に上部に固定し, "新規インストール" または "有効化失敗" と表示
* `改善` ホームのプラグインタブの浮動ボタンメニューでインストールウィザードとプラグインライブラリを優先表示し, 浮動ボタンの長押しでプラグインセンターを開く
* `改善` Rhino エンジンを上流と同期し, new.target や Uint8Array の Base64/Hex 変換などの新機能に対応, スクリプトの起動効率と互換性を向上
* `改善` Rhino エンジンの分割代入, スプレッド, オプショナルチェーン, Proxy/Reflect, BigInt, ブロックレベルの関数宣言などの動作を ECMAScript 仕様に準拠
* `改善` グローバル Promise を Rhino の組み込み実装に統一し, Promise.any/withResolvers/try メソッドを追加, 未処理の拒否はコンソールにエラーとして出力
* `改善` 組み込みの com.stardust 互換クラスのコピーを削除し, com.stardust プレフィックスで参照するクラス名は AutoJs6 の同名の実装にマップ (参照: プロジェクト文書 > [AutoJs4 ランタイム](https://supermonster003.github.io/AutoJs6-Documentation/#/autojs4Runtime))
* `改善` ファイルログを組み込み実装に変更し, 文書化された設定と一般的な PatternLayout 書式を維持, その他の Log4j API は提供終了
* `改善` ocr はインストール済みのエンジンを既定で ML Kit/Paddle/Rapid の順に自動選択し, Paddle エンジンは言語別 (profile) のプラグイン選択と文字方向分類の useCls オプションに対応
* `改善` pinyin/pinyin4j/opencc モジュールがカスタム読み辞書, 複数のローマ字方式, 一括変換, チェーン変換に対応
* `改善` images.matchTemplate/matchFeatures などのメソッドがより多くの引数に対応し, 複数点の色検索, テンプレートマッチング, 特徴マッチングの速度と精度を向上
* `改善` images.captureScreen は画面が静止しているときもフレームを適時に更新し, images.requestScreenCapture は画面全体の共有のみを申請して, Android 14+ で単一のアプリを選択した際にスクリーンショットと座標が一致しない問題を回避
* `改善` runtime.loadJar が DEX Compiler プラグインによる JAR ファイルの読み込みに対応 (実験的, 既定でオフ)
* `改善` KeyCode メソッドの引数の互換性を向上し, Shizuku 権限でのキーコード送信に対応 _[`issue #492`](https://github.com/SuperMonster003/AutoJs6/issues/492)_
* `改善` shell 関数が adb オプションに対応し, Shizuku 経由でコマンドを実行 (Auto.js Pro 互換)
* `改善` アクセシビリティサービスが Shizuku による自動有効化に対応
* `改善` device.getAndroidId が useSystemId 引数に対応し, Android 8.0+ で Shizuku/Root を通じてシステムの値を取得
* `改善` console.rawInput/input メソッドを復活し, コンソールの入力バーからテキストの読み取りや式の評価が可能
* `改善` 浮動コンソールの共通操作メニュー, サイズと時刻, 着色, 文字サイズ, 透明度の設定に対応
* `改善` media.playMusic がフォアグラウンド再生, オーディオフォーカス, 通知バーでの操作に対応
* `改善` ネイティブ Android XML レイアウトで適用できない属性はスキップしてコンソールに警告を出力し, レイアウト全体の読み込み失敗を回避
* `改善` コードエディターのテーマ配色とメニューレイアウトを統一し, ファイルを開く際の表示を高速化, スクリプトの実行後は実行ボタンが停止ボタンに切り替わる
* `改善` ファイルマネージャーのファイルプレビューとプラグイン操作の入口を統一し, リストの更新時にスクロール位置を保持
* `改善` バージョン履歴の重複スナップショットを回避し, ごみ箱から新しいパスへ復元する際にバージョン履歴も移行
* `改善` レイアウト分析の階層ビューが属性の概要, 親の強調表示, 親ウィジェットの段階的な選択に対応
* `改善` ホームドロワーの "コンピューターに接続" グループを "リモート接続" に名称変更
* `改善` 浮動ボタンと関連ウィンドウがアプリの言語とナイトモードに従う
* `改善` 既定のカラーライブラリのライト用とダーク用のウィンドウ背景を "背景色" の 1 項目に統合し, 自動追従または自動反転を選択可能, アップグレード前の選択は維持
* `改善` VSCode プラグイン接続にハートビート検出とデータ長の検証を追加 _[`issue #333`](https://github.com/SuperMonster003/AutoJs6/issues/333)_ _[`issue #523`](https://github.com/SuperMonster003/AutoJs6/issues/523)_
* `改善` VSCode プラグインから保存するファイルを相対ディレクトリ構造のまま作業ディレクトリに保存可能 _[`vscode-ext issue #37`](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension/issues/37)_
* `改善` サンプルコードに 3-Block Compose, 音声, 自動化フロー, コンソール操作, 電子書籍操作の例を追加
* `改善` Gradle ビルドで Kotlin/KSP/AGP/R8 の互換バージョンを動的に照合し, プラットフォームの互換データを AutoJs6-Gradle-Platform-Versions プロジェクトに移行
* `改善` 一部の依存関係またはローカルライブラリのバージョン調整 _[`CHANGELOG.md`](https://github.com/SuperMonster003/AutoJs6/blob/master/app/src/main/assets-app/doc/CHANGELOG.md#v680)_

# v6.7.0

###### 2026/03/14

* `新機能` プラグインセンター機能, プラグインのインストール/アンインストール/更新などの操作に対応 (入口: ホームドロワーボタン/ホームタブ)
* `新機能` 設定ページのランチャーショートカットに "プラグイン" オプションを追加, ショートカットからプラグインセンターページへ移動可能
* `新機能` バージョン履歴機能, 編集可能なファイルの履歴バージョンの表示/復元に対応 (入口: ホームドロワーボタン/ファイルマネージャーメニュー/コードエディタメニュー)
* `新機能` コードエディターに "多機能キーボード" > "記号設定" メニュー, 記号編集と構成単位の作成/インポート/エクスポートに対応
* `新機能` ゴミ箱機能, 削除済みファイル/フォルダーの表示/復元に対応 (入口: ホームドロワーボタン)
* `新機能` Paddle OCR (PP-OCRv5) プラグイン, 光学文字認識用
* `新機能` cvt モジュール, データ単位変換用 (プロジェクトドキュメント > [単位変換](https://supermonster003.github.io/AutoJs6-Documentation/#/cvt) を参照)
* `新機能` cvt.bytes メソッド, バイトデータ単位変換用 (プロジェクトドキュメント > [単位変換](https://supermonster003.github.io/AutoJs6-Documentation/#/cvt) を参照)
* `新機能` fmt モジュール, データ整形用 (プロジェクトドキュメント > [フォーマット](https://supermonster003.github.io/AutoJs6-Documentation/#/fmt) を参照)
* `新機能` fmt.bytes メソッド, バイトデータ整形用 (プロジェクトドキュメント > [フォーマット](https://supermonster003.github.io/AutoJs6-Documentation/#/fmt) を参照)
* `新機能` zip モジュール, ファイルの圧縮/展開操作用 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (プロジェクトドキュメント > [Zip](https://supermonster003.github.io/AutoJs6-Documentation/#/zip) を参照)
* `新機能` mediainfo モジュール, メディアファイルの詳細情報表示用 (プロジェクトドキュメント > [メディア情報](https://supermonster003.github.io/AutoJs6-Documentation/#/mediainfo) を参照)
* `新機能` s13n.bytes メソッド, バイトデータ標準化用 (プロジェクトドキュメント > [標準化](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n) を参照)
* `新機能` app.isDualInstalled メソッド, デュアルアプリがインストールされているかの検出用 (Shizuku または Root 権限が必要) _[`issue #450`](https://github.com/SuperMonster003/AutoJs6/issues/450)_
* `新機能` device.getSharedDeviceId メソッド, アプリ間で共有される統一デバイス ID の取得用 _[`issue #455`](https://github.com/SuperMonster003/AutoJs6/issues/455)_
* `新機能` device.setPointerLocation などの Toggleable 系メソッド, ポインター位置システム設定項目の設定または取得用 _[`issue #381`](https://github.com/SuperMonster003/AutoJs6/issues/381)_
* `新機能` dialogs.build メソッドが textAllCaps/(positive/negative/neutral)TextAllCaps オプション引数に対応, ボタンテキストを全て大文字にするかどうかを制御可能
* `新機能` images.loadAsync メソッド, ネットワーク画像リソースの非同期取得用 _[`issue #327`](https://github.com/SuperMonster003/AutoJs6/issues/327)_
* `新機能` ui.getNavigationBarHeight メソッド/navigationBarHeight プロパティ (getter), ナビゲーションバーの高さ取得用 _[`issue #456`](https://github.com/SuperMonster003/AutoJs6/issues/456)_
* `新機能` ui.getVisible(Status/Navigation)BarHeight メソッド/visible(Status/Navigation)BarHeight プロパティ (getter), ステータスバー/ナビゲーションバーの可視高さを取得 _[`issue #456`](https://github.com/SuperMonster003/AutoJs6/issues/456)_
* `新機能` http.put/del(ete)/head メソッド, 異なる種類の HTTP リクエストを送信
* `新機能` http.getAsync/postAsync/requestAsync などのメソッド, ネットワークリクエストの非同期送信用 _[`issue #423`](https://github.com/SuperMonster003/AutoJs6/issues/423)_
* `新機能` http モジュールのリクエスト関連メソッドで取得される body オブジェクトに stream/saveToFile/close などのメソッドを追加 _[`issue #452`](https://github.com/SuperMonster003/AutoJs6/issues/452)_
* `新機能` http モジュールのリクエスト関連メソッドがキャッシュ制御オプション引数 (cacheBody/bodyCacheThresholdBytes) に対応
* `新機能` http モジュールのリクエスト関連メソッドが安全でないオプション引数 (isInsecure/insecure) に対応, 証明書関連例外の無視に利用可能 _[`issue #417`](https://github.com/SuperMonster003/AutoJs6/issues/417)_
* `新機能` http モジュールのリクエスト関連メソッドが options.client オプションに対応, OkHttpClient.Builder (followRedirects など) の設定に利用可能 _[`issue #454`](https://github.com/SuperMonster003/AutoJs6/issues/454)_
* `新機能` auto.state プロパティ (getter) および shizuku.state プロパティ (getter), アクセシビリティサービス状態および Shizuku サービス状態取得用
* `新機能` UiObject#isShifted メソッド, コントロール位置変化の検出用 _[`issue #469`](https://github.com/SuperMonster003/AutoJs6/issues/469)_
* `新機能` UiObject#snapshot メソッド, コントロールの現在状態の取得用 _[`issue #469`](https://github.com/SuperMonster003/AutoJs6/issues/469)_
* `新機能` 等価系セレクター (UiSelector#id/text/...) および包含系セレクター (UiSelector#xxxContains) が正規表現引数に対応
* `新機能` セレクターの正規表現引数がフラグ (i, m, s, u) に対応
* `新機能` runtime.(set/is)JavaPrimitiveWrap メソッド, Java プリミティブ型ラップ戦略の設定または取得用 _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `新機能` autojs.restart/exit メソッド, AutoJs6 の再起動/終了に使用し, 再起動後の指定スクリプト実行に対応 _[`issue #460`](https://github.com/SuperMonster003/AutoJs6/issues/460)_
* `新機能` engines.myEngine().getStartTime() メソッド, スクリプトエンジン起動タイムスタンプ取得用 _[`issue #449`](https://github.com/SuperMonster003/AutoJs6/issues/449)_
* `新機能` crash グローバルメソッド, クラッシュレポートページのテスト用
* `新機能` structuredClone グローバルメソッド, JavaScript オブジェクトのディープコピー用 ( [MDN](https://developer.mozilla.org/zh-CN/docs/Web/API/Window/structuredClone) を参照)
* `新機能` 正規表現が lookbehind 構文に対応 _[`issue #464`](https://github.com/SuperMonster003/AutoJs6/issues/464)_
* `新機能` ファイルマネージャーに "移動先" および "コピー先" メニュー項目を追加, 操作中止および進捗状態表示に対応
* `新機能` ホームドロワーに "ポインター位置" ツールを追加
* `新機能` ホームドロワーに "すべてのファイル管理権限" スイッチを追加
* `新機能` ホームドロワーの "バックグラウンドから画面を表示" スイッチ (Xiaomi/Vivo デバイス向け)
* `新機能` 設定ページに "Java プリミティブ型ラップ" 設定オプションを追加 _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `新機能` 設定ページに "定時タスクスケジューリングエンジン" 設定オプションを追加, AlarmManager/WorkManager/JobScheduler に対応 _[`issue #457`](https://github.com/SuperMonster003/AutoJs6/issues/457)_ _[`issue #434`](https://github.com/SuperMonster003/AutoJs6/issues/434)_ _[`issue #449`](https://github.com/SuperMonster003/AutoJs6/issues/449)_ _[`issue #388`](https://github.com/SuperMonster003/AutoJs6/issues/388)_ _[`issue #378`](https://github.com/SuperMonster003/AutoJs6/issues/378)_ _[`issue #163`](https://github.com/SuperMonster003/AutoJs6/issues/163)_ _[`issue #53`](https://github.com/SuperMonster003/AutoJs6/issues/53)_ _[`issue #21`](https://github.com/SuperMonster003/AutoJs6/issues/21)_
* `新機能` 設定ページに "アプリランチャーアイコン" 設定オプションを追加, 適応アイコン/透明背景アイコンに対応 _[`issue #405`](https://github.com/SuperMonster003/AutoJs6/issues/405)_
* `新機能` 設定ページの "再起動方針", ホームドロワーの再起動ボタンで高速再起動を使うか設定
* `新機能` 設定ページに "画面キャプチャ権限申請遅延" 設定オプションを追加, 権限申請ウィンドウによる画面遮蔽を回避
* `新機能` パッケージ化アプリが起動時自動実行に対応し, 設定ページにスイッチを追加
* `新機能` パッケージ化アプリがアプリショートカット (ログページ/設定ページ) に対応
* `新機能` アプリパッケージ設定ページに取り消し/やり直し/保存ボタンを追加
* `新機能` パッケージ設定ページで構成の作成/変更/削除/インポート/エクスポートに対応 _[`issue #483`](https://github.com/SuperMonster003/AutoJs6/issues/483)_
* `新機能` Scrapers ツール (run-scrapers.mjs), Gradle ビルドデータと README 共通データ/テンプレートを自動更新
* `新機能` Gradle Wrapper 切り替えツール (gradle-wrapper-switcher), ローカル Gradle メジャーバージョン (Gradle 8.x と Gradle 9.x など) の切り替え用
* `修正` notice メソッドの引数個数および型制限の誤り _[`issue #462`](https://github.com/SuperMonster003/AutoJs6/issues/462)_
* `修正` ui.R プロパティ (getter) が正常に使用できない問題
* `修正` ui.post メソッドのコールバック引数内で例外が発生した際にサイレントに失敗する可能性がある問題
* `修正` isJavaClass/isJavaPackage などのグローバルメソッドが無効な問題
* `修正` timers.keepAlive メソッドの timeout 引数機能が無効な問題
* `修正` floaty.window/rawWindow メソッドが文字列引数を受け取れない問題 _[`issue #467`](https://github.com/SuperMonster003/AutoJs6/issues/467)_
* `修正` floaty.rawWindow に誤ったコンテキストが渡されることで一部コントロール表示が異常になる問題
* `修正` util.isString メソッドが無効な問題
* `修正` util.class[Name]/getClass[Name] が誤った結果を返す可能性がある問題
* `修正` util.java.array が Boolean などの型引数を正常に使用できない問題
* `修正` threads.disposable() が返すオブジェクトでデータアクセス時に予期せずボクシングされる可能性がある問題 _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `修正` console.build メソッドを複数回呼び出した際にログフローティングウィンドウのスタイルオプションが正常にリセットされない問題
* `修正` console.build メソッドの (title/content)BackgroundColor オプションが透明度または着色オプションを上書きする問題 _[`issue #458`](https://github.com/SuperMonster003/AutoJs6/issues/458)_
* `修正` サーバーモード接続時に画面回転や言語切替などの Activity 再生成で VSCode コンソールへログを出力できなくなる問題 _[`issue #385`](https://github.com/SuperMonster003/AutoJs6/issues/385)_
* `修正` console/toast などのメソッドで Java Double を表示した際に末尾の 0 が失われる可能性がある問題
* `修正` console/toast などのメソッドで BigInt データ型を表示できない問題
* `修正` toast が Toast インスタンスへの強参照によりメモリリークを起こす場合がある問題
* `修正` 一部グローバルオブジェクトが JavaScript のプロトタイプ属性およびメソッドを失う可能性がある問題
* `修正` XML 構文で JavaScript 式を属性値として使用した際に this オブジェクトの参照先が誤る可能性がある問題
* `修正` dialogs.build メソッドの linkify オプション引数機能が無効な問題
* `修正` dialogs.build メソッドがオブジェクト引数の元データを破壊する可能性がある問題
* `修正` canvas 要素コントロールの setMaxFps メソッド内部フレームレート計算の誤り
* `修正` images.concat メソッドで縦方向連結時に幅の計算値が誤る問題
* `修正` images.requestScreenCapture メソッド呼び出し時にユーザーが認可をキャンセルするとアプリがクラッシュする可能性がある問題
* `修正` images.captureScreen メソッドで取得したスクリーンショットに向きの誤りや黒い余白が入る可能性がある問題 _[`issue #337`](https://github.com/SuperMonster003/AutoJs6/issues/337)_
* `修正` images 関連の一部メソッドで領域引数使用時に 1 が誤ってパーセントとして解釈される問題
* `修正` images 関連の一部メソッドで例外発生時に oneShot フラグ機能が無効になる問題 _[`issue #372`](https://github.com/SuperMonster003/AutoJs6/issues/372)_
* `修正` images 関連の一部メソッドでメモリリークが起きる場合がある問題 _[`issue #372`](https://github.com/SuperMonster003/AutoJs6/issues/372)_
* `修正` images.save および ImageWrapper#saveTo メソッドで指定パスが存在しない場合に正常にファイル書き込みできない問題
* `修正` ImageWrapper#recycle メソッドの画像リソース回収機能が無効な問題
* `修正` ocr の一部オーバーロードメソッドが正常に使用できない可能性がある問題
* `修正` ocr.detect メソッドで得られる結果が ocr.mode と一致しない可能性がある問題 _[`issue #468`](https://github.com/SuperMonster003/AutoJs6/issues/468)_
* `修正` 一部デバイスで ML Kit OCR を正常に初期化できない問題 (試験的修正) _[`issue #8`](https://github.com/SuperMonster003/AutoJs6/issues/8#issuecomment-3117061768)_
* `修正` auto.registerEvent で登録されたアクセシビリティサービスイベントが他のスクリプトに誤ってクリアされる問題 _[`issue #466`](https://github.com/SuperMonster003/AutoJs6/issues/466)_ _[`issue #343`](https://github.com/SuperMonster003/AutoJs6/issues/343#issuecomment-3263953918)_
* `修正` Android 10 において UiObject#child メソッドが ArrayIndexOutOfBoundsException を発生させる可能性がある問題 _[`issue #416`](https://github.com/SuperMonster003/AutoJs6/issues/416)_
* `修正` 組み込みモジュールの呼び出し時に Rhino コンテキストが不一致になる場合がある問題
* `修正` スクリプトで大量のフローティングウィンドウを作成した後, スクリプト終了時にウィンドウが残留する可能性がある問題
* `修正` プロジェクト実行時に project.json の設定引数が正常に解析されない可能性がある問題
* `修正` プロジェクトパッケージ時に project.json の excludedDirs 設定引数が設定ファイル解析失敗を引き起こす問題 _[`issue #428`](https://github.com/SuperMonster003/AutoJs6/issues/428)_
* `修正` パッケージ化アプリで Paddle OCR と Rapid OCR 機能が正常に使用できない問題
* `修正` パッケージ化アプリ設定ファイル project.json の key 値が予期せず変更される可能性がある問題
* `修正` アプリパッケージ設定ページで "必要な権限" リストをスクロールした際にチェックボックスアイコンが点滅する可能性がある問題
* `修正` Android 7.x でパッケージ機能が正常に使用できない可能性がある問題
* `修正` スクリプトプロジェクト設定ファイル保存時に元のキー名が変更される可能性がある問題
* `修正` スクリプトプロジェクト設定ファイル内のビルドバージョン番号またはビルド時刻に大きな数値が含まれるとアプリがクラッシュする可能性がある問題
* `修正` ImageReader の頻繁な取得または再構築時に, バッファに使用可能フレームが一時的に存在しないことでアプリがクラッシュする可能性がある問題
* `修正` 入力イベントオブザーバー InputEventObserver がアプリ起動時に顕著なカクつきを引き起こす可能性がある問題
* `修正` Shizuku ユーザーサービスプロセスが正常に終了せず, プロセスが蓄積する問題 _[`issue #474`](https://github.com/SuperMonster003/AutoJs6/issues/474)_
* `修正` リリース履歴ページで一部システムにおいてフォント差異により統計データが不完全に表示される問題
* `修正` 一部デバイスでファイルマネージャーの機能ボタンのクリックイベントが正常に発火しない問題 (試修) _[`issue #465`](https://github.com/SuperMonster003/AutoJs6/issues/465)_
* `修正` ファイルマネージャーの検索結果表示後に戻るボタンを押す, またはタブ切り替えを行うとアプリがクラッシュする可能性がある問題
* `修正` ファイルマネージャーでプロジェクトフォルダー削除後に UI が自動更新されない問題
* `修正` 一部デバイスでコードエディタの空行が四角記号で表示される問題 (試修)
* `修正` コードエディタでソフトキーボードがテキスト内容を遮る可能性がある問題
* `修正` コードエディタが読み取り専用モードでも内容を編集できてしまう問題
* `修正` コードエディタが読み取り専用モードでタイトル領域および一部メニュー項目をクリックするとアプリがクラッシュする問題
* `修正` コードエディタで大きなファイルを読み込むとアプリがクラッシュする可能性がある問題 (試修)
* `修正` コードエディタが新規ファイルを自動で開いた際に機能ボタン状態の初期化が異常になる問題
* `修正` コードエディタでファイル編集中にバックグラウンドへ移行するとアプリがクラッシュする可能性がある問題
* `修正` Android 15+ においてコードエディタの fx ボタンを押してもモジュール関数ショートカットパネルが表示されない問題 (試修)
* `修正` ErrorDialogActivity が正常に起動できない, または短時間で自動的に消える可能性がある問題 _[`issue #479`](https://github.com/SuperMonster003/AutoJs6/issues/479)_ _[`issue #471`](https://github.com/SuperMonster003/AutoJs6/issues/471)_ _[`issue #414`](https://github.com/SuperMonster003/AutoJs6/issues/414)_ _[`issue #340`](https://github.com/SuperMonster003/AutoJs6/issues/340#issuecomment-2973485826)_
* `修正` Canvas コンストラクターが受け入れる引数型の誤り _[`issue #402`](https://github.com/SuperMonster003/AutoJs6/issues/402)_
* `修正` クラッシュレポートページで詳細情報コピー機能が無効な問題
* `修正` Android 16+ でカスタム戻るロジックが無効になり戻る動作が異常になる問題
* `修正` タスクパネルのリスト項目が頻繁に変化するとアプリがクラッシュする可能性がある問題
* `修正` "3ボタン" ジェスチャーナビゲーション使用時にナビゲーションバー前景色がナイトモードと異常に関連付く問題
* `修正` APK ファイルタイプ情報ダイアログでアプリ名および SDK 情報を取得できない可能性がある問題
* `修正` クライアントモード接続時, 短時間で切断後に再接続するとハンドシェイクタイムアウトが発生し再接続しにくくなる問題
* `修正` クライアントモード接続時, 画面回転や言語切り替えなど Activity 再生成を伴う操作で AutoJs6 が常に接続を再構築してしまう問題
* `修正` VSCode プラグイン接続時に複数の方法で同時接続するとログ出力量が倍増する問題
* `修正` レイアウト解析ページのコード生成でコレクション系コントロールに対して生成失敗する可能性がある問題 (試修) _[`issue #328`](https://github.com/SuperMonster003/AutoJs6/issues/328)_
* `修正` 設定ページの "'音量小' キーで録画を制御" スイッチ機能が無効な問題 _[`issue #480`](https://github.com/SuperMonster003/AutoJs6/issues/480)_
* `修正` Xiaomi デバイスで "他のアプリの上に表示" スイッチが誤った設定ページへ遷移する問題
* `修正` 録画スクリプトの生成コードで座標値が実際の画面画素値と一致しない場合がある問題 _[`issue #480`](https://github.com/SuperMonster003/AutoJs6/issues/480)_
* `修正` スクリプト録画で生成されたコードファイルの最初の動作 (タップやスワイプなど) が常に無視される問題
* `修正` フローティングボタンの "スクリプト実行" ダイアログでバックグラウンドからファイル操作するとアプリがクラッシュする可能性がある問題
* `修正` ホーム Activity のライフサイクル終了後にホームへ再入するとフローティングボタン状態がリセットされる可能性がある問題
* `修正` 更新確認でダウンロードを中止した後もネットワークパケット取得がバックグラウンドで継続する問題 (試修)
* `修正` ビルドツールで isCleanup[Paddle/Rapid]Ocr オプションを有効にした際に Rebuild Project タスクが正常完了できない問題
* `改善` Paddle OCR (PP-OCRv3) 関連機能のプラグイン化 _[`issue #334`](https://github.com/SuperMonster003/AutoJs6/issues/334)_ _[`issue #331`](https://github.com/SuperMonster003/AutoJs6/issues/331)_ _[`issue #325`](https://github.com/SuperMonster003/AutoJs6/issues/325)_
* `改善` runtime.loadJar メソッドの互換性向上 (by [LYS86](https://github.com/LYS86)) _[`pr #475`](https://github.com/SuperMonster003/AutoJs6/pull/475)_
* `改善` ui.getStatusBarHeight メソッド/statusBarHeight プロパティ (getter) の互換性を一定程度向上
* `改善` console.log などのメソッドでグローバルオブジェクト (images, app, ocr など) を出力する際に詳細情報表示をサポート
* `改善` コンソールで巨大なデータを出力する際に上限に応じて一部を省略し, 出力時間を短縮
* `改善` 浮動コンソールのカウントダウン開始値を 6 秒から 9 秒へ変更
* `改善` 浮動コンソールの内部をロックレス化/キュー化し, 設定の効率と成功率を向上
* `改善` 浮動コンソールの背景色 API (透明度/着色/基色) を Android の設計規則に適合 _[`issue #458`](https://github.com/SuperMonster003/AutoJs6/issues/458)_
* `改善` dialogs.build メソッドが MaterialDialog.Builder のネイティブオプション引数に対応
* `改善` dialogs.build メソッドの animation/linkify オプション引数が文字列の緩やかな一致に対応
* `改善` device.rotation/orientation/width/height プロパティによる画面方向と幅/高さ取得の安定性と一貫性を改善
* `改善` app.launchDual/startDualActivity などのメソッドの実行効率向上および互換性強化
* `改善` android.graphics.Paint#setColor が ColorInt/ColorHex/ColorName などの色引数を正常に解析可能
* `改善` 組み込みモジュール関連メソッドの実引数型例外メッセージに型要約情報を追加
* `改善` 組み込みモジュール (dayjs/cheerio/i18n) をスクリプト実行方式からグローバル遅延読込へ移行
* `改善` ファイルマネージャーのフローティングボタン展開後にメニュー項目を押した際のメニュー格納タイミングを最適化
* `改善` ファイルマネージャー/タスクパネルがファイル/タスク数統計情報の表示に対応
* `改善` コードエディタでファイル保存失敗時に自動で下書き保存し, 新規ファイルとして別名保存に対応
* `改善` コードエディタで大容量ファイル読み込み時の滑らかさを一定程度向上
* `改善` コードエディタの "検索/置換" が状態保持および検索件数のリアルタイム表示に対応
* `改善` コードエディタで保存を促す際, 退出前に保存成功を保証することで保存失敗率を低減
* `改善` コードエディタの保存ボタン状態がユーザーの主観ロジックにより一致するよう改善
* `改善` コードエディタが "-", "=", "(", "[", "{", "<" などのキー長押し機能に対応
* `改善` アプリパッケージ処理ダイアログに "中止" ボタンを追加
* `改善` アプリパッケージ処理ダイアログの表示方式を改善し, 所要時間統計を追加
* `改善` 新しい設定でパッケージ化アプリをインストールする際に旧アプリ関連設定を上書きするよう改善
* `改善` アプリパッケージ設定ページで必要権限 (WAKE_LOCK/INTERNET/WRITE_EXTERNAL_STORAGE/...) を既定で選択 _[`issue #397`](https://github.com/SuperMonster003/AutoJs6/issues/397)_
* `改善` アプリパッケージ設定ページでより多くのオプションの読み取りおよび設定に対応 (起動時にログ表示/起動時にスプラッシュ表示/スプラッシュ標語テキスト/...)
* `改善` アプリパッケージ設定ページにフォアグラウンドサービススイッチを追加 _[`issue #406`](https://github.com/SuperMonster003/AutoJs6/issues/406)_
* `改善` スクリプトプロジェクト設定ファイル保存時にキー名衝突検出機構を追加し, キー名の曖昧性を防止
* `改善` クラッシュレポートページが 2 本指ズームによる文字サイズ調整および主要機能ボタン追加に対応
* `改善` アプリランチャーアイコンが適応アイコン特性に対応 _[`issue #405`](https://github.com/SuperMonster003/AutoJs6/issues/405)_
* `改善` Rhino エンジンでジェネリックシグネチャ解析失敗時に生のリフレクション型へフォールバックし, 低バージョン Android システムでのリフレクションメソッド利用性を強化
* `改善` ホームドロワーのスイッチ類項目に区切り線を追加, タイトル文字領域クリックで詳細ダイアログ表示に対応し, 必要に応じてシステム設定へのクイックジャンプをサポート
* `改善` AutoJs6 起動または再起動時に, ホームドロワーの "クライアントモード" タイトル文字領域を押して接続試行中の処理を中止可能
* `改善` クライアントモード接続が IPv6 アドレスおよびドメイン名アドレスでの接続に対応
* `改善` クライアントモード接続が特殊用途 IPv4 アドレス (loopback/broadcast/multicast/reserved/...) の検出案内に対応
* `改善` クライアントモード接続が接続状態の表示および管理 (アドレス修正/接続中止) に対応
* `改善` サーバーモード接続が接続済みクライアント数表示に対応
* `改善` 通知権限読み取りが自動再接続機構 ([requestRebind](https://developer.android.com/reference/android/service/notification/NotificationListenerService#requestRebind(android.content.ComponentName))) に対応し, 通知監視関連機能の安定性を向上
* `改善` フローティングボタンがバックグラウンドからの Activity 起動安全性を強化し, アプリクラッシュを回避
* `改善` フローティングボタンの "その他" ダイアログが非同期データ読み込み方式を使用し, 表示の滑らかさを向上
* `改善` フローティングボタンの "スクリプト実行" ダイアログに "ホーム" メニュー項目を追加
* `改善` フローティングボタンの "スクリプト実行" ダイアログが最小化および状態復元に対応し, 可能な限りウィンドウ常駐または自動復元を維持
* `改善` Shizuku 権限を利用したスクリプト録画および録画再生に対応 (再生の滑らかさは一部影響を受ける可能性あり) _[`issue #320`](https://github.com/SuperMonster003/AutoJs6/issues/320)_
* `改善` テーマカラー設定ページでテーマカラー位置特定に高速位置決め方式を使用し, 効率を向上
* `改善` 廃止済みの [LocalBroadcastManager](https://developer.android.com/jetpack/androidx/releases/localbroadcastmanager) を [LiveData](https://developer.android.com/topic/libraries/architecture/livedata) および [SharedFlow](https://developer.android.com/kotlin/flow/stateflow-and-sharedflow) へ置き換え
* `改善` Gradle ビルドスクリプトで 7z 形式ファイルの展開効率を向上
* `改善` Gradle ビルドスクリプトが詳細な Android Studio IDE バージョン (例: "2025.1.4.7") の取得に対応
* `改善` Gradle ビルドスクリプトが VersionCodesList クラスに必要なデータの自動生成に対応し, スクリプト起動遅延を低減
* `改善` [Version Catalogs](https://developer.android.com/build/migrate-to-catalogs) を使用して Gradle 依存関係およびプラグインバージョンを集中管理
* `改善` Gradle ビルドスクリプトをモジュール化し, 共有ビルドロジックを build-logic へ移行して convention plugin として抽象化
* `改善` Gradle convention plugin を使用してローカル AAR ライブラリ読み込みロジックを簡素化
* `改善` Gradle 9 への適応のため "android.enableJetifier=true" Gradle 設定オプションを削除
* `改善` ビルド環境差異低減のため sourceCompatibility/targetCompatibility の代わりに [Toolchain](https://docs.gradle.org/current/userguide/toolchains.html) を使用
* `改善` 一部の依存関係またはローカルライブラリのバージョン調整 _[`CHANGELOG.md`](https://github.com/SuperMonster003/AutoJs6/blob/master/app/src/main/assets-app/doc/CHANGELOG.md#v670)_

##### より詳細なリリース履歴については, こちらを参照してください

* [CHANGELOG.md](https://github.com/SuperMonster003/AutoJs6/blob/master/app/src/main/assets-app/doc/CHANGELOG-ja.md)

******

### <a id="project-compilation-and-build"></a>プロジェクトのコンパイルとビルド

******

AutoJs6 オープンソース プロジェクトのデバッグや開発が必要な場合は, [Android Studio](https://pro.autojs.org/) ([Google](https://www.google.com/) 社製品) または [IntelliJ IDEA](https://www.jetbrains.com/idea/) ([Jetbrains](https://www.jetbrains.com/) 社製品) を使用できます.

このセクションでは, AutoJs6 オープンソース プロジェクトのコンパイルとビルド方法を Android Studio を例に説明します. IntelliJ IDEA も同様です.

#### Android Studioの準備

`Android Studio Rabbit 2 | 2026.2.2 Patch 3` バージョンをダウンロードしてください (いずれかを選択):

- [android-studio-rabbit2-patch3-windows.exe](https://edgedl.me.gvt1.com/android/studio/install/2026.2.2.11/android-studio-rabbit2-patch3-windows.exe) (1.43 GiB)
- [android-studio-rabbit2-patch3-windows.zip](https://edgedl.me.gvt1.com/android/studio/ide-zips/2026.2.2.11/android-studio-rabbit2-patch3-windows.zip) (1.44 GiB)
- [android-studio-rabbit2-patch3-linux.tar.gz](https://edgedl.me.gvt1.com/android/studio/ide-zips/2026.2.2.11/android-studio-rabbit2-patch3-linux.tar.gz) (1.48 GiB)

> 注: 上述バージョンのリリース日は 2026 年 11 月 25 日 です. その他のバージョンをダウンロードするか, 上記のリンクが失効している場合は, [Android Studioリリースアーカイブ](https://developer.android.com/studio/archive?hl=en)のページをご覧ください.

上記のファイルをインストールまたは解凍し, Android Studio ソフトウェアを実行します (例: `"D:\android-studio\bin\studio64.exe"`).

#### Android SDK の準備

> 注: コンピュータシステムに既にAndroid SDK (Androidソフトウェア開発キット)がインストールされている場合, この節の内容をスキップできます.

`Android SDK (Android ソフトウェア開発キット)` の設定ページを開く (いずれかの方法):

```text
Help (ヘルプ) | Find action (アクションを検索) # 入力 "Android SDK"
[ または ]
File (ファイル) | Settings (設定) # 検索 "Android SDK"
[ または ]
File (ファイル) | Settings (設定) | Language & Frameworks (言語とフレームワーク) | Android SDK (Android ソフトウェア開発キット)
[ または ]
File (ファイル) | Settings (設定) | Appearance & Behavior (外観と動作) | System Settings (システム設定) | Android SDK (Android ソフトウェア開発キット)
```

`Android SDK場所` の欄が空白の場合は, 右側の `編集` ボタンをクリックし, 表示されるウィンドウで `次へ` ボタンを数回クリックします.

> 注: プロセス中に1つまたは複数の関連契約に同意する必要がある場合があります.

関連するリソースのダウンロードとインストールが完了したら, `完了` ボタンをクリックします.  
上記の `Android SDK場所` の欄が自動的に入力され, SDKの準備が完了します.

#### Android SDKツールの準備

AutoJs6では一部のSDKツール(NDKやCMakeなど)が必要です.

> 注: コンピュータシステムにAutoJs6ですべて必要なAndroid SDKツールがインストールされている場合, この節の内容をスキップできます.

`SDK Tools (SDK ツール)` の設定ページを開く (いずれかの方法):

```text
Help (ヘルプ) | Find action (アクションを検索) # 入力 "SDK Tools"
[ または ]
File (ファイル) | Settings (設定) # 検索 "SDK Tools"
[ または ]
File (ファイル) | Settings (設定) | Language & Frameworks (言語とフレームワーク) | Android SDK (Android ソフトウェア開発キット) | SDK Tools (SDK ツール) (右側のウィンドウにあります)
[ または ]
File (ファイル) | Settings (設定) | Appearance & Behavior (外観と動作) | System Settings (システム設定) | Android SDK (Android ソフトウェア開発キット) | SDK Tools (SDK ツール) (右側のウィンドウにあります) 
```

`パッケージの詳細を表示` を選択し, NDKおよびCMakeをそれぞれクリックして, 対応するバージョンのツールが選択されていることを確認してください, SDKツールのバージョン情報は, AutoJs6プロジェクトのルートディレクトリにある `version.properties` ファイルに記載されています.

#### JDKの準備

AutoJs6プロジェクトが依存する `JDK (Java開発キット)` のリリースバージョンは少なくとも `17` で, それ以下のバージョンは推奨されませんが, 最低でも `21` の使用を推奨します.

2026 年 10 月 2 日 現在, AutoJs6がサポートする最大のJDKバージョンは `26` です.

> 注: コンピュータシステムに適切なバージョンのJDKがインストールされている場合, この節の内容をスキップできます.

JDK は IDE から直接ダウンロードするか, [Oracle サイト](https://www.oracle.com/java/technologies/downloads/) にアクセスしてダウンロードできます.

`Gradle JDK` の設定ページを開く (いずれかの方法):

```text
Help (ヘルプ) | Find action (アクションを検索) # 入力 "Gradle JDK"
[ または ]
File (ファイル) | Settings (設定) # 検索 "Gradle"
[ または ]
File (ファイル) | Settings (設定) | Build, Execution, Deployment (ビルド, 実行, デプロイ) | Build Tools (ビルドツール) | Gradle
```

`Gradle JDK` で異なるバージョンの JDK を選択または追加できます.

リストに適切なバージョンのJDKが存在する場合 (>= `17`), それを選択してください.  
または, `Download JDK (JDK をダウンロード)` を選択して適切な JDK をダウンロードし, `Download (ダウンロード)` ボタンをクリックしてダウンロードが完了するのを待ちます.  
`Add JDK (JDK を追加)` を選択して既存のローカル JDK を追加し, そのディレクトリを指定して JDK を追加することも可能です.

#### AutoJs6リソースのクローン

Android Studio のメインページで `Get from VCS (バージョン管理システムから取得)` ボタンをクリックします.  
`URL (統一リソースロケーターロケーション)` の欄に `https://github.com/SuperMonster003/AutoJs6.git` を入力します,  
`Directory (ディレクトリ)` の欄を必要に応じて特定のパスに変更できます.  
`Clone (クローン)` ボタンをクリックし, AutoJs6 プロジェクト リソースがデバイスにローカルにクローンされるのを待ちます.

> 注: 上記プロセスには[Git (バージョン管理システム)](https://git-scm.com/download)をインストールする必要がある場合があります.

#### AutoJs6プロジェクトのビルド

クローンが完了すると, Android Studio は AutoJs6 のプロジェクト ウィンドウを開き, `Dependencies (依存関係)` の初期ダウンロードおよび Gradle の構築作業を自動的に完了します.

> 注: 上記のプロセスは非常に時間がかかる可能性があります. ネットワーク条件が悪い場合, 異なるボタンをクリックして再試行する必要がある場合があります.

ビルドが自動的に進行しなかった場合, またはプロジェクトを再ビルドする必要がある場合は, 次の手順に従ってください:

- ツールバーの `Run/Debug Configurations` メニューから `app` を選択します. これは AutoJs6 のメインアプリです
- `Build Project` (ハンマーアイコン) のボタンを左側でクリックして, プロジェクトのビルドを開始します. デフォルトのショートカットは CTRL + F9 です
- ビルドが完了するのを待ちます. `Builder Output` タブに "BUILD SUCCESSFUL in 1h 17m 34s" のようなメッセージが表示されます

ビルドに失敗した場合は, `Build` タブでエラーメッセージを確認し, JDK と Android SDK の準備が上記の手順どおりか確認してください. AutoJs6 プロジェクトの [Issues](https://github.com/SuperMonster003/AutoJs6/issues) ページで既存の議論を検索することもできます.

> 注: アプリのビルドおよび実行方法の詳細については, [Android Docs](https://developer.android.com/studio/run?hl=en) を参照してください

#### AutoJs6 プロジェクトのデプロイ (アプリの実行)

プロジェクトが正常にビルドされた後, 実機 (例: スマートフォン/タブレット) や仮想デバイス (例: Android エミュレーター) にアプリとしてデプロイできます.

- ツールバーで `Run/Debug Configurations` メニューから `app` を選択します. これが AutoJs6 のメインアプリです
- 右側の `Available Devices` ドロップダウンから, プロジェクトアプリを実行するデバイス (実機または仮想デバイス) を選択します
- 右側の `Run` (三角形アイコン) のボタンをクリックして, アプリを起動します. デフォルトのショートカットは `F10` です
- デプロイが完了するのを待ちます. 選択したデバイスが自動的にアプリをインストールして実行します

#### AutoJs6 プロジェクトのデプロイ (APKの生成)

プロジェクトをパッケージして, Android デバイスにインストール可能な APK ファイルを生成します:

- デバッグ版 (デバッグバージョン)
    - `Build (ビルド)` | `Build Bundle(s) / APK(s)` | `Build APK(s)`
    - デフォルトの署名が含まれたデバッグ版のインストールパッケージを生成します
    - パスの例: `"D:\AutoJs6\app\build\outputs\apk\debug\"`
- リリース版 (リリースバージョン)
    - `Build (ビルド)` | `Generate Signed Bundle / APK`
    - `APK` オプションを選択します
    - 署名ファイル (新規または選択) を準備して署名付きのリリース版インストールパッケージを生成します
    - パスの例: `"D:\AutoJs6\app\release\"`

> 注: ユーザー向けにリリースするアプリのビルド方法の詳細については, [Android Docs](https://developer.android.com/build/build-for-release?hl=en) を参照してください

#### AutoJs6 用の定義済み Gradle ビルドタスク

プロジェクトのアプリをビルドする以外にも, AutoJs6 はいくつかの定義済み Gradle ビルドタスクをサポートしており, これらは開発者がプロジェクト関連の便利な操作を行うのに役立ちます.

ツールバーの `Run/Debug Configurations` メニューには, 各タスクの左側に象のアイコンが表示される様々な定義済み Gradle タスクがあります.

- AutoJs6 [inrt:assemble]

"inrt" ビルドバリアントをアセンブルし (`app:assembleInrtRelease` タスクを実行), パッケージ化されたアプリのテンプレート APK を生成します.

AutoJs6 のスクリプトパッケージ機能は APK Builder Template プラグインが担い, プラグインに含まれるテンプレートは AutoJs6 Runtime Kit ("inrt" バリアントをもとに `app:generateRuntimeKit` タスクで生成) に由来します. アプリのパッケージにはデフォルトで内蔵テンプレートは含まれません.

> 注: `gradle.properties` の `autojs.apkBuilder.includeBuiltInTemplate` はデフォルトで `false` です. ローカルで互換性の問題をデバッグする場合のみ `true` に設定してください. その場合, タスクの完了後にテンプレートが `app/src/main/assets-app/template.apk` にコピーされ, アプリに同梱されます

- AutoJs6 [app:bundle]

デバッグビルドプロセスの成果物をパッケージします. これは主に [AutoJs6 型定義](https://github.com/SuperMonster003/AutoJs6-TypeScript-Declarations) プロジェクトに使用されます.

タスク実行後, AutoJs6 プロジェクトの最新の JAR ファイルが生成されます. [Android d.ts Generator](https://github.com/NativeScript/android-dts-generator) ([NativeScript](https://github.com/NativeScript) 作) のツールを使用して, AutoJs6 メインアプリの型定義 (d.ts 形式のファイル) を生成できます.

- AutoJs6 [app:digest]

リリースビルドで生成された APK ファイルにダイジェスト情報を付加します. これは, GitHub に最新バージョンの AutoJs6 を公開する前に, 最終的なファイル名を確定するためのものです.

以下は, ダイジェスト情報を付加する前後のファイル名の比較です:

```text
前:
autojs6-v6.8.0-arm64-v8a.apk
後:
autojs6-v6.8.0-arm64-v8a-818d75bb.apk
```

> 参照: [Android Docs](https://developer.android.com/studio/run?hl=zh-cn)

#### AutoJs6 をフォークする場合の注意

ビルドに署名の設定は不要です. プロジェクトのルートに `sign.properties` ファイルがない場合, デバッグ版はデフォルトのデバッグ署名を使用し, リリース版は署名なしのインストールパッケージを生成します.

JitPack でのみ公開されている依存関係 (CircularReveal, Toaster, EasyWindow, commonmark-java) は Maven リポジトリのレイアウトでリポジトリに同梱されており (`libs/jitpack-mirror/` ディレクトリ), ビルドに JitPack へのアクセスは不要です.

AutoJs6 は署名証明書で公式プラグインを識別し, 公式署名者の SHA-256 フィンガープリントは `PluginTrustManager.OFFICIAL_SHA_256` に固定されています. フォークからビルドしたアプリでも公式証明書で署名されたプラグインは公式プラグインとして扱われますが, 他の証明書で署名されたプラグイン (フォーク側でビルドしたプラグインを含む) は公式プラグインとして扱われません.

プラグイン契約ライブラリのソースコードは `plugin-api/` ディレクトリにあり, サードパーティ製プラグインが依存するライブラリは `io.github.supermonster003:autojs6-<ライブラリ名>` の座標で Maven Central に公開されています (common-plugin-api, plugin-tool-api, media-studio-api, pdf-api, xlsx-api). 詳しくは [plugin-api-maven-central.md](https://github.com/SuperMonster003/AutoJs6/blob/master/docs/dev/plugin-api-maven-central.md) を参照してください.

******

### <a id="script-development-assistance"></a>スクリプト開発アシスト

******

AutoJs6に対応するスクリプトを開発するには, 適切な開発ツールを使用する必要があります:

- [VSCode](https://code.visualstudio.com/download) / [WebStorm](https://www.jetbrains.com/webstorm/download/) / [HBuilderX](https://www.dcloud.io/hbuilderx.html) ...

PCでスクリプトを作成してデバッグする場合, VSCodeプラグインを使用してPCと携帯電話を接続できます:

- [AutoJs6-VSCode-Extension](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension) - AutoJs6 デバッガ (VSCode プラットフォーム エクステンション)

開発ツールを使用してコードを記述する際, コードのインテリセンス機能が開発者のコード記述を支援します:

- [AutoJs6-TypeScript-Declarations](https://github.com/SuperMonster003/AutoJs6-TypeScript-Declarations) - AutoJs6型宣言ファイル (コード補完機能)

AutoJs6に関するAPIおよび使用方法については, 常にアプリケーションドキュメントを参照できます:

- [AutoJs6-Documentation](https://github.com/SuperMonster003/AutoJs6-Documentation) - AutoJs6アプリケーションドキュメント

既存のスクリプト開発プロジェクトを参考にして, 個人のスクリプトプロジェクトのインスピレーションを得ることができます:

- [Ant-Forest](https://github.com/TonyJiangWJ/Ant-Forest) - 蚂蚁森林のエネルギー自動収集スクリプト by [TonyJiangWJ](https://github.com/TonyJiangWJ)
- [Ant-Forest](https://github.com/SuperMonster003/Ant-Forest) - 蚂蚁森林のエネルギー自動収集スクリプト by [SuperMonster003](https://github.com/SuperMonster003)
- [autojs](https://github.com/e1399579/autojs) - Auto.jsのユーティリティスクリプト by [e1399579](https://github.com/e1399579)
- [autojsDemo](https://github.com/snailuncle/autojsDemo) - Auto.jsのデモ例 by [snailuncle](https://github.com/snailuncle)
- [autojs関連リポジトリ](https://github.com/topics/autojs) - GitHubでautojs話題に関するすべてのリポジトリ

******

### 貢献の参加

******

AutoJs6 プロジェクト開発に参加したすべての貢献者に感謝します.

| <span style="word-break:keep-all;white-space:nowrap">貢献者</span> | <span style="word-break:keep-all;white-space:nowrap">コミット数</span> | <span style="word-break:keep-all;white-space:nowrap">最近の提出</span> |
|:------:|:------:|:------:|
| <span style="word-break:keep-all;white-space:nowrap">[X&#x2011;SCI&#x2011;TECH](https://github.com/X-SCI-TECH) `(X.Tech)`</span> | <span style="word-break:keep-all;white-space:nowrap">[1](https://github.com/SuperMonster003/AutoJs6/pulls?q=is%3Apr+author%3AX-SCI-TECH)</span> | <span style="word-break:keep-all;white-space:nowrap">`2026/11/14`</span> |
| <span style="word-break:keep-all;white-space:nowrap">[DeanTMaxim](https://github.com/DeanTMaxim) `(DeanT.Maxim)`</span> | <span style="word-break:keep-all;white-space:nowrap">[2](https://github.com/SuperMonster003/AutoJs6/pulls?q=is%3Apr+author%3ADeanTMaxim)</span> | <span style="word-break:keep-all;white-space:nowrap">`2026/08/21`</span> |
| <span style="word-break:keep-all;white-space:nowrap">[djbclark](https://github.com/djbclark) `(Daniel JB Clark)`</span> | <span style="word-break:keep-all;white-space:nowrap">[5](https://github.com/SuperMonster003/AutoJs6/pulls?q=is%3Apr+author%3Adjbclark)</span> | <span style="word-break:keep-all;white-space:nowrap">`2026/07/14`</span> |
| <span style="word-break:keep-all;white-space:nowrap">[M17764017422](https://github.com/M17764017422)</span> | <span style="word-break:keep-all;white-space:nowrap">[1](https://github.com/SuperMonster003/AutoJs6/pulls?q=is%3Apr+is%3Amerged+author%3AM17764017422)</span> | <span style="word-break:keep-all;white-space:nowrap">`2026/03/16`</span> |
| <span style="word-break:keep-all;white-space:nowrap">[iamsanjaymalakar](https://github.com/iamsanjaymalakar) `(Sanjay Malakar)`</span> | <span style="word-break:keep-all;white-space:nowrap">[1](https://github.com/SuperMonster003/AutoJs6/pulls?q=is%3Apr+is%3Amerged+author%3Aiamsanjaymalakar)</span> | <span style="word-break:keep-all;white-space:nowrap">`2026/03/09`</span> |
| <span style="word-break:keep-all;white-space:nowrap">[Willie169](https://github.com/Willie169)</span> | <span style="word-break:keep-all;white-space:nowrap">[1](https://github.com/SuperMonster003/AutoJs6/pulls?q=is%3Apr+is%3Amerged+author%3AWillie169)</span> | <span style="word-break:keep-all;white-space:nowrap">`2026/03/03`</span> |
| <span style="word-break:keep-all;white-space:nowrap">[LYS86](https://github.com/LYS86) `(Lin)`</span> | <span style="word-break:keep-all;white-space:nowrap">[4](https://github.com/SuperMonster003/AutoJs6/pulls?q=is%3Apr+is%3Amerged+author%3ALYS86)</span> | <span style="word-break:keep-all;white-space:nowrap">`2025/12/26`</span> |
| <span style="word-break:keep-all;white-space:nowrap">[wirsnow](https://github.com/wirsnow)</span> | <span style="word-break:keep-all;white-space:nowrap">[1](https://github.com/SuperMonster003/AutoJs6/pulls?q=is%3Apr+is%3Amerged+author%3Awirsnow)</span> | <span style="word-break:keep-all;white-space:nowrap">`2025/05/19`</span> |
| <span style="word-break:keep-all;white-space:nowrap">[TonyJiangWJ](https://github.com/TonyJiangWJ)</span> | <span style="word-break:keep-all;white-space:nowrap">[4](https://github.com/SuperMonster003/AutoJs6/pulls?q=is%3Apr+is%3Amerged+author%3ATonyJiangWJ)</span> | <span style="word-break:keep-all;white-space:nowrap">`2025/04/24`</span> |
| <span style="word-break:keep-all;white-space:nowrap">[luckyloogn](https://github.com/luckyloogn)</span> | <span style="word-break:keep-all;white-space:nowrap">[3](https://github.com/SuperMonster003/AutoJs6/pulls?q=is%3Apr+is%3Amerged+author%3Aluckyloogn)</span> | <span style="word-break:keep-all;white-space:nowrap">`2024/12/31`</span> |
| <span style="word-break:keep-all;white-space:nowrap">[kvii](https://github.com/kvii)</span> | <span style="word-break:keep-all;white-space:nowrap">[1](https://github.com/SuperMonster003/AutoJs6/pulls?q=is%3Apr+is%3Amerged+author%3Akvii)</span> | <span style="word-break:keep-all;white-space:nowrap">`2024/10/16`</span> |
| <span style="word-break:keep-all;white-space:nowrap">[chenguangming](https://github.com/chenguangming) `(Tom)`</span> | <span style="word-break:keep-all;white-space:nowrap">[2](https://github.com/SuperMonster003/AutoJs6/pulls?q=is%3Apr+is%3Amerged+author%3Achenguangming)</span> | <span style="word-break:keep-all;white-space:nowrap">`2024/05/14`</span> |
| <span style="word-break:keep-all;white-space:nowrap">[LZX284](https://github.com/LZX284) `(AI)`</span> | <span style="word-break:keep-all;white-space:nowrap">[7](https://github.com/SuperMonster003/AutoJs6/pulls?q=is%3Apr+is%3Amerged+author%3ALZX284)</span> | <span style="word-break:keep-all;white-space:nowrap">`2023/11/15`</span> |
| <span style="word-break:keep-all;white-space:nowrap">[kojoe&#x2011;code](https://github.com/kojoe-code) `(抠脚本人)`</span> | <span style="word-break:keep-all;white-space:nowrap">[12](https://github.com/SuperMonster003/AutoJs6/pulls?q=is%3Apr+is%3Amerged+author%3Akojoe-code)</span> | <span style="word-break:keep-all;white-space:nowrap">`2023/07/12`</span> |
| <span style="word-break:keep-all;white-space:nowrap">[aiselp](https://github.com/aiselp)</span> | <span style="word-break:keep-all;white-space:nowrap">[6](https://github.com/SuperMonster003/AutoJs6/pulls?q=is%3Apr+is%3Amerged+author%3Aaiselp)</span> | <span style="word-break:keep-all;white-space:nowrap">`2023/06/14`</span> |

データは 2026 年 11 月 15 日 に更新されました.

データ項目は `最近の提出` の降順で並べ替えられます.

一部の貢献者は [GitHub Contributors](https://github.com/SuperMonster003/AutoJs6/graphs/contributors) に正常に表示されず, コミット記録が空のままです. 貢献履歴は [プルリクエスト](https://github.com/SuperMonster003/AutoJs6/pulls) から確認できます.

[//]: # (
    # --------------------------------------------------------------#
    # Before committing and pushing to the remote GitHub repository #
    # --------------------------------------------------------------#
    - $projectDir/version.properties
        - Remove the part like [ alpha / beta / ... ] of VERSION_NAME
        - Builds no longer update VERSION_BUILD or BUILD_TIME [ gradle.properties: autojs.gradle.build.*.enabled=false ], so set both by hand in the release commit:
          VERSION_BUILD = versionCode = commit count of the release commit plus 1652 [ git rev-list --count HEAD, plus 1, plus the commits removed by the 2026-10 history cleanup ],
          BUILD_TIME = build time in milliseconds
    - $projectDir/.changelog/lang_zh-Hans.json
        - Update version name and released date [ the "Last Active" cell of the AutoJs6 row in the related projects table follows this date ]
        - Translate into other languages, then run .python/check_translations.py --record-sync after the review
        - Credit ported or superseded pull requests with "by" and "pr #" references
    - $projectDir/.utils [ link: aj6scrapers ]
        - Run single scripts with node instead of run-scrapers.bat when only README data is needed; npm ci first, GITHUB_TOKEN goes in .utils/.env
        - scrape-and-update-readme-template-contributors-table.mjs: contribution table and var_date_contribution_table_data_updated;
          pull requests credited without a GitHub merge go into CREDITED_PULL_REQUESTS of fetch-and-parse-autojs6-merged-pr-commits-statistics.mjs
        - sync-platform-version-data.mjs: Android Studio download links and version names [ reads ../AutoJs6-Gradle-Platform-Versions, run its scrapers first if stale ]
        - scrape-and-inject-rhino-engine-data.mjs: Rhino badge and var_date_rhino_engine_latest_committed
        - Skip the Gradle wrapper, foojay resolver and Android version code scrapers at release time, they change build inputs
        - The scrapers drop the trailing newline of .readme/common.json, restore it
    - $projectDir/.python/generate_markdown.py
        - Re-generate markdown [ link: aj6mdgen ], then run it with --check and run py -m unittest discover -s .python -p "test_markdown*.py"
        - Android Studio and IntelliJ IDEA badges follow MIN_SUPPORTED_*_IDE_VERSION in version.properties when present
    - Related repositories
        - Documentation: re-generate only when its sources changed after the last generation [ link: aj6docgen ];
          push AutoJs6-Documentation and AutoJs6-Plugin-Offline-Docs after the host release is public
        - VSCode extension: check the two-way versions, VSCODE_EXT_REQUIRED_VERSION in version.properties against the Marketplace version
          and requiredClientVersionCode of the extension against the host versionCode; publish the extension to Microsoft only if needed
    - Build
        - Skip app:assembleInrtRelease: app APKs do not bundle the inrt template [ autojs.apkBuilder.includeBuiltInTemplate=false ],
          the Release Runtime Kit workflow builds it from the pushed tag
        - Build signed APKs from a clean checkout of the release commit with app:assembleAppRelease and sign.properties
          [ arm64-v8a, armeabi-v7a, x86, x86_64, universal ]
        - Copy app/build/outputs/apk/app/release/*.apk to app/app/release, then run app:appendDigestToReleasedFiles [ output: app/app/releases ]
        - Check versionName, versionCode [ VERSION_BUILD ] and the signing certificate of the APKs against the previous release
    - Publish
        - Run prepush_check.py, push master, then check Android CI and Markdown integrity
        - Create the GitHub release with tag vX.Y.Z on the release commit: title "X.Y.Z @ YYYY/MM/DD", notes from the zh-Hans changelog of that version
          with the dependency entries folded into one CHANGELOG.md link [ same as the latest release history in README ], assets from app/app/releases
        - The tag runs .github/workflows/release-runtime-kit.yml, which uploads autojs6-runtime-kit-*.zip to the same tag release
          of SuperMonster003/AutoJs6-Runtime-Kits [ never to the AutoJs6 release, users mistook the zip files for the app ]
          and dispatches the APK Builder Template plugin repository; check both runs and that the AutoJs6 release holds only APKs
        - The upload token is AUTOJS6_RUNTIME_KIT_REPO_TOKEN, else AUTOJS6_PLUGIN_REPO_TOKEN [ Contents: write on AutoJs6-Runtime-Kits ];
          to republish the template for an older tag, run its build-from-runtime-kit.yml instead of rerunning this tag workflow
        - Close the issues that the release notes or comments promised to close after the release
)