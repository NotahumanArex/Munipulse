package my.n.munipulse.ui.posts

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.FirebaseAuth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.storage.Storage
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.n.munipulse.R
import my.n.munipulse.data.repository.PostRepository
import my.n.munipulse.ui.settings.SettingsFragment
import java.io.ByteArrayOutputStream
import java.util.UUID

class CreatePostActivity : AppCompatActivity() {

    private lateinit var photoPreviewLayout: View
    private lateinit var photoEmptyLayout: View
    private lateinit var ivPreview: ImageView
    private lateinit var tilTitle: TextInputLayout
    private lateinit var tilDesc: TextInputLayout
    private lateinit var etTitle: EditText
    private lateinit var etDesc: EditText
    private lateinit var chipGroup: ChipGroup
    private lateinit var tvLocation: TextView
    private lateinit var btnLocation: Button
    private lateinit var checkboxTerms: MaterialCheckBox
    private lateinit var btnSubmit: Button
    private lateinit var progressSubmit: ProgressBar

    private val postRepository = PostRepository()
    private var selectedImageUri: Uri? = null
    private var cameraBitmap: Bitmap? = null
    private var selectedLocation: String = ""

    private val supabase = createSupabaseClient(
        supabaseUrl = "https://woqocnupxzzdtmopivbw.supabase.co",
        supabaseKey = "sb_publishable_hShUoe1_Jtqb1vW9j78LgQ_p9D_d1rP"
    ) {
        install(Storage)
    }

    private val galleryLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data ?: return@registerForActivityResult
            selectedImageUri = uri
            cameraBitmap = null
            ivPreview.setImageURI(uri)
            showPhotoPreview(true)
        }
    }

    private val cameraLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val bmp = result.data?.let {
                IntentCompat.getParcelableExtra(it, "data", Bitmap::class.java)
            } ?: return@registerForActivityResult
            cameraBitmap = bmp
            selectedImageUri = null
            ivPreview.setImageBitmap(bmp)
            showPhotoPreview(true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_create_post)

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar_create_post)
        val bottomBar = findViewById<View>(R.id.create_post_bottom_bar)
        val baseToolbarTop = toolbar.paddingTop
        val baseBottomPad = bottomBar.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.create_post_root)) { _, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val imeAndBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            toolbar.updatePadding(top = baseToolbarTop + sysBars.top)
            bottomBar.updatePadding(bottom = baseBottomPad + imeAndBars.bottom)
            insets
        }

        photoPreviewLayout = findViewById(R.id.layout_photo_preview)
        photoEmptyLayout = findViewById(R.id.layout_photo_empty)
        ivPreview = findViewById(R.id.iv_preview_photo)
        tilTitle = findViewById(R.id.til_issue_title)
        tilDesc = findViewById(R.id.til_issue_desc)
        etTitle = findViewById(R.id.et_issue_title)
        etDesc = findViewById(R.id.et_issue_desc)
        chipGroup = findViewById(R.id.chip_group_category)
        tvLocation = findViewById(R.id.tv_current_location)
        btnLocation = findViewById(R.id.btn_change_location)
        checkboxTerms = findViewById(R.id.checkbox_terms)
        btnSubmit = findViewById(R.id.btn_submit_report)
        progressSubmit = findViewById(R.id.progress_submit)

        toolbar.setNavigationOnClickListener { finish() }

        etTitle.doAfterTextChanged { tilTitle.error = null }
        etDesc.doAfterTextChanged { tilDesc.error = null }

        findViewById<Button>(R.id.btn_camera).setOnClickListener {
            cameraLauncher.launch(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
        }

        findViewById<Button>(R.id.btn_gallery).setOnClickListener {
            galleryLauncher.launch(
                Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            )
        }

        findViewById<Button>(R.id.btn_remove_photo).setOnClickListener {
            selectedImageUri = null
            cameraBitmap = null
            ivPreview.setImageDrawable(null)
            showPhotoPreview(false)
        }

        btnLocation.setOnClickListener { showLocationDialog() }
        btnSubmit.setOnClickListener { validateAndSubmit() }
    }

    private fun showPhotoPreview(hasPhoto: Boolean) {
        photoPreviewLayout.visibility = if (hasPhoto) View.VISIBLE else View.GONE
        photoEmptyLayout.visibility = if (hasPhoto) View.GONE else View.VISIBLE
    }

    private fun showLocationDialog() {
        val input = TextInputEditText(this).apply {
            hint = "Street, area, or landmark"
            setText(selectedLocation)
            setSelection(selectedLocation.length)
        }
        val pad = (20 * resources.displayMetrics.density).toInt()
        val container = android.widget.FrameLayout(this).apply {
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("Issue location")
            .setView(container)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                selectedLocation = input.text?.toString()?.trim().orEmpty()
                if (selectedLocation.isNotEmpty()) {
                    tvLocation.text = selectedLocation
                    btnLocation.text = "Change"
                } else {
                    tvLocation.text = "Add street or landmark"
                    btnLocation.text = "Add"
                }
            }
            .show()
    }

    private fun validateAndSubmit() {
        val title = etTitle.text?.toString()?.trim().orEmpty()
        val desc = etDesc.text?.toString()?.trim().orEmpty()
        val selectedChipId = chipGroup.checkedChipId

        var hasError = false
        if (title.isEmpty()) {
            tilTitle.error = "Please add a short title"
            hasError = true
        }
        if (desc.isEmpty()) {
            tilDesc.error = "Please describe the issue"
            hasError = true
        }
        if (hasError) return

        if (selectedChipId == View.NO_ID) {
            Toast.makeText(this, "Please select a category", Toast.LENGTH_SHORT).show()
            return
        }

        if (!checkboxTerms.isChecked) {
            Toast.makeText(this, "Please confirm this report is accurate", Toast.LENGTH_SHORT).show()
            return
        }

        val category = findViewById<Chip>(selectedChipId).text.toString()
        setSubmitting(true)

        if (selectedImageUri != null || cameraBitmap != null) {
            lifecycleScope.launch { uploadToSupabase(title, desc, category) }
        } else {
            saveToFirestore(title, desc, category, "")
        }
    }

    private suspend fun uploadToSupabase(title: String, desc: String, category: String) {
        val bucket = supabase.storage.from("post-images")
        val fileName = "${UUID.randomUUID()}.jpg"

        try {
            val bytes = withContext(Dispatchers.IO) {
                selectedImageUri?.let { uri ->
                    contentResolver.openInputStream(uri)?.use { it.readBytes() }
                } ?: cameraBitmap?.let { bmp ->
                    val baos = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                    baos.toByteArray()
                }
            }

            if (bytes != null) {
                bucket.upload(fileName, bytes)
                val publicUrl = bucket.publicUrl(fileName)
                saveToFirestore(title, desc, category, publicUrl)
            } else {
                saveToFirestore(title, desc, category, "")
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                setSubmitting(false)
                Toast.makeText(this@CreatePostActivity, "Upload failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun saveToFirestore(title: String, desc: String, category: String, imageUrl: String) {
        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: "anonymous"
        val isAnonymousDefault = getSharedPreferences(SettingsFragment.PREFS_SETTINGS, Context.MODE_PRIVATE)
            .getBoolean(SettingsFragment.KEY_ANONYMOUS_DEFAULT, false)

        postRepository.createPost(
            title = title,
            description = desc,
            category = category,
            location = selectedLocation,
            imageUrl = imageUrl,
            userId = userId,
            isAnonymous = isAnonymousDefault
        ) { result ->
            result.fold(
                onSuccess = {
                    Toast.makeText(this, "Report published!", Toast.LENGTH_SHORT).show()
                    finish()
                },
                onFailure = { e ->
                    setSubmitting(false)
                    Toast.makeText(this, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    private fun setSubmitting(loading: Boolean) {
        btnSubmit.isEnabled = !loading
        btnSubmit.text = if (loading) "Publishing…" else getString(R.string.btn_submit)
        progressSubmit.visibility = if (loading) View.VISIBLE else View.GONE
    }
}
