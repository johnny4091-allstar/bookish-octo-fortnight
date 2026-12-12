"""Local web app: channel database, search, testing and M3U export."""
import base64
import hmac
import json
import re
import sys
import time
import threading
import webbrowser
from concurrent.futures import ThreadPoolExecutor, as_completed
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

import requests

from .cli import WORKERS, fastchannels_urls, make_session, test_stream
from .m3u import Channel, parse_epg_url, parse_m3u
from .store import Store
from . import updater
from .web_ui import PAGE

MAX_TEST = 5000
LOCAL_HOSTS = {"127.0.0.1", "localhost", "[::1]"}


class Jobs:
    """One background job at a time (refresh or test)."""

    def __init__(self):
        self.lock = threading.Lock()
        self.state = {"kind": None, "running": False, "total": 0, "done": 0, "ok": 0, "message": ""}
        self.cancel = threading.Event()

    def snapshot(self):
        with self.lock:
            return dict(self.state)

    def start(self, kind, target):
        with self.lock:
            if self.state["running"]:
                return False
            self.cancel.clear()
            self.state = {"kind": kind, "running": True, "total": 0, "done": 0, "ok": 0, "message": ""}
        threading.Thread(target=self._run, args=(target,), daemon=True).start()
        return True

    def _run(self, target):
        try:
            target(self)
        except Exception as e:  # report instead of dying silently
            self.update(message=f"Error: {e}")
        finally:
            self.update(running=False)

    def update(self, **kw):
        with self.lock:
            self.state.update(kw)

    def bump(self, ok):
        with self.lock:
            self.state["done"] += 1
            self.state["ok"] += 1 if ok else 0


def download(session, url, tries=3):
    last = None
    for _ in range(tries):
        try:
            r = session.get(url, timeout=(10, 180))
            r.raise_for_status()
            return r.text
        except requests.RequestException as e:
            last = e
    raise last


def refresh_job(store):
    def run(job):
        sources = [s for s in store.sources() if s["enabled"]]
        job.update(total=len(sources))
        session = make_session()
        failed = 0
        for s in sources:
            if job.cancel.is_set():
                break
            job.update(message=f"Downloading {s['name']} (large lists can take a minute)...")
            try:
                text = download(session, s["url"])
                channels = parse_m3u(text)
                if not channels:
                    start = " ".join(text[:80].split())
                    raise ValueError(f"Downloaded {len(text):,} characters but found no channels. "
                                     f"It starts with: {start!r}")
                store.replace_channels(s["id"], channels)
                if parse_epg_url(text):
                    store.set_epg_if_missing(s["id"], parse_epg_url(text))
                store.set_source_result(s["id"])
            except (requests.RequestException, ValueError) as e:
                failed += 1
                store.set_source_result(s["id"], str(e)[:300])
            job.bump(True)
        job.update(message="Sources refreshed." if not failed else
                   f"{failed} source(s) failed to download - see the red error under Sources.")
    return run


def test_job(store, q, group, status, limit, ids):
    def run(job):
        rows, _ = store.query(q, group, status, limit=limit, ids=ids)
        job.update(total=len(rows), message="Testing streams...")
        session = make_session()
        pending, pool = [], ThreadPoolExecutor(max_workers=WORKERS)
        futures = {pool.submit(test_stream, session, r["url"]): r["url"] for r in rows}
        try:
            for fut in as_completed(futures):
                good = fut.result()
                pending.append((futures[fut], "ok" if good else "dead"))
                job.bump(good)
                if len(pending) >= 25:
                    store.set_status(pending)
                    pending = []
                if job.cancel.is_set():
                    break
        finally:
            pool.shutdown(wait=False, cancel_futures=True)
            store.set_status(pending)
        job.update(message="Cancelled." if job.cancel.is_set() else "Test finished.")
    return run


def build_m3u(store, q, group, status):
    rows, _ = store.query(q, group, status, limit=1_000_000)
    epgs = ",".join(store.enabled_epgs())
    out = [f'#EXTM3U url-tvg="{epgs}"\r\n' if epgs else "#EXTM3U\r\n"]
    for r in rows:
        out.append(Channel(r["name"], r["url"], r["grp"], r["logo"], r["tvg_id"]).to_m3u().replace("\n", "\r\n"))
    return "".join(out)


def lan_addresses():
    """Best-effort list of this PC's LAN IPv4 addresses."""
    import socket
    found = set()
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as sk:
            sk.connect(("10.255.255.255", 1))  # no packet is sent; just picks the outgoing interface
            found.add(sk.getsockname()[0])
    except OSError:
        pass
    try:
        found.update(socket.gethostbyname_ex(socket.gethostname())[2])
    except OSError:
        pass
    return sorted(ip for ip in found if not ip.startswith("127."))


def make_handler(store, jobs, password=None):
    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *a):
            pass

        def _send(self, code, body, ctype="application/json", extra=None):
            data = body if isinstance(body, bytes) else body.encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", ctype)
            self.send_header("Content-Length", str(len(data)))
            self.send_header("X-Content-Type-Options", "nosniff")
            self.send_header("Cache-Control", "no-store")
            for k, v in (extra or {}).items():
                self.send_header(k, v)
            self.end_headers()
            self.wfile.write(data)

        def _json(self, obj, code=200):
            self._send(code, json.dumps(obj))

        def _host_ok(self):
            if password:  # remote mode: protected by the password instead of the Host check
                return True
            # local mode blocks DNS rebinding: only answer requests addressed to localhost
            host = self.headers.get("Host") or ""
            host = host.split("]")[0] + "]" if host.startswith("[") else host.rsplit(":", 1)[0]
            return host in LOCAL_HOSTS

        def _authed(self):
            if not password:
                return True
            try:
                kind, _, tok = (self.headers.get("Authorization") or "").partition(" ")
                given = base64.b64decode(tok).decode("utf-8").partition(":")[2]
                if kind.lower() == "basic" and hmac.compare_digest(given.encode(), password.encode()):
                    return True
            except ValueError:
                pass
            time.sleep(1)  # slow down guessing
            self._send(401, "Password required", "text/plain",
                       {"WWW-Authenticate": 'Basic realm="IPTV Scraper"'})
            return False

        def _params(self, qs):
            p = {k: v[0] for k, v in parse_qs(qs).items()}
            return (p.get("q", ""), p.get("group", ""), p.get("status", ""))

        def do_GET(self):
            if not self._host_ok():
                return self._send(403, "Forbidden", "text/plain")
            if not self._authed():
                return
            u = urlparse(self.path)
            if u.path == "/":
                return self._send(200, PAGE, "text/html; charset=utf-8")
            if u.path == "/api/state":
                return self._json({"sources": store.sources(), "groups": store.groups(),
                                   "stats": store.stats(), "job": jobs.snapshot(),
                                   "presets": store.presets()})
            if u.path == "/api/update":
                info = updater.cached() or updater.check()
                return self._json(dict(info, can_install=updater.can_self_update()))
            if u.path == "/api/channels":
                q, g, st = self._params(u.query)
                p = parse_qs(u.query)
                limit = min(int(p.get("limit", ["200"])[0]), 1000)
                offset = max(int(p.get("offset", ["0"])[0]), 0)
                rows, total = store.query(q, g, st, limit, offset)
                return self._json({"rows": rows, "total": total})
            if u.path == "/export.m3u":
                q, g, st = self._params(u.query)
                return self._send(200, build_m3u(store, q, g, st), "audio/x-mpegurl; charset=utf-8",
                                  {"Content-Disposition": 'attachment; filename="playlist.m3u"'})
            self._send(404, "Not found", "text/plain")

        def do_POST(self):
            if not self._host_ok():
                return self._send(403, "Forbidden", "text/plain")
            if not self._authed():
                return
            if not (self.headers.get("Content-Type") or "").startswith("application/json"):
                return self._send(415, "JSON only", "text/plain")  # blocks cross-site form posts
            try:
                n = int(self.headers.get("Content-Length") or 0)
                body = json.loads(self.rfile.read(min(n, 1_000_000)) or b"{}")
            except ValueError:
                return self._json({"error": "bad json"}, 400)
            path = urlparse(self.path).path

            if path == "/api/sources":
                url = str(body.get("url", "")).strip()
                epg = None
                if body.get("fastchannels"):
                    url, epg = fastchannels_urls(str(body["fastchannels"]).strip(),
                                                 str(body.get("feed", "")).strip() or None)
                if not re.match(r"https?://", url):
                    return self._json({"error": "URL must start with http:// or https://"}, 400)
                if body.get("epg") and re.match(r"https?://", str(body["epg"])):
                    epg = str(body["epg"])
                name = str(body.get("name", "")).strip() or url
                return self._json({"id": store.add_source(name[:100], url, epg)})
            m = re.fullmatch(r"/api/sources/(\d+)/(delete|enable|disable)", path)
            if m:
                sid, act = int(m.group(1)), m.group(2)
                if act == "delete":
                    store.delete_source(sid)
                else:
                    store.set_enabled(sid, act == "enable")
                return self._json({"ok": True})
            if path == "/api/refresh":
                return self._json({"started": jobs.start("refresh", refresh_job(store))})
            if path == "/api/test":
                limit = max(1, min(int(body.get("limit", 500)), MAX_TEST))
                ids = [int(i) for i in body.get("ids", [])][:MAX_TEST] or None
                run = test_job(store, str(body.get("q", "")), str(body.get("group", "")),
                               str(body.get("status", "")), limit, ids)
                return self._json({"started": jobs.start("test", run)})
            if path == "/api/update/apply":
                if not updater.can_self_update():
                    return self._json({"message": "Updating in place only works for the Windows .exe."})
                info = updater.check()
                msg = updater.apply_update(info, sys.executable)
                return self._json({"message": msg})
            if path == "/api/cancel":
                jobs.cancel.set()
                return self._json({"ok": True})
            self._send(404, "Not found", "text/plain")

    return Handler


def serve(port=8765, open_browser=True, store=None, host="127.0.0.1", password=None):
    store = store or Store()
    jobs = Jobs()
    if host not in ("127.0.0.1", "localhost", "::1") and not password:
        raise SystemExit("Refusing to listen on a network address without a password. "
                         "Add --password YOUR_PASSWORD (or set IPTV_PASSWORD).")
    for p in range(port, port + 20):
        try:
            httpd = ThreadingHTTPServer((host, p), make_handler(store, jobs, password))
            break
        except OSError:
            continue
    else:
        raise SystemExit("No free port found.")
    httpd.daemon_threads = True
    if store.stats()["total"] == 0:  # first run: fetch channels without waiting for a click
        jobs.start("refresh", refresh_job(store))
    updater.cleanup_old()
    updater.background_check()
    port = httpd.server_address[1]
    url = f"http://127.0.0.1:{port}/"
    print(f"IPTV Scraper is running at {url}\nClose this window to quit.")
    if host not in ("127.0.0.1", "localhost", "::1"):
        print(f"Remote access is ON (port {port}). Sign in with any user name and your password.")
        print("From another device on your Wi-Fi/LAN, open:")
        for ip in lan_addresses() or ["<your-PC-ip>"]:
            print(f"    http://{ip}:{port}/")
        print("If that does not load, Windows Firewall is probably blocking it. Close this app and run:")
        print(f"    iptv-scraper.exe --open-firewall --port {port}")
        print("(it asks for administrator permission), then start the app again.")
        print("Outside your home network: use Tailscale (plain HTTP, so avoid raw port forwarding).")
    if open_browser:
        def _open():
            if not webbrowser.open(url):
                print(f"Could not open a browser automatically. Open this address yourself: {url}")
        threading.Timer(0.5, _open).start()
    try:
        httpd.serve_forever()
    except KeyboardInterrupt:
        pass
    return httpd
