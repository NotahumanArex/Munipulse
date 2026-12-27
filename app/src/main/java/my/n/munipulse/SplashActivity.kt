package my.n.munipulse

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.FirebaseAuth
import com.munipulse.app.ui.auth.LoginActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Clean Light Morning splash screen matching the City Skyline Pulse brand identity.
 * Uses lifecycle-safe coroutines so animations cancel cleanly if the user exits early.
 */
class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        val root = findViewById<View>(R.id.splash_root)
        val horizon = findViewById<View>(R.id.iv_splash_horizon)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            horizon.updatePadding(bottom = bars.bottom)
            insets
        }

        val logo = findViewById<View>(R.id.iv_splash_logo)
        val title = findViewById<View>(R.id.tv_splash_title)
        val tagline = findViewById<View>(R.id.tv_splash_tagline)

        val easeOut = DecelerateInterpolator(1.6f)
        val risePx = 14f * resources.displayMetrics.density

        // Subtle staggered entrance animation
        logo.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(520L)
            .setInterpolator(easeOut)
            .start()

        title.translationY = risePx
        title.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(130L)
            .setDuration(480L)
            .setInterpolator(easeOut)
            .start()

        tagline.translationY = risePx
        tagline.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(220L)
            .setDuration(480L)
            .setInterpolator(easeOut)
            .start()

        horizon.translationY = 18f * resources.displayMetrics.density
        horizon.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(160L)
            .setDuration(600L)
            .setInterpolator(easeOut)
            .start()

        // Clean transition to LoginActivity (swap to MainActivity when checking signed-in session)
        lifecycleScope.launch {
            delay(SPLASH_DURATION_MS)
            navigateNext()
        }
    }

    private fun navigateNext() {
        val authPrefs = getSharedPreferences("munipulse_auth_prefs", Context.MODE_PRIVATE)
        val rememberMe = authPrefs.getBoolean("remember_me", false)
        val isSignedIn = FirebaseAuth.getInstance().currentUser != null

        val target = if (rememberMe && isSignedIn) {
            MainActivity::class.java
        } else {
            LoginActivity::class.java
        }

        startActivity(Intent(this, target))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, android.R.anim.fade_in, android.R.anim.fade_out)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }
        finish()
    }

    companion object {
        private const val SPLASH_DURATION_MS = 1550L
    }
}
