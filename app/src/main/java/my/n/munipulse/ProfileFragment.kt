package my.n.munipulse.fragments

import User
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.gms.tasks.Tasks
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import my.n.munipulse.R
import my.n.munipulse.adapters.ProfilePostGridAdapter
import my.n.munipulse.models.Post

class ProfileFragment : Fragment() {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private var profileListener: ListenerRegistration? = null
    private var myReportsListener: ListenerRegistration? = null
    private var savedPostsListener: ListenerRegistration? = null

    private var myReports: List<Post> = emptyList()
    private var savedPosts: List<Post> = emptyList()
    private var showingSavedTab = false

    private lateinit var gridAdapter: ProfilePostGridAdapter
    private lateinit var tvName: TextView
    private lateinit var tvLocation: TextView
    private lateinit var tvCivicScore: TextView
    private lateinit var tvAvatar: TextView
    private lateinit var tvRoleBadge: TextView
    private lateinit var tvStatReports: TextView
    private lateinit var tvStatResolved: TextView
    private lateinit var tvStatUpvotes: TextView
    private lateinit var tvStatSuccess: TextView
    private lateinit var progressImpact: ProgressBar

    private lateinit var tvTabMyReports: TextView
    private lateinit var tvTabSaved: TextView
    private lateinit var ivTabSavedIcon: ImageView
    private lateinit var indicatorMyReports: View
    private lateinit var indicatorSaved: View
    private lateinit var recyclerGrid: RecyclerView
    private lateinit var progressGrid: ProgressBar
    private lateinit var emptyState: View
    private lateinit var ivEmptyIcon: ImageView
    private lateinit var tvEmptyTitle: TextView
    private lateinit var tvEmptySubtitle: TextView

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_profile, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val toolbar = view.findViewById<View>(R.id.toolbar_profile)
        val scrollView = view.findViewById<View>(R.id.scroll_profile)
        val baseToolbarTop = toolbar.paddingTop
        val baseScrollBottom = scrollView.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            toolbar.updatePadding(top = baseToolbarTop + bars.top)
            scrollView.updatePadding(bottom = baseScrollBottom + bars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(view)

        tvName = view.findViewById(R.id.tv_profile_name)
        tvLocation = view.findViewById(R.id.tv_profile_sub)
        tvCivicScore = view.findViewById(R.id.tv_impact_score)
        tvAvatar = view.findViewById(R.id.tv_profile_avatar)
        tvRoleBadge = view.findViewById(R.id.chip_verified)
        tvStatReports = view.findViewById(R.id.tv_stat_reports)
        tvStatResolved = view.findViewById(R.id.tv_stat_resolved)
        tvStatUpvotes = view.findViewById(R.id.tv_stat_upvotes)
        tvStatSuccess = view.findViewById(R.id.tv_stat_success)
        progressImpact = view.findViewById(R.id.progress_impact)

        tvTabMyReports = view.findViewById(R.id.tv_tab_my_reports)
        tvTabSaved = view.findViewById(R.id.tv_tab_saved_posts)
        ivTabSavedIcon = view.findViewById(R.id.iv_tab_saved_icon)
        indicatorMyReports = view.findViewById(R.id.indicator_my_reports)
        indicatorSaved = view.findViewById(R.id.indicator_saved_posts)
        recyclerGrid = view.findViewById(R.id.recycler_my_posts_grid)
        progressGrid = view.findViewById(R.id.progress_profile_grid)
        emptyState = view.findViewById(R.id.layout_profile_empty)
        ivEmptyIcon = view.findViewById(R.id.iv_profile_empty_icon)
        tvEmptyTitle = view.findViewById(R.id.tv_profile_empty_title)
        tvEmptySubtitle = view.findViewById(R.id.tv_profile_empty_subtitle)

        gridAdapter = ProfilePostGridAdapter { post -> showPostPreviewDialog(post) }
        recyclerGrid.apply {
            layoutManager = GridLayoutManager(requireContext(), 3)
            adapter = gridAdapter
        }

        view.findViewById<View>(R.id.tab_my_reports).setOnClickListener {
            showingSavedTab = false
            updateTabUi()
            renderGrid()
        }

        view.findViewById<View>(R.id.tab_saved_posts).setOnClickListener {
            showingSavedTab = true
            updateTabUi()
            renderGrid()
        }

        view.findViewById<Button>(R.id.btn_edit_profile).setOnClickListener {
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, EditProfileFragment())
                .addToBackStack(null)
                .commit()
        }

        view.findViewById<Button>(R.id.btn_share_profile).setOnClickListener {
            val name = tvName.text?.toString().orEmpty().ifBlank { "MuniPulse citizen" }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "Check out $name's civic impact on MuniPulse (${tvCivicScore.text}).")
            }
            startActivity(Intent.createChooser(intent, "Share profile"))
        }

        view.findViewById<View>(R.id.btn_profile_menu).setOnClickListener {
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, SettingsFragment())
                .addToBackStack(null)
                .commit()
        }

        updateTabUi()
        startRealtimeListeners()
    }

    private fun startRealtimeListeners() {
        val currentUserId = auth.currentUser?.uid
        if (currentUserId == null) {
            context?.let { Toast.makeText(it, "User not logged in", Toast.LENGTH_SHORT).show() }
            renderGrid()
            return
        }

        progressGrid.visibility = View.VISIBLE

        // 1. Real-time user profile document
        profileListener?.remove()
        profileListener = db.collection("users").document(currentUserId)
            .addSnapshotListener { document, error ->
                if (error != null) {
                    context?.let {
                        Toast.makeText(it, "Error loading profile: ${error.localizedMessage}", Toast.LENGTH_SHORT).show()
                    }
                    return@addSnapshotListener
                }

                if (document != null && document.exists()) {
                    val user = document.toObject(User::class.java)
                    if (user != null) {
                        val displayName = user.displayName()
                            .ifBlank { document.getString("name").orEmpty() }
                        tvName.text = displayName
                        tvAvatar.text = user.initials().ifBlank {
                            displayName.firstOrNull()?.uppercaseChar()?.toString().orEmpty()
                        }

                        val locationText = if (user.location.isNotEmpty()) user.location else "Location not set"
                        val emailText = user.email.ifEmpty { auth.currentUser?.email ?: "" }
                        tvLocation.text = if (emailText.isNotEmpty()) "$locationText · $emailText" else locationText

                        tvCivicScore.text = "${user.civicScore} pts"
                        progressImpact.progress = (user.civicScore.coerceIn(0, 1000) / 10)
                        tvRoleBadge.text = user.role.replaceFirstChar { it.uppercase() }
                    }
                }
            }

        // 2. Real-time My Reports + live stats calculation
        myReportsListener?.remove()
        myReportsListener = db.collection("posts")
            .whereEqualTo("userId", currentUserId)
            .addSnapshotListener { snapshots, _ ->
                if (!isAdded) return@addSnapshotListener
                myReports = snapshots?.documents
                    ?.mapNotNull { doc -> runCatching { doc.toObject(Post::class.java) }.getOrNull() }
                    ?.sortedByDescending { it.timestamp?.time ?: 0L }
                    .orEmpty()

                val total = myReports.size
                val resolved = myReports.count { it.status.equals("Resolved", ignoreCase = true) }
                val totalLikes = myReports.sumOf { it.likeCount.coerceAtLeast(0L) }
                val rate = if (total > 0) (resolved * 100) / total else 0

                tvStatReports.text = total.toString()
                tvStatResolved.text = resolved.toString()
                tvStatUpvotes.text = totalLikes.toString()
                tvStatSuccess.text = "$rate%"

                progressGrid.visibility = View.GONE
                if (!showingSavedTab) renderGrid()
            }

        // 3. Real-time Saved Posts (users/{uid}/saved_posts/{postId})
        savedPostsListener?.remove()
        savedPostsListener = db.collection("users").document(currentUserId)
            .collection("saved_posts")
            .addSnapshotListener { savedSnapshots, _ ->
                if (!isAdded) return@addSnapshotListener
                val orderedIds = savedSnapshots?.documents
                    ?.sortedByDescending { it.getLong("savedAt") ?: 0L }
                    ?.mapNotNull { doc -> doc.getString("postId")?.takeIf { it.isNotBlank() } ?: doc.id.takeIf { it.isNotBlank() } }
                    .orEmpty()

                if (orderedIds.isEmpty()) {
                    savedPosts = emptyList()
                    progressGrid.visibility = View.GONE
                    if (showingSavedTab) renderGrid()
                    return@addSnapshotListener
                }

                val tasks = orderedIds.map { id -> db.collection("posts").document(id).get() }
                Tasks.whenAllComplete(tasks).addOnSuccessListener {
                    if (!isAdded) return@addOnSuccessListener
                    savedPosts = tasks.mapNotNull { task ->
                        if (task.isSuccessful) {
                            val snap = task.result as? DocumentSnapshot
                            snap?.takeIf { it.exists() }?.let {
                                runCatching { it.toObject(Post::class.java) }.getOrNull()
                            }
                        } else {
                            null
                        }
                    }
                    progressGrid.visibility = View.GONE
                    if (showingSavedTab) renderGrid()
                }
            }
    }

    private fun updateTabUi() {
        val ctx = requireContext()
        val activeColor = ContextCompat.getColor(ctx, R.color.mp_blue_dark)
        val inactiveColor = ContextCompat.getColor(ctx, R.color.text_secondary)
        val coral = ContextCompat.getColor(ctx, R.color.mp_orange)
        val transparent = ContextCompat.getColor(ctx, android.R.color.transparent)

        if (showingSavedTab) {
            tvTabMyReports.setTextColor(inactiveColor)
            indicatorMyReports.setBackgroundColor(transparent)
            tvTabSaved.setTextColor(activeColor)
            ivTabSavedIcon.imageTintList = ColorStateList.valueOf(coral)
            indicatorSaved.setBackgroundColor(coral)
        } else {
            tvTabMyReports.setTextColor(activeColor)
            indicatorMyReports.setBackgroundColor(coral)
            tvTabSaved.setTextColor(inactiveColor)
            ivTabSavedIcon.imageTintList = ColorStateList.valueOf(inactiveColor)
            indicatorSaved.setBackgroundColor(transparent)
        }
    }

    private fun renderGrid() {
        val items = if (showingSavedTab) savedPosts else myReports
        gridAdapter.submitList(items)

        if (items.isEmpty()) {
            recyclerGrid.visibility = View.GONE
            emptyState.visibility = View.VISIBLE
            if (showingSavedTab) {
                ivEmptyIcon.setImageResource(R.drawable.ic_bookmark_border)
                tvEmptyTitle.text = "No saved posts yet"
                tvEmptySubtitle.text = "Use the 3-dot menu on any post to save it here."
            } else {
                ivEmptyIcon.setImageResource(R.drawable.ic_munipulse_logo)
                tvEmptyTitle.text = "No reports yet"
                tvEmptySubtitle.text = "Tap the + button on Home to share your first report."
            }
        } else {
            emptyState.visibility = View.GONE
            recyclerGrid.visibility = View.VISIBLE
        }
    }

    private fun showPostPreviewDialog(post: Post) {
        val details = buildString {
            append("Status: ${post.status}")
            if (post.location.isNotBlank()) append("\nLocation: ${post.location}")
            if (post.category.isNotBlank()) append("\nCategory: ${post.category}")
            append("\nLikes: ${post.likeCount}")
            if (post.description.isNotBlank()) append("\n\n${post.description}")
        }

        val builder = MaterialAlertDialogBuilder(requireContext())
            .setTitle(post.title.ifBlank { "Report" })
            .setMessage(details)
            .setPositiveButton("Close", null)

        if (showingSavedTab && post.postId.isNotEmpty()) {
            builder.setNeutralButton("Unsave") { _, _ ->
                val uid = auth.currentUser?.uid ?: return@setNeutralButton
                db.collection("users").document(uid)
                    .collection("saved_posts").document(post.postId)
                    .delete()
                    .addOnSuccessListener {
                        context?.let { Toast.makeText(it, "Removed from saved posts", Toast.LENGTH_SHORT).show() }
                    }
                    .addOnFailureListener { e ->
                        context?.let { Toast.makeText(it, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show() }
                    }
            }
        }
        builder.show()
    }

    override fun onDestroyView() {
        profileListener?.remove()
        myReportsListener?.remove()
        savedPostsListener?.remove()
        profileListener = null
        myReportsListener = null
        savedPostsListener = null
        super.onDestroyView()
    }
}
