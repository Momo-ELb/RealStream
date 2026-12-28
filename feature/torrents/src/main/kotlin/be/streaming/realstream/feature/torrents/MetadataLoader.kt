package be.streaming.realstream.feature.torrents

import be.streaming.realstream.core.domain.model.MediaMetadata
import be.streaming.realstream.core.domain.repository.MetadataRepository
import be.streaming.realstream.core.domain.repository.PlayerPreferenceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** TMDB en accepte bien plus, mais les affiches à l'écran attendraient derrière. */
private const val PARALLEL_REQUESTS = 4

/**
 * Fiches TMDB des titres affichés, demandées une seule fois chacune. À n'appeler que du fil principal.
 *
 * @param scope celui du ViewModel. Changer la langue de l'app recrée l'activité, pas les ViewModels : ce qui a déjà été
 *   demandé l'est à nouveau, dans la nouvelle langue.
 */
internal class MetadataLoader(
    private val scope: CoroutineScope,
    private val repository: MetadataRepository,
    preferences: PlayerPreferenceRepository
) {
    private val _found = MutableStateFlow<Map<String, MediaMetadata>>(emptyMap())

    /** Par nom de fichier ; un titre que TMDB ne connaît pas n'y est pas. */
    val found: StateFlow<Map<String, MediaMetadata>> = _found.asStateFlow()

    private val asked = mutableSetOf<String>()
    private val requests = mutableMapOf<String, Job>()

    /** Change avec la langue : une réponse attendue depuis l'ancienne n'est plus la bonne. */
    private var generation = 0

    init {
        scope.launch {
            preferences.getLanguage().distinctUntilChanged().drop(1).collect {
                val filenames = asked.toList()
                generation++
                asked.clear()
                _found.value = emptyMap()
                filenames.forEach(::request)
            }
        }
    }

    fun request(filename: String) {
        if (!asked.add(filename)) return
        val current = generation
        requests[filename] = scope.launch {
            val result = repository.resolveMetadata(filename)
            if (current != generation) return@launch
            result.fold(
                onSuccess = { metadata -> if (metadata != null) _found.update { it + (filename to metadata) } },
                onFailure = { asked -= filename } // TMDB injoignable : redemandé au prochain affichage du titre
            )
        }
    }

    /** Demande toutes ces fiches, quelques-unes à la fois, et attend les réponses. */
    suspend fun requestAll(filenames: List<String>) {
        val gate = Semaphore(PARALLEL_REQUESTS)
        coroutineScope {
            for (filename in filenames) launch {
                gate.withPermit {
                    request(filename)
                    requests[filename]?.join()
                }
            }
        }
    }
}
