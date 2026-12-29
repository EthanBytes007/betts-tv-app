"""A big made-up library on Jellyfin 10.11.11 with the Betts.TV website, timed, then upgraded to 12.4 and checked again."""
import json, os, random, shutil, statistics, subprocess, sys, time, urllib.parse, urllib.request as u, urllib.error
OLD, NEW = "jellyfin/jellyfin:10.11.11", "jellyfin/jellyfin:12.4"
URL = "http://127.0.0.1:8096"; M = os.path.abspath("media"); C = os.path.abspath("config"); random.seed(5)
sh = lambda *a, **k: subprocess.run(a, check=True, **k)
DEV = ["ci"]
def call(method, path, body=None, token=None, raw=False):
    r = u.Request(URL + path, method=method, data=None if body is None else json.dumps(body).encode(), headers={"Content-Type": "application/json", "Authorization": 'MediaBrowser Client="Betts.TV", Device="ci", DeviceId="' + DEV[0] + '", Version="1"' + (f', Token="{token}"' if token else "")})
    with u.urlopen(r, timeout=300) as f: t = f.read()
    return t if raw else (json.loads(t) if t else None)
q = urllib.parse.quote
def step(*a): print("STEP", *a, flush=True)

def media():
    os.makedirs(M); os.makedirs(C)
    sh("ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "testsrc2=s=320x180:r=12:d=20", "-f", "lavfi", "-i", "sine=d=20", "-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p", "-c:a", "aac", "clip.mp4")
    for i, (a, b) in enumerate((("#274b8f", "#e08a5b"), ("#0f5257", "#f2c14e"), ("#5a1a3c", "#f08a4b"))):
        sh("convert", "-size", "1280x720", f"gradient:{a}-{b}", "-fill", "rgba(255,255,255,.25)", "-draw", "circle 930,250 930,80", f"b{i}.jpg"); sh("convert", "-size", "400x600", f"gradient:{a}-{b}", f"p{i}.jpg")
    A = "Amber Blue Copper Deep Iron Glass Long North Quiet Paper Silver River Winter Golden Hidden Last Little Night Open Red".split(); B = "Coast Lantern Harbor Water Tide Orchard Road Engines Moons Pines Salt Sky Ferry Garden Signal Station Summer Letter Bridge Field".split()
    people = [f"{x} {y}" for x in "Alex Jo Lee Sam Dana Noor Robin Casey Drew Kai Max Pat Ray Sky Toni".split() for y in "Kim Marsh Ortiz Reyes Haddad Whitfield Stone Park Lane Frost Vega Cole Hale Nash Webb".split()]
    genres = "Adventure Mystery Drama Comedy Family Action Romance Thriller History Music".split()
    info = lambda t, y: f"<title>{t}</title><plot>Two friends follow a strange light over the hills.</plot><year>{y}</year><mpaa>PG</mpaa>" + "".join(f"<genre>{g}</genre>" for g in random.sample(genres, 2)) + "".join(f"<actor><name>{n}</name><role>R{j}</role></actor>" for j, n in enumerate(random.sample(people, 10)))
    n = 0
    for a in A:
        for b in B:
            for part in range(1, 6):   # 2000 movies
                t = f"{a} {b}" + ("" if part == 1 else f" {part}"); y = 1960 + n % 66; d = f"{M}/movies/{t} ({y})"; os.makedirs(d); os.link("clip.mp4", f"{d}/{t} ({y}).mp4")
                open(d + "/movie.nfo", "w").write(f"<movie>{info(t, y)}</movie>"); shutil.copy(f"p{n%3}.jpg", d + "/poster.jpg"); shutil.copy(f"b{n%3}.jpg", d + "/backdrop.jpg"); n += 1
    for s in range(60):                # 60 shows of 40 episodes
        t = f"{A[s%20]} {B[(s*7)%20]} Stories {s+1}"; d = f"{M}/shows/{t} (2020)"; os.makedirs(d)
        open(d + "/tvshow.nfo", "w").write(f"<tvshow>{info(t, 2020)}</tvshow>"); shutil.copy(f"p{s%3}.jpg", d + "/poster.jpg"); shutil.copy(f"b{s%3}.jpg", d + "/backdrop.jpg")
        for season in (1, 2, 3, 4):
            os.makedirs(f"{d}/Season {season:02}")
            for e in range(1, 11): os.link("clip.mp4", f"{d}/Season {season:02}/{t} S{season:02}E{e:02}.mp4")
    step("media made: movies", n, "episodes 2400")

def boot(image):
    subprocess.run(["docker", "rm", "-f", "jf"], capture_output=True)
    sh("docker", "pull", "-q", image, stdout=subprocess.DEVNULL); t = time.time()
    sh("docker", "run", "-d", "--name", "jf", "-p", "8096:8096", "-v", f"{M}:/media:ro", "-v", f"{C}:/config", image, stdout=subprocess.DEVNULL)
    for _ in range(600):
        try:
            v = call("GET", "/System/Info/Public")["Version"]
            if call("GET", "/health", raw=True) == b"Healthy": return v, round(time.time() - t, 1)
        except Exception: pass
        time.sleep(1)
    logs(80); sys.exit("server never came up")
def logs(n=60, only=("[ERR]", "[FTL]")):
    t = subprocess.run(["docker", "logs", "jf"], capture_output=True, text=True); lines = (t.stdout + t.stderr).splitlines()
    for l in [l for l in lines if any(o in l for o in only)][-n:]: print("LOG", l[:260])
def task(key, k, name=None):
    t = next(x for x in call("GET", "/ScheduledTasks", token=k) if x["Key"] == key); return t
def scan(k):
    t0 = time.time(); call("POST", "/ScheduledTasks/Running/" + task("RefreshLibrary", k)["Id"], token=k); time.sleep(5)
    while task("RefreshLibrary", k)["State"] != "Idle": time.sleep(3)
    return round(time.time() - t0)
def sign_in(name="tester", pw="test1234"): DEV[0] = f"ci{random.random()}"; r = call("POST", "/Users/AuthenticateByName", {"Username": name, "Pw": pw}); return r["AccessToken"], r["User"]["Id"], r["ServerId"]

def facts(k, me):
    c = call("GET", "/Items/Counts", token=k); one = lambda x: call("GET", f"/Items?userId={me}&recursive=true&limit=0&{x}", token=k)["TotalRecordCount"]
    return dict(movies=c["MovieCount"], episodes=c["EpisodeCount"], played=one("includeItemTypes=Movie&isPlayed=true"), favorites=one("isFavorite=true"), resumable=call("GET", f"/UserItems/Resume?userId={me}&limit=100", token=k)["TotalRecordCount"],
        users=sorted(x["Name"] for x in call("GET", "/Users", token=k)), playlist=one("includeItemTypes=Playlist"), css=len(call("GET", "/Branding/Configuration")["CustomCss"] or ""),
        plugins=[(p["Name"], p["Version"], p["Status"]) for p in call("GET", "/Plugins", token=k) if "Injector" in p["Name"] or p["Status"] != "Active"])

def bench(k, me, ids):
    f = "&enableImageTypes=Primary,Backdrop,Thumb,Logo&imageTypeLimit=1&fields=PrimaryImageAspectRatio,Overview,ChildCount"; U = f"userId={me}"
    asks = {"home: libraries": f"/UserViews?{U}", "home: continue watching": f"/UserItems/Resume?{U}&limit=20&mediaTypes=Video{f}", "home: next up": f"/Shows/NextUp?{U}&limit=24{f}",
        "home: latest movies": f"/Items/Latest?{U}&parentId={ids['movies']}&limit=16{f}", "home: latest shows": f"/Items/Latest?{U}&parentId={ids['shows']}&limit=16{f}",
        "library: first 100 movies": f"/Items?{U}&parentId={ids['movies']}&recursive=true&includeItemTypes=Movie&sortBy=SortName&limit=100{f}", "library: movies 1500-1600": f"/Items?{U}&parentId={ids['movies']}&recursive=true&includeItemTypes=Movie&sortBy=SortName&startIndex=1500&limit=100{f}",
        "library: shows": f"/Items?{U}&parentId={ids['shows']}&recursive=true&includeItemTypes=Series&sortBy=SortName&limit=100{f}", "library: unwatched movies": f"/Items?{U}&parentId={ids['movies']}&recursive=true&includeItemTypes=Movie&isPlayed=false&sortBy=SortName&limit=100{f}",
        "search: 'silver'": f"/Items?{U}&searchTerm=silver&recursive=true&includeItemTypes=Movie,Series&limit=24{f}", "search: people": f"/Persons?{U}&searchTerm=kim&limit=24", "title: movie": f"/Items/{ids['movie']}?{U}", "title: more like this": f"/Items/{ids['movie']}/Similar?{U}&limit=16{f}",
        "title: seasons": f"/Shows/{ids['show']}/Seasons?{U}{f}", "title: episodes": f"/Shows/{ids['show']}/Episodes?{U}{f}", "person: their movies": f"/Items?{U}&recursive=true&limit=100&includeItemTypes=Movie&personIds={ids['person']}{f}", "genres": f"/Genres?{U}&parentId={ids['movies']}",
        "playlist of 500": f"/Playlists/{ids['playlist']}/Items?{U}&limit=100{f}"}
    out = {}
    for name, path in asks.items():
        try:
            for _ in range(3): call("GET", path, token=k, raw=True)
            t = []
            for _ in range(12): a = time.perf_counter(); body = call("GET", path, token=k, raw=True); t.append((time.perf_counter() - a) * 1000)
            d = json.loads(body); out[name] = (round(statistics.median(t), 1), len(d if isinstance(d, list) else d.get("Items", [1])))
        except urllib.error.HTTPError as e: out[name] = (f"HTTP {e.code}", 0)
    return out

media(); v, s = boot(OLD); step("old server", v, "up in", s)
for _ in range(60):
    try: call("GET", "/Startup/User"); break
    except Exception: time.sleep(2)
call("POST", "/Startup/Configuration", {"UICulture": "en-US", "MetadataCountryCode": "US", "PreferredMetadataLanguage": "en"}); call("GET", "/Startup/User"); call("POST", "/Startup/User", {"Name": "tester", "Password": "test1234"})
call("POST", "/Startup/RemoteAccess", {"EnableRemoteAccess": True, "EnableAutomaticPortMapping": False}); call("POST", "/Startup/Complete"); k, me, sid = sign_in()
c = call("GET", "/System/Configuration", token=k); c["ServerName"] = "Test Server"; call("POST", "/System/Configuration", c, k)
theme = "https://ethanbytes007.github.io/betts-tv-theme/"
call("POST", "/System/Configuration/branding", {"LoginDisclaimer": "", "SplashscreenEnabled": False, "CustomCss": f'@import url("{theme}theme/betts-tv.css");'}, k)
repo = [{"Name": "n00bcodr", "Url": "https://raw.githubusercontent.com/n00bcodr/jellyfin-plugins/main/10.11/manifest.json", "Enabled": True}]
call("POST", "/Repositories", repo, k); JS = "f5a34f7b2e8a4e6aa7223a216a81b374"
call("POST", f"/Packages/Installed/{q('JavaScript Injector')}?assemblyGuid={JS}", token=k); time.sleep(25)
for n, folder, kind in (("Movies", "movies", "movies"), ("Shows", "shows", "tvshows")):
    call("POST", f"/Library/VirtualFolders?name={n}&collectionType={kind}&refreshLibrary=false", {"LibraryOptions": {"EnableInternetProviders": False, "TypeOptions": [], "PathInfos": [{"Path": f"/media/{folder}"}]}}, k)
step("first scan on the old server took", scan(k), "seconds")
call("POST", "/Users/New", {"Name": "guest", "Password": "guest1234"}, k)
for x in call("GET", "/Users", token=k): x["Policy"]["IsHidden"] = False; call("POST", f"/Users/{x['Id']}/Policy", x["Policy"], k)
v, s = boot(OLD); k, me, sid = sign_in()
cfg = call("GET", f"/Plugins/{JS}/Configuration", token=k)
js = "(function () { var s = document.createElement('script'); s.src = '" + theme + "start.js?' + Math.floor(Date.now() / 600000); document.head.appendChild(s); })();"
cfg["CustomJavaScripts"] = [{"Name": "Betts.TV", "Script": js, "Enabled": True, "RequiresAuthentication": False}]; call("POST", f"/Plugins/{JS}/Configuration", cfg, k)
views = {x["Name"].lower(): x["Id"] for x in call("GET", f"/UserViews?userId={me}", token=k)["Items"]}
every = lambda kind, parent: call("GET", f"/Items?userId={me}&recursive=true&includeItemTypes={kind}&parentId={views[parent]}&sortBy=SortName", token=k)["Items"]
mv, sh_, ep = every("Movie", "movies"), every("Series", "shows"), every("Episode", "shows")
for x in random.sample(mv, 300): call("POST", f"/UserPlayedItems/{x['Id']}?userId={me}", token=k)
for x in random.sample(mv, 40): call("POST", f"/UserFavoriteItems/{x['Id']}?userId={me}", token=k)
for x in random.sample(mv, 15): call("POST", f"/UserItems/{x['Id']}/UserData?userId={me}", {"PlaybackPositionTicks": 100000000, "LastPlayedDate": "2026-12-20T00:00:00Z"}, k)
for s_ in sh_[:25]:
    for x in [e for e in ep if e["SeriesId"] == s_["Id"]][:random.randint(1, 15)]: call("POST", f"/UserPlayedItems/{x['Id']}?userId={me}", token=k)
pl = call("POST", "/Playlists", {"Name": "Road songs", "UserId": me, "MediaType": "Video", "Ids": [x["Id"] for x in mv[:500]]}, k)["Id"]
ids = dict(views, movie=mv[7]["Id"], show=sh_[3]["Id"], playlist=pl, person=call("GET", "/Persons?searchTerm=Alex%20Kim&limit=1", token=k)["Items"][0]["Id"])
before = facts(k, me); step("before", before); b1 = bench(k, me, ids)
def shots(tag):
    json.dump({"tag": tag, "token": k, "me": me, "sid": sid, "ids": ids}, open("shots.json", "w")); subprocess.run([sys.executable, "jf12/web.py"], timeout=900)
shots("old")
sh("docker", "stop", "-t", "60", "jf", stdout=subprocess.DEVNULL); sh("sudo", "cp", "-a", C, C + ".backup")
v, s = boot(NEW); step("UPGRADED to", v, "first start took", s, "seconds"); logs(25)
try: call("GET", "/Users/Me", token=k); step("the old sign-in still works")
except Exception as e: step("the old sign-in stopped working:", e)
step("sign-in with other capitals", bool(sign_in("TESTER")[0])); k, me, _ = sign_in(); step("straight after the upgrade", facts(k, me))
index = call("GET", "/web/", raw=True).decode(); step("script plugin in the page:", "JavaScriptInjector" in index)
shots("left-as-is")
time.sleep(60); v, s = boot(NEW); k, me, _ = sign_in(); step("after one more restart", facts(k, me)["plugins"])
if not any("Injector" in p[0] and p[2] == "Active" for p in facts(k, me)["plugins"]):
    try: call("POST", f"/Packages/Installed/{q('JavaScript Injector')}?assemblyGuid={JS}", token=k)
    except Exception as e: step("installing again said", e)
    time.sleep(25); v, s = boot(NEW); k, me, _ = sign_in(); step("after installing the plugin again", facts(k, me)["plugins"])
cfg = call("GET", f"/Plugins/{JS}/Configuration", token=k); step("scripts kept in the plugin:", [x["Name"] for x in cfg["CustomJavaScripts"]])
step("full scan on the new server took", scan(k), "seconds"); v, s = boot(NEW); step("normal start of the new server", s, "seconds"); k, me, _ = sign_in()
after = facts(k, me); step("after", after); step("changed:", {x: (before[x], after[x]) for x in before if before[x] != after[x]})
b2 = bench(k, me, ids)
for n in b1: print(f"BENCH {n:32} {b1[n][0]!s:>9} ms ({b1[n][1]:>3})  ->  {b2[n][0]!s:>9} ms ({b2[n][1]:>3})")
def status(path, headers):
    try:
        with u.urlopen(u.Request(URL + path, headers=headers)) as r: return r.status
    except urllib.error.HTTPError as e: return e.code
step("ways to sign a request:", {"Authorization header": status("/Users/Me", {"Authorization": f'MediaBrowser Token="{k}"'}), "?ApiKey=": status(f"/Users/Me?ApiKey={k}", {}), "?api_key=": status(f"/Users/Me?api_key={k}", {}), "X-Emby-Token": status("/Users/Me", {"X-Emby-Token": k}), "/emby/ address": status("/emby/System/Info/Public", {})})
shots("new"); logs(25)
