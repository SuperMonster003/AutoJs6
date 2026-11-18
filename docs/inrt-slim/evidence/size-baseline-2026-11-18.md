# inrt 体积基线

生成时间: 2026-11-18T19:46:00; 来源: host 7b2a899a4 (6.8.1, VERSION_BUILD 6642) inrtRelease, isolated clone; samples built on device by template plugin 1.2.27+autojs6-6.8.1 (664201, plugin 2455f4e + Runtime Kit v6.8.1+6642)

口径 (roadmap S6): 主指标 arm64-v8a 模板 APK 字节, 副指标 universal 模板与最小样例打包产物. 压缩 / 原始单位 MiB; DEX 归属为 apkanalyzer `dex packages` 的原始字节 (约 0.39 倍折合 APK).

## 模板

| APK | 字节 | MiB | 条目 | DEX 文件 | DEX 原始 MiB | 定义方法 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| inrt-v6.8.1-arm64-v8a.apk | 39,262,046 | 37.44 | 3801 | 10 | 39.74 | 405,861 |
| inrt-v6.8.1-universal.apk | 40,481,800 | 38.61 | 3819 | 10 | 39.74 | 405,861 |

### 分组 (压缩 MiB)

| 组 | inrt-v6.8.1-arm64-v8a.apk | inrt-v6.8.1-universal.apk |
| --- | ---: | ---: |
| DEX | 26.03 | 26.03 |
| resources.arsc | 5.06 | 5.06 |
| resources/ (R8 `new_api_database.ser`) | 2.93 | 2.93 |
| res | 2.05 | 2.05 |
| lib | 0.39 | 1.55 |
| 其余 (assets, 松散资源, 清单, 签名) | 0.55 | 0.55 |

### DEX 归属 (inrt-v6.8.1-arm64-v8a.apk, 原始 MiB)

| 包 | 原始 MiB |
| --- | ---: |
| `org.autojs.autojs` | 16.52 |
| `com.android.tools.r8` | 6.59 |
| `androidx` | 3.90 |
| `kotlin` | 2.36 |
| `kotlin.reflect` | 1.43 |
| `org.autojs.plugin` | 1.53 |
| `org.mozilla` | 1.47 |
| `com.google.android.material` | 1.00 |
| `io.reactivex` | 0.86 |
| `kotlinx` | 0.59 |
| `com.legacy.android.dx` | 0.43 |
| `org.joda` | 0.33 |

## resources.arsc 按语言

### inrt-v6.8.1-arm64-v8a.apk

resources.arsc 5,310,152 字节 (不压缩存储, zip 内 5,310,152 字节), 全局字符串池 2,760,044 字节, 多语言共享的字符串 310,006 字节. 宿主 10 种非默认语言合计可裁 3,475,267 字节 (3.31 MiB), 依赖库独有的 0 种语言合计 0 字节 (0.00 MiB), 默认配置 897,238 字节.

可裁字节 = 该语言的类型块字节 + 只被该语言引用的字符串字节. 列出默认配置, 宿主 10 种语言与可裁字节最大的 10 种依赖库语言.

| 语言 | 可裁字节 | KiB | 类型块 | 独有字符串 (条) | 条目 | 独有 res 文件 (压缩字节) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| (default) | 897,238 | 876.2 | 800,472 | 96,766 (3967) | 17751 | 3011 (2,136,798) |
| ru | 540,903 | 528.2 | 114,684 | 426,219 (4989) | 5369 | 1 (1,696) |
| ar | 456,425 | 445.7 | 111,744 | 344,681 (4885) | 5230 | 1 (1,449) |
| ja | 432,829 | 422.7 | 113,172 | 319,657 (4682) | 5339 | 1 (1,419) |
| ko | 396,996 | 387.7 | 113,292 | 283,704 (4839) | 5345 | 1 (1,366) |
| fr | 391,785 | 382.6 | 113,504 | 278,281 (4702) | 5347 | 1 (1,419) |
| es | 385,727 | 376.7 | 114,208 | 271,519 (4832) | 5373 | 1 (1,353) |
| zh | 290,505 | 283.7 | 107,988 | 182,517 (3829) | 5101 | 1 (1,379) |
| zh-TW | 237,492 | 231.9 | 112,420 | 125,072 (2019) | 5292 | 1 (1,378) |
| zh-HK | 229,029 | 223.7 | 110,060 | 118,969 (1853) | 5229 | 1 (1,380) |
| en | 113,576 | 110.9 | 110,952 | 2,624 (78) | 5266 | 1 (1,038) |

### inrt-v6.8.1-universal.apk

resources.arsc 5,310,152 字节 (不压缩存储, zip 内 5,310,152 字节), 全局字符串池 2,760,044 字节, 多语言共享的字符串 310,006 字节. 宿主 10 种非默认语言合计可裁 3,475,267 字节 (3.31 MiB), 依赖库独有的 0 种语言合计 0 字节 (0.00 MiB), 默认配置 897,238 字节.

可裁字节 = 该语言的类型块字节 + 只被该语言引用的字符串字节. 列出默认配置, 宿主 10 种语言与可裁字节最大的 10 种依赖库语言.

| 语言 | 可裁字节 | KiB | 类型块 | 独有字符串 (条) | 条目 | 独有 res 文件 (压缩字节) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| (default) | 897,238 | 876.2 | 800,472 | 96,766 (3967) | 17751 | 3011 (2,136,798) |
| ru | 540,903 | 528.2 | 114,684 | 426,219 (4989) | 5369 | 1 (1,696) |
| ar | 456,425 | 445.7 | 111,744 | 344,681 (4885) | 5230 | 1 (1,449) |
| ja | 432,829 | 422.7 | 113,172 | 319,657 (4682) | 5339 | 1 (1,419) |
| ko | 396,996 | 387.7 | 113,292 | 283,704 (4839) | 5345 | 1 (1,366) |
| fr | 391,785 | 382.6 | 113,504 | 278,281 (4702) | 5347 | 1 (1,419) |
| es | 385,727 | 376.7 | 114,208 | 271,519 (4832) | 5373 | 1 (1,353) |
| zh | 290,505 | 283.7 | 107,988 | 182,517 (3829) | 5101 | 1 (1,379) |
| zh-TW | 237,492 | 231.9 | 112,420 | 125,072 (2019) | 5292 | 1 (1,378) |
| zh-HK | 229,029 | 223.7 | 110,060 | 118,969 (1853) | 5229 | 1 (1,380) |
| en | 113,576 | 110.9 | 110,952 | 2,624 (78) | 5266 | 1 (1,038) |

## 打包样例

| 样例 | APK | 字节 | MiB | DEX | resources.arsc | res | lib |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| minimal (arm64, default options, G8441 API 28) | BH900ASK9E-minimal.apk | 39,490,491 | 37.66 | 26.03 | 5.06 | 2.03 | 0.39 |
| minimal (arm64, default options, Redmi API 33) | bek749scrwv4wo8h-minimal.apk | 39,482,299 | 37.65 | 26.03 | 5.06 | 2.03 | 0.39 |
| smoke (arm64, default options, Redmi API 33) | bek749scrwv4wo8h-smoke.apk | 39,490,642 | 37.66 | 26.03 | 5.06 | 2.03 | 0.39 |

## 原始报告

下面是 `apk_size_report.py` 对模板的完整输出.

生成时间: 2026-11-18 19:46

压缩 / 原始均为 MiB. DEX 包大小为 apkanalyzer `dex packages` 归属到包的原始字节 (不含共享的字符串池 / 类型表), 与 DEX 文件原始大小不等; DEX 文件在 APK 中约按 0.39 倍压缩, 移除一个包的 APK 收益以 0.39 倍归属字节为保守下限.

### inrt-v6.8.1-arm64-v8a.apk

- 路径: `E:/.cache/inrt-slim-p0-host/app/build/outputs/apk/inrt/release/inrt-v6.8.1-arm64-v8a.apk`
- SHA-256: `6b95e5f17372d975ce09cb730ca597adac4936b72181ceff5e53944a86107fb6`

| 指标 | 值 |
| --- | ---: |
| APK 字节 | 39,262,046 |
| APK MiB | 37.44 |
| 条目数 | 3801 |
| 压缩合计 MiB | 37.01 |
| 原始合计 MiB | 86.80 |
| DEX 文件数 | 10 |
| DEX 包归属原始 MiB | 39.74 |
| DEX 定义方法数 | 405,861 |
| DEX 引用方法数 | 436,188 |

#### 顶层构成 (压缩 >= 16 KiB 或基线中存在)

| 组 | 压缩 MiB | 原始 MiB | 文件数 |
| --- | ---: | ---: | ---: |
| dex | 26.03 | 69.42 | 10 |
| resources.arsc | 5.06 | 5.06 | 1 |
| other/resources | 2.93 | 6.38 | 1 |
| res | 2.05 | 3.23 | 3021 |
| lib/arm64-v8a | 0.39 | 1.23 | 6 |
| other/org/mozilla/javascript | 0.12 | 0.43 | 13 |
| other/org/joda/time | 0.12 | 0.19 | 484 |
| assets/(root files) | 0.09 | 0.17 | 3 |
| META-INF | 0.04 | 0.10 | 207 |
| other/okhttp3/internal | 0.04 | 0.04 | 2 |
| other/(root files) | 0.03 | 0.09 | 4 |
| assets/ui | 0.02 | 0.10 | 1 |
| other/org/eclipse/paho | 0.02 | 0.04 | 17 |

#### DEX 包 (深度 <= 4 且 >= 60 KiB, 或关注列表)

| 包 | 定义方法 | 原始 MiB |
| --- | ---: | ---: |
| org | 207,958 | 20.93 |
| org.autojs | 176,401 | 18.34 |
| org.autojs.autojs | 160,419 | 16.52 |
| com | 100,100 | 9.52 |
| com.android | 71,853 | 6.79 |
| com.android.tools | 70,221 | 6.59 |
| com.android.tools.r8 | 70,221 | 6.59 |
| org.autojs.autojs.core | 63,253 | 6.48 |
| androidx | 40,679 | 3.90 |
| org.autojs.autojs.runtime | 36,651 | 3.57 |
| org.autojs.autojs.ui | 27,768 | 2.72 |
| kotlin | 26,848 | 2.36 |
| org.autojs.autojs.engine | 12,478 | 1.66 |
| org.autojs.plugin | 14,729 | 1.53 |
| com.google | 15,289 | 1.47 |
| org.mozilla | 14,477 | 1.47 |
| kotlin.reflect | 16,440 | 1.43 |
| kotlin.reflect.jvm | 16,117 | 1.41 |
| kotlin.reflect.jvm.internal | 16,085 | 1.40 |
| org.mozilla.javascript | 13,923 | 1.28 |
| com.google.android | 12,110 | 1.05 |
| com.google.android.material | 11,597 | 1.00 |
| io | 10,871 | 0.98 |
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
| com.google.zxing | 1,907 | 0.30 |
| com.bumptech | 3,672 | 0.30 |
| com.bumptech.glide | 3,672 | 0.30 |
| org.autojs.autojs6 | 1,253 | 0.28 |
| org.autojs.autojs.util | 2,257 | 0.27 |
| okhttp3 | 2,759 | 0.27 |
| androidx.work | 2,736 | 0.26 |
| org.jsoup | 2,607 | 0.23 |
| j$.time | 1,907 | 0.22 |
| androidx.appcompat.widget | 2,472 | 0.21 |
| androidx.recyclerview | 2,160 | 0.21 |
| androidx.recyclerview.widget | 2,154 | 0.21 |
| org.autojs.autojs.model | 1,808 | 0.21 |
| androidx.room | 2,193 | 0.21 |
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
| kotlinx.coroutines.flow | 1,476 | 0.14 |
| org.mozilla.universalchardet.prober | 240 | 0.14 |
| androidx.fragment.app | 1,438 | 0.14 |
| androidx.constraintlayout.motion | 1,030 | 0.14 |
| org.autojs.autojs.apkbuilder | 1,122 | 0.13 |
| androidx.constraintlayout.motion.widget | 910 | 0.13 |
| org.autojs.plugin.r8compiler | 1,113 | 0.13 |
| org.autojs.plugin.packagearchive | 1,035 | 0.13 |
| com.android.apksig.internal | 937 | 0.12 |
| org.eclipse | 1,369 | 0.12 |
| org.eclipse.paho | 1,369 | 0.12 |
| io.noties | 956 | 0.12 |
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
| java | 19 | 0.09 |
| kotlin.collections.unsigned | 827 | 0.09 |
| androidx.lifecycle | 914 | 0.08 |
| com.afollestad | 814 | 0.08 |
| com.afollestad.materialdialogs | 814 | 0.08 |
| org.autojs.plugin.downloadkit | 730 | 0.08 |
| org.autojs.autojs.rhino | 707 | 0.08 |
| org.autojs.autojs.pluginclient | 816 | 0.08 |
| androidx.transition | 871 | 0.08 |
| org.mozilla.javascript.interpreterv2 | 1,036 | 0.08 |
| androidx.work.impl.model | 660 | 0.08 |
| org.mozilla.javascript.tools | 721 | 0.08 |
| org.autojs.autojs.external | 689 | 0.08 |
| org.autojs.plugin.dexcompiler | 688 | 0.08 |
| androidx.emoji2 | 1,000 | 0.07 |
| androidx.appcompat.app | 965 | 0.07 |
| org.mozilla.javascript.ast | 1,048 | 0.07 |
| com.wdullaer | 655 | 0.07 |
| com.wdullaer.materialdatetimepicker | 655 | 0.07 |
| org.autojs.autojs.network | 781 | 0.07 |
| kotlinx.serialization.internal | 1,017 | 0.07 |
| androidx.preference | 828 | 0.07 |
| com.google.gson.internal | 762 | 0.07 |
| androidx.constraintlayout.core.state | 605 | 0.07 |
| org.autojs.autojs.script | 690 | 0.07 |
| androidx.webkit | 939 | 0.07 |
| j$.time.chrono | 606 | 0.07 |
| j$.time.format | 343 | 0.07 |
| j$.nio | 1,095 | 0.07 |
| androidx.emoji2.text | 888 | 0.07 |
| com.google.zxing.pdf417 | 261 | 0.07 |
| org.autojs.plugin.alarm | 672 | 0.07 |
| j$.nio.file | 1,032 | 0.06 |
| com.evernote | 653 | 0.06 |
| com.evernote.android | 653 | 0.06 |
| com.evernote.android.job | 653 | 0.06 |
| androidx.activity | 860 | 0.06 |
| org.opencv.core | 1,103 | 0.06 |
| org.mozilla.javascript.xmlimpl | 842 | 0.06 |
| ai | 706 | 0.06 |
| ai.onnxruntime | 706 | 0.06 |
| kotlin.io | 620 | 0.06 |
| org.joda.time.format | 700 | 0.06 |
| androidx.core.graphics | 647 | 0.06 |
| org.joda.time.chrono | 766 | 0.06 |
| org.mozilla.javascript.typedarrays | 776 | 0.06 |
| androidx.core.content | 643 | 0.06 |
| org.autojs.autojs.project | 522 | 0.06 |
| org.autojs.plugin.lua | 581 | 0.06 |
| com.google.zxing.oned | 342 | 0.06 |
| org.commonmark | 663 | 0.05 |
| retrofit2 | 475 | 0.05 |
| com.mcal.apksigner | 53 | 0.01 |
| org.jline | 0 | 0.00 |
| com.google.common | 1 | 0.00 |
| org.apache.commons.io | 0 | 0.00 |

#### 最大条目 (前 30)

| 压缩 MiB | 原始 MiB | 条目 |
| ---: | ---: | --- |
| 5.06 | 5.06 | resources.arsc |
| 4.16 | 11.63 | classes7.dex |
| 4.10 | 11.14 | classes6.dex |
| 3.80 | 10.36 | classes5.dex |
| 3.62 | 9.91 | classes8.dex |
| 3.37 | 8.73 | classes.dex |
| 3.26 | 8.61 | classes4.dex |
| 3.13 | 7.54 | classes3.dex |
| 2.93 | 6.38 | resources/new_api_database.ser |
| 0.39 | 1.03 | classes9.dex |
| 0.38 | 1.20 | lib/arm64-v8a/libc++_shared.so |
| 0.20 | 0.46 | classes10.dex |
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

### inrt-v6.8.1-universal.apk

- 路径: `E:/.cache/inrt-slim-p0-host/app/build/outputs/apk/inrt/release/inrt-v6.8.1-universal.apk`
- SHA-256: `4686f64436d62522cda4e7f50d29a52d187e298c4ac613411f21f66a1c6d38cf`

| 指标 | 值 |
| --- | ---: |
| APK 字节 | 40,481,800 |
| APK MiB | 38.61 |
| 条目数 | 3819 |
| 压缩合计 MiB | 38.18 |
| 原始合计 MiB | 89.96 |
| DEX 文件数 | 10 |
| DEX 包归属原始 MiB | 39.74 |
| DEX 定义方法数 | 405,861 |
| DEX 引用方法数 | 436,188 |

#### 顶层构成 (压缩 >= 16 KiB 或基线中存在)

| 组 | 压缩 MiB | 原始 MiB | 文件数 |
| --- | ---: | ---: | ---: |
| dex | 26.03 | 69.42 | 10 |
| resources.arsc | 5.06 | 5.06 | 1 |
| other/resources | 2.93 | 6.38 | 1 |
| res | 2.05 | 3.23 | 3021 |
| lib/x86 | 0.41 | 1.12 | 6 |
| lib/x86_64 | 0.41 | 1.21 | 6 |
| lib/arm64-v8a | 0.39 | 1.23 | 6 |
| lib/armeabi-v7a | 0.34 | 0.83 | 6 |
| other/org/mozilla/javascript | 0.12 | 0.43 | 13 |
| other/org/joda/time | 0.12 | 0.19 | 484 |
| assets/(root files) | 0.09 | 0.17 | 3 |
| META-INF | 0.04 | 0.10 | 207 |
| other/okhttp3/internal | 0.04 | 0.04 | 2 |
| other/(root files) | 0.03 | 0.09 | 4 |
| assets/ui | 0.02 | 0.10 | 1 |
| other/org/eclipse/paho | 0.02 | 0.04 | 17 |

#### 最大条目 (前 30)

| 压缩 MiB | 原始 MiB | 条目 |
| ---: | ---: | --- |
| 5.06 | 5.06 | resources.arsc |
| 4.16 | 11.63 | classes7.dex |
| 4.10 | 11.14 | classes6.dex |
| 3.80 | 10.36 | classes5.dex |
| 3.62 | 9.91 | classes8.dex |
| 3.37 | 8.73 | classes.dex |
| 3.26 | 8.61 | classes4.dex |
| 3.13 | 7.54 | classes3.dex |
| 2.93 | 6.38 | resources/new_api_database.ser |
| 0.40 | 1.09 | lib/x86/libc++_shared.so |
| 0.39 | 1.17 | lib/x86_64/libc++_shared.so |
| 0.39 | 1.03 | classes9.dex |
| 0.38 | 1.20 | lib/arm64-v8a/libc++_shared.so |
| 0.33 | 0.81 | lib/armeabi-v7a/libc++_shared.so |
| 0.20 | 0.46 | classes10.dex |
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
