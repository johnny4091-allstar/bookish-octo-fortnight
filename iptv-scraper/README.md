# IPTV Scraper

A Windows app that builds one searchable channel list from public IPTV playlists, tests which streams actually work, and exports clean M3U playlists for VLC, Kodi, TiviMate and similar players. It runs on your PC with a web interface you can open from your phone.

## Features

- **Channel database** built from any number of playlists, with search, group and status filters
- **Stream testing**, 25 links at a time, with results saved so you only test once
- **Playlist export** of exactly what you filtered, with the guide (EPG) link included
- **All kinds of sources**: playlist links, **Xtream Codes accounts**, uploaded playlist files, 40+ one-click suggestions (iptv-org, Free-TV, Pluto TV, Samsung TV Plus, Plex, Roku, Tubi) and FastChannels servers
- **Live TV and movies** in one searchable list, with a Live / Movies filter
- **Account status** for Xtream accounts: active or expired, expiry date, connections in use
- **Remote access** from your phone or anywhere, switched on once in Settings and remembered
- **Start with Windows**, running quietly in the background
- **One-click updates** with checksum verification
- Works with your own [FastChannels](https://github.com/kineticman/FastChannels) server as a source

## Getting started

1. Download `iptv-scraper.exe` from the [Releases](../../releases) page.
2. Double-click it. Your browser opens the app and downloads the default sources.
3. Search, click **Test these channels**, then **Download playlist** (choose the **Working** filter first to export only tested links).

Windows SmartScreen may warn about an unsigned app the first time. Choose **More info**, then **Run anyway**.

Your data (channels and settings) is stored in `%APPDATA%\IPTVScraper`.

## Remote access

Open **Settings > Remote access**, enter a password (at least 8 characters), and turn on **Allow access from other devices**. That is all; the choice is saved and applies every time the app starts.

- **Same Wi-Fi:** open the address shown in Settings, such as `http://192.168.1.50:8765/`, and sign in with any user name and your password. If it does not load, click **Allow through Windows Firewall** in Settings (it asks for administrator permission once).
- **Away from home:** install [Tailscale](https://tailscale.com) on the PC and your phone, then use the PC's Tailscale address. No router changes needed.
- **Security:** the connection is plain HTTP, so avoid forwarding a router port to it. Passwords are stored as salted hashes, and every request needs the password when remote access is on.

Playlist links work in players too: `http://user:password@your-pc:8765/export.m3u?status=ok`.

## Start with Windows

Turn on **Settings > Startup > Start with Windows**. The app then starts hidden when you sign in. Use **Settings > Quit** to stop it.

## Updating

The corner of the page shows **Update** when a newer release exists. You can also run `iptv-scraper.exe --update` (or `--check-update`). The download is verified against its published SHA-256 before it replaces the old exe; restart the app afterwards. If the repository is private, set `IPTV_UPDATE_TOKEN` to a token that can read it.

## Sources

Add them on the **Sources** tab, under **Add a source**:

| Type | What it is |
|---|---|
| **Playlist link** | Any `.m3u` or `.m3u8` address |
| **Xtream account** | Your own IPTV provider login (server, user name, password). Choose **Live TV**, **Movies** or both, then **Test & save** |
| **Playlist file** | An `.m3u` file from your PC, up to 64 MB |
| **FastChannels** | Your own [FastChannels](https://github.com/kineticman/FastChannels) server and optional feed |
| **Suggested** | One-click lists, grouped, with a filter box |

**Xtream accounts.** The app signs in to confirm the details, then shows the account's status, expiry date and how many of its connections are in use. **Refresh account info** checks again, and the **Live TV** and **Movies** switches change what is downloaded. You can add several accounts. The login is stored in `%APPDATA%\IPTVScraper` on this PC only and is never sent to the web page. Playlists you export from an account contain the login, so do not share them.

**Search.** The search box covers every source at once, live channels and movies. Press `/` or `Ctrl+K` to jump to it, and use **Play** on any row to open that stream in your video player.

Default sources are iptv-org and Free-TV. A source's guide link is read from its playlist automatically. Suggested lists are run by other people and can change or disappear; some only work in their own country.

## Command line

```bat
iptv-scraper.exe                          start the web app (default)
iptv-scraper.exe -c "bbc news" -n 10      find 10 working links and save an M3U
iptv-scraper.exe --update                 install the latest version
iptv-scraper.exe --open-firewall          add the Windows Firewall rule (asks permission)
iptv-scraper.exe --help                   all options
```

| Option | Meaning |
|---|---|
| `-c`, `-n`, `-o`, `-d`, `-s` | search term, number of links, output name, folder, playlist URL |
| `--fastchannels HOST --feed NAME` | read a FastChannels server |
| `--host`, `--password`, `--port` | override remote access and port for one run |
| `--background` | start without a window or browser |
| `--update`, `--check-update`, `--open-firewall`, `--version` | maintenance |

## Building from source

Needs Python 3.8 or newer.

```bat
pip install -r requirements.txt pytest
python -m pytest tests
python -m iptv_scraper                    run from source
build_windows.bat                         build dist\iptv-scraper.exe (with icon and version info)
```

Releases: push a tag named `iptv-vX.Y.Z` that matches `iptv_scraper/__init__.py`, or publish a release with that tag on GitHub. The release workflow builds the exe and attaches it with its checksum.

## Responsible use

This tool only reads playlists you point it at. It does not scrape streaming sites, scan networks, or bypass DRM or region limits. Use only streams you have the right to watch.
