package io.github.ytfloss.data.community

import io.github.ytfloss.data.db.PlaylistEntity
import io.github.ytfloss.data.db.SavedVideoEntity
import io.github.ytfloss.data.db.SubscriptionEntity
import io.github.ytfloss.data.db.WatchHistoryEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupSubscription(
    val channelUrl: String,
    val name: String,
    val avatarUrl: String? = null,
    val subscriberCount: Long = -1L,
)

@Serializable
data class BackupSavedVideo(
    val videoId: String,
    val bucket: String,
    val url: String,
    val title: String,
    val channelName: String,
    val channelUrl: String = "",
    val channelAvatarUrl: String? = null,
    val thumbnailUrl: String? = null,
    val durationSeconds: Long = 0L,
    val viewCount: Long = -1L,
    val uploadedText: String = "",
)

@Serializable
data class BackupHistoryItem(
    val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val channelUrl: String = "",
    val channelAvatarUrl: String? = null,
    val thumbnailUrl: String? = null,
    val durationSeconds: Long = 0L,
    val viewCount: Long = -1L,
    val uploadedText: String = "",
    val positionMs: Long = 0L,
    val isMusic: Boolean = false,
    val watchedAt: Long = 0L,
)

@Serializable
data class BackupPlaylist(
    val name: String,
    val description: String = "",
    val items: List<BackupSavedVideo> = emptyList(),
)

@Serializable
data class FullBackupPayload(
    val schemaVersion: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val subscriptions: List<BackupSubscription> = emptyList(),
    val savedVideos: List<BackupSavedVideo> = emptyList(),
    val history: List<BackupHistoryItem> = emptyList(),
    val playlists: List<BackupPlaylist> = emptyList(),
)

object FullBackupCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun encode(payload: FullBackupPayload): String = json.encodeToString(payload)

    fun decode(rawJson: String): Result<FullBackupPayload> = runCatching {
        json.decodeFromString<FullBackupPayload>(rawJson)
    }

    fun toEntities(payload: FullBackupPayload): Triple<List<SubscriptionEntity>, List<WatchHistoryEntity>, List<SavedVideoEntity>> {
        val subs = payload.subscriptions.map {
            SubscriptionEntity(
                channelUrl = it.channelUrl,
                name = it.name,
                avatarUrl = it.avatarUrl,
                subscriberCount = it.subscriberCount,
            )
        }
        val hist = payload.history.map {
            WatchHistoryEntity(
                videoId = it.videoId,
                url = it.url,
                title = it.title,
                channelName = it.channelName,
                channelUrl = it.channelUrl,
                channelAvatarUrl = it.channelAvatarUrl,
                thumbnailUrl = it.thumbnailUrl,
                durationSeconds = it.durationSeconds,
                viewCount = it.viewCount,
                uploadedText = it.uploadedText,
                positionMs = it.positionMs,
                isMusic = it.isMusic,
                watchedAt = if (it.watchedAt > 0L) it.watchedAt else System.currentTimeMillis(),
            )
        }
        val saved = payload.savedVideos.map {
            SavedVideoEntity(
                videoId = it.videoId,
                bucket = it.bucket,
                url = it.url,
                title = it.title,
                channelName = it.channelName,
                channelUrl = it.channelUrl,
                channelAvatarUrl = it.channelAvatarUrl,
                thumbnailUrl = it.thumbnailUrl,
                durationSeconds = it.durationSeconds,
                viewCount = it.viewCount,
                uploadedText = it.uploadedText,
            )
        }
        return Triple(subs, hist, saved)
    }
}
