# Voice Mod (LSPosed module)

Changes your mic audio inside TikTok and WhatsApp, before the app records or
streams it. Effects: pitch (-12 to +12 semitones, 0.5 steps), robot, volume,
plus presets.

## Download

Latest APK: https://github.com/automations-mondcrest/tiktok-live-voicemod/releases/latest
(`app-debug.apk`). Every push to `main` builds a new release.

## Test on any phone (no root)

1. Install the APK and open Voice Mod.
2. Put on headphones and tap **Start live preview**. You hear yourself with the
   effect in real time, so you can tune the sliders by ear.
3. Or tap **Record 4 s and play back**.

## Use in TikTok / WhatsApp (needs root)

The status card at the top tells you which step you're on.

1. Root the phone with **Magisk** and install **LSPosed**.
2. In LSPosed > Modules, enable **Voice Mod**. In its scope, tick Voice Mod,
   TikTok and WhatsApp.
3. Reboot.
4. Open Voice Mod once: the status card should say **Hook active**.
5. Open TikTok or WhatsApp and start recording. A "Voice Mod active" message
   appears the first time your audio is changed. No message means that
   feature records audio in a way the hook can't reach (see below).

Slider changes reach the other apps within about 1 second.

## What works

The hook changes every Java `AudioRecord.read()` call (byte[], short[],
float[] and ByteBuffer, mono or stereo).

| Feature | Expected |
|---|---|
| TikTok videos and Live | Likely. Depends on the TikTok version |
| WhatsApp voice notes | Likely |
| WhatsApp calls | Unlikely. Calls capture audio in native code |

Apps that capture audio in native code (AAudio / OpenSL ES) bypass this hook.
Covering that needs a native hook, which is a separate build.

## Debug

LSPosed > Logs shows `voicemod:` lines: which app was hooked and whether it
could read the settings.

## Risks

Rooting wipes most phones and trips Samsung Knox permanently (Samsung Pay and
some banking apps stop working). TikTok and WhatsApp may flag modified clients.
