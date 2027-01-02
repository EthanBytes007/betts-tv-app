"""Starts Jellyfin in Docker with a few made-up titles and one user (tester / test1234)."""
import json, os, subprocess, time, urllib.parse, urllib.request as u
M = os.path.abspath("media"); URL = "http://127.0.0.1:8096"
AUTH = 'MediaBrowser Client="setup", Device="ci", DeviceId="ci", Version="1"'
run = lambda *a: subprocess.run(a, check=True)

def art(folder, title, a, b, logo=True):
    run("convert", "-size", "1920x1080", f"gradient:{a}-{b}", "-fill", "rgba(255,255,255,.25)", "-draw", "circle 1400,380 1400,120",
        "-fill", "rgba(0,0,0,.35)", "-draw", "polygon 700,1080 1250,420 1800,1080", "-draw", "polygon 1200,1080 1600,560 1920,1080", f"{folder}/backdrop.jpg")
    run("convert", "-size", "600x900", f"gradient:{a}-{b}", "-gravity", "center", "-fill", "white", "-pointsize", "64", "-annotate", "0", title.replace(" ", "\n"), f"{folder}/poster.jpg")
    if logo: run("convert", "-background", "none", "-fill", "white", "-size", "800x200", "-gravity", "west", f"label:{title}", f"{folder}/logo.png")

def clip(path): run("ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "testsrc2=s=1280x720:r=24:d=60", "-f", "lavfi", "-i", "sine=d=60", "-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p", "-c:a", "aac", path)

plot = "A made-up story for testing. Two friends follow a strange light over the hills and find more than they expected, with only one night to get home."
for i, (t, a, b) in enumerate([("Paper Moons", "#274b8f", "#e08a5b"), ("The Long Harbor", "#0f5257", "#f2c14e"), ("Copper Sky", "#5a1a3c", "#f08a4b")]):
    d = f"{M}/movies/{t} (202{i+4})"; os.makedirs(d); clip(f"{d}/{t} (202{i+4}).mp4"); art(d, t, a, b, logo=i != 1)
    open(f"{d}/movie.nfo", "w").write(f"<movie><title>{t}</title><plot>{plot}</plot><year>202{i+4}</year><mpaa>PG</mpaa><genre>Adventure</genre><genre>Mystery</genre><director>Dana Reyes</director><credits>Noor Haddad</credits><credits>Sam Whitfield</credits><studio>Lantern Pictures</studio><tagline>One night. One light. No way home.</tagline><rating>7.4</rating><criticrating>91</criticrating>" + "".join(f"<actor><name>{n}</name><role>{r}</role></actor>" for n, r in (("Alex Kim", "Sam"), ("Jo Marsh", "Riley"), ("Lee Ortiz", "The Captain"))) + "</movie>")
# One with more than one sound track, and one in two versions
d = f"{M}/movies/Copper Sky (2026)"; f = f"{d}/Copper Sky (2026).mp4"
open(f"{M}/chapters.txt", "w").write(";FFMETADATA1\n" + "".join(f"[CHAPTER]\nTIMEBASE=1/1\nSTART={i*200}\nEND={i*200+200}\ntitle=Part {i+1}\n" for i in range(3)))
run("ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "testsrc2=s=1280x720:r=24:d=600", "-f", "lavfi", "-i", "sine=f=300:d=600", "-f", "lavfi", "-i", "sine=f=700:d=600", "-f", "lavfi", "-i", "sine=f=1200:d=600",
    "-i", f"{M}/chapters.txt", "-map_chapters", "4", "-map", "0", "-map", "1", "-map", "2", "-map", "3", "-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p", "-c:a", "aac", "-metadata:s:a:0", "language=eng", "-metadata:s:a:1", "language=spa",
    "-metadata:s:a:2", "language=eng", "-metadata:s:a:2", "title=Commentary with the director", "-metadata:s:a:2", "handler_name=Commentary with the director", "-disposition:a:0", "default", "-disposition:a:2", "comment", f)
clip(f"{M}/movies/Paper Moons (2024)/Paper Moons (2024) - Extended.mp4")
import shutil
for i, t in enumerate(["Amber Coast", "Blue Lantern", "Deep Water", "Glass Orchard", "Iron Tide", "North Road", "Quiet Engines", "River of Salt", "Silver Pines"]):
    d = f"{M}/movies/{t} ({2010+i})"; os.makedirs(d); shutil.copy(f"{M}/movies/Paper Moons (2024)/Paper Moons (2024).mp4", f"{d}/{t} ({2010+i}).mp4")
    art(d, t, *[("#31456b", "#c98f5a"), ("#123a4a", "#8fd0c8"), ("#4b1d2f", "#e2a36b")][i % 3], logo=False)
    open(f"{d}/movie.nfo", "w").write(f"<movie><title>{t}</title><plot>{plot}</plot><year>{2010+i}</year><mpaa>PG</mpaa></movie>")
if os.environ.get("SCRIPT") == "grid.sh":   # Many movies, to see how far the grid loads
    base = f"{M}/movies/Amber Coast (2010)/Amber Coast (2010).mp4"
    for i in range(1200):
        t = f"Reel {i:04d} (2000)"; d = f"{M}/movies/{t}"; os.makedirs(d, exist_ok=True)
        try: os.link(base, f"{d}/{t}.mp4")
        except OSError: shutil.copy(base, f"{d}/{t}.mp4")
        open(f"{d}/movie.nfo", "w").write(f"<movie><title>{t}</title><year>2000</year><mpaa>PG</mpaa></movie>")

for d in os.listdir(f"{M}/movies"):
    if d.startswith("Reel "): continue
    for lang in ("en", "es"): open(f"{M}/movies/{d}/{d}.{lang}.srt", "w").write(f"1\n00:00:01,000 --> 00:0{9 if os.environ.get('SCRIPT') == 'auto3.sh' else 0}:50,000\nA made-up subtitle line\n")
d = f"{M}/shows/Night Ferry (2025)"; os.makedirs(d + "/Season 01"); art(d, "Night Ferry", "#1b2a6b", "#7bd3c0")
open(d + "/tvshow.nfo", "w").write(f"<tvshow><title>Night Ferry</title><plot>{plot}</plot><year>2025</year></tvshow>")
run("ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "sine=f=330:d=45", "-c:a", "libmp3lame", f"{d}/theme.mp3")
for e in (1, 2, 3): clip(f"{d}/Season 01/Night Ferry S01E0{e}.mp4")

if os.environ.get("SCRIPT") == "resume.sh":
    run("sudo", "apt-get", "install", "-y", "-qq", "mkvtoolnix")   # Long ones to resume. One has no index to jump with
    for t, piped in (("Silver Pines (2018)", False), ("The Long Harbor (2025)", True)):
        f = f"{M}/movies/{t}/{t}"; os.remove(f + ".mp4")
        make = ["ffmpeg", "-loglevel", "error", "-y", "-i", f"{M}/movies/Copper Sky (2026)" + "/Copper Sky (2026).mp4", "-map", "0:0", "-map", "0:1", "-c", "copy", "-map_chapters", "-1", "-f", "matroska"]
        run(*make, "/tmp/r.mkv")
        run("mkvmerge", "-q", "-o", f + ".mkv", *(["--cues", "0:none", "--cues", "1:none"] if piped else []), "/tmp/r.mkv")

if os.environ.get("SCRIPT") in ("auto.sh", "auto2.sh", "jump.sh"):   # Heavy and long enough to notice a slow connection, and one in 4K
    def heavy(t, size, rate, d): run("ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", f"testsrc2=s={size}:r=24:d={d}", "-f", "lavfi", "-i", f"sine=d={d}", "-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p", "-b:v", rate, "-minrate", rate, "-maxrate", rate, "-bufsize", rate, "-x264-params", "nal-hrd=cbr:keyint=48", "-c:a", "aac", f"{M}/movies/{t}/{t}.mp4")
    heavy("The Long Harbor (2025)", "1920x1080", "8M", 540); heavy("Blue Lantern (2011)", "3840x1600", "15M", 60)

if os.environ.get("SCRIPT") in ("trailer.sh", "ytcheck.sh"):   # Some that YouTube lets others play, and one that isn't there
    for t, ids in (("Copper Sky (2026)", ["aqz-KE-bpKQ", "jNQXAC9IVRw", "eRsGyueVLvQ", "M7lc1UVf-VE"]), ("Amber Coast (2010)", ["aaaaaaaaaaa"])):
        f = f"{M}/movies/{t}/movie.nfo"; x = open(f).read()
        open(f, "w").write(x.replace("</movie>", "".join(f"<trailer>plugin://plugin.video.youtube/play/?video_id={v}</trailer>" for v in ids) + "</movie>"))

run("docker", "run", "-d", "--name", "jf", "-p", "8096:8096", "-v", f"{M}:/media:ro", "jellyfin/jellyfin:" + os.environ.get("JELLYFIN", "10.11.11"))
def call(method, path, body=None, token=None):
    r = u.Request(URL + path, method=method, data=None if body is None else json.dumps(body).encode(), headers={"Content-Type": "application/json", "Authorization": AUTH + (f', Token="{token}"' if token else "")})
    with u.urlopen(r, timeout=60) as f: t = f.read(); return json.loads(t) if t else None
for _ in range(90):
    try: call("GET", "/Startup/User"); break
    except Exception: time.sleep(2)
call("POST", "/Startup/Configuration", {"UICulture": "en-US", "MetadataCountryCode": "US", "PreferredMetadataLanguage": "en"})
call("GET", "/Startup/User"); call("POST", "/Startup/User", {"Name": "tester", "Password": "test1234"})
call("POST", "/Startup/RemoteAccess", {"EnableRemoteAccess": True, "EnableAutomaticPortMapping": False}); call("POST", "/Startup/Complete")
who = call("POST", "/Users/AuthenticateByName", {"Username": "tester", "Pw": "test1234"}); k = who["AccessToken"]
c = call("GET", "/System/Configuration", token=k); c["QuickConnectAvailable"] = False; c["ServerName"] = "Test Server"; call("POST", "/System/Configuration", c, k)
for n, folder, kind in (("Documentaries", "movies", "movies"), ("Kids Shows", "shows", "tvshows")):
    call("POST", f"/Library/VirtualFolders?name={urllib.parse.quote(n)}&collectionType={kind}&refreshLibrary=true", {"LibraryOptions": {"EnableInternetProviders": False, "TypeOptions": [], "PathInfos": [{"Path": f"/media/{folder}"}]}}, k)
for wait in range(60):
    n = call("GET", "/Items/Counts", token=k)
    if wait % 12 == 11 and not n["MovieCount"]: print("still empty, scanning again"); call("POST", "/Library/Refresh", token=k)   # seen on a new 12.4
    if n["MovieCount"] == 12 and n["EpisodeCount"] == 3: break
    time.sleep(3)
call("POST", "/System/Configuration/branding", {"LoginDisclaimer": "", "SplashscreenEnabled": False, "CustomCss": ":root { --tv-accent: #c9f7d0; --tv-on-accent: #06200c; --tv-lamp: #5fe08a; }"}, k)
call("POST", "/Users/New", {"Name": "guest", "Password": "guest1234"}, k)
for user in call("GET", "/Users", token=k): user["Policy"]["IsHidden"] = False; call("POST", f"/Users/{user['Id']}/Policy", user["Policy"], k)
time.sleep(40); print("ready", n)
