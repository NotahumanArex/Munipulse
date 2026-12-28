package my.n.munipulse.ui.messages

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import com.google.android.material.tabs.TabLayout
import my.n.munipulse.R

class MessagesFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_messages, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Apply system bar insets cleanly so toolbar & list never overlap system chrome
        val appBar = view.findViewById<View>(R.id.app_bar_messages)
        val recycler = view.findViewById<View>(R.id.recycler_threads)
        val baseAppBarTop = appBar.paddingTop
        val baseRecyclerBottom = recycler.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            appBar.updatePadding(top = baseAppBarTop + bars.top)
            recycler.updatePadding(bottom = baseRecyclerBottom + bars.bottom)
            insets
        }

        // 1. Wire up the Compose Message Button
        val btnCompose = view.findViewById<ImageButton>(R.id.btn_compose)
        btnCompose.setOnClickListener {
            Toast.makeText(requireContext(), "Opening Compose Message...", Toast.LENGTH_SHORT).show()
            // Future: Open a new ComposeActivity here
        }

        // 2. Wire up the Tab Layout Filters
        val tabMessages = view.findViewById<TabLayout>(R.id.tab_messages)
        tabMessages.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                val selectedFilter = tab?.text.toString()
                Toast.makeText(requireContext(), "Filtering by: $selectedFilter", Toast.LENGTH_SHORT).show()

                // Future: Update your RecyclerView query based on 'selectedFilter'
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) {
                // Do nothing
            }

            override fun onTabReselected(tab: TabLayout.Tab?) {
                // Do nothing
            }
        })

        // Note: The Empty State (R.id.empty_state) is already visible in XML by default
        // When you add actual messages to the RecyclerView later, you will hide the empty state.
    }
}