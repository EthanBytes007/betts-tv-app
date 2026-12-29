"""Runs the Roku app in a simulator against the real Jellyfin of server.py, and prints small pictures in the log."""
import base64, functools, http.server, io, json, mimetypes, os, re, sys, threading, time, urllib.request as u
from PIL import Image
from playwright.sync_api import sync_playwright
HERE = os.path.dirname(os.path.abspath(__file__)); LIVE = HERE + "/../live/"; URL = "http://127.0.0.1:8096"
CORS = {"Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "*", "Cross-Origin-Resource-Policy": "cross-origin"}
class H(http.server.SimpleHTTPRequestHandler):
    def end_headers(s):
        for k, v in (("Cross-Origin-Opener-Policy", "same-origin"), ("Cross-Origin-Embedder-Policy", "require-corp"), ("Cross-Origin-Resource-Policy", "cross-origin")): s.send_header(k, v)
        super().end_headers()
    def log_message(s, *a): pass
threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 8130), functools.partial(H, directory=HERE + "/www")).serve_forever, daemon=True).start()
def call(path, token=None, body=None, method=None):
    r = u.Request(URL + path, method=method or ("POST" if body else "GET"), data=json.dumps(body).encode() if body else None, headers={"Content-Type": "application/json", "Authorization": 'MediaBrowser Client="check", Device="ci", DeviceId="check", Version="1"' + (f', Token="{token}"' if token else "")})
    with u.urlopen(r, timeout=30) as f: t = f.read(); return json.loads(t) if t else None
me = call("/Users/AuthenticateByName", body={"Username": "tester", "Pw": "test1234"}); K = me["AccessToken"]; ME = me["User"]["Id"]
def files(r):
    a = r.request.url.split("?")[0]
    if "/roku/live/" in a and os.path.exists(LIVE + a.split("/roku/live/")[1]):
        f = LIVE + a.split("/roku/live/")[1].replace("roku.json", "roku-beta.json"); return r.fulfill(body=open(f, "rb").read(), headers=CORS, content_type=mimetypes.guess_type(f)[0] or "application/octet-stream")
    try: body = u.urlopen(a, timeout=20).read()
    except Exception as e: print("  missing", a, e); return r.fulfill(status=404, headers=CORS, body="")
    if a.endswith("settings.json"): d = json.loads(body); d["server"] = "127.0.0.1:8096"; body = json.dumps(d).encode()
    r.fulfill(body=body, headers=CORS, content_type="application/json")
def never(r): print("CRASH a test asked the real server:", r.request.url); r.abort()
n = 0; asked = []; bad = 0; CODE = {}
def quick(r):
    if r.request.method == "OPTIONS": return r.continue_()
    a = r.fetch(); CODE.update(a.json()); r.fulfill(response=a, headers={**a.headers, **CORS})
with sync_playwright() as p:
    b = p.chromium.launch(channel="chrome", args=["--autoplay-policy=no-user-gesture-required"]); c = b.new_context(viewport={"width": 1280, "height": 720})
    c.route("https://raw.githubusercontent.com/**", files); c.route(re.compile(r"https?://([^/]*\.)?betts\.tv"), never); c.route("**/QuickConnect/Initiate", quick); g = c.new_page()
    def answered(r):
        global bad
        if URL in r.url and "/Images/" not in r.url:
            t = re.sub(r"(?i)(apikey|token)=\w+", r"\1=...", r.url[len(URL):]); asked.append(t); "/LiveTv/Timers" in t and print("  ", r.request.method, r.status, t, (r.request.post_data or "")[:300])
            if r.status >= 400: bad += 1; print("REFUSED", r.status, r.request.method, t[:200])
    g.on("response", answered); g.on("pageerror", lambda e: print("Error page", e))
    g.on("console", lambda m: print("  |", m.text.strip()[:260]) if re.search(r"(?i)error|crash|exit_|runtime|BRIGHTSCRIPT|backtrace", m.text) and "DRM" not in m.text else None)
    def shot(name):
        global n
        n += 1; im = Image.open(io.BytesIO(g.screenshot())).convert("RGB").resize((960, 540)); o = io.BytesIO(); im.save(o, "JPEG", quality=62); t = base64.b64encode(o.getvalue()).decode()
        print("SHOT", n, name); [print("IMG", t[i:i + 3000]) for i in range(0, len(t), 3000)]; sys.stdout.flush()
    def key(*ks, gap=400):
        for k in ks: g.evaluate(f"brs.sendKeyPress('{k}',60)"); g.wait_for_timeout(gap)
    wait = lambda s: g.wait_for_timeout(int(s * 1000))
    def place(name):
        i = call("/Items?recursive=true&includeItemTypes=Movie,Episode&userId=" + ME + "&fields=Path&searchTerm=" + name.replace(" ", "%20"), K)["Items"]
        return [(x["Name"], x["UserData"]["PlaybackPositionTicks"] // 10**7, x["UserData"]["Played"], x["UserData"]["IsFavorite"]) for x in i]
    def session(): return [(s.get("Client"), s.get("ApplicationVersion"), s.get("DeviceName"), (s.get("NowPlayingItem") or {}).get("Name"), s.get("PlayState", {}).get("PlayMethod"), (s.get("TranscodingInfo") or {}).get("TranscodeReasons")) for s in call("/Sessions", K) if s.get("Client") != "check"]
    g.goto("http://127.0.0.1:8130/index.html"); g.evaluate("run('/starter.zip')"); wait(1.6); shot("intro"); wait(1.5); shot("intro2"); wait(9); shot("welcome")
    # Quick Connect, approved from "a phone"
    key("down", "select"); wait(1.5); key("down", "select"); wait(4); shot("code")
    print("STEP code", CODE.get("Code")); call("/QuickConnect/Authorize?code=" + CODE["Code"] + "&userId=" + ME, K, method="POST"); wait(10); shot("home"); print("STEP session", session())
    key("down"); wait(2); key(*["right"] * [v["Name"] for v in call("/UserViews?userId=" + ME, K)["Items"]].index("Documentaries")); wait(1); shot("rows"); key("select"); wait(5); shot("library"); key("right", "right", "right"); wait(.6); key("select"); wait(5); shot("title")
    key("select"); wait(9); shot("playing"); print("STEP session", session()); key("select"); wait(1.5); shot("controls")
    key("right", "right", "right", "right", "right", "select"); wait(1); shot("quality"); key("down", "down", "down", "down", "select"); wait(20); shot("converted"); print("STEP session", session()); key("play"); wait(2); key("back"); wait(4); shot("resume"); print("STEP watched", [x for x in place("") if x[1] or x[2]])
    key("back"); wait(1.5); key("back"); wait(3); shot("home2")
    print("STEP asked", len(asked), "refused", bad); print(*sorted({re.sub(r"[0-9a-f]{32}|[0-9a-f-]{36}", "*", x.split("?")[0]) for x in asked}), sep="\n")
    if sys.argv[1:] == ["more"]: exec(open(HERE + "/more_steps.py").read())
    # Open it again: now the startup animation is there
    g.goto("about:blank"); g.goto("http://127.0.0.1:8130/index.html"); g.evaluate("run('/starter.zip')")
    for i in range(10): wait(.8); shot("open-again")
    wait(6); shot("welcome-back"); key("select"); wait(6); shot("home-again")
    if sys.argv[1:] == ["more"]:
        wait(6); key("down"); wait(3); key(*["right"] * [v["Name"] for v in call("/UserViews?userId=" + ME, K)["Items"]].index("Live TV"), gap=1200); wait(2); key("select"); wait(8); key("right"); wait(3); shot("guide2"); key("info"); wait(2); key("select"); wait(2); shot("recording2"); wait(20)
        print("STEP timers", [(t["Name"], t["Status"]) for t in call("/LiveTv/Timers", K)["Items"]]); key("info"); wait(2); shot("recording3"); key("select"); wait(12); print("STEP timers after cancel", len(call("/LiveTv/Timers", K)["Items"]))
    b.close()
