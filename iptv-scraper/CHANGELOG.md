# Changelog

## 1.4.0
- IPTV app login, Xtream style: the app now works like a provider with one user. In Settings, copy the server address, username and password into an IPTV app's Xtream Codes login (IPTV Smarters, XCIPTV, TiviMate and similar) and it loads all your live channels and movies with categories. Stream links redirect to each channel's own source. Username can be changed and the password renewed.

## 1.3.7
- Playlist links for IPTV apps: Settings shows ready-to-paste links (all channels, working only, sports, live TV) that carry their own secret key, so IPTV apps can load the playlist without the app password. The key opens the playlist only, and "Make a new key" revokes old links. "Copy playlist link" on the Channels tab includes the key too.

## 1.3.6
- Sources tab: "Add free sports lists" adds the Samsung TV Plus, Plex, Tubi and Pluto TV lists (free sports channels including beIN SPORTS XTRA) and switches to the new Sports filter.
- Channels tab: new Sports choice in the type filter; Test and Export follow it.

## 1.3.5
- FastChannels source: you can now paste the playlist link copied from FastChannels' Feeds page (for example http://192.168.1.50:5523/feeds/default/m3u) as well as just the server address. Sources already added with the pasted link are repaired automatically.

## 1.3.4
- Every dead or untested channel now shows the reason (for example "HTTP 404", "Web page instead of a stream", "Name lookup failed", "Timed out"), also in `--check`.
- DASH (.mpd) streams are no longer mistaken for web pages; failed name lookups are retried three times before a channel is called dead.

## 1.3.3
- Update from the web page, including from a phone: Install update downloads and checks the new version, restarts the app by itself and reloads the page. No need to go to the PC.

## 1.3.2
- Stream testing identifies itself as VLC, since many providers refuse other clients. Channels wrongly marked dead earlier go back to untested when a re-test is inconclusive. HTML detection no longer relies on the Content-Type header alone.
- New `iptv-scraper.exe --check URL` explains why one stream is reported dead or working.

## 1.3.1
- Stream testing no longer wrongly marks working channels as dead. Only clear failures (404/410, unknown host, refused connection, a web page instead of a stream) count as dead; timeouts, rate limits and other temporary errors leave the channel's status unchanged. Each check retries once, uses longer timeouts, and follows multi-quality HLS playlists.

## 1.3.0
- Xtream Codes accounts: sign in with your provider login, see status, expiry and connections in use, refresh account info, choose Live TV and/or Movies. Several accounts supported.
- Movies alongside live channels, with a Live / Movies filter.
- Playlist file upload as a source.
- Play button on every channel, and `/` or `Ctrl+K` to jump to search.
- Existing databases upgrade automatically.

## 1.2.0
- Redesigned web interface: Channels, Sources and Settings tabs, light and dark themes, phone-friendly layout, notices and dialogs instead of browser pop-ups.
- Remote access is now a saved setting with a password, switched on and off in the app without restarting.
- Start with Windows (background mode) and a Quit button.
- Allow through Windows Firewall from Settings.
- App icon and Windows version information on the exe.
- Plain-English download errors; list refreshes correctly after quick tests.

## 1.1.1
- Replaced broken suggested sources with working daily-updated lists; guide links are read from playlists.

## 1.1.0
- Self-updater, remote access with password, more suggested sources.

## 1.0.0
- First release: playlist search, parallel stream testing, M3U export, local web app.
