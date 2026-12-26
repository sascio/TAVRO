# Privacy Policy for TAVRO

**Last updated:** December 23, 2026

**TAVRO** is an open-source, client-side Android application designed for media discovery, personal watchlist management, and viewing history tracking. We value your privacy and are committed to transparency.

---

## 1. Information Collection & Storage
* **No advertising analytics:** TAVRO does not sell user data. When you choose a TAVRO cloud account, the TAVRO Supabase project processes account details and the data needed for your library synchronization. Automatic crash upload is disabled in this build.
* **On-device and optional cloud storage:** Guest mode stores data on-device. Signed-in cloud sync may store your email/account identity, profile names and avatars, watchlist, viewing progress, playlists, add-on/repository URLs, settings and gift entitlements. Passwords are handled by the auth provider, not stored as plaintext in TAVRO. Media files are not stored in the sync database. Public metadata services receive title queries and connection metadata needed to resolve results.
* **Open Source Transparency:** The entire source code of TAVRO is publicly available on [GitHub](https://github.com/sascio/TAVRO).

* **Optional trailer previews:** If you enable automatic trailer previews, the official embedded video player (YouTube) may receive basic device, connection and playback information under its own privacy policy. Both settings are off by default, and preview playback may consume mobile data.

---

## 2. Third-Party Integrations & Authentication
TAVRO allows users to optionally connect third-party tracking services to synchronize their media watchlists and scrobbles:

### A. Trakt.tv Integration
* **Authentication:** When you connect your Trakt.tv account, TAVRO authenticates via OAuth 2.0 with PKCE (Proof Key for Code Exchange).
* **Credentials Security:** Your Trakt OAuth tokens are stored locally on your device in secure app preferences. We never have access to your Trakt account password or credentials.
* **Data Transmission:** Playback scrobbles and watchlist sync requests are made directly from your device to Trakt's official API endpoints (`https://api.trakt.tv`).
* **Disclaimer:** *TAVRO uses Trakt but is not endorsed or certified by Trakt.*

### B. Simkl Integration
* **Authentication:** Connects directly via Simkl's official OAuth 2.0 PKCE flow.
* **Data Transmission:** Synchronizes watch status directly between your device and Simkl's servers.

---

## 3. Revoking Access
You can disconnect third-party integrations at any time:
1. **Inside the App:** Navigate to **Settings > Integrations** and tap **Disconnect**. This instantly deletes your stored access tokens from the device.
2. **From the Service:** You can revoke TAVRO's access directly from your [Trakt Connected Apps](https://trakt.tv/oauth/authorized_applications) page.

---

## 4. Contact & Inquiries
If you have questions or feedback regarding this privacy policy, please open an issue on our [GitHub Issues](https://github.com/sascio/TAVRO/issues) page.
