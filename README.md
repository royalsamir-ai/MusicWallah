# Music Wallah

Next-gen, ad-free, zero-server-cost (**₹0 backend**), offline-first Android Music & DJ Audio Studio built with **Kotlin + Jetpack Compose + Media3 ExoPlayer 1.11.1 + NewPipeExtractor v0.27.1 + Room SQLite**.

## Brand Identity & Design System
Designed around the official **Music Wallah** headphone bunny mascot with **zero-crop adaptive icons** (`66dp` / `72dp` safe-zone verified):
- **Cream Canvas:** `#FEF5EC`
- **Card Surface:** `#FFFBF6`
- **Blush Pill Surface:** `#FCE9EF`
- **Lavender Soft Surface:** `#F0EAF8`
- **Primary Ink & Outlines:** `#252A45`
- **Primary Accent (Pink):** `#ED9BB0` / `#D86B8B`
- **Secondary Accent (Lavender):** `#AA98CF` / `#7B66B0`
- **Highlight Accent (Butter):** `#FAE19A`

## All 8 Phases Included (31 Gradle Modules)
1. **Phase 1 — Core Engine & Sync:** Zero-friction Home launch, optional multi-account YouTube WebView cookie sync (Android Keystore AES-256-GCM), InnerTube client, NewPipeExtractor v0.27.1 + Piped failover, Media3 ExoPlayer (256kbps Opus/AAC + 1080p Music Video + Subtitles + Canvas backdrops + Comments + ReturnYouTubeDislike).
2. **Phase 2 — DJ Audio Engine & Studio:** Dual-player equal-power Crossfade & AutoMix, 10-band RBJ Biquad EQ + AutoEq (~8,850+ GitHub profiles + `.txt` import), 8D Spatial Audio (Haas micro-delay), Loudness Enhancer, Sleep Timer cosine fade-out, Slowed+Reverb / Nightcore / 432Hz / Karaoke Vocal Remover & Vocal Boost, Dual-Deck Live Mashup Engine, SponsorBlock auto-skip, privacy-safe RAM-only ambient dB noise-adaptive volume.
3. **Phase 3 — Lyrics & On-Device AI:** 8-source synced `.lrc` pipeline, word-timed karaoke glow with depth blur, 12-script Romanization, Gemini/MyMemory live translation, Lyric Card PNG share, on-device **9:16 MP4 Reel Exporter**, FFT constellation fingerprinter + Quick Settings Tile, Image-to-Vibe gallery playlists, `AiSList` AI-artist skip filter, TTS Ghost DJ.
4. **Phase 4 — Offline Vault & Power Tools:** Nightly `Room`-scored Daily Mix + `WorkManager` (`UNMETERED`) Wi-Fi auto-downloader, 4-thread parallel downloader with Range resume + 16GB/32GB LRU cap + ID3v2.3 `.m4a`/`.opus`/`.mp3` export, Hook/Chorus jumper + Ringtone Cutter, True Fisher-Yates Shuffle, Hidden Gems filter, Alternate Version Switcher.
5. **Phase 5 — P2P Social & Wrapped:** Serverless TCP Hotspot/LAN Listen Together rooms (6-digit code + QR URI + emojis), UDP Push-to-Talk Walkie-Talkie, Sound Capsules (`.json` + voice intro), Spotify/Apple Music public playlist importers, Last.fm/ListenBrainz/Discord helpers, local SQLite backup/restore, Wrapped 2026 & Thermal Receipt PNG.
6. **Phase 6 — Liquid Glass, Widgets & Auto:** 4 switchable Now Playing styles, beat-synced Spectrum Visualizer, Turntable & Insight home widgets, Floating Mini-Player Bubble, Android Auto browse roots & voice command parser, Smart Fade-In Music Alarm.
7. **Phase 7 — Silent Business (₹0 Backend):** Remote JSON live config ([backend/remote-config.example.json](backend/remote-config.example.json)), Smart Audio Gear affiliate cards inside Studio, remote Ghost DJ lines, viral badges, Study Wallah banner, anonymous UUID Google Sheets DAU webhook ([backend/google-apps-script-webhook.js](backend/google-apps-script-webhook.js)).
8. **Phase 8 — Remote ₹9 VIP Toggle:** `isVipGateEnabled = false` by default (100% free at launch). Ready-to-activate `upi://pay` intent + UTR webhook verification.

## How to Build the Installable APK (2 Options)

### Option A — Free Cloud Build via GitHub Actions (No PC needed!)
1. Push this `MusicWallah` folder to a GitHub repository.
2. Open the **Actions** tab → run **Build Music Wallah APK**.
3. Download **`MusicWallah-Debug-APK`** artifact (~5 min) and install on your phone!

### Option B — Android Studio
1. Open the `MusicWallah/` folder in Android Studio (AGP `9.0.1`, JDK `17`, `compileSdk 36`).
2. Sync Gradle and click **Run** or **Build → Build APK(s)**.

## License
GPL-3.0 (modeled after `maxrave-dev/SimpMusic` v2.8 architecture).
