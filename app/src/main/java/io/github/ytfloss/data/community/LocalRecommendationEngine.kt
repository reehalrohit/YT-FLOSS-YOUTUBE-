package io.github.ytfloss.data.community

import io.github.ytfloss.data.db.SubscriptionEntity
import io.github.ytfloss.data.model.VideoItem
import java.util.Locale
import kotlin.math.ln

enum class RecommendationSource(val label: String) {
    SUBSCRIPTIONS("Subscriptions"),
    DISCOVERY_SEARCH("Discovery Search"),
    ACCOUNT_RECS("Account Recs"),
    TRENDING("Trending"),
    EXPLORATION("Fresh Discovery"),
}

data class SourcedCandidate(
    val video: VideoItem,
    val source: RecommendationSource,
    val sourceDetail: String = "",
)

data class RecommendationReason(
    val videoId: String,
    val source: RecommendationSource,
    val sourceDetail: String = "",
    val finalScore: Double,
    val creatorScore: Double,
    val topicScore: Double,
    val timeSlotScore: Double,
    val noveltyScore: Double,
    val penaltyScore: Double,
    val matchedTopics: List<String>,
    val summary: String,
)

data class TasteProfileSummary(
    val topChannels: List<Pair<String, Int>>,
    val topTopics: List<Pair<String, Int>>,
    val totalSignals: Int,
)

/**
 * 100% on-device Flow-inspired recommendation engine (no servers, no telemetry).
 * Combines multi-source candidates with attention-aware decayed profile weights,
 * weekday/weekend + time-of-day affinity, rare-word fixation protection, topic diversity,
 * and full per-video RankTrace explainability ("Why this?").
 */
object LocalRecommendationEngine {
    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "that", "this", "from", "your", "have", "what",
        "how", "why", "who", "when", "into", "over", "about", "after", "more", "most",
        "video", "official", "full", "new", "best", "top", "part", "ep", "hd", "4k",
        "2023", "2024", "2025", "2026", "2027", "2028",
        "you", "are", "was", "will", "not", "but", "out",
        "all", "one", "get", "can", "just", "now", "like", "make", "made", "live", "free",
        "feat", "ft", "vs", "day", "time", "world", "first", "last", "only", "back",
        "here", "there", "really", "actually", "every", "thing", "things", "watch", "must",
        "shorts", "short", "clip", "clips", "episode", "trailer", "highlights",
        "don", "didn", "isn", "won", "would", "could", "should", "going", "doesn",
        "literally", "someone", "something", "everyone", "everything", "getting",
        "making", "trying", "using", "doing", "being", "their", "where", "which",
        "while", "until", "before", "through", "because", "always", "never", "maybe",
    )

    private fun sourcePriority(source: RecommendationSource): Int = when (source) {
        RecommendationSource.SUBSCRIPTIONS -> 5
        RecommendationSource.ACCOUNT_RECS -> 4
        RecommendationSource.DISCOVERY_SEARCH -> 3
        RecommendationSource.TRENDING -> 2
        RecommendationSource.EXPLORATION -> 1
    }

    /**
     * Parses relative upload text (e.g. "3 hours ago", "2 days ago", "4 years ago")
     * into a gentle freshness boost/penalty so recent uploads surface above stale ones.
     */
    internal fun computeFreshnessScore(uploadedText: String): Double {
        val text = uploadedText.trim().lowercase(Locale.ROOT)
        if (text.isBlank()) return 0.0
        val match = Regex("(\\d+)\\s*(second|minute|hour|day|week|month|year)s?\\s*ago").find(text)
            ?: return if (text.contains("just now") || text.contains("today")) 1.6 else 0.0
        val amount = match.groupValues[1].toIntOrNull() ?: return 0.0
        return when (match.groupValues[2]) {
            "second", "minute", "hour" -> 1.6
            "day" -> if (amount <= 7) 1.1 else 0.5
            "week" -> if (amount <= 4) 0.5 else 0.1
            "month" -> if (amount <= 3) 0.15 else 0.0
            "year" -> if (amount >= 3) -0.7 else -0.3
            else -> 0.0
        }
    }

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

    /**
     * Builds up to [maxQueries] fresh discovery search queries from the user's decayed profile,
     * preferring repeated genuine interests and only pairing topics that actually co-occurred
     * in real watched/liked/searched titles (avoiding unrelated blends like "rust cooking").
     */
    fun generateDiscoveryQueries(
        profile: LocalTasteProfile,
        history: List<VideoItem>,
        likedVideos: List<VideoItem>,
        nowMs: Long = System.currentTimeMillis(),
        maxQueries: Int = 3,
        rotationSeed: Int = 0,
    ): List<String> {
        val ctx = TasteProfileStore.currentTimeContext(nowMs)
        val slotWeights = profile.slotTopics[ctx.slotKey].orEmpty()
        val combined = mutableMapOf<String, Double>()
        val coPairs = profile.topicPairs.toMutableMap()

        profile.topics.values.forEach { mem ->
            if (mem.topic in profile.mutedTopics) return@forEach
            val base = TasteProfileStore.decayedWeight(mem.weight, mem.lastUpdatedMs, nowMs)
            if (base <= 0.3) return@forEach
            val repetitionBoost = 1.0 + ln(1.0 + mem.hits.coerceAtLeast(1).toDouble()) * 0.45
            val slotBonus = (slotWeights[mem.topic] ?: 0.0) * 0.25
            combined[mem.topic] = (combined[mem.topic] ?: 0.0) + base * repetitionBoost + slotBonus
        }

        // Light contribution from recent searches (decays faster)
        profile.searchTopics.values.forEach { mem ->
            if (mem.topic in profile.mutedTopics) return@forEach
            val base = TasteProfileStore.decayedSearchWeight(mem.weight, mem.lastUpdatedMs, nowMs)
            if (base > 0.4) {
                combined[mem.topic] = (combined[mem.topic] ?: 0.0) + base * 0.65
            }
        }

        // Bootstrap from Room history/likes when profile is brand new
        if (combined.isEmpty()) {
            val counts = mutableMapOf<String, Int>()
            likedVideos.take(25).forEach { v ->
                val toks = tokenize(v.title).filter { it !in profile.mutedTopics }
                toks.forEach { kw -> counts[kw] = (counts[kw] ?: 0) + 2 }
                for (i in toks.indices) {
                    for (j in i + 1 until toks.size.coerceAtMost(6)) {
                        val pk = TasteProfileStore.pairKey(toks[i], toks[j])
                        coPairs[pk] = (coPairs[pk] ?: 0) + 2
                    }
                }
            }
            history.take(30).forEach { v ->
                val toks = tokenize(v.title).filter { it !in profile.mutedTopics }
                toks.forEach { kw -> counts[kw] = (counts[kw] ?: 0) + 1 }
                for (i in toks.indices) {
                    for (j in i + 1 until toks.size.coerceAtMost(6)) {
                        val pk = TasteProfileStore.pairKey(toks[i], toks[j])
                        coPairs[pk] = (coPairs[pk] ?: 0) + 1
                    }
                }
            }
            counts.entries
                .filter { it.value >= 2 }
                .forEach { combined[it.key] = it.value.toDouble() }
            if (combined.isEmpty()) {
                counts.entries.sortedByDescending { it.value }.take(4)
                    .forEach { combined[it.key] = it.value.toDouble() }
            }
        }

        val topPool = combined.entries
            .sortedByDescending { it.value }
            .take(10)
            .map { it.key }
        if (topPool.isEmpty()) return emptyList()

        val rotated = if (rotationSeed > 0 && topPool.size > 1) {
            val offset = rotationSeed % topPool.size
            topPool.drop(offset) + topPool.take(offset)
        } else {
            topPool
        }

        val queries = mutableListOf<String>()
        val usedTerms = mutableSetOf<String>()

        // Prefer pairing the anchor topic with its strongest co-occurring partner in topPool
        val anchor = rotated.first()
        val partner = rotated.drop(1)
            .mapNotNull { candidate ->
                val count = coPairs[TasteProfileStore.pairKey(anchor, candidate)] ?: 0
                if (count > 0) candidate to count else null
            }
            .maxByOrNull { it.second }
            ?.first

        if (partner != null) {
            queries.add("$anchor $partner")
            usedTerms.add(anchor)
            usedTerms.add(partner)
        } else {
            queries.add(anchor)
            usedTerms.add(anchor)
        }

        rotated.forEach { term ->
            if (queries.size < maxQueries && term !in usedTerms) {
                queries.add(term)
                usedTerms.add(term)
            }
        }
        return queries.take(maxQueries)
    }

    /**
     * Legacy simple ranking entry point preserved for full backwards compatibility.
     */
    fun rankVideos(
        candidates: List<VideoItem>,
        history: List<VideoItem>,
        likedVideos: List<VideoItem>,
        subscriptions: List<SubscriptionEntity>,
    ): List<VideoItem> {
        val sourced = candidates.map { SourcedCandidate(it, RecommendationSource.TRENDING) }
        return rankSourcedCandidates(
            candidates = sourced,
            history = history,
            likedVideos = likedVideos,
            subscriptions = subscriptions,
            profile = LocalTasteProfile(),
        ).first
    }

    /**
     * Full Flow-inspired multi-source ranking with decay, time-of-day affinity, upload freshness,
     * topic/creator diversity interleaving, dismissal filtering, and RankTrace explanations.
     */
    fun rankSourcedCandidates(
        candidates: List<SourcedCandidate>,
        history: List<VideoItem>,
        likedVideos: List<VideoItem>,
        subscriptions: List<SubscriptionEntity>,
        profile: LocalTasteProfile,
        nowMs: Long = System.currentTimeMillis(),
    ): Pair<List<VideoItem>, Map<String, RecommendationReason>> {
        if (candidates.isEmpty()) return emptyList<VideoItem>() to emptyMap()

        val watchedIds = history.map { it.id }.toSet()
        val subscribedNames = subscriptions.map { it.name.lowercase(Locale.ROOT) }.toSet()
        val likedChannels = likedVideos.map { it.channelName.lowercase(Locale.ROOT) }.toSet()
        val ctx = TasteProfileStore.currentTimeContext(nowMs)
        val slotWeights = profile.slotTopics[ctx.slotKey].orEmpty()

        // Blend Room history/likes baseline with rich decayed TasteProfileStore weights
        val channelWeights = mutableMapOf<String, Double>()
        val topicWeights = mutableMapOf<String, Double>()

        history.take(80).forEach { v ->
            val ch = v.channelName.lowercase(Locale.ROOT)
            if (ch.isNotBlank()) channelWeights[ch] = (channelWeights[ch] ?: 0.0) + 0.8
            tokenize(v.title).forEach { kw -> topicWeights[kw] = (topicWeights[kw] ?: 0.0) + 0.5 }
        }
        likedVideos.take(80).forEach { v ->
            val ch = v.channelName.lowercase(Locale.ROOT)
            if (ch.isNotBlank()) channelWeights[ch] = (channelWeights[ch] ?: 0.0) + 2.0
            tokenize(v.title).forEach { kw -> topicWeights[kw] = (topicWeights[kw] ?: 0.0) + 1.2 }
        }

        profile.channels.forEach { (ch, mem) ->
            val decayed = TasteProfileStore.decayedWeight(mem.affinity, mem.lastUpdatedMs, nowMs)
            channelWeights[ch] = (channelWeights[ch] ?: 0.0) + decayed
        }
        profile.topics.forEach { (kw, mem) ->
            val decayed = TasteProfileStore.decayedWeight(mem.weight, mem.lastUpdatedMs, nowMs)
            // Dampen single-hit words so rare title terms don't dominate permanently
            val damp = if (mem.hits <= 1) 0.55 else 1.0
            topicWeights[kw] = (topicWeights[kw] ?: 0.0) + decayed * damp
        }
        profile.searchTopics.forEach { (kw, mem) ->
            val decayed = TasteProfileStore.decayedSearchWeight(mem.weight, mem.lastUpdatedMs, nowMs)
            topicWeights[kw] = (topicWeights[kw] ?: 0.0) + decayed * 0.5
        }

        // Deduplicate by video id, keeping the highest-priority source attribution
        val deduped = candidates
            .filter { sc ->
                val ch = sc.video.channelName.lowercase(Locale.ROOT)
                sc.video.id !in profile.dismissedVideoIds &&
                    ch !in profile.mutedChannels &&
                    tokenize(sc.video.title).none { it in profile.mutedTopics }
            }
            .sortedByDescending { sourcePriority(it.source) }
            .distinctBy { it.video.id }

        if (deduped.isEmpty()) return emptyList<VideoItem>() to emptyMap()

        // Score each candidate and build explainability trace
        data class Scored(val candidate: SourcedCandidate, val reason: RecommendationReason)

        val scored = deduped.map { sc ->
            val v = sc.video
            val ch = v.channelName.lowercase(Locale.ROOT)
            val tokens = tokenize(v.title)

            var creatorScore = 0.0
            if (ch in subscribedNames) creatorScore += 5.5
            if (ch in likedChannels) creatorScore += 2.5
            creatorScore += (channelWeights[ch] ?: 0.0).coerceIn(-6.0, 9.0)

            val matched = mutableListOf<Pair<String, Double>>()
            var rawTopicScore = 0.0
            var timeSlotScore = 0.0
            tokens.forEach { kw ->
                val tw = (topicWeights[kw] ?: 0.0).coerceIn(-3.0, 3.8)
                if (tw != 0.0) {
                    matched.add(kw to tw)
                    rawTopicScore += tw
                }
                val sw = (slotWeights[kw] ?: 0.0).coerceAtMost(3.0)
                if (sw > 0.0) timeSlotScore += sw * 0.35
            }
            // Sublinear cap prevents clickbait keyword stuffing from hijacking top spots
            val topicScore = rawTopicScore.coerceIn(-4.0, 12.0)
            timeSlotScore = timeSlotScore.coerceAtMost(4.0)

            val freshness = computeFreshnessScore(v.uploadedText)
            var noveltyScore = when (sc.source) {
                RecommendationSource.EXPLORATION -> 2.4
                RecommendationSource.DISCOVERY_SEARCH -> 1.6
                RecommendationSource.SUBSCRIPTIONS -> 1.4
                RecommendationSource.ACCOUNT_RECS -> 1.5
                RecommendationSource.TRENDING -> 0.5
            } + freshness
            if (v.viewCount in 10_000L..5_000_000L) noveltyScore += 0.4

            var penaltyScore = 0.0
            if (v.id in watchedIds) penaltyScore += 5.5
            val chMem = profile.channels[ch]
            if (chMem != null && chMem.skips >= 2 && chMem.skips > chMem.watches) {
                penaltyScore += 2.2
            }

            val total = creatorScore + topicScore + timeSlotScore + noveltyScore - penaltyScore
            val topMatched = matched.sortedByDescending { it.second }.take(4).map { it.first }
            val summary = buildReasonSummary(
                source = sc.source,
                sourceDetail = sc.sourceDetail,
                inSubs = ch in subscribedNames,
                matchedTopics = topMatched,
                timeSlotScore = timeSlotScore,
                freshnessScore = freshness,
                dayBucket = ctx.dayBucket,
                slot = ctx.slot,
            )

            Scored(
                candidate = sc,
                reason = RecommendationReason(
                    videoId = v.id,
                    source = sc.source,
                    sourceDetail = sc.sourceDetail,
                    finalScore = total,
                    creatorScore = creatorScore,
                    topicScore = topicScore,
                    timeSlotScore = timeSlotScore,
                    noveltyScore = noveltyScore,
                    penaltyScore = penaltyScore,
                    matchedTopics = topMatched,
                    summary = summary,
                ),
            )
        }.toMutableList()

        // Greedy diversity re-ranking (Flow-style anti-collapse & topic fatigue protection)
        val diversity = profile.sources.diversityStrength.coerceIn(0f, 1f).toDouble()
        val ordered = mutableListOf<Scored>()
        val recentChannels = mutableListOf<String>()
        val topicCounts = mutableMapOf<String, Int>()

        while (scored.isNotEmpty()) {
            var bestIdx = 0
            var bestAdj = Double.NEGATIVE_INFINITY
            val lastCh = recentChannels.lastOrNull()

            val hasOtherChannel = diversity >= 0.25 && lastCh != null &&
                scored.any { it.candidate.video.channelName.lowercase(Locale.ROOT) != lastCh }

            for (i in scored.indices) {
                val item = scored[i]
                val ch = item.candidate.video.channelName.lowercase(Locale.ROOT)
                if (hasOtherChannel && ch == lastCh) continue
                val sameAsPrev = if (ch.isNotBlank() && ch == lastCh) 10.0 * diversity else 0.0
                val chRepeat = recentChannels.count { it == ch } * 2.5 * diversity
                val topTopic = item.reason.matchedTopics.firstOrNull()
                val topicFatigue = if (topTopic != null) (topicCounts[topTopic] ?: 0) * 1.4 * diversity else 0.0
                val adj = item.reason.finalScore - sameAsPrev - chRepeat - topicFatigue
                if (adj > bestAdj) {
                    bestAdj = adj
                    bestIdx = i
                }
            }

            val chosen = scored.removeAt(bestIdx)
            ordered.add(chosen)
            val ch = chosen.candidate.video.channelName.lowercase(Locale.ROOT)
            if (ch.isNotBlank()) {
                recentChannels.add(ch)
                if (recentChannels.size > 6) recentChannels.removeAt(0)
            }
            chosen.reason.matchedTopics.firstOrNull()?.let { tp ->
                topicCounts[tp] = (topicCounts[tp] ?: 0) + 1
            }
        }

        val videos = ordered.map { it.candidate.video }
        val traces = ordered.associate { it.reason.videoId to it.reason }
        return videos to traces
    }

    private fun buildReasonSummary(
        source: RecommendationSource,
        sourceDetail: String,
        inSubs: Boolean,
        matchedTopics: List<String>,
        timeSlotScore: Double,
        freshnessScore: Double,
        dayBucket: DayBucket,
        slot: TimeSlot,
    ): String {
        val parts = mutableListOf<String>()
        when {
            inSubs -> parts.add("From a channel you follow")
            source == RecommendationSource.DISCOVERY_SEARCH && sourceDetail.isNotBlank() ->
                parts.add("Discovery query \"$sourceDetail\"")
            source == RecommendationSource.ACCOUNT_RECS -> parts.add("From your YouTube feed")
            source == RecommendationSource.EXPLORATION -> parts.add("Mixed in for fresh variety")
            else -> parts.add("From ${source.label}")
        }
        if (matchedTopics.isNotEmpty()) {
            parts.add("matches ${matchedTopics.take(2).joinToString(", ")}")
        }
        if (freshnessScore >= 1.0) {
            parts.add("fresh upload")
        }
        if (timeSlotScore >= 0.5) {
            parts.add("fits ${dayBucket.label} ${slot.label.lowercase(Locale.ROOT)}")
        }
        return parts.joinToString(" • ")
    }

    internal fun tokenize(title: String): List<String> {
        return title.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in STOP_WORDS && !it.all(Char::isDigit) }
            .distinct()
    }
}
