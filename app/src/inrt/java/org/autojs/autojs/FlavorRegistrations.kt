package org.autojs.autojs

import android.app.Application

/**
 * The inrt copy of the start-up registrations (docs/inrt-slim/ROADMAP.md S2): a packaged application keeps the defaults of
 * the registration points (for example [org.autojs.autojs.runtime.api.ActivityShortForms.PACKAGED_APP]), so [install] does
 * nothing. The signatures match the app flavor copy.
 * zh-CN: 启动注册的 inrt 副本 (docs/inrt-slim/ROADMAP.md S2): 打包应用沿用各注册点的默认值 (例如
 * [org.autojs.autojs.runtime.api.ActivityShortForms.PACKAGED_APP]), 因此 [install] 什么也不做. 签名与 app 风味副本一致.
 */
object FlavorRegistrations {

    @JvmStatic
    fun install(@Suppress("UNUSED_PARAMETER") application: Application) = Unit

    /** A packaged application has none of the host's start-up maintenance. zh-CN: 打包应用没有宿主的启动维护. */
    @JvmStatic
    fun scheduleMaintenance(@Suppress("UNUSED_PARAMETER") application: Application) = Unit

}
