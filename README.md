# TikTok Voice Mod (LSPosed module)

Pitch-shifts your mic audio inside TikTok's own process, before TikTok
encodes/sends it to the live stream. No second phone, no cable, no PC.

## Requires

- Rooted Samsung phone with **Magisk**.
- **LSPosed** module (via Magisk) installed and working.
- This is NOT a normal APK you sideload and run — it's an Xposed module
  that LSPosed injects into TikTok's process.

## Build

1. Open this folder in Android Studio.
2. Build > Build Bundle(s)/APK(s) > Build APK(s).
3. Install the APK on the phone (`adb install app-debug.apk` or copy + tap it).

## Enable

1. Open **LSPosed Manager** > Modules.
2. Enable "Voice Mod (Xposed)".
3. Tap it, scope it to TikTok only (`com.ss.android.ugc.trill` or
   `com.zhiliaoapp.musically` — whichever your TikTok build uses).
4. Reboot, or at minimum force-stop TikTok from Settings > Apps so the
   hook attaches on next launch.

## Test (no root needed)

1. Install the APK from Releases and open "Voice Mod".
2. Set the slider, tap **Test voice**, allow mic access, speak for 3 seconds.
3. It plays your voice back with the effect. This tests the effect only,
   not the TikTok/WhatsApp hook.

## Apps

Hooked apps: TikTok (`com.ss.android.ugc.trill`, `com.zhiliaoapp.musically`),
WhatsApp (`com.whatsapp`) and WhatsApp Business (`com.whatsapp.w4b`).
Tick the ones you want in the module's LSPosed scope.

- WhatsApp voice notes: likely to work (they record through Java `AudioRecord`).
- WhatsApp calls: likely NOT to work. Calls capture audio in native WebRTC
  code, which this Java hook cannot see.

## Use

1. Open the "Voice Mod" app icon (the module's own settings screen).
2. Drag the slider: 0.5x = deep voice, 1.0x = off, 2.0x = high/squeaky.
3. Open TikTok, go live. Changes to the slider apply within ~1.5s —
   you can adjust it mid-stream from the recent-apps switcher.

## How it works

- `MainHook.java` hooks `AudioRecord.read()` inside TikTok's process via
  LSPosed/Xposed.
- `PitchShifter.java` runs a simple grain-resample pitch shift on the PCM
  buffer in place, in both directions (`short[]` and `byte[]` overloads).
- The slider writes to a SharedPreferences file; the hook reads it via
  `XSharedPreferences`, which LSPosed grants cross-process read access to
  because of the `xposedsharedprefs` manifest flag — no root-only file
  tricks needed for that part.

## Known limits

- shortcut: pitch algorithm is a basic linear-interpolation grain shifter,
  not studio-quality PSOLA. Upgrade to a real pitch library (e.g. port
  SoundTouch) if the robotic/warble artifacts bother you.
- If TikTok captures audio via a native (C++) path instead of Java
  `AudioRecord`, this hook won't see it — some TikTok builds do this for
  live specifically. If voice doesn't change in a live test, that's the
  likely reason; would need a native `libc`/OpenSL hook instead, which is
  a different and harder build.
- TikTok updates can change internals and break the hook — expect to
  re-check after app updates.
- Rooting + Xposed trips Samsung Knox permanently and can break Samsung
  Pay / banking apps. TikTok may also flag modified clients.
