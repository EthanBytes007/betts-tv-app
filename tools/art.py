#!/usr/bin/env python3
"""Makes everything that isn't code, from the same files as the Android TV app and the website:
icons, shapes and fonts into app/, and one folder for each look into live/looks/.
Usage: tools/art.py <betts-tv-theme> <betts-tv-app> [looks...]   (needs playwright, pillow, fonttools, ffmpeg)"""
import base64, functools, http.server, io, json, math, os, re, subprocess, sys, threading
from PIL import Image, ImageDraw
from playwright.sync_api import sync_playwright
THEME, APP = sys.argv[1], sys.argv[2]
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
IMG = ROOT + '/app/images/'
os.makedirs(IMG, exist_ok=True)

# ---------- Shapes ----------
def shape(w, h, draw, k=4):
    im = Image.new('RGBA', (w * k, h * k), (255, 255, 255, 0)); draw(ImageDraw.Draw(im), k)
    return im.resize((w, h), Image.LANCZOS)
def nine(name, r, border=0):  # stretches in the middle; the black dots outside tell Roku where
    s = 2 * r + 4
    def d(g, k):
        if border:
            g.rounded_rectangle((0, 0, s * k - 1, s * k - 1), r * k, fill=(255, 255, 255, 255))
            g.rounded_rectangle((border * k, border * k, (s - border) * k - 1, (s - border) * k - 1), (r - border) * k, fill=(255, 255, 255, 0))
        else: g.rounded_rectangle((0, 0, s * k - 1, s * k - 1), r * k, fill=(255, 255, 255, 255))
    im = shape(s, s, d); out = Image.new('RGBA', (s + 2, s + 2), (0, 0, 0, 0)); out.paste(im, (1, 1)); px = out.load()
    for i in range(r + 1, r + 5): px[i, 0] = px[0, i] = (0, 0, 0, 255)
    out.save(IMG + name + '.9.png')
for name, r in (('r8', 8), ('r14', 14), ('r20', 20), ('r39', 39), ('r32', 32)): nine(name, r)
nine('ring18', 18, 5); nine('ring22', 22, 5); nine('line14', 14, 2)
def full(name, w, h, r): shape(w, h, lambda g, k: g.rounded_rectangle((0, 0, w * k - 1, h * k - 1), r * k, fill=(255, 255, 255, 255))).save(IMG + name + '.png')
full('mask-poster', 220, 330, 14); full('mask-wide', 448, 252, 14); full('mask-big', 480, 720, 18); full('mask-square', 240, 240, 14); full('mask-cover', 480, 480, 18)
shape(256, 256, lambda g, k: g.ellipse((0, 0, 256 * k - 1, 256 * k - 1), fill=(255, 255, 255, 255))).save(IMG + 'circle.png')
shape(256, 256, lambda g, k: g.ellipse((3 * k, 3 * k, 253 * k, 253 * k), outline=(255, 255, 255, 255), width=6 * k)).save(IMG + 'circle-ring.png')
def fade(name, w, h, alpha):
    im = Image.new('RGBA', (w, h)); im.putdata([(0, 0, 0, round(255 * max(0, min(1, alpha(x / (w - 1 or 1), y / (h - 1 or 1)))))) for y in range(h) for x in range(w)]); im.save(IMG + name + '.png')
fade('shade-left', 256, 4, lambda x, y: .84 * max(0, 1 - x / .78) ** 1.25)
fade('shade-top', 4, 256, lambda x, y: .5 * (1 - y) ** 1.4)
fade('shade-bottom', 4, 256, lambda x, y: y ** 1.5)
spark = Image.new('RGBA', (96, 96)); spark.putdata([(255, 255, 255, round(255 * max(0, (1 if d < .1 else .62 * max(0, 1 - (d - .1) / .14) + .2 * max(0, 1 - d) ** 2)))) for y in range(96) for x in range(96) for d in [math.hypot(x - 47.5, y - 47.5) / 48]]); spark.save(IMG + 'speck.png')
def burst(g, k):
    for i in range(36):
        a = i / 36 * math.tau; r0, r1 = (.62, .94) if i % 2 else (.34, .6); c, s = math.cos(a), math.sin(a)
        g.line((128 * k + c * r0 * 126 * k, 128 * k + s * r0 * 126 * k, 128 * k + c * r1 * 126 * k, 128 * k + s * r1 * 126 * k), fill=(255, 255, 255, 235), width=3 * k)
shape(256, 256, burst).save(IMG + 'burst.png')

# ---------- Icons, from the Android app ----------
def svg(name):
    x = open(f'{APP}/app/src/main/res/drawable/{name}.xml').read()
    vw, vh = re.search(r'viewportWidth="([\d.]+)"', x)[1], re.search(r'viewportHeight="([\d.]+)"', x)[1]
    parts = ''
    for p in re.findall(r'<path\b[^>]*>', x, re.S):
        d = re.search(r'pathData="([^"]+)"', p, re.S)
        if not d: continue
        sw = re.search(r'strokeWidth="([\d.]+)"', p); filled = 'fillColor' in p and 'fillColor="@android:color/transparent"' not in p and 'fillColor="#00000000"' not in p
        parts += f'<path d="{d[1]}" fill="{"#fff" if filled else "none"}" fill-rule="{"evenodd" if "evenOdd" in p else "nonzero"}"' + (f' stroke="#fff" stroke-width="{sw[1]}"' if sw else '') + '/>'
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {vw} {vh}" width="72" height="72">{parts}</svg>'
ICONS = 'menu user house heart search settings folder movie tv switch_users play pause rewind fast_forward next previous select_subtitle select_audio select_quality check sort jump_letter unwatch power palette info flask masks trash user_add house_edit microphone adjust album select_chapter star update next_up logout shuffle trailer playback_speed photo grid mix add error more artist record record_series tv_guide loop previous_episode time calendar filter clapperboard watch lightbulb'.split()

# ---------- Looks ----------
def argb(c): return c if len(c) == 7 else 'rgba(%d,%d,%d,%.3f)' % (int(c[3:5], 16), int(c[5:7], 16), int(c[7:9], 16), int(c[1:3], 16) / 255)
def scene(pieces, folder):  # everything that stands still
    out = ''
    for i, e in enumerate(pieces):
        t = e['type']; op = e.get('opacity', 1); op = max(op) if isinstance(op, list) else op
        if t == 'gradient': out += f'<div style="position:absolute;inset:0;background:linear-gradient({",".join(argb(c) + " " + str(p * 100) + "%" for p, c in e["stops"])})"></div>'
        if t == 'glow': out += f'<div style="position:absolute;inset:0;opacity:{op};background:radial-gradient(circle {e["size"]}px at {e["at"][0]}px {e["at"][1]}px,{",".join(argb(c) + " " + str(p * 100) + "%" for p, c in e["stops"])})"></div>'
        if t == 'image':
            x, y, w, h = e.get('box', [0, 0, 1920, 1080]); out += f'<img src="{folder}{e["src"]}" style="position:absolute;left:{x}px;top:{y}px;width:{w}px;height:{h}px;opacity:{op}">'
        if t == 'ball': out += f'<div style="position:absolute;left:{e["at"][0]-70}px;top:{e["at"][1]-70}px;width:140px;height:140px;background:radial-gradient(circle,#fff0c8 14%,#ffd77a88 24%,#ffd77a00 70%)"></div>'
    return out
class Quiet(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *a): pass
server = http.server.ThreadingHTTPServer(('127.0.0.1', 0), functools.partial(Quiet, directory=THEME)); threading.Thread(target=server.serve_forever, daemon=True).start()
AT = f'http://127.0.0.1:{server.server_port}/'
seasons = json.load(open(THEME + '/seasons.json'))['seasons']
want = [a for a in sys.argv[3:] if a != 'icons'] if len(sys.argv) > 3 else ['everyday'] + [s['id'] for s in seasons]  # 'icons' alone leaves the looks as they are
def small(im, path):  # fewer colors, much smaller files
    im.quantize(256, method=Image.FASTOCTREE, dither=Image.NONE).save(path, optimize=True) if im.mode != 'RGBA' else im.save(path, optimize=True)

with sync_playwright() as p:
    b = p.chromium.launch(); g = b.new_page(viewport={'width': 1920, 'height': 1080})
    for name in ICONS:
        g.set_content(f'<body style="margin:0">{svg("ic_" + name)}'); g.locator('svg').screenshot(path=IMG + 'i-' + name.replace('_', '-') + '.png', omit_background=True)
    index = {}
    for look in want:
        folder = 'tv/everyday/' if look == 'everyday' else f'seasons/{look}/tv/'
        d = json.load(open(f'{THEME}/{folder}look.json')); to = f'{ROOT}/live/looks/{look}/'; os.makedirs(to, exist_ok=True); c = d['colors']
        g.goto(AT + 'tests/labels.json')
        g.set_content(f'<base href="{AT}{folder}"><body style="margin:0;background:{c["bg"]}">' + scene(d['signin'], AT + folder)); g.wait_for_load_state('networkidle'); g.screenshot(path=to + 'signin.jpg', type='jpeg', quality=90)
        g.set_content(f'<body style="margin:0;height:100vh;background:radial-gradient(ellipse 80% 62% at 50% 0,{c["bg-glow"]},{c["bg"]})">'); g.screenshot(path=to + 'home.jpg', type='jpeg', quality=92)
        Image.open(f'{THEME}/{folder}{d["logo"]}').convert('RGBA').save(to + 'logo.png', optimize=True)
        moving = {'home': [], 'signin': []}
        def picture(src): Image.open(f'{THEME}/{folder}{src}').convert('RGBA').save(to + src[:-5] + '.png', optimize=True); return src[:-5]
        for where in moving:
            for e in d.get(where, []):
                if e['type'] == 'fall':
                    n = dict(type='fall', count=min(e['count'], 34), size=e['size'], speed=e['speed'], opacity=e['opacity'], spin=e.get('spin', False), color=e.get('color', '#ffffff'))
                    if 'src' in e: n['src'] = picture(e['src'])
                    moving[where].append(n)
                if e['type'] == 'fly':
                    im = Image.open(f'{THEME}/{folder}{e["src"]}').convert('RGBA'); h = im.height // e['frames']; n = e['src'][:-5]
                    for i in range(e['frames']): im.crop((0, i * h, im.width, i * h + h)).save(f'{to}{n}-{i}.png', optimize=True)
                    moving[where].append(dict(type='fly', src=n, frames=e['frames'], width=im.width, height=h, every=e['every'], hop=e.get('hop', 0), flights=e['flights']))
                if e['type'] == 'orbit': moving[where].append(dict(type='orbit', colors=e['colors'], count=26, size=e['size'], opacity=e['opacity'], radius=e['radius'], seconds=e['seconds'], at=e['at'], tilt=e['tilt'], flat=e['flat']))
                if e['type'] == 'fireworks': moving[where].append(dict(type='fireworks', colors=e['colors'], ground=e['ground']))
        top = [dict(type='wire', src=picture('wire.webp'))] + [dict(type='lights', src=[picture(s) for s in e['src']]) for e in d['top'] if e['type'] == 'blink'] if 'top' in d else []
        season = next((s for s in seasons if s['id'] == look), {})
        index[look] = dict(id=look, name=d['name'], colors=c, greeting=season.get('greeting', ''), countdown=d.get('countdown', False), slide=d.get('slide'), top=top, **moving)
        # The startup animation as a short film, with its sound
        g.goto(AT + 'tests/labels.json'); g.evaluate("(b)=>{window.BettsTV={base:b,preview:true}}", AT); g.add_script_tag(url=AT + 'core/intro.js')
        g.evaluate("async(id)=>{document.body.innerHTML='<canvas id=c width=1920 height=1080 style=\"position:fixed;top:0;left:0\"></canvas>';window.paint=await BettsTV.introFrame(id,document.getElementById('c'))}", look)
        sound = f'{THEME}/{folder}intro.wav'; film = subprocess.Popen(['ffmpeg', '-y', '-v', 'error', '-f', 'image2pipe', '-c:v', 'mjpeg', '-framerate', '30', '-i', '-', '-i', sound, '-af', 'apad,aresample=48000', '-vf', 'fade=t=out:st=3.7:d=0.6,format=yuv420p', '-c:v', 'libx264', '-profile:v', 'high', '-level', '4.0', '-crf', '21', '-preset', 'slow', '-c:a', 'aac', '-b:a', '160k', '-ac', '2', '-t', '4.4', '-movflags', '+faststart', to + 'intro.tmp.mp4'], stdin=subprocess.PIPE)
        for i in range(132): g.evaluate(f'paint({i / 30})'); film.stdin.write(g.screenshot(type='jpeg', quality=94))
        film.stdin.close(); assert film.wait() == 0; os.replace(to + 'intro.tmp.mp4', to + 'intro.mp4'); print(look, os.path.getsize(to + 'intro.mp4') // 1024, 'KB', flush=True)
    b.close()
old = ROOT + '/live/looks/looks.json'
have = json.load(open(old)) if os.path.exists(old) else {}
have.update(index); json.dump(have, open(old, 'w'), separators=(',', ':'))
