package dev.stash.app.ui.quick

import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import dagger.hilt.android.AndroidEntryPoint
import dev.stash.app.R

/**
 * Saves whatever is on the clipboard and closes, with no screen. The clipboard can only be read while
 * this window has focus (Android blocks background reads), so the work starts in [onWindowFocusChanged].
 */
@AndroidEntryPoint
class SaveClipboardActivity : ComponentActivity() {
    private val vm: QuickCaptureViewModel by viewModels()
    private var handled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handled = savedInstanceState?.getBoolean(KEY_HANDLED) == true
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_HANDLED, handled)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || handled) return
        handled = true
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()?.trim().orEmpty()
        if (text.isEmpty()) {
            toast(R.string.clipboard_empty); finish(); return
        }
        vm.routeClipboard(
            text,
            onReview = {
                startActivity(
                    android.content.Intent(this, QuickCaptureActivity::class.java)
                        .putExtra(QuickCaptureActivity.EXTRA_PREFILL, text)
                )
                finish()
            },
            onSaved = { ok ->
                toast(if (ok) R.string.quick_capture_saved else R.string.quick_capture_failed)
                finish()
            },
        )
    }

    private fun toast(res: Int) = Toast.makeText(this, getString(res), Toast.LENGTH_SHORT).show()

    private companion object { const val KEY_HANDLED = "handled" }
}
