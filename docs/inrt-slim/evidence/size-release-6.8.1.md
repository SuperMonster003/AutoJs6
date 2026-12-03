# inrt 体积基线

生成时间: 2026-12-04T00:30:00; 来源: D33: host 3a39de78f (6.8.1, VERSION_BUILD 6642) inrtRelease from :app:generateRuntimeKit (byte-identical to the Runtime Kit template.apk), local BUILD_GATE_LOCAL=1 build in the isolated clone

口径 (roadmap S6): 主指标 arm64-v8a 模板 APK 字节, 副指标 universal 模板与最小样例打包产物. 压缩 / 原始单位 MiB; DEX 归属为 apkanalyzer `dex packages` 的定义字节 (不含共享的字符串, 类型, 方法与字段表), 折合 APK 时乘模板表的 "压缩 DEX / 定义字节" (每次实测, 不用固定系数; P4.3 实测 0.685).

## 模板

| APK | 字节 | MiB | 条目 | DEX 文件 | DEX 原始 MiB | 定义方法 | 压缩 DEX / 定义字节 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| inrt-v6.8.1-arm64-v8a.apk | 21,915,713 | 20.90 | 3260 | 7 | 23.48 | 246,234 | 0.674 |
| inrt-v6.8.1-universal.apk | 23,135,463 | 22.06 | 3278 | 7 | 23.48 | 246,234 | 0.674 |
| inrt-v6.8.1-armeabi-v7a.apk | 21,862,065 | 20.85 | 3260 | 7 | 23.48 | 246,234 | 0.674 |
| inrt-v6.8.1-x86_64.apk | 21,931,495 | 20.92 | 3260 | 7 | 23.48 | 246,234 | 0.674 |
| inrt-v6.8.1-x86.apk | 21,935,145 | 20.92 | 3260 | 7 | 23.48 | 246,234 | 0.674 |

### 分组 (压缩 MiB)

| 组 | inrt-v6.8.1-arm64-v8a.apk | inrt-v6.8.1-universal.apk | inrt-v6.8.1-armeabi-v7a.apk | inrt-v6.8.1-x86_64.apk | inrt-v6.8.1-x86.apk |
| --- | ---: | ---: | ---: | ---: | ---: |
| DEX | 15.84 | 15.84 | 15.84 | 15.84 | 15.84 |
| resources.arsc | 2.25 | 2.25 | 2.25 | 2.25 | 2.25 |
| resources/ (R8 `new_api_database.ser`) | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 |
| res | 1.51 | 1.51 | 1.51 | 1.51 | 1.51 |
| lib | 0.39 | 1.55 | 0.34 | 0.41 | 0.41 |
| 其余 (assets, 松散资源, 清单, 签名) | 0.53 | 0.53 | 0.53 | 0.53 | 0.53 |

### DEX 归属 (inrt-v6.8.1-arm64-v8a.apk, 原始 MiB)

| 包 | 原始 MiB |
| --- | ---: |
| `org.autojs.autojs` | 9.00 |
| `com.android.tools.r8` | 0.00 |
| `androidx` | 3.91 |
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

### inrt-v6.8.1-arm64-v8a.apk

resources.arsc 2,363,148 字节 (不压缩存储, zip 内 2,363,148 字节), 全局字符串池 845,080 字节, 多语言共享的字符串 89,945 字节. 宿主 10 种非默认语言合计可裁 1,121,816 字节 (1.07 MiB), 依赖库独有的 0 种语言合计 0 字节 (0.00 MiB), 默认配置 710,726 字节.

可裁字节 = 该语言的类型块字节 + 只被该语言引用的字符串字节. 列出默认配置, 宿主 10 种语言与可裁字节最大的 10 种依赖库语言.

| 语言 | 可裁字节 | KiB | 类型块 | 独有字符串 (条) | 条目 | 独有 res 文件 (压缩字节) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| (default) | 710,726 | 694.1 | 624,356 | 86,370 (3566) | 12716 | 2512 (1,582,402) |
| ru | 171,774 | 167.7 | 47,332 | 124,442 (1951) | 2073 | 0 (0) |
| ar | 139,308 | 136.0 | 44,244 | 95,064 (1794) | 1936 | 0 (0) |
| ja | 138,819 | 135.6 | 46,396 | 92,423 (1755) | 2043 | 0 (0) |
| ko | 130,279 | 127.2 | 46,516 | 83,763 (1861) | 2049 | 0 (0) |
| es | 125,502 | 122.6 | 47,168 | 78,334 (1836) | 2077 | 0 (0) |
| fr | 124,553 | 121.6 | 46,464 | 78,089 (1730) | 2051 | 0 (0) |
| zh | 88,626 | 86.5 | 41,512 | 47,114 (1198) | 1811 | 0 (0) |
| zh-TW | 80,462 | 78.6 | 45,644 | 34,818 (675) | 1996 | 0 (0) |
| zh-HK | 75,086 | 73.3 | 43,520 | 31,566 (566) | 1935 | 0 (0) |
| en | 47,407 | 46.3 | 44,284 | 3,123 (103) | 1976 | 0 (0) |

### inrt-v6.8.1-universal.apk

resources.arsc 2,363,148 字节 (不压缩存储, zip 内 2,363,148 字节), 全局字符串池 845,080 字节, 多语言共享的字符串 89,945 字节. 宿主 10 种非默认语言合计可裁 1,121,816 字节 (1.07 MiB), 依赖库独有的 0 种语言合计 0 字节 (0.00 MiB), 默认配置 710,726 字节.

可裁字节 = 该语言的类型块字节 + 只被该语言引用的字符串字节. 列出默认配置, 宿主 10 种语言与可裁字节最大的 10 种依赖库语言.

| 语言 | 可裁字节 | KiB | 类型块 | 独有字符串 (条) | 条目 | 独有 res 文件 (压缩字节) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| (default) | 710,726 | 694.1 | 624,356 | 86,370 (3566) | 12716 | 2512 (1,582,402) |
| ru | 171,774 | 167.7 | 47,332 | 124,442 (1951) | 2073 | 0 (0) |
| ar | 139,308 | 136.0 | 44,244 | 95,064 (1794) | 1936 | 0 (0) |
| ja | 138,819 | 135.6 | 46,396 | 92,423 (1755) | 2043 | 0 (0) |
| ko | 130,279 | 127.2 | 46,516 | 83,763 (1861) | 2049 | 0 (0) |
| es | 125,502 | 122.6 | 47,168 | 78,334 (1836) | 2077 | 0 (0) |
| fr | 124,553 | 121.6 | 46,464 | 78,089 (1730) | 2051 | 0 (0) |
| zh | 88,626 | 86.5 | 41,512 | 47,114 (1198) | 1811 | 0 (0) |
| zh-TW | 80,462 | 78.6 | 45,644 | 34,818 (675) | 1996 | 0 (0) |
| zh-HK | 75,086 | 73.3 | 43,520 | 31,566 (566) | 1935 | 0 (0) |
| en | 47,407 | 46.3 | 44,284 | 3,123 (103) | 1976 | 0 (0) |

### inrt-v6.8.1-armeabi-v7a.apk

resources.arsc 2,363,148 字节 (不压缩存储, zip 内 2,363,148 字节), 全局字符串池 845,080 字节, 多语言共享的字符串 89,945 字节. 宿主 10 种非默认语言合计可裁 1,121,816 字节 (1.07 MiB), 依赖库独有的 0 种语言合计 0 字节 (0.00 MiB), 默认配置 710,726 字节.

可裁字节 = 该语言的类型块字节 + 只被该语言引用的字符串字节. 列出默认配置, 宿主 10 种语言与可裁字节最大的 10 种依赖库语言.

| 语言 | 可裁字节 | KiB | 类型块 | 独有字符串 (条) | 条目 | 独有 res 文件 (压缩字节) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| (default) | 710,726 | 694.1 | 624,356 | 86,370 (3566) | 12716 | 2512 (1,582,402) |
| ru | 171,774 | 167.7 | 47,332 | 124,442 (1951) | 2073 | 0 (0) |
| ar | 139,308 | 136.0 | 44,244 | 95,064 (1794) | 1936 | 0 (0) |
| ja | 138,819 | 135.6 | 46,396 | 92,423 (1755) | 2043 | 0 (0) |
| ko | 130,279 | 127.2 | 46,516 | 83,763 (1861) | 2049 | 0 (0) |
| es | 125,502 | 122.6 | 47,168 | 78,334 (1836) | 2077 | 0 (0) |
| fr | 124,553 | 121.6 | 46,464 | 78,089 (1730) | 2051 | 0 (0) |
| zh | 88,626 | 86.5 | 41,512 | 47,114 (1198) | 1811 | 0 (0) |
| zh-TW | 80,462 | 78.6 | 45,644 | 34,818 (675) | 1996 | 0 (0) |
| zh-HK | 75,086 | 73.3 | 43,520 | 31,566 (566) | 1935 | 0 (0) |
| en | 47,407 | 46.3 | 44,284 | 3,123 (103) | 1976 | 0 (0) |

### inrt-v6.8.1-x86_64.apk

resources.arsc 2,363,148 字节 (不压缩存储, zip 内 2,363,148 字节), 全局字符串池 845,080 字节, 多语言共享的字符串 89,945 字节. 宿主 10 种非默认语言合计可裁 1,121,816 字节 (1.07 MiB), 依赖库独有的 0 种语言合计 0 字节 (0.00 MiB), 默认配置 710,726 字节.

可裁字节 = 该语言的类型块字节 + 只被该语言引用的字符串字节. 列出默认配置, 宿主 10 种语言与可裁字节最大的 10 种依赖库语言.

| 语言 | 可裁字节 | KiB | 类型块 | 独有字符串 (条) | 条目 | 独有 res 文件 (压缩字节) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| (default) | 710,726 | 694.1 | 624,356 | 86,370 (3566) | 12716 | 2512 (1,582,402) |
| ru | 171,774 | 167.7 | 47,332 | 124,442 (1951) | 2073 | 0 (0) |
| ar | 139,308 | 136.0 | 44,244 | 95,064 (1794) | 1936 | 0 (0) |
| ja | 138,819 | 135.6 | 46,396 | 92,423 (1755) | 2043 | 0 (0) |
| ko | 130,279 | 127.2 | 46,516 | 83,763 (1861) | 2049 | 0 (0) |
| es | 125,502 | 122.6 | 47,168 | 78,334 (1836) | 2077 | 0 (0) |
| fr | 124,553 | 121.6 | 46,464 | 78,089 (1730) | 2051 | 0 (0) |
| zh | 88,626 | 86.5 | 41,512 | 47,114 (1198) | 1811 | 0 (0) |
| zh-TW | 80,462 | 78.6 | 45,644 | 34,818 (675) | 1996 | 0 (0) |
| zh-HK | 75,086 | 73.3 | 43,520 | 31,566 (566) | 1935 | 0 (0) |
| en | 47,407 | 46.3 | 44,284 | 3,123 (103) | 1976 | 0 (0) |

### inrt-v6.8.1-x86.apk

resources.arsc 2,363,148 字节 (不压缩存储, zip 内 2,363,148 字节), 全局字符串池 845,080 字节, 多语言共享的字符串 89,945 字节. 宿主 10 种非默认语言合计可裁 1,121,816 字节 (1.07 MiB), 依赖库独有的 0 种语言合计 0 字节 (0.00 MiB), 默认配置 710,726 字节.

可裁字节 = 该语言的类型块字节 + 只被该语言引用的字符串字节. 列出默认配置, 宿主 10 种语言与可裁字节最大的 10 种依赖库语言.

| 语言 | 可裁字节 | KiB | 类型块 | 独有字符串 (条) | 条目 | 独有 res 文件 (压缩字节) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| (default) | 710,726 | 694.1 | 624,356 | 86,370 (3566) | 12716 | 2512 (1,582,402) |
| ru | 171,774 | 167.7 | 47,332 | 124,442 (1951) | 2073 | 0 (0) |
| ar | 139,308 | 136.0 | 44,244 | 95,064 (1794) | 1936 | 0 (0) |
| ja | 138,819 | 135.6 | 46,396 | 92,423 (1755) | 2043 | 0 (0) |
| ko | 130,279 | 127.2 | 46,516 | 83,763 (1861) | 2049 | 0 (0) |
| es | 125,502 | 122.6 | 47,168 | 78,334 (1836) | 2077 | 0 (0) |
| fr | 124,553 | 121.6 | 46,464 | 78,089 (1730) | 2051 | 0 (0) |
| zh | 88,626 | 86.5 | 41,512 | 47,114 (1198) | 1811 | 0 (0) |
| zh-TW | 80,462 | 78.6 | 45,644 | 34,818 (675) | 1996 | 0 (0) |
| zh-HK | 75,086 | 73.3 | 43,520 | 31,566 (566) | 1935 | 0 (0) |
| en | 47,407 | 46.3 | 44,284 | 3,123 (103) | 1976 | 0 (0) |

## 与早先基线比较 (size-p6.20-20261128.json)

| 项 | 早先 | 现在 | 差 |
| --- | ---: | ---: | ---: |
| inrt-v6.8.1-arm64-v8a.apk | 21,888,393 | 21,915,713 | +27320 |
| inrt-v6.8.1-arm64-v8a.apk resources.arsc | 2,362,128 | 2,363,148 | +1020 |
| inrt-v6.8.1-arm64-v8a.apk arsc (default) | 710,372 | 710,726 | +354 |
| inrt-v6.8.1-arm64-v8a.apk arsc ru | 171,759 | 171,774 | +15 |
| inrt-v6.8.1-arm64-v8a.apk arsc ar | 139,286 | 139,308 | +22 |
| inrt-v6.8.1-arm64-v8a.apk arsc ja | 138,780 | 138,819 | +39 |
| inrt-v6.8.1-arm64-v8a.apk arsc ko | 130,232 | 130,279 | +47 |
| inrt-v6.8.1-arm64-v8a.apk arsc es | 125,484 | 125,502 | +18 |
| inrt-v6.8.1-arm64-v8a.apk arsc fr | 124,554 | 124,553 | -1 |
| inrt-v6.8.1-arm64-v8a.apk arsc zh | 88,554 | 88,626 | +72 |
| inrt-v6.8.1-arm64-v8a.apk arsc zh-TW | 80,401 | 80,462 | +61 |
| inrt-v6.8.1-arm64-v8a.apk arsc zh-HK | 75,025 | 75,086 | +61 |
| inrt-v6.8.1-arm64-v8a.apk arsc en | 47,411 | 47,407 | -4 |
| inrt-v6.8.1-universal.apk | 23,108,143 | 23,135,463 | +27320 |
| inrt-v6.8.1-universal.apk resources.arsc | 2,362,128 | 2,363,148 | +1020 |
| inrt-v6.8.1-universal.apk arsc (default) | 710,372 | 710,726 | +354 |
| inrt-v6.8.1-universal.apk arsc ru | 171,759 | 171,774 | +15 |
| inrt-v6.8.1-universal.apk arsc ar | 139,286 | 139,308 | +22 |
| inrt-v6.8.1-universal.apk arsc ja | 138,780 | 138,819 | +39 |
| inrt-v6.8.1-universal.apk arsc ko | 130,232 | 130,279 | +47 |
| inrt-v6.8.1-universal.apk arsc es | 125,484 | 125,502 | +18 |
| inrt-v6.8.1-universal.apk arsc fr | 124,554 | 124,553 | -1 |
| inrt-v6.8.1-universal.apk arsc zh | 88,554 | 88,626 | +72 |
| inrt-v6.8.1-universal.apk arsc zh-TW | 80,401 | 80,462 | +61 |
| inrt-v6.8.1-universal.apk arsc zh-HK | 75,025 | 75,086 | +61 |
| inrt-v6.8.1-universal.apk arsc en | 47,411 | 47,407 | -4 |
| inrt-v6.8.1-armeabi-v7a.apk | 21,834,745 | 21,862,065 | +27320 |
| inrt-v6.8.1-armeabi-v7a.apk resources.arsc | 2,362,128 | 2,363,148 | +1020 |
| inrt-v6.8.1-armeabi-v7a.apk arsc (default) | 710,372 | 710,726 | +354 |
| inrt-v6.8.1-armeabi-v7a.apk arsc ru | 171,759 | 171,774 | +15 |
| inrt-v6.8.1-armeabi-v7a.apk arsc ar | 139,286 | 139,308 | +22 |
| inrt-v6.8.1-armeabi-v7a.apk arsc ja | 138,780 | 138,819 | +39 |
| inrt-v6.8.1-armeabi-v7a.apk arsc ko | 130,232 | 130,279 | +47 |
| inrt-v6.8.1-armeabi-v7a.apk arsc es | 125,484 | 125,502 | +18 |
| inrt-v6.8.1-armeabi-v7a.apk arsc fr | 124,554 | 124,553 | -1 |
| inrt-v6.8.1-armeabi-v7a.apk arsc zh | 88,554 | 88,626 | +72 |
| inrt-v6.8.1-armeabi-v7a.apk arsc zh-TW | 80,401 | 80,462 | +61 |
| inrt-v6.8.1-armeabi-v7a.apk arsc zh-HK | 75,025 | 75,086 | +61 |
| inrt-v6.8.1-armeabi-v7a.apk arsc en | 47,411 | 47,407 | -4 |
| inrt-v6.8.1-x86_64.apk | 21,904,171 | 21,931,495 | +27324 |
| inrt-v6.8.1-x86_64.apk resources.arsc | 2,362,128 | 2,363,148 | +1020 |
| inrt-v6.8.1-x86_64.apk arsc (default) | 710,372 | 710,726 | +354 |
| inrt-v6.8.1-x86_64.apk arsc ru | 171,759 | 171,774 | +15 |
| inrt-v6.8.1-x86_64.apk arsc ar | 139,286 | 139,308 | +22 |
| inrt-v6.8.1-x86_64.apk arsc ja | 138,780 | 138,819 | +39 |
| inrt-v6.8.1-x86_64.apk arsc ko | 130,232 | 130,279 | +47 |
| inrt-v6.8.1-x86_64.apk arsc es | 125,484 | 125,502 | +18 |
| inrt-v6.8.1-x86_64.apk arsc fr | 124,554 | 124,553 | -1 |
| inrt-v6.8.1-x86_64.apk arsc zh | 88,554 | 88,626 | +72 |
| inrt-v6.8.1-x86_64.apk arsc zh-TW | 80,401 | 80,462 | +61 |
| inrt-v6.8.1-x86_64.apk arsc zh-HK | 75,025 | 75,086 | +61 |
| inrt-v6.8.1-x86_64.apk arsc en | 47,411 | 47,407 | -4 |
| inrt-v6.8.1-x86.apk | 21,907,817 | 21,935,145 | +27328 |
| inrt-v6.8.1-x86.apk resources.arsc | 2,362,128 | 2,363,148 | +1020 |
| inrt-v6.8.1-x86.apk arsc (default) | 710,372 | 710,726 | +354 |
| inrt-v6.8.1-x86.apk arsc ru | 171,759 | 171,774 | +15 |
| inrt-v6.8.1-x86.apk arsc ar | 139,286 | 139,308 | +22 |
| inrt-v6.8.1-x86.apk arsc ja | 138,780 | 138,819 | +39 |
| inrt-v6.8.1-x86.apk arsc ko | 130,232 | 130,279 | +47 |
| inrt-v6.8.1-x86.apk arsc es | 125,484 | 125,502 | +18 |
| inrt-v6.8.1-x86.apk arsc fr | 124,554 | 124,553 | -1 |
| inrt-v6.8.1-x86.apk arsc zh | 88,554 | 88,626 | +72 |
| inrt-v6.8.1-x86.apk arsc zh-TW | 80,401 | 80,462 | +61 |
| inrt-v6.8.1-x86.apk arsc zh-HK | 75,025 | 75,086 | +61 |
| inrt-v6.8.1-x86.apk arsc en | 47,411 | 47,407 | -4 |

## 原始报告

下面是 `apk_size_report.py` 对模板的完整输出.

生成时间: 2026-12-04 00:30

压缩 / 原始均为 MiB. DEX 包大小为 apkanalyzer `dex packages` 归属到包的原始字节 (不含共享的字符串池 / 类型表), 与 DEX 文件原始大小不等; DEX 文件在 APK 中约按 0.39 倍压缩, 移除一个包的 APK 收益以 0.39 倍归属字节为保守下限.

### inrt-v6.8.1-arm64-v8a.apk

- 路径: `E:/.cache/finale-host-d33/app/build/outputs/apk/inrt/release/inrt-v6.8.1-arm64-v8a.apk`
- SHA-256: `a2b3999f780286ad9ca3785cacaee9bad13142b6aef7c76de4f0bbd496bcc02d`

| 指标 | 值 |
| --- | ---: |
| APK 字节 | 21,915,713 |
| APK MiB | 20.90 |
| 条目数 | 3260 |
| 压缩合计 MiB | 20.52 |
| 原始合计 MiB | 49.68 |
| DEX 文件数 | 7 |
| DEX 包归属原始 MiB | 23.48 |
| DEX 定义方法数 | 246,234 |
| DEX 引用方法数 | 271,340 |

#### 顶层构成 (压缩 >= 16 KiB 或基线中存在)

| 组 | 压缩 MiB | 原始 MiB | 文件数 |
| --- | ---: | ---: | ---: |
| dex | 15.84 | 42.75 | 7 |
| resources.arsc | 2.25 | 2.25 | 1 |
| res | 1.51 | 2.02 | 2512 |
| lib/arm64-v8a | 0.39 | 1.23 | 6 |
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
| org | 125,534 | 12.24 |
| org.autojs | 94,938 | 9.73 |
| org.autojs.autojs | 88,426 | 9.00 |
| androidx | 40,779 | 3.91 |
| org.autojs.autojs.runtime | 32,490 | 3.18 |
| org.autojs.autojs.core | 29,947 | 2.85 |
| kotlin | 26,845 | 2.37 |
| com | 24,483 | 2.21 |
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
| org.autojs.plugin | 6,244 | 0.63 |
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
| org.autojs.autojs.theme | 2,736 | 0.28 |
| okhttp3 | 2,759 | 0.27 |
| androidx.work | 2,736 | 0.26 |
| org.autojs.autojs.util | 1,923 | 0.25 |
| org.jsoup | 2,609 | 0.23 |
| j$.time | 1,891 | 0.22 |
| androidx.recyclerview | 2,160 | 0.21 |
| androidx.appcompat.widget | 2,472 | 0.21 |
| androidx.recyclerview.widget | 2,154 | 0.21 |
| androidx.room | 2,193 | 0.21 |
| androidx.work.impl | 1,856 | 0.20 |
| org.autojs.autojs.ui | 2,181 | 0.19 |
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
| org.autojs.plugin.compose | 983 | 0.11 |
| androidx.constraintlayout.core.widgets | 617 | 0.11 |
| org.autojs.autojs6 | 268 | 0.10 |
| kotlin.text | 1,086 | 0.10 |
| androidx.window.embedding | 1,155 | 0.10 |
| org.autojs.autojs.pluginclient | 985 | 0.10 |
| org.jsoup.parser | 816 | 0.10 |
| org.eclipse.paho.client | 1,084 | 0.10 |
| androidx.constraintlayout.core.motion | 649 | 0.10 |
| org.autojs.plugin.python | 831 | 0.09 |
| net | 1,048 | 0.09 |
| net.lingala | 1,048 | 0.09 |
| net.lingala.zip4j | 1,048 | 0.09 |
| org.autojs.autojs.model | 712 | 0.09 |
| kotlinx.coroutines.channels | 900 | 0.09 |
| android | 102 | 0.09 |
| org.autojs.autojs.storage | 853 | 0.09 |
| kotlin.collections.unsigned | 827 | 0.09 |
| com.afollestad | 852 | 0.09 |
| com.afollestad.materialdialogs | 852 | 0.09 |
| androidx.lifecycle | 914 | 0.08 |
| org.autojs.autojs.rhino | 741 | 0.08 |
| androidx.transition | 971 | 0.08 |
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
| org.autojs.autojs.script | 686 | 0.07 |
| androidx.webkit | 939 | 0.07 |
| j$.nio | 1,095 | 0.07 |
| j$.time.chrono | 606 | 0.07 |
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
| 4.18 | 11.22 | classes4.dex |
| 3.60 | 9.42 | classes.dex |
| 3.59 | 10.19 | classes5.dex |
| 3.16 | 8.78 | classes3.dex |
| 2.25 | 2.25 | resources.arsc |
| 1.11 | 2.68 | classes6.dex |
| 0.38 | 1.20 | lib/arm64-v8a/libc++_shared.so |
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
| 0.01 | 0.01 | res/Jl.png |
| 0.01 | 0.04 | org/mozilla/javascript/resources/Messages_es.properties |
| 0.01 | 0.03 | org/mozilla/javascript/resources/Messages_zh_TW.properties |

### inrt-v6.8.1-universal.apk

- 路径: `E:/.cache/finale-host-d33/app/build/outputs/apk/inrt/release/inrt-v6.8.1-universal.apk`
- SHA-256: `9ea72b03ee7d6a39824b7fbda900e3fa31a3a2865914fdd5ab4fffedcb1ef4c3`

| 指标 | 值 |
| --- | ---: |
| APK 字节 | 23,135,463 |
| APK MiB | 22.06 |
| 条目数 | 3278 |
| 压缩合计 MiB | 21.68 |
| 原始合计 MiB | 52.84 |
| DEX 文件数 | 7 |
| DEX 包归属原始 MiB | 23.48 |
| DEX 定义方法数 | 246,234 |
| DEX 引用方法数 | 271,340 |

#### 顶层构成 (压缩 >= 16 KiB 或基线中存在)

| 组 | 压缩 MiB | 原始 MiB | 文件数 |
| --- | ---: | ---: | ---: |
| dex | 15.84 | 42.75 | 7 |
| resources.arsc | 2.25 | 2.25 | 1 |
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

#### 最大条目 (前 30)

| 压缩 MiB | 原始 MiB | 条目 |
| ---: | ---: | --- |
| 4.18 | 11.22 | classes4.dex |
| 3.60 | 9.42 | classes.dex |
| 3.59 | 10.19 | classes5.dex |
| 3.16 | 8.78 | classes3.dex |
| 2.25 | 2.25 | resources.arsc |
| 1.11 | 2.68 | classes6.dex |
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

### inrt-v6.8.1-armeabi-v7a.apk

- 路径: `E:/.cache/finale-host-d33/app/build/outputs/apk/inrt/release/inrt-v6.8.1-armeabi-v7a.apk`
- SHA-256: `7f7d0019189f9310b417961ede4181f454ffad082ffa380807e1d5a37a9b8c4e`

| 指标 | 值 |
| --- | ---: |
| APK 字节 | 21,862,065 |
| APK MiB | 20.85 |
| 条目数 | 3260 |
| 压缩合计 MiB | 20.47 |
| 原始合计 MiB | 49.28 |
| DEX 文件数 | 7 |
| DEX 包归属原始 MiB | 23.48 |
| DEX 定义方法数 | 246,234 |
| DEX 引用方法数 | 271,340 |

#### 顶层构成 (压缩 >= 16 KiB 或基线中存在)

| 组 | 压缩 MiB | 原始 MiB | 文件数 |
| --- | ---: | ---: | ---: |
| dex | 15.84 | 42.75 | 7 |
| resources.arsc | 2.25 | 2.25 | 1 |
| res | 1.51 | 2.02 | 2512 |
| lib/armeabi-v7a | 0.34 | 0.83 | 6 |
| other/org/mozilla/javascript | 0.12 | 0.43 | 13 |
| other/org/joda/time | 0.12 | 0.19 | 484 |
| assets/(root files) | 0.09 | 0.17 | 3 |
| META-INF | 0.04 | 0.10 | 181 |
| other/okhttp3/internal | 0.04 | 0.04 | 2 |
| other/(root files) | 0.03 | 0.09 | 3 |
| assets/ui | 0.02 | 0.10 | 1 |
| other/org/eclipse/paho | 0.02 | 0.04 | 17 |

#### 最大条目 (前 30)

| 压缩 MiB | 原始 MiB | 条目 |
| ---: | ---: | --- |
| 4.18 | 11.22 | classes4.dex |
| 3.60 | 9.42 | classes.dex |
| 3.59 | 10.19 | classes5.dex |
| 3.16 | 8.78 | classes3.dex |
| 2.25 | 2.25 | resources.arsc |
| 1.11 | 2.68 | classes6.dex |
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
| 0.01 | 0.01 | res/Jl.png |
| 0.01 | 0.04 | org/mozilla/javascript/resources/Messages_es.properties |
| 0.01 | 0.03 | org/mozilla/javascript/resources/Messages_zh_TW.properties |

### inrt-v6.8.1-x86_64.apk

- 路径: `E:/.cache/finale-host-d33/app/build/outputs/apk/inrt/release/inrt-v6.8.1-x86_64.apk`
- SHA-256: `3cd2c8b6eca8d75897b8844e4e69e3036946138e73e83d6896265d151911e45e`

| 指标 | 值 |
| --- | ---: |
| APK 字节 | 21,931,495 |
| APK MiB | 20.92 |
| 条目数 | 3260 |
| 压缩合计 MiB | 20.54 |
| 原始合计 MiB | 49.65 |
| DEX 文件数 | 7 |
| DEX 包归属原始 MiB | 23.48 |
| DEX 定义方法数 | 246,234 |
| DEX 引用方法数 | 271,340 |

#### 顶层构成 (压缩 >= 16 KiB 或基线中存在)

| 组 | 压缩 MiB | 原始 MiB | 文件数 |
| --- | ---: | ---: | ---: |
| dex | 15.84 | 42.75 | 7 |
| resources.arsc | 2.25 | 2.25 | 1 |
| res | 1.51 | 2.02 | 2512 |
| lib/x86_64 | 0.41 | 1.21 | 6 |
| other/org/mozilla/javascript | 0.12 | 0.43 | 13 |
| other/org/joda/time | 0.12 | 0.19 | 484 |
| assets/(root files) | 0.09 | 0.17 | 3 |
| META-INF | 0.04 | 0.10 | 181 |
| other/okhttp3/internal | 0.04 | 0.04 | 2 |
| other/(root files) | 0.03 | 0.09 | 3 |
| assets/ui | 0.02 | 0.10 | 1 |
| other/org/eclipse/paho | 0.02 | 0.04 | 17 |

#### 最大条目 (前 30)

| 压缩 MiB | 原始 MiB | 条目 |
| ---: | ---: | --- |
| 4.18 | 11.22 | classes4.dex |
| 3.60 | 9.42 | classes.dex |
| 3.59 | 10.19 | classes5.dex |
| 3.16 | 8.78 | classes3.dex |
| 2.25 | 2.25 | resources.arsc |
| 1.11 | 2.68 | classes6.dex |
| 0.39 | 1.17 | lib/x86_64/libc++_shared.so |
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
| 0.01 | 0.01 | res/Jl.png |
| 0.01 | 0.04 | org/mozilla/javascript/resources/Messages_es.properties |
| 0.01 | 0.03 | org/mozilla/javascript/resources/Messages_zh_TW.properties |

### inrt-v6.8.1-x86.apk

- 路径: `E:/.cache/finale-host-d33/app/build/outputs/apk/inrt/release/inrt-v6.8.1-x86.apk`
- SHA-256: `08d6eea5299e9fcb9a44b0ae12129ed62379858c5e9b713eb136499dc166f2f3`

| 指标 | 值 |
| --- | ---: |
| APK 字节 | 21,935,145 |
| APK MiB | 20.92 |
| 条目数 | 3260 |
| 压缩合计 MiB | 20.54 |
| 原始合计 MiB | 49.57 |
| DEX 文件数 | 7 |
| DEX 包归属原始 MiB | 23.48 |
| DEX 定义方法数 | 246,234 |
| DEX 引用方法数 | 271,340 |

#### 顶层构成 (压缩 >= 16 KiB 或基线中存在)

| 组 | 压缩 MiB | 原始 MiB | 文件数 |
| --- | ---: | ---: | ---: |
| dex | 15.84 | 42.75 | 7 |
| resources.arsc | 2.25 | 2.25 | 1 |
| res | 1.51 | 2.02 | 2512 |
| lib/x86 | 0.41 | 1.12 | 6 |
| other/org/mozilla/javascript | 0.12 | 0.43 | 13 |
| other/org/joda/time | 0.12 | 0.19 | 484 |
| assets/(root files) | 0.09 | 0.17 | 3 |
| META-INF | 0.04 | 0.10 | 181 |
| other/okhttp3/internal | 0.04 | 0.04 | 2 |
| other/(root files) | 0.03 | 0.09 | 3 |
| assets/ui | 0.02 | 0.10 | 1 |
| other/org/eclipse/paho | 0.02 | 0.04 | 17 |

#### 最大条目 (前 30)

| 压缩 MiB | 原始 MiB | 条目 |
| ---: | ---: | --- |
| 4.18 | 11.22 | classes4.dex |
| 3.60 | 9.42 | classes.dex |
| 3.59 | 10.19 | classes5.dex |
| 3.16 | 8.78 | classes3.dex |
| 2.25 | 2.25 | resources.arsc |
| 1.11 | 2.68 | classes6.dex |
| 0.40 | 1.09 | lib/x86/libc++_shared.so |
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
| 0.01 | 0.01 | res/Jl.png |
| 0.01 | 0.04 | org/mozilla/javascript/resources/Messages_es.properties |
| 0.01 | 0.03 | org/mozilla/javascript/resources/Messages_zh_TW.properties |
