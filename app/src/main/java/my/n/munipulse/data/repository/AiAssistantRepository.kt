package my.n.munipulse.data.repository

import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import my.n.munipulse.BuildConfig
import my.n.munipulse.data.model.ChatMessage
import my.n.munipulse.data.model.Post
import org.json.JSONArray
import org.json.JSONObject

/**
 * Gemini AI repository powering MuniPulse AI Assistant with **live, privacy-safe
 * feed & public-account search grounding**.
 *
 * Reads `GEMINI_API_KEY` from `local.properties` via `BuildConfig.GEMINI_API_KEY`
 * (never hardcoded in source code or committed to Git).
 *
 * Privacy guarantees:
 * - Strictly excludes private accounts (`isPublicProfile == false`), emails, and phone numbers.
 * - Never reveals authors of anonymous posts (`post.isAnonymous == true`).
 * - Grounds every answer strictly in real Firestore posts returned by [PostRepository].
 *
 * Production note: For Play Store release, proxy Gemini calls through your own backend
 * so the API key stays off the APK.
 */
class AiAssistantRepository(
    private val postRepository: PostRepository = PostRepository(),
    private val userRepository: UserRepository = UserRepository()
) {

    val isGeminiConfigured: Boolean
        get() = BuildConfig.GEMINI_API_KEY.isNotBlank()

    private val httpClient: HttpClient by lazy {
        HttpClient(Android) {
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000L
                socketTimeoutMillis = 30_000L
                requestTimeoutMillis = 30_000L
            }
        }
    }

    suspend fun generateReply(
        prompt: String,
        history: List<ChatMessage>
    ): String {
        val feedContext = buildPrivacySafeFeedContext(prompt)
        val apiKey = BuildConfig.GEMINI_API_KEY.trim()
        if (apiKey.isEmpty()) {
            return onDeviceGuideReply(prompt, feedContext)
        }
        return callGeminiApi(apiKey, history, feedContext)
    }

    private suspend fun buildPrivacySafeFeedContext(query: String): FeedSearchContext {
        val posts = postRepository.getAllPosts().getOrDefault(emptyList())
        val publicUsers = userRepository.getPublicUsers().getOrDefault(emptyList())
        val publicNameByUid = publicUsers.associate { (uid, snap) -> uid to snap.displayName }

        val keywords = extractKeywords(query)

        fun authorLabel(post: Post): String {
            if (post.isAnonymous) return "Citizen"
            return publicNameByUid[post.userId]?.takeIf { it.isNotBlank() } ?: "Citizen"
        }

        // Rank posts by keyword overlap across title, description, location, category, status, & public author name
        val rankedPosts = if (keywords.isEmpty()) {
            posts
        } else {
            posts.map { post ->
                val author = if (post.isAnonymous) "" else publicNameByUid[post.userId].orEmpty().lowercase()
                val haystack = buildString {
                    append(post.title.lowercase()).append(' ')
                    append(post.description.lowercase()).append(' ')
                    append(post.location.lowercase()).append(' ')
                    append(post.category.lowercase()).append(' ')
                    append(post.status.lowercase()).append(' ')
                    append(author)
                }
                val score = keywords.count { kw -> haystack.contains(kw) }
                post to score
            }
                .sortedWith(compareByDescending<Pair<Post, Int>> { it.second }.thenByDescending { it.first.timestamp?.time ?: 0L })
                .map { it.first }
        }

        val matchingPosts = if (keywords.isEmpty()) {
            emptyList()
        } else {
            rankedPosts.filter { post ->
                val author = if (post.isAnonymous) "" else publicNameByUid[post.userId].orEmpty().lowercase()
                val haystack = "${post.title} ${post.description} ${post.location} ${post.category} ${post.status} $author".lowercase()
                keywords.any { kw -> haystack.contains(kw) }
            }
        }

        val matchedPublicUsers = if (keywords.isEmpty()) {
            publicUsers.take(8)
        } else {
            publicUsers.filter { (_, snap) ->
                val meta = "${snap.displayName} ${snap.user.location} ${snap.user.profession}".lowercase()
                keywords.any { kw -> meta.contains(kw) }
            }.ifEmpty { publicUsers.take(8) }
        }

        val selectedPosts = (if (matchingPosts.isNotEmpty()) matchingPosts else posts)
            .take(MAX_CONTEXT_POSTS)

        val pendingCount = posts.count { it.status.equals("Pending", ignoreCase = true) }
        val inProgressCount = posts.count { it.status.equals("In Progress", ignoreCase = true) }
        val resolvedCount = posts.count { it.status.equals("Resolved", ignoreCase = true) }
        val categoryCounts = posts
            .map { it.category.ifBlank { "Other" } }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .joinToString(", ") { "${it.key}: ${it.value}" }

        val formattedContext = buildString {
            appendLine("=== LIVE MUNIPULSE FEED SNAPSHOT (PRIVACY-SAFE) ===")
            appendLine("Total reports in feed: ${posts.size}")
            appendLine("Status breakdown: Pending=$pendingCount, In Progress=$inProgressCount, Resolved=$resolvedCount")
            if (categoryCounts.isNotEmpty()) {
                appendLine("Categories: $categoryCounts")
            }
            appendLine("Matching reports for query: ${matchingPosts.size}")
            appendLine()
            if (selectedPosts.isEmpty()) {
                appendLine("Reports: (none in the feed yet)")
            } else {
                appendLine("Relevant/Recent Reports (showing ${selectedPosts.size} of ${posts.size}):")
                selectedPosts.forEachIndexed { idx, p ->
                    val desc = p.description.replace(Regex("\\s+"), " ").take(220)
                    appendLine(
                        "${idx + 1}. Title=\"${p.title.ifBlank { "Untitled" }}\" | Category=${p.category.ifBlank { "Other" }} | " +
                            "Status=${p.status} | Location=\"${p.location.ifBlank { "Not specified" }}\" | " +
                            "Author=${authorLabel(p)} | Likes=${p.likeCount} | Description=\"$desc\"" +
                            if (!p.adminReply.isNullOrBlank()) " | OfficialReply=\"${p.adminReply.take(140)}\"" else ""
                    )
                }
            }
            appendLine()
            appendLine("Public (non-private) accounts count: ${publicUsers.size}")
            if (matchedPublicUsers.isNotEmpty()) {
                appendLine("Relevant/Sample Public Accounts:")
                matchedPublicUsers.take(MAX_CONTEXT_ACCOUNTS).forEach { (_, snap) ->
                    val parts = buildList {
                        add(snap.displayName)
                        if (snap.user.location.isNotBlank()) add("Location=${snap.user.location.trim()}")
                        if (snap.user.profession.isNotBlank()) add("Profession=${snap.user.profession.trim()}")
                        add("Score=${snap.user.civicScore}pts")
                    }
                    appendLine("- ${parts.joinToString(" | ")}")
                }
            }
            appendLine("=== END SNAPSHOT ===")
        }

        return FeedSearchContext(
            formattedText = formattedContext,
            matchingPosts = matchingPosts,
            totalPosts = posts.size,
            publicAccountCount = publicUsers.size,
            authorLabelFn = ::authorLabel
        )
    }

    private fun extractKeywords(query: String): List<String> {
        val stopWords = setOf(
            "the", "and", "for", "with", "that", "this", "from", "are", "was", "were",
            "have", "has", "had", "not", "but", "what", "when", "where", "who", "how",
            "why", "can", "could", "should", "would", "any", "all", "some", "show",
            "find", "search", "look", "get", "give", "tell", "list", "about", "posts",
            "post", "feed", "feeds", "reports", "report", "munipulse", "app", "user",
            "users", "account", "accounts", "please", "there", "near", "latest", "recent",
            "new", "summarize", "summary", "check", "see", "view", "many", "much"
        )
        return query.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 && it !in stopWords }
            .distinct()
            .take(8)
    }

    private suspend fun callGeminiApi(
        apiKey: String,
        history: List<ChatMessage>,
        feedContext: FeedSearchContext
    ): String = withContext(Dispatchers.IO) {
        try {
            val contents = JSONArray().apply {
                history.takeLast(MAX_HISTORY_TURNS).forEach { msg ->
                    put(
                        JSONObject().apply {
                            put("role", if (msg.isUser) "user" else "model")
                            put(
                                "parts",
                                JSONArray().put(
                                    JSONObject().put("text", msg.text)
                                )
                            )
                        }
                    )
                }
            }

            val fullSystemInstruction = "$SYSTEM_INSTRUCTION\n\n${feedContext.formattedText}"

            val payload = JSONObject().apply {
                put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(
                            JSONObject().put("text", fullSystemInstruction)
                        )
                    )
                )
                put("contents", contents)
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("temperature", 0.5)
                        put("maxOutputTokens", 600)
                    }
                )
            }

            var lastError = "Couldn't reach Gemini AI. Please try again."
            for (model in GEMINI_MODELS) {
                val endpoint =
                    "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"

                val response = httpClient.post(endpoint) {
                    header("x-goog-api-key", apiKey)
                    header(HttpHeaders.Accept, ContentType.Application.Json.toString())
                    contentType(ContentType.Application.Json)
                    setBody(payload.toString())
                }

                val rawBody = response.bodyAsText()
                val statusCode = response.status.value

                if (statusCode in 200..299) {
                    val json = JSONObject(rawBody)
                    val replyText = json.optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optString("text")
                        ?.trim()
                        .orEmpty()

                    if (replyText.isNotEmpty()) {
                        return@withContext replyText
                    }
                    lastError = "I couldn't generate a response for that prompt. Please try rephrasing your question."
                    continue
                }

                val apiMessage = runCatching {
                    JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")

                if (statusCode == 404 || statusCode == 429 || statusCode >= 500) {
                    lastError = "Gemini is busy right now ($statusCode). Please try again in a moment."
                    continue
                }

                return@withContext when (statusCode) {
                    400 -> "Gemini rejected the request${if (apiMessage.isNotBlank()) ": $apiMessage" else "."}"
                    401, 403 -> "Your Gemini API key was rejected ($statusCode). Check GEMINI_API_KEY in local.properties."
                    else -> "Gemini returned HTTP $statusCode${if (apiMessage.isNotBlank()) ": $apiMessage" else "."}"
                }
            }
            lastError
        } catch (e: Exception) {
            "Couldn't reach Gemini AI (${e.localizedMessage ?: "network error"}). Check your connection and try again."
        }
    }

    private suspend fun onDeviceGuideReply(prompt: String, ctx: FeedSearchContext): String {
        delay(220L)
        val q = prompt.lowercase()
        if (q.contains("search") || q.contains("find") || q.contains("latest") || q.contains("summarize") || q.contains("pothole")) {
            if (ctx.matchingPosts.isNotEmpty()) {
                val lines = ctx.matchingPosts.take(5).joinToString("\n") { p ->
                    "• ${p.title.ifBlank { "Report" }} (${p.status}, ${p.category}) — ${p.location.ifBlank { "Location not set" }} · by ${ctx.authorLabelFn(p)}"
                }
                return "I found ${ctx.matchingPosts.size} matching report(s) in the feed:\n$lines"
            }
            return "There are currently ${ctx.totalPosts} report(s) and ${ctx.publicAccountCount} public account(s) in MuniPulse. Add GEMINI_API_KEY in local.properties for full natural-language AI search."
        }

        return when {
            q.contains("category") || q.contains("pick") ->
                "Choose the category that best matches the issue:\n• Road — potholes, cracks, broken dividers\n• Water — leaks, flooding, drainage blocks\n• Lights — streetlights or signals not working\n• Garbage — overflow, illegal dumping, missed pickup\n• Other — anything else affecting your area"
            q.contains("anonymous") ->
                "Open Settings (gear icon on Home or Profile) and turn on \"Post Anonymously by Default\". New reports you publish will display as Anonymous and won't appear under your name in search."
            q.contains("save") || q.contains("bookmark") ->
                "To save any post, tap the 3-dot menu on that post and choose Save Post. View or unsave them anytime under Profile → Saved."
            q.contains("dark mode") || q.contains("theme") ->
                "Go to Settings → Dark Mode to switch between the Light and Midnight Navy Dark themes instantly."
            else ->
                "I can search the live MuniPulse feed (${ctx.totalPosts} report(s), ${ctx.publicAccountCount} public account(s)) and explain app features. Add GEMINI_API_KEY in local.properties for full Gemini AI answers."
        }
    }

    private data class FeedSearchContext(
        val formattedText: String,
        val matchingPosts: List<Post>,
        val totalPosts: Int,
        val publicAccountCount: Int,
        val authorLabelFn: (Post) -> String
    )

    companion object {
        private val GEMINI_MODELS = listOf(
            "gemini-3.5-flash-lite",
            "gemini-3.1-flash-lite",
            "gemini-3.8-flash"
        )
        private const val MAX_HISTORY_TURNS = 12
        private const val MAX_CONTEXT_POSTS = 20
        private const val MAX_CONTEXT_ACCOUNTS = 10
        private const val SYSTEM_INSTRUCTION =
            "You are MuniPulse AI, an intelligent civic-reporting assistant inside the MuniPulse Android app. " +
                "You have read-only access to the live privacy-safe MuniPulse feed snapshot appended below. " +
                "When the user asks to search, find, filter, count, or summarize posts, issues, locations, categories, statuses, " +
                "or public accounts, ALWAYS answer using ONLY the real data in that live snapshot. " +
                "Cite the matching report title, status, location, category, likes, and public author (or Anonymous/Citizen) clearly. " +
                "If no matching posts exist in the snapshot, say so honestly — NEVER invent or fabricate posts, counts, ticket numbers, " +
                "private user identities, emails, or phone numbers. " +
                "Also help residents draft strong issue reports and explain MuniPulse features cleanly and concisely."
    }
}
