"""Xtream Codes compatible login so IPTV apps can use this app like a provider.

One user (username + password) is stored in settings. Apps call player_api.php,
get.php, xmltv.php and /live/<user>/<pass>/<id>.<ext>; stream requests are
redirected to each channel's own source link.
"""
import hmac
import re
import time
from urllib.parse import parse_qs, quote, urlparse

from . import __version__, settings

USER_RE = re.compile(r"^[A-Za-z0-9_.-]{3,32}$")
EXT_RE = re.compile(r"\.([A-Za-z0-9]{2,5})(?:\?|$)")


def creds_ok(user, password):
    st = settings.load()
    return bool(user and password and st["xt_pass"]
                and hmac.compare_digest(user.encode(), st["xt_user"].encode())
                and hmac.compare_digest(password.encode(), st["xt_pass"].encode()))


def _categories(rows):
    names = sorted({r["grp"] or "Uncategorized" for r in rows}, key=str.lower)
    return {n: str(i + 1) for i, n in enumerate(names)}


def _cat_list(cats):
    return [{"category_id": cid, "category_name": n, "parent_id": 0} for n, cid in cats.items()]


def user_info(host, port):
    st = settings.load()
    now = int(time.time())
    return {
        "user_info": {"username": st["xt_user"], "password": st["xt_pass"], "message": "", "auth": 1,
                      "status": "Active", "exp_date": None, "is_trial": "0", "active_cons": "0",
                      "created_at": str(now), "max_connections": "5",
                      "allowed_output_formats": ["m3u8", "ts"]},
        "server_info": {"url": host, "port": str(port), "https_port": "", "server_protocol": "http",
                        "rtmp_port": "", "timezone": "UTC", "timestamp_now": now,
                        "time_now": time.strftime("%Y-%m-%d %H:%M:%S", time.gmtime(now)),
                        "xui": False, "version": __version__},
    }


def api(store, params, host, port):
    """Answer a player_api.php request (already authenticated)."""
    action = params.get("action", "")
    if not action:
        return user_info(host, port)
    if action in ("get_live_categories", "get_vod_categories"):
        return _cat_list(_categories(store.channel_rows("live" if "live" in action else "movie")))
    if action in ("get_live_streams", "get_vod_streams"):
        kind = "live" if "live" in action else "movie"
        rows = store.channel_rows(kind)
        cats = _categories(rows)
        want = params.get("category_id", "")
        out = []
        for r in rows:
            cid = cats[r["grp"] or "Uncategorized"]
            if want and cid != want:
                continue
            item = {"num": len(out) + 1, "name": r["name"], "stream_type": kind if kind == "live" else "movie",
                    "stream_id": r["id"], "stream_icon": r["logo"], "added": "0", "category_id": cid,
                    "custom_sid": "", "direct_source": ""}
            if kind == "live":
                item.update(epg_channel_id=r["tvg_id"], tv_archive=0, tv_archive_duration=0)
            else:
                m = EXT_RE.search(urlparse(r["url"]).path)
                item.update(rating="0", container_extension=m.group(1) if m else "mp4")
            out.append(item)
        return out
    if action in ("get_series_categories", "get_series"):
        return []
    if action in ("get_short_epg", "get_simple_data_table"):
        return {"epg_listings": []}
    if action == "get_vod_info":
        return {"info": {}, "movie_data": {}}
    return []


def playlist(store, base, user, password):
    """get.php: an M3U whose stream links point back at this app (user and password inside)."""
    xml = f"{base}/xmltv.php?username={quote(user)}&password={quote(password)}"
    out = [f'#EXTM3U url-tvg="{xml}"\r\n']
    for kind, path in (("live", "live"), ("movie", "movie")):
        rows = store.channel_rows(kind)
        for r in rows:
            ext = "mp4" if kind == "movie" else "ts"
            name = (r["name"] or "").replace(",", " ").replace("\n", " ")
            grp = (r["grp"] or "").replace('"', "'")
            logo = (r["logo"] or "").replace('"', "'")
            tvg = (r["tvg_id"] or "").replace('"', "'")
            out.append(f'#EXTINF:-1 tvg-id="{tvg}" tvg-name="{name}" tvg-logo="{logo}" '
                       f'group-title="{grp}",{name}\r\n{base}/{path}/{quote(user)}/{quote(password)}/{r["id"]}.{ext}\r\n')
    return "".join(out)


def parse(path, query):
    """Return (kind, params) for an Xtream-style request, or None if it is not one."""
    p = {k: v[0] for k, v in parse_qs(query).items()}
    if path in ("/player_api.php", "/get.php", "/xmltv.php", "/panel_api.php"):
        return path, p
    m = re.match(r"^/(live|movie|series)/([^/]+)/([^/]+)/(\d+)(?:\.\w+)?$", path)
    if m:
        from urllib.parse import unquote
        return "/" + m.group(1), {"username": unquote(m.group(2)), "password": unquote(m.group(3)),
                                   "id": m.group(4)}
    return None
