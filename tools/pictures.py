# Draws the icons and the first picture from the logo of betts-tv-theme.
import base64, sys
from playwright.sync_api import sync_playwright
logo = base64.b64encode(open(sys.argv[1], 'rb').read()).decode()
def page(w, h, share): return f'<body style="margin:0;width:{w}px;height:{h}px;background:radial-gradient(ellipse 60% 70% at 50% 45%,#26262e,#0b0b0e);display:flex;align-items:center;justify-content:center"><img style="width:{share}%" src="data:image/svg+xml;base64,{logo}">'
with sync_playwright() as p:
    b = p.chromium.launch()
    for name, w, h, share in (('starter/images/icon-fhd', 540, 405, 84), ('starter/images/icon-hd', 290, 218, 84), ('starter/images/splash-fhd', 1920, 1080, 38), ('starter/images/splash-hd', 1280, 720, 38)):
        g = b.new_page(viewport={'width': w, 'height': h}); g.set_content(page(w, h, share)); g.screenshot(path=name + ('.jpg' if 'splash' in name else '.png'), **({'type': 'jpeg', 'quality': 92} if 'splash' in name else {})); g.close()
    g = b.new_page(viewport={'width': 840, 'height': 238}); g.set_content(f'<body style="margin:0;background:transparent"><img style="width:840px;height:238px;object-fit:contain" src="data:image/svg+xml;base64,{logo}">'); g.screenshot(path='app/images/logo.png', omit_background=True)
    b.close()
