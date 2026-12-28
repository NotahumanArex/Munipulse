package my.n.munipulse.ui.auth

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import my.n.munipulse.R

/**
 * UI-first two-step Phone + OTP login screen matching the Midnight Hero Sheet design.
 * Hook Firebase PhoneAuthProvider into [onSendOtp] and [onVerifyOtp] during backend integration.
 */
class PhoneLoginActivity : AppCompatActivity() {

    private var selectedCountryCode = "+91"
    private var resendJob: Job? = null

    private lateinit var heroTitle: TextView
    private lateinit var heroSubtitle: TextView
    private lateinit var stepPhone: View
    private lateinit var stepOtp: View
    private lateinit var btnCountryCode: MaterialButton
    private lateinit var etPhone: TextInputEditText
    private lateinit var tvPhoneError: TextView
    private lateinit var tvOtpSentTo: TextView
    private lateinit var tvOtpError: TextView
    private lateinit var tvResendCode: TextView
    private lateinit var otpBoxes: List<EditText>

    private val countryOptions = arrayOf(
        "+91  India",
        "+1   United States / Canada",
        "+44  United Kingdom",
        "+61  Australia",
        "+971 UAE",
        "+65  Singapore"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_phone_login)

        val contentRoot = findViewById<View>(android.R.id.content)
        ViewCompat.setOnApplyWindowInsetsListener(contentRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.updatePadding(top = bars.top, bottom = bars.bottom)
            insets
        }

        heroTitle = findViewById(R.id.tv_hero_title)
        heroSubtitle = findViewById(R.id.tv_hero_subtitle)
        stepPhone = findViewById(R.id.layout_step_phone)
        stepOtp = findViewById(R.id.layout_step_otp)
        btnCountryCode = findViewById(R.id.btn_country_code)
        etPhone = findViewById(R.id.et_phone_number)
        tvPhoneError = findViewById(R.id.tv_phone_error)
        tvOtpSentTo = findViewById(R.id.tv_otp_sent_to)
        tvOtpError = findViewById(R.id.tv_otp_error)
        tvResendCode = findViewById(R.id.tv_resend_code)

        otpBoxes = listOf(
            findViewById(R.id.et_otp_1),
            findViewById(R.id.et_otp_2),
            findViewById(R.id.et_otp_3),
            findViewById(R.id.et_otp_4),
            findViewById(R.id.et_otp_5),
            findViewById(R.id.et_otp_6)
        )

        setupListeners()
        setupOtpBoxes()
    }

    private fun setupListeners() {
        findViewById<ImageButton>(R.id.btn_back).setOnClickListener {
            if (stepOtp.visibility == View.VISIBLE) showPhoneStep() else finish()
        }

        findViewById<TextView>(R.id.tv_back_to_email).setOnClickListener { finish() }

        btnCountryCode.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle("Select country code")
                .setItems(countryOptions) { _, which ->
                    selectedCountryCode = countryOptions[which].substringBefore(" ")
                    btnCountryCode.text = "$selectedCountryCode ▾"
                }
                .show()
        }

        etPhone.doAfterTextChanged { tvPhoneError.visibility = View.GONE }

        findViewById<MaterialButton>(R.id.btn_send_otp).setOnClickListener { onSendOtp() }
        findViewById<TextView>(R.id.tv_change_number).setOnClickListener { showPhoneStep() }
        findViewById<MaterialButton>(R.id.btn_verify_otp).setOnClickListener { onVerifyOtp() }

        tvResendCode.setOnClickListener {
            if (tvResendCode.isEnabled) {
                Toast.makeText(this, "OTP resent (demo UI)", Toast.LENGTH_SHORT).show()
                startResendCountdown()
            }
        }
    }

    private fun setupOtpBoxes() {
        otpBoxes.forEachIndexed { index, editText ->
            editText.doAfterTextChanged { text ->
                tvOtpError.visibility = View.GONE
                if (text?.length == 1 && index < otpBoxes.lastIndex) {
                    otpBoxes[index + 1].requestFocus()
                }
            }
            editText.setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_DEL &&
                    event.action == KeyEvent.ACTION_DOWN &&
                    editText.text.isEmpty() &&
                    index > 0
                ) {
                    otpBoxes[index - 1].requestFocus()
                    true
                } else {
                    false
                }
            }
        }
    }

    private fun onSendOtp() {
        val digits = etPhone.text?.toString().orEmpty().filter { it.isDigit() }
        if (digits.length < 7) {
            tvPhoneError.text = "Please enter a valid mobile number"
            tvPhoneError.visibility = View.VISIBLE
            return
        }

        val formattedNumber = "$selectedCountryCode $digits"
        tvOtpSentTo.text = "Sent to $formattedNumber"

        // Switch UI smoothly to Step 2 (OTP Entry)
        heroTitle.text = "Verify code"
        heroSubtitle.text = "Enter the 6-digit code we sent to your phone"
        stepPhone.visibility = View.GONE
        stepOtp.visibility = View.VISIBLE
        otpBoxes.forEach { it.text?.clear() }
        otpBoxes.first().requestFocus()
        startResendCountdown()

        // TODO (backend phase): Trigger Firebase PhoneAuthProvider.verifyPhoneNumber() here
    }

    private fun showPhoneStep() {
        resendJob?.cancel()
        heroTitle.text = "Phone sign in"
        heroSubtitle.text = "We'll send a 6-digit code to verify your number"
        stepOtp.visibility = View.GONE
        stepPhone.visibility = View.VISIBLE
        tvOtpError.visibility = View.GONE
    }

    private fun onVerifyOtp() {
        val code = otpBoxes.joinToString("") { it.text?.toString().orEmpty() }
        if (code.length < 6) {
            tvOtpError.text = "Please enter all 6 digits"
            tvOtpError.visibility = View.VISIBLE
            return
        }

        // TODO (backend phase): Verify OTP credential with Firebase Auth and navigate to MainActivity
        Toast.makeText(this, "OTP UI ready — connect Firebase Phone Auth next", Toast.LENGTH_SHORT).show()
    }

    private fun startResendCountdown() {
        resendJob?.cancel()
        tvResendCode.isEnabled = false
        tvResendCode.setTextColor(ContextCompat.getColor(this, R.color.text_hint))

        resendJob = lifecycleScope.launch {
            for (seconds in RESEND_SECONDS downTo 1) {
                tvResendCode.text = "Resend code in ${seconds}s"
                delay(1_000L)
            }
            tvResendCode.isEnabled = true
            tvResendCode.text = "Resend code"
            tvResendCode.setTextColor(ContextCompat.getColor(this@PhoneLoginActivity, R.color.mp_orange))
        }
    }

    override fun onDestroy() {
        resendJob?.cancel()
        super.onDestroy()
    }

    companion object {
        private const val RESEND_SECONDS = 30
    }
}
