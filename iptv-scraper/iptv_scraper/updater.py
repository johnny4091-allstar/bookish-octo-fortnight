"""Self-updater: checks GitHub Releases and replaces the running exe (Windows)."""
import hashlib
import os
import re
import sys
import threading
import time

import requests

from . import __version__

REPO = os.environ.get("IPTV_UPDATE_REPO", "johnny4091-allstar/bookish-octo-fortnight")
API = "https://api.github.com"
ASSET = "iptv-scraper.exe"
TAG_PREFIX = "iptv-v"  # releases for this tool are tagged iptv-v1.2.3 (the repo also holds other projects)


def parse_version(text):
    m = re.search(r"(\d+)\.(\d+)\.(\d+)", text or "")
    return tuple(int(x) for x in m.groups()) if m else None


def _headers():
    h = {"Accept": "application/vnd.github+json", "User-Agent": "iptv-scraper-updater"}
    tok = os.environ.get("IPTV_UPDATE_TOKEN")  # only needed if the repo is private
    if tok:
        h["Authorization"] = f"Bearer {tok}"
    return h


def check(api=API, repo=REPO, current=__version__, timeout=10):
    """Return info about the newest release. Never raises."""
    info = {"current": current, "latest": None, "update_available": False, "error": None,
            "exe_url": None, "sha_url": None, "notes": ""}
    try:
        r = requests.get(f"{api}/repos/{repo}/releases", headers=_headers(),
                         params={"per_page": 30}, timeout=timeout)
        if r.status_code == 404:
            info["error"] = "No releases found (private repository? set IPTV_UPDATE_TOKEN)."
            return info
        r.raise_for_status()
        best = None
        for rel in r.json():
            v = parse_version(rel.get("tag_name", "")) if (rel.get("tag_name") or "").startswith(TAG_PREFIX) else None
            if v and not rel.get("draft") and not rel.get("prerelease") and (best is None or v > best[0]):
                best = (v, rel)
        if not best:
            info["error"] = "No IPTV Scraper releases published yet."
            return info
        v, rel = best
        assets = {a["name"]: a["url"] for a in rel.get("assets", [])}
        info.update(latest=".".join(map(str, v)), notes=(rel.get("body") or "")[:500],
                    exe_url=assets.get(ASSET), sha_url=assets.get(ASSET + ".sha256"),
                    update_available=v > (parse_version(current) or (0, 0, 0)))
        if info["update_available"] and not (info["exe_url"] and info["sha_url"]):
            info.update(update_available=False, error="Release is missing the exe or its checksum.")
    except (requests.RequestException, ValueError) as e:
        info["error"] = f"Could not check for updates: {e}"
    return info


def _download(url, dest, timeout=120):
    h = dict(_headers(), Accept="application/octet-stream")
    with requests.get(url, headers=h, stream=True, timeout=timeout) as r:
        r.raise_for_status()
        with open(dest, "wb") as f:
            for chunk in r.iter_content(1 << 20):
                f.write(chunk)


def apply_update(info, target, workdir=None):
    """Download, verify and swap `target` (path of the exe). Returns a message."""
    if not info.get("update_available"):
        return info.get("error") or "Already up to date."
    new = target + ".new"
    old = target + ".old"
    sha_file = target + ".sha256.tmp"
    try:
        _download(info["exe_url"], new)
        _download(info["sha_url"], sha_file)
        want = open(sha_file, encoding="utf-8").read().split()[0].lower()
        h = hashlib.sha256()
        with open(new, "rb") as f:
            for chunk in iter(lambda: f.read(1 << 20), b""):
                h.update(chunk)
        if h.hexdigest() != want:
            raise ValueError("checksum mismatch - download discarded")
        if os.path.exists(old):
            os.remove(old)
        os.replace(target, old)  # Windows allows renaming a running exe
        try:
            os.replace(new, target)
        except OSError:
            os.replace(old, target)  # roll back
            raise
    except (requests.RequestException, OSError, ValueError, IndexError) as e:
        for p in (new,):
            if os.path.exists(p):
                os.remove(p)
        log(f"update to {info.get('latest')} failed: {type(e).__name__}: {e}")
        return f"Update failed: {e}"
    finally:
        if os.path.exists(sha_file):
            os.remove(sha_file)
    return f"Updated to {info['latest']}. Close this window and start the app again."


def cleanup_old():
    """Remove the previous exe left behind by an update."""
    if getattr(sys, "frozen", False):
        try:
            os.remove(sys.executable + ".old")
        except OSError:
            pass


def can_self_update():
    return getattr(sys, "frozen", False) and sys.platform == "win32"


_cache = {"info": None, "at": 0.0}
CACHE_SECONDS = 600


def _store(info):
    _cache["info"], _cache["at"] = info, time.time()
    return info


def background_check():
    threading.Thread(target=lambda: _store(check()), daemon=True).start()


def cached(max_age=CACHE_SECONDS):
    """Last check result, or None if it is missing or older than max_age seconds."""
    if _cache["info"] is not None and time.time() - _cache["at"] <= max_age:
        return _cache["info"]
    return None


def fresh():
    """Check GitHub now (a release may have been published since the app started)."""
    return _store(check())


def log(msg):
    """Append to update.log in the data folder so a failed update can be diagnosed."""
    try:
        from .store import data_dir
        with open(os.path.join(data_dir(), "update.log"), "a", encoding="utf-8") as f:
            f.write(time.strftime("%Y-%m-%d %H:%M:%S ") + msg + "\n")
    except OSError:
        pass
