package io.github.ytfloss.data.community

import android.content.Context
import io.github.ytfloss.data.model.VideoItem
import java.io.File
import java.util.Calendar
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class TimeSlot(val label: String) {
    MORNING("Morning"),
    AFTERNOON("Afternoon"),
    EVENING("Evening"),
    NIGHT("Night"),
}

@Serializable
enum class DayBucket(val label: String) {
    WEEKDAY("Weekday"),
    WEEKEND("Weekend"),
}

@Serializable
data class TopicMemory(
    val topic: String,
    val weight: Double = 0.0,
    val hits: Int = 0,
    val lastUpdatedMs: Long = 0L,
)

@Serializable
data class ChannelMemory(
    val name: String,
    val url: String = "",
    val affinity: Double = 0.0,
    val watches: Int = 0,
    val skips: Int = 0,
    val likes: Int = 0,
    val lastUpdatedMs: Long = 0L,
)

@Serializable
data class TasteSourceConfig(
    val useSubscriptions: Boolean = true,
    val useDiscoverySearches: Boolean = true,
    val useTrending: Boolean = true,
    val useExploration: Boolean = true,
    val diversityStrength: Float = 0.65f,
)

@Serializable
data class LocalTasteProfile(
    val version: Int = 1,
    val paused: Boolean = false,
    val topics: Map<String, TopicMemory> = emptyMap(),
    val channels: Map<String, ChannelMemory> = emptyMap(),
    /** Key format: "WEEKDAY_MORNING" -> topic -> weight */
    val slotTopics: Map<String, Map<String, Double>> = emptyMap(),
    val searchTopics: Map<String, TopicMemory> = emptyMap(),
    /** Co-occurring topic pairs ("a|b" sorted alphabetically -> count) for cleaner discovery queries */
    val topicPairs: Map<String, Int> = emptyMap(),
    val dismissedVideoIds: Set<String> = emptySet(),
    val mutedTopics: Set<String> = emptySet(),
    val mutedChannels: Set<String> = emptySet(),
    val totalWatches: Int = 0,
    val totalSkips: Int = 0,
    val totalLikes: Int = 0,
    val totalSaves: Int = 0,
    val totalSearches: Int = 0,
    val lastDiscoveryQueries: List<String> = emptyList(),
    val sources: TasteSourceConfig = TasteSourceConfig(),
    val updatedAtMs: Long = 0L,
)

data class TasteSignalEvent(
    val slot: TimeSlot,
    val dayBucket: DayBucket,
    val slotKey: String,
)

/**
 * 100% on-device Flow-inspired recommendation profile store.
 * Learns from watches (attention-aware), skips, likes, saves, searches, and explicit feedback,
 * with exponential recency decay, weekday/weekend + time-of-day buckets, pause mode, and JSON export/import.
 */
object TasteProfileStore {

    private const val PROFILE_FILENAME = "taste_profile_v1.json"
    private const val MAX_TOPICS = 220
    private const val MAX_CHANNELS = 160
    private const val MAX_SEARCH_TOPICS = 120
    private const val MAX_TOPIC_PAIRS = 200
    private const val MAX_DISMISSED = 400
    private const val TOPIC_HALF_LIFE_DAYS = 21.0
    private const val SEARCH_HALF_LIFE_DAYS = 10.0
    private const val MS_PER_DAY = 86_400_000.0

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun currentTimeContext(nowMs: Long = System.currentTimeMillis()): TasteSignalEvent {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val dayBucket = if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) {
            DayBucket.WEEKEND
        } else {
            DayBucket.WEEKDAY
        }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val slot = when (hour) {
            in 5..11 -> TimeSlot.MORNING
            in 12..16 -> TimeSlot.AFTERNOON
            in 17..21 -> TimeSlot.EVENING
            else -> TimeSlot.NIGHT
        }
        return TasteSignalEvent(
            slot = slot,
            dayBucket = dayBucket,
            slotKey = "${dayBucket.name}_${slot.name}",
        )
    }

    fun decayedWeight(weight: Double, lastUpdatedMs: Long, nowMs: Long, halfLifeDays: Double = TOPIC_HALF_LIFE_DAYS): Double {
        if (weight == 0.0) return 0.0
        if (lastUpdatedMs <= 0L || nowMs <= lastUpdatedMs) return weight
        val ageDays = (nowMs - lastUpdatedMs) / MS_PER_DAY
        val factor = exp(-ln(2.0) * ageDays / halfLifeDays)
        return weight * factor
    }

    fun decayedSearchWeight(weight: Double, lastUpdatedMs: Long, nowMs: Long): Double =
        decayedWeight(weight, lastUpdatedMs, nowMs, SEARCH_HALF_LIFE_DAYS)

    /**
     * Converts actual playback progress/elapsed time into an attention-aware watch ratio [0..1].
     * For live streams or unknown durations, maps session elapsed duration smoothly.
     */
    fun computeWatchRatio(
        positionMs: Long,
        durationMs: Long,
        isLive: Boolean,
        sessionElapsedMs: Long,
    ): Float {
        if (!isLive && durationMs > 0L) {
            return (positionMs.coerceAtLeast(0L).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        }
        val elapsedSec = (sessionElapsedMs / 1000L).coerceAtLeast(0L)
        return when {
            elapsedSec < 20L -> 0.08f
            elapsedSec < 60L -> 0.25f
            elapsedSec < 180L -> 0.50f
            else -> 0.80f
        }
    }

    fun pairKey(a: String, b: String): String =
        if (a <= b) "$a|$b" else "$b|$a"

    private fun addTopicPairs(
        existing: Map<String, Int>,
        tokens: List<String>,
        increment: Int = 1,
    ): Map<String, Int> {
        val limited = tokens.distinct().take(6)
        if (limited.size < 2) return existing
        val next = existing.toMutableMap()
        for (i in limited.indices) {
            for (j in i + 1 until limited.size) {
                val key = pairKey(limited[i], limited[j])
                next[key] = ((next[key] ?: 0) + increment).coerceAtMost(50)
            }
        }
        if (next.size <= MAX_TOPIC_PAIRS) return next
        return next.entries
            .sortedByDescending { it.value }
            .take(MAX_TOPIC_PAIRS)
            .associate { it.key to it.value }
    }

    fun recordWatch(
        profile: LocalTasteProfile,
        video: VideoItem,
        watchRatio: Float = 0.7f,
        nowMs: Long = System.currentTimeMillis(),
    ): LocalTasteProfile {
        if (profile.paused) return profile
        val clampedRatio = watchRatio.coerceIn(0f, 1f)
        // Attention-aware learning: short accidental opens (<15%) are treated as light skips,
        // deep watches (>=60%) carry full positive weight.
        val delta = when {
            clampedRatio < 0.15f -> -0.35
            clampedRatio < 0.35f -> 0.45
            clampedRatio < 0.65f -> 1.15
            else -> 1.75
        }
        val isSkip = clampedRatio < 0.15f
        val ctx = currentTimeContext(nowMs)
        val chKey = video.channelName.trim().lowercase(Locale.ROOT)
        val nextChannels = profile.channels.toMutableMap()
        if (chKey.isNotBlank()) {
            val prev = nextChannels[chKey] ?: ChannelMemory(name = video.channelName.trim(), url = video.channelUrl)
            val prevAffinity = decayedWeight(prev.affinity, prev.lastUpdatedMs, nowMs)
            nextChannels[chKey] = prev.copy(
                name = video.channelName.ifBlank { prev.name },
                url = video.channelUrl.ifBlank { prev.url },
                affinity = (prevAffinity + delta).coerceIn(-6.0, 24.0),
                watches = if (isSkip) prev.watches else prev.watches + 1,
                skips = if (isSkip) prev.skips + 1 else prev.skips,
                lastUpdatedMs = nowMs,
            )
        }

        val nextTopics = profile.topics.toMutableMap()
        val nextSlots = profile.slotTopics.toMutableMap()
        val currentSlotMap = nextSlots[ctx.slotKey]?.toMutableMap() ?: mutableMapOf()
        val topicDelta = if (isSkip) delta * 0.6 else delta
        val cleanTokens = LocalRecommendationEngine.tokenize(video.title).filter { it !in profile.mutedTopics }
        cleanTokens.forEach { kw ->
            val prev = nextTopics[kw] ?: TopicMemory(topic = kw)
            val decayed = decayedWeight(prev.weight, prev.lastUpdatedMs, nowMs)
            nextTopics[kw] = prev.copy(
                weight = (decayed + topicDelta).coerceIn(-4.0, 20.0),
                hits = if (isSkip) prev.hits else prev.hits + 1,
                lastUpdatedMs = nowMs,
            )
            if (!isSkip) {
                currentSlotMap[kw] = ((currentSlotMap[kw] ?: 0.0) + topicDelta).coerceAtMost(18.0)
            }
        }
        nextSlots[ctx.slotKey] = trimSlotMap(currentSlotMap)
        val nextPairs = if (!isSkip) addTopicPairs(profile.topicPairs, cleanTokens, increment = 1) else profile.topicPairs

        return profile.copy(
            topics = trimTopics(nextTopics, MAX_TOPICS, nowMs),
            channels = trimChannels(nextChannels, MAX_CHANNELS, nowMs),
            slotTopics = nextSlots,
            topicPairs = nextPairs,
            totalWatches = if (isSkip) profile.totalWatches else profile.totalWatches + 1,
            totalSkips = if (isSkip) profile.totalSkips + 1 else profile.totalSkips,
            updatedAtMs = nowMs,
        )
    }

    fun recordLikeOrSave(
        profile: LocalTasteProfile,
        video: VideoItem,
        isLike: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ): LocalTasteProfile {
        if (profile.paused) return profile
        val boost = if (isLike) 2.8 else 1.8
        val ctx = currentTimeContext(nowMs)
        val chKey = video.channelName.trim().lowercase(Locale.ROOT)
        val nextChannels = profile.channels.toMutableMap()
        if (chKey.isNotBlank()) {
            val prev = nextChannels[chKey] ?: ChannelMemory(name = video.channelName.trim(), url = video.channelUrl)
            val decayed = decayedWeight(prev.affinity, prev.lastUpdatedMs, nowMs)
            nextChannels[chKey] = prev.copy(
                name = video.channelName.ifBlank { prev.name },
                url = video.channelUrl.ifBlank { prev.url },
                affinity = (decayed + boost).coerceIn(-6.0, 24.0),
                likes = if (isLike) prev.likes + 1 else prev.likes,
                lastUpdatedMs = nowMs,
            )
        }
        val nextTopics = profile.topics.toMutableMap()
        val nextSlots = profile.slotTopics.toMutableMap()
        val currentSlotMap = nextSlots[ctx.slotKey]?.toMutableMap() ?: mutableMapOf()
        val cleanTokens = LocalRecommendationEngine.tokenize(video.title).filter { it !in profile.mutedTopics }
        cleanTokens.forEach { kw ->
            val prev = nextTopics[kw] ?: TopicMemory(topic = kw)
            val decayed = decayedWeight(prev.weight, prev.lastUpdatedMs, nowMs)
            nextTopics[kw] = prev.copy(
                weight = (decayed + boost).coerceIn(-4.0, 20.0),
                hits = prev.hits + 1,
                lastUpdatedMs = nowMs,
            )
            currentSlotMap[kw] = ((currentSlotMap[kw] ?: 0.0) + boost * 0.8).coerceAtMost(18.0)
        }
        nextSlots[ctx.slotKey] = trimSlotMap(currentSlotMap)
        val nextPairs = addTopicPairs(profile.topicPairs, cleanTokens, increment = if (isLike) 2 else 1)

        return profile.copy(
            topics = trimTopics(nextTopics, MAX_TOPICS, nowMs),
            channels = trimChannels(nextChannels, MAX_CHANNELS, nowMs),
            slotTopics = nextSlots,
            topicPairs = nextPairs,
            totalLikes = if (isLike) profile.totalLikes + 1 else profile.totalLikes,
            totalSaves = if (isLike) profile.totalSaves else profile.totalSaves + 1,
            updatedAtMs = nowMs,
        )
    }

    fun recordSearch(
        profile: LocalTasteProfile,
        query: String,
        nowMs: Long = System.currentTimeMillis(),
    ): LocalTasteProfile {
        if (profile.paused || query.isBlank()) return profile
        val nextSearch = profile.searchTopics.toMutableMap()
        val cleanTokens = LocalRecommendationEngine.tokenize(query).filter { it !in profile.mutedTopics }
        cleanTokens.forEach { kw ->
            val prev = nextSearch[kw] ?: TopicMemory(topic = kw)
            val decayed = decayedSearchWeight(prev.weight, prev.lastUpdatedMs, nowMs)
            nextSearch[kw] = prev.copy(
                weight = (decayed + 1.4).coerceIn(0.0, 12.0),
                hits = prev.hits + 1,
                lastUpdatedMs = nowMs,
            )
        }
        val nextPairs = addTopicPairs(profile.topicPairs, cleanTokens, increment = 2)
        return profile.copy(
            searchTopics = trimTopics(nextSearch, MAX_SEARCH_TOPICS, nowMs, SEARCH_HALF_LIFE_DAYS),
            topicPairs = nextPairs,
            totalSearches = profile.totalSearches + 1,
            updatedAtMs = nowMs,
        )
    }

    fun recordNotInterested(
        profile: LocalTasteProfile,
        video: VideoItem,
        nowMs: Long = System.currentTimeMillis(),
    ): LocalTasteProfile {
        val nextDismissed = (profile.dismissedVideoIds + video.id).let { all ->
            if (all.size > MAX_DISMISSED) all.drop(all.size - MAX_DISMISSED).toSet() else all
        }
        val chKey = video.channelName.trim().lowercase(Locale.ROOT)
        val nextChannels = profile.channels.toMutableMap()
        if (chKey.isNotBlank() && !profile.paused) {
            val prev = nextChannels[chKey] ?: ChannelMemory(name = video.channelName.trim(), url = video.channelUrl)
            val decayed = decayedWeight(prev.affinity, prev.lastUpdatedMs, nowMs)
            nextChannels[chKey] = prev.copy(
                affinity = (decayed - 2.2).coerceIn(-6.0, 24.0),
                skips = prev.skips + 1,
                lastUpdatedMs = nowMs,
            )
        }
        val nextTopics = profile.topics.toMutableMap()
        if (!profile.paused) {
            LocalRecommendationEngine.tokenize(video.title).forEach { kw ->
                val prev = nextTopics[kw] ?: return@forEach
                val decayed = decayedWeight(prev.weight, prev.lastUpdatedMs, nowMs)
                nextTopics[kw] = prev.copy(
                    weight = (decayed - 0.9).coerceIn(-4.0, 20.0),
                    lastUpdatedMs = nowMs,
                )
            }
        }
        return profile.copy(
            topics = nextTopics,
            channels = nextChannels,
            dismissedVideoIds = nextDismissed,
            totalSkips = profile.totalSkips + 1,
            updatedAtMs = nowMs,
        )
    }

    fun toggleMutedTopic(profile: LocalTasteProfile, topic: String): LocalTasteProfile {
        val norm = topic.trim().lowercase(Locale.ROOT)
        if (norm.isBlank()) return profile
        val next = if (norm in profile.mutedTopics) profile.mutedTopics - norm else profile.mutedTopics + norm
        return profile.copy(mutedTopics = next, updatedAtMs = System.currentTimeMillis())
    }

    fun toggleMutedChannel(profile: LocalTasteProfile, channelName: String): LocalTasteProfile {
        val norm = channelName.trim().lowercase(Locale.ROOT)
        if (norm.isBlank()) return profile
        val next = if (norm in profile.mutedChannels) profile.mutedChannels - norm else profile.mutedChannels + norm
        return profile.copy(mutedChannels = next, updatedAtMs = System.currentTimeMillis())
    }

    fun clearDismissed(profile: LocalTasteProfile): LocalTasteProfile =
        profile.copy(dismissedVideoIds = emptySet(), updatedAtMs = System.currentTimeMillis())

    fun exportJson(profile: LocalTasteProfile): String = json.encodeToString(profile)

    fun importJson(raw: String): Result<LocalTasteProfile> = runCatching {
        json.decodeFromString<LocalTasteProfile>(raw)
    }

    suspend fun load(context: Context): LocalTasteProfile = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(context.filesDir, PROFILE_FILENAME)
            if (!file.exists()) return@runCatching LocalTasteProfile()
            json.decodeFromString<LocalTasteProfile>(file.readText())
        }.getOrDefault(LocalTasteProfile())
    }

    suspend fun save(context: Context, profile: LocalTasteProfile) = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(context.filesDir, PROFILE_FILENAME)
            val tmp = File(context.filesDir, "$PROFILE_FILENAME.tmp")
            tmp.writeText(json.encodeToString(profile))
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }

    suspend fun reset(context: Context): LocalTasteProfile = withContext(Dispatchers.IO) {
        runCatching { File(context.filesDir, PROFILE_FILENAME).delete() }
        LocalTasteProfile()
    }

    private fun trimTopics(
        map: Map<String, TopicMemory>,
        maxSize: Int,
        nowMs: Long,
        halfLifeDays: Double = TOPIC_HALF_LIFE_DAYS,
    ): Map<String, TopicMemory> {
        if (map.size <= maxSize) return map
        return map.entries
            .sortedByDescending { kotlin.math.abs(decayedWeight(it.value.weight, it.value.lastUpdatedMs, nowMs, halfLifeDays)) }
            .take(maxSize)
            .associate { it.key to it.value }
    }

    private fun trimChannels(
        map: Map<String, ChannelMemory>,
        maxSize: Int,
        nowMs: Long,
    ): Map<String, ChannelMemory> {
        if (map.size <= maxSize) return map
        return map.entries
            .sortedByDescending { kotlin.math.abs(decayedWeight(it.value.affinity, it.value.lastUpdatedMs, nowMs)) }
            .take(maxSize)
            .associate { it.key to it.value }
    }

    private fun trimSlotMap(map: Map<String, Double>): Map<String, Double> {
        if (map.size <= 32) return map
        return map.entries.sortedByDescending { it.value }.take(32).associate { it.key to it.value }
    }
}
