# inrt 体积基线

生成时间: 2026-11-19T18:18:59; 来源: host clone slim-regress (a92542844, 6.8.1, VERSION_BUILD 6642) Runtime Kit template.apk (inrtRelease); samples from Redmi API 33 with template plugin 917294e debug

口径 (roadmap S6): 主指标 arm64-v8a 模板 APK 字节, 副指标 universal 模板与最小样例打包产物. 压缩 / 原始单位 MiB; DEX 归属为 apkanalyzer `dex packages` 的原始字节 (约 0.39 倍折合 APK).

## 模板

| APK | 字节 | MiB | 条目 | DEX 文件 | DEX 原始 MiB | 定义方法 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| inrt-v6.8.1-arm64-v8a.apk | 32,710,973 | 31.20 | 3795 | 8 | 33.26 | 336,757 |
| inrt-v6.8.1-universal.apk | 33,930,731 | 32.36 | 3813 | 8 | 33.26 | 336,757 |

### 分组 (压缩 MiB)

| 组 | inrt-v6.8.1-arm64-v8a.apk | inrt-v6.8.1-universal.apk |
| --- | ---: | ---: |
| DEX | 22.64 | 22.64 |
| resources.arsc | 5.14 | 5.14 |
| resources/ (R8 `new_api_database.ser`) | 0.00 | 0.00 |
| res | 2.05 | 2.05 |
| lib | 0.39 | 1.55 |
| 其余 (assets, 松散资源, 清单, 签名) | 0.54 | 0.54 |

### DEX 归属 (inrt-v6.8.1-arm64-v8a.apk, 原始 MiB)

| 包 | 原始 MiB |
| --- | ---: |
| `org.autojs.autojs` | 16.67 |
| `com.android.tools.r8` | 0.00 |
| `androidx` | 3.91 |
| `kotlin` | 2.36 |
| `kotlin.reflect` | 1.44 |
| `org.autojs.plugin` | 1.54 |
| `org.mozilla` | 1.47 |
| `com.google.android.material` | 0.99 |
| `io.reactivex` | 0.86 |
| `kotlinx` | 0.59 |
| `com.legacy.android.dx` | 0.43 |
| `org.joda` | 0.33 |

## resources.arsc 按语言

### inrt-v6.8.1-arm64-v8a.apk

resources.arsc 5,391,544 字节 (不压缩存储, zip 内 5,391,544 字节), 全局字符串池 2,818,712 字节, 多语言共享的字符串 315,477 字节. 宿主 10 种非默认语言合计可裁 3,543,107 字节 (3.38 MiB), 依赖库独有的 0 种语言合计 0 字节 (0.00 MiB), 默认配置 899,888 字节.

可裁字节 = 该语言的类型块字节 + 只被该语言引用的字符串字节. 列出默认配置, 宿主 10 种语言与可裁字节最大的 10 种依赖库语言.

| 语言 | 可裁字节 | KiB | 类型块 | 独有字符串 (条) | 条目 | 独有 res 文件 (压缩字节) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| (default) | 899,888 | 878.8 | 803,164 | 96,724 (3966) | 17883 | 3010 (2,138,258) |
| ru | 551,182 | 538.3 | 116,144 | 435,038 (5056) | 5442 | 1 (1,696) |
| ar | 465,247 | 454.3 | 113,204 | 352,043 (4954) | 5303 | 1 (1,449) |
| ja | 441,314 | 431.0 | 114,632 | 326,682 (4747) | 5412 | 1 (1,419) |
| ko | 404,582 | 395.1 | 114,752 | 289,830 (4905) | 5418 | 1 (1,366) |
| fr | 399,348 | 390.0 | 114,964 | 284,384 (4769) | 5420 | 1 (1,419) |
| es | 393,215 | 384.0 | 115,668 | 277,547 (4901) | 5446 | 1 (1,353) |
| zh | 295,937 | 289.0 | 109,448 | 186,489 (3889) | 5174 | 1 (1,379) |
| zh-TW | 243,047 | 237.4 | 113,880 | 129,167 (2074) | 5365 | 1 (1,378) |
| zh-HK | 234,199 | 228.7 | 111,520 | 122,679 (1900) | 5302 | 1 (1,380) |
| en | 115,036 | 112.3 | 112,412 | 2,624 (78) | 5339 | 1 (1,038) |

### inrt-v6.8.1-universal.apk

resources.arsc 5,391,544 字节 (不压缩存储, zip 内 5,391,544 字节), 全局字符串池 2,818,712 字节, 多语言共享的字符串 315,477 字节. 宿主 10 种非默认语言合计可裁 3,543,107 字节 (3.38 MiB), 依赖库独有的 0 种语言合计 0 字节 (0.00 MiB), 默认配置 899,888 字节.

可裁字节 = 该语言的类型块字节 + 只被该语言引用的字符串字节. 列出默认配置, 宿主 10 种语言与可裁字节最大的 10 种依赖库语言.

| 语言 | 可裁字节 | KiB | 类型块 | 独有字符串 (条) | 条目 | 独有 res 文件 (压缩字节) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| (default) | 899,888 | 878.8 | 803,164 | 96,724 (3966) | 17883 | 3010 (2,138,258) |
| ru | 551,182 | 538.3 | 116,144 | 435,038 (5056) | 5442 | 1 (1,696) |
| ar | 465,247 | 454.3 | 113,204 | 352,043 (4954) | 5303 | 1 (1,449) |
| ja | 441,314 | 431.0 | 114,632 | 326,682 (4747) | 5412 | 1 (1,419) |
| ko | 404,582 | 395.1 | 114,752 | 289,830 (4905) | 5418 | 1 (1,366) |
| fr | 399,348 | 390.0 | 114,964 | 284,384 (4769) | 5420 | 1 (1,419) |
| es | 393,215 | 384.0 | 115,668 | 277,547 (4901) | 5446 | 1 (1,353) |
| zh | 295,937 | 289.0 | 109,448 | 186,489 (3889) | 5174 | 1 (1,379) |
| zh-TW | 243,047 | 237.4 | 113,880 | 129,167 (2074) | 5365 | 1 (1,378) |
| zh-HK | 234,199 | 228.7 | 111,520 | 122,679 (1900) | 5302 | 1 (1,380) |
| en | 115,036 | 112.3 | 112,412 | 2,624 (78) | 5339 | 1 (1,038) |

## 打包样例

| 样例 | APK | 字节 | MiB | DEX | resources.arsc | res | lib |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| minimal-default | bek749scrwv4wo8h-minimal.apk | 32,936,477 | 31.41 | 22.63 | 5.14 | 2.03 | 0.39 |
| minimal-runtime-dex | bek749scrwv4wo8h-minimal.apk | 39,666,563 | 37.83 | 26.13 | 5.14 | 2.03 | 0.39 |
| minimal-zh-Hans-en | bek749scrwv4wo8h-minimal.apk | 29,716,584 | 28.34 | 22.63 | 2.09 | 2.02 | 0.39 |

## 与早先基线比较 (size-p2.3-2026-11-19.json)

| 项 | 早先 | 现在 | 差 |
| --- | ---: | ---: | ---: |
| inrt-v6.8.1-arm64-v8a.apk | 32,559,785 | 32,710,973 | +151188 |
| inrt-v6.8.1-arm64-v8a.apk resources.arsc | 5,317,420 | 5,391,544 | +74124 |
| inrt-v6.8.1-arm64-v8a.apk arsc (default) | 897,438 | 899,888 | +2450 |
| inrt-v6.8.1-arm64-v8a.apk arsc ru | 541,892 | 551,182 | +9290 |
| inrt-v6.8.1-arm64-v8a.apk arsc ar | 457,187 | 465,247 | +8060 |
| inrt-v6.8.1-arm64-v8a.apk arsc ja | 433,610 | 441,314 | +7704 |
| inrt-v6.8.1-arm64-v8a.apk arsc ko | 397,649 | 404,582 | +6933 |
| inrt-v6.8.1-arm64-v8a.apk arsc fr | 392,527 | 399,348 | +6821 |
| inrt-v6.8.1-arm64-v8a.apk arsc es | 386,406 | 393,215 | +6809 |
| inrt-v6.8.1-arm64-v8a.apk arsc zh | 291,009 | 295,937 | +4928 |
| inrt-v6.8.1-arm64-v8a.apk arsc zh-TW | 237,984 | 243,047 | +5063 |
| inrt-v6.8.1-arm64-v8a.apk arsc zh-HK | 229,500 | 234,199 | +4699 |
| inrt-v6.8.1-arm64-v8a.apk arsc en | 113,676 | 115,036 | +1360 |
| inrt-v6.8.1-universal.apk | 33,779,535 | 33,930,731 | +151196 |
| inrt-v6.8.1-universal.apk resources.arsc | 5,317,420 | 5,391,544 | +74124 |
| inrt-v6.8.1-universal.apk arsc (default) | 897,438 | 899,888 | +2450 |
| inrt-v6.8.1-universal.apk arsc ru | 541,892 | 551,182 | +9290 |
| inrt-v6.8.1-universal.apk arsc ar | 457,187 | 465,247 | +8060 |
| inrt-v6.8.1-universal.apk arsc ja | 433,610 | 441,314 | +7704 |
| inrt-v6.8.1-universal.apk arsc ko | 397,649 | 404,582 | +6933 |
| inrt-v6.8.1-universal.apk arsc fr | 392,527 | 399,348 | +6821 |
| inrt-v6.8.1-universal.apk arsc es | 386,406 | 393,215 | +6809 |
| inrt-v6.8.1-universal.apk arsc zh | 291,009 | 295,937 | +4928 |
| inrt-v6.8.1-universal.apk arsc zh-TW | 237,984 | 243,047 | +5063 |
| inrt-v6.8.1-universal.apk arsc zh-HK | 229,500 | 234,199 | +4699 |
| inrt-v6.8.1-universal.apk arsc en | 113,676 | 115,036 | +1360 |
| sample minimal-default | - | 32,936,477 | - |
| sample minimal-runtime-dex | - | 39,666,563 | - |
| sample minimal-zh-Hans-en | - | 29,716,584 | - |

## 原始报告

下面是 `apk_size_report.py` 对模板的完整输出.

生成时间: 2026-11-19 18:18

压缩 / 原始均为 MiB. DEX 包大小为 apkanalyzer `dex packages` 归属到包的原始字节 (不含共享的字符串池 / 类型表), 与 DEX 文件原始大小不等; DEX 文件在 APK 中约按 0.39 倍压缩, 移除一个包的 APK 收益以 0.39 倍归属字节为保守下限.

### inrt-v6.8.1-arm64-v8a.apk

- 路径: `E:/.cache/user-temp/claude/1eabe96e6648fd85/7aff39a9-17e4-4b84-adbb-aa87767405ad/scratchpad/size/inrt-v6.8.1-arm64-v8a.apk`
- SHA-256: `49d6bb40f85bdc522d311eecb7dbcf6b0188438b1a30c61684f787b5a7798bf2`

| 指标 | 值 |
| --- | ---: |
| APK 字节 | 32,710,973 |
| APK MiB | 31.20 |
| 条目数 | 3795 |
| 压缩合计 MiB | 30.77 |
| 原始合计 MiB | 72.25 |
| DEX 文件数 | 8 |
| DEX 包归属原始 MiB | 33.26 |
| DEX 定义方法数 | 336,757 |
| DEX 引用方法数 | 366,662 |

#### 顶层构成 (压缩 >= 16 KiB 或基线中存在)

| 组 | 压缩 MiB | 原始 MiB | 文件数 |
| --- | ---: | ---: | ---: |
| dex | 22.64 | 61.20 | 8 |
| resources.arsc | 5.14 | 5.14 | 1 |
| res | 2.05 | 3.24 | 3020 |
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
| org | 209,277 | 21.10 |
| org.autojs | 177,718 | 18.50 |
| org.autojs.autojs | 161,658 | 16.67 |
| org.autojs.autojs.core | 63,420 | 6.50 |
| androidx | 40,779 | 3.91 |
| org.autojs.autojs.runtime | 37,073 | 3.62 |
| com | 29,582 | 2.88 |
| org.autojs.autojs.ui | 28,432 | 2.80 |
| kotlin | 26,845 | 2.36 |
| org.autojs.autojs.engine | 12,480 | 1.66 |
| org.autojs.plugin | 14,801 | 1.54 |
| org.mozilla | 14,477 | 1.47 |
| com.google | 15,289 | 1.47 |
| kotlin.reflect | 16,440 | 1.44 |
| kotlin.reflect.jvm | 16,117 | 1.41 |
| kotlin.reflect.jvm.internal | 16,085 | 1.41 |
| org.mozilla.javascript | 13,923 | 1.28 |
| com.google.android | 12,110 | 1.05 |
| com.google.android.material | 11,597 | 0.99 |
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
| j$ | 3,337 | 0.32 |
| org.opencv | 6,649 | 0.31 |
| com.bumptech | 3,672 | 0.30 |
| com.bumptech.glide | 3,672 | 0.30 |
| com.google.zxing | 1,907 | 0.30 |
| org.autojs.autojs6 | 1,259 | 0.29 |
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
| org.autojs.autojs.apkbuilder | 1,204 | 0.14 |
| androidx.fragment | 1,445 | 0.14 |
| org.mozilla.universalchardet.prober | 240 | 0.14 |
| kotlinx.coroutines.flow | 1,476 | 0.14 |
| androidx.fragment.app | 1,438 | 0.14 |
| androidx.constraintlayout.motion | 1,030 | 0.14 |
| androidx.constraintlayout.motion.widget | 910 | 0.13 |
| org.autojs.plugin.r8compiler | 1,113 | 0.13 |
| org.autojs.plugin.packagearchive | 1,035 | 0.13 |
| com.android.apksig.internal | 937 | 0.12 |
| org.eclipse | 1,369 | 0.12 |
| org.eclipse.paho | 1,369 | 0.12 |
| org.autojs.autojs6.databinding | 1,237 | 0.12 |
| io.noties | 958 | 0.12 |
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
| org.autojs.autojs.pluginclient | 971 | 0.10 |
| kotlinx.coroutines.channels | 900 | 0.09 |
| kotlin.collections.unsigned | 827 | 0.09 |
| androidx.lifecycle | 914 | 0.08 |
| org.autojs.autojs.rhino | 741 | 0.08 |
| androidx.transition | 971 | 0.08 |
| com.afollestad | 814 | 0.08 |
| com.afollestad.materialdialogs | 814 | 0.08 |
| org.autojs.plugin.downloadkit | 730 | 0.08 |
| org.mozilla.javascript.interpreterv2 | 1,036 | 0.08 |
| androidx.work.impl.model | 660 | 0.08 |
| org.mozilla.javascript.tools | 721 | 0.08 |
| java | 19 | 0.08 |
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
| j$.nio | 1,095 | 0.07 |
| j$.time.chrono | 606 | 0.07 |
| j$.time.format | 343 | 0.07 |
| androidx.emoji2.text | 888 | 0.07 |
| com.google.zxing.pdf417 | 261 | 0.07 |
| j$.nio.file | 1,032 | 0.07 |
| org.autojs.plugin.alarm | 672 | 0.07 |
| com.evernote | 653 | 0.06 |
| com.evernote.android | 653 | 0.06 |
| com.evernote.android.job | 653 | 0.06 |
| androidx.activity | 860 | 0.06 |
| org.opencv.core | 1,103 | 0.06 |
| org.mozilla.javascript.xmlimpl | 842 | 0.06 |
| org.autojs.autojs.project | 546 | 0.06 |
| ai | 706 | 0.06 |
| ai.onnxruntime | 706 | 0.06 |
| kotlin.io | 620 | 0.06 |
| org.mozilla.javascript.typedarrays | 776 | 0.06 |
| org.joda.time.format | 700 | 0.06 |
| androidx.core.graphics | 647 | 0.06 |
| org.joda.time.chrono | 766 | 0.06 |
| androidx.core.content | 643 | 0.06 |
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
| 5.14 | 5.14 | resources.arsc |
| 4.14 | 11.58 | classes6.dex |
| 4.00 | 10.97 | classes5.dex |
| 3.73 | 9.88 | classes4.dex |
| 3.71 | 10.16 | classes7.dex |
| 3.59 | 9.22 | classes.dex |
| 3.27 | 8.93 | classes3.dex |
| 0.38 | 1.20 | lib/arm64-v8a/libc++_shared.so |
| 0.20 | 0.46 | classes8.dex |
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
| 0.01 | 0.01 | res/iL.png |
| 0.01 | 0.01 | res/5V.png |
| 0.01 | 0.05 | org/mozilla/javascript/resources/Messages_ru.properties |
| 0.01 | 0.04 | res/4u.txt |
| 0.01 | 0.05 | org/mozilla/javascript/resources/Messages_ja.properties |
| 0.01 | 0.04 | org/mozilla/javascript/resources/Messages_ar.properties |
| 0.01 | 0.01 | res/0K.png |
| 0.01 | 0.04 | org/mozilla/javascript/resources/Messages_fr.properties |

### inrt-v6.8.1-universal.apk

- 路径: `E:/.cache/user-temp/claude/1eabe96e6648fd85/7aff39a9-17e4-4b84-adbb-aa87767405ad/scratchpad/size/inrt-v6.8.1-universal.apk`
- SHA-256: `8388447b14c408237cd64c865d85ebe36f01dcab772c4225f2e4181c734fd144`

| 指标 | 值 |
| --- | ---: |
| APK 字节 | 33,930,731 |
| APK MiB | 32.36 |
| 条目数 | 3813 |
| 压缩合计 MiB | 31.93 |
| 原始合计 MiB | 75.41 |
| DEX 文件数 | 8 |
| DEX 包归属原始 MiB | 33.26 |
| DEX 定义方法数 | 336,757 |
| DEX 引用方法数 | 366,662 |

#### 顶层构成 (压缩 >= 16 KiB 或基线中存在)

| 组 | 压缩 MiB | 原始 MiB | 文件数 |
| --- | ---: | ---: | ---: |
| dex | 22.64 | 61.20 | 8 |
| resources.arsc | 5.14 | 5.14 | 1 |
| res | 2.05 | 3.24 | 3020 |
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
| 5.14 | 5.14 | resources.arsc |
| 4.14 | 11.58 | classes6.dex |
| 4.00 | 10.97 | classes5.dex |
| 3.73 | 9.88 | classes4.dex |
| 3.71 | 10.16 | classes7.dex |
| 3.59 | 9.22 | classes.dex |
| 3.27 | 8.93 | classes3.dex |
| 0.40 | 1.09 | lib/x86/libc++_shared.so |
| 0.39 | 1.17 | lib/x86_64/libc++_shared.so |
| 0.38 | 1.20 | lib/arm64-v8a/libc++_shared.so |
| 0.33 | 0.81 | lib/armeabi-v7a/libc++_shared.so |
| 0.20 | 0.46 | classes8.dex |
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
| 0.01 | 0.01 | res/iL.png |
| 0.01 | 0.01 | res/5V.png |
| 0.01 | 0.05 | org/mozilla/javascript/resources/Messages_ru.properties |
| 0.01 | 0.04 | res/4u.txt |
| 0.01 | 0.05 | org/mozilla/javascript/resources/Messages_ja.properties |
