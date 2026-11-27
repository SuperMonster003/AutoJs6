package org.autojs.autojs.execution

import android.os.Parcel
import android.os.Parcelable
import org.autojs.autojs.core.debug.ScriptDebugRequest
import org.autojs.autojs.core.ui.UiContentHost
import org.autojs.autojs.engine.NodeDebugLaunch
import org.autojs.autojs.project.ScriptConfig
import org.autojs.autojs.rhino.extension.IterableExtensions.toHashCode

/**
 * Created by Stardust on Feb 1, 2017.
 */
data class ExecutionConfig(
    var workingDirectory: String = "",
    var envPath: Array<out String> = emptyArray(),
    var intentFlags: Int = 0,
    var delay: Long = 0,
    var interval: Long = 0,
    var loopTimes: Int = 1,
    var scriptConfig: ScriptConfig = ScriptConfig(),
) : Parcelable {

    private val mArguments = HashMap<String, Any>()

    /** Monotonic host launch measurements; neither script arguments nor parcel input. */
    @JvmField var nodeLaunchStartedAtMs = 0L
    @JvmField var nodeTypeScriptPrepareMs = 0L

    /** Host-owned execution marker; never accepted from script arguments or parceled as input. */
    var agentExecutionState: AgentScriptExecutionState? = null
        internal set

    /**
     * Host-owned: the ui-mode preview root that takes the place of the Activity for this execution
     * (3-Block Compose roadmap P10.2). Never accepted from script arguments or parceled as input.
     * zh-CN: 宿主持有: 替代 Activity 承载本次执行 `ui.layout` 内容的预览根容器 (3-Block Compose 路线图 P10.2); 不从脚本参数接受, 也不参与 Parcel.
     */
    var uiContentHost: UiContentHost? = null
        internal set

    /**
     * Host-owned: the debugging request of this execution (3-Probe Debugger ROADMAP P1.7), taken by
     * [org.autojs.autojs.core.debug.DebugHooks.startExecution] when it starts. Never accepted from script arguments or parceled.
     * zh-CN: 宿主持有: 本次执行的调试请求 (3-Probe Debugger ROADMAP P1.7), 启动时由 [org.autojs.autojs.core.debug.DebugHooks.startExecution] 取走; 不从脚本参数接受, 也不参与 Parcel.
     */
    var debugRequest: ScriptDebugRequest? = null
        internal set

    /**
     * Host-owned: the Node.js debug launch this execution is (3-Probe Debugger ROADMAP P2.6, Q79), read by the Node.js
     * plugin engine. Never accepted from script arguments or parceled.
     * zh-CN: 宿主持有: 本次执行所对应的 Node.js 调试启动 (3-Probe Debugger ROADMAP P2.6, Q79), 由 Node.js 插件引擎读取; 不从脚本参数接受, 也不参与 Parcel.
     */
    var nodeDebugLaunch: NodeDebugLaunch? = null
        internal set

    val arguments: HashMap<String, Any>
        get() = mArguments

    constructor(parcel: Parcel) : this(
        parcel.readString().orEmpty(),
        parcel.createStringArray().orEmpty(),
        parcel.readInt(),
        parcel.readLong(),
        parcel.readLong(),
        parcel.readInt()
    )

    fun setArgument(key: String, `object`: Any) {
        mArguments[key] = `object`
    }

    fun getArgument(key: String): Any? {
        return mArguments[key]
    }

    fun getArguments(): Any {
        return mArguments
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as ExecutionConfig

        if (workingDirectory != other.workingDirectory) return false
        if (!envPath.contentEquals(other.envPath)) return false
        if (intentFlags != other.intentFlags) return false
        if (delay != other.delay) return false
        if (interval != other.interval) return false
        if (loopTimes != other.loopTimes) return false
        if (mArguments != other.mArguments) return false

        return true
    }

    override fun hashCode(): Int = listOf(
        workingDirectory,
        envPath,
        intentFlags,
        delay,
        interval,
        loopTimes,
        mArguments,
    ).toHashCode()

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.apply {
            writeString(workingDirectory)
            writeStringArray(envPath)
            writeInt(intentFlags)
            writeLong(delay)
            writeLong(interval)
            writeInt(loopTimes)
        }
    }

    override fun describeContents(): Int {
        return 0
    }

    // @Hint by SuperMonster003 on Jun 26, 2024.
    //  ! Compatible purpose only.
    //  ! zh-CN: 仅用于兼容.
    fun getPath() = envPath

    // @Hint by SuperMonster003 on Jun 26, 2024.
    //  ! Compatible purpose only.
    //  ! zh-CN: 仅用于兼容.
    fun setPath(path: Array<out String>) {
        envPath = path
    }

    companion object CREATOR : Parcelable.Creator<ExecutionConfig> {

        @Suppress("ConstPropertyName")
        const val tag = "execution.config"

        @JvmStatic
        fun getTag() = tag

        @JvmStatic
        val default: ExecutionConfig
            get() = ExecutionConfig()

        override fun createFromParcel(parcel: Parcel): ExecutionConfig {
            return ExecutionConfig(parcel)
        }

        override fun newArray(size: Int): Array<ExecutionConfig?> {
            return arrayOfNulls(size)
        }

    }

}
