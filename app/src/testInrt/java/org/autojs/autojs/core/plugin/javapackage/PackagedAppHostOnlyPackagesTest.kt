package org.autojs.autojs.core.plugin.javapackage

import org.autojs.autojs.runtime.exception.PackagedAppFeature
import org.autojs.autojs.runtime.exception.PackagedAppUnavailable
import org.autojs.autojs.runtime.exception.PackagedAppUnavailableException
import org.autojs.autojs6.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The packaged app template (the inrt flavor) and what it does not include (docs/inrt-slim/ROADMAP.md D43, D44, D49, P6.9,
 * P6.10): with the defaults of this flavor a script that names a class of a library only AutoJs6 includes is told so, in the
 * three shapes of the Rhino messages and through the lookup that misses it, and a feature only AutoJs6 has throws the
 * "only available in AutoJs6" error.
 *
 * zh-CN: 打包应用模板 (inrt 风味) 与它不包含的内容 (docs/inrt-slim/ROADMAP.md D43, D44, D49, P6.9, P6.10): 按本风味的默认值, 脚本引用只有
 * AutoJs6 包含的库中的类时得到说明 (Rhino 的三种消息形式, 以及经过未找到该类的查找), 只有 AutoJs6 才有的功能抛出 "只在 AutoJs6 中可用".
 */
class PackagedAppHostOnlyPackagesTest {

    private val none: (String) -> Pair<PluginJavaPackageCatalog.Entry, PluginJavaPackageState.Reason>? = { null }

    @Test
    fun thisIsThePackagedAppTemplate() {
        assertTrue(BuildConfig.isInrt)
    }

    @Test
    fun aClassOfZXingNamesTheLibraryAndTheAlternative() {
        val expected = "The Java class com.google.zxing.qrcode.QRCodeWriter belongs to ZXing, which is only available in AutoJs6, not in packaged applications. " +
            "To use ZXing, put its core jar (com.google.zxing:core) in the project and load it with runtime.loadJar: jars in the project are converted to DEX when the app is packaged."
        assertEquals(
            expected,
            PluginJavaPackageMessages.forMessage("TypeError: [JavaPackage com.google.zxing.qrcode.QRCodeWriter] is not a function, it is object.", none) { emptyList() },
        )
        assertEquals(
            expected,
            PluginJavaPackageMessages.forError(RuntimeException("Function importClass must be called with a class; had \"[JavaPackage com.google.zxing.qrcode.QRCodeWriter]\" instead."), none) { emptyList() },
        )
    }

    /** The lookup of `AndroidClassLoader` that misses a class keeps its name, which completes a message without a package. */
    @Test
    fun aMissedClassOfASmallLibraryIsNamedAfterTheLookup() {
        val name = "de.psdev.licensesdialog.LicensesDialog"
        val item = PluginJavaPackageCatalog.itemOf(name)
        assertTrue(item is PluginJavaPackageCatalog.HostOnly)
        assertNull(PluginJavaPackages.loadClass(name, item!!))
        assertTrue(PluginJavaPackages.recentMisses().contains(name))
        assertEquals(
            "The Java class de.psdev.licensesdialog.LicensesDialog belongs to LicensesDialog, which is only available in AutoJs6, not in packaged applications.",
            PluginJavaPackageMessages.forMessage("ReferenceError: \"LicensesDialog\" is not defined. (/sdcard/a.js#3)", none),
        )
    }

    /**
     * The runtime classpath of this flavor has none of the libraries and code moved to the app flavor (P6.9): a class of each
     * is not found. The bytecode gate (tools/size/inrt-excluded-packages.txt) checks that nothing refers to them.
     *
     * zh-CN: 本风味的运行时类路径上没有搬到 app 风味的库与代码 (P6.9): 每一项的类都找不到. 字节码门禁 (tools/size/inrt-excluded-packages.txt)
     * 检查没有代码引用它们.
     */
    @Test
    fun theTemplateLeavesTheseLibrariesOut() {
        listOf(
            "com.google.zxing.BarcodeFormat",
            "com.journeyapps.barcodescanner.CaptureManager",
            "de.psdev.licensesdialog.LicensesDialog",
            "org.jdeferred.impl.DeferredObject",
            "com.jaredrummler.android.colorpicker.ColorPickerDialog",
            "com.jaredrummler.android.widget.AnimatedSvgView",
            "com.wdullaer.materialdatetimepicker.date.DatePickerDialog",
            "org.autojs.plugin.packagearchive.AndroidPackageArchive",
            "org.autojs.autojs.core.companion.CompanionPackReader",
            "com.android.apksig.ApkVerifier",
            "com.mcal.apksigner.utils.KeyStoreHelper",
            "org.autojs.plugin.apkbuilder.template.ApkBuildRequest",
            "org.autojs.autojs.apkbuilder.template.RemoteApkBuildClient",
            "org.autojs.autojs.apkbuilder.keystore.KeyStoreRepository",
            "io.noties.markwon.Markwon",
            "io.noties.prism4j.Prism4j",
            "org.commonmark.parser.Parser",
            "retrofit2.Retrofit",
            "org.autojs.plugin.downloadkit.DownloadKey",
            "org.autojs.autojs.core.plugin.center.PluginCenterActivity",
            "org.autojs.autojs.network.UpdateChecker",
        ).forEach { name ->
            assertThrows(name, ClassNotFoundException::class.java) { Class.forName(name, false, javaClass.classLoader) }
        }
    }

    @Test
    fun aFeatureOnlyAutoJs6HasThrows() {
        val error = assertThrows(PackagedAppUnavailableException::class.java) { PackagedAppUnavailable.check(PackagedAppFeature.PYTHON) }
        assertEquals(PackagedAppFeature.PYTHON, error.feature)
    }

}
