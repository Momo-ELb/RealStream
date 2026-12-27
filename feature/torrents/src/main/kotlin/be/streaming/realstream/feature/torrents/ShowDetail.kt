package be.streaming.realstream.feature.torrents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.designsystem.component.Backdrop
import be.streaming.realstream.core.designsystem.component.FittingTitle
import be.streaming.realstream.core.designsystem.component.KeepFocusedItemVisible
import be.streaming.realstream.core.designsystem.component.KeyHint
import be.streaming.realstream.core.designsystem.component.PinFocusedItem
import be.streaming.realstream.core.designsystem.component.TvIconButton
import be.streaming.realstream.core.designsystem.component.TvTab
import be.streaming.realstream.core.designsystem.component.defaultFocus
import be.streaming.realstream.core.designsystem.component.focusOnArrival
import be.streaming.realstream.core.designsystem.component.horizontalMovesStayInside
import be.streaming.realstream.core.designsystem.component.titleLine
import be.streaming.realstream.core.designsystem.text.commaSeparated
import be.streaming.realstream.core.designsystem.text.durationText
import be.streaming.realstream.core.designsystem.text.remainingText
import be.streaming.realstream.core.designsystem.theme.Mist
import be.streaming.realstream.core.domain.library.Video
import be.streaming.realstream.core.domain.model.EpisodeMetadata
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.designsystem.R as DesignR

private val EpisodeSize = DpSize(240.dp, 135.dp)
private const val FAVORITE_KEY = "favori"
private const val OPTIONS_KEY = "options"

/** Vidéos qui ne sont pas des épisodes : bonus, film découpé en plusieurs fichiers. */
internal const val OTHER_VIDEOS = -1

/** Un épisode, prêt à être montré. */
internal class EpisodeUi(
    /** « Épisode 4, La Cabane » */
    val heading: String,
    /** « 4. La Cabane » */
    val shortName: String,
    val summary: String?,
    /** « Il reste 22 min », « Vu, 51 min », « 48 min ». */
    val note: String,
    val imageUrl: String?,
    /** De 0 à 1 ; null si on ne l'a pas commencé. */
    val progress: Float?,
    val isWatched: Boolean,
    /** Ce que fait OK. */
    val action: String
)

/** Fiche d'une série sur un téléviseur : l'épisode sur lequel on est, les saisons, et la rangée d'épisodes. */
@Composable
internal fun ShowDetail(
    state: DetailUiState.Ready,
    metadata: MediaMetadata?,
    episodes: Map<Int, List<EpisodeMetadata>>,
    actions: ShowActions
) {
    val seasons = remember(state.videos) { state.videos.groupBy { it.season ?: OTHER_VIDEOS } }
    val next = state.next?.video ?: return
    val memory = rememberFocusMemory()
    var season by rememberSaveable { mutableIntStateOf(next.season ?: OTHER_VIDEOS) }
    var episode by rememberSaveable { mutableStateOf(next.link) }
    // On arrive sur la vidéo à regarder ; en sortant du lecteur, sur celle qu'on vient de voir ou sur la suivante
    var comesFromPlayer by rememberSaveable { mutableStateOf(false) }
    val target = if (comesFromPlayer) state.afterPlaying ?: next else next
    LaunchedEffect(target.link) {
        val last = memory.last
        if (last != null && !comesFromPlayer) {
            memory.moveTo(last)
        } else {
            season = target.season ?: OTHER_VIDEOS
            episode = target.link
            memory.moveTo(target.link)
        }
    }
    LaunchedEffect(season) { if (season != OTHER_VIDEOS) actions.requestSeason(season) }

    // Marquer un épisode comme vu change celui qu'on regarderait ensuite : la télécommande, elle, ne bouge pas
    fun showOptions(menu: DetailMenu) {
        comesFromPlayer = false
        actions.showOptions(menu)
    }

    val videos = seasons[season] ?: seasons.values.first()
    val current = videos.find { it.link == episode } ?: videos.find { it.link == next.link } ?: videos.first()
    val fiches = episodes[season].orEmpty().associateBy { it.number }

    @Composable
    fun display(video: Video) = episodeUi(video, video.episode?.let(fiches::get), state.history[video.link])

    Box(Modifier.fillMaxSize().defaultFocus { memory.focus(seasonKey(season)) }) {
        Backdrop(metadata?.backdropUrl, Modifier.align(Alignment.TopEnd).size(740.dp, 416.dp))
        Heading(state, metadata, display(current))
        Seasons(
            seasons = seasons.keys.toList(),
            selected = season,
            memory = memory,
            isFavorite = state.isFavorite,
            onSelect = {
                if (it != season) {
                    season = it
                    comesFromPlayer = false
                }
            },
            onToggleFavorite = actions.toggleFavorite,
            onOptions = { showOptions(DetailMenu.Season(season)) }
        )
        BoxWithConstraints(Modifier.padding(top = 318.dp).fillMaxSize()) {
            val list = rememberLazyListState()
            LaunchedEffect(season, target.link) { list.scrollToItem(videos.indexOf(current)) }
            PinFocusedItem(ScreenEdge, horizontal = true) {
                LazyRow(
                    state = list,
                    modifier = Modifier
                        .fillMaxSize()
                        .focusOnArrival(FocusDirection.Down) { memory.focus(current.link) }
                        .horizontalMovesStayInside(),
                    horizontalArrangement = Arrangement.spacedBy(CardGap),
                    contentPadding = PaddingValues(start = ScreenEdge, end = maxWidth - ScreenEdge - EpisodeSize.width, top = 17.dp)
                ) {
                    items(videos, key = { it.link }) { video ->
                        Column(Modifier.width(EpisodeSize.width)) {
                            EpisodeCard(
                                episode = display(video),
                                onPlay = {
                                    comesFromPlayer = true
                                    actions.play(video)
                                },
                                onOptions = { showOptions(DetailMenu.Episode(video)) },
                                modifier = Modifier
                                    .focusKey(video.link, memory)
                                    .onFocusChanged {
                                        if (!it.isFocused) return@onFocusChanged
                                        episode = video.link
                                        if (video.link != target.link) comesFromPlayer = false
                                    }
                                    .size(EpisodeSize)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Le nom de la série, puis l'épisode sur lequel on est. */
@Composable
private fun Heading(state: DetailUiState.Ready, metadata: MediaMetadata?, episode: EpisodeUi) {
    Column(Modifier.padding(start = ScreenEdge, top = 30.dp)) {
        FittingTitle(
            text = state.title.displayName(metadata),
            style = MaterialTheme.typography.displayMedium,
            smallest = 30,
            maxLines = 1,
            modifier = Modifier.titleLine(50.dp).widthIn(max = 620.dp)
        )
        Row(Modifier.padding(top = 8.dp).height(20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            titleInfos(state.title, metadata).forEach { Info(it) }
            Rating(metadata)
        }
        Text(
            text = episode.heading,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 22.dp).widthIn(max = 620.dp)
        )
        Text(
            text = episode.summary ?: metadata?.overview.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = Mist,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 5.dp).size(400.dp, 69.dp)
        )
        Row(Modifier.padding(top = 11.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            KeyHint(stringResource(R.string.key_ok), episode.action, main = true)
            KeyHint(stringResource(R.string.key_hold_ok), stringResource(R.string.options))
        }
    }
}

@Composable
private fun Seasons(
    seasons: List<Int>,
    selected: Int,
    memory: FocusMemory,
    isFavorite: Boolean,
    onSelect: (Int) -> Unit,
    onToggleFavorite: () -> Unit,
    onOptions: () -> Unit
) {
    Row(
        modifier = Modifier
            .padding(start = ScreenEdge - 14.dp, end = ScreenEdge - 14.dp, top = 278.dp)
            .focusOnArrival(FocusDirection.Up) { memory.focus(if (seasons.size > 1) seasonKey(selected) else FAVORITE_KEY) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f)) {
            if (seasons.size > 1) {
                val list = rememberLazyListState()
                LaunchedEffect(Unit) { list.show(seasons.indexOf(selected)) }
                KeepFocusedItemVisible(before = 40.dp, after = 40.dp) {
                    LazyRow(state = list, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(seasons, key = { it }) { season ->
                            TvTab(
                                text = seasonText(season),
                                selected = season == selected,
                                onClick = { onSelect(season) },
                                onFocus = { onSelect(season) },
                                modifier = Modifier.focusKey(seasonKey(season), memory)
                            )
                        }
                    }
                }
            } else if (selected != OTHER_VIDEOS) {
                Text(seasonText(selected), Modifier.padding(horizontal = 14.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
        TvTab(
            text = stringResource(if (isFavorite) R.string.favorite_on else R.string.favorite_add),
            icon = if (isFavorite) DesignR.drawable.ic_star_filled else DesignR.drawable.ic_star,
            selected = false,
            onClick = onToggleFavorite,
            modifier = Modifier.focusKey(FAVORITE_KEY, memory)
        )
        TvIconButton(DesignR.drawable.ic_more, stringResource(R.string.options), onOptions, Modifier.focusKey(OPTIONS_KEY, memory))
    }
}

private fun seasonKey(season: Int) = "saison/$season"

@Composable
internal fun seasonText(season: Int): String = when (season) {
    OTHER_VIDEOS -> stringResource(R.string.season_other)
    0 -> stringResource(R.string.season_specials)
    else -> stringResource(R.string.season, season)
}

/** @param metadata ce que TMDB dit de l'épisode ; null s'il ne le connaît pas, ou pas encore reçu */
@Composable
internal fun episodeUi(video: Video, metadata: EpisodeMetadata?, history: WatchHistory?): EpisodeUi {
    val number = video.episode
    val title = metadata?.title
    val isWatched = history?.isFinished == true
    val isStarted = history?.isInProgress == true
    val length = when {
        metadata?.runtimeMinutes != null -> durationText(metadata.runtimeMinutes!!)
        history?.knownDurationMs != null -> durationText(history.knownDurationMs!!)
        else -> sizeText(video.bytes)
    }
    return EpisodeUi(
        heading = when {
            number == null -> video.filename.substringBeforeLast('.')
            title == null -> stringResource(R.string.episode, number)
            else -> stringResource(R.string.episode_named, number, title)
        },
        shortName = when {
            number == null -> video.filename.substringBeforeLast('.')
            title == null -> stringResource(R.string.episode, number)
            else -> "$number. $title"
        },
        summary = metadata?.overview,
        note = when {
            isWatched -> commaSeparated(listOf(stringResource(R.string.watched), length))
            isStarted -> remainingText(history.remainingMs)
            else -> length
        },
        imageUrl = metadata?.stillUrl,
        progress = when {
            isWatched -> 1f
            isStarted -> history.progressPercent / 100f
            else -> null
        },
        isWatched = isWatched,
        action = playText(history)
    )
}
