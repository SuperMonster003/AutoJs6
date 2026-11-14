# 伴生包格式 v1 (pack-format-v1)

本文是 [ROADMAP.md](ROADMAP.md) 附录 B 的正式版 (P1.1), 规定伴生包 (`format` 为 `autojs6-companion-pack`, `formatVersion` 为 1) 的文件与 zip 结构, `pack.json` 的字段, 大小限制, 读取与写出规则, 错误码, 计划器的判定规则, 以及校验工具 `tools/companion/pack_inspect.py` 与样本包. 与附录 B 草案不同之处以本文为准 (见附录).

- 写入方: 导出向导 (P2.4 / P2.5) 与之后的命令行 `build` (P9.1), 经 `CompanionPackWriter` 或同样的规则写出. 读取方: 设备内的打开与应用 (P3), 无人值守入口 (P6), 命令行 `inspect` / `deploy` (P7), 经 `CompanionPackReader` 或同样的规则读取.
- 源码路径相对 `app/src/main/java/org/autojs/autojs/`, 均在 `core/companion/`: `CompanionPack.kt` (结构, 条目名, 上限, 错误码), `CompanionPackManifest.kt` (`pack.json`), `CompanionPackReader.kt`, `CompanionPackWriter.kt`, `CompanionPackPlanner.kt` 与 `CompanionPlan.kt` (计划器). 决策与任务编号 (D / T / Q / P / R) 见 ROADMAP.
- "必填" 指读取方在缺少该字段或类型不对时拒绝整个包. "错误码" 指 `CompanionPackException.Reason` (第 6 节), 校验工具的 `FAIL` 行以同一错误码开头.
- JSON 的写法与设置归档相同 (`docs/settings/archive-format-v1.md` 开头的约定): UTF-8 无 BOM, 由 `SettingsJson` 写出, 缩进 2 空格, 键后为 `": "`, LF 换行, 文件末尾没有换行, 空对象与空数组写作 `{}` 与 `[]`, 非 ASCII 字符写字面量, `/` 不转义. 读取同样经 `SettingsJson`: 重复的键, 非有限数与语法错误都拒绝. 与设置归档不同的是, 本格式的整数字段只接受不带小数点与指数的整数 (`393.0` 视为类型错误), 以便各语言的读取方结果一致.

## 1. 文件

- 后缀 `.aj6pack` (D6). 导出向导的建议名为 `autojs6-companion-<yyyyMMdd-HHmmss>.aj6pack` (`CompanionPack.defaultFileName`, 时间按系统时区与 `Locale.ROOT` 格式化).
- 文件是一个普通 zip, 可以用任何解压工具查看; 但只有符合本文的 zip 才是伴生包. "用 AutoJs6 打开" (T11) 按文件头与第一个条目 `pack.json` 识别, 不看后缀.
- 一个伴生包只对应一次导出; 应用时不修改它.

## 2. zip 结构

### 2.1 条目与顺序

| 顺序 | 条目 | 内容 | 压缩方式 | 是否必有 |
| --- | --- | --- | --- | --- |
| 1 | `pack.json` | 清单 (第 3 节) | DEFLATED (读取方也接受 STORED) | 必有, 且必须是第一个条目 |
| 2 | `settings/archive.zip` | 内嵌设置归档, 原样的设置归档 v1 (T4) | STORED | `pack.json` 的 `settings` 不为 null 时 |
| 3 | `host/<文件名>.apk` | AutoJs6 自身的安装包 (T18) | STORED | `host.apk` 不为 null 时 |
| 4 | `plugins/<包名>/<文件名>.apk` | 插件安装包, 每个内嵌插件一个 | STORED | `plugins[].apk` 不为 null 时 |
| 5 | `files/<路径>` | 脚本与项目文件 (D5, D13) | DEFLATED (读取方也接受 STORED) | `files.entries` 中每项一个 |

- 条目必须按上表的种类顺序出现: 种类靠后的条目之后不能再出现种类靠前的条目 (错误码 `ENTRY_ORDER`). 同一种类内部的顺序不限; 写入方按 `pack.json` 中 `plugins` 与 `files.entries` 的顺序写出.
- 安装包与设置归档必须是 STORED (错误码 `BAD_COMPRESSION`): 写入方事先算好 CRC-32, 大小与 SHA-256 (第 5 节), 读取方在本地文件头就能拿到大小, 安装包也不必再压缩一次.
- 不写目录条目 (以 `/` 结尾的条目名不合法); 空目录不会被携带.
- 不用 zip64: 整包与每个条目都小于 4 GiB (2.4), 条目数远小于 65535. 不加密, 不分卷; 允许 zip 注释 (写入方不写).
- 清单列出的每个条目都必须存在 (`MISSING_ENTRY`), zip 里不能有清单未列出的条目 (`UNLISTED_ENTRY`), 同名条目只能出现一次 (`DUPLICATE_ENTRY`).

### 2.2 条目名

条目名以 UTF-8 编码 (zip 的通用标志第 11 位), 只接受以下五种形状, 其他一律为 `BAD_ENTRY_NAME` (`CompanionPack.kindOf`; 第一个条目不是 `pack.json` 时为 `MANIFEST_NOT_FIRST`, 见 4.1):

| 形状 | 规则 |
| --- | --- |
| `pack.json` | 固定 |
| `settings/archive.zip` | 固定 |
| `host/<文件名>` | `<文件名>` 符合 `[A-Za-z0-9][A-Za-z0-9._+-]*\.apk`, 至多 255 字节 |
| `plugins/<包名>/<文件名>` | `<包名>` 为 application id (两段以上以 `.` 分隔的 Java 标识符, 与设置归档相同), 至多 255 个字符; `<文件名>` 同上; `<包名>` 必须等于该条目所属插件的 `packageName` |
| `files/<路径>` | `<路径>` 符合 2.3 |

因此含 `..` 或 `.` 段, 空段 (`//`), 以 `/` 开头 (绝对路径), 含反斜杠, 以 `/` 结尾的条目名都不合法. 内嵌安装包的文件名由写入方决定 (导出向导用 `base.apk`), 读取方不依赖它.

### 2.3 `files/` 下的路径

`<路径>` 是相对工作目录的路径, 也是 `files.entries[].path` 的值 (`CompanionPack.isFilePath`):

- 以 `/` 分段, 不以 `/` 开头或结尾, 没有空段, 没有 `.` 与 `..` 段.
- 不含控制字符 (U+0000 - U+001F, U+007F), 也不含 FAT 文件系统不接受的 `"`, `*`, `:`, `<`, `>`, `?`, `\`, `|` (与 Android `FileUtils.isValidFatFilenameChar` 一致), 因此也不含反斜杠.
- 每段至多 255 字节, 全长至多 1024 字节 (UTF-8).
- 同一个包里的路径按小写形式 (`Locale.ROOT`) 不能重复: Android 的共享存储不区分大小写, `Demo.js` 与 `demo.js` 是同一个文件 (`INVALID_MANIFEST`).
- 一个路径不能同时是另一个路径的上级目录 (例如同时有 `a` 与 `a/b.js`), 否则无法写出 (`INVALID_MANIFEST`).
- 应用时 (P3.7) 仍按 R6 把路径规范化并确认落在工作目录内, 不依赖本节的校验.

### 2.4 大小限制

| 对象 | 上限 | 错误码 |
| --- | --- | --- |
| `pack.json` (解压后) | 1 MiB (1048576 字节) | `TOO_LARGE` |
| 内嵌设置归档 | 16 MiB (16777216 字节), 即设置归档自身的上限 (`SettingsArchive.MAX_BYTES`) | `TOO_LARGE` |
| 每个条目, 以及 `pack.json` 列出的大小之和 | 4294967294 字节 (2^32 - 2), 即小于 4 GiB | `TOO_LARGE` |
| 整个包 | 同上; 写入方在写出任何字节之前按估算拒绝 (第 5 节) | `TOO_LARGE` |

`pack.json` 的 1 MiB 上限同时限制了文件数: 每个文件条目在清单里约占 150 - 200 字节, 至多约 5000 个文件. 写入方在写出前检查清单大小.

## 3. pack.json

### 3.1 示例

下面的文本与 `CompanionPackManifest.toText()` 对同样内容的输出逐字节一致 (单测 `CompanionPackManifestTest.encodesTheExampleOfTheFormatDocument` 读取本节核对). 其中包含一个内嵌的 3-Setup Installer, 一个按 ABI 分发的内嵌插件, 一个仅清单的插件, 设置归档, 权限配置与两个文件; 版本号与摘要仅为示意.

```json
{
  "format": "autojs6-companion-pack",
  "formatVersion": 1,
  "createdAt": "2026-11-14T21:00:00+08:00",
  "name": "测试机标准环境",
  "host": {
    "packageName": "org.autojs.autojs6",
    "versionCode": 6641,
    "versionName": "6.8.1",
    "abis": [
      "arm64-v8a"
    ],
    "signerSha256": [
      "31a681fcfffb3e428420cae280ded89292b12a3b0f59e19b7a73e32a8ae4c213"
    ],
    "apk": {
      "file": "host/autojs6-v6.8.1-arm64-v8a.apk",
      "sha256": "4740ae6347b0172c01254ff55bae5aff5199f4446e7f6d643d40185b3f475145",
      "sizeBytes": 37748736
    }
  },
  "device": {
    "model": "XQ-AT72",
    "sdk": 31,
    "abis": [
      "arm64-v8a",
      "armeabi-v7a",
      "armeabi"
    ]
  },
  "plugins": [
    {
      "packageName": "io.github.supermonster003.autojs6.plugin.three.setup.installer",
      "title": "3-Setup Installer",
      "versionCode": 149,
      "versionName": "1.2.2",
      "abis": [],
      "minSdk": 24,
      "requiresHostVersion": null,
      "signerSha256": [
        "31a681fcfffb3e428420cae280ded89292b12a3b0f59e19b7a73e32a8ae4c213"
      ],
      "apk": {
        "file": "plugins/io.github.supermonster003.autojs6.plugin.three.setup.installer/base.apk",
        "sha256": "647e20d167ad5e4e9830ce7933cb434344650aa6ca63f66cd45740792c5342a3",
        "sizeBytes": 2232335
      }
    },
    {
      "packageName": "io.github.supermonster003.autojs6.plugin.ace.editor",
      "title": "Ace Editor",
      "versionCode": 393,
      "versionName": "2.49.0",
      "abis": [
        "arm64-v8a"
      ],
      "minSdk": 24,
      "requiresHostVersion": 5352,
      "signerSha256": [
        "31a681fcfffb3e428420cae280ded89292b12a3b0f59e19b7a73e32a8ae4c213"
      ],
      "apk": {
        "file": "plugins/io.github.supermonster003.autojs6.plugin.ace.editor/base.apk",
        "sha256": "06b139fa293e4f930680d191c914213adb2e80d274b7bdeedd3b02bf0a65af9a",
        "sizeBytes": 18130684
      }
    },
    {
      "packageName": "io.github.supermonster003.autojs6.plugin.pinyin4j",
      "title": "Pinyin4j",
      "versionCode": 40,
      "versionName": "1.4.0",
      "abis": [],
      "minSdk": null,
      "requiresHostVersion": null,
      "signerSha256": [
        "31a681fcfffb3e428420cae280ded89292b12a3b0f59e19b7a73e32a8ae4c213"
      ],
      "apk": null
    }
  ],
  "settings": {
    "file": "settings/archive.zip",
    "sha256": "cde0fb0dec1400c54a0f7e7eafa73624c53e4da258bbd34b3380a0defeba95c1",
    "sizeBytes": 20480,
    "categories": 24,
    "plugins": 2,
    "sealed": true,
    "passwordSlot": true
  },
  "permissions": {
    "entries": [
      "post_notifications",
      "all_files_access",
      "ignore_battery_optimizations",
      "display_over_other_apps"
    ],
    "accessibilityService": true
  },
  "files": {
    "policyHint": "skip",
    "entries": [
      {
        "path": "projects/demo/main.js",
        "sizeBytes": 1024,
        "sha256": "58417e0f781b6656949d37258c8b9052ed266e2eb7a5163cad7b0863e6b2916a"
      },
      {
        "path": "projects/demo/project.json",
        "sizeBytes": 256,
        "sha256": "7680eb66f8e7b2155dfc25c4aa16a606a8fd3decb988265f218f3e11a8afa2be"
      }
    ]
  }
}
```

### 3.2 字段

"可省略" 的字段缺少或为 null 时取括号中的默认值; 写入方总是写出全部字段 (null 照写).

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `format` | 字符串 | 是 | 固定为 `autojs6-companion-pack` |
| `formatVersion` | 整数 >= 1 | 是 | 本文为 1 |
| `createdAt` | 字符串 | 是 | 导出时间, `yyyy-MM-ddTHH:mm:ss` 加可选的小数秒与时区 (`Z` 或 `+hh:mm`) |
| `name` | 字符串 | 可省略 (`""`) | 用户起的名字, 只用于显示 |
| `host` | 对象 | 是 | 导出本包的 AutoJs6 |
| `host.packageName` | 包名 | 是 | 与当前宿主不同时给出警告 `OTHER_HOST_PACKAGE` |
| `host.versionCode` | 整数 >= 1 | 是 | |
| `host.versionName` | 字符串 | 是 | |
| `host.abis` | ABI 数组 | 可省略 (`[]`) | AutoJs6 安装包所含的 ABI |
| `host.signerSha256` | 摘要数组 | 可省略 (`[]`) | 安装包签名证书的 SHA-256, 只用于显示 (T6) |
| `host.apk` | 安装包对象或 null | 可省略 (null) | 内嵌的 AutoJs6 安装包 (T18), `file` 为 `host/<文件名>` |
| `device` | 对象 | 是 | 导出所在的设备 |
| `device.model` | 字符串 | 是 | `Build.MODEL` |
| `device.sdk` | 整数 >= 1 | 是 | API 级别 |
| `device.abis` | ABI 数组 | 是 | `Build.SUPPORTED_ABIS`, 按优先顺序 |
| `plugins` | 数组 | 是 | 插件, 可为空数组; 包名不能重复 |
| `plugins[].packageName` | 包名 | 是 | |
| `plugins[].title` | 字符串 | 是 | 显示名 |
| `plugins[].versionCode` | 整数 >= 1 | 是 | 包内版本 (内嵌时即内嵌安装包的版本) |
| `plugins[].versionName` | 字符串 | 是 | |
| `plugins[].abis` | ABI 数组 | 可省略 (`[]`) | 导出设备上该插件安装包所含的 ABI; 空数组表示没有原生代码 |
| `plugins[].minSdk` | 整数 >= 1 或 null | 可省略 (null) | 插件要求的最低 API 级别, 未知时为 null |
| `plugins[].requiresHostVersion` | 整数 >= 0 或 null | 可省略 (null) | 插件要求的最低 AutoJs6 versionCode, 与索引的同名字段相同, 未知时为 null |
| `plugins[].signerSha256` | 摘要数组 | 可省略 (`[]`) | 只用于显示与提前提示; 列出且都不是官方证书时计划器拒绝该插件 (D4) |
| `plugins[].apk` | 安装包对象或 null | 可省略 (null) | 内嵌安装包; null 为仅清单 (D3), 应用时从官方索引下载 |
| `settings` | 对象或 null | 可省略 (null) | 内嵌设置归档 |
| `settings.file` | 字符串 | 是 | 固定为 `settings/archive.zip` |
| `settings.sha256` | 摘要 | 是 | |
| `settings.sizeBytes` | 整数 0 - 16777216 | 是 | 超过上限为 `TOO_LARGE` |
| `settings.categories` | 整数 >= 0 | 是 | 设置归档 `manifest.json` 中 `categories` 的个数 |
| `settings.plugins` | 整数 >= 0 | 是 | 设置归档 `manifest.json` 中 `plugins` 的个数 (插件设置目录数) |
| `settings.sealed` | 布尔 | 是 | 是否有加密的分类文件或插件文件 |
| `settings.passwordSlot` | 布尔 | 是 | 加密文件是否带口令槽 (跨设备导入凭据所需) |
| `permissions` | 对象或 null | 可省略 (null) | 权限配置 (D14) |
| `permissions.entries` | 字符串数组 | 是 | 权限向导条目 id (`[a-z][a-z0-9_]*`, 不重复), 按导出时的顺序; 本机不提供的 id 由计划器列为不适用 |
| `permissions.accessibilityService` | 布尔 | 可省略 (false) | 源设备上无障碍服务是否开启 |
| `files` | 对象或 null | 可省略 (null) | 脚本与项目文件 |
| `files.policyHint` | 字符串 | 可省略 (`skip`) | 导出方建议的同名策略 `skip` / `overwrite`; 只是提示, 其他值按 `skip` 读取; 应用时以用户在确认页的选择为准 (D13) |
| `files.entries` | 数组 | 是 | 每个文件一项 |
| `files.entries[].path` | 路径 | 是 | 2.3 的相对路径, 条目名为 `files/<path>` |
| `files.entries[].sizeBytes` | 整数 >= 0 | 是 | 解压后的大小 |
| `files.entries[].sha256` | 摘要 | 是 | 解压后内容的 SHA-256 |

安装包对象 (`host.apk`, `plugins[].apk`):

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `file` | 字符串 | 是 | 条目名, 形状见 2.2; 插件的必须在 `plugins/<本插件的包名>/` 下 |
| `sha256` | 摘要 | 是 | 安装包文件的 SHA-256 |
| `sizeBytes` | 整数 >= 0 | 是 | 安装包文件的大小 |

值的写法:

- 包名: 两段以上以 `.` 分隔的 Java 标识符, 至多 255 个字符.
- 摘要 (SHA-256): 64 个小写十六进制数字; 大写视为不合法.
- ABI: `[A-Za-z0-9_-]+`, 至多 64 个字符 (例如 `arm64-v8a`).
- 整数: JSON 中不带小数点与指数的数字.

### 3.3 校验 (`CompanionPackManifest.fromJson`)

以下任一项不符即拒绝整个包, 错误码为 `INVALID_MANIFEST`, 消息里以路径指明字段 (例如 `pack.json: plugins[1].versionCode is a string, expected an integer`):

1. 文本是 UTF-8 的严格 JSON, 没有重复的键, 根为对象.
2. `format` 为 `autojs6-companion-pack`, `formatVersion` 为 >= 1 的整数, `createdAt` 符合 3.2 的时间格式.
3. 3.2 中的必填字段都存在, 所有字段的类型正确; 数值不小于各自的下限.
4. 包名, 摘要, ABI, 权限 id, 文件路径符合各自的写法; 安装包对象的 `file` 符合 2.2 的形状, `settings.file` 为固定值.
5. `plugins` 的包名, `permissions.entries` 不重复; `files.entries` 的路径按 2.3 不重复, 也不互为上级目录.

大小超过 2.4 的上限 (`settings.sizeBytes`, 任一 `sizeBytes`, 或全部条目之和) 时错误码为 `TOO_LARGE`.

### 3.4 未知字段与更高版本

- 未知字段一律忽略, 不报错 (T2); 写入方不写本文以外的字段.
- `formatVersion` 大于 1 的包照常读取, 只按本文认识的字段处理, 并给出警告 `NEWER_FORMAT` (`CompanionPackManifest.warnings`); 概览页 (P3.1) 显示该警告, 用户确认后可以继续.
- `host.packageName` 与当前宿主包名不同 (打包应用, 改了 application id 的构建) 时给出警告 `OTHER_HOST_PACKAGE`, 同样不拒绝.

## 4. 读取规则 (`CompanionPackReader`)

读取方只做顺序读取 (T3): 来源是一个可以重复打开的流 (应用中为文档 `Uri` 或文件), 每一遍都用 `ZipInputStream` 从第一个字节读到最后, 不依赖 `ZipFile` 的随机访问与中央目录. 读取所占的堆与包的大小无关 (R5): 每一遍只有一个 64 KiB 缓冲区与约 64 KiB 的尾部缓冲区, 条目数据直接写入目标文件或丢弃.

### 4.1 只读清单 (`manifest()`)

读第一个条目, 它必须是 `pack.json` (否则为 `MANIFEST_NOT_FIRST`, 第一个条目名不合法或不是 UTF-8 时也是如此: 这样的文件不是伴生包, 例如选错了的普通 zip 或设置归档, 它的条目不会被解出; 读不到任何条目为 `NOT_A_ZIP`), 解压后不超过 1 MiB (`TOO_LARGE`), 按第 3 节解码. 不读其余条目, 用于识别文件 (T11, T12) 与概览.

### 4.2 第一遍 (`verify(settingsTarget, hashPackages)`)

先按 4.1 读 `pack.json`, 再逐个读取其余条目, 每个条目按以下顺序检查, 第一个不符的即为错误码:

1. 条目名符合 2.2 (`BAD_ENTRY_NAME`).
2. 没有出现过 (`DUPLICATE_ENTRY`; 第二个 `pack.json` 也是重复).
3. 种类不早于前一个条目 (`ENTRY_ORDER`).
4. 安装包与设置归档为 STORED (`BAD_COMPRESSION`).
5. 清单列出了它 (`UNLISTED_ENTRY`).
6. 设置归档不超过 16 MiB (`TOO_LARGE`).
7. 大小等于清单的 `sizeBytes` (`SIZE_MISMATCH`; 读到的字节一旦超过清单大小即停止, 不会被解压炸弹拖住).
8. SHA-256 等于清单的 `sha256` (`HASH_MISMATCH`). 设置归档与文件总是校验; 安装包在第一遍只校验 CRC 与大小, 给出 `hashPackages` 时也校验摘要 (校验工具相当于总是给出); 安装包的摘要在第二遍流出时必定校验.

全部条目读完后: 读取中央目录与结尾记录. 结尾记录必须恰好位于文件末尾 (含注释); 没有这样的记录为 `TRUNCATED`, 其中本包的结尾记录 (条目数相同, 中央目录紧挨在它之前) 之后还有数据时为 `CORRUPT`. 安装包本身也是 zip, 其中的结尾记录不会被当成本包的 (随机访问的 zip 库从后往前找签名, 截断的包可能被误读成内层安装包, 因此读取方与校验工具都不这样找). zip64, 分卷, 记录的条目数或中央目录位置与本地条目不符为 `CORRUPT`; 然后清单列出而 zip 里没有的条目为 `MISSING_ENTRY`. 读取中数据提前结束 (本地文件头, 条目数据或数据描述符读到一半) 为 `TRUNCATED`, CRC 错误, 压缩数据损坏等为 `CORRUPT`, 来源本身读取失败 (不是 zip 格式问题) 为 `IO_ERROR`.

给出 `settingsTarget` 时, 设置归档在读取的同时写到该文件 (T3 的 "复制到 `cacheDir`"), 读完后用 `SettingsArchiveReader` 读取其 `manifest.json`; 读不出, 或分类数与插件目录数和 `pack.json` 的 `settings.categories` / `settings.plugins` 不符, 为 `INVALID_SETTINGS`. 第一遍失败时删除该文件.

### 4.3 第二遍 (`session().extract(entry, target)`)

会话保持一个打开的流并只向前读: 要取的条目在当前位置之后时继续读, 在之前时关闭并从头重新打开一次 (因此按包内顺序取安装包时总共只读一遍; 计划把 3-Setup Installer 排在首位, 它通常也是包内第一个插件). 每次打开都先读 `pack.json` 并与第一次读到的比较 SHA-256, 不同即 `SOURCE_CHANGED` (`content://` 来源可能在两遍之间被替换). 取出时边写目标文件边计算 SHA-256, 大小或摘要与清单不符 (`SIZE_MISMATCH` / `HASH_MISMATCH`), 取消 (`CANCELLED`) 或失败时删除目标文件; 新开的一遍读到末尾仍没有该条目为 `MISSING_ENTRY`. 经过的条目同样按 4.2 第 1 - 4 项检查.

### 4.4 Android 的差异

- Android 14 起, `targetSdk` >= 34 的应用里 `ZipInputStream` 会对含 `..` 或以 `/` 开头的条目名抛出 `ZipException("Invalid zip entry path ...")` (`dalvik.system.ZipPathValidator`). 读取方把它映射为 `BAD_ENTRY_NAME` (第一个条目时为 `MANIFEST_NOT_FIRST`), 与 JVM 上的结果一致.
- 条目名不是合法 UTF-8 时 `ZipInputStream` 抛出 `IllegalArgumentException`, 同样映射为 `BAD_ENTRY_NAME` (第一个条目时为 `MANIFEST_NOT_FIRST`).

## 5. 写出规则 (`CompanionPackWriter`)

1. 由描述部分 (`Draft`: 名称, 时间, 宿主, 设备, 插件信息, 设置归档的摘要信息, 权限配置, 文件路径) 与各条目的来源 (`Source`: 文件名, 大小提示, 可重复打开的流) 组成待写内容; 先用占位摘要构造清单并按第 3 节校验 (`INVALID_MANIFEST`).
2. 读取任何来源之前, 按大小提示估算整包大小, 超过 2.4 的上限即 `TOO_LARGE`; 单个条目或设置归档超过上限同样拒绝.
3. 逐个测量来源: 大小, CRC-32, SHA-256 (可取消, 进度计入同一个进度条). 设置归档超过 16 MiB 为 `TOO_LARGE`.
4. 用测得的值生成 `pack.json`; 文本超过 1 MiB, 或按实际大小估算的整包大小达到上限, 为 `TOO_LARGE`. 到这一步为止没有写出任何字节.
5. 按 2.1 的顺序写出: `pack.json` 用 DEFLATED, 设置归档与安装包用 STORED 并事先填好大小与 CRC (因此没有数据描述符), 文件用 DEFLATED. 写出时再算一次大小, CRC 与 SHA-256, 与测量值不同即 `SOURCE_CHANGED` (来源在两步之间被改动).
6. 结果为 `Result.Written` (最终清单与包的字节数) 或 `Result.Failed` (错误码, 消息, 条目, `outputTouched`). 得到 `Failed` 时调用方删除它建立的文档 (R5); `outputTouched` 说明是否已经写入过字节 (第 2 - 4 步的失败为 false). 写到 `File` 的重载自行删除. 输出流只结束 zip, 不关闭.

条目时间取写出时刻; 读取方不使用条目时间.

## 6. 错误码

`CompanionPackException.Reason`, 与 `pack_inspect.py` 的 `FAIL` 行及命令行工具 (P7.2) 共用:

| 错误码 | 含义 | 典型情况 |
| --- | --- | --- |
| `NOT_A_ZIP` | 不是 zip, 或 zip 里没有任何条目 | 普通文本文件, 空文件 |
| `MANIFEST_NOT_FIRST` | 第一个条目不是 `pack.json` (不论它的名称是否合法), 即文件不是伴生包 | 普通 zip, 设置归档, 内嵌归档排在 `pack.json` 之前 |
| `TOO_LARGE` | 超过 2.4 的上限 | 超过 1 MiB 的 `pack.json`, 超过 16 MiB 的设置归档, 达到 4 GiB 的包 |
| `INVALID_MANIFEST` | `pack.json` 不合法 (3.3) | 重复键, 缺少必填字段, 类型错误, 其他格式 |
| `BAD_ENTRY_NAME` | `pack.json` 之后的条目名不是 2.2 的形状 | `files/../x.js`, `/etc/x`, `files\x.js`, 目录条目 |
| `DUPLICATE_ENTRY` | 同名条目出现两次 | |
| `ENTRY_ORDER` | 条目顺序不符合 2.1 | 文件条目在插件安装包之前 |
| `BAD_COMPRESSION` | 安装包或设置归档不是 STORED | |
| `UNLISTED_ENTRY` | 清单未列出的条目 | |
| `MISSING_ENTRY` | 清单列出而缺少的条目 | |
| `SIZE_MISMATCH` | 条目大小与清单不符 | |
| `HASH_MISMATCH` | 条目 SHA-256 与清单不符 | 安装包被替换 |
| `INVALID_SETTINGS` | 内嵌设置归档读不出, 或与清单的摘要信息不符 | |
| `TRUNCATED` | 数据提前结束, 或缺少中央目录结尾记录 | 没下载完的文件 |
| `CORRUPT` | zip 数据损坏 (CRC, 文件头, 压缩数据, 中央目录), zip64 | |
| `SOURCE_CHANGED` | 两遍读取之间 `pack.json` 变了, 或写出时来源与测量时不同 | |
| `CANCELLED` | 调用方取消 | |
| `IO_ERROR` | 读取来源或写入目标失败 | 存储空间不足, 来源不可读 |

## 7. 计划器 (`CompanionPackPlanner.plan`)

计划器是纯函数 (T5, R9): 输入为清单, 本机事实 (`Device`: API 级别, 按优先顺序的 ABI, 当前宿主的包名与 versionCode, 本机权限向导提供的条目 id), 已安装的同名包 (`Installed`: versionCode, 是否官方签名), 安装能力 (`InstallCapability.silent`), 官方索引快照 (`Index`, 离线时为 null), 用户选择 (`Choices`: "改用最新版", 同名策略, 取消勾选的插件, 是否应用设置 / 权限 / 文件), 包内文件路径的现状 (`existing`) 与已退役包名的映射 (`retired`, 来自索引的 `retired-packages.json`); 输出 `CompanionPlan`.

每个插件按以下顺序判定 (`PluginAction` / `PluginReason`):

| 顺序 | 条件 | 处理 | 原因 |
| --- | --- | --- | --- |
| 1 | 用户取消勾选 | `EXCLUDED` | `DESELECTED` |
| 2 | 已装同名包但不是官方签名 (D4, R7: 不覆盖也不卸载) | `REJECTED` | `INSTALLED_UNOFFICIAL` |
| 3 | 清单列出了签名摘要且都不是官方证书 (D4; 安装前仍按安装包本身校验, T6) | `REJECTED` | `UNOFFICIAL_SIGNER` |
| 4 | 已装官方签名且版本不低于目标版本 (目标版本: 开了 "改用最新版" 且索引中适用于本机的最新版更新时为该版本, 否则为包内版本) | `SKIP` | `INSTALLED_SAME` / `INSTALLED_NEWER` |
| 5 | 开了 "改用最新版" 且索引有更新且适用的版本 (D11) | `DOWNLOAD` | `LATEST` |
| 6 | 内嵌安装包适用于本机 (ABI 有交集或为空, `minSdk`, `requiresHostVersion`) | `INSTALL` | `PACK_VERSION` |
| 7 | 内嵌安装包 ABI 不符, 索引中有适用于本机的同版本, 否则有适用的最新版 | `DOWNLOAD` | `ABI_MISMATCH` |
| 8 | 内嵌安装包不适用且第 7 条不成立 | `NOT_APPLICABLE` | `ABI` / `MIN_SDK` / `HOST_VERSION` (第一个不满足的条件) |
| 9 | 仅清单且没有索引 (离线) | `UNAVAILABLE` | `OFFLINE` |
| 10 | 仅清单且索引中没有该插件 | `UNAVAILABLE` | `NOT_IN_INDEX` |
| 11 | 仅清单, 索引中有适用于本机的同版本, 否则有适用的最新版 | `DOWNLOAD` | `MANIFEST_ONLY` |
| 12 | 仅清单, 索引中没有适用于本机的版本 | `NOT_APPLICABLE` | 同第 8 条 |

- 下载的版本低于或等于已装版本时 (索引比包旧), 改为 `SKIP`, 从不降级 (R7).
- 下载时选择本机 ABI 中第一个有独立安装包的 ABI; 索引版本没有分 ABI 时为 null.
- `latest`: 索引中适用于本机的最新版比本步骤之后设备上的版本更新时给出, 供结果页提示 "有更新" (D11).
- `replacement`: 包名在已退役映射中时给出替代包名; 处理照常 (附录 C Q18 待拍板).
- 顺序: 3-Setup Installer (`io.github.supermonster003.autojs6.plugin.three.setup.installer`) 排在首位 (T7), 其他插件保持清单顺序.
- `systemConfirmations`: 静默安装时为 0, 否则等于要安装的插件数 (D10 的确认页文字); `cacheBytes`: 最大两个安装包之和 (安装一个时流出或下载下一个).

设置: 包内没有为 `NOT_IN_PACK`, 用户取消为 `EXCLUDED`, 否则 `IMPORT` (分类在现有导入流程中勾选, T4). 权限: 本机权限向导提供的 id 进 `preselect`, 其余进 `unsupported`. 文件 (D13, R6): 用户取消为 `EXCLUDED`; 上级路径是文件, 或该路径是目录, 为 `CONFLICT`; 已有同名文件时按策略为 `OVERWRITE` (旧文件先进回收站) 或 `SKIP_EXISTING`; 否则 `WRITE`. 宿主: 设备内应用不安装包内的 AutoJs6, 只给出 `HostNote` (包内版本, 当前版本, 是否内嵌, 是否其他包名).

## 8. 校验工具与样本包

### 8.1 pack_inspect.py

```
py -3.12 -I tools/companion/pack_inspect.py PACK [--json]
```

- 打印摘要: 包大小与条目数, 格式与版本, 创建时间与名称, 宿主与设备, 每个插件一行 (包名, 版本, 内嵌或仅清单, 大小), 设置归档的分类数与插件目录数, 权限条目数, 文件数与总大小.
- 按第 2 - 4 节检查结构: 与 `CompanionPackReader.verify(settingsTarget, hashPackages = true)` 相同的规则与检查顺序 (安装包总是校验 SHA-256). 对内嵌设置归档调用 `tools/settings/archive_inspect.py` 的 `Inspector` (同一套检查, 不复制代码), 它的问题以 `FAIL INVALID_SETTINGS: settings/archive.zip: ...` 输出.
- 每个问题输出一行 `FAIL <错误码>: <说明>`, 警告输出 `WARN <警告>: <说明>`, 最后一行为 `structure: PASS (0 problems)` 或 `structure: FAIL (N problems)`; 有问题时退出码为 1.
- 从不打印设置值 (R4): 设置归档只输出分类数, 插件目录数与检查结果; `--json` 输出同样的摘要与问题列表.
- 不解析安装包本身 (签名校验由设备上的安装前校验与命令行工具完成, T6).
- 与 Python `zipfile` 的差异已在工具里抹平: 条目名用原始名称 (`ZipInfo.orig_filename`; Windows 上 `zipfile` 会把反斜杠换成 `/`), 打开前先按 4.2 确认结尾记录位于文件末尾 (`zipfile` 取最后一个结尾记录签名, 截断的包会被误读成内层安装包).

### 8.2 make_samples.py 与样本包

```
py -3.12 -I tools/companion/make_samples.py [--verify]
```

在 `tools/companion/samples/` 下生成正常与畸形的样本包 (内容固定, 同一 Python 与 zlib 版本下重复生成结果逐字节相同, 每个只有几 KB; 安装包是几百字节的假安装包, 即只含一个 `AndroidManifest.xml` 条目的小 zip), 以及 `expected.json` (每个样本对应的预期结果: `PASS` 或错误码). `--verify` 对每个样本运行 `pack_inspect.py` 并核对: 正常样本输出 `structure: PASS` 且退出码为 0, 畸形样本的第一行 `FAIL` 为预期的错误码且退出码非零. 宿主单测 `CompanionPackSamplesTest` 读取同一份 `expected.json`, 用 `CompanionPackReader` 读每个样本并核对错误码, 命令行工具 (P7.2) 同样以这批样本做测试 (T19).

## 附录. 与 ROADMAP 附录 B 草案的差别

- `host.apk` 只保留 `file`, `sha256`, `sizeBytes` (与插件的 `apk` 相同); 草案中 `host.apk` 里的 `abis` 与 `signerSha256` 移到 `host` 下, 不内嵌安装包时也能记录.
- 插件新增可省略的 `requiresHostVersion` (与索引同名字段), `abis`, `minSdk`, `signerSha256` 均可省略; 写入方总是写出全部字段, 未知的值写 null 或空数组.
- `name` 可省略 (默认空字符串); `settings.file` 为固定值; `permissions.accessibilityService` 可省略; `files.policyHint` 可省略且只是提示, 其他值按 `skip` 读取.
- 草案没有规定的部分在本文补齐: 条目名的形状与顺序 (2.1, 2.2), `files/` 路径的字符与大小写规则 (2.3), 大小限制 (2.4), 整数只接受不带小数点的写法, 摘要只接受小写, 读取与写出规则 (第 4, 5 节), 错误码 (第 6 节), 计划器规则 (第 7 节).
- 示例中的版本号与摘要改为与当前索引一致的值 (仍仅为示意).
