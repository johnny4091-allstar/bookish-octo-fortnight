"""SQLite channel database."""
import json
import os
import re
import sqlite3
import threading
import time

SCHEMA = """
CREATE TABLE IF NOT EXISTS sources(
  id INTEGER PRIMARY KEY, name TEXT NOT NULL, url TEXT NOT NULL UNIQUE,
  epg TEXT, enabled INTEGER NOT NULL DEFAULT 1, updated REAL, error TEXT);
CREATE TABLE IF NOT EXISTS channels(
  id INTEGER PRIMARY KEY, source_id INTEGER NOT NULL REFERENCES sources(id) ON DELETE CASCADE,
  name TEXT NOT NULL, grp TEXT NOT NULL DEFAULT '', logo TEXT NOT NULL DEFAULT '',
  tvg_id TEXT NOT NULL DEFAULT '', url TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'unknown', checked REAL,
  UNIQUE(source_id, url));
CREATE INDEX IF NOT EXISTS ch_name ON channels(name);
CREATE INDEX IF NOT EXISTS ch_status ON channels(status);
"""

DEFAULT_SOURCES = [
    ("iptv-org (all channels)", "https://iptv-org.github.io/iptv/index.m3u", None),
    ("Free-TV (curated free channels)", "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8", None),
]

FAST_BASE = "https://raw.githubusercontent.com/BuddyChewChew/app-m3u-generator/main/playlists"


def _fast(prefix, label, regions):
    """Daily-updated lists of free ad-supported (FAST) channels from BuddyChewChew/app-m3u-generator."""
    return [("Free streaming services (FAST)", f"{label} ({r.upper()})", f"{FAST_BASE}/{prefix}_{r}.m3u", None)
            for r in regions]


# Old addresses that never existed; removed from existing databases when they hold no channels.
DEAD_URL = re.compile(r"^https://i\.mjh\.nz/.+\.m3u8$")


# One-click suggestions in the web app: (group, name, playlist URL, guide URL or None).
# Third-party lists that can change or disappear; none are enabled until the user adds them.
PRESETS = (
    [("Curated free TV", "Free-TV (curated free channels)",
      "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8", None),
     ("Curated free TV", "Free-TV USA", "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_usa.m3u8", None),
     ("Curated free TV", "Free-TV UK", "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_uk.m3u8", None),
     ("Curated free TV", "Open IPTV Italy", "https://raw.githubusercontent.com/xN1ckuz/OpenIPTVItaly/refs/heads/main/OpenIPTVItaly_No_EPG.m3u", None),
     ("Curated free TV", "Nexonic (legal free channels)", "https://nexonic-technologies.github.io/nexonic-iptv/playlists/all.m3u", None)]
    + _fast("plutotv", "Pluto TV", ["us", "ca", "gb", "de", "fr", "es", "it", "mx", "br", "ar", "cl", "dk", "no", "se", "all"])
    + _fast("samsungtvplus", "Samsung TV Plus", ["us", "ca", "gb", "de", "fr", "es", "it", "in", "kr", "at", "ch", "all"])
    + _fast("plex", "Plex free channels", ["us", "ca", "gb", "au", "mx", "es", "fr", "nz", "all"])
    + _fast("roku", "Roku Channel", ["all"])
    + _fast("tubi", "Tubi live TV", ["all"])
)


def data_dir():
    d = os.environ.get("IPTV_DATA_DIR") or os.path.join(
        os.environ.get("APPDATA") or os.path.expanduser("~"), "IPTVScraper")
    os.makedirs(d, exist_ok=True)
    return d


SPORT_WORDS = ("sport", "nfl", "nba", "mlb", "nhl", "ufc", "wwe", "wrestl", "boxing", "golf",
               "tennis", "soccer", "futbol", "fifa", "cricket", "rugby", "racing", "f1 ", "speed",
               "motor", "poker", "surf", "olympic", "espn", "bein", "willow", "fubo", "ocho", "golazo",
               "kickboxing", "outdoor")


class Store:
    def __init__(self, path=None):
        self.lock = threading.RLock()
        self.db = sqlite3.connect(path or os.path.join(data_dir(), "channels.db"),
                                  check_same_thread=False)
        self.db.row_factory = sqlite3.Row
        self.db.execute("PRAGMA foreign_keys=ON")
        self.db.executescript(SCHEMA)
        self._migrate()
        for r in self.db.execute("SELECT id,url FROM sources s WHERE NOT EXISTS "
                                 "(SELECT 1 FROM channels WHERE source_id=s.id)").fetchall():
            if DEAD_URL.match(r["url"]):
                self.db.execute("DELETE FROM sources WHERE id=?", (r["id"],))
        # an earlier version doubled the path when a full FastChannels playlist link was pasted
        self.db.execute("UPDATE OR IGNORE sources SET url=substr(url,1,length(url)-4) WHERE url LIKE '%/m3u/m3u'")
        self.db.commit()
        if not self.db.execute("SELECT 1 FROM sources").fetchone():
            for n, u, e in DEFAULT_SOURCES:
                self.add_source(n, u, e)

    def _migrate(self):
        """Add columns introduced after version 1.0 to existing databases."""
        def cols(table):
            return {r["name"] for r in self.db.execute(f"PRAGMA table_info({table})")}
        for table, col, ddl in (
                ("sources", "type", "TEXT NOT NULL DEFAULT 'm3u'"),
                ("sources", "config", "TEXT"),
                ("sources", "snapshot", "TEXT"),
                ("channels", "kind", "TEXT NOT NULL DEFAULT 'live'"),
                ("channels", "note", "TEXT NOT NULL DEFAULT ''")):
            if col not in cols(table):
                self.db.execute(f"ALTER TABLE {table} ADD COLUMN {col} {ddl}")
        self.db.commit()

    def _q(self, sql, args=(), commit=False):
        with self.lock:
            cur = self.db.execute(sql, args)
            rows = cur.fetchall()
            if commit:
                self.db.commit()
            return rows

    # sources
    def add_source(self, name, url, epg=None, type="m3u", config=None):
        self._q("INSERT OR IGNORE INTO sources(name,url,epg,type,config) VALUES(?,?,?,?,?)",
                (name, url, epg, type, json.dumps(config) if config else None), True)
        return self._q("SELECT id FROM sources WHERE url=?", (url,))[0]["id"]

    def source_config(self, sid):
        """Full config of a source, including secrets. Never send this to the browser."""
        r = self._q("SELECT type, config FROM sources WHERE id=?", (sid,))
        return (r[0]["type"], json.loads(r[0]["config"] or "{}")) if r else (None, {})

    def update_config(self, sid, **changes):
        _, cfg = self.source_config(sid)
        cfg.update(changes)
        self._q("UPDATE sources SET config=? WHERE id=?", (json.dumps(cfg), sid), True)

    def set_snapshot(self, sid, snapshot):
        self._q("UPDATE sources SET snapshot=? WHERE id=?", (json.dumps(snapshot), sid), True)

    def sources(self):
        out = []
        for r in self._q("SELECT * FROM sources ORDER BY id"):
            d = dict(r)
            cfg = json.loads(d.pop("config") or "{}")
            snap = d.pop("snapshot")
            d["snapshot"] = json.loads(snap) if snap else None
            # only non-secret settings go to the browser
            d["options"] = {k: cfg[k] for k in ("host", "username", "live", "movies") if k in cfg}
            d["count"] = self._q("SELECT COUNT(*) c FROM channels WHERE source_id=?", (r["id"],))[0]["c"]
            out.append(d)
        return out

    def presets(self):
        have = {r["url"] for r in self._q("SELECT url FROM sources")}
        return [{"group": g, "name": n, "url": u, "epg": e, "added": u in have} for g, n, u, e in PRESETS]

    def delete_source(self, sid):
        self._q("DELETE FROM sources WHERE id=?", (sid,), True)

    def set_epg_if_missing(self, sid, epg):
        self._q("UPDATE sources SET epg=? WHERE id=? AND (epg IS NULL OR epg='')", (epg, sid), True)

    def set_enabled(self, sid, on):
        self._q("UPDATE sources SET enabled=? WHERE id=?", (1 if on else 0, sid), True)

    def set_source_result(self, sid, error=None):
        self._q("UPDATE sources SET updated=?, error=? WHERE id=?", (time.time(), error, sid), True)

    def replace_channels(self, sid, channels):
        """Upsert the given channels; drop ones no longer listed. Keeps test results."""
        with self.lock:
            urls = {c.url for c in channels}
            self.db.executemany(
                "INSERT INTO channels(source_id,name,grp,logo,tvg_id,url,kind) VALUES(?,?,?,?,?,?,?) "
                "ON CONFLICT(source_id,url) DO UPDATE SET name=excluded.name, grp=excluded.grp, "
                "logo=excluded.logo, tvg_id=excluded.tvg_id, kind=excluded.kind",
                [(sid, c.name, c.group, c.logo, c.tvg_id, c.url, c.kind) for c in channels])
            old = self.db.execute("SELECT id,url FROM channels WHERE source_id=?", (sid,)).fetchall()
            self.db.executemany("DELETE FROM channels WHERE id=?",
                                [(r["id"],) for r in old if r["url"] not in urls])
            self.db.commit()

    # channels
    @staticmethod
    def _where(q="", group="", status="", ids=None, kind=""):
        cond, args = ["s.enabled=1"], []
        for w in (q or "").lower().split():
            cond.append("(LOWER(c.name) LIKE ? ESCAPE '\\' OR LOWER(c.grp) LIKE ? ESCAPE '\\')")
            like = "%" + w.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
            args += [like, like]
        if group:
            cond.append("c.grp=?")
            args.append(group)
        if status in ("ok", "dead", "unknown"):
            cond.append("c.status=?")
            args.append(status)
        if kind in ("live", "movie"):
            cond.append("c.kind=?")
            args.append(kind)
        elif kind == "sports":
            cond.append("c.kind='live'")
            cond.append("(" + " OR ".join(["LOWER(c.name) LIKE ?"] * len(SPORT_WORDS)
                                           + ["LOWER(c.grp) LIKE '%sport%'"]) + ")")
            args += ["%" + w + "%" for w in SPORT_WORDS]
        if ids:
            cond.append("c.id IN (%s)" % ",".join("?" * len(ids)))
            args += list(ids)
        return " AND ".join(cond), args

    def channel_rows(self, kind):
        """Channels of one kind from enabled sources, one row per stream link."""
        return [dict(r) for r in self._q(
            "SELECT c.id,c.name,c.grp,c.logo,c.tvg_id,c.url FROM channels c JOIN sources s "
            "ON s.id=c.source_id WHERE s.enabled=1 AND c.kind=? GROUP BY c.url "
            "ORDER BY c.name COLLATE NOCASE", (kind,))]

    def channel(self, cid):
        r = self._q("SELECT * FROM channels WHERE id=?", (cid,))
        return dict(r[0]) if r else None

    def query(self, q="", group="", status="", limit=200, offset=0, ids=None, kind=""):
        where, args = self._where(q, group, status, ids, kind)
        base = "FROM channels c JOIN sources s ON s.id=c.source_id WHERE " + where
        total = self._q("SELECT COUNT(*) n " + base, args)[0]["n"]
        rows = self._q("SELECT c.* " + base + " GROUP BY c.url ORDER BY c.name COLLATE NOCASE "
                       "LIMIT ? OFFSET ?", args + [limit, offset])
        return [dict(r) for r in rows], total

    def groups(self):
        return [r["grp"] for r in self._q(
            "SELECT DISTINCT c.grp FROM channels c JOIN sources s ON s.id=c.source_id "
            "WHERE s.enabled=1 AND c.grp<>'' ORDER BY c.grp COLLATE NOCASE")]

    def set_status(self, updates):
        """updates: (url, status) or (url, status, reason) tuples."""
        with self.lock:
            now = time.time()
            self.db.executemany("UPDATE channels SET status=?, checked=?, note=? WHERE url=?",
                                [(u[1], now, u[2] if len(u) > 2 else "", u[0]) for u in updates])
            self.db.commit()

    def clear_dead(self, urls):
        """Inconclusive re-test: a channel marked dead earlier goes back to untested."""
        with self.lock:
            self.db.executemany("UPDATE channels SET status='unknown', checked=?, note=? WHERE url=? AND status='dead'",
                                [(time.time(), why, u) for u, why in urls])
            self.db.commit()

    def enabled_epgs(self):
        from . import xtream
        out = []
        for r in self._q("SELECT type, epg, config FROM sources WHERE enabled=1"):
            if r["type"] == "xtream":
                c = json.loads(r["config"] or "{}")
                if c.get("host"):
                    out.append(xtream.epg_url(c["host"], c["username"], c["password"]))
            elif r["epg"]:
                out.append(r["epg"])
        return out

    def stats(self):
        r = self._q("SELECT COUNT(*) total, SUM(status='ok') ok, SUM(status='dead') dead "
                    "FROM channels c JOIN sources s ON s.id=c.source_id WHERE s.enabled=1")[0]
        return {"total": r["total"] or 0, "ok": r["ok"] or 0, "dead": r["dead"] or 0}
