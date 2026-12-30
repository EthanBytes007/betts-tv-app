#!/bin/bash
# Auto with a change of the quality in between, and with a server that may not convert.
. .github/screens/autolib.sh
# The same title again, and going back to the original
open "long harbor"; menu 1080p-movie; pick 0; sleep 9; sent "Auto"; key $BACK; sleep 6; key $OK; sleep 14; sent "again right away"
menu original-to-auto; pick 1; sleep 9; sent "picked Original"
menu to-480p; pick 3; for i in 1 2 3 4 5 6 7 8 9 10 11 12; do shot "change-$i"; done; sleep 4; sent "picked 480p"; sleep 6
menu back-to-original; pick 1; sleep 14; sent "picked Original again"
menu paused; pick 2; sleep 1; key $OK; sleep 9; sent "picked 720p, then paused"; shot paused; key 126; sleep 6; sent "plays on"
log; leave
# A profile that the server may not convert for
python3 - <<'PY'
import json,urllib.request as u
AUTH='MediaBrowser Client="t", Device="t", DeviceId="t", Version="1"'
def call(m,p,b=None,k=None):
    r=u.Request("http://localhost:8096"+p,method=m,data=None if b is None else json.dumps(b).encode(),headers={"Content-Type":"application/json","Authorization":AUTH+(f', Token="{k}"' if k else "")})
    t=u.urlopen(r).read(); return json.loads(t) if t else None
w=call("POST","/Users/AuthenticateByName",{"Username":"tester","Pw":"test1234"}); p=w["User"]["Policy"]
p["EnableVideoPlaybackTranscoding"]=False; p["EnablePlaybackRemuxing"]=False; call("POST",f"/Users/{w['User']['Id']}/Policy",p,w["AccessToken"])
PY
open "copper sky"; sent "no converting allowed, Original"; menu no-converting; pick 2; sleep 5; shot no-converting; sleep 7; sent "no converting allowed, picked 480p"
leave   # From now on the app knows
open "copper sky"; sent "app knows"; menu app-knows; leave
adb shell "sed -i 's#pref_max_bitrate\">[^<]*#pref_max_bitrate\">auto#' /data/data/$A/shared_prefs/*.xml"
net 3mbit; open "copper sky"; sleep 15; sent "Auto without converting on a slow network"; log; net full
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
