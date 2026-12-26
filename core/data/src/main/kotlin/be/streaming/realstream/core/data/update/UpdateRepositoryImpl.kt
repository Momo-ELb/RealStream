package be.streaming.realstream.core.data.update

import android.os.SystemClock
import android.util.Log
import be.streaming.realstream.core.data.repository.bodyOrThrow
import be.streaming.realstream.core.domain.model.AppUpdate
import be.streaming.realstream.core.domain.model.UpdateFailure
import be.streaming.realstream.core.domain.model.UpdateStep
import be.streaming.realstream.core.domain.repository.UpdateRepository
import be.streaming.realstream.core.network.api.UpdateApiService
import be.streaming.realstream.core.network.di.UpdateSource
import be.streaming.realstream.core.network.dto.UpdateDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "UpdateRepository"
private const val HTTP_NOT_FOUND = 404
private const val BUFFER_BYTES = 64 * 1024

/** Durée pendant laquelle on ne redemande rien à GitHub. */
private const val CHECK_INTERVAL_MS = 60 * 60 * 1000L

/** Le nom de la version fait partie de l'adresse de l'APK. */
private val VERSION_NAME = Regex("""\d+(\.\d+)+""")
private val SHA_256 = Regex("[0-9a-f]{64}")

/** Mises à jour prises dans les releases GitHub. Android vérifie lui-même que l'APK a la même signature que l'app. */
@Singleton
class UpdateRepositoryImpl @Inject constructor(
    private val source: UpdateSource,
    private val installer: ApkInstaller
) : UpdateRepository {

    override val isSupported: Boolean get() = source.api != null

    private val _available = MutableStateFlow<AppUpdate?>(null)
    override val available = _available.asStateFlow()

    private val checking = Mutex()
    private var checkedAt: Long? = null

    override fun canInstall(): Boolean = installer.isAllowed()

    override suspend fun check(force: Boolean): Result<AppUpdate?> = checking.withLock {
        val api = source.api ?: return@withLock Result.success(null)
        val now = SystemClock.elapsedRealtime()
        if (!force && checkedAt.let { it != null && now - it < CHECK_INTERVAL_MS }) return@withLock Result.success(available.value)
        runCatching { latest(api)?.takeIf { it.versionCode > installer.installedVersion } }.onSuccess {
            checkedAt = now
            _available.value = it
        }.onFailure { Log.w(TAG, "Recherche de mise à jour impossible", it) }
    }

    private suspend fun latest(api: UpdateApiService): AppUpdate? {
        val response = api.getLatest()
        return if (response.code() == HTTP_NOT_FOUND) null else response.bodyOrThrow().toUpdate()
    }

    override fun install(update: AppUpdate): Flow<UpdateStep> = flow {
        val api = checkNotNull(source.api) { "Cette version ne se met pas à jour" }
        emit(UpdateStep.Downloading(received = 0))
        installer.open(update.size).use { session ->
            download(api, update, session)
            emit(UpdateStep.Installing)
            emitAll(session.install())
        }
    }.catch { e ->
        Log.w(TAG, "Mise à jour ${update.versionName} impossible", e)
        emit(UpdateStep.Failed(failureOf(e)))
    }.flowOn(Dispatchers.IO)

    /** Écrit l'APK dans [session] à mesure qu'il arrive, puis vérifie que c'est bien celui de [update]. */
    private suspend fun FlowCollector<UpdateStep>.download(api: UpdateApiService, update: AppUpdate, session: ApkSession) {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_BYTES)
        var received = 0L
        var told = 0L
        api.getApk(update.versionName).bodyOrThrow().byteStream().use { apk ->
            while (true) {
                val count = apk.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
                session.write(buffer, count)
                received += count
                if (received - told >= update.size / 100) {
                    emit(UpdateStep.Downloading(received))
                    told = received
                }
            }
        }
        if (digest.digest().toHexString() != update.sha256) throw IOException("L'APK reçu n'est pas celui annoncé")
    }
}

private fun failureOf(e: Throwable): UpdateFailure = when (e) {
    is NoSpaceException -> UpdateFailure.NO_SPACE
    is IOException -> UpdateFailure.DOWNLOAD
    else -> UpdateFailure.REJECTED // SecurityException : un contrôle parental ou une entreprise interdit d'installer
}

/** @throws IllegalArgumentException si `update.json` est incomplet, ou mène ailleurs qu'à un APK de RealStream */
private fun UpdateDto.toUpdate(): AppUpdate {
    val update = AppUpdate(versionCode ?: 0, versionName.orEmpty(), size ?: 0, sha256.orEmpty(), news.orEmpty())
    require(update.size > 0 && VERSION_NAME.matches(update.versionName) && SHA_256.matches(update.sha256)) { "update.json illisible : $this" }
    return update
}
