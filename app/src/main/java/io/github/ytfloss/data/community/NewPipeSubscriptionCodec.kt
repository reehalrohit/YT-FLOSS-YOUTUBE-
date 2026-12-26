package io.github.ytfloss.data.community

import io.github.ytfloss.data.db.SubscriptionEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Parses and exports NewPipe-compatible subscription JSON backups:
 * {
 *   "app_version": "0.27.x",
 *   "app_version_int": 1000,
 *   "subscriptions": [
 *     { "service_id": 0, "url": "https://www.youtube.com/channel/...", "name": "..." }
 *   ]
 * }
 */
object NewPipeSubscriptionCodec {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun importFromJson(rawJson: String): Result<List<SubscriptionEntity>> = runCatching {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val subsArray = root["subscriptions"]?.jsonArray
            ?: error("Missing 'subscriptions' array in NewPipe backup JSON")

        subsArray.mapNotNull { elem ->
            val obj = elem.jsonObject
            val serviceId = obj["service_id"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
            if (serviceId != 0) return@mapNotNull null // YouTube only
            val url = obj["url"]?.jsonPrimitive?.content?.trim().orEmpty()
            val name = obj["name"]?.jsonPrimitive?.content?.trim().orEmpty()
            if (url.isBlank() || name.isBlank()) return@mapNotNull null
            SubscriptionEntity(
                channelUrl = url,
                name = name,
                avatarUrl = null,
                subscriberCount = -1L,
            )
        }
    }

    fun exportToJson(subscriptions: List<SubscriptionEntity>): String {
        val root: JsonObject = buildJsonObject {
            put("app_version", JsonPrimitive("yt-floss-${io.github.ytfloss.BuildConfig.VERSION_NAME}"))
            put("app_version_int", JsonPrimitive(io.github.ytfloss.BuildConfig.VERSION_CODE))
            put(
                "subscriptions",
                buildJsonArray {
                    subscriptions.forEach { sub ->
                        add(
                            buildJsonObject {
                                put("service_id", JsonPrimitive(0))
                                put("url", JsonPrimitive(sub.channelUrl))
                                put("name", JsonPrimitive(sub.name))
                            },
                        )
                    }
                } as JsonArray,
            )
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }
}
