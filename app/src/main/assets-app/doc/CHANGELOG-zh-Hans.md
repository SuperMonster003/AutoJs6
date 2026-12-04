******

### 发行历史

******

# v6.8.1

###### 2026/12/23 - 最终版本, 项目已停止维护

* `提示` AutoJs6 已于 2026 年 12 月 2 日宣布永久停止维护, 6.8.1 是最后一个版本; 源码, 文档与历史讨论保留在 GitHub, 各仓库于 2026 年 12 月归档为只读
* `提示` 域名 autojs6.com 在 2027 年 3 月 23 日到期后不再属于本项目, 旧版本里的在线文档与短链届时失效, 请以 GitHub 上的地址为准, 文档的新地址是 https://supermonster003.github.io/AutoJs6-Documentation/
* `提示` Pinyin4j 插件 1.4.0 与 Java Libraries 插件 1.0.0 需要 AutoJs6 6.8.1, 升级后脚本可再次直接使用其中的 Java 类 (如 net.sourceforge.pinyin4j.PinyinHelper, org.apache.commons.lang3.StringUtils), 写法与 6.8.0 之前相同, 打包应用也可带入这些类
* `提示` 打包应用不再包含只供 AutoJs6 使用的功能, camera, gallery, terminal 等需要插件的模块在打包应用中不可用, 调用时报 PACKAGED_APP_UNAVAILABLE
* `新增` "需要安装插件" 对话框, 用于在脚本因缺少插件而失败时列出缺少的插件, 点 "去安装" 即打开插件安装向导并选中它们 (后台运行时改为发送通知, 并在日志中给出安装链接)
* `新增` 插件中心与主页插件标签页的插件列表支持按分类筛选, 列表上方的标签行列出各分类及插件数, 可与搜索, 筛选及排序同时使用 (AutoJs4 Runtime 改列入 "脚本运行时", Bundled Libraries 与 Java Libraries 改列入新增的 "脚本库")
* `新增` 插件中心, 主页插件标签页与插件安装向导的插件列表支持多列显示, 插件中心与插件标签页还支持分栏, 每栏有各自的分类, 筛选, 排序与搜索 (默认按列表宽度自动分列, 也可为竖屏与横屏分别设置; 列较窄时按钮收进 "更多" 菜单, 状态改由名称颜色与图标表示) (入口: 插件中心菜单 > 多栏显示)
* `新增` 插件中心支持一次更新全部可更新的插件: 列表上方显示可更新的插件数与合计大小, 点 "全部更新" 打开清单, 确认后依次下载并安装所勾选的插件 (可中途停止, 已下载的安装包保留; 已关闭的插件更新后仍保持关闭)
* `新增` 插件中心与主页插件标签页的插件列表支持长按多选, 可对所选插件批量启用, 禁用, 更新, 安装, 卸载与隐藏, 以及显示或隐藏启动器图标 (每项操作只作用于适用的插件, 完成后提示处理与跳过的个数)
* `新增` 插件中心全局设置页面增加 "预下载更新包" 开关与 "安装包缓存" 选项, 前者在不计流量的网络上随每天的更新检查预先下载插件新版本, 后者用于查看并清理下载的安装包 (预下载需要开启 "自动检查插件更新") (入口: 插件中心菜单 > 全局设置)
* `新增` 插件中心的插件设置页增加 "打开插件设置页", "发行历史" 与 "关于插件与开发者", 分别用于打开插件自身的设置页 (如 MCP Server 的端口与令牌), 查看各版本的更新内容, 以及查看开发者信息并打开项目页; 第三方插件可在清单中声明自己的设置页 (参阅 项目文档 > [插件设置页入口](https://supermonster003.github.io/AutoJs6-Documentation/#/plugins?id=%e6%8f%92%e4%bb%b6%e8%ae%be%e7%bd%ae%e9%a1%b5%e5%85%a5%e5%8f%a3))
* `新增` 插件详情对话框菜单增加 "选择 ABI 下载安装", 用于手动选择要下载的插件 ABI 版本 (不适用的项置灰并说明原因), 所选 ABI 按插件记住, 之后的更新沿用, 也可改回 "自动" (入口: 插件中心 > 插件详情 > 菜单 > 选择 ABI 下载安装)
* `新增` 脚本可再次直接使用官方插件导出的 Java 类, 写法与 6.8.0 之前相同 (目前为 Pinyin4j 插件 1.4.0 及以上版本中的 Pinyin4j, Java Libraries 插件 1.0.0 及以上版本中的 Apache Commons Lang3, Commons IO 与 Jackson); 插件未安装或未启用, 或用到 6.8.0 起不再内置的 Java 库时, 错误消息之后给出安装指引或替代模块
* `新增` 打包应用支持带入脚本用到的官方插件 Java 包 (目前为 Pinyin4j 与 Java Libraries 插件), 运行打包应用的设备无需再安装这些插件 (打包设备须已安装并启用对应插件; 未能带入时打包成功对话框说明原因)
* `新增` alarms 模块, 用于新建, 修改, 删除及查询闹钟, 控制正在响铃的闹钟, 使用计时器与秒表, 并可为闹钟绑定脚本或在脚本中监听闹钟事件 (需要 3-Chime Alarm 插件, 计时器与秒表需要 1.1.0 及以上版本)
* `新增` alarms 模块支持节假日与关闭挑战: alarms.holidays 用于查询节假日与补班日, 闹钟可在节假日跳过或只在工作日响; 新建闹钟时可要求先答对算术题, 摇晃手机或输入文字才能关闭 (节假日需要 3-Chime Alarm 1.2.0, 关闭挑战需要 1.3.0 及以上版本)
* `新增` alarms.system, 用于经系统时钟应用设置闹钟与计时器, 打开闹钟或计时器列表, 关闭或贪睡正在响铃的闹钟, 以及查询系统中的下一个闹钟 (不需要插件, 实际效果取决于系统时钟应用)
* `新增` camera 模块, 用于列出镜头, 在界面或悬浮窗中预览, 逐帧分析 (帧可直接交给 ocr, barcode 等模块识别), 拍照, 以及控制闪光灯, 变焦, 曝光与对焦 (需要 3-Prism Camera 插件) (参阅 示例代码 > 3-Prism Camera)
* `新增` video 与 audio 模块 (也可写作 $video / $audio), 用于视频与音频的剪辑, 拼接, 变速, 转码, 截取帧, 生成 GIF, 字幕与混音等加工, Node.js 及 Bun 脚本也可使用 (需要 3-Slate Studio 插件; Bun 脚本需在 Bun Runtime 插件设置中开启 "Bun 视频与音频") (参阅 示例代码 > 3-Slate Studio)
* `新增` video.record 与 audio.record, 用于录制屏幕 (可同时录入麦克风或设备播放的声音) 及录音, 停止后才把文件保存到目标位置, 取消或出错时不留下文件, Node.js 及 Bun 脚本的 recorder 模块同样如此 (不需要插件; 录制屏幕前需调用 images.requestScreenCapture)
* `新增` xlsx 模块 (也可写作 $xlsx), 用于读写, 转换, 合并, 拆分及加密 xlsx/xlsm/xls/csv/tsv/ods 表格文件, 按单元格编辑工作表, 按模板填入数据生成报表, 添加图表, 把表格渲染为图片及在查看器中显示表格 (需要 3-Tally Sheet 插件, 模板, 图表, 图片与 ods 需要 1.1.0 及以上版本) (参阅 示例代码 > 3-Tally Sheet)
* `新增` pdf 模块 (也可写作 $pdf), 用于读取 PDF 的信息, 文字与目录, 把页面渲染为图片, 合并, 拆分与重排页面, 由图片, 文字或 HTML 生成 PDF, 加密, 填写表单, 加水印与页码, 压缩, 修改文档属性, 以及把扫描件识别为可搜索的 PDF (需要 3-Paper PDF 插件, 表单, 水印, 压缩与可搜索 PDF 需要 1.1.0 及以上版本, 可搜索 PDF 还需要任一 OCR 插件) (参阅 示例代码 > 3-Paper PDF)
* `新增` 打包应用支持 xlsx 与 pdf 模块, 运行时需要 3-Tally Sheet 或 3-Paper PDF 插件 (打包时自动加入所需权限; Node.js 项目需声明 files 能力, Bun 项目需在 hostCapabilities 中声明 xlsx.control 或 pdf.control)
* `新增` "打包应用" 页面新增 "保留语言" 与 "系统服务" 选项, 可只保留部分界面语言以减小体积, 也可不声明无障碍服务或通知监听服务, 打包应用就不会出现在系统的对应列表中 (需要 APK Builder Template 插件 1.3.0 或更高版本)
* `新增` 项目配置页的菜单增加 "改用规范键名", 把 project.json 中的别名键 (如 package, version_code, splashText) 一次改为规范键名, 各项设置不变 (参阅 项目文档 > [改用规范键名](https://supermonster003.github.io/AutoJs6-Documentation/#/projectConfig?id=%e6%94%b9%e7%94%a8%e8%a7%84%e8%8c%83%e9%94%ae%e5%90%8d)) _[`issue #598`](https://github.com/SuperMonster003/AutoJs6/issues/598)_
* `新增` 官方插件可把生成的代码在 AutoJs6 编辑器中打开为未保存的新脚本, 由用户确认后保存
* `新增` "管理 AutoJs6 设置" 页面的导出, 导入与周期备份支持官方插件的设置, 含密钥或令牌的插件默认不勾选并加密保存, settings.categories 与 settings.export 也可列出与导出插件设置 (需要插件支持, 首批为 3-Macaw Speech 1.5.0, MCP Server 1.3.0 及 3-Stove Agent 1.4.0 或更高版本) (参阅 项目文档 > [设置](https://supermonster003.github.io/AutoJs6-Documentation/#/settings))
* `新增` 伴生包 (.aj6pack 文件), 用于把官方插件, 设置, 权限配置与工作目录中的脚本打包成一个文件, 在新装 AutoJs6 的设备上一次完成插件安装, 设置导入, 权限申请与文件写入 (凭据加密保存, 应用前先校验并确认) (入口: 设置 > 管理 AutoJs6 设置 > 导出伴生包 / 应用伴生包) (参阅 项目文档 > [伴生包](https://supermonster003.github.io/AutoJs6-Documentation/#/companionPack))
* `新增` 伴生包支持从电脑经 adb 部署到一台或多台设备: 配合电脑端命令行 autojs6-companion (npm 包), 一条命令完成 AutoJs6 与插件的安装, 权限授予, 设置导入与文件写入, 设备上通常不需要点按 (需要开启 USB 调试) (参阅 项目文档 > [伴生包](https://supermonster003.github.io/AutoJs6-Documentation/#/companionPack?id=从电脑部署))
* `新增` 开发者选项页面增加 "清理插件中心缓存" 选项, 用于清理在线索引, 已安装插件信息, 下载的安装包与图标缓存 (入口: 设置 > 开发者 > 开发者选项 > 缓存与重置)
* `新增` 设置页面增加 "屏幕捕获范围" 选项, 用于在 Android 14 及以上版本的屏幕捕获授权窗口中选择单个应用或整个屏幕 (默认为整个屏幕; 只捕获单个应用时截图坐标可能与屏幕坐标不同) (入口: 设置 > 脚本运行) _[`issue #591`](https://github.com/SuperMonster003/AutoJs6/issues/591)_
* `新增` "屏幕捕获器前台服务" 的通知写明当前的捕获者 (脚本文件名, 网页标题, MCP 客户端名或插件名), 并增加 "停止" 按钮, 用于结束全部屏幕捕获会话 (适用于 HyperOS 等没有停止屏幕捕获入口的系统) _[`issue #601`](https://github.com/SuperMonster003/AutoJs6/issues/601)_
* `新增` 设置页面增加 "无响应时自动重启" 选项, 用于在 AutoJs6 主线程持续无响应 (如脚本在 UI 线程中死循环) 达到所选时长后自动重启, 开发者选项增加 "无响应报告" 用于查看写入的报告 (默认 60 秒; 10 分钟内最多自动重启 2 次) (入口: 设置 > 脚本运行)
* `新增` 可经 3-Probe Debugger 插件用 VS Code 等支持调试适配器协议 (DAP) 的调试器调试 AutoJs6 脚本 (含 TypeScript) 与 Node.js 脚本, 支持断点, 日志点, 数据断点, 单步, 调用栈与变量查看, 脚本可用 debugging 模块得知自身是否正被调试 (数据断点需要插件 1.1.0 及以上版本; 用 VS Code 调试需要 VSCode 插件 1.3.0 及以上版本; 调试 Node.js 脚本还需要 Node.js Runtime 插件 2.2.0 及以上版本) (参阅 示例代码 > 3-Probe Debugger) _[`issue #62`](https://github.com/SuperMonster003/AutoJs6/issues/62)_
* `新增` 主页抽屉增加 "调试服务" 开关, 用于开启 3-Probe Debugger 插件的调试服务供调试器连接, 文件管理器与编辑器增加 "调试运行", 让脚本先等待调试器连接再运行 (需要 3-Probe Debugger 插件)
* `新增` 代码编辑器调试时在底部显示调试面板, 分为 "变量", "监视", "调用栈", "断点" 四页, 支持条件断点, 日志点与数据断点 (值改变时暂停), 断点与监视表达式随文件保存, 子线程与定时器回调中的断点也能停下 (使用 Ace 引擎时长按行号设置断点需要 Ace Editor 插件 2.51.0 或更高版本)
* `新增` speech 模块支持预先加载并保留语音引擎 (speech.prepare 与 keepLoaded 选项), 后台唤醒会话, 读写常驻唤醒 (speech.resident) 并可把常驻唤醒词设为运行脚本, 识别结果还可带每个字词的时间戳, 用于制作字幕 (需要 3-Macaw Speech 1.6.0 及以上版本, 时间戳需要 1.7.0 及以上版本) (参阅 项目文档 > [语音](https://supermonster003.github.io/AutoJs6-Documentation/#/speech))
* `新增` speech.wake 方法支持 autoYield 选项参数, 用于在其他应用 (如录音机, 输入法的语音输入) 录音时自动让出麦克风, 对方停止录音后恢复; 唤醒会话的 pause/resume 方法及 speech.resident 对象的 pause/resume 方法与 paused 属性, 用于暂停唤醒词检测并释放麦克风; speech.resident.set 方法支持 autoYield, 用于设置常驻唤醒在其他应用录音时是否让出麦克风; 其他应用正在录音使插件打不开麦克风或收到静音时, 错误码为 MICROPHONE_BUSY (需要 3-Macaw Speech 1.7.0 及以上版本) (参阅 项目文档 > [语音](https://supermonster003.github.io/AutoJs6-Documentation/#/speech))
* `新增` 文件管理器增加收藏夹与最近访问, 用于固定常用的目录与文件及列出最近打开的文件与目录, 条目可拖动排序, 置顶与移除, 可设置点按条目时直接打开还是跳到文件位置 (最近访问的目录需打开 "记录文件夹") (入口: 路径菜单 > 收藏夹 / 最近访问, 设置 > 文件管理器)
* `新增` 文件管理器的文件列表支持多列显示, 主界面文件页还支持分栏, 每栏有各自的目录与前进后退记录, 可在栏之间直接复制与移动文件 (默认按列表宽度自动分列, 也可为竖屏与横屏分别设置列数与栏数) (入口: 路径菜单 > 多栏显示, 设置 > 文件管理器 > 多栏显示)
* `新增` 文件管理器主界面文件页, 插件中心与主页插件标签页的列表支持双指缩放: 捏合增加一列, 张开减少一列 (分栏时增减栏数), 缩放时底部的浮动条可切换显示模式并调整数字
* `新增` 文件管理器 "自定义菜单项" 页面, 用于调整文件菜单与目录菜单中各项的顺序, 显示与分组 (长按拖动排序, 可一键恢复默认) (入口: 文件 / 目录菜单 > 更多 > 自定义菜单项, 设置 > 文件管理器 > 自定义菜单项)
* `新增` 文件菜单与目录菜单为每个插件增加一级菜单, 插件的动作收在其中 (如 "AutoJs4" 菜单, 仅在安装了 AutoJs4 Runtime 插件时显示); "版本历史", "发送" 与 "用其他应用打开" 移入 "更多", 去掉 "安装 AutoJs4 Runtime" 菜单项 (可在插件中心安装)
* `新增` 文件管理器支持通过 3-Tally Sheet 插件打开 xlsx/xlsm/xls/csv/tsv/ods 表格文件, 并可对 ods 文件使用表格工具 (未安装插件时提示前往插件中心安装; ods 需要 3-Tally Sheet 插件 1.1.0 或更高版本)
* `新增` 文件管理器支持通过 3-Paper PDF 插件打开 PDF 文件, 并可在 PDF 文件的菜单中 "生成可搜索 PDF", 对扫描版 PDF 识别文字后在同一目录生成可搜索的副本 (未安装插件时提示前往插件中心安装; 生成可搜索 PDF 需要 3-Paper PDF 插件 1.1.0 或更高版本以及任一 OCR 插件)
* `修复` 部分对话框中的输入框显示错误提示时, 下划线仍为主题色, 与已变为错误色的标签不一致的问题
* `修复` 应用图标的快捷菜单中 "插件" 被 "快捷方式备份" 占位的问题, 恢复插件中心入口并统一图标与文字风格
* `修复` 亮色主题下工具栏菜单中不可用的选项与可用选项颜色相同, 难以分辨的问题
* `修复` 夜间模式设为 "跟随系统" 时, AutoJs6 未运行期间切换系统深浅主题后再打开, 插件中心等界面的部分图标与颜色仍按切换前的主题显示的问题
* `修复` 设置页等页面的分类标题在从右到左书写的布局中显示从左到右书写的文字时靠左显示, 与设置项的对齐方向相反的问题
* `修复` 使用不带 file:// 前缀的本地路径经 Intent 启动脚本时提示 "无法处理文件", 以及 app.startActivity / app.intent 的选项为运行时拼接的字符串时被忽略, 导致目标应用无法跳转到指定页面的问题 _[`issue #587`](https://github.com/SuperMonster003/AutoJs6/issues/587)_
* `修复` events 模块的按键, 触摸, 通知等事件监听器在 UI 线程执行, 导致其中调用 click 时应用无响应, 调用 findOne 等方法时报错的问题 _[`issue #590`](https://github.com/SuperMonster003/AutoJs6/issues/590)_
* `修复` 作为 Java 接口传入的 JS 函数 (如 view.setOnClickListener 的监听器) 在 UI 线程上抛出异常时 AutoJs6 崩溃, 无障碍服务也随之关闭的问题 (现在只结束出错的脚本)
* `修复` currentPackage / currentActivity / currentComponent 在返回桌面或从最近任务返回应用后一段时间内仍返回之前的应用, 以及 Shizuku 用户服务意外结束后抛出异常使脚本中断的问题 (参阅 项目文档 > [前台应用的判定](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=%e5%89%8d%e5%8f%b0%e5%ba%94%e7%94%a8%e7%9a%84%e5%88%a4%e5%ae%9a-foreground-app)) _[`issue #585`](https://github.com/SuperMonster003/AutoJs6/issues/585)_
* `修复` 监听器执行较慢时 (如 shell.spawn 进程持续输出时的 output 事件监听器), setTimeout / setInterval 定时器一直不执行的问题
* `修复` 多个脚本或引擎同时截屏时相互打断, 截图失败并反复弹出授权窗口, 其他投屏或录屏启动后 captureScreen 长时间等待后返回旧画面, 以及异步截屏偶发崩溃的问题 _[`issue #551`](https://github.com/SuperMonster003/AutoJs6/issues/551)_
* `修复` Shizuku 已运行并已授权时 shizuku.state 的 hasService 可能一直为 false, 以及 Shizuku 尚未连接时执行 shizuku 命令误报 "缺少 Shizuku 访问权限" 的问题 (现在先等待连接, 仍未连接时提示 "Shizuku 未运行或尚未连接")
* `修复` 通过 adb 命令授予 "查看使用情况权限" 后, 主页抽屉与权限申请向导仍显示未授予, auto.setFlags 启用 useUsageStats 时仍报缺少该权限的问题
* `修复` http 模块在系统代理开启, 关闭或更换后仍沿用原来的连接方式, 以及 client.proxy 设为 null 后不跟随系统代理的问题
* `修复` Rhino 引擎在 async 函数中读取 Error 对象的调用栈 (如 new Error().stack) 时可能抛出异常的问题
* `修复` Node.js 项目运行期间在编辑器中保存的源文件, 运行结束后被还原为运行开始时内容的问题
* `修复` 插件中心从插件图标开始滑动列表或切换主页标签页时误触发长按, 主页浮动按钮菜单在收起过程中再次展开时选项无法点按, 刚打开主页即切换到插件标签页可能导致崩溃, 以及浮动按钮菜单中 "插件中心" 图标偏小, 页面重建后在其他标签页长按浮动按钮仍打开插件中心的问题
* `修复` 插件列表加载完成后, 插件中心与主页插件标签页的空状态提示有时仍压在已显示的插件列表上的问题
* `修复` 主页显示欢迎提示期间界面持续重绘, 增加耗电的问题
* `修复` 插件中心新安装或刚打开开关的插件在 AutoJs6 随即被结束后启用状态未保存, 以及插件签名暂时无法读取时 (如覆盖安装期间) 已启用的插件被永久关闭的问题
* `修复` 插件中心一时无法连接插件后, 脚本调用该插件持续报 "未在插件中心启用" 或误报 "缺少插件" 的问题 (现在先重新连接插件, 仍无法连接时列表中该插件显示 "已暂时关闭" 及原因, 与手动关闭区分)
* `修复` 插件中心提示需要更高版本 AutoJs6 才能使用的插件更新, 更新后插件无法启用的问题 (现在 AutoJs6 版本满足要求之前不提示这类更新, 安装前先说明所需版本)
* `修复` 在支持 ARM 转译的 x86_64 模拟器 (如 MuMu 模拟器) 上, OpenCV, ImageQuant 与 3-Block Compose 等插件按设备而不是 AutoJs6 进程的 ABI 选择原生库而无法加载的问题 (普通手机不受影响)
* `修复` 插件安装向导在某个插件即将装完时点 "停止安装", 该插件实际已安装却在结果中记为已取消的问题
* `修复` 设备上另有应用登记为 APK 安装器 (如 MT 管理器) 时, 安装插件或 APK 前都先弹出应用选择的问题 (现在直接交给系统自带的安装器)
* `修复` 插件更新详情未按应用语言显示, 发行历史内容为空或遗漏版本的问题
* `修复` MCP 服务开关在启动完成前关闭后再次开启均失败, 以及 MCP Server 插件被系统强行停止后开关被关闭的问题 (现在自动唤醒并重新连接插件, 暂时无法恢复时显示原因与设置建议)
* `修复` 从未在插件中心切换过 MCP Server 的开关时, 从主页抽屉打开 MCP Server 设置进入的是插件中心的插件设置页而不是插件自身设置页的问题 _[`MCP Server #3`](https://github.com/SuperMonster003/AutoJs6-Plugin-MCP-Server/issues/3)_
* `修复` 系统拦截 AutoJs6 与官方插件的连接 (如 vivo / ColorOS / Flyme 等系统的关联启动与后台限制) 时, MCP 服务开关与插件中心只给出笼统或英文的提示, 以及需要点两次 "激活" 的问题 (现在显示 "连接被系统拦截" 及需要在系统设置中允许的项目, 并可直接打开对应的设置页) _[`MCP Server #3`](https://github.com/SuperMonster003/AutoJs6-Plugin-MCP-Server/issues/3)_
* `修复` 伴生无障碍插件 (如 3-Adapt A11y) 设为跟随 AutoJs6 时, 插件被系统强行停止后其无障碍服务被关闭, 需要手动重新开启的问题 (现在 AutoJs6 会用自身的 Root, "修改安全设置" 或 Shizuku 权限将其重新开启)
* `修复` 3-Stove Agent 在连接完成前断开, 浏览压缩包时提前返回, 中止打包或调用插件的操作恰在连接时被取消后, 宿主与插件的连接一直不释放的问题
* `修复` 3-Stove Agent 插件设置的脚本目录不符合要求时首次连接只提示超时而不说明原因, 以及调用 AI 插件的脚本与 3-Stove Agent 任务在插件连不上时要等满整个请求超时才失败的问题 (现在立即给出原因, ai.agent.status 也说明未能连接的原因) _[`issue #589`](https://github.com/SuperMonster003/AutoJs6/issues/589)_
* `修复` 打包应用时 APK Builder 插件进程被系统暂停后打包对话框一直停住且没有提示, 以及在签名步骤取消后按打包失败处理的问题 (需要 APK Builder Template 插件 1.3.0 或更高版本)
* `修复` 代码编辑器使用 Ace 引擎时, 引擎响应缓慢导致保存或运行的仍是修改前的文本, 以及运行期间更新 Ace Editor 插件后每次打开文件都加载两次引擎并闪现白屏的问题
* `修复` Android 7.x 上代码编辑器使用 JsDroidEditor 引擎时点按文本区不弹出软键盘, 以及保存脚本报 fchmod EPERM 且无法另存为到外部存储的问题
* `修复` 代码编辑器中有大段未保存的修改时, 切到后台或打开日志页等其他页面后应用崩溃的问题
* `修复` 代码编辑器使用 JsDroidEditor 引擎时 "格式化代码" 总是提示失败, 以及格式化会拆开数字分隔符, BigInt 字面量与类私有成员导致语法错误的问题 (现在格式化失败时说明原因, 代码保持原样)
* `修复` 日志页的 "复制" 在日志较多时界面卡顿, 部分设备上什么也没有复制的问题 (现在复制剪贴板能容纳的最近部分并提示条数, 也可改为分享或导出为文件)
* `修复` Android 17 及以上开启服务端模式时开关立即自行关闭, 局域网发现启动失败时服务端模式无法开启, 以及切换网络后显示的地址不更新的问题 (缺少 "本地网络" 权限时现在弹出说明, 无法开启时说明原因) _[`issue #600`](https://github.com/SuperMonster003/AutoJs6/issues/600)_
* `修复` 与 VSCode 或 JetBrains 插件之间传输较大的数据时误判对方失去响应而断开, 通过 VSCode 插件运行时未填写 packageName 等的项目无法运行, 以及运行结束后 runtime 不能被回收的问题 (解压项目失败的原因现在显示在 VSCode 的输出中) _[`issue #597`](https://github.com/SuperMonster003/AutoJs6/issues/597)_
* `修复` 多语言界面部分文案误译与缺少翻译的问题
* `修复` 文档源设为 "在线文档" 时, 打开首页以外的文档页面显示 404 的问题
* `修复` Android 7.0 上在线文档无法加载, 以及脚本访问 github.io 与 autojs6.com 的 HTTPS 地址时证书校验失败的问题
* `修复` project.json 中用 hideLogs, hideSplash 等写的启动选项在打包出的应用中与设置相反, 且每保存一次项目配置值就反转一次的问题; 已被反转的值不会自动改回, 请核对一次, 或改用 logsVisible 等写法 _[`issue #596`](https://github.com/SuperMonster003/AutoJs6/issues/596)_
* `修复` project.json 存在无法自动修复的格式错误时, 用部分键名, 单引号, 转义, 未加引号的值, 注释或多余逗号写的选项被忽略而按默认值处理, 以及 node, bun 或 agent 中的同名键被误当作项目配置读取的问题 (参阅 项目文档 > [键名与读取规则](https://supermonster003.github.io/AutoJs6-Documentation/#/projectConfig?id=%e9%94%ae%e5%90%8d%e4%b8%8e%e8%af%bb%e5%8f%96%e8%a7%84%e5%88%99))
* `修复` 在项目配置页保存后, 文件管理器回到项目的上级目录时, 该项目文件夹显示为未知类型的文件 (问号图标, 显示大小, 没有运行与编辑按钮) 的问题
* `修复` 切换界面语言后文件管理器菜单中插件提供的动作仍显示原来语言的名称, 以及插件列表刷新期间点按这些动作不执行的问题
* `修复` 文件管理器中用 "复制到" 把目录复制到它自身或其子目录中时会不断嵌套复制的问题 (现在会提示不能这样复制或移动)
* `修复` 文件管理器与插件中心多选期间, 从底部弹出的提示盖住多选工具栏而无法点按工具栏按钮的问题
* `修复` 文件管理器返回先前的目录, 进入或退出分屏或页面重建后列表滚动位置偏移, 以及收起的分类重新展开的问题
* `修复` 在文件管理器, 代码编辑器等处选择使用 Shizuku 后, 在授权对话框中拒绝时没有任何说明, 以及拒绝且不再询问后再次选择没有任何反应的问题
* `修复` 文件管理器以 Shizuku 或 Root 读取 Android/data 等受限目录失败时, 页面只建议改用 Shizuku 或 Root 而不显示失败原因的问题
* `修复` 一个输入框的光标与选择手柄按主题色着色后, 之后打开的其他输入框 (如脚本界面的输入框) 的光标与选择手柄也变为该颜色的问题 (Android 10 及以上)
* `修复` 打包应用的 project.json 未包含前台服务, 屏幕捕获或开机启动所需的权限时, 开启 "前台服务" 即崩溃, 截图授权同意后才失败, 或开机不运行且没有提示的问题 (现在打包时始终保留这些权限, 缺少时直接说明原因; 已打包的应用需用 APK Builder Template 插件 1.3.0 或更高版本重新打包) _[`issue #594`](https://github.com/SuperMonster003/AutoJs6/issues/594)_
* `修复` 打包应用在 Android 11 及以上看不到其他应用, app.launch / launchApp 对已安装的应用返回 false, 以及 app.launchApp 遇到同名的多个应用时不启动有启动入口的那个的问题 (已打包的应用需用 APK Builder Template 插件 1.3.0 或更高版本重新打包) (参阅 项目文档 > [app.launchApp](https://supermonster003.github.io/AutoJs6-Documentation/#/app?id=app-launchapp-appname))
* `修复` 打包应用的无障碍服务未开启时提示选择 AutoJs6 而不是打包应用自己, 不读取 useFeatures 导致无法使用 continuation, 以及开启 "启动需要共享存储访问" 时一弹出存储授权就闪退的问题 (已打包的应用需用 APK Builder Template 插件 1.3.0 或更高版本重新打包) (参阅 项目文档 > [auto.waitFor](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=auto-waitfor))
* `优化` 运行时加载 dex / jar / aar 后首次访问 Java 包与类, 以及首次创建 JavaAdapter 等运行时生成的 Java 类对象的耗时明显降低
* `优化` 屏幕捕获会话在 AutoJs6 进程内共享: 脚本, 子脚本, Node.js 及 Bun 脚本, 网页与 MCP Server 等的截屏共用一次授权, 不再相互打断, images.getScreenCaptureOptions 可得知是否共用及参与者数 (可在设置中关闭) (入口: 设置 > 脚本运行 > 屏幕捕获会话共享)
* `优化` 多个脚本共用屏幕捕获会话时同一时刻只允许一个屏幕录制, 其他脚本开始录制时报错并注明正在录制的一方, 录制期间其他脚本的 captureScreen 返回录制中的画面
* `优化` images.captureScreen 更快: 画面静止时几乎立即返回最新一帧, 多个脚本同时截屏时不再排队, 取不到新画面时 (如屏幕关闭) 更快返回上一张截图; Node.js 及 Bun 脚本的截图同样适用
* `优化` images.captureScreen 自动申请屏幕捕获被拒绝或超时后, 同一次运行中不再反复弹出授权窗口, 而是抛出写明原因的异常 (显式调用 images.requestScreenCapture 可重新申请) _[`issue #601`](https://github.com/SuperMonster003/AutoJs6/issues/601)_
* `优化` 项目主脚本不在项目根目录时, 主脚本中以相对路径 require 的模块先在项目根目录下查找, 找不到时再到主脚本所在目录下查找
* `优化` app.launch / launchPackage / launchApp 启动失败或可能被系统拦截时在控制台输出警告, 说明原因与处理办法 (如缺少 "显示在其他应用上层" 权限), 返回值不变 (参阅 项目文档 > [启动失败或界面未打开](https://supermonster003.github.io/AutoJs6-Documentation/#/app?id=%e5%90%af%e5%8a%a8%e5%a4%b1%e8%b4%a5%e6%88%96%e7%95%8c%e9%9d%a2%e6%9c%aa%e6%89%93%e5%bc%80-launch-failures))
* `优化` http 模块的 client.proxy 可写作 "host:port", "socks5://host:port", "direct" 等字符串, 请求选项增加仅对当前请求生效的 proxy, 取值有误时报错列出可用写法 (参阅 项目文档 > [HttpRequestBuilderOptions](https://supermonster003.github.io/AutoJs6-Documentation/#/httpRequestBuilderOptionsType?id=p-proxy))
* `优化` gallery.convert 的 targetBytes 与 quality 选项可用于 PNG 输出, 得到有损压缩的 PNG (需要 3-Maple Image 3.5.0 及以上版本)
* `优化` 插件下载更可靠: 无法连接 raw.githubusercontent.com 时改从 jsDelivr 镜像获取插件列表, 下载中断时自动重试并断点续传, 仍失败时显示失败详情, 可复制下载链接或改用浏览器, 系统下载管理器下载
* `优化` 插件中心安装与更新改为后台下载, 进度显示在列表项中, 可同时下载多个插件, 离开插件中心不中断; 安装前核对安装包的大小, 包名, 版本与签名, 安装包经校验后保留, 取消或失败后再次安装无需重新下载
* `优化` 插件中心列表项更紧凑: 右侧固定显示主操作 (安装按钮或启用开关) 与 "更多" 两个按钮, 插件标题以颜色表示新安装, 启用失败与已停用等状态, 点按列表项其他位置即可查看详情
* `优化` 插件中心中本机已安装但未被插件索引收录的旧 SDK 插件 (如 Auto.js Pro 时期的插件), 描述位置显示 "[ 旧 SDK 插件 ]", 不再显示 "[ 未知描述 ]"
* `优化` 插件中心的插件设置页调整: 没有启动器入口的插件不能开启 "显示启动器图标", "隐藏插件" 改为 "显示插件" 开关, 分组顺序调整, 3-Adapt A11y 的 "高级保护" 仅在 Android 17 及以上显示
* `优化` 插件使用说明页面可分别复制内容, Markdown 或所选代码块, 发行历史页面以插件名称为副标题, 离线时显示插件自带的发行历史
* `优化` TypeScript Engine 插件拒绝编译时 (如系统 WebView 版本过低), 控制台首行与 toast 显示插件给出的原因, 不再一律提示 TypeScript 编译插件不可用
* `优化` 插件安装向导的插件描述开关默认开启并记住选择, 任意预置配置下均可勾选其他插件, 手动调整后显示 "自定义"
* `优化` 插件中心菜单与插件安装向导增加 "从 6.7 升级到 6.8" 选项, 用于打开项目文档中的升级说明 (改由插件提供的功能与对应插件, 常见报错的含义, 插件安装失败的处理办法等)
* `优化` 代码生成模型与编辑器字体下载中断时自动重试并断点续传, 一个下载地址失败时改用下一个
* `优化` 对话框中没有专门指定颜色的按钮, 复选框, 单选按钮, 输入框与链接跟随主题色 (此前固定为蓝色), 并按对话框背景自动调整以保证看得清 (脚本用 dialogs 模块创建的对话框不变)
* `优化` 设置页面增加 "开发者" 分类, 显示原先隐藏的 "开发者选项" 入口; 开发者选项重新分类, "AI 服务设置" 与 "邮件设置" 改在 3-Stone AI 与 3-Stamp Mail 插件自身的界面中设置, "GitHub Token" 移至 插件中心设置 > 在线插件来源
* `优化` "关于" 页面的 "问题反馈" 按钮改为 "GitHub 项目" (打开项目主页); "关于应用与开发者" 设置的长按说明去掉 "加入群组" 按钮, 该说明与 "文档源" 设置的长按说明注明 AutoJs6 已停止维护
* `优化` "关于" 页面的 "许可信息" 列表补全 AutoJs6 实际使用的开源库及其许可 (原有 21 项, 新增 43 项)
* `优化` 无障碍受限设置可通过 Shizuku 或 Root 自动解除, 无障碍服务管理器只在确认受限时高亮显示, 无法解除时给出手动处理方法
* `优化` auto(mode) (如 auto("fast")) 与 auto() 一样确保无障碍服务已启用, 未启用且无法自动启用时打开无障碍设置并停止脚本 (参阅 项目文档 > [auto](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=auto-mode))
* `优化` 日志页的日志在应用重启或被系统结束后仍可查看, 页面重建后保留滚动位置与文字大小, 长按日志条目可多选并复制或分享
* `优化` 日志中 "runtime 未被回收" 警告注明内存诊断页的位置, 点按即可打开
* `优化` 客户端模式与服务端模式识别 AutoJs6 JetBrains 插件 (用于 IntelliJ IDEA, WebStorm 等), 提示与管理器显示 IDE 名称与版本, 并向 IDE 报告脚本的开始与结束, 可用 IDE 的停止按钮停止脚本
* `优化` 打包应用的项目或输出位置在共享存储中而 AutoJs6 未获得 "所有文件访问权限" 时, 弹出说明对话框并可直接授权
* `优化` "打包应用" 页面的签名方案只选 "V1" 时, 打包失败对话框说明原因 (只有 V1 签名的应用在 Android 11 及以上无法安装) 并提示改选含 V2 的方案
* `优化` 打包应用不再声明 AutoJs6 自身的页面与入口 (主页, 设置, 编辑器, 插件中心, 桌面小组件, Tasker 插件等), app.startActivity 等只能打开打包应用自己的设置页与日志页, 布局分析不再提供 "生成代码"
* `优化` 打包应用不再自带 DEX 编译器, 项目内的 jar 与 aar 在打包时预先转换为 DEX; 运行时才得到的 jar 需在 "打包应用" 页面勾选 "运行时 DEX 编译" 选项
* `优化` 打包应用不再包含只供 AutoJs6 使用的界面, 伴生包, 文件管理器, 插件中心, 打包与编译代码及相关的库, 也不再包含 Python, Lua, QuickJS, AutoJs4, Java 与 Kotlin Runtime 插件的客户端代码, 连同不再自带 DEX 编译器合计约小 17 MB; 脚本用到这些功能或库时, 报错说明它们只在 AutoJs6 中可用 (参阅 项目文档 > [打包应用中没有的 AutoJs6 页面与类](https://supermonster003.github.io/AutoJs6-Documentation/#/qa?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%ad%e6%b2%a1%e6%9c%89%e7%9a%84-autojs6-%e9%a1%b5%e9%9d%a2%e4%b8%8e%e7%b1%bb)) (参阅 项目文档 > [打包应用不包含的库](https://supermonster003.github.io/AutoJs6-Documentation/#/scriptingJava?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%8d%e5%8c%85%e5%90%ab%e7%9a%84%e5%ba%93))
* `优化` 打包应用中 camera, gallery, terminal, yolo, installer, plugins.tools, 以及 alarms, video, audio, files.batchRename 与 ai.agent 需要插件的部分不可用: 状态查询返回不可用, 其余调用抛出代码为 PACKAGED_APP_UNAVAILABLE 的错误 (alarms.system, video.record 与 audio.record 照常可用) (参阅 项目文档 > [打包应用中没有的 AutoJs6 页面与类](https://supermonster003.github.io/AutoJs6-Documentation/#/qa?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%ad%e6%b2%a1%e6%9c%89%e7%9a%84-autojs6-%e9%a1%b5%e9%9d%a2%e4%b8%8e%e7%b1%bb))
* `优化` 项目配置页去掉不起作用的 "稳定模式" 复选框, 示例代码中 "布局" 下 3 个项目的 project.json 改用规范键名 (by [X-SCI-TECH](https://github.com/X-SCI-TECH)) _[`issue #598`](https://github.com/SuperMonster003/AutoJs6/issues/598)_ _[`pr #599`](https://github.com/SuperMonster003/AutoJs6/pull/599)_
* `优化` 项目配置页增加更多可直接编辑的项 (项目类型, 运行配置, 启动页标语及默认折叠的 "打包选项"), 菜单增加 "编辑 project.json", 从编辑器返回时页面重新读取文件
* `优化` 项目配置页与打包页保存 project.json 时保留页面没有涉及的键及其原有位置, abis 中写 arm64 时识别为 arm64-v8a
* `优化` 默认脚本工作目录在已获得存储权限时自动创建, 不再显示 "目录不存在"; 未获得权限时文件管理器说明所需权限并提供 "授予权限" 按钮
* `优化` 文件管理器的 "目录访问权限" 对话框改为带图标的选项列表, 每项附用途说明与状态, 不可用的选项灰显并说明原因
* `优化` 文件管理器的路径菜单重新排布: 按钮分两排并精简文字, Android/data 等收入默认收起的 "更多", 打开对话框或设置页时菜单保持打开, 在宽屏设备上显示在路径栏末端
* `优化` 文件管理器顶部路径栏长按任意一段即可复制从根目录到该段的完整路径
* `优化` 文件管理器的 "编辑备份" 更名为 "特权编辑备份" 并说明用途 (用 Shizuku / Root 编辑前自动保存的副本), 未获得授权时该项灰显并注明原因
* `优化` 文件管理器的行内按钮调整: 点按安装包, 图片与音视频文件时显示信息, 查看与播放改用行内按钮, 图片行增加 "编辑", 项目文件夹行增加 "运行" 与 "编辑", 文件行不再显示插件图标
* `优化` 文件管理器中插件提供的动作或压缩包操作失败时, 提示改用界面语言并说明原因与处理办法, 不再显示英文的内部错误信息; 压缩包中的文件夹无法读取时可直接重新打开压缩包
* `依赖` 本地化 CircularReveal 版本 2.0.1
* `依赖` 本地化 commonmark-java 版本 0.9.0
* `依赖` 本地化 EasyWindow (for Toaster) 版本 10.3
* `依赖` 本地化 Toaster 版本 12.6
* `依赖` 附加 SLF4J API 版本 1.7.21

# v6.8.0

###### 2026/11/03 - 部分功能插件化, 谨慎升级

* `提示` 部分内置功能改由独立插件提供 (如 OCR, 条码识别, OpenCV, OpenCC, 拼音, MediaInfo, 终端及离线项目文档), 使用前需在插件中心安装并启用对应插件
* `提示` Rhino 引擎的 Promise 及部分语法行为改为与 ECMAScript 规范一致 (如 Promise 回调改为微任务执行, 为 const 变量重新赋值时抛出 TypeError), 依赖旧行为的脚本可能需要调整
* `提示` console 控件及控制台浮动窗口改为显示当前脚本日志, 全局日志可通过 globalconsole 控件或日志页面查看
* `提示` 打包应用的目标 SDK 版本由 29 调整为 37, 共享存储及本地网络访问需按系统要求授权
* `提示` 打包应用使用 images 等依赖 OpenCV 的功能时, 需在打包时勾选 OpenCV 插件
* `新增` 设置向导, 用于首次使用时依次完成权限申请及插件安装, 首次启动后主页以欢迎提示提供入口 (入口: 设置页面 > 配置 > 设置向导)
* `新增` 插件安装向导, 用于按分类勾选并批量安装官方插件, 具备 Shizuku/Root/Dhizuku 授权时可通过 3-Setup Installer 插件静默安装 (入口: 设置向导/主页插件标签页悬浮按钮菜单/插件中心 "+" 菜单)
* `新增` 权限申请向导, 用于勾选所需权限并依次申请, 内置 "标准"/"最小"/"全部" 配置并支持自定义配置 (入口: 设置向导/主页抽屉 "权限" 分组标题按钮)
* `新增` Rhino 引擎支持 class 语法, 包括字段, 静态块, 私有成员及继承 Error/Array/Map 等内建类型, 并可继承 Java 类与接口 (参阅 项目文档 > [类语法](https://supermonster003.github.io/AutoJs6-Documentation/#/classSyntax))
* `新增` Rhino 引擎支持 async/await, 包括 async 函数, async 箭头函数, async 方法, async 生成器及 for await (参阅 项目文档 > [async/await 与 continuation](https://supermonster003.github.io/AutoJs6-Documentation/#/asyncAwait))
* `新增` Node.js Runtime 及 Bun Runtime 插件, 用于运行 Node.js 及 Bun 的脚本和项目, 可调用 AutoJs6 的自动化, 图像, 界面及文件等大部分脚本能力
* `新增` Python Runtime, Lua Runtime 及 QuickJS Runtime 插件, 用于运行 Python, Lua 及 QuickJS (JavaScript) 脚本
* `新增` Java Runtime 及 Kotlin Runtime 插件, 用于编译并运行 Java/Kotlin 源码 (Java 需要 Android 7+, Kotlin 需要 Android 8+)
* `新增` TypeScript Engine 插件, 用于编译并运行 TypeScript 文件及项目, 支持类型检查及 UI 模式 TSX 布局, 定时任务, 快捷方式及日志页面也可运行 TypeScript
* `新增` ai 模块, 用于通过 AI 提供方插件 (如 3-Stone AI) 调用本地或在线大模型, 支持流式输出, 持久会话及结构化 JSON 结果 (参阅 示例代码 > ai)
* `新增` ai.agent 脚本 API, 用于启动及控制 3-Stove Agent 智能体任务 (支持计划模式及后台任务), 脚本也可登记为供智能体调用 (需要 3-Stove Agent 插件) (参阅 示例代码 > agent)
* `新增` MCP Server 插件, 用于通过 MCP 客户端访问 AutoJs6 的脚本, 文件及设备操作能力 (入口: 主页抽屉/插件中心)
* `新增` compose 模块, 用于以 Jetpack Compose 构建界面, 悬浮窗及对话框, 代码编辑器可在 3-Block Compose 可视化设计器中打开并编辑界面 (需要 3-Block Compose 插件) (参阅 示例代码 > 3-Block Compose)
* `新增` speech 模块, 用于离线语音识别, 唤醒词检测, 语音合成, 说话人识别及音频分析 (需要 3-Macaw Speech 插件) (参阅 示例代码 > 3-Macaw Speech)
* `新增` 3-Shell Terminal 插件, 用于在应用内使用终端, 脚本可通过 terminal 全局对象管理终端会话 (入口: 主页抽屉/项目工具栏/文件管理器目录菜单) (参阅 示例代码 > 终端)
* `新增` installer 模块, 用于安装, 更新及卸载应用, 支持 Shizuku/Root/Dhizuku 静默操作 (需要 3-Setup Installer 插件) (参阅 项目文档 > [安装器](https://supermonster003.github.io/AutoJs6-Documentation/#/installer))
* `新增` mail 模块, 用于邮件收发, 查询, 附件下载及新邮件监听 (需要 3-Stamp Mail 插件) (参阅 项目文档 > [邮件](https://supermonster003.github.io/AutoJs6-Documentation/#/mail))
* `新增` epub 模块, 用于读取电子书内容及打开阅读器 (需要 3-Folio EPUB 插件) (参阅 项目文档 > [电子书](https://supermonster003.github.io/AutoJs6-Documentation/#/epub))
* `新增` gallery 模块, 用于选择, 查看, 编辑及转换图片 (需要 3-Maple Image 插件) (参阅 项目文档 > [相册](https://supermonster003.github.io/AutoJs6-Documentation/#/gallery))
* `新增` imgui 全局对象, 用于以 Dear ImGui 构建悬浮窗及全屏界面 (需要 ImGui 插件)
* `新增` yolo 模块, 用于通过 YOLO 插件进行目标检测 (参阅 项目文档 > [YOLO](https://supermonster003.github.io/AutoJs6-Documentation/#/yolo))
* `新增` files.batchRename 方法, 用于按查找与替换, 正则表达式, 计数器及日期等规则批量重命名文件, 支持预览及撤销 (需要 Batch Rename 插件) (参阅 项目文档 > [文件](https://supermonster003.github.io/AutoJs6-Documentation/#/files))
* `新增` plugins.tools 模块, 用于列出并调用插件提供的工具 (需要提供工具的插件) (参阅 项目文档 > [插件](https://supermonster003.github.io/AutoJs6-Documentation/#/plugins))
* `新增` images.quantize/quantizeToFile 方法及 images.save 等方法的量化选项, 用于压缩 PNG 图像 (需要 Image Quantization 插件)
* `新增` flow 模块及 waitAsync 全局方法, 用于以链式写法编排等待与操作, 支持分支, 循环, 超时, 重试及取消 (参阅 项目文档 > [流程](https://supermonster003.github.io/AutoJs6-Documentation/#/flow))
* `新增` smartClick/scrollUntil/typeInto/launchAndWait 等自动化方法及 waitForIdle/waitForToast 等等待方法, 用于控件点击, 滚动查找, 文本输入及应用切换 (支持 Flow 链式调用)
* `新增` select 方法支持字符串选择器语法, 可组合属性, 正则表达式及布尔条件
* `新增` UiObject 及控件集合增加 isStale/waitUntilGone/toJSON/first/last/clickEach 等方法, 用于节点状态等待, 序列化及逐控件操作
* `新增` auto.findWindows/explain/dump 方法, 用于按条件获取窗口, 诊断选择器及导出节点树
* `新增` shell.spawn/shizuku.spawn 方法, 用于以进程运行命令并实时读取输出, 支持写入输入, 伪终端及结束进程 (adb 选项与 shizuku.spawn 需要 Shizuku, root 选项需要 Root 权限)
* `新增` Shell 构造器支持 { cmd, root, adb, pty, env, cwd } 选项对象, 并增加 $shell.setDefaultOptions/checkAccess 等方法 (兼容 Auto.js Pro)
* `新增` settings 模块, 用于读取, 修改及按分类导出应用设置 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (参阅 项目文档 > [设置](https://supermonster003.github.io/AutoJs6-Documentation/#/settings))
* `新增` work_manager 模块, 用于管理定时任务及广播任务 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (参阅 项目文档 > [Work Manager](https://supermonster003.github.io/AutoJs6-Documentation/#/workManager))
* `新增` power_manager 模块, 用于查询及申请忽略电池优化 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (参阅 项目文档 > [Power Manager](https://supermonster003.github.io/AutoJs6-Documentation/#/powerManager))
* `新增` memory 模块, 用于在脚本中读取 AutoJs6 的内存诊断数据, 如内存快照, 未被回收的脚本运行时及 hprof 堆转储 (参阅 项目文档 > [内存](https://supermonster003.github.io/AutoJs6-Documentation/#/memory)) _[`issue #452`](https://github.com/SuperMonster003/AutoJs6/issues/452)_
* `新增` tts 模块, 用于文本转语音 (参阅 项目文档 > [文本转语音](https://supermonster003.github.io/AutoJs6-Documentation/#/tts))
* `新增` pangu 全局对象, 用于中西文混排的间距处理及检查 (参阅 项目文档 > [文本间距](https://supermonster003.github.io/AutoJs6-Documentation/#/pangu))
* `新增` colors 模块增加 distance/blend/contrast/harmony 等方法及 colors.theme 对象, 用于颜色计算, 配色生成, OKLab/OKLCH 色彩空间转换及修改应用主题色 (参阅 示例代码 > 图像与颜色)
* `新增` images.countPointsByColor/getMeanColor 方法, 用于统计匹配颜色的像素数量及获取平均颜色
* `新增` device.getMarketName 方法及 device.pageSize 属性 (getter), 用于获取设备市场名称及系统内存页大小 _[`issue #513`](https://github.com/SuperMonster003/AutoJs6/issues/513)_
* `新增` console.setTimeVisible/setTimeFormat/setColorful/setAvoidStatusBar/setInputVisible 方法及对应的 console.build 选项参数
* `新增` runtime.loadAar/loadJarWithR8 方法, 用于动态加载 AAR 文件及借助 R8 Compiler 插件加载 JAR 文件 (后者为实验性)
* `新增` UI 布局支持工程 res 目录中的字符串, 颜色, 样式及图片等资源, 并可按夜间模式, 语言及屏幕方向等选择对应的限定符目录 (参阅 项目文档 > [用户界面](https://supermonster003.github.io/AutoJs6-Documentation/#/ui))
* `新增` 原生 Android XML 布局支持更多控件属性, ConstraintLayout/CoordinatorLayout 布局及 Material 组件 (参阅 项目文档 > [Android XML 属性](https://supermonster003.github.io/AutoJs6-Documentation/#/uiAndroidAttributes))
* `新增` ui.useAndroidLayout 方法, 用于启用 Android 原生布局控件支持
* `新增` UI 模式增加 globalconsole 控件, 用于显示全局日志; console 系列控件支持标题, 样式及输入栏设置
* `新增` UI 模式的事件监听器支持挂起协程 (如 dialogs.confirm(...).await()), 需要脚本项目启用 continuation 特性 (参阅 项目文档 > [续体](https://supermonster003.github.io/AutoJs6-Documentation/#/continuation))
* `新增` sqlite 模块的数据库回调支持 onDowngrade 方法, 用于处理数据库版本降级 (参阅 项目文档 > [SQLite](https://supermonster003.github.io/AutoJs6-Documentation/#/sqlite))
* `新增` "管理 AutoJs6 设置" 页面, 用于按分类导出/导入应用设置, 恢复默认设置及撤销上次操作, 支持凭据加密保存及自动备份 (入口: 设置页面 > 配置 > 管理 AutoJs6 设置)
* `新增` 快捷方式备份功能, 用于自动存档桌面快捷方式, 支持导出/导入及批量恢复 (入口: 设置页面 > 配置 > 快捷方式备份)
* `新增` 无障碍服务管理器, 支持服务启停, 缓存清理, 自检, 事件监视及诊断信息复制 (入口: 主页抽屉无障碍服务条目)
* `新增` 文件管理器支持文件多选及批量复制/移动/删除, 并增加路径栏, 支持快速跳转上级目录, 前进/后退及切换存储卡
* `新增` 文件管理器支持通过 Shizuku 或 Root 浏览受限目录并编辑其中的文件 (需要对应授权, 可访问范围取决于系统)
* `新增` 文件管理器脚本菜单增加 "悬浮运行" 选项, 支持通过浮动工具栏运行/停止脚本, 编辑文件及查看日志
* `新增` 文件管理器支持通过对应插件浏览压缩档案, 预览 Markdown/HTML 文件, 查看图片, 播放音视频及打开电子书
* `新增` 文件管理器支持查看 APK/APKS/XAPK/AAB 等安装包的信息及清单
* `新增` 文件管理器支持通过 Batch Rename 插件批量重命名文件与文件夹, 可预览新名称, 撤销操作及查看重命名历史 (入口: 多选工具栏/文件夹菜单/重命名对话框 "更多" 菜单)
* `新增` 文件管理器脚本菜单增加 "使用 AutoJs4 运行" 及 "使用 AutoJs4 运行并对照" 选项, 用于以 AutoJs4 引擎运行脚本并比较运行结果 (需要 AutoJs4 Runtime 插件)
* `新增` 代码编辑器支持通过 Ace Editor 插件使用 Ace 编辑器, 提供代码补全, 参数提示, 悬浮文档, 诊断及快捷键面板, 可在设置中选择编辑器引擎
* `新增` 代码编辑器支持在编辑器内预览 ui 模式脚本的布局, 点击预览中的控件可跳转到对应源码 (入口: 工具栏 "预览" 开关)
* `新增` 代码编辑器支持底部日志面板, 并支持脚本启停及堆栈帧源码跳转 (by [M17764017422](https://github.com/M17764017422)) _[`pr #502`](https://github.com/SuperMonster003/AutoJs6/pull/502)_
* `新增` 代码编辑器支持独立设置页面, 沉浸式全屏模式及文件编码转换, 并通过信息栏显示光标位置及编码
* `新增` 布局分析增加搜索栏及 "复制为选择器" 功能, 支持节点树保存与离线分析, "生成代码" 支持更多等待方式, 动作及 Flow 风格
* `新增` 主题色支持自建颜色库, 可新建, 克隆, 导入/导出颜色库并管理其中的颜色
* `新增` 智能颜色库, 可按夜间模式, 时段, 日出日落及电量等状态自动切换主题色, 内置 "跟随壁纸" 等预设
* `新增` 版本历史支持版本预览, 差异比较, 手动快照及版本固定, 回收站支持批量恢复及内容预览, 两者均可设置保留策略
* `新增` 定时任务支持按月/按年/倒计时任务及重复结束条件 _[`issue #294`](https://github.com/SuperMonster003/AutoJs6/issues/294)_ _[`issue #537`](https://github.com/SuperMonster003/AutoJs6/issues/537)_
* `新增` 项目文件夹支持创建定时任务及广播任务, 广播任务增加 "邮件到达时" 类型 (需要 3-Stamp Mail 插件)
* `新增` 主页抽屉增加 "屏幕取色" 工具 (需要 3-Color Picker 插件)
* `新增` 开发者选项增加 "内存诊断" 页面, 用于查看内存占用及已结束但未被回收的脚本, 支持导出 hprof 堆转储 (入口: 开发者选项 > 内存诊断)
* `新增` 开发者选项支持查看进程退出记录 (Android 11+), 并增加 "允许 Node.js 脚本使用 Inspector" 开关, 用于断点调试 Node.js 脚本
* `新增` 代码生成模型管理页, 支持本地导入, 按需下载, 多版本管理及官方模型更新 (入口: 设置页面 > 无障碍服务 > 代码生成模型)
* `新增` 打包应用支持 Node.js 项目及脚本, 运行时需要 Node.js Runtime 插件
* `新增` 打包应用支持在构建时编译 TypeScript 项目, 并可加密编译产物
* `新增` 打包应用配置支持显示或隐藏日志及设置启动器快捷方式 _[`issue #550`](https://github.com/SuperMonster003/AutoJs6/issues/550)_
* `新增` VSCode 插件连接支持二维码扫描, 配对确认及局域网发现 (需要 VSCode 插件 1.1.0+)
* `新增` VSCode 插件支持远程文件管理及设备脚本运行 (需要 VSCode 插件 1.1.0+)
* `新增` 客户端模式及服务端模式增加连接管理器, 客户端模式支持意外断开后自动重连
* `修复` 脚本结束后或部分页面关闭后占用的内存未被释放, 反复运行时内存占用持续增长的问题 (如使用 threads.start, 定时器, WebSocket, webview 控件或 runtime.loadDex 的脚本) _[`issue #548`](https://github.com/SuperMonster003/AutoJs6/issues/548)_
* `修复` AutoJs6 及打包应用遇到较新版本写入的数据 (如降级安装后) 时启动即崩溃, 或版本历史及回收站等数据无法打开的问题
* `修复` Android 14+ 申请屏幕捕获权限时可能因前台服务启动异常导致应用崩溃的问题 _[`issue #516`](https://github.com/SuperMonster003/AutoJs6/issues/516)_
* `修复` Android 14+ 屏幕旋转或画面静止后 images.captureScreen 方法抛出 SecurityException 异常的问题
* `修复` 多线程或跨文件重复调用 OCR 时可能反复申请屏幕捕获权限的问题 _[`issue #551`](https://github.com/SuperMonster003/AutoJs6/issues/551)_
* `修复` Paddle OCR 插件服务断开后无法恢复或未运行时无法自动唤醒的问题 _[`issue #515`](https://github.com/SuperMonster003/AutoJs6/issues/515)_ _[`issue #525`](https://github.com/SuperMonster003/AutoJs6/issues/525)_ _[`issue #517`](https://github.com/SuperMonster003/AutoJs6/issues/517)_
* `修复` 部分系统 (如 ColorOS) 上插件未运行时无法连接, 需在插件中心手动激活的问题
* `修复` 打包应用依次使用 Paddle OCR 和 Rapid OCR 时可能崩溃, 以及同时勾选多个版本的 Paddle OCR 插件时 OCR 不可用的问题
* `修复` app.isInstalled/kill 等方法无法正常使用包名参数的问题 _[`issue #495`](https://github.com/SuperMonster003/AutoJs6/issues/495)_
* `修复` dialogs.multiChoice 方法返回的多选结果被错误转换为字符串的问题 _[`issue #518`](https://github.com/SuperMonster003/AutoJs6/issues/518)_
* `修复` 循环体中的 const 声明每轮不重新赋值的问题 (如 for/while 循环体中的 `const item = list[i]` 始终为首轮的值)
* `修复` Rhino 引擎的作用域, 参数转换及部分内置方法 (如 Object.fromEntries, Object.defineProperty) 行为异常的问题 _[`Rhino #2518`](https://github.com/mozilla/rhino/issues/2518)_
* `修复` 正则表达式在 Android 7.x 上使用 Unicode 属性转义时抛出异常的问题
* `修复` runtime.loadJar 方法无法加载较高 Java 版本编译的 class 文件, 以及 Android 7.x 上 runtime.loadDex/loadJar 可能失败的问题
* `修复` 协程中的 await 遇到拒绝时不抛出错误, 恢复后再次挂起时脚本被结束, 以及 Promise 的 wait 方法在脚本线程上一直阻塞的问题
* `修复` 无 Root 权限设备调用 shell 相关方法时可能出现假死的问题
* `修复` 脚本对话框在线程结束时关闭, 或停止脚本时子线程仍在处理图像, 可能导致应用崩溃的问题
* `修复` 子线程或定时器结束后脚本偶尔无法自动结束, 以及停止带有 setInterval 定时器的脚本时偶尔报错的问题
* `修复` ui.run, threads.disposable, 阻塞式对话框及手势等方法等待其他线程结果时偶尔提前返回或一直阻塞的问题
* `修复` 控制台浮动窗口的位置与尺寸设置受调用顺序影响, 以及标题栏拖动可能失效的问题
* `修复` console.log 等方法输出对象或数组时字符串值缺少单引号包裹, 与 Auto.js 4 的格式不一致的问题
* `修复` http 请求的不安全选项可能使后续请求跳过证书校验, 以及正式版本的 HTTP 请求可能被网络安全配置意外拦截的问题
* `修复` http.getAsync 等方法返回的 Promise 在 then 回调中读取响应体时抛出 NetworkOnMainThreadException 的问题
* `修复` UI 模式 WebView 控件的文件选择器无法正常打开的问题
* `修复` UI 模式 list/grid 控件项目模板中的表达式无法访问当前项目对象而导致列表项显示空白的问题
* `修复` UI 布局中 RelativeLayout 对齐, paddingHorizontal/paddingVertical 及 scrollbars 等属性无效或导致布局加载失败, 以及 UI 脚本进入分屏时可能意外退出的问题
* `修复` 选择器的正则参数, contains 系列选择器及结果数量限制异常, 以及全局选择器方法抛出的异常无法被 try/catch 捕获的问题
* `修复` UiObject#child/parent 等方法可能无限递归, UiObject#clickBounds 方法可能意外结束脚本事件循环, 以及启用 findOnUiThread 时控件查找可能永久等待的问题
* `修复` 无障碍服务重启后选择器查询返回空结果及事件回调失效, 以及服务的状态与启停和主页抽屉开关不一致的问题
* `修复` 无障碍服务在连续执行 back 等操作时可能意外中断的问题 _[`issue #527`](https://github.com/SuperMonster003/AutoJs6/issues/527)_
* `修复` automator 全局操作首次调用时可能出现空指针异常, 以及手势纵坐标缩放错误的问题
* `修复` 通知观察器将系统通知误报为消息浮动框并遗漏通知事件的问题
* `修复` currentPackage/currentActivity 可能返回已关闭窗口 (如系统界面或桌面) 的包名及 Activity 的问题 (by [DeanTMaxim](https://github.com/DeanTMaxim)) _[`issue #570`](https://github.com/SuperMonster003/AutoJs6/issues/570)_ _[`pr #571`](https://github.com/SuperMonster003/AutoJs6/pull/571)_
* `修复` images 部分方法可能提前回收图像, 泄漏原生内存或因错误参数导致应用崩溃的问题
* `修复` images.findImage/matchTemplate/matchFeatures 的匹配结果, 坐标精度及排序异常, 以及 images.invert/clip 等方法的处理结果错误
* `修复` colors.isSimilar/images.detectColor 的 hs 算法结果错误, 以及 colors.rgb/rgba 无法正确处理小数或百分比分量的问题
* `修复` 通过外部 URI, 后台或 Tasker 运行脚本时丢失原始路径, 扩展名或无法运行的问题 _[`issue #545`](https://github.com/SuperMonster003/AutoJs6/issues/545)_ _[`issue #501`](https://github.com/SuperMonster003/AutoJs6/issues/501)_
* `修复` 缺少 /sdcard 链接的设备 (如 Fire OS) 上通过意图以 /sdcard 路径启动脚本时找不到文件的问题 (by [djbclark](https://github.com/djbclark)) _[`pr #558`](https://github.com/SuperMonster003/AutoJs6/pull/558)_
* `修复` auto 文件通过文件管理器, 定时任务或外部意图运行时被当作 JavaScript 脚本执行的问题
* `修复` 脚本项目未按 project.json 指定入口运行, 以及带 BOM 的脚本未按实际编码读取的问题
* `修复` 外部 URI 导入可能因文件名处理不当写入目标目录之外或覆盖同名文件的问题
* `修复` 文件管理器将读取失败显示为空目录, 返回页面时闪动或重置滚动位置, 以及条目持续显示灰色背景的问题
* `修复` 版本历史及回收站恢复时可能丢失原有内容, 文件移动后版本历史未跟随, 以及多用户环境下无法访问的问题
* `修复` 代码编辑器在页面重建后可能丢失光标, 选区或未保存内容, 以及软键盘遮挡内容区域的问题
* `修复` 主页抽屉在窄屏下控件裁切, 以及主页关闭或多指触摸时可能导致应用崩溃的问题
* `修复` 主页抽屉 "前台时保持屏幕常亮" 的已存设置值无效时可能导致主页崩溃的问题 (by [djbclark](https://github.com/djbclark)) _[`pr #557`](https://github.com/SuperMonster003/AutoJs6/pull/557)_
* `修复` 浮动按钮菜单显示的最近应用包名及 Activity 信息异常 _[`issue #529`](https://github.com/SuperMonster003/AutoJs6/issues/529)_
* `修复` 浮动按钮 "运行脚本" 对话框最小化后可能无法还原的问题 (试修) _[`issue #500`](https://github.com/SuperMonster003/AutoJs6/issues/500)_
* `修复` 插件中心刷新时可能丢失已安装插件, 显示空白列表或安装错误变体 (如 x86 设备误选 x86_64 安装包) 的问题
* `修复` 插件授权或暂时无法连接后无法完成启用, 以及关闭 Offline Docs 插件后无法再次启用的问题
* `修复` AutoJs6 更新后首次使用 Shizuku 相关功能时报告无法使用 Shizuku 服务的问题
* `修复` AutoJs6 被强制停止后, 经 Shizuku 启动的命令 (如音量键监听) 仍在后台运行并逐次累积的问题 _[`issue #474`](https://github.com/SuperMonster003/AutoJs6/issues/474)_
* `修复` 仅具备 Shizuku 权限时 RootAutomator 创建失败, 以及录制脚本结束后输入事件监听进程未退出的问题
* `修复` 设置页面 "使用 '音量加' 键控制脚本运行" 开关开启后需重启应用才能生效的问题
* `修复` APK 打包取消时误报构建失败, 以及签名证书校验和 Android 9-11 签名识别异常的问题
* `修复` 打包应用缺少运行时组件时 shell 原生库可能缺失导致崩溃, 以及打包的 UI 脚本启动时偶发空白页面后退出的问题
* `修复` 后台安装 APK 时无法继续确认安装的问题
* `修复` VSCode 插件保存项目时已删除文件仍残留在设备中的问题 _[`vscode-ext issue #29`](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension/issues/29)_
* `修复` VSCode 插件接收项目归档时可能因日志处理导致内存不足的问题 _[`issue #523`](https://github.com/SuperMonster003/AutoJs6/issues/523)_
* `修复` VSCode 插件的失效连接阻塞日志发送, 导致新连接无法接收日志的问题 _[`issue #385`](https://github.com/SuperMonster003/AutoJs6/issues/385)_
* `修复` 检查更新时未按设备 ABI 优先级选择安装包的问题
* `修复` 屏幕坐标换算 (cXy/cYx/setScaleBases) 异常, 以及自然方向为横屏的设备上 device.width/height 宽高互换的问题
* `修复` device.keepAwake/keepScreenOn/keepScreenDim 未指定超时时唤醒锁在脚本结束后仍未释放的问题
* `修复` IntelliJ IDEA/Gradle 构建项目时模块依赖, SDK 及打包模板路径解析异常的问题
* `优化` 延迟初始化非关键组件以提升应用启动速度
* `优化` 应用启动时不再自动弹出权限申请对话框, 缺少所有文件管理权限时改为在主页显示可直接授权的提醒
* `优化` 应用及打包应用适配 Android 17 及 16 KB 内存页设备
* `优化` 精简安装包内的依赖, 语言资源及图像资源以缩减文件体积
* `优化` 完善界面, 异常消息及引擎错误消息的多语言显示
* `优化` 检查更新通过 GitHub REST API 获取版本与安装包信息
* `优化` 应用内置简体中文及英文发行历史, 其他语言支持在线获取与缓存
* `优化` 插件化离线项目文档 (Offline Docs 插件), 支持独立安装及更新
* `优化` 插件化打包模板 (APK Builder Template 插件), 打包时校验模板兼容性
* `优化` 插件化 ML Kit OCR/ML Kit Barcode/Rapid OCR/OpenCV/Image Quantization 相关功能
* `优化` 插件化 OpenCC/Pinyin/Pinyin4j/MediaInfo 相关功能
* `优化` APK 安装改由 3-Setup Installer 插件提供安装对话框, 插件不可用时使用系统安装器, APKS/XAPK 等分包容器需要该插件才能安装
* `优化` 插件中心完善在线安装与更新, 变体选择, 排序, 插件设置及发行历史显示, 并提升列表加载及刷新的流畅度
* `优化` 官方插件安装后默认启用, 主题色, 夜间模式及语言跟随 AutoJs6 设置
* `优化` 插件中心临时置顶新安装的插件并标出 "新安装" 或 "启用失败"
* `优化` 主页插件标签页浮动按钮菜单优先显示安装向导及插件库, 长按浮动按钮可进入插件中心
* `优化` Rhino 引擎同步上游, 支持 new.target 及 Uint8Array 的 Base64/Hex 转换等新特性, 并提升脚本启动效率及兼容性
* `优化` Rhino 引擎的解构, 展开, 可选链, Proxy/Reflect, BigInt 及块级函数声明等行为与 ECMAScript 规范一致
* `优化` 全局 Promise 统一为 Rhino 内建实现, 增加 Promise.any/withResolvers/try 方法, 未处理的拒绝在控制台输出错误
* `优化` 移除内置的 com.stardust 兼容类副本, 以 com.stardust 前缀引用的类名改为映射到 AutoJs6 的同名实现 (参阅 项目文档 > [AutoJs4 运行时](https://supermonster003.github.io/AutoJs6-Documentation/#/autojs4Runtime))
* `优化` 文件日志改用内置实现, 保留已文档化的配置选项及常用 PatternLayout 格式, 其他 Log4j API 不再提供
* `优化` ocr 模块默认按 ML Kit/Paddle/Rapid 顺序自动选择已安装的引擎, Paddle 引擎支持按语种 (profile) 选择插件及 useCls 文字方向分类选项参数
* `优化` pinyin/pinyin4j/opencc 模块支持自定义读音词典, 多种罗马字方案, 批量转换及链式转换
* `优化` images.matchTemplate/matchFeatures 等方法支持更多参数, 多点找色, 模板匹配及特征匹配提升执行效率与结果准确性
* `优化` images.captureScreen 方法在画面静止时及时刷新取帧, images.requestScreenCapture 方法只申请共享整个屏幕, 避免 Android 14+ 选择单个应用后截图与坐标不对应
* `优化` runtime.loadJar 方法支持借助 DEX Compiler 插件加载 JAR 文件 (实验性, 默认关闭)
* `优化` KeyCode 方法提升参数兼容性并支持使用 Shizuku 权限发送键码指令 _[`issue #492`](https://github.com/SuperMonster003/AutoJs6/issues/492)_
* `优化` shell 函数支持 adb 选项, 用于经 Shizuku 执行命令 (兼容 Auto.js Pro)
* `优化` 无障碍服务支持使用 Shizuku 自动启用
* `优化` device.getAndroidId 方法支持 useSystemId 参数, 用于在 Android 8.0+ 上通过 Shizuku/Root 获取系统值
* `优化` 恢复 console.rawInput/input 方法, 支持通过控制台输入栏读取文本或求值表达式
* `优化` 控制台浮动窗口增加统一操作菜单, 支持调整大小及配置时间, 着色, 字号与透明度
* `优化` media.playMusic 方法支持前台播放, 音频焦点及通知栏控制
* `优化` 原生 Android XML 布局中无法设置的属性改为跳过并在控制台警告, 不再导致整个布局加载失败
* `优化` 代码编辑器统一主题配色及菜单布局, 提升打开文件时的显示速度, 运行脚本后运行按钮切换为停止按钮
* `优化` 文件管理器统一文件预览及插件操作入口, 列表刷新时保留滚动位置
* `优化` 版本历史避免重复快照, 回收站恢复到新路径时同步迁移版本历史
* `优化` 布局分析层次视图支持属性摘要, 父级高亮及逐级选择父控件
* `优化` 主页抽屉的 "连接到计算机" 分组更名为 "远程连接"
* `优化` 浮动按钮及相关窗口跟随应用语言与夜间模式
* `优化` 默认颜色库的亮色与暗色窗口背景合并为 "背景色" 一项, 可选择自动跟随或自动反色, 升级前的选择保持不变
* `优化` VSCode 插件连接增加心跳检测及数据长度校验 _[`issue #333`](https://github.com/SuperMonster003/AutoJs6/issues/333)_ _[`issue #523`](https://github.com/SuperMonster003/AutoJs6/issues/523)_
* `优化` VSCode 插件保存文件时支持按相对目录结构保存到工作目录 _[`vscode-ext issue #37`](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension/issues/37)_
* `优化` 示例代码增加 3-Block Compose, 语音, 自动化流程, 控制台交互及电子书操作示例
* `优化` Gradle 构建支持动态匹配 Kotlin/KSP/AGP/R8 兼容版本, 平台兼容数据迁移至 AutoJs6-Gradle-Platform-Versions 项目
* `依赖` 模块化 Android AXML
* `依赖` 模块化 Android ARSC Editor
* `依赖` 模块化 APK Signer
* `依赖` 模块化 APK Verifier
* `依赖` 模块化 ARSCLib 版本 1.3.8
* `依赖` 模块化 Image Quantization 版本 2.17.0
* `依赖` 模块化 OpenCV 版本 4.8.0
* `依赖` 附加 juniversalchardet 版本 2.0.4
* `依赖` 附加 AndroidX AsyncLayoutInflater 版本 1.1.0
* `依赖` 附加 AndroidX Test Ext JUnit 版本 1.3.0
* `依赖` 附加 ZXing Android Embedded 版本 4.3.0
* `依赖` 附加 Android Hidden API Bypass 版本 6.1
* `依赖` 附加 NDK 版本 28.2.13676358 及 CMake 版本 3.22.1
* `依赖` 替换 Desugar JDK Libs 版本 2.1.5 为 Desugar JDK Libs NIO 版本 2.1.5
* `依赖` 升级 Android SDK 版本 36 -> 37
* `依赖` 升级 Gradle 9 版本 9.4.0 -> 9.7.1
* `依赖` 升级 AndroidX Lifecycle 版本 2.6.2 -> 2.9.4
* `依赖` 升级 AndroidX SavedState 版本 1.2.1 -> 1.3.2
* `依赖` 升级 AndroidX Emoji2 版本 1.3.0 -> 1.4.0
* `依赖` 升级 AndroidX Window 版本 1.0.0 -> 1.5.0
* `依赖` 升级 Rhino 版本 2.0.0-SNAPSHOT (上游快照 2025/12/22 -> 2026/10/31)
* `依赖` 移除 Android Annotations 版本 4.8.0
* `依赖` 移除 Android dx 版本 1.14
* `依赖` 移除 AndroidX AppCompat (Legacy) 版本 1.0.2
* `依赖` 移除 AndroidX MultiDex 版本 2.0.1
* `依赖` 移除 Apache Commons Lang3 版本 3.18.0
* `依赖` 移除 APK Parser 本地模块
* `依赖` 移除 Commons IO 版本 2.8.0
* `依赖` 移除 Flexmark Java HTML to Markdown 版本 0.64.8
* `依赖` 移除 GitHub API 版本 1.306
* `依赖` 移除 Glide KSP 版本 5.0.5
* `依赖` 移除 ICU4J 版本 77.1
* `依赖` 移除 Jackson DataBind 版本 2.13.4.2
* `依赖` 移除 Jaredrummler Android Device Names 版本 2.1.1
* `依赖` 移除 JavaMail for Android 本地库
* `依赖` 移除 JCIP Annotations 版本 1.0
* `依赖` 移除 Jieba Analysis 版本 1.0.3-SNAPSHOT (modified)
* `依赖` 移除 JUnit Jupiter 版本 5.13.4
* `依赖` 移除 Log4j 版本 1.2.17
* `依赖` 移除 Android Logging Log4j 版本 1.0.3
* `依赖` 移除 MLKit Barcode Scanning 版本 17.3.0
* `依赖` 移除 MLKit Text Recognition Chinese 版本 16.0.1
* `依赖` 移除 OpenCC 版本 1.2.2
* `依赖` 移除 Pinyin4j 版本 2.5.1
* `依赖` 移除 Rapid OCR 本地库
* `依赖` 移除 Retrofit2 Converter Gson 版本 3.0.0
* `依赖` 移除 Retrofit2 Kotlin Coroutines Adapter 版本 0.9.2
* `依赖` 移除 Spongy Castle Prov 版本 1.58.0.0
* `依赖` 移除 Tiny Sign 版本 0.9

# v6.7.0

###### 2026/03/14

* `新增` 插件中心功能, 支持插件的安装/卸载/更新等操作 (入口: 主页抽屉按钮/主页标签页)
* `新增` 设置页面启动器快捷方式增加 "插件" 选项, 用于通过快捷方式跳转到插件中心页面
* `新增` 版本历史功能, 支持查看/恢复可编辑文件的历史版本 (入口: 主页抽屉按钮/文件管理器菜单/代码编辑器菜单)
* `新增` 代码编辑器增加 "多功能键盘" > "符号设置" 菜单项, 支持符号编辑及按配置级别创建/导入/导出符号
* `新增` 回收站功能, 支持查看/恢复已删除的文件/文件夹 (入口: 主页抽屉按钮)
* `新增` Paddle OCR (PP-OCRv5) 插件, 用于光学字符识别
* `新增` cvt 模块, 用于数据单位转换 (参阅 项目文档 > [单位转换](https://supermonster003.github.io/AutoJs6-Documentation/#/cvt))
* `新增` cvt.bytes 方法, 用于字节数据单位转换 (参阅 项目文档 > [单位转换](https://supermonster003.github.io/AutoJs6-Documentation/#/cvt))
* `新增` fmt 模块, 用于数据格式化 (参阅 项目文档 > [格式化](https://supermonster003.github.io/AutoJs6-Documentation/#/fmt))
* `新增` fmt.bytes 方法, 用于字节数据格式化 (参阅 项目文档 > [格式化](https://supermonster003.github.io/AutoJs6-Documentation/#/fmt))
* `新增` zip 模块, 用于文件压缩与解压缩操作 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (参阅 项目文档 > [Zip](https://supermonster003.github.io/AutoJs6-Documentation/#/zip))
* `新增` mediainfo 模块, 用于查看媒体文件的详细信息 (参阅 项目文档 > [媒体信息](https://supermonster003.github.io/AutoJs6-Documentation/#/mediainfo))
* `新增` s13n.bytes 方法, 用于标准化字节数据 (参阅 项目文档 > [标准化](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `新增` app.isDualInstalled 方法, 用于检测双开应用是否已安装 (需要 Shizuku 或 Root 权限) _[`issue #450`](https://github.com/SuperMonster003/AutoJs6/issues/450)_
* `新增` device.getSharedDeviceId 方法, 用于跨应用获取统一共享设备 ID _[`issue #455`](https://github.com/SuperMonster003/AutoJs6/issues/455)_
* `新增` device.setPointerLocation 等 Toggleable 系列方法, 用于设置或获取指针位置系统设置项 _[`issue #381`](https://github.com/SuperMonster003/AutoJs6/issues/381)_
* `新增` dialogs.build 方法支持 textAllCaps/(positive/negative/neutral)TextAllCaps 选项参数, 用于控制按钮文本是否全部大写
* `新增` images.loadAsync 方法, 用于异步获取网络图像资源 _[`issue #327`](https://github.com/SuperMonster003/AutoJs6/issues/327)_
* `新增` ui.getNavigationBarHeight 方法/navigationBarHeight 属性 (getter), 用于获取导航栏高度 _[`issue #456`](https://github.com/SuperMonster003/AutoJs6/issues/456)_
* `新增` ui.getVisible(Status/Navigation)BarHeight 方法/visible(Status/Navigation)BarHeight 属性 (getter), 用于获取状态栏或导航栏的可见高度 _[`issue #456`](https://github.com/SuperMonster003/AutoJs6/issues/456)_
* `新增` http.put/del(ete)/head 方法, 用于发送不同类型的 HTTP 请求
* `新增` http.getAsync/postAsync/requestAsync 等方法, 用于异步发送网络请求 _[`issue #423`](https://github.com/SuperMonster003/AutoJs6/issues/423)_
* `新增` http 模块请求相关方法获取的 body 对象增加 stream/saveToFile/close 等方法 _[`issue #452`](https://github.com/SuperMonster003/AutoJs6/issues/452)_
* `新增` http 模块请求相关方法支持缓存控制选项参数 (cacheBody/bodyCacheThresholdBytes)
* `新增` http 模块请求相关方法支持不安全选项参数 (isInsecure/insecure), 用于忽略证书相关异常 _[`issue #417`](https://github.com/SuperMonster003/AutoJs6/issues/417)_
* `新增` http 模块请求相关方法支持 options.client 选项, 用于配置 OkHttpClient.Builder (如 followRedirects 等) _[`issue #454`](https://github.com/SuperMonster003/AutoJs6/issues/454)_
* `新增` auto.state 属性 (getter) 及 shizuku.state 属性 (getter), 用于获取无障碍服务状态及 Shizuku 服务状态
* `新增` UiObject#isShifted 方法, 用于检测控件位置变化 _[`issue #469`](https://github.com/SuperMonster003/AutoJs6/issues/469)_
* `新增` UiObject#snapshot 方法, 用于捕获控件当前状态 _[`issue #469`](https://github.com/SuperMonster003/AutoJs6/issues/469)_
* `新增` 等价系列选择器 (UiSelector#id/text/...) 及包含系列选择器 (UiSelector#xxxContains) 支持正则表达式参数
* `新增` 选择器的正则表达式参数支持使用标志 (i, m, s, u)
* `新增` runtime.(set/is)JavaPrimitiveWrap 方法, 用于设置或获取 Java 原始类型包装策略 _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `新增` autojs.restart/exit 方法, 用于重启或退出 AutoJs6, 并支持重启后运行指定脚本 _[`issue #460`](https://github.com/SuperMonster003/AutoJs6/issues/460)_
* `新增` engines.myEngine().getStartTime() 方法, 用于获取脚本引擎启动时间戳 _[`issue #449`](https://github.com/SuperMonster003/AutoJs6/issues/449)_
* `新增` crash 全局方法, 用于测试崩溃报告页面
* `新增` structuredClone 全局方法, 用于深拷贝 JavaScript 对象 (参阅 [MDN](https://developer.mozilla.org/zh-CN/docs/Web/API/Window/structuredClone))
* `新增` 正则表达式支持后瞻断言语法 _[`issue #464`](https://github.com/SuperMonster003/AutoJs6/issues/464)_
* `新增` 文件管理器增加 "移动到" 及 "复制到" 菜单项, 支持操作中止及进度状态显示
* `新增` 主页抽屉增加 "指针位置" 工具
* `新增` 主页抽屉增加 "所有文件管理权限" 开关
* `新增` 主页抽屉增加 "后台弹出界面" 开关 (针对小米/Vivo 设备)
* `新增` 设置页面增加 "Java 原始类型包装" 设置选项 _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `新增` 设置页面增加 "定时任务调度引擎" 设置选项, 支持 AlarmManager/WorkManager/JobScheduler _[`issue #457`](https://github.com/SuperMonster003/AutoJs6/issues/457)_ _[`issue #434`](https://github.com/SuperMonster003/AutoJs6/issues/434)_ _[`issue #449`](https://github.com/SuperMonster003/AutoJs6/issues/449)_ _[`issue #388`](https://github.com/SuperMonster003/AutoJs6/issues/388)_ _[`issue #378`](https://github.com/SuperMonster003/AutoJs6/issues/378)_ _[`issue #163`](https://github.com/SuperMonster003/AutoJs6/issues/163)_ _[`issue #53`](https://github.com/SuperMonster003/AutoJs6/issues/53)_ _[`issue #21`](https://github.com/SuperMonster003/AutoJs6/issues/21)_
* `新增` 设置页面增加 "应用启动器图标" 设置选项, 支持自适应图标/透明背景图标 _[`issue #405`](https://github.com/SuperMonster003/AutoJs6/issues/405)_
* `新增` 设置页面增加 "重启策略" 设置选项, 用于配置主页抽屉重启按钮是否使用快速重启
* `新增` 设置页面增加 "屏幕捕获权限申请延迟" 设置选项, 用于避免权限申请窗口遮挡屏幕
* `新增` 打包应用支持开机自启动并在配置页面增加开关配置
* `新增` 打包应用支持应用快捷方式 (日志页面/设置页面)
* `新增` 打包应用配置页面增加撤销/重做/保存按钮
* `新增` 打包应用配置页面支持配置的创建/修改/删除/导入/导出 _[`issue #483`](https://github.com/SuperMonster003/AutoJs6/issues/483)_
* `新增` Scrapers 工具 (run-scrapers.mjs), 用于自动更新 Gradle 构建数据及 README 通用数据与模板
* `新增` Gradle Wrapper 切换工具 (gradle-wrapper-switcher), 用于切换本地 Gradle 主版本 (如 Gradle 8.x 与 Gradle 9.x)
* `修复` notice 方法参数数量及类型限制错误 _[`issue #462`](https://github.com/SuperMonster003/AutoJs6/issues/462)_
* `修复` ui.R 属性 (getter) 无法正常使用的问题
* `修复` ui.post 方法回调参数中产生异常时可能静默失败的问题
* `修复` isJavaClass/isJavaPackage 等全局方法无效的问题
* `修复` timers.keepAlive 方法 timeout 参数功能无效的问题
* `修复` floaty.window/rawWindow 方法无法接受字符串参数的问题 _[`issue #467`](https://github.com/SuperMonster003/AutoJs6/issues/467)_
* `修复` floaty.rawWindow 因传入错误的上下文导致部分控件显示异常的问题
* `修复` util.isString 方法无效的问题
* `修复` util.class[Name]/getClass[Name] 可能返回错误结果的问题
* `修复` util.java.array 无法正常使用 Boolean 等类型参数的问题
* `修复` threads.disposable() 返回的对象在存取数据时可能被意外装箱的问题 _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `修复` console.build 方法多次调用时, 日志浮动窗口样式选项未能正常重置的问题
* `修复` console.build 方法的 (title/content)BackgroundColor 选项导致透明度或着色选项被覆盖的问题 _[`issue #458`](https://github.com/SuperMonster003/AutoJs6/issues/458)_
* `修复` 服务端模式连接时, 旋转屏幕及切换语言等触发 Activity 重建的操作导致 VSCode 控制台无法输出日志的问题 _[`issue #385`](https://github.com/SuperMonster003/AutoJs6/issues/385)_
* `修复` console/toast 等方法显示 Java Double 时可能丢失末尾零的问题
* `修复` 无法使用 console/toast 等方法显示 BigInt 数据类型的问题
* `修复` toast 方法因持有 Toast 实例强引用而可能导致内存泄漏的问题
* `修复` 部分全局对象可能丢失 JavaScript 原型属性及方法的问题
* `修复` 使用 XML 语法将 JavaScript 表达式作为属性值时, this 对象可能出现指向错误的问题
* `修复` dialogs.build 方法 linkify 选项参数功能失效的问题
* `修复` dialogs.build 方法可能破坏对象参数原有数据的问题
* `修复` canvas 元素控件 setMaxFps 方法内部帧率计算错误
* `修复` images.concat 方法纵向拼接时宽度值计算错误
* `修复` images.requestScreenCapture 方法调用时用户取消授权可能导致应用崩溃的问题
* `修复` images.captureScreen 方法获取的截图可能存在方向错误或黑边填充的问题 _[`issue #337`](https://github.com/SuperMonster003/AutoJs6/issues/337)_
* `修复` images 部分方法使用区域参数时 1 被误解析为百分比的问题
* `修复` images 部分相关方法出现异常时 oneShot 标记功能失效的问题 _[`issue #372`](https://github.com/SuperMonster003/AutoJs6/issues/372)_
* `修复` images 部分相关方法可能引发内存泄漏的问题 _[`issue #372`](https://github.com/SuperMonster003/AutoJs6/issues/372)_
* `修复` images.save 及 ImageWrapper#saveTo 方法传入路径不存在时无法正常写入文件的问题
* `修复` ImageWrapper#recycle 方法回收图像资源功能失效的问题
* `修复` ocr 部分重载方法可能无法正常使用的问题
* `修复` ocr.detect 方法获得的结果可能与 ocr.mode 不匹配的问题 _[`issue #468`](https://github.com/SuperMonster003/AutoJs6/issues/468)_
* `修复` 部分设备无法正常初始化 ML Kit OCR 的问题 (试修) _[`issue #8`](https://github.com/SuperMonster003/AutoJs6/issues/8#issuecomment-3117061768)_
* `修复` auto.registerEvent 注册的无障碍服务事件会被其他脚本误清理的问题 _[`issue #466`](https://github.com/SuperMonster003/AutoJs6/issues/466)_ _[`issue #343`](https://github.com/SuperMonster003/AutoJs6/issues/343#issuecomment-3263953918)_
* `修复` Android 10 UiObject#child 方法可能出现 ArrayIndexOutOfBoundsException 异常的问题 _[`issue #416`](https://github.com/SuperMonster003/AutoJs6/issues/416)_
* `修复` 内置模块方法调用时 Rhino 上下文可能不一致的问题
* `修复` 脚本创建大量浮动窗口后, 脚本退出时可能出现窗口残留的问题
* `修复` 运行项目时 project.json 配置参数可能无法正常解析的问题
* `修复` 项目打包时 project.json 的 excludedDirs 配置参数将导致配置文件解析失败的问题 _[`issue #428`](https://github.com/SuperMonster003/AutoJs6/issues/428)_
* `修复` 打包应用无法正常使用 Paddle OCR 与 Rapid OCR 功能的问题
* `修复` 打包应用配置文件 project.json 中的 key 值可能被意外修改的问题
* `修复` 打包应用配置页面滑动 "需要的权限" 列表时可能出现复选框图标闪烁的问题
* `修复` Android 7.x 可能无法正常使用打包功能的问题
* `修复` 脚本项目配置文件保存时原始键名可能会被修改的问题
* `修复` 脚本项目配置文件中构建版本号或构建时间出现较大数字时可能导致应用崩溃的问题
* `修复` 频繁获取或重建 ImageReader 时可能因缓冲区暂无可用帧导致应用崩溃的问题
* `修复` 输入事件观察器 InputEventObserver 可能导致应用启动时明显卡顿的问题
* `修复` Shizuku 用户服务进程未能正常结束导致进程堆积的问题 _[`issue #474`](https://github.com/SuperMonster003/AutoJs6/issues/474)_
* `修复` 发行历史页面部分系统因字体差别导致统计数据显示不完整的问题
* `修复` 部分设备无法正常触发文件管理器功能按钮点击事件的问题 (试修) _[`issue #465`](https://github.com/SuperMonster003/AutoJs6/issues/465)_
* `修复` 文件管理器搜索结果展示后点击返回按钮或切换标签页面时可能导致应用崩溃的问题
* `修复` 文件管理器删除项目文件夹后 UI 未能自动刷新的问题
* `修复` 部分设备代码编辑器空行显示方框字符的问题 (试修)
* `修复` 代码编辑器软键盘可能遮挡文本内容的问题
* `修复` 代码编辑器在只读模式下依然可以编辑代码内容的问题
* `修复` 代码编辑器在只读模式下点击标题区域及部分菜单项导致应用崩溃的问题
* `修复` 代码编辑器加载大文件可能导致应用崩溃的问题 (试修)
* `修复` 代码编辑器自动打开新建文件时功能按钮状态初始化异常
* `修复` 代码编辑器编辑文件时置于后台可能导致应用崩溃的问题
* `修复` Android 15+ 代码编辑器点击 fx 按钮无法显示模块函数快捷面板的问题 (试修)
* `修复` ErrorDialogActivity 可能无法正常启动或短时间自动消失的问题 _[`issue #479`](https://github.com/SuperMonster003/AutoJs6/issues/479)_ _[`issue #471`](https://github.com/SuperMonster003/AutoJs6/issues/471)_ _[`issue #414`](https://github.com/SuperMonster003/AutoJs6/issues/414)_ _[`issue #340`](https://github.com/SuperMonster003/AutoJs6/issues/340#issuecomment-2973485826)_
* `修复` Canvas 构造函数可接受的参数类型错误 _[`issue #402`](https://github.com/SuperMonster003/AutoJs6/issues/402)_
* `修复` 崩溃报告页面复制详细信息功能失效的问题
* `修复` Android 16+ 自定义返回逻辑失效导致返回功能异常的问题
* `修复` 任务面板列表项频繁变动时可能导致应用崩溃的问题
* `修复` 使用 "三按钮" 手势导航时导航栏前景色可能与夜间模式关联异常的问题
* `修复` APK 文件类型信息对话框可能无法获取应用名称及 SDK 信息的问题
* `修复` 客户端模式连接后, 短时间断开连接并再次连接时, 出现握手超时且难以再次建立连接的问题
* `修复` 客户端模式连接时, 旋转屏幕及切换语言等触发 Activity 重建的操作导致 AutoJs6 总是重建连接的问题
* `修复` 连接 VSCode 插件时, 多种方式同时连接可能导致日志打印数量成倍增加的问题
* `修复` 布局分析页面生成代码时对于集合控件可能生成失败的问题 (试修) _[`issue #328`](https://github.com/SuperMonster003/AutoJs6/issues/328)_
* `修复` 设置页面 "使用 '音量减' 键控制录制" 开关功能失效的问题 _[`issue #480`](https://github.com/SuperMonster003/AutoJs6/issues/480)_
* `修复` 小米设备 "显示在其他应用上层" 开关可能跳转到错误设置页面的问题
* `修复` 录制脚本生成的代码文件可能出现坐标数值与屏幕实际像素值不匹配的问题 _[`issue #480`](https://github.com/SuperMonster003/AutoJs6/issues/480)_
* `修复` 录制脚本生成的代码文件首个行为 (如点击或滑动等) 总是被忽略的问题
* `修复` 浮动按钮 "运行脚本" 对话框后台操作文件时可能导致应用崩溃的问题
* `修复` 主页活动页面生命周期结束后重新进入主页时, 浮动按钮状态可能被重置的问题
* `修复` 检查更新中止下载过程后, 网络数据包依然持续后台获取的问题 (试修)
* `修复` 构建工具启用 isCleanup[Paddle/Rapid]Ocr 配置选项时无法正常完成 Rebuild Project 任务的问题
* `优化` 插件化 Paddle OCR (PP-OCRv3) 相关功能 _[`issue #334`](https://github.com/SuperMonster003/AutoJs6/issues/334)_ _[`issue #331`](https://github.com/SuperMonster003/AutoJs6/issues/331)_ _[`issue #325`](https://github.com/SuperMonster003/AutoJs6/issues/325)_
* `优化` runtime.loadJar 方法增强兼容性 (by [LYS86](https://github.com/LYS86)) _[`pr #475`](https://github.com/SuperMonster003/AutoJs6/pull/475)_
* `优化` ui.getStatusBarHeight 方法/statusBarHeight 属性 (getter) 增强一定程度的兼容性
* `优化` console.log 等方法打印全局对象 (images, app, ocr 等) 时支持显示详细信息
* `优化` 控制台相关方法打印巨型数据时根据上限适当省略部分内容以降低打印耗时
* `优化` 控制台浮动窗口倒计时起始值由 6 秒增加到 9 秒
* `优化` 控制台浮动窗口内部实现进行无锁化及队列化处理以提升其参数设置效率与成功率
* `优化` 控制台浮动窗口背景色彩行为相关 API (透明度/着色/基色) 更符合安卓设计规范 _[`issue #458`](https://github.com/SuperMonster003/AutoJs6/issues/458)_
* `优化` dialogs.build 方法支持使用 MaterialDialog.Builder 原生选项参数
* `优化` dialogs.build 方法 animation/linkify 选项参数支持字符串宽松匹配
* `优化` device.rotation/orientation/width/height 属性获取屏幕方向及宽高数据的稳定性与一致性
* `优化` app.launchDual/startDualActivity 等方法提升执行效率并增强兼容性
* `优化` android.graphics.Paint#setColor 支持正常解析 ColorInt/ColorHex/ColorName 等颜色参数
* `优化` 内置模块相关方法实参类型的异常消息增加类型摘要信息
* `优化` 内置模块 (dayjs/cheerio/i18n) 改用全局懒加载以替代脚本执行模式
* `优化` 文件管理器浮动按钮展开后点击菜单项时优化菜单收起时机
* `优化` 文件管理器/任务面板支持显示文件/任务数量统计信息
* `优化` 代码编辑器保存文件失败时自动存为草稿并支持另存为新文件
* `优化` 代码编辑器加载大文件时提升一定程度的流畅度
* `优化` 代码编辑器 "查找/替换" 支持状态持久化及实时显示搜索计数信息
* `优化` 代码编辑器提示保存时确保保存成功后再退出编辑器以降低保存失败率
* `优化` 代码编辑器保存按钮的状态更符合用户主观逻辑
* `优化` 代码编辑器支持 "-", "=", "(", "[", "{", "<" 等按键长按功能
* `优化` 打包应用打包过程对话框增加 "中止" 按钮
* `优化` 打包应用打包过程对话框的显示方式并增加耗时统计
* `优化` 打包应用使用新配置安装时将覆盖旧应用的相关配置
* `优化` 打包应用配置页面默认勾选必要权限 (WAKE_LOCK/INTERNET/WRITE_EXTERNAL_STORAGE/...) _[`issue #397`](https://github.com/SuperMonster003/AutoJs6/issues/397)_
* `优化` 打包应用配置页面支持更多选项的读取及配置 (启动时显示日志/启动时显示启动页/启动页标语文本/...)
* `优化` 打包应用设置页面增加前台服务开关 _[`issue #406`](https://github.com/SuperMonster003/AutoJs6/issues/406)_
* `优化` 脚本项目配置文件保存时增加键名冲突检测机制防止键名歧义
* `优化` 崩溃报告页面支持双指缩放调整字体大小并添加常用功能按钮
* `优化` 应用启动器图标支持自适应图标特性 _[`issue #405`](https://github.com/SuperMonster003/AutoJs6/issues/405)_
* `优化` Rhino 引擎在泛型签名解析失败时回退为原始反射类型以增强低版本安卓系统的反射方法可用性
* `优化` 主页抽屉开关类条目添加分隔线, 支持点击标题文字区域显示详情对话框并按需支持快捷跳转系统设置
* `优化` 启动或重启 AutoJs6 时支持点击主页抽屉 "客户端模式" 标题文字区域中止正在尝试建立的连接
* `优化` 客户端模式连接时支持使用 IPv6 地址及域名地址建立连接
* `优化` 客户端模式连接时支持特殊用途 IPv4 地址 (回环/广播/多播/保留/...) 检测提示
* `优化` 客户端模式连接时支持连接状态显示及管理 (修正地址/中止连接)
* `优化` 服务端模式连接时支持显示已建立连接的客户端数量
* `优化` 读取通知权限支持自动重连机制 ([requestRebind](https://developer.android.com/reference/android/service/notification/NotificationListenerService#requestRebind(android.content.ComponentName))) 以增强通知监听相关功能的稳定性
* `优化` 浮动按钮增强后台启动 Activity 的安全性以避免应用崩溃
* `优化` 浮动按钮 "更多" 对话框使用异步加载数据方式提升显示流畅度
* `优化` 浮动按钮 "运行脚本" 对话框增加 "主页" 菜单项
* `优化` 浮动按钮 "运行脚本" 对话框支持最小化及状态恢复并尽最大努力保持窗口常驻或自动恢复
* `优化` 支持使用 Shizuku 权限录制脚本及录制回放 (回放流畅度受一定影响) _[`issue #320`](https://github.com/SuperMonster003/AutoJs6/issues/320)_
* `优化` 主题色设置页面定位主题色时使用快速定位方式以提升定位效率
* `优化` 使用 [LiveData](https://developer.android.com/topic/libraries/architecture/livedata) 及 [SharedFlow](https://developer.android.com/kotlin/flow/stateflow-and-sharedflow) 替代已弃用的 [LocalBroadcastManager](https://developer.android.com/jetpack/androidx/releases/localbroadcastmanager)
* `优化` Gradle 构建脚本提升 7z 格式文件的解压效率
* `优化` Gradle 构建脚本支持获取详细的 Android Studio IDE 版本 (如 "2025.1.4.7")
* `优化` Gradle 构建脚本支持自动生成 VersionCodesList 类所需数据以降低脚本启动延迟
* `优化` 使用 [版本目录 (Version Catalogs)](https://developer.android.com/build/migrate-to-catalogs) 集中管理 Gradle 依赖和插件版本
* `优化` 模块化 Gradle 构建脚本, 将共享构建逻辑迁移至 build-logic 并抽象为约定插件
* `优化` 使用 Gradle 约定插件简化本地 AAR 库加载逻辑
* `优化` 移除 "android.enableJetifier=true" Gradle 配置选项以适配 Gradle 9
* `优化` 使用 [Toolchain](https://docs.gradle.org/current/userguide/toolchains.html) 替代 sourceCompatibility/targetCompatibility 以降低构建环境差异
* `依赖` 模块化 Expandable Layout 版本 1.6.0
* `依赖` 模块化 Expandable RecyclerView 版本 3.0.0-RC1
* `依赖` 模块化 RecyclerView Flexible Divider 版本 1.4.0
* `依赖` 本地化 Root Shell 版本 1.6
* `依赖` 附加 AndroidX Activity (KTX) 版本 1.12.2
* `依赖` 附加 AndroidX Core (KTX) 版本 1.15.0
* `依赖` 附加 AndroidX Work Runtime 版本 2.11.0
* `依赖` 附加 AndroidX Interpolator 版本 1.0.0
* `依赖` 附加 Room RxJava2 版本 2.8.1
* `依赖` 升级 Android SDK 版本 35 -> 36
* `依赖` 升级 Gradle 8 版本 8.14 -> 8.14.4
* `依赖` 升级 Gradle 9 版本 8.14 -> 9.4.0
* `依赖` 升级 Rhino 版本 1.8.1-SNAPSHOT -> 2.0.0-SNAPSHOT
* `依赖` 升级 Desugar JDK Libs 版本 2.0.4 -> 2.1.5
* `依赖` 升级 Android Material 版本 1.12.0 -> 1.13.0
* `依赖` 升级 AndroidX AppCompat 版本 1.7.0 -> 1.7.1
* `依赖` 升级 AndroidX Room 版本 2.7.1 -> 2.7.2
* `依赖` 升级 AndroidX WebKit 版本 1.13.0 -> 1.14.0
* `依赖` 升级 Material Progressbar 版本 1.4.2 -> 1.6.1
* `依赖` 升级 Apache Commons Lang3 版本 3.16.0 -> 3.18.0
* `依赖` 升级 Retrofit2 Retrofit 版本 2.11.0 -> 2.12.0
* `依赖` 升级 Retrofit2 Converter Gson 版本 2.11.0 -> 2.12.0
* `依赖` 升级 Retrofit2 RxJava2 版本 2.11.0 -> 2.12.0
* `依赖` 升级 Joda Time 版本 2.12.7 -> 2.14.0
* `依赖` 升级 Gson 版本 2.11.0 -> 2.13.1
* `依赖` 升级 ARSCLib 版本 1.3.1 -> 1.3.5
* `依赖` 升级 Jsoup 版本 1.19.1 -> 1.20.1
* `依赖` 升级 JUnit Jupiter 版本 5.10.3 -> 5.13.0
* `依赖` 升级 OpenCC 版本 1.2.0 -> 1.2.2
* `依赖` 移除 Android Support Annotation v7 版本 28.0.0
* `依赖` 移除 Android Support AppCompat v7 版本 28.0.0
* `依赖` 移除 Android Support RecyclerView v7 版本 28.0.0

# v6.6.4

###### 2025/05/31

* `提示` API 变更: ui.(status/navigation)BarAppearanceLight[By] -> ui.(status/navigation)BarIconLight[By]
* `新增` util.dpToPx/spToPx/pxToDp/pxToSp 方法, 用于像素单位转换
* `修复` 屏幕旋转至横向时子标题可能显示不完整的问题
* `修复` 屏幕旋转至横向时部分页面内容被侧边导航栏遮挡的问题
* `修复` Android 15 部分页面状态栏背景着色区域不完整的问题 _[`issue #398`](https://github.com/SuperMonster003/AutoJs6/issues/398)_
* `修复` 代码编辑器可能使用置信度不足的编码写入文件导致内容解码异常的问题 (试修)
* `优化` 关于应用与开发者页面提升布局适配性并移除不必要的布局分类
* `优化` README.md 项目编译构建小节增加设置页面的定位方式 _[`issue #404`](https://github.com/SuperMonster003/AutoJs6/issues/404)_
* `依赖` 附加 AndroidX ConstraintLayout 版本 2.2.1

# v6.6.3

###### 2025/05/27

* `新增` 发行历史功能, 支持查看多语言发行记录及统计数据
* `新增` timers.keepAlive 方法 (已全局化), 用于保持脚本活跃状态
* `新增` engines.on('start/stop/error', callback) 等事件监听方法, 用于监听脚本引擎全局事件
* `新增` images.detectMultiColors 方法, 用于多点颜色校验 _[`issue #374`](https://github.com/SuperMonster003/AutoJs6/issues/374)_
* `新增` images.matchFeatures/detectAndComputeFeatures 方法, 支持全分辨率找图 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) _[`issue #366`](https://github.com/SuperMonster003/AutoJs6/issues/366)_
* `新增` images.compressToBytes 方法, 用于压缩图像并生成字节数组
* `新增` images.downsample 方法, 用于图像降采样并返回新的 ImageWrapper 对象
* `新增` ui.keepScreenOn 方法, 用于 UI 页面获取焦点时保持设备屏幕常亮
* `新增` ui.root 属性 (getter), 用于获取 UI 页面布局的 "窗口内容根容器" 节点
* `新增` webview 元素支持基于 JsBridge 的 Web 页面布局 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (参阅 示例代码 > 布局 > 可交互 HTML/Vue2 + Vant (SFC)) _[`issue #281`](https://github.com/SuperMonster003/AutoJs6/issues/281)_
* `新增` 布局分析支持控件隐藏 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #371`](https://github.com/SuperMonster003/AutoJs6/pull/371)_ _[`issue #355`](https://github.com/SuperMonster003/AutoJs6/issues/355)_
* `修复` 主页文档标签及文档活动页面显示在线文档时部分内容被系统导航栏遮挡的问题
* `修复` 部分页面 Toolbar 点击按钮时可能导致标题点击事件误触发的问题
* `修复` 部分设备代码编辑器空行显示方框字符的问题 (试修)
* `修复` 主题色设置页面调色盘对话框可能无限叠加的问题
* `修复` Android 15 部分页面状态栏背景颜色可能无法动态跟随主题色的问题
* `修复` 无障碍服务关闭时音量加键停止所有脚本功能失效的问题
* `修复` 定时任务页面编辑自定义广播内容时出现的输入法遮挡问题
* `修复` webview 元素中的控件无法正常激活输入法软键盘的问题
* `修复` APK 文件类型信息对话框可能无法获取应用名称及 SDK 信息的问题
* `修复` 文件管理器示例代码进入项目目录时可能无法自动加载子目录文件内容的问题
* `修复` Android 15 UI 模式顶部内容被状态栏覆盖的问题
* `修复` dialogs 模块无法正常使用 customView 属性的问题 _[`issue #364`](https://github.com/SuperMonster003/AutoJs6/issues/364)_
* `修复` dialogs.input 方法的表达式参数可能无法获得执行结果的问题
* `修复` 使用 JavaAdapter 时导致 ClassLoader 调用栈溢出的问题 _[`issue #376`](https://github.com/SuperMonster003/AutoJs6/issues/376)_
* `修复` console.setContentTextColor 方法导致日志字体颜色丢失默认值的问题 _[`issue #346`](https://github.com/SuperMonster003/AutoJs6/issues/346)_
* `修复` console.setContentBackgroundColor 方法无法接受颜色名称参数的问题 _[`issue #384`](https://github.com/SuperMonster003/AutoJs6/issues/384)_
* `修复` images.compress 方法实现原理由像素降采样修正为编码质量变化
* `修复` images.resize 方法无法正常使用的问题
* `修复` engines.all 方法可能触发 ConcurrentModificationException 的问题 _[`issue #394`](https://github.com/SuperMonster003/AutoJs6/issues/394)_
* `修复` README.md 中部分语言日期格式不正确的问题
* `修复` Gradle 构建脚本可能因获取到无效库档案文件长度而导致构建失败的问题 _[`issue #389`](https://github.com/SuperMonster003/AutoJs6/issues/389)_
* `优化` 布局分析菜单添加渐变分隔线实现一定程度的功能分组
* `优化` 脚本项目配置文件 project.json 支持 permissions 选项 (by [wirsnow](https://github.com/wirsnow)) _[`pr #391`](https://github.com/SuperMonster003/AutoJs6/pull/391)_ _[`issue #362`](https://github.com/SuperMonster003/AutoJs6/issues/362)_
* `优化` 打包单文件时自动读取并勾选已安装应用的声明权限 _[`issue #362`](https://github.com/SuperMonster003/AutoJs6/issues/362)_
* `优化` 主题色扩充适配范围并支持更多控件类型
* `优化` 主页抽屉在横向屏幕或超宽屏幕的宽度适应性
* `优化` 关于应用与开发者页面增加水平布局及小屏布局适配
* `优化` 设置页面对话框相关设置支持 "使用默认值" 菜单选项
* `优化` 文件管理器浮动按钮展开后点击其他区域可自动隐藏
* `优化` 使用异步加载方式一定程度提升文件管理器列表滑动流畅性
* `优化` 代码编辑器格式化代码支持 `??`, `?.`, `??=` 等运算符
* `优化` 代码编辑器支持 GB18030, UTF-16 (LE/BE) 及 Shift_JIS 等编码的文件读写
* `优化` 代码编辑器支持显示文件详细信息 (路径/编码/换行符/字节及字符总数等) _[`issue #395`](https://github.com/SuperMonster003/AutoJs6/issues/395)_
* `优化` 意图相关操作 (编辑/查看/安装/发送/播放等) 增加操作异常提示
* `优化` webview 元素的 url 属性支持相对路径
* `优化` ImageWrapper#saveTo 方法的路径参数支持相对路径
* `优化` images.save 方法使用 quality 参数时支持 png 格式的文件体积压缩 _[`issue #367`](https://github.com/SuperMonster003/AutoJs6/issues/367)_
* `优化` 已忽略更新记录及客户端模式连接地址记录支持清空操作
* `优化` 版本更新信息支持多语言显示 (与当前显示语言同步)
* `优化` 脚本异常消息在控制台的显示内容与格式
* `优化` 示例代码支持将文件夹重置为初始内容
* `优化` APK 文件签名信息提升检测效率
* `优化` APK 文件类型信息及媒体文件类型信息优化对话框显示效率及信息展示逻辑
* `优化` Gradle 构建脚本提升版本自适应能力 _[`discussion #369`](https://github.com/SuperMonster003/AutoJs6/discussions/369)_
* `依赖` 模块化 Material Dialogs 版本 0.9.6.0
* `依赖` 模块化 Material Date Time Picker 版本 4.2.3
* `依赖` 本地化 libimagequant 版本 2.17.0
* `依赖` 本地化 libpng 版本 1.6.49
* `依赖` 附加 ICU4J 版本 77.1
* `依赖` 附加 Jsoup 版本 1.19.1
* `依赖` 附加 Material Progressbar 版本 1.4.2
* `依赖` 附加 Flexmark Java HTML to Markdown 版本 0.64.8
* `依赖` 升级 Gradle 版本 8.14-rc-1 -> 8.14
* `依赖` 升级 AndroidX Room 版本 2.7.0 -> 2.7.1

# v6.6.2

###### 2025/04/16

* `新增` ui.statusBarAppearanceLight/statusBarAppearanceLightBy/navigationBarColor 等方法, 用于设置状态栏及导航栏样式
* `新增` ui.statusBarHeight 属性 (getter), 用于获取状态栏高度 _[`issue #357`](https://github.com/SuperMonster003/AutoJs6/issues/357)_
* `新增` images.flip 方法, 用于图像翻转 _[`issue #349`](https://github.com/SuperMonster003/AutoJs6/issues/349)_
* `新增` 设置页面增加 "文件扩展名" 设置选项
* `新增` 主题色设置页面支持分组, 定位, 搜索, 历史记录及调色盘增强功能
* `修复` Android 15 状态栏背景颜色与主题色不一致的问题
* `修复` plugins.load 方法无法正常加载插件的问题 _[`issue #290`](https://github.com/SuperMonster003/AutoJs6/issues/290)_
* `修复` dx 库在 Android 7.x 无法正常使用的问题 _[`issue #293`](https://github.com/SuperMonster003/AutoJs6/issues/293)_
* `修复` ScriptRuntime 使用 require 引用内置模块时可能出现的同步状态异常 (试修) _[`issue #298`](https://github.com/SuperMonster003/AutoJs6/issues/298)_
* `修复` notice 模块缺失 getBuilder 等扩展方法的问题 _[`issue #301`](https://github.com/SuperMonster003/AutoJs6/issues/301)_
* `修复` shizuku/shell 等方法无法接受字符串参数的问题 _[`issue #310`](https://github.com/SuperMonster003/AutoJs6/issues/310)_
* `修复` colors.pixel 方法无法接受单通道图像参数的问题 _[`issue #350`](https://github.com/SuperMonster003/AutoJs6/issues/350)_
* `修复` engines.execScript/execScriptFile 等方法执行脚本时默认工作路径异常 _[`issue #358`](https://github.com/SuperMonster003/AutoJs6/issues/358)_ _[`issue #340`](https://github.com/SuperMonster003/AutoJs6/issues/340)_ _[`issue #339`](https://github.com/SuperMonster003/AutoJs6/issues/339)_
* `修复` floaty.window/floaty.rawWindow 无法在子线程执行的问题
* `修复` floaty.getClip 可能无法正常获取剪贴板内容的问题 _[`issue #341`](https://github.com/SuperMonster003/AutoJs6/issues/341)_
* `修复` ui.inflate 返回值丢失 attr/on/click 等原型方法的问题
* `修复` 使用 XML 语法将 JavaScript 表达式作为属性值时, 其作用域上下文绑定错误的问题 _[`issue #319`](https://github.com/SuperMonster003/AutoJs6/issues/319)_
* `修复` 部分方法调用出现异常时无法被 try/catch 块捕获的问题 _[`issue #345`](https://github.com/SuperMonster003/AutoJs6/issues/345)_
* `修复` 布局分析页面生成代码时可能导致应用崩溃的问题 _[`issue #288`](https://github.com/SuperMonster003/AutoJs6/issues/288)_
* `修复` 打包应用无法正常使用 shizuku 模块的问题 _[`issue #227`](https://github.com/SuperMonster003/AutoJs6/issues/227)_ _[`issue #231`](https://github.com/SuperMonster003/AutoJs6/issues/231)_ _[`issue #284`](https://github.com/SuperMonster003/AutoJs6/issues/284)_ _[`issue #287`](https://github.com/SuperMonster003/AutoJs6/issues/287)_ _[`issue #304`](https://github.com/SuperMonster003/AutoJs6/issues/304)_
* `修复` 代码编辑器跳转到行尾时可能跳转到下一行起始位置的问题
* `修复` 设置页面连续快速点击对话框类型项目时可能导致应用崩溃的问题
* `优化` 精简打包应用模板 APK 文件大小
* `优化` 应用 (以及打包应用) 支持更多权限 _[`issue #338`](https://github.com/SuperMonster003/AutoJs6/issues/338)_
* `优化` 打包应用配置页面支持 Pinyin 库选项
* `优化` 打包应用主活动页面优化状态栏背景及文字颜色
* `优化` 打包应用设置页面增加访问所有文件和发送通知等特殊权限开关 _[`issue #354`](https://github.com/SuperMonster003/AutoJs6/issues/354)_
* `优化` 控件的文字及图标根据主题色亮度值自动切换合适的颜色
* `优化` 部分控件主题色与背景色对比度过低时的视觉体验
* `优化` 调色盘 HEX 输入控件增强剪贴板粘贴色值时的兼容性
* `优化` 应用内页面导航栏设置为透明或半透明以增强视觉体验
* `优化` UI 模式状态栏及导航栏默认为 `md_grey_50` 色值且设置为亮色模式
* `优化` 主页抽屉无障碍服务开关支持与脚本代码同步
* `优化` 主页文档页面搜索时支持双向查找按钮
* `优化` 主页 "文件" 标签支持通过长按切换浮动按钮可见状态
* `优化` 代码编辑器标题文字支持字体大小自适应
* `优化` 日志页面浮动按钮可见状态与列表滚动操作联动
* `优化` 脚本项目配置文件 project.json 支持更多打包选项 _[`issue #305`](https://github.com/SuperMonster003/AutoJs6/issues/305)_ _[`issue #306`](https://github.com/SuperMonster003/AutoJs6/issues/306)_
* `优化` 脚本项目配置文件 project.json 支持选项名称宽松匹配及别名兼容
* `优化` APK 文件类型信息对话框增加文件大小与签名方案信息
* `优化` APK 文件类型信息对话框增加点击监听器支持文本复制与应用详情跳转
* `优化` 尝试恢复 com.stardust 前缀包以便提升代码兼容性 _[`issue #290`](https://github.com/SuperMonster003/AutoJs6/issues/290)_
* `优化` floaty.window/floaty.rawWindow 同时支持主线程和子线程执行
* `优化` getClip 全局方法适时借助 floaty.getClip 方法以提升兼容性
* `优化` files.path 及相关方法传入空值路径参数时的兼容性
* `优化` 同步最新的 Rhino 引擎官方上游代码并进行必要的代码适配
* `优化` README.md 完善项目构建与运行相关内容 _[`issue #344`](https://github.com/SuperMonster003/AutoJs6/issues/344)_
* `依赖` 附加 Eclipse Paho Client Mqtt V3 版本 1.1.0 _[`issue #330`](https://github.com/SuperMonster003/AutoJs6/issues/330)_
* `依赖` 升级 Android SDK 版本 34 -> 35
* `依赖` 升级 Gradle 版本 8.12 -> 8.14-rc-1
* `依赖` 升级 Rhino 版本 1.8.0-SNAPSHOT -> 1.8.1-SNAPSHOT
* `依赖` 升级 AndroidX RecyclerView 版本 1.3.2 -> 1.4.0
* `依赖` 升级 AndroidX Room 版本 2.6.1 -> 2.7.0
* `依赖` 升级 AndroidX WebKit 版本 1.12.1 -> 1.13.0
* `依赖` 升级 Pinyin4j 版本 2.5.0 -> 2.5.1

# v6.6.1

###### 2025/01/01

* `新增` pinyin 模块, 用于汉语拼音转换 (参阅 项目文档 > [汉语拼音](https://supermonster003.github.io/AutoJs6-Documentation/#/pinyin))
* `新增` pinyin4j 模块, 用于汉语拼音转换 (参阅 项目文档 > [汉语拼音](https://supermonster003.github.io/AutoJs6-Documentation/#/pinyin4j))
* `新增` UiObject#isSimilar 及 UiObjectCollection#isSimilar 方法, 用于判断控件或控件集合是否相似
* `新增` currentComponent 全局方法, 用于获取当前活动的组件名称
* `修复` 部分环境因回退版本过低而无法正常编译项目的问题
* `修复` 调用不存在的方法时可能出现的 "非原始类型值" 异常
* `修复` 部分设备无法正常添加脚本快捷方式的问题 (试修) _[`issue #221`](https://github.com/SuperMonster003/AutoJs6/issues/221)_
* `修复` automator.click/longClick 方法参数类型限制错误 _[`issue #275`](https://github.com/SuperMonster003/AutoJs6/issues/275)_
* `修复` 选择器不支持 ConsString 类型参数的问题 _[`issue #277`](https://github.com/SuperMonster003/AutoJs6/issues/277)_
* `修复` UiObjectCollection 实例缺失自身方法及属性的问题
* `优化` 打包应用配置页面支持签名配置/密钥库管理/权限设置 (by [luckyloogn](https://github.com/luckyloogn)) _[`pr #286`](https://github.com/SuperMonster003/AutoJs6/pull/286)_
* `优化` 打包单文件时自动生成的包名后缀支持将简体中文转换为拼音 (支持多音字)
* `优化` 提升浮动窗口当前包名及当前活动名的识别准确性 (优先级: Shizuku > Root > A11Y)
* `优化` 提升 currentPackage/currentActivity 识别准确性 (优先级: Shizuku > Root > A11Y)
* `优化` 恢复日志窗口单个条目文本内容的双击或长按选择功能 _[`issue #280`](https://github.com/SuperMonster003/AutoJs6/issues/280)_
* `优化` 脚本项目识别在 project.json 损坏情况下尽可能还原关键信息
* `优化` UiSelector#findOnce 及 UiSelector#find 方法支持负数参数
* `优化` UI 元素及 className 相关选择器支持更多的包名前缀省略形式 (如 RecyclerView, Snackbar 等)
* `优化` app.startActivity/startDualActivity 方法增强适配性
* `优化` 同步最新的 Rhino 引擎官方上游代码并进行必要的代码适配
* `依赖` 附加 Pinyin4j 版本 2.5.0
* `依赖` 附加 Jieba Analysis 版本 1.0.3-SNAPSHOT (modified)
* `依赖` 升级 Gradle 版本 8.11.1 -> 8.12

# v6.6.0

###### 2024/12/02 - 内置模块重写, 谨慎升级

* `提示` 内置模块使用 Kotlin 重新编写以提升脚本运行效率但可能需要多次迭代逐步完善
* `提示` 内置 init.js 文件默认为空但支持开发者自行扩展内置模块或挂载外部模块
* `新增` axios/cheerio 模块, 用于网络请求及 HTML 解析 (Ref to [AutoX](https://github.com/kkevsekk1/AutoX))
* `新增` sqlite 模块, 用于 SQLite 数据库操作 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (参阅 项目文档 > [SQLite](https://supermonster003.github.io/AutoJs6-Documentation/#/sqlite))
* `新增` mime 模块, 用于处理和解析 MIME 类型字符串 (参阅 项目文档 > [MIME](https://supermonster003.github.io/AutoJs6-Documentation/#/mime))
* `新增` nanoid 模块, 用于生成字符串 ID (Ref to [ai/nanoid](https://github.com/ai/nanoid))
* `新增` sysprops 模块, 用于获取运行时环境配置数据 (参阅 项目文档 > [系统属性](https://supermonster003.github.io/AutoJs6-Documentation/#/sysprops))
* `新增` ocr 模块支持 [Rapid OCR](https://github.com/RapidAI/RapidOCR) 引擎
* `新增` 布局分析支持切换窗口 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` auto.clearCache 方法, 用于清除控件缓存 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` threads.pool 方法, 用于创建及使用线程池 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` images.matchTemplate 方法支持 useTransparentMask 选项参数, 用于透明找图 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` images.requestScreenCaptureAsync 方法, 用于在 UI 模式下异步申请截图权限 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` images.requestScreenCapture 方法支持 isAsync 选项参数, 用于异步获取屏幕截图 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` images.on('screen_capture', callback) 等事件监听方法, 用于监听屏幕截图可用事件 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` images.stopScreenCapture 方法, 用于主动释放截图申请的相关资源 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` images.psnr/mse/ssim/mssim/hist/ncc 及 images.getSimilarity 方法, 用于获取图像相似性度量值
* `新增` images.isGrayscale 方法, 用于判断图像是否为灰度图像
* `新增` images.invert 方法, 用于图像反色
* `新增` s13n.point/time 方法, 用于标准化点对象及时长对象 (参阅 项目文档 > [标准化](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `新增` console 模块 gravity (重力), touchThrough (穿透点击), backgroundTint (背景着色) 等相关方法 (参阅 项目文档 > [控制台](https://supermonster003.github.io/AutoJs6-Documentation/#/console))
* `新增` Mathx.randomInt/randomFloat 方法, 用于获取指定范围内的随机整数或浮点数
* `新增` app.launchDual/startDualActivity 等方法, 用于处理双开应用 (需要 Shizuku 或 Root 权限) (实验性)
* `新增` app.kill 方法, 用于强制停止应用 (需要 Shizuku 或 Root 权限)
* `新增` floaty.getClip 方法, 用于借助浮动窗口聚焦获取剪贴板内容
* `修复` Fragment 子类 (如 [DrawerFragment](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/ui/main/drawer/DrawerFragment.kt#L369) / [ExplorerFragment](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/ui/main/scripts/ExplorerFragment.kt#L48) 等) 中存在的 View Binding 内存泄漏
* `修复` [ScreenCapture](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/core/image/capture/ScreenCapturer.java#L70) / [ThemeColorPreference](https://github.com/SuperMonster003/AutoJs6/blob/10960ddbee71f75ef80907ad5b6ab42f3e1bf31e/app/src/main/java/org/autojs/autojs/ui/settings/ThemeColorPreference.kt#L21) 等类中存在的实例内存泄漏
* `修复` Android 14 申请截图权限导致应用崩溃的问题 (by [chenguangming](https://github.com/chenguangming)) _[`pr #242`](https://github.com/SuperMonster003/AutoJs6/pull/242)_
* `修复` Android 14 开启前台服务导致应用崩溃的问题
* `修复` Android 14 代码编辑器运行按钮点击后无法正常亮起的问题
* `修复` 代码编辑器调试功能的 FAILED ASSERTION 异常
* `修复` 代码编辑器调试过程中关闭编辑器后无法再次正常调试的问题
* `修复` 代码编辑器跳转到行尾时可能遗漏末尾字符的问题
* `修复` 项目打包后应用可能因缺少必要库文件无法正常运行的问题 _[`issue #202`](https://github.com/SuperMonster003/AutoJs6/issues/202)_ _[`issue #223`](https://github.com/SuperMonster003/AutoJs6/issues/223)_ _[`pr #264`](https://github.com/SuperMonster003/AutoJs6/pull/264)_
* `修复` 打包应用无法正常使用 opencc 模块的问题
* `修复` 编辑项目时可能因指定图标资源不存在而导致应用崩溃的问题 _[`issue #203`](https://github.com/SuperMonster003/AutoJs6/issues/203)_
* `修复` 截图权限申请时无法正常使用参数获取指定屏幕方向的截图资源
* `修复` 部分设备无法正常添加脚本快捷方式的问题 (试修) _[`issue #221`](https://github.com/SuperMonster003/AutoJs6/issues/221)_
* `修复` 调用 http 模块与发送请求相关的方法将出现累积性请求发送延迟的问题 _[`issue #192`](https://github.com/SuperMonster003/AutoJs6/issues/192)_
* `修复` Shizuku 服务在 AutoJs6 进入主活动页面之前可能无法正常使用的问题 (试修) _[`issue #255`](https://github.com/SuperMonster003/AutoJs6/issues/255)_
* `修复` random(min, max) 方法可能出现结果越界的问题
* `修复` pickup 方法结果类型参数无法正常传入空数组的问题
* `修复` UiObject#bounds() 得到的控件矩形可能被意外修改而破坏其不变性的问题
* `修复` 无障碍服务自动启动可能出现的服务异常问题 (试修)
* `修复` text/button/input 元素的文本内容包含半角双引号时无法正常解析的问题
* `修复` text/textswitcher 元素的 autoLink 属性功能失效的问题
* `修复` 不同脚本可能错误地共享同一个 ScriptRuntime 对象的问题
* `修复` 全局变量 HEIGHT 及 WIDTH 丢失 getter 动态属性的问题
* `修复` 脚本启动时 RootShell 随即加载可能导致启动高延迟的问题
* `修复` 控制台浮动窗口设置背景颜色导致矩形圆角样式丢失的问题
* `修复` 主活动页面启动日志页面时可能出现闪屏的问题
* `修复` 主页文档页面左右滑动 WebView 控件时可能触发 ViewPager 切换的问题
* `修复` 文件管理器无法识别包含大写字母文件扩展名的问题
* `修复` 文件管理器首次进入项目目录时可能无法自动识别项目的问题
* `修复` 文件管理器删除文件夹后页面无法自动刷新的问题
* `修复` 文件管理器排序文件及文件夹时可能出现 ASCII 首字母名称置后的问题
* `优化` 打包应用配置页面中 "不可用 ABI" 控件的点击提示体验
* `优化` 打包单文件时支持自动填入合适的标准化包名并支持无效字符过滤提示
* `优化` 打包单文件时支持根据已安装同包名应用自动设置图标并自增版本号及版本名称
* `优化` 打包项目配置文件支持 abis/libs 选项指定默认包含的 ABI 架构及扩展库
* `优化` 打包项目配置文件 abis/libs 选项无效或无可用时支持相关消息提示
* `优化` 支持使用 Shizuku 控制 "指针位置" 显示开关
* `优化` 支持使用 Shizuku 控制 "投影媒体" 及 "修改安全设置" 权限开关
* `优化` automator.gestureAsync/gesturesAsync 支持回调函数参数
* `优化` tasks 模块使用同步方式进行数据库操作避免可能的数据访问不一致问题
* `优化` 脚本执行模式支持管道符号分隔模式参数 (如 `"ui|auto";` 开头)
* `优化` 脚本执行模式支持单引号及反引号且支持省略分号 (如 `'ui';` 或 `'ui'` 开头)
* `优化` 脚本执行模式支持 axios, cheerio, dayjs 等模式参数快捷导入内置扩展模块 (如 `"axios";` 开头)
* `优化` 脚本执行模式支持 x 或 jsox 模式参数快捷启用 JavaScript 内置对象扩展模块 (如 `"x";` 开头)
* `优化` img 元素 src 及 path 属性支持本地相对路径 (如 `<img src="a.png" />`)
* `优化` 代码编辑器导入 Java 类和包名时支持智能判断插入位置
* `优化` images 模块支持直接使用路径作为图像参数
* `优化` importPackage 支持字符串参数
* `优化` 客户端模式 IP 地址支持剪贴板导入智能识别且支持空格按键智能转换
* `优化` 文件管理器新建文件时支持默认前缀选择并自动生成合适的数字后缀
* `优化` 文件管理器运行项目时具体化异常消息提示 _[`issue #268`](https://github.com/SuperMonster003/AutoJs6/issues/268)_
* `优化` 文件管理器支持更多类型并支持显示对应的图标符号 (支持 800 多种文件类型)
* `优化` 文件管理器可编辑的文件类型 (jpg/doc/pdf/...) 增加编辑按钮
* `优化` 文件管理器 APK 文件支持查看基础信息, Manifest 信息及权限列表
* `优化` 文件管理器音视频等媒体文件支持查看基础信息及 MediaInfo 信息
* `优化` 正式发行版本排除 LeakCanary 以缩减安装包体积
* `优化` 项目源代码所有英文注释增加简体中文翻译以增强注释可读性
* `优化` README 及 CHANGELOG 支持多语言 (由脚本自动生成)
* `优化` Gradle 构建脚本提升版本自适应能力
* `依赖` 附加 MIME Util 版本 2.3.1
* `依赖` 附加 Toaster 版本 12.6
* `依赖` 附加 EasyWindow (for Toaster) 版本 10.3
* `依赖` 升级 Gradle 版本 8.5 -> 8.11.1
* `依赖` 升级 Rhino 版本 1.7.15-SNAPSHOT -> 1.8.0-SNAPSHOT
* `依赖` 升级 Android Material 版本 1.10.0 -> 1.12.0
* `依赖` 升级 AndroidX Annotation 版本 1.7.0 -> 1.9.1
* `依赖` 升级 AndroidX AppCompat 版本 1.6.1 -> 1.7.0
* `依赖` 升级 AndroidX WebKit 版本 1.8.0 -> 1.12.1
* `依赖` 升级 Apache Commons Lang3 版本 3.13.0 -> 3.16.0
* `依赖` 升级 ARSCLib 版本 1.2.4 -> 1.3.1
* `依赖` 升级 Gson 版本 2.10.1 -> 2.11.0
* `依赖` 升级 Jackson DataBind 版本 2.13.3 -> 2.13.4.2
* `依赖` 升级 Joda Time 版本 2.12.5 -> 2.12.7
* `依赖` 升级 LeakCanary 版本 2.12 -> 2.14
* `依赖` 升级 MLKit Barcode Scanning 版本 17.2.0 -> 17.3.0
* `依赖` 升级 MLKit Text Recognition Chinese 版本 16.0.0 -> 16.0.1
* `依赖` 升级 Retrofit2 Converter Gson 版本 2.9.0 -> 2.11.0
* `依赖` 升级 Retrofit2 Retrofit 版本 2.9.0 -> 2.11.0
* `依赖` 升级 Desugar JDK Libs 版本 2.0.3 -> 2.0.4
* `依赖` 升级 Test Runner 版本 1.5.2 -> 1.6.2
* `依赖` 升级 JUnit Jupiter 版本 5.10.0 -> 5.10.3
* `依赖` 降级 OkHttp3 版本 5.0.0-alpha.11 -> 4.12.0

# v6.5.0

###### 2023/12/02

* `新增` opencc 模块, 用于中文简繁及地区用词转换 (参阅 项目文档 > [中文转换](https://supermonster003.github.io/AutoJs6-Documentation/#/opencc)) (Ref to [LZX284](https://github.com/SuperMonster003/AutoJs6/pull/187/files#diff-8cff73265af19c059547b76aca8882cbaa3209291406f52df1dafbbc78e80c46R268))
* `新增` UiSelector 增加 [plus](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType?id=m-plus) 及 [append](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType?id=m-append) 方法 _[`issue #115`](https://github.com/SuperMonster003/AutoJs6/issues/115)_
* `新增` 打包应用配置页面增加 ABI 及库的筛选支持 (Ref to [AutoX](https://github.com/kkevsekk1/AutoX)) _[`issue #189`](https://github.com/SuperMonster003/AutoJs6/issues/189)_
* `修复` 打包应用文件体积异常庞大的问题 (Ref to [AutoX](https://github.com/kkevsekk1/AutoX) / [LZX284](https://github.com/SuperMonster003/AutoJs6/pull/187/files#diff-d932ac49867d4610f8eeb21b59306e8e923d016cbca192b254caebd829198856R61)) _[`issue #176`](https://github.com/SuperMonster003/AutoJs6/issues/176)_
* `修复` 打包应用无法显示并打印部分异常消息的问题
* `修复` 打包应用配置页面选择应用图标后可能显示空图标的问题
* `修复` 打包应用包含 ML Kit OCR 库时可能出现的上下文未初始化异常
* `修复` ocr.recognizeText/detect 方法无效的问题
* `修复` 部分文本 (如日志页面) 显示语言与应用设置语言可能不相符的问题
* `修复` 部分语言在主页抽屉开关项可能出现文本溢出的问题
* `修复` 部分设备无障碍服务开启后立即自动关闭且无任何提示消息的问题 _[`issue #181`](https://github.com/SuperMonster003/AutoJs6/issues/181)_
* `修复` 部分设备无障碍服务开启后设备物理按键可能导致应用崩溃的问题 (试修) _[`issue #183`](https://github.com/SuperMonster003/AutoJs6/issues/183)_ _[`issue #186`](https://github.com/SuperMonster003/AutoJs6/issues/186#issuecomment-1817307790)_
* `修复` 使用 auto(true) 重启无障碍服务后 pickup 功能异常的问题 (试修) _[`issue #184`](https://github.com/SuperMonster003/AutoJs6/issues/184)_
* `修复` Android 7.x 无法使用无障碍服务的问题
* `修复` floaty 模块创建浮动窗口拖动时可能导致应用崩溃的问题 (试修)
* `修复` app.startActivity 无法使用简称参数的问题 _[`issue #182`](https://github.com/SuperMonster003/AutoJs6/issues/182)_ _[`issue #188`](https://github.com/SuperMonster003/AutoJs6/issues/188)_
* `修复` importClass 导入的类名与全局变量冲突时代码抛出异常的问题 _[`issue #185`](https://github.com/SuperMonster003/AutoJs6/issues/185)_
* `修复` Android 14 可能无法正常使用 runtime.loadJar/loadDex 方法的问题 (试修)
* `修复` 安卓系统快速设置面板中 "布局范围分析" 和 "布局层次分析" 不可用的问题 _[`issue #193`](https://github.com/SuperMonster003/AutoJs6/issues/193)_
* `修复` 自动检查更新功能可能导致应用 [ANR](https://developer.android.com/topic/performance/vitals/anr) 的问题 (试修) _[`issue #186`](https://github.com/SuperMonster003/AutoJs6/issues/186)_
* `修复` 文件管理器示例代码文件夹点击 "向上" 按钮后无法回到工作路径页面的问题 _[`issue #129`](https://github.com/SuperMonster003/AutoJs6/issues/129)_
* `修复` 代码编辑器使用替换功能时替换按钮无法显示的问题
* `修复` 代码编辑器长按删除时可能导致应用崩溃的问题 (试修)
* `修复` 代码编辑器点击 fx 按钮无法显示模块函数快捷面板的问题
* `修复` 代码编辑器模块函数快捷面板按钮函数名称可能溢出的问题
* `优化` 代码编辑器模块函数快捷面板适配夜间模式
* `优化` 打包应用启动页面适配夜间模式并调整应用图标布局
* `优化` 打包应用配置页面支持使用软键盘 ENTER 键实现光标跳转
* `优化` 打包应用配置页面支持点击 ABI 标题及库标题切换全选状态
* `优化` 打包应用配置页面默认 ABI 智能选择并增加不可选择项的引导提示
* `优化` 文件管理器文件夹右键菜单增加打包应用选项
* `优化` 文件管理器根据文件及文件夹的类型及特征调整菜单项的显示情况
* `优化` 无障碍服务启用但功能异常时在 AutoJs6 主页抽屉开关处将体现异常状态
* `优化` 控制台打印错误消息时附加详细的堆栈信息
* `依赖` 附加 ARSCLib 版本 1.2.4
* `依赖` 附加 Flexbox 版本 3.0.0
* `依赖` 附加 Android OpenCC 版本 1.2.0
* `依赖` 升级 Gradle 版本 8.5-rc-1 -> 8.5

# v6.4.2

###### 2023/11/15

* `新增` dialogs.build 方法支持 inputSingleLine 选项参数
* `新增` console.setTouchable 方法, 用于设置控制台浮动窗口是否可触摸 _[`issue #122`](https://github.com/SuperMonster003/AutoJs6/issues/122)_
* `修复` ocr 模块部分方法无法识别区域参数的问题 _[`issue #162`](https://github.com/SuperMonster003/AutoJs6/issues/162)_ _[`issue #175`](https://github.com/SuperMonster003/AutoJs6/issues/175)_
* `修复` Android 7.x 发现新版本时无法获取版本详情的问题
* `修复` Android 14 申请截图权限时导致应用崩溃的问题
* `修复` 主页抽屉快速切换 "浮动按钮" 开关时可能导致应用崩溃的问题
* `修复` 使用菜单关闭浮动按钮时重启应用后浮动按钮可能依然显示的问题
* `修复` Android 13+ 设置页面选择并切换 AutoJs6 语言后无法生效的问题
* `修复` 构建工具初次构建时无法自动完成 OpenCV 资源部署的问题
* `优化` 原生化 bridges 模块以提升脚本执行效率 (Ref to [aiselp](https://github.com/aiselp/AutoX/commit/7c41af6d2b9b36d00440a9c8b7e971d025f98327))
* `优化` 重构无障碍服务相关代码以增强无障碍服务的功能稳定性 (实验性) _[`issue #167`](https://github.com/SuperMonster003/AutoJs6/issues/167)_
* `优化` UiObject 和 UiObjectCollection 的打印输出格式
* `优化` 构建工具在构建环境 Gradle JDK 版本不满足要求时作出升级提示
* `依赖` 升级 Gradle 版本 8.4 -> 8.5-rc-1
* `依赖` 降级 Commons IO 版本 2.14.0 -> 2.8.0
* `依赖` 降级 Jackson DataBind 版本 2.14.3 -> 2.13.3

# v6.4.1

###### 2023/11/02

* `修复` 构建工具无法自适应未知平台的问题 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #158`](https://github.com/SuperMonster003/AutoJs6/pull/158)_
* `修复` 脚本退出时可能导致应用崩溃的问题 _[`issue #159`](https://github.com/SuperMonster003/AutoJs6/issues/159)_
* `修复` http 模块获取响应对象的 body.contentType 返回值类型错误 _[`issue #142`](https://github.com/SuperMonster003/AutoJs6/issues/142)_
* `修复` device.width 及 device.height 返回数据不正确的问题 _[`issue #160`](https://github.com/SuperMonster003/AutoJs6/issues/160)_
* `修复` 代码编辑器长按删除时可能导致应用崩溃的问题 (试修) _[`issue #156`](https://github.com/SuperMonster003/AutoJs6/issues/156)_
* `修复` 代码编辑器反向选择文本后进行常规操作可能导致应用崩溃的问题
* `修复` 部分设备长按 AutoJs6 应用图标无法显示快捷方式菜单的问题
* `修复` 部分设备打包项目时点击确认按钮无响应的问题
* `修复` app.sendBroadcast 及 app.startActivity 无法使用简称参数的问题
* `修复` floaty 模块 JsWindow#setPosition 等方法首次调用时的功能异常
* `优化` 增加 Termux 相关权限以支持 Intent 调用 Termux 执行 ADB 命令 _[`issue #136`](https://github.com/SuperMonster003/AutoJs6/issues/136)_
* `优化` http 模块获取的响应对象支持重复调用 body.string/bytes 方法
* `优化` 增加 GitHub Actions 自动打包支持 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #158`](https://github.com/SuperMonster003/AutoJs6/pull/158)_
* `优化` 构建工具自适应 Temurin 平台
* `依赖` 升级 Gradle 版本 8.4-rc-3 -> 8.4
* `依赖` 升级 Android dx 版本 1.11 -> 1.14

# v6.4.0

###### 2023/10/30

* `新增` ocr 模块支持 Paddle Lite 引擎 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #120`](https://github.com/SuperMonster003/AutoJs6/pull/120)_
* `新增` 打包功能支持内置插件与外部插件两种打包方式 (by [LZX284](https://github.com/LZX284)) _[`pr #151`](https://github.com/SuperMonster003/AutoJs6/pull/151)_
* `新增` WebSocket 模块, 用于 WebSocket 通信 (参阅 项目文档 > [WebSocket](https://supermonster003.github.io/AutoJs6-Documentation/#/webSocketType))
* `新增` barcode/qrcode 模块, 用于条码及二维码识别 (参阅 项目文档 > [条码](https://supermonster003.github.io/AutoJs6-Documentation/#/barcode) / [二维码](https://supermonster003.github.io/AutoJs6-Documentation/#/qrcode))
* `新增` shizuku 模块 (参阅 项目文档 > [Shizuku](https://supermonster003.github.io/AutoJs6-Documentation/#/shizuku)) 及主页抽屉权限开关
* `新增` device.rotation/orientation 等属性, 用于获取屏幕方向
* `新增` 内部 Java 类支持 class 静态属性访问
* `新增` 安卓系统设置页面支持切换应用语言 (Android 13+)
* `新增` 支持设置页面添加或长按应用图标激活 [应用快捷方式](https://developer.android.com/guide/topics/ui/shortcuts?hl=zh-cn), 可启动文档和设置等页面
* `修复` 重新合并部分 PR (by [aiselp](https://github.com/aiselp)) 以解决部分脚本无法正常结束运行的问题 _[`pr #75`](https://github.com/SuperMonster003/AutoJs6/pull/75)_ _[`pr #78`](https://github.com/SuperMonster003/AutoJs6/pull/78)_
* `修复` 打包应用无法使用 AutoJs6 新增 API 的问题 (by [LZX284](https://github.com/LZX284)) _[`pr #151`](https://github.com/SuperMonster003/AutoJs6/pull/151)_ _[`issue #149`](https://github.com/SuperMonster003/AutoJs6/issues/149)_
* `修复` 打包应用在系统夜间模式下的样式异常
* `修复` VSCode 插件保存文件到本地时文件扩展名信息丢失的问题
* `修复` 使用协程特性运行项目产生未捕获异常致使应用崩溃的问题
* `修复` 重启或退出应用时浮动按钮无法记录其位置状态信息的问题
* `修复` 屏幕旋转至横向时浮动按钮可能溢出屏幕的问题 _[`issue #90`](https://github.com/SuperMonster003/AutoJs6/issues/90)_
* `修复` 屏幕多次旋转时无法恢复浮动按钮的坐标及屏幕侧边方向的问题
* `修复` 设备屏幕方向改变时无法获取更新后的设备配置信息的问题 _[`issue #153`](https://github.com/SuperMonster003/AutoJs6/issues/153)_
* `修复` 屏幕旋转至横向时 Toolbar 标题字体过小的问题
* `修复` 屏幕旋转至横向时应用主页的页签排版过于拥挤的问题
* `修复` 部分设备消息浮动框可能出现遗漏显示或重复显示的问题
* `修复` 消息浮动框在多个脚本同时运行时可能存在被遮蔽的问题 _[`issue #67`](https://github.com/SuperMonster003/AutoJs6/issues/67)_
* `修复` 使用广播分析布局时点击布局无法弹出菜单且导致应用崩溃的问题
* `修复` 第二次及以后创建的 WebSocket 实例均无法正常触发监听器的问题
* `修复` 撤销 importPackage 的全局重定向方法以避免某些作用域下的包导入异常 _[`issue #88`](https://github.com/SuperMonster003/AutoJs6/issues/88)_
* `修复` 日志页面使用复制或导出功能时可能导致应用崩溃的问题
* `优化` 日志页面导出功能重命名为发送功能并重新实现符合实际意义的导出功能
* `优化` 日志页面发送功能支持条目数量过大时自动截取并作出提示
* `优化` ocr 模块同时兼容 ML Kit 及 Paddle Lite 引擎 (参阅 项目文档 > [光学字符识别](https://supermonster003.github.io/AutoJs6-Documentation/#/ocr?id=p-mode))
* `优化` 提升无障碍服务自动启动的成功概率
* `优化` Kotlin 注解处理由 kapt 迁移至 KSP
* `优化` 构建工具支持 IntelliJ IDEA EAP 版本
* `优化` 构建工具自适应 Java 发行版本以尽量避免 "无效的发行版本" 问题
* `优化` 构建工具优化 IDE 及相关插件的版本退级逻辑并增加版本预测能力
* `优化` 适配 VSCode 插件 1.0.7
* `依赖` 附加 Rikka Shizuku 版本 13.1.5
* `依赖` 附加 MLKit Barcode Scanning 版本 17.2.0
* `依赖` 升级 Android SDK 版本 33 -> 34
* `依赖` 升级 OpenCV 版本 4.5.5 -> 4.8.0 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `依赖` 升级 Gradle 版本 8.3-rc-1 -> 8.4-rc-3
* `依赖` 升级 Apache Commons Lang3 版本 3.12.0 -> 3.13.0
* `依赖` 升级 Glide 版本 4.15.1 -> 4.16.0
* `依赖` 升级 Android Analytics 版本 14.3.0 -> 14.4.0
* `依赖` 升级 AndroidX WebKit 版本 1.7.0 -> 1.8.0
* `依赖` 升级 AndroidX Preference 版本 1.2.0 -> 1.2.1
* `依赖` 升级 AndroidX Annotation 版本 1.6.0 -> 1.7.0
* `依赖` 升级 AndroidX RecyclerView 版本 1.3.0 -> 1.3.2
* `依赖` 升级 Android Material 版本 1.9.0 -> 1.10.0
* `依赖` 升级 AndroidX AppCompat 版本 1.4.2 -> 1.6.1
* `依赖` 升级 Commons IO 版本 2.8.0 -> 2.14.0
* `依赖` 升级 Jackson DataBind 版本 2.13.3 -> 2.14.3
* `依赖` 移除 Zeugma Solutions LocaleHelper 版本 1.5.1

# v6.3.3

###### 2023/07/21

* `新增` 代码编辑器支持代码注释 (by [little-alei](https://github.com/little-alei)) _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_
* `新增` auto.stateListener 属性, 用于监听无障碍服务连接状态 (by [little-alei](https://github.com/little-alei)) _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_
* `新增` UiObject#nextSibling/lastChild/offset 等方法, 用于控件导航 (参阅 项目文档 > [控件节点](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType))
* `修复` VSCode 插件在脚本字符总长度超过四位十进制数时无法解析数据的问题 _[`issue #91`](https://github.com/SuperMonster003/AutoJs6/issues/91)_ _[`issue #93`](https://github.com/SuperMonster003/AutoJs6/issues/93)_ _[`issue #100`](https://github.com/SuperMonster003/AutoJs6/issues/100)_ _[`issue #109`](https://github.com/SuperMonster003/AutoJs6/issues/109)_
* `修复` VSCode 插件无法正常保存文件的问题 _[`issue #92`](https://github.com/SuperMonster003/AutoJs6/issues/92)_ _[`issue #94`](https://github.com/SuperMonster003/AutoJs6/issues/94)_
* `修复` 浮动按钮菜单项 "管理无障碍服务" 点击后可能未发生页面跳转的问题
* `修复` runtime.requestPermissions 方法丢失的问题 _[`issue #104`](https://github.com/SuperMonster003/AutoJs6/issues/104)_
* `修复` events.emitter 不支持 MainThreadProxy 参数的问题 _[`issue #103`](https://github.com/SuperMonster003/AutoJs6/issues/103)_
* `修复` 在 _[`pr #78`](https://github.com/SuperMonster003/AutoJs6/pull/78)_ 中存在的代码编辑器无法格式化代码的问题
* `修复` 使用 JavaAdapter 时导致 ClassLoader 调用栈溢出的问题 _[`issue #99`](https://github.com/SuperMonster003/AutoJs6/issues/99)_ _[`issue #110`](https://github.com/SuperMonster003/AutoJs6/issues/110)_
* `优化` 调整模块作用域 (by [aiselp](https://github.com/aiselp)) _[`pr #75`](https://github.com/SuperMonster003/AutoJs6/pull/75)_ _[`pr #78`](https://github.com/SuperMonster003/AutoJs6/pull/78)_
* `优化` 移除发行版本应用启动时的签名校验 (by [LZX284](https://github.com/LZX284)) _[`pr #81`](https://github.com/SuperMonster003/AutoJs6/pull/81)_
* `优化` 在 _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_ 基础上的编辑器代码注释功能的行为, 样式及光标位置处理
* `优化` 在 _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_ 基础上添加代码注释菜单项
* `优化` 适配 VSCode 插件 1.0.6
* `优化` UiObject#parent 方法增加级数参数支持 (参阅 项目文档 > [控件节点](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType))
* `依赖` 升级 Gradle 版本 8.2 -> 8.3-rc-1

# v6.3.2

###### 2023/07/06

* `新增` crypto 模块, 用于数据加解密 (参阅 项目文档 > [密文](https://supermonster003.github.io/AutoJs6-Documentation/#/crypto)) _[`issue #70`](https://github.com/SuperMonster003/AutoJs6/issues/70)_
* `新增` UI 模式增加 textswitcher/viewswitcher/viewflipper/numberpicker/video/search 等控件
* `新增` 日志页面增加复制及导出日志等功能 _[`issue #76`](https://github.com/SuperMonster003/AutoJs6/issues/76)_
* `新增` 客户端模式增加 IP 地址历史记录功能
* `修复` 客户端模式自动连接或服务端模式自动开启后可能无法显示 IP 地址信息的问题
* `修复` 客户端模式及服务端模式连接后在切换语言或夜间模式时连接断开且无法再次连接的问题
* `修复` 客户端模式输入目标地址时无法使用自定义端口的问题
* `修复` 客户端模式输入目标地址时某些字符将导致 AutoJs6 崩溃的问题
* `修复` VSCode 插件远程命令可能出现解析失败造成命令无法响应的问题 (试修)
* `修复` Android 7.x 发现新版本时无法获取版本详情的问题
* `修复` images.pixel 无法获取无障碍服务截图的像素色值的问题 _[`issue #73`](https://github.com/SuperMonster003/AutoJs6/issues/73)_
* `修复` UI 模式 Android 原生控件 (大写字母开头) 无法使用预置控件属性的问题
* `修复` runtime.loadDex/loadJar 加载多个文件时仅第一个文件生效的问题 _[`issue #88`](https://github.com/SuperMonster003/AutoJs6/issues/88)_
* `修复` 部分设备安装应用后启动器仅显示文档图标的问题 (试修) _[`issue #85`](https://github.com/SuperMonster003/AutoJs6/issues/85)_
* `优化` 适配 VSCode 插件 1.0.5
* `优化` 客户端模式连接过程中在主页抽屉副标题显示目标 IP 地址
* `优化` 客户端模式输入目标地址时支持对不合法的输入进行提示
* `优化` 客户端模式支持使用软键盘回车键建立连接
* `优化` 服务端模式开启后保持常开状态 (除非手动关闭或应用进程结束) _[`issue #64`](https://github.com/SuperMonster003/AutoJs6/issues/64#issuecomment-1596990158)_
* `优化` 实现 AutoJs6 与 VSCode 插件的双向版本检测并提示异常检测结果 _[`issue #89`](https://github.com/SuperMonster003/AutoJs6/issues/89)_
* `优化` 支持 cheerio 模块 (Ref to [aiselp](https://github.com/aiselp/AutoX/commit/7176f5ad52d6904383024fb700bf19af75e22903)) _[`issue #65`](https://github.com/SuperMonster003/AutoJs6/issues/65)_
* `优化` JsWebSocket 实例支持使用 rebuild 方法重建实例并建立连接 _[`issue #69`](https://github.com/SuperMonster003/AutoJs6/issues/69)_
* `优化` base64 模块支持 number 数组及 Java 字节数组作为主要参数的编解码
* `优化` 增加对 JavaMail for Android 的支持 _[`issue #71`](https://github.com/SuperMonster003/AutoJs6/issues/71)_
* `优化` 获取版本更新信息时使用 Blob 数据类型以增强无代理网络环境适应性
* `优化` 增加短信数据读取权限 (android.permission.READ_SMS) (默认关闭)
* `优化` findMultiColors 方法内部实现 (by [LYS86](https://github.com/LYS86)) _[`pr #72`](https://github.com/SuperMonster003/AutoJs6/pull/72)_
* `优化` runtime.loadDex/loadJar/load 支持按目录级别加载或同时加载多个文件
* `依赖` 升级 LeakCanary 版本 2.11 -> 2.12
* `依赖` 升级 Android Analytics 版本 14.2.0 -> 14.3.0
* `依赖` 升级 Gradle 版本 8.2-milestone-1 -> 8.2

# v6.3.1

###### 2023/05/26

* `新增` 发布通知权限及主页抽屉开关 _[`issue #55`](https://github.com/SuperMonster003/AutoJs6/issues/55)_
* `新增` UI 模式支持简单的 Android 布局解析 (参阅 示例代码 > 布局 > 简单安卓布局)
* `新增` UI 模式增加 console/imagebutton/ratingbar/switch/textclock/togglebutton 等控件
* `新增` UI 模式控件的颜色色值支持 [OmniColor](https://supermonster003.github.io/AutoJs6-Documentation/#/omniTypes?id=omnicolor) 类型 (如 color="orange")
* `新增` UI 模式的控件完全支持 attr 方法设置控件属性 (如 ui.text.attr('color', 'blue'))
* `新增` UI 模式控件支持布尔类型属性值的缺省形式 (如 clickable="true" 可简写为 clickable 或 isClickable)
* `新增` button 控件支持 isColored 及 isBorderless 布尔类型属性
* `新增` console.resetGlobalLogConfig 方法, 用于重置全局日志配置
* `新增` web.newWebSocket 方法, 用于创建 WebSocket 实例 (参阅 项目文档 > [万维网](https://supermonster003.github.io/AutoJs6-Documentation/#/web?id=m-newwebsocket))
* `修复` 文件管理器的文件夹排序异常
* `修复` floaty 模块构建的浮动窗口无法调节样式及位置的问题 _[`issue #60`](https://github.com/SuperMonster003/AutoJs6/issues/60)_
* `修复` floaty 模块构建的浮动窗口与系统状态栏重叠的问题
* `修复` http.postMultipart 方法功能异常 _[`issue #56`](https://github.com/SuperMonster003/AutoJs6/issues/56)_
* `修复` Android 7.x 无法运行任何脚本的问题 _[`issue #61`](https://github.com/SuperMonster003/AutoJs6/issues/61)_
* `修复` sign.property 文件不存在时无法构建项目的问题
* `修复` 高版本系统 AutoJs6 置于后台时可能因无前台通知权限而崩溃的问题 (API >= 33)
* `修复` 调用 console.show 方法后日志窗口点击 FAB 按钮无法清空日志的问题
* `修复` 代码编辑器调试时出现的 prototype 空指针异常
* `修复` 代码编辑器运行脚本时在缓存文件夹运行临时脚本而非先保存再在原始位置运行以避免可能的脚本内容丢失问题
* `修复` 调整布局层次分析的层级色条宽度避免层级过多时控件名称无法显示的问题 _[`issue #46`](https://github.com/SuperMonster003/AutoJs6/issues/46)_
* `优化` 布局分析浮动窗口增加退出按钮以关闭窗口 _[`issue #63`](https://github.com/SuperMonster003/AutoJs6/issues/63)_
* `优化` 脚本绝对路径使用简称形式以缩减文本长度并增加可读性
* `优化` 将 Error 替换为 Exception 避免出现异常时 AutoJs6 应用崩溃
* `优化` 视图 (View) 绑定方式由 ButterKnife 迁移至 View Binding _[`issue #48`](https://github.com/SuperMonster003/AutoJs6/issues/48)_
* `优化` 服务端模式非正常关闭时将于 AutoJs6 启动时自动开启 _[`issue #64`](https://github.com/SuperMonster003/AutoJs6/issues/64)_
* `优化` 客户端模式非正常关闭时将于 AutoJs6 启动时按最近一次的历史地址自动连接
* `依赖` 升级 LeakCanary 版本 2.10 -> 2.11
* `依赖` 升级 Android Material 版本 1.8.0 -> 1.9.0
* `依赖` 升级 AndroidX WebKit 版本 1.6.1 -> 1.7.0
* `依赖` 升级 OkHttp3 版本 3.10.0 -> 5.0.0-alpha.9 -> 5.0.0-alpha.11
* `依赖` 升级 MLKit Text Recognition Chinese 版本 16.0.0-beta6 -> 16.0.0

# v6.3.0

###### 2023/04/29

* `新增` ocr 模块, 用于光学字符识别 (参阅 项目文档 > [光学字符识别](https://supermonster003.github.io/AutoJs6-Documentation/#/ocr)) _[`issue #8`](https://github.com/SuperMonster003/AutoJs6/issues/8)_
* `新增` notice 模块, 用于发送消息通知 (参阅 项目文档 > [消息通知](https://supermonster003.github.io/AutoJs6-Documentation/#/notice))
* `新增` s13n 模块, 用于数据标准化 (参阅 项目文档 > [标准化](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `新增` Color 类, 用于颜色对象的创建及操作 (参阅 项目文档 > [颜色类](https://supermonster003.github.io/AutoJs6-Documentation/#/colorType))
* `新增` colors.setPaintColor 方法, 用于设置 android.graphics.Paint 画笔颜色 (参阅 项目文档 > [颜色](https://supermonster003.github.io/AutoJs6-Documentation/#/color?id=m-setpaintcolor))
* `新增` 应用前台运行时保持屏幕常亮的功能及设置选项
* `新增` 独立文档启动器, 用于阅读应用文档 (支持在设置页面隐藏或显示)
* `修复` colors.toString 方法功能异常
* `修复` colors.material 颜色空间的颜色常量赋值错误
* `修复` app.openUrl 方法自动添加协议前缀功能异常
* `修复` app.viewFile/editFile 在参数对应文件不存在时的行为异常
* `修复` pickup 方法的回调函数无法被调用的问题
* `修复` bounds/boundsInside/boundsContains 选择器无法正常筛选狭义空矩形 (如边界倒置矩形) _[`issue #49`](https://github.com/SuperMonster003/AutoJs6/issues/49)_
* `修复` 无障碍服务较大概率出现服务异常的问题 (试修)
* `修复` 布局分析显示的控件信息 bounds 属性值负数符号被替换为逗号的问题
* `修复` 更换主题或修改语言后点击或长按主页文档标签将导致应用崩溃的问题
* `修复` 代码编辑器双指缩放调节字体大小时可能出现抖动的问题
* `修复` 构建脚本中部分依赖源无法下载的问题 (已全部整合) _[`issue #40`](https://github.com/SuperMonster003/AutoJs6/issues/40)_
* `修复` Tasker 无法添加 AutoJs6 操作插件 (Action Plugin) 的问题 (试修) _[`issue #41`](https://github.com/SuperMonster003/AutoJs6/issues/41)_
* `修复` 高版本 JDK 编译项目时 ButterKnife 注解无法解析资源 ID 的问题 _[`issue #48`](https://github.com/SuperMonster003/AutoJs6/issues/48)_
* `修复` images.medianBlur 的 size 参数使用方式与文档不符的问题
* `修复` engines 模块显示脚本全称时文件名与扩展名之间句点符号丢失的问题
* `修复` 加权 RGB 距离检测算法内部实现可能存在的计算失误 (试修)
* `修复` console 模块的浮动窗口相关方法无法在 show 方法之前使用的问题
* `修复` console.setSize 等方法可能无法生效的问题 _[`issue #50`](https://github.com/SuperMonster003/AutoJs6/issues/50)_
* `修复` UI 模式的日期选择控件 minDate 及 maxDate 属性无法正确解析日期格式的问题
* `修复` 运行脚本后快速切换到主页 "任务" 标签页面将出现两个相同运行中任务的问题
* `修复` 文件管理器从其他页面返回时页面状态可能被重置的问题 _[`issue #52`](https://github.com/SuperMonster003/AutoJs6/issues/52)_
* `修复` 文件管理器排序状态与图标显示状态不符的问题
* `优化` 文件管理器增加文件及文件夹修改时间显示
* `优化` 文件管理器排序类型支持状态记忆
* `优化` README.md 添加项目编译构建小节与脚本开发辅助小节 _[`issue #33`](https://github.com/SuperMonster003/AutoJs6/issues/33)_
* `优化` Gradle 构建脚本支持 JDK 版本主动降级 (fallback)
* `优化` Gradle 构建脚本支持根据平台类型及版本自动选择合适的构建工具版本 (程度有限)
* `优化` images 模块相关方法的区域 (region) 选项参数支持更多传入方式 (参阅 项目文档 > [全能类型](https://supermonster003.github.io/AutoJs6-Documentation/#/omniTypes?id=omniregion))
* `优化` app.startActivity 页面简写参数增加 pref/homepage/docs/about 等形式的支持
* `优化` web 模块的全局方法挂载到模块本身以增强可用性 (参阅 项目文档 > [万维网](https://supermonster003.github.io/AutoJs6-Documentation/#/web))
* `优化` web.newInjectableWebView 方法内部默认实现部分常用的 WebView 设置选项
* `优化` colors 模块添加多种转换方法及工具方法并添加更多静态常量以及可直接作为参数的颜色名称
* `优化` console 模块添加多种控制台浮动窗口的样式配置方法并支持 build 构建器统一配置窗口样式
* `优化` 控制台浮动窗口支持拖动标题区域移动窗口位置
* `优化` 控制台浮动窗口支持脚本结束后自动延迟关闭
* `优化` 控制台浮动窗口及其 Activity 活动窗口支持双指缩放调整字体大小
* `优化` http 模块相关方法支持超时选项参数 (timeout)
* `依赖` 本地化 Auto.js APK Builder 版本 1.0.3
* `依赖` 本地化 MultiLevelListView 版本 1.1
* `依赖` 本地化 Settings Compat 版本 1.1.5
* `依赖` 本地化 Enhanced Floaty 版本 0.31
* `依赖` 附加 MLKit Text Recognition Chinese 版本 16.0.0-beta6
* `依赖` 升级 Gradle 版本 8.0-rc-1 -> 8.2-milestone-1
* `依赖` 升级 Android Material 版本 1.7.0 -> 1.8.0
* `依赖` 升级 Glide 版本 4.14.2 -> 4.15.1
* `依赖` 升级 Joda Time 版本 2.12.2 -> 2.12.5
* `依赖` 升级 Android Analytics 版本 14.0.0 -> 14.2.0
* `依赖` 升级 AndroidX WebKit 版本 1.5.0 -> 1.6.1
* `依赖` 升级 AndroidX RecyclerView 版本 1.2.1 -> 1.3.0
* `依赖` 升级 Zip4j 版本 2.11.2 -> 2.11.5
* `依赖` 升级 JUnit Jupiter 版本 5.9.2 -> 5.9.3
* `依赖` 升级 AndroidX Annotation 版本 1.5.0 -> 1.6.0
* `依赖` 升级 Jackson DataBind 版本 2.14.1 -> 2.14.2
* `依赖` 升级 Desugar JDK Libs 版本 2.0.0 -> 2.0.3

# v6.2.0

###### 2023/01/21

* `新增` 重新设计及编写项目文档 (部分完成)
* `新增` 西班牙语/法语/俄语/阿拉伯语/日语/韩语/英语/繁体中文等多语言适配
* `新增` 工作路径设置选项增加路径选择/历史记录/默认值智能提示等功能
* `新增` 文件管理器支持逐级跳转至上级目录 (直至 "内部存储" 目录)
* `新增` 文件管理器支持将任意目录快捷设置为工作路径
* `新增` 版本更新支持忽略及已忽略记录管理
* `新增` 代码编辑器支持双指缩放调节字体大小
* `新增` UiSelector#idHex 选择器, 用于按十六进制控件 ID 筛选 (参阅 项目文档 > [选择器](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType))
* `新增` UiSelector#action 选择器, 用于按控件支持的动作筛选 (参阅 项目文档 > [选择器](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType))
* `新增` UiSelector#xxxMatch 等 Match 系列选择器, 用于正则表达式匹配 (参阅 项目文档 > [选择器](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType))
* `新增` UiSelector#pickup 拾取选择器, 用于组合条件获取控件 (参阅 项目文档 > [选择器](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType)) _[`issue #22`](https://github.com/SuperMonster003/AutoJs6/issues/22)_
* `新增` UiObject#detect 方法, 用于控件探测 (参阅 项目文档 > [控件节点](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType))
* `新增` UiObject#compass 方法, 用于控件导航 (参阅 项目文档 > [控件节点](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType)) _[`issue #23`](https://github.com/SuperMonster003/AutoJs6/issues/23)_
* `新增` wait 全局方法, 用于条件等待 (参阅 项目文档 > [全局对象](https://supermonster003.github.io/AutoJs6-Documentation/#/global?id=m-wait))
* `新增` cX/cY/cYx 全局方法, 用于坐标缩放 (参阅 项目文档 > [全局对象](https://supermonster003.github.io/AutoJs6-Documentation/#/global?id=m-cx))
* `新增` App 全局类型, 用于应用枚举 (参阅 项目文档 > [应用枚举类](https://supermonster003.github.io/AutoJs6-Documentation/#/appType))
* `新增` i18n 模块, 用于 JavaScript 多语言处理 (基于 banana-i18n) (参阅 项目文档 > 国际化)
* `修复` 软件语言切换后可能导致的页面文字闪变及部分页面按钮功能异常
* `修复` 工作路径为一个项目时软件启动后不显示项目工具栏的问题
* `修复` 工作路径可能跟随软件语言切换而自动改变的问题 _[`issue #19`](https://github.com/SuperMonster003/AutoJs6/issues/19)_
* `修复` 定时任务启动延时显著 (试修) _[`issue #21`](https://github.com/SuperMonster003/AutoJs6/issues/21)_
* `修复` JavaScript 模块名被覆盖声明时导致存在依赖关系的内部模块无法正常使用的问题 _[`issue #29`](https://github.com/SuperMonster003/AutoJs6/issues/29)_
* `修复` 高版本安卓系统点击快速设置面板中相关图标后面板可能无法自动收起的问题 (试修) _[`issue #7`](https://github.com/SuperMonster003/AutoJs6/issues/7)_
* `修复` 高版本安卓系统可能出现部分页面与通知栏区域重叠的问题
* `修复` Android 10+ 无法正常运行有关设置画笔颜色的示例代码的问题
* `修复` 示例代码 "音乐管理器" 更正文件名为 "文件管理器" 并恢复正常功能
* `修复` 文件管理器下拉刷新时可能出现定位漂移的问题
* `修复` ui 模块作用域绑定错误导致部分基于 UI 的脚本无法访问组件属性的问题
* `修复` 录制脚本后的输入文件名对话框可能因外部区域点击导致已录制内容丢失的问题
* `修复` 文档中部分章节标题超出屏幕宽度时无法自动换行造成内容丢失的问题
* `修复` 文档中的示例代码区域无法正常左右滑动的问题
* `修复` 文档页面下拉刷新时表现异常且无法撤销刷新操作的问题 (试修)
* `修复` 应用初始安装后主页抽屉夜间模式开关联动失效的问题
* `修复` 系统夜间模式开启时应用启动后强制开启夜间模式的问题
* `修复` 夜间模式开启后已设置的主题色可能无法生效的问题
* `修复` 夜间模式下部分设置选项文字与背景色相同而无法辨识的问题
* `修复` Android 7.x 系统在夜间模式关闭时导航栏按钮难以辨识的问题
* `修复` 关于页面功能按钮文本长度过大导致文本显示不完全的问题
* `修复` 主页抽屉设置项标题长度过大导致文本与按钮重叠的问题
* `修复` 主页抽屉权限开关在提示消息对话框消失后可能出现状态未同步的问题
* `修复` Root 权限修改主页抽屉权限开关失败时未继续弹出 ADB 工具对话框的问题
* `修复` Root 权限显示指针位置在初次使用时提示无权限的问题
* `修复` 图标选择页面的图标元素排版异常
* `修复` 代码编辑器启动时可能因夜间模式设置导致闪屏的问题 (试修)
* `修复` 代码编辑器设置字体大小时可用最大值受限的问题
* `修复` 部分安卓系统脚本运行结束时日志中无法统计运行时长的问题
* `修复` 使用浮动按钮菜单关闭按钮后重启应用时浮动按钮依然显示的问题
* `修复` 布局层次分析时长按列表项可能导致弹出菜单溢出下方屏幕的问题
* `修复` http.post 等方法可能出现的请求未关闭异常
* `修复` colors.toString 方法在 Alpha 通道为 0 时其通道信息在结果中丢失的问题
* `优化` 重定向 Auto.js 4.x 版本的公有类以实现尽可能的向下兼容 (程度有限)
* `优化` 合并全部项目模块避免可能的循环引用等问题 (临时移除 inrt 模块)
* `优化` Gradle 构建配置从 Groovy 迁移到 KTS
* `优化` Rhino 异常消息增加多语言支持
* `优化` 主页抽屉权限开关仅在开启时弹出提示消息
* `优化` 主页抽屉布局紧贴于状态栏下方避免顶部颜色条的低兼容性
* `优化` 客户端及服务端建立连接后在主页抽屉显示对应设备的 IP 地址
* `优化` 检查更新/下载更新/更新提示功能兼容 Android 7.x 系统
* `优化` 重新设计设置页面 (迁移至 AndroidX)
* `优化` 设置页面支持长按设置选项获取详细信息
* `优化` 夜间模式增加 "跟随系统" 设置选项 (Android 9+)
* `优化` 应用启动画面适配夜间模式
* `优化` 主题色增加更多 Material Design Color (材料设计颜色) 选项
* `优化` 主页搜索框的提示文本颜色适配夜间模式
* `优化` 对话框/文本/FAB/AppBar/列表项等部件适配夜间模式
* `优化` 应用图标增加数字标识以提升多个开源版本共存用户的使用体验
* `优化` 文件管理器/任务面板等列表项图标适当轻量化并适配主题色
* `优化` 文档/设置/关于/主题色/布局分析等页面及浮动按钮菜单适配夜间模式
* `优化` 点击浮动按钮布局分析按钮直接进行布局范围分析
* `优化` 布局分析主题自适应 (浮动窗口跟随应用主题, 快速设置面板跟随系统主题)
* `优化` 页面布局尽可能兼容 RTL (Right-To-Left) 布局
* `优化` 关于页面增加图标动画效果
* `优化` 关于页面版权声明文本自动更新年份信息
* `优化` 应用初始安装后自动决定并设置合适的工作目录
* `优化` 禁用文档页面双指缩放功能避免文档内容显示异常
* `优化` 任务面板列表项按相对路径简化显示任务的名称及路径
* `优化` 代码编辑器按钮文本适当缩写避免文本内容溢出
* `优化` 代码编辑器设置字体大小支持恢复默认值
* `优化` 提升浮动按钮点击响应速度
* `优化` 布局控件信息列表按可能的使用频率重新排序
* `优化` 布局控件信息点击复制时根据选择器类型自动优化输出格式
* `优化` ui.R 及 auto.R 可便捷获取 AutoJs6 的资源 ID
* `优化` 使用浮动窗口选择文件时按返回键可返回至上级目录而非直接关闭窗口
* `优化` 客户端模式连接计算机输入地址时支持数字有效性检测及点分符号自动转换
* `优化` 部分全局对象及内置模块增加覆写保护 (参阅 项目文档 > 全局对象 > [覆写保护](https://supermonster003.github.io/AutoJs6-Documentation/#/global?id=%e8%a6%86%e5%86%99%e4%bf%9d%e6%8a%a4))
* `优化` importClass 和 importPackage 支持字符串参数及不定长参数
* `优化` ui.run 支持出现异常时打印栈追踪信息
* `优化` app 模块中与操作应用相关的方法支持 App 类型参数及应用别名参数
* `优化` app.startActivity 等支持 url 选项参数 (参阅 示例代码 > 应用 > 意图)
* `优化` dialogs 模块中与异步回调相关的方法支持省略预填参数
* `优化` device 模块获取 IMEI 或硬件序列号失败时返回 null 而非抛出异常
* `优化` 提升 console.show 显示的日志浮动窗口文字亮度以增强内容辨识度
* `优化` ImageWrapper#saveTo 支持相对路径保存图像文件
* `优化` 重新设计 colors 全局对象并增加 HSV/HSL 等色彩模式支持 (参阅 项目文档 > [颜色](https://supermonster003.github.io/AutoJs6-Documentation/#/color))
* `依赖` 本地化 Android Job 版本 1.4.3
* `依赖` 本地化 Android Plugin Client SDK For Locale 版本 9.0.0
* `依赖` 本地化 GitHub API 版本 1.306
* `依赖` 附加 JCIP Annotations 版本 1.0
* `依赖` 附加 AndroidX WebKit 版本 1.5.0
* `依赖` 附加 Commons IO 版本 2.8.0
* `依赖` 附加 Desugar JDK Libs 版本 2.0.0
* `依赖` 附加 Jackson DataBind 版本 2.13.3
* `依赖` 附加 Jaredrummler Android Device Names 版本 2.1.0
* `依赖` 附加 Jaredrummler Animated SVG View 版本 1.0.6
* `依赖` 替换 Jrummyapps ColorPicker 版本 2.1.7 为 Jaredrummler ColorPicker 版本 1.1.0
* `依赖` 升级 Android SDK 版本 32 -> 33
* `依赖` 升级 Gradle 版本 7.5-rc-1 -> 8.0-rc-1
* `依赖` 升级 Gradle 构建工具版本 7.4.0-alpha02 -> 8.0.0-alpha09
* `依赖` 升级 Kotlin Gradle 插件版本 1.6.10 -> 1.8.0-RC2
* `依赖` 升级 Android Material 版本 1.6.0 -> 1.7.0
* `依赖` 升级 AndroidX Annotation 版本 1.3.0 -> 1.5.0
* `依赖` 升级 AndroidX AppCompat 版本 1.4.1 -> 1.4.2
* `依赖` 升级 Android Analytics 版本 13.3.0 -> 14.0.0
* `依赖` 升级 Gson 版本 2.9.0 -> 2.10
* `依赖` 升级 Joda Time 版本 2.10.14 -> 2.12.1
* `依赖` 升级 Kotlinx Coroutines 版本 1.6.1-native-mt -> 1.6.1
* `依赖` 升级 OkHttp3 版本 3.10.0 -> 5.0.0-alpha.7 -> 5.0.0-alpha.9
* `依赖` 升级 Zip4j 版本 2.10.0 -> 2.11.2
* `依赖` 升级 Glide 版本 4.13.2 -> 4.14.2
* `依赖` 升级 JUnit Jupiter 版本 5.9.0 -> 5.9.1

# v6.1.1

###### 2022/05/31

* `新增` 检查更新/下载更新/更新提示功能 (参阅 设置页面) (暂不支持 Android 7.x 系统)
* `修复` 应用在 Android 10 系统无法读写外部存储的问题 _[`issue #17`](https://github.com/SuperMonster003/AutoJs6/issues/17)_
* `修复` 代码编辑器长按时可能导致应用崩溃的问题 _[`issue #18`](https://github.com/SuperMonster003/AutoJs6/issues/18)_
* `修复` 代码编辑器长按菜单 "删除行" 和 "复制行" 功能无效的问题
* `修复` 代码编辑器选项菜单中 "粘贴" 功能缺失的问题
* `优化` 部分异常消息字符串资源化 (en/zh)
* `优化` 调整内容未保存对话框的按钮布局并增加颜色区分
* `依赖` 附加 GitHub API 版本 1.306
* `依赖` 替换 retrofit2-rxjava2-adapter 版本 1.0.0 为 adapter-rxjava2 版本 2.9.0

# v6.1.0

###### 2022/05/26 - 包名变更, 谨慎升级

* `提示` 修改应用包名为 org.autojs.autojs6 避免与开源 Auto.js 应用包名冲突
* `新增` 主页抽屉增加 "投影媒体权限" 开关 (Root/ADB 方式) (开关状态检测为实验性)
* `新增` 文件管理器支持显示隐藏文件和文件夹 (参阅 设置页面)
* `新增` 强制 Root 检查功能 (参阅 设置页面及示例代码)
* `新增` autojs 模块, 用于获取及操作 AutoJs6 相关信息 (参阅 示例代码 > AutoJs6)
* `新增` tasks 模块, 用于管理定时任务 (参阅 示例代码 > 任务)
* `新增` console.launch 方法, 用于打开日志页面
* `新增` util.morseCode 工具, 用于摩斯电码处理 (参阅 示例代码 > 工具 > 摩斯电码)
* `新增` util.versionCodes 工具, 用于查询安卓版本信息 (参阅 示例代码 > 工具 > 安卓版本信息查询)
* `新增` util.getClass 等方法, 用于获取 Java 类及类名 (参阅 示例代码 > 工具 > 获取类与类名)
* `新增` timers.setIntervalExt 方法, 用于条件周期执行 (参阅 示例代码 > 定时器 > 条件周期执行)
* `新增` colors.toInt/rgba 等方法, 用于颜色转换 (参阅 示例代码 > 图像与颜色 > 基本颜色转换)
* `新增` automator.isServiceRunning/ensureService 方法, 用于检查及确保无障碍服务可用
* `新增` automator.lockScreen 等方法, 用于 Android 9 新增的无障碍操作 (参阅 示例代码 > 无障碍服务 > Android 9 新增)
* `新增` automator.headsethook 等方法, 用于 Android 11 新增的无障碍操作 (参阅 示例代码 > 无障碍服务 > Android 11 新增)
* `新增` automator.captureScreen 方法, 用于获取无障碍服务屏幕截图 (参阅 示例代码 > 无障碍服务 > 获取屏幕截图)
* `新增` dialogs.build 方法支持 animation, linkify 等选项参数 (参阅 示例代码 > 对话框 > 个性化对话框)
* `修复` dialogs.build 方法 inputHint, itemsSelectedIndex 等选项参数功能异常
* `修复` JsDialog#on('multi_choice') 回调参数功能异常
* `修复` UiObject#parent().indexInParent() 总是返回 -1 的问题 _[`issue #16`](https://github.com/SuperMonster003/AutoJs6/issues/16)_
* `修复` Promise.resolve() 返回的 Thenable 在临近脚本结束时可能不被调用的问题
* `修复` 包名或类名中可能的拼写失误 (boardcast -> broadcast/auojs -> autojs)
* `修复` images.requestScreenCapture 方法在高版本安卓系统可能导致应用崩溃的问题 (API >= 31)
* `修复` 多个脚本实例同时调用 images.requestScreenCapture 方法时可能导致应用崩溃的问题
* `修复` 调用 new RootAutomator() 可能出现的假死问题
* `优化` RootAutomator 在无 Root 权限时将无法实例化
* `优化` 重新设计 "关于应用与开发者" 页面
* `优化` 重构全部内置 JavaScript 模块
* `优化` 重构全部 Gradle 构建脚本并增加公共配置脚本 (config.gradle)
* `优化` Gradle 构建工具支持版本号自动管理及构建文件自动命名
* `优化` Gradle 构建工具增加 task 支持附加 CRC32 摘要到构建文件 (appendDigestToReleasedFiles)
* `优化` shell 方法将调用异常写入返回结果, 不再直接抛出异常 (无需 try/catch)
* `优化` 使用 Rhino 内置的 JSON 替代原 json2 模块
* `优化` auto.waitFor 方法支持超时参数
* `优化` threads.start 方法支持箭头函数参数
* `优化` console.trace 方法支持日志等级参数 (参阅 示例代码 > 控制台 > 打印调用栈)
* `优化` 控制台字体采用 Material Color 增强普通及夜间主题下的字体可读性
* `优化` device.vibrate 方法支持模式振动及摩斯电码振动 (参阅 示例代码 > 设备 > 模式振动/摩斯电码振动)
* `优化` 外部存储读写权限适配高版本安卓系统 (API >= 30)
* `优化` 保存 ImageWrapper 所有实例弱引用并在脚本结束时自动回收 (实验性)
* `依赖` 附加 CircleImageView 版本 3.1.0
* `依赖` 升级 Android Analytics 版本 13.1.0 -> 13.3.0
* `依赖` 升级 Gradle 构建工具版本 7.3.0-alpha06 -> 7.4.0-alpha02
* `依赖` 升级 Android Job 版本 1.4.2 -> 1.4.3
* `依赖` 升级 Android Material 版本 1.5.0 -> 1.6.0
* `依赖` 升级 CrashReport 版本 2.6.6 -> 4.0.4
* `依赖` 升级 Glide 版本 4.13.1 -> 4.13.2
* `依赖` 升级 Joda Time 版本 2.10.13 -> 2.10.14
* `依赖` 升级 Kotlin Gradle 插件版本 1.6.10 -> 1.6.21
* `依赖` 升级 Kotlinx Coroutines 版本 1.6.0 -> 1.6.1-native-mt
* `依赖` 升级 LeakCanary 版本 2.8.1 -> 2.9.1
* `依赖` 升级 OkHttp3 版本 5.0.0-alpha.6 -> 5.0.0-alpha.7
* `依赖` 升级 Rhino 引擎版本 1.7.14 -> 1.7.15-SNAPSHOT
* `依赖` 升级 Zip4j 版本 2.9.1 -> 2.10.0
* `依赖` 移除 Groovy JSON 版本 3.0.8
* `依赖` 移除 Kotlin Stdlib JDK7 版本 1.6.21

# v6.0.3

###### 2022/03/19

* `新增` 多语言切换功能 (尚不完善)
* `新增` recorder 模块, 用于计时 (参阅 示例代码 > 计时器)
* `新增` 无障碍服务支持使用 "修改安全设置权限" 自动启用, 并提供对应设置开关
* `修复` 点击快速设置面板中相关图标后面板未自动收起的问题 (试修) _[`issue #7`](https://github.com/SuperMonster003/AutoJs6/issues/7)_
* `修复` toast 使用强制显示参数时可能导致 AutoJs6 崩溃的问题
* `修复` Socket 传输数据头部信息不完整时可能导致 AutoJs6 崩溃的问题
* `优化` 启动或重启 AutoJs6 时根据选项设置自动开启无障碍服务
* `优化` 开启浮动按钮开关时尝试自动开启无障碍服务
* `优化` 所有资源文件补全元素对应的英文翻译
* `优化` 调整主页抽屉布局并减小条目间距
* `优化` 主页抽屉增加前台服务状态开关的同步
* `优化` 主页抽屉展开时立即按需同步开关状态
* `优化` 显示指针位置增加状态检测及结果提示
* `优化` 支持 64 位操作系统 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `优化` 浮动按钮初始化时同时应用透明度设置 (无需点击后再应用透明度)
* `优化` 重置文件内容时增加是否为示例代码文件的检测并增加结果提示
* `优化` 转移打包插件下载地址 GitHub -> JsDelivr
* `依赖` 附加 Zeugma Solutions LocaleHelper 版本 1.5.1
* `依赖` 升级 Android SDK 版本 31 -> 32
* `依赖` 升级 Kotlinx Coroutines 版本 1.6.0-native-mt -> 1.6.0
* `依赖` 升级 OpenCV 版本 3.4.3 -> 4.5.4 -> 4.5.5 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `依赖` 升级 OkHttp3 版本 3.10.0 -> 5.0.0-alpha.4 -> 5.0.0-alpha.6
* `依赖` 升级 Gradle 构建工具版本 7.2.0-beta01 -> 7.3.0-alpha06
* `依赖` 升级 Auto.js-ApkBuilder 版本 1.0.1 -> 1.0.3
* `依赖` 升级 Glide Compiler 版本 4.12.0 -> 4.13.1
* `依赖` 升级 Gradle 版本 7.4-rc-2 -> 7.4.1
* `依赖` 升级 Gson 版本 2.8.9 -> 2.9.0
* `依赖` 降级 Android Material 版本 1.6.0-alpha02 -> 1.5.0

# v6.0.2

###### 2022/02/05

* `新增` images.bilateralFilter 方法, 用于图像双边滤波
* `修复` 多次调用 toast 只生效最后一次调用的问题
* `修复` toast.dismiss 方法可能无效的问题
* `修复` 客户端模式及服务端模式开关可能无法正常工作的问题
* `修复` 客户端模式及服务端模式开关状态不能正常刷新的问题
* `修复` Android 7.x 解析 UI 模式 text 元素异常 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`issue #4`](https://github.com/SuperMonster003/AutoJs6/issues/4)_ _[`issue #9`](https://github.com/SuperMonster003/AutoJs6/issues/9)_
* `优化` 忽略 sleep 方法抛出的 ScriptInterruptedException 异常
* `依赖` 附加 AndroidX AppCompat (Legacy) 版本 1.0.2
* `依赖` 升级 AndroidX AppCompat 版本 1.4.0 -> 1.4.1
* `依赖` 升级 AndroidX Preference 版本 1.1.1 -> 1.2.0
* `依赖` 升级 Rhino 引擎版本 1.7.14-SNAPSHOT -> 1.7.14
* `依赖` 升级 OkHttp3 版本 3.10.0 -> 5.0.0-alpha.3 -> 5.0.0-alpha.4
* `依赖` 升级 Android Material 版本 1.6.0-alpha01 -> 1.6.0-alpha02
* `依赖` 升级 Gradle 构建工具版本 7.2.0-alpha06 -> 7.2.0-beta01
* `依赖` 升级 Gradle 版本 7.3.3 -> 7.4-rc-2

# v6.0.1

###### 2022/01/01

* `新增` 连接 VSCode 插件支持客户端 (LAN) 及服务端 (LAN/ADB) 方式 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` base64 模块, 用于 Base64 编解码 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` isInteger/isNullish/isObject/isPrimitive/isReference 全局方法, 用于类型判断
* `新增` Object.getOwnPropertyDescriptors 兼容实现 (polyfill)
* `新增` Array.prototype.flat 兼容实现 (polyfill)
* `优化` global.sleep 方法支持随机范围及负数参数
* `优化` global.toast 方法支持时长设置, 强制覆盖及 dismiss 操作
* `优化` 包名对象全局化 (okhttp3/androidx/de)
* `依赖` 升级 Android Material 版本 1.5.0-beta01 -> 1.6.0-alpha01
* `依赖` 升级 Gradle 构建工具版本 7.2.0-alpha04 -> 7.2.0-alpha06
* `依赖` 升级 Kotlinx Coroutines 版本 1.5.2-native-mt -> 1.6.0-native-mt
* `依赖` 升级 Kotlin Gradle 插件版本 1.6.0 -> 1.6.10
* `依赖` 升级 Gradle 版本 7.3 -> 7.3.3

# v6.0.0

###### 2021/12/01

* `新增` 主页抽屉底部增加重启应用按钮
* `新增` 主页抽屉增加 "忽略电池优化"/"显示在其他应用上层" 等开关
* `修复` 应用初始安装后部分区域主题颜色渲染异常的问题
* `修复` sign.property 文件不存在时无法构建项目的问题
* `修复` 定时任务面板一次性任务的月份存取错误
* `修复` 应用设置页面开关颜色不随主题变更的问题
* `修复` 无法识别打包插件及打包插件下载地址无效的问题
* `修复` 主页抽屉 "查看使用情况权限" 开关状态可能不同步的问题
* `修复` TemplateMatching.fastTemplateMatching 潜在的 Mat 内存泄漏问题
* `优化` ViewUtil.getStatusBarHeight 提升兼容性
* `优化` 主页抽屉移除用户登录相关模块并移除布局占位
* `优化` 主页移除社区及市场标签页面并优化布局对齐方式
* `优化` 修改一些设置选项的默认开关状态
* `优化` 关于页面增加 SinceDate 并优化 Copyright 显示
* `优化` 升级 JSON 模块至 2017-06-12 版本并整合 cycle.js
* `优化` 移除 Activity 前置时的自动检查更新功能并移除检查更新相关按钮
* `优化` AppOpsKt#isOpPermissionGranted 内部代码逻辑
* `优化` ResourceMonitor 使用 ReentrantLock 增强安全性 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `优化` 使用 Maven Central 等仓库替换 JCenter 仓库
* `优化` 抽离并移除重复的本地库文件
* `依赖` 本地化 CrashReport 版本 2.6.6
* `依赖` 本地化 MutableTheme 版本 1.0.0
* `依赖` 附加 AndroidX Preference 版本 1.1.1
* `依赖` 附加 AndroidX SwipeRefreshLayout 版本 1.1.0
* `依赖` 升级 Android SDK 版本 28 -> 30 -> 31
* `依赖` 升级 Android Analytics 版本 7.0.0 -> 13.1.0
* `依赖` 升级 Android Annotations 版本 4.5.2 -> 4.8.0
* `依赖` 升级 Gradle 构建工具版本 3.2.1 -> 4.1.0 -> 7.0.3 -> 7.2.0-alpha04
* `依赖` 升级 Android Job 版本 1.2.6 -> 1.4.2
* `依赖` 升级 Android Material 版本 1.1.0-alpha01 -> 1.5.0-beta01
* `依赖` 升级 AndroidX MultiDex 版本 2.0.0 -> 2.0.1
* `依赖` 升级 Apache Commons Lang3 版本 3.6 -> 3.12.0
* `依赖` 升级 AndroidX AppCompat 版本 1.0.2 -> 1.4.0
* `依赖` 升级 ButterKnife Gradle 插件版本 9.0.0-rc2 -> 10.2.1 -> 10.2.3
* `依赖` 升级 ColorPicker 版本 2.1.5 -> 2.1.7
* `依赖` 升级 Espresso Core 版本 3.1.1-alpha01 -> 3.5.0-alpha03
* `依赖` 升级 EventBus 版本 3.0.0 -> 3.2.0
* `依赖` 升级 Glide Compiler 版本 4.8.0 -> 4.12.0
* `依赖` 升级 Gradle Build Tool 版本 29.0.2 -> 30.0.2
* `依赖` 升级 Gradle 版本 4.10.2 -> 6.5 -> 7.0.2 -> 7.3
* `依赖` 升级 Groovy-Json 插件版本 3.0.7 -> 3.0.8
* `依赖` 升级 Gson 版本 2.8.2 -> 2.8.9
* `依赖` 升级 Java 版本 8 -> 11 -> 16
* `依赖` 升级 Joda Time 版本 2.9.9 -> 2.10.13
* `依赖` 升级 JUnit 版本 4.12 -> 4.13.2
* `依赖` 升级 Kotlin Gradle 插件版本 1.3.10 -> 1.4.10 -> 1.6.0
* `依赖` 升级 Kotlinx Coroutines 版本 1.0.1 -> 1.5.2-native-mt
* `依赖` 升级 LeakCanary 版本 1.6.1 -> 2.7
* `依赖` 升级 LicensesDialog 版本 1.8.1 -> 2.2.0
* `依赖` 升级 Material Dialogs 版本 0.9.2.3 -> 0.9.6.0
* `依赖` 升级 OkHttp3 版本 3.10.0 -> 5.0.0-alpha.2 -> 5.0.0-alpha.3
* `依赖` 升级 ReactiveX RxJava2 RxAndroid 版本 2.0.1 -> 2.1.1
* `依赖` 升级 ReactiveX RxJava2 版本 2.1.2 -> 2.2.21
* `依赖` 升级 Retrofit2 Converter Gson 版本 2.3.0 -> 2.9.0
* `依赖` 升级 Retrofit2 Retrofit 版本 2.3.0 -> 2.9.0
* `依赖` 升级 Zip4j 版本 1.3.2 -> 2.9.1
* `依赖` 升级 Rhino 引擎版本 1.7.7.2 -> 1.7.13 -> 1.7.14-SNAPSHOT
* `依赖` 升级 OpenCV 版本 3.4.3 -> 4.5.4