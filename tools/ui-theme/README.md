# 截图回归 (ui-theme P0.5, T13)

`screenshots.py` 驱动设备测试 `UiThemeScreenshotDeviceTest` (`app/src/androidTestApp/java/org/autojs/autojs/ui/theme/`), 逐页打开宿主页面并截图 (风格 x 语言 x 明暗), 再逐像素比对两次截图, 输出每张图的差异率与差异图. 路线图: `docs/ui-theme/ROADMAP.md` P0.5 / T13; 经典基线的证据: `docs/ui-theme/evidence/P0.5-*.md`.

## 文件

- `pages.json`: 页面清单 (数据文件). 每页是 activity 类名, 可选的 intent extras, 步骤 (`{"tab": n}` 选中第一个 ViewPager 的第 n 页, `{"drawer": "start"}` 打开抽屉) 与要在该页之前重新应用的固定手段 (`console`, `pluginIndex`). `sets.core` 是暂定的核心集 (主页的文件 / 文档 / 插件 / 任务四个标签页与抽屉, 设置, 日志, 插件中心), 等核心集 (`docs/ui-theme/inventory.md` 第 4.1 节, 推荐 23 页, 看板 Q17) 拍板后补齐其余页面. `defaults` 给出默认的风格, 语言 (zh-CN, en, ar), 明暗与时区.
- `screenshots.py`: `capture` / `compare` / `hash` 三个子命令, 见下文.

## 固定手段

驱动侧 (`capture` 开始时设置, 结束时恢复): 三项动画缩放为 0, `font_scale` 1.0, 充电时保持唤醒, 隐藏错误对话框 (模拟器的蓝牙应用不时崩溃并弹出对话框), 宿主的应用语言 (API 33 起每次运行前用 `cmd locale set-app-locales` 设置; 在进程内设置的语言到不了之后打开的页面), 系统时区 (默认 `Etc/UTC`, 测试按线程缓存的时间格式会沿用进程启动时的时区, 所以设在系统上), 关闭 Wi-Fi 与移动数据 (`--keep-network` 不关), SystemUI 演示模式 (12:00, 电量 100, 信号满, 隐藏通知图标), 宿主的通知权限 (API 33 起, 否则 LeakCanary 会弹系统对话框) 与全部文件访问权限, 每次运行前 `cmd uimode night yes|no` 并结束宿主进程.

测试侧 (每次运行开始时应用, 结束时恢复): 关闭主页欢迎提示条与自动检查更新, 插件中心只显示官方来源且不自动检查更新, API 33 之前的应用语言 (AppCompat), 默认主题色, 内容与修改时间固定的工作目录 (`/sdcard/UiThemeFixture`), 时间戳固定的日志条目, 条目固定且新鲜的插件中心索引缓存 (仓库因此不联网), 关闭 LeakCanary 堆转储. 每页在连续三次截取结果一致后保存; 20 秒内稳定不下来时该页失败, 错误里给出最后一次差异的像素数与范围, 以便找到并固定来源 (不要用放宽阈值代替).

截取方式: 默认 (`--capture window`) 用 PixelCopy 复制页面的窗口缓冲区, 即应用画出的内容, 不经过 SurfaceFlinger 合成; 系统栏处只有应用在其下方绘制的背景, 不含系统图标与其他窗口. `--capture screen` (或页面的 `"capture": "screen"`) 截取整个屏幕 (UiAutomation, 状态栏处于演示模式), 截取对话框等独立窗口或要看系统栏时用. 两种方式在每次截取前都让窗口重绘一帧并等这一帧提交: 不这样做时偶尔截到窗口在布局稳定之前排队的旧缓冲区 (被缩放到窗口大小, 页面每条边缘相差 1 至 4 个色阶, 之后页面不再变化, 连续三次一致也照样保存). P0.5 两种方式各跑两轮都是 0 差异, 两者在系统栏以外逐像素相同; 基线用窗口截取 (看板 Q51).

防护: 页面的 `guards` 在页面稳定后检查已知的瞬时缺陷, 命中时先按页面自身的方式修复并重新等待稳定 (结果里的 `repaired`), 仍命中时关闭页面重新打开 (最多 3 次, `guardHits`); 两者都在 PASS 行后注明. 目前只有 `pluginCenterEmptyHint`: 插件中心与主页插件标签页的空状态提示 "当前没有已安装的插件" 有时叠在非空列表上 (`PluginCenterFragment.updateEmptyHint` 的竞态: 索引加载完成时第一份列表还在等初始视口, 适配器为空, 列表提交后没有地方再隐藏提示; 索引有缓存时容易出现, 看板 Q50). 修复方式是调用 `PluginCenterFragment.setQuery(null)` (查询本来就为空), 它重新渲染列表并按列表本身决定提示, 与主页插件标签页清除搜索时相同. 产品代码修复后可以去掉这项防护.

## 设备

基线与比对必须在同一种设备与渲染方式下取. P0.5 的规格: 临时 AVD, API 33 `google_apis` x86_64 (系统镜像修订 17), 1080 x 2400, 420 dpi, 4096 MB, 有硬件键盘, 在构建工作机上无窗口, 软件渲染. 重建:

```bash
echo no | E:/.android/sdk/cmdline-tools/latest/bin/avdmanager.bat create avd -n ui_theme_p05_api33 -k "system-images;android-33;google_apis;x86_64" -d pixel_6
```

```bash
sed -i -e 's/^hw.ramSize=.*/hw.ramSize=4096/' -e 's/^disk.dataPartition.size=.*/disk.dataPartition.size=6G/' -e 's/^hw.keyboard=.*/hw.keyboard=yes/' -e 's/^showDeviceFrame=.*/showDeviceFrame=no/' E:/.android/avd/ui_theme_p05_api33.avd/config.ini
```

```bash
D:/idea-projects/.claude/tools/avd.sh -avd ui_theme_p05_api33 -port 5794 -no-snapshot -no-audio -no-boot-anim -timezone Etc/UTC
```

最后一条在后台运行, 等 `sys.boot_completed` 为 1 后再开始. 用完 `timeout 20 adb -s emulator-5794 emu kill`, 不再需要时删除本机的 `ui_theme_p05_api33.avd` 与 `.ini`, 再 `avd.sh drop ui_theme_p05_api33`.

## 运行

构建宿主与测试包 (经构建闸门, 在后台运行):

```bash
D:/idea-projects/.claude/tools/build_gate.sh ./gradlew :app:assembleAppDebug :app:assembleAppDebugAndroidTest
```

截图 (输出目录必须是新的):

```bash
py -3.12 -I tools/ui-theme/screenshots.py capture -s emulator-5794 --out <新目录> --app-apk app/build/outputs/apk/app/debug/<宿主>.apk --test-apk app/build/outputs/apk/androidTest/app/debug/<测试包>.apk
```

`--set` / `--pages` 选页面, `--styles` / `--languages` / `--modes` 缩小矩阵. 结果是 `<目录>/<风格>/<语言>/<明暗>/<页面>.png`, `manifest.json` (设备, 渲染方式, 系统镜像, APK 的 sha256, 每页的截取次数与稳定耗时) 与 `SHA256SUMS` (LF 换行, 可用 `sha256sum -c SHA256SUMS` 校验; 这个文件的 sha256 就是 `hash` 输出的合并哈希).

比对与哈希:

```bash
py -3.12 -I tools/ui-theme/screenshots.py compare <基线目录> <新目录> --diff-out <新的差异目录>
```

```bash
py -3.12 -I tools/ui-theme/screenshots.py hash <目录>
```

`compare` 每张图一行 PASS / FAIL 与差异像素占比, 默认阈值 0; 差异图把新图调暗, 差异像素标为品红. 退出码 0 为全部通过.

## 扩展

- 加页面: 在 `pages.json` 的 `pages` 里追加一项并放进某个集合; 需要新的准备步骤或固定手段时, 在测试的 `runStep` / `Fixtures.refresh` 里加一种.
- 加风格 (P1 之后): 目录与参数已经按风格分层 (`--styles`, 测试参数 `style`). 现在测试只接受 `classic`, 风格可切换后在测试开始时切到所请求的风格并在结束时恢复, 再把新风格加进 `defaults.styles`.
