package be.streaming.realstream.core.data.tv

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.TvContractCompat.WatchNextPrograms
import androidx.tvprovider.media.tv.WatchNextProgram
import be.streaming.realstream.core.domain.library.nameOf
import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.model.WatchHistory
import be.streaming.realstream.core.domain.repository.MetadataRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "WatchNextManager"

/**
 * Ligne « Continuer à regarder » (Watch Next) de l'accueil Android TV : une carte par vidéo commencée, retirée quand elle
 * est terminée ou oubliée. Sans accueil compatible (Android 7, certains téléviseurs, un téléphone), il ne se passe rien.
 */
@Singleton
class WatchNextManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val metadata: MetadataRepository
) {

    private val resolver get() = context.contentResolver
    private val hasTvHome =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

    private class Card(val uri: Uri, val visible: Boolean)

    /** Crée la carte de [history], ou y met la position à jour. */
    suspend fun upsert(history: WatchHistory) = onTvHome {
        val card = cards()[history.fileLink]
        when {
            card?.visible == true -> resolver.update(card.uri, position(history), null, null)
            card != null || history.isInProgress -> {
                // Carte retirée de la ligne par l'utilisateur, qui a ensuite repris la vidéo : Android en demande une nouvelle.
                card?.let { resolver.delete(it.uri, null, null) }
                resolver.insert(WatchNextPrograms.CONTENT_URI, newCard(history).toContentValues())
            }
        }
    }

    /** Retire les cartes de [fileLinks] ; la plupart des vidéos n'en ont pas. */
    suspend fun remove(fileLinks: Set<String>) = onTvHome {
        cards().filterKeys { it in fileLinks }.values.forEach { resolver.delete(it.uri, null, null) }
    }

    /** Retire toutes les cartes de l'app ; le système ne laisse pas toucher à celles des autres. */
    suspend fun clear() = onTvHome { resolver.delete(WatchNextPrograms.CONTENT_URI, null, null) }

    /** La ligne est un plus : son échec ne doit pas empêcher d'enregistrer la position de lecture. */
    private suspend fun onTvHome(change: suspend () -> Unit) {
        if (!hasTvHome) return
        withContext(Dispatchers.IO) {
            try {
                change()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Ligne « Continuer à regarder » non mise à jour", e)
            }
        }
    }

    /**
     * Toutes les cartes de l'app, par lien. Le système refuse toute condition dans la requête d'une app (SecurityException), mais
     * ne lui rend que ses propres cartes.
     */
    private fun cards(): Map<String, Card> {
        val columns = arrayOf(
            WatchNextPrograms._ID, WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID, WatchNextPrograms.COLUMN_BROWSABLE
        )
        return resolver.query(WatchNextPrograms.CONTENT_URI, columns, null, null, null)?.use { cursor ->
            buildMap {
                while (cursor.moveToNext()) {
                    val link = cursor.getString(1) ?: continue
                    getOrPut(link) { Card(TvContractCompat.buildWatchNextProgramUri(cursor.getLong(0)), visible = cursor.getInt(2) != 0) }
                }
            }
        }.orEmpty()
    }

    private fun position(history: WatchHistory) = ContentValues().apply {
        put(WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS, history.positionMs.toCardMillis())
        put(WatchNextPrograms.COLUMN_DURATION_MILLIS, history.durationMs.toCardMillis())
        put(WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS, history.watchedAt)
    }

    /**
     * Carte complète, avec le titre et l'image de TMDB s'ils sont connus.
     *
     * `RestrictedApi` : les setters de `WatchNextProgram.Builder` sont hérités de `BasePreviewProgram.Builder`,
     * annoté `@RestrictTo(LIBRARY_GROUP)` dans androidx.tvprovider 1.1.0 ; c'est l'API publique documentée
     * par Google pour la ligne « Watch Next » (faux positif connu de lint).
     */
    @SuppressLint("RestrictedApi")
    private suspend fun newCard(history: WatchHistory): WatchNextProgram {
        val media = metadata.resolveMetadata(history.filename).getOrNull()
        val portrait = media?.posterUrl.takeIf { media?.backdropUrl == null }
        val wide = media?.backdropUrl ?: "android.resource://${context.packageName}/${context.applicationInfo.banner}"
        return WatchNextProgram.Builder()
            .setWatchNextType(WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
            .setLastEngagementTimeUtcMillis(history.watchedAt)
            .setLastPlaybackPositionMillis(history.positionMs.toCardMillis())
            .setDurationMillis(history.durationMs.toCardMillis())
            .setInternalProviderId(history.fileLink)
            .setTitle(media?.title ?: nameOf(history.filename))
            .setDescription(media?.overview)
            .setPosterArtUri(Uri.parse(portrait ?: wide))
            .setPosterArtAspectRatio(if (portrait != null) WatchNextPrograms.ASPECT_RATIO_2_3 else WatchNextPrograms.ASPECT_RATIO_16_9)
            .setType(if (media is MediaMetadata.TvShow) WatchNextPrograms.TYPE_TV_EPISODE else WatchNextPrograms.TYPE_MOVIE)
            .apply {
                if (media is MediaMetadata.TvShow) {
                    media.seasonNumber?.let { setSeasonNumber(it) }
                    media.episodeNumber?.let { setEpisodeNumber(it) }
                    media.episodeTitle?.let { setEpisodeTitle(it) }
                }
                playIntent(history.fileLink)?.let { setIntent(it) }
            }
            .build()
    }

    /**
     * Ouvre l'app sur la vidéo. `getLaunchIntentForPackage` ne trouve rien : l'app n'est déclarée que pour l'accueil TV.
     * Le lien suffit, MainActivity retrouve le reste dans l'historique.
     */
    private fun playIntent(fileLink: String): Intent? =
        context.packageManager.getLeanbackLaunchIntentForPackage(context.packageName)?.putExtra(EXTRA_PLAY_LINK, fileLink)

    private fun Long.toCardMillis(): Int = coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    companion object {
        /** Lien de la vidéo à ouvrir, dans l'intent d'une carte. */
        const val EXTRA_PLAY_LINK = "extra_play_link"
    }
}
