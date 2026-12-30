"""Helps the Betts.TV workflow publish.

release.py check <version> <branch>   stops a version that TVs wouldn't take, and prints the settings for the build
release.py page <notes>   the notes as Markdown
release.py info <apk> <version> <code> <notes> [tag]   prints what a TV needs to know about an app file
"""
import hashlib, json, os, re, sys, urllib.error, urllib.request

REPO = os.environ.get("GITHUB_REPOSITORY", "EthanBytes007/betts-tv-app")


def order(version):
    core, _, early = version.partition("-beta.")
    return [int(n) for n in core.split(".")] + [int(early) if early else float("inf")]


def read(address):
    try:
        return json.load(urllib.request.urlopen(address, timeout=30))
    except urllib.error.HTTPError as err:
        if err.code == 404:
            return {}
        raise


def check(version, branch, code, normal, early):
    """Returns the mistake, or None."""
    if not re.fullmatch(r"\d{1,2}\.\d{1,2}\.\d{1,2}(-beta\.\d{1,3})?", version):
        return "Write the version like 1.2.0, or 1.2.0-beta.1 for a beta"
    beta = "-beta" in version
    if not beta and branch != "main":
        return "A version for everyone comes from the main branch"
    if normal and order(version) <= order(normal["version"]):
        return f"Everyone already has {normal['version']}. Use a higher version."
    if beta and early.get("beta") and order(version) <= order(early["beta"]["version"]):
        return f"The newest beta is {early['beta']['version']}. Use a higher version."
    used = [entry["versionCode"] for entry in (normal, early.get("beta"), early.get("normal")) if entry]
    if used and code <= max(used):
        return f"Build number {code} isn't above {max(used)}, so TVs would refuse it"
    return None


def page(notes):
    """The notes for the release's page on GitHub. TVs get them as they were written."""
    lines = [line.strip() for line in notes.splitlines() if line.strip()]
    if not any(line.startswith("•") for line in lines):
        return notes
    return "\n".join("- " + line[1:].strip() if line.startswith("•") else f"\n### {line}\n" for line in lines).strip()


if __name__ == "__main__":
    if sys.argv[1] == "page":
        print(page(sys.argv[2]))
    elif sys.argv[1] == "check":
        version, branch = sys.argv[2].removeprefix("v"), sys.argv[3]
        # Two for each run: a beta comes with the normal version to go back to
        code = 2_000_000 + 2 * int(os.environ["GITHUB_RUN_NUMBER"])
        normal = read(f"https://github.com/{REPO}/releases/latest/download/version.json")
        early = read(f"https://raw.githubusercontent.com/{REPO}/channels/beta.json")
        mistake = check(version, branch, code, normal, early)
        if mistake:
            sys.exit(f"::error::{mistake}")
        print(f"RELEASE=v{version}\nJELLYFIN_VERSION={version}\nBETTS_VERSION_CODE={code}\nNORMAL={normal.get('version', '')}")
        print(f"BETA={'yes' if '-beta' in version else ''}")
    else:
        apk, version, code, notes = sys.argv[2:6]
        data = open(apk, "rb").read()
        info = {"versionCode": int(code), "version": version, "notes": notes, "apk": os.path.basename(apk), "size": len(data), "sha256": hashlib.sha256(data).hexdigest()}
        if len(sys.argv) > 6:
            info["tag"] = sys.argv[6]
        print(json.dumps(info, indent=2))
