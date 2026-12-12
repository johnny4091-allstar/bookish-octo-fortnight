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
