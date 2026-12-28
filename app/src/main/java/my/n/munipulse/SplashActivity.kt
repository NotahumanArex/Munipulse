package my.n.munipulse

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.FirebaseAuth
import my.n.munipulse.ui.auth.LoginActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Clean Light Morning splash screen matching brand/splash/2-clean-light-morning.jpg.
 * Backed by @drawable/bg_splash_window so the first frame is painted light immediately
 * with no black launch flash.
 */
class SplashActivity : AppCompatActivity() {

    private var hasNavigated = false
    private var navigationJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        val root = findViewById<View>(R.id.splash_root)
        val horizon = findViewById<View>(R.id.iv_splash_horizon)
        val baseHorizonBottomMargin =
            (horizon.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            horizon.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = baseHorizonBottomMargin + bars.bottom
            }
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }

    override fun onResume() {
        super.onResume()
        if (!hasNavigated) {
            navigationJob?.cancel()
            navigationJob = lifecycleScope.launch {
                delay(SPLASH_DURATION_MS)
                navigateNext()
            }
        }
    }

    override fun onPause() {
        navigationJob?.cancel()
        navigationJob = null
        super.onPause()
    }

    private fun navigateNext() {
        if (hasNavigated || isFinishing || isDestroyed) return
        hasNavigated = true

        val authPrefs = getSharedPreferences("munipulse_auth_prefs", Context.MODE_PRIVATE)
        val rememberMe = authPrefs.getBoolean("remember_me", false)
        val isSignedIn = FirebaseAuth.getInstance().currentUser != null

        val target = if (rememberMe && isSignedIn) {
            MainActivity::class.java
        } else {
            LoginActivity::class.java
        }

        // Clean instant handoff (no dark alpha crossfade flash between Splash and Main/Login)
        startActivity(Intent(this, target), ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle())
        finish()
    }

    companion object {
        private const val SPLASH_DURATION_MS = 1000L
    }
}
