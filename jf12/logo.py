"""The top bar logo in every layout, with the theme's next stylesheet."""
import base64, io, json, os, re, urllib.request as u
from playwright.sync_api import sync_playwright
from PIL import Image
URL = "http://localhost:8096"
def call(m, p, b=None, t=None):
    r = u.Request(URL + p, method=m, data=None if b is None else json.dumps(b).encode(), headers={"Content-Type": "application/json", "Authorization": 'MediaBrowser Client="x", Device="ci", DeviceId="logo", Version="1"' + (f', Token="{t}"' if t else "")})
    with u.urlopen(r, timeout=60) as f: x = f.read(); return json.loads(x) if x else None
a = call("POST", "/Users/AuthenticateByName", {"Username": "tester", "Pw": "test1234"}); k, me, sid = a["AccessToken"], a["User"]["Id"], a["ServerId"]
call("POST", "/System/Configuration/branding", {"LoginDisclaimer": "", "SplashscreenEnabled": False, "CustomCss": open("jf12/new.css").read()}, k)
v = {x["Name"]: x["Id"] for x in call("GET", f"/UserViews?userId={me}", t=k)["Items"]}; V = os.environ["JELLYFIN"]
with sync_playwright() as pw:
    b = pw.chromium.launch(); cred = json.dumps({"Servers": [{"Id": sid, "ManualAddress": URL, "LastConnectionMode": 2, "Name": "Test Server", "AccessToken": k, "UserId": me, "DateLastAccessed": 1}]})
    modern = "" if V.startswith("12") else "experimental"
    for look, layout, w, h in (("wide", modern, 1600, 420), ("middle", modern, 1280, 420), ("tablet", modern, 820, 420), ("phone", modern, 412, 420), ("legacy", "desktop-legacy" if V.startswith("12") else "desktop", 1600, 420)):
        c = b.new_context(viewport={"width": w, "height": h}); c.add_init_script(f"localStorage.jellyfin_credentials={json.dumps(cred)};localStorage.enableAutoLogin='true';localStorage.layout='{layout}'"); p = c.new_page()
        for name, to in (("home", "/home"), ("library", f"/movies?topParentId={v['Documentaries']}&collectionType=movies"), ("dashboard", "/dashboard")):
            p.goto(URL + "/web/#" + to); p.wait_for_timeout(9000 if name == "home" else 6000); im = Image.open(io.BytesIO(p.screenshot())).convert("RGB"); im.thumbnail((1100, 420)); o = io.BytesIO(); im.save(o, "JPEG", quality=70); t = base64.b64encode(o.getvalue()).decode(); print(f"SHOT {V}-{look}-{name}")
            for i in range(0, len(t), 3000): print("IMG " + t[i:i+3000])
