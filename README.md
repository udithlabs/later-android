# later. for Android

A 100% native **Kotlin + Jetpack Compose + Material 3** Android port of [**later.**](https://github.com/udithlabs/later) — built to accomplish absolutely nothing, optimized for Android hardware, touch ergonomics, and battery life.

Zero WebViews. Zero network permissions. Zero audio files. Zero output.

## Download

Grab the prebuilt, R8-optimized **`later.apk`** (~917 KB, Android 8.0+ / API 26+) directly from the [**Releases**](https://github.com/udithlabs/later-android/releases/latest) page.

## Native Android Architecture

- **Compose `Canvas` soft-body physics (`OrbPhysicsState.kt`, `OrbCanvas.kt`):** Allocation-free 32-point spring-coupled orb physics with DPI scaling, viscous honey drag-chase, 240ms delayed lazy gaze (throttled safely for 120–240Hz displays), concentric dish ripples, `drawWithCache` dish/rim caching, and dedicated `withFrameNanos` loops for the orb and confetti that halt completely (0 FPS) when idle or backgrounded.
- **Real-time `AudioTrack` PCM synthesizer (`FoleyAudioEngine.kt`):** Synthesizes physical `squish`, stick-slip `creak`, damped-LFO `boing`, `splash`, mechanical switch clicks, `fizzle`, `pop`, and `nap` chimes mathematically in Kotlin at 44.1 kHz (`USAGE_GAME` / Media volume) with 2-pole RBJ biquad filters—zero bundled sound files, zero speech synthesis, and persisted mute toggle.
- **Hardware haptics (`HapticsEngine.kt`):** Custom `VibrationEffect` waveforms for jelly squish, diminishing spring boing, stretch creak ticks, gravity switch snap/thud, and Urgency slider detents.
- **Edge-to-edge Material 3 + adaptive layouts (`LaterScreen.kt`, `LaterControls.kt`):** Safe drawing insets, dynamic light/dark system bars (`enableEdgeToEdge`), 48dp+ touch targets, adaptive portrait phone + horizontal tablet/landscape console dock capped cleanly at 960dp, circular iris Nap Mode reveal defaulting to system dark mode on first launch and persisted via `SharedPreferences`, Material You monochrome cutout launcher icon, and automatic respect for Android's system reduced-motion setting (`ANIMATOR_DURATION_SCALE == 0`).
- **Seasonal holiday calendar (`SeasonalCalendar.kt`):** All 14 holidays (Christmas, New Year's, Halloween, St. Patrick's Day, Gregorian Computus Easter, Valentine's Day, Leap Day, April Fools', Earth Day, Star Wars Day, Summer Solstice, National Lazy Day, Thanksgiving, and Friday the 13th) cached per local date, activating a few days ahead and stopping automatically when each holiday ends.
- **Battery & lifecycle discipline:** Preserves active controls and audio across screen rotation (`!isChangingConfigurations`), while halting the orb/confetti loops, pausing sunbeams on doze/night/background, stopping the lazy ~1 Hz foreground odometer, and silencing/releasing `AudioTrack` handles when backgrounded or cleared.

## Build & Install

```powershell
# Run unit tests, Android Lint, and build the signed R8-optimized later.apk (~950 KB)
.\gradlew.bat testDebugUnitTest lintDebug assembleRelease

# Install later.apk onto a USB-connected Android phone (API 26+)
adb install -r later.apk
```
