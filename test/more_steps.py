# Run by real.py: the pages that need the extra media of more.py
views = [v["Name"] for v in call("/UserViews?userId=" + ME, K)["Items"]]; here = views.index("Documentaries")
def library(name):  # from "My media" on the home screen
    global here
    to = views.index(name); key(*(["right"] * (to - here) if to > here else ["left"] * (here - to))); here = to; wait(.5); key("select"); wait(5)
def home(times): [(key("back"), wait(2.2)) for _ in range(times)]; wait(2)
print("STEP views", views)
library("Clips"); shot("clips"); key("select"); wait(6); shot("clip-title"); key("down"); wait(1); shot("clip-rows"); key("up"); wait(1)
key("select"); wait(.4); key("select"); wait(8); key("play"); wait(1); shot("early-ok"); key("right"); wait(.3); shot("preview"); wait(3); key("down"); wait(.3); key("right", "right", "right", "right", "right", "right"); key("left"); wait(.4); shot("player-buttons"); key("select"); wait(1); shot("chapters"); key("back"); wait(.5); key("play"); wait(1); key("back"); wait(4)
key("right", "right", "right"); wait(.4); shot("clip-again"); home(2)
library("Music"); shot("music"); key("select"); wait(5); shot("album"); key("select"); wait(7); shot("now-playing"); print("STEP session", session()); key("back", "back"); wait(1); home(1); wait(3); shot("home-music"); print("STEP music goes on", session())
key("fwd"); wait(5); print("STEP next song", session()); key("up"); wait(1); shot("rows-with-music"); key("down"); wait(1); here = 0
library("Photos"); shot("photos"); key("select"); wait(5); shot("album-photos"); key("select"); wait(4); shot("photo"); home(3)
library("Live TV"); wait(3); shot("guide"); key("select"); wait(14); key("up"); wait(1); shot("channel"); print("STEP session", session()); key("back"); wait(1); key("back"); wait(4); key("right"); wait(.5); key("info"); wait(1); shot("program"); key("select"); wait(5); shot("recording"); print("STEP timers", [t["Name"] for t in call("/LiveTv/Timers", K)["Items"]]); home(1); wait(2)
key("up"); wait(1.5); key("up"); wait(1.5); key("right", "right", "right", "select"); wait(1.5); key("down", "select"); wait(1); key("select"); wait(1); key("select"); wait(3); shot("home-rows"); c = call("/DisplayPreferences/usersettings?client=emby&userId=" + ME, K)["CustomPrefs"]; print("STEP home rows", [c.get(f"homesection{i}") for i in range(7)]); home(3)
