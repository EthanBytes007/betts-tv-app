#!/bin/bash
# The showcase on the home screen: titles take turns, nothing stays behind, and what was watched goes away.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk
for try in 1 2 3 4; do adb shell am force-stop $A; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 18; adb shell dumpsys window | grep mCurrentFocus | grep -q $A && break; done
key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 14
for i in 1 2 3 4; do shot "turn-$i"; sleep 6; done
key $RIGHT; shot more-info; sleep 14; shot more-info-still-there; sleep 14; shot more-info-let-go
S='X-Emby-Authorization: MediaBrowser Client="t", Device="t", DeviceId="t", Version="1"'; U=http://127.0.0.1:8096
R=$(curl -s -H "$S" -H 'Content-Type: application/json' -d '{"Username":"tester","Pw":"test1234"}' $U/Users/AuthenticateByName); T=$(jq -r .AccessToken <<<"$R"); W=$(jq -r .User.Id <<<"$R")
latest() { curl -s -H "X-Emby-Token: $T" "$U/Items/Latest?userId=$W&limit=20&includeItemTypes=Movie,Episode" | jq -r '.[] | .Id + " " + .Name'; }
echo "STEP before: $(latest | cut -d' ' -f2- | tr '\n' ',')"
for id in $(latest | head -9 | cut -d' ' -f1); do curl -s -o /dev/null -X POST -H "X-Emby-Token: $T" "$U/UserPlayedItems/$id?userId=$W"; done
echo "STEP after: $(latest | cut -d' ' -f2- | tr '\n' ',')"; sleep 7; shot watched-elsewhere
# Theme song, going to a season before it has been found
key $DOWN $RIGHT $OK; sleep 6; adb logcat -c; key $OK; sleep 1.5; key $DOWN; key $OK; sleep 8; shot season; echo "STEP theme: $(adb logcat -d | grep -oE 'Theme song (started|stopped)' | tr '\n' ',')"
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
