package io.github.ytfloss.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.NotInterested
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.ytfloss.data.community.DayBucket
import io.github.ytfloss.data.community.LocalTasteProfile
import io.github.ytfloss.data.community.RecommendationReason
import io.github.ytfloss.data.community.TasteProfileStore
import io.github.ytfloss.data.community.TasteSourceConfig
import io.github.ytfloss.data.community.TimeSlot
import io.github.ytfloss.data.model.VideoItem
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasteProfileScreen(
    profile: LocalTasteProfile,
    discoveryQueries: List<String>,
    onBack: () -> Unit,
    onTogglePaused: () -> Unit,
    onUpdateSources: ((TasteSourceConfig) -> TasteSourceConfig) -> Unit,
    onToggleMutedTopic: (String) -> Unit,
    onToggleMutedChannel: (String) -> Unit,
    onRunDiscoveryQuery: (String) -> Unit,
    onClearDismissed: () -> Unit,
    onRefreshForYou: () -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    onResetProfile: () -> Unit,
) {
    val nowMs = remember(profile.updatedAtMs) { System.currentTimeMillis() }
    val ctx = remember(nowMs) { TasteProfileStore.currentTimeContext(nowMs) }

    val topTopics = remember(profile.topics, profile.mutedTopics, nowMs) {
        profile.topics.values
            .filter { it.topic !in profile.mutedTopics }
            .map { it to TasteProfileStore.decayedWeight(it.weight, it.lastUpdatedMs, nowMs) }
            .filter { it.second > 0.05 }
            .sortedByDescending { it.second }
            .take(14)
    }
    val maxTopicWeight = topTopics.maxOfOrNull { it.second }?.coerceAtLeast(0.1) ?: 1.0

    val topChannels = remember(profile.channels, profile.mutedChannels, nowMs) {
        profile.channels.values
            .filter { it.name.lowercase(Locale.ROOT) !in profile.mutedChannels }
            .map { it to TasteProfileStore.decayedWeight(it.affinity, it.lastUpdatedMs, nowMs) }
            .sortedByDescending { it.second }
            .take(12)
    }

    val slotSummaries = remember(profile.slotTopics) {
        listOf(
            DayBucket.WEEKDAY to TimeSlot.MORNING,
            DayBucket.WEEKDAY to TimeSlot.AFTERNOON,
            DayBucket.WEEKDAY to TimeSlot.EVENING,
            DayBucket.WEEKDAY to TimeSlot.NIGHT,
            DayBucket.WEEKEND to TimeSlot.MORNING,
            DayBucket.WEEKEND to TimeSlot.AFTERNOON,
            DayBucket.WEEKEND to TimeSlot.EVENING,
            DayBucket.WEEKEND to TimeSlot.NIGHT,
        ).mapNotNull { (day, slot) ->
            val key = "${day.name}_${slot.name}"
            val terms = profile.slotTopics[key]
                ?.entries
                ?.sortedByDescending { it.value }
                ?.take(3)
                ?.map { it.key }
                .orEmpty()
            if (terms.isEmpty()) null else Triple("${day.label} • ${slot.label}", terms, key == ctx.slotKey)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Taste Profile & Sources", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "100% on-device • ${ctx.dayBucket.label} ${ctx.slot.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onRefreshForYou) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh For You")
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Learning status & stats
            item(key = "learning_status") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (profile.paused) Icons.Outlined.PauseCircle else Icons.Outlined.PlayCircle,
                                contentDescription = null,
                                tint = if (profile.paused) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (profile.paused) "Learning Paused (Deep Flow)" else "Profile Learning Active",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = if (profile.paused) "Watches & searches won't change your profile"
                                    else "Attention-aware weights decay smoothly over time",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = !profile.paused, onCheckedChange = { onTogglePaused() })
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            ProfileStatChip("Watches", profile.totalWatches.toString())
                            ProfileStatChip("Likes", profile.totalLikes.toString())
                            ProfileStatChip("Searches", profile.totalSearches.toString())
                            ProfileStatChip("Skips", profile.totalSkips.toString())
                        }
                    }
                }
            }

            if (topTopics.isNotEmpty() || topChannels.isNotEmpty()) {
                item(key = "taste_recap") {
                    val animEnabled = io.github.ytfloss.ui.components.areSystemAnimationsEnabled()
                    val recapTopics = topTopics.take(4)
                    val topCreator = topChannels.firstOrNull()?.first?.name
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            brush = androidx.compose.ui.graphics.Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.tertiary,
                                ),
                            ),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Column {
                                    Text("Your Taste Recap", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                    Text(
                                        text = topCreator?.let { "Top creator: $it" } ?: "Shaped locally by your recent watches",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(Icons.Outlined.AutoGraph, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                            recapTopics.forEach { (topicItem, decayed) ->
                                val targetFrac = (decayed / maxTopicWeight).toFloat().coerceIn(0.08f, 1f)
                                val animatedFrac by androidx.compose.animation.core.animateFloatAsState(
                                    targetValue = targetFrac,
                                    animationSpec = androidx.compose.animation.core.tween(if (animEnabled) 520 else 0),
                                    label = "recapBar_${topicItem.topic}",
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            text = topicItem.topic.replaceFirstChar { it.titlecase(Locale.ROOT) },
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${(targetFrac * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { animatedFrac },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Sources configuration
            item(key = "sources_config") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("For You Sources", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Choose which sources blend into your personalized home feed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        SourceToggleRow(
                            title = "Subscribed creators",
                            subtitle = "Pull latest uploads from channels you follow",
                            checked = profile.sources.useSubscriptions,
                            onCheckedChange = { v -> onUpdateSources { it.copy(useSubscriptions = v) } },
                        )
                        SourceToggleRow(
                            title = "Discovery searches",
                            subtitle = "Search YouTube for your top decayed topics",
                            checked = profile.sources.useDiscoverySearches,
                            onCheckedChange = { v -> onUpdateSources { it.copy(useDiscoverySearches = v) } },
                        )
                        SourceToggleRow(
                            title = "Regional trending",
                            subtitle = "Blend popular videos from your content region",
                            checked = profile.sources.useTrending,
                            onCheckedChange = { v -> onUpdateSources { it.copy(useTrending = v) } },
                        )
                        SourceToggleRow(
                            title = "Fresh exploration",
                            subtitle = "Mix in diverse topics to avoid filter bubbles",
                            checked = profile.sources.useExploration,
                            onCheckedChange = { v -> onUpdateSources { it.copy(useExploration = v) } },
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Topic diversity", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "${(profile.sources.diversityStrength * 100).toInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = profile.sources.diversityStrength.coerceIn(0f, 1f),
                            onValueChange = { v -> onUpdateSources { it.copy(diversityStrength = v) } },
                        )
                    }
                }
            }

            // Active discovery queries
            if (discoveryQueries.isNotEmpty()) {
                item(key = "discovery_queries") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Active Discovery Queries", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                discoveryQueries.forEach { q ->
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .clickable { onRunDiscoveryQuery(q) },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Text(q, style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Top Topics with visual weight bars
            item(key = "top_topics_header") {
                Text(
                    text = "Top Topics (tap to mute)",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (topTopics.isEmpty()) {
                item(key = "top_topics_empty") {
                    Text(
                        text = "Watch, like, or search a few videos to build your local topic graph.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(topTopics, key = { "topic_${it.first.topic}" }) { (mem, weight) ->
                    val frac = (weight / maxTopicWeight).toFloat().coerceIn(0f, 1f)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(mem.topic, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${String.format(Locale.US, "%.1f", weight)} • ${mem.hits} hits",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.height(5.dp))
                                LinearProgressIndicator(
                                    progress = { frac },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            IconButton(
                                onClick = { onToggleMutedTopic(mem.topic) },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Block,
                                    contentDescription = "Mute ${mem.topic}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Channel memory
            if (topChannels.isNotEmpty()) {
                item(key = "channels_header") {
                    Text(
                        text = "Channel Memory",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                items(topChannels, key = { "ch_${it.first.name}" }) { (mem, affinity) ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mem.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "Affinity ${String.format(Locale.US, "%.1f", affinity)} • ${mem.watches} watches • ${mem.likes} likes • ${mem.skips} skips",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { onToggleMutedChannel(mem.name) },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Block,
                                    contentDescription = "Mute ${mem.name}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Time-based patterns
            if (slotSummaries.isNotEmpty()) {
                item(key = "time_patterns") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Time & Day Patterns", style = MaterialTheme.typography.titleSmall)
                            slotSummaries.forEach { (label, terms, isNow) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (isNow) "$label (now)" else label,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (isNow) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (isNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = terms.joinToString(", "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Muted topics/channels & dismissed videos
            if (profile.mutedTopics.isNotEmpty() || profile.mutedChannels.isNotEmpty() || profile.dismissedVideoIds.isNotEmpty()) {
                item(key = "muted_section") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Muted & Suppressed", style = MaterialTheme.typography.titleSmall)
                            if (profile.mutedTopics.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    profile.mutedTopics.sorted().forEach { tp ->
                                        RemovablePill(label = "#$tp", onRemove = { onToggleMutedTopic(tp) })
                                    }
                                }
                            }
                            if (profile.mutedChannels.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    profile.mutedChannels.sorted().forEach { ch ->
                                        RemovablePill(label = ch, onRemove = { onToggleMutedChannel(ch) })
                                    }
                                }
                            }
                            if (profile.dismissedVideoIds.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${profile.dismissedVideoIds.size} hidden video(s)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    TextButton(onClick = onClearDismissed) {
                                        Text("Clear")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Export / Import / Reset
            item(key = "data_controls") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Profile Backup & Reset", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = onExportJson, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export")
                            }
                            OutlinedButton(onClick = onImportJson, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import")
                            }
                        }
                        Button(
                            onClick = onResetProfile,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reset Taste Profile")
                        }
                    }
                }
            }

            item(key = "bottom_pad") { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WhyThisVideoSheet(
    video: VideoItem,
    reason: RecommendationReason?,
    onNotInterested: () -> Unit,
    onOpenProfile: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.AutoGraph, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Why you see this", style = MaterialTheme.typography.titleLarge)
            }

            Text(
                text = video.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (reason == null) {
                Text(
                    text = "Shown directly from the current feed or search results (switch to the \"For You\" chip on Home to see personalized on-device ranking traces).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Source: ${reason.source.label}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(reason.summary, style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "Total score: ${String.format(Locale.US, "%.2f", reason.finalScore)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                val maxTerm = maxOf(
                    abs(reason.creatorScore),
                    abs(reason.topicScore),
                    abs(reason.timeSlotScore),
                    abs(reason.noveltyScore),
                    abs(reason.penaltyScore),
                    1.0,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ScoreBarRow("Creator affinity", reason.creatorScore, maxTerm)
                    ScoreBarRow("Topic match", reason.topicScore, maxTerm)
                    ScoreBarRow("Time & day pattern", reason.timeSlotScore, maxTerm)
                    ScoreBarRow("Novelty / source", reason.noveltyScore, maxTerm)
                    if (reason.penaltyScore > 0.0) {
                        ScoreBarRow("Already seen / skips", -reason.penaltyScore, maxTerm)
                    }
                }

                if (reason.matchedTopics.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        reason.matchedTopics.forEach { kw ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            ) {
                                Text(
                                    text = "#$kw",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        onNotInterested()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.NotInterested, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Not interested")
                }
                Button(
                    onClick = {
                        onDismiss()
                        onOpenProfile()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Taste Profile")
                }
            }
        }
    }
}

@Composable
private fun ProfileStatChip(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SourceToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun RemovablePill(label: String, onRemove: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onRemove),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Icon(Icons.Outlined.Close, contentDescription = "Remove $label", modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun ScoreBarRow(label: String, value: Double, maxAbs: Double) {
    val frac = (abs(value) / maxAbs).toFloat().coerceIn(0f, 1f)
    val sign = if (value >= 0.0) "+" else ""
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(
                text = "$sign${String.format(Locale.US, "%.2f", value)}",
                style = MaterialTheme.typography.labelSmall,
                color = if (value >= 0.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        }
        LinearProgressIndicator(
            progress = { frac },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = if (value >= 0.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
        )
    }
}
