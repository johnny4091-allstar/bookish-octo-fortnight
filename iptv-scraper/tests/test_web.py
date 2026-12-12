import json, os, sys, threading, tempfile
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
sys.path.insert(0, os.path.dirname(os.path.dirname(__file__)))
os.environ["NO_PROXY"] = os.environ["no_proxy"] = "127.0.0.1,localhost"
import requests
from iptv_scraper.store import Store
from iptv_scraper import web


class Fake(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def do_GET(self):
        port = self.server.server_address[1]
        if self.path == "/list.m3u":
            body = (f'#EXTM3U\n#EXTINF:-1 group-title="News",Good News\nhttp://127.0.0.1:{port}/ok.m3u8\n'
                    f'#EXTINF:-1 group-title="News",Dead News\nhttp://127.0.0.1:{port}/missing\n'
                    f'#EXTINF:-1 group-title="Music",<b>Tunes</b>\nhttp://127.0.0.1:{port}/ok2.m3u8\n')
            self.send_response(200); self.end_headers(); self.wfile.write(body.encode())
        elif self.path.startswith("/ok"):
            self.send_response(200); self.end_headers(); self.wfile.write(b"#EXTM3U\n#EXTINF:1,x\nseg.ts\n")
        else:
            self.send_response(404); self.end_headers()


def start(handler, port=0):
    s = ThreadingHTTPServer(("127.0.0.1", port), handler)
    threading.Thread(target=s.serve_forever, daemon=True).start()
    return s


def test_full_flow():
    fake = start(Fake)
    store = Store(os.path.join(tempfile.mkdtemp(), "t.db"))
    for s in store.sources():
        store.delete_source(s["id"])
    store.add_source("fake", f"http://127.0.0.1:{fake.server_address[1]}/list.m3u")
    jobs = web.Jobs()
    app = start(web.make_handler(store, jobs))
    base = f"http://127.0.0.1:{app.server_address[1]}"
    post = lambda p, b: requests.post(base + p, json=b).json()

    import time
    def wait():
        for _ in range(100):
            if not requests.get(base + "/api/state").json()["job"]["running"]:
                return
            time.sleep(0.1)
        raise AssertionError("job stuck")

    assert "IPTV Scraper" in requests.get(base + "/").text
    assert post("/api/refresh", {})["started"]; wait()
    r = requests.get(base + "/api/channels?q=news").json()
    assert r["total"] == 2
    assert post("/api/test", {"limit": 100})["started"]; wait()
    st = {c["name"]: c["status"] for c in requests.get(base + "/api/channels").json()["rows"]}
    assert st == {"Good News": "ok", "Dead News": "dead", "<b>Tunes</b>": "ok"}
    m3u = requests.get(base + "/export.m3u?status=ok").text
    assert "Good News" in m3u and "Dead News" not in m3u and m3u.startswith("#EXTM3U")
    assert requests.get(base + "/api/channels?q=100%25").json()["total"] == 0  # LIKE wildcard escaped
    # fastchannels source helper
    sid = post("/api/sources", {"fastchannels": "nas", "feed": "news"})["id"]
    assert [s for s in store.sources() if s["id"] == sid][0]["epg"] == "http://nas:5523/feeds/news/epg.xml"
    assert "error" in post("/api/sources", {"url": "file:///etc/passwd"})


def test_rejects_foreign_host_and_form_posts():
    store = Store(os.path.join(tempfile.mkdtemp(), "t.db"))
    app = start(web.make_handler(store, web.Jobs()))
    base = f"http://127.0.0.1:{app.server_address[1]}"
    assert requests.get(base + "/api/state", headers={"Host": "evil.example"}).status_code == 403
    assert requests.post(base + "/api/refresh", data="x=1").status_code == 415


def test_refresh_reports_non_playlist():
    class Junk(BaseHTTPRequestHandler):
        def log_message(self, *a): pass
        def do_GET(self):
            self.send_response(200); self.end_headers(); self.wfile.write(b"<html>Blocked by firewall</html>")
    junk = start(Junk)
    store = Store(os.path.join(tempfile.mkdtemp(), "j.db"))
    for s in store.sources():
        store.delete_source(s["id"])
    store.add_source("junk", f"http://127.0.0.1:{junk.server_address[1]}/x.m3u")
    jobs = web.Jobs(); jobs.start("refresh", web.refresh_job(store))
    import time
    while jobs.snapshot()["running"]:
        time.sleep(0.05)
    err = store.sources()[0]["error"]
    assert "no channels" in err and "Blocked by firewall" in err
    assert "failed" in jobs.snapshot()["message"]


def test_defaults_and_presets():
    store = Store(os.path.join(tempfile.mkdtemp(), "p.db"))
    assert {s["name"][:8] for s in store.sources()} == {"iptv-org", "Free-TV "}
    pre = store.presets()
    assert pre[0]["added"] and not pre[1]["added"] and len(pre) > 20  # Free-TV is already a default
    assert all(p["url"].startswith("https://") and p["group"] for p in pre) and len({p["url"] for p in pre}) == len(pre)
    app = start(web.make_handler(store, web.Jobs()))
    base = f"http://127.0.0.1:{app.server_address[1]}"
    r = requests.post(base + "/api/sources", json={"name": pre[1]["name"], "url": pre[1]["url"], "epg": pre[1]["epg"]})
    assert "id" in r.json()
    st = requests.get(base + "/api/state").json()
    assert [p["added"] for p in st["presets"]][:3] == [True, True, False]
    assert [s for s in st["sources"] if s["url"] == pre[1]["url"]][0]["epg"] == pre[1]["epg"]


def test_password_protection_and_remote_guard():
    import pytest
    store = Store(os.path.join(tempfile.mkdtemp(), "a.db"))
    app = start(web.make_handler(store, web.Jobs(), password="s3cret"))
    base = f"http://127.0.0.1:{app.server_address[1]}"
    r = requests.get(base + "/api/state", headers={"Host": "my.example.com"})
    assert r.status_code == 401 and "Basic" in r.headers["WWW-Authenticate"]
    assert requests.get(base + "/api/state", auth=("me", "wrong")).status_code == 401
    ok = requests.get(base + "/api/state", auth=("me", "s3cret"), headers={"Host": "my.example.com"})
    assert ok.status_code == 200
    assert requests.post(base + "/api/refresh", json={}).status_code == 401
    with pytest.raises(SystemExit):
        web.serve(port=8990, open_browser=False, store=store, host="0.0.0.0")


def test_epg_from_header_and_dead_source_cleanup():
    from iptv_scraper.m3u import parse_epg_url
    assert parse_epg_url('#EXTM3U url-tvg="http://a/x.xml.gz,http://b"\n#EXTINF:-1,x\nhttp://s') == "http://a/x.xml.gz"
    assert parse_epg_url('#EXTM3U x-tvg-url="http://c/y.xml"\n') == "http://c/y.xml"
    assert parse_epg_url("#EXTM3U\n") is None
    path = os.path.join(tempfile.mkdtemp(), "d.db")
    st = Store(path)
    st.add_source("dead", "https://i.mjh.nz/PlutoTV/us.m3u8")
    st.add_source("custom", "https://example.com/mine.m3u8")
    st2 = Store(path)
    names = {s["name"] for s in st2.sources()}
    assert "dead" not in names and "custom" in names


def _wait(fn, timeout=8):
    import time
    end = time.time() + timeout
    while time.time() < end:
        try:
            if fn():
                return True
        except requests.RequestException:
            pass
        time.sleep(0.1)
    return False


def test_remote_access_is_saved_and_toggles_live(monkeypatch):
    import socket
    from iptv_scraper import settings
    monkeypatch.setenv("IPTV_DATA_DIR", tempfile.mkdtemp())
    with socket.socket() as sk:
        sk.bind(("127.0.0.1", 0)); port = sk.getsockname()[1]
    store = Store(os.path.join(tempfile.mkdtemp(), "r.db"))
    t = threading.Thread(target=lambda: web.serve(port=port, open_browser=False, store=store), daemon=True)
    t.start()
    base = f"http://127.0.0.1:{port}"
    assert _wait(lambda: requests.get(base + "/api/settings").status_code == 200)
    s = requests.get(base + "/api/settings").json()
    assert s["remote"] is False and s["remote_now"] is False and s["has_password"] is False
    # remote needs a password first; weak ones are rejected
    assert requests.post(base + "/api/settings", json={"remote": True}).status_code == 400
    assert requests.post(base + "/api/settings", json={"remote": True, "password": "short"}).status_code == 400
    assert requests.post(base + "/api/settings", json={"remote": True, "password": "long enough pw"}).json() == {"ok": True}
    # server rebinds with the password required, and the choice is saved to disk
    assert _wait(lambda: requests.get(base + "/api/settings").status_code == 401)
    saved = settings.load()
    assert saved["remote"] is True and saved["pw_hash"] and "long enough pw" not in json.dumps(saved)
    auth = ("me", "long enough pw")
    assert requests.get(base + "/api/settings", auth=auth).json()["remote_now"] is True
    assert requests.get(base + "/api/settings", auth=("me", "wrong")).status_code == 401
    # turn it off again, without restarting the app
    assert requests.post(base + "/api/settings", json={"remote": False}, auth=auth).json() == {"ok": True}
    assert _wait(lambda: requests.get(base + "/api/settings").status_code == 200)
    assert requests.get(base + "/api/settings").json()["remote_now"] is False
    assert settings.load()["remote"] is False
    # quit stops the server loop
    requests.post(base + "/api/quit", json={})
    t.join(timeout=8)
    assert not t.is_alive()


def test_saved_remote_setting_applies_on_next_start(monkeypatch):
    import socket
    from iptv_scraper import settings
    monkeypatch.setenv("IPTV_DATA_DIR", tempfile.mkdtemp())
    st = settings.load(); settings.set_password(st, "saved password"); st["remote"] = True; settings.save(st)
    with socket.socket() as sk:
        sk.bind(("127.0.0.1", 0)); port = sk.getsockname()[1]
    store = Store(os.path.join(tempfile.mkdtemp(), "s.db"))
    t = threading.Thread(target=lambda: web.serve(port=port, open_browser=False, store=store), daemon=True)
    t.start()
    base = f"http://127.0.0.1:{port}"
    assert _wait(lambda: requests.get(base + "/api/settings").status_code == 401)  # remote on, no flags needed
    assert requests.get(base + "/api/settings", auth=("x", "saved password")).status_code == 200
    requests.post(base + "/api/quit", json={}, auth=("x", "saved password"))
    t.join(timeout=8)


def test_favicon_is_served():
    store = Store(os.path.join(tempfile.mkdtemp(), "f.db"))
    app = start(web.make_handler(store, web.Jobs()))
    r = requests.get(f"http://127.0.0.1:{app.server_address[1]}/favicon.ico")
    assert r.status_code == 200 and r.content[:4] == b"\x00\x00\x01\x00"


def test_friendly_errors():
    r404 = requests.Response(); r404.status_code = 404
    assert "404" in web.friendly_error(requests.HTTPError(response=r404)) and "no longer exists" in web.friendly_error(requests.HTTPError(response=r404))
    assert "too long" in web.friendly_error(requests.Timeout())
    assert "Could not connect" in web.friendly_error(requests.ConnectionError("x"))
