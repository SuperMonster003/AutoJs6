# inrt 体积基线

生成时间: 2026-11-27T11:20:18; 来源: P6.25: 1deaabd21 (inrtRelease), compared with the 08c4f9ae6 export

口径 (roadmap S6): 主指标 arm64-v8a 模板 APK 字节, 副指标 universal 模板与最小样例打包产物. 压缩 / 原始单位 MiB; DEX 归属为 apkanalyzer `dex packages` 的定义字节 (不含共享的字符串, 类型, 方法与字段表), 折合 APK 时乘模板表的 "压缩 DEX / 定义字节" (每次实测, 不用固定系数; P4.3 实测 0.685).

## 模板

| APK | 字节 | MiB | 条目 | DEX 文件 | DEX 原始 MiB | 定义方法 | 压缩 DEX / 定义字节 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| inrt-v6.8.1-universal.apk | 24,228,594 | 23.11 | 3312 | 7 | 24.76 | 258,464 | 0.675 |

### 分组 (压缩 MiB)

| 组 | inrt-v6.8.1-universal.apk |
| --- | ---: |
| DEX | 16.70 |
| resources.arsc | 2.41 |
| resources/ (R8 `new_api_database.ser`) | 0.00 |
| res | 1.53 |
| lib | 1.55 |
| 其余 (assets, 松散资源, 清单, 签名) | 0.53 |

### DEX 归属 (inrt-v6.8.1-universal.apk, 原始 MiB)

| 包 | 原始 MiB |
| --- | ---: |
| `org.autojs.autojs` | 10.15 |
| `com.android.tools.r8` | 0.00 |
| `androidx` | 3.91 |
| `kotlin` | 2.37 |
| `kotlin.reflect` | 1.45 |
| `org.autojs.plugin` | 0.73 |
| `org.mozilla` | 1.46 |
| `com.google.android.material` | 0.99 |
| `io.reactivex` | 0.86 |
| `kotlinx` | 0.59 |
| `com.legacy.android.dx` | 0.43 |
| `org.joda` | 0.32 |

## resources.arsc 按语言

### inrt-v6.8.1-universal.apk

resources.arsc 2,522,488 字节 (不压缩存储, zip 内 2,522,488 字节), 全局字符串池 954,164 字节, 多语言共享的字符串 101,528 字节. 宿主 10 种非默认语言合计可裁 1,254,290 字节 (1.20 MiB), 依赖库独有的 0 种语言合计 0 字节 (0.00 MiB), 默认配置 717,106 字节.

可裁字节 = 该语言的类型块字节 + 只被该语言引用的字符串字节. 列出默认配置, 宿主 10 种语言与可裁字节最大的 10 种依赖库语言.

| 语言 | 可裁字节 | KiB | 类型块 | 独有字符串 (条) | 条目 | 独有 res 文件 (压缩字节) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| (default) | 717,106 | 700.3 | 630,524 | 86,582 (3586) | 12972 | 2542 (1,604,717) |
| ru | 192,682 | 188.2 | 50,896 | 141,786 (2119) | 2247 | 0 (0) |
| ar | 156,798 | 153.1 | 47,856 | 108,942 (1963) | 2110 | 0 (0) |
| ja | 155,197 | 151.6 | 49,888 | 105,309 (1907) | 2217 | 0 (0) |
| ko | 145,182 | 141.8 | 50,008 | 95,174 (2026) | 2223 | 0 (0) |
| es | 139,766 | 136.5 | 50,684 | 89,082 (1997) | 2251 | 0 (0) |
| fr | 139,276 | 136.0 | 49,980 | 89,296 (1886) | 2225 | 0 (0) |
| zh | 99,882 | 97.5 | 45,004 | 54,878 (1346) | 1985 | 0 (0) |
| zh-TW | 90,069 | 88.0 | 49,136 | 40,933 (767) | 2170 | 0 (0) |
| zh-HK | 84,541 | 82.6 | 47,012 | 37,529 (657) | 2109 | 0 (0) |
| en | 50,897 | 49.7 | 47,800 | 3,097 (101) | 2150 | 0 (0) |

## 与早先基线比较 (size_base.json)

| 项 | 早先 | 现在 | 差 |
| --- | ---: | ---: | ---: |
| inrt-v6.8.1-universal.apk | 24,900,773 | 24,228,594 | -672179 |
| inrt-v6.8.1-universal.apk resources.arsc | 2,567,940 | 2,522,488 | -45452 |
| inrt-v6.8.1-universal.apk arsc (default) | 717,873 | 717,106 | -767 |
| inrt-v6.8.1-universal.apk arsc ru | 198,545 | 192,682 | -5863 |
| inrt-v6.8.1-universal.apk arsc ar | 161,828 | 156,798 | -5030 |
| inrt-v6.8.1-universal.apk arsc ja | 160,651 | 155,197 | -5454 |
| inrt-v6.8.1-universal.apk arsc ko | 150,047 | 145,182 | -4865 |
| inrt-v6.8.1-universal.apk arsc es | 143,950 | 139,766 | -4184 |
| inrt-v6.8.1-universal.apk arsc fr | 143,614 | 139,276 | -4338 |
| inrt-v6.8.1-universal.apk arsc zh | 103,172 | 99,882 | -3290 |
| inrt-v6.8.1-universal.apk arsc zh-TW | 92,918 | 90,069 | -2849 |
| inrt-v6.8.1-universal.apk arsc zh-HK | 87,348 | 84,541 | -2807 |
| inrt-v6.8.1-universal.apk arsc en | 51,677 | 50,897 | -780 |

## 原始报告

下面是 `apk_size_report.py` 对模板的完整输出.

生成时间: 2026-11-27 11:20

压缩 / 原始均为 MiB. DEX 包大小为 apkanalyzer `dex packages` 归属到包的原始字节 (不含共享的字符串池 / 类型表), 与 DEX 文件原始大小不等; DEX 文件在 APK 中约按 0.39 倍压缩, 移除一个包的 APK 收益以 0.39 倍归属字节为保守下限.

### inrt-v6.8.1-universal.apk

- 路径: `E:/.cache/slim-p6-modules/app/build/outputs/apk/inrt/release/inrt-v6.8.1-universal.apk`
- SHA-256: `9a8d8c819bbe23f156dd0aa753cf8fce79133dfd83b34711cd3933c5d1e1e797`

| 指标 | 值 |
| --- | ---: |
| APK 字节 | 24,228,594 |
| APK MiB | 23.11 |
| 条目数 | 3312 |
| 压缩合计 MiB | 22.72 |
| 原始合计 MiB | 55.43 |
| DEX 文件数 | 7 |
| DEX 包归属原始 MiB | 24.76 |
| DEX 定义方法数 | 258,464 |
| DEX 引用方法数 | 284,226 |

#### 顶层构成 (压缩 >= 16 KiB 或基线中存在)

| 组 | 压缩 MiB | 原始 MiB | 文件数 |
| --- | ---: | ---: | ---: |
| dex | 16.70 | 45.15 | 7 |
| resources.arsc | 2.41 | 2.41 | 1 |
| res | 1.53 | 2.07 | 2542 |
| lib/x86 | 0.41 | 1.12 | 6 |
| lib/x86_64 | 0.41 | 1.21 | 6 |
| lib/arm64-v8a | 0.39 | 1.23 | 6 |
| lib/armeabi-v7a | 0.34 | 0.83 | 6 |
| other/org/mozilla/javascript | 0.12 | 0.43 | 13 |
| other/org/joda/time | 0.12 | 0.19 | 484 |
| assets/(root files) | 0.09 | 0.17 | 3 |
| META-INF | 0.04 | 0.10 | 185 |
| other/okhttp3/internal | 0.04 | 0.04 | 2 |
| other/(root files) | 0.03 | 0.09 | 3 |
| assets/ui | 0.02 | 0.10 | 1 |
| other/org/eclipse/paho | 0.02 | 0.04 | 17 |

#### DEX 包 (深度 <= 4 且 >= 60 KiB, 或关注列表)

| 包 | 定义方法 | 原始 MiB |
| --- | ---: | ---: |
| org | 137,802 | 13.51 |
| org.autojs | 107,206 | 11.01 |
| org.autojs.autojs | 99,583 | 10.15 |
| androidx | 40,779 | 3.91 |
| org.autojs.autojs.core | 35,895 | 3.50 |
| org.autojs.autojs.runtime | 34,449 | 3.37 |
| kotlin | 26,845 | 2.37 |
| com | 24,445 | 2.20 |
| org.autojs.autojs.engine | 11,476 | 1.52 |
| org.mozilla | 14,477 | 1.46 |
| kotlin.reflect | 16,440 | 1.45 |
| kotlin.reflect.jvm | 16,117 | 1.42 |
| kotlin.reflect.jvm.internal | 16,085 | 1.42 |
| org.mozilla.javascript | 13,923 | 1.27 |
| com.google | 13,382 | 1.16 |
| com.google.android | 12,110 | 1.05 |
| com.google.android.material | 11,597 | 0.99 |
| io | 9,915 | 0.87 |
| io.reactivex | 9,827 | 0.86 |
| org.autojs.plugin | 7,237 | 0.73 |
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
| org.autojs.autojs.ui | 3,781 | 0.34 |
| j$ | 3,321 | 0.32 |
| org.joda | 4,501 | 0.32 |
| org.joda.time | 4,501 | 0.32 |
| org.opencv | 6,649 | 0.31 |
| org.autojs.autojs.theme | 3,097 | 0.31 |
| com.bumptech | 3,672 | 0.30 |
| com.bumptech.glide | 3,672 | 0.30 |
| okhttp3 | 2,759 | 0.27 |
| androidx.work | 2,736 | 0.27 |
| org.autojs.autojs.util | 2,101 | 0.26 |
| org.jsoup | 2,609 | 0.22 |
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
| androidx.fragment | 1,445 | 0.14 |
| org.mozilla.universalchardet.prober | 240 | 0.14 |
| kotlinx.coroutines.flow | 1,476 | 0.14 |
| androidx.fragment.app | 1,438 | 0.14 |
| androidx.constraintlayout.motion | 1,030 | 0.14 |
| org.autojs.autojs.model | 1,176 | 0.14 |
| androidx.constraintlayout.motion.widget | 910 | 0.13 |
| org.autojs.autojs6 | 386 | 0.12 |
| org.eclipse | 1,369 | 0.12 |
| org.eclipse.paho | 1,369 | 0.12 |
| androidx.constraintlayout.widget | 562 | 0.12 |
| kotlinx.serialization | 1,650 | 0.12 |
| jackpal | 1,044 | 0.12 |
| jackpal.androidterm | 1,044 | 0.12 |
| com.google.gson | 1,246 | 0.11 |
| androidx.core.app | 1,409 | 0.11 |
| org.autojs.plugin.ai | 961 | 0.11 |
| org.autojs.plugin.compose | 983 | 0.11 |
| androidx.constraintlayout.core.widgets | 617 | 0.11 |
| kotlin.text | 1,086 | 0.10 |
| androidx.window.embedding | 1,155 | 0.10 |
| androidx.constraintlayout.core.motion | 649 | 0.10 |
| org.autojs.plugin.python | 831 | 0.09 |
| net | 1,048 | 0.09 |
| net.lingala | 1,048 | 0.09 |
| net.lingala.zip4j | 1,048 | 0.09 |
| org.jsoup.parser | 816 | 0.09 |
| android | 102 | 0.09 |
| org.eclipse.paho.client | 1,084 | 0.09 |
| org.autojs.autojs.pluginclient | 971 | 0.09 |
| org.autojs.autojs.storage | 888 | 0.09 |
| kotlinx.coroutines.channels | 900 | 0.09 |
| kotlin.collections.unsigned | 827 | 0.09 |
| androidx.lifecycle | 914 | 0.08 |
| org.autojs.autojs.rhino | 741 | 0.08 |
| androidx.transition | 971 | 0.08 |
| com.afollestad | 814 | 0.08 |
| com.afollestad.materialdialogs | 814 | 0.08 |
| org.mozilla.javascript.interpreterv2 | 1,036 | 0.08 |
| androidx.work.impl.model | 660 | 0.08 |
| org.mozilla.javascript.tools | 721 | 0.08 |
| androidx.emoji2 | 1,000 | 0.07 |
| androidx.appcompat.app | 965 | 0.07 |
| org.mozilla.javascript.ast | 1,048 | 0.07 |
| kotlinx.serialization.internal | 1,017 | 0.07 |
| androidx.preference | 828 | 0.07 |
| androidx.constraintlayout.core.state | 605 | 0.07 |
| com.google.gson.internal | 762 | 0.07 |
| androidx.webkit | 939 | 0.07 |
| j$.nio | 1,095 | 0.07 |
| j$.time.chrono | 606 | 0.07 |
| org.autojs.autojs.script | 667 | 0.07 |
| androidx.emoji2.text | 888 | 0.07 |
| j$.time.format | 333 | 0.07 |
| j$.nio.file | 1,032 | 0.07 |
| org.autojs.plugin.alarm | 672 | 0.07 |
| org.autojs.autojs.project | 573 | 0.06 |
| com.evernote | 653 | 0.06 |
| com.evernote.android | 653 | 0.06 |
| com.evernote.android.job | 653 | 0.06 |
| org.opencv.core | 1,103 | 0.06 |
| java | 19 | 0.06 |
| androidx.activity | 860 | 0.06 |
| org.mozilla.javascript.xmlimpl | 842 | 0.06 |
| ai | 706 | 0.06 |
| ai.onnxruntime | 706 | 0.06 |
| org.mozilla.javascript.typedarrays | 776 | 0.06 |
| kotlin.io | 620 | 0.06 |
| androidx.core.graphics | 647 | 0.06 |
| androidx.core.content | 643 | 0.06 |
| org.joda.time.format | 700 | 0.06 |
| org.autojs.autojs.app | 680 | 0.06 |
| org.joda.time.chrono | 766 | 0.06 |
| com.android.tools.r8 | 1 | 0.00 |
| org.jline | 0 | 0.00 |
| com.google.common | 1 | 0.00 |

#### 最大条目 (前 30)

| 压缩 MiB | 原始 MiB | 条目 |
| ---: | ---: | --- |
| 4.26 | 11.40 | classes4.dex |
| 3.88 | 11.19 | classes5.dex |
| 3.60 | 9.42 | classes.dex |
| 3.18 | 8.84 | classes3.dex |
| 2.41 | 2.41 | resources.arsc |
| 1.59 | 3.84 | classes6.dex |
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
