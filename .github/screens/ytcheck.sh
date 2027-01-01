#!/bin/bash
# Does YouTube play anything at all on this machine? Compares plain Chrome with the app.
mkdir -p yc; cat > yc/index.html <<'X'
<!DOCTYPE html><body style="margin:0;background:#000"><div id="p"></div><pre id="l" style="color:#fff"></pre><script>
var ids=["aqz-KE-bpKQ","jNQXAC9IVRw","M7lc1UVf-VE"],n=0,p;function log(t){document.getElementById("l").textContent+=t+"\n"}
function onYouTubeIframeAPIReady(){p=new YT.Player("p",{width:960,height:540,videoId:ids[0],playerVars:{autoplay:1,mute:1,playsinline:1},events:{onReady:function(){log("ready");p.playVideo()},onStateChange:function(e){log(ids[n]+" state "+e.data)},onError:function(e){log(ids[n]+" error "+e.data)}}})}
</script><script src="https://www.youtube.com/iframe_api"></script>
X
(cd yc && python3 -m http.server 9000 >/dev/null 2>&1 &) ; sleep 2
google-chrome --version
timeout 60 google-chrome --headless=new --no-sandbox --autoplay-policy=no-user-gesture-required --user-data-dir=/tmp/c1 --timeout=25000 --dump-dom http://localhost:9000/ 2>/dev/null | grep -oE '(ready|[A-Za-z0-9_-]{11} (state|error) -?[0-9]+)' | sort | uniq -c | sed 's/^/STEP chrome /'
timeout 60 google-chrome --headless=new --no-sandbox --autoplay-policy=no-user-gesture-required --user-data-dir=/tmp/c2 --timeout=20000 --window-size=960,700 --screenshot=s.png http://localhost:9000/ 2>/dev/null
convert s.png -resize 960x -quality 70 s.jpg; echo "SHOT 1 chrome"; base64 -w 3000 s.jpg | sed 's/^/IMG /'
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk
for try in 1 2 3; do
  adb shell pm clear $A >/dev/null; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 22
  key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
  key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | grep -q "More info" && break
done
adb shell am start -a com.google.android.gms.actions.SEARCH_ACTION -p $A --es query "amber coast" >/dev/null; sleep 14; key $OK; sleep 9
adb shell am start -a com.google.android.gms.actions.SEARCH_ACTION -p $A --es query "copper sky" >/dev/null; sleep 14; key $OK; sleep 9; key $RIGHT; adb shell input keyevent $OK
for t in $(seq 12); do adb exec-out screencap -p > w$t.png; done
for t in 2 4 6 8 10 12; do convert w$t.png -resize 640x -quality 60 s.jpg; echo "SHOT $t app$t"; base64 -w 3000 s.jpg | sed 's/^/IMG /'; done
