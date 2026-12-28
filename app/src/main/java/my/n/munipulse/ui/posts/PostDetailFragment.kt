package my.n.munipulse.ui.posts

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.launch
import my.n.munipulse.R
import my.n.munipulse.ui.feed.FeedAdapter

/**
 * Full single-post detail screen opened when tapping any report tile on Profile
 * (My Reports / Saved) or on another user's public profile.
 * Reuses [FeedAdapter] so Like, Comments (with Reply & owner Delete), Share,
 * Save/Unsave, Follow, Report, Edit, Delete, and clickable author profiles all work live.
 */
class PostDetailFragment : Fragment() {

    private lateinit var viewModel: PostDetailViewModel
    private lateinit var postAdapter: FeedAdapter
    private var postId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        postId = arguments?.getString(ARG_POST_ID).orEmpty()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_post_detail, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewModel = ViewModelProvider(this)[PostDetailViewModel::class.java]

        val toolbar = view.findViewById<View>(R.id.toolbar_post_detail)
        val recycler = view.findViewById<RecyclerView>(R.id.recycler_post_detail)
        val progress = view.findViewById<ProgressBar>(R.id.progress_post_detail)
        val emptyState = view.findViewById<View>(R.id.layout_post_detail_empty)
        val tvEmptyMsg = view.findViewById<TextView>(R.id.tv_post_detail_empty_msg)
        val tvHeader = view.findViewById<TextView>(R.id.tv_post_detail_header)

        val baseTop = toolbar.paddingTop
        val baseBottom = recycler.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            toolbar.updatePadding(top = baseTop + bars.top)
            recycler.updatePadding(bottom = baseBottom + bars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(view)

        view.findViewById<ImageButton>(R.id.btn_post_detail_back).setOnClickListener {
            requireActivity().supportFragmentManager.popBackStack()
        }

        postAdapter = FeedAdapter()
        recycler.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = postAdapter
        }

        viewModel.load(postId)

        var lastAuthorNames: Map<String, String> = emptyMap()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    progress.visibility = if (state.isLoading) View.VISIBLE else View.GONE

                    if (state.publicAuthorNames != lastAuthorNames) {
                        lastAuthorNames = state.publicAuthorNames
                        postAdapter.setPublicAuthorNames(state.publicAuthorNames)
                    }

                    val post = state.post
                    when {
                        post != null -> {
                            emptyState.visibility = View.GONE
                            recycler.visibility = View.VISIBLE
                            tvHeader.text = post.title.ifBlank { "Post" }
                            postAdapter.submitList(listOf(post))
                        }
                        !state.isLoading && state.isMissing -> {
                            recycler.visibility = View.GONE
                            emptyState.visibility = View.VISIBLE
                            tvHeader.text = "Post"
                            tvEmptyMsg.text = "This post may have been deleted."
                        }
                        !state.isLoading && state.errorMessage != null -> {
                            recycler.visibility = View.GONE
                            emptyState.visibility = View.VISIBLE
                            tvEmptyMsg.text = state.errorMessage
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val ARG_POST_ID = "arg_post_id"

        fun newInstance(postId: String): PostDetailFragment {
            return PostDetailFragment().apply {
                arguments = Bundle().apply { putString(ARG_POST_ID, postId) }
            }
        }
    }
}
