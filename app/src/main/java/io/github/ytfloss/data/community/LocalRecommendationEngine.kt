package io.github.ytfloss.data.community

import io.github.ytfloss.data.db.SubscriptionEntity
import io.github.ytfloss.data.model.VideoItem
import java.util.Locale

data class TasteProfileSummary(
    val topChannels: List<Pair<String, Int>>,
    val topTopics: List<Pair<String, Int>>,
    val totalSignals: Int,
)

/**
 * 100% on-device local recommendation engine (no servers, no telemetry).
 * Scores candidate videos from local watch history, likes, and subscriptions.
 */
object LocalRecommendationEngine {
    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "that", "this", "from", "your", "have", "what",
        "how", "why", "who", "when", "into", "over", "about", "after", "more", "most",
        "video", "official", "full", "new", "best", "top", "part", "ep", "hd", "4k",
        "2024", "2025", "2026", "you", "are", "was", "will", "not", "but", "out",
    )

    fun buildTasteProfile(
        history: List<VideoItem>,
        likedVideos: List<VideoItem>,
        subscriptions: List<SubscriptionEntity>,
    ): TasteProfileSummary {
        val channelCounts = mutableMapOf<String, Int>()
        val topicCounts = mutableMapOf<String, Int>()

        history.forEach { v ->
            if (v.channelName.isNotBlank()) channelCounts[v.channelName] = (channelCounts[v.channelName] ?: 0) + 1
            tokenize(v.title).forEach { w -> topicCounts[w] = (topicCounts[w] ?: 0) + 1 }
        }
        likedVideos.forEach { v ->
            if (v.channelName.isNotBlank()) channelCounts[v.channelName] = (channelCounts[v.channelName] ?: 0) + 2
            tokenize(v.title).forEach { w -> topicCounts[w] = (topicCounts[w] ?: 0) + 2 }
        }
        subscriptions.forEach { s ->
            if (s.name.isNotBlank()) channelCounts[s.name] = (channelCounts[s.name] ?: 0) + 3
        }

        return TasteProfileSummary(
            topChannels = channelCounts.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value },
            topTopics = topicCounts.entries.sortedByDescending { it.value }.take(8).map { it.key to it.value },
            totalSignals = history.size + likedVideos.size + subscriptions.size,
        )
    }

    fun rankVideos(
        candidates: List<VideoItem>,
        history: List<VideoItem>,
        likedVideos: List<VideoItem>,
        subscriptions: List<SubscriptionEntity>,
    ): List<VideoItem> {
        if (history.isEmpty() && likedVideos.isEmpty() && subscriptions.isEmpty()) {
            return candidates
        }
        val watchedIds = history.map { it.id }.toSet()
        val subscribedNames = subscriptions.map { it.name.lowercase(Locale.ROOT) }.toSet()
        val likedChannels = likedVideos.map { it.channelName.lowercase(Locale.ROOT) }.toSet()

        val channelWeights = mutableMapOf<String, Double>()
        val keywordWeights = mutableMapOf<String, Double>()

        history.forEach { v ->
            val ch = v.channelName.lowercase(Locale.ROOT)
            if (ch.isNotBlank()) channelWeights[ch] = (channelWeights[ch] ?: 0.0) + 2.0
            tokenize(v.title).forEach { kw -> keywordWeights[kw] = (keywordWeights[kw] ?: 0.0) + 1.0 }
        }
        likedVideos.forEach { v ->
            val ch = v.channelName.lowercase(Locale.ROOT)
            if (ch.isNotBlank()) channelWeights[ch] = (channelWeights[ch] ?: 0.0) + 4.0
            tokenize(v.title).forEach { kw -> keywordWeights[kw] = (keywordWeights[kw] ?: 0.0) + 2.5 }
        }

        return candidates.sortedByDescending { video ->
            val ch = video.channelName.lowercase(Locale.ROOT)
            var score = 0.0
            if (ch in subscribedNames) score += 6.0
            if (ch in likedChannels) score += 3.0
            score += (channelWeights[ch] ?: 0.0).coerceAtMost(10.0)
            tokenize(video.title).forEach { kw ->
                score += (keywordWeights[kw] ?: 0.0).coerceAtMost(5.0)
            }
            if (video.id in watchedIds) score -= 4.0 // favor fresh discovery
            score
        }
    }

    internal fun tokenize(title: String): List<String> {
        return title.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in STOP_WORDS }
            .distinct()
    }
}
