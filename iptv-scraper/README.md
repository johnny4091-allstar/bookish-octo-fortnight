# IPTV Scraper (Windows)

Command-line tool that searches public IPTV playlists (default: [iptv-org](https://github.com/iptv-org/iptv)), tests which streams actually work using 25 parallel workers, and saves them as an `.m3u` playlist for VLC, Kodi and similar players.

## Build the .exe (on Windows)

Needs Python 3.8+ on PATH.

```bat
build_windows.bat
```

This produces `dist\iptv-scraper.exe`. The GitHub Actions workflow `windows-build.yml` also builds it on every push and uploads it as an artifact.

## Use

```bat
iptv-scraper.exe -c "bbc" -n 5
iptv-scraper.exe -c "news" -n 10 --auto-save -o my_news
iptv-scraper.exe -c "sports" -s https://example.com/my-playlist.m3u
iptv-scraper.exe --popular-channels
```

Double-click the exe for interactive mode. Ctrl+C stops testing and saves what was found so far.

| Option | Meaning |
|---|---|
| `-c, --channel` | name or keyword (all words must match) |
| `-n, --number` | working links to find (default 10) |
| `-o, --output` | file name without `.m3u` |
| `-d, --outdir` | output folder (default `playlists`) |
| `-s, --source` | playlist URL, repeatable (replaces the default) |
| `--auto-save` | don't ask before saving |

Output goes to `playlists\DD-MM-YYYY\HH-MM-SS-AM NAME.m3u`.

## Run from source

```bat
pip install -r requirements.txt
python -m iptv_scraper -c bbc
python -m pytest tests
```

## Scope

Uses only publicly distributed playlists you point it at. It does not scrape streaming-site pages or scan IP ranges. Make sure you have the right to watch what you find.
