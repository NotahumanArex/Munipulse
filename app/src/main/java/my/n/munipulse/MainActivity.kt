package my.n.munipulse

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Typeface
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.google.firebase.auth.FirebaseAuth
import my.n.munipulse.ui.auth.LoginActivity
import my.n.munipulse.ui.feed.FeedFragment
import my.n.munipulse.ui.messages.MessagesFragment
import my.n.munipulse.ui.profile.ProfileFragment
import my.n.munipulse.ui.settings.SettingsFragment
import my.n.munipulse.ui.posts.CreatePostActivity

class MainActivity : AppCompatActivity() {

    private companion object {
        const val KEY_ACTIVE_TAB = "active_tab"
        const val TAB_HOME = "home"
        const val TAB_MESSAGES = "messages"
        const val TAB_PROFILE = "profile"
        const val SPLASH_HOLD_MS = 1000L
        const val SPLASH_FADE_MS = 260L
    }

    private var activeTab: String = TAB_HOME

    private lateinit var bottomBar: View
    private lateinit var fabWrapper: View
    private lateinit var pillHome: View
    private lateinit var pillMap: View
    private lateinit var pillMessages: View
    private lateinit var pillProfile: View
    private lateinit var ivHome: ImageView
    private lateinit var ivMap: ImageView
    private lateinit var ivMessages: ImageView
    private lateinit var ivProfile: ImageView
    private lateinit var tvHome: TextView
    private lateinit var tvMap: TextView
    private lateinit var tvMessages: TextView
    private lateinit var tvProfile: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        // Unified Android 12+ splash screen (eliminates window-swap black flash)
        installSplashScreen()

        // Apply saved theme preference ONLY if it differs from the current system/app uiMode
        // (avoids calling setDefaultNightMode unnecessarily on every cold launch, which stalls
        // the Android 12-16 launch transition surface on some devices/emulators)
        val prefs = getSharedPreferences(SettingsFragment.PREFS_SETTINGS, Context.MODE_PRIVATE)
        if (prefs.contains(SettingsFragment.KEY_DARK_MODE)) {
            val isDark = prefs.getBoolean(SettingsFragment.KEY_DARK_MODE, false)
            val currentIsDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            if (isDark != currentIsDark) {
                AppCompatDelegate.setDefaultNightMode(
                    if (isDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
                )
            }
        }

        super.onCreate(savedInstanceState)

        // Route unauthenticated users straight to Login without showing Home or a black flash
        val authPrefs = getSharedPreferences("munipulse_auth_prefs", Context.MODE_PRIVATE)
        val rememberMe = authPrefs.getBoolean("remember_me", false)
        val isSignedIn = FirebaseAuth.getInstance().currentUser != null
        if (!(rememberMe && isSignedIn)) {
            startActivity(
                Intent(this, LoginActivity::class.java),
                ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle()
            )
            finish()
            return
        }

        setContentView(R.layout.activity_main)

        activeTab = savedInstanceState?.getString(KEY_ACTIVE_TAB) ?: TAB_HOME

        bottomBar = findViewById(R.id.bottom_bar)
        fabWrapper = findViewById(R.id.fab_post_wrapper)
        pillHome = findViewById(R.id.pill_nav_home)
        pillMap = findViewById(R.id.pill_nav_map)
        pillMessages = findViewById(R.id.pill_nav_messages)
        pillProfile = findViewById(R.id.pill_nav_profile)
        ivHome = findViewById(R.id.iv_nav_home)
        ivMap = findViewById(R.id.iv_nav_map)
        ivMessages = findViewById(R.id.iv_nav_messages)
        ivProfile = findViewById(R.id.iv_nav_profile)
        tvHome = findViewById(R.id.tv_nav_home)
        tvMap = findViewById(R.id.tv_nav_map)
        tvMessages = findViewById(R.id.tv_nav_messages)
        tvProfile = findViewById(R.id.tv_nav_profile)

        val baseBottomBarPad = bottomBar.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(bottomBar) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            bottomBar.updatePadding(bottom = baseBottomBarPad + bars.bottom)
            insets
        }

        setupBottomBar()
        observeDestinationVisibility()
        setupBackHandling()

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, FeedFragment(), TAB_HOME)
                .commit()

            // Show the Clean Light Morning overlay directly inside MainActivity (zero window swap)
            val splashOverlay = findViewById<View>(R.id.splash_overlay)
            splashOverlay.visibility = View.VISIBLE
            splashOverlay.alpha = 1f
            splashOverlay.postDelayed({
                if (!isFinishing && !isDestroyed) {
                    splashOverlay.animate()
                        .alpha(0f)
                        .setDuration(SPLASH_FADE_MS)
                        .withEndAction { splashOverlay.visibility = View.GONE }
                        .start()
                }
            }, SPLASH_HOLD_MS)
        }

        updateBottomBarSelection(activeTab, animate = false)
        syncBottomBarVisibility()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(KEY_ACTIVE_TAB, activeTab)
        super.onSaveInstanceState(outState)
    }

    private fun setupBottomBar() {
        findViewById<View>(R.id.nav_home).setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            if (activeTab == TAB_HOME && supportFragmentManager.backStackEntryCount == 0) {
                (supportFragmentManager.findFragmentById(R.id.fragment_container) as? FeedFragment)
                    ?.scrollToTop()
            } else {
                switchToTab(TAB_HOME)
            }
        }

        findViewById<View>(R.id.nav_map).setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            Toast.makeText(this, "Map coming soon", Toast.LENGTH_SHORT).show()
        }

        val openCreatePost = View.OnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            startActivity(Intent(this, CreatePostActivity::class.java))
        }
        findViewById<View>(R.id.fab_post).setOnClickListener(openCreatePost)
        findViewById<View>(R.id.nav_report_slot).setOnClickListener(openCreatePost)

        findViewById<View>(R.id.btn_messaging).setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            if (activeTab != TAB_MESSAGES || supportFragmentManager.backStackEntryCount > 0) {
                switchToTab(TAB_MESSAGES)
            }
        }

        findViewById<View>(R.id.nav_profile).setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            if (activeTab != TAB_PROFILE || supportFragmentManager.backStackEntryCount > 0) {
                switchToTab(TAB_PROFILE)
            }
        }
    }

    private fun switchToTab(tab: String) {
        if (supportFragmentManager.backStackEntryCount > 0) {
            supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        }
        activeTab = tab
        val fragment: Fragment = when (tab) {
            TAB_MESSAGES -> MessagesFragment()
            TAB_PROFILE -> ProfileFragment()
            else -> FeedFragment()
        }
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
            .replace(R.id.fragment_container, fragment, tab)
            .commit()

        updateBottomBarSelection(tab, animate = true)
        setBottomBarVisible(true)
    }

    private fun updateBottomBarSelection(tab: String, animate: Boolean) {
        val activeColor = ContextCompat.getColor(this, R.color.nav_active)
        val inactiveColor = ContextCompat.getColor(this, R.color.nav_inactive)

        fun applyItem(
            pill: View,
            icon: ImageView,
            label: TextView,
            isSelected: Boolean
        ) {
            if (isSelected) {
                pill.setBackgroundResource(R.drawable.bg_nav_active_pill)
                icon.imageTintList = ColorStateList.valueOf(activeColor)
                label.setTextColor(activeColor)
                label.typeface = Typeface.DEFAULT_BOLD
                if (animate) {
                    pill.scaleX = 0.88f
                    pill.scaleY = 0.88f
                    pill.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
                }
            } else {
                pill.background = null
                icon.imageTintList = ColorStateList.valueOf(inactiveColor)
                label.setTextColor(inactiveColor)
                label.typeface = Typeface.DEFAULT
            }
        }

        applyItem(pillHome, ivHome, tvHome, tab == TAB_HOME)
        applyItem(pillMap, ivMap, tvMap, false)
        applyItem(pillMessages, ivMessages, tvMessages, tab == TAB_MESSAGES)
        applyItem(pillProfile, ivProfile, tvProfile, tab == TAB_PROFILE)
    }

    private fun observeDestinationVisibility() {
        supportFragmentManager.addOnBackStackChangedListener {
            syncBottomBarVisibility()
        }
    }

    private fun syncBottomBarVisibility() {
        val current = supportFragmentManager.findFragmentById(R.id.fragment_container)
        val isTopLevel = current is FeedFragment ||
            current is MessagesFragment ||
            current is ProfileFragment ||
            current == null

        when (current) {
            is FeedFragment -> {
                activeTab = TAB_HOME
                updateBottomBarSelection(TAB_HOME, animate = false)
            }
            is MessagesFragment -> {
                activeTab = TAB_MESSAGES
                updateBottomBarSelection(TAB_MESSAGES, animate = false)
            }
            is ProfileFragment -> {
                activeTab = TAB_PROFILE
                updateBottomBarSelection(TAB_PROFILE, animate = false)
            }
        }
        setBottomBarVisible(isTopLevel)
    }

    private fun setBottomBarVisible(visible: Boolean) {
        val target = if (visible) View.VISIBLE else View.GONE
        bottomBar.visibility = target
        fabWrapper.visibility = target
    }

    private fun setupBackHandling() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (supportFragmentManager.backStackEntryCount > 0) {
                    supportFragmentManager.popBackStack()
                } else if (activeTab != TAB_HOME) {
                    switchToTab(TAB_HOME)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }
}
