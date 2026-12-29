#!/bin/bash
# Crashes the app on purpose, and looks for the report on the server.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk; S=$A/org.jellyfin.androidtv.ui.startup.StartupActivity
start() { for try in 1 2 3 4; do adb shell am force-stop $A; adb shell am start -n $S >/dev/null; sleep 18; adb shell dumpsys window | grep mCurrentFocus | grep -q $A && break; done; }
reports() { docker exec jf sh -c 'ls /config/log | grep upload_' 2>/dev/null; }
snap() { n=$((n+1)); adb exec-out screencap -p > s.png; convert s.png -resize 960x -quality 62 s.jpg; echo "SHOT $n $1"; base64 -w 3000 s.jpg | sed 's/^/IMG /'; }
start; key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18; snap home
echo "STEP before: $(reports | wc -l) reports"
adb shell am crash $A; sleep 2; snap message; sleep 25; echo "STEP after a crash: $(reports | tr '\n' ' ')"
f=$(reports | head -1); [ -n "$f" ] && docker exec jf cat "/config/log/$f" > report.md; wc -c report.md | sed 's/^/STEP size /'; head -30 report.md | cut -c1-160 | sed 's/^/STEP | /'
echo "STEP hidden keys: $(grep -c '\[hidden\]' report.md), log lines: $(wc -l < report.md)"
grep -oiE "(api_?key|token)[\"]?[=:][\" ]*[0-9a-f]{16,}" report.md | sed 's/^/STEP KEY LEFT IN /'
start; docker stop jf >/dev/null; adb shell am crash $A; sleep 25; docker start jf >/dev/null; sleep 40; echo "STEP server was off: $(reports | wc -l) reports"
start; sleep 25; echo "STEP server on and app opened again: $(reports | wc -l) reports"
adb logcat -d | grep -iE "ACRA" | grep -iE "sen[dt]|fail" | tail -12 | cut -c1-200 | sed 's/^/STEP log /'
