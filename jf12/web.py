"""Pictures of the Betts.TV website, and anything it complains about."""
import base64, io, json, re
from playwright.sync_api import sync_playwright
from PIL import Image
J = json.load(open("shots.json")); URL = "http://localhost:8096"; T = J["tag"]; ids = J["ids"]; N = [0]
def shot(p, name):
    try: im = Image.open(io.BytesIO(p.screenshot(timeout=20000))).convert("RGB")
    except Exception as e: print("STEP no picture of", name, str(e)[:100]); return
    im.thumbnail((960, 720)); b = io.BytesIO(); im.save(b, "JPEG", quality=62); print(f"SHOT {T}-{name}", flush=True); t = base64.b64encode(b.getvalue()).decode()
    for i in range(0, len(t), 3000): print("IMG " + t[i:i+3000])
with sync_playwright() as pw:
    b = pw.chromium.launch()
    looks = [("desktop", "", 1600, 900, False), ("phone", "", 412, 860, True)] + ([("legacy", "desktop-legacy", 1600, 900, False), ("tv", "tv", 1600, 900, False)] if T == "new" else [])
    if T == "left-as-is": looks = looks[:1]
    for look, layout, w, h, touch in looks:
        kw = dict(viewport={"width": w, "height": h}, has_touch=touch, is_mobile=touch); bad = []
        def page(signed):
            c = b.new_context(**kw); cred = json.dumps({"Servers": [{"Id": J["sid"], "ManualAddress": URL, "LastConnectionMode": 2, "Name": "Test Server", "AccessToken": J["token"], "UserId": J["me"], "DateLastAccessed": 1}]})
            c.add_init_script((f"if(!localStorage.jellyfin_credentials)localStorage.jellyfin_credentials={json.dumps(cred)};" if signed else "") + "localStorage.enableAutoLogin='true';" + (f"localStorage.layout='{layout}';" if layout else ""))
            p = c.new_page(); p.on("pageerror", lambda e: bad.append(str(e)[:160])); p.on("console", lambda m: bad.append(m.text[:160]) if m.type == "error" else None)
            p.on("response", lambda r: bad.append(f"{r.status} {re.sub('[?].*', '', r.url)[:120]}") if r.status >= 400 else None); return p
        def go(p, to, name, wait=6000):
            p.goto(URL + "/web/#" + to); p.wait_for_timeout(wait); shot(p, f"{look}-{name}")
        p = page(False); go(p, "/login", "signin", 14000)
        if look == "desktop" and T != "left-as-is":   # sign in the way a person does
            try:
                card = p.locator("text=tester").first
                if card.count(): card.click(timeout=4000); p.wait_for_timeout(1500)
                if not p.locator("input[type=password]:visible").count(): p.locator("button:visible", has_text=re.compile("manual", re.I)).first.click(timeout=4000); p.wait_for_timeout(1000)
                shot(p, "desktop-signin-form"); name = p.locator("input[type=text]:visible").first
                if name.count(): name.fill("tester")
                p.locator("input[type=password]:visible").first.fill("test1234"); p.keyboard.press("Enter"); p.wait_for_timeout(9000); print("STEP signed in by hand, now at", p.url.split("#")[-1])
            except Exception as e: print("STEP signing in by hand failed:", str(e)[:200]); shot(p, "desktop-signin-stuck")
        p.context.close(); p = page(True); go(p, "/home", "home", 13000)
        print(f"STEP {T} {look} betts parts:", p.evaluate("({banner: !!document.querySelector('.betts-banner'), classes: document.documentElement.className.slice(0,160), scripts: [...document.scripts].filter(s=>/betts/.test(s.src)).length})"))
        if T != "left-as-is":
            p.mouse.wheel(0, 900); p.wait_for_timeout(2000); shot(p, f"{look}-home-rows"); go(p, f"/movies?topParentId={ids['movies']}&collectionType=movies", "library", 8000)
            go(p, f"/details?id={ids['movie']}", "title"); go(p, f"/details?id={ids['show']}", "show")
            if look == "desktop":
                go(p, "/search?query=silver", "search"); go(p, "/mypreferencesmenu", "settings"); p.goto(URL + f"/web/#/details?id={ids['movie']}"); p.wait_for_timeout(5000)
                try: p.locator(".btnPlay:visible, button[title=Play]:visible").first.click(timeout=5000); p.wait_for_timeout(5000); p.mouse.move(500, 500); p.mouse.move(700, 600); p.wait_for_timeout(700); shot(p, "desktop-player")
                except Exception as e: print("STEP play:", str(e)[:150])
        print(f"STEP {T} {look} complaints:", sorted(set(bad))[:14]); p.context.close()
    b.close()
