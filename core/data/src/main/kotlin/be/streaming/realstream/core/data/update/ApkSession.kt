package be.streaming.realstream.core.data.update

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import be.streaming.realstream.core.domain.model.UpdateFailure
import be.streaming.realstream.core.domain.model.UpdateStep
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.io.Closeable
import java.io.IOException

private const val TAG = "ApkSession"
private const val NO_STATUS = Int.MIN_VALUE

/** Avancement d'une session : 0,8 quand Android a reçu l'APK, 0,9 dès qu'il l'installe. */
private const val INSTALLING = 0.85f

/** L'appareil n'a pas la place de recevoir l'APK. */
internal class NoSpaceException(cause: IOException) : IOException(cause)

internal inline fun <T> takingSpace(write: () -> T): T = try {
    write()
} catch (e: IOException) {
    throw NoSpaceException(e)
}

/** Un APK qu'on remet à Android ; fermer avant la fin l'abandonne. */
class ApkSession internal constructor(
    private val context: Context,
    private val id: Int,
    private val session: PackageInstaller.Session,
    size: Long
) : Closeable {

    private val apk = session.openWrite("realstream.apk", 0, size)

    fun write(bytes: ByteArray, count: Int) = takingSpace { apk.write(bytes, 0, count) }

    /** Fait installer ce qui a été écrit, et dit ce qu'Android en fait. */
    fun install(): Flow<UpdateStep> {
        takingSpace {
            session.fsync(apk)
            apk.close()
        }
        return callbackFlow {
            val results = object : BroadcastReceiver() {
                override fun onReceive(receiverContext: Context, result: Intent) {
                    val step = stepOf(result) ?: return
                    trySend(step)
                    if (step is UpdateStep.Failed || step is UpdateStep.Declined) channel.close()
                }
            }
            // Android ne dit pas qu'on a répondu oui à sa question : ça se voit à l'avancement
            val progress = ProgressCallback { if (it > INSTALLING) trySend(UpdateStep.Installing) }
            val installer = context.packageManager.packageInstaller
            val action = "${context.packageName}.UPDATE_RESULT"
            ContextCompat.registerReceiver(context, results, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
            installer.registerSessionCallback(progress, Handler(Looper.getMainLooper()))
            runCatching { session.commit(resultsTo(action)) }.onFailure { channel.close(it) }
            awaitClose {
                installer.unregisterSessionCallback(progress)
                context.unregisterReceiver(results)
            }
        }
    }

    /** Android complète cet intent avec le résultat : il doit pouvoir le modifier. */
    private fun resultsTo(action: String): IntentSender {
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val result = Intent(action).setPackage(context.packageName)
        return PendingIntent.getBroadcast(context, id, result, PendingIntent.FLAG_UPDATE_CURRENT or mutable).intentSender
    }

    private fun stepOf(result: Intent): UpdateStep? {
        val status = result.getIntExtra(PackageInstaller.EXTRA_STATUS, NO_STATUS)
        Log.i(TAG, "Installation $id : $status ${result.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()}")
        return when (status) {
            NO_STATUS -> null
            PackageInstaller.STATUS_PENDING_USER_ACTION -> IntentCompat.getParcelableExtra(result, Intent.EXTRA_INTENT, Intent::class.java)?.let(::question)
            PackageInstaller.STATUS_SUCCESS -> UpdateStep.Installing
            PackageInstaller.STATUS_FAILURE_ABORTED -> UpdateStep.Declined
            PackageInstaller.STATUS_FAILURE_STORAGE -> UpdateStep.Failed(UpdateFailure.NO_SPACE)
            else -> UpdateStep.Failed(UpdateFailure.REJECTED)
        }
    }

    private fun question(screen: Intent) = UpdateStep.Confirming {
        try {
            context.startActivity(screen.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Android n'a pas d'écran pour confirmer", e)
        }
    }

    override fun close() {
        // Refusé si Android a déjà fini, ou s'il installe
        runCatching { session.abandon() }
        runCatching { apk.close() }
        session.close()
    }

    private inner class ProgressCallback(private val onProgress: (Float) -> Unit) : PackageInstaller.SessionCallback() {
        override fun onProgressChanged(sessionId: Int, progress: Float) {
            if (sessionId == id) onProgress(progress)
        }

        override fun onCreated(sessionId: Int) = Unit
        override fun onBadgingChanged(sessionId: Int) = Unit
        override fun onActiveChanged(sessionId: Int, active: Boolean) = Unit
        override fun onFinished(sessionId: Int, success: Boolean) = Unit
    }
}
