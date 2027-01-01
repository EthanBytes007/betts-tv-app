#!/bin/bash
# Trailers from YouTube play in the app. One that can't goes to another app, and coming back leads to the same title.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk; adb logcat -G 16M
# Stands in for the YouTube app
B=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1); P=$(ls -d "$ANDROID_HOME"/platforms/android-3[4-6] | sort -V | tail -1)/android.jar
mkdir -p yt; cat > yt/AndroidManifest.xml <<'X'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="test.youtube"><uses-sdk android:minSdkVersion="23" android:targetSdkVersion="34"/>
<application android:hasCode="false" android:label="Fake YouTube"><activity android:name="android.app.Activity" android:exported="true"><intent-filter>
<action android:name="android.intent.action.VIEW"/><category android:name="android.intent.category.DEFAULT"/><category android:name="android.intent.category.BROWSABLE"/><data android:scheme="https" android:host="youtube.com"/></intent-filter></activity></application></manifest>
X
"$B/aapt2" link -I "$P" --manifest yt/AndroidManifest.xml -o yt/u.apk && "$B/zipalign" -f 4 yt/u.apk yt/a.apk
keytool -genkeypair -keystore yt/k.jks -storepass android -keypass android -alias a -keyalg RSA -dname CN=test 2>/dev/null
"$B/apksigner" sign --ks yt/k.jks --ks-pass pass:android yt/a.apk && adb install yt/a.apk
adb shell pm set-app-links --package test.youtube 2 youtube.com >/dev/null 2>&1; adb shell pm set-app-links-user-selection --user 0 --package test.youtube true youtube.com >/dev/null 2>&1
echo "STEP web view: $(adb shell pm list features | grep -c webview) $(adb shell dumpsys webviewupdate | grep -m1 -i 'current webview')"
front() { echo "STEP $1: in front $(adb shell dumpsys window | grep -m1 mCurrentFocus | grep -oE '[a-z.]+/[A-Za-z.]+|null'), title $(adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | grep -oE 'Copper Sky|Amber Coast' | sort -u | tr '\n' ' ')"; }
open() { adb shell am start -a com.google.android.gms.actions.SEARCH_ACTION -p $A --es query "$1" >/dev/null; sleep 14; key $OK; sleep 9; }
trailer() { [ "$2" = there ] || key $RIGHT; [ -n "$1" ] && shot "$1"; adb logcat -c; key $OK; }   # the button next to Play
log() { adb logcat -d | grep -oE "Trailer .*|Going on at.*|No web view.*|Unable to open external.*" | sed 's/^/STEP log /'; }
for try in 1 2 3 4; do
  adb shell pm clear $A >/dev/null; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 22
  key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
  key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | grep -q "More info" && break; echo "STEP signing in again"
done
# YouTube takes the test machine for a bot, so nothing really plays here (see ytcheck.sh). Closing it while it loads does work
open "copper sky"; trailer details; sleep 1; adb shell input keyevent $BACK; sleep 20; log; front "closed a trailer while it loaded"; shot details-again
open "amber coast"; trailer; sleep 14; log; front "a trailer that doesn't play here"
key $BACK; sleep 4; sleep 4; front "back from the other app"; shot back-from-other
trailer "" there; sleep 14; key 3; sleep 4; adb shell am start -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 16; log; front "opened from the TV's home"; shot from-home
key $BACK; sleep 5; front "one back from there"; shot home
open "amber coast"; trailer; sleep 14; adb shell am kill $A; sleep 2; echo "STEP still running: $(adb shell pidof $A)"
adb shell am start -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 20; shot after-kill; front "opened after Android closed it"
if ! adb shell cat /sdcard/u.xml | grep -q "Amber Coast"; then key $OK; sleep 18; shot after-profile; front "after picking the profile"; fi; log
key 3; sleep 2; open "amber coast"; trailer; sleep 14; key 223; sleep 5; key 224; sleep 4; adb shell dumpsys window | grep -q "mFocusedApp.*test.youtube" && key 3
adb shell am start -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 20; front "opened after the TV was turned off"; shot after-off
key 3; sleep 3; adb shell am start -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 20; front "opened later, without a trailer"
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught') $(adb logcat -d | grep -c 'FATAL EXCEPTION')"
