# p27-diagnose.js: OpenCV 运行库诊断脚本 (feedback-680 P27.1)

用于排查 "OpenCV 插件在模拟器 (MuMu 等 x86_64 + ARM 转译环境) 上加载失败" 一类的问题 (F41). AutoJs6 6.8.0 及以后都能运行, 手机与模拟器通用.

## 群友怎么用

1. 在 AutoJs6 里新建一个脚本 (例如 `p27-diagnose.js`), 把 [p27-diagnose.js](p27-diagnose.js) 的全部内容粘贴进去并运行.
2. 运行结束后控制台最后一行是结果文件的路径, 默认在脚本所在目录, 文件名 `p27-diagnose-result.txt`; 写不了时依次改写到 `Download/`, `Android/data/org.autojs.autojs6/files/` 或应用私有目录.
3. 把这个文件 (或控制台里的全部输出) 发回群里.

## 读取的内容

| 区块 | 内容 |
| --- | --- |
| 开头 | Android 版本与 API 级别, AutoJs6 版本 |
| `[abi]` | `Build.SUPPORTED_ABIS` / `SUPPORTED_64_BIT_ABIS` / `SUPPORTED_32_BIT_ABIS`, `ro.product.cpu.abi*`, `ro.dalvik.vm.native.bridge` 等转译相关属性, `Os.uname().machine`, `os.arch`, `Process.is64Bit()`, 当前进程的指令集, 插件中心挑选安装包时的 ABI 顺序 |
| `[autojs6]` | 宿主的 `nativeLibraryDir` 与其指令集, `primaryCpuAbi`, 库目录里有没有 `libc++_shared.so`, 安装包里含哪些 ABI (区分 universal 包与单 ABI 包) |
| `[opencv-plugin]` | OpenCV 插件是否安装, 版本, 是否启用, `nativeLibraryDir`, `primaryCpuAbi`, 安装包里含哪些 ABI |
| `[translation]` | houdini / ndk_translation 转译库与 `/system/lib64/arm64/libc++_shared.so` 是否存在 |
| `[init]` | `images.initOpenCvIfNeeded()` 的结果与耗时; 失败时是完整的异常链 (每层带前几帧调用栈); 成功时再做一次 `Core.getVersionString()` 与小矩阵运算 |
| `[maps]` | 本进程已映射的 OpenCV, `libc++_shared`, 转译相关库的路径 |
| `[logcat]` | 本进程最近 60 行与 OpenCV, linker, nativeloader, 转译层有关的日志 |

不读取设备序列号, IMEI, Android ID, 机型与指纹, 账号, 已安装应用列表. Android 11 起应用安装路径里的随机段 (`/data/app/~~xxx/包名-xxx/`) 在输出里替换成 `*`.

## 开发者在设备上运行

[p27_device_check.py](p27_device_check.py) 把本脚本与最小找图用例 [p27-find-image.js](p27-find-image.js) 推到设备上运行, 取回结果, 只打印每项的通过 / 失败与关键数值, 并检查结果里没有设备序列号与 Android ID:

```
py -3.12 -I tools/feedback-680/p27_device_check.py <序列号> --label <名称> --out <目录>
```

- debug 宿主 (可 `run-as`) 把脚本放进宿主私有目录; release 宿主放 `/sdcard/Download/autojs6-p27/`, 需要宿主有 "所有文件访问权限" (模拟器上脚本自动授予, 真机不改动).
- `--host-apk APK --host-abi arm64-v8a` 可在模拟器上把 universal 包装成转译的 ARM 进程 (P27.4 用), `--plugin-apk` 安装指定的 OpenCV 插件, `--reinstall` 先卸载 (只限模拟器).
- 真机上默认不结束宿主进程 (结束会让宿主的无障碍服务失效); 需要新进程时加 `--fresh`.
- `--scripts diagnose,find,inject` 选择要跑的脚本 (默认 `diagnose,find`). `inject` 运行 [p27-inject.js](p27-inject.js): 把两种顺序的设备 ABI 列表 (`x86_64` 在前, `arm64-v8a` 在前) 注入宿主真实的 `OpenCvProcessAbiPolicy` 与 `OpenCvNativeLibraryStager`, 比较暂存出来的库的 ELF 机型与当前进程的指令集, 每种顺序输出 `MATCH` / `MISMATCH`. 它用来覆盖官方镜像复现不了的 "arm64-v8a 在前" 的顺序 (疑似 MuMu), 需要已安装 OpenCV 插件; 6.8.0 的宿主上也能运行 (按 6.8.0 的选择逻辑).

## 证据

- P27.4 修复前后对照 (临时 AVD android-32 google_apis, x86_64 + ndk_translation): `docs/feedback-680/evidence/p27.4-TMP_F680_P27_API32-6640-2026-11-26.md`.
- P27.5 redroid 可行性: `docs/feedback-680/evidence/p27.5-WSL-2026-11-26.md`.
