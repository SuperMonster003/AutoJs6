# 宿主版本号与更新检查 (6.8.1 之后)

2026-12-03 写入. AutoJs6 6.8.1 是最后一个版本, 之后仓库归档. 本文说明已安装的 AutoJs6 怎样判断有没有新版本, 以及为此在 6.8.1 之后不再修改 `VERSION_BUILD` 的约定.

## 更新检查比较什么

- 已安装的 AutoJs6 检查更新时, 读取公开仓库 master 分支上 `version.properties` 的 `VERSION_BUILD`, 比自己的 versionCode 大就认为有新版本 (`app/src/app/java/org/autojs/autojs/network/entity/VersionInfo.kt` 的 `isNewer`). `VERSION_NAME` 不参与比较.
- versionCode 就是 `VERSION_BUILD`, 没有偏移量 (`build-logic/convention/src/main/kotlin/org/autojs/build/Versions.kt`; 出现 `VERSION_CODE_OFFSET` 时构建直接失败).
- 自动检查默认开启 (`app/src/main/res/values/bools.xml` 的 `pref_auto_check_for_updates`), 发现新版本时在主页弹出提示. 用户点开提示后, 宿主才去读取 GitHub 上最新的 Release; 找不到对应的 Release 时对话框显示 "Corresponding GitHub release may have not been published yet" (`app/src/app/java/org/autojs/autojs/network/UpdateChecker.java`).

## 6.8.1 之后的约定

- 6.8.1 是最后一个版本. 6.8.1 的发布提交之后, master 不再修改 `VERSION_BUILD`. 它一旦变大, 所有已安装的 6.8.1 都会收到一个没有安装包可下载的 "新版本" 提示, 而且无法撤回 (已安装的应用照旧比较这个值).
- 只有出修复版时例外: 修复版的发布提交递增 `VERSION_BUILD`, 推送 master 之后紧接着创建对应的 GitHub Release. 两步之间点开提示的用户会看到上面那句 Release 尚未发布的说明, 所以两步之间不要停留.
- 其他提交 (说明文档, README, 归档前的收尾) 都不改 `version.properties`.
- 构建不会自行改写 `version.properties`: `gradle.properties` 里的 `autojs.gradle.build.number.auto.increment.enabled` 与 `autojs.gradle.build.time.update.enabled` 默认为 `false`. 临时打开这两个开关构建之后, 不要提交被改写的 `version.properties`.
