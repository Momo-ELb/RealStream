# RealStream — Play Store Listing

---

## TITLE AND DESCRIPTIONS

In `store/metadata/<locale>/`: `fr-FR`, `en-US`, `nl-NL`, `es-ES`. Limits: title 30 characters, short description 80, full
description 4000.

---

## CONTENT RATING

- Target audience: Adults (18+)
- Content rating category: Everyone (no mature content produced by the app itself)
- Note for review: This app requires a paid third-party subscription (Real-Debrid). It does not provide any content — it is a client interface to the user's own account.

---

## PRIVACY POLICY URL

> To be hosted publicly (GitHub Pages, etc.) before Play Store submission.

Key points to cover in the hosted privacy policy:
- No personal data collected
- No analytics or crash reporting SDKs
- Real-Debrid token stored locally via Android encrypted SharedPreferences
- Title and year read from file names are sent to TMDB to get posters, summaries and episode titles; TMDB also sees the IP address
- No third-party SDKs that collect data
- GDPR compliant (EU/Belgian users)

---

## CATEGORY

**Primary category:** Video Players & Editors
**Tags:** streaming, debrid, android tv, media player, real-debrid
