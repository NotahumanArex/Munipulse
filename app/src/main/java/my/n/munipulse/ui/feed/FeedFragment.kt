package my.n.munipulse.ui.feed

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
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import kotlinx.coroutines.launch
import my.n.munipulse.R
import my.n.munipulse.ui.ai.AiAssistantFragment
import my.n.munipulse.ui.search.SearchFragment
import my.n.munipulse.ui.settings.SettingsFragment

class FeedFragment : Fragment() {

    private lateinit var viewModel: FeedViewModel
    private lateinit var feedAdapter: FeedAdapter

    private var recyclerView: RecyclerView? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_feed, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewModel = ViewModelProvider(this)[FeedViewModel::class.java]

        val appBar = view.findViewById<View>(R.id.app_bar)
        val recycler = view.findViewById<RecyclerView>(R.id.recycler_feed)
        val swipeRefresh = view.findViewById<SwipeRefreshLayout>(R.id.swipe_refresh)
        val emptyState = view.findViewById<View>(R.id.layout_feed_empty)
        val loadingIndicator = view.findViewById<ProgressBar>(R.id.progress_feed_loading)
        val tvLocation = view.findViewById<TextView>(R.id.tv_location)
        recyclerView = recycler

        val baseAppBarTop = appBar.paddingTop
        val baseRecyclerBottom = recycler.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            appBar.updatePadding(top = baseAppBarTop + bars.top)
            recycler.updatePadding(bottom = baseRecyclerBottom + bars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(view)

        view.findViewById<ImageButton>(R.id.btn_feed_ai).setOnClickListener {
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, AiAssistantFragment())
                .addToBackStack(null)
                .commit()
        }

        view.findViewById<ImageButton>(R.id.btn_feed_search).setOnClickListener {
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, SearchFragment())
                .addToBackStack(null)
                .commit()
        }

        view.findViewById<ImageButton>(R.id.btn_settings).setOnClickListener {
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, SettingsFragment())
                .addToBackStack(null)
                .commit()
        }

        feedAdapter = FeedAdapter()
        recycler.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = feedAdapter
            setHasFixedSize(false)
        }

        swipeRefresh.apply {
            setColorSchemeResources(R.color.mp_orange, R.color.mp_blue)
            setOnRefreshListener { viewModel.refresh() }
        }

        var lastAuthorNames: Map<String, String> = emptyMap()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    tvLocation.text = state.locationLabel
                    loadingIndicator.visibility = if (state.isLoading) View.VISIBLE else View.GONE
                    swipeRefresh.isRefreshing = state.isRefreshing
                    if (state.publicAuthorNames != lastAuthorNames) {
                        lastAuthorNames = state.publicAuthorNames
                        feedAdapter.setPublicAuthorNames(state.publicAuthorNames)
                    }
                    feedAdapter.submitList(state.posts)
                    emptyState.visibility =
                        if (!state.isLoading && state.posts.isEmpty()) View.VISIBLE else View.GONE

                    state.errorMessage?.let { msg ->
                        Toast.makeText(requireContext(), "Couldn't load feed: $msg", Toast.LENGTH_SHORT).show()
                        viewModel.clearError()
                    }
                }
            }
        }
    }

    fun scrollToTop() {
        recyclerView?.smoothScrollToPosition(0)
    }

    override fun onDestroyView() {
        recyclerView = null
        super.onDestroyView()
    }
}
