package my.n.munipulse.fragments

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.munipulse.app.ui.auth.LoginActivity
import my.n.munipulse.R

class EditProfileFragment : Fragment() {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private lateinit var tvAvatarInitials: TextView
    private lateinit var etName: TextInputEditText
    private lateinit var etBio: TextInputEditText
    private lateinit var etLocation: TextInputEditText
    private lateinit var etProfession: TextInputEditText
    private lateinit var etWebsite: TextInputEditText
    private lateinit var switchPublic: SwitchMaterial
    private lateinit var switchReports: SwitchMaterial
    private lateinit var btnSave: Button
    private lateinit var btnCancel: Button

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_edit_profile, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val toolbar = view.findViewById<MaterialToolbar>(R.id.toolbar_edit_profile)
        val bottomBar = view.findViewById<View>(R.id.edit_profile_bottom_bar)
        val baseToolbarTop = toolbar.paddingTop
        val baseBottomPad = bottomBar.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            toolbar.updatePadding(top = baseToolbarTop + insets.getInsets(WindowInsetsCompat.Type.systemBars()).top)
            bottomBar.updatePadding(bottom = baseBottomPad + bars.bottom)
            insets
        }

        tvAvatarInitials = view.findViewById(R.id.tv_edit_avatar)
        etName = view.findViewById(R.id.et_edit_name)
        etBio = view.findViewById(R.id.et_edit_bio)
        etLocation = view.findViewById(R.id.et_edit_location)
        etProfession = view.findViewById(R.id.et_edit_profession)
        etWebsite = view.findViewById(R.id.et_edit_website)
        switchPublic = view.findViewById(R.id.switch_public_profile)
        switchReports = view.findViewById(R.id.switch_show_reports)
        btnSave = view.findViewById(R.id.btn_save_profile)
        btnCancel = view.findViewById(R.id.btn_cancel_edit)

        toolbar.setNavigationOnClickListener { requireActivity().supportFragmentManager.popBackStack() }
        btnCancel.setOnClickListener { requireActivity().supportFragmentManager.popBackStack() }

        etName.doAfterTextChanged { text ->
            tvAvatarInitials.text = computeInitials(text?.toString().orEmpty())
        }

        view.findViewById<Button>(R.id.btn_change_avatar).setOnClickListener {
            context?.let { Toast.makeText(it, "Profile photo upload coming in backend phase", Toast.LENGTH_SHORT).show() }
        }

        view.findViewById<Button>(R.id.btn_logout).setOnClickListener {
            confirmLogout()
        }

        view.findViewById<Button>(R.id.btn_delete_account).setOnClickListener {
            confirmDeleteAccount()
        }

        loadUserData()
        btnSave.setOnClickListener { saveProfileChanges() }
    }

    private fun loadUserData() {
        val userId = auth.currentUser?.uid ?: return

        db.collection("users").document(userId).get()
            .addOnSuccessListener { document ->
                if (!isAdded || document == null || !document.exists()) return@addOnSuccessListener

                // Read firstName/lastName (User model) with fallback to legacy "name" field
                val first = document.getString("firstName").orEmpty().trim()
                val last = document.getString("lastName").orEmpty().trim()
                val fullName = listOf(first, last).filter { it.isNotEmpty() }.joinToString(" ")
                    .ifEmpty { document.getString("name").orEmpty().trim() }

                etName.setText(fullName)
                tvAvatarInitials.text = computeInitials(fullName)
                etBio.setText(document.getString("bio").orEmpty())
                etLocation.setText(document.getString("location").orEmpty())
                etProfession.setText(document.getString("profession").orEmpty())
                etWebsite.setText(document.getString("website").orEmpty())

                switchPublic.isChecked = document.getBoolean("isPublicProfile") ?: true
                switchReports.isChecked = document.getBoolean("showMyReports") ?: true
            }
            .addOnFailureListener { e ->
                context?.let {
                    Toast.makeText(it, "Couldn't load profile: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
    }

    private fun saveProfileChanges() {
        val userId = auth.currentUser?.uid ?: return
        val fullName = etName.text?.toString()?.trim().orEmpty()

        if (fullName.isEmpty()) {
            etName.error = "Name is required"
            etName.requestFocus()
            return
        }

        val nameParts = fullName.split(Regex("\\s+")).filter { it.isNotBlank() }
        val firstName = nameParts.firstOrNull().orEmpty()
        val lastName = if (nameParts.size > 1) nameParts.drop(1).joinToString(" ") else ""

        btnSave.isEnabled = false
        btnSave.text = "Saving…"

        val updates = hashMapOf<String, Any>(
            "firstName" to firstName,
            "lastName" to lastName,
            "name" to fullName,
            "bio" to etBio.text?.toString()?.trim().orEmpty(),
            "location" to etLocation.text?.toString()?.trim().orEmpty(),
            "profession" to etProfession.text?.toString()?.trim().orEmpty(),
            "website" to etWebsite.text?.toString()?.trim().orEmpty(),
            "isPublicProfile" to switchPublic.isChecked,
            "showMyReports" to switchReports.isChecked
        )

        db.collection("users").document(userId).set(updates, SetOptions.merge())
            .addOnSuccessListener {
                if (!isAdded) return@addOnSuccessListener
                Toast.makeText(requireContext(), "Profile updated!", Toast.LENGTH_SHORT).show()
                requireActivity().supportFragmentManager.popBackStack()
            }
            .addOnFailureListener { e ->
                if (!isAdded) return@addOnFailureListener
                btnSave.isEnabled = true
                btnSave.text = "Save Changes"
                Toast.makeText(requireContext(), "Failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
    }

    private fun confirmLogout() {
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
                val intent = Intent(requireContext(), LoginActivity::class.java)
                startActivity(intent)
                requireActivity().finishAffinity()
            }
            .show()
    }

    private fun confirmDeleteAccount() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Delete account?")
            .setMessage("This permanently removes your profile data. You may be asked to sign in again to confirm.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ ->
                val user = auth.currentUser ?: return@setPositiveButton
                val uid = user.uid
                user.delete()
                    .addOnSuccessListener {
                        db.collection("users").document(uid).delete()
                        if (!isAdded) return@addOnSuccessListener
                        Toast.makeText(requireContext(), "Account deleted", Toast.LENGTH_SHORT).show()
                        startActivity(Intent(requireContext(), LoginActivity::class.java))
                        requireActivity().finishAffinity()
                    }
                    .addOnFailureListener { e ->
                        context?.let {
                            Toast.makeText(it, "Could not delete account: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                        }
                    }
            }
            .show()
    }

    private fun computeInitials(fullName: String): String {
        val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.isEmpty() -> ""
            parts.size == 1 -> parts[0].first().uppercaseChar().toString()
            else -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
        }
    }
}
