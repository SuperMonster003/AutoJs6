package org.autojs.autojs.util

import android.content.Context
import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.HostUi

object ConsoleUtils {

    @JvmStatic
    @JvmOverloads
    fun launch(context: Context? = GlobalAppContext.get()) = try {
        context?.let { HostUi.delegate.openLog(it) }
        true
    } catch (e: Exception) {
        e.printStackTrace()
        false
    }

}