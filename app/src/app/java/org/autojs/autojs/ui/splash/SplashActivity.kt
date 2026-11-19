package org.autojs.autojs.ui.splash

import android.annotation.SuppressLint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import org.autojs.autojs.core.plugin.agent.ThreeStoveAgentAttachRequestReceiver
import org.autojs.autojs.ui.BaseActivity
import org.autojs.autojs.ui.floating.CircularMenuManager
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs6.databinding.ActivitySplashBinding

/**
 * Created by Stardust on Jul 7, 2017.
 * Modified by SuperMonster003 as of Apr 4, 2023.
 * Transformed by SuperMonster003 on Apr 4, 2023.
 */
@SuppressLint("CustomSplashScreen")
class SplashActivity : BaseActivity() {

    override val handleStatusBarThemeColorAutomatically = false
    override val handleNavigationBarContrastEnforcedAutomatically = false

    private var mAlreadyEnterNextActivity = false
    private var mPaused = false

    private lateinit var mHandler: Handler

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(ActivitySplashBinding.inflate(layoutInflater).root)

        @Suppress("DEPRECATION")
        mHandler = Looper.myLooper()?.let { Handler(it) } ?: Handler()
        mHandler.postDelayed({ enterNextActivity() }, INIT_TIMEOUT)

        if (CircularMenuManager.isCircularMenuShowing()) {
            CircularMenuManager.hideCircularMenuAndSaveState()
        }
    }

    override fun onPause() {
        super.onPause()
        mPaused = true
    }

    override fun onResume() {
        super.onResume()
        if (mPaused) {
            mPaused = false
            enterNextActivity()
        }
    }

    private fun enterNextActivity() {
        if (!mAlreadyEnterNextActivity && !mPaused) {
            mAlreadyEnterNextActivity = true
            // A launcher entry can carry the 3-Stove Agent "Open AutoJs6" request.
            ThreeStoveAgentAttachRequestReceiver.forwardForegroundRequest(intent, MainActivity.getIntent(this)).startSafely(this)
            finish()
        }
    }

    companion object {

        const val INIT_TIMEOUT = 1000L

    }

}