package my.n.munipulse.fragments

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.firebase.auth.FirebaseAuth
import com.munipulse.app.ui.auth.LoginActivity
import my.n.munipulse.R

/**
 * Clean, user-friendly Settings screen with working local preferences,
 * live dark-mode toggling, cache clearing, app permissions shortcut, and logout.
 */
class SettingsFragment : Fragment() {

    private val auth = FirebaseAuth.getInstance()
    private val radiusOptions = arrayOf("1 km", "3 km", "5 km", "10 km", "City-wide")

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_settings, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val toolbar = view.findViewById<MaterialToolbar>(R.id.toolbar_settings)
        val scrollView = view.findViewById<View>(R.id.scroll_settings)
        val baseToolbarTop = toolbar.paddingTop
        val baseScrollBottom = scrollView.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            toolbar.updatePadding(top = baseToolbarTop + bars.top)
            scrollView.updatePadding(bottom = baseScrollBottom + bars.bottom)
            insets
        }

        toolbar.setNavigationOnClickListener {
            requireActivity().supportFragmentManager.popBackStack()
        }

        val prefs = requireContext().getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)

        // Real signed-in user summary (no dummy data)
        val user = auth.currentUser
        val tvAvatar = view.findViewById<TextView>(R.id.tv_settings_avatar)
        val tvName = view.findViewById<TextView>(R.id.tv_settings_name)
        val tvEmail = view.findViewById<TextView>(R.id.tv_settings_email)

        if (user != null) {
            val displayName = user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")?.replaceFirstChar { it.uppercase() }
                ?: "Account"
            tvName.text = displayName
            tvEmail.text = user.email?.takeIf { it.isNotBlank() } ?: "Manage your profile details"
            tvAvatar.text = displayName.split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercaseChar().toString() }
                .ifEmpty { "A" }
        } else {
            tvAvatar.text = "A"
            tvName.text = "Account"
            tvEmail.text = "Sign in to sync your profile"
        }

        view.findViewById<View>(R.id.card_settings_account).setOnClickListener {
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, EditProfileFragment())
                .addToBackStack(null)
                .commit()
        }

        // Dark mode toggle (live + persisted)
        val switchDark = view.findViewById<SwitchMaterial>(R.id.switch_dark_mode)
        switchDark.isChecked = prefs.getBoolean(KEY_DARK_MODE, false)
        switchDark.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(KEY_DARK_MODE, isChecked).apply()
            AppCompatDelegate.setDefaultNightMode(
                if (isChecked) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
        }

        // Notification preferences
        val switchNotif = view.findViewById<SwitchMaterial>(R.id.switch_notifications)
        switchNotif.isChecked = prefs.getBoolean(KEY_NOTIFICATIONS, true)
        switchNotif.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(KEY_NOTIFICATIONS, isChecked).apply()
        }

        val switchOfficial = view.findViewById<SwitchMaterial>(R.id.switch_official_alerts)
        switchOfficial.isChecked = prefs.getBoolean(KEY_OFFICIAL_ALERTS, true)
        switchOfficial.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(KEY_OFFICIAL_ALERTS, isChecked).apply()
        }

        // Anonymous posting default
        val switchAnon = view.findViewById<SwitchMaterial>(R.id.switch_anonymous_default)
        switchAnon.isChecked = prefs.getBoolean(KEY_ANONYMOUS_DEFAULT, false)
        switchAnon.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(KEY_ANONYMOUS_DEFAULT, isChecked).apply()
        }

        // Nearby radius picker
        val tvRadius = view.findViewById<TextView>(R.id.tv_radius_value)
        var currentRadius = prefs.getString(KEY_RADIUS, "5 km") ?: "5 km"
        tvRadius.text = currentRadius

        view.findViewById<View>(R.id.row_radius).setOnClickListener {
            val selectedIdx = radiusOptions.indexOf(currentRadius).coerceAtLeast(0)
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Nearby issue radius")
                .setSingleChoiceItems(radiusOptions, selectedIdx) { dialog, which ->
                    currentRadius = radiusOptions[which]
                    tvRadius.text = currentRadius
                    prefs.edit().putString(KEY_RADIUS, currentRadius).apply()
                    dialog.dismiss()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        // Location Permissions shortcut
        view.findViewById<View>(R.id.row_location_settings).setOnClickListener {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", requireContext().packageName, null)
            }
            startActivity(intent)
        }

        // Clear Cache
        view.findViewById<View>(R.id.row_clear_cache).setOnClickListener {
            val cleared = runCatching { requireContext().cacheDir.deleteRecursively() }.getOrDefault(false)
            val msg = if (cleared) "Cache cleared" else "Cache is already clean"
            context?.let { Toast.makeText(it, msg, Toast.LENGTH_SHORT).show() }
        }

        // Help & FAQ
        view.findViewById<View>(R.id.row_help).setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Help & FAQ")
                .setMessage(
                    "• Report an issue: Tap the + button on the Home screen, choose a category, add details and a photo.\n\n" +
                        "• Track progress: Status badges update from Pending to In Progress and Resolved as teams respond.\n\n" +
                        "• Stay anonymous: Turn on Post Anonymously in Settings anytime."
                )
                .setPositiveButton("Got it", null)
                .show()
        }

        // Privacy Policy
        view.findViewById<View>(R.id.row_privacy).setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Privacy Policy")
                .setMessage(
                    "MuniPulse only stores the account info and issue reports you choose to share. " +
                        "Your password is never saved on the device, and you can edit or delete your account anytime from Edit Profile."
                )
                .setPositiveButton("Close", null)
                .show()
        }

        // Send Feedback
        view.findViewById<View>(R.id.row_feedback).setOnClickListener {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:")
                putExtra(Intent.EXTRA_SUBJECT, "MuniPulse Feedback")
            }
            runCatching { startActivity(intent) }
                .onFailure {
                    context?.let { Toast.makeText(it, "No email app found", Toast.LENGTH_SHORT).show() }
                }
        }

        // Real App Version from PackageManager
        val versionName = runCatching {
            requireContext().packageManager.getPackageInfo(requireContext().packageName, 0).versionName
        }.getOrNull() ?: "1.0"
        view.findViewById<TextView>(R.id.tv_app_version).text = versionName

        // Log Out
        view.findViewById<View>(R.id.btn_settings_logout).setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Log out?")
                .setMessage("You'll need to sign in again to submit or manage reports.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Log Out") { _, _ ->
                    requireContext().getSharedPreferences("munipulse_auth_prefs", Context.MODE_PRIVATE)
                        .edit()
                        .putBoolean("remember_me", false)
                        .remove("saved_email")
                        .apply()
                    auth.signOut()
                    startActivity(Intent(requireContext(), LoginActivity::class.java))
                    requireActivity().finishAffinity()
                }
                .show()
        }
    }

    companion object {
        const val PREFS_SETTINGS = "munipulse_settings_prefs"
        const val KEY_DARK_MODE = "dark_mode"
        const val KEY_NOTIFICATIONS = "notifications_enabled"
        const val KEY_OFFICIAL_ALERTS = "official_alerts_enabled"
        const val KEY_ANONYMOUS_DEFAULT = "anonymous_by_default"
        const val KEY_RADIUS = "nearby_radius"
    }
}
