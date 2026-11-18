# 打包应用冒烟基座 (inrt-slim P0.4)

`smoke_check.py` 在真机上走一遍本地配对的打包链路, 用打包应用自己写出的回执文件判定 (不依赖 logcat). 路线图: `docs/inrt-slim/ROADMAP.md` P0.4; 基线结果: `docs/inrt-slim/evidence/p0.4-smoke-20261118.md`.

## 目录

- `project/`: 冒烟样例 (`smoke` 变体). `main.js` 覆盖 XML 布局与按名字引用 drawable, JavaAdapter 继承 WebViewClient 与抽象类, `runtime.loadJar` (项目内 jar) 与 `runtime.loadAar` (项目内 AAR; 两者打包时转换为 DEX, P2.5), `runtime.loadJar` 加载运行时写出的含 class 文件的 jar (`loadJarRuntime`: 应用带 D8 时加载, 不带时以给出该文件的错误拒绝, P2.2), 一次性定时任务 (`timed.js`), 悬浮窗, 无障碍选择器, 通知监听, `app.startActivity('console')`.
- `minimal/`: 最小样例 (`minimal` 变体): 一个脚本, 无附加库, 默认选项; 其 arm64 产物字节是 roadmap S6 的样例指标.
- `jar-src/`: 上述加载用例的类, 运行时用 `$JAVA_HOME` 的 javac 编译后放进项目根目录: `inrt-slim-smoke.jar` (SmokeJar), `inrt-slim-smoke.aar` (classes.jar 内为 SmokeAar), `inrt-slim-smoke-runtime.bin` (SmokeRuntimeJar 的 jar, 扩展名不是 .jar, 打包时不转换, 应用运行时复制为 .jar 再加载).
- 生产者: `app/src/androidTest/java/org/autojs/autojs/apkbuilder/template/InrtSlimSmokeProducerDeviceTest.kt` (宿主测试包内, 按 `source` 目录原样读取 project.json 与文件, 经远程构建交给模板插件).

## 准备构建 (建议在隔离克隆里, 不占共享工作区)

```bash
git clone --shared --no-checkout D:/idea-projects/AutoJs6 E:/.cache/<名称>-host
```

在克隆里 checkout 目标提交, 复制被忽略的 `sign.properties`, `app/sm003.jks`, `local.properties` (否则不是官方证书, 设备上装不上, 模板也不被信任), 然后:

```bash
./gradlew.bat --no-daemon "-Dorg.gradle.jvmargs=-Xms1g -Xmx12001m -Dfile.encoding=UTF-8 -XX:+UseParallelGC" -Pkotlin.compiler.execution.strategy=in-process :app:generateRuntimeKit :app:assembleAppDebug :app:assembleAppDebugAndroidTest
```

模板插件同样 `git clone --shared` 一份, 复制 `sign.properties`, `local.properties`, `app/sm003.jks`, 把 `app/build/runtime-kit/autojs6-runtime-kit-v<版本>+<号>-universal/` 的文件放进克隆的 `runtime-kit/`, 运行 `py -3.12 -I scripts/sync_version_from_runtime_kit.py runtime-kit` 同步配对版本, 再 `./gradlew.bat --no-daemon :app:assembleDebug`. Runtime Kit 只接受与之同号的宿主 (versionCode 完全一致), 所以宿主与 Kit 要来自同一次构建.

## 运行

```bash
py -3.12 -I tools/inrt-slim/smoke/smoke_check.py -s SERIAL --work E:/.cache/<名称>-work/SERIAL --host-apk <宿主 debug APK> --test-apk <androidTest APK> --template-apk <模板插件 APK>
```

- 首次运行把设备上原有的宿主, 测试包与模板插件备份到 `--work` (带 md5), 之后的运行共用这份备份, 可以省略三个 APK 参数.
- `--variants smoke,minimal` 选变体; `--set smoke.packageName="..."` 或 `--set minimal.<字段>=<JSON>` 覆盖 project.json 的字段 (打包选项落地后用来出 "最小选项" 的样例); `--abi` 替换 abis; `--console-activity` 收紧 console 页的期望 (默认任意 `LogActivity`); `--keep-app` 保留打包应用.
- 冒烟前脚本会授予悬浮窗 (`appops`), API 33 起的通知 (`pm grant`), 无障碍服务与通知监听 (secure 设置, 原值存在 `--work`, 跑完写回). 设备须解锁; 不会点按任何对话框.
- 输出每项一行 PASS / FAIL 与关键数值, 最后一行是总结; 打包产物与摘要留在 `--work` (`<序列号>-<变体>.apk`, `.json`, `-receipt.json`), 体积报告用 `tools/size/inrt_size_baseline.py --sample LABEL=APK`.

## 恢复

```bash
py -3.12 -I tools/inrt-slim/smoke/smoke_check.py restore -s SERIAL --work E:/.cache/<名称>-work/SERIAL
```

装回备份的原包并核对 md5 (原本没有的包卸载), 写回 secure 设置, 卸载样例应用, 删除设备上的临时目录. 用 `--set` 改过包名的样例应用要自己卸载.

## 已知设备问题

- MIUI 上整目录 `adb push` 到 `Android/data` 下会失败, 脚本已改为逐个文件推送.
- G8441 (Android 9): 无障碍服务绑定时卸载应用, 该组件在重启前无法再绑定; 脚本已改为先解绑再卸载, 遇到旧的失效状态时用 `--set smoke.packageName=...` 换包名.
- 宿主刚安装后的冷启动可能在测试开始前被系统结束, 生产者自动重试一次.
