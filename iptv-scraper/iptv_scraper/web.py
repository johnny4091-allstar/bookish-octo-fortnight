"""Local web app: channel database, search, testing and M3U export."""
import base64
import hmac
import json
import re
import sys
import time
import threading
import uuid
import webbrowser
from concurrent.futures import ThreadPoolExecutor, as_completed
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, quote, urlparse

import requests

from .cli import WORKERS, check_stream, fastchannels_urls, firewall_request, make_session
from . import icon as appicon
from .m3u import Channel, parse_epg_url, parse_m3u
from .store import Store
from . import __version__, autostart, settings, updater, xtream, xtream_server
from .web_ui import PAGE

MAX_TEST = 5000
MAX_BODY = 64 * 1024 * 1024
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


def friendly_error(e):
    """Short plain-English reason for a failed download."""
    if isinstance(e, requests.HTTPError) and e.response is not None:
        code = e.response.status_code
        hint = {404: "the link no longer exists", 403: "access was refused", 429: "too many requests, try later",
                401: "a login is required"}.get(code, "the server returned an error")
        return f"The server answered {code}: {hint}."
    if isinstance(e, requests.Timeout):
        return "The server took too long to answer. Try again in a minute."
    if isinstance(e, requests.exceptions.SSLError):
        return "A secure connection could not be made (check the PC's date and any antivirus web shield)."
    if isinstance(e, requests.ConnectionError):
        return "Could not connect. Check the link and your internet connection or firewall."
    return str(e)[:300]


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


def _refresh_one(store, session, s):
    """Download one source into the database. Raises on failure."""
    if s["type"] == "xtream":
        _, cfg = store.source_config(s["id"])
        store.set_snapshot(s["id"], xtream.fetch_account(session, cfg["host"], cfg["username"], cfg["password"]))
        channels = xtream.fetch_channels(session, cfg["host"], cfg["username"], cfg["password"],
                                         live=cfg.get("live", True), movies=cfg.get("movies", False))
        if not channels:
            raise ValueError("The account signed in but returned no channels for the selected content types.")
        store.replace_channels(s["id"], channels)
        return
    text = download(session, s["url"])
    channels = parse_m3u(text)
    if not channels:
        start = " ".join(text[:80].split())
        raise ValueError(f"Downloaded {len(text):,} characters but found no channels. It starts with: {start!r}")
    store.replace_channels(s["id"], channels)
    if parse_epg_url(text):
        store.set_epg_if_missing(s["id"], parse_epg_url(text))


def refresh_job(store, only=None):
    def run(job):
        # uploaded files have no address to re-download, so they are skipped
        sources = [s for s in store.sources()
                   if s["enabled"] and s["type"] != "file" and (only is None or s["id"] == only)]
        job.update(total=len(sources))
        session = make_session()
        failed = 0
        for s in sources:
            if job.cancel.is_set():
                break
            job.update(message=f"Downloading {s['name']} (large lists can take a minute)...")
            try:
                _refresh_one(store, session, s)
                store.set_source_result(s["id"])
            except (requests.RequestException, ValueError, xtream.XtreamError) as e:
                failed += 1
                store.set_source_result(s["id"], friendly_error(e) if isinstance(e, requests.RequestException)
                                        else str(e)[:300])
            job.bump(True)
        job.update(message="Sources refreshed." if not failed else
                   f"{failed} source(s) failed to download - see the red error under Sources.")
    return run


def test_job(store, q, group, status, limit, ids, kind=""):
    def run(job):
        rows, _ = store.query(q, group, status, limit=limit, ids=ids, kind=kind)
        job.update(total=len(rows), message="Testing streams...")
        session = make_session()
        pending, unsure, pool = [], [], ThreadPoolExecutor(max_workers=WORKERS)
        futures = {pool.submit(check_stream, session, r["url"]): r["url"] for r in rows}
        try:
            for fut in as_completed(futures):
                good, why = fut.result()
                if good is None:  # inconclusive: never call it dead; undo an earlier wrong "dead"
                    unsure.append((futures[fut], why))
                else:
                    pending.append((futures[fut], "ok" if good else "dead", "" if good else why))
                job.bump(bool(good))
                if len(pending) >= 25:
                    store.set_status(pending)
                    pending = []
                if job.cancel.is_set():
                    break
        finally:
            pool.shutdown(wait=False, cancel_futures=True)
            store.set_status(pending)
            store.clear_dead(unsure)
        job.update(message="Cancelled." if job.cancel.is_set() else "Test finished.")
    return run


def build_m3u(store, q, group, status, kind=""):
    rows, _ = store.query(q, group, status, limit=1_000_000, kind=kind)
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


class Controller:
    """Lets the web page read/change saved settings and restart or quit the server."""

    def __init__(self):
        self.httpd = None
        self.port = None
        self.remote_now = False
        self.cli_override = False
        self.quitting = False
        self.relaunch = False

    def public(self):
        st = settings.load()
        return {
            "version": __version__, "remote": st["remote"], "has_password": bool(st["pw_hash"]),
            "open_browser": st["open_browser"], "port": self.port, "remote_now": self.remote_now,
            "cli_override": self.cli_override, "addresses": lan_addresses() if self.remote_now else [],
            "autostart": {"supported": autostart.supported(),
                          "enabled": autostart.is_enabled() if autostart.supported() else False},
            "playlist_key": settings.playlist_key(),
            "xt_user": settings.xtream_login()[0], "xt_pass": settings.xtream_login()[1],
            "firewall_supported": sys.platform == "win32", "min_password": settings.MIN_PASSWORD,
        }

    def update(self, body):
        st = settings.load()
        pw = body.get("password")
        if pw is not None and pw != "":
            pw = str(pw)
            if not settings.MIN_PASSWORD <= len(pw) <= 128:
                return {"error": f"Password must be {settings.MIN_PASSWORD}-128 characters."}
            settings.set_password(st, pw)
        if "open_browser" in body:
            st["open_browser"] = bool(body["open_browser"])
        if "remote" in body:
            st["remote"] = bool(body["remote"])
        if st["remote"] and not st["pw_hash"]:
            return {"error": "Set a password before turning on remote access."}
        settings.save(st)
        self._restart_soon()
        return {"ok": True}

    def _restart_soon(self):
        def go():
            time.sleep(0.4)  # let the response go out first
            if self.httpd:
                self.httpd.shutdown()
        threading.Thread(target=go, daemon=True).start()

    def restart_app(self):
        """Stop serving, then start the (just updated) exe again; see serve()."""
        self.relaunch = True
        self._restart_soon()

    def quit(self):
        self.quitting = True
        self._restart_soon()


def relaunch_args(argv, port):
    """Arguments for the restarted app: same options, same port, no browser pop-up."""
    out, skip = [], False
    for a in argv:
        if skip:
            skip = False
        elif a == "--port":
            skip = True
        elif not a.startswith("--port=") and a not in ("--update", "--check-update"):
            out.append(a)
    out += ["--port", str(port)]
    if "--background" not in out:
        out.append("--background")
    return out


def relaunch():
    """Start a fresh copy of this exe, detached from this process."""
    import subprocess
    env = dict(os.environ)
    env.pop("_MEIPASS2", None)
    env["PYINSTALLER_RESET_ENVIRONMENT"] = "1"  # new copy unpacks itself instead of borrowing ours
    flags = 0
    if sys.platform == "win32":
        flags = 0x00000008 | 0x00000200 | 0x08000000  # DETACHED_PROCESS | NEW_PROCESS_GROUP | NO_WINDOW
    try:
        subprocess.Popen([sys.executable] + relaunch_args(sys.argv[1:], _CURRENT_PORT[0]),
                         env=env, creationflags=flags, close_fds=True,
                         stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        updater.log("restarted after update")
    except OSError as e:
        updater.log(f"restart after update failed: {e}")
        raise


_CURRENT_PORT = [8765]


def make_handler(store, jobs, password=None, ctl=None):
    if password is None or callable(password):
        check = password
    else:
        check = lambda given: hmac.compare_digest(given.encode(), password.encode())
    protected = check is not None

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
            if protected:  # remote mode: protected by the password instead of the Host check
                return True
            # local mode blocks DNS rebinding: only answer requests addressed to localhost
            host = self.headers.get("Host") or ""
            host = host.split("]")[0] + "]" if host.startswith("[") else host.rsplit(":", 1)[0]
            return host in LOCAL_HOSTS

        def _authed(self):
            if not protected:
                return True
            try:
                kind, _, tok = (self.headers.get("Authorization") or "").partition(" ")
                given = base64.b64decode(tok).decode("utf-8").partition(":")[2]
                if kind.lower() == "basic" and check(given):
                    return True
            except ValueError:
                pass
            time.sleep(1)  # slow down guessing
            self._send(401, "Password required", "text/plain",
                       {"WWW-Authenticate": 'Basic realm="IPTV Scraper"'})
            return False

        def _redirect(self, url):
            self.send_response(302)
            self.send_header("Location", url)
            self.send_header("Content-Length", "0")
            self.end_headers()

        def _xtream(self, kind, p):
            """IPTV-app (Xtream Codes style) requests: they carry their own username and password."""
            if not xtream_server.creds_ok(p.get("username", ""), p.get("password", "")):
                time.sleep(1)  # slow down guessing
                if kind == "/player_api.php":
                    return self._json({"user_info": {"auth": 0, "status": "Disabled"}})
                return self._send(403, "Forbidden", "text/plain")
            hosthdr = self.headers.get("Host") or "127.0.0.1"
            host, _, port = hosthdr.rpartition(":") if ":" in hosthdr else (hosthdr, "", "80")
            base = "http://" + hosthdr
            if kind in ("/player_api.php", "/panel_api.php"):
                return self._json(xtream_server.api(store, p, host, port))
            if kind == "/get.php":
                return self._send(200, xtream_server.playlist(store, base, p["username"], p["password"]),
                                  "audio/x-mpegurl; charset=utf-8")
            if kind == "/xmltv.php":
                epgs = store.enabled_epgs()
                if epgs:
                    return self._redirect(epgs[0])
                return self._send(200, '<?xml version="1.0" encoding="UTF-8"?><tv></tv>', "application/xml")
            row = store.channel(int(p["id"]))
            if not row or not row["url"].lower().startswith(("http://", "https://")):
                return self._send(404, "Not found", "text/plain")
            return self._redirect(row["url"])

        def _key_ok(self, qs):
            """IPTV apps can't type a password: a secret key in the playlist link works for /export.m3u only."""
            given = parse_qs(qs).get("key", [""])[0]
            want = settings.load()["playlist_key"]
            return bool(want) and bool(given) and hmac.compare_digest(given.encode(), want.encode())

        def _params(self, qs):
            p = {k: v[0] for k, v in parse_qs(qs).items()}
            return (p.get("q", ""), p.get("group", ""), p.get("status", ""), p.get("kind", ""))

        def do_GET(self):
            if not self._host_ok():
                return self._send(403, "Forbidden", "text/plain")
            u = urlparse(self.path)
            xt = xtream_server.parse(u.path, u.query)
            if xt:
                return self._xtream(*xt)
            if not (u.path == "/export.m3u" and self._key_ok(u.query)) and not self._authed():
                return
            if u.path == "/":
                return self._send(200, PAGE, "text/html; charset=utf-8")
            if u.path == "/api/state":
                return self._json({"sources": store.sources(), "groups": store.groups(),
                                   "stats": store.stats(), "job": jobs.snapshot(),
                                   "presets": store.presets()})
            if u.path == "/favicon.ico":
                return self._send(200, appicon.ico(), "image/x-icon", {"Cache-Control": "max-age=86400"})
            if u.path == "/api/settings" and ctl:
                return self._json(ctl.public())
            if u.path == "/api/update":
                info = updater.fresh() if "fresh" in parse_qs(u.query) else (updater.cached() or updater.fresh())
                return self._json(dict(info, can_install=updater.can_self_update()))
            if u.path == "/api/channels":
                q, g, st, kd = self._params(u.query)
                p = parse_qs(u.query)
                limit = min(int(p.get("limit", ["200"])[0]), 1000)
                offset = max(int(p.get("offset", ["0"])[0]), 0)
                rows, total = store.query(q, g, st, limit, offset, kind=kd)
                return self._json({"rows": rows, "total": total})
            if u.path == "/export.m3u":
                q, g, st, kd = self._params(u.query)
                return self._send(200, build_m3u(store, q, g, st, kd), "audio/x-mpegurl; charset=utf-8",
                                  {"Content-Disposition": 'attachment; filename="playlist.m3u"'})
            if u.path == "/channel.m3u":  # one channel as a playlist: opens in the default player
                try:
                    ch = store.channel(int(parse_qs(u.query).get("id", ["0"])[0]))
                except ValueError:
                    ch = None
                if not ch:
                    return self._send(404, "Not found", "text/plain")
                one = Channel(ch["name"], ch["url"], ch["grp"], ch["logo"], ch["tvg_id"]).to_m3u()
                name = re.sub(r"[^A-Za-z0-9 ._-]", "_", ch["name"])[:60] or "channel"
                return self._send(200, "#EXTM3U\r\n" + one.replace("\n", "\r\n"), "audio/x-mpegurl; charset=utf-8",
                                  {"Content-Disposition": f'attachment; filename="{name}.m3u"'})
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
                if n > MAX_BODY:
                    return self._json({"error": "That file is too large (limit 64 MB)."}, 413)
                body = json.loads(self.rfile.read(n) or b"{}")
            except ValueError:
                return self._json({"error": "bad json"}, 400)
            path = urlparse(self.path).path

            if path == "/api/xtream":
                user, pw = str(body.get("username", "")).strip(), str(body.get("password", ""))
                if not user or not pw:
                    return self._json({"error": "Enter the user name and password from your provider."}, 400)
                live, movies = bool(body.get("live", True)), bool(body.get("movies", False))
                if not (live or movies):
                    return self._json({"error": "Choose at least one of Live TV or Movies."}, 400)
                try:
                    base = xtream.normalize_host(str(body.get("host", "")))
                    snap = xtream.fetch_account(make_session(), base, user, pw)
                except xtream.XtreamError as e:
                    return self._json({"error": str(e)}, 400)
                hostport = urlparse(base).netloc
                cfg = {"host": base, "username": user, "password": pw, "live": live, "movies": movies}
                sid = store.add_source(str(body.get("name", "")).strip()[:100] or f"Xtream {user}@{hostport}",
                                       f"xtream://{quote(user, safe='')}@{hostport}", None, "xtream", cfg)
                store.update_config(sid, **cfg)
                store.set_snapshot(sid, snap)
                return self._json({"id": sid, "snapshot": snap,
                                   "started": jobs.start("refresh", refresh_job(store, only=sid))})
            m = re.fullmatch(r"/api/xtream/(\d+)/(snapshot|options)", path)
            if m:
                sid, act = int(m.group(1)), m.group(2)
                kind, cfg = store.source_config(sid)
                if kind != "xtream":
                    return self._json({"error": "Not an Xtream account."}, 404)
                if act == "options":
                    live, movies = bool(body.get("live", cfg.get("live"))), bool(body.get("movies", cfg.get("movies")))
                    if not (live or movies):
                        return self._json({"error": "Choose at least one of Live TV or Movies."}, 400)
                    store.update_config(sid, live=live, movies=movies)
                    return self._json({"ok": True})
                try:
                    snap = xtream.fetch_account(make_session(), cfg["host"], cfg["username"], cfg["password"])
                except xtream.XtreamError as e:
                    return self._json({"error": str(e)}, 400)
                store.set_snapshot(sid, snap)
                return self._json({"snapshot": snap})
            if path == "/api/sources/file":
                content = str(body.get("content", ""))
                channels = parse_m3u(content)
                if not channels:
                    return self._json({"error": "No channels were found in that file. Is it an .m3u playlist?"}, 400)
                name = str(body.get("name", "")).strip()[:100] or "Uploaded playlist"
                sid = store.add_source(name, f"file://{uuid.uuid4().hex}", parse_epg_url(content), "file")
                store.replace_channels(sid, channels)
                store.set_source_result(sid)
                return self._json({"id": sid, "count": len(channels)})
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
                only = body.get("id")
                return self._json({"started": jobs.start("refresh", refresh_job(
                    store, only=int(only) if str(only).isdigit() else None))})
            if path == "/api/test":
                limit = max(1, min(int(body.get("limit", 500)), MAX_TEST))
                ids = [int(i) for i in body.get("ids", [])][:MAX_TEST] or None
                run = test_job(store, str(body.get("q", "")), str(body.get("group", "")),
                               str(body.get("status", "")), limit, ids, str(body.get("kind", "")))
                return self._json({"started": jobs.start("test", run)})
            if path == "/api/update/apply":
                if not updater.can_self_update():
                    return self._json({"message": "Updating in place only works for the Windows .exe."})
                info = updater.fresh()
                msg = updater.apply_update(info, sys.executable)
                done = msg.startswith("Updated")
                if done and ctl:
                    msg = f"Updated to {info['latest']}. Restarting..."
                    ctl.restart_app()
                return self._json({"message": msg, "restarting": bool(done and ctl)})
            if ctl and path == "/api/settings":
                res = ctl.update(body)
                return self._json(res, 400 if "error" in res else 200)
            if ctl and path == "/api/settings/xtream-login":
                user = body.get("username")
                if user is not None and not xtream_server.USER_RE.match(str(user)):
                    return self._json({"error": "Username: 3-32 letters, numbers, dot, dash or underscore."}, 400)
                u2, p2 = settings.xtream_login(str(user) if user is not None else None,
                                               bool(body.get("new_password")))
                return self._json({"xt_user": u2, "xt_pass": p2})
            if ctl and path == "/api/settings/playlist-key":
                return self._json({"playlist_key": settings.playlist_key(new=True)})
            if ctl and path == "/api/settings/autostart":
                try:
                    autostart.set_enabled(bool(body.get("enabled")))
                except OSError as e:
                    return self._json({"error": str(e)}, 400)
                return self._json({"ok": True})
            if ctl and path == "/api/settings/firewall":
                ok, msg = firewall_request(ctl.port or 8765)
                return self._json({"ok": ok, "message": msg})
            if ctl and path == "/api/quit":
                ctl.quit()
                return self._json({"ok": True})
            if path == "/api/cancel":
                jobs.cancel.set()
                return self._json({"ok": True})
            self._send(404, "Not found", "text/plain")

    return Handler


def _is_local(host):
    return host in (None, "127.0.0.1", "localhost", "::1")


def serve(port=None, open_browser=None, store=None, host=None, password=None, background=False):
    """Run the web app. Saved settings decide remote access unless --host/--password override them."""
    store = store or Store()
    jobs = Jobs()
    ctl = Controller()
    updater.cleanup_old()
    updater.background_check()
    first = True
    while True:
        st = settings.load()
        cli_remote = not _is_local(host)
        remote = cli_remote or (host is None and st["remote"])
        if remote:
            if cli_remote and password:
                check = password
            elif st["pw_hash"]:
                check = lambda given, st=st: settings.check_password(st, given)
            else:
                raise SystemExit("Refusing to listen on a network address without a password. "
                                 "Set one in Settings, or add --password YOUR_PASSWORD.")
        else:
            check = None
        bind_host = host if cli_remote else ("0.0.0.0" if remote else "127.0.0.1")
        start = port or st["port"]
        httpd = None
        for p in range(start, start + 20):
            try:
                httpd = ThreadingHTTPServer((bind_host, p), make_handler(store, jobs, check, ctl))
                break
            except OSError:
                continue
        if httpd is None:
            raise SystemExit("No free port found.")
        httpd.daemon_threads = True
        ctl.httpd, ctl.port, ctl.remote_now = httpd, httpd.server_address[1], remote
        ctl.cli_override = cli_remote
        _CURRENT_PORT[0] = ctl.port
        if first and store.stats()["total"] == 0:  # first run: fetch channels without waiting for a click
            jobs.start("refresh", refresh_job(store))
        url = f"http://127.0.0.1:{ctl.port}/"
        print(f"IPTV Scraper {__version__} is running at {url}")
        if remote:
            print(f"Remote access is ON (port {ctl.port}); a password is required. From another device open:")
            for ip in lan_addresses() or ["<your-PC-ip>"]:
                print(f"    http://{ip}:{ctl.port}/")
            print("This is plain HTTP: for use outside your home, connect through Tailscale or an HTTPS tunnel.")
        print("Close this window, or use Settings > Quit, to stop.")
        want_browser = st["open_browser"] if open_browser is None else open_browser
        if first and want_browser and not background:
            def _open():
                if not webbrowser.open(url):
                    print(f"Could not open a browser automatically. Open this address yourself: {url}")
            threading.Timer(0.5, _open).start()
        first = False
        try:
            httpd.serve_forever()
        except KeyboardInterrupt:
            ctl.quitting = True
        finally:
            httpd.server_close()
        if ctl.relaunch:
            relaunch()  # the port was just released, so the new copy gets the same address
            return httpd
        if ctl.quitting:
            return httpd
