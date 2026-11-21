# inrt 体积基线

生成时间: 2026-11-21T08:07:44; 来源: host bcec11dc9 (P6.9 + P6.10; 6.8.1, VERSION_BUILD 6642) inrtRelease universal, local build; compared with 45338ca57 (before P6.9) built in the isolated clone E:/.cache/slim-p6-base

口径 (roadmap S6): 主指标 arm64-v8a 模板 APK 字节, 副指标 universal 模板与最小样例打包产物. 压缩 / 原始单位 MiB; DEX 归属为 apkanalyzer `dex packages` 的定义字节 (不含共享的字符串, 类型, 方法与字段表), 折合 APK 时乘模板表的 "压缩 DEX / 定义字节" (每次实测, 不用固定系数; P4.3 实测 0.685).

## 模板

| APK | 字节 | MiB | 条目 | DEX 文件 | DEX 原始 MiB | 定义方法 | 压缩 DEX / 定义字节 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| inrt-v6.8.1-universal.apk | 28,340,861 | 27.03 | 3428 | 8 | 29.30 | 299,928 | 0.679 |

### 分组 (压缩 MiB)

| 组 | inrt-v6.8.1-universal.apk |
| --- | ---: |
| DEX | 19.91 |
| resources.arsc | 3.02 |
| resources/ (R8 `new_api_database.ser`) | 0.00 |
| res | 1.61 |
| lib | 1.55 |
| 其余 (assets, 松散资源, 清单, 签名) | 0.54 |

### DEX 归属 (inrt-v6.8.1-universal.apk, 原始 MiB)

| 包 | 原始 MiB |
| --- | ---: |
| `org.autojs.autojs` | 13.47 |
| `com.android.tools.r8` | 0.00 |
| `androidx` | 3.91 |
| `kotlin` | 2.37 |
| `kotlin.reflect` | 1.45 |
| `org.autojs.plugin` | 1.42 |
| `org.mozilla` | 1.45 |
| `com.google.android.material` | 0.99 |
| `io.reactivex` | 0.86 |
| `kotlinx` | 0.59 |
| `com.legacy.android.dx` | 0.43 |
| `org.joda` | 0.33 |

## resources.arsc 按语言

### inrt-v6.8.1-universal.apk

resources.arsc 3,162,944 字节 (不压缩存储, zip 内 3,162,944 字节), 全局字符串池 1,365,892 字节, 多语言共享的字符串 149,659 字节. 宿主 10 种非默认语言合计可裁 1,753,634 字节 (1.67 MiB), 依赖库独有的 0 种语言合计 0 字节 (0.00 MiB), 默认配置 770,075 字节.

可裁字节 = 该语言的类型块字节 + 只被该语言引用的字符串字节. 列出默认配置, 宿主 10 种语言与可裁字节最大的 10 种依赖库语言.

| 语言 | 可裁字节 | KiB | 类型块 | 独有字符串 (条) | 条目 | 独有 res 文件 (压缩字节) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| (default) | 770,075 | 752.0 | 682,880 | 87,195 (3651) | 14050 | 2638 (1,691,454) |
| ru | 270,139 | 263.8 | 64,572 | 205,567 (2753) | 2927 | 0 (0) |
| ar | 223,790 | 218.5 | 61,576 | 162,214 (2606) | 2790 | 0 (0) |
| ja | 219,063 | 213.9 | 63,492 | 155,571 (2527) | 2897 | 0 (0) |
| ko | 202,536 | 197.8 | 63,612 | 138,924 (2647) | 2903 | 0 (0) |
| fr | 196,423 | 191.8 | 63,644 | 132,779 (2517) | 2905 | 0 (0) |
| es | 195,108 | 190.5 | 64,348 | 130,760 (2621) | 2931 | 0 (0) |
| zh | 142,702 | 139.4 | 58,604 | 84,098 (1903) | 2665 | 0 (0) |
| zh-TW | 122,791 | 119.9 | 62,740 | 60,051 (1054) | 2850 | 0 (0) |
| zh-HK | 116,615 | 113.9 | 60,612 | 56,003 (933) | 2789 | 0 (0) |
| en | 64,467 | 63.0 | 61,424 | 3,043 (98) | 2830 | 0 (0) |

## 与早先基线比较 (before.json)

| 项 | 早先 | 现在 | 差 |
| --- | ---: | ---: | ---: |
| inrt-v6.8.1-universal.apk | 28,994,364 | 28,340,861 | -653503 |
| inrt-v6.8.1-universal.apk resources.arsc | 3,180,460 | 3,162,944 | -17516 |
| inrt-v6.8.1-universal.apk arsc (default) | 777,063 | 770,075 | -6988 |
| inrt-v6.8.1-universal.apk arsc ru | 270,943 | 270,139 | -804 |
| inrt-v6.8.1-universal.apk arsc ar | 224,524 | 223,790 | -734 |
| inrt-v6.8.1-universal.apk arsc ja | 219,704 | 219,063 | -641 |
| inrt-v6.8.1-universal.apk arsc ko | 203,177 | 202,536 | -641 |
| inrt-v6.8.1-universal.apk arsc fr | 197,068 | 196,423 | -645 |
| inrt-v6.8.1-universal.apk arsc es | 195,753 | 195,108 | -645 |
| inrt-v6.8.1-universal.apk arsc zh | 143,032 | 142,702 | -330 |
| inrt-v6.8.1-universal.apk arsc zh-TW | 123,112 | 122,791 | -321 |
| inrt-v6.8.1-universal.apk arsc zh-HK | 116,895 | 116,615 | -280 |
| inrt-v6.8.1-universal.apk arsc en | 64,683 | 64,467 | -216 |

## 原始报告

下面是 `apk_size_report.py` 对模板的完整输出.

生成时间: 2026-11-21 08:07

压缩 / 原始均为 MiB. DEX 包大小为 apkanalyzer `dex packages` 归属到包的原始字节 (不含共享的字符串池 / 类型表), 与 DEX 文件原始大小不等; DEX 文件在 APK 中约按 0.39 倍压缩, 移除一个包的 APK 收益以 0.39 倍归属字节为保守下限.

### inrt-v6.8.1-universal.apk

- 路径: `D:/idea-projects/AutoJs6/app/build/outputs/apk/inrt/release/inrt-v6.8.1-universal.apk`
- SHA-256: `0a47354ccef1b949dae2190adec942319c2eb84098d27e946e9681096e6a7d3a`

| 指标 | 值 |
| --- | ---: |
| APK 字节 | 28,340,861 |
| APK MiB | 27.03 |
| 条目数 | 3428 |
| 压缩合计 MiB | 26.63 |
| 原始合计 MiB | 65.00 |
| DEX 文件数 | 8 |
| DEX 包归属原始 MiB | 29.30 |
| DEX 定义方法数 | 299,928 |
| DEX 引用方法数 | 327,186 |

#### 顶层构成 (压缩 >= 16 KiB 或基线中存在)

| 组 | 压缩 MiB | 原始 MiB | 文件数 |
| --- | ---: | ---: | ---: |
| dex | 19.91 | 53.91 | 8 |
| resources.arsc | 3.02 | 3.02 | 1 |
| res | 1.61 | 2.24 | 2638 |
| lib/x86 | 0.41 | 1.12 | 6 |
| lib/x86_64 | 0.41 | 1.21 | 6 |
| lib/arm64-v8a | 0.39 | 1.23 | 6 |
| lib/armeabi-v7a | 0.34 | 0.83 | 6 |
| other/org/mozilla/javascript | 0.12 | 0.43 | 13 |
| other/org/joda/time | 0.12 | 0.19 | 484 |
| assets/(root files) | 0.09 | 0.17 | 3 |
| META-INF | 0.04 | 0.10 | 203 |
| other/okhttp3/internal | 0.04 | 0.04 | 2 |
| other/(root files) | 0.03 | 0.09 | 3 |
| assets/ui | 0.02 | 0.10 | 1 |
| other/org/eclipse/paho | 0.02 | 0.04 | 17 |

#### DEX 包 (深度 <= 4 且 >= 60 KiB, 或关注列表)

| 包 | 定义方法 | 原始 MiB |
| --- | ---: | ---: |
| org | 175,504 | 17.59 |
| org.autojs | 144,245 | 15.03 |
| org.autojs.autojs | 129,930 | 13.47 |
| org.autojs.autojs.core | 59,355 | 6.05 |
| androidx | 40,779 | 3.91 |
| org.autojs.autojs.runtime | 37,407 | 3.64 |
| com | 26,786 | 2.49 |
| kotlin | 26,845 | 2.37 |
| org.autojs.autojs.engine | 12,390 | 1.67 |
| org.mozilla | 14,477 | 1.45 |
| kotlin.reflect | 16,440 | 1.45 |
| kotlin.reflect.jvm | 16,117 | 1.42 |
| kotlin.reflect.jvm.internal | 16,085 | 1.42 |
| org.autojs.plugin | 13,773 | 1.42 |
| org.mozilla.javascript | 13,923 | 1.26 |
| com.google | 13,382 | 1.17 |
| com.google.android | 12,110 | 1.05 |
| com.google.android.material | 11,597 | 0.99 |
| io | 10,873 | 0.98 |
| io.reactivex | 9,827 | 0.86 |
| io.reactivex.internal | 7,221 | 0.67 |
| androidx.constraintlayout | 4,723 | 0.66 |
| kotlinx | 6,922 | 0.59 |
| io.reactivex.internal.operators | 6,096 | 0.58 |
| androidx.core | 7,251 | 0.56 |
| kotlinx.coroutines | 5,259 | 0.47 |
| com.legacy | 4,399 | 0.46 |
| com.legacy.android | 4,399 | 0.46 |
| kotlin.collections | 4,476 | 0.44 |
| com.legacy.android.dx | 4,044 | 0.43 |
| androidx.appcompat | 4,545 | 0.39 |
| androidx.collection | 3,335 | 0.36 |
| org.autojs.autojs.ui | 3,937 | 0.36 |
| androidx.constraintlayout.core | 2,787 | 0.36 |
| org.joda | 4,501 | 0.33 |
| org.joda.time | 4,501 | 0.33 |
| j$ | 3,321 | 0.32 |
| org.opencv | 6,649 | 0.31 |
| org.autojs.autojs.theme | 3,097 | 0.31 |
| com.bumptech | 3,672 | 0.30 |
| com.bumptech.glide | 3,672 | 0.30 |
| okhttp3 | 2,759 | 0.27 |
| org.autojs.autojs.util | 2,183 | 0.27 |
| androidx.work | 2,736 | 0.26 |
| org.jsoup | 2,609 | 0.23 |
| j$.time | 1,891 | 0.22 |
| androidx.appcompat.widget | 2,472 | 0.21 |
| androidx.recyclerview | 2,160 | 0.21 |
| androidx.recyclerview.widget | 2,154 | 0.21 |
| org.autojs.autojs.model | 1,807 | 0.21 |
| androidx.room | 2,193 | 0.21 |
| com.android | 1,633 | 0.20 |
| com.android.apksig | 1,632 | 0.20 |
| androidx.work.impl | 1,856 | 0.20 |
| com.bumptech.glide.load | 2,205 | 0.18 |
| androidx.window | 2,015 | 0.18 |
| okhttp3.internal | 1,539 | 0.17 |
| androidx.core.view | 2,337 | 0.16 |
| okio | 1,476 | 0.15 |
| org.autojs.autojs6 | 542 | 0.15 |
| org.mozilla.universalchardet | 303 | 0.15 |
| org.autojs.autojs.apkbuilder | 1,205 | 0.14 |
| androidx.fragment | 1,445 | 0.14 |
| org.mozilla.universalchardet.prober | 240 | 0.14 |
| androidx.fragment.app | 1,438 | 0.14 |
| kotlinx.coroutines.flow | 1,476 | 0.14 |
| androidx.constraintlayout.motion | 1,030 | 0.14 |
| androidx.constraintlayout.motion.widget | 910 | 0.13 |
| org.autojs.plugin.r8compiler | 1,113 | 0.13 |
| com.android.apksig.internal | 937 | 0.12 |
| org.eclipse | 1,369 | 0.12 |
| org.eclipse.paho | 1,369 | 0.12 |
| io.noties | 958 | 0.12 |
| androidx.constraintlayout.widget | 562 | 0.12 |
| jackpal | 1,044 | 0.12 |
| jackpal.androidterm | 1,044 | 0.12 |
| kotlinx.serialization | 1,650 | 0.12 |
| com.google.gson | 1,246 | 0.12 |
| androidx.core.app | 1,409 | 0.11 |
| org.autojs.autojs.storage | 1,107 | 0.11 |
| org.autojs.plugin.ai | 961 | 0.11 |
| org.autojs.plugin.jvmsource | 889 | 0.11 |
| org.autojs.plugin.compose | 983 | 0.11 |
| androidx.constraintlayout.core.widgets | 617 | 0.11 |
| kotlin.text | 1,086 | 0.10 |
| androidx.window.embedding | 1,155 | 0.10 |
| io.noties.markwon | 748 | 0.10 |
| android | 103 | 0.10 |
| org.autojs.plugin.python | 831 | 0.10 |
| org.eclipse.paho.client | 1,084 | 0.10 |
| org.jsoup.parser | 816 | 0.10 |
| androidx.constraintlayout.core.motion | 649 | 0.10 |
| org.autojs.autojs.pluginclient | 971 | 0.09 |
| net | 1,048 | 0.09 |
| net.lingala | 1,048 | 0.09 |
| net.lingala.zip4j | 1,048 | 0.09 |
| kotlinx.coroutines.channels | 900 | 0.09 |
| kotlin.collections.unsigned | 827 | 0.09 |
| org.autojs.autojs.rhino | 741 | 0.08 |
| androidx.lifecycle | 914 | 0.08 |
| androidx.transition | 971 | 0.08 |
| com.afollestad | 814 | 0.08 |
| com.afollestad.materialdialogs | 814 | 0.08 |
| org.autojs.plugin.downloadkit | 730 | 0.08 |
| org.autojs.autojs.app | 875 | 0.08 |
| androidx.work.impl.model | 660 | 0.08 |
| org.mozilla.javascript.interpreterv2 | 1,036 | 0.08 |
| org.autojs.plugin.dexcompiler | 688 | 0.08 |
| org.mozilla.javascript.tools | 721 | 0.08 |
| androidx.emoji2 | 1,000 | 0.07 |
| androidx.appcompat.app | 965 | 0.07 |
| com.wdullaer | 655 | 0.07 |
| com.wdullaer.materialdatetimepicker | 655 | 0.07 |
| org.mozilla.javascript.ast | 1,048 | 0.07 |
| org.autojs.autojs.network | 781 | 0.07 |
| java | 19 | 0.07 |
| androidx.preference | 828 | 0.07 |
| kotlinx.serialization.internal | 1,017 | 0.07 |
| androidx.constraintlayout.core.state | 605 | 0.07 |
| com.google.gson.internal | 762 | 0.07 |
| org.autojs.autojs.script | 690 | 0.07 |
| androidx.webkit | 939 | 0.07 |
| j$.nio | 1,095 | 0.07 |
| j$.time.chrono | 606 | 0.07 |
| androidx.emoji2.text | 888 | 0.07 |
| j$.time.format | 333 | 0.07 |
| j$.nio.file | 1,032 | 0.07 |
| org.autojs.plugin.alarm | 672 | 0.07 |
| com.evernote | 653 | 0.06 |
| com.evernote.android | 653 | 0.06 |
| com.evernote.android.job | 653 | 0.06 |
| androidx.activity | 860 | 0.06 |
| org.opencv.core | 1,103 | 0.06 |
| org.autojs.autojs.project | 546 | 0.06 |
| org.mozilla.javascript.xmlimpl | 842 | 0.06 |
| ai | 706 | 0.06 |
| ai.onnxruntime | 706 | 0.06 |
| kotlin.io | 620 | 0.06 |
| org.joda.time.format | 700 | 0.06 |
| androidx.core.graphics | 647 | 0.06 |
| org.joda.time.chrono | 766 | 0.06 |
| androidx.core.content | 643 | 0.06 |
| org.mozilla.javascript.typedarrays | 776 | 0.06 |
| org.commonmark | 663 | 0.05 |
| retrofit2 | 471 | 0.05 |
| com.mcal.apksigner | 53 | 0.01 |
| com.android.tools.r8 | 1 | 0.00 |
| org.jline | 0 | 0.00 |
| com.google.common | 1 | 0.00 |
| org.apache.commons.io | 0 | 0.00 |

#### 最大条目 (前 30)

| 压缩 MiB | 原始 MiB | 条目 |
| ---: | ---: | --- |
| 4.20 | 11.43 | classes4.dex |
| 4.18 | 11.36 | classes5.dex |
| 3.59 | 9.32 | classes.dex |
| 3.39 | 9.73 | classes6.dex |
| 3.19 | 8.84 | classes3.dex |
| 3.02 | 3.02 | resources.arsc |
| 1.15 | 2.78 | classes7.dex |
| 0.40 | 1.09 | lib/x86/libc++_shared.so |
| 0.39 | 1.17 | lib/x86_64/libc++_shared.so |
| 0.38 | 1.20 | lib/arm64-v8a/libc++_shared.so |
| 0.33 | 0.81 | lib/armeabi-v7a/libc++_shared.so |
| 0.19 | 0.46 | classes8.dex |
| 0.09 | 0.16 | assets/roboto_medium.ttf |
| 0.04 | 0.04 | res/GX.png |
| 0.04 | 0.04 | okhttp3/internal/publicsuffix/publicsuffixes.gz |
| 0.03 | 0.03 | res/Y5.png |
| 0.03 | 0.03 | res/ru.png |
| 0.03 | 0.09 | mime.cache |
| 0.03 | 0.03 | res/2A.mp4 |
| 0.02 | 0.02 | res/7f.webp |
| 0.02 | 0.02 | res/Ao.webp |
| 0.02 | 0.02 | res/N31.webp |
| 0.02 | 0.10 | assets/ui/android-attrs.json |
| 0.02 | 0.02 | res/K3.png |
| 0.01 | 0.01 | res/iL.png |
| 0.01 | 0.01 | res/5V.png |
| 0.01 | 0.05 | org/mozilla/javascript/resources/Messages_ru.properties |
| 0.01 | 0.05 | org/mozilla/javascript/resources/Messages_ja.properties |
| 0.01 | 0.04 | org/mozilla/javascript/resources/Messages_ar.properties |
| 0.01 | 0.01 | res/0K.png |
