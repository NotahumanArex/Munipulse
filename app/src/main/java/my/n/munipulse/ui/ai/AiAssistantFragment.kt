package my.n.munipulse.ui.ai

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageButton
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
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import my.n.munipulse.R

class AiAssistantFragment : Fragment() {

    private lateinit var viewModel: AiAssistantViewModel
    private lateinit var adapter: AiChatAdapter
    private lateinit var etInput: EditText

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_ai_assistant, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewModel = ViewModelProvider(this)[AiAssistantViewModel::class.java]

        val header = view.findViewById<View>(R.id.ai_header)
        val composerBar = view.findViewById<View>(R.id.ai_composer_bar)
        val recyclerChat = view.findViewById<RecyclerView>(R.id.recycler_ai_chat)
        val layoutWelcome = view.findViewById<View>(R.id.layout_ai_welcome)
        val layoutTyping = view.findViewById<View>(R.id.layout_ai_typing)
        val btnClear = view.findViewById<ImageButton>(R.id.btn_ai_clear)
        val tvSubtitle = view.findViewById<TextView>(R.id.tv_ai_subtitle)
        val tvWelcomeNote = view.findViewById<TextView>(R.id.tv_ai_welcome_note)
        etInput = view.findViewById(R.id.et_ai_input)
        val btnSend = view.findViewById<ImageButton>(R.id.btn_ai_send)

        val baseHeaderTop = header.paddingTop
        val baseComposerBottom = composerBar.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            val topBar = insets.getInsets(WindowInsetsCompat.Type.systemBars()).top
            val bottomIme = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            ).bottom
            header.updatePadding(top = baseHeaderTop + topBar)
            composerBar.updatePadding(bottom = baseComposerBottom + bottomIme)
            insets
        }
        ViewCompat.requestApplyInsets(view)

        adapter = AiChatAdapter()
        recyclerChat.apply {
            layoutManager = LinearLayoutManager(requireContext()).apply { stackFromEnd = true }
            adapter = this@AiAssistantFragment.adapter
        }

        view.findViewById<ImageButton>(R.id.btn_ai_back).setOnClickListener {
            hideKeyboard()
            requireActivity().supportFragmentManager.popBackStack()
        }

        btnClear.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Clear conversation?")
                .setMessage("This removes your current messages from this session.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Clear") { _, _ -> viewModel.clearConversation() }
                .show()
        }

        val sendPrompt = { text: String ->
            if (text.isNotBlank() && !viewModel.uiState.value.isGenerating) {
                etInput.text?.clear()
                viewModel.sendMessage(text)
            }
        }

        btnSend.setOnClickListener { sendPrompt(etInput.text?.toString().orEmpty()) }
        etInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendPrompt(etInput.text?.toString().orEmpty())
                true
            } else {
                false
            }
        }

        listOf(
            R.id.chip_prompt_report,
            R.id.chip_prompt_category,
            R.id.chip_prompt_anonymous,
            R.id.chip_prompt_saved
        ).forEach { chipId ->
            view.findViewById<Chip>(chipId).setOnClickListener { chip ->
                sendPrompt((chip as Chip).text.toString())
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    tvSubtitle.text = if (state.isGeminiLive) "Powered by Gemini AI" else "On-device app guide"
                    tvWelcomeNote.text = if (state.isGeminiLive) {
                        "Powered by Gemini 3.5 Flash-Lite"
                    } else {
                        "Add GEMINI_API_KEY in local.properties for live Gemini AI."
                    }

                    val hasMessages = state.messages.isNotEmpty()
                    layoutWelcome.visibility = if (hasMessages) View.GONE else View.VISIBLE
                    recyclerChat.visibility = if (hasMessages) View.VISIBLE else View.GONE
                    btnClear.visibility = if (hasMessages) View.VISIBLE else View.GONE
                    layoutTyping.visibility = if (state.isGenerating) View.VISIBLE else View.GONE
                    btnSend.isEnabled = !state.isGenerating
                    btnSend.alpha = if (state.isGenerating) 0.55f else 1f

                    adapter.submitList(state.messages) {
                        if (isAdded && state.messages.isNotEmpty()) {
                            recyclerChat.smoothScrollToPosition(state.messages.lastIndex)
                        }
                    }
                }
            }
        }
    }

    private fun hideKeyboard() {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(etInput.windowToken, 0)
    }

    override fun onDestroyView() {
        hideKeyboard()
        super.onDestroyView()
    }
}
