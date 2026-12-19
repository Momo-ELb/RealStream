package be.streaming.realstream.core.data.tv

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram
import be.streaming.realstream.core.domain.model.WatchHistory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages the Android TV "Watch Next" row integration.
 *
 * Writes or updates a [WatchNextProgram] entry in the system TV provider whenever
 * watch-history is saved, and removes it when the entry is deleted (e.g. video finished).
 *
 * Gracefully no-ops on non-TV / pre-O devices via an API-level guard and [runCatching].
 */
@Singleton
class WatchNextManager @Inject constructor(
    @ApplicationContext private val context: Context
) {

    /**
     * Inserts or updates a Watch Next entry for [history].
     * Matches on [WatchHistory.fileLink] used as the internal provider ID.
     */
    suspend fun upsert(history: WatchHistory) = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return@withContext
        runCatching {
            val existingId = findExistingId(history.fileLink)
            val values = buildProgram(history).toContentValues()
            if (existingId != null) {
                context.contentResolver.update(
                    TvContractCompat.buildWatchNextProgramUri(existingId),
                    values, null, null
                )
            } else {
                context.contentResolver.insert(
                    TvContractCompat.WatchNextPrograms.CONTENT_URI,
                    values
                )
            }
        }
    }

    /**
     * Removes the Watch Next entry whose internal provider ID matches [fileLink].
     * Safe to call when no entry exists.
     */
    suspend fun remove(fileLink: String) = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return@withContext
        runCatching {
            val id = findExistingId(fileLink) ?: return@runCatching
            context.contentResolver.delete(
                TvContractCompat.buildWatchNextProgramUri(id),
                null, null
            )
        }
    }

    /** Returns the row ID of an existing Watch Next entry for [fileLink], or null. */
    private fun findExistingId(fileLink: String): Long? {
        val cursor = context.contentResolver.query(
            TvContractCompat.WatchNextPrograms.CONTENT_URI,
            arrayOf(TvContractCompat.WatchNextPrograms._ID),
            "${TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID} = ?",
            arrayOf(fileLink),
            null
        ) ?: return null
        return cursor.use { if (it.moveToFirst()) it.getLong(0) else null }
    }

    /**
     * Builds a [WatchNextProgram] from [WatchHistory] fields.
     *
     * `RestrictedApi` : les setters de `WatchNextProgram.Builder` sont hérités de `BasePreviewProgram.Builder`,
     * annoté `@RestrictTo(LIBRARY_GROUP)` dans androidx.tvprovider 1.1.0 ; c'est l'API publique documentée
     * par Google pour la ligne « Watch Next » (faux positif connu de lint).
     */
    @SuppressLint("RestrictedApi")
    private fun buildProgram(history: WatchHistory): WatchNextProgram {
        val launchIntent = context.packageManager
            .getLaunchIntentForPackage(context.packageName)
            ?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(EXTRA_PLAY_LINK, history.fileLink)
                putExtra(EXTRA_PLAY_TITLE, history.filename)
            }
        return WatchNextProgram.Builder()
            .setTitle(history.filename.substringBeforeLast("."))
            .setInternalProviderId(history.fileLink)
            .setWatchNextType(TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
            .setLastEngagementTimeUtcMillis(history.watchedAt)
            .setLastPlaybackPositionMillis(history.positionMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            .setDurationMillis(history.durationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            .apply { launchIntent?.let { setIntent(it) } }
            .build()
    }

    companion object {
        const val EXTRA_PLAY_LINK  = "extra_play_link"
        const val EXTRA_PLAY_TITLE = "extra_play_title"
    }
}
