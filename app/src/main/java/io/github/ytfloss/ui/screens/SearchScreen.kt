package io.github.ytfloss.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.ui.components.CompactVideoRow
import io.github.ytfloss.ui.components.EmptyStatePanel
import io.github.ytfloss.ui.components.FlowFilterChipRow
import io.github.ytfloss.util.Formatters

@Composable
fun SearchScreen(
    query: String,
    results: List<VideoItem>,
    suggestions: List<String> = emptyList(),
    searchHistory: List<String> = emptyList(),
    selectedFilter: String,
    isLoading: Boolean,
    errorMessage: String?,
    onQueryChange: (String) -> Unit,
    onSearch: (String, String) -> Unit,
    onFilterChange: (String) -> Unit,
    onDeleteHistoryItem: (String) -> Unit = {},
    onClearHistory: () -> Unit = {},
    onBack: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onDownloadClick: (VideoItem) -> Unit,
    canLoadMore: Boolean = false,
    isLoadingMore: Boolean = false,
    onLoadMore: () -> Unit = {},
) {
    var localQuery by remember(query) { mutableStateOf(query) }
    val detectedId = Formatters.extractVideoId(localQuery)

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (localQuery.isEmpty()) {
                    Text("Search YouTube or paste a link…", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                BasicTextField(
                    value = localQuery,
                    onValueChange = {
                        localQuery = it
                        onQueryChange(it)
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch(localQuery, selectedFilter) }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (localQuery.isNotEmpty()) {
                IconButton(onClick = {
                    localQuery = ""
                    onQueryChange("")
                }) { Icon(Icons.Outlined.Close, contentDescription = "Clear") }
            } else {
                IconButton(onClick = { onSearch(localQuery, selectedFilter) }) {
                    Icon(Icons.Outlined.Search, contentDescription = "Search")
                }
            }
        }

        FlowFilterChipRow(
            chips = listOf("Videos", "Live", "Shorts", "Music"),
            selectedChip = selectedFilter,
            onChipSelected = {
                onFilterChange(it)
                if (localQuery.isNotBlank()) onSearch(localQuery, it)
            },
        )

        if (detectedId != null) {
            val cleanUrl = "https://www.youtube.com/watch?v=$detectedId"
            val directItem = VideoItem(
                id = detectedId,
                url = cleanUrl,
                title = "YouTube Link ($detectedId)",
                channelName = "Direct URL",
                thumbnailUrl = "https://i.ytimg.com/vi/$detectedId/hqdefault.jpg",
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Link, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("YouTube link detected", style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { onVideoClick(directItem) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Stream")
                        }
                        OutlinedButton(onClick = { onDownloadClick(directItem) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Download, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Download")
                        }
                    }
                }
            }
        }

        // Live autocomplete suggestions from NewPipeExtractor
        if (suggestions.isNotEmpty() && !isLoading) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(suggestions) { sug ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                localQuery = sug
                                onSearch(sug, selectedFilter)
                            }
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(14.dp))
                        Text(sug, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    }
                }
            }
            return
        }

        when {
            isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }

            errorMessage != null -> EmptyStatePanel(
                title = "Search failed",
                subtitle = errorMessage,
                action = { Button(onClick = { onSearch(localQuery, selectedFilter) }) { Text("Retry") } },
            )

            results.isEmpty() -> {
                if (searchHistory.isNotEmpty() && localQuery.isBlank()) {
                    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
                        item(key = "hist_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Recent searches", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                TextButton(onClick = onClearHistory) { Text("Clear") }
                            }
                        }
                        items(searchHistory, key = { it }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        localQuery = item
                                        onSearch(item, selectedFilter)
                                    }
                                    .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(14.dp))
                                Text(item, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                IconButton(onClick = { onDeleteHistoryItem(item) }) {
                                    Icon(Icons.Outlined.Close, "Remove", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                } else {
                    EmptyStatePanel(
                        title = "Search privately",
                        subtitle = "Suggestions and results are fetched directly via NewPipeExtractor — no Google account or tracking.",
                    )
                }
            }

            else -> {
                val uniqueResults = remember(results) { results.distinctBy { it.id } }
                LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(uniqueResults, key = { it.id }) { video ->
                        CompactVideoRow(video = video, onClick = { onVideoClick(video) }, onDownloadClick = { onDownloadClick(video) })
                    }
                    if (canLoadMore || isLoadingMore) {
                        item(key = "load_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isLoadingMore) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                } else {
                                    OutlinedButton(onClick = onLoadMore) {
                                        Text("Load more results")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
