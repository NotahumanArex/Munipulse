package my.n.munipulse.fragments

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import my.n.munipulse.R
import my.n.munipulse.adapters.FeedAdapter
import my.n.munipulse.models.Post
import my.n.munipulse.ui.posts.CreatePostActivity

class FeedFragment : Fragment() {

    private lateinit var feedAdapter: FeedAdapter
    private val db = FirebaseFirestore.getInstance()
    private var postsListener: ListenerRegistration? = null

    private var swipeRefresh: SwipeRefreshLayout? = null
    private var emptyState: View? = null
    private var loadingIndicator: ProgressBar? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_feed, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Apply system bar insets cleanly — FAB is anchored to bottom_bar so it moves automatically
        val appBar = view.findViewById<View>(R.id.app_bar)
        val bottomBar = view.findViewById<View>(R.id.bottom_bar)
        val fabPost = view.findViewById<FloatingActionButton>(R.id.fab_post)
        val recyclerView = view.findViewById<RecyclerView>(R.id.recycler_feed)
        swipeRefresh = view.findViewById(R.id.swipe_refresh)
        emptyState = view.findViewById(R.id.layout_feed_empty)
        loadingIndicator = view.findViewById(R.id.progress_feed_loading)

        val baseAppBarTop = appBar.paddingTop
        val baseBottomBarPad = bottomBar.paddingBottom
        val baseRecyclerBottom = recyclerView.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            appBar.updatePadding(top = baseAppBarTop + bars.top)
            bottomBar.updatePadding(bottom = baseBottomBarPad + bars.bottom)
            recyclerView.updatePadding(bottom = baseRecyclerBottom + bars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(view)

        // Show user's saved location or clean fallback (no stuck "Detecting location...")
        val tvLocation = view.findViewById<TextView>(R.id.tv_location)
        tvLocation.text = "Community feed"
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid != null) {
            db.collection("users").document(uid).get()
                .addOnSuccessListener { doc ->
                    val savedLocation = doc?.getString("location")?.trim().orEmpty()
                    if (isAdded && savedLocation.isNotEmpty()) {
                        tvLocation.text = savedLocation
                    }
                }
        }

        // 1. Setup Top Toolbar Action Button
        view.findViewById<ImageButton>(R.id.btn_settings).setOnClickListener {
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, SettingsFragment())
                .addToBackStack(null)
                .commit()
        }

        // 2. Setup Bottom Navigation Bar (exact 5 slots)
        view.findViewById<LinearLayout>(R.id.nav_home).setOnClickListener {
            recyclerView.smoothScrollToPosition(0)
        }

        view.findViewById<LinearLayout>(R.id.nav_map).setOnClickListener {
            Toast.makeText(context, "Map coming soon", Toast.LENGTH_SHORT).show()
        }

        view.findViewById<LinearLayout>(R.id.btn_messaging).setOnClickListener {
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, MessagesFragment())
                .addToBackStack(null)
                .commit()
        }

        view.findViewById<LinearLayout>(R.id.nav_profile).setOnClickListener {
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, ProfileFragment())
                .addToBackStack(null)
                .commit()
        }

        // 3. Initialize RecyclerView & Pull-to-Refresh
        feedAdapter = FeedAdapter()
        recyclerView.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = feedAdapter
            setHasFixedSize(false)
        }

        swipeRefresh?.apply {
            setColorSchemeResources(R.color.mp_orange, R.color.mp_blue)
            setOnRefreshListener { startRealtimeListener() }
        }

        // 4. FAB Navigation to Create Post
        fabPost.setOnClickListener {
            startActivity(Intent(requireContext(), CreatePostActivity::class.java))
        }

        // 5. Start the Real-time Listener
        startRealtimeListener()
    }

    private fun startRealtimeListener() {
        postsListener?.remove()
        // Avoid Firestore orderBy filtering out older posts missing timestamp; sort safely client-side
        postsListener = db.collection("posts")
            .addSnapshotListener { snapshots, error ->
                loadingIndicator?.visibility = View.GONE
                swipeRefresh?.isRefreshing = false

                if (error != null) {
                    if (feedAdapter.itemCount == 0) {
                        emptyState?.visibility = View.VISIBLE
                    }
                    context?.let {
                        Toast.makeText(it, "Couldn't load feed: ${error.localizedMessage}", Toast.LENGTH_SHORT).show()
                    }
                    return@addSnapshotListener
                }

                val postList = snapshots?.documents
                    ?.mapNotNull { doc ->
                        runCatching { doc.toObject(Post::class.java) }.getOrNull()
                    }
                    ?.sortedByDescending { it.timestamp?.time ?: 0L }
                    .orEmpty()

                feedAdapter.submitList(postList)
                emptyState?.visibility = if (postList.isEmpty()) View.VISIBLE else View.GONE
            }
    }

    override fun onDestroyView() {
        postsListener?.remove()
        postsListener = null
        swipeRefresh = null
        emptyState = null
        loadingIndicator = null
        super.onDestroyView()
    }
}
