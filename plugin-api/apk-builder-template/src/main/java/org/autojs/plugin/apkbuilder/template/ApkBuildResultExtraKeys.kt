package org.autojs.plugin.apkbuilder.template

/**
 * Keys of [ApkBuildResult.extras] that describe the content of a successful build. A plugin that reports them puts
 * both into every successful result; a result without them comes from an older plugin and says nothing either way.
 * The English sentences in [ApkBuildResult.warnings] stay as they are for logs and other callers.
 */
object ApkBuildResultExtraKeys {

    /**
     * String list ([android.os.Bundle.getStringArrayList]): project locales that the template does not provide and
     * that were therefore ignored, as BCP 47 tags in the order of the project configuration; empty when none was.
     */
    const val IGNORED_LOCALES = "ignoredLocales"

    /**
     * Boolean: "Runtime DEX Compilation" is selected in the project libraries, but the Runtime Kit of the plugin has
     * no dex-compiler add-on, so the template was packaged as it is. `false` when the library is not selected or the
     * add-on was merged.
     */
    const val DEX_COMPILER_ADDON_MISSING = "dexCompilerAddonMissing"
}
