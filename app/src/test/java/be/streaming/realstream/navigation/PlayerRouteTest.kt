package be.streaming.realstream.navigation

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Le lien et le titre d'une vidéo arrivent intacts au lecteur, quels que soient leurs caractères. */
@RunWith(RobolectricTestRunner::class)
class PlayerRouteTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `link, title and torrent id reach the player unchanged`() {
        lateinit var controller: NavHostController
        var received: Triple<String, String, String>? = null
        compose.setContent {
            controller = rememberNavController()
            NavHost(controller, startDestination = "start") {
                composable("start") {}
                composable(Screen.Player.route, Screen.Player.arguments) { entry ->
                    received = entry.playerArguments()
                }
            }
        }
        listOf(
            "Film.mkv", "100% Wolf (2020).mkv", "A+B & C=D?.mkv", "50%20off.mkv", "Où est / la #1.mkv", "فيلم Фильм 🎬.mkv", ""
        ).forEach { title ->
            val link = "https://real-debrid.com/d/ABC?x=1+2&y=$title"
            compose.runOnUiThread { controller.navigate(Screen.Player.createRoute(link, title, "T+1")) }
            compose.waitForIdle()
            assertEquals(Triple(link, title, "T+1"), received)
        }
    }
}
