package be.streaming.realstream.feature.torrents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * Le fil principal des ViewModels, remplacé par l'horloge virtuelle du test.
 *
 * La bibliothèque se range sur un autre fil : à la fin du test, on arrête ce qui y tourne encore et on l'attend. Sinon, son
 * résultat chercherait un fil principal qui n'existe plus, et c'est le test suivant qui échouerait.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(private val dispatcher: TestDispatcher = UnconfinedTestDispatcher()) : TestWatcher() {

    private val viewModels = mutableListOf<ViewModel>()

    /** [viewModel] s'arrêtera avec le test. */
    fun <T : ViewModel> owns(viewModel: T): T = viewModel.also { viewModels += it }

    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)

    override fun finished(description: Description) {
        runBlocking { viewModels.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } }
        Dispatchers.resetMain()
    }
}
