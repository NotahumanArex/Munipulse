package my.n.munipulse.ui.auth

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.CheckBox
import android.widget.TextView
import android.widget.Toast

import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText

import kotlinx.coroutines.launch
import my.n.munipulse.MainActivity
import my.n.munipulse.R
import my.n.munipulse.ui.auth.AuthState
import my.n.munipulse.ui.auth.PhoneLoginActivity
import my.n.munipulse.ui.auth.RegisterActivity

class LoginActivity : AppCompatActivity() {

    // Instantiate the ViewModel using the factory
    private val viewModel: AuthViewModel by viewModels { AuthViewModelFactory() }

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        // Make sure this matches your XML file name (e.g., activity_login.xml)
        setContentView(R.layout.activity_login)

        val contentRoot = findViewById<View>(android.R.id.content)
        ViewCompat.setOnApplyWindowInsetsListener(contentRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.updatePadding(top = bars.top, bottom = bars.bottom)
            insets
        }


        // 1. Link your XML views using your exact IDs
        val emailEditText = findViewById<TextInputEditText>(R.id.et_email)
        val passwordEditText = findViewById<TextInputEditText>(R.id.et_password)
        val loginButton = findViewById<MaterialButton>(R.id.btn_login)
        val googleButton = findViewById<MaterialButton>(R.id.btn_google)
        val phoneButton = findViewById<MaterialButton>(R.id.btn_phone)
        val signUpText = findViewById<TextView>(R.id.tv_go_signup)
        val forgotPasswordText = findViewById<TextView>(R.id.tv_forgot)
        val rememberMeCheck = findViewById<CheckBox>(R.id.cb_remember)
        val adminLoginText = findViewById<TextView>(R.id.btn_admin_login)

        // Restore Remember Me preference and saved email (never store passwords in plain text)
        val authPrefs = getSharedPreferences(PREFS_AUTH, Context.MODE_PRIVATE)
        val shouldRemember = authPrefs.getBoolean(KEY_REMEMBER_ME, false)
        rememberMeCheck.isChecked = shouldRemember
        if (shouldRemember) {
            val savedEmail = authPrefs.getString(KEY_SAVED_EMAIL, "").orEmpty()
            emailEditText.setText(savedEmail)
            emailEditText.setSelection(savedEmail.length)
            if (savedEmail.isNotEmpty()) {
                passwordEditText.requestFocus()
            }
        }

        rememberMeCheck.setOnCheckedChangeListener { _, isChecked ->
            if (!isChecked) {
                authPrefs.edit()
                    .putBoolean(KEY_REMEMBER_ME, false)
                    .remove(KEY_SAVED_EMAIL)
                    .apply()
            }
        }

        // 2. Handle Button Clicks
        loginButton.setOnClickListener {
            val email = emailEditText.text.toString().trim()
            val password = passwordEditText.text.toString().trim()
            viewModel.login(email, password)
        }

        signUpText.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }

        googleButton.setOnClickListener {
            // TODO: Trigger Google Sign-In intent
            Toast.makeText(this, "Google Sign-In clicked", Toast.LENGTH_SHORT).show()
        }

        phoneButton.setOnClickListener {
            startActivity(Intent(this, PhoneLoginActivity::class.java))
        }

        forgotPasswordText.setOnClickListener {
            val input = com.google.android.material.textfield.TextInputEditText(this).apply {
                hint = "Email address"
                inputType = android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                setText(emailEditText.text?.toString()?.trim().orEmpty())
                setSelection(text?.length ?: 0)
            }
            val pad = (20 * resources.displayMetrics.density).toInt()
            val container = android.widget.FrameLayout(this).apply {
                setPadding(pad, pad / 2, pad, 0)
                addView(input)
            }
            com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Reset password")
                .setMessage("Enter your account email and we'll send you a password reset link.")
                .setView(container)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Send Link") { _, _ ->
                    val email = input.text?.toString()?.trim().orEmpty()
                    viewModel.sendPasswordReset(email) { result ->
                        result.fold(
                            onSuccess = {
                                Toast.makeText(this, "Reset link sent to $email", Toast.LENGTH_LONG).show()
                            },
                            onFailure = { e ->
                                Toast.makeText(this, "Couldn't send link: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                            }
                        )
                    }
                }
                .show()
        }

        // 3. Observe the ViewModel State
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.authState.collect { state ->
                    when (state) {
                        is AuthState.Idle -> {
                            // Reset UI to default
                            loginButton.text = "Log In"
                            loginButton.isEnabled = true
                            emailEditText.isEnabled = true
                            passwordEditText.isEnabled = true
                        }
                        is AuthState.Loading -> {
                            // Change button text and disable inputs to prevent double-clicks
                            loginButton.text = "Logging in..."
                            loginButton.isEnabled = false
                            emailEditText.isEnabled = false
                            passwordEditText.isEnabled = false
                        }
                        is AuthState.Success -> {
                            loginButton.text = "Success!"
                            viewModel.clearError()

                            // Persist or clear email based on Remember Me state
                            if (rememberMeCheck.isChecked) {
                                authPrefs.edit()
                                    .putBoolean(KEY_REMEMBER_ME, true)
                                    .putString(KEY_SAVED_EMAIL, emailEditText.text?.toString()?.trim().orEmpty())
                                    .apply()
                            } else {
                                authPrefs.edit()
                                    .putBoolean(KEY_REMEMBER_ME, false)
                                    .remove(KEY_SAVED_EMAIL)
                                    .apply()
                            }

                            Toast.makeText(this@LoginActivity, "Welcome back!", Toast.LENGTH_SHORT).show()

                            // 2. Navigate to the Main Dashboard!
                            val intent = Intent(this@LoginActivity, MainActivity::class.java)
                            startActivity(intent)


                            finish()
                        }
                        is AuthState.Error -> {
                            // Restore UI and show the error message
                            loginButton.text = "Log In"
                            loginButton.isEnabled = true
                            emailEditText.isEnabled = true
                            passwordEditText.isEnabled = true

                            Toast.makeText(this@LoginActivity, state.message, Toast.LENGTH_LONG).show()
                            viewModel.clearError()
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val PREFS_AUTH = "munipulse_auth_prefs"
        private const val KEY_REMEMBER_ME = "remember_me"
        private const val KEY_SAVED_EMAIL = "saved_email"
    }
}