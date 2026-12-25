package be.streaming.realstream.core.designsystem.text

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import be.streaming.realstream.core.designsystem.R
import be.streaming.realstream.core.domain.model.UserMessage
import java.util.Locale

/** Langue de l'app, choisie dans les réglages. `Locale.getDefault()` donnerait celle du téléviseur. */
@Composable
fun appLocale(): Locale = LocalConfiguration.current.locales[0]

/** Texte de ce message, dans la langue de l'app. */
@Composable
fun UserMessage.text(): String = stringResource(
    when (this) {
        UserMessage.OFFLINE -> R.string.message_offline
        UserMessage.TIMEOUT -> R.string.message_timeout
        UserMessage.SESSION_EXPIRED -> R.string.message_session_expired
        UserMessage.ACCESS_DENIED -> R.string.message_access_denied
        UserMessage.NOT_FOUND -> R.string.message_not_found
        UserMessage.TOO_MANY_REQUESTS -> R.string.message_too_many_requests
        UserMessage.SERVICE_UNAVAILABLE -> R.string.message_service_unavailable
        UserMessage.UNEXPECTED -> R.string.message_unexpected
        UserMessage.VIDEO_UNSUPPORTED -> R.string.message_video_unsupported
        UserMessage.VIDEO_OFFLINE -> R.string.message_video_offline
        UserMessage.VIDEO_UNREACHABLE -> R.string.message_video_unreachable
        UserMessage.PLAYBACK_FAILED -> R.string.message_playback_failed
    }
)
