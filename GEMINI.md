---
description: Core architectural constraints for the vsmov-android-tv native video player, subtitles/translation, and controls.
---

# VSMOV Android TV — Player & Architecture Rules

## 1. Native App Player Only (No Web Source Player UI)
- Always use the app's own native video player (ExoPlayer / Media3 with custom Compose UI in `PlayerScreen.kt`).
- Do **not** embed, display, or fall back to a movie source website's web player UI (WebView / iframe player controls) as the user-facing player.
- Resolve direct playable streams (e.g., HLS/m3u8, MP4) via `StreamResolver.kt` and feed them into the native player.

## 2. App-Owned Subtitles & Translation
- Subtitle selection, rendering, and translation must be implemented as a native feature of the app's player for each movie.
- The app may fetch subtitle tracks or translation capabilities/data from the 3 movie sources (`VsmovApi`, `MephimApi`, `CobephimApi`), but must present and control them through the app's own native UI — never by delegating to a source website's web player.

## 3. Preserve Native Player Gestures & Controls
- Do not remove or regress existing native player controls and gestures when refactoring `PlayerScreen.kt`.
- Specifically preserve **double-tap to seek** (left/right double-tap rewind/fast-forward) alongside standard TV D-pad and touch controls.

## 4. Mandatory Always-On Skills & Workflows
- On every user command, always load/apply the following skills and workflows:
  - Skills: `animate-ui`, `ui-ux-pro-max`, `scaffold-app`, `create-frontend-project`, `ai-engineer`, `unity-build-size`, `mcp-app-development`, `banner-design`, `design`, `defold-core`, `design-system`
  - Workflows: `plan` (step-by-step planning before execution) and `grill-me` (clarify/align on design decisions before major changes)
