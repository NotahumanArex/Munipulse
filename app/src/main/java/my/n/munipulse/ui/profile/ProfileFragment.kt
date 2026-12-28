package my.n.munipulse.ui.profile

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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import my.n.munipulse.R
import my.n.munipulse.data.model.Post
import my.n.munipulse.ui.posts.CreatePostActivity
import my.n.munipulse.ui.posts.PostDetailFragment
import my.n.munipulse.ui.search.SearchFragment
import my.n.munipulse.ui.settings.SettingsFragment

class ProfileFragment : Fragment() {

    private lateinit var viewModel: ProfileViewModel
    private lateinit var gridAdapter: ProfilePostGridAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_profile, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewModel = ViewModelProvider(this)[ProfileViewModel::class.java]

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

        val swipeRefresh = view.findViewById<SwipeRefreshLayout>(R.id.swipe_profile_refresh)
        val tvName = view.findViewById<TextView>(R.id.tv_profile_name)
        val tvLocation = view.findViewById<TextView>(R.id.tv_profile_sub)
        val tvCivicScore = view.findViewById<TextView>(R.id.tv_impact_score)
        val tvImpactHint = view.findViewById<TextView>(R.id.tv_impact_hint)
        val tvAvatar = view.findViewById<TextView>(R.id.tv_profile_avatar)
        val tvRoleBadge = view.findViewById<TextView>(R.id.chip_verified)
        val tvStatReports = view.findViewById<TextView>(R.id.tv_stat_reports)
        val tvStatResolved = view.findViewById<TextView>(R.id.tv_stat_resolved)
        val tvStatUpvotes = view.findViewById<TextView>(R.id.tv_stat_upvotes)
        val tvStatSuccess = view.findViewById<TextView>(R.id.tv_stat_success)
        val progressImpact = view.findViewById<ProgressBar>(R.id.progress_impact)
        val scrollBadges = view.findViewById<View>(R.id.scroll_badges)
        val chipGroupBadges = view.findViewById<ChipGroup>(R.id.chip_group_badges)

        val tvTabMyReports = view.findViewById<TextView>(R.id.tv_tab_my_reports)
        val tvTabSaved = view.findViewById<TextView>(R.id.tv_tab_saved_posts)
        val ivTabSavedIcon = view.findViewById<ImageView>(R.id.iv_tab_saved_icon)
        val indicatorMyReports = view.findViewById<View>(R.id.indicator_my_reports)
        val indicatorSaved = view.findViewById<View>(R.id.indicator_saved_posts)
        val recyclerGrid = view.findViewById<RecyclerView>(R.id.recycler_my_posts_grid)
        val progressGrid = view.findViewById<ProgressBar>(R.id.progress_profile_grid)
        val emptyState = view.findViewById<View>(R.id.layout_profile_empty)
        val ivEmptyIcon = view.findViewById<ImageView>(R.id.iv_profile_empty_icon)
        val tvEmptyTitle = view.findViewById<TextView>(R.id.tv_profile_empty_title)
        val tvEmptySubtitle = view.findViewById<TextView>(R.id.tv_profile_empty_subtitle)
        val btnEmptyAction = view.findViewById<MaterialButton>(R.id.btn_profile_empty_action)

        gridAdapter = ProfilePostGridAdapter { post ->
            if (post.postId.isNotEmpty()) {
                requireActivity().supportFragmentManager.beginTransaction()
                    .replace(R.id.fragment_container, PostDetailFragment.newInstance(post.postId))
                    .addToBackStack(null)
                    .commit()
            } else {
                showPostPreviewDialog(post, viewModel.uiState.value.showingSavedTab)
            }
        }
        recyclerGrid.apply {
            layoutManager = GridLayoutManager(requireContext(), 3)
            adapter = gridAdapter
        }

        swipeRefresh.apply {
            setColorSchemeResources(R.color.mp_orange, R.color.mp_blue)
            setOnRefreshListener { viewModel.refresh() }
        }

        val openEditProfile = View.OnClickListener {
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, EditProfileFragment())
                .addToBackStack(null)
                .commit()
        }
        view.findViewById<Button>(R.id.btn_edit_profile).setOnClickListener(openEditProfile)
        tvAvatar.setOnClickListener(openEditProfile)

        view.findViewById<Button>(R.id.btn_share_profile).setOnClickListener {
            val state = viewModel.uiState.value
            val name = state.displayName.ifBlank { "MuniPulse citizen" }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "Check out $name's civic impact on MuniPulse (${state.civicScore} pts).")
            }
            startActivity(Intent.createChooser(intent, "Share profile"))
        }

        view.findViewById<View>(R.id.btn_profile_search).setOnClickListener {
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, SearchFragment())
                .addToBackStack(null)
                .commit()
        }

        view.findViewById<View>(R.id.btn_profile_menu).setOnClickListener {
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, SettingsFragment())
                .addToBackStack(null)
                .commit()
        }

        val showMyReports = View.OnClickListener { viewModel.selectTab(showSaved = false) }
        view.findViewById<View>(R.id.stat_reports_box).setOnClickListener(showMyReports)
        view.findViewById<View>(R.id.stat_resolved_box).setOnClickListener(showMyReports)
        view.findViewById<View>(R.id.stat_upvotes_box).setOnClickListener {
            Toast.makeText(context, "Total likes received on your reports", Toast.LENGTH_SHORT).show()
        }
        view.findViewById<View>(R.id.stat_success_box).setOnClickListener {
            Toast.makeText(context, "Percentage of your reports marked Resolved", Toast.LENGTH_SHORT).show()
        }

        view.findViewById<View>(R.id.tab_my_reports).setOnClickListener(showMyReports)
        view.findViewById<View>(R.id.tab_saved_posts).setOnClickListener {
            viewModel.selectTab(showSaved = true)
        }

        btnEmptyAction.setOnClickListener {
            if (viewModel.uiState.value.showingSavedTab) {
                activity?.findViewById<View>(R.id.nav_home)?.performClick()
            } else {
                startActivity(Intent(requireContext(), CreatePostActivity::class.java))
            }
        }

        scrollBadges.visibility = if (chipGroupBadges.childCount > 0) View.VISIBLE else View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    val ctx = requireContext()
                    val activeColor = ContextCompat.getColor(ctx, R.color.text_primary)
                    val inactiveColor = ContextCompat.getColor(ctx, R.color.text_secondary)
                    val coral = ContextCompat.getColor(ctx, R.color.mp_orange)
                    val transparent = ContextCompat.getColor(ctx, android.R.color.transparent)

                    tvName.text = state.displayName
                    tvAvatar.text = state.initials
                    tvLocation.text = state.subtitle
                    tvRoleBadge.text = state.roleLabel
                    tvCivicScore.text = "${state.civicScore} pts"
                    progressImpact.progress = (state.civicScore.coerceIn(0, 1000) / 10)

                    tvStatReports.text = state.reportsCount.toString()
                    tvStatResolved.text = state.resolvedCount.toString()
                    tvStatUpvotes.text = state.upvotesCount.toString()
                    tvStatSuccess.text = "${state.successRate}%"
                    tvImpactHint.text = if (state.reportsCount == 0) {
                        "Share a report to build your civic impact."
                    } else {
                        "${state.resolvedCount} of ${state.reportsCount} reports resolved"
                    }

                    tvTabMyReports.text = if (state.myReports.isNotEmpty()) {
                        "My Reports (${state.myReports.size})"
                    } else {
                        "My Reports"
                    }
                    tvTabSaved.text = if (state.savedPosts.isNotEmpty()) {
                        "Saved (${state.savedPosts.size})"
                    } else {
                        "Saved"
                    }

                    if (state.showingSavedTab) {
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

                    progressGrid.visibility = if (state.isLoading) View.VISIBLE else View.GONE
                    swipeRefresh.isRefreshing = state.isRefreshing

                    val items = if (state.showingSavedTab) state.savedPosts else state.myReports
                    gridAdapter.submitList(items)

                    if (!state.isLoading && items.isEmpty()) {
                        recyclerGrid.visibility = View.GONE
                        emptyState.visibility = View.VISIBLE
                        if (state.showingSavedTab) {
                            ivEmptyIcon.setImageResource(R.drawable.ic_bookmark_border)
                            tvEmptyTitle.text = "No saved posts yet"
                            tvEmptySubtitle.text = "Use the 3-dot menu on any post to save it here."
                            btnEmptyAction.text = "Browse Feed"
                            btnEmptyAction.backgroundTintList = ColorStateList.valueOf(
                                ContextCompat.getColor(ctx, R.color.mp_blue)
                            )
                        } else {
                            ivEmptyIcon.setImageResource(R.drawable.ic_munipulse_logo)
                            tvEmptyTitle.text = "No reports yet"
                            tvEmptySubtitle.text = "Share your first neighborhood report to track updates here."
                            btnEmptyAction.text = "Create Report"
                            btnEmptyAction.backgroundTintList = ColorStateList.valueOf(coral)
                        }
                    } else {
                        emptyState.visibility = View.GONE
                        recyclerGrid.visibility = View.VISIBLE
                    }

                    state.message?.let { msg ->
                        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                        viewModel.clearMessage()
                    }
                }
            }
        }
    }

    private fun showPostPreviewDialog(post: Post, isSavedTab: Boolean) {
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

        if (isSavedTab && post.postId.isNotEmpty()) {
            builder.setNeutralButton("Unsave") { _, _ -> viewModel.unsavePost(post.postId) }
        }
        builder.show()
    }
}
