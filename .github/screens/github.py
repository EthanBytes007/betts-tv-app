"""Stands in for GitHub: python github.py <step>. Serves the app's own look plus changes made after the app was built."""
import hashlib, json, os, shutil, subprocess, sys
W = os.environ.get("FAKE", "fake"); F = W + "/files"
def publish():
    tree = []
    for d, _, fs in os.walk(F):
        for f in fs:
            p = os.path.join(d, f); b = open(p, "rb").read()
            tree.append({"path": os.path.relpath(p, F), "type": "blob", "size": len(b), "sha": hashlib.sha1(b"blob %d\0" % len(b) + b).hexdigest()})
    json.dump({"sha": hashlib.sha1(json.dumps(sorted(t["sha"] + t["path"] for t in tree)).encode()).hexdigest(), "tree": tree}, open(W + "/list.json", "w"))
step = sys.argv[1]
if step == "start":
    shutil.copytree("app/src/main/assets/look", F); publish()
elif step == "holiday":  # a holiday the app has never heard of, made only of files
    t = F + "/seasons/halloween/tv"; os.makedirs(t)
    run = lambda *a: subprocess.run(a, check=True)
    run("convert", "-size", "900x177", "xc:none", "-fill", "#ff9a3c", "-pointsize", "150", "-gravity", "center", "-annotate", "0", "Boo.TV", t + "/logo.png")
    run("convert", "-size", "80x100", "xc:none", "-fill", "#e8792b", "-draw", "ellipse 40,50 36,30 0,360", "-fill", "#3b5a1e", "-draw", "rectangle 36,8 44,26", t + "/pumpkin.png")
    json.dump({"colors": {"accent": "#ffb45c", "on-accent": "#1c0d02", "lamp": "#ff8a2b", "bg": "#0d0714", "bg-glow": "#3a1758", "surface": "#1c1128", "blank": "#4b3a5c"}, "logo": "logo.png",
        "label": {"shape": "ticket", "colors": ["#ffb45c", "#e0701c"], "text": "#1c0d02"},
        "home": [{"type": "fall", "src": "pumpkin.png", "count": 14, "size": [24, 60], "speed": [40, 90], "sway": 30, "opacity": [0.5, 0.9], "spin": True}],
        "signin": [{"type": "gradient", "stops": [[0, "#0d0714"], [0.6, "#3a1758"], [1, "#b04a1a"]]}, {"type": "glow", "at": [1500, 260], "size": 240, "stops": [[0, "#fff6d8"], [0.4, "#ccffe2a0"], [1, "#00ffe2a0"]]},
                   {"type": "fall", "src": "pumpkin.png", "count": 30, "size": [24, 80], "speed": [40, 120], "sway": 30, "spin": True}]}, open(t + "/look.json", "w"))
    s = json.load(open(F + "/seasons.json")); s["seasons"].insert(0, {"id": "halloween", "on": True, "from": [12, 1], "to": [12, 31], "greeting": "A brand-new holiday"}); json.dump(s, open(F + "/seasons.json", "w")); publish()
elif step == "broken":
    open(F + "/seasons/halloween/tv/look.json", "w").write('{"colors": {"bg": "#00ff00"}, "logo": "missing.png", }'); publish()
elif step == "release":
    apk = open(sys.argv[2], "rb").read(); os.makedirs(W + "/release"); open(W + "/release/betts-tv.apk", "wb").write(apk)
    json.dump({"versionCode": int(sys.argv[3]), "version": "1.0.1", "notes": "Test notes: a faster home screen.", "apk": "betts-tv.apk", "size": len(apk), "sha256": hashlib.sha256(apk).hexdigest()}, open(W + "/release/version.json", "w"))
elif step == "versions":  # what .github/release.py says about real releases, without publishing: normal|beta <apk> <version> <code> ...
    info = lambda *a: json.loads(subprocess.run([sys.executable, ".github/release.py", "info", *a], check=True, capture_output=True, text=True).stdout)
    os.makedirs("fake/release", exist_ok=True); os.makedirs("fake/download/v-beta", exist_ok=True)
    if sys.argv[2] == "normal":
        shutil.copy(sys.argv[3], "fake/release/betts-tv.apk"); json.dump(info("fake/release/betts-tv.apk", sys.argv[4], sys.argv[5], "Test notes for everyone."), open("fake/release/version.json", "w"))
    else:
        shutil.copy(sys.argv[3], "fake/download/v-beta/betts-tv.apk"); shutil.copy(sys.argv[6], "fake/download/v-beta/betts-tv-normal.apk")
        json.dump({"beta": info("fake/download/v-beta/betts-tv.apk", sys.argv[4], sys.argv[5], "New\n• Voice search understands your library’s titles\n• Player buttons show their names\n\nImproved\n• Quality choices are Original, 4K, 1080p and so on\n\nFixed\n• A title’s page keeps the audio picked in the player", "v-beta"), "normal": info("fake/download/v-beta/betts-tv-normal.apk", sys.argv[7], sys.argv[8], "", "v-beta")}, open("fake/beta.json", "w"))
