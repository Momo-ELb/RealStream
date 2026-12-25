@file:OptIn(ExperimentalLayoutApi::class)

package be.streaming.realstream.feature.torrents

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import be.streaming.realstream.feature.torrents.R
import kotlinx.coroutines.delay
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.TextButton
import be.streaming.realstream.core.designsystem.component.ErrorScreen
import be.streaming.realstream.core.designsystem.component.FocusableCard
import be.streaming.realstream.core.designsystem.component.PosterImage
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import be.streaming.realstream.core.designsystem.component.PrimaryIconButton
import be.streaming.realstream.core.designsystem.component.SecondaryButton
import be.streaming.realstream.core.designsystem.component.WatchProgressBar
import be.streaming.realstream.core.designsystem.text.text
import be.streaming.realstream.core.domain.model.toUserMessage
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.Torrent
import be.streaming.realstream.core.domain.model.TorrentSort
import be.streaming.realstream.core.domain.model.WatchHistory

private val POSTER_WIDTH  = 160.dp
private val POSTER_HEIGHT = 240.dp

@Composable
fun HomeScreen(
    onTorrentSelected: (String) -> Unit,
    onContinueWatching: (link: String, title: String, torrentId: String) -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: TorrentsViewModel = hiltViewModel()
) {
    val torrents         = viewModel.torrentsPager.collectAsLazyPagingItems()
    val username         by viewModel.username.collectAsStateWithLifecycle()
    val metadataMap      by viewModel.metadataByFilename.collectAsStateWithLifecycle()
    val watchProgress    by viewModel.watchProgress.collectAsStateWithLifecycle()
    val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle()
    val favorites        by viewModel.favorites.collectAsStateWithLifecycle()
    val favoriteIds      by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val searchQuery      by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortOrder        by viewModel.sortOrder.collectAsStateWithLifecycle()

    val context = LocalContext.current
    var showExitHint by remember { mutableStateOf(false) }

    LaunchedEffect(showExitHint) {
        if (showExitHint) {
            delay(2_000)
            showExitHint = false
        }
    }

    BackHandler {
        if (showExitHint) (context as? Activity)?.finish()
        else showExitHint = true
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(start = 48.dp, top = 32.dp)
        ) {
            // En-tête fixe (hors scroll)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "RealStream",
                        color = MaterialTheme.colorScheme.onBackground,
                        style = MaterialTheme.typography.displayMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (username != null) stringResource(R.string.home_connected_as, username!!) else stringResource(R.string.home_my_torrents),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SearchBar(
                        query = searchQuery,
                        onQueryChange = viewModel::setSearchQuery,
                        modifier = Modifier.widthIn(min = 180.dp, max = 340.dp)
                    )
                    PrimaryIconButton(
                        icon = Icons.Default.Settings,
                        contentDescription = stringResource(R.string.home_settings),
                        onClick = onOpenSettings
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))

            // Contenu scrollable — sections empilées verticalement, items qui s'enroulent
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(32.dp),
                contentPadding = PaddingValues(bottom = 48.dp)
            ) {
                if (favorites.isNotEmpty()) {
                    item(key = "mes_favoris") {
                        SectionBlock(label = stringResource(R.string.home_favorites)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 48.dp)
                            ) {
                                favorites.forEach { fav ->
                                    FavoriteCard(
                                        filename = fav.filename,
                                        metadata = metadataMap[fav.filename],
                                        onRequestMetadata = {
                                            viewModel.requestMetadata(fav.filename)
                                        },
                                        onClick = { onTorrentSelected(fav.torrentId) },
                                        onToggleFavorite = {
                                            viewModel.toggleFavorite(fav.torrentId, fav.filename)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (continueWatching.isNotEmpty()) {
                    item(key = "continue_watching") {
                        SectionBlock(label = stringResource(R.string.home_continue_watching)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 48.dp)
                            ) {
                                continueWatching.forEach { item ->
                                    ContinueWatchingCard(
                                        watchHistory = item,
                                        metadata = metadataMap[item.filename],
                                        onClick = { onContinueWatching(item.fileLink, item.filename, item.torrentId) },
                                        onDelete = { viewModel.deleteFromContinueWatching(item.fileLink) }
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "mes_torrents") {
                    SectionBlock(label = stringResource(R.string.home_my_torrents)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(bottom = 12.dp)
                        ) {
                            TorrentSort.entries.forEach { sort ->
                                val label = when (sort) {
                                    TorrentSort.DATE_DESC -> stringResource(R.string.sort_date)
                                    TorrentSort.NAME_ASC  -> stringResource(R.string.sort_name)
                                    TorrentSort.SIZE_DESC -> stringResource(R.string.sort_size)
                                }
                                SortChip(
                                    label = label,
                                    selected = sortOrder == sort,
                                    onClick = { viewModel.setSortOrder(sort) }
                                )
                            }
                        }
                        when {
                            torrents.loadState.refresh is LoadState.Loading -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(POSTER_HEIGHT),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.home_loading),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                }
                            }
                            torrents.loadState.refresh is LoadState.Error -> {
                                val error = (torrents.loadState.refresh as LoadState.Error).error
                                ErrorScreen(
                                    message = error.toUserMessage().text(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(POSTER_HEIGHT),
                                    onPrimaryAction = { torrents.retry() }
                                )
                            }
                            torrents.itemCount == 0 -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(POSTER_HEIGHT),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (searchQuery.isNotBlank())
                                            stringResource(R.string.home_no_search_results, searchQuery)
                                        else
                                            stringResource(R.string.home_no_torrents),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyLarge,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                            else -> {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(end = 48.dp)
                                ) {
                                    repeat(torrents.itemCount) { index ->
                                        val torrent = torrents[index]
                                        if (torrent != null) {
                                            TorrentCard(
                                                torrent = torrent,
                                                metadata = metadataMap[torrent.filename],
                                                progressPercent = watchProgress[torrent.id] ?: 0,
                                                isFavorite = torrent.id in favoriteIds,
                                                onRequestMetadata = {
                                                    viewModel.requestMetadata(torrent.filename)
                                                },
                                                onRequestWatchProgress = {
                                                    viewModel.requestWatchProgress(
                                                        torrent.id, torrent.links
                                                    )
                                                },
                                                onClick = { onTorrentSelected(torrent.id) },
                                                onToggleFavorite = {
                                                    viewModel.toggleFavorite(
                                                        torrent.id, torrent.filename
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showExitHint,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 48.dp, vertical = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.home_back_to_exit),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .background(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val hint = stringResource(R.string.home_search_hint)
    val cancel = stringResource(R.string.settings_cancel)
    val focusRequester = remember { FocusRequester() }
    var isActive by remember { mutableStateOf(false) }

    // Request focus AFTER recomposition so BasicTextField is already in the tree
    LaunchedEffect(isActive) {
        if (isActive) focusRequester.requestFocus()
    }

    Row(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Only focusable element at rest — constrained width prevents FocusableCard's
        // internal fillMaxWidth from expanding to fill the parent Row.
        FocusableCard(
            onClick = { isActive = true },
            modifier = Modifier.width(44.dp)
        ) {
            Text(
                text = "🔍",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .clearAndSetSemantics { contentDescription = hint } // TalkBack lirait « loupe »
            )
        }

        // BasicTextField is NOT wrapped in FocusableCard — the TV focus system
        // cannot reach it directly, preventing auto-IME on app start.
        if (isActive || query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                    cursorBrush = SolidColor(Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .focusProperties { canFocus = isActive }
                )
            }

            FocusableCard(
                onClick = { onQueryChange(""); isActive = false },
                modifier = Modifier.width(36.dp)
            ) {
                Text(
                    text = "✕",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(horizontal = 6.dp, vertical = 8.dp)
                        .clearAndSetSemantics { contentDescription = cancel }
                )
            }
        }
    }
}

@Composable
private fun SortChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    FocusableCard(
        onClick = onClick,
        modifier = Modifier
            .width(104.dp)
            .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun SectionBlock(label: String, content: @Composable () -> Unit) {
    Text(
        text = label,
        color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(bottom = 12.dp)
    )
    content()
}

@Composable
private fun ContinueWatchingCard(
    watchHistory: WatchHistory,
    metadata: MediaMetadata?,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    if (showMenu) {
        AlertDialog(
            onDismissRequest = { showMenu = false },
            title = { Text(metadata?.title ?: watchHistory.filename) },
            text = null,
            confirmButton = {
                TextButton(onClick = { showMenu = false; onClick() }) {
                    Text(stringResource(R.string.home_continue_item))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMenu = false; onDelete() }) {
                    Text(stringResource(R.string.home_remove_from_list))
                }
            }
        )
    }

    FocusableCard(
        onClick = onClick,
        onLongClick = { showMenu = true },
        modifier = Modifier.size(width = POSTER_WIDTH, height = POSTER_HEIGHT)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            PosterImage(
                posterUrl = metadata?.posterUrl,
                fallbackText = metadata?.title ?: watchHistory.filename,
                modifier = Modifier.fillMaxSize()
            )
            WatchProgressBar(
                progress = watchHistory.progressPercent / 100f,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
fun TorrentCard(
    torrent: Torrent,
    metadata: MediaMetadata?,
    progressPercent: Int,
    isFavorite: Boolean = false,
    onRequestMetadata: () -> Unit,
    onRequestWatchProgress: () -> Unit,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit = {}
) {
    LaunchedEffect(torrent.filename) { onRequestMetadata() }
    LaunchedEffect(torrent.id) { onRequestWatchProgress() }

    FocusableCard(
        onClick = onClick,
        onLongClick = onToggleFavorite,
        modifier = Modifier.size(width = POSTER_WIDTH, height = POSTER_HEIGHT)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            PosterImage(
                posterUrl = metadata?.posterUrl,
                fallbackText = metadata?.title ?: torrent.filename,
                modifier = Modifier.fillMaxSize()
            )
            if (progressPercent in 1..94) {
                WatchProgressBar(
                    progress = progressPercent / 100f,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
            // Indicateur favori — toujours visible, étoile pleine si favori
            Text(
                text = if (isFavorite) "★" else "☆",
                color = if (isFavorite) Color(0xFFFFD700) else Color.White.copy(alpha = 0.6f),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            )
        }
    }
}

@Composable
private fun FavoriteCard(
    filename: String,
    metadata: MediaMetadata?,
    onRequestMetadata: () -> Unit,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    LaunchedEffect(filename) { onRequestMetadata() }

    FocusableCard(
        onClick = onClick,
        onLongClick = onToggleFavorite,
        modifier = Modifier.size(width = POSTER_WIDTH, height = POSTER_HEIGHT)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            PosterImage(
                posterUrl = metadata?.posterUrl,
                fallbackText = metadata?.title ?: filename,
                modifier = Modifier.fillMaxSize()
            )
            Text(
                text = "★",
                color = Color(0xFFFFD700),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            )
        }
    }
}
