#!/bin/bash
# The side menu opens the whole library, also when its overview page is turned on.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk; adb logcat -G 16M
S=$A/org.jellyfin.androidtv.ui.startup.StartupActivity
look() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml u.xml; }
cat > where.py <<'P'
import xml.etree.ElementTree as E
r=E.parse('u.xml').getroot(); a=list(r.iter('node'))
f=[n for n in a if n.get('focused')=='true']; f=[n for n in f if not any(c.get('focused')=='true' for c in n.iter('node') if c is not n)]
w=lambda n:' '.join(x for c in n.iter('node') for x in (c.get('content-desc'),c.get('text')) if x)[:60]
print('MENU' if any(n.get('text')=='Switch profile' for n in a) else 'page',', selected:','; '.join(w(n)+' '+n.get('bounds') for n in f))
P
where() { look; echo "STEP $1: $(python3 where.py)"; }
home() { adb shell am force-stop $A; sleep 4; adb shell am start -n $S >/dev/null; sleep 15; key $OK; sleep 14; }
for try in 1 2 3 4; do adb shell am force-stop $A; sleep 4; adb shell am start -n $S >/dev/null; sleep 20; adb shell dumpsys window | grep mCurrentFocus | grep -q $A && break; done
key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18; shot home
# Turn the overview on for both libraries, as someone can in the library's display settings
python3 - <<'P'
import json,urllib.request as u
B='http://127.0.0.1:8096'; H={'Content-Type':'application/json','Authorization':'MediaBrowser Client="test", Device="test", DeviceId="test", Version="1"'}
def q(p,d=None):
    r=u.urlopen(u.Request(B+p,json.dumps(d).encode() if d is not None else None,H)).read(); return json.loads(r) if r else None
a=q('/Users/AuthenticateByName',{'Username':'tester','Pw':'test1234'}); H['Authorization']+=', Token="%s"'%a['AccessToken']; me=a['User']['Id']
for v in q('/UserViews?userId='+me)['Items']:
    p='/DisplayPreferences/%s?userId=%s&client=jellyfin-androidtv'%(v['DisplayPreferencesId'],me); d=q(p); d['CustomPrefs']['SmartScreen']='true'; q(p,d); print('STEP overview on for',v['Name'],v.get('CollectionType'),q(p)['CustomPrefs'].get('SmartScreen'))
P
home; key $DOWN; sleep 2; key $OK; sleep 8; where "movies from the home card"; shot card-movies
home; key $LEFT; sleep 2; key $DOWN $DOWN $DOWN; sleep 1; where "movies in the menu"; key $OK; sleep 8; where "movies from the menu"; shot menu-movies
key $LEFT; sleep 2; where "menu again"; key $DOWN; sleep 1; key $OK; sleep 8; where "shows from the menu"; shot menu-shows
key $BACK; sleep 5; where "Back goes home"; key $DOWN; sleep 2; key $OK; sleep 8; key $LEFT; sleep 2; where "menu from the overview"; key $OK; sleep 8; where "from the overview to everything"; shot overview-to-all
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
