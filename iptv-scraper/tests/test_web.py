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


class FakeXtream(BaseHTTPRequestHandler):
    """Minimal Xtream Codes provider: user 'alice' / 'pw 1', expires far in the future."""
    def log_message(self, *a): pass
    def do_GET(self):
        from urllib.parse import urlparse, parse_qs
        u = urlparse(self.path); q = {k: v[0] for k, v in parse_qs(u.query).items()}
        if u.path == "/xmltv.php":
            return self._send(b"<tv/>", "text/xml")
        if u.path != "/player_api.php":
            return self._send(b"", "text/plain", 404)
        if (q.get("username"), q.get("password")) != ("alice", "pw 1"):
            return self._send(json.dumps({"user_info": {"auth": 0}}).encode())
        act = q.get("action")
        data = {
            None: {"user_info": {"username": "alice", "auth": 1, "status": "Active", "exp_date": "4102444800",
                                 "is_trial": "0", "active_cons": "1", "max_connections": "2", "created_at": "1600000000"},
                   "server_info": {"url": "fake", "timezone": "UTC", "server_protocol": "http"}},
            "get_live_categories": [{"category_id": "1", "category_name": "News"}],
            "get_live_streams": [{"stream_id": 11, "name": "Alpha News", "category_id": "1", "epg_channel_id": "alpha.us",
                                  "stream_icon": "http://x/a.png"}, {"stream_id": 12, "name": "Beta News", "category_id": "1"}],
            "get_vod_categories": [{"category_id": "7", "category_name": "Action"}],
            "get_vod_streams": [{"stream_id": 90, "name": "Big Movie", "category_id": "7", "container_extension": "mkv", "year": "2020"}],
        }[act]
        self._send(json.dumps(data).encode())
    def _send(self, body, ctype="application/json", code=200):
        self.send_response(code); self.send_header("Content-Type", ctype); self.end_headers(); self.wfile.write(body)


def test_xtream_account_flow():
    prov = start(FakeXtream)
    host = f"127.0.0.1:{prov.server_address[1]}"
    store = Store(os.path.join(tempfile.mkdtemp(), "x.db"))
    for s in store.sources():
        store.delete_source(s["id"])
    app = start(web.make_handler(store, web.Jobs()))
    base = f"http://127.0.0.1:{app.server_address[1]}"
    post = lambda p, b: requests.post(base + p, json=b)

    bad = post("/api/xtream", {"host": host, "username": "alice", "password": "wrong"})
    assert bad.status_code == 400 and "Sign-in failed" in bad.json()["error"]
    assert post("/api/xtream", {"host": "", "username": "a", "password": "b"}).status_code == 400
    assert post("/api/xtream", {"host": host, "username": "alice", "password": "pw 1", "live": False, "movies": False}).status_code == 400

    ok = post("/api/xtream", {"host": host, "username": "alice", "password": "pw 1", "movies": True, "name": "My IPTV"}).json()
    snap = ok["snapshot"]
    assert snap["status"] == "Active" and snap["expires"] == 4102444800 and snap["max_connections"] == 2 and snap["active_connections"] == 1
    assert "password" not in json.dumps(snap)
    _wait(lambda: not requests.get(base + "/api/state").json()["job"]["running"] and store.stats()["total"] == 3)

    rows = requests.get(base + "/api/channels").json()["rows"]
    by = {r["name"]: r for r in rows}
    assert set(by) == {"Alpha News", "Beta News", "Big Movie (2020)"}
    assert by["Alpha News"]["kind"] == "live" and by["Alpha News"]["grp"] == "News" and by["Alpha News"]["tvg_id"] == "alpha.us"
    assert by["Alpha News"]["url"] == f"http://{host}/live/alice/pw%201/11.m3u8"
    assert by["Big Movie (2020)"]["kind"] == "movie" and by["Big Movie (2020)"]["url"].endswith("/movie/alice/pw%201/90.mkv")
    assert by["Big Movie (2020)"]["grp"] == "Movies: Action"
    assert requests.get(base + "/api/channels?kind=movie").json()["total"] == 1
    assert requests.get(base + "/api/channels?kind=live").json()["total"] == 2

    # the password never reaches the browser
    state = requests.get(base + "/api/state").text
    assert "pw 1" not in state and "pw%201" not in state
    src = requests.get(base + "/api/state").json()["sources"][0]
    assert src["type"] == "xtream" and src["name"] == "My IPTV" and src["options"]["username"] == "alice" and "password" not in src["options"]
    assert src["snapshot"]["status"] == "Active"

    # snapshot refresh, options, playlist guide link, one-channel playlist
    assert requests.post(base + f"/api/xtream/{src['id']}/snapshot", json={}).json()["snapshot"]["username"] == "alice"
    assert requests.post(base + f"/api/xtream/{src['id']}/options", json={"live": False, "movies": False}).status_code == 400
    assert requests.post(base + f"/api/xtream/{src['id']}/options", json={"live": True, "movies": False}).json() == {"ok": True}
    m3u = requests.get(base + "/export.m3u?kind=live").text
    assert "xmltv.php?username=alice" in m3u.splitlines()[0] and "Alpha News" in m3u and "Big Movie" not in m3u
    one = requests.get(base + f"/channel.m3u?id={by['Beta News']['id']}")
    assert one.status_code == 200 and "Beta News" in one.text and one.headers["Content-Disposition"].endswith('.m3u"')
    assert requests.get(base + "/channel.m3u?id=99999").status_code == 404

    # refreshing again keeps working with updated options (movies now off)
    assert requests.post(base + "/api/refresh", json={}).json()["started"]
    _wait(lambda: not requests.get(base + "/api/state").json()["job"]["running"])


def test_file_upload_source_and_old_database_migration():
    store = Store(os.path.join(tempfile.mkdtemp(), "f.db"))
    for s in store.sources():
        store.delete_source(s["id"])
    app = start(web.make_handler(store, web.Jobs()))
    base = f"http://127.0.0.1:{app.server_address[1]}"
    text = '#EXTM3U url-tvg="http://g/epg.xml"\n#EXTINF:-1 group-title="Docs",Doc One\nhttp://h/1.m3u8\n'
    r = requests.post(base + "/api/sources/file", json={"name": "My file", "content": text}).json()
    assert r["count"] == 1
    assert requests.post(base + "/api/sources/file", json={"content": "not a playlist"}).status_code == 400
    s = requests.get(base + "/api/state").json()["sources"][0]
    assert s["type"] == "file" and s["epg"] == "http://g/epg.xml" and s["count"] == 1
    # refreshing must not drop uploaded channels
    requests.post(base + "/api/refresh", json={}); _wait(lambda: not requests.get(base + "/api/state").json()["job"]["running"])
    assert store.stats()["total"] == 1

    # a database created by version 1.0/1.1 (no type/kind columns) upgrades in place
    import sqlite3
    old = os.path.join(tempfile.mkdtemp(), "old.db")
    db = sqlite3.connect(old)
    db.executescript("""CREATE TABLE sources(id INTEGER PRIMARY KEY, name TEXT NOT NULL, url TEXT NOT NULL UNIQUE, epg TEXT, enabled INTEGER NOT NULL DEFAULT 1, updated REAL, error TEXT);
      CREATE TABLE channels(id INTEGER PRIMARY KEY, source_id INTEGER NOT NULL, name TEXT NOT NULL, grp TEXT NOT NULL DEFAULT '', logo TEXT NOT NULL DEFAULT '', tvg_id TEXT NOT NULL DEFAULT '', url TEXT NOT NULL, status TEXT NOT NULL DEFAULT 'unknown', checked REAL, UNIQUE(source_id,url));
      INSERT INTO sources(name,url) VALUES('old','http://old/x.m3u'); INSERT INTO channels(source_id,name,url) VALUES(1,'Old Channel','http://old/c');""")
    db.commit(); db.close()
    st = Store(old)
    assert st.sources()[0]["type"] == "m3u" and st.query()[0][0]["kind"] == "live"


def test_sports_filter(tmp_path):
    from iptv_scraper.store import Store
    from iptv_scraper.m3u import Channel
    st = Store(str(tmp_path / "s.db"))
    sid = st.add_source("t", "http://x/t.m3u")
    st.replace_channels(sid, [Channel("NFL Channel", "http://a/1"), Channel("beIN SPORTS XTRA", "http://a/2"),
                              Channel("Cooking Show", "http://a/3"), Channel("Local News", "http://a/4", "Sports Talk")])
    names = sorted(r["name"] for r in st.query(kind="sports")[0])
    assert names == ["Local News", "NFL Channel", "beIN SPORTS XTRA"]


def test_playlist_key_allows_export_without_password():
    import base64, json, threading, urllib.error, urllib.request
    from http.server import ThreadingHTTPServer
    from iptv_scraper import settings
    from iptv_scraper.store import Store
    from iptv_scraper.web import Controller, Jobs, make_handler

    st = settings.load()
    settings.set_password(st, "hunter2hunter2")
    settings.save(st)
    key = settings.playlist_key()
    store = Store()
    httpd = ThreadingHTTPServer(("127.0.0.1", 0), make_handler(
        store, Jobs(), lambda g: settings.check_password(settings.load(), g), Controller()))
    threading.Thread(target=httpd.serve_forever, daemon=True).start()
    base = f"http://127.0.0.1:{httpd.server_port}"

    def get(path, auth=None):
        req = urllib.request.Request(base + path)
        if auth:
            req.add_header("Authorization", "Basic " + base64.b64encode(f"u:{auth}".encode()).decode())
        try:
            with urllib.request.urlopen(req) as r:
                return r.status
        except urllib.error.HTTPError as e:
            return e.code

    try:
        assert get("/export.m3u") == 401
        assert get("/export.m3u?key=wrong") == 401
        assert get("/export.m3u?key=" + key) == 200
        assert get("/api/state?key=" + key) == 401  # the key opens the playlist only
        assert get("/api/state", "hunter2hunter2") == 200
        assert settings.playlist_key(new=True) != key
        assert get("/export.m3u?key=" + key) == 401
    finally:
        httpd.shutdown()


def test_xtream_login_for_iptv_apps():
    import json, threading, urllib.error, urllib.request
    from http.server import ThreadingHTTPServer
    from iptv_scraper import settings
    from iptv_scraper.m3u import Channel
    from iptv_scraper.store import Store
    from iptv_scraper.web import Controller, Jobs, make_handler

    user, pw = settings.xtream_login("myuser", new_password=True)
    store = Store()
    sid = store.add_source("xt-test", "http://example.invalid/xt.m3u")
    store.replace_channels(sid, [Channel("NFL Channel", "http://cdn.example/nfl.m3u8", "Sports", "http://l/1.png", "nfl.us"),
                                 Channel("Film", "http://cdn.example/film.mkv", "Movies", kind="movie")])
    httpd = ThreadingHTTPServer(("127.0.0.1", 0), make_handler(
        store, Jobs(), lambda g: False, Controller()))  # app password is not known to the IPTV app
    threading.Thread(target=httpd.serve_forever, daemon=True).start()
    base = f"http://127.0.0.1:{httpd.server_port}"

    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, *a, **k):
            return None
    opener = urllib.request.build_opener(NoRedirect)

    def get(path):
        try:
            with opener.open(base + path) as r:
                return r.status, r.read().decode(), r.headers
        except urllib.error.HTTPError as e:
            return e.code, "", e.headers

    try:
        q = f"username={user}&password={pw}"
        assert json.loads(get("/player_api.php?username=myuser&password=bad")[1])["user_info"]["auth"] == 0
        info = json.loads(get("/player_api.php?" + q)[1])
        assert info["user_info"]["auth"] == 1 and info["user_info"]["username"] == "myuser"
        live = json.loads(get("/player_api.php?" + q + "&action=get_live_streams")[1])
        names = [x["name"] for x in live]
        assert "NFL Channel" in names and "Film" not in names
        cats = json.loads(get("/player_api.php?" + q + "&action=get_live_categories")[1])
        assert any(c["category_name"] == "Sports" for c in cats)
        vod = json.loads(get("/player_api.php?" + q + "&action=get_vod_streams")[1])
        assert [x["name"] for x in vod] == ["Film"] and vod[0]["container_extension"] == "mkv"
        sid_ = [x["stream_id"] for x in live if x["name"] == "NFL Channel"][0]
        code, _, hdr = get(f"/live/{user}/{pw}/{sid_}.ts")
        assert code == 302 and hdr["Location"] == "http://cdn.example/nfl.m3u8"
        assert get(f"/live/{user}/wrong/{sid_}.ts")[0] == 403
        code, text, _ = get("/get.php?" + q + "&type=m3u_plus&output=ts")
        assert code == 200 and f"/live/{user}/{pw}/{sid_}.ts" in text
        assert get("/get.php?username=myuser&password=bad")[0] == 403
    finally:
        httpd.shutdown()
