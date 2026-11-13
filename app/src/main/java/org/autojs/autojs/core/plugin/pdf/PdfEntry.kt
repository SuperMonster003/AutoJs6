package org.autojs.autojs.core.plugin.pdf

import android.content.Context
import android.content.pm.PackageManager
import org.autojs.plugin.pdf.api.PdfActions

/**
 * The contract entry a caller binds (3-Paper PDF roadmap Q145 (b), D43, as the XLSX host of 3-Tally Sheet D60): AutoJs6 itself holding the signature permission uses
 * the signed entry; every other application (a packaged app carrying the runtime, or AutoJs6 without the permission) uses the
 * packaged entry, decided exactly as the EPUB host does. The entry fixes the service action, the permission the service must
 * require and the viewer action.
 * zh-CN: 调用方绑定的契约入口 (3-Paper PDF 路线图 Q145 (b), D43, 同 3-Tally Sheet D60 的 XLSX 宿主): 持有签名权限的 AutoJs6 本身用签名入口; 其他应用 (携带运行时的打包应用, 或没有该权限的
 * AutoJs6) 用打包入口, 判断方式与 EPUB 宿主完全相同. 入口决定服务 action, 服务必须要求的权限与查看器 action.
 */
internal enum class PdfEntry(val serviceAction: String, val permission: String, val viewerAction: String) {

    SIGNED(PdfActions.SERVICE_ACTION, PdfActions.PLUGIN_PERMISSION, PdfActions.VIEWER_ACTIVITY_ACTION),

    PACKAGED(PdfActions.PACKAGED_SERVICE_ACTION, PdfActions.PACKAGED_PERMISSION, PdfActions.PACKAGED_VIEWER_ACTIVITY_ACTION),
    ;

    companion object {

        /** Package name of the AutoJs6 host. zh-CN: AutoJs6 宿主的包名. */
        const val HOST_PACKAGE_NAME = "org.autojs.autojs6"

        /**
         * The entry of a caller named [packageName] that holds the signature permission when [pluginPermissionGranted].
         * zh-CN: 包名为 [packageName], 在 [pluginPermissionGranted] 时持有签名权限的调用方所用的入口.
         */
        fun of(packageName: String, pluginPermissionGranted: Boolean): PdfEntry =
            if (packageName == HOST_PACKAGE_NAME && pluginPermissionGranted) SIGNED else PACKAGED

        /** The entry of the application of [context]. zh-CN: [context] 所属应用的入口. */
        fun of(context: Context): PdfEntry = of(
            context.packageName,
            context.checkSelfPermission(PdfActions.PLUGIN_PERMISSION) == PackageManager.PERMISSION_GRANTED,
        )
    }
}
