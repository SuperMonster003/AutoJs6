# 插件导出 Java 包试点 (2026-11-03)

对象: 6.8.0 把内置库插件化后, 脚本 `net.sourceforge.pinyin4j.PinyinHelper` 一类的 Java 直接访问失效. 试点让官方插件把库的 Java 包导出给脚本, 未安装等情况下在错误后附带指引. 试点插件: Pinyin4j 1.4.0.

## 1. 做法

- 登记表 `core/plugin/javapackage/PluginJavaPackageCatalog`: 包前缀 -> 插件包名, 插件中心 engine, 标题, 最低版本 (首项 `net.sourceforge.pinyin4j` -> Pinyin4j 1.4.0). 插件只能导出登记给它的包, 且须在 application meta-data `org.autojs.plugin.javaPackages.EXPORTS` 中声明; 登记表不收 `java.`, `android.`, `kotlin.`, `org.mozilla.`, `org.autojs.` 等前缀 (单元测试守护).
- 加载: `AndroidClassLoader.loadClass` 在宿主 (`parent.loadClass`) 抛出 `ClassNotFoundException` 之后才查登记表, 命中时由 `PluginJavaPackages` 从插件 APK 加载. 加载器为 `PathClassLoader(插件 APK, 父加载器 = 启动类加载器)`, 库在插件 APK 内解析自己的依赖; 不绑定服务, 不启动插件进程. 状态 (安装, 授权, 插件中心开关, 导出声明) 缓存到插件的包广播或插件中心开关 (`PluginStateChangeRegistry`); 每个已安装版本一个加载器, 卸载后移除.
- 指引: 名字失败时 Rhino 不报错, 名字成为 Java 包, 脚本在调用, `new` 或 `importClass` 时才失败. `new` 与 `importClass` 的消息含 `[JavaPackage <名字>]`; 解释模式下调用静态方法 (直接或经变量) 的消息只有方法名 (`toHanyuPinyinStringArray is not a function, it is object.`), `importPackage` 之后按类名调用的消息只有类名 (`"PinyinHelper" is not defined.`). 因此 `PluginJavaPackages` 记下最近 32 个找不到类的登记名字 (只在登记包下的查找失败时记一次), 消息不含包名时用其中的方法名或类名补全. `ScriptEngineService` 在脚本因错误结束时把错误交给 `PluginJavaPackageMessages.forError` 读一次 (含 cause 链), 名字属于登记包且插件不能使用时, 在错误之后打印指引并附到 toast. 四种原因 (未安装, 未授权, 插件中心关闭, 版本没有导出) 与打包应用各一条消息, 10 种语言 (`strings_plugin_java_packages.xml`).
- 顺带: `AndroidClassLoader.loadClass` 遍历 `runtime.loadDex / loadJar / loadAar` 登记的加载器时, 不再为每个 `ClassNotFoundException` 打印异常栈 (其他异常照常打印).
- 插件侧: `-keep class net.sourceforge.pinyin4j.** { *; }` 与上述 meta-data. classes.dex 压缩后多约 2.8 KB; 1.4.0 安装包比 1.3.2 大约 390 KB, 来自 1.3.2 之后加入的 6 张系统应用图标底图, 与本项无关.

未做: Rhino 层占位对象 (方案中的第 2 层). 取出方法再调用 (`var f = ...PinyinHelper.toHanyuPinyinStringArray; f(1)`) 的消息只有变量名 (`f is not a function, it is object.`), 没有指引; 脚本自己 `catch` 的错误也没有指引. `java.lang.Class.forName("net.sourceforge.pinyin4j.PinyinHelper")` 由调用方的类加载器查找, 不经 `AndroidClassLoader`, 仍找不到.

## 2. 计时

设备 XQ-AT72 (QV710AF65F, Android 12), 宿主 debug 构建: 基线为 HEAD 41e78091e6 (versionCode 6640), 试点为同一 HEAD 加本项改动. 两个构建交替安装各跑一轮 (A B A B), 每轮先暖机一次, 再把 `tools/augment/bench/java_packages/bench.js` 与 `bench_dex.js` 各跑 5 次; 四段的宿主进程都在 background 调度组 (PCY bg). 插件 Pinyin4j 1.4.0 已安装并启用. 命令:

```
py -3.12 -I tools/augment/device_java_packages_check.py -s QV710AF65F bench --probe-apk <Pinyin4j 1.3.2 APK> --runs 5 --label <名> --json <名>.json
py -3.12 -I tools/augment/device_java_packages_check.py compare baseline1.json pilot1.json baseline2.json pilot2.json
```

中位数, 微秒 / 次:

| 项 | 基线 1 | 试点 1 | 基线 2 | 试点 2 | 结论 |
| --- | --- | --- | --- | --- | --- |
| ref-loop (空循环一次) | 0.549 | 0.544 | 0.543 | 0.547 | 设备状态一致 |
| ref-type-error (`undefined.x`) | 185.0 | 185.9 | 187.0 | 189.1 | 设备状态一致 |
| cached-class-field (`android.graphics.Color.RED`) | 5.45 | 5.56 | 5.42 | 5.63 | 稳态不变 |
| cached-static-call (`java.lang.Math.abs(-1)`) | 46.5 | 22.7 | 36.6 | 37.1 | 第 2 轮相同, 第 1 轮基线偏高为噪声 |
| first-lookup-host-class (22 个宿主类, 新作用域) | 19165 | 17773 | 19580 | 18221 | 成功路径不变 (主要是 Rhino 反射成员) |
| miss-new-name (找不到的新名字) | 322.4 | 324.2 | 320.7 | 320.7 | 登记表检查测不出 (< 1%) |
| miss-catalog-name (登记包下找不到的名字) | 313.2 | 484.8 | 321.0 | 479.2 | +约 160 us: 插件加载器里再找一次 |
| miss-new-name-with-dex (`runtime.loadDex` 之后) | 2156.5 | 695.1 | 2205.4 | 692.4 | 约 3.1 倍快: 不再打印异常栈 |
| plugin-class-first-lookup (`net.sourceforge.pinyin4j.PinyinHelper`, 新作用域) | - | 2974 | - | 2923 | 每个脚本首次访问一次 |
| plugin-direct-call (`PinyinHelper.toHanyuPinyinStringArray`) | - | 46.5 | - | 58.8 | |
| module-call (`pinyin4j.of`, Binder) | 7138 | 6852 | 6962 | 6775 | 直接调用约快 120-150 倍 |
| guidance-plain-message (`forError`, 消息无包名) | - | 29.0 | - | 40.6 | 含 Rhino 调 Java 静态方法的开销, 每个失败脚本一次 |
| guidance-marked-message (`forError`, 消息含登记包) | - | 47.5 | - | 61.9 | 同上, 状态已缓存 |

读法:

- 不引用登记包的脚本: 稳态与找不到名字的路径都与基线相同. 登记表只在 `parent.loadClass` 失败之后查, 每有一个点查一次 HashMap.
- 引用登记包的脚本: 包路径上每个新段 (如 `net.sourceforge.pinyin4j`, `.format`) 先按类找, 宿主找不到后再到插件加载器里找, 每段每个作用域多约 160 us. 进程内第一次还要读一次插件状态并创建加载器 (暖机那次, 未单独计时).
- 指引: 只在脚本因错误结束时读一次. 上表是只认 `[JavaPackage <名字>]` 的初版; 最终代码见下节, 约为一次 Rhino TypeError (约 185 us) 的 1/4 到 1/2, 其中大半是脚本调 Java 的桥接开销, 实际出口处的调用更少.
- 数值是 debug 构建 + background 调度组, 绝对值偏大, 只比较同一状态下的比值.

### 最终代码复测

最终代码在登记包下的查找失败时记下名字 (最多 32 个), 指引在消息不含包名时用方法名或类名补全. 同一设备另跑两轮 (PCY bg, 插件已启用): 试点 3 用正则匹配消息, 试点 4 改为 `indexOf` 后向前扫描名字 (最终代码). 中位数, 微秒 / 次, 括号内为与同一文件 ref-type-error 之比:

| 项 | 试点 1 | 试点 2 | 试点 3 (正则) | 试点 4 (最终) |
| --- | --- | --- | --- | --- |
| ref-type-error | 185.9 | 189.1 | 198.2 | 186.7 |
| miss-new-name | 324.2 (1.74) | 320.7 (1.70) | 333.7 (1.68) | 328.9 (1.76) |
| miss-catalog-name | 484.8 (2.61) | 479.2 (2.53) | 503.6 (2.54) | 498.1 (2.67) |
| miss-new-name-with-dex | 695.1 (3.74) | 692.4 (3.66) | 714.3 (3.60) | 700.0 (3.75) |
| guidance-plain-message | 29.0 (0.16) | 40.6 (0.21) | 94.7 (0.48) | 48.8 (0.26) |
| guidance-marked-message | 47.5 (0.26) | 61.9 (0.33) | 247.1 (1.25) | 68.8 (0.37) |
| guidance-called-message (`toHanyuPinyinStringArray is not a function, it is object.`) | - | - | - | 85.5 (0.46) |

- 记下名字不改变查找路径: miss-catalog-name 与 miss-new-name 和 ref-type-error 之比与试点 1 / 2 相同.
- 正则 `([\w.$]+) is not a function` 在长包名上逐位回溯, 使指引一步慢到 3 至 4 倍; 改为 `indexOf` 加向前扫描后回到初版的量级.

## 3. 插件状态用例

命令 (最终代码, 宿主 debug 构建, XQ-AT72; 插件 Pinyin4j 1.4.0 与 1.3.2 为 release 构建):

```
py -3.12 -I tools/augment/device_java_packages_check.py -s QV710AF65F states --plugin-apk <Pinyin4j 1.4.0 APK> --old-plugin-apk <Pinyin4j 1.3.2 APK>
```

结果 PASS (38 项). 每一态六种写法, "指引" 指错误之后打印了该态的指引, 且脚本没有运行到底:

| 写法 | 未安装 | 1.3.2 (无导出) | 1.4.0 已启用 | 插件中心关闭 | 卸载后 |
| --- | --- | --- | --- | --- | --- |
| 静态方法调用 `net.sourceforge.pinyin4j.PinyinHelper.toHanyuPinyinStringArray(c)` | 指引 | 指引 | 运行到底 | 指引 | 指引 |
| `importClass(net.sourceforge.pinyin4j.PinyinHelper)` | 指引 | 指引 | 运行到底 | 指引 | 指引 |
| `new net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat()` | 指引 | 指引 | 运行到底 | 指引 | 指引 |
| 先赋给变量再调用 | 指引 | 指引 | 运行到底 | 指引 | 指引 |
| `importPackage(net.sourceforge.pinyin4j)` 后按类名调用 | 指引 | 指引 | 运行到底 | 指引 | 指引 |
| 取出方法再调用 (`var f = ...; f(c)`) | 无指引 | 无指引 | 运行到底 | 无指引 | 无指引 |

已启用时 `bench/java_packages/functional.js` 各项: `typeof` 为 function; 直接调用得 han4, `Packages` 路径得 guo2, `importClass` 后得 zhong1; `importPackage(net.sourceforge.pinyin4j.format)` 加大写, 声调符号与 `u` 字符的输出格式得 ZHŌNGGUÓ (pinyin4j 2.5.1 的 toHanYuPinyinString 向后查找更长词条到达字符串末尾时不加分隔符, 两个字不构成词条时没有空格, 是库本身的行为); 受检异常的类名为 `net.sourceforge.pinyin4j.format.exception.BadHanyuPinyinOutputFormatCombination`; 类与其加载器来自插件 APK (`[true, true]`); 同时调用 `pinyin4j` 模块照常可用.

各态之间只靠包广播与插件中心开关使缓存失效, 同一宿主进程内没有重启: 安装 1.3.2 -> 1.4.0 之后立即可用, 关闭开关之后立即给出 "已禁用" 指引, 卸载之后立即给出 "未安装" 指引.

首轮运行发现解释模式下静态方法调用与变量写法的消息不含包名 (单元测试原先假定的 `Cannot call property ... in object [JavaPackage ...]` 是错的), 最终代码由此加上 "记下未找到的名字" 一步, `PluginJavaPackageMessagesTest` 改用设备上的实际消息.

## 4. 已不再内置的库 (2026-11-04)

其他插件接管的库不满足导出条件 (依赖插件自己的 Context, assets, 数据库或 manifest 登记, 或原生库), 6.8.0 直接移除的库没有插件, 因此登记表另列 `RETIRED`: 这些包从不加载, 只在找不到时记下名字, 脚本因错误结束时说明该库已不再内置, 有替代模块时给出模块与插件 (打包应用只给第一句). 只登记当前宿主 APK 中已不存在的包 (按 dex 中的类型描述符核对); Rapid OCR (`com.benjaminwan.ocrlibrary`) 的类仍在宿主中, 未登记.

| 包 | 库 | 替代 |
| --- | --- | --- |
| `com.zqc.opencc` | OpenCC (android-opencc) | `opencc` 模块, 插件 3-Hanzi CC |
| `com.google.mlkit.vision.barcode` | ML Kit Barcode Scanning | `barcode` 模块, 插件 ML Kit Barcode |
| `com.google.mlkit.vision.text` | ML Kit Text Recognition | `ocr` 模块, 插件 ML Kit OCR (Chinese) |
| `com.google.mlkit` (其余, 如 `vision.common.InputImage`) | ML Kit | `ocr` / `barcode` 模块 |
| `javax.mail`, `javax.activation`, `com.sun.mail` | JavaMail | `mail` 模块, 插件 3-Stamp Mail |
| `com.huaban.analysis.jieba` | Jieba Analysis | 无 |
| `org.apache.commons.lang3`, `org.apache.commons.io` | Apache Commons Lang3, Commons IO | 无 |
| `com.fasterxml.jackson`, `com.ibm.icu`, `org.apache.log4j`, `de.mindpipe.android.logging.log4j` | Jackson, ICU4J, Log4j, Android Logging Log4j | 无 |
| `com.vladsch.flexmark`, `org.kohsuke.github`, `com.jaredrummler.android.device`, `org.spongycastle` | Flexmark, GitHub API, Android Device Names, Spongy Castle | 无 |

消息不提 `runtime.loadJar`: 它只把 jar 中的类转为 dex, 不保留 jar 内的资源, Jieba, ICU4J, JavaMail 等依赖自带资源的库用它加载后仍不能工作.

设备 (同上, 宿主 debug 构建): `device_java_packages_check.py -s QV710AF65F retired` PASS, 五种写法都以对应库的说明结束: 静态方法调用 (`org.apache.commons.lang3.StringUtils.isBlank`), `importClass(javax.mail.Session)` (带 3-Stamp Mail), `new com.huaban.analysis.jieba.JiebaSegmenter()`, `importPackage(com.zqc.opencc.android.lib)` 后按类名调用 (带 3-Hanzi CC), `importClass(com.google.mlkit.vision.common.InputImage)` (取最长登记 `com.google.mlkit`, 带两个 ML Kit 插件). 同一构建重跑第 3 节的插件状态用例 PASS (38 项; 旧版插件改用 1.3.0, 同样没有导出).

查找路径不变: 已不再内置的包与导出包共用一张表, 找不到的名字仍是每有一个点查一次表.

## 5. Java Libraries 插件 (2026-11-05)

宿主 4af7048853 把 `org.apache.commons.lang3`, `org.apache.commons.io`, `com.fasterxml.jackson` 从 `RETIRED` 移到导出登记, 由官方插件 Java Libraries 1.0.0 (`io.github.supermonster003.autojs6.plugin.java.libraries`, engine `java-libraries`) 提供 Commons Lang3 3.18.0, Commons IO 2.8.0 与 Jackson 2.13.4.2. 第 4 节表中这三个包所在的两行不再适用; ICU4J (`com.ibm.icu`) 等其余条目仍在 `RETIRED`.

设备 XQ-AT72 (QV710AF65F, Android 12). 宿主为 4af7048853 的 debug 构建 (versionCode 6640, 官方证书, 在隔离克隆中构建). 插件为 jl-p0 于 2026-11-05 12:17 构建的 debug 包 (1.0.0, versionCode 4, 3184756 字节, 官方证书), 安装后即已授权并默认启用, 不需要手动授权. 命令:

```
py -3.12 -I tools/augment/device_java_packages_check.py -s QV710AF65F java-libraries --plugin-apk <Java Libraries 1.0.0 APK>
py -3.12 -I tools/augment/device_java_packages_check.py -s QV710AF65F retired
py -3.12 -I tools/augment/device_java_packages_check.py -s QV710AF65F states --plugin-apk <Pinyin4j 1.4.0 APK> --old-plugin-apk <Pinyin4j 1.3.2 APK>
```

结果: java-libraries PASS (38 项), retired PASS (5 项), states PASS (38 项; 脚本按插件参数化之后的回归, 插件为 Pinyin4j 仓库 `releases/` 下的 1.4.0 与 1.3.2 发布包). 1.0.0 是 Java Libraries 的首个版本, 因此没有 "版本没有导出" 一态. 六种写法覆盖三个包, "指引" 指错误之后打印了该态的 Java Libraries 指引, 且脚本没有运行到底:

| 写法 | 未安装 | 1.0.0 已启用 | 插件中心关闭 | 卸载后 |
| --- | --- | --- | --- | --- |
| 静态方法调用 `org.apache.commons.lang3.StringUtils.isBlank('')` | 指引 | 运行到底 | 指引 | 指引 |
| `importClass(org.apache.commons.io.IOUtils)` | 指引 | 运行到底 | 指引 | 指引 |
| `new com.fasterxml.jackson.databind.ObjectMapper()` | 指引 | 运行到底 | 指引 | 指引 |
| 先赋给变量再调用 (`var U = org.apache.commons.io.FilenameUtils; U.getExtension(...)`) | 指引 | 运行到底 | 指引 | 指引 |
| `importPackage(com.fasterxml.jackson.databind)` 后 `new ObjectMapper()` | 指引 | 运行到底 | 指引 | 指引 |
| 取出方法再调用 (`var f = ...StringUtils.isBlank; f('')`) | 无指引 | 运行到底 | 无指引 | 无指引 |

已启用时 `bench/java_packages/functional_java_libraries.js` 各项 (值转为字符串后比较):

- Commons Lang3: `typeof` 对 `StringUtils`, `IOUtils`, `ObjectMapper` 都是 function; `StringUtils.isBlank` 对 `'  '`, `'a'`, `null` 得 true, false, true; `importClass` 之后 `StringUtils.abbreviate('abcdefgh', 6)` 得 `abc...`.
- Commons IO: `IOUtils.toString(ByteArrayInputStream, 'UTF-8')` 得 `hello io`; 经 `Packages` 调用 `FilenameUtils.getExtension('a/b.tar.gz')` 得 gz; `FileUtils.writeStringToFile` 与 `readFileToString` 在应用缓存目录往返得 x1.
- Jackson: `importPackage` 之后 `ObjectMapper.writeValueAsString(LinkedHashMap)` 得 `{"name":"aj6","ok":true}`; `readTree` 得数组长度 3, `path('b').path('c').asText()` 得 d; `readValue(json, java.util.Map)` 得 v 与 2; `new JsonFactory().getFormatName()` 得 JSON; `typeof com.fasterxml.jackson.annotation.JsonProperty` 为 function.
- 加载器: Lang3 (`MutableInt`), IO (`StringBuilderWriter`), Jackson (`ObjectMapper`) 的类都由 `PathClassLoader` 加载, 加载器的路径含插件当前的 `ApplicationInfo.sourceDir` (各为 `[true, true]`); jackson-core 的 `JsonFactory` 与 jackson-databind 是同一加载器 (每个插件一个加载器).

与 Pinyin4j 相同, 脚本在各态之间不重启宿主: 安装之后立即可用, 关闭插件中心开关之后立即给出 "已禁用" 指引, 卸载之后立即给出 "未安装" 指引.

`retired` 的静态方法调用一项改用 `com.ibm.icu.text.Transliterator.getInstance('Any-Latin')` (ICU4J), 以该库的说明结束; 其余四项不变.

## 6. 打包应用带入 (Java Libraries P2, 2026-11-05)

打包时按类名扫描脚本 (或勾选 "Java Libraries" 库), 从已安装的插件 APK 生成载荷写进 `assets/java-packages/` (宿主 acc80bf6bb); 打包应用运行时先用带入的副本 (解出到 `noBackupFilesDir/java-packages/`, 只读, `DexClassLoader`), 没有带入时退回已安装插件 (105dde572a). 本节为真机端到端检查.

设备 XQ-AT72 (QV710AF65F, Android 12). 构建均在隔离克隆中完成:

- 宿主: debug 构建 (versionCode 6640, 官方证书), 含 P2.1 / P2.2 的改动, 由 androidTest 在其中打包.
- Runtime Kit: 同一克隆 `:app:generateRuntimeKit` (`autojs6-runtime-kit-v6.8.1+6640-arm64-v8a`), 含下文的打包应用错误报告修复.
- 模板: APK Builder Template 仓库 4265520 以 `-Pautojs.apkBuilder.templatePlugin.runtimeKitDir=<该 Kit>` 构建的 debug 包.
- 插件: Java Libraries 1.0.0 debug 包 (versionCode 5), Pinyin4j 仓库 `releases/` 下的 1.4.0 发布包.

```
py -3.12 -I tools/augment/device_packaged_java_packages_check.py -s QV710AF65F --host-apk <宿主 debug APK> --test-apk <androidTest APK> --template-apk <模板 debug APK> --plugin-apk <Java Libraries APK> --pinyin4j-apk <Pinyin4j 1.4.0 APK> --work <目录>
```

`PackagedJavaPackagesProducerDeviceTest` 用真实的打包流程生成四个应用, 再由脚本逐个安装运行. 结果: PASS (0 failures).

| 应用 | 脚本写法 | 打包时 | 应用字节数 | 载荷 | 扫描 / 生成载荷 |
| --- | --- | --- | --- | --- | --- |
| a | 按类名引用 Java Libraries 的三个包 | 两个插件均已安装 | 39294798 | Java Libraries: 2861745 字节, 15 个条目, 5 个 dex | 1 ms / 379 ms |
| b | 经 `Packages[...]` 拼接名字引用, 勾选 "Java Libraries" | 同上 | 39294799 | 同 a | 0 ms / 352 ms |
| c | 同 a | Java Libraries 未安装 | 36447827 | 无 | 2 ms / 1 ms |
| d | 按类名引用 Pinyin4j | 两个插件均已安装 | 36734788 | Pinyin4j: 287487 字节, 13 个条目, 1 个 dex, 4 个 `pinyindb/` 资源 | 0 ms / 69 ms |

- 每个载荷只含 `classes*.dex` 与 Java 资源, SHA-256 与大小同说明 json 一致.
- 打包成功对话框的提示: a / b / d 列出带入的包与来源插件. c 列出未带入的三个包, 说明 Java Libraries 未安装, 并给出最低版本 1.0.0, 在插件中心安装后重新打包.

运行: 每个应用在两个插件都未安装与都已安装时各运行一次. 探针 (`StringUtils.abbreviate`, `IOUtils.toString`, `ObjectMapper` 序列化与反序列化; Pinyin4j 为 `toHanyuPinyinStringArray` 与输出格式) 捕获各自的错误, 脚本最后在探针之外调用一次:

| 应用 | 插件未安装 | 插件已安装 |
| --- | --- | --- |
| a | 5 项通过, 类来自带入副本的 `DexClassLoader`, 副本存在且只读, 运行到底 | 同左 (有带入副本时不用已安装插件) |
| b | 同 a | 同 a |
| c | 4 项失败, 最后的调用以错误结束, 其后打印打包应用指引 | 5 项通过, 类来自已安装插件的 `PathClassLoader`, 没有副本 |
| d | 4 项通过, 拼音数据经副本的类加载器读取, 运行到底 | 同左 |

c 在插件未安装时的指引 (控制台, 设备语言为英文):

```
The Java class org.apache.commons.lang3.StringUtils is provided by the official plugin "Java Libraries". Install and enable the plugin (1.0.0 or later) on this device.
```

c 的失败探针消息与第 3 节一致: 调用方法时 Rhino 只给出方法名 (`abbreviate is not a function, it is object.`), 构造类时给出包名 (`[JavaPackage com.fasterxml.jackson.databind.ObjectMapper]`).

首轮发现的问题: 打包应用的未捕获错误不经过 `ScriptEngineService.onException`, `LoopBasedJavaScriptEngineWithDecryption` 只打印堆栈. 错误只由 `LoopBasedJavaScriptEngine` 的打包应用分支经 `ScriptRuntime.popException` 报告 (toast 与控制台堆栈), 不调用 `PluginJavaPackageMessages.forError`. 因此打包应用此前既没有缺失插件的指引, 也没有第 4 节 "已不再内置" 的说明 (单元测试只覆盖了消息本身). 修复: `popException` 增加 `guidance` 参数, 指引接在 toast 消息之后, 并在堆栈之后打印到控制台; 打包应用分支传入 `forError(t)`. 宿主自身运行脚本的路径不变. 第 4 节的说明在打包应用中走同一路径, 未另做设备检查.

模板插件在本机插件中心处于关闭状态, 关闭时宿主不会向打包提供它. 脚本经 `run-as` 临时打开 debug 宿主的 `shared_prefs/plugin_center_enable_state.xml`, 结束时按原字节还原 (日志 "enable state: restored").

还原: 原宿主 (6.8.0, versionCode 5935) 装回, md5 一致. 测试包, 模板, 两个插件与四个应用均已卸载 (检查前设备上都没有), 设备上的输出已删除.
