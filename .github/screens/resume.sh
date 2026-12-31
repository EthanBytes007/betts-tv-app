#!/bin/bash
# Resume has to go on where someone stopped, for every kind of file, and the saved place may never get lost.
. .github/screens/autolib.sh
api() { python3 - "$@" <<'PY'
import json,sys,time,urllib.parse,urllib.request as u
AUTH='MediaBrowser Client="t", Device="t", DeviceId="t", Version="1"'
def call(m,p,b=None,k=None):
    r=u.Request("http://localhost:8096"+p,method=m,data=None if b is None else json.dumps(b).encode(),headers={"Content-Type":"application/json","Authorization":AUTH+(f', Token="{k}"' if k else "")})
    t=u.urlopen(r).read(); return json.loads(t) if t else None
w=call("POST","/Users/AuthenticateByName",{"Username":"tester","Pw":"test1234"}); k=w["AccessToken"]; me=w["User"]["Id"]
def item(n): return call("GET",f"/Items?userId={me}&recursive=true&includeItemTypes=Movie&searchTerm="+urllib.parse.quote(n),k=k)["Items"][0]
what,name=sys.argv[1:3]; it=item(name)
pos=lambda: item(name)["UserData"]["PlaybackPositionTicks"]//10**7
if what=="set": call("POST",f"/UserItems/{it['Id']}/UserData?userId={me}",{"PlaybackPositionTicks":int(sys.argv[3])*10**7},k)
elif what=="watch":   # the lowest place that the server keeps while a title starts
    end=time.time()+12; seen=[]
    while time.time()<end:
        p=pos()
        if not seen or seen[-1]!=p: seen.append(p)
        time.sleep(.15)
    print("STEP saved places while it starts:",seen, "LOST" if min(seen)<290 else "kept")
else: print(f"STEP {sys.argv[3]}: saved place is {pos()} s")
PY
}
page() { adb shell am start -a com.google.android.gms.actions.SEARCH_ACTION -p $A --es query "$1" >/dev/null; sleep 14; key $OK; sleep 9; }
try() { # name, description
  api set "$1" 300; page "$1"; key $OK; api watch "$1"; sleep 3; sent "$2"; shot "$3"; key $BACK; sleep 5; api saved "$1" "$2, after leaving"; }
try "copper sky" "mp4" mp4
try "silver pines" "mkv" mkv
try "long harbor" "mkv without an index" no-index
net 4mbit; try "silver pines" "mkv on a slow network" slow; net full
# The remote's own Play button, after a pause
api set "copper sky" 300; page "copper sky"; key $OK; sleep 12; key 127; sleep 3; key 126; sleep 4; sent "paused, then Play on the remote"; key $BACK; sleep 4
# From the home screen's Continue watching, with the remote's Play button
adb shell am force-stop $A; sleep 2; adb root >/dev/null; sleep 4; adb wait-for-device
P=$(adb shell "grep -l pref_ /data/data/$A/shared_prefs/*.xml" | head -1); echo "STEP settings in $P"
adb shell "sed -i -e '/pref_max_bitrate/d' -e 's#</map>#<string name=\"pref_max_bitrate\">3</string></map>#' $P"
adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 20; key $OK; sleep 14
try "copper sky" "mp4 at 480p" converted
try "long harbor" "mkv without an index at 480p" converted-no-index
adb logcat -d | grep -E "Play called|Trying to seek|seekable|Player error|stop called|rebuilding" | sed -E 's/^.{18} *[0-9]+ *[0-9]+ //' | cut -c1-150 | tail -45 | sed 's/^/STEP log /'
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
