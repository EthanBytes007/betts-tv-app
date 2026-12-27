#!/bin/bash
# How many pictures a second the startup animation manages, next to the app's own home screen.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk; go() { adb shell am force-stop $A; sleep 2; adb logcat -c; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep "$1"; }
go 20; go 20; echo "STEP sign-in screen: $(adb logcat -d | grep -oE "Startup animation: .*")"
key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 25
for i in 1 2 3; do go 20; echo "STEP home $i: $(adb logcat -d | grep -oE "Startup animation: .*") | $(adb logcat -d | grep -E "Startup sound|Sound .* loaded|SoundPool|OggExtractor|CCodec.*vorbis" | cut -c1-200 | tail -8)"; done
adb shell dumpsys gfxinfo $A reset >/dev/null; sleep 10; echo "STEP the home screen itself draws $(adb shell dumpsys gfxinfo $A | grep -m1 "Total frames rendered") in 10 s"
