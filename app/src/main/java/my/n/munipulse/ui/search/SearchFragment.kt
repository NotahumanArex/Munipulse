package my.n.munipulse.ui.search

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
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
import my.n.munipulse.ui.profile.PublicProfileFragment

class SearchFragment : Fragment() {

    private lateinit var viewModel: SearchViewModel
    private lateinit var feedAdapter: FeedAdapter
    private lateinit var usersAdapter: SearchUsersAdapter
    private lateinit var etQuery: EditText

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_search, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewModel = ViewModelProvider(this)[SearchViewModel::class.java]

        val header = view.findViewById<View>(R.id.search_header)
        val recyclerPosts = view.findViewById<RecyclerView>(R.id.recycler_search_posts)
        val recyclerUsers = view.findViewById<RecyclerView>(R.id.recycler_search_users)
        etQuery = view.findViewById(R.id.et_search_query)
        val btnClear = view.findViewById<ImageButton>(R.id.btn_search_clear)
        val tvTabPosts = view.findViewById<TextView>(R.id.tv_tab_search_posts)
        val tvTabAccounts = view.findViewById<TextView>(R.id.tv_tab_search_accounts)
        val indicatorPosts = view.findViewById<View>(R.id.indicator_search_posts)
        val indicatorAccounts = view.findViewById<View>(R.id.indicator_search_accounts)
        val progressSearch = view.findViewById<ProgressBar>(R.id.progress_search)
        val emptyState = view.findViewById<View>(R.id.layout_search_empty)
        val tvEmptyTitle = view.findViewById<TextView>(R.id.tv_search_empty_title)
        val tvEmptySubtitle = view.findViewById<TextView>(R.id.tv_search_empty_subtitle)

        val baseHeaderTop = header.paddingTop
        val basePostsBottom = recyclerPosts.paddingBottom
        val baseUsersBottom = recyclerUsers.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            val topBar = insets.getInsets(WindowInsetsCompat.Type.systemBars()).top
            val bottomIme = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()).bottom
            header.updatePadding(top = baseHeaderTop + topBar)
            recyclerPosts.updatePadding(bottom = basePostsBottom + bottomIme)
            recyclerUsers.updatePadding(bottom = baseUsersBottom + bottomIme)
            insets
        }
        ViewCompat.requestApplyInsets(view)

        feedAdapter = FeedAdapter()
        recyclerPosts.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = feedAdapter
        }

        usersAdapter = SearchUsersAdapter { user ->
            hideKeyboard()
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, PublicProfileFragment.newInstance(user.uid))
                .addToBackStack(null)
                .commit()
        }
        recyclerUsers.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = usersAdapter
        }

        view.findViewById<ImageButton>(R.id.btn_search_back).setOnClickListener {
            hideKeyboard()
            requireActivity().supportFragmentManager.popBackStack()
        }

        btnClear.setOnClickListener { etQuery.text?.clear() }

        view.findViewById<View>(R.id.tab_search_posts).setOnClickListener {
            viewModel.selectTab(showAccounts = false)
        }
        view.findViewById<View>(R.id.tab_search_accounts).setOnClickListener {
            viewModel.selectTab(showAccounts = true)
        }

        etQuery.doAfterTextChanged { editable ->
            val text = editable?.toString().orEmpty()
            btnClear.visibility = if (text.isNotBlank()) View.VISIBLE else View.GONE
            viewModel.onQueryChanged(text)
        }

        etQuery.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                hideKeyboard()
                true
            } else {
                false
            }
        }

        var lastAuthorNames: Map<String, String> = emptyMap()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    val ctx = requireContext()
                    val activeColor = ContextCompat.getColor(ctx, R.color.text_primary)
                    val inactiveColor = ContextCompat.getColor(ctx, R.color.text_secondary)
                    val coral = ContextCompat.getColor(ctx, R.color.mp_orange)
                    val transparent = ContextCompat.getColor(ctx, android.R.color.transparent)

                    if (state.publicAuthorNames != lastAuthorNames) {
                        lastAuthorNames = state.publicAuthorNames
                        feedAdapter.setPublicAuthorNames(state.publicAuthorNames)
                    }

                    if (state.showingAccountsTab) {
                        tvTabPosts.setTextColor(inactiveColor)
                        indicatorPosts.setBackgroundColor(transparent)
                        tvTabAccounts.setTextColor(activeColor)
                        indicatorAccounts.setBackgroundColor(coral)
                    } else {
                        tvTabPosts.setTextColor(activeColor)
                        indicatorPosts.setBackgroundColor(coral)
                        tvTabAccounts.setTextColor(inactiveColor)
                        indicatorAccounts.setBackgroundColor(transparent)
                    }

                    tvTabPosts.text = if (state.postsTabCount > 0) "Posts (${state.postsTabCount})" else "Posts"
                    tvTabAccounts.text = if (state.accountsTabCount > 0) "Accounts (${state.accountsTabCount})" else "Accounts"

                    progressSearch.visibility = if (state.isLoading) View.VISIBLE else View.GONE

                    if (!state.isLoading) {
                        val trimmed = state.query.trim()
                        if (state.showingAccountsTab) {
                            recyclerPosts.visibility = View.GONE
                            usersAdapter.submitList(state.matchedUsers)
                            if (state.matchedUsers.isEmpty()) {
                                recyclerUsers.visibility = View.GONE
                                emptyState.visibility = View.VISIBLE
                                if (trimmed.isEmpty()) {
                                    tvEmptyTitle.text = "No public accounts yet"
                                    tvEmptySubtitle.text = "Accounts with a public profile will appear here."
                                } else {
                                    tvEmptyTitle.text = "No public accounts found"
                                    tvEmptySubtitle.text = "Private accounts are hidden from search."
                                }
                            } else {
                                emptyState.visibility = View.GONE
                                recyclerUsers.visibility = View.VISIBLE
                            }
                        } else {
                            recyclerUsers.visibility = View.GONE
                            if (trimmed.isEmpty()) {
                                feedAdapter.submitList(emptyList())
                                recyclerPosts.visibility = View.GONE
                                emptyState.visibility = View.VISIBLE
                                tvEmptyTitle.text = "Search posts & people"
                                tvEmptySubtitle.text = "Type to find reports by description, or switch to Accounts to browse public profiles."
                            } else {
                                feedAdapter.submitList(state.matchedPosts)
                                if (state.matchedPosts.isEmpty()) {
                                    recyclerPosts.visibility = View.GONE
                                    emptyState.visibility = View.VISIBLE
                                    tvEmptyTitle.text = "No matching posts"
                                    tvEmptySubtitle.text = "Try a different keyword from a post description or public name."
                                } else {
                                    emptyState.visibility = View.GONE
                                    recyclerPosts.visibility = View.VISIBLE
                                }
                            }
                        }
                    }

                    state.errorMessage?.let { msg ->
                        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                        viewModel.clearError()
                    }
                }
            }
        }
    }

    private fun hideKeyboard() {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(etQuery.windowToken, 0)
    }

    override fun onDestroyView() {
        hideKeyboard()
        super.onDestroyView()
    }
}
