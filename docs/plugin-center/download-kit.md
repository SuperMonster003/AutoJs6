# 共用下载库 download-kit 接入说明

plugin-center 第二期 P10 (决策 D22, D26, T18 - T20, T31; 路线图 `docs/plugin-center/ROADMAP.md` 第 6 节). 本文写给接入方: 宿主的应用更新 (P11), 代码生成模型与 Ace 字体 (P12), 以及官方插件 Ace Editor, 3-Macaw Speech, 3-Stone AI (P13). 读完本文与 `plugin-api/download-kit/src/` 的源码 (类注释即行为说明) 应能直接接入.

## 1. 是什么

插件中心第一期的 "已校验文件仓库 + 可续传取包器" (`core/plugin/center/download/PluginPackage*`) 抽成的独立模块, 宿主与三个插件共用同一份代码:

- 仓库: 每个文件一个目录, 键是 SHA-256 或 URL 的哈希; 已完成的文件只经 `.part` 原子改名出现; 每次复用都重算 SHA-256.
- 取包器: `Range` + `If-Range` 续传 (206 逐项校验, 200 从头, 416 丢弃 `.part`), 自动重试 (2 s, 5 s, 每次都续传), 同键合并 (并发请求共享一次下载与进度), 多镜像 (T19), 失败详情.
- 保留规则: 闲置, `.part` 过期, 总量上限 (先驱逐预下载的), 调用方自己的规则.

约束 (D26): 只给官方插件用, 以 AAR 放进各插件的 `libs/`, 不发布到 Maven Central, 不背兼容承诺 (接口可以随宿主改, 改了就重新产出 AAR 并更新三个插件的锁). 源码不用 Android 框架类, 没有资源; JSON 用平台的 `org.json`.

## 2. 模块与产出

| 项 | 值 |
|---|---|
| 路径 | 宿主 `plugin-api/download-kit/` (`settings.gradle.kts` 的 `pluginApi` 列表) |
| 包名 / namespace | `org.autojs.plugin.downloadkit` |
| 构建约定 | 与 `package-archive-parser` 相同: `org.autojs.build.versions` + `org.autojs.build.jvm-convention` + `com.android.library`, `minSdk` 同宿主, `aarMetadata.minCompileSdk = 36`; 不应用 `maven-central.gradle.kts` |
| 依赖 | `api(kotlinx-coroutines-core:1.9.0)` (消费方解析更高版本即可); 运行时用平台的 `org.json` |
| 宿主接入 | `app/build.gradle.kts`: `implementation(project(":plugin-api:download-kit"))` |
| 产出 AAR | `gradlew :plugin-api:download-kit:assembleRelease` -> `plugin-api/download-kit/build/outputs/aar/download-kit-release.aar` (P10 时 172058 B; 条目时间戳固定, 同一份源码重复构建字节相同) |
| 单测 | `gradlew :plugin-api:download-kit:testDebugUnitTest` (JVM 单测, `org.json` 用 `libs.org.json` 的真实实现) |

## 3. 公开的类

| 类 | 作用 |
|---|---|
| `DownloadRequest(urls, expectedSha256, expectedSizeBytes, origin, extras)` | 要获取的文件. `urls` 是同一文件的镜像, 依次尝试; 也可以用单个 `url` 构造. `key` 由第一个 URL 与 SHA-256 决定 |
| `DownloadFetcher(store, retryDelaysMillis, open, scope, log, logName, connectTimeoutMillis, readTimeoutMillis)` | 取包器. `suspend fetch(request, cancelFlag, listener)`, 阻塞入口 `fetchBlocking(...)`, `isFetching(key)`, `importFile(request, source, host)` |
| `DownloadListener` | 回调: `onVerifying`, `onProgress`, `onRetry`, `onMirrorChanged`; `DownloadListener.NONE`, `DownloadListener.ofProgress { done, total -> }` |
| `DownloadOutcome` | `Ready(key, file, sha256, sizeBytes, reused)` / `Failed(failure)` / `Cancelled` |
| `DownloadFailure`, `DownloadFailureKind`, `DownloadFailure.Mirror` | 失败详情 (域名, HTTP 状态, 已下载, 重试次数, 大小与哈希的预期与实际), `mirrors` 逐个列出每个镜像的原因 |
| `DownloadStore(root, fileName, clock, log, policy, logName)` | 仓库. 查询, 命中检查, 持有 (`markInUse` / `usingKey`), 元数据, `cleanup` / `measure` / `clear`, `importPartial` (Q51), `remove` |
| `DownloadStore.MetaPolicy` | 调用方钩子: `accepts` (额外校验自己的字段), `holds` (元数据跨进程持有条目), `onCommit` (下载完成时改写元数据) |
| `DownloadMeta` | `meta.json`: 通用字段 + `extras` (调用方字段, 平铺在 JSON 顶层); `string(name)`, `long(name)`, `withExtra(name, value)` |
| `DownloadRetention` | `Limits`, `Reason`, `Decision`, `Rule`, `plan(...)` |
| `DownloadKey` | 键的计算与判断, `sha256Hex` |
| `DownloadJson` | org.json 与普通值的互转 (extras 用) |

## 4. 用法

### 4.1 单个 URL (协程)

```kotlin
val store = DownloadStore(File(context.cacheDir, "app_update"), fileName = "update.apk", log = ::log, logName = "App update store")
val fetcher = DownloadFetcher(store, log = ::log, logName = "App update")   // 进程级单例, 见 4.5

val request = DownloadRequest(
    url = asset.downloadUrl,
    expectedSha256 = asset.sha256,          // 没有时为 null: 以 URL 为键, 靠强 ETag 续传 (T21)
    expectedSizeBytes = asset.size,
    extras = mapOf("versionCode" to versionCode),
)
when (val outcome = fetcher.fetch(request, cancelFlag, listener)) {
    is DownloadOutcome.Ready -> install(outcome.file)    // 已校验: 大小 + SHA-256 (有时), 或服务器确认
    is DownloadOutcome.Failed -> showFailure(outcome.failure)
    DownloadOutcome.Cancelled -> Unit
}
```

- 有 SHA-256 时: 先查仓库, 命中只重算哈希不发请求 (`reused = true`); `.part` 无论来自哪个镜像都可续传, 最终哈希兜底.
- 没有 SHA-256 时: 已完成的文件只在服务器对条件请求 (`If-None-Match` / `If-Modified-Since`) 答 304 时复用; 没有验证头就重新下载; `.part` 只在有验证头且来自同一 URL 时续传. GitHub 发布资产有强 ETag, 但忽略 `If-Range` 仍答 206, 库会比对 206 响应的 ETag, 变了就从头 (第一期 Q1).
- `extras` 写进 `meta.json`, 名字不能与通用字段重名 (`DownloadMeta.RESERVED_NAMES`); 非 null 的值覆盖已保存的值, 没给的保留.
- 没有 SHA-256 而又要求再次使用时不发请求 (例如应用更新的 "再点即安装, 0 次请求", D20): 调用方在 `fetch` 之前自己核对. `store.hasFinishedFile(key)` 为真时取 `store.metaOrNull(key)?.sha256` (下载完成时库记下的实际 SHA-256), 用 `DownloadStore.sha256Of(file, isAbandoned, onProgress)` 重算, 相同就直接使用 (`store.touch(key)` 记一次使用), 不同就 `store.discardFile(key)` 再 `fetch` (P11 的 `AppUpdateDownloader.localHit`).

### 4.2 多镜像 (T19)

```kotlin
val request = DownloadRequest(urls = entry.urls, expectedSha256 = entry.sha256, expectedSizeBytes = entry.size)
```

- 一个 URL 的自动重试 (默认 2 次) 用尽, 或遇到不可重试的失败 (404 等 HTTP 错误, 大小或哈希不符, 安全异常) 时, 换下一个 URL; 取消不换.
- `.part` 留在仓库: 键是 SHA-256 时在下一个镜像上带 `Range` 续传, 不带 `If-Range`, 也不比较验证头 (那是另一台服务器的), 最终 SHA-256 不符就删除并整包重下一次, 整个请求只一次; 键是 URL 时换镜像从头下载.
- 磁盘上字节的来源记在 `DownloadMeta.sourceUrl`; 下次请求从第一个镜像开始时, 来自别的镜像的 `.part` 同样按上一条续传.
- 进度不回退 (续传从已有字节起步); 换镜像时 `onMirrorChanged(index, url, failure)`.
- 全部失败时 `DownloadOutcome.Failed.failure` 的顶层字段是最后一个镜像, `failure.mirrors` 按顺序列出每个镜像的 `url`, `host`, `kind`, `message`, `httpStatus`, `retries`.

### 4.3 阻塞入口 (插件的工作线程)

```kotlin
val cancel = AtomicBoolean(false)            // 例如 CancelToken.onCancel { cancel.set(true) }
val outcome = fetcher.fetchBlocking(request, cancel, DownloadListener.ofProgress { done, total -> report(done, total) })
```

- 阻塞调用线程, 回调也在该线程运行; 从其他线程置位 `cancel` 后约 100 ms 内返回 `Cancelled`. 不要在主线程调用.
- 下载本身在 `DownloadFetcher` 的 `scope` (默认 `Dispatchers.IO`) 里进行, 所以即使调用方不用协程, 也要有 kotlinx-coroutines 依赖 (见第 5 节).

### 4.4 仓库分域 (T20)

- 每类下载用自己的根目录与自己的 `fileName`, 互不影响 (清理, 上限, 统计, 持有都只看自己的根目录): 插件安装包 `cacheDir/plugin_dl/` (`package.apk`), 应用更新建议 `cacheDir/app_update/` (`update.apk`), 模型与字体用各自的暂存目录, 各插件用自己的目录.
- 同一根目录只建一个 `DownloadStore` 与一个 `DownloadFetcher` (进程级单例); 同一目录上建两个对象会各自持有锁与合并表, 互相看不到对方的下载.
- 根目录必须专用: `cleanup` 与 `clear` 会删除根目录下所有不属于条目的文件与目录 (`foreignFiles()`, 报告里的 `foreignBytes`), 调用方不要在同一目录放自己的文件.
- 清理: `store.cleanup(limits, rule)`, 调用时机由调用方决定 (例如页面打开时, 安装成功后). `Limits` 默认 7 天没用过的已完成文件删除, `.part` 3 天, 不限总量, 5 分钟内用过的不因超限驱逐; 插件中心传 2 GiB (D3).
- `rule` 在 "元数据损坏" 之后, "闲置" 之前判定, 返回原因名就删除整个条目. 例如应用更新 (T20):

```kotlin
store.cleanup(DownloadRetention.Limits()) { entry, recentlyUsed ->
    val code = entry.meta?.long("versionCode") ?: return@cleanup null
    when {
        installedVersionCode >= code -> "INSTALLED"
        !recentlyUsed && newestVersionCode > code -> "SUPERSEDED"
        else -> null
    }
}
```

- 正在用的条目不会被清理: 取包期间库自己持有键; 调用方在 "拿到文件到装完" 期间用 `store.usingKey(key) { ... }` 或 `markInUse` / `releaseInUse` 持有; 跨进程的持有用 `MetaPolicy.holds` (插件中心: 计划中的降级重装). `usingKey` 是 inline 函数, 块内可以调用挂起函数 (例如 `withContext(Dispatchers.IO) { 读安装包 }`).
- `measure(keepRecentMillis)` 返回 (可清理, 保留) 字节数, `clear(keepRecentMillis)` 删除可清理的部分, 供设置页的 "缓存" 一行使用.

### 4.5 进程级单例与取消

- 同键合并只在同一个 `DownloadFetcher` 对象内有效, 所以每个根目录一个进程级单例 (宿主: 放在 `object` 里懒加载; 插件: 放在 Application 或已有的单例里). 这是 `AGENTS.md` "脚本资源与静态引用" 意义上的进程级静态对象: 它不持有 Context, Activity 或脚本对象, 宿主里放在 `core/` 下的 `object` 中即可通过 `StaticReferenceGuardTest`; 不要把监听器或页面存进它.
- 取消: 每个调用方一个 `AtomicBoolean`; 置位后该调用方立即得到 `Cancelled`; 没有其他调用方时任务在约 100 ms 内停止, 已下载的字节留在 `.part`, 下次续传.
- `isFetching(key)`: 是否有该键的任务在跑 (例如决定按钮显示 "取消" 还是 "下载").
- 进程重启后恢复状态: 库不保存 "已下载" 之类的界面状态. 调用方用 `store.entries()` (或 `entry(key)`) 遍历条目, 按 `hasFinishedFile(key)` 与 `metaOrNull(key)` 的 extras 还原 (P11 的 `AppUpdateDownloader.restore` 只读元数据不算哈希, 安装前再经命中检查核对).
- 单例放在 `core/` 之外也可以 (P11 的 `J/network/update/AppUpdates`), 只要它持有的是仓库, 取包器与状态, 不是 Context 或页面.

### 4.6 进度与失败详情

- `onProgress(downloaded, total)`: 从 `.part` 已有字节起步, `total` 未知为 -1; 连续进度只保留首个与最新, 慢的回调不拖慢下载. `onVerifying(checked, total)`: 命中检查或下载完成后的哈希计算. `onRetry(n, delay, failure)`: 同一 URL 上的第 n 次自动重试.
- 失败详情可以直接用于 feedback-680 的失败框: `failure.host` (重定向后的最终域名), `httpStatus`, `downloadedBytes` / `totalBytes`, `retries`; 大小不符有 `expectedSize` / `actualSize`, 哈希不符有 `expectedSha256` / `actualSha256`. `retryable` 为真表示再试可能成功 (网络错误, 408 / 429 / 5xx); 用户点 "重试" 时再 `fetch` 一次即从断点续传.

### 4.7 只把仓库当暂存 (P12 模型与字体, T24)

```kotlin
val ready = fetcher.fetch(request, cancel, listener) as? DownloadOutcome.Ready ?: return
store.usingKey(ready.key) {
    modelStore.installStaged(ready.file, ...)   // 原有的校验与原子落库; 落库方式可以是复制或改名
}
store.remove(ready.key)                         // 落库后删除暂存
```

- `Ready.file` 已按 SHA-256 校验, 原有 store 的校验 (manifest, WOFF2 头等) 照做.
- 落库用改名时, 文件已不在仓库, `remove` 只删剩下的 `meta.json` 与目录.

### 4.8 元数据 extras 与 MetaPolicy

- `DownloadMeta.extras` 存调用方字段 (字符串, 整数, 小数, 布尔, 列表, 对象); 读 `meta.string("name")`, `meta.long("name")`, 改 `store.updateMeta(key) { it.withExtra("name", value) }` (value 为 null 即删除).
- `MetaPolicy.accepts(meta)` 返回 false 时该条目算损坏 (未命中, 下载前删除); `holds(meta)` 返回 true 时条目在每个进程中都算在用; `onCommit(meta)` 改写下载完成时写入的元数据 (插件中心用它清除 "上次安装失败").

### 4.9 导入旧下载器的未完成文件 (Q51 A, P13.2 / P13.3)

3-Macaw Speech 与 3-Stone AI 升级后, 用户设备上旧格式的未完成文件 (`<sha256>.part` 等) 由插件的适配层导入仓库继续续传:

```kotlin
val result = store.importPartial(
    request,                 // 与之后 fetch 的请求相同 (SHA-256, 大小, 镜像)
    legacyPartFile,          // 旧下载器的未完成文件
    etag = legacyEtag,       // 旧下载器保存过验证头就带上, 否则 null
    lastModified = null,
    sourceUrl = legacyUrl,   // 字节来自哪个 URL, 不知道就省略 (按第一个 URL)
)
when (result) {
    DownloadStore.PartialImport.IMPORTED -> Unit                  // 已移入, 下次 fetch 从断点续传
    DownloadStore.PartialImport.KEPT_EXISTING -> legacyPartFile.delete()   // 仓库已有更完整的内容
    DownloadStore.PartialImport.REJECTED -> legacyPartFile.delete()        // 比预期长, 或既无 SHA-256 也无验证头
    DownloadStore.PartialImport.BUSY -> Unit                      // 该键正在下载, 稍后再试
}
```

- 只有 `IMPORTED` 会移动文件 (同一文件系统改名, 否则复制后删除); 其余结果都不动旧文件, 由适配层决定删除还是保留.
- 有 SHA-256 时导入的 `.part` 可以在任一镜像上续传; 长度等于预期大小时下次 `fetch` 不发请求直接校验.
- 旧下载器已完成的整文件不用这个方法, 用 `fetcher.importFile(request, file, host = null)` (复制并按下载标准校验) 或直接交给自己的 store.

### 4.10 导入完整文件

`fetcher.importFile(request, source, host)`: 把其他方式得到的完整文件 (例如系统下载管理器) 复制进仓库, 按大小与 SHA-256 校验, 结果同 `fetch`. `source` 不被移动.

## 5. 插件接入步骤 (T31)

1. 在宿主 (提交号写进锁的注释) 运行 `gradlew :plugin-api:download-kit:assembleRelease`, 把 `download-kit-release.aar` 复制为插件仓库根目录的 `libs/download-kit.aar` (三个插件的宿主 AAR 都在根目录 `libs/`).
2. 登记 SHA-256 与依赖 (按各仓库的现有机制):
   - 3-Macaw Speech: `locks/host-api-aars.lock` 加 `download-kit.file=download-kit.aar` 与 `download-kit.sha256=<64 位小写>`, 上方注释写宿主提交号与 "plugin-api/download-kit". `app/build.gradle.kts` 的 `hostApiAars` 读锁中的全部条目, 校验 `libs/` 中的文件并以 `implementation(files(hostApiAars))` 加入, 不用另写依赖.
   - 3-Stone AI: `libs/SHA256SUMS` 加一行 `<sha256>  download-kit.aar`, `app/build.gradle.kts` 的 `hostApiNames` 加 `"download-kit.aar"` (配置阶段校验), 并加 `implementation(files("$rootDir/libs/download-kit.aar"))`.
   - Ace Editor: 没有锁文件, 加 `implementation(files("$rootDir/libs/download-kit.aar"))`, 宿主提交号与 SHA-256 按仓库惯例写进 `libs/` 的说明或提交信息.
3. AAR 不带传递依赖, 所以还要:
   - kotlinx-coroutines: Macaw (`kotlinx-coroutines-android` 1.11.0) 与 Stone AI (1.9.0) 已有; Ace Editor 没有, 需新增 `implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")` (或更新版本).
   - `org.json`: 设备上由平台提供, 不用声明; 插件的 JVM 单测若用到 `DownloadMeta` / `DownloadStore`, 加 `testImplementation("org.json:json:20231013")` (android.jar 里只有抛 "Stub!" 的桩).
4. R8: 库不用反射, 不需要 keep 规则.
5. 插件只依赖这份 AAR, 不依赖宿主 6.8.1 的运行时改动, 可以先于宿主发版.
6. 宿主改了 download-kit 之后: 重新产出 AAR, 三个插件各自更新文件与锁 (不背兼容承诺, 但三个插件的接入代码要跟着改并发版).

## 6. 给各接入卡的要点

- P11 应用更新: 根目录与文件名独立 (例如 `cacheDir/app_update/` + `update.apk`), 键优先用 GitHub 资产的 `digest` (sha256), 没有时以 URL 为键 (`expectedSha256 = null`), 强 ETag 续传 (库已处理 GitHub 忽略 `If-Range`); `extras` 记 `versionCode` 供保留规则; 自检 (包名, 签名证书, 版本) 在 `Ready.file` 上做, 不符就 `store.remove(key)`; 状态流 (T22) 由宿主的单例自己维护, 库只提供 `fetch` 的回调与 `isFetching`. 实际做法 (P11, `J/network/update/`): 没有 digest 时按 4.1 末条本地核对, 不发条件请求; 自检通过后把从安装包读到的 versionCode 写回 extras (`version.properties` 的 `VERSION_BUILD` 可能高于发布包), SUPERSEDED 按版本名不同且 versionCode 更高判定.
- P12 模型与字体: 见 4.7; `urls[]` 直接作镜像列表; 已有的 "同一模型版本共享一个传输" 由同键合并取代或保留在外层均可 (同一 `DownloadFetcher` 对同键只下载一次); 取消沿用原有的取消对象, 映射到 `AtomicBoolean`.
- P13 插件: 见第 5 节与 4.3 / 4.9; 3-Macaw Speech 的 `Downloader.fetch` 签名与错误码不变, 内部换成 `fetchBlocking` (DownloadFailureKind -> 原错误码的映射写在适配层); 3-Stone AI 的状态机与协调器不变, 只把传输与暂存换成库; Ace Editor 的字体下载与宿主 P12.2 同源.

## 7. 与第一期类名的对照

宿主 `core/plugin/center/download/` 的五个类保留原名与原有成员 (插件中心其他代码与第一期单测不改), 内部建在库之上:

| 第一期 (宿主) | 共用库 | 说明 |
|---|---|---|
| `PluginPackageKey` | `DownloadKey` | 委托 |
| `PluginPackageMeta` | `DownloadMeta` | 通用字段一一对应; `packageName`, `versionCode`, `lastInstallFailure`, `reinstall` 是 extras; `meta.json` 布局不变, 第一期写的文件照常读取; 新增通用字段 `sourceUrl` (宿主写元数据时保留) |
| `PluginPackageStore` (`core` 属性) | `DownloadStore` | `fileName = "package.apk"`; 重装计划经 `MetaPolicy.holds`, 插件字段校验经 `accepts`, 下载完成清 `lastInstallFailure` 经 `onCommit`; `packageFile` / `discardPackage` / `hasFinishedPackage` 对应 `file` / `discardFile` / `hasFinishedFile`; `CleanupReport.legacyBytes` 对应 `foreignBytes` |
| `PluginPackageFetcher` (`core` 属性) | `DownloadFetcher` | `Request` (含 `packageName` / `versionCode`) 经 `toCore()` 转为 `DownloadRequest`; `Listener`, `Failure`, `FailureKind`, `Outcome` 与库的同名类型字段相同, 由封装转换 (宿主的 `Failure` 不含 `mirrors`, 插件中心只用单个 URL) |
| `PluginPackageRetention` | `DownloadRetention` | INSTALLED / SUPERSEDED 是一条 `Rule`; 2 GiB 等 D3 上限由宿主的 `Limits` 默认值给出 |
| `PluginPackageStores` (Android 单例) | (无) | 留在宿主: `cacheDir/plugin_dl/`, 已安装版本与索引最新版本的查询, 清理节流 |
| `PluginDownloadManager`, `PluginInstallCoordinator`, `PluginDownloads`, `PluginReinstallPlans` | (无) | 插件中心专有, 不变 |

日志: 库的日志消息开头由 `logName` 决定, 宿主传 "Plugin package" / "Plugin package store", 所以 `tools/plugin-center` 按日志匹配的正则 (`Plugin package <key> downloaded: N B (resumed)`, `Plugin package store: hit <key> (N B) verified in N ms`) 不变.

## 8. 与第一期行为的差异

- 单 URL 的插件安装包: 无差异 (第一期全部单测原样通过, P1.7 的场景 a / b / c 与 P3.3 的 leave / cancel / resume 口径不变, 见 `evidence/P10.4-pc2_p10_api33-6640-20261116.md`).
- 一个例外的边角: 键是 SHA-256 的条目, 若 `.part` 下载到一半时索引把下载地址换成了另一个 URL, 第一期会带旧 `If-Range` 请求新地址 (验证头不同即从头), 现在按 "来自另一个镜像" 处理: 不带 `If-Range` 续传, 由最终 SHA-256 兜底.
