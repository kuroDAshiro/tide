# Tide music player

An offline music player you install on your phone or computer. Your songs stay on your device; nothing is uploaded.

## Install on your phone

1. Open the app's web address on your phone (once, with internet).
2. **Android (Chrome):** tap ⋮ → **Install app** (or use the **Install app** button in Tide).
   **iPhone/iPad (Safari):** tap **Share** → **Add to Home Screen** → **Add**.
3. Open Tide from its home-screen icon. It works with no internet from then on.

## Add music

Tap **Add music files** (or **Add a folder**) and pick songs from your phone. MP3, M4A, AAC, WAV, OGG and (on most phones) FLAC work.

## Sleep timer

Tap the moon button (in the player bar on a computer, or at the top of the full-screen player on a phone). Pick a time or **End of this song**. The music fades out over the last 15 seconds, then stops.

## Equalizer

Tap the sliders button (next to the moon) or go to **Library → Equalizer**. Pick a preset such as Bass boost, Vocal or Late night, or drag the six sliders to make your own. Your setting is remembered. On iPhone/iPad, music may pause when the screen locks while the equalizer is on; turn it off if that happens.

## Lyrics

Tap the microphone button (or **Lyrics** in the full-screen player). Lyrics come from three places, all on your device:

- Lyrics saved inside MP3 files show up automatically.
- `.lrc` files with the same name as the song (for example `Artist - Song.mp3` + `Artist - Song.lrc`) are picked up when you add them, and highlight in time with the music. Tap any line to jump to it.
- **Automatically online:** when a song has no lyrics, Tide looks them up on [LRCLIB](https://lrclib.net) (a free lyrics library) using the song's title and artist, and saves them so they work offline. Turn this off, or fetch lyrics for every song at once, in **Library → Lyrics**.
- **Add lyrics** lets you paste words in yourself, plain or in `.lrc` format.

## Light and dark mode

Tap the half-circle button at the top of any screen, or go to **Library → Appearance**, and pick **System** (follows your phone), **Light** or **Dark**.

## Android app (APK)

Download **[tide.apk](download/tide.apk)** on your Android phone (Android 7.0 or newer) and open it. Android will ask you to allow installing apps from your browser or Files app: allow it once, then tap **Install**.

The Android app adds a music notification with lock-screen and headphone controls, keeps playing in the background, and can add a whole folder at once. Its library is separate from the web version's.

To build it yourself, see `android/build.sh`. Updates must be signed with the same keystore as the installed app.

## Files

- `index.html`: the whole app
- `manifest.webmanifest`, `icons/`: app name and home-screen icon
- `sw.js`: keeps the app available offline
