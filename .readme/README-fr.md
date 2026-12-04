<!--suppress HtmlDeprecatedAttribute, HttpUrlsUsage -->

<div align="center">
  <p>
    <img src="https://s1.imagehub.cc/images/2023/03/07/af8ed087c9d354b9ab6142aae7bbafb6.png" alt="autojs6-banner_800×224" border="0" width="704" />
  </p>

  <p>Outil d'automatisation JavaScript prenant en charge les services d'accessibilité sur la plateforme Android</p>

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

### Langues

******

Le fichier `README.md` prend actuellement en charge les langues suivantes:

 - [简体中文 [zh-Hans]](https://github.com/SuperMonster003/AutoJs6/blob/master/.readme/README-zh-Hans.md)
 - [繁體中文 (香港) [zh-Hant-HK]](https://github.com/SuperMonster003/AutoJs6/blob/master/.readme/README-zh-Hant-HK.md)
 - [繁體中文 (台灣) [zh-Hant-TW]](https://github.com/SuperMonster003/AutoJs6/blob/master/.readme/README-zh-Hant-TW.md)
 - [English [en]](https://github.com/SuperMonster003/AutoJs6/blob/master/.readme/README-en.md)
 - Français [fr] # actuel
 - [Español [es]](https://github.com/SuperMonster003/AutoJs6/blob/master/.readme/README-es.md)
 - [日本語 [ja]](https://github.com/SuperMonster003/AutoJs6/blob/master/.readme/README-ja.md)
 - [한국어 [ko]](https://github.com/SuperMonster003/AutoJs6/blob/master/.readme/README-ko.md)
 - [Русский [ru]](https://github.com/SuperMonster003/AutoJs6/blob/master/.readme/README-ru.md)
 - [العربية [ar]](https://github.com/SuperMonster003/AutoJs6/blob/master/.readme/README-ar.md)

******

### Introduction

******

[Auto.js](https://github.com/hyb1996/Auto.js) est un outil de développement d'automatisation JavaScript pour la plateforme Android prenant en charge [les services d'accessibilité](https://developer.android.com/guide/topics/ui/accessibility/service?hl=zh-cn).

Auto.js a été initialement publié par [hyb1996](https://github.com/hyb1996) le `27/01/2017`, la maintenance a été arrêtée le `13/03/2020`, la version finale étant `4.1.1 Alpha2`, numéro de construction `461`.

AutoJs6 est basé sur le projet final Auto.js et a été développé le `01/12/2021` en maintenant sa gratuité et son open-source.

AutoJs6 a annoncé l'arrêt définitif de sa maintenance le `02/12/2026` ([#603](https://github.com/SuperMonster003/AutoJs6/issues/603)), la version finale étant `6.8.1`. Le code source, la documentation et les discussions passées restent sur GitHub, et les dépôts seront archivés en lecture seule en `12/2026`. Le domaine autojs6.com n'appartiendra plus au projet après son expiration le `23/03/2027`, et la documentation en ligne et les liens courts des anciennes versions cesseront alors de fonctionner; fiez-vous aux adresses sur GitHub (documentation: [supermonster003.github.io/AutoJs6-Documentation](https://supermonster003.github.io/AutoJs6-Documentation/)). Vous êtes libre de forker ce projet dans les limites de la licence MPL-2.0.

Le tableau suivant énumère certains projets liés à Auto.js:

| <span style="word-break:keep-all;white-space:nowrap">Projet</span> | <span style="word-break:keep-all;white-space:nowrap">Nom de l'application</span> | <span style="word-break:keep-all;white-space:nowrap">Développeurs Principaux</span> | <span style="word-break:keep-all;white-space:nowrap">Date de création</span> | <span style="word-break:keep-all;white-space:nowrap">Dernière activité</span> | <span style="word-break:keep-all;white-space:nowrap">Maintenance active (année)</span> |
|:------:|:------:|:------:|:------:|:------:|:------:|
| <span style="word-break:keep-all;white-space:nowrap">[AutoJs6](https://github.com/SuperMonster003/AutoJs6)</span> | <span style="word-break:keep-all;white-space:nowrap">[AutoJs6](https://github.com/SuperMonster003/AutoJs6/blob/a8ce1b9acb541e9736c33134be3194c3148a15a3/common/src/main/res/values/strings.xml#L27)</span> | <span style="word-break:keep-all;white-space:nowrap">[SuperMonster003](https://github.com/SuperMonster003)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2021/12/01`](https://github.com/SuperMonster003/AutoJs6/commit/99a1d8490fac5b6d55f6f183db59ad833a2064ed)</span> | <span style="word-break:keep-all;white-space:nowrap">[`2026/12/05`](https://github.com/SuperMonster003/AutoJs6/releases/tag/v6.8.1)</span> | <span style="word-break:keep-all;white-space:nowrap">5.01</span> |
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

Données mises à jour le 9 October 2026.

Les entrées de données sont triées par `dernière activité` en ordre décroissant.

Les dates dans le tableau sont des estimations et peuvent différer des dates réelles.

Dans le tableau, Auto.js Pro 7/8/9 sont des versions payantes, les autres sont des versions gratuites et open source.

******

### Projets Associés

******

[AutoJs4](https://github.com/SuperMonster003/AutoJs4) est un clone de la dernière version open source d'Auto.js, `4.1.1 Alpha2`. Il conserve le code source d'origine et ne reçoit que les mises à jour nécessaires pour rester compilable et exécutable sur les versions récentes d'Android.

AutoJs4 sert aussi de référence de comportement pour AutoJs6: à quelques cas particuliers près, un script qui fonctionne correctement sur AutoJs4 doit aussi fonctionner sur AutoJs6 avec exactement le même effet et le même résultat.

[AutoJs4-Documentation](https://github.com/SuperMonster003/AutoJs4-Documentation) et [AutoJs6-Documentation](https://github.com/SuperMonster003/AutoJs6-Documentation) entretiennent une relation similaire: le premier conserve la source finale de la documentation d'Auto.js `4.1.0` et sert de référence au second.

Le tableau ci-dessous présente ces projets et leurs relations, avec des liens directs:

| <span style="word-break:keep-all;white-space:nowrap">Projet</span> | <span style="word-break:keep-all;white-space:nowrap">Description</span> | <span style="word-break:keep-all;white-space:nowrap">Liens</span> |
|:------:|:------|:------:|
| <span style="word-break:keep-all;white-space:nowrap">[AutoJs6](https://github.com/SuperMonster003/AutoJs6)</span> | Outil d'automatisation JavaScript pour Android, développement dérivé d'Auto.js (projet actuel) | <span style="word-break:keep-all;white-space:nowrap">[Projet de documentation](https://github.com/SuperMonster003/AutoJs6-Documentation) / [Lire en ligne](https://supermonster003.github.io/AutoJs6-Documentation)</span> |
| <span style="word-break:keep-all;white-space:nowrap">[AutoJs4](https://github.com/SuperMonster003/AutoJs4)</span> | Clone d'Auto.js `4.1.1 Alpha2`, conservant le code source d'origine et servant de référence de comportement pour AutoJs6 | <span style="word-break:keep-all;white-space:nowrap">[Projet de documentation](https://github.com/SuperMonster003/AutoJs4-Documentation)</span> |
| <span style="word-break:keep-all;white-space:nowrap">[AutoJs6-Documentation](https://github.com/SuperMonster003/AutoJs6-Documentation)</span> | Documentation de l'application AutoJs6 ; le site en ligne et le plugin de documentation hors ligne partagent la même source de contenu | <span style="word-break:keep-all;white-space:nowrap">[Projet de l'application](https://github.com/SuperMonster003/AutoJs6) / [Lire en ligne](https://supermonster003.github.io/AutoJs6-Documentation)</span> |
| <span style="word-break:keep-all;white-space:nowrap">[AutoJs4-Documentation](https://github.com/SuperMonster003/AutoJs4-Documentation)</span> | Clone de la documentation d'Auto.js `4.1.0`, conservant les documents d'origine et servant de référence à la documentation d'AutoJs6 | <span style="word-break:keep-all;white-space:nowrap">[Projet de l'application](https://github.com/SuperMonster003/AutoJs4)</span> |
| <span style="word-break:keep-all;white-space:nowrap">[AutoJs6-Plugin-AutoJs4-Runtime](https://github.com/SuperMonster003/AutoJs6-Plugin-AutoJs4-Runtime)</span> | Plugin AutoJs6 intégrant le moteur AutoJs4 pour exécuter des scripts avec le moteur d'origine et comparer les résultats avec AutoJs6 | <span style="word-break:keep-all;white-space:nowrap">[Projet de l'application](https://github.com/SuperMonster003/AutoJs6) / [AutoJs4](https://github.com/SuperMonster003/AutoJs4)</span> |

******

### Fonctions

******

* Peut être utilisé comme un IDE JavaScript (complétion de code / renommage de variables / formattage de code)
* Soutien aux opérations d'automatisation basées sur [le service d'accessibilité](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)
* Prise en charge des actions rapides du bouton flottant (enregistrement et exécution de scripts / visualisation du nom du package et de l'activité / analyse de la disposition)
* Prise en charge de l'API sélecteur et traversée/obtention des informations/manipulation des contrôles (similaire à [UiAutomator](https://developer.android.com/training/testing/ui-automator))
* Prise en charge de l'analyse de l'interface de disposition (similaire à l'outil LayoutInspector d'Android Studio)
* Prise en charge des fonctions d'enregistrement et de lecture de l'enregistrement
* Prise en charge des captures d'écran / enregistrement des captures d'écran / détection des couleurs d'image / correspondance d'images
* Prise en charge de [E4X](https://zh.wikipedia.org/wiki/E4X) (ECMAScript pour XML) pour écrire des interfaces
* Prise en charge de l'emballage des fichiers ou projets de scripts en fichier APK
* Prise en charge des fonctions étendues utilisant les privilèges root (clic d'écran / glissement / enregistrement / Shell)
* Prise en charge en tant que plugin Tasker
* Prise en charge de l'intégration avec VSCode pour le développement de bureau (nécessite l'extension [AutoJs6-VSCode-Extension](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension))

Le Centre de plugins lit l'alignement dans l'index officiel et le manifest installé, et avertit avant d'installer ou d'activer des versions incompatibles sur les appareils de 16 KB. [16 KB roadmap](https://github.com/SuperMonster003/AutoJs6/blob/master/docs/dev/page-size-16kb-roadmap.md)

******

### Environnement

******

- Système d'exploitation Android
- [API](https://developer.android.com/guide/topics/manifest/uses-sdk-element#ApiLevels) [24](https://developer.android.com/reference/android/os/Build.VERSION_CODES#N) ([7.0](https://zh.wikipedia.org/wiki/Android_Nougat)) [[N](https://developer.android.com/reference/android/os/Build.VERSION_CODES#N)] et au-dessus

Chaque version de la [page des versions](https://github.com/SuperMonster003/AutoJs6/releases) propose 5 APK aux fonctionnalités identiques, qui ne diffèrent que par l'ABI indiquée dans le nom du fichier (l'architecture CPU des bibliothèques natives incluses):

- `arm64-v8a`: appareils ARM 64 bits, c'est-à-dire presque tous les téléphones et tablettes récents
- `armeabi-v7a`: appareils ARM 32 bits, surtout d'anciens téléphones, ou systèmes qui n'exécutent que des applications 32 bits
- `x86_64` / `x86`: appareils x86, principalement les émulateurs Android sur ordinateur (x86_64 en 64 bits, x86 en 32 bits)
- `universal`: contient toutes les ABI ci-dessus et s'installe sur n'importe quel appareil, pour une taille à peine supérieure à celle d'un APK à ABI unique (environ 1,2 Mo de plus pour la 6.8.0)

En cas de doute, téléchargez l'APK dont le nom contient `universal`; tous les APK partagent la même signature et le même code de version, ils peuvent donc ensuite être installés les uns par-dessus les autres.

******

### Manuel

******

* [Documentation de l'application](https://supermonster003.github.io/AutoJs6-Documentation)
* [Dépannage](https://supermonster003.github.io/AutoJs6-Documentation/#/qa)
* [Compilation et construction du projet](#project-compilation-and-build)
* [Assistance au développement de scripts](#script-development-assistance)

******

### Modifications majeures

******

Par rapport à la version finale open source de Auto.js `4.1.1 Alpha2`, AutoJs6 a principalement effectué les mises à jour ou modifications suivantes:

* Prise en charge des privilèges ADB via [Shizuku](https://shizuku.rikka.app/introduction/) pour utiliser les API système
* Prise en charge de la construction d'instances [WebSocket](https://supermonster003.github.io/AutoJs6-Documentation/#/webSocketType) pour effectuer des requêtes réseau basées sur le [protocole WebSocket](https://zh.wikipedia.org/wiki/WebSocket)
* Nouveaux modules ajoutés [ [base64](https://supermonster003.github.io/AutoJs6-Documentation/#/base64) / [crypto](https://supermonster003.github.io/AutoJs6-Documentation/#/crypto) / [sqlite](https://supermonster003.github.io/AutoJs6-Documentation/#/sqlite) / [i18n](https://supermonster003.github.io/AutoJs6-Documentation/#/i18n) / [notice](https://supermonster003.github.io/AutoJs6-Documentation/#/notice) / [ocr](https://supermonster003.github.io/AutoJs6-Documentation/#/ocr) / [opencc](https://supermonster003.github.io/AutoJs6-Documentation/#/opencc) / [qrcode](https://supermonster003.github.io/AutoJs6-Documentation/#/qrcode) / [shizuku](https://supermonster003.github.io/AutoJs6-Documentation/#/shizuku) / ... ]
* Adaptation multilingue [ Espagnol / Français / Russe / Arabe / Japonais / Coréen / Anglais / Chinois Simplifié / Chinois Traditionnel / ... ]
* Adaptación del color del tema [ Agrupación / Ubicación / Búsqueda / Historial / Adaptación automática de brillo y contraste / ... ]
* Adaptation du mode nuit [ Paramètres / Documentation / Analyse de la disposition / Fenêtre flottante / ... ]
* Prise en charge de l'extension [VSCode](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension) pour la connexion client (LAN) et serveur (LAN/ADB)
* Le moteur [Rhino](https://github.com/mozilla/rhino/) a été mis à niveau de [v1.7.7.2](https://github.com/mozilla/rhino/releases/tag/Rhino1_7_7_2_Release) à [v2.0.0-SNAPSHOT](https://github.com/SuperMonster003/Rhino-For-AutoJs6/blob/master/gradle.properties#L3) (mis à jour le 3 December 2026)
    * [Échappements](https://developer.mozilla.org/zh-CN/docs/Glossary/Code_point) pour les points de code Unicode supportent les caractères du [plan complémentaire](https://zh.wikipedia.org/wiki/Unicode%E5%AD%97%E7%AC%A6%E5%B9%B3%E9%9D%A2%E6%98%A0%E5%B0%84#%E7%AC%AC%E4%B8%80%E8%BC%94%E5%8A%A9%E5%B9%B3%E9%9D%A2)
       ```js
       '\u{1D160}'; /* signifie "𝅘𝅥𝅮", méthode traditionnelle: '\uD834\uDD60'. */
       ```
    * Prise en charge de [Object.values()](https://developer.mozilla.org/zh-CN/docs/Web/JavaScript/Reference/Global_Objects/Object/values)
       ```js
       Object.values({name: 'Max', age: 4}); // ['max', 4]
       ```
    * Prise en charge de [Array.prototype.includes()](https://developer.mozilla.org/zh-CN/docs/Web/JavaScript/Reference/Global_Objects/Array/includes)
       ```js
       [10, 20, NaN].includes(20); // true
       ```
    * Prise en charge de [BigInt](https://developer.mozilla.org/zh-CN/docs/Web/JavaScript/Reference/Global_Objects/BigInt)
       ```ts
       typeof 567n === 'bigint'; // true
       ```
    * Prise en charge des [littéraux de modèle](https://developer.mozilla.org/zh-CN/docs/Web/JavaScript/Reference/Template_literals)
       ```js
       `Lucky number: ${(Math.random() * 100).toFixed(0)}`
       ```
    * Voir [plus de nouvelles fonctionnalités](https://github.com/SuperMonster003/AutoJs6/blob/master/app/src/main/assets-app/doc/RHINO.md) du moteur Rhino
    * Voir la [liste de compatibilité](https://mozilla.github.io/rhino/compat/engines.html) du moteur Rhino

******

### Historique des Versions

******

# v6.8.1

###### 2026/12/05 - Version finale, le projet n'est plus maintenu

* `Astuce` AutoJs6 a annoncé l'arrêt définitif de sa maintenance le 2/12/2026, et 6.8.1 est la dernière version; le code source, la documentation et les discussions passées restent sur GitHub, et les dépôts seront archivés en lecture seule en 12/2026
* `Astuce` Le domaine autojs6.com n'appartiendra plus au projet après son expiration le 23/3/2027, et la documentation en ligne et les liens courts des anciennes versions cesseront alors de fonctionner; fiez-vous aux adresses sur GitHub, la nouvelle adresse de la documentation est https://supermonster003.github.io/AutoJs6-Documentation/
* `Astuce` Le plugin Pinyin4j 1.4.0 et le plugin Java Libraries 1.0.0 nécessitent AutoJs6 6.8.1; après la mise à niveau, les scripts peuvent de nouveau utiliser directement leurs classes Java (comme net.sourceforge.pinyin4j.PinyinHelper, org.apache.commons.lang3.StringUtils), avec la même écriture qu'avant 6.8.0, et les applications empaquetées peuvent aussi inclure ces classes
* `Astuce` Les applications empaquetées ne contiennent plus les fonctions réservées à AutoJs6; les modules qui nécessitent un plugin, comme camera, gallery et terminal, ne sont pas disponibles dans les applications empaquetées et leurs appels échouent avec PACKAGED_APP_UNAVAILABLE
* `Fonctionnalité` Boîte de dialogue "Plugin requis", pour lister les plugins manquants lorsqu'un script échoue faute de plugins; un appui sur "Installer" ouvre l'assistant d'installation des plugins avec ces plugins sélectionnés (en arrière-plan, une notification est envoyée à la place et le journal indique un lien d'installation)
* `Fonctionnalité` Les listes de plugins du centre des plugins et de l'onglet Plugins de l'accueil permettent le filtrage par catégorie: une rangée d'étiquettes au-dessus de la liste affiche chaque catégorie avec son nombre de plugins, utilisable avec la recherche, le filtre et le tri (AutoJs4 Runtime passe dans "Environnements d'exécution de scripts", Bundled Libraries et Java Libraries dans la nouvelle catégorie "Bibliothèques de scripts")
* `Fonctionnalité` Les listes de plugins du centre des plugins, de l'onglet Plugins de l'accueil et de l'assistant d'installation des plugins peuvent s'afficher sur plusieurs colonnes, et celles du centre des plugins et de l'onglet Plugins peuvent aussi être scindées en panneaux, chacun avec sa propre catégorie, son filtre, son tri et sa recherche (par défaut, le nombre de colonnes suit la largeur de la liste, et il peut aussi être réglé séparément en portrait et en paysage; sur les colonnes étroites, les boutons passent dans le menu "Plus" et l'état est indiqué par la couleur du nom et des icônes) (accès: menu du centre des plugins > Affichage multicolonne)
* `Fonctionnalité` Le centre des plugins peut mettre à jour en une fois tous les plugins qui ont une mise à jour: le nombre de plugins concernés et leur taille totale s'affichent au-dessus de la liste, et un appui sur "Tout mettre à jour" ouvre la liste des mises à jour, puis, après confirmation, télécharge et installe un à un les plugins cochés (l'opération peut être arrêtée en cours de route, et les paquets d'installation déjà téléchargés sont conservés; les plugins désactivés restent désactivés après la mise à jour)
* `Fonctionnalité` Les listes de plugins du centre des plugins et de l'onglet Plugins de l'accueil prennent en charge la sélection multiple par appui long, pour activer, désactiver, mettre à jour, installer, désinstaller et masquer par lots les plugins sélectionnés, ainsi qu'afficher ou masquer leur icône du lanceur (chaque opération ne s'applique qu'aux plugins concernés, et le nombre de plugins traités et ignorés est indiqué à la fin)
* `Fonctionnalité` Interrupteur "Précharger les paquets de mise à jour" et option "Cache des paquets" sur la page des paramètres globaux du centre des plugins: le premier télécharge à l'avance les nouvelles versions des plugins avec la vérification quotidienne des mises à jour sur un réseau non limité, la seconde permet de voir et de supprimer les paquets d'installation téléchargés (le préchargement nécessite d'activer "Vérifier automatiquement les mises à jour des plugins") (accès: menu du centre des plugins > Paramètres globaux)
* `Fonctionnalité` La page de paramètres d'un plugin du centre des plugins ajoute "Ouvrir les paramètres du plugin", "Historique des versions" et "A propos du plugin et du développeur", pour ouvrir respectivement la page de paramètres propre au plugin (comme le port et le jeton de MCP Server), voir les changements de chaque version, et voir les informations sur les développeurs et ouvrir la page du projet; les plugins tiers peuvent déclarer leur propre page de paramètres dans leur manifeste (voir Documentation du projet > [Entrée de la page de paramètres du plugin](https://supermonster003.github.io/AutoJs6-Documentation/#/plugins?id=%e6%8f%92%e4%bb%b6%e8%ae%be%e7%bd%ae%e9%a1%b5%e5%85%a5%e5%8f%a3))
* `Fonctionnalité` Option "Choisir l'ABI à télécharger et installer" dans le menu de la boîte de dialogue des détails d'un plugin, pour choisir à la main la version ABI du plugin à télécharger (les éléments non applicables sont grisés avec la raison); le choix d'ABI est mémorisé pour chaque plugin et repris pour les mises à jour suivantes, et l'on peut revenir à "Automatique" (accès: centre des plugins > détails du plugin > menu > Choisir l'ABI à télécharger et installer)
* `Fonctionnalité` Les scripts peuvent de nouveau utiliser directement les classes Java exportées par les plugins officiels, avec la même écriture qu'avant 6.8.0 (actuellement Pinyin4j du plugin Pinyin4j 1.4.0 ou ultérieur, et Apache Commons Lang3, Commons IO et Jackson du plugin Java Libraries 1.0.0 ou ultérieur); lorsque le plugin n'est pas installé ou pas activé, ou qu'une bibliothèque Java qui n'est plus intégrée depuis 6.8.0 est utilisée, le message d'erreur est suivi des instructions d'installation ou du module de remplacement
* `Fonctionnalité` Les applications empaquetées peuvent inclure les paquets Java des plugins officiels utilisés par les scripts (actuellement ceux des plugins Pinyin4j et Java Libraries), si bien que l'appareil qui exécute l'application empaquetée n'a plus besoin d'installer ces plugins (les plugins correspondants doivent être installés et activés sur l'appareil qui empaquette; si l'inclusion échoue, la boîte de dialogue de réussite de l'empaquetage en indique la raison)
* `Fonctionnalité` Module alarms, pour créer, modifier, supprimer et consulter des alarmes, contrôler les alarmes qui sonnent, utiliser des minuteurs et un chronomètre, et associer des scripts aux alarmes ou écouter les événements d'alarme dans les scripts (nécessite le plugin 3-Chime Alarm; les minuteurs et le chronomètre nécessitent la version 1.1.0 ou ultérieure)
* `Fonctionnalité` Le module alarms prend en charge les jours fériés et les défis d'arrêt: alarms.holidays permet de consulter les jours fériés et les jours ouvrés de récupération, et les alarmes peuvent sauter les jours fériés ou ne sonner que les jours ouvrés; à la création d'une alarme, on peut exiger de résoudre un calcul, de secouer le téléphone ou de saisir un texte avant de pouvoir l'arrêter (les jours fériés nécessitent 3-Chime Alarm 1.2.0, et les défis d'arrêt la version 1.3.0 ou ultérieure)
* `Fonctionnalité` alarms.system, pour régler des alarmes et des minuteurs via l'application d'horloge du système, ouvrir la liste des alarmes ou des minuteurs, arrêter ou reporter une alarme qui sonne, et obtenir la prochaine alarme du système (aucun plugin requis; le résultat réel dépend de l'application d'horloge du système)
* `Fonctionnalité` Module camera, pour lister les caméras, afficher un aperçu dans une interface ou une fenêtre flottante, analyser les images une à une (chaque image peut être transmise directement aux modules ocr, barcode, etc. pour la reconnaissance), prendre des photos et contrôler le flash, le zoom, l'exposition et la mise au point (nécessite le plugin 3-Prism Camera) (voir Exemples de code > 3-Prism Camera)
* `Fonctionnalité` Modules video et audio (aussi accessibles sous $video / $audio), pour le traitement vidéo et audio: découpe, concaténation, changement de vitesse, transcodage, capture d'images, création de GIF, sous-titres, mixage, etc., également utilisables dans les scripts Node.js et Bun (nécessite le plugin 3-Slate Studio; pour les scripts Bun, activer "Vidéo et audio Bun" dans les paramètres du plugin Bun Runtime) (voir Exemples de code > 3-Slate Studio)
* `Fonctionnalité` video.record et audio.record, pour enregistrer l'écran (avec, au choix, le son du microphone ou celui lu par l'appareil) et enregistrer l'audio; le fichier n'est enregistré à l'emplacement cible qu'après l'arrêt, et aucun fichier ne reste en cas d'annulation ou d'erreur, comme pour le module recorder des scripts Node.js et Bun (aucun plugin requis; appeler images.requestScreenCapture avant d'enregistrer l'écran)
* `Fonctionnalité` Module xlsx (aussi accessible sous $xlsx), pour lire, écrire, convertir, fusionner, scinder et chiffrer des fichiers de tableur xlsx/xlsm/xls/csv/tsv/ods, modifier des feuilles de calcul cellule par cellule, produire des rapports en remplissant un modèle avec des données, ajouter des graphiques, rendre des tableaux sous forme d'images et afficher des tableaux dans une visionneuse (nécessite le plugin 3-Tally Sheet; les modèles, les graphiques, les images et ods nécessitent la version 1.1.0 ou ultérieure) (voir Exemples de code > 3-Tally Sheet)
* `Fonctionnalité` Module pdf (aussi accessible sous $pdf), pour lire les informations, le texte et le sommaire des fichiers PDF, rendre des pages en images, fusionner, scinder et réordonner des pages, créer des PDF à partir d'images, de texte ou de HTML, chiffrer, remplir des formulaires, ajouter des filigranes et des numéros de page, compresser, modifier les propriétés du document et transformer des documents numérisés en PDF interrogeables par reconnaissance de texte (nécessite le plugin 3-Paper PDF; les formulaires, les filigranes, la compression et les PDF interrogeables nécessitent la version 1.1.0 ou ultérieure, et les PDF interrogeables nécessitent aussi un plugin OCR quelconque) (voir Exemples de code > 3-Paper PDF)
* `Fonctionnalité` Les applications empaquetées prennent en charge les modules xlsx et pdf, qui nécessitent le plugin 3-Tally Sheet ou 3-Paper PDF à l'exécution (les autorisations requises sont ajoutées automatiquement lors de l'empaquetage; les projets Node.js doivent déclarer la capacité files, et les projets Bun doivent déclarer xlsx.control ou pdf.control dans hostCapabilities)
* `Fonctionnalité` La page "Construire un APK" ajoute les options "Langues à conserver" et "Services système", pour ne garder qu'une partie des langues de l'interface afin de réduire la taille, ou pour ne pas déclarer le service d'accessibilité ou le service d'écoute des notifications, de sorte que l'application empaquetée n'apparaisse pas dans les listes correspondantes du système (nécessite le plugin APK Builder Template 1.3.0 ou ultérieur)
* `Fonctionnalité` Le menu de la page de configuration du projet ajoute "Utiliser les clés canoniques", qui renomme en une fois en clés canoniques les clés de project.json écrites sous forme d'alias (comme package, version_code, splashText), sans changer les réglages (voir Documentation du projet > [Utiliser les clés canoniques](https://supermonster003.github.io/AutoJs6-Documentation/#/projectConfig?id=%e6%94%b9%e7%94%a8%e8%a7%84%e8%8c%83%e9%94%ae%e5%90%8d)) _[`issue #598`](https://github.com/SuperMonster003/AutoJs6/issues/598)_
* `Fonctionnalité` Les plugins officiels peuvent ouvrir le code qu'ils génèrent dans l'éditeur AutoJs6 comme nouveau script non enregistré, que l'utilisateur enregistre après confirmation
* `Fonctionnalité` L'exportation, l'importation et la sauvegarde périodique de la page "Gérer les paramètres d'AutoJs6" prennent en charge les paramètres des plugins officiels; les plugins contenant des clés ou des jetons sont décochés par défaut et enregistrés chiffrés, et settings.categories et settings.export peuvent aussi lister et exporter les paramètres des plugins (nécessite la prise en charge par le plugin, d'abord 3-Macaw Speech 1.5.0, MCP Server 1.3.0 et 3-Stove Agent 1.4.0 ou ultérieur) (voir Documentation du projet > [Paramètres](https://supermonster003.github.io/AutoJs6-Documentation/#/settings))
* `Fonctionnalité` Packs compagnons (fichiers .aj6pack), qui réunissent dans un seul fichier des plugins officiels, des paramètres, le profil d'autorisations et les scripts du répertoire de travail, pour installer les plugins, importer les paramètres, demander les autorisations et écrire les fichiers en une seule fois sur un appareil où AutoJs6 vient d'être installé (les identifiants sont enregistrés chiffrés, et le pack est vérifié et confirmé avant d'être appliqué) (accès: Paramètres > Gérer les paramètres d'AutoJs6 > Exporter un pack compagnon / Appliquer un pack compagnon) (voir Documentation du projet > [Companion Pack](https://supermonster003.github.io/AutoJs6-Documentation/#/companionPack))
* `Fonctionnalité` Les packs compagnons peuvent être déployés depuis un ordinateur via adb sur un ou plusieurs appareils: avec la ligne de commande autojs6-companion (paquet npm) sur l'ordinateur, une seule commande installe AutoJs6 et les plugins, accorde les autorisations, importe les paramètres et écrit les fichiers, en général sans aucune touche sur l'appareil (nécessite d'activer le débogage USB) (voir Documentation du projet > [Companion Pack](https://supermonster003.github.io/AutoJs6-Documentation/#/companionPack?id=从电脑部署))
* `Fonctionnalité` Option "Vider le cache du centre des plugins" sur la page "Les options du développeur", pour vider l'index en ligne, les informations sur les plugins installés, les paquets d'installation téléchargés et le cache des icônes (accès: Paramètres > Développeur > Les options du développeur > Cache et réinitialisation)
* `Fonctionnalité` Option "Zone de capture d'écran" sur la page Paramètres, pour choisir une seule application ou l'écran entier dans la fenêtre d'autorisation de capture d'écran sous Android 14 et versions ultérieures (écran entier par défaut; lors de la capture d'une seule application, les coordonnées des captures peuvent différer de celles de l'écran) (accès: Paramètres > Script en cours d'exécution) _[`issue #591`](https://github.com/SuperMonster003/AutoJs6/issues/591)_
* `Fonctionnalité` La notification du "Service de capture d'écran en avant-plan" indique qui capture actuellement (nom du fichier de script, titre de la page web, nom du client MCP ou du plugin) et ajoute un bouton "Stop" pour terminer toutes les sessions de capture d'écran (utile sur les systèmes comme HyperOS qui n'offrent aucun moyen d'arrêter la capture d'écran) _[`issue #601`](https://github.com/SuperMonster003/AutoJs6/issues/601)_
* `Fonctionnalité` Option "Redémarrer en cas de blocage" sur la page Paramètres, pour redémarrer automatiquement AutoJs6 lorsque son thread principal reste sans réponse pendant la durée choisie (par exemple un script qui boucle sans fin sur le thread UI), et option "Rapports de blocage" dans les options du développeur pour consulter les rapports écrits (60 secondes par défaut; au plus 2 redémarrages automatiques en 10 minutes) (accès: Paramètres > Script en cours d'exécution)
* `Fonctionnalité` Débogage des scripts AutoJs6 (TypeScript compris) et des scripts Node.js avec VS Code et d'autres débogueurs compatibles avec le protocole Debug Adapter Protocol (DAP) via le plugin 3-Probe Debugger, avec points d'arrêt, points de journalisation, points d'arrêt de données, exécution pas à pas, pile d'appels et inspection des variables; les scripts peuvent savoir s'ils sont en cours de débogage avec le module debugging (les points d'arrêt de données nécessitent le plugin 1.1.0 ou ultérieur; le débogage avec VS Code nécessite le plugin VSCode 1.3.0 ou ultérieur; le débogage des scripts Node.js nécessite aussi le plugin Node.js Runtime 2.2.0 ou ultérieur) (voir Exemples de code > 3-Probe Debugger) _[`issue #62`](https://github.com/SuperMonster003/AutoJs6/issues/62)_
* `Fonctionnalité` Commutateur "Service de débogage" dans le tiroir de l'accueil, pour démarrer le service de débogage du plugin 3-Probe Debugger auquel les débogueurs se connectent, et "Exécuter en débogage" dans le gestionnaire de fichiers et l'éditeur, pour qu'un script attende la connexion d'un débogueur avant de s'exécuter (nécessite le plugin 3-Probe Debugger)
* `Fonctionnalité` Panneau de débogage en bas de l'éditeur de code pendant le débogage, avec quatre pages, "Variables", "Surveillance", "Pile d'appels" et "Points d'arrêt", qui prend en charge les points d'arrêt conditionnels, les points de journalisation et les points d'arrêt de données (pause quand la valeur change); les points d'arrêt et les expressions surveillées sont enregistrés avec le fichier, et les points d'arrêt des threads secondaires et des callbacks de minuteurs arrêtent aussi l'exécution (avec le moteur Ace, poser un point d'arrêt par appui long sur un numéro de ligne nécessite le plugin Ace Editor 2.51.0 ou ultérieur)
* `Fonctionnalité` Le module speech prend en charge le chargement à l'avance et la conservation des moteurs vocaux (speech.prepare et l'option keepLoaded), les sessions de réveil en arrière-plan, la lecture et l'écriture des mots de réveil permanents (speech.resident), dont l'action peut être l'exécution d'un script, et les résultats de reconnaissance peuvent inclure les horodatages de chaque mot, pour créer des sous-titres (nécessite 3-Macaw Speech 1.6.0 ou ultérieur; les horodatages nécessitent la version 1.7.0 ou ultérieure) (voir Documentation du projet > [Parole](https://supermonster003.github.io/AutoJs6-Documentation/#/speech))
* `Fonctionnalité` Option autoYield de la méthode speech.wake, pour céder le microphone pendant qu'une autre application (enregistreur, saisie vocale d'un clavier, etc.) enregistre et reprendre quand elle s'arrête; méthodes pause/resume des sessions de réveil, méthodes pause/resume et propriété paused de l'objet speech.resident, pour mettre en pause la détection du mot de réveil et libérer le microphone; option autoYield de la méthode speech.resident.set, pour choisir si le mot de réveil permanent cède le microphone quand une autre application enregistre; quand une autre application enregistre et que le plugin ne peut pas ouvrir le microphone ou ne reçoit que du silence, le code d'erreur est MICROPHONE_BUSY (nécessite 3-Macaw Speech 1.7.0 ou ultérieur) (voir Documentation du projet > [Parole](https://supermonster003.github.io/AutoJs6-Documentation/#/speech))
* `Fonctionnalité` Favoris et éléments récents du gestionnaire de fichiers, pour garder les répertoires et fichiers fréquents et lister les fichiers et répertoires ouverts récemment; les entrées peuvent être réordonnées par glisser, épinglées et retirées, et l'on peut choisir si toucher une entrée l'ouvre directement ou va à l'emplacement du fichier (les répertoires récents nécessitent d'activer "Enregistrer les dossiers") (accès: menu du chemin > Favoris / Récents, Paramètres > Explorateur de fichiers)
* `Fonctionnalité` La liste de fichiers du gestionnaire de fichiers peut s'afficher sur plusieurs colonnes, et la page Fichiers principale peut aussi être scindée en panneaux, chacun avec son propre répertoire et son propre historique de navigation avant et arrière, avec copie et déplacement directs de fichiers entre panneaux (par défaut, le nombre de colonnes suit la largeur de la liste, et le nombre de colonnes et de panneaux peut aussi être réglé séparément en portrait et en paysage) (accès: menu du chemin > Affichage multicolonne, Paramètres > Explorateur de fichiers > Affichage multicolonne)
* `Fonctionnalité` Les listes de la page Fichiers principale du gestionnaire de fichiers, du centre des plugins et de l'onglet Plugins de l'accueil se règlent par pincement: rapprocher les doigts ajoute une colonne et les écarter en retire une (en mode scindé, c'est le nombre de panneaux qui change), et la barre flottante affichée en bas pendant le pincement permet de changer de mode d'affichage et d'ajuster le nombre
* `Fonctionnalité` Page "Personnaliser les éléments du menu" du gestionnaire de fichiers, pour régler l'ordre, l'affichage et le regroupement des éléments des menus de fichier et de dossier (appui long et glisser pour réordonner, retour aux valeurs par défaut en une touche) (accès: menu de fichier / dossier > Plus > Personnaliser les éléments du menu, Paramètres > Explorateur de fichiers > Personnaliser les éléments du menu)
* `Fonctionnalité` Les menus de fichier et de dossier ajoutent un menu de premier niveau pour chaque plugin, qui regroupe les actions du plugin (comme le menu "AutoJs4", affiché seulement quand le plugin AutoJs4 Runtime est installé); "Historique des versions", "Envoyer" et "Ouvrir par d'autres apps" passent dans "Plus", et l'élément "Installer AutoJs4 Runtime" est supprimé (le plugin s'installe depuis le centre des plugins)
* `Fonctionnalité` Le gestionnaire de fichiers permet d'ouvrir des fichiers de tableur xlsx/xlsm/xls/csv/tsv/ods via le plugin 3-Tally Sheet et d'appliquer les outils de tableur aux fichiers ods (sans le plugin, un message propose de l'installer depuis le centre des plugins; ods nécessite le plugin 3-Tally Sheet 1.1.0 ou ultérieur)
* `Fonctionnalité` Le gestionnaire de fichiers permet d'ouvrir les fichiers PDF via le plugin 3-Paper PDF, et le menu d'un fichier PDF propose "Créer un PDF interrogeable", qui applique la reconnaissance de texte à un PDF numérisé et crée dans le même dossier une copie interrogeable (sans le plugin, un message propose de l'installer depuis le centre des plugins; "Créer un PDF interrogeable" nécessite le plugin 3-Paper PDF 1.1.0 ou ultérieur et un plugin OCR quelconque)
* `Correction` Dans certaines boîtes de dialogue, le soulignement d'un champ de saisie affichant une erreur restait de la couleur du thème, en décalage avec l'étiquette déjà passée à la couleur d'erreur
* `Correction` Problème où "Sauvegarde des raccourcis" remplaçait "Plugins" dans le menu de raccourcis de l'icône de l'application; rétablissement de l'accès au Centre des plugins avec un style cohérent pour l'icône et le libellé
* `Correction` Avec le thème clair, les éléments indisponibles des menus de la barre d'outils avaient la même couleur que les éléments disponibles et étaient difficiles à distinguer
* `Correction` Avec le mode nuit réglé sur "Suivre le système", lorsque le thème clair ou sombre du système avait été changé pendant qu'AutoJs6 ne fonctionnait pas, certaines icônes et couleurs du centre des plugins et d'autres écrans gardaient l'ancien thème à la réouverture
* `Correction` Dans une disposition de droite à gauche, les titres de catégorie de la page des paramètres et des pages similaires étaient alignés à gauche lorsqu'ils affichaient un texte écrit de gauche à droite, à l'inverse de l'alignement des éléments de paramètres
* `Correction` Le lancement d'un script via Intent avec un chemin local sans le préfixe file:// affichait "Impossible de traiter le fichier", et les options de app.startActivity / app.intent étaient ignorées lorsqu'elles recevaient des chaînes concaténées à l'exécution, de sorte que l'application cible ne pouvait pas accéder à la page indiquée _[`issue #587`](https://github.com/SuperMonster003/AutoJs6/issues/587)_
* `Correction` Les écouteurs des événements de touche, de toucher, de notification et autres du module events s'exécutaient sur le thread UI, si bien qu'un appel à click y rendait l'application non réactive et que les appels à findOne et aux méthodes similaires échouaient _[`issue #590`](https://github.com/SuperMonster003/AutoJs6/issues/590)_
* `Correction` AutoJs6 plantait, en désactivant aussi le service d'accessibilité, lorsqu'une fonction JS passée comme interface Java (comme l'écouteur de view.setOnClickListener) levait une exception sur le thread UI (désormais seul le script fautif est arrêté)
* `Correction` currentPackage / currentActivity / currentComponent renvoyaient encore pendant un moment l'application précédente après le retour au lanceur ou le retour à une application depuis les applications récentes, et levaient une exception qui interrompait le script après l'arrêt inattendu du service utilisateur de Shizuku (voir Documentation du projet > [Application au premier plan](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=%e5%89%8d%e5%8f%b0%e5%ba%94%e7%94%a8%e7%9a%84%e5%88%a4%e5%ae%9a-foreground-app)) _[`issue #585`](https://github.com/SuperMonster003/AutoJs6/issues/585)_
* `Correction` Les minuteurs setTimeout / setInterval ne s'exécutaient jamais lorsqu'un écouteur était lent (par exemple l'écouteur de l'événement output d'un processus shell.spawn qui écrit sans arrêt)
* `Correction` Plusieurs scripts ou moteurs qui capturaient l'écran en même temps s'interrompaient mutuellement, si bien que les captures échouaient et que la fenêtre d'autorisation réapparaissait sans cesse; captureScreen attendait longtemps puis renvoyait une image périmée après le démarrage d'une autre recopie ou d'un autre enregistrement d'écran; et la capture d'écran asynchrone plantait parfois _[`issue #551`](https://github.com/SuperMonster003/AutoJs6/issues/551)_
* `Correction` hasService de shizuku.state pouvait rester à false alors que Shizuku était en cours d'exécution et avait accordé l'autorisation, et les commandes shizuku exécutées avant la connexion de Shizuku signalaient à tort "Pas de permission pour accéder à Shizuku" (elles attendent désormais la connexion, puis indiquent "Shizuku n'est pas en cours d'exécution ou pas encore connecté" si la connexion n'est toujours pas établie)
* `Correction` Après l'octroi de l'autorisation "Accès aux statistiques d'utilisation" par une commande adb, le tiroir de l'accueil et l'Assistant des permissions l'affichaient toujours comme non accordée, et auto.setFlags avec useUsageStats signalait encore cette autorisation comme manquante
* `Correction` Le module http conservait l'ancien mode de connexion après l'activation, la désactivation ou le changement du proxy du système, et client.proxy défini à null ne suivait pas le proxy du système
* `Correction` Le moteur Rhino pouvait lever une exception lors de la lecture de la pile d'appels d'un objet Error (comme new Error().stack) dans une fonction async
* `Correction` Les fichiers source enregistrés dans l'éditeur pendant l'exécution d'un projet Node.js étaient restaurés à leur contenu du début de l'exécution une fois celle-ci terminée
* `Correction` Un appui long était déclenché à tort lorsque le défilement de la liste ou le changement d'onglet de l'accueil commençait sur une icône de plugin dans le centre des plugins; les options du menu du bouton flottant de l'accueil ne pouvaient pas être touchées lorsque le menu était rouvert pendant sa fermeture; passer à l'onglet Plugins juste après l'ouverture de l'accueil pouvait provoquer un plantage; l'icône "Centre des plugins" du menu du bouton flottant était trop petite; et après la recréation de la page, un appui long sur le bouton flottant dans les autres onglets ouvrait encore le centre des plugins
* `Correction` Après le chargement de la liste des plugins, l'indication de liste vide du centre des plugins et de l'onglet Plugins de l'accueil restait parfois affichée par-dessus la liste des plugins
* `Correction` L'accueil était redessiné en continu tant que le message de bienvenue était affiché, ce qui augmentait la consommation de la batterie
* `Correction` L'état d'activation d'un plugin nouvellement installé ou dont l'interrupteur venait d'être activé dans le centre des plugins n'était pas enregistré lorsqu'AutoJs6 était arrêté juste après, et un plugin activé était désactivé définitivement lorsque sa signature était momentanément illisible (par exemple pendant une réinstallation par-dessus)
* `Correction` Après un échec ponctuel de connexion du centre des plugins à un plugin, les appels de scripts à ce plugin signalaient sans cesse qu'il "n'est pas activé dans le Centre des plugins" ou signalaient à tort "Plugin manquant" (le plugin est désormais d'abord reconnecté; si la connexion reste impossible, la liste affiche "Désactivé temporairement" et la raison pour ce plugin, ce qui le distingue d'une désactivation manuelle)
* `Correction` Le centre des plugins proposait des mises à jour de plugins nécessitant une version plus récente d'AutoJs6, après lesquelles le plugin ne pouvait plus être activé (ces mises à jour ne sont désormais plus proposées tant que la version d'AutoJs6 ne satisfait pas l'exigence, et la version requise est indiquée avant l'installation)
* `Correction` Sur les émulateurs x86_64 avec traduction ARM (comme MuMu Player), les plugins comme OpenCV, ImageQuant et 3-Block Compose choisissaient leurs bibliothèques natives selon les ABI de l'appareil au lieu de l'ABI du processus AutoJs6, et ne pouvaient donc pas être chargés (les téléphones ordinaires ne sont pas concernés)
* `Correction` L'assistant d'installation des plugins indiquait comme annulé un plugin pourtant installé lorsque "Arrêter l'installation" était touché au moment où son installation se terminait
* `Correction` Lorsqu'une autre application était enregistrée comme installateur d'APK sur l'appareil (comme MT Manager), un choix d'application s'affichait avant chaque installation d'un plugin ou d'un APK (l'installation est désormais confiée directement à l'installateur du système)
* `Correction` Les détails des mises à jour de plugins ne s'affichaient pas dans la langue de l'application, et l'historique des versions était vide ou omettait des versions
* `Correction` Après la désactivation du commutateur Serveur MCP avant la fin de son démarrage, toute réactivation échouait, et le commutateur était désactivé lorsque le système arrêtait de force le plugin MCP Server (le plugin est désormais réveillé et reconnecté automatiquement; si le rétablissement est momentanément impossible, la raison et des conseils de réglage s'affichent)
* `Correction` Lorsque le commutateur de MCP Server n'avait jamais été basculé dans le centre des plugins, l'ouverture des paramètres de MCP Server depuis le tiroir de l'accueil menait à la page de paramètres du plugin du centre des plugins au lieu de la page de paramètres propre au plugin _[`MCP Server #3`](https://github.com/SuperMonster003/AutoJs6-Plugin-MCP-Server/issues/3)_
* `Correction` Lorsque le système bloquait la connexion entre AutoJs6 et les plugins officiels (comme les restrictions de démarrage associé et d'arrière-plan de vivo / ColorOS / Flyme et des systèmes similaires), le commutateur Serveur MCP et le centre des plugins n'affichaient qu'un message vague ou en anglais, et il fallait appuyer deux fois sur "Activer" ("Connexion bloquée par le système" s'affiche désormais avec les éléments à autoriser dans les paramètres du système, et la page de paramètres correspondante peut être ouverte directement) _[`MCP Server #3`](https://github.com/SuperMonster003/AutoJs6-Plugin-MCP-Server/issues/3)_
* `Correction` Lorsqu'un plugin compagnon d'accessibilité (comme 3-Adapt A11y) était réglé pour suivre AutoJs6, son service d'accessibilité était désactivé après un arrêt forcé du plugin par le système et devait être réactivé manuellement (AutoJs6 le réactive désormais avec ses propres autorisations Root, "Écriture des paramètres sécurisés" ou Shizuku)
* `Correction` La connexion entre AutoJs6 et le plugin n'était jamais libérée lorsque 3-Stove Agent était déconnecté avant la fin de la connexion, qu'on quittait prématurément la navigation dans une archive, qu'on interrompait l'empaquetage ou qu'une opération appelant un plugin était annulée juste au moment de la connexion
* `Correction` Lorsque les répertoires de scripts définis dans le plugin 3-Stove Agent ne respectaient pas les règles, la première connexion signalait seulement un délai dépassé sans en donner la raison, et les scripts appelant un plugin IA ainsi que les tâches 3-Stove Agent attendaient la fin du délai complet de la requête avant d'échouer lorsque le plugin ne pouvait pas être connecté (la raison est désormais donnée immédiatement, et ai.agent.status indique aussi pourquoi la connexion a échoué) _[`issue #589`](https://github.com/SuperMonster003/AutoJs6/issues/589)_
* `Correction` Lorsque le système suspendait le processus du plugin APK Builder pendant l'empaquetage d'une application, la boîte de dialogue d'empaquetage restait figée sans aucun avertissement, et une annulation pendant l'étape de signature était traitée comme un échec de l'empaquetage (nécessite le plugin APK Builder Template 1.3.0 ou ultérieur)
* `Correction` Lorsque l'éditeur de code utilisait le moteur Ace, une réponse lente du moteur faisait enregistrer ou exécuter le texte d'avant les modifications, et après une mise à jour du plugin Ace Editor pendant l'exécution d'AutoJs6, chaque ouverture de fichier chargeait deux fois le moteur et affichait brièvement un écran blanc
* `Correction` Sous Android 7.x, lorsque l'éditeur de code utilisait le moteur JsDroidEditor, un appui sur la zone de texte n'affichait pas le clavier virtuel, et l'enregistrement des scripts échouait avec fchmod EPERM, sans possibilité d'enregistrer sous vers le stockage externe
* `Correction` L'application plantait après un passage en arrière-plan ou l'ouverture d'une autre page, comme la page des journaux, lorsque l'éditeur de code contenait d'importantes modifications non enregistrées
* `Correction` Lorsque l'éditeur de code utilisait le moteur JsDroidEditor, "Formater le code" signalait toujours un échec, et le formatage coupait les séparateurs numériques, les littéraux BigInt et les membres privés de classe, ce qui provoquait des erreurs de syntaxe (en cas d'échec, le formatage en indique désormais la raison et le code reste inchangé)
* `Correction` "Copier" dans la page des journaux bloquait l'interface lorsqu'il y avait beaucoup de journaux, et ne copiait rien sur certains appareils (la partie la plus récente que le presse-papiers peut contenir est désormais copiée, avec le nombre d'entrées indiqué, et l'on peut aussi choisir "Partager" ou "Exporter en fichier")
* `Correction` Le commutateur du mode serveur se désactivait immédiatement de lui-même à l'activation sous Android 17 et versions ultérieures, le mode serveur ne pouvait pas être activé lorsque la découverte sur le réseau local ne démarrait pas, et l'adresse affichée n'était pas mise à jour après un changement de réseau (une explication s'affiche désormais lorsque l'autorisation "Réseau local" manque, et la raison est indiquée lorsque l'activation est impossible) _[`issue #600`](https://github.com/SuperMonster003/AutoJs6/issues/600)_
* `Correction` Lors de transferts de données volumineuses avec le plugin VSCode ou JetBrains, AutoJs6 considérait à tort que l'autre partie ne répondait plus et coupait la connexion; les projets sans packageName ou champs similaires ne pouvaient pas être exécutés via le plugin VSCode; et l'environnement d'exécution (runtime) n'était pas libéré à la fin de l'exécution (la raison de l'échec de l'extraction d'un projet s'affiche désormais dans la sortie de VSCode) _[`issue #597`](https://github.com/SuperMonster003/AutoJs6/issues/597)_
* `Correction` Traductions erronées ou manquantes de certains textes dans l'interface multilingue
* `Correction` Lorsque "Source de la documentation" était réglée sur "Documents en ligne", l'ouverture des pages de documentation autres que l'accueil affichait une erreur 404
* `Correction` Sous Android 7.0, la documentation en ligne ne se chargeait pas, et les scripts échouaient à la validation du certificat en accédant aux adresses HTTPS de github.io et autojs6.com
* `Correction` Les options de lancement de project.json écrites sous la forme hideLogs, hideSplash, etc. produisaient l'effet inverse du réglage dans les applications empaquetées, et leur valeur s'inversait à chaque enregistrement de la configuration du projet; les valeurs déjà inversées ne sont pas corrigées automatiquement, vérifiez-les une fois ou passez à l'écriture logsVisible et similaires _[`issue #596`](https://github.com/SuperMonster003/AutoJs6/issues/596)_
* `Correction` Lorsque project.json contenait des erreurs de format impossibles à réparer automatiquement, les options écrites avec certains noms de clés, des guillemets simples, des échappements, des valeurs sans guillemets, des commentaires ou des virgules superflues étaient ignorées et prenaient leur valeur par défaut, et les clés de même nom dans node, bun ou agent étaient lues à tort comme la configuration du projet (voir Documentation du projet > [Noms de clés et règles de lecture](https://supermonster003.github.io/AutoJs6-Documentation/#/projectConfig?id=%e9%94%ae%e5%90%8d%e4%b8%8e%e8%af%bb%e5%8f%96%e8%a7%84%e5%88%99))
* `Correction` Après un enregistrement sur la page de configuration du projet, le dossier du projet s'affichait comme un fichier de type inconnu (icône en point d'interrogation avec une taille, sans boutons "Exécuter" et "Éditer") lorsque le gestionnaire de fichiers revenait au dossier parent du projet
* `Correction` Après un changement de la langue de l'interface, les actions fournies par les plugins dans les menus du gestionnaire de fichiers gardaient leur nom dans la langue précédente, et toucher ces actions pendant l'actualisation de la liste des plugins ne les exécutait pas
* `Correction` "Copier vers" du gestionnaire de fichiers copiant sans fin un répertoire dans lui-même ou dans l'un de ses sous-répertoires (un message indique désormais que ce n'est pas possible, pour le déplacement aussi)
* `Correction` Pendant la sélection multiple dans le gestionnaire de fichiers et le centre des plugins, les messages apparaissant en bas recouvraient la barre d'outils de sélection multiple et empêchaient de toucher ses boutons
* `Correction` Dans le gestionnaire de fichiers, la position de défilement de la liste se décalait et les catégories repliées se dépliaient de nouveau après le retour à un répertoire précédent, l'entrée en écran partagé ou sa sortie, ou la recréation de la page
* `Correction` Après le choix de Shizuku dans le gestionnaire de fichiers, l'éditeur de code et ailleurs, aucune explication n'apparaissait en cas de refus dans la boîte de dialogue d'autorisation, et choisir de nouveau Shizuku après un refus avec l'option de ne plus demander ne produisait aucune réaction
* `Correction` La page du gestionnaire de fichiers suggérait seulement Shizuku ou Root, sans la cause de l'échec, lorsque la lecture d'un répertoire restreint comme Android/data avec Shizuku ou Root échouait
* `Correction` Le curseur et les poignées de sélection des champs de saisie ouverts ensuite (comme ceux des interfaces de scripts) prenaient la couleur du thème dès qu'elle avait été appliquée à ceux d'un autre champ de saisie (Android 10 et versions ultérieures)
* `Correction` Lorsque le project.json d'une application empaquetée n'incluait pas les autorisations requises par le service d'avant-plan, la capture d'écran ou le lancement au démarrage, l'activation de "Service d'avant-plan" provoquait un plantage, la capture d'écran n'échouait qu'après l'acceptation de l'autorisation, ou l'application ne se lançait pas au démarrage sans aucune indication (ces autorisations sont désormais toujours conservées lors de l'empaquetage, et leur absence est expliquée directement; les applications déjà empaquetées doivent être empaquetées à nouveau avec le plugin APK Builder Template 1.3.0 ou ultérieur) _[`issue #594`](https://github.com/SuperMonster003/AutoJs6/issues/594)_
* `Correction` Les applications empaquetées ne voyaient pas les autres applications sous Android 11 et versions ultérieures, et app.launch / launchApp renvoyaient false pour des applications installées; de plus, app.launchApp ne lançait pas celle qui a un point d'entrée de lancement lorsque plusieurs applications portent le même nom (les applications déjà empaquetées doivent être empaquetées à nouveau avec le plugin APK Builder Template 1.3.0 ou ultérieur) (voir Documentation du projet > [app.launchApp](https://supermonster003.github.io/AutoJs6-Documentation/#/app?id=app-launchapp-appname))
* `Correction` Lorsque le service d'accessibilité d'une application empaquetée était désactivé, l'invite demandait de choisir AutoJs6 au lieu de l'application empaquetée elle-même; les applications empaquetées ne lisaient pas useFeatures et ne pouvaient donc pas utiliser continuation; et avec "Le démarrage nécessite un accès au stockage partagé" activé, elles plantaient dès l'apparition de la demande d'accès au stockage (les applications déjà empaquetées doivent être empaquetées à nouveau avec le plugin APK Builder Template 1.3.0 ou ultérieur) (voir Documentation du projet > [auto.waitFor](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=auto-waitfor))
* `Amélioration` Le premier accès aux paquets et classes Java après le chargement de dex / jar / aar à l'exécution, ainsi que la première création d'objets de classes Java générées à l'exécution comme JavaAdapter, sont nettement plus rapides
* `Amélioration` Les sessions de capture d'écran sont partagées dans le processus AutoJs6: les captures d'écran des scripts, des scripts enfants, des scripts Node.js et Bun, des pages web, de MCP Server, etc. partagent une seule autorisation et ne s'interrompent plus mutuellement, et images.getScreenCaptureOptions indique si la session est partagée et le nombre de participants (désactivable dans les paramètres) (accès: Paramètres > Script en cours d'exécution > Partage de la session de capture d'écran)
* `Amélioration` Lorsque plusieurs scripts partagent une session de capture d'écran, un seul enregistrement d'écran est autorisé à la fois: un autre script qui démarre un enregistrement reçoit une erreur indiquant celui qui enregistre, et pendant l'enregistrement, captureScreen des autres scripts renvoie l'image en cours d'enregistrement
* `Amélioration` images.captureScreen est plus rapide: sur un écran immobile, la dernière image est renvoyée presque immédiatement, plusieurs scripts qui capturent l'écran en même temps ne font plus la queue, et lorsqu'aucune nouvelle image n'est disponible (par exemple écran éteint), la capture précédente est renvoyée plus vite; cela s'applique aussi aux captures d'écran des scripts Node.js et Bun
* `Amélioration` Après le refus ou l'expiration de la demande automatique de capture d'écran de images.captureScreen, la fenêtre d'autorisation ne réapparaît plus à répétition au cours de la même exécution, et une exception indiquant la raison est levée à la place (un appel explicite à images.requestScreenCapture permet de refaire la demande) _[`issue #601`](https://github.com/SuperMonster003/AutoJs6/issues/601)_
* `Amélioration` Lorsque le script principal d'un projet ne se trouve pas à la racine du projet, les modules chargés par require avec un chemin relatif dans le script principal sont d'abord recherchés à la racine du projet, puis, s'ils sont introuvables, dans le répertoire du script principal
* `Amélioration` app.launch / launchPackage / launchApp affichent un avertissement dans la console lorsque le lancement échoue ou risque d'être bloqué par le système, avec la raison et la marche à suivre (par exemple l'autorisation "afficher par-dessus d'autres applications" manquante), sans changer la valeur de retour (voir Documentation du projet > [Échecs de lancement](https://supermonster003.github.io/AutoJs6-Documentation/#/app?id=%e5%90%af%e5%8a%a8%e5%a4%b1%e8%b4%a5%e6%88%96%e7%95%8c%e9%9d%a2%e6%9c%aa%e6%89%93%e5%bc%80-launch-failures))
* `Amélioration` client.proxy du module http accepte des chaînes comme "host:port", "socks5://host:port" et "direct", les options de requête ajoutent proxy, qui ne s'applique qu'à la requête en cours, et une valeur incorrecte provoque une erreur qui liste les écritures acceptées (voir Documentation du projet > [HttpRequestBuilderOptions](https://supermonster003.github.io/AutoJs6-Documentation/#/httpRequestBuilderOptionsType?id=p-proxy))
* `Amélioration` Les options targetBytes et quality de gallery.convert peuvent être utilisées pour une sortie PNG, afin d'obtenir un PNG compressé avec perte (nécessite 3-Maple Image 3.5.0 ou ultérieur)
* `Amélioration` Les téléchargements de plugins sont plus fiables: lorsque raw.githubusercontent.com est injoignable, la liste des plugins est récupérée depuis le miroir jsDelivr; un téléchargement interrompu est relancé automatiquement et reprend là où il s'est arrêté; en cas de nouvel échec, les détails de l'échec s'affichent, et l'on peut copier le lien de téléchargement ou télécharger avec le navigateur ou le gestionnaire de téléchargements du système
* `Amélioration` Le centre des plugins télécharge désormais en arrière-plan les installations et les mises à jour, affiche la progression dans l'élément de liste et peut télécharger plusieurs plugins à la fois, sans interruption lorsqu'on quitte le centre des plugins; avant l'installation, la taille, le nom de paquet, la version et la signature du paquet d'installation sont vérifiés, et les paquets vérifiés sont conservés, si bien qu'une nouvelle installation après une annulation ou un échec ne nécessite pas de nouveau téléchargement
* `Amélioration` Les éléments de la liste du centre des plugins sont plus compacts: deux boutons fixes à droite, l'action principale (bouton d'installation ou interrupteur d'activation) et "Plus"; la couleur du titre du plugin indique les états comme nouvellement installé, échec d'activation ou désactivé; et un appui ailleurs sur l'élément affiche les détails
* `Amélioration` Dans le centre des plugins, les plugins utilisant l'ancien SDK installés sur l'appareil mais absents de l'index des plugins (comme les plugins de l'époque d'Auto.js Pro) affichent désormais "[ Plugin utilisant l'ancien SDK ]" à la place de la description, au lieu de "[ Description Inconnue ]"
* `Amélioration` Ajustements de la page de paramètres d'un plugin du centre des plugins: "Afficher l'icône du lanceur" ne peut pas être activé pour un plugin sans entrée de lanceur, "Masquer le plugin" devient l'interrupteur "Afficher le plugin", l'ordre des groupes est modifié, et "Protection avancée" de 3-Adapt A11y n'apparaît qu'à partir d'Android 17
* `Amélioration` La page d'instructions d'utilisation d'un plugin permet de copier séparément le contenu, le Markdown ou les blocs de code choisis, et la page d'historique des versions a pour sous-titre le nom du plugin et affiche hors ligne l'historique des versions inclus dans le plugin
* `Amélioration` Lorsque le plugin TypeScript Engine refuse de compiler (par exemple avec un WebView système trop ancien), la première ligne de la console et le toast affichent désormais la raison donnée par le plugin au lieu d'indiquer systématiquement que le plugin de compilation TypeScript est indisponible
* `Amélioration` Dans l'assistant d'installation des plugins, l'option de description des plugins est activée par défaut et le choix est mémorisé, d'autres plugins peuvent être cochés depuis tout profil prédéfini, et une sélection modifiée à la main affiche "Personnalisé"
* `Amélioration` Le menu du centre des plugins et l'assistant d'installation des plugins proposent une option "Passer de 6.7 à 6.8", pour ouvrir le guide de mise à niveau de la documentation du projet (fonctions désormais fournies par des plugins et plugins correspondants, signification des erreurs courantes, que faire en cas d'échec de l'installation d'un plugin, etc.)
* `Amélioration` Les téléchargements interrompus des modèles de génération de code et des polices de l'éditeur sont relancés automatiquement et reprennent là où ils se sont arrêtés, et lorsqu'une adresse de téléchargement échoue, la suivante est utilisée
* `Amélioration` Les boutons, cases à cocher, boutons radio, champs de saisie et liens des boîtes de dialogue sans couleur propre suivent la couleur du thème (ils étaient toujours bleus) et sont ajustés automatiquement selon le fond de la boîte de dialogue pour rester bien visibles (les boîtes de dialogue créées par les scripts avec le module dialogs ne changent pas)
* `Amélioration` La page Paramètres ajoute une catégorie "Développeur", qui affiche l'entrée "Les options du développeur" auparavant masquée; les options du développeur sont réorganisées, "Paramètres du service d'IA" et "Paramètres de messagerie" se règlent désormais dans l'interface des plugins 3-Stone AI et 3-Stamp Mail eux-mêmes, et "Jeton GitHub" passe dans Paramètres du centre des plugins > Source de plugins en ligne
* `Amélioration` Le bouton "Commentaires" de la page "À propos" devient "GitHub" (qui ouvre la page d'accueil du projet); l'explication affichée par appui long sur le paramètre "A propos de l'application et du développeur" perd le bouton "Rejoindre le groupe", et cette explication ainsi que celle du paramètre "Source de la documentation" indiquent qu'AutoJs6 n'est plus maintenu
* `Amélioration` La liste "Licences" de la page "À propos" est complétée avec les bibliothèques open source réellement utilisées par AutoJs6 et leurs licences (21 éléments existants, 43 ajoutés)
* `Amélioration` Les restrictions des paramètres d'accessibilité peuvent être levées automatiquement via Shizuku ou Root, le gestionnaire du service d'accessibilité ne les met en évidence que lorsqu'elles sont confirmées, et la marche à suivre manuelle est indiquée lorsqu'elles ne peuvent pas être levées
* `Amélioration` auto(mode) (comme auto("fast")) s'assure, comme auto(), que le service d'accessibilité est activé: s'il ne l'est pas et ne peut pas être activé automatiquement, il ouvre les paramètres d'accessibilité et arrête le script (voir Documentation du projet > [auto](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=auto-mode))
* `Amélioration` Les journaux de la page des journaux restent consultables après un redémarrage de l'application ou son arrêt par le système, la page conserve la position de défilement et la taille du texte après avoir été recréée, et un appui long sur une entrée permet d'en sélectionner plusieurs pour les copier ou les partager
* `Amélioration` L'avertissement du journal indiquant que l'environnement d'exécution (runtime) d'un script "n'a pas été libéré" précise l'emplacement de la page de diagnostic de la mémoire, qu'un simple appui ouvre
* `Amélioration` Le mode client et le mode serveur reconnaissent le plugin AutoJs6 JetBrains (pour IntelliJ IDEA, WebStorm, etc.): les messages et les gestionnaires affichent le nom et la version de l'IDE, le début et la fin des scripts sont signalés à l'IDE, et le bouton d'arrêt de l'IDE peut arrêter le script
* `Amélioration` Lorsque le projet d'une application à empaqueter ou l'emplacement de sortie se trouve dans le stockage partagé et qu'AutoJs6 n'a pas l'autorisation "Accès à tous les fichiers", une boîte de dialogue l'explique et permet d'accorder l'autorisation directement
* `Amélioration` Lorsque seul "V1" est choisi comme schéma de signature sur la page "Construire un APK", la boîte de dialogue d'échec de l'empaquetage en explique la raison (une application signée uniquement avec V1 ne peut pas être installée sur Android 11 et versions ultérieures) et invite à choisir un schéma incluant V2
* `Amélioration` Les applications empaquetées ne déclarent plus les pages et les entrées d'AutoJs6 lui-même (accueil, paramètres, éditeur, centre des plugins, widgets de l'écran d'accueil, plugin Tasker, etc.), app.startActivity et les méthodes similaires ne peuvent ouvrir que la page des paramètres et la page des journaux de l'application empaquetée elle-même, et l'analyse de mise en page ne propose plus "Générer un code"
* `Amélioration` Les applications empaquetées n'incluent plus de compilateur DEX: les jar et aar du projet sont convertis en DEX à l'avance lors de l'empaquetage; pour les jar obtenus seulement à l'exécution, il faut cocher l'option "Compilation DEX à l'exécution" sur la page "Construire un APK"
* `Amélioration` Les applications empaquetées ne contiennent plus l'interface, les packs compagnons, le gestionnaire de fichiers, le centre des plugins et le code d'empaquetage et de compilation, réservés à AutoJs6, ni les bibliothèques associées, ni le code client des plugins Python, Lua, QuickJS, AutoJs4, Java et Kotlin Runtime, et sont au total plus petites d'environ 17 MB, suppression du compilateur DEX intégré comprise; lorsqu'un script utilise ces fonctions ou bibliothèques, l'erreur indique qu'elles ne sont disponibles que dans AutoJs6 (voir Documentation du projet > [Pages et classes d'AutoJs6 absentes des applications empaquetées](https://supermonster003.github.io/AutoJs6-Documentation/#/qa?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%ad%e6%b2%a1%e6%9c%89%e7%9a%84-autojs6-%e9%a1%b5%e9%9d%a2%e4%b8%8e%e7%b1%bb)) (voir Documentation du projet > [Bibliothèques absentes des applications empaquetées](https://supermonster003.github.io/AutoJs6-Documentation/#/scriptingJava?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%8d%e5%8c%85%e5%90%ab%e7%9a%84%e5%ba%93))
* `Amélioration` Dans les applications empaquetées, camera, gallery, terminal, yolo, installer, plugins.tools, ainsi que les parties des modules alarms, video et audio, de files.batchRename et de ai.agent qui nécessitent un plugin, ne sont pas disponibles: les requêtes d'état renvoient indisponible, et les autres appels lèvent une erreur de code PACKAGED_APP_UNAVAILABLE (alarms.system, video.record et audio.record restent utilisables normalement) (voir Documentation du projet > [Pages et classes d'AutoJs6 absentes des applications empaquetées](https://supermonster003.github.io/AutoJs6-Documentation/#/qa?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%ad%e6%b2%a1%e6%9c%89%e7%9a%84-autojs6-%e9%a1%b5%e9%9d%a2%e4%b8%8e%e7%b1%bb))
* `Amélioration` La case à cocher "Mode stable", sans effet, est retirée de la page de configuration du projet, et le project.json des 3 projets de mise en page (layout) des exemples de code utilise les clés canoniques (by [X-SCI-TECH](https://github.com/X-SCI-TECH)) _[`issue #598`](https://github.com/SuperMonster003/AutoJs6/issues/598)_ _[`pr #599`](https://github.com/SuperMonster003/AutoJs6/pull/599)_
* `Amélioration` La page de configuration du projet propose davantage de champs modifiables directement (type de projet, configuration de lancement, slogan de l'écran de démarrage et "Options de construction de l'APK", replié par défaut), son menu ajoute "Modifier project.json", et la page relit le fichier au retour de l'éditeur
* `Amélioration` L'enregistrement de project.json depuis la page de configuration du projet ou la page d'empaquetage conserve les clés que la page ne gère pas ainsi que leur position d'origine, et arm64 dans abis est reconnu comme arm64-v8a
* `Amélioration` Le répertoire de travail des scripts par défaut est créé automatiquement dès que l'accès au stockage est accordé, au lieu d'afficher "Le dossier n'existe pas"; sans l'autorisation, le gestionnaire de fichiers explique l'autorisation requise et propose un bouton "Accorder l'autorisation"
* `Amélioration` La boîte de dialogue "Accès aux dossiers" du gestionnaire de fichiers devient une liste d'options avec icônes, chacune avec une description de son usage et son état; les options indisponibles sont grisées avec la raison
* `Amélioration` Le menu du chemin du gestionnaire de fichiers est réorganisé: les boutons passent sur deux rangées avec des libellés plus courts, Android/data et les éléments similaires passent dans "Plus", replié par défaut, le menu reste ouvert pendant qu'une boîte de dialogue ou une page de paramètres est ouverte, et il s'affiche au bout de la barre de chemin sur les appareils à écran large
* `Amélioration` Un appui long sur un segment de la barre de chemin en haut du gestionnaire de fichiers copie le chemin complet depuis la racine jusqu'à ce segment
* `Amélioration` "Sauvegardes de modification" du gestionnaire de fichiers devient "Sauvegardes de modification privilégiée" et explique son rôle (copies enregistrées automatiquement avant une modification avec Shizuku / Root); sans autorisation, l'élément est grisé avec la raison
* `Amélioration` Ajustement des boutons de ligne du gestionnaire de fichiers: toucher un paquet d'installation, une image ou un fichier audio / vidéo affiche ses informations, l'affichage et la lecture passent par les boutons de la ligne, les lignes d'image ajoutent "Éditer", les lignes de dossier de projet ajoutent "Exécuter" et "Éditer", et les lignes de fichier n'affichent plus d'icône de plugin
* `Amélioration` Lorsqu'une action fournie par un plugin ou une opération sur une archive échoue dans le gestionnaire de fichiers, le message est désormais dans la langue de l'interface et indique la raison et la marche à suivre, au lieu d'un message d'erreur interne en anglais; lorsqu'un dossier d'une archive ne peut pas être lu, l'archive peut être rouverte directement
* `Amélioration` Certaines dépendances ou versions de bibliothèques locales ont été ajustées _[`CHANGELOG.md`](https://github.com/SuperMonster003/AutoJs6/blob/master/app/src/main/assets-app/doc/CHANGELOG.md#v681)_

# v6.8.0

###### 2026/11/03 - Certaines fonctions passent par des plugins, mise à niveau avec prudence

* `Astuce` Certaines fonctions intégrées sont désormais fournies par des plugins indépendants (OCR, reconnaissance de codes-barres, OpenCV, OpenCC, pinyin, MediaInfo, terminal et documentation hors ligne du projet); installez et activez les plugins correspondants dans le centre de plugins avant utilisation
* `Astuce` Promise et une partie de la syntaxe du moteur Rhino suivent désormais la spécification ECMAScript (par exemple, les rappels de Promise s'exécutent comme des microtâches et la réaffectation d'une variable const lève une TypeError); les scripts qui dépendent de l'ancien comportement peuvent nécessiter des ajustements
* `Astuce` Le composant console et la console flottante affichent désormais les journaux du script courant; les journaux globaux sont accessibles via le composant globalconsole ou la page des journaux
* `Astuce` Le SDK cible des applications empaquetées passe de 29 à 37; l'accès au stockage partagé et au réseau local nécessite les autorisations requises par le système
* `Astuce` Pour utiliser images ou d'autres fonctions dépendant d'OpenCV dans une application empaquetée, sélectionnez le plugin OpenCV lors de l'empaquetage
* `Fonctionnalité` Assistant de configuration, pour effectuer successivement les demandes d'autorisation et l'installation des plugins lors de la première utilisation, accessible depuis le message de bienvenue de l'accueil après le premier démarrage (accès: Paramètres > Configuration > Assistant de configuration)
* `Fonctionnalité` Assistant d'installation des plugins, pour sélectionner les plugins officiels par catégorie et les installer par lots, avec installation silencieuse via le plugin 3-Setup Installer lorsque l'autorisation Shizuku/Root/Dhizuku est disponible (accès: Assistant de configuration/menu du bouton flottant de l'onglet Plugins de l'accueil/menu "+" du centre de plugins)
* `Fonctionnalité` Assistant d'autorisations, pour sélectionner les autorisations nécessaires et les demander successivement, avec les profils intégrés "Standard"/"Minimal"/"Tout" et des profils personnalisés (accès: Assistant de configuration/bouton du titre du groupe "Autorisations" dans le tiroir d'accueil)
* `Fonctionnalité` Le moteur Rhino prend en charge la syntaxe class, dont les champs, les blocs statiques, les membres privés, l'héritage de types intégrés tels que Error/Array/Map ainsi que l'extension de classes et d'interfaces Java (voir Documentation du projet > [Syntaxe des classes](https://supermonster003.github.io/AutoJs6-Documentation/#/classSyntax))
* `Fonctionnalité` Le moteur Rhino prend en charge async/await, dont les fonctions async, les fonctions fléchées async, les méthodes async, les générateurs async et for await (voir Documentation du projet > [async/await et continuations](https://supermonster003.github.io/AutoJs6-Documentation/#/asyncAwait))
* `Fonctionnalité` Plugins Node.js Runtime et Bun Runtime, pour exécuter des scripts et projets Node.js et Bun, avec accès à la plupart des capacités de script d'AutoJs6 comme l'automatisation, les images, l'interface et les fichiers
* `Fonctionnalité` Plugins Python Runtime, Lua Runtime et QuickJS Runtime, pour exécuter des scripts Python, Lua et QuickJS (JavaScript)
* `Fonctionnalité` Plugins Java Runtime et Kotlin Runtime, pour compiler et exécuter du code source Java/Kotlin (Java nécessite Android 7+, Kotlin nécessite Android 8+)
* `Fonctionnalité` Plugin TypeScript Engine, pour compiler et exécuter des fichiers et projets TypeScript, avec vérification des types et mises en page TSX en mode UI; les tâches planifiées, les raccourcis et la page des journaux peuvent aussi exécuter TypeScript
* `Fonctionnalité` Module ai, pour appeler des modèles locaux ou en ligne via des plugins fournisseurs d'IA (comme 3-Stone AI), avec sortie en flux, sessions persistantes et résultats JSON structurés (voir Exemples de code > ai)
* `Fonctionnalité` API de script ai.agent, pour démarrer et contrôler des tâches 3-Stove Agent (y compris le mode planification et les tâches en arrière-plan); les scripts peuvent aussi être enregistrés pour être appelés par l'agent (nécessite le plugin 3-Stove Agent) (voir Exemples de code > agent)
* `Fonctionnalité` Plugin MCP Server, pour accéder aux opérations de scripts, fichiers et appareil d'AutoJs6 via des clients MCP (accès: tiroir d'accueil/centre de plugins)
* `Fonctionnalité` Module compose, pour construire des interfaces, des fenêtres flottantes et des dialogues avec Jetpack Compose; l'éditeur de code peut ouvrir les interfaces dans le concepteur visuel 3-Block Compose pour les modifier (nécessite le plugin 3-Block Compose) (voir Exemples de code > 3-Block Compose)
* `Fonctionnalité` Module speech, pour la reconnaissance vocale hors ligne, la détection de mot d'activation, la synthèse vocale, la reconnaissance du locuteur et l'analyse audio (nécessite le plugin 3-Macaw Speech) (voir Exemples de code > 3-Macaw Speech)
* `Fonctionnalité` Plugin 3-Shell Terminal, pour utiliser un terminal dans l'application; les scripts peuvent gérer les sessions de terminal via l'objet global terminal (accès: tiroir d'accueil/barre d'outils du projet/menu des dossiers du gestionnaire de fichiers) (voir Exemples de code > Terminal)
* `Fonctionnalité` Module installer, pour installer, mettre à jour et désinstaller des applications, avec opérations silencieuses via Shizuku/Root/Dhizuku (nécessite le plugin 3-Setup Installer) (voir Documentation du projet > [Installateur](https://supermonster003.github.io/AutoJs6-Documentation/#/installer))
* `Fonctionnalité` Module mail, pour envoyer, recevoir et rechercher des e-mails, télécharger les pièces jointes et surveiller l'arrivée de nouveaux e-mails (nécessite le plugin 3-Stamp Mail) (voir Documentation du projet > [Courrier](https://supermonster003.github.io/AutoJs6-Documentation/#/mail))
* `Fonctionnalité` Module epub, pour lire le contenu des livres électroniques et ouvrir le lecteur (nécessite le plugin 3-Folio EPUB) (voir Documentation du projet > [Livres électroniques](https://supermonster003.github.io/AutoJs6-Documentation/#/epub))
* `Fonctionnalité` Module gallery, pour choisir, afficher, modifier et convertir des images (nécessite le plugin 3-Maple Image) (voir Documentation du projet > [Galerie](https://supermonster003.github.io/AutoJs6-Documentation/#/gallery))
* `Fonctionnalité` Objet global imgui, pour construire des fenêtres flottantes et des interfaces plein écran avec Dear ImGui (nécessite le plugin ImGui)
* `Fonctionnalité` Module yolo, pour la détection d'objets via le plugin YOLO (voir Documentation du projet > [YOLO](https://supermonster003.github.io/AutoJs6-Documentation/#/yolo))
* `Fonctionnalité` Méthode files.batchRename, pour renommer des fichiers par lots selon des règles comme rechercher et remplacer, expressions régulières, compteurs et dates, avec aperçu et annulation (nécessite le plugin Batch Rename) (voir Documentation du projet > [Fichiers](https://supermonster003.github.io/AutoJs6-Documentation/#/files))
* `Fonctionnalité` Module plugins.tools, pour lister et appeler les outils fournis par les plugins (nécessite un plugin qui fournit des outils) (voir Documentation du projet > [Plugins](https://supermonster003.github.io/AutoJs6-Documentation/#/plugins))
* `Fonctionnalité` Méthodes images.quantize/quantizeToFile et option de quantification de images.save et des méthodes associées, pour compresser des images PNG (nécessite le plugin Image Quantization)
* `Fonctionnalité` Module flow et méthode globale waitAsync, pour enchaîner attentes et opérations, avec branches, boucles, délais d'expiration, nouvelles tentatives et annulation (voir Documentation du projet > [Flux](https://supermonster003.github.io/AutoJs6-Documentation/#/flow))
* `Fonctionnalité` Méthodes d'automatisation comme smartClick/scrollUntil/typeInto/launchAndWait et méthodes d'attente comme waitForIdle/waitForToast, pour cliquer sur des widgets, faire défiler jusqu'à trouver, saisir du texte et changer d'application (avec prise en charge des chaînes Flow)
* `Fonctionnalité` La méthode select prend en charge la syntaxe de sélecteur en chaîne, combinant attributs, expressions régulières et conditions booléennes
* `Fonctionnalité` Méthodes comme isStale/waitUntilGone/toJSON/first/last/clickEach pour UiObject et les collections de widgets, pour attendre l'état des noeuds, sérialiser et agir widget par widget
* `Fonctionnalité` Méthodes auto.findWindows/explain/dump, pour obtenir des fenêtres selon des conditions, diagnostiquer les sélecteurs et exporter les arbres de noeuds
* `Fonctionnalité` Méthodes shell.spawn/shizuku.spawn, pour exécuter des commandes en tant que processus et lire leur sortie en temps réel, avec écriture d'entrée, pseudo-terminaux et arrêt des processus (l'option adb et shizuku.spawn nécessitent Shizuku, l'option root nécessite l'accès Root)
* `Fonctionnalité` Le constructeur Shell prend en charge l'objet d'options { cmd, root, adb, pty, env, cwd }, avec de nouvelles méthodes comme $shell.setDefaultOptions/checkAccess (compatible avec Auto.js Pro)
* `Fonctionnalité` Module settings, pour lire, modifier et exporter par catégorie les paramètres de l'application (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (voir Documentation du projet > [Paramètres](https://supermonster003.github.io/AutoJs6-Documentation/#/settings))
* `Fonctionnalité` Module work_manager, pour gérer les tâches planifiées et de diffusion (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (voir Documentation du projet > [Work Manager](https://supermonster003.github.io/AutoJs6-Documentation/#/workManager))
* `Fonctionnalité` Module power_manager, pour consulter et demander l'exemption d'optimisation de la batterie (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (voir Documentation du projet > [Power Manager](https://supermonster003.github.io/AutoJs6-Documentation/#/powerManager))
* `Fonctionnalité` Module memory, pour lire dans les scripts les diagnostics mémoire d'AutoJs6, comme les instantanés de mémoire, les environnements d'exécution de scripts non récupérés et les vidages de tas hprof (voir Documentation du projet > [Mémoire](https://supermonster003.github.io/AutoJs6-Documentation/#/memory)) _[`issue #452`](https://github.com/SuperMonster003/AutoJs6/issues/452)_
* `Fonctionnalité` Module tts, pour la synthèse vocale (voir Documentation du projet > [Synthèse vocale](https://supermonster003.github.io/AutoJs6-Documentation/#/tts))
* `Fonctionnalité` Objet global pangu, pour traiter et vérifier l'espacement des textes mêlant chinois et écritures occidentales (voir Documentation du projet > [Espacement du texte](https://supermonster003.github.io/AutoJs6-Documentation/#/pangu))
* `Fonctionnalité` Méthodes comme distance/blend/contrast/harmony et objet colors.theme pour le module colors, pour les calculs de couleur, la génération de palettes, la conversion vers les espaces colorimétriques OKLab/OKLCH et la modification de la couleur du thème de l'application (voir Exemples de code > Images et couleurs)
* `Fonctionnalité` Méthodes images.countPointsByColor/getMeanColor, pour compter les pixels correspondant à une couleur et obtenir la couleur moyenne
* `Fonctionnalité` Méthode device.getMarketName et propriété device.pageSize (getter), pour obtenir le nom commercial de l'appareil et la taille de page mémoire du système _[`issue #513`](https://github.com/SuperMonster003/AutoJs6/issues/513)_
* `Fonctionnalité` Méthodes console.setTimeVisible/setTimeFormat/setColorful/setAvoidStatusBar/setInputVisible et options correspondantes de console.build
* `Fonctionnalité` Méthodes runtime.loadAar/loadJarWithR8, pour charger dynamiquement des fichiers AAR et charger des fichiers JAR via le plugin R8 Compiler (ce dernier est expérimental)
* `Fonctionnalité` Les mises en page UI prennent en charge les ressources du répertoire res du projet, comme les chaînes, couleurs, styles et images, en choisissant les répertoires à qualificateurs selon le mode nuit, la langue, l'orientation de l'écran, etc. (voir Documentation du projet > [Interface utilisateur](https://supermonster003.github.io/AutoJs6-Documentation/#/ui))
* `Fonctionnalité` Les mises en page XML Android natives prennent en charge davantage d'attributs de widgets, les mises en page ConstraintLayout/CoordinatorLayout et les composants Material (voir Documentation du projet > [Attributs XML Android](https://supermonster003.github.io/AutoJs6-Documentation/#/uiAndroidAttributes))
* `Fonctionnalité` Méthode ui.useAndroidLayout, pour activer les composants de mise en page Android natifs
* `Fonctionnalité` Composant globalconsole en mode UI, pour afficher les journaux globaux; les composants console permettent de configurer le titre, le style et la barre de saisie
* `Fonctionnalité` Les écouteurs d'événements du mode UI prennent en charge la suspension de coroutines (comme dialogs.confirm(...).await()), ce qui nécessite d'activer la fonctionnalité continuation dans le projet de script (voir Documentation du projet > [Continuations](https://supermonster003.github.io/AutoJs6-Documentation/#/continuation))
* `Fonctionnalité` Les rappels de base de données du module sqlite prennent en charge la méthode onDowngrade, pour gérer la rétrogradation de version de la base de données (voir Documentation du projet > [SQLite](https://supermonster003.github.io/AutoJs6-Documentation/#/sqlite))
* `Fonctionnalité` Page "Gérer les paramètres d'AutoJs6", pour exporter/importer les paramètres par catégorie, restaurer les valeurs par défaut et annuler la dernière opération, avec chiffrement des identifiants et sauvegardes automatiques (accès: Paramètres > Configuration > Gérer les paramètres d'AutoJs6)
* `Fonctionnalité` Sauvegarde des raccourcis, pour archiver automatiquement les raccourcis de l'écran d'accueil, avec export/import et restauration par lots (accès: Paramètres > Configuration > Sauvegarde des raccourcis)
* `Fonctionnalité` Gestionnaire du service d'accessibilité, permettant le démarrage/l'arrêt, le nettoyage du cache, l'autodiagnostic, la surveillance des événements et la copie des informations de diagnostic (accès: entrée du service d'accessibilité du tiroir d'accueil)
* `Fonctionnalité` Le gestionnaire de fichiers prend en charge la sélection multiple et la copie/le déplacement/la suppression par lots, avec une nouvelle barre de chemin pour remonter aux dossiers parents, revenir en arrière/avancer et passer à la carte SD
* `Fonctionnalité` Le gestionnaire de fichiers permet de parcourir des dossiers restreints et d'en modifier les fichiers via Shizuku ou Root (nécessite l'autorisation correspondante; les emplacements accessibles dépendent du système)
* `Fonctionnalité` Option "Exécution flottante" dans le menu des scripts du gestionnaire de fichiers, pour exécuter/arrêter les scripts, modifier les fichiers et consulter les journaux via une barre d'outils flottante
* `Fonctionnalité` Le gestionnaire de fichiers permet de parcourir des archives, prévisualiser des fichiers Markdown/HTML, afficher des images, lire de l'audio/de la vidéo et ouvrir des livres électroniques via les plugins correspondants
* `Fonctionnalité` Le gestionnaire de fichiers permet d'afficher les informations et le manifeste des paquets d'installation comme APK/APKS/XAPK/AAB
* `Fonctionnalité` Le gestionnaire de fichiers permet de renommer par lots fichiers et dossiers via le plugin Batch Rename, avec aperçu des nouveaux noms, annulation et historique des renommages (accès: barre d'outils de sélection multiple/menu des dossiers/menu "Plus" du dialogue de renommage)
* `Fonctionnalité` Options "Exécuter avec AutoJs4" et "Exécuter avec AutoJs4 et comparer" dans le menu des scripts du gestionnaire de fichiers, pour exécuter des scripts avec le moteur AutoJs4 et comparer les résultats (nécessite le plugin AutoJs4 Runtime)
* `Fonctionnalité` L'éditeur de code prend en charge l'éditeur Ace via le plugin Ace Editor, avec complétion de code, indications de paramètres, documentation au survol, diagnostics et panneau de raccourcis, le moteur de l'éditeur se choisissant dans les paramètres
* `Fonctionnalité` L'éditeur de code permet de prévisualiser la mise en page des scripts en mode ui dans l'éditeur, et toucher un widget dans l'aperçu mène au code source correspondant (accès: interrupteur "Aperçu" de la barre d'outils)
* `Fonctionnalité` Panneau de journaux inférieur dans l'éditeur de code, avec démarrage/arrêt des scripts et accès au code source des cadres de pile (by [M17764017422](https://github.com/M17764017422)) _[`pr #502`](https://github.com/SuperMonster003/AutoJs6/pull/502)_
* `Fonctionnalité` L'éditeur de code prend en charge une page de paramètres dédiée, le mode plein écran immersif et la conversion d'encodage des fichiers, avec une barre d'informations affichant la position du curseur et l'encodage
* `Fonctionnalité` L'analyse de mise en page ajoute une barre de recherche et "Copier comme sélecteur", permet d'enregistrer les arbres de noeuds pour une analyse hors ligne, et "Générer le code" prend en charge davantage de modes d'attente, d'actions et le style Flow
* `Fonctionnalité` Les couleurs du thème prennent en charge des bibliothèques de couleurs personnalisées, qui peuvent être créées, clonées, importées/exportées et modifiées
* `Fonctionnalité` Bibliothèques de couleurs intelligentes, pour changer automatiquement la couleur du thème selon des états comme le mode nuit, le moment de la journée, le lever/coucher du soleil et le niveau de batterie, avec des préréglages intégrés comme "Suivre le fond d'écran"
* `Fonctionnalité` L'historique des versions prend en charge les aperçus, la comparaison des différences, les instantanés manuels et l'épinglage de versions, et la corbeille prend en charge la restauration par lots et l'aperçu du contenu, les deux avec des politiques de conservation configurables
* `Fonctionnalité` Tâches planifiées mensuelles/annuelles/avec compte à rebours et conditions de fin de répétition _[`issue #294`](https://github.com/SuperMonster003/AutoJs6/issues/294)_ _[`issue #537`](https://github.com/SuperMonster003/AutoJs6/issues/537)_
* `Fonctionnalité` Les dossiers de projet permettent de créer des tâches planifiées et des tâches de diffusion, et les tâches de diffusion ajoutent le type "À l'arrivée d'un e-mail" (nécessite le plugin 3-Stamp Mail)
* `Fonctionnalité` Outil "Prélever une couleur à l'écran" dans le tiroir d'accueil (nécessite le plugin 3-Color Picker)
* `Fonctionnalité` Page "Diagnostic mémoire" dans les options pour les développeurs, pour afficher l'utilisation de la mémoire et les scripts terminés mais non récupérés, avec export de vidages de tas hprof (accès: Options pour les développeurs > Diagnostic mémoire)
* `Fonctionnalité` Les options pour les développeurs permettent d'afficher les enregistrements de fin de processus (Android 11+), avec un interrupteur "Autoriser les scripts Node.js à utiliser Inspector" pour déboguer les scripts Node.js avec des points d'arrêt
* `Fonctionnalité` Page de gestion des modèles de génération de code, avec import local, téléchargement à la demande, gestion de plusieurs versions et mise à jour des modèles officiels (accès: Paramètres > Service d'accessibilité > Modèles de génération de code)
* `Fonctionnalité` Les applications empaquetées prennent en charge les projets et scripts Node.js, qui nécessitent le plugin Node.js Runtime à l'exécution
* `Fonctionnalité` Les applications empaquetées prennent en charge la compilation des projets TypeScript à la construction, avec chiffrement facultatif du résultat compilé
* `Fonctionnalité` La configuration des applications empaquetées permet d'afficher ou masquer les journaux et de définir les raccourcis du lanceur _[`issue #550`](https://github.com/SuperMonster003/AutoJs6/issues/550)_
* `Fonctionnalité` Connexion au plugin VSCode par code QR, confirmation d'appariement et découverte sur le réseau local (nécessite le plugin VSCode 1.1.0+)
* `Fonctionnalité` Gestion de fichiers à distance et exécution de scripts sur l'appareil depuis le plugin VSCode (nécessite le plugin VSCode 1.1.0+)
* `Fonctionnalité` Gestionnaire de connexions pour les modes client et serveur, avec reconnexion automatique après une déconnexion inattendue en mode client
* `Correction` La mémoire n'était pas libérée après la fin des scripts ou la fermeture de certaines pages, et son utilisation augmentait à chaque exécution (par exemple pour les scripts utilisant threads.start, des minuteurs, WebSocket, des widgets webview ou runtime.loadDex) _[`issue #548`](https://github.com/SuperMonster003/AutoJs6/issues/548)_
* `Correction` AutoJs6 et les applications empaquetées plantaient au démarrage, ou ne pouvaient pas ouvrir des données comme l'historique des versions et la corbeille, en présence de données écrites par une version plus récente (par exemple après l'installation d'une version antérieure)
* `Correction` Sous Android 14+, la demande d'autorisation de capture d'écran pouvait faire planter l'application à cause d'un échec de démarrage du service au premier plan _[`issue #516`](https://github.com/SuperMonster003/AutoJs6/issues/516)_
* `Correction` images.captureScreen levait une SecurityException sous Android 14+ après une rotation de l'écran ou lorsque l'image restait figée
* `Correction` Des appels OCR répétés depuis plusieurs threads ou fichiers pouvaient demander plusieurs fois l'autorisation de capture d'écran _[`issue #551`](https://github.com/SuperMonster003/AutoJs6/issues/551)_
* `Correction` Le service du plugin Paddle OCR ne se rétablissait pas après une déconnexion et ne se réveillait pas automatiquement lorsqu'il n'était pas en cours d'exécution _[`issue #515`](https://github.com/SuperMonster003/AutoJs6/issues/515)_ _[`issue #525`](https://github.com/SuperMonster003/AutoJs6/issues/525)_ _[`issue #517`](https://github.com/SuperMonster003/AutoJs6/issues/517)_
* `Correction` Sur certains systèmes (comme ColorOS), les plugins qui n'étaient pas en cours d'exécution ne pouvaient pas être connectés et devaient être activés manuellement dans le centre de plugins
* `Correction` Les applications empaquetées pouvaient planter en utilisant successivement Paddle OCR et Rapid OCR, et l'OCR était indisponible lorsque plusieurs versions du plugin Paddle OCR étaient sélectionnées
* `Correction` Les méthodes app.isInstalled/kill et similaires ne traitaient pas correctement les paramètres de nom de package _[`issue #495`](https://github.com/SuperMonster003/AutoJs6/issues/495)_
* `Correction` Le résultat de sélection multiple de dialogs.multiChoice était converti à tort en chaîne _[`issue #518`](https://github.com/SuperMonster003/AutoJs6/issues/518)_
* `Correction` Les déclarations const dans le corps d'une boucle n'étaient pas réaffectées à chaque itération (par exemple, `const item = list[i]` dans une boucle for/while gardait toujours la première valeur)
* `Correction` Comportements incorrects des portées, de la conversion des arguments et de certaines méthodes intégrées (comme Object.fromEntries et Object.defineProperty) du moteur Rhino _[`Rhino #2518`](https://github.com/mozilla/rhino/issues/2518)_
* `Correction` Les expressions régulières utilisant des échappements de propriétés Unicode levaient des exceptions sous Android 7.x
* `Correction` runtime.loadJar ne pouvait pas charger les fichiers class compilés par des versions plus récentes de Java, et runtime.loadDex/loadJar pouvaient échouer sous Android 7.x
* `Correction` await dans les coroutines ne levait pas d'erreur en cas de rejet, les scripts étaient arrêtés lors d'une nouvelle suspension après reprise, et la méthode wait de Promise bloquait indéfiniment le thread du script
* `Correction` L'appel des méthodes liées à shell pouvait se figer sur les appareils sans accès Root
* `Correction` L'application pouvait planter lorsqu'un dialogue de script se fermait à la fin de son thread, ou lorsqu'un script était arrêté pendant qu'un thread enfant traitait encore des images
* `Correction` Les scripts ne se terminaient parfois pas automatiquement après la fin de leurs threads enfants ou minuteurs, et des erreurs survenaient parfois à l'arrêt de scripts avec des minuteurs setInterval
* `Correction` ui.run, threads.disposable, les dialogues bloquants, les gestes et méthodes similaires retournaient parfois trop tôt ou bloquaient indéfiniment en attendant les résultats d'autres threads
* `Correction` Les réglages de position et de taille de la console flottante dépendaient de l'ordre des appels, et le glissement de sa barre de titre pouvait cesser de fonctionner
* `Correction` console.log et méthodes similaires affichaient les chaînes contenues dans les objets ou tableaux sans apostrophes, contrairement au format d'Auto.js 4
* `Correction` L'option insecure des requêtes http pouvait faire ignorer la validation des certificats aux requêtes suivantes, et la configuration de sécurité réseau pouvait bloquer de manière inattendue les requêtes HTTP des versions publiées
* `Correction` La lecture du corps de la réponse dans les rappels then des Promise renvoyées par http.getAsync et méthodes similaires levait une NetworkOnMainThreadException
* `Correction` Le sélecteur de fichiers des widgets WebView en mode UI ne pouvait pas s'ouvrir
* `Correction` Les expressions des modèles d'éléments des widgets list/grid en mode UI ne pouvaient pas accéder à l'élément courant, laissant les éléments de la liste vides
* `Correction` Des attributs comme l'alignement RelativeLayout, paddingHorizontal/paddingVertical et scrollbars étaient sans effet ou faisaient échouer le chargement de la mise en page, et les scripts UI pouvaient se fermer de manière inattendue en écran partagé
* `Correction` Les arguments d'expression régulière des sélecteurs, les sélecteurs contains et les limites du nombre de résultats fonctionnaient mal, et les exceptions levées par les méthodes de sélecteur globales ne pouvaient pas être interceptées avec try/catch
* `Correction` UiObject#child/parent et méthodes similaires pouvaient entrer en récursion infinie, UiObject#clickBounds pouvait terminer de manière inattendue la boucle d'événements du script, et la recherche de widgets pouvait attendre indéfiniment avec findOnUiThread activé
* `Correction` Après le redémarrage du service d'accessibilité, les requêtes de sélecteur renvoyaient des résultats vides et les rappels d'événements cessaient de fonctionner, et l'état ainsi que le démarrage/l'arrêt du service ne correspondaient pas à l'interrupteur du tiroir d'accueil
* `Correction` Le service d'accessibilité pouvait être interrompu de manière inattendue lors d'opérations consécutives comme back _[`issue #527`](https://github.com/SuperMonster003/AutoJs6/issues/527)_
* `Correction` Les actions globales d'automator pouvaient lever une NullPointerException au premier appel, et les coordonnées verticales des gestes étaient mal mises à l'échelle
* `Correction` L'observateur de notifications signalait les notifications système comme des toasts et manquait des événements de notification
* `Correction` currentPackage/currentActivity pouvaient renvoyer le paquet et l'Activity d'une fenêtre déjà fermée (comme l'interface système ou le lanceur) (by [DeanTMaxim](https://github.com/DeanTMaxim)) _[`issue #570`](https://github.com/SuperMonster003/AutoJs6/issues/570)_ _[`pr #571`](https://github.com/SuperMonster003/AutoJs6/pull/571)_
* `Correction` Certaines méthodes de images pouvaient recycler les images trop tôt, provoquer des fuites de mémoire native ou faire planter l'application avec des arguments non valides
* `Correction` Résultats de correspondance, précision des coordonnées et tri incorrects de images.findImage/matchTemplate/matchFeatures, et résultats erronés de images.invert/clip et méthodes similaires
* `Correction` L'algorithme hs de colors.isSimilar/images.detectColor renvoyait des résultats erronés, et colors.rgb/rgba ne traitaient pas correctement les composantes décimales ou en pourcentage
* `Correction` L'exécution de scripts via des URI externes, en arrière-plan ou depuis Tasker perdait le chemin ou l'extension d'origine, ou échouait _[`issue #545`](https://github.com/SuperMonster003/AutoJs6/issues/545)_ _[`issue #501`](https://github.com/SuperMonster003/AutoJs6/issues/501)_
* `Correction` Les scripts lancés par des intents avec des chemins /sdcard étaient introuvables sur les appareils sans lien /sdcard (comme Fire OS) (by [djbclark](https://github.com/djbclark)) _[`pr #558`](https://github.com/SuperMonster003/AutoJs6/pull/558)_
* `Correction` Les fichiers auto lancés depuis le gestionnaire de fichiers, les tâches planifiées ou des intents externes étaient exécutés comme des scripts JavaScript
* `Correction` Les projets de script ne s'exécutaient pas depuis l'entrée indiquée dans project.json, et les scripts avec BOM n'étaient pas lus avec leur encodage réel
* `Correction` L'importation depuis des URI externes pouvait écrire hors du dossier cible ou écraser des fichiers de même nom à cause d'un traitement incorrect des noms de fichiers
* `Correction` Le gestionnaire de fichiers affichait les échecs de lecture comme des dossiers vides, clignotait ou réinitialisait la position de défilement au retour sur une page, et laissait des éléments surlignés en gris
* `Correction` La restauration depuis l'historique des versions ou la corbeille pouvait perdre le contenu existant, l'historique des versions ne suivait pas les fichiers déplacés, et les deux étaient inaccessibles dans les environnements multi-utilisateurs
* `Correction` L'éditeur de code pouvait perdre le curseur, la sélection ou le contenu non enregistré après la recréation de la page, et le clavier virtuel masquait la zone de contenu
* `Correction` Les contrôles du tiroir d'accueil étaient tronqués sur les écrans étroits, et l'application pouvait planter à la fermeture de l'accueil ou lors de touchers à plusieurs doigts
* `Correction` Une valeur enregistrée non valide de "Garder l'écran allumé lorsqu'il est au premier plan" dans le tiroir d'accueil pouvait faire planter l'accueil (by [djbclark](https://github.com/djbclark)) _[`pr #557`](https://github.com/SuperMonster003/AutoJs6/pull/557)_
* `Correction` Nom de paquet et informations d'Activity incorrects pour l'application récente dans le menu du bouton flottant _[`issue #529`](https://github.com/SuperMonster003/AutoJs6/issues/529)_
* `Correction` Le dialogue "Exécuter un script" du bouton flottant pouvait ne pas être restauré après réduction (correction expérimentale) _[`issue #500`](https://github.com/SuperMonster003/AutoJs6/issues/500)_
* `Correction` Lors de l'actualisation, le centre de plugins pouvait perdre des plugins installés, afficher une liste vide ou installer une mauvaise variante (comme choisir des paquets x86_64 sur des appareils x86)
* `Correction` Les plugins ne pouvaient pas être activés après une autorisation ou un échec temporaire de connexion, et le plugin Offline Docs ne pouvait plus être réactivé après sa désactivation
* `Correction` Les fonctions liées à Shizuku signalaient que le service Shizuku était indisponible lors de la première utilisation après la mise à jour d'AutoJs6
* `Correction` Les commandes lancées via Shizuku (comme l'écoute des touches de volume) continuaient de s'exécuter en arrière-plan et s'accumulaient après l'arrêt forcé d'AutoJs6 _[`issue #474`](https://github.com/SuperMonster003/AutoJs6/issues/474)_
* `Correction` RootAutomator ne pouvait pas être créé avec le seul accès Shizuku, et le processus d'écoute des événements d'entrée ne se terminait pas à la fin de l'enregistrement d'un script
* `Correction` L'interrupteur "Contrôler l'exécution des scripts avec la touche 'Volume +'" des paramètres nécessitait de redémarrer l'application pour prendre effet
* `Correction` L'annulation de l'empaquetage d'un APK signalait un échec de construction, et la vérification du certificat de signature ainsi que la détection des signatures sous Android 9-11 fonctionnaient mal
* `Correction` Les applications empaquetées sans composants d'exécution pouvaient planter faute de bibliothèques natives shell, et les scripts UI empaquetés affichaient parfois une page blanche puis se fermaient au démarrage
* `Correction` La confirmation de l'installation ne pouvait pas être poursuivie lors de l'installation d'APK en arrière-plan
* `Correction` Les fichiers supprimés restaient sur l'appareil lors de l'enregistrement de projets depuis le plugin VSCode _[`vscode-ext issue #29`](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension/issues/29)_
* `Correction` Le traitement des journaux pouvait épuiser la mémoire à la réception d'une archive de projet par le plugin VSCode _[`issue #523`](https://github.com/SuperMonster003/AutoJs6/issues/523)_
* `Correction` Des connexions obsolètes du plugin VSCode bloquaient l'envoi des journaux, de sorte que les nouvelles connexions ne recevaient pas les journaux _[`issue #385`](https://github.com/SuperMonster003/AutoJs6/issues/385)_
* `Correction` La recherche de mises à jour ne choisissait pas les paquets d'installation selon la priorité des ABI de l'appareil
* `Correction` Conversion incorrecte des coordonnées d'écran (cXy/cYx/setScaleBases), et device.width/height inversés sur les appareils dont l'orientation naturelle est en paysage
* `Correction` Les wake locks de device.keepAwake/keepScreenOn/keepScreenDim sans délai d'expiration n'étaient pas libérés à la fin des scripts
* `Correction` Les chemins des dépendances de modules, du SDK et des modèles d'empaquetage étaient mal résolus lors de la construction du projet avec IntelliJ IDEA/Gradle
* `Amélioration` Initialisation différée des composants non essentiels pour accélérer le démarrage de l'application
* `Amélioration` Les dialogues d'autorisation ne s'ouvrent plus automatiquement au démarrage; l'absence d'autorisation de gestion de tous les fichiers est signalée sur l'accueil avec accès direct à son octroi
* `Amélioration` Adaptation de l'application et des applications empaquetées à Android 17 et aux appareils à pages mémoire de 16 KB
* `Amélioration` Allègement des dépendances, des ressources linguistiques et des ressources d'images du paquet d'installation pour réduire sa taille
* `Amélioration` Meilleur affichage multilingue de l'interface, des messages d'exception et des messages d'erreur du moteur
* `Amélioration` La recherche de mises à jour obtient les informations de version et de paquet d'installation via l'API REST de GitHub
* `Amélioration` L'application intègre l'historique des versions en chinois simplifié et en anglais; les autres langues sont récupérées en ligne et mises en cache
* `Amélioration` Documentation hors ligne du projet transformée en plugin (Offline Docs), installable et mise à jour indépendamment
* `Amélioration` Modèle d'empaquetage transformé en plugin (APK Builder Template), avec vérification de la compatibilité du modèle lors de l'empaquetage
* `Amélioration` Fonctions ML Kit OCR/ML Kit Barcode/Rapid OCR/OpenCV/Image Quantization déplacées vers des plugins
* `Amélioration` Fonctions OpenCC/Pinyin/Pinyin4j/MediaInfo déplacées vers des plugins
* `Amélioration` L'installation des APK utilise désormais le dialogue d'installation du plugin 3-Setup Installer, avec repli sur l'installateur système si le plugin est indisponible; les conteneurs d'APK fractionnés comme APKS/XAPK nécessitent le plugin
* `Amélioration` Amélioration de l'installation et des mises à jour en ligne, du choix des variantes, du tri, des paramètres des plugins et de l'historique des versions dans le centre de plugins, avec un chargement et une actualisation de la liste plus fluides
* `Amélioration` Les plugins officiels sont activés par défaut après installation et suivent la couleur du thème, le mode nuit et la langue d'AutoJs6
* `Amélioration` Le centre de plugins épingle temporairement en haut les plugins nouvellement installés et les marque "Nouvellement installé" ou "Échec de l'activation"
* `Amélioration` Le menu du bouton flottant de l'onglet Plugins de l'accueil affiche d'abord l'assistant d'installation et les bibliothèques de plugins, et un appui long sur le bouton flottant ouvre le centre de plugins
* `Amélioration` Synchronisation du moteur Rhino avec l'amont, avec de nouvelles fonctionnalités comme new.target et la conversion Base64/Hex de Uint8Array, un démarrage des scripts plus rapide et une meilleure compatibilité
* `Amélioration` La déstructuration, la décomposition, le chaînage optionnel, Proxy/Reflect, BigInt et les déclarations de fonctions de bloc du moteur Rhino suivent désormais la spécification ECMAScript
* `Amélioration` La Promise globale est désormais l'implémentation intégrée de Rhino, avec les nouvelles méthodes Promise.any/withResolvers/try, et les rejets non gérés sont signalés comme erreurs dans la console
* `Amélioration` Suppression des copies intégrées des classes de compatibilité com.stardust; les noms de classes référencés avec le préfixe com.stardust correspondent désormais aux implémentations AutoJs6 de même nom (voir Documentation du projet > [Environnement AutoJs4](https://supermonster003.github.io/AutoJs6-Documentation/#/autojs4Runtime))
* `Amélioration` La journalisation dans des fichiers utilise désormais une implémentation intégrée, conservant les options documentées et les formats PatternLayout courants; les autres API Log4j ne sont plus disponibles
* `Amélioration` ocr choisit par défaut automatiquement les moteurs installés dans l'ordre ML Kit/Paddle/Rapid, et le moteur Paddle permet de choisir les plugins par langue (profile) ainsi que l'option useCls de classification de l'orientation du texte
* `Amélioration` Les modules pinyin/pinyin4j/opencc prennent en charge les dictionnaires de prononciation personnalisés, plusieurs systèmes de romanisation, la conversion par lots et la conversion en chaîne
* `Amélioration` images.matchTemplate/matchFeatures et méthodes associées prennent en charge davantage d'arguments, et la recherche de couleurs multipoints, la correspondance de modèles et la correspondance de caractéristiques sont plus rapides et plus précises
* `Amélioration` images.captureScreen actualise les images à temps lorsque l'écran est figé, et images.requestScreenCapture ne demande que le partage de l'écran entier, afin que les captures correspondent aux coordonnées de l'écran sous Android 14+
* `Amélioration` runtime.loadJar prend en charge le chargement de fichiers JAR via le plugin DEX Compiler (expérimental, désactivé par défaut)
* `Amélioration` La méthode KeyCode améliore la compatibilité des arguments et permet d'envoyer des codes de touche avec l'accès Shizuku _[`issue #492`](https://github.com/SuperMonster003/AutoJs6/issues/492)_
* `Amélioration` La fonction shell prend en charge l'option adb, pour exécuter des commandes via Shizuku (compatible avec Auto.js Pro)
* `Amélioration` Le service d'accessibilité peut être activé automatiquement via Shizuku
* `Amélioration` device.getAndroidId prend en charge l'argument useSystemId, pour obtenir la valeur système via Shizuku/Root sous Android 8.0+
* `Amélioration` Rétablissement des méthodes console.rawInput/input, pour lire du texte ou évaluer des expressions via la barre de saisie de la console
* `Amélioration` Menu d'actions unifié de la console flottante, pour redimensionner et configurer l'heure, la coloration, la taille de police et l'opacité
* `Amélioration` media.playMusic prend en charge la lecture au premier plan, le focus audio et les commandes dans la barre de notifications
* `Amélioration` Les attributs qui ne peuvent pas être appliqués dans les mises en page XML Android natives sont désormais ignorés avec un avertissement dans la console au lieu de faire échouer toute la mise en page
* `Amélioration` Unification des couleurs du thème et de la disposition des menus de l'éditeur de code, affichage plus rapide à l'ouverture des fichiers, et le bouton d'exécution devient un bouton d'arrêt après le lancement d'un script
* `Amélioration` Unification de l'aperçu des fichiers et des entrées d'actions des plugins dans le gestionnaire de fichiers, avec conservation de la position de défilement lors de l'actualisation de la liste
* `Amélioration` L'historique des versions évite les instantanés en double, et la restauration depuis la corbeille vers un nouveau chemin déplace aussi l'historique des versions
* `Amélioration` La vue hiérarchique de l'analyse de mise en page prend en charge les résumés d'attributs, la mise en évidence du parent et la sélection des widgets parents niveau par niveau
* `Amélioration` Le groupe "Se connecter à l'ordinateur" du tiroir d'accueil est renommé "Connexion à distance"
* `Amélioration` Le bouton flottant et les fenêtres associées suivent la langue et le mode nuit de l'application
* `Amélioration` Les arrière-plans de fenêtre clair et sombre de la bibliothèque de couleurs par défaut sont fusionnés en un seul élément "Couleur d'arrière-plan", avec suivi ou inversion automatiques au choix, en conservant le choix fait avant la mise à niveau
* `Amélioration` Détection de battements de coeur et vérification de la longueur des données pour les connexions du plugin VSCode _[`issue #333`](https://github.com/SuperMonster003/AutoJs6/issues/333)_ _[`issue #523`](https://github.com/SuperMonster003/AutoJs6/issues/523)_
* `Amélioration` Les fichiers enregistrés depuis le plugin VSCode peuvent conserver leur arborescence relative dans le répertoire de travail _[`vscode-ext issue #37`](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension/issues/37)_
* `Amélioration` Ajout d'exemples de code pour 3-Block Compose, la voix, les flux d'automatisation, l'interaction avec la console et les opérations sur les livres électroniques
* `Amélioration` Les constructions Gradle déterminent dynamiquement les versions compatibles de Kotlin/KSP/AGP/R8, et les données de compatibilité des plateformes sont déplacées vers le projet AutoJs6-Gradle-Platform-Versions
* `Amélioration` Certaines dépendances ou versions de bibliothèques locales ont été ajustées _[`CHANGELOG.md`](https://github.com/SuperMonster003/AutoJs6/blob/master/app/src/main/assets-app/doc/CHANGELOG.md#v680)_

# v6.7.0

###### 2026/03/14

* `Fonctionnalité` Fonction Centre des plugins, prenant en charge l'installation/la desinstallation/la mise a jour des plugins et autres operations (entree: bouton du tiroir d'accueil/onglet d'accueil)
* `Fonctionnalité` Les raccourcis du lanceur dans la page Parametres ajoutent l'option "Plugins", pour acceder a la page Centre des plugins via un raccourci
* `Fonctionnalité` Fonction Historique des versions, prenant en charge l'affichage/la restauration des versions historiques des fichiers modifiables (entree: bouton du tiroir d'accueil/menu du gestionnaire de fichiers/menu de l'editeur de code)
* `Fonctionnalité` Menu "Clavier multifonction" > "Réglages des symboles" dans l'éditeur de code, pour modifier les symboles et les créer/importer/exporter par niveau de configuration
* `Fonctionnalité` Fonction Corbeille, prenant en charge l'affichage/la restauration des fichiers/dossiers supprimes (entree: bouton du tiroir d'accueil)
* `Fonctionnalité` Plugin Paddle OCR (PP-OCRv5), pour la reconnaissance optique de caracteres
* `Fonctionnalité` Module cvt, pour la conversion d'unites de donnees (voir Documentation du projet > [Conversion d'unites](https://supermonster003.github.io/AutoJs6-Documentation/#/cvt))
* `Fonctionnalité` Methode cvt.bytes, pour la conversion d'unites des donnees d'octets (voir Documentation du projet > [Conversion d'unites](https://supermonster003.github.io/AutoJs6-Documentation/#/cvt))
* `Fonctionnalité` Module fmt, pour le formatage des donnees (voir Documentation du projet > [Formatage](https://supermonster003.github.io/AutoJs6-Documentation/#/fmt))
* `Fonctionnalité` Methode fmt.bytes, pour le formatage des donnees d'octets (voir Documentation du projet > [Formatage](https://supermonster003.github.io/AutoJs6-Documentation/#/fmt))
* `Fonctionnalité` Module zip, pour les operations de compression et de decompression de fichiers (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (voir Documentation du projet > [Zip](https://supermonster003.github.io/AutoJs6-Documentation/#/zip))
* `Fonctionnalité` Module mediainfo, pour afficher les informations detaillees des fichiers medias (voir Documentation du projet > [Informations media](https://supermonster003.github.io/AutoJs6-Documentation/#/mediainfo))
* `Fonctionnalité` Methode s13n.bytes, pour la standardisation des donnees d'octets (voir Documentation du projet > [Standardisation](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `Fonctionnalité` Methode app.isDualInstalled, pour detecter si une application duale est installee (necessite les permissions Shizuku ou Root) _[`issue #450`](https://github.com/SuperMonster003/AutoJs6/issues/450)_
* `Fonctionnalité` Methode device.getSharedDeviceId, pour obtenir un identifiant d'appareil partage unifie entre applications _[`issue #455`](https://github.com/SuperMonster003/AutoJs6/issues/455)_
* `Fonctionnalité` Methode device.setPointerLocation et autres methodes de la serie Toggleable, pour definir ou obtenir l'option systeme de position du pointeur _[`issue #381`](https://github.com/SuperMonster003/AutoJs6/issues/381)_
* `Fonctionnalité` La methode dialogs.build prend en charge les parametres d'option textAllCaps/(positive/negative/neutral)TextAllCaps, pour controler si le texte des boutons est entierement en majuscules
* `Fonctionnalité` Methode images.loadAsync, pour recuperer de maniere asynchrone des ressources d'image reseau _[`issue #327`](https://github.com/SuperMonster003/AutoJs6/issues/327)_
* `Fonctionnalité` Methode ui.getNavigationBarHeight/propriete navigationBarHeight (getter), pour obtenir la hauteur de la barre de navigation _[`issue #456`](https://github.com/SuperMonster003/AutoJs6/issues/456)_
* `Fonctionnalité` Méthodes ui.getVisible(Status/Navigation)BarHeight/propriétés visible(Status/Navigation)BarHeight (getter), pour obtenir la hauteur visible des barres d'état ou de navigation _[`issue #456`](https://github.com/SuperMonster003/AutoJs6/issues/456)_
* `Fonctionnalité` Méthodes http.put/del(ete)/head, pour envoyer différents types de requêtes HTTP
* `Fonctionnalité` Methodes telles que http.getAsync/postAsync/requestAsync, pour envoyer des requetes reseau de maniere asynchrone _[`issue #423`](https://github.com/SuperMonster003/AutoJs6/issues/423)_
* `Fonctionnalité` L'objet body obtenu via les methodes de requete du module http ajoute des methodes telles que stream/saveToFile/close _[`issue #452`](https://github.com/SuperMonster003/AutoJs6/issues/452)_
* `Fonctionnalité` Les methodes de requete du module http prennent en charge des parametres d'option de controle du cache (cacheBody/bodyCacheThresholdBytes)
* `Fonctionnalité` Les methodes de requete du module http prennent en charge des parametres d'option non securises (isInsecure/insecure), pour ignorer les exceptions liees aux certificats _[`issue #417`](https://github.com/SuperMonster003/AutoJs6/issues/417)_
* `Fonctionnalité` Les methodes de requete du module http prennent en charge l'option options.client, pour configurer OkHttpClient.Builder (comme followRedirects, etc.) _[`issue #454`](https://github.com/SuperMonster003/AutoJs6/issues/454)_
* `Fonctionnalité` Propriete auto.state (getter) et propriete shizuku.state (getter), pour obtenir l'etat du service d'accessibilite et du service Shizuku
* `Fonctionnalité` Methode UiObject#isShifted, pour detecter les changements de position des controles _[`issue #469`](https://github.com/SuperMonster003/AutoJs6/issues/469)_
* `Fonctionnalité` Methode UiObject#snapshot, pour capturer l'etat actuel d'un controle _[`issue #469`](https://github.com/SuperMonster003/AutoJs6/issues/469)_
* `Fonctionnalité` Les selecteurs de la serie equivalente (UiSelector#id/text/...) et de la serie contient (UiSelector#xxxContains) prennent en charge les parametres d'expression reguliere
* `Fonctionnalité` Les parametres d'expression reguliere des selecteurs prennent en charge les drapeaux (i, m, s, u)
* `Fonctionnalité` Methodes runtime.(set/is)JavaPrimitiveWrap, pour definir ou obtenir la strategie d'encapsulation des types primitifs Java _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `Fonctionnalité` Méthodes autojs.restart/exit, pour redémarrer ou quitter AutoJs6, avec exécution possible d'un scriptdésigné après redémarrage _[`issue #460`](https://github.com/SuperMonster003/AutoJs6/issues/460)_
* `Fonctionnalité` Methode engines.myEngine().getStartTime(), pour obtenir l'horodatage de demarrage du moteur de script _[`issue #449`](https://github.com/SuperMonster003/AutoJs6/issues/449)_
* `Fonctionnalité` Methode globale crash, pour tester la page de rapport de plantage
* `Fonctionnalité` Methode globale structuredClone, pour effectuer une copie profonde d'objets JavaScript (voir [MDN](https://developer.mozilla.org/zh-CN/docs/Web/API/Window/structuredClone))
* `Fonctionnalité` Les expressions regulieres prennent en charge la syntaxe de lookbehind _[`issue #464`](https://github.com/SuperMonster003/AutoJs6/issues/464)_
* `Fonctionnalité` Le gestionnaire de fichiers ajoute les elements de menu "Deplacer vers" et "Copier vers", avec prise en charge de l'abandon d'operation et de l'affichage de l'etat de progression
* `Fonctionnalité` Le tiroir d'accueil ajoute l'outil "Position du pointeur"
* `Fonctionnalité` Le tiroir d'accueil ajoute l'interrupteur "Acces a tous les fichiers"
* `Fonctionnalité` Option "Afficher des interfaces en arrière-plan" dans le tiroir d'accueil (appareils Xiaomi/Vivo)
* `Fonctionnalité` La page Parametres ajoute l'option "Encapsulation des types primitifs Java" _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `Fonctionnalité` La page Parametres ajoute l'option "Moteur de planification des taches", avec prise en charge de AlarmManager/WorkManager/JobScheduler _[`issue #457`](https://github.com/SuperMonster003/AutoJs6/issues/457)_ _[`issue #434`](https://github.com/SuperMonster003/AutoJs6/issues/434)_ _[`issue #449`](https://github.com/SuperMonster003/AutoJs6/issues/449)_ _[`issue #388`](https://github.com/SuperMonster003/AutoJs6/issues/388)_ _[`issue #378`](https://github.com/SuperMonster003/AutoJs6/issues/378)_ _[`issue #163`](https://github.com/SuperMonster003/AutoJs6/issues/163)_ _[`issue #53`](https://github.com/SuperMonster003/AutoJs6/issues/53)_ _[`issue #21`](https://github.com/SuperMonster003/AutoJs6/issues/21)_
* `Fonctionnalité` La page Parametres ajoute l'option "Icone du lanceur d'application", avec prise en charge des icones adaptatives/icones a fond transparent _[`issue #405`](https://github.com/SuperMonster003/AutoJs6/issues/405)_
* `Fonctionnalité` Option "Stratégie de redémarrage" dans les paramètres, pour choisir si le bouton du tiroir d'accueil utilise le redémarrage rapide
* `Fonctionnalité` La page Parametres ajoute l'option "Delai de demande de permission de capture d'ecran", pour eviter que la fenetre de demande de permission masque l'ecran
* `Fonctionnalité` Les applications empaquetees prennent en charge le demarrage automatique au boot et ajoutent un interrupteur sur la page de configuration
* `Fonctionnalité` Les applications empaquetees prennent en charge les raccourcis d'application (page des journaux/page des parametres)
* `Fonctionnalité` La page de configuration de l'empaquetage ajoute des boutons annuler/retablir/enregistrer
* `Fonctionnalité` Création/modification/suppression/importation/exportation des configurations d'applications empaquetées _[`issue #483`](https://github.com/SuperMonster003/AutoJs6/issues/483)_
* `Fonctionnalité` Outil Scrapers (run-scrapers.mjs), pour actualiser automatiquement les données de construction Gradle ainsi que les données communes et modèles README
* `Fonctionnalité` Outil Gradle Wrapper switcher (gradle-wrapper-switcher), pour changer la version majeure locale de Gradle (comme Gradle 8.x et Gradle 9.x)
* `Correction` Erreur dans la restriction du nombre et des types de parametres de la methode notice _[`issue #462`](https://github.com/SuperMonster003/AutoJs6/issues/462)_
* `Correction` Probleme ou la propriete ui.R (getter) ne pouvait pas etre utilisee correctement
* `Correction` Probleme ou les exceptions generees dans les parametres de callback de la methode ui.post pouvaient echouer silencieusement
* `Correction` Probleme ou des methodes globales telles que isJavaClass/isJavaPackage etaient invalides
* `Correction` Probleme ou le parametre timeout de la methode timers.keepAlive ne fonctionnait pas
* `Correction` Probleme ou les methodes floaty.window/rawWindow ne pouvaient pas accepter de parametres de type chaine _[`issue #467`](https://github.com/SuperMonster003/AutoJs6/issues/467)_
* `Correction` Probleme ou floaty.rawWindow affichait certains controles de maniere anormale a cause du passage d'un contexte incorrect
* `Correction` Probleme ou la methode util.isString etait invalide
* `Correction` Probleme ou util.class[Name]/getClass[Name] pouvait renvoyer des resultats incorrects
* `Correction` Probleme ou util.java.array ne pouvait pas utiliser correctement des parametres de type tels que Boolean
* `Correction` Probleme ou l'objet renvoye par threads.disposable() pouvait etre encapsule de maniere inattendue lors de l'acces aux donnees _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `Correction` Probleme ou, lors de plusieurs appels a la methode console.build, les options de style de la fenetre flottante de journaux n'etaient pas correctement reinitialisees
* `Correction` Probleme ou les options (title/content)BackgroundColor de la methode console.build ecrasaient les options de transparence ou de teinte _[`issue #458`](https://github.com/SuperMonster003/AutoJs6/issues/458)_
* `Correction` En mode serveur, les opérations recréant l'Activity, notamment rotation d'écran et changement de langue, empêchaient la console VSCode d'afficher les journaux _[`issue #385`](https://github.com/SuperMonster003/AutoJs6/issues/385)_
* `Correction` Probleme ou des methodes comme console/toast pouvaient perdre les zeros finaux lors de l'affichage de valeurs Java Double
* `Correction` Probleme ou il etait impossible d'utiliser des methodes comme console/toast pour afficher le type de donnees BigInt
* `Correction` La méthode toast pouvait provoquer une fuite de mémoire en conservant une référence forte à une instance Toast
* `Correction` Probleme ou certains objets globaux pouvaient perdre des proprietes et methodes du prototype JavaScript
* `Correction` Probleme ou l'objet this pouvait pointer incorrectement lors de l'utilisation d'expressions JavaScript comme valeurs d'attributs en syntaxe XML
* `Correction` Probleme ou le parametre d'option linkify de la methode dialogs.build ne fonctionnait pas
* `Correction` Probleme ou la methode dialogs.build pouvait detruire les donnees d'origine du parametre objet
* `Correction` Calcul incorrect de la frequence d'images interne dans la methode setMaxFps du controle canvas
* `Correction` Calcul incorrect de la largeur lors de la concatenation verticale avec la methode images.concat
* `Correction` Probleme ou l'annulation de l'autorisation de la methode images.requestScreenCapture pouvait provoquer un plantage de l'application
* `Correction` Probleme ou les captures obtenues via la methode images.captureScreen pouvaient avoir une orientation incorrecte ou des bordures noires _[`issue #337`](https://github.com/SuperMonster003/AutoJs6/issues/337)_
* `Correction` Probleme ou la valeur 1 etait interpretee par erreur comme un pourcentage lors de l'utilisation de parametres de region dans certaines methodes de images
* `Correction` Probleme ou la fonction du marqueur oneShot echouait lorsqu'une exception survenait dans certaines methodes liees a images _[`issue #372`](https://github.com/SuperMonster003/AutoJs6/issues/372)_
* `Correction` Certaines méthodes images pouvaient provoquer des fuites de mémoire _[`issue #372`](https://github.com/SuperMonster003/AutoJs6/issues/372)_
* `Correction` Probleme ou images.save et la methode ImageWrapper#saveTo ne pouvaient pas ecrire correctement les fichiers lorsque le chemin fourni n'existait pas
* `Correction` Probleme ou la methode ImageWrapper#recycle ne recyclait pas correctement les ressources d'image
* `Correction` Probleme ou certaines methodes surchargees de ocr pouvaient ne pas fonctionner correctement
* `Correction` Probleme ou les resultats obtenus via la methode ocr.detect pouvaient ne pas correspondre a ocr.mode _[`issue #468`](https://github.com/SuperMonster003/AutoJs6/issues/468)_
* `Correction` Impossible d'initialiser correctement ML Kit OCR sur certains appareils (correction expérimentale) _[`issue #8`](https://github.com/SuperMonster003/AutoJs6/issues/8#issuecomment-3117061768)_
* `Correction` Probleme ou les evenements du service d'accessibilite enregistres avec auto.registerEvent pouvaient etre supprimes par erreur par d'autres scripts _[`issue #466`](https://github.com/SuperMonster003/AutoJs6/issues/466)_ _[`issue #343`](https://github.com/SuperMonster003/AutoJs6/issues/343#issuecomment-3263953918)_
* `Correction` Probleme ou la methode UiObject#child pouvait lancer ArrayIndexOutOfBoundsException sur Android 10 _[`issue #416`](https://github.com/SuperMonster003/AutoJs6/issues/416)_
* `Correction` Le contexte Rhino pouvait être incohérent lors des appels aux méthodes des modules intégrés
* `Correction` Probleme ou, apres la creation d'un grand nombre de fenetres flottantes dans un script, des fenetres residuelles pouvaient rester apres la sortie du script
* `Correction` Probleme ou les parametres de configuration de project.json n'etaient pas correctement analyses lors de l'execution d'un projet
* `Correction` Probleme ou le parametre excludedDirs de project.json pouvait provoquer un echec d'analyse du fichier de configuration lors de l'empaquetage d'un projet _[`issue #428`](https://github.com/SuperMonster003/AutoJs6/issues/428)_
* `Correction` Probleme ou les applications empaquetees ne pouvaient pas utiliser correctement les fonctions Paddle OCR et Rapid OCR
* `Correction` Probleme ou la valeur de la cle key dans le fichier de configuration project.json des applications empaquetees pouvait etre modifiee de maniere inattendue
* `Correction` Probleme ou l'icone des cases a cocher pouvait clignoter lors du defilement de la liste "Permissions requises" dans la page de configuration de l'empaquetage
* `Correction` Probleme ou la fonction d'empaquetage pouvait ne pas fonctionner correctement sur Android 7.x
* `Correction` Probleme ou les noms de cles d'origine pouvaient etre modifies lors de l'enregistrement du fichier de configuration d'un projet de script
* `Correction` Probleme ou de grands numeros de version de build ou d'heure de build dans le fichier de configuration d'un projet de script pouvaient provoquer un plantage de l'application
* `Correction` Probleme ou la recuperation ou la reconstruction frequente de ImageReader pouvait provoquer un plantage de l'application a cause de l'absence temporaire d'image disponible dans le tampon
* `Correction` Probleme ou l'observateur d'evenements d'entree InputEventObserver pouvait provoquer un ralentissement notable au demarrage de l'application
* `Correction` Probleme ou le processus de service utilisateur Shizuku ne se terminait pas correctement, provoquant une accumulation de processus _[`issue #474`](https://github.com/SuperMonster003/AutoJs6/issues/474)_
* `Correction` Probleme ou, dans la page Historique des versions, certains systemes affichaient des donnees statistiques incompletes en raison de differences de police
* `Correction` Probleme ou, sur certains appareils, les boutons fonctionnels du gestionnaire de fichiers ne declenchaient pas correctement les evenements de clic (correction tentative) _[`issue #465`](https://github.com/SuperMonster003/AutoJs6/issues/465)_
* `Correction` Probleme ou l'application pouvait planter lors de l'appui sur le bouton retour ou du changement d'onglet apres l'affichage des resultats de recherche du gestionnaire de fichiers
* `Correction` Probleme ou l'interface ne se rafraichissait pas automatiquement apres la suppression de dossiers de projet dans le gestionnaire de fichiers
* `Correction` Probleme ou les lignes vides de l'editeur de code affichaient des caracteres en forme de carre sur certains appareils (correction tentative)
* `Correction` Probleme ou le clavier virtuel pouvait masquer le contenu texte dans l'editeur de code
* `Correction` Probleme ou l'editeur de code autorisait encore la modification du contenu en mode lecture seule
* `Correction` Probleme ou toucher la zone du titre ou certains elements de menu en mode lecture seule provoquait un plantage de l'application dans l'editeur de code
* `Correction` Probleme ou le chargement de gros fichiers dans l'editeur de code pouvait provoquer un plantage de l'application (correction tentative)
* `Correction` Initialisation anormale de l'etat des boutons fonctionnels lorsque l'editeur de code ouvrait automatiquement un nouveau fichier
* `Correction` Probleme ou mettre l'application en arriere-plan pendant l'edition d'un fichier dans l'editeur de code pouvait provoquer un plantage
* `Correction` Probleme ou, sur Android 15+, le bouton fx de l'editeur de code n'affichait pas le panneau rapide des fonctions de module (correction tentative)
* `Correction` Probleme ou ErrorDialogActivity pouvait ne pas demarrer correctement ou disparaitre automatiquement apres un court instant _[`issue #479`](https://github.com/SuperMonster003/AutoJs6/issues/479)_ _[`issue #471`](https://github.com/SuperMonster003/AutoJs6/issues/471)_ _[`issue #414`](https://github.com/SuperMonster003/AutoJs6/issues/414)_ _[`issue #340`](https://github.com/SuperMonster003/AutoJs6/issues/340#issuecomment-2973485826)_
* `Correction` Types de parametres acceptes incorrects dans le constructeur Canvas _[`issue #402`](https://github.com/SuperMonster003/AutoJs6/issues/402)_
* `Correction` Probleme ou la fonction de copie des informations detaillees ne fonctionnait pas dans la page de rapport de plantage
* `Correction` Probleme ou la logique personnalisee du bouton retour cessait de fonctionner sur Android 16+, provoquant un comportement anormal du retour
* `Correction` Probleme ou l'application pouvait planter lorsque les elements de la liste du panneau des taches changeaient frequemment
* `Correction` Probleme ou la couleur du premier plan de la barre de navigation pouvait se comporter anormalement avec le mode nuit lors de l'utilisation de la navigation gestuelle "trois boutons"
* `Correction` Probleme ou la boite de dialogue d'informations de type de fichier APK pouvait ne pas obtenir le nom de l'application ni les informations SDK
* `Correction` Probleme ou, en mode client, une deconnexion suivie d'une reconnexion rapide apres une connexion pouvait provoquer un timeout de handshake et rendre la reconnexion difficile
* `Correction` Probleme ou, en mode client, des operations telles que la rotation de l'ecran ou le changement de langue, recreant l'Activity, faisaient toujours reconstruire la connexion par AutoJs6
* `Correction` Probleme ou, lors de la connexion au plugin VSCode de plusieurs manieres en meme temps, la quantite de journaux affiches pouvait etre multipliee
* `Correction` Probleme ou la generation de code dans la page d'analyse de disposition pouvait echouer avec les controles de collection (correction tentative) _[`issue #328`](https://github.com/SuperMonster003/AutoJs6/issues/328)_
* `Correction` Probleme ou l'interrupteur "Utiliser la touche 'Volume bas' pour controler l'enregistrement" ne fonctionnait pas dans la page Parametres _[`issue #480`](https://github.com/SuperMonster003/AutoJs6/issues/480)_
* `Correction` Probleme ou l'interrupteur "Afficher par-dessus les autres applications" sur les appareils Xiaomi pouvait ouvrir une mauvaise page de parametres
* `Correction` Les coordonnées du code produit par l'enregistrement de scripts pouvaient ne pas correspondre aux pixels réels de l'écran _[`issue #480`](https://github.com/SuperMonster003/AutoJs6/issues/480)_
* `Correction` Probleme ou la premiere action dans les fichiers de code generes par l'enregistrement de scripts (comme toucher ou glisser) etait toujours ignoree
* `Correction` Probleme ou l'execution d'operations sur des fichiers en arriere-plan depuis la boite de dialogue flottante "Executer le script" pouvait provoquer un plantage de l'application
* `Correction` Probleme ou l'etat du bouton flottant pouvait etre reinitialise lors du retour a la page d'accueil apres la fin du cycle de vie de l'Activity d'accueil
* `Correction` Probleme ou, apres l'abandon du telechargement de mise a jour, les paquets reseau continuaient quand meme a etre telecharges en arriere-plan (correction tentative)
* `Correction` Probleme ou la tache Rebuild Project ne pouvait pas se terminer correctement lorsque l'option isCleanup[Paddle/Rapid]Ocr etait activee dans les outils de build
* `Amélioration` Fonctionnalites liees a Paddle OCR (PP-OCRv3) pluginise _[`issue #334`](https://github.com/SuperMonster003/AutoJs6/issues/334)_ _[`issue #331`](https://github.com/SuperMonster003/AutoJs6/issues/331)_ _[`issue #325`](https://github.com/SuperMonster003/AutoJs6/issues/325)_
* `Amélioration` Compatibilite amelioree de la methode runtime.loadJar (by [LYS86](https://github.com/LYS86)) _[`pr #475`](https://github.com/SuperMonster003/AutoJs6/pull/475)_
* `Amélioration` Compatibilite amelioree dans une certaine mesure de la methode ui.getStatusBarHeight/propriete statusBarHeight (getter)
* `Amélioration` Les methodes comme console.log prennent en charge l'affichage d'informations detaillees lors de l'impression d'objets globaux (images, app, ocr, etc.)
* `Amélioration` Les méthodes de console tronquent les données volumineuses selon une limite afin de réduire le temps d'affichage
* `Amélioration` Le compte à rebours initial de la console flottante passe de 6 à 9 secondes
* `Amélioration` Utilisation de files et suppression des verrous dans la console flottante pour améliorer l'efficacité et la fiabilité de ses réglages
* `Amélioration` Les API de couleur du fond de la console flottante (opacité/teinte/couleur de base) suivent mieux les conventions Android _[`issue #458`](https://github.com/SuperMonster003/AutoJs6/issues/458)_
* `Amélioration` La methode dialogs.build prend en charge les parametres d'option natifs de MaterialDialog.Builder
* `Amélioration` La methode dialogs.build prend en charge la correspondance souple de chaines pour les parametres d'option animation/linkify
* `Amélioration` Stabilité et cohérence améliorées des données d'orientation et de dimensions obtenues par device.rotation/orientation/width/height
* `Amélioration` Efficacite d'execution et compatibilite ameliorees des methodes telles que app.launchDual/startDualActivity
* `Amélioration` android.graphics.Paint#setColor prend correctement en charge l'analyse des parametres de couleur tels que ColorInt/ColorHex/ColorName
* `Amélioration` Les messages d'exception des types d'arguments des methodes liees aux modules integres ajoutent des informations de resume de type
* `Amélioration` Les modules intégrés dayjs/cheerio/i18n utilisent un chargement global différé au lieu du mode d'exécution de scripts
* `Amélioration` Optimisation du moment de repli du menu lors du toucher des elements apres le deploiement du bouton flottant dans le gestionnaire de fichiers
* `Amélioration` Le gestionnaire de fichiers/le panneau des taches prennent en charge l'affichage des statistiques du nombre de fichiers/taches
* `Amélioration` Lorsque l'enregistrement echoue dans l'editeur de code, le fichier est automatiquement enregistre en brouillon et prend en charge Enregistrer sous comme nouveau fichier
* `Amélioration` Fluidite amelioree dans une certaine mesure lors du chargement de gros fichiers dans l'editeur de code
* `Amélioration` La fonction "Rechercher/Remplacer" de l'editeur de code prend en charge la persistance d'etat et l'affichage en temps reel du nombre de correspondances
* `Amélioration` Lorsque l'editeur de code invite a enregistrer, il s'assure desormais que l'enregistrement reussit avant de quitter afin de reduire le taux d'echec
* `Amélioration` L'etat du bouton Enregistrer de l'editeur de code correspond mieux a la logique subjective de l'utilisateur
* `Amélioration` L'editeur de code prend en charge l'appui long sur des touches telles que "-", "=", "(", "[", "{", "<"
* `Amélioration` La boite de dialogue du processus d'empaquetage ajoute un bouton "Interrompre"
* `Amélioration` Le mode d'affichage de la boite de dialogue du processus d'empaquetage est ameliore et des statistiques de duree sont ajoutees
* `Amélioration` Lors de l'installation d'applications empaquetees avec une nouvelle configuration, les configurations associees de l'ancienne application seront ecrasees
* `Amélioration` La page de configuration de l'empaquetage coche par defaut les permissions necessaires (WAKE_LOCK/INTERNET/WRITE_EXTERNAL_STORAGE/...) _[`issue #397`](https://github.com/SuperMonster003/AutoJs6/issues/397)_
* `Amélioration` La page de configuration de l'empaquetage prend en charge la lecture et la configuration de davantage d'options (afficher les journaux au lancement/afficher l'ecran de demarrage au lancement/texte du slogan de l'ecran de demarrage/...)
* `Amélioration` La page de parametres des applications empaquetees ajoute un interrupteur de service au premier plan _[`issue #406`](https://github.com/SuperMonster003/AutoJs6/issues/406)_
* `Amélioration` L'enregistrement du fichier de configuration de projet de script ajoute une detection des conflits de noms de cles afin d'eviter toute ambiguite
* `Amélioration` La page de rapport de plantage prend en charge le pincement a deux doigts pour ajuster la taille de police et ajoute des boutons de fonctions courantes
* `Amélioration` Les icones du lanceur d'application prennent en charge les fonctionnalites d'icones adaptatives _[`issue #405`](https://github.com/SuperMonster003/AutoJs6/issues/405)_
* `Amélioration` Lorsque l'analyse des signatures generiques echoue dans le moteur Rhino, un retour aux types de reflection bruts est effectue afin d'ameliorer la disponibilite des methodes reflexives sur les anciennes versions d'Android
* `Amélioration` Les elements de type interrupteur du tiroir d'accueil ajoutent des separateurs, prennent en charge l'appui sur la zone du titre pour afficher une boite de dialogue detaillee et, selon le besoin, un acces rapide aux parametres systeme
* `Amélioration` Au lancement ou au redemarrage de AutoJs6, l'appui sur la zone du titre de "Mode client" dans le tiroir d'accueil permet d'abandonner une tentative de connexion en cours
* `Amélioration` Le mode client prend en charge l'etablissement de connexions via des adresses IPv6 et des noms de domaine
* `Amélioration` Le mode client prend en charge des invites de detection pour les adresses IPv4 a usage special (loopback/broadcast/multicast/reservee/...)
* `Amélioration` Le mode client prend en charge l'affichage et la gestion de l'etat de connexion (corriger l'adresse/interrompre la connexion)
* `Amélioration` Le mode serveur prend en charge l'affichage du nombre de clients connectes
* `Amélioration` La lecture de la permission de notification prend en charge un mecanisme de reconnexion automatique ([requestRebind](https://developer.android.com/reference/android/service/notification/NotificationListenerService#requestRebind(android.content.ComponentName))) afin d'ameliorer la stabilite des fonctions liees a l'ecoute des notifications
* `Amélioration` Le bouton flottant ameliore la securite du lancement d'Activity depuis l'arriere-plan afin d'eviter les plantages de l'application
* `Amélioration` La boite de dialogue "Plus" du bouton flottant utilise un chargement asynchrone des donnees pour un affichage plus fluide
* `Amélioration` La boite de dialogue "Executer le script" du bouton flottant ajoute l'element de menu "Accueil"
* `Amélioration` La boite de dialogue "Executer le script" du bouton flottant prend en charge la minimisation et la restauration d'etat, et fait de son mieux pour maintenir la fenetre residente ou la restaurer automatiquement
* `Amélioration` La permission Shizuku est prise en charge pour l'enregistrement et la lecture de scripts (la fluidite de lecture peut etre quelque peu affectee) _[`issue #320`](https://github.com/SuperMonster003/AutoJs6/issues/320)_
* `Amélioration` La page des parametres de couleur du theme utilise une methode de positionnement rapide pour localiser les couleurs du theme et ameliorer l'efficacite
* `Amélioration` Remplacement du [LocalBroadcastManager](https://developer.android.com/jetpack/androidx/releases/localbroadcastmanager) obsolete par [LiveData](https://developer.android.com/topic/libraries/architecture/livedata) et [SharedFlow](https://developer.android.com/kotlin/flow/stateflow-and-sharedflow)
* `Amélioration` Les scripts de build Gradle ameliorent l'efficacite d'extraction des fichiers au format 7z
* `Amélioration` Les scripts de build Gradle prennent en charge l'obtention de la version detaillee de l'IDE Android Studio (par exemple, "2025.1.4.7")
* `Amélioration` Les scripts de build Gradle prennent en charge la generation automatique des donnees requises par la classe VersionCodesList afin de reduire la latence de demarrage des scripts
* `Amélioration` Utilisation de [Version Catalogs](https://developer.android.com/build/migrate-to-catalogs) pour gerer de maniere centralisee les versions des dependances et plugins Gradle
* `Amélioration` Scripts de build Gradle modularises, avec migration de la logique de build partagee vers build-logic et abstraction sous forme de plugins de convention
* `Amélioration` Utilisation des plugins de convention Gradle pour simplifier la logique de chargement des bibliotheques AAR locales
* `Amélioration` Suppression de l'option Gradle "android.enableJetifier=true" afin de s'adapter a Gradle 9
* `Amélioration` Utilisation de [Toolchain](https://docs.gradle.org/current/userguide/toolchains.html) a la place de sourceCompatibility/targetCompatibility pour reduire les differences d'environnement de build
* `Amélioration` Certaines dépendances ou versions de bibliothèques locales ont été ajustées _[`CHANGELOG.md`](https://github.com/SuperMonster003/AutoJs6/blob/master/app/src/main/assets-app/doc/CHANGELOG.md#v670)_

##### Pour plus d'historique des versions, consultez

* [CHANGELOG.md](https://github.com/SuperMonster003/AutoJs6/blob/master/app/src/main/assets-app/doc/CHANGELOG-fr.md)

******

### <a id="project-compilation-and-build"></a>Compilation et construction du projet

******

Pour déboguer ou développer le projet open source AutoJs6, vous pouvez utiliser [Android Studio](https://pro.autojs.org/) (un produit de [Google](https://www.google.com/)) ou [IntelliJ IDEA](https://www.jetbrains.com/idea/) (un produit de [Jetbrains](https://www.jetbrains.com/)).

Cette section présente la méthode de compilation et de construction du projet open source AutoJs6 en prenant Android Studio comme exemple, similaire à IntelliJ IDEA.

#### Préparation de Android Studio

Téléchargez la version `Android Studio Rabbit 2 | 2026.2.2 Patch 3` (choisissez-en une selon vos besoins):

- [android-studio-rabbit2-patch3-windows.exe](https://edgedl.me.gvt1.com/android/studio/install/2026.2.2.11/android-studio-rabbit2-patch3-windows.exe) (1.43 GiB)
- [android-studio-rabbit2-patch3-windows.zip](https://edgedl.me.gvt1.com/android/studio/ide-zips/2026.2.2.11/android-studio-rabbit2-patch3-windows.zip) (1.44 GiB)
- [android-studio-rabbit2-patch3-linux.tar.gz](https://edgedl.me.gvt1.com/android/studio/ide-zips/2026.2.2.11/android-studio-rabbit2-patch3-linux.tar.gz) (1.48 GiB)

> Note : La version mentionnée ci-dessus a été publiée le 25 November 2026. Pour télécharger d'autres versions ou si le lien ci-dessus n'est plus valide, visitez la page [archive des versions de Android Studio](https://developer.android.com/studio/archive?hl=en).

Installez ou extrayez le fichier ci-dessus, exécutez Android Studio (par exemple `"D:\android-studio\bin\studio64.exe"`).

#### Préparation du SDK Android

> Note : Si le SDK Android (Kit de développement logiciel) est déjà installé sur le système de votre ordinateur, vous pouvez ignorer cette section.

Ouvrir la page de paramètres `Android SDK (Kit de développement logiciel Android)` (l'une des méthodes suivantes) :

```text
Help (Aide) | Find action (Rechercher une action) # Saisir "Android SDK"
[ ou ]
File (Fichier) | Settings (Paramètres) # Rechercher "Android SDK"
[ ou ]
File (Fichier) | Settings (Paramètres) | Language & Frameworks (Langages et Frameworks) | Android SDK (Kit de développement logiciel Android)
[ ou ]
File (Fichier) | Settings (Paramètres) | Appearance & Behavior (Apparence et Comportement) | Paramètres système (System Settings) | Android SDK (Kit de développement logiciel Android)
```

Si le champ `Android SDK Location (emplacement du SDK Android)` est vide, cliquez sur le bouton `Edit (modifier)` à droite, cliquez plusieurs fois sur `Next (suivant)` dans la fenêtre contextuelle.

> Note : Vous devrez peut-être accepter un ou plusieurs accords pertinents pour continuer.

Une fois les ressources téléchargées et installées, cliquez sur le bouton `Finish (terminer)`.  
Le champ `Android SDK Location (emplacement du SDK Android)` ci-dessus sera automatiquement rempli, complétant ainsi la préparation du SDK.

#### Préparation des outils SDK Android

AutoJs6 nécessite certains outils SDK (comme NDK et CMake).

> Note : Si tous les outils SDK Android requis par AutoJs6 sont déjà installés sur le système de votre ordinateur, vous pouvez ignorer cette section.

Ouvrir la page de paramètres `SDK Tools (Outils du SDK)` (l'une des méthodes suivantes) :

```text
Help (Aide) | Find action (Rechercher une action) # Saisir "SDK Tools"
[ ou ]
File (Fichier) | Settings (Paramètres) # Rechercher "SDK Tools"
[ ou ]
File (Fichier) | Settings (Paramètres) | Language & Frameworks (Langages et Frameworks) | Android SDK (Kit de développement logiciel Android) | Outils SDK (SDK Tools) (situés dans la fenêtre de droite)
[ ou ]
File (Fichier) | Settings (Paramètres) | Appearance & Behavior (Apparence et Comportement) | Paramètres système (System Settings) | Android SDK (Kit de développement logiciel Android) | Outils SDK (SDK Tools) (situés dans la fenêtre de droite) 
```

Cochez `Show Package Details (afficher les détails du package)`, puis cliquez respectivement sur NDK et CMake, assurez-vous que les versions appropriées des outils sont cochées, Les informations de version des outils SDK se trouvent dans le fichier `version.properties` à la racine du projet AutoJs6.

#### Préparation du JDK

La version de JDK (Kit de développement Java) requise pour le projet AutoJs6 doit être au moins `17`, mais il est recommandé d'avoir au moins `21`.

À partir du 2 October 2026, AutoJs6 prend en charge la version maximale de JDK `26`.

> Note : Si le JDK est déjà installé sur le système informatique et que la version répond aux exigences ci-dessus, vous pouvez ignorer cette section.

Vous pouvez télécharger le JDK directement via l'IDE, ou visiter [le site Web d'Oracle](https://www.oracle.com/java/technologies/downloads/) pour le télécharger.

Ouvrir la page de paramètres `Gradle JDK` (l'une des méthodes suivantes) :

```text
Help (Aide) | Find action (Rechercher une action) # Saisir "Gradle JDK"
[ ou ]
File (Fichier) | Settings (Paramètres) # Rechercher "Gradle"
[ ou ]
File (Fichier) | Settings (Paramètres) | Build, Execution, Deployment (Compilation, Exécution, Déploiement) | Outils de construction (Build Tools) | Gradle
```

Vous pouvez sélectionner ou ajouter différentes versions de JDK à la section `Gradle JDK`.

Si une version appropriée de JDK (>= `17`) existe déjà dans la liste, sélectionnez-la directement.  
Sinon, vous pouvez choisir `Télécharger JDK (Download JDK)` pour télécharger un JDK approprié, cliquez sur le bouton `Télécharger (Download)` et attendez que le téléchargement soit terminé.  
Vous pouvez également choisir `Ajouter JDK (Add JDK)` pour ajouter un JDK local existant, localiser son répertoire et ajouter le JDK.

#### Clonage des ressources AutoJs6

Cliquez sur le bouton `Get from VCS (obtenir depuis VCS)` sur la page principale d'Android Studio.  
Remplissez le champ `URL (adresse de ressources unifiée)` avec `https://github.com/SuperMonster003/AutoJs6.git`,  
Le champ `Directory (répertoire)` peut être modifié selon vos besoins.  
Cliquez sur le bouton `Clone (cloner)`, attendez que les ressources AutoJs6 soient clonées localement sur l'appareil.

> Note : Ce processus peut nécessiter l'installation de [Git (système de gestion de versions distribué)](https://git-scm.com/download).

#### Construction du projet AutoJs6

Une fois cloné, Android Studio ouvrira la fenêtre de projet AutoJs6 et complétera automatiquement le téléchargement initial des `dépendances` et le processus de construction Gradle.

> Note : Ce processus peut être très long. En cas de mauvaises conditions réseau, plusieurs tentatives peuvent être nécessaires (cliquez sur le bouton Retry).

Si la construction ne peut pas se faire automatiquement ou si vous devez reconstruire le projet, suivez ces étapes :

- Dans le menu `Run/Debug Configurations` de la barre d'outils, sélectionnez `app`, qui est l'application principale d'AutoJs6
- Cliquez sur le bouton `Build Project` (icône de marteau) à gauche pour lancer la construction du projet. Le raccourci par défaut est CTRL + F9
- Attendez que la construction se termine. L'onglet `Builder Output` affichera un message comme "BUILD SUCCESSFUL in 1h 17m 34s"

Si la construction échoue, consultez le message d'erreur dans l'onglet `Build` et vérifiez la préparation du JDK et du SDK Android selon les étapes ci-dessus; vous pouvez aussi rechercher les discussions existantes sur la page [Issues](https://github.com/SuperMonster003/AutoJs6/issues) du projet AutoJs6.

> Note : Pour plus de détails sur la manière de construire et d'exécuter l'application, veuillez consulter [Android Docs](https://developer.android.com/studio/run?hl=en)

#### Déploiement du Projet AutoJs6 (Exécuter l'App)

Une fois le projet construit avec succès, il peut être déployé en tant qu'application (App) sur un appareil physique (par ex. téléphone/tablette) ou sur un appareil virtuel (par ex. émulateur Android).

- Dans la barre d'outils, sélectionnez `app` dans le menu `Run/Debug Configurations`, qui est l'application principale d'AutoJs6
- Dans le menu déroulant `Available Devices` à droite, choisissez l'appareil sur lequel l'application du projet doit s'exécuter (physique ou virtuel)
- Cliquez sur le bouton `Run` (icône de triangle) à droite pour lancer l'application. Le raccourci par défaut est `F10`
- Attendez que le déploiement se termine ; l'appareil sélectionné installera et exécutera automatiquement l'application du projet

#### Déploiement du Projet AutoJs6 (Générer l'APK)

Emballer le projet et générer un fichier APK qui peut être installé sur les appareils Android:

- Version de débogage (Debug Version)
    - `Construire (Build)` | `Build Bundle(s) / APK(s)` | `Build APK(s)`
    - Générer un package d'installation de version de débogage signé par défaut
    - Exemple de chemin : `"D:\AutoJs6\app\build\outputs\apk\debug\"`
- Version publiée (Release Version)
    - `Construire (Build)` | `Generate Signed Bundle / APK`
    - Sélectionnez l'option `APK`
    - Préparer le fichier de signature (nouveau ou existant), et générer un package d'installation de version publiée signée
    - Exemple de chemin : `"D:\AutoJs6\app\release\"`

> Note : Pour plus d'informations sur la manière de construire une application pour sa publication, veuillez consulter [Android Docs](https://developer.android.com/build/build-for-release?hl=en)

#### Tâches de build Gradle prédéfinies pour AutoJs6

En plus de construire l'application du projet, AutoJs6 prend en charge plusieurs tâches de build Gradle prédéfinies qui aident les développeurs à effectuer directement des opérations liées au projet.

Dans le menu `Run/Debug Configurations` de la barre d'outils, vous pouvez voir diverses tâches Gradle prédéfinies, chacune indiquée par une icône d'éléphant à gauche.

- AutoJs6 [inrt:assemble]

Assembler la variante de build "inrt" (exécute la tâche `app:assembleInrtRelease`) pour produire l'APK modèle des applications packagées.

La fonction de packaging des scripts d'AutoJs6 est assurée par le plugin APK Builder Template, dont le modèle provient de l'AutoJs6 Runtime Kit (généré à partir de la variante "inrt" par la tâche `app:generateRuntimeKit`); le package de l'application n'inclut pas de modèle intégré par défaut.

> Note : `autojs.apkBuilder.includeBuiltInTemplate` dans `gradle.properties` vaut `false` par défaut. Ne le définissez sur `true` que pour déboguer localement des problèmes de compatibilité; la tâche copie alors le modèle dans `app/src/main/assets-app/template.apk`, qui est inclus dans l'application

- AutoJs6 [app:bundle]

Emballer les produits du processus de build en mode debug, principalement pour le projet [définitions AutoJs6](https://github.com/SuperMonster003/AutoJs6-TypeScript-Declarations).

Après l'exécution de la tâche, le fichier JAR le plus récent du projet AutoJs6 est généré. À l'aide de l'outil [Android d.ts Generator](https://github.com/NativeScript/android-dts-generator) (par [NativeScript](https://github.com/NativeScript)), vous pouvez générer les définitions de types (format d.ts) pour l'application principale d'AutoJs6.

- AutoJs6 [app:digest]

Ajoutez des informations de résumé au fichier APK généré par le build en mode release, principalement pour déterminer le nom final du fichier avant de publier la dernière version d'AutoJs6 sur GitHub.

Voici une comparaison des noms de fichiers avant et après l'ajout des informations de résumé :

```text
Avant:
autojs6-v6.8.0-arm64-v8a.apk
Après:
autojs6-v6.8.0-arm64-v8a-818d75bb.apk
```

> Voir aussi: [Android Docs](https://developer.android.com/studio/run?hl=zh-cn)

#### Notes pour les forks d'AutoJs6

La construction ne nécessite aucune configuration de signature: sans fichier `sign.properties` à la racine du projet, la version de débogage utilise la signature de débogage par défaut et la version de publication produit un package non signé.

Les dépendances publiées uniquement sur JitPack (CircularReveal, Toaster, EasyWindow, commonmark-java) sont fournies avec le dépôt selon l'organisation d'un dépôt Maven, dans le répertoire `libs/jitpack-mirror/`; la construction n'a donc pas besoin d'accéder à JitPack.

AutoJs6 identifie les plugins officiels par leur certificat de signature, et l'empreinte SHA-256 du signataire officiel est fixée dans `PluginTrustManager.OFFICIAL_SHA_256`: une application construite à partir d'un fork considère toujours comme officiels les plugins signés avec le certificat officiel, tandis que les plugins signés avec d'autres certificats (y compris ceux construits par le fork) ne sont pas considérés comme officiels.

Le code source des bibliothèques de contrat des plugins se trouve dans le répertoire `plugin-api/`; les bibliothèques dont dépendent les plugins tiers sont publiées sur Maven Central sous les coordonnées `io.github.supermonster003:autojs6-<nom-de-la-bibliothèque>` (common-plugin-api, plugin-tool-api, media-studio-api, pdf-api, xlsx-api), voir [plugin-api-maven-central.md](https://github.com/SuperMonster003/AutoJs6/blob/master/docs/dev/plugin-api-maven-central.md).

******

### <a id="script-development-assistance"></a>Assistance au développement de scripts

******

Pour développer des scripts exécutables par AutoJs6, utilisez les outils de développement appropriés:

- [VSCode](https://code.visualstudio.com/download) / [WebStorm](https://www.jetbrains.com/webstorm/download/) / [HBuilderX](https://www.dcloud.io/hbuilderx.html) ...

Pour développer et déboguer des scripts sur PC, l'extension VSCode permet une connexion entre PC et téléphone:

- [AutoJs6-VSCode-Extension](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension) - Débogueur AutoJs6 (extension de plateforme VSCode)

Lors de l'écriture de code avec des outils de développement, les fonctionnalités de complétion de code peuvent mieux aider les développeurs à terminer l'écriture du code:

- [AutoJs6-TypeScript-Declarations](https://github.com/SuperMonster003/AutoJs6-TypeScript-Declarations) - Fichiers de déclaration AutoJs6 (complétion de code)

Lors de l'écriture de codes, les API AutoJs6 et l'utilisation peuvent être consultées à tout moment sur les documents de l'application:

- [AutoJs6-Documentation](https://github.com/SuperMonster003/AutoJs6-Documentation) - Documentation de l'application AutoJs6

Les projets de développement de scripts existants peuvent servir de référence et inspirer la création de projets de scripts personnels:

- [Ant-Forest](https://github.com/TonyJiangWJ/Ant-Forest) - Script de collecte automatique d'énergie Ant Forest par [TonyJiangWJ](https://github.com/TonyJiangWJ)
- [Ant-Forest](https://github.com/SuperMonster003/Ant-Forest) - Script de collecte automatique d'énergie Ant Forest par [SuperMonster003](https://github.com/SuperMonster003)
- [autojs](https://github.com/e1399579/autojs) - Scripts utilitaires Auto.js par [e1399579](https://github.com/e1399579)
- [autojsDemo](https://github.com/snailuncle/autojsDemo) - Exemple de démonstration Auto.js par [snailuncle](https://github.com/snailuncle)
- [dépôts associés à autojs](https://github.com/topics/autojs) - Tous les dépôts associés au sujet autojs sur GitHub

******

### Contribution

******

Merci à chaque contributeur participant au développement du projet AutoJs6.

| <span style="word-break:keep-all;white-space:nowrap">Contributeurs</span> | <span style="word-break:keep-all;white-space:nowrap">Nombre de commits</span> | <span style="word-break:keep-all;white-space:nowrap">Soumissions récentes</span> |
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

Données mises à jour le 15 November 2026.

Les entrées de données sont triées par `soumissions récentes` en ordre décroissant.

Certains contributeurs ne figurant pas correctement dans [GitHub Contributors](https://github.com/SuperMonster003/AutoJs6/graphs/contributors) peuvent avoir des enregistrements de soumission vides, mais leurs contributions peuvent toujours être consultées via [Pull Requests](https://github.com/SuperMonster003/AutoJs6/pulls).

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