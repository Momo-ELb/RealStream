package be.streaming.realstream.feature.torrents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.library.Video
import be.streaming.realstream.core.domain.model.EpisodeMetadata
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.designsystem.R as DesignR

/** Sur quoi porte le menu qu'on ouvre depuis une fiche. */
internal sealed interface DetailMenu {
    data object Movie : DetailMenu

    /** Toute la série, et la saison qu'on regarde. */
    data class Season(val number: Int) : DetailMenu
    data class Episode(val video: Video) : DetailMenu
}

/** Ce que la fiche ne propose pas déjà par ses boutons. */
@Composable
internal fun DetailOptions(
    menu: DetailMenu,
    state: DetailUiState.Ready,
    metadata: MediaMetadata?,
    episodes: Map<Int, List<EpisodeMetadata>>,
    viewModel: DetailViewModel,
    onPlay: (Video) -> Unit,
    onDismiss: () -> Unit
) = OptionsMenu(
    header = { modifier ->
        if (menu is DetailMenu.Episode) EpisodeHeader(state.describe(menu.video, episodes), modifier) else TitleHeader(state.title, metadata, modifier)
    },
    onDismiss = onDismiss
) { close ->
    fun mark(videos: List<Video>, watched: Boolean) {
        viewModel.setWatched(videos, watched)
        close()
    }

    fun forget(video: Video, thenPlay: Boolean) {
        viewModel.forget(video) { if (thenPlay) onPlay(video) }
        close()
    }
    when (menu) {
        is DetailMenu.Movie -> buildList {
            add(watchedOption(state.areWatched(state.videos)) { mark(state.videos, it) })
            state.videos.find { state.history[it.link]?.isInProgress == true }?.let { video ->
                add(MenuOption(stringResource(R.string.continue_remove), DesignR.drawable.ic_remove) { forget(video, thenPlay = false) })
            }
        }
        is DetailMenu.Season -> buildList {
            // Un film découpé en plusieurs fichiers n'a ni saison ni épisodes
            if (state.title is LibraryTitle.Movie) {
                add(watchedOption(state.areWatched(state.videos)) { mark(state.videos, it) })
                return@buildList
            }
            val season = state.videos.filter { (it.season ?: OTHER_VIDEOS) == menu.number }
            if (season.size < state.videos.size) {
                val isWatched = state.areWatched(season)
                val text = stringResource(if (isWatched) R.string.mark_season_unwatched else R.string.mark_season_watched)
                add(MenuOption(text, DesignR.drawable.ic_watched, seasonText(menu.number)) { mark(season, !isWatched) })
            }
            val isWatched = state.areWatched(state.videos)
            val text = stringResource(if (isWatched) R.string.mark_show_unwatched else R.string.mark_show_watched)
            add(MenuOption(text, DesignR.drawable.ic_watched) { mark(state.videos, !isWatched) })
        }
        is DetailMenu.Episode -> buildList {
            val video = menu.video
            val history = state.history[video.link]
            add(MenuOption(playText(history), DesignR.drawable.ic_play) {
                close()
                onPlay(video)
            })
            if (history?.isInProgress == true) {
                add(MenuOption(stringResource(R.string.restart), DesignR.drawable.ic_restart) { forget(video, thenPlay = true) })
            }
            add(watchedOption(history?.isFinished == true) { mark(listOf(video), it) })
            val upToHere = state.videos.filter { it.season == video.season && it.isEpisode }.takeWhile { it.link != video.link } + video
            if (video.isEpisode && upToHere.size > 1 && !state.areWatched(upToHere.dropLast(1))) {
                val text = stringResource(R.string.mark_episodes_watched, upToHere.first().episode!!, video.episode!!)
                add(MenuOption(text, DesignR.drawable.ic_watched) { mark(upToHere, watched = true) })
            }
        }
    }
}

private fun DetailUiState.Ready.areWatched(videos: List<Video>): Boolean = videos.all { history[it.link]?.isFinished == true }

/** L'épisode tel que la fiche le montre. */
@Composable
private fun DetailUiState.Ready.describe(video: Video, episodes: Map<Int, List<EpisodeMetadata>>): EpisodeUi =
    episodeUi(video, episodes[video.season].orEmpty().find { it.number == video.episode }, history[video.link])

@Composable
private fun EpisodeHeader(episode: EpisodeUi, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        EpisodeImage(episode, Modifier.size(107.dp, 60.dp))
        Column {
            Text(episode.shortName, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            EpisodeNote(episode)
        }
    }
}
