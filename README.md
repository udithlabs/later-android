# later. for Android

A 100% native **Kotlin + Jetpack Compose + Material 3** Android port of [**later.**](https://github.com/udithlabs/later) — built to accomplish absolutely nothing, optimized for Android hardware, touch ergonomics, and battery life.

Zero WebViews. Zero network permissions. Zero audio files. Zero output.

## Download

Grab the prebuilt, R8-optimized **`later.apk`** (~917 KB, Android 8.0+ / API 26+) directly from the [**Releases**](https://github.com/udithlabs/later-android/releases/latest) page.

## Native Android Architecture

- **Compose `Canvas` soft-body physics (`OrbPhysicsState.kt`, `OrbCanvas.kt`):** Zero-allocation 32-point spring-coupled orb physics (including a primitive ring buffer for 240ms delayed gaze and 120Hz-normalized drag velocity), `drawWithCache` static dish/rim brush caching, GPU-compositor `graphicsLayer` sunbeam translation (zero per-frame Canvas redraws), and dedicated `withFrameNanos` loops for the orb and confetti that halt completely (0 FPS) when idle or backgrounded.
- **Pre-rendered `AudioTrack` PCM synthesizer (`FoleyAudioEngine.kt`):** Pre-renders a compact 44.1 kHz PCM bank (~320 KB) mathematically with 2-pole RBJ biquad filters and reuses a small LRU pool of `MODE_STATIC` `AudioTrack` instances via `reloadStaticData()` (`USAGE_GAME` / Media volume) for instant physical foley (`squish`, stick-slip `creak`, damped-LFO `boing`, `splash`, mechanical switch clicks, `fizzle`, `pop`, and `nap` chimes)—zero bundled sound files, zero speech synthesis, and persisted mute toggle.
- **Hardware haptics (`HapticsEngine.kt`):** Custom `VibrationEffect` waveforms for jelly squish, diminishing spring boing, stretch creak ticks, gravity switch snap/thud, and Urgency slider detents.
- **Edge-to-edge Material 3 + adaptive layouts (`LaterScreen.kt`, `LaterControls.kt`):** Safe drawing insets, dynamic light/dark system bars (`enableEdgeToEdge`), strict 48dp+ touch targets, adaptive portrait phone + 2-row landscape phone + 960dp-capped tablet console dock, dynamic font-scaled centerpiece spacing, circular iris Nap Mode reveal defaulting to system dark mode on first launch and persisted via `SharedPreferences`, Material You monochrome cutout launcher icon, and automatic respect for Android's system reduced-motion setting (`ANIMATOR_DURATION_SCALE == 0`).
- **Seasonal holiday calendar (`SeasonalCalendar.kt`):** All 14 holidays (Christmas, New Year's, Halloween, St. Patrick's Day, Gregorian Computus Easter, Valentine's Day, Leap Day, April Fools', Earth Day, Star Wars Day, Summer Solstice, National Lazy Day, Thanksgiving, and Friday the 13th) cached per local date, activating a few days ahead and stopping automatically when each holiday ends.
- **Battery & lifecycle discipline:** Preserves active controls and audio across screen rotation (`!isChangingConfigurations`), while halting the orb/confetti loops, pausing sunbeams on doze/night/background, stopping the lazy ~1 Hz foreground odometer, and silencing/releasing pooled `AudioTrack` handles when backgrounded or cleared.

## Build & Release Signing

Official GitHub releases are signed with the `udithlabs` release certificate. For local release signing, create a gitignored `keystore.properties` in the project root with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword` (without it, `assembleRelease` warns and falls back to the local debug key).

```powershell
# Run unit tests, Android Lint, and build the R8-optimized later.apk (~917 KB)
.\gradlew.bat testDebugUnitTest lintDebug assembleRelease

# Verify APK signature certificate before publishing
apksigner verify --print-certs later.apk

# Install later.apk onto a USB-connected Android phone (API 26+)
adb install -r later.apk
```

## License

`later.` for Android is licensed under the [GNU General Public License v3.0](LICENSE).
