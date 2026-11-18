package org.autojs.autojs.core.plugin.xlsx

import android.content.Context
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.center.PluginCapabilityResolver
import org.autojs.plugin.xlsx.api.XlsxCapabilityKeys
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The host binds the installed 3-Tally Sheet plugin and reads its `getInfo` (3-Tally Sheet roadmap P1.2): discovery finds the
 * plugin, [XlsxPluginHost.probe] answers the engine, variant and capabilities the host accepts (contract version, required host
 * version, formats), the live `getCapabilities` agrees, and `xlsx.isAvailable()` is true. Skipped when the plugin is not
 * installed; the plugin's caller guard needs this host to be signed by the plugin's certificate.
 *
 * ```
 * adb shell am instrument -w -e class org.autojs.autojs.core.plugin.xlsx.XlsxPluginProbeDeviceTest org.autojs.autojs6.test/androidx.test.runner.AndroidJUnitRunner
 * ```
 *
 * zh-CN: 宿主绑定已安装的 3-Tally Sheet 插件并读取其 `getInfo` (3-Tally Sheet 路线图 P1.2): 发现找到插件, [XlsxPluginHost.probe] 应答宿主接受的
 * 引擎, 变体与能力 (契约版本, 最低宿主版本, 格式), 实时的 `getCapabilities` 与之一致, `xlsx.isAvailable()` 为 true. 未安装插件时跳过; 插件的调用方守卫
 * 要求本宿主以插件的证书签名.
 */
class XlsxPluginProbeDeviceTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun theInstalledPluginAnswersGetInfo(): Unit = runBlocking {
        assumeTrue("the 3-Tally Sheet plugin is not installed", XlsxPluginHost.queryServiceCount(context) > 0)
        val discovered = XlsxPluginHost.discover(context)
        val target = discovered.firstOrNull { it.pluginInfo != null }
            ?: throw AssertionError("no usable XLSX plugin: ${discovered.map { "${it.serviceInfo.packageName}: ${it.error?.message}" }}")
        val packageName = target.serviceInfo.packageName
        assertEquals(XlsxIds.DEFAULT_PACKAGE_NAME, packageName)

        val info = XlsxPluginHost.probe(context, packageName)
        assertEquals(XlsxIds.ENGINE, info.engine)
        assertEquals(XlsxIds.VARIANT_DEFAULT, info.variant)
        val capabilities = requireNotNull(info.capabilities)
        val requiredHost = PluginCapabilityResolver.resolveRequiresHostVersion(capabilities) ?: 0L
        assertTrue("requiresHostVersion $requiredHost", requiredHost >= XlsxIds.REQUIRED_HOST_VERSION_CODE)
        val peer = XlsxPluginHost.peerOf(capabilities)
        // Contract version 2 (3-Tally Sheet roadmap D243): the published plugin 1.0.0 still negotiates version 1.
        assertTrue("contract ${peer.contractVersion}", XlsxContract.supportsContractVersion(peer.contractVersion))
        assertTrue("formatsRead ${peer.formatsRead}", peer.formatsRead.containsAll(listOf(XlsxContract.FORMAT_XLSX, XlsxContract.FORMAT_CSV)))

        val live = XlsxPluginHost.getCapabilities(context)
        @Suppress("DEPRECATION")
        assertEquals(capabilities.get(XlsxCapabilityKeys.CONTRACT_VERSION), live.get(XlsxCapabilityKeys.CONTRACT_VERSION))
        assertTrue(XlsxPluginHost.isAvailable(context))

        Log.i(
            TAG,
            "XLSX_PROBE PASS package=$packageName version=${info.versionName} (${info.versionCode}) contract=${peer.contractVersion} " +
                "requiresHost=$requiredHost formatsRead=${peer.formatsRead.sorted()} formatsWrite=${peer.formatsWrite.sorted()} " +
                "features=${peer.features.sorted()} sharedMemory=${peer.sharedMemory} maxCellsFullLoad=${peer.maxCellsFullLoad}",
        )
    }

    private companion object {
        const val TAG = "XlsxPluginProbe"
    }
}
