import os, sys, tempfile
sys.path.insert(0, os.path.dirname(os.path.dirname(__file__)))
from iptv_scraper.m3u import parse_m3u, write_m3u
from iptv_scraper.cli import search, safe_name

SAMPLE = '''#EXTM3U
#EXTINF:-1 tvg-id="bbc.uk" tvg-logo="http://x/l.png" group-title="News",BBC News
https://example.com/bbc.m3u8
#EXTINF:-1 group-title="Sports",Some Sports HD
https://example.com/s.m3u8
#EXTINF:-1,Broken
rtmp://nope
'''

def test_parse_and_search():
    ch = parse_m3u(SAMPLE)
    assert [c.name for c in ch] == ["BBC News", "Some Sports HD"]
    assert ch[0].group == "News" and ch[0].tvg_id == "bbc.uk"
    assert [c.name for c in search(ch, "bbc news")] == ["BBC News"]
    assert len(search(ch, "sports")) == 1

def test_roundtrip_and_names():
    ch = parse_m3u(SAMPLE)
    p = os.path.join(tempfile.mkdtemp(), "o.m3u")
    write_m3u(p, ch)
    assert [c.url for c in parse_m3u(open(p, encoding="utf-8").read())] == [c.url for c in ch]
    assert safe_name('a:b/c?') == "a_b_c_"

def test_fastchannels_urls_and_epg_header():
    from iptv_scraper.cli import fastchannels_urls
    assert fastchannels_urls("192.168.1.5") == ("http://192.168.1.5:5523/m3u", None)
    assert fastchannels_urls("nas:8000", "news") == ("http://nas:8000/feeds/news/m3u", "http://nas:8000/feeds/news/epg.xml")
    p = os.path.join(tempfile.mkdtemp(), "e.m3u")
    write_m3u(p, parse_m3u(SAMPLE), epg_url="http://x/epg.xml")
    assert open(p, encoding="utf-8").readline().strip() == '#EXTM3U url-tvg="http://x/epg.xml"'


def test_firewall_command():
    from iptv_scraper.cli import firewall_args
    a = firewall_args(8765)
    assert 'name="IPTV Scraper"' in a and "localport=8765" in a and "profile=any" in a


def test_updater_flow(tmp_path):
    import hashlib, threading, json
    from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
    from iptv_scraper import updater
    assert updater.parse_version("iptv-v1.2.10") == (1, 2, 10) and updater.parse_version("x") is None
    exe = b"NEWEXE" * 1000

    class H(BaseHTTPRequestHandler):
        def log_message(self, *a): pass
        def do_GET(self):
            base = f"http://127.0.0.1:{self.server.server_address[1]}"
            if self.path.startswith("/repos/o/r/releases"):
                body = json.dumps([
                    {"tag_name": "other-v9.0.0", "assets": []},
                    {"tag_name": "iptv-v1.5.0", "draft": False, "prerelease": False, "body": "notes",
                     "assets": [{"name": "iptv-scraper.exe", "url": base + "/exe"},
                                {"name": "iptv-scraper.exe.sha256", "url": base + "/sha"}]}]).encode()
            elif self.path == "/exe":
                body = exe
            elif self.path == "/sha":
                body = (hashlib.sha256(exe).hexdigest() + "  iptv-scraper.exe\n").encode() if not getattr(self.server, "bad", False) else b"0" * 64
            else:
                self.send_response(404); self.end_headers(); return
            self.send_response(200); self.end_headers(); self.wfile.write(body)

    srv = ThreadingHTTPServer(("127.0.0.1", 0), H)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    api = f"http://127.0.0.1:{srv.server_address[1]}"
    info = updater.check(api, "o/r", current="1.1.0")
    assert info["update_available"] and info["latest"] == "1.5.0"
    assert not updater.check(api, "o/r", current="1.5.0")["update_available"]
    target = tmp_path / "iptv-scraper.exe"; target.write_bytes(b"OLD")
    srv.bad = True  # wrong checksum must leave the old exe untouched
    assert "checksum" in updater.apply_update(info, str(target)) and target.read_bytes() == b"OLD"
    assert not (tmp_path / "iptv-scraper.exe.new").exists()
    srv.bad = False
    assert updater.apply_update(info, str(target)).startswith("Updated to 1.5.0")
    assert target.read_bytes() == exe and (tmp_path / "iptv-scraper.exe.old").read_bytes() == b"OLD"


def test_stream_check_is_conservative():
    import threading
    from http.server import BaseHTTPRequestHandler, HTTPServer
    from iptv_scraper.cli import make_session, test_stream

    class H(BaseHTTPRequestHandler):
        def log_message(self, *a): pass
        def do_GET(self):
            routes = {
                "/hls.m3u8": (200, "application/vnd.apple.mpegurl", b"#EXTM3U\n#EXTINF:4,\nseg.ts\n"),
                "/gone": (404, "text/plain", b"no"),
                "/busy": (429, "text/plain", b"slow down"),
                "/page": (200, "text/html", b"<html>hi</html>"),
                "/ts": (200, "video/mp2t", b"\x47" * 3000),
            }
            code, ctype, body = routes[self.path]
            self.send_response(code)
            self.send_header("Content-Type", ctype)
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

    srv = HTTPServer(("127.0.0.1", 0), H)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    base = f"http://127.0.0.1:{srv.server_port}"
    s = make_session()
    try:
        assert test_stream(s, base + "/hls.m3u8") is True
        assert test_stream(s, base + "/ts") is True
        assert test_stream(s, base + "/gone") is False
        assert test_stream(s, base + "/page") is False
        assert test_stream(s, base + "/busy") is None  # rate limited: not proof it is dead
    finally:
        srv.shutdown()


def test_relaunch_args_keep_port_and_hide_console():
    from iptv_scraper.web import relaunch_args
    assert relaunch_args(["--port", "9000", "--host", "0.0.0.0"], 8766) == ["--host", "0.0.0.0", "--port", "8766", "--background"]
    assert relaunch_args(["--update"], 8765) == ["--port", "8765", "--background"]
    assert relaunch_args(["--background", "--port=1"], 8765) == ["--background", "--port", "8765"]


def test_fastchannels_accepts_pasted_links():
    from iptv_scraper.cli import fastchannels_urls as f
    assert f("192.168.4.31") == ("http://192.168.4.31:5523/m3u", None)
    assert f("192.168.4.31", "default")[0] == "http://192.168.4.31:5523/feeds/default/m3u"
    assert f("http://192.168.4.31:5523/feeds/default/m3u") == (
        "http://192.168.4.31:5523/feeds/default/m3u", "http://192.168.4.31:5523/feeds/default/epg.xml")
    assert f("http://h:5523/feeds/default/m3u/gracenote")[0].endswith("/feeds/default/m3u/gracenote")


def test_update_check_cache_expires():
    from iptv_scraper import updater
    updater._store({"latest": "9.9.9"})
    assert updater.cached()["latest"] == "9.9.9"
    updater._cache["at"] -= updater.CACHE_SECONDS + 5  # app has been running for a while
    assert updater.cached() is None
