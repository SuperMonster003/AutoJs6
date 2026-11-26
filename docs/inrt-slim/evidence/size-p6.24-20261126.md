# inrt 体积基线

生成时间: 2026-11-26T20:05:40; 来源: P6.24 on 9929409da (local build)

口径 (roadmap S6): 主指标 arm64-v8a 模板 APK 字节, 副指标 universal 模板与最小样例打包产物. 压缩 / 原始单位 MiB; DEX 归属为 apkanalyzer `dex packages` 的定义字节 (不含共享的字符串, 类型, 方法与字段表), 折合 APK 时乘模板表的 "压缩 DEX / 定义字节" (每次实测, 不用固定系数; P4.3 实测 0.685).

## 模板

| APK | 字节 | MiB | 条目 | DEX 文件 | DEX 原始 MiB | 定义方法 | 压缩 DEX / 定义字节 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| inrt-v6.8.1-universal.apk | 26,611,568 | 25.38 | 3381 | 7 | 27.18 | 281,058 | 0.677 |

### 分组 (压缩 MiB)

| 组 | inrt-v6.8.1-universal.apk |
| --- | ---: |
| DEX | 18.39 |
| resources.arsc | 2.90 |
| resources/ (R8 `new_api_database.ser`) | 0.00 |
| res | 1.60 |
| lib | 1.55 |
| 其余 (assets, 松散资源, 清单, 签名) | 0.54 |

### DEX 归属 (inrt-v6.8.1-universal.apk, 原始 MiB)

| 包 | 原始 MiB |
| --- | ---: |
| `org.autojs.autojs` | 11.97 |
| `com.android.tools.r8` | 0.00 |
| `androidx` | 3.91 |
| `kotlin` | 2.37 |
| `kotlin.reflect` | 1.45 |
| `org.autojs.plugin` | 1.06 |
| `org.mozilla` | 1.47 |
| `com.google.android.material` | 0.99 |
| `io.reactivex` | 0.86 |
| `kotlinx` | 0.59 |
| `com.legacy.android.dx` | 0.43 |
| `org.joda` | 0.33 |

## resources.arsc 按语言

### inrt-v6.8.1-universal.apk

resources.arsc 3,044,072 字节 (不压缩存储, zip 内 3,044,072 字节), 全局字符串池 1,309,928 字节, 多语言共享的字符串 143,493 字节. 宿主 10 种非默认语言合计可裁 1,686,262 字节 (1.61 MiB), 依赖库独有的 0 种语言合计 0 字节 (0.00 MiB), 默认配置 734,466 字节.

可裁字节 = 该语言的类型块字节 + 只被该语言引用的字符串字节. 列出默认配置, 宿主 10 种语言与可裁字节最大的 10 种依赖库语言.

| 语言 | 可裁字节 | KiB | 类型块 | 独有字符串 (条) | 条目 | 独有 res 文件 (压缩字节) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| (default) | 734,466 | 717.3 | 647,672 | 86,794 (3624) | 13728 | 2599 (1,675,125) |
| ru | 259,715 | 253.6 | 62,796 | 196,919 (2672) | 2837 | 0 (0) |
| ar | 214,921 | 209.9 | 59,828 | 155,093 (2526) | 2700 | 0 (0) |
| ja | 210,376 | 205.4 | 61,680 | 148,696 (2447) | 2807 | 0 (0) |
| ko | 194,620 | 190.1 | 61,800 | 132,820 (2567) | 2813 | 0 (0) |
| fr | 188,834 | 184.4 | 61,844 | 126,990 (2437) | 2815 | 0 (0) |
| es | 187,786 | 183.4 | 62,548 | 125,238 (2542) | 2841 | 0 (0) |
| zh | 136,939 | 133.7 | 56,796 | 80,143 (1830) | 2575 | 0 (0) |
| zh-TW | 118,266 | 115.5 | 60,928 | 57,338 (1016) | 2760 | 0 (0) |
| zh-HK | 112,134 | 109.5 | 58,804 | 53,330 (895) | 2699 | 0 (0) |
| en | 62,671 | 61.2 | 59,628 | 3,043 (98) | 2740 | 0 (0) |

## 与早先基线比较 (base-size.json)

| 项 | 早先 | 现在 | 差 |
| --- | ---: | ---: | ---: |
| inrt-v6.8.1-universal.apk | 26,586,996 | 26,611,568 | +24572 |
| inrt-v6.8.1-universal.apk resources.arsc | 3,044,072 | 3,044,072 | +0 |
| inrt-v6.8.1-universal.apk arsc (default) | 734,466 | 734,466 | +0 |
| inrt-v6.8.1-universal.apk arsc ru | 259,715 | 259,715 | +0 |
| inrt-v6.8.1-universal.apk arsc ar | 214,921 | 214,921 | +0 |
| inrt-v6.8.1-universal.apk arsc ja | 210,376 | 210,376 | +0 |
| inrt-v6.8.1-universal.apk arsc ko | 194,620 | 194,620 | +0 |
| inrt-v6.8.1-universal.apk arsc fr | 188,834 | 188,834 | +0 |
| inrt-v6.8.1-universal.apk arsc es | 187,786 | 187,786 | +0 |
| inrt-v6.8.1-universal.apk arsc zh | 136,939 | 136,939 | +0 |
| inrt-v6.8.1-universal.apk arsc zh-TW | 118,266 | 118,266 | +0 |
| inrt-v6.8.1-universal.apk arsc zh-HK | 112,134 | 112,134 | +0 |
| inrt-v6.8.1-universal.apk arsc en | 62,671 | 62,671 | +0 |

## 原始报告

下面是 `apk_size_report.py` 对模板的完整输出.

生成时间: 2026-11-26 20:05

压缩 / 原始均为 MiB. DEX 包大小为 apkanalyzer `dex packages` 归属到包的原始字节 (不含共享的字符串池 / 类型表), 与 DEX 文件原始大小不等; DEX 文件在 APK 中约按 0.39 倍压缩, 移除一个包的 APK 收益以 0.39 倍归属字节为保守下限.

### inrt-v6.8.1-universal.apk

- 路径: `E:/.cache/slim-p6-stub/app/build/outputs/apk/inrt/release/inrt-v6.8.1-universal.apk`
- SHA-256: `0d2e59eca4f4dd424f650a768aa5f785b70a9953958463ac3eb4adc9f1905406`

| 指标 | 值 |
| --- | ---: |
| APK 字节 | 26,611,568 |
| APK MiB | 25.38 |
| 条目数 | 3381 |
| 压缩合计 MiB | 24.99 |
| 原始合计 MiB | 60.77 |
| DEX 文件数 | 7 |
| DEX 包归属原始 MiB | 27.18 |
| DEX 定义方法数 | 281,058 |
| DEX 引用方法数 | 307,551 |

#### 顶层构成 (压缩 >= 16 KiB 或基线中存在)

| 组 | 压缩 MiB | 原始 MiB | 文件数 |
| --- | ---: | ---: | ---: |
| dex | 18.39 | 49.84 | 7 |
| resources.arsc | 2.90 | 2.90 | 1 |
| res | 1.60 | 2.20 | 2599 |
| lib/x86 | 0.41 | 1.12 | 6 |
| lib/x86_64 | 0.41 | 1.21 | 6 |
| lib/arm64-v8a | 0.39 | 1.23 | 6 |
| lib/armeabi-v7a | 0.34 | 0.83 | 6 |
| other/org/mozilla/javascript | 0.12 | 0.43 | 13 |
| other/org/joda/time | 0.12 | 0.19 | 484 |
| assets/(root files) | 0.09 | 0.17 | 3 |
| other/okhttp3/internal | 0.04 | 0.04 | 2 |
| META-INF | 0.04 | 0.09 | 196 |
| other/(root files) | 0.03 | 0.09 | 3 |
| assets/ui | 0.02 | 0.10 | 1 |
| other/org/eclipse/paho | 0.02 | 0.04 | 17 |

#### DEX 包 (深度 <= 4 且 >= 60 KiB, 或关注列表)

| 包 | 定义方法 | 原始 MiB |
| --- | ---: | ---: |
| org | 158,976 | 15.75 |
| org.autojs | 127,717 | 13.18 |
| org.autojs.autojs | 116,826 | 11.97 |
| org.autojs.autojs.core | 48,345 | 4.83 |
| androidx | 40,779 | 3.91 |
| org.autojs.autojs.runtime | 37,611 | 3.66 |
| kotlin | 26,845 | 2.37 |
| com | 24,445 | 2.21 |
| org.autojs.autojs.engine | 11,993 | 1.60 |
| org.mozilla | 14,477 | 1.47 |
| kotlin.reflect | 16,440 | 1.45 |
| kotlin.reflect.jvm | 16,117 | 1.42 |
| kotlin.reflect.jvm.internal | 16,085 | 1.42 |
| org.mozilla.javascript | 13,923 | 1.28 |
| com.google | 13,382 | 1.17 |
| org.autojs.plugin | 10,355 | 1.06 |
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
| androidx.constraintlayout.core | 2,787 | 0.36 |
| org.autojs.autojs.ui | 3,860 | 0.35 |
| org.joda | 4,501 | 0.33 |
| org.joda.time | 4,501 | 0.33 |
| j$ | 3,321 | 0.32 |
| org.opencv | 6,649 | 0.31 |
| org.autojs.autojs.theme | 3,097 | 0.31 |
| com.bumptech | 3,672 | 0.30 |
| com.bumptech.glide | 3,672 | 0.30 |
| okhttp3 | 2,759 | 0.27 |
| org.autojs.autojs.util | 2,170 | 0.27 |
| androidx.work | 2,736 | 0.26 |
| org.jsoup | 2,609 | 0.23 |
| j$.time | 1,891 | 0.22 |
| androidx.recyclerview | 2,160 | 0.21 |
| androidx.appcompat.widget | 2,472 | 0.21 |
| androidx.recyclerview.widget | 2,154 | 0.21 |
| androidx.room | 2,193 | 0.21 |
| androidx.work.impl | 1,856 | 0.20 |
| com.bumptech.glide.load | 2,205 | 0.18 |
| androidx.window | 2,015 | 0.18 |
| okhttp3.internal | 1,539 | 0.17 |
| androidx.core.view | 2,337 | 0.16 |
| okio | 1,476 | 0.15 |
| org.mozilla.universalchardet | 303 | 0.15 |
| org.autojs.autojs6 | 536 | 0.15 |
| androidx.fragment | 1,445 | 0.14 |
| org.mozilla.universalchardet.prober | 240 | 0.14 |
| kotlinx.coroutines.flow | 1,476 | 0.14 |
| androidx.fragment.app | 1,438 | 0.14 |
| androidx.constraintlayout.motion | 1,030 | 0.14 |
| org.autojs.autojs.model | 1,178 | 0.14 |
| androidx.constraintlayout.motion.widget | 910 | 0.13 |
| org.eclipse | 1,369 | 0.12 |
| org.eclipse.paho | 1,369 | 0.12 |
| io.noties | 958 | 0.12 |
| androidx.constraintlayout.widget | 562 | 0.12 |
| jackpal | 1,044 | 0.12 |
| jackpal.androidterm | 1,044 | 0.12 |
| kotlinx.serialization | 1,650 | 0.12 |
| com.google.gson | 1,246 | 0.12 |
| androidx.core.app | 1,409 | 0.11 |
| org.autojs.plugin.ai | 961 | 0.11 |
| org.autojs.plugin.jvmsource | 889 | 0.11 |
| org.autojs.plugin.compose | 983 | 0.11 |
| androidx.constraintlayout.core.widgets | 617 | 0.11 |
| kotlin.text | 1,086 | 0.10 |
| androidx.window.embedding | 1,155 | 0.10 |
| io.noties.markwon | 748 | 0.10 |
| android | 102 | 0.10 |
| org.jsoup.parser | 816 | 0.10 |
| org.eclipse.paho.client | 1,084 | 0.10 |
| androidx.constraintlayout.core.motion | 649 | 0.10 |
| org.autojs.autojs.pluginclient | 971 | 0.09 |
| org.autojs.plugin.python | 831 | 0.09 |
| net | 1,048 | 0.09 |
| net.lingala | 1,048 | 0.09 |
| net.lingala.zip4j | 1,048 | 0.09 |
| org.autojs.autojs.storage | 888 | 0.09 |
| kotlinx.coroutines.channels | 900 | 0.09 |
| kotlin.collections.unsigned | 827 | 0.09 |
| androidx.lifecycle | 914 | 0.08 |
| org.autojs.autojs.rhino | 741 | 0.08 |
| androidx.transition | 971 | 0.08 |
| com.afollestad | 814 | 0.08 |
| com.afollestad.materialdialogs | 814 | 0.08 |
| org.autojs.plugin.downloadkit | 730 | 0.08 |
| org.autojs.autojs.app | 877 | 0.08 |
| org.mozilla.javascript.interpreterv2 | 1,036 | 0.08 |
| androidx.work.impl.model | 660 | 0.08 |
| org.mozilla.javascript.tools | 721 | 0.08 |
| androidx.emoji2 | 1,000 | 0.07 |
| androidx.appcompat.app | 965 | 0.07 |
| org.mozilla.javascript.ast | 1,048 | 0.07 |
| org.autojs.autojs.network | 781 | 0.07 |
| androidx.preference | 828 | 0.07 |
| kotlinx.serialization.internal | 1,017 | 0.07 |
| androidx.constraintlayout.core.state | 605 | 0.07 |
| com.google.gson.internal | 762 | 0.07 |
| androidx.webkit | 939 | 0.07 |
| j$.nio | 1,095 | 0.07 |
| j$.time.chrono | 606 | 0.07 |
| org.autojs.autojs.script | 667 | 0.07 |
| androidx.emoji2.text | 888 | 0.07 |
| j$.time.format | 333 | 0.07 |
| j$.nio.file | 1,032 | 0.07 |
| org.autojs.plugin.alarm | 672 | 0.06 |
| java | 19 | 0.06 |
| com.evernote | 653 | 0.06 |
| com.evernote.android | 653 | 0.06 |
| com.evernote.android.job | 653 | 0.06 |
| org.autojs.autojs.project | 568 | 0.06 |
| androidx.activity | 860 | 0.06 |
| org.opencv.core | 1,103 | 0.06 |
| org.mozilla.javascript.xmlimpl | 842 | 0.06 |
| ai | 706 | 0.06 |
| ai.onnxruntime | 706 | 0.06 |
| kotlin.io | 620 | 0.06 |
| org.mozilla.javascript.typedarrays | 776 | 0.06 |
| org.joda.time.format | 700 | 0.06 |
| androidx.core.graphics | 647 | 0.06 |
| org.joda.time.chrono | 766 | 0.06 |
| androidx.core.content | 643 | 0.06 |
| retrofit2 | 471 | 0.05 |
| org.commonmark | 663 | 0.05 |
| com.android.tools.r8 | 1 | 0.00 |
| org.jline | 0 | 0.00 |
| com.google.common | 1 | 0.00 |
| org.apache.commons.io | 0 | 0.00 |

#### 最大条目 (前 30)

| 压缩 MiB | 原始 MiB | 条目 |
| ---: | ---: | --- |
| 4.14 | 11.14 | classes4.dex |
| 3.71 | 9.58 | classes5.dex |
| 3.60 | 9.43 | classes.dex |
| 3.55 | 10.31 | classes6.dex |
| 3.20 | 8.91 | classes3.dex |
| 2.90 | 2.90 | resources.arsc |
| 0.40 | 1.09 | lib/x86/libc++_shared.so |
| 0.39 | 1.17 | lib/x86_64/libc++_shared.so |
| 0.38 | 1.20 | lib/arm64-v8a/libc++_shared.so |
| 0.33 | 0.81 | lib/armeabi-v7a/libc++_shared.so |
| 0.19 | 0.46 | classes7.dex |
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
| 0.01 | 0.04 | org/mozilla/javascript/resources/Messages_fr.properties |
