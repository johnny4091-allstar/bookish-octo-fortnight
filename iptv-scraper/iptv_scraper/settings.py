"""Saved settings (remote access, password, startup behaviour)."""
import hashlib
import hmac
import json
import os
import secrets

from .store import data_dir

DEFAULTS = {"remote": False, "port": 8765, "open_browser": True, "pw_salt": "", "pw_hash": "", "playlist_key": "", "xt_user": "iptv", "xt_pass": ""}
MIN_PASSWORD = 8
_ITERATIONS = 200_000
_verified = set()  # fingerprints of passwords already checked (avoids re-hashing on every request)


def path():
    return os.path.join(data_dir(), "settings.json")


def load():
    try:
        with open(path(), encoding="utf-8") as f:
            raw = json.load(f)
    except (OSError, ValueError):
        raw = {}
    out = dict(DEFAULTS)
    out.update({k: v for k, v in raw.items() if k in DEFAULTS and type(v) is type(DEFAULTS[k])})
    return out


def save(values):
    data = {k: values[k] for k in DEFAULTS}
    tmp = path() + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2)
    os.replace(tmp, path())


def hash_password(password, salt=None):
    salt = salt or secrets.token_hex(16)
    digest = hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), bytes.fromhex(salt), _ITERATIONS)
    return salt, digest.hex()


def set_password(values, password):
    values["pw_salt"], values["pw_hash"] = hash_password(password)
    _verified.clear()


def check_password(values, password):
    if not values.get("pw_hash"):
        return False
    fp = hashlib.sha256((values["pw_hash"] + "\0" + password).encode("utf-8")).hexdigest()
    if fp in _verified:
        return True
    _, digest = hash_password(password, values["pw_salt"])
    ok = hmac.compare_digest(digest, values["pw_hash"])
    if ok:
        if len(_verified) > 32:
            _verified.clear()
        _verified.add(fp)
    return ok


def playlist_key(new=False):
    """Secret that lets an IPTV app fetch /export.m3u without the app password (that URL only)."""
    st = load()
    if new or not st["playlist_key"]:
        st["playlist_key"] = secrets.token_urlsafe(18)
        save(st)
    return st["playlist_key"]


def xtream_login(user=None, new_password=False):
    """The single login IPTV apps use (Xtream style). Creates a password on first use."""
    st = load()
    changed = False
    if user is not None and user != st["xt_user"]:
        st["xt_user"], changed = user, True
    if new_password or not st["xt_pass"]:
        st["xt_pass"], changed = secrets.token_urlsafe(14).replace("-", "x").replace("_", "y"), True
    if changed:
        save(st)
    return st["xt_user"], st["xt_pass"]
