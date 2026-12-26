package be.streaming.realstream.core.domain.repository

import be.streaming.realstream.core.domain.model.AppUpdate
import be.streaming.realstream.core.domain.model.UpdateStep
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Les versions suivantes de RealStream. */
interface UpdateRepository {

    /** Faux pour une version de debug : elle n'a pas la signature des releases, et Android refuserait de l'y remplacer. */
    val isSupported: Boolean

    /** Version à proposer ; null tant qu'on n'en connaît pas. */
    val available: StateFlow<AppUpdate?>

    /** Vrai si l'utilisateur a autorisé RealStream à installer des applications. */
    fun canInstall(): Boolean

    /** Cherche une version plus récente, sauf si on vient de le faire ; [force] cherche quand même. */
    suspend fun check(force: Boolean = false): Result<AppUpdate?>

    /** Télécharge [update] et la fait installer. Cesser d'écouter abandonne. */
    fun install(update: AppUpdate): Flow<UpdateStep>
}
