#!/bin/bash
# Searching by voice, a movie's page without chapters, and the picture size that a quality really gives.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk; adb logcat -G 16M
# The stand-in for the TV's voice input
T=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1); P=$(ls -d "$ANDROID_HOME"/platforms/android-3[4-6] | sort -V | tail -1)/android.jar
mkdir -p fake && "$T/aapt2" link -o fake/v.apk -I "$P" --manifest .github/screens/voice/AndroidManifest.xml && javac -source 11 -target 11 -cp "$P" -d fake .github/screens/voice/Voice.java 2>/dev/null
(cd fake && "$T/d8" --min-api 26 --lib "$P" $(find . -name '*.class') && zip -q v.apk classes.dex)
keytool -genkeypair -keystore fake/k -storepass test1234 -alias t -keyalg RSA -dname CN=t >/dev/null 2>&1; "$T/apksigner" sign --ks fake/k --ks-pass pass:test1234 fake/v.apk
adb install -g fake/v.apk; adb shell settings put secure voice_recognition_service test.voice/.Voice
# A TV's own voice service may always listen, others only while they are on the screen
adb shell cmd appops set --uid test.voice RECORD_AUDIO allow
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml u.xml; }
texts() { dump; echo "STEP $1: $(python3 -c "
import re
t=open('u.xml').read(); print(' | '.join(dict.fromkeys(x for x in re.findall(r'(?:text|content-desc)=\"([^\"]+)\"',t)))[:700])") | keyboard $(adb shell dumpsys input_method | grep -oE 'mInputShown=\w+' | head -1)"; }
page() { # how long until the picked title's page opens
  key $OK; sleep 8; }
for try in 1 2 3 4; do adb shell am force-stop $A; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 20; adb shell dumpsys window | grep mCurrentFocus | grep -q $A && break; done
key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18
key $UP $UP; key $RIGHT $RIGHT; key $OK; sleep 6; texts "search page, should name Search by voice"; shot search
grep -q "Search by voice" u.xml && echo "CHECK microphone shown: yes" || echo "CHECK microphone shown: NO"
# The page's own microphone button
key $BACK; sleep 2; dump; grep -q 'class="android.widget.EditText"' u.xml || { key $UP $UP $RIGHT $RIGHT $OK; sleep 5; key $BACK; }
key $LEFT; sleep 1; key $OK; sleep 1; shot listening; sleep 8; texts "said copper sky"; shot said
grep -q 'text="Copper Sky"' u.xml && grep -q 'EditText' u.xml && ! grep -q 'copper ski' u.xml && echo "CHECK words reach the results: yes" || { echo "CHECK words reach the results: NO"; adb shell am start -a com.google.android.gms.actions.SEARCH_ACTION -p $A --es query "copper sky"; sleep 14; }
page; texts "Copper Sky page"; shot page
for i in 1 2 3 4 5 6 7; do key $DOWN; dump; cat u.xml >> all.xml; done; sleep 2; shot page-below
grep -q "Cast" all.xml && echo "CHECK cast row: yes" || echo "CHECK cast row: NO"
grep -qi "chapters" all.xml && echo "CHECK chapters gone: NO" || echo "CHECK chapters gone: yes"
# Play it, pick a quality, and ask the server what it sends
sent() { echo "STEP $1: $(python3 - <<'PY'
import json,urllib.request as u
AUTH='MediaBrowser Client="t", Device="t", DeviceId="t", Version="1"'
r=u.Request("http://localhost:8096/Users/AuthenticateByName",method="POST",data=b'{"Username":"tester","Pw":"test1234"}',headers={"Content-Type":"application/json","Authorization":AUTH})
k=json.load(u.urlopen(r))["AccessToken"]
for s in json.load(u.urlopen(u.Request("http://localhost:8096/Sessions",headers={"Authorization":AUTH+f', Token="{k}"'}))):
    if s.get("NowPlayingItem"): t=s.get("TranscodingInfo") or {}; print(s["NowPlayingItem"]["Name"], s["PlayState"].get("PlayMethod"), t.get("Width"), "x", t.get("Height"), t.get("TranscodeReasons"))
PY
)"; }
for i in 1 2 3 4 5 6 7 8 9; do key $UP; done; key $DOWN; dump; key $OK; sleep 10; sent "original"
quality() { # name of the quality
  sleep 6; key $OK; sleep 1; key $DOWN; dump
  for t in $(seq 14); do python3 -c "
import re,sys
for n in re.findall(r'<node [^>]*>',open('u.xml').read()):
    if 'focused=\"true\"' in n and re.search(r'uality',n): sys.exit(0)
sys.exit(1)" && break; key $RIGHT; dump; done
  shot "names-$1"; key $OK; sleep 2; texts "quality menu"; shot "quality-menu-$1"
  for t in $(seq 7); do key $UP; done; for t in $(seq "$2"); do key $DOWN; done; key $OK; sleep 12; sent "picked $1"; shot "playing-$1"; }
quality 480p 2; quality 360p 3; quality Original 1
for i in 1 2 3; do key $BACK; sleep 3; done
# The remote's voice button, where the TV lets the app have it
adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 12
adb shell input keyevent 84; sleep 10; texts "voice button, night ferry without a final answer"; shot voice-button
adb shell input keyevent 84; sleep 4; shot nothing-heard; sleep 4; texts "nothing heard"
adb shell input keyevent 84; sleep 9; texts "said paper moons"; shot said-again
# A search handed over by the assistant
adb shell am start -a com.google.android.gms.actions.SEARCH_ACTION -p $A --es query "harbor"; sleep 14; texts "assistant, harbor"; shot assistant
adb logcat -d | grep -oE "(Search opens|Starting to listen|Emitting error|The voice button|asked to listen).*|RecognitionService: .*" | sed "s/^/STEP log /" | tail -40
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
