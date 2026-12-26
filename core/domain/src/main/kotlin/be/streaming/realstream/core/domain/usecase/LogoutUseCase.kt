package be.streaming.realstream.core.domain.usecase

import be.streaming.realstream.core.domain.repository.AuthRepository
import be.streaming.realstream.core.domain.repository.TorrentRepository
import be.streaming.realstream.core.domain.repository.WatchHistoryRepository

/**
 * Déconnexion : le jeton est effacé, et ce qui montrerait le compte quitte l'appareil (sa liste, ses cartes sur l'accueil
 * du téléviseur). L'historique et les favoris restent, pour les retrouver en se reconnectant ; sans leurs vidéos, un autre
 * compte ne les voit pas.
 */
class LogoutUseCase(
    private val auth: AuthRepository,
    private val torrents: TorrentRepository,
    private val history: WatchHistoryRepository
) {
    suspend operator fun invoke() {
        auth.logout()
        torrents.forget()
        history.leaveTvHome()
    }
}
