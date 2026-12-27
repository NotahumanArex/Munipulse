package my.n.munipulse

import android.content.Context
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import my.n.munipulse.fragments.FeedFragment
import my.n.munipulse.fragments.SettingsFragment

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Apply saved theme preference before inflating views
        val prefs = getSharedPreferences(SettingsFragment.PREFS_SETTINGS, Context.MODE_PRIVATE)
        if (prefs.contains(SettingsFragment.KEY_DARK_MODE)) {
            val isDark = prefs.getBoolean(SettingsFragment.KEY_DARK_MODE, false)
            AppCompatDelegate.setDefaultNightMode(
                if (isDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
        }

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, FeedFragment())
                .commit()
        }
    }
}