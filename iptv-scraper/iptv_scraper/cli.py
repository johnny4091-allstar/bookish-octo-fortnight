"""IPTV Scraper: search public playlists, test streams, export M3U (Windows)."""
import argparse
import os
import re
import sys
from concurrent.futures import ThreadPoolExecutor, as_completed
from datetime import datetime

import requests
from requests.adapters import HTTPAdapter

from . import __version__
from .m3u import Channel, parse_m3u, write_m3u

DEFAULT_SOURCES = ["https://iptv-org.github.io/iptv/index.m3u"]
WORKERS = 25
# Many providers only answer player-like clients, so present as VLC (what people use to watch these).
HEADERS = {"User-Agent": "VLC/3.0.20 LibVLC/3.0.20", "Accept": "*/*"}
POPULAR = ["BBC", "CNN", "Al Jazeera", "France 24", "DW", "Euronews", "NASA",
           "Sky News", "Bloomberg", "Arirang", "NHK", "RT", "CGTN", "News", "Sports",
           "Movies", "Kids", "Music", "Documentary"]


def fastchannels_urls(server, feed=None):
    """Playlist and guide URLs for a FastChannels server.

    Accepts a bare address (host[:port]), the server's web address, or a playlist
    link copied from its Feeds page (.../feeds/default/m3u, .../m3u/gracenote).
    """
    server = server.strip()
    base = server if "://" in server else "http://" + server
    scheme, rest = base.split("://", 1)
    host, _, path = rest.partition("/")
    path = path.strip("/")
    if ":" not in host and scheme == "http":
        host += ":5523"  # FastChannels default port
    root = f"{scheme}://{host}"
    segs = [x for x in path.split("/") if x]
    if "m3u" in segs or (segs and segs[-1].lower().endswith((".m3u", ".m3u8"))):
        # a ready-made playlist link: use it exactly as given
        i = segs.index("m3u") if "m3u" in segs else len(segs) - 1
        epg = f"{root}/{'/'.join(segs[:i])}/epg.xml" if i else f"{root}/epg.xml"
        return f"{root}/{'/'.join(segs)}", epg
    if segs[:1] == ["feeds"] and len(segs) >= 2:
        feed = segs[1]
    prefix = f"{root}/feeds/{feed}" if feed else root
    return f"{prefix}/m3u", (f"{prefix}/epg.xml" if feed else f"{root}/epg.xml")


def firewall_args(port, name="IPTV Scraper"):
    return (f'advfirewall firewall add rule name="{name}" dir=in action=allow '
            f'protocol=TCP localport={int(port)} profile=any')


def firewall_request(port):
    """Ask Windows (UAC prompt) to add a firewall rule. Returns (ok, message)."""
    args = firewall_args(port)
    if sys.platform != "win32":
        return False, "Not Windows. The Windows command would be: netsh " + args
    import ctypes
    cmd = (f'/c netsh advfirewall firewall delete rule name="IPTV Scraper" >nul 2>&1 & '
           f'netsh {args} & echo. & pause')
    rc = ctypes.windll.shell32.ShellExecuteW(None, "runas", "cmd.exe", cmd, None, 1)
    if rc <= 32:
        return False, ("Windows did not give permission (or the prompt was cancelled). Run in an "
                       "Administrator Command Prompt: netsh " + args)
    return True, f"Approve the Windows prompt to open port {port}, then check the window says Ok."


def open_firewall(port):
    ok, msg = firewall_request(port)
    print(msg)
    return 0 if ok else 1


def make_session():
    s = requests.Session()
    s.headers.update(HEADERS)
    adapter = HTTPAdapter(pool_connections=WORKERS, pool_maxsize=WORKERS * 2)
    s.mount("http://", adapter)
    s.mount("https://", adapter)
    return s


def fetch_channels(session, sources):
    channels = []
    for url in sources:
        print(f"[*] Downloading playlist: {url}")
        try:
            r = session.get(url, timeout=30)
            r.raise_for_status()
            channels.extend(parse_m3u(r.text))
        except requests.RequestException as e:
            print(f"[!] Could not load {url}: {e}")
    return channels


def search(channels, query):
    """Match when every word of the query appears in name or group."""
    words = query.lower().split()
    out, seen = [], set()
    for ch in channels:
        hay = f"{ch.name} {ch.group}".lower()
        if all(w in hay for w in words) and ch.url not in seen:
            seen.add(ch.url)
            out.append(ch)
    return out


def _probe(session, url, timeout, depth=0, note=None):
    """One attempt. Returns (True|False|None, reason): True plays, False dead, None can't tell."""
    with session.get(url, timeout=timeout, stream=True) as r:
        code = r.status_code
        ctype = r.headers.get("Content-Type", "-")
        if note is not None:
            note.append(f"HTTP {code}, Content-Type: {ctype}, final URL: {r.url}")
        if code in (404, 410):
            return False, f"HTTP {code} (not found)"
        if code not in (200, 206):
            return None, f"HTTP {code} (blocked or busy)"
        chunk = next(r.iter_content(chunk_size=65536), b"")
        if not chunk:
            return None, "Empty reply"
        head = chunk[:512].lstrip(b"\xef\xbb\xbf \r\n\t")
        if head.startswith(b"#EXTM3U"):
            text = chunk.decode("utf-8", "ignore")
            lines = [l.strip() for l in text.splitlines()]
            if "#EXT-X-ENDLIST" in text and "#EXT-X-STREAM-INF" not in text:
                return True, "ok"
            if depth < 2:
                from urllib.parse import urljoin
                for i, l in enumerate(lines):
                    if l.startswith("#EXT-X-STREAM-INF"):
                        # master playlist: make sure its first variant actually answers
                        for nxt in lines[i + 1:]:
                            if nxt and not nxt.startswith("#"):
                                ok, why = _probe(session, urljoin(r.url, nxt), timeout, depth + 1, note)
                                return ok, ("ok" if ok else "Quality list: " + why)
                        break
            return True, "ok"
        if head[:1] == b"<":
            low = chunk[:4096].lower()
            if b"<mpd" in low:
                return True, "ok"  # DASH manifest
            if ctype.lower().startswith("text/html") or b"<html" in low or b"<!doctype html" in low:
                return False, f"Web page instead of a stream (HTTP {code}, {ctype})"
            return None, f"Unrecognised XML reply ({ctype})"
        return True, "ok"


def check_stream(session, url, timeout=(10, 20), attempts=3, note=None):
    """Return (result, reason). Dead only on clear, repeated failures; never on a timeout or block."""
    import time
    result, why = None, "Could not tell"
    for i in range(attempts):
        try:
            result, why = _probe(session, url, timeout, note=note)
            if result is not None:
                return result, why
        except requests.exceptions.ConnectionError as e:
            msg = str(e).lower()
            if any(k in msg for k in ("name or service", "getaddrinfo", "failed to resolve", "no address")):
                result, why = False, "Name lookup failed (domain not found)"
            elif "refused" in msg:
                result, why = False, "Connection refused"
            else:
                result, why = None, "Connection dropped"
        except requests.exceptions.Timeout:
            result, why = None, "Timed out"
        except (requests.RequestException, StopIteration) as e:
            result, why = None, f"Error: {type(e).__name__}"
        if note is not None:
            note.append(why)
        if i < attempts - 1:
            time.sleep(1.5)  # lookups can fail briefly when many run at once; try again before judging
    return result, why


def test_stream(session, url, timeout=(10, 20), attempts=3):
    """True = plays, False = definitely dead, None = inconclusive."""
    return check_stream(session, url, timeout, attempts)[0]


def validate(session, candidates, needed):
    """Test candidates in parallel; stop once `needed` working ones are found."""
    working = []
    ex = ThreadPoolExecutor(max_workers=WORKERS)
    futures = {ex.submit(test_stream, session, c.url): c for c in candidates}
    done = 0
    try:
        for fut in as_completed(futures):
            done += 1
            ch = futures[fut]
            if fut.result():
                working.append(ch)
                print(f"[+] ({len(working)}/{needed}) {ch.name}")
                if len(working) >= needed:
                    break
            if done % 25 == 0:
                print(f"    tested {done}/{len(candidates)}...")
    except KeyboardInterrupt:
        print("\n[!] Interrupted - saving what was found so far.")
    finally:
        ex.shutdown(wait=False, cancel_futures=True)
    return working


def safe_name(s):
    return re.sub(r'[<>:"/\\|?*\x00-\x1f]', "_", s).strip(" .") or "playlist"


def output_path(outdir, custom, query):
    folder = os.path.join(outdir, datetime.now().strftime("%d-%m-%Y"))
    os.makedirs(folder, exist_ok=True)
    stem = safe_name(custom) if custom else (
        datetime.now().strftime("%I-%M-%S-%p ") + safe_name(query).upper())
    return os.path.join(folder, stem + ".m3u")


def build_parser():
    p = argparse.ArgumentParser(prog="iptv-scraper",
                                description="Find working IPTV links in public playlists.")
    p.add_argument("-c", "--channel", help="channel name or keyword to search for")
    p.add_argument("-n", "--number", type=int, default=10, help="working links to find (default 10)")
    p.add_argument("-o", "--output", help="output file name (without .m3u)")
    p.add_argument("-d", "--outdir", default="playlists", help="output folder (default: playlists)")
    p.add_argument("-s", "--source", action="append", help="playlist URL (repeatable)")
    p.add_argument("--fastchannels", metavar="HOST[:PORT]",
                   help="use a FastChannels server as the playlist source (default port 5523)")
    p.add_argument("--feed", metavar="SLUG", help="FastChannels feed to read (with --fastchannels)")
    p.add_argument("--web", action="store_true", help="start the local web app (default when no options are given)")
    p.add_argument("--port", type=int, help="web app port (default 8765)")
    p.add_argument("--background", action="store_true",
                   help="start the web app without a window or browser (used by Start with Windows)")
    p.add_argument("--host", help="address to listen on for this run, e.g. 0.0.0.0 (needs a password). "
                   "Normally set Remote access in the app's Settings instead")
    p.add_argument("--password", help="password for remote access (or set IPTV_PASSWORD)")
    p.add_argument("--open-firewall", action="store_true",
                   help="add a Windows Firewall rule for --port (asks for administrator permission)")
    p.add_argument("--update", action="store_true", help="check for a new version and install it")
    p.add_argument("--check-update", action="store_true", help="only check whether a new version exists")
    p.add_argument("--check", metavar="URL", help="test one stream URL and explain the result")
    p.add_argument("--auto-save", action="store_true", help="save without asking")
    p.add_argument("--popular-channels", action="store_true", help="show example searches")
    p.add_argument("--version", action="version", version=__version__)
    return p


def main(argv=None):
    argv = sys.argv[1:] if argv is None else argv
    args = build_parser().parse_args(argv)
    if args.popular_channels:
        print("Popular searches:\n  " + "\n  ".join(POPULAR))
        return 0

    if args.check:
        note = []
        try:
            res, why = check_stream(make_session(), args.check, note=note)
        except requests.RequestException as e:
            res, why = None, f"error: {e}"
        print("\n".join(note))
        print("Reason:", why)
        print({True: "RESULT: plays", False: "RESULT: dead", None: "RESULT: could not tell"}[res])
        return 0

    if args.update or args.check_update:
        from . import updater
        info = updater.check()
        print(f"Installed: {info['current']}   Latest: {info['latest'] or 'unknown'}")
        if info["error"]:
            print(info["error"])
            return 1
        if not info["update_available"]:
            print("You are up to date.")
            return 0
        if args.check_update:
            print("A newer version is available. Run with --update to install it.")
            return 0
        if not updater.can_self_update():
            print("Self-update only works for the Windows .exe. Download the new version instead.")
            return 1
        msg = updater.apply_update(info, sys.executable)
        print(msg)
        return 0 if msg.startswith("Updated") else 1

    if args.open_firewall:
        return open_firewall(args.port or 8765)

    query = args.channel
    if args.web or args.background or not query:  # no channel given -> web app
        from .web import serve
        if args.background:
            from .autostart import hide_console
            hide_console()
        serve(args.port, host=args.host, password=args.password or os.environ.get("IPTV_PASSWORD"),
              background=args.background)
        return 0

    session = make_session()
    sources, epg = args.source or DEFAULT_SOURCES, None
    if args.fastchannels:
        fc_m3u, epg = fastchannels_urls(args.fastchannels, args.feed)
        sources = [fc_m3u] + (args.source or [])
    channels = fetch_channels(session, sources)
    candidates = search(channels, query)
    print(f"[*] {len(channels)} channels loaded, {len(candidates)} match '{query}'.")
    if not candidates:
        return 1

    working = validate(session, candidates, max(1, args.number))
    print(f"[*] Found {len(working)} working link(s).")
    if not working:
        return 1

    if not args.auto_save and input("Save playlist? [Y/n] ").strip().lower() in ("n", "no"):
        return 0
    path = output_path(args.outdir, args.output, query)
    write_m3u(path, working, epg_url=epg)
    print(f"[+] Saved: {os.path.abspath(path)}")
    return 0


def run():
    try:
        sys.exit(main())
    except KeyboardInterrupt:
        sys.exit(130)
