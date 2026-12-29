"""The simulator (2.7.3) starts background work without the downloaded app and doesn't know libpkg:/. A Roku does both.
This teaches a copy of it the same, so the starter and the app can be tried exactly as they are published."""
import json, sys
www, live = sys.argv[1:3]; url = json.load(open(live + "/roku-beta.json"))["app"]
def patch(name, pairs):
    f = f"{www}/lib/{name}"; s = open(f).read()
    for a, b in pairs:
        if b in s: continue
        assert s.count(a) == 1, (name, a, s.count(a)); s = s.replace(a, b)
    open(f, "w").write(s)
fix = 'e=(/^\\s*libpkg:/i.test(e)&&this.libraryVolumes.size?[...this.libraryVolumes][0]+e.trim().slice(7):e);'
patch("brs.worker.js", [
    ("existsSync(e){return!!yf(e)", f"existsSync(e){{{fix}return!!yf(e)"),
    ("readFileSync(e,t){const r=this.getPath(e);if(this.overlay", f"readFileSync(e,t){{{fix}const r=this.getPath(e);if(this.overlay"),
    ("statSync(e){if(this.overlay.size", f"statSync(e){{{fix}if(this.overlay.size")])
patch("brs-sg.js", [("execTask(t,i){const s=i.taskData,n=Ts(t,s)", f"execTask(t,i){{const s=i.taskData;if(s.name.includes(':'))console.log('library in task '+st({json.dumps(url)}));const n=Ts(t,s)")])
