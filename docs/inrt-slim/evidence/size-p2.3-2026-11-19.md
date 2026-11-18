# inrt 体积基线

生成时间: 2026-11-19T00:50:54; 来源: host clone slim-p2-runtime (f753a2e21 + P2.2 / P2.5 / P2.3, 6.8.1, VERSION_BUILD 6642) inrtRelease

口径 (roadmap S6): 主指标 arm64-v8a 模板 APK 字节, 副指标 universal 模板与最小样例打包产物. 压缩 / 原始单位 MiB; DEX 归属为 apkanalyzer `dex packages` 的原始字节 (约 0.39 倍折合 APK).

## 模板

| APK | 字节 | MiB | 条目 | DEX 文件 | DEX 原始 MiB | 定义方法 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| inrt-v6.8.1-arm64-v8a.apk | 32,559,785 | 31.05 | 3796 | 8 | 33.17 | 335,955 |
| inrt-v6.8.1-universal.apk | 33,779,535 | 32.21 | 3814 | 8 | 33.17 | 335,955 |

### 分组 (压缩 MiB)

| 组 | inrt-v6.8.1-arm64-v8a.apk | inrt-v6.8.1-universal.apk |
| --- | ---: | ---: |
| DEX | 22.56 | 22.56 |
| resources.arsc | 5.07 | 5.07 |
| resources/ (R8 `new_api_database.ser`) | 0.00 | 0.00 |
| res | 2.05 | 2.05 |
| lib | 0.39 | 1.55 |
| 其余 (assets, 松散资源, 清单, 签名) | 0.55 | 0.55 |

### DEX 归属 (inrt-v6.8.1-arm64-v8a.apk, 原始 MiB)

| 包 | 原始 MiB |
| --- | ---: |
| `org.autojs.autojs` | 16.53 |
| `com.android.tools.r8` | 0.00 |
| `androidx` | 3.91 |
| `kotlin` | 2.36 |
| `kotlin.reflect` | 1.44 |
| `org.autojs.plugin` | 1.54 |
| `org.mozilla` | 1.47 |
| `com.google.android.material` | 1.00 |
| `io.reactivex` | 0.86 |
| `kotlinx` | 0.59 |
| `com.legacy.android.dx` | 0.43 |
| `org.joda` | 0.33 |

## resources.arsc 按语言

### inrt-v6.8.1-arm64-v8a.apk

resources.arsc 5,317,420 字节 (不压缩存储, zip 内 5,317,420 字节), 全局字符串池 2,765,728 字节, 多语言共享的字符串 310,515 字节. 宿主 10 种非默认语言合计可裁 3,481,440 字节 (3.32 MiB), 依赖库独有的 0 种语言合计 0 字节 (0.00 MiB), 默认配置 897,438 字节.

可裁字节 = 该语言的类型块字节 + 只被该语言引用的字符串字节. 列出默认配置, 宿主 10 种语言与可裁字节最大的 10 种依赖库语言.

| 语言 | 可裁字节 | KiB | 类型块 | 独有字符串 (条) | 条目 | 独有 res 文件 (压缩字节) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| (default) | 897,438 | 876.4 | 800,672 | 96,766 (3967) | 17760 | 3011 (2,136,845) |
| ru | 541,892 | 529.2 | 114,784 | 427,108 (4994) | 5374 | 1 (1,696) |
| ar | 457,187 | 446.5 | 111,844 | 345,343 (4890) | 5235 | 1 (1,449) |
| ja | 433,610 | 423.4 | 113,272 | 320,338 (4687) | 5344 | 1 (1,419) |
| ko | 397,649 | 388.3 | 113,392 | 284,257 (4843) | 5350 | 1 (1,366) |
| fr | 392,527 | 383.3 | 113,604 | 278,923 (4707) | 5352 | 1 (1,419) |
| es | 386,406 | 377.3 | 114,308 | 272,098 (4837) | 5378 | 1 (1,353) |
| zh | 291,009 | 284.2 | 108,088 | 182,921 (3833) | 5106 | 1 (1,379) |
| zh-TW | 237,984 | 232.4 | 112,520 | 125,464 (2022) | 5297 | 1 (1,378) |
| zh-HK | 229,500 | 224.1 | 110,160 | 119,340 (1856) | 5234 | 1 (1,380) |
| en | 113,676 | 111.0 | 111,052 | 2,624 (78) | 5271 | 1 (1,038) |

### inrt-v6.8.1-universal.apk

resources.arsc 5,317,420 字节 (不压缩存储, zip 内 5,317,420 字节), 全局字符串池 2,765,728 字节, 多语言共享的字符串 310,515 字节. 宿主 10 种非默认语言合计可裁 3,481,440 字节 (3.32 MiB), 依赖库独有的 0 种语言合计 0 字节 (0.00 MiB), 默认配置 897,438 字节.

可裁字节 = 该语言的类型块字节 + 只被该语言引用的字符串字节. 列出默认配置, 宿主 10 种语言与可裁字节最大的 10 种依赖库语言.

| 语言 | 可裁字节 | KiB | 类型块 | 独有字符串 (条) | 条目 | 独有 res 文件 (压缩字节) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| (default) | 897,438 | 876.4 | 800,672 | 96,766 (3967) | 17760 | 3011 (2,136,845) |
| ru | 541,892 | 529.2 | 114,784 | 427,108 (4994) | 5374 | 1 (1,696) |
| ar | 457,187 | 446.5 | 111,844 | 345,343 (4890) | 5235 | 1 (1,449) |
| ja | 433,610 | 423.4 | 113,272 | 320,338 (4687) | 5344 | 1 (1,419) |
| ko | 397,649 | 388.3 | 113,392 | 284,257 (4843) | 5350 | 1 (1,366) |
| fr | 392,527 | 383.3 | 113,604 | 278,923 (4707) | 5352 | 1 (1,419) |
| es | 386,406 | 377.3 | 114,308 | 272,098 (4837) | 5378 | 1 (1,353) |
| zh | 291,009 | 284.2 | 108,088 | 182,921 (3833) | 5106 | 1 (1,379) |
| zh-TW | 237,984 | 232.4 | 112,520 | 125,464 (2022) | 5297 | 1 (1,378) |
| zh-HK | 229,500 | 224.1 | 110,160 | 119,340 (1856) | 5234 | 1 (1,380) |
| en | 113,676 | 111.0 | 111,052 | 2,624 (78) | 5271 | 1 (1,038) |

## 与早先基线比较 (size-baseline-2026-11-18.json)

| 项 | 早先 | 现在 | 差 |
| --- | ---: | ---: | ---: |
| inrt-v6.8.1-arm64-v8a.apk | 39,262,046 | 32,559,785 | -6702261 |
| inrt-v6.8.1-arm64-v8a.apk resources.arsc | 5,310,152 | 5,317,420 | +7268 |
| inrt-v6.8.1-arm64-v8a.apk arsc (default) | 897,238 | 897,438 | +200 |
| inrt-v6.8.1-arm64-v8a.apk arsc ru | 540,903 | 541,892 | +989 |
| inrt-v6.8.1-arm64-v8a.apk arsc ar | 456,425 | 457,187 | +762 |
| inrt-v6.8.1-arm64-v8a.apk arsc ja | 432,829 | 433,610 | +781 |
| inrt-v6.8.1-arm64-v8a.apk arsc ko | 396,996 | 397,649 | +653 |
| inrt-v6.8.1-arm64-v8a.apk arsc fr | 391,785 | 392,527 | +742 |
| inrt-v6.8.1-arm64-v8a.apk arsc es | 385,727 | 386,406 | +679 |
| inrt-v6.8.1-arm64-v8a.apk arsc zh | 290,505 | 291,009 | +504 |
| inrt-v6.8.1-arm64-v8a.apk arsc zh-TW | 237,492 | 237,984 | +492 |
| inrt-v6.8.1-arm64-v8a.apk arsc zh-HK | 229,029 | 229,500 | +471 |
| inrt-v6.8.1-arm64-v8a.apk arsc en | 113,576 | 113,676 | +100 |
| inrt-v6.8.1-universal.apk | 40,481,800 | 33,779,535 | -6702265 |
| inrt-v6.8.1-universal.apk resources.arsc | 5,310,152 | 5,317,420 | +7268 |
| inrt-v6.8.1-universal.apk arsc (default) | 897,238 | 897,438 | +200 |
| inrt-v6.8.1-universal.apk arsc ru | 540,903 | 541,892 | +989 |
| inrt-v6.8.1-universal.apk arsc ar | 456,425 | 457,187 | +762 |
| inrt-v6.8.1-universal.apk arsc ja | 432,829 | 433,610 | +781 |
| inrt-v6.8.1-universal.apk arsc ko | 396,996 | 397,649 | +653 |
| inrt-v6.8.1-universal.apk arsc fr | 391,785 | 392,527 | +742 |
| inrt-v6.8.1-universal.apk arsc es | 385,727 | 386,406 | +679 |
| inrt-v6.8.1-universal.apk arsc zh | 290,505 | 291,009 | +504 |
| inrt-v6.8.1-universal.apk arsc zh-TW | 237,492 | 237,984 | +492 |
| inrt-v6.8.1-universal.apk arsc zh-HK | 229,029 | 229,500 | +471 |
| inrt-v6.8.1-universal.apk arsc en | 113,576 | 113,676 | +100 |

## 原始报告

下面是 `apk_size_report.py` 对模板的完整输出.

生成时间: 2026-11-19 00:50

压缩 / 原始均为 MiB. DEX 包大小为 apkanalyzer `dex packages` 归属到包的原始字节 (不含共享的字符串池 / 类型表), 与 DEX 文件原始大小不等; DEX 文件在 APK 中约按 0.39 倍压缩, 移除一个包的 APK 收益以 0.39 倍归属字节为保守下限.

### inrt-v6.8.1-arm64-v8a.apk

- 路径: `E:/.cache/slim-p2-runtime-host/app/build/outputs/apk/inrt/release/inrt-v6.8.1-arm64-v8a.apk`
- SHA-256: `8af58faee4ef449001e7ba6f28590fb727da5792d53eed30887e8a43003141ac`

| 指标 | 值 |
| --- | ---: |
| APK 字节 | 32,559,785 |
| APK MiB | 31.05 |
| 条目数 | 3796 |
| 压缩合计 MiB | 30.62 |
| 原始合计 MiB | 71.99 |
| DEX 文件数 | 8 |
| DEX 包归属原始 MiB | 33.17 |
| DEX 定义方法数 | 335,955 |
| DEX 引用方法数 | 365,915 |

#### 顶层构成 (压缩 >= 16 KiB 或基线中存在)

| 组 | 压缩 MiB | 原始 MiB | 文件数 |
| --- | ---: | ---: | ---: |
| dex | 22.56 | 60.99 | 8 |
| resources.arsc | 5.07 | 5.07 | 1 |
| res | 2.05 | 3.23 | 3021 |
| lib/arm64-v8a | 0.39 | 1.23 | 6 |
| other/org/mozilla/javascript | 0.12 | 0.43 | 13 |
| other/org/joda/time | 0.12 | 0.19 | 484 |
| assets/(root files) | 0.09 | 0.17 | 3 |
| META-INF | 0.04 | 0.10 | 206 |
| other/okhttp3/internal | 0.04 | 0.04 | 2 |
| other/(root files) | 0.03 | 0.09 | 3 |
| assets/ui | 0.02 | 0.10 | 1 |
| other/org/eclipse/paho | 0.02 | 0.04 | 17 |

#### DEX 包 (深度 <= 4 且 >= 60 KiB, 或关注列表)

| 包 | 定义方法 | 原始 MiB |
| --- | ---: | ---: |
| org | 208,213 | 20.95 |
| org.autojs | 176,654 | 18.36 |
| org.autojs.autojs | 160,600 | 16.53 |
| org.autojs.autojs.core | 63,364 | 6.49 |
| androidx | 40,779 | 3.91 |
| org.autojs.autojs.runtime | 36,651 | 3.56 |
| com | 29,880 | 2.93 |
| org.autojs.autojs.ui | 27,770 | 2.73 |
| kotlin | 26,845 | 2.36 |
| org.autojs.autojs.engine | 12,478 | 1.65 |
| org.autojs.plugin | 14,801 | 1.54 |
| org.mozilla | 14,477 | 1.47 |
| com.google | 15,289 | 1.47 |
| kotlin.reflect | 16,440 | 1.44 |
| kotlin.reflect.jvm | 16,117 | 1.41 |
| kotlin.reflect.jvm.internal | 16,085 | 1.41 |
| org.mozilla.javascript | 13,923 | 1.28 |
| com.google.android | 12,110 | 1.05 |
| com.google.android.material | 11,597 | 1.00 |
| io | 10,873 | 0.98 |
| io.reactivex | 9,827 | 0.86 |
| io.reactivex.internal | 7,221 | 0.67 |
| androidx.constraintlayout | 4,723 | 0.66 |
| kotlinx | 6,922 | 0.59 |
| io.reactivex.internal.operators | 6,096 | 0.58 |
| org.autojs.autojs.theme | 5,696 | 0.58 |
| androidx.core | 7,251 | 0.56 |
| kotlinx.coroutines | 5,259 | 0.47 |
| com.legacy | 4,399 | 0.46 |
| com.legacy.android | 4,399 | 0.46 |
| kotlin.collections | 4,476 | 0.44 |
| com.legacy.android.dx | 4,044 | 0.43 |
| androidx.appcompat | 4,545 | 0.39 |
| androidx.collection | 3,335 | 0.36 |
| androidx.constraintlayout.core | 2,787 | 0.36 |
| org.joda | 4,501 | 0.33 |
| org.joda.time | 4,501 | 0.33 |
| j$ | 3,302 | 0.32 |
| org.opencv | 6,649 | 0.31 |
| com.bumptech | 3,672 | 0.30 |
| com.bumptech.glide | 3,672 | 0.30 |
| com.google.zxing | 1,907 | 0.30 |
| org.autojs.autojs6 | 1,253 | 0.28 |
| org.autojs.autojs.util | 2,257 | 0.28 |
| okhttp3 | 2,759 | 0.27 |
| androidx.work | 2,736 | 0.27 |
| org.jsoup | 2,609 | 0.23 |
| j$.time | 1,907 | 0.22 |
| androidx.appcompat.widget | 2,472 | 0.21 |
| androidx.recyclerview | 2,160 | 0.21 |
| androidx.recyclerview.widget | 2,154 | 0.21 |
| org.autojs.autojs.model | 1,808 | 0.21 |
| androidx.room | 2,193 | 0.21 |
| com.android | 1,633 | 0.20 |
| com.android.apksig | 1,632 | 0.20 |
| androidx.work.impl | 1,856 | 0.20 |
| com.bumptech.glide.load | 2,205 | 0.18 |
| androidx.window | 2,015 | 0.18 |
| okhttp3.internal | 1,539 | 0.17 |
| androidx.core.view | 2,337 | 0.16 |
| okio | 1,476 | 0.15 |
| org.mozilla.universalchardet | 303 | 0.15 |
| org.autojs.autojs.storage | 1,486 | 0.15 |
| androidx.fragment | 1,445 | 0.14 |
| org.mozilla.universalchardet.prober | 240 | 0.14 |
| kotlinx.coroutines.flow | 1,476 | 0.14 |
| androidx.fragment.app | 1,438 | 0.14 |
| androidx.constraintlayout.motion | 1,030 | 0.14 |
| org.autojs.autojs.apkbuilder | 1,156 | 0.14 |
| androidx.constraintlayout.motion.widget | 910 | 0.13 |
| org.autojs.plugin.r8compiler | 1,113 | 0.13 |
| org.autojs.plugin.packagearchive | 1,035 | 0.13 |
| com.android.apksig.internal | 937 | 0.12 |
| org.eclipse | 1,369 | 0.12 |
| org.eclipse.paho | 1,369 | 0.12 |
| io.noties | 958 | 0.12 |
| org.autojs.autojs6.databinding | 1,231 | 0.12 |
| kotlinx.serialization | 1,650 | 0.12 |
| androidx.constraintlayout.widget | 562 | 0.12 |
| jackpal | 1,044 | 0.12 |
| jackpal.androidterm | 1,044 | 0.12 |
| com.google.gson | 1,246 | 0.12 |
| androidx.core.app | 1,409 | 0.11 |
| android | 103 | 0.11 |
| org.autojs.autojs.app | 1,231 | 0.11 |
| org.autojs.plugin.compose | 983 | 0.11 |
| org.autojs.plugin.ai | 961 | 0.11 |
| org.autojs.plugin.jvmsource | 889 | 0.11 |
| androidx.constraintlayout.core.widgets | 617 | 0.11 |
| kotlin.text | 1,086 | 0.10 |
| androidx.window.embedding | 1,155 | 0.10 |
| io.noties.markwon | 748 | 0.10 |
| org.autojs.plugin.python | 831 | 0.10 |
| net | 1,048 | 0.10 |
| net.lingala | 1,048 | 0.10 |
| net.lingala.zip4j | 1,048 | 0.10 |
| org.jsoup.parser | 816 | 0.10 |
| org.eclipse.paho.client | 1,084 | 0.10 |
| androidx.constraintlayout.core.motion | 649 | 0.10 |
| kotlinx.coroutines.channels | 900 | 0.09 |
| kotlin.collections.unsigned | 827 | 0.09 |
| androidx.lifecycle | 914 | 0.08 |
| org.autojs.autojs.rhino | 741 | 0.08 |
| androidx.transition | 971 | 0.08 |
| com.afollestad | 814 | 0.08 |
| com.afollestad.materialdialogs | 814 | 0.08 |
| org.autojs.plugin.downloadkit | 730 | 0.08 |
| org.autojs.autojs.pluginclient | 816 | 0.08 |
| org.mozilla.javascript.interpreterv2 | 1,036 | 0.08 |
| androidx.work.impl.model | 660 | 0.08 |
| org.mozilla.javascript.tools | 721 | 0.08 |
| org.autojs.autojs.external | 689 | 0.08 |
| java | 18 | 0.08 |
| org.autojs.plugin.dexcompiler | 688 | 0.08 |
| androidx.emoji2 | 1,000 | 0.07 |
| androidx.appcompat.app | 965 | 0.07 |
| org.mozilla.javascript.ast | 1,048 | 0.07 |
| com.wdullaer | 655 | 0.07 |
| com.wdullaer.materialdatetimepicker | 655 | 0.07 |
| org.autojs.autojs.network | 781 | 0.07 |
| kotlinx.serialization.internal | 1,017 | 0.07 |
| androidx.preference | 828 | 0.07 |
| androidx.constraintlayout.core.state | 605 | 0.07 |
| com.google.gson.internal | 762 | 0.07 |
| org.autojs.autojs.script | 690 | 0.07 |
| androidx.webkit | 939 | 0.07 |
| j$.time.chrono | 606 | 0.07 |
| j$.time.format | 343 | 0.07 |
| androidx.emoji2.text | 888 | 0.07 |
| com.google.zxing.pdf417 | 261 | 0.07 |
| j$.nio | 1,062 | 0.07 |
| org.autojs.plugin.alarm | 672 | 0.07 |
| com.evernote | 653 | 0.06 |
| com.evernote.android | 653 | 0.06 |
| com.evernote.android.job | 653 | 0.06 |
| j$.nio.file | 999 | 0.06 |
| org.opencv.core | 1,103 | 0.06 |
| androidx.activity | 860 | 0.06 |
| org.mozilla.javascript.xmlimpl | 842 | 0.06 |
| ai | 706 | 0.06 |
| ai.onnxruntime | 706 | 0.06 |
| kotlin.io | 620 | 0.06 |
| org.mozilla.javascript.typedarrays | 776 | 0.06 |
| org.joda.time.format | 700 | 0.06 |
| androidx.core.graphics | 647 | 0.06 |
| org.joda.time.chrono | 766 | 0.06 |
| androidx.core.content | 643 | 0.06 |
| org.autojs.autojs.project | 522 | 0.06 |
| org.autojs.plugin.lua | 581 | 0.06 |
| com.google.zxing.oned | 342 | 0.06 |
| retrofit2 | 471 | 0.05 |
| org.commonmark | 663 | 0.05 |
| com.mcal.apksigner | 53 | 0.01 |
| com.android.tools.r8 | 1 | 0.00 |
| org.jline | 0 | 0.00 |
| com.google.common | 1 | 0.00 |
| org.apache.commons.io | 0 | 0.00 |

#### 最大条目 (前 30)

| 压缩 MiB | 原始 MiB | 条目 |
| ---: | ---: | --- |
| 5.07 | 5.07 | resources.arsc |
| 4.07 | 11.30 | classes6.dex |
| 3.95 | 10.87 | classes5.dex |
| 3.75 | 9.94 | classes4.dex |
| 3.72 | 10.27 | classes7.dex |
| 3.57 | 9.16 | classes.dex |
| 3.30 | 9.00 | classes3.dex |
| 0.38 | 1.20 | lib/arm64-v8a/libc++_shared.so |
| 0.19 | 0.45 | classes8.dex |
| 0.09 | 0.16 | assets/roboto_medium.ttf |
| 0.04 | 0.04 | res/GX.png |
| 0.04 | 0.04 | okhttp3/internal/publicsuffix/publicsuffixes.gz |
| 0.03 | 0.03 | res/Y5.png |
| 0.03 | 0.03 | res/ru.png |
| 0.03 | 0.09 | mime.cache |
| 0.03 | 0.03 | res/2A.mp4 |
| 0.02 | 0.02 | res/lD.jpg |
| 0.02 | 0.02 | res/7f.webp |
| 0.02 | 0.02 | res/Ao.webp |
| 0.02 | 0.02 | res/N31.webp |
| 0.02 | 0.10 | assets/ui/android-attrs.json |
| 0.02 | 0.02 | res/K3.png |
| 0.02 | 0.09 | AndroidManifest.xml |
| 0.01 | 0.01 | res/iL.png |
| 0.01 | 0.01 | res/5V.png |
| 0.01 | 0.05 | org/mozilla/javascript/resources/Messages_ru.properties |
| 0.01 | 0.04 | res/4u.txt |
| 0.01 | 0.05 | org/mozilla/javascript/resources/Messages_ja.properties |
| 0.01 | 0.04 | org/mozilla/javascript/resources/Messages_ar.properties |
| 0.01 | 0.01 | res/0K.png |

### inrt-v6.8.1-universal.apk

- 路径: `E:/.cache/slim-p2-runtime-host/app/build/outputs/apk/inrt/release/inrt-v6.8.1-universal.apk`
- SHA-256: `0f34ef167d910a183bf32e3047c4d6d0dfa9e0912a36ccb4a3e382a695214dcc`

| 指标 | 值 |
| --- | ---: |
| APK 字节 | 33,779,535 |
| APK MiB | 32.21 |
| 条目数 | 3814 |
| 压缩合计 MiB | 31.78 |
| 原始合计 MiB | 75.15 |
| DEX 文件数 | 8 |
| DEX 包归属原始 MiB | 33.17 |
| DEX 定义方法数 | 335,955 |
| DEX 引用方法数 | 365,915 |

#### 顶层构成 (压缩 >= 16 KiB 或基线中存在)

| 组 | 压缩 MiB | 原始 MiB | 文件数 |
| --- | ---: | ---: | ---: |
| dex | 22.56 | 60.99 | 8 |
| resources.arsc | 5.07 | 5.07 | 1 |
| res | 2.05 | 3.23 | 3021 |
| lib/x86 | 0.41 | 1.12 | 6 |
| lib/x86_64 | 0.41 | 1.21 | 6 |
| lib/arm64-v8a | 0.39 | 1.23 | 6 |
| lib/armeabi-v7a | 0.34 | 0.83 | 6 |
| other/org/mozilla/javascript | 0.12 | 0.43 | 13 |
| other/org/joda/time | 0.12 | 0.19 | 484 |
| assets/(root files) | 0.09 | 0.17 | 3 |
| META-INF | 0.04 | 0.10 | 206 |
| other/okhttp3/internal | 0.04 | 0.04 | 2 |
| other/(root files) | 0.03 | 0.09 | 3 |
| assets/ui | 0.02 | 0.10 | 1 |
| other/org/eclipse/paho | 0.02 | 0.04 | 17 |

#### 最大条目 (前 30)

| 压缩 MiB | 原始 MiB | 条目 |
| ---: | ---: | --- |
| 5.07 | 5.07 | resources.arsc |
| 4.07 | 11.30 | classes6.dex |
| 3.95 | 10.87 | classes5.dex |
| 3.75 | 9.94 | classes4.dex |
| 3.72 | 10.27 | classes7.dex |
| 3.57 | 9.16 | classes.dex |
| 3.30 | 9.00 | classes3.dex |
| 0.40 | 1.09 | lib/x86/libc++_shared.so |
| 0.39 | 1.17 | lib/x86_64/libc++_shared.so |
| 0.38 | 1.20 | lib/arm64-v8a/libc++_shared.so |
| 0.33 | 0.81 | lib/armeabi-v7a/libc++_shared.so |
| 0.19 | 0.45 | classes8.dex |
| 0.09 | 0.16 | assets/roboto_medium.ttf |
| 0.04 | 0.04 | res/GX.png |
| 0.04 | 0.04 | okhttp3/internal/publicsuffix/publicsuffixes.gz |
| 0.03 | 0.03 | res/Y5.png |
| 0.03 | 0.03 | res/ru.png |
| 0.03 | 0.09 | mime.cache |
| 0.03 | 0.03 | res/2A.mp4 |
| 0.02 | 0.02 | res/lD.jpg |
| 0.02 | 0.02 | res/7f.webp |
| 0.02 | 0.02 | res/Ao.webp |
| 0.02 | 0.02 | res/N31.webp |
| 0.02 | 0.10 | assets/ui/android-attrs.json |
| 0.02 | 0.02 | res/K3.png |
| 0.02 | 0.09 | AndroidManifest.xml |
| 0.01 | 0.01 | res/iL.png |
| 0.01 | 0.01 | res/5V.png |
| 0.01 | 0.05 | org/mozilla/javascript/resources/Messages_ru.properties |
| 0.01 | 0.04 | res/4u.txt |
