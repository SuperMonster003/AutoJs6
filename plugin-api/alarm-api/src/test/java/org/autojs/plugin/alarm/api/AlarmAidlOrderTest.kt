package org.autojs.plugin.alarm.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Freezes the transaction order of the alarm contract (version 1): Binder transaction codes follow the declaration
 * order, so a method may only ever be appended, never inserted, removed or renamed. Version 1 declares every method of
 * plugin 1.0.0 - 1.3.0 at once (3-Chime Alarm roadmap T25), so later plugin releases add no transaction. The plugin's
 * device contract test calls `getInfo()` by its code.
 *
 * zh-CN: 冻结闹钟契约 (版本 1) 的事务顺序: Binder 事务号按声明顺序分配, 因此方法只能追加, 不能插入, 删除或改名. 版本 1 一次声明插件
 * 1.0.0 - 1.3.0 的全部方法 (3-Chime Alarm 路线图 T25), 后续插件版本不再新增事务. 插件的设备契约测试按事务号调用 `getInfo()`.
 */
class AlarmAidlOrderTest {

    @Test
    fun declaredMethodsKeepTheirFrozenOrderAndOnewayFlags() {
        val directory = locateAidlSourceDirectory()
        val actualFileNames = Files.list(directory).use { paths ->
            paths
                .filter { path -> Files.isRegularFile(path) && path.fileName.toString().endsWith(".aidl") }
                .map { path -> path.fileName.toString() }
                .sorted()
                .toList()
        }
        assertEquals(FROZEN.keys.sorted(), actualFileNames)

        FROZEN.forEach { (fileName, expected) ->
            val source = directory.resolve(fileName).toFile().readText(StandardCharsets.UTF_8)
            val declaration = parse(source)
            assertEquals("oneway flag of $fileName", expected.oneway, declaration.oneway)
            assertEquals("method order of $fileName", expected.methods, declaration.methods)
        }
    }

    private fun parse(source: String): Declaration {
        val withoutComments = source
            .replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("//.*"), "")
        val body = withoutComments.substringAfter("{").substringBeforeLast("}")
        val methods = body.split(';')
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }
        val oneway = Regex("\\boneway\\s+interface\\b").containsMatchIn(withoutComments)
        return Declaration(oneway, methods)
    }

    private fun locateAidlSourceDirectory(): Path {
        val candidates = listOf(
            Paths.get("src", "main", "aidl").resolve(AIDL_PACKAGE_PATH),
            Paths.get("plugin-api", "alarm-api", "src", "main", "aidl").resolve(AIDL_PACKAGE_PATH),
        ).map(Path::toAbsolutePath).map(Path::normalize)
        val directory = candidates.firstOrNull(Files::isDirectory)
        assertTrue("alarm AIDL source directory was not found in $candidates", directory != null)
        return checkNotNull(directory)
    }

    private data class Declaration(val oneway: Boolean, val methods: List<String>)

    private companion object {
        val AIDL_PACKAGE_PATH: Path = Paths.get("org", "autojs", "plugin", "alarm", "api")

        val FROZEN = linkedMapOf(
            "IAlarmPlugin.aidl" to Declaration(
                oneway = false,
                methods = listOf(
                    "PluginInfo getInfo()",
                    "Bundle getCapabilities()",
                    // Alarms (feature alarms, plugin 1.0.0).
                    "Bundle addAlarm(in Bundle request)",
                    "Bundle getAlarm(in Bundle request)",
                    "Bundle listAlarms(in Bundle query)",
                    "Bundle updateAlarm(in Bundle request)",
                    "Bundle removeAlarm(in Bundle request)",
                    "Bundle setAlarmEnabled(in Bundle request)",
                    "Bundle skipNext(in Bundle request)",
                    "Bundle cancelSkip(in Bundle request)",
                    "Bundle upcoming(in Bundle request)",
                    "Bundle preview(in Bundle request)",
                    "Bundle ringing(in Bundle request)",
                    "Bundle dismiss(in Bundle request)",
                    "Bundle snooze(in Bundle request)",
                    "Bundle listRingtones(in Bundle query)",
                    "Bundle importRingtone(in ParcelFileDescriptor file, in Bundle request)",
                    "Bundle registerEventCallback(IAlarmEventCallback callback, in Bundle options)",
                    "void unregisterEventCallback(IAlarmEventCallback callback)",
                    "Bundle setBindingHints(in Bundle hints)",
                    // beforeRing (feature beforeRing, plugin 1.2.0).
                    "Bundle decideBeforeRing(in Bundle decision)",
                    // Timers and stopwatch (features timers / stopwatch, plugin 1.1.0).
                    "Bundle startTimer(in Bundle request)",
                    "Bundle getTimer(in Bundle request)",
                    "Bundle listTimers(in Bundle query)",
                    "Bundle controlTimer(in Bundle request)",
                    "Bundle stopwatch(in Bundle request)",
                    // Holidays (feature holidays, plugin 1.2.0).
                    "Bundle holidayRegions(in Bundle query)",
                    "Bundle checkDate(in Bundle request)",
                    "Bundle listHolidays(in Bundle request)",
                    "Bundle holidayInfo(in Bundle query)",
                    "int refreshHolidays(in Bundle request, IAlarmProgressCallback callback)",
                    "void cancelOperation(int opId)",
                ),
            ),
            "IAlarmEventCallback.aidl" to Declaration(
                oneway = true,
                methods = listOf(
                    "void onEvent(in Bundle event)",
                ),
            ),
            "IAlarmProgressCallback.aidl" to Declaration(
                oneway = true,
                methods = listOf(
                    "void onProgress(int opId, long done, long total)",
                    "void onCompleted(int opId, in Bundle result)",
                    "void onFailed(int opId, in Bundle error)",
                ),
            ),
        )
    }
}
