package my.n.munipulse.ui.profile

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import my.n.munipulse.R
import my.n.munipulse.data.model.Post
import my.n.munipulse.ui.posts.PostDetailFragment

class PublicProfileFragment : Fragment() {

    private lateinit var viewModel: PublicProfileViewModel
    private lateinit var gridAdapter: ProfilePostGridAdapter
    private var userId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        userId = arguments?.getString(ARG_USER_ID).orEmpty()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_public_profile, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewModel = ViewModelProvider(this)[PublicProfileViewModel::class.java]

        val toolbar = view.findViewById<View>(R.id.toolbar_public_profile)
        val scroll = view.findViewById<View>(R.id.scroll_public_profile)
        val baseTop = toolbar.paddingTop
        val baseBottom = scroll.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            toolbar.updatePadding(top = baseTop + bars.top)
            scroll.updatePadding(bottom = baseBottom + bars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(view)

        val tvHeaderTitle = view.findViewById<TextView>(R.id.tv_public_header_title)
        val tvAvatar = view.findViewById<TextView>(R.id.tv_pub_avatar)
        val tvName = view.findViewById<TextView>(R.id.tv_pub_name)
        val chipRole = view.findViewById<Chip>(R.id.chip_pub_role)
        val tvMeta = view.findViewById<TextView>(R.id.tv_pub_meta)
        val tvBio = view.findViewById<TextView>(R.id.tv_pub_bio)
        val tvWebsite = view.findViewById<TextView>(R.id.tv_pub_website)
        val tvScore = view.findViewById<TextView>(R.id.tv_pub_score)
        val progressImpact = view.findViewById<ProgressBar>(R.id.progress_pub_impact)
        val tvStatReports = view.findViewById<TextView>(R.id.tv_pub_stat_reports)
        val tvStatResolved = view.findViewById<TextView>(R.id.tv_pub_stat_resolved)
        val tvStatVotes = view.findViewById<TextView>(R.id.tv_pub_stat_votes)
        val tvStatRate = view.findViewById<TextView>(R.id.tv_pub_stat_rate)
        val tvReportsHeader = view.findViewById<TextView>(R.id.tv_pub_reports_header)
        val progressGrid = view.findViewById<ProgressBar>(R.id.progress_pub_grid)
        val recyclerPosts = view.findViewById<RecyclerView>(R.id.recycler_pub_posts)
        val emptyState = view.findViewById<View>(R.id.layout_pub_empty)
        val tvEmptyTitle = view.findViewById<TextView>(R.id.tv_pub_empty_title)
        val tvEmptySubtitle = view.findViewById<TextView>(R.id.tv_pub_empty_subtitle)

        gridAdapter = ProfilePostGridAdapter { post ->
            if (post.postId.isNotEmpty()) {
                requireActivity().supportFragmentManager.beginTransaction()
                    .replace(R.id.fragment_container, PostDetailFragment.newInstance(post.postId))
                    .addToBackStack(null)
                    .commit()
            } else {
                showPostPreview(post)
            }
        }
        recyclerPosts.apply {
            layoutManager = GridLayoutManager(requireContext(), 3)
            adapter = gridAdapter
        }

        view.findViewById<ImageButton>(R.id.btn_public_profile_back).setOnClickListener {
            requireActivity().supportFragmentManager.popBackStack()
        }

        view.findViewById<ImageButton>(R.id.btn_public_profile_share).setOnClickListener {
            val state = viewModel.uiState.value
            val name = state.displayName.ifBlank { "MuniPulse citizen" }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "Check out $name on MuniPulse (${state.civicScore} pts).")
            }
            startActivity(Intent.createChooser(intent, "Share profile"))
        }

        viewModel.load(userId)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    progressGrid.visibility = if (state.isLoading) View.VISIBLE else View.GONE

                    if (state.displayName.isNotEmpty()) {
                        tvHeaderTitle.text = state.displayName
                        tvName.text = state.displayName
                        tvAvatar.text = state.initials
                        chipRole.text = state.roleLabel
                        tvScore.text = "${state.civicScore} pts"
                        progressImpact.progress = (state.civicScore.coerceIn(0, 1000) / 10)
                    }

                    tvMeta.visibility = if (state.metaLine.isNotEmpty()) View.VISIBLE else View.GONE
                    tvMeta.text = state.metaLine

                    tvBio.visibility = if (state.bio.isNotEmpty()) View.VISIBLE else View.GONE
                    tvBio.text = state.bio

                    if (state.website.isNotEmpty()) {
                        tvWebsite.text = state.website
                        tvWebsite.visibility = View.VISIBLE
                        tvWebsite.setOnClickListener {
                            val url = if (state.website.startsWith("http://") || state.website.startsWith("https://")) {
                                state.website
                            } else {
                                "https://${state.website}"
                            }
                            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                .onFailure {
                                    context?.let { Toast.makeText(it, "Couldn't open link", Toast.LENGTH_SHORT).show() }
                                }
                        }
                    } else {
                        tvWebsite.visibility = View.GONE
                    }

                    tvStatReports.text = state.reportsCount.toString()
                    tvStatResolved.text = state.resolvedCount.toString()
                    tvStatVotes.text = state.upvotesCount.toString()
                    tvStatRate.text = "${state.successRate}%"
                    tvReportsHeader.text = if (state.reportsCount > 0) "Reports (${state.reportsCount})" else "Reports"

                    gridAdapter.submitList(state.publicPosts)
                    if (!state.isLoading && state.hiddenTitle != null) {
                        recyclerPosts.visibility = View.GONE
                        emptyState.visibility = View.VISIBLE
                        tvEmptyTitle.text = state.hiddenTitle
                        tvEmptySubtitle.text = state.hiddenSubtitle.orEmpty()
                    } else if (!state.isLoading) {
                        emptyState.visibility = View.GONE
                        recyclerPosts.visibility = View.VISIBLE
                    }
                }
            }
        }
    }

    private fun showPostPreview(post: Post) {
        val details = buildString {
            append("Status: ${post.status}")
            if (post.location.isNotBlank()) append("\nLocation: ${post.location}")
            if (post.category.isNotBlank()) append("\nCategory: ${post.category}")
            append("\nLikes: ${post.likeCount}")
            if (post.description.isNotBlank()) append("\n\n${post.description}")
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(post.title.ifBlank { "Report" })
            .setMessage(details)
            .setPositiveButton("Close", null)
            .setNegativeButton("Share") { _, _ ->
                val shareText = buildString {
                    append(post.title.ifBlank { "MuniPulse report" })
                    if (post.location.isNotBlank()) append(" — ${post.location}")
                    append("\nStatus: ${post.status}")
                    if (post.description.isNotBlank()) append("\n\n${post.description}")
                }
                startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        },
                        "Share report"
                    )
                )
            }
            .show()
    }

    companion object {
        private const val ARG_USER_ID = "arg_user_id"

        fun newInstance(userId: String): PublicProfileFragment {
            return PublicProfileFragment().apply {
                arguments = Bundle().apply { putString(ARG_USER_ID, userId) }
            }
        }
    }
}
