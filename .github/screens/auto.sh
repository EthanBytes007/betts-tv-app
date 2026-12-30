#!/bin/bash
# The qualities offered for a 4K, a 1080p and a 720p movie, and Auto on a connection that gets slow and recovers.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk; adb logcat -G 16M
net() { local p=$(docker inspect -f '{{.State.Pid}}' jf); if [ "$1" = full ]; then sudo nsenter -t "$p" -n tc qdisc del dev eth0 root; else sudo nsenter -t "$p" -n tc qdisc replace dev eth0 root tbf rate "$1" burst 64kb latency 300ms; fi; echo "STEP network now $1"; }
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml u.xml; }
sent() { echo "STEP $1: $(python3 - <<'PY'
import json,urllib.request as u
AUTH='MediaBrowser Client="t", Device="t", DeviceId="t", Version="1"'
r=u.Request("http://localhost:8096/Users/AuthenticateByName",method="POST",data=b'{"Username":"tester","Pw":"test1234"}',headers={"Content-Type":"application/json","Authorization":AUTH})
k=json.load(u.urlopen(r))["AccessToken"]
for s in json.load(u.urlopen(u.Request("http://localhost:8096/Sessions",headers={"Authorization":AUTH+f', Token="{k}"'}))):
    if s.get("NowPlayingItem"): t=s.get("TranscodingInfo") or {}; print(s["NowPlayingItem"]["Name"], s["PlayState"].get("PlayMethod"), t.get("Width"), "x", t.get("Height"), t.get("Bitrate"), "at", s["PlayState"].get("PositionTicks",0)//10**7, "s")
PY
)"; }
log() { adb logcat -d | grep -oE "Auto: .*" | sed "s/^/STEP log /"; }
open() { adb shell am start -a com.google.android.gms.actions.SEARCH_ACTION -p $A --es query "$1" >/dev/null; sleep 14; key $OK; sleep 9; key $OK; sleep 14; }
menu() { # opens the quality menu of what is playing
  sleep 6; key $OK; sleep 1; key $DOWN; dump
  for t in $(seq 14); do python3 -c "
import re,sys
for n in re.findall(r'<node [^>]*>',open('u.xml').read()):
    if 'focused=\"true\"' in n and re.search(r'uality',n): sys.exit(0)
sys.exit(1)" && break; key $RIGHT; dump; done
  key $OK; sleep 2; dump; shot "menu-$1"
  echo "STEP $1 offers: $(python3 -c "
import re; print(' | '.join(x for x in re.findall(r'text=\"([^\"]+)\"',open('u.xml').read()) if re.match(r'Auto|Original|4K|\d+p',x)))")"; }
pick() { for t in $(seq 7); do key $UP; done; for t in $(seq "$1"); do key $DOWN; done; key $OK; }
leave() { for i in 1 2 3 4; do adb shell dumpsys window | grep -q "mFocusedApp.*$A" && key $BACK; sleep 2; done; adb shell am force-stop $A; sleep 2; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 18; key $OK; sleep 14; }
for try in 1 2 3 4; do adb shell am force-stop $A; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 20; adb shell dumpsys window | grep mCurrentFocus | grep -q $A && break; done
key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18
open "blue lantern"; menu 4K-movie; leave
open "copper sky"; sent "720p movie"; menu 720p-movie; leave
open "long harbor"; sent "1080p movie"; menu 1080p-movie; pick 0; sleep 10; sent "Auto, fast network"; log
net 3mbit; for t in $(seq 11); do sleep 10; sent "slow for $((t*10)) s"; done; shot slowed; menu after-slowing; key $BACK 126; log   # The menu pauses, 126 plays on
net full; for t in $(seq 11); do sleep 20; sent "fast again for $((t*20)) s"; done; shot recovered; log
leave; adb logcat -c; net 2mbit; sleep 2
open "long harbor"; sleep 15; sent "started on a slow network"; shot slow-start; log
net full
# The same title again, after the quality was changed outside the player
setting() { # what the saved quality is now
  echo "STEP saved quality $1: $(adb shell "cat /data/data/$A/shared_prefs/*.xml" | grep -o 'pref_max_bitrate[^/]*')"; }
for i in 1 2 3; do key $BACK; sleep 3; done; key $OK; sleep 14; sent "again right away, fast network"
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
