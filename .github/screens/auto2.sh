#!/bin/bash
# Auto with a change of the quality in between, and with a server that may not convert.
. .github/screens/autolib.sh
# The same title again, after the quality was changed outside the player
setting() { # what the saved quality is now
  echo "STEP saved quality $1: $(adb shell "cat /data/data/$A/shared_prefs/*.xml" | grep -o 'pref_max_bitrate[^/]*')"; }
open "long harbor"; menu 1080p-movie; pick 0; sleep 9; sent "Auto"; key $BACK; sleep 6; key $OK; sleep 14; sent "again right away"
menu original-to-auto; pick 1; sleep 9; sent "picked Original"; setting "picked Original"; leave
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
open "copper sky"; sent "no converting allowed, Original"; menu no-converting; pick 2; sleep 5; shot no-converting; sleep 7; sent "no converting allowed, picked 480p"; setting "after that"
menu no-converting-auto; pick 0; sleep 10; sent "no converting allowed, Auto"; leave
net 2mbit; open "long harbor"; sleep 15; sent "no converting allowed, Auto on a slow network"; log; net full
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
