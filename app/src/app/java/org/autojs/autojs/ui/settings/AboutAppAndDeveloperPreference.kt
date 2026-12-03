package org.autojs.autojs.ui.settings

import android.content.Context
import android.util.AttributeSet
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.theme.preference.MaterialPreference
import org.autojs.autojs6.BuildConfig

/**
 * Created by SuperMonster003 on Sep 25, 2022.
 */
class AboutAppAndDeveloperPreference : MaterialPreference {

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int, defStyleRes: Int) : super(context, attrs, defStyleAttr, defStyleRes)

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(context, attrs, defStyleAttr)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context) : super(context)

    init {
        summaryProvider = SummaryProvider<AboutAppAndDeveloperPreference> { "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})" }
    }

    override fun longClickPromptDialogHandler(d: MaterialDialog?) {
        super.longClickPromptDialogHandler(d)
        d?.contentView?.setTextIsSelectable(true)
    }

    override fun onClick() {
        AboutActivity.launch(prefContext)
        super.onClick()
    }

}
