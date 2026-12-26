package be.streaming.realstream.core.data.update

import android.content.Context
import android.content.pm.PackageInstaller.SessionParams
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Met l'app à jour avec le programme d'installation d'Android. */
class ApkInstaller @Inject constructor(@ApplicationContext private val context: Context) {

    val installedVersion: Long
        get() = PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))

    /** Avant Android 8, l'autorisation vaut pour tout l'appareil, et Android la demande lui-même. */
    fun isAllowed(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Réserve la place d'un APK de [size] octets. */
    fun open(size: Long): ApkSession {
        val installer = context.packageManager.packageInstaller
        // Ce qu'une mise à jour interrompue a laissé prend la place d'un APK
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = SessionParams(SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(size)
            // Dès Android 12, une app déjà autorisée se met à jour sans qu'on doive confirmer
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRequireUserAction(SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        return takingSpace {
            val id = installer.createSession(params)
            ApkSession(context, id, installer.openSession(id), size)
        }
    }
}
