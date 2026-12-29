"""Why libraries were sometimes empty on 12.4: asks the server itself, as each person, right after it was filled and later."""
import json, subprocess, time, urllib.request as u
URL = "http://127.0.0.1:8096"
def call(m, p, b=None, t=None, d="x"):
    r = u.Request(URL + p, method=m, data=None if b is None else json.dumps(b).encode(), headers={"Content-Type": "application/json", "Authorization": f'MediaBrowser Client="Betts.TV", Device="ci", DeviceId="{d}", Version="1"' + (f', Token="{t}"' if t else "")})
    with u.urlopen(r, timeout=60) as f: x = f.read(); return json.loads(x) if x else None
for when in ("ready", "later", "after a restart", "after a scan"):
    if when == "later": time.sleep(60)
    if when == "after a restart":
        subprocess.run(["docker", "restart", "jf"], capture_output=True); time.sleep(25)
    for name, pw in (("tester", "test1234"), ("guest", "guest1234")):
        a = call("POST", "/Users/AuthenticateByName", {"Username": name, "Pw": pw}, d=name); k, me = a["AccessToken"], a["User"]["Id"]; pol = a["User"]["Policy"]
        if when == "after a scan" and name == "tester":
            call("POST", "/Library/Refresh", t=k, d=name); time.sleep(25)
        out = []
        for v in call("GET", f"/UserViews?userId={me}", t=k, d=name)["Items"]:
            c = lambda q: call("GET", f"/Items?userId={me}&parentId={v['Id']}&limit=1&{q}", t=k, d=name)["TotalRecordCount"]
            out.append((v["Name"], "all", c("recursive=true"), "typed", c("recursive=true&includeItemTypes=Movie,Series"), "direct", c("x=1"), "latest", len(call("GET", f"/Items/Latest?userId={me}&parentId={v['Id']}", t=k, d=name)), "folder", call("GET", f"/Items/{v['Id']}?userId={me}", t=k, d=name).get("ChildCount")))
        print("STEP", when, name, "everything", call("GET", f"/Items?userId={me}&recursive=true&limit=1&includeItemTypes=Movie,Series", t=k, d=name)["TotalRecordCount"], out, "allfolders", pol["EnableAllFolders"], flush=True)
t = subprocess.run(["docker", "logs", "jf"], capture_output=True, text=True); [print("LOG", l[:230]) for l in (t.stdout + t.stderr).splitlines() if any(x in l for x in ("[ERR]", "[WRN]", "alidat", "Creating", "Removing", "Scan"))][:0]
for l in [l for l in (t.stdout + t.stderr).splitlines() if any(x in l for x in ("[ERR]", "[WRN]", "Removing", "Scan Media", "cancel"))][:40]: print("LOG", l[:230])
