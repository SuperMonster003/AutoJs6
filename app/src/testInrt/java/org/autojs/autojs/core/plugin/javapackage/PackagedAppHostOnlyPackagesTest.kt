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

    @Test
    fun aFeatureOnlyAutoJs6HasThrows() {
        val error = assertThrows(PackagedAppUnavailableException::class.java) { PackagedAppUnavailable.check(PackagedAppFeature.PYTHON) }
        assertEquals(PackagedAppFeature.PYTHON, error.feature)
    }

}
