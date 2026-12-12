"""Xtream Codes client: sign in to your own IPTV provider account and list its channels."""
import re
import time
from urllib.parse import quote, urlparse

import requests

from .m3u import Channel


class XtreamError(Exception):
    pass


def normalize_host(host):
    """'provider.example.com:8080' or a full URL -> 'http://provider.example.com:8080'."""
    host = (host or "").strip()
    if not host:
        raise XtreamError("Enter the server address your provider gave you.")
    if "://" not in host:
        host = "http://" + host
    u = urlparse(host)
    if u.scheme not in ("http", "https") or not u.hostname:
        raise XtreamError("The server address must look like provider.example.com:8080.")
    if re.search(r"[\s\"'<>]", host):
        raise XtreamError("The server address contains invalid characters.")
    port = f":{u.port}" if u.port else ""
    return f"{u.scheme}://{u.hostname}{port}"


def _get(session, base, user, password, action=None, timeout=(10, 180)):
    params = {"username": user, "password": password}
    if action:
        params["action"] = action
    try:
        r = session.get(f"{base}/player_api.php", params=params, timeout=timeout)
        r.raise_for_status()
        return r.json()
    except requests.HTTPError as e:
        code = e.response.status_code if e.response is not None else "?"
        raise XtreamError(f"The server answered {code}. Check the address, port and login.") from e
    except requests.Timeout as e:
        raise XtreamError("The server took too long to answer.") from e
    except requests.ConnectionError as e:
        raise XtreamError("Could not connect. Check the address, port and your internet connection.") from e
    except ValueError as e:
        raise XtreamError("The server did not return Xtream data. Check the address and port.") from e


def fetch_account(session, host, user, password):
    """Sign in and return a snapshot of the account (no password inside)."""
    base = normalize_host(host)
    data = _get(session, base, user, password)
    info = data.get("user_info") if isinstance(data, dict) else None
    if not info or str(info.get("auth", 1)) == "0":
        raise XtreamError("Sign-in failed. Check the user name and password.")
    srv = data.get("server_info") or {}

    def num(v):
        try:
            return int(v)
        except (TypeError, ValueError):
            return None
    exp = num(info.get("exp_date"))
    snap = {
        "fetched": time.time(), "username": info.get("username") or user,
        "status": info.get("status") or "Unknown", "expires": exp,  # None = no expiry
        "trial": str(info.get("is_trial")) == "1", "created": num(info.get("created_at")),
        "active_connections": num(info.get("active_cons")), "max_connections": num(info.get("max_connections")),
        "server": {"url": srv.get("url"), "timezone": srv.get("timezone"),
                   "protocol": srv.get("server_protocol")},
    }
    return snap


def _categories(session, base, user, password, action):
    cats = _get(session, base, user, password, action)
    return {str(c.get("category_id")): c.get("category_name") or "Other"
            for c in cats if isinstance(c, dict)} if isinstance(cats, list) else {}


def fetch_channels(session, host, user, password, live=True, movies=False):
    """Return Channel objects for live TV and/or movies."""
    base = normalize_host(host)
    u, p = quote(user, safe=""), quote(password, safe="")
    out = []
    if live:
        cats = _categories(session, base, user, password, "get_live_categories")
        for s in _get(session, base, user, password, "get_live_streams") or []:
            if isinstance(s, dict) and s.get("stream_id") is not None:
                out.append(Channel(
                    name=str(s.get("name") or "Unnamed"), url=f"{base}/live/{u}/{p}/{s['stream_id']}.m3u8",
                    group=cats.get(str(s.get("category_id")), "Live"), logo=s.get("stream_icon") or "",
                    tvg_id=s.get("epg_channel_id") or "", kind="live"))
    if movies:
        cats = _categories(session, base, user, password, "get_vod_categories")
        for s in _get(session, base, user, password, "get_vod_streams") or []:
            if isinstance(s, dict) and s.get("stream_id") is not None:
                ext = re.sub(r"[^A-Za-z0-9]", "", str(s.get("container_extension") or "mp4")) or "mp4"
                year = f" ({str(s['year'])[:4]})" if str(s.get("year") or "")[:4].isdigit() else ""
                out.append(Channel(
                    name=str(s.get("name") or "Unnamed") + ("" if year in str(s.get("name")) else year),
                    url=f"{base}/movie/{u}/{p}/{s['stream_id']}.{ext}",
                    group="Movies: " + cats.get(str(s.get("category_id")), "Other"),
                    logo=s.get("stream_icon") or "", kind="movie"))
    return out


def epg_url(host, user, password):
    return f"{normalize_host(host)}/xmltv.php?username={quote(user, safe='')}&password={quote(password, safe='')}"
