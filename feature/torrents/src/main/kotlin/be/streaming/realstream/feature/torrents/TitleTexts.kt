package be.streaming.realstream.feature.torrents

import android.icu.text.MeasureFormat
import android.icu.text.NumberFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import be.streaming.realstream.core.designsystem.text.appLocale
import be.streaming.realstream.core.designsystem.text.commaSeparated
import be.streaming.realstream.core.domain.library.LibraryTitle
import be.streaming.realstream.core.domain.library.VideoQuality
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.WatchHistory
import java.util.Locale

private const val MINUTE_MS = 60_000L
private const val MEGABYTE = 1_000_000.0
private const val GIGABYTE = 1_000_000_000.0

/** Nom donné par TMDB dans la langue de l'app, sinon celui du fichier. */
internal fun LibraryTitle.displayName(metadata: MediaMetadata?): String = metadata?.title ?: name

/**
 * Ce qu'on dit d'un titre à côté de son nom. Pour un épisode commencé ([started]), c'est l'épisode qui compte.
 *
 * @param withQuality ajoute « 4K », « Full HD »…, quand le nom du fichier l'annonce
 * @param genres combien de genres citer au plus
 */
@Composable
internal fun titleInfos(
    title: LibraryTitle,
    metadata: MediaMetadata?,
    started: StartedTitle? = null,
    withQuality: Boolean = true,
    genres: Int = 1
): List<String> {
    val genre = metadata?.genres?.take(genres)?.takeIf { it.isNotEmpty() }?.let { commaSeparated(it) }
    val quality = VideoQuality.of(title.filename)?.label.takeIf { withQuality }
    return when (title) {
        is LibraryTitle.Movie -> listOfNotNull(
            metadata?.releaseYear?.let { yearText(it) },
            (metadata as? MediaMetadata.Movie)?.runtimeMinutes?.let { durationText(it) } ?: started?.history?.let { durationText(it.durationMs) },
            genre,
            quality
        )
        is LibraryTitle.Show -> if (started?.season != null && started.episode != null) {
            listOfNotNull(
                stringResource(R.string.season_episode, started.season, started.episode),
                durationText(started.history.durationMs),
                genre
            )
        } else {
            listOfNotNull(metadata?.releaseYear?.let { yearText(it) }, seasonsText(title.seasons.size), genre)
        }
    }
}

/** Ce qu'on dit d'un titre quand il n'y a qu'une ligne : « 2024, 1 h 52 » ou « 2 saisons », puis son poids. */
@Composable
internal fun shortInfos(title: LibraryTitle, metadata: MediaMetadata?, withSize: Boolean): String {
    val infos = when (title) {
        is LibraryTitle.Movie -> listOfNotNull(
            metadata?.releaseYear?.let { yearText(it) },
            (metadata as? MediaMetadata.Movie)?.runtimeMinutes?.let { durationText(it) }
        )
        is LibraryTitle.Show -> listOfNotNull(seasonsText(title.seasons.size))
    }
    return commaSeparated(infos + listOfNotNull(sizeText(title.bytes).takeIf { withSize || infos.isEmpty() }))
}

/** Null quand les noms de fichiers ne disent pas de quelles saisons il s'agit. */
@Composable
private fun seasonsText(count: Int): String? = if (count == 0) null else pluralStringResource(R.plurals.seasons, count, count)

/** « Il reste 38 min », précédé de l'épisode pour une série. */
@Composable
internal fun timeLeftText(started: StartedTitle): String {
    val left = durationText(started.history.remainingMs)
    return if (started.season != null && started.episode != null) {
        stringResource(R.string.episode_time_left, started.season, started.episode, left)
    } else {
        stringResource(R.string.time_left, left)
    }
}

/** Ce que fait OK sur une vidéo dont on connaît l'historique : « Reprendre à 1:14:20 », « Revoir » ou « Lire ». */
@Composable
internal fun playText(history: WatchHistory?): String = when {
    history == null -> stringResource(R.string.play)
    history.isInProgress -> stringResource(R.string.resume_at, positionText(history.positionMs))
    history.isFinished -> stringResource(R.string.play_again)
    else -> stringResource(R.string.play)
}

/** « Arrive, 64 % » : Real-Debrid n'a pas fini de télécharger. */
@Composable
internal fun arrivingText(progressPercent: Int): String =
    stringResource(R.string.arriving, NumberFormat.getPercentInstance(appLocale()).format(progressPercent / 100.0))

/** « 8,4 Go ». Le `Formatter` d'Android écrirait le nombre dans la langue du téléviseur, pas dans celle de l'app. */
@Composable
internal fun sizeText(bytes: Long): String {
    val (value, unit) = if (bytes < GIGABYTE) bytes / MEGABYTE to MeasureUnit.MEGABYTE else bytes / GIGABYTE to MeasureUnit.GIGABYTE
    val number = NumberFormat.getInstance(appLocale()).apply { maximumFractionDigits = if (value < 10) 1 else 0 }
    return MeasureFormat.getInstance(appLocale(), MeasureFormat.FormatWidth.SHORT, number).formatMeasures(Measure(value, unit))
}

@Composable
internal fun durationText(ms: Long): String = durationText(minutes = ((ms + MINUTE_MS / 2) / MINUTE_MS).toInt().coerceAtLeast(1))

/** « 52 min » ou « 1 h 52 ». */
@Composable
internal fun durationText(minutes: Int): String =
    if (minutes < 60) stringResource(R.string.duration_minutes, minutes)
    else stringResource(R.string.duration_hours, minutes / 60, "%02d".format(appLocale(), minutes % 60))

/** Position dans une vidéo : « 30:12 » ou « 1:14:20 ». */
@Composable
internal fun positionText(ms: Long): String = positionText(ms, appLocale())

internal fun positionText(ms: Long, locale: Locale): String {
    val seconds = ms / 1000
    val (h, m, s) = Triple(seconds / 3600, seconds % 3600 / 60, seconds % 60)
    return if (h > 0) "%d:%02d:%02d".format(locale, h, m, s) else "%d:%02d".format(locale, m, s)
}

/** Une année ne prend pas de séparateur de milliers, mais bien les chiffres de la langue. */
@Composable
internal fun yearText(year: Int): String = "%d".format(appLocale(), year)

/** « 7,8 sur 10 » ; null quand personne n'a encore voté. */
@Composable
internal fun ratingText(rating: Double?): String? =
    if (rating == null || rating <= 0.0) null else stringResource(R.string.rating, "%.1f".format(appLocale(), rating), 10)
