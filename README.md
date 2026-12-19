<div align="center">

<br/>
<br/>

<img src="web/src-tauri/icons/icon.png" alt="Hello Music app icon" width="200" />

# Hello Music

### Aesthetic Music Player

<br/>

[![Latest release](https://img.shields.io/github/v/release/dinesh-netha/hello-music?style=for-the-badge&labelColor=0d1117)](https://github.com/dinesh-netha/hello-music/releases)
[![License](https://img.shields.io/github/license/dinesh-netha/hello-music?style=for-the-badge&labelColor=0d1117)](https://github.com/dinesh-netha/hello-music/blob/main/LICENSE)
[![Downloads](https://img.shields.io/github/downloads/dinesh-netha/hello-music/total?style=for-the-badge&labelColor=0d1117)](https://github.com/dinesh-netha/hello-music/releases)

<br/>

[**Download**](#download) · [**Features**](#features) · [**Contributing**](#contributing) · [**Credits**](#credits) · [**Disclaimer**](#disclaimer)

</div>

> [!IMPORTANT]
> Hello Music is not affiliated with, endorsed by, or connected to YouTube or Google in any way. Use it at your own discretion.

---

<div align="center">

<img src="Banner.png" alt="Hello Music banner" width="100%" />

<h1><a id="features"></a>Features</h1>

<table>
  <tr>
    <td width="50%" valign="top">

#### Playback
- **Search, browse and play** anything available on YouTube Music.
- **Hi-Res lossless audio** — FLAC/ALAC from a configured module source, with YouTube Music as fallback.
- **Gapless playback with true crossfade**, adjustable 0–12s.
- **Automix [Beta]** — DJ-style transitions with beat-matching and tempo-stretching.
- **Offline downloads** — save tracks with embedded metadata.
- **Local music library** integration.
- **Background playback** via a proper foreground media session.
- **Apple-like lyrics animation** — credit to [binimum/am-lyrics](https://github.com/binimum/am-lyrics).

#### Connectivity & Accounts
- **Sign in with your Google account** for personalized content.
- **Spotify integration** — connect your account to play your playlists and Liked Songs.
- **Discord Rich Presence** — in-app login, live track/artist/album and progress.
- **Scrobbling** to Last.fm and ListenBrainz.
- **Pluggable sources** — add, edit, test and health-check module sources.

    </td>
    <td width="50%" valign="top">

#### Experience
- **Animated album canvas** — WebGL2 motion artwork on the now-playing screen.
- **Word-synced lyrics** — word/syllable-level highlighting from multiple sources.
- **Lyrics providers** — credit to [lrc.red](https://lrc.red), [BiniLyrics](https://github.com/binimum), [BetterLyrics](https://github.com/better-lyrics/better-lyrics), [LyricsPlus](https://github.com/ibratabian17/YouLyPlus), [SimpMusic](https://github.com/maxrave-dev/SimpMusic), [Unison](https://unison.boidu.dev), [Megalobiz](https://www.megalobiz.com), [KuGou](https://www.kugou.com), [LRCLIB](https://lrclib.net) and [Genius](https://genius.com).
- **Dynamic, artwork-driven theming** — palette extracted from album art.
- **Liquid-glass UI & Dynamic Island** — translucent glass surfaces across Android, Web, and Windows Desktop.

#### Controls & Tweaks
- **Per-network audio quality** — separate quality ceilings for Wi-Fi and mobile data.
- **Playback speed control** (0.5×–2.0×) and **skip silence**.
- **Sleep timer** — fixed presets or "stop after this track".
- **System equalizer** integration.
- **Bit-perfect USB exclusive output** — sends lossless tracks to a USB DAC unchanged, at each track's own rate and bit depth. Thanks to [Mornye](https://github.com/mornyeapp/Mornye) for the reference.
- **Stats for nerds** — codec, bit depth, sample rate, and more on the now-playing screen.

    </td>
  </tr>
</table>

</div>

---

<div align="center">

<h1><a id="download"></a>Download</h1>

<a href="https://github.com/dinesh-netha/hello-music/releases" target="_blank" rel="noopener noreferrer"><img src="https://cdn.jsdelivr.net/gh/JMcrafter26/badges@main/src/assets/supported/android/cozy.svg" alt="Download for Android" height="55"/></a>

Grab the latest signed Android APK or Windows Desktop `.exe` installer from the [Releases](https://github.com/dinesh-netha/hello-music/releases) page. Sideloading on Android requires enabling "Install unknown apps" for whichever app you download it with.

On Windows or the web? Run the **Hello Music Web & Desktop** player from [`web/`](web/README.md) or grab the Windows installer from [Releases](https://github.com/dinesh-netha/hello-music/releases).

</div>

---

<div align="center">

<h1><a id="contributing"></a>Contributing</h1>

We welcome contributions to Hello Music! Please review our [Code of Conduct](CODE_OF_CONDUCT.md) before submitting a Pull Request.

[**Code of Conduct**](CODE_OF_CONDUCT.md) · [**Maintainers**](MAINTAINERS.md) · [**Additional Docs**](ADDITIONAL.md)

### Thanks to all contributors ❤

<a href="https://github.com/dinesh-netha/hello-music/graphs/contributors">
  <img src="https://contrib.rocks/image?repo=dinesh-netha/hello-music" alt="Hello Music contributors" />
</a>

</div>

---

<div align="center">

<h1><a id="credits"></a>Upstream & Open-Source Credits</h1>

Hello Music is a modified fork (2026) built upon **[BitChord](https://github.com/kushagrasinghx/BitChord)** by [@kushagrasinghx](https://github.com/kushagrasinghx) and the BitChord contributors.

- **Upstream Foundation:** [kushagrasinghx/BitChord](https://github.com/kushagrasinghx/BitChord) (GNU GPL v3.0)
- **Apple-style Synced Lyrics:** [binimum/am-lyrics](https://github.com/binimum/am-lyrics)
- **Beat-Matched Automix:** AutoMix by David Finnegan (GNU AGPL v3.0)
- **USB Bit-Perfect Reference:** [mornyeapp/Mornye](https://github.com/mornyeapp/Mornye)

</div>

---

<div align="center">

<h1><a id="disclaimer"></a>Disclaimer & Legal Notice</h1>

Hello Music is an independent, community-driven third-party audio player and client. It is **not** associated with Google LLC, YouTube Music, Deezer, Telegram, or any of their parent companies.

* **No Media Hosting:** Hello Music does not host, upload, or store copyrighted music files. It operates strictly as an interface to scan local device storage or stream media directly from public, public-facing, or user-authenticated APIs.
* **Fair Use & API Usage:** This software is created solely for personal research, educational, and fair-use purposes. The user is entirely responsible for ensuring their usage aligns with their local copyright laws and YouTube Terms of Service.
* **No Ad-Blocking Guarantee:** While Hello Music focuses on providing a clean listening environment, it does not guarantee permanent bypasses or modifications to commercial third-party platform conditions.
* **Copyleft:** Hello Music is free software under the GPLv3. The license does not let anyone forbid others from selling or redistributing copies, but any distribution must come with the Corresponding Source under the same license.

</div>

---

<div align="center">

<h1><a id="license"></a>License</h1>

Copyright (C) Kushagra Singh ([kushagrasinghx/BitChord](https://github.com/kushagrasinghx/BitChord)) and BitChord Contributors  
Copyright (C) 2026 Hello Music Contributors (modifications)

This project is licensed under the **GNU General Public License v3.0 (GPLv3)** (with GNU AGPL v3.0 terms applying to AutoMix components under GPLv3 Section 13), and is distributed **WITHOUT ANY WARRANTY**. See the [LICENSE](LICENSE) file for details.

</div>
