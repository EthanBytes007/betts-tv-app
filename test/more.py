"""Gives the Jellyfin of server.py music, photos, extras, chapters, preview pictures, a playlist and live TV."""
import datetime as dt, http.server, json, os, subprocess, sys, threading, time, urllib.parse, urllib.request as u
M = os.path.abspath("media"); URL = "http://127.0.0.1:8096"
run = lambda *a: subprocess.run(a, check=True)
def call(method, path, body=None):
    r = u.Request(URL + path, method=method, data=None if body is None else json.dumps(body).encode(), headers={"Content-Type": "application/json", "Authorization": 'MediaBrowser Client="setup", Device="ci", DeviceId="ci2", Version="1"' + (f', Token="{K}"' if K else "")})
    with u.urlopen(r, timeout=60) as f: t = f.read(); return json.loads(t) if t else None
if sys.argv[1:] == ["channel"]:  # a channel that never ends
    class H(http.server.BaseHTTPRequestHandler):
        def do_HEAD(s): s.send_response(200); s.send_header("Content-Type", "video/mp2t"); s.end_headers()
        def do_GET(s):
            s.send_response(200); s.send_header("Content-Type", "video/mp2t"); s.end_headers()
            f = subprocess.Popen(["ffmpeg", "-v", "error", "-re", "-f", "lavfi", "-i", "testsrc2=s=640x360:r=24", "-f", "lavfi", "-i", "sine=f=500", "-c:v", "libx264", "-preset", "ultrafast", "-g", "24", "-pix_fmt", "yuv420p", "-c:a", "aac", "-f", "mpegts", "-"], stdout=subprocess.PIPE)
            try:
                while True: s.wfile.write(f.stdout.read1(65536))
            except Exception: f.kill()
        def log_message(s, *a): pass
    http.server.ThreadingHTTPServer(("0.0.0.0", 9099), H).serve_forever()
K = ""; who = call("POST", "/Users/AuthenticateByName", {"Username": "tester", "Pw": "test1234"}); K = who["AccessToken"]; ME = who["User"]["Id"]
for artist, album in (("The Pines", "Low Tide"), ("Marlow", "Lanterns")):
    d = f"{M}/music/{artist}/{album}"; os.makedirs(d)
    run("convert", "-size", "600x600", "gradient:#274b8f-#e08a5b", f"{d}/cover.jpg")
    for i in range(1, 5): run("ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-i", f"sine=f={300+i*60}:d=25", "-c:a", "libmp3lame" if album == "Low Tide" else "flac", "-metadata", f"title={album} song {i}", "-metadata", f"artist={artist}", "-metadata", f"album_artist={artist}", "-metadata", f"album={album}", "-metadata", f"track={i}", f"{d}/{i:02} song.{'mp3' if album == 'Low Tide' else 'flac'}")
os.makedirs(f"{M}/photos/Summer")
for i, c in enumerate(["#0f5257-#f2c14e", "#5a1a3c-#f08a4b", "#274b8f-#e08a5b"]): run("convert", "-size", "1600x1000", f"gradient:{c}", f"{M}/photos/Summer/Beach {i+1}.jpg")
d = f"{M}/clips/Glass River (2023)"; os.makedirs(d + "/extras"); os.makedirs(d + "/trailers")
open("chapters.txt", "w").write(";FFMETADATA1\n" + "".join(f"[CHAPTER]\nTIMEBASE=1/1\nSTART={i*30}\nEND={i*30+30}\ntitle=Part {i+1}\n" for i in range(4)))
run("ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-i", "testsrc2=s=1280x720:r=24:d=120", "-f", "lavfi", "-i", "sine=d=120", "-i", "chapters.txt", "-map_metadata", "2", "-map", "0", "-map", "1", "-c:v", "libx264", "-preset", "ultrafast", "-g", "48", "-pix_fmt", "yuv420p", "-c:a", "aac", f"{d}/Glass River (2023).mp4")
for t in ("trailers/Trailer", "extras/Making of"): run("ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-i", "testsrc=s=640x360:r=24:d=12", "-f", "lavfi", "-i", "sine=d=12", "-c:v", "libx264", "-pix_fmt", "yuv420p", "-c:a", "aac", f"{d}/{t}.mp4")
os.makedirs(f"{M}/tv"); open(f"{M}/tv/channels.m3u", "w").write("#EXTM3U\n" + "".join(f'#EXTINF:-1 tvg-id="c{i}" tvg-chno="{i+1}" tvg-name="{n}",{n}\nhttp://172.17.0.1:9099/c{i}.ts\n' for i, n in enumerate(["City News", "Harbor TV"], 1)))
now = dt.datetime.now(dt.timezone.utc).replace(minute=0, second=0, microsecond=0); z = lambda h: (now + dt.timedelta(hours=h)).strftime("%Y%m%d%H%M%S +0000")
open(f"{M}/tv/guide.xml", "w").write('<?xml version="1.0"?><tv>' + "".join(f'<channel id="c{c}"><display-name>{n}</display-name></channel>' for c, n in ((1, "City News"), (2, "Harbor TV"))) + "".join(f'<programme start="{z(h)}" stop="{z(h+1)}" channel="c{c}"><title>{["Morning Show", "Weather", "Quiz Night"][(h + c) % 3]}</title><desc>Made up</desc><episode-num system="xmltv_ns">0.{h+3}.0</episode-num></programme>' for c in (1, 2) for h in range(-1, 8)) + "</tv>")
def library(name, folder, kind, **more): call("POST", f"/Library/VirtualFolders?name={urllib.parse.quote(name)}&collectionType={kind}&refreshLibrary=true", {"LibraryOptions": {"EnableInternetProviders": False, "EnablePhotos": True, "TypeOptions": [], "PathInfos": [{"Path": f"/media/{folder}"}], **more}})
library("Music", "music", "music"); library("Photos", "photos", "homevideos"); library("Clips", "clips", "movies", EnableTrickplayImageExtraction=True, ExtractTrickplayImagesDuringLibraryScan=True, EnableChapterImageExtraction=True, ExtractChapterImagesDuringLibraryScan=True)
subprocess.Popen([sys.executable, __file__, "channel"])
call("POST", "/LiveTv/TunerHosts", {"Type": "m3u", "Url": "/media/tv/channels.m3u", "TunerCount": 4, "AllowHWTranscoding": False})
call("POST", "/LiveTv/ListingProviders?validateListings=false", {"Type": "xmltv", "Path": "/media/tv/guide.xml", "EnableAllTuners": True})
for t in call("GET", "/ScheduledTasks"):
    if t["Key"] == "RefreshGuide": call("POST", f"/ScheduledTasks/Running/{t['Id']}")
time.sleep(8); call("POST", "/Library/Refresh")
for i in range(90):
    if i % 30 == 29: call("POST", "/Library/Refresh")
    songs = call("GET", f"/Items?recursive=true&includeItemTypes=Audio&userId={ME}")["Items"]; clip = call("GET", f"/Items?recursive=true&includeItemTypes=Movie&searchTerm=Glass%20River&userId={ME}&fields=Trickplay,Chapters")["Items"]
    channels = call("GET", f"/LiveTv/Channels?userId={ME}")["TotalRecordCount"]; programs = call("GET", f"/LiveTv/Programs?userId={ME}")["TotalRecordCount"]
    if len(songs) == 8 and clip and clip[0].get("Trickplay") and channels == 2 and programs: break
    time.sleep(3)
call("POST", "/Playlists", {"Name": "Road songs", "Ids": [s["Id"] for s in songs[1::3]], "UserId": ME, "MediaType": "Audio"})
print("more ready: songs", len(songs), "channels", channels, "programs", programs, "trickplay", bool(clip and clip[0].get("Trickplay")), "chapters", len(clip[0].get("Chapters") or []) if clip else 0, "views", [v["Name"] for v in call("GET", f"/UserViews?userId={ME}")["Items"]])
