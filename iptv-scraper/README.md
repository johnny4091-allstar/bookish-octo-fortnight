# IPTV Scraper (Windows)

Command-line tool that searches public IPTV playlists (default: [iptv-org](https://github.com/iptv-org/iptv)), tests which streams actually work using 25 parallel workers, and saves them as an `.m3u` playlist for VLC, Kodi and similar players.

## Build the .exe (on Windows)

Needs Python 3.8+ on PATH.

```bat
build_windows.bat
```

This produces `dist\iptv-scraper.exe`. The GitHub Actions workflow `windows-build.yml` also builds it on every push and uploads it as an artifact.

## Web app (default)

Double-click `iptv-scraper.exe` (or run it with no options). It starts a local server on `127.0.0.1:8765` and opens your browser:

1. **Refresh sources** downloads the playlists into a local database (`%APPDATA%\IPTVScraper\channels.db`). iptv-org is added by default.
2. Search by name, group or status.
3. **Test matching channels** checks the matching streams in parallel (up to the number you set). Results are stored, so you only test once.
4. **Download M3U** saves the current search, or **Copy playlist URL** gives a link for VLC/Kodi that stays live while the app runs. Set status to "Working" to export tested links only.

New installs start with iptv-org and Free-TV. Under Sources, **Suggested** buttons add community-run lists of free ad-supported channels (Pluto TV, Samsung TV Plus, Plex from i.mjh.nz). Those are third-party sites that can change or disappear. Add your own playlist URLs or a FastChannels server under Sources. The server only accepts requests addressed to localhost. Close the console window to quit.

## Access from other devices or outside your network

By default the app only listens on your own PC. To reach it from your phone or from outside the house:

```bat
iptv-scraper.exe --host 0.0.0.0 --password YOUR_PASSWORD
```

It refuses to start on a network address without a password. Sign in with any user name and that password. You can set the `IPTV_PASSWORD` environment variable instead of typing it on the command line.

- **At home (same Wi-Fi):** open `http://<your-PC-ip>:8765/`. If it doesn't load, run `iptv-scraper.exe --open-firewall` once. It asks for administrator permission and adds a Windows Firewall rule for port 8765 on all network types. Use `--port N` if you changed the port
- **From anywhere (recommended):** install [Tailscale](https://tailscale.com) on the PC and your phone, then open `http://<tailscale-name-or-ip>:8765/`. Nothing is exposed to the internet and no router changes are needed.
- **Router port forwarding:** possible but not recommended. The connection is plain HTTP, so the password travels unencrypted. If you do it, put it behind an HTTPS tunnel or reverse proxy and use a long password.

The password protects everything, including the playlist link. VLC and Kodi can use `http://user:password@host:8765/export.m3u?status=ok`.

## Updating

The web page shows an **Update** button when a newer release exists, and `iptv-scraper.exe --update` does the same from the command line (`--check-update` only checks). The new exe is downloaded, checked against its published SHA-256, and swapped in; restart the app afterwards. The old exe stays next to it as `iptv-scraper.exe.old` until the next start.

Releases come from tags named `iptv-vX.Y.Z` (for example `git tag iptv-v1.1.0 && git push origin iptv-v1.1.0`); the version must match `iptv_scraper/__init__.py`. If the GitHub repository is private, set the `IPTV_UPDATE_TOKEN` environment variable to a token that can read it.

## Command line

```bat
iptv-scraper.exe -c "bbc" -n 5
iptv-scraper.exe -c "news" -n 10 --auto-save -o my_news
iptv-scraper.exe -c "sports" -s https://example.com/my-playlist.m3u
iptv-scraper.exe --popular-channels
```

Run with `--web` to start the web app, or with any option below for the command line. Ctrl+C stops testing and saves what was found so far.

| Option | Meaning |
|---|---|
| `-c, --channel` | name or keyword (all words must match) |
| `-n, --number` | working links to find (default 10) |
| `-o, --output` | file name without `.m3u` |
| `-d, --outdir` | output folder (default `playlists`) |
| `-s, --source` | playlist URL, repeatable (replaces the default) |
| `--auto-save` | don't ask before saving |
| `--web`, `--port` | start the web app (default port 8765) |

Output goes to `playlists\DD-MM-YYYY\HH-MM-SS-AM NAME.m3u`.

## Use with FastChannels

[FastChannels](https://github.com/kineticman/FastChannels) is a self-hosted server (Docker, default port 5523) that gathers free streaming channels and your own subscriptions into M3U playlists with guide data. Point this tool at it to search and test channels:

```bat
iptv-scraper.exe --fastchannels 192.168.1.50 -c "news" -n 10
iptv-scraper.exe --fastchannels 192.168.1.50 --feed sports -c "nfl"
```

- `--feed SLUG` reads one FastChannels feed instead of the full lineup. The feed's guide URL is added to the saved playlist as `url-tvg`.
- FastChannels playlist entries point back at the FastChannels server, so the saved playlist only works while that server is reachable. Only the `/m3u` and feed endpoints are used. DRM capture and bridge features are not.

## Run from source

```bat
pip install -r requirements.txt
python -m iptv_scraper -c bbc
python -m pytest tests
```

## Scope

Uses only publicly distributed playlists you point it at. It does not scrape streaming-site pages or scan IP ranges. Make sure you have the right to watch what you find.
