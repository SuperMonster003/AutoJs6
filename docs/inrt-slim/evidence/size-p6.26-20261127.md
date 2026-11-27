# inrt 体积基线

生成时间: 2026-11-27T14:37:43; 来源: P6.26: 590a5311c (inrtRelease, 本机 BUILD_GATE_LOCAL=1; 变基到 0b2e19b6e 后为 f3350b453), compared with the 74cc45db5 export

口径 (roadmap S6): 主指标 arm64-v8a 模板 APK 字节, 副指标 universal 模板与最小样例打包产物. 压缩 / 原始单位 MiB; DEX 归属为 apkanalyzer `dex packages` 的定义字节 (不含共享的字符串, 类型, 方法与字段表), 折合 APK 时乘模板表的 "压缩 DEX / 定义字节" (每次实测, 不用固定系数; P4.3 实测 0.685).

## 模板

| APK | 字节 | MiB | 条目 | DEX 文件 | DEX 原始 MiB | 定义方法 | 压缩 DEX / 定义字节 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| inrt-v6.8.1-universal.apk | 23,258,067 | 22.18 | 3278 | 7 | 23.64 | 247,723 | 0.674 |

### 分组 (压缩 MiB)

| 组 | inrt-v6.8.1-universal.apk |
| --- | ---: |
| DEX | 15.94 |
| resources.arsc | 2.26 |
| resources/ (R8 `new_api_database.ser`) | 0.00 |
| res | 1.51 |
| lib | 1.55 |
| 其余 (assets, 松散资源, 清单, 签名) | 0.53 |

### DEX 归属 (inrt-v6.8.1-universal.apk, 原始 MiB)

| 包 | 原始 MiB |
| --- | ---: |
| `org.autojs.autojs` | 9.15 |
| `com.android.tools.r8` | 0.00 |
| `androidx` | 3.90 |
| `kotlin` | 2.37 |
| `kotlin.reflect` | 1.45 |
| `org.autojs.plugin` | 0.63 |
| `org.mozilla` | 1.45 |
| `com.google.android.material` | 0.99 |
| `io.reactivex` | 0.86 |
| `kotlinx` | 0.59 |
| `com.legacy.android.dx` | 0.43 |
| `org.joda` | 0.33 |

## resources.arsc 按语言

### inrt-v6.8.1-universal.apk

resources.arsc 2,372,928 字节 (不压缩存储, zip 内 2,372,928 字节), 全局字符串池 852,892 字节, 多语言共享的字符串 90,562 字节. 宿主 10 种非默认语言合计可裁 1,131,085 字节 (1.08 MiB), 依赖库独有的 0 种语言合计 0 字节 (0.00 MiB), 默认配置 710,552 字节.

可裁字节 = 该语言的类型块字节 + 只被该语言引用的字符串字节. 列出默认配置, 宿主 10 种语言与可裁字节最大的 10 种依赖库语言.

| 语言 | 可裁字节 | KiB | 类型块 | 独有字符串 (条) | 条目 | 独有 res 文件 (压缩字节) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| (default) | 710,552 | 693.9 | 624,416 | 86,136 (3563) | 12719 | 2512 (1,582,419) |
| ru | 173,199 | 169.1 | 47,516 | 125,683 (1960) | 2083 | 0 (0) |
| ar | 140,564 | 137.3 | 44,428 | 96,136 (1803) | 1946 | 0 (0) |
| ja | 139,987 | 136.7 | 46,580 | 93,407 (1764) | 2053 | 0 (0) |
| ko | 131,345 | 128.3 | 46,700 | 84,645 (1870) | 2059 | 0 (0) |
| es | 126,519 | 123.6 | 47,352 | 79,167 (1845) | 2087 | 0 (0) |
| fr | 125,572 | 122.6 | 46,648 | 78,924 (1739) | 2061 | 0 (0) |
| zh | 89,324 | 87.2 | 41,696 | 47,628 (1207) | 1821 | 0 (0) |
| zh-TW | 81,189 | 79.3 | 45,828 | 35,361 (683) | 2006 | 0 (0) |
| zh-HK | 75,795 | 74.0 | 43,704 | 32,091 (574) | 1945 | 0 (0) |
| en | 47,591 | 46.5 | 44,468 | 3,123 (103) | 1986 | 0 (0) |

## 与早先基线比较 (74cc45db5 导出副本, size-base.json)

| 项 | 早先 | 现在 | 差 |
| --- | ---: | ---: | ---: |
| inrt-v6.8.1-universal.apk | 23,724,925 | 23,258,067 | -466858 |
| inrt-v6.8.1-universal.apk resources.arsc | 2,395,512 | 2,372,928 | -22584 |
| inrt-v6.8.1-universal.apk arsc (default) | 710,892 | 710,552 | -340 |
| inrt-v6.8.1-universal.apk arsc ru | 176,196 | 173,199 | -2997 |
| inrt-v6.8.1-universal.apk arsc ar | 143,105 | 140,564 | -2541 |
| inrt-v6.8.1-universal.apk arsc ja | 142,533 | 139,987 | -2546 |
| inrt-v6.8.1-universal.apk arsc ko | 133,589 | 131,345 | -2244 |
| inrt-v6.8.1-universal.apk arsc es | 128,644 | 126,519 | -2125 |
| inrt-v6.8.1-universal.apk arsc fr | 127,753 | 125,572 | -2181 |
| inrt-v6.8.1-universal.apk arsc zh | 91,036 | 89,324 | -1712 |
| inrt-v6.8.1-universal.apk arsc zh-TW | 82,649 | 81,189 | -1460 |
| inrt-v6.8.1-universal.apk arsc zh-HK | 77,243 | 75,795 | -1448 |
| inrt-v6.8.1-universal.apk arsc en | 47,931 | 47,591 | -340 |

## 原始报告

下面是 `apk_size_report.py` 对模板的完整输出.

生成时间: 2026-11-27 14:37

压缩 / 原始均为 MiB. DEX 包大小为 apkanalyzer `dex packages` 归属到包的原始字节 (不含共享的字符串池 / 类型表), 与 DEX 文件原始大小不等; DEX 文件在 APK 中约按 0.39 倍压缩, 移除一个包的 APK 收益以 0.39 倍归属字节为保守下限.

### inrt-v6.8.1-universal.apk

- 路径: `E:/.cache/slim-p6-partial-work/local-inrt/inrt-v6.8.1-universal.apk`
- SHA-256: `689be527fdf9df9964ceb8dd4b27cbfc58c9e7dee4fd509ec0b52dfce2f88677`

| 指标 | 值 |
| --- | ---: |
| APK 字节 | 23,258,067 |
| APK MiB | 22.18 |
| 条目数 | 3278 |
| 压缩合计 MiB | 21.80 |
| 原始合计 MiB | 53.13 |
| DEX 文件数 | 7 |
| DEX 包归属原始 MiB | 23.64 |
| DEX 定义方法数 | 247,723 |
| DEX 引用方法数 | 272,852 |

#### 顶层构成 (压缩 >= 16 KiB 或基线中存在)

| 组 | 压缩 MiB | 原始 MiB | 文件数 |
| --- | ---: | ---: | ---: |
| dex | 15.94 | 43.03 | 7 |
| resources.arsc | 2.26 | 2.26 | 1 |
| res | 1.51 | 2.02 | 2512 |
| lib/x86 | 0.41 | 1.12 | 6 |
| lib/x86_64 | 0.41 | 1.21 | 6 |
| lib/arm64-v8a | 0.39 | 1.23 | 6 |
| lib/armeabi-v7a | 0.34 | 0.83 | 6 |
| other/org/mozilla/javascript | 0.12 | 0.43 | 13 |
| other/org/joda/time | 0.12 | 0.19 | 484 |
| assets/(root files) | 0.09 | 0.17 | 3 |
| META-INF | 0.04 | 0.10 | 181 |
| other/okhttp3/internal | 0.04 | 0.04 | 2 |
| other/(root files) | 0.03 | 0.09 | 3 |
| assets/ui | 0.02 | 0.10 | 1 |
| other/org/eclipse/paho | 0.02 | 0.04 | 17 |

#### DEX 包 (深度 <= 4 且 >= 60 KiB, 或关注列表)

| 包 | 定义方法 | 原始 MiB |
| --- | ---: | ---: |
| org | 127,061 | 12.40 |
| org.autojs | 96,465 | 9.89 |
| org.autojs.autojs | 89,963 | 9.15 |
| androidx | 40,779 | 3.90 |
| org.autojs.autojs.runtime | 32,437 | 3.18 |
| org.autojs.autojs.core | 31,772 | 3.02 |
| kotlin | 26,845 | 2.37 |
| com | 24,445 | 2.20 |
| org.autojs.autojs.engine | 11,060 | 1.46 |
| org.mozilla | 14,477 | 1.45 |
| kotlin.reflect | 16,440 | 1.45 |
| kotlin.reflect.jvm | 16,117 | 1.42 |
| kotlin.reflect.jvm.internal | 16,085 | 1.42 |
| org.mozilla.javascript | 13,923 | 1.26 |
| com.google | 13,382 | 1.16 |
| com.google.android | 12,110 | 1.05 |
| com.google.android.material | 11,597 | 0.99 |
| io | 9,915 | 0.87 |
| io.reactivex | 9,827 | 0.86 |
| io.reactivex.internal | 7,221 | 0.67 |
| androidx.constraintlayout | 4,723 | 0.66 |
| org.autojs.plugin | 6,234 | 0.63 |
| kotlinx | 6,922 | 0.59 |
| io.reactivex.internal.operators | 6,096 | 0.58 |
| androidx.core | 7,251 | 0.56 |
| kotlinx.coroutines | 5,259 | 0.47 |
| com.legacy | 4,399 | 0.46 |
| com.legacy.android | 4,399 | 0.46 |
| kotlin.collections | 4,476 | 0.43 |
| com.legacy.android.dx | 4,044 | 0.43 |
| androidx.appcompat | 4,545 | 0.39 |
| androidx.collection | 3,335 | 0.36 |
| androidx.constraintlayout.core | 2,787 | 0.36 |
| org.joda | 4,501 | 0.33 |
| org.joda.time | 4,501 | 0.33 |
| j$ | 3,321 | 0.32 |
| org.opencv | 6,649 | 0.31 |
| com.bumptech | 3,672 | 0.30 |
| com.bumptech.glide | 3,672 | 0.30 |
| org.autojs.autojs.theme | 2,660 | 0.27 |
| okhttp3 | 2,759 | 0.27 |
| androidx.work | 2,736 | 0.26 |
| org.autojs.autojs.util | 1,909 | 0.25 |
| org.jsoup | 2,609 | 0.23 |
| j$.time | 1,891 | 0.22 |
| androidx.recyclerview | 2,160 | 0.21 |
| androidx.appcompat.widget | 2,472 | 0.21 |
| androidx.recyclerview.widget | 2,154 | 0.21 |
| androidx.room | 2,193 | 0.21 |
| androidx.work.impl | 1,856 | 0.20 |
| org.autojs.autojs.ui | 2,174 | 0.19 |
| com.bumptech.glide.load | 2,205 | 0.18 |
| androidx.window | 2,015 | 0.18 |
| okhttp3.internal | 1,539 | 0.17 |
| androidx.core.view | 2,337 | 0.16 |
| okio | 1,476 | 0.15 |
| org.mozilla.universalchardet | 303 | 0.15 |
| androidx.fragment | 1,445 | 0.14 |
| kotlinx.coroutines.flow | 1,476 | 0.14 |
| org.mozilla.universalchardet.prober | 240 | 0.14 |
| androidx.fragment.app | 1,438 | 0.14 |
| androidx.constraintlayout.motion | 1,030 | 0.14 |
| androidx.constraintlayout.motion.widget | 910 | 0.13 |
| org.eclipse | 1,369 | 0.12 |
| org.eclipse.paho | 1,369 | 0.12 |
| androidx.constraintlayout.widget | 562 | 0.12 |
| kotlinx.serialization | 1,650 | 0.12 |
| jackpal | 1,044 | 0.12 |
| jackpal.androidterm | 1,044 | 0.12 |
| com.google.gson | 1,246 | 0.11 |
| androidx.core.app | 1,409 | 0.11 |
| org.autojs.plugin.ai | 961 | 0.11 |
| org.autojs.autojs6 | 268 | 0.11 |
| org.autojs.plugin.compose | 983 | 0.11 |
| androidx.constraintlayout.core.widgets | 617 | 0.11 |
| kotlin.text | 1,086 | 0.10 |
| androidx.window.embedding | 1,155 | 0.10 |
| org.jsoup.parser | 816 | 0.10 |
| org.eclipse.paho.client | 1,084 | 0.10 |
| androidx.constraintlayout.core.motion | 649 | 0.10 |
| org.autojs.plugin.python | 831 | 0.09 |
| net | 1,048 | 0.09 |
| net.lingala | 1,048 | 0.09 |
| net.lingala.zip4j | 1,048 | 0.09 |
| org.autojs.autojs.pluginclient | 947 | 0.09 |
| kotlinx.coroutines.channels | 900 | 0.09 |
| org.autojs.autojs.model | 712 | 0.09 |
| android | 102 | 0.09 |
| org.autojs.autojs.storage | 853 | 0.09 |
| kotlin.collections.unsigned | 827 | 0.09 |
| androidx.lifecycle | 914 | 0.08 |
| org.autojs.autojs.rhino | 741 | 0.08 |
| androidx.transition | 971 | 0.08 |
| com.afollestad | 814 | 0.08 |
| com.afollestad.materialdialogs | 814 | 0.08 |
| androidx.work.impl.model | 660 | 0.08 |
| org.mozilla.javascript.interpreterv2 | 1,036 | 0.08 |
| org.mozilla.javascript.tools | 721 | 0.08 |
| androidx.emoji2 | 1,000 | 0.07 |
| androidx.appcompat.app | 965 | 0.07 |
| org.mozilla.javascript.ast | 1,048 | 0.07 |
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
| com.evernote | 653 | 0.06 |
| com.evernote.android | 653 | 0.06 |
| com.evernote.android.job | 653 | 0.06 |
| androidx.activity | 860 | 0.06 |
| org.opencv.core | 1,103 | 0.06 |
| org.autojs.autojs.project | 557 | 0.06 |
| java | 19 | 0.06 |
| org.mozilla.javascript.xmlimpl | 842 | 0.06 |
| ai | 706 | 0.06 |
| ai.onnxruntime | 706 | 0.06 |
| kotlin.io | 620 | 0.06 |
| org.joda.time.format | 700 | 0.06 |
| androidx.core.graphics | 647 | 0.06 |
| org.joda.time.chrono | 766 | 0.06 |
| androidx.core.content | 643 | 0.06 |
| org.mozilla.javascript.typedarrays | 776 | 0.06 |
| com.android.tools.r8 | 1 | 0.00 |
| org.jline | 0 | 0.00 |
| com.google.common | 1 | 0.00 |

#### 最大条目 (前 30)

| 压缩 MiB | 原始 MiB | 条目 |
| ---: | ---: | --- |
| 4.17 | 11.18 | classes4.dex |
| 3.71 | 10.54 | classes5.dex |
| 3.60 | 9.41 | classes.dex |
| 3.16 | 8.78 | classes3.dex |
| 2.26 | 2.26 | resources.arsc |
| 1.11 | 2.67 | classes6.dex |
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
| 0.02 | 0.10 | assets/ui/android-attrs.json |
| 0.02 | 0.02 | res/K3.png |
| 0.01 | 0.01 | res/iL.png |
| 0.01 | 0.01 | res/5V.png |
| 0.01 | 0.05 | org/mozilla/javascript/resources/Messages_ru.properties |
| 0.01 | 0.05 | org/mozilla/javascript/resources/Messages_ja.properties |
| 0.01 | 0.04 | org/mozilla/javascript/resources/Messages_ar.properties |
| 0.01 | 0.01 | res/0K.png |
| 0.01 | 0.04 | org/mozilla/javascript/resources/Messages_fr.properties |
| 0.01 | 0.04 | org/mozilla/javascript/resources/Messages_ko.properties |
