"""M3U parsing and writing."""
import re
from dataclasses import dataclass

_ATTR = re.compile(r'([\w-]+)="([^"]*)"')


@dataclass
class Channel:
    name: str
    url: str
    group: str = ""
    logo: str = ""
    tvg_id: str = ""
    kind: str = "live"  # live | movie

    def to_m3u(self):
        attrs = f'tvg-id="{self.tvg_id}" tvg-logo="{self.logo}" group-title="{self.group}"'
        return f"#EXTINF:-1 {attrs},{self.name}\n{self.url}\n"


def parse_epg_url(text):
    """First guide URL named in the playlist header (url-tvg / x-tvg-url), if any."""
    head = (text[:2000].splitlines() or [""])[0]
    m = re.search(r'(?:url-tvg|x-tvg-url)="([^"]+)"', head)
    return m.group(1).split(",")[0].strip() if m else None


def parse_m3u(text):
    """Parse M3U text into a list of Channel objects."""
    channels, pending = [], None
    for raw in text.splitlines():
        line = raw.strip()
        if not line:
            continue
        if line.startswith("#EXTINF"):
            head, _, name = line.partition(",")
            attrs = dict(_ATTR.findall(head))
            pending = Channel(
                name=name.strip() or attrs.get("tvg-name", "Unknown"),
                url="",
                group=attrs.get("group-title", ""),
                logo=attrs.get("tvg-logo", ""),
                tvg_id=attrs.get("tvg-id", ""),
            )
        elif line.startswith("#"):
            continue
        elif pending is not None:
            if line.lower().startswith(("http://", "https://")):
                pending.url = line
                channels.append(pending)
            pending = None
    return channels


def write_m3u(path, channels, epg_url=None):
    with open(path, "w", encoding="utf-8", newline="\r\n") as f:
        f.write(f'#EXTM3U url-tvg="{epg_url}"\n' if epg_url else "#EXTM3U\n")
        for ch in channels:
            f.write(ch.to_m3u())
