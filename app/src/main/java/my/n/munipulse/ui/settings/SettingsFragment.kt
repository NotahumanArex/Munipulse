package my.n.munipulse.ui.settings

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.n.munipulse.R
import my.n.munipulse.data.repository.UserRepository
import my.n.munipulse.ui.auth.LoginActivity
import my.n.munipulse.ui.profile.EditProfileFragment
import java.io.File
import java.util.Locale

/**
 * Clean, user-friendly Settings screen where every row, switch, and action works
 * end-to-end with local persistence, Firestore sync, real cache & permission status,
 * live dark-mode toggling, fallback dialogs, and secure logout.
 */
class SettingsFragment : Fragment() {

    private val auth = FirebaseAuth.getInstance()
    private val userRepository = UserRepository()
    private val radiusOptions = arrayOf("1 km", "3 km", "5 km", "10 km", "City-wide")

    private var tvLocationStatus: TextView? = null
    private var tvCacheSize: TextView? = null
    private var rowOfficialAlerts: View? = null
    private var switchOfficialAlerts: SwitchMaterial? = null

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

        // Real signed-in user summary synced from Firestore (no dummy data)
        val tvAvatar = view.findViewById<TextView>(R.id.tv_settings_avatar)
        val tvName = view.findViewById<TextView>(R.id.tv_settings_name)
        val tvEmail = view.findViewById<TextView>(R.id.tv_settings_email)
        bindAccountSummary(tvAvatar, tvName, tvEmail)

        view.findViewById<View>(R.id.card_settings_account).setOnClickListener {
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, EditProfileFragment())
                .addToBackStack(null)
                .commit()
        }

        // Dark mode toggle (whole row tappable, live + persisted)
        val switchDark = view.findViewById<SwitchMaterial>(R.id.switch_dark_mode)
        switchDark.isChecked = prefs.getBoolean(KEY_DARK_MODE, false)
        view.findViewById<View>(R.id.row_dark_mode).setOnClickListener {
            switchDark.isChecked = !switchDark.isChecked
        }
        switchDark.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(KEY_DARK_MODE, isChecked).apply()
            AppCompatDelegate.setDefaultNightMode(
                if (isChecked) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
        }

        // Notification preferences (persisted locally + synced to Firestore)
        val switchNotif = view.findViewById<SwitchMaterial>(R.id.switch_notifications)
        val officialRow = view.findViewById<View>(R.id.row_official_alerts)
        val switchOfficial = view.findViewById<SwitchMaterial>(R.id.switch_official_alerts)
        rowOfficialAlerts = officialRow
        switchOfficialAlerts = switchOfficial

        switchNotif.isChecked = prefs.getBoolean(KEY_NOTIFICATIONS, true)
        switchOfficial.isChecked = prefs.getBoolean(KEY_OFFICIAL_ALERTS, true)
        updateOfficialAlertsEnabled(switchNotif.isChecked)

        view.findViewById<View>(R.id.row_notifications).setOnClickListener {
            switchNotif.isChecked = !switchNotif.isChecked
        }
        switchNotif.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(KEY_NOTIFICATIONS, isChecked).apply()
            syncSettingToFirestore("notificationsEnabled", isChecked)
            updateOfficialAlertsEnabled(isChecked)

            if (isChecked && !NotificationManagerCompat.from(requireContext()).areNotificationsEnabled()) {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Notifications are blocked")
                    .setMessage("Enable notifications for MuniPulse in system settings to receive report updates.")
                    .setNegativeButton("Later", null)
                    .setPositiveButton("Open Settings") { _, _ -> openNotificationSettings() }
                    .show()
            } else {
                showShortToast(if (isChecked) "Notifications enabled" else "Notifications paused")
            }
        }

        officialRow.setOnClickListener {
            if (switchOfficial.isEnabled) {
                switchOfficial.isChecked = !switchOfficial.isChecked
            } else {
                showShortToast("Turn on Notifications first")
            }
        }
        switchOfficial.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(KEY_OFFICIAL_ALERTS, isChecked).apply()
            syncSettingToFirestore("officialAlertsEnabled", isChecked)
            showShortToast(if (isChecked) "Official reply alerts on" else "Official reply alerts off")
        }

        // Nearby radius picker (persisted locally + synced to Firestore)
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
                    syncSettingToFirestore("nearbyRadius", currentRadius)
                    showShortToast("Radius set to $currentRadius")
                    dialog.dismiss()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        // Anonymous posting default (whole row tappable + honored in CreatePostActivity)
        val switchAnon = view.findViewById<SwitchMaterial>(R.id.switch_anonymous_default)
        switchAnon.isChecked = prefs.getBoolean(KEY_ANONYMOUS_DEFAULT, false)
        view.findViewById<View>(R.id.row_anonymous_default).setOnClickListener {
            switchAnon.isChecked = !switchAnon.isChecked
        }
        switchAnon.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(KEY_ANONYMOUS_DEFAULT, isChecked).apply()
            syncSettingToFirestore("anonymousByDefault", isChecked)
            showShortToast(
                if (isChecked) "New reports will post anonymously"
                else "New reports will use your account"
            )
        }

        // Location Permissions shortcut + real status label
        tvLocationStatus = view.findViewById(R.id.tv_location_status)
        updateLocationPermissionStatus()
        view.findViewById<View>(R.id.row_location_settings).setOnClickListener {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", requireContext().packageName, null)
            }
            startActivity(intent)
        }

        // Clear Cache (shows real cache size, confirms, clears app + Glide disk/memory cache)
        tvCacheSize = view.findViewById(R.id.tv_cache_size)
        refreshCacheSize()
        view.findViewById<View>(R.id.row_clear_cache).setOnClickListener {
            val ctx = requireContext()
            val bytes = folderSize(ctx.cacheDir)
            if (bytes <= 0L) {
                showShortToast("Cache is already clean")
                return@setOnClickListener
            }
            MaterialAlertDialogBuilder(ctx)
                .setTitle("Clear cache?")
                .setMessage("This frees ${formatBytes(bytes)} of temporary files and cached images. Your reports and account stay safe.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Clear") { _, _ -> clearAppCache() }
                .show()
        }

        // Help & FAQ
        view.findViewById<View>(R.id.row_help).setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Help & FAQ")
                .setMessage(
                    "• Report an issue: Tap the + Report button on the bottom bar, pick a category, add details and an optional photo.\n\n" +
                        "• Track progress: Status badges update from Pending to In Progress and Resolved as teams respond.\n\n" +
                        "• Save posts: Use the 3-dot menu on any post to save it to your Profile → Saved tab.\n\n" +
                        "• Stay anonymous: Turn on Post Anonymously by Default to hide your name on new reports."
                )
                .setPositiveButton("Got it", null)
                .show()
        }

        // Privacy Policy
        view.findViewById<View>(R.id.row_privacy).setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Privacy Policy")
                .setMessage(
                    "MuniPulse only stores the account details and issue reports you choose to share. " +
                        "Your password is never saved on the device, private accounts are hidden from search, " +
                        "and you can edit or delete your account anytime from Edit Profile."
                )
                .setPositiveButton("Close", null)
                .show()
        }

        // Real App Version from PackageManager + tap to copy
        val versionText = getAppVersionText()
        view.findViewById<TextView>(R.id.tv_app_version).text = versionText
        view.findViewById<View>(R.id.row_app_version).setOnClickListener {
            copyToClipboard("MuniPulse Version", "MuniPulse $versionText")
            showShortToast("Copied version: $versionText")
        }

        // Send Feedback (with helpful fallback dialog when no email app is installed)
        view.findViewById<View>(R.id.row_feedback).setOnClickListener {
            val subject = "MuniPulse Feedback ($versionText)"
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:")
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(
                    Intent.EXTRA_TEXT,
                    "App version: $versionText\nDevice: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})\n\nFeedback:\n"
                )
            }
            runCatching { startActivity(intent) }
                .onFailure {
                    val info = "MuniPulse $versionText · ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle("No email app found")
                        .setMessage("You can copy your app details below to share feedback manually:\n\n$info")
                        .setNegativeButton("Close", null)
                        .setPositiveButton("Copy Info") { _, _ ->
                            copyToClipboard("MuniPulse Feedback Info", info)
                            showShortToast("Details copied")
                        }
                        .show()
                }
        }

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

    override fun onResume() {
        super.onResume()
        updateLocationPermissionStatus()
        refreshCacheSize()
    }

    private fun bindAccountSummary(tvAvatar: TextView, tvName: TextView, tvEmail: TextView) {
        val user = auth.currentUser
        if (user == null) {
            tvAvatar.text = "A"
            tvName.text = "Account"
            tvEmail.text = "Sign in to sync your profile"
            return
        }

        val fallbackName = user.displayName?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore("@")?.replaceFirstChar { it.uppercase() }
            ?: "Account"
        val fallbackEmail = user.email?.takeIf { it.isNotBlank() } ?: "Manage your profile details"

        tvName.text = fallbackName
        tvEmail.text = fallbackEmail
        tvAvatar.text = initialsFor(fallbackName)

        viewLifecycleOwner.lifecycleScope.launch {
            userRepository.getUserProfile(user.uid).onSuccess { snapshot ->
                if (!isAdded || snapshot == null) return@onSuccess
                if (snapshot.displayName.isNotEmpty()) {
                    tvName.text = snapshot.displayName
                    tvAvatar.text = snapshot.initials.ifEmpty { initialsFor(snapshot.displayName) }
                }
            }
        }
    }

    private fun updateOfficialAlertsEnabled(notificationsEnabled: Boolean) {
        rowOfficialAlerts?.alpha = if (notificationsEnabled) 1f else 0.5f
        switchOfficialAlerts?.isEnabled = notificationsEnabled
    }

    private fun syncSettingToFirestore(key: String, value: Any) {
        val uid = auth.currentUser?.uid ?: return
        userRepository.syncSetting(uid, key, value)
    }

    private fun updateLocationPermissionStatus() {
        val ctx = context ?: return
        val hasFine = ContextCompat.checkSelfPermission(
            ctx, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            ctx, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        tvLocationStatus?.text = if (hasFine || hasCoarse) "Allowed" else "Not allowed"
    }

    private fun refreshCacheSize() {
        val ctx = context ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            val sizeBytes = withContext(Dispatchers.IO) { folderSize(ctx.cacheDir) }
            tvCacheSize?.text = formatBytes(sizeBytes)
        }
    }

    private fun clearAppCache() {
        val ctx = context ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            Glide.get(ctx).clearMemory()
            withContext(Dispatchers.IO) {
                runCatching { Glide.get(ctx).clearDiskCache() }
                runCatching { ctx.cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
            }
            val remaining = withContext(Dispatchers.IO) { folderSize(ctx.cacheDir) }
            tvCacheSize?.text = formatBytes(remaining)
            showShortToast("Cache cleared")
        }
    }

    private fun openNotificationSettings() {
        val ctx = requireContext()
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", ctx.packageName, null)
            }
        }
        runCatching { startActivity(intent) }
    }

    private fun getAppVersionText(): String {
        return runCatching {
            val info = requireContext().packageManager.getPackageInfo(requireContext().packageName, 0)
            val name = info.versionName ?: "1.0"
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
            "$name ($code)"
        }.getOrDefault("1.0")
    }

    private fun copyToClipboard(label: String, text: String) {
        val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun initialsFor(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.isEmpty() -> "A"
            parts.size == 1 -> parts[0].first().uppercaseChar().toString()
            else -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
        }
    }

    private fun folderSize(file: File?): Long {
        if (file == null || !file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { folderSize(it) } ?: 0L
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
        }
    }

    private fun showShortToast(message: String) {
        context?.let { Toast.makeText(it, message, Toast.LENGTH_SHORT).show() }
    }

    override fun onDestroyView() {
        tvLocationStatus = null
        tvCacheSize = null
        rowOfficialAlerts = null
        switchOfficialAlerts = null
        super.onDestroyView()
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
