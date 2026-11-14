package org.autojs.autojs.ui.accessibility

import android.os.Bundle
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity

/** A target-process activity for restriction lifecycle and manager UI tests; absent from Release. */
class RestrictedSettingsProbeActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(FrameLayout(this))
    }
}
