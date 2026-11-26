package org.autojs.autojs.util

import android.os.Build
import org.autojs.autojs.app.GlobalAppContext
import java.util.zip.ZipFile

/**
 * Created by SuperMonster003 on Jun 1, 2022.
 * Modified by JetBrains AI Assistant (GPT-5.4) as of Mar 30, 2026.
 */
object AndroidUtils {

    // @OrderMatters by SuperMonster003 on Jun 1, 2022.
    private val mFullAbiList = listOf(
        /* 64-bit */ /* Reserved for ARMv9 :) */
        /* 64-bit */ Abi.ARM64_V8A,
        /* 64-bit */ Abi.X86_64,
        /* 64-bit */ Abi.MIPS64, // removed since NDK r17
        /* 32-bit */ Abi.MIPS, // removed since NDK r17
        /* 32-bit */ Abi.ARMEABI_V7A,
        /* 32-bit */ Abi.X86,
        /* 32-bit */ Abi.ARMEABI, // removed since NDK r17
    )

    @JvmStatic
    val deviceFilteredAbiList
        get() = mFullAbiList.filter(Build.SUPPORTED_ABIS::contains)

    /**
     * [deviceFilteredAbiList] with the ABIs of the current process first (docs/feedback-680/ROADMAP.md P27, Q161).
     *
     * Choose plugin packages with this order: on an x86_64 emulator with ARM translation the device list starts with
     * arm64-v8a, yet AutoJs6 itself usually runs as x86_64, and a native library loaded into the AutoJs6 process
     * must match the process ABI.
     *
     * zh-CN: 当前进程的 ABI 排在最前的 [deviceFilteredAbiList] (docs/feedback-680/ROADMAP.md P27, Q161). 挑选插件安装包时用这个顺序:
     * 在带 ARM 转译的 x86_64 模拟器上, 设备列表以 arm64-v8a 开头, 而 AutoJs6 自己通常以 x86_64 运行, 加载进 AutoJs6 进程的原生库必须与进程 ABI 一致.
     */
    @JvmStatic
    val processPreferredAbiList: List<String>
        get() = preferProcessAbis(deviceFilteredAbiList, processInstructionSet(GlobalAppContext.get().applicationInfo.nativeLibraryDir))

    /**
     * The ABIs whose native code the AutoJs6 process can load, in preference order ([abisOfInstructionSet] of
     * [processInstructionSet]); empty when the instruction set is unknown or cannot be read (docs/feedback-680/ROADMAP.md P31).
     * zh-CN: AutoJs6 进程能加载的原生代码的 ABI, 按优先顺序 ([processInstructionSet] 的 [abisOfInstructionSet]); 指令集未知或读不到时为空
     * (docs/feedback-680/ROADMAP.md P31).
     */
    @JvmStatic
    val processAbiList: List<String>
        get() = runCatching { abisOfInstructionSet(processInstructionSet(GlobalAppContext.get().applicationInfo.nativeLibraryDir)) }
            .getOrDefault(emptyList())

    /**
     * Instruction set of the current process, read from the last segment of `ApplicationInfo.nativeLibraryDir`,
     * or null when that segment is not an instruction set (for example `/system/lib64` of a system app).
     *
     * PackageManager names that directory after `VMRuntime.getInstructionSet(primaryCpuAbi)`, and the zygote starts the
     * app process with the same instruction set. So the segment tells the ABI the process runs as even when the native
     * bridge translates it: an arm64 process on an x86_64 emulator has `lib/arm64`, while `Build.SUPPORTED_ABIS`,
     * `Build.SUPPORTED_64_BIT_ABIS` and `Os.uname().machine` describe the device and are the same for every process.
     *
     * zh-CN: 当前进程的指令集, 取自 `ApplicationInfo.nativeLibraryDir` 的最后一段; 该段不是指令集时 (例如系统应用的 `/system/lib64`) 返回 null.
     * PackageManager 按 `VMRuntime.getInstructionSet(primaryCpuAbi)` 给这个目录命名, zygote 也以同一指令集启动应用进程,
     * 所以即使进程经原生桥转译, 这一段也能说明进程以哪种 ABI 运行: x86_64 模拟器上的 arm64 进程是 `lib/arm64`,
     * 而 `Build.SUPPORTED_ABIS`, `Build.SUPPORTED_64_BIT_ABIS` 与 `Os.uname().machine` 描述的是设备, 对所有进程都相同.
     */
    @JvmStatic
    fun processInstructionSet(nativeLibraryDir: String?): String? = nativeLibraryDir
        ?.trimEnd('/')
        ?.substringAfterLast('/')
        ?.lowercase()
        ?.takeIf { abisOfInstructionSet(it).isNotEmpty() }

    /** ABIs whose code runs natively on [instructionSet], in preference order; empty for an unknown instruction set. */
    @JvmStatic
    fun abisOfInstructionSet(instructionSet: String?): List<String> = when (instructionSet?.trim()?.lowercase()) {
        "arm64" -> listOf(Abi.ARM64_V8A)
        "arm" -> listOf(Abi.ARMEABI_V7A, Abi.ARMEABI)
        "x86_64" -> listOf(Abi.X86_64)
        "x86" -> listOf(Abi.X86)
        "riscv64" -> listOf("riscv64")
        "mips64" -> listOf(Abi.MIPS64)
        "mips" -> listOf(Abi.MIPS)
        else -> emptyList()
    }

    /** [abis] with the ABIs of [instructionSet] that it contains moved to the front; unchanged when the instruction set is unknown. */
    @JvmStatic
    fun preferProcessAbis(abis: List<String>, instructionSet: String?): List<String> =
        (abisOfInstructionSet(instructionSet).filter(abis::contains) + abis).distinct()

    /** ABI of the CPU named by `Os.uname().machine` (or `os.arch`), or null when it is not recognized. */
    @JvmStatic
    fun abiOfMachine(machine: String?): String? = when (machine?.trim()?.lowercase()) {
        "x86_64", "amd64" -> Abi.X86_64
        "i386", "i486", "i586", "i686", "x86" -> Abi.X86
        "aarch64", "arm64" -> Abi.ARM64_V8A
        "armv8l", "armv7l", "armv7a", "arm" -> Abi.ARMEABI_V7A
        "riscv64" -> "riscv64"
        else -> null
    }

    /** Whether two ABIs belong to different instruction set families (ARM, x86, ...), so one of them needs the native bridge. */
    @JvmStatic
    fun isDifferentAbiFamily(first: String, second: String): Boolean = abiFamily(first) != abiFamily(second)

    private fun abiFamily(abi: String): String = abi.lowercase().let { normalized ->
        when {
            normalized.startsWith("arm") -> "arm"
            normalized.startsWith("x86") -> "x86"
            normalized.startsWith("mips") -> "mips"
            else -> normalized
        }
    }

    @JvmStatic
    val appMainAbi: String
        get() = Build.SUPPORTED_ABIS.firstOrNull { deviceFilteredAbiList.contains(it) } ?: throw IllegalArgumentException(
            "None of the device ABIs is supported as the main ABI: [${Build.SUPPORTED_ABIS.joinToString(",")}]"
        )

    @JvmStatic
    val appSupportedAbiList: List<String>
        get() = try {
            val appApkPath = GlobalAppContext.get().applicationInfo.sourceDir
            ZipFile(appApkPath).use { zipFile ->
                zipFile.entries().asSequence().mapNotNull { entry ->
                    Regex(".*lib/(.+?)/.+").find(entry.name)?.groupValues?.get(1)
                }.toSet().toList()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }

    object Abi {
        const val ARM64_V8A = "arm64-v8a"
        const val X86_64 = "x86_64"
        const val MIPS64 = "mips64"
        const val MIPS = "mips"
        const val ARMEABI_V7A = "armeabi-v7a"
        const val X86 = "x86"
        const val ARMEABI = "armeabi"
    }

}
