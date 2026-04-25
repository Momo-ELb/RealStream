# ADR-003 — Authentification OAuth2 Device Flow Real-Debrid

**Statut** : Accepté | **Auteur** : Marcus Weber | **Date** : 2026-04-25

---

## Contexte

Les Android TV n'ont pas de clavier physique. Le flow OAuth2 classique (redirect URI) est impraticable. Real-Debrid supporte le **Device Authorization Grant** (RFC 8628), parfait pour les appareils sans écran de saisie.

## Flow complet

```
┌─────────────────────────────────────────────────────────┐
│ 1. App → POST /oauth/v2/device/code                      │
│    Body: client_id=X&new_credentials=yes                 │
│    Response: { device_code, user_code, verification_url, │
│               expires_in, interval }                     │
├─────────────────────────────────────────────────────────┤
│ 2. TV affiche :                                          │
│    "Allez sur real-debrid.com/device"                    │
│    "Code : ABCD-1234"  +  QR code                        │
│    Timer countdown (expires_in secondes)                 │
├─────────────────────────────────────────────────────────┤
│ 3. App → polling POST /oauth/v2/token toutes les         │
│    `interval` secondes avec device_code                  │
│    → 403 "authorization_pending" : continuer             │
│    → 403 "slow_down" : augmenter interval de 5s          │
│    → 200 : { access_token, refresh_token, expires_in }   │
├─────────────────────────────────────────────────────────┤
│ 4. Stocker dans EncryptedSharedPreferences :             │
│    - access_token                                        │
│    - refresh_token                                       │
│    - token_expiry (System.currentTimeMillis + expires_in)│
├─────────────────────────────────────────────────────────┤
│ 5. À chaque requête : AuthInterceptor vérifie            │
│    token_expiry → si expiré, refresh silencieux          │
│    → POST /oauth/v2/token avec refresh_token             │
└─────────────────────────────────────────────────────────┘
```

## Sécurité

- **AndroidKeyStore** via `EncryptedSharedPreferences` : les tokens ne sont jamais en clair sur disque
- **Pas de client_secret** exposé (Device Flow ne requiert pas de secret)
- **Refresh automatique** : l'utilisateur ne voit jamais d'erreur 401 sauf si le refresh_token est révoqué

## UiState du flow d'auth

```kotlin
sealed class AuthUiState {
    object Idle : AuthUiState()
    object Loading : AuthUiState()
    data class ShowCode(
        val userCode: String,
        val verificationUrl: String,
        val expiresIn: Int,
        val qrCodeBitmap: Bitmap?
    ) : AuthUiState()
    object Polling : AuthUiState()
    object Authenticated : AuthUiState()
    data class Error(val message: String) : AuthUiState()
}
```

## Gestion des erreurs

| Erreur | Action |
|---|---|
| Code expiré (timeout) | Relancer le flow depuis le début |
| `slow_down` | Augmenter l'intervalle de polling +5s |
| 401 en cours de navigation | Refresh silencieux, retry la requête |
| Refresh token révoqué | Déconnexion + retour écran Auth |
