package my.n.munipulse.fragments

import android.app.Dialog
import android.content.Context
import android.graphics.Color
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
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.firebase.auth.FirebaseAuth
import my.n.munipulse.R
import my.n.munipulse.adapters.CommentsAdapter
import my.n.munipulse.models.CommentItem
import java.util.UUID

/**
 * Modern Material 3 bottom-sheet popup for viewing and adding comments on a feed post.
 * Starts empty with no dummy data; connect Firestore `posts/{postId}/comments`
 * during the backend phase.
 */
class CommentsBottomSheetDialogFragment : BottomSheetDialogFragment() {

    private lateinit var adapter: CommentsAdapter
    private val comments = mutableListOf<CommentItem>()

    private lateinit var tvCount: TextView
    private lateinit var emptyState: View
    private lateinit var recyclerView: RecyclerView
    private lateinit var etInput: EditText
    private lateinit var btnSend: ImageButton

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.setOnShowListener {
            val bottomSheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.let { sheet ->
                sheet.setBackgroundColor(Color.TRANSPARENT)
                val targetHeight = (resources.displayMetrics.heightPixels * 0.72f).toInt()
                sheet.layoutParams = sheet.layoutParams.apply { height = targetHeight }
                BottomSheetBehavior.from(sheet).apply {
                    peekHeight = targetHeight
                    state = BottomSheetBehavior.STATE_EXPANDED
                    skipCollapsed = true
                }
            }
        }
        return dialog
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.bottom_sheet_comments, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvCount = view.findViewById(R.id.tv_comments_count)
        emptyState = view.findViewById(R.id.layout_comments_empty)
        recyclerView = view.findViewById(R.id.recycler_comments)
        etInput = view.findViewById(R.id.et_comment_input)
        btnSend = view.findViewById(R.id.btn_send_comment)

        val composer = view.findViewById<View>(R.id.layout_comment_composer)
        val baseComposerBottom = composer.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(composer) { v, insets ->
            val bottomInset = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()).bottom
            v.updatePadding(bottom = baseComposerBottom + bottomInset)
            insets
        }

        val postTitle = arguments?.getString(ARG_POST_TITLE).orEmpty()
        val tvPostTitle = view.findViewById<TextView>(R.id.tv_comments_post_title)
        if (postTitle.isNotBlank()) {
            tvPostTitle.text = "Re: $postTitle"
            tvPostTitle.visibility = View.VISIBLE
        }

        val currentUserName = currentDisplayName()
        view.findViewById<TextView>(R.id.tv_my_comment_avatar).text =
            currentUserName.firstOrNull()?.uppercaseChar()?.toString() ?: "Y"

        adapter = CommentsAdapter(
            onLikeClick = { target -> toggleLike(target.id) },
            onReplyClick = { target ->
                val prefix = "@${target.authorName.substringBefore(" ")} "
                etInput.setText(prefix)
                etInput.setSelection(prefix.length)
                etInput.requestFocus()
                showKeyboard(etInput)
            }
        )

        recyclerView.layoutManager = LinearLayoutManager(requireContext())
        recyclerView.adapter = adapter

        // No dummy data — starts empty until connected to Firestore posts/{postId}/comments
        refreshList()

        view.findViewById<ImageButton>(R.id.btn_close_comments).setOnClickListener { dismiss() }

        etInput.doAfterTextChanged { text ->
            val hasText = !text.isNullOrBlank()
            btnSend.isEnabled = hasText
            btnSend.alpha = if (hasText) 1f else 0.45f
        }

        etInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                submitComment(currentUserName)
                true
            } else {
                false
            }
        }

        btnSend.setOnClickListener { submitComment(currentUserName) }
    }

    private fun submitComment(authorName: String) {
        val text = etInput.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return

        val initials = authorName.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifEmpty { "Y" }

        val newComment = CommentItem(
            id = UUID.randomUUID().toString(),
            authorName = authorName,
            authorInitials = initials,
            text = text,
            timeLabel = "Just now"
        )

        // TODO (backend phase): Write to FirebaseFirestore posts/{postId}/comments
        comments.add(newComment)
        etInput.text?.clear()
        refreshList()
        recyclerView.smoothScrollToPosition(comments.lastIndex)
    }

    private fun toggleLike(commentId: String) {
        val index = comments.indexOfFirst { it.id == commentId }
        if (index == -1) return
        val item = comments[index]
        val nextLiked = !item.isLiked
        comments[index] = item.copy(
            isLiked = nextLiked,
            likes = (item.likes + if (nextLiked) 1 else -1).coerceAtLeast(0)
        )
        refreshList()
    }

    private fun refreshList() {
        adapter.submitList(comments.toList())
        tvCount.text = comments.size.toString()
        emptyState.visibility = if (comments.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun currentDisplayName(): String {
        val user = FirebaseAuth.getInstance().currentUser
        return user?.displayName?.takeIf { it.isNotBlank() }
            ?: user?.email?.substringBefore("@")?.replaceFirstChar { it.uppercase() }
            ?: "You"
    }

    private fun showKeyboard(view: View) {
        val imm = context?.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
    }

    companion object {
        const val TAG = "CommentsBottomSheet"
        private const val ARG_POST_ID = "arg_post_id"
        private const val ARG_POST_TITLE = "arg_post_title"

        fun newInstance(postId: String, postTitle: String): CommentsBottomSheetDialogFragment =
            CommentsBottomSheetDialogFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_POST_ID, postId)
                    putString(ARG_POST_TITLE, postTitle)
                }
            }
    }
}
