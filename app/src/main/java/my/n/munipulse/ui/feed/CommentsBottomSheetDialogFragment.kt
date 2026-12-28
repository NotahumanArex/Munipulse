package my.n.munipulse.ui.feed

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
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration
import my.n.munipulse.R
import my.n.munipulse.data.model.CommentItem
import my.n.munipulse.data.repository.CommentRepository
import my.n.munipulse.data.repository.UserRepository
import my.n.munipulse.ui.settings.SettingsFragment

/**
 * Real-time Material 3 bottom-sheet popup for viewing, liking, replying to, and deleting
 * persisted Firestore comments under `posts/{postId}/comments` via [CommentRepository].
 *
 * Permissions:
 * - Everyone signed in can comment and reply to any comment.
 * - Only the **comment/reply owner** or the **post owner** can delete a comment or reply.
 */
class CommentsBottomSheetDialogFragment : BottomSheetDialogFragment() {

    private val commentRepository = CommentRepository()
    private val auth = FirebaseAuth.getInstance()
    private var commentsListener: ListenerRegistration? = null

    private lateinit var adapter: CommentsAdapter
    private lateinit var tvCount: TextView
    private lateinit var emptyState: View
    private lateinit var recyclerView: RecyclerView
    private lateinit var etInput: EditText
    private lateinit var btnSend: ImageButton
    private lateinit var replyBanner: View
    private lateinit var tvReplyingTo: TextView

    private var postId: String = ""
    private var postOwnerId: String = ""
    private var replyingToParentId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        postId = arguments?.getString(ARG_POST_ID).orEmpty()
        postOwnerId = arguments?.getString(ARG_POST_OWNER_ID).orEmpty()
    }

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
        replyBanner = view.findViewById(R.id.layout_reply_banner)
        tvReplyingTo = view.findViewById(R.id.tv_replying_to)

        val composer = view.findViewById<View>(R.id.layout_comment_composer)
        val baseComposerBottom = composer.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(composer) { v, insets ->
            val bottomInset = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            ).bottom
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
            UserRepository.computeInitials(currentUserName).ifEmpty { "Y" }

        adapter = CommentsAdapter(
            onLikeClick = { target ->
                val uid = auth.currentUser?.uid.orEmpty()
                if (uid.isEmpty()) {
                    Toast.makeText(context, "Please sign in to like comments", Toast.LENGTH_SHORT).show()
                } else if (postId.isNotEmpty()) {
                    commentRepository.toggleCommentLike(postId, target.id, uid) { result ->
                        result.onFailure { e ->
                            context?.let {
                                Toast.makeText(it, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            },
            onReplyClick = { target ->
                // Replying to a reply threads under the same top-level parent comment
                replyingToParentId = target.parentId ?: target.id
                val mention = "@${target.authorName.substringBefore(" ")}"
                tvReplyingTo.text = "Replying to $mention"
                replyBanner.visibility = View.VISIBLE
                etInput.hint = "Reply to $mention…"
                if (etInput.text.isNullOrBlank()) {
                    etInput.setText("$mention ")
                    etInput.setSelection(etInput.text.length)
                }
                etInput.requestFocus()
                showKeyboard(etInput)
            },
            onDeleteClick = { target -> confirmDelete(target) }
        )

        view.findViewById<ImageButton>(R.id.btn_cancel_reply).setOnClickListener {
            clearReplyTarget()
        }

        recyclerView.layoutManager = LinearLayoutManager(requireContext())
        recyclerView.adapter = adapter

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

        if (postId.isNotEmpty()) {
            startListening()
        } else {
            emptyState.visibility = View.VISIBLE
        }
    }

    private fun startListening() {
        val uid = auth.currentUser?.uid.orEmpty()
        commentsListener?.remove()
        commentsListener = commentRepository.observeComments(
            postId = postId,
            postOwnerId = postOwnerId,
            currentUserId = uid,
            onUpdate = { list ->
                if (!isAdded) return@observeComments
                adapter.submitList(list) {
                    if (isAdded && list.isNotEmpty() && replyingToParentId == null) {
                        recyclerView.scrollToPosition(list.lastIndex)
                    }
                }
                tvCount.text = list.size.toString()
                emptyState.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
            },
            onError = { e ->
                context?.let {
                    Toast.makeText(it, "Couldn't load comments: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    private fun submitComment(authorName: String) {
        val uid = auth.currentUser?.uid.orEmpty()
        if (uid.isEmpty()) {
            Toast.makeText(context, "Please sign in to comment", Toast.LENGTH_SHORT).show()
            return
        }
        val text = etInput.text?.toString()?.trim().orEmpty()
        if (text.isEmpty() || postId.isEmpty()) return

        val isAnon = requireContext()
            .getSharedPreferences(SettingsFragment.PREFS_SETTINGS, Context.MODE_PRIVATE)
            .getBoolean(SettingsFragment.KEY_ANONYMOUS_DEFAULT, false)

        val resolvedName = if (isAnon) "Anonymous" else authorName
        val initials = if (isAnon) "A" else UserRepository.computeInitials(authorName).ifEmpty { "Y" }
        val targetParentId = replyingToParentId

        btnSend.isEnabled = false
        commentRepository.addComment(
            postId = postId,
            authorId = uid,
            authorName = resolvedName,
            authorInitials = initials,
            text = text,
            parentId = targetParentId
        ) { result ->
            if (!isAdded) return@addComment
            btnSend.isEnabled = true
            result.fold(
                onSuccess = {
                    etInput.text?.clear()
                    clearReplyTarget()
                },
                onFailure = { e ->
                    Toast.makeText(requireContext(), "Couldn't post comment: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    private fun confirmDelete(target: CommentItem) {
        val uid = auth.currentUser?.uid.orEmpty()
        val title = if (target.isReply) "Delete reply?" else "Delete comment?"
        val message = if (target.isReply) {
            "This reply will be permanently removed."
        } else {
            "This comment and any replies under it will be permanently removed."
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ ->
                commentRepository.deleteComment(
                    postId = postId,
                    comment = target,
                    currentUserId = uid,
                    postOwnerId = postOwnerId
                ) { result ->
                    if (!isAdded) return@deleteComment
                    result.fold(
                        onSuccess = {
                            if (replyingToParentId == target.id) clearReplyTarget()
                            Toast.makeText(
                                requireContext(),
                                if (target.isReply) "Reply deleted" else "Comment deleted",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onFailure = { e ->
                            Toast.makeText(
                                requireContext(),
                                e.localizedMessage ?: "Couldn't delete comment",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                }
            }
            .show()
    }

    private fun clearReplyTarget() {
        replyingToParentId = null
        replyBanner.visibility = View.GONE
        etInput.hint = "Add a comment…"
    }

    private fun currentDisplayName(): String {
        val user = auth.currentUser
        return user?.displayName?.takeIf { it.isNotBlank() }
            ?: user?.email?.substringBefore("@")?.replaceFirstChar { it.uppercase() }
            ?: "Citizen"
    }

    private fun showKeyboard(view: View) {
        val imm = context?.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
    }

    override fun onDestroyView() {
        commentsListener?.remove()
        commentsListener = null
        super.onDestroyView()
    }

    companion object {
        const val TAG = "CommentsBottomSheet"
        private const val ARG_POST_ID = "arg_post_id"
        private const val ARG_POST_TITLE = "arg_post_title"
        private const val ARG_POST_OWNER_ID = "arg_post_owner_id"

        fun newInstance(
            postId: String,
            postTitle: String,
            postOwnerId: String = ""
        ): CommentsBottomSheetDialogFragment =
            CommentsBottomSheetDialogFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_POST_ID, postId)
                    putString(ARG_POST_TITLE, postTitle)
                    putString(ARG_POST_OWNER_ID, postOwnerId)
                }
            }
    }
}
