PAGE = r"""<!doctype html>
<html lang="en"><head><meta charset="utf-8"><title>IPTV Scraper</title>
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="color-scheme" content="dark light">
<link rel="icon" href="/favicon.ico">
<style>
:root{--bg:#0e1117;--panel:#161b24;--panel2:#1c2330;--line:#2a3344;--fg:#e8ecf3;--mut:#8a94a8;--acc:#4f9dff;--acc-fg:#04101f;--ok:#3fb950;--bad:#f85149;--warn:#d29922;--r:10px}
@media (prefers-color-scheme:light){:root{--bg:#f3f5f9;--panel:#fff;--panel2:#f0f3f8;--line:#d9dfe9;--fg:#18202c;--mut:#5d697d;--acc:#1f6feb;--acc-fg:#fff}}
*{box-sizing:border-box}html{-webkit-text-size-adjust:100%}
body{margin:0;background:var(--bg);color:var(--fg);font:14px/1.5 "Segoe UI",system-ui,-apple-system,Roboto,sans-serif}
button,input,select{font:inherit;color:inherit}
button{background:var(--panel2);border:1px solid var(--line);border-radius:8px;padding:8px 14px;cursor:pointer;min-height:38px}
button:hover:not(:disabled){border-color:var(--acc)}button:disabled{opacity:.5;cursor:default}
button.primary{background:var(--acc);border-color:var(--acc);color:var(--acc-fg);font-weight:600}
button.danger{color:var(--bad)}button.ghost{background:transparent}
input[type=text],input[type=password],input[type=url],input[type=search],select{background:var(--bg);border:1px solid var(--line);border-radius:8px;padding:8px 12px;min-height:38px;min-width:0}
input:focus,select:focus,button:focus-visible{outline:2px solid var(--acc);outline-offset:1px}
header.top{position:sticky;top:0;z-index:20;background:var(--panel);border-bottom:1px solid var(--line);display:flex;align-items:center;gap:18px;padding:10px 20px;flex-wrap:wrap}
.brand{display:flex;align-items:center;gap:10px;font-weight:700;font-size:16px}.brand svg{width:28px;height:28px}
nav{display:flex;gap:4px}nav button{background:transparent;border:0;border-radius:8px;color:var(--mut);padding:8px 14px}
nav button[aria-current=page]{background:var(--panel2);color:var(--fg);font-weight:600}
.right{margin-left:auto;display:flex;align-items:center;gap:10px;color:var(--mut)}
main{max-width:1180px;margin:0 auto;padding:18px 20px 60px}
[hidden]{display:none!important}
.card{background:var(--panel);border:1px solid var(--line);border-radius:var(--r);padding:16px;margin-bottom:16px}
.card h2{margin:0 0 4px;font-size:15px}.card p.sub{margin:0 0 12px;color:var(--mut)}
.row{display:flex;gap:10px;flex-wrap:wrap;align-items:center}.row.grow>*:first-child{flex:1}.row.grow>input{min-width:180px}
.stats{display:flex;gap:10px;flex-wrap:wrap;margin-bottom:14px}
.stat{background:var(--panel);border:1px solid var(--line);border-radius:var(--r);padding:10px 16px;min-width:120px}
.stat b{display:block;font-size:20px}.stat span{color:var(--mut);font-size:12px;text-transform:uppercase;letter-spacing:.05em}
.stat.ok b{color:var(--ok)}.stat.bad b{color:var(--bad)}
.seg{display:inline-flex;border:1px solid var(--line);border-radius:8px;overflow:hidden}
.seg button{border:0;border-radius:0;background:var(--bg);color:var(--mut);padding:8px 12px}
.seg button[aria-pressed=true]{background:var(--acc);color:var(--acc-fg);font-weight:600}
.progress{position:sticky;top:57px;z-index:15;background:var(--panel);border:1px solid var(--line);border-radius:var(--r);padding:10px 14px;margin-bottom:14px;display:flex;gap:12px;align-items:center}
.progress[hidden]{display:none}.progress .bar{flex:1;height:6px;background:var(--line);border-radius:3px;overflow:hidden}.bar i{display:block;height:100%;background:var(--acc);width:0;transition:width .3s}
table{width:100%;border-collapse:collapse}th{position:sticky;top:0;text-align:left;color:var(--mut);font-size:12px;text-transform:uppercase;letter-spacing:.05em;padding:10px 12px;border-bottom:1px solid var(--line)}
td{padding:9px 12px;border-bottom:1px solid var(--line);vertical-align:middle}tr:last-child td{border-bottom:0}
td.name{display:flex;align-items:center;gap:10px;min-width:0}td.name span{overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
td.url{max-width:280px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;color:var(--mut);font-size:12px}
.logo{width:30px;height:30px;border-radius:6px;background:var(--panel2);object-fit:contain;flex:none}
.pill{padding:2px 10px;border-radius:999px;font-size:12px;font-weight:600}.pill.ok{background:#3fb95022;color:var(--ok)}.pill.dead{background:#f8514922;color:var(--bad)}.pill.unknown{background:var(--panel2);color:var(--mut)}
.empty{padding:40px 20px;text-align:center;color:var(--mut)}
.src{display:flex;gap:14px;align-items:flex-start;padding:12px 0;border-bottom:1px solid var(--line)}.src:last-child{border-bottom:0}
.src .meta{flex:1;min-width:0}.src .meta b{display:block}.src .meta small{color:var(--mut);display:block;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.err{background:#f8514918;color:var(--bad);border-radius:8px;padding:6px 10px;margin-top:6px;font-size:13px;word-break:break-word}
.sw{position:relative;display:inline-block;width:42px;height:24px;flex:none}.sw input{opacity:0;width:100%;height:100%;margin:0;position:absolute;cursor:pointer;z-index:1}
.sw i{position:absolute;inset:0;background:var(--line);border-radius:12px;transition:.15s}.sw i:before{content:"";position:absolute;left:3px;top:3px;width:18px;height:18px;background:#fff;border-radius:50%;transition:.15s}
.sw input:checked+i{background:var(--acc)}.sw input:checked+i:before{transform:translateX(18px)}.sw input:focus-visible+i{outline:2px solid var(--acc);outline-offset:2px}.sw input:disabled+i{opacity:.5}
.setting{display:flex;gap:14px;align-items:center;justify-content:space-between;padding:10px 0;border-bottom:1px solid var(--line)}.setting:last-of-type{border-bottom:0}
.setting small{display:block;color:var(--mut)}
.addr{display:inline-flex;gap:6px;align-items:center;background:var(--bg);border:1px solid var(--line);border-radius:8px;padding:4px 6px 4px 10px;margin:4px 6px 0 0;font-family:ui-monospace,Consolas,monospace;font-size:13px}
.addr button{padding:2px 8px;min-height:26px}
.chips{display:flex;flex-wrap:wrap;gap:8px;margin:8px 0 14px}.chips button{border-radius:999px;padding:5px 12px;min-height:32px}
.acct{display:flex;flex-wrap:wrap;gap:6px 18px;margin-top:8px;padding:10px 12px;background:var(--bg);border:1px solid var(--line);border-radius:8px}.acct div{min-width:120px}.acct span{display:block;color:var(--mut);font-size:11px;text-transform:uppercase;letter-spacing:.05em}.acct b{font-weight:600}
.actions{display:flex;flex-wrap:wrap;gap:8px;align-items:center;margin-top:8px}.actions label{display:inline-flex;gap:8px;align-items:center;color:var(--mut)}.addpanel{margin-top:14px}.addpanel .row{margin-bottom:10px}
button.play{padding:4px 12px;min-height:30px}
.ok-text{color:var(--ok)}.bad-text{color:var(--bad)}.mut{color:var(--mut)}.hint{color:var(--mut);font-size:13px;margin-top:8px}
#toasts{position:fixed;right:16px;bottom:16px;display:flex;flex-direction:column;gap:8px;z-index:60;max-width:min(420px,calc(100vw - 32px))}
.toast{background:var(--panel);border:1px solid var(--line);border-left:4px solid var(--acc);border-radius:8px;padding:10px 14px;box-shadow:0 6px 24px #0006}
.toast.bad{border-left-color:var(--bad)}.toast.ok{border-left-color:var(--ok)}
dialog{background:var(--panel);color:var(--fg);border:1px solid var(--line);border-radius:12px;padding:20px;max-width:420px;width:calc(100vw - 32px)}
dialog::backdrop{background:#0009}dialog h3{margin:0 0 8px}dialog .row{justify-content:flex-end;margin-top:16px}
@media (max-width:720px){
 header.top{padding:8px 12px;gap:8px}.brand span{display:none}nav{order:3;width:100%}nav button{flex:1}.right{margin-left:auto}
 main{padding:12px 12px 60px}.progress{top:92px}
 table,thead,tbody,tr,td{display:block}thead{display:none}
 tr{padding:10px 12px;border-bottom:1px solid var(--line)}td{border:0;padding:2px 0}td.url{max-width:none}
 td.name{font-weight:600}.stat{flex:1;min-width:96px}.src{flex-wrap:wrap}
}
</style></head><body>
<header class="top">
 <div class="brand"><svg viewBox="0 0 32 32" aria-hidden="true"><defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#4f9dff"/><stop offset="1" stop-color="#2460d6"/></linearGradient></defs><rect width="32" height="32" rx="7" fill="url(#g)"/><path d="M13 9l10 7-10 7z" fill="#fff"/></svg><span>IPTV Scraper</span></div>
 <nav aria-label="Sections"><button data-tab="channels">Channels</button><button data-tab="sources">Sources</button><button data-tab="settings">Settings</button></nav>
 <div class="right"><span id="ver"></span><button id="updbtn" class="primary" hidden></button></div>
</header>
<main>
<div id="progress" class="progress" hidden><span id="pmsg">Working...</span><div class="bar"><i></i></div><button id="stop">Stop</button></div>

<section id="tab-channels" hidden>
 <div class="stats"><div class="stat"><b id="s-total">0</b><span>Channels</span></div><div class="stat ok"><b id="s-ok">0</b><span>Working</span></div><div class="stat bad"><b id="s-dead">0</b><span>Dead</span></div></div>
 <div class="card">
  <div class="row grow"><input type="search" id="q" placeholder="Search all channels and movies (press / to jump here)" aria-label="Search channels">
   <select id="group" aria-label="Group"><option value="">All groups</option></select>
   <div class="seg" id="status" role="group" aria-label="Status"><button data-v="" aria-pressed="true">All</button><button data-v="ok" aria-pressed="false">Working</button><button data-v="dead" aria-pressed="false">Dead</button><button data-v="unknown" aria-pressed="false">Untested</button></div>
   <div class="seg" id="kind" role="group" aria-label="Type"><button data-v="" aria-pressed="true">All types</button><button data-v="live" aria-pressed="false">Live TV</button><button data-v="movie" aria-pressed="false">Movies</button><button data-v="sports" aria-pressed="false">Sports</button></div></div>
  <div class="row" style="margin-top:12px">
   <button id="test" class="primary">Test these channels</button>
   <select id="limit" aria-label="How many to test"><option value="100">up to 100</option><option value="300" selected>up to 300</option><option value="1000">up to 1,000</option><option value="3000">up to 3,000</option></select>
   <span style="flex:1"></span><span id="count" class="mut"></span>
   <button id="dl">Download playlist</button><button id="copy">Copy playlist link</button></div>
  <p class="hint">Testing checks the channels shown by the current search and filters. The playlist uses the same filters; choose <b>Working</b> to export only tested links.</p>
 </div>
 <div class="card" style="padding:0;overflow:hidden"><table><thead><tr><th>Channel</th><th>Group</th><th>Status</th><th>Stream</th><th></th></tr></thead><tbody id="rows"></tbody></table>
  <div id="empty" class="empty" hidden></div></div>
 <div class="row" style="justify-content:center"><button id="more" hidden>Show more</button></div>
</section>

<section id="tab-sources" hidden>
 <div class="card"><div class="row"><div style="flex:1"><h2>Your sources</h2><p class="sub" style="margin:0">Playlists the channel list is built from. Turn one off to hide its channels.</p></div><button id="refresh" class="primary">Refresh all</button></div>
  <div id="sources" style="margin-top:8px"></div></div>
 <div class="card"><h2>Add a source</h2><p class="sub">Playlists, provider accounts or your own files.</p>
  <div class="seg" id="addtype" role="group" aria-label="Source type"><button data-v="url" aria-pressed="true">Playlist link</button><button data-v="xtream" aria-pressed="false">Xtream account</button><button data-v="file" aria-pressed="false">Playlist file</button><button data-v="fc" aria-pressed="false">FastChannels</button></div>
  <div id="add-url" class="addpanel"><div class="row grow"><input type="text" id="sname" placeholder="Name (optional)" style="max-width:240px"><input type="url" id="surl" placeholder="https://example.com/playlist.m3u"><button id="addsrc" class="primary">Add</button></div>
   <p class="hint">Any link to an .m3u or .m3u8 playlist.</p></div>
  <div id="add-xtream" class="addpanel" hidden>
   <div class="row grow"><input type="text" id="xname" placeholder="Name (optional)" style="max-width:240px"><input type="text" id="xhost" placeholder="Server, e.g. provider.example.com:8080" autocapitalize="off" autocorrect="off"></div>
   <div class="row grow"><input type="text" id="xuser" placeholder="User name" autocomplete="off" autocapitalize="off"><input type="password" id="xpass" placeholder="Password" autocomplete="new-password"></div>
   <div class="row"><label class="actions" style="margin:0"><span class="sw"><input type="checkbox" id="xlive" checked><i></i></span>Live TV</label><label class="actions" style="margin:0"><span class="sw"><input type="checkbox" id="xmovies"><i></i></span>Movies</label><span style="flex:1"></span><button id="addx" class="primary">Test &amp; save</button></div>
   <p class="hint">Use the details from your own IPTV provider. The login is stored on this PC only, and playlists you export from an account contain it, so do not share them.</p></div>
  <div id="add-file" class="addpanel" hidden><div class="row grow"><input type="text" id="fname" placeholder="Name (optional)" style="max-width:240px"><input type="file" id="ffile" accept=".m3u,.m3u8,.txt,audio/x-mpegurl"><button id="addf" class="primary">Upload</button></div>
   <p class="hint">Channels from the file are added once. Upload it again after you change it.</p></div>
  <div id="add-fc" class="addpanel" hidden><div class="row grow"><input type="text" id="fchost" placeholder="Server or playlist link, e.g. 192.168.1.50" style="max-width:260px"><input type="text" id="fcfeed" placeholder="Feed name (optional)"><button id="addfc" class="primary">Add</button></div>
   <p class="hint">Reads the playlist and guide from your own FastChannels install.</p></div>
 </div>
 <div class="card"><h2>Free sports and beIN SPORTS XTRA</h2><p class="sub">One click adds the free lists that carry beIN SPORTS XTRA and other free sports channels (Samsung TV Plus, Plex, Tubi and Pluto TV), then shows the Sports filter. Paid services such as Peacock, YouTube TV and beIN SPORTS CONNECT are not included.</p><div class="row"><button id="addsports" class="primary">Add free sports lists</button></div></div>
 <div class="card"><h2>Suggested sources</h2><p class="sub">Free channel lists run by other people. They can change or disappear, and some only work in their own country.</p>
  <input type="search" id="psearch" placeholder="Filter suggestions, e.g. pluto, uk" aria-label="Filter suggestions" style="width:100%;max-width:360px"><div id="presets"></div></div>
</section>

<section id="tab-settings" hidden>
 <div class="card"><h2>Remote access</h2><p class="sub">Open the app from your phone or other devices. It stays on after restarts, so you only set it up once.</p>
  <div class="setting"><div><b>Allow access from other devices</b><small id="remote-state"></small></div><label class="sw"><input type="checkbox" id="remote"><i></i></label></div>
  <div id="addrs" style="display:none;padding:8px 0"></div>
  <div class="row grow" style="margin-top:10px"><input type="password" id="pw" autocomplete="new-password" placeholder="Password (at least 8 characters)"><button id="savepw">Save password</button></div>
  <p class="hint" id="pwhint"></p>
  <div class="row" style="margin-top:10px"><button id="firewall" hidden>Allow through Windows Firewall</button></div>
  <p class="hint">On your home Wi-Fi, open the address shown here once remote access is on. From anywhere else, install <b>Tailscale</b> on this PC and your phone and use this PC's Tailscale address. Avoid opening a router port: the connection is not encrypted.</p></div>
 <div class="card"><h2>Startup</h2>
  <div class="setting"><div><b>Start with Windows</b><small id="auto-hint">Runs quietly in the background when you sign in.</small></div><label class="sw"><input type="checkbox" id="autostart"><i></i></label></div>
  <div class="setting"><div><b>Open the browser on start</b><small>Turn off if you only use it from other devices.</small></div><label class="sw"><input type="checkbox" id="openbrowser"><i></i></label></div></div>
 <div class="card"><h2>IPTV app login (Xtream style)</h2><p class="sub">Use this like a provider login in IPTV apps such as IPTV Smarters, TiviMate or XCIPTV: choose <b>Xtream Codes / Xtream API login</b>, then enter the server, username and password below. Your app gets all your channels and movies with no playlist link.</p><div id="xtcard"></div>
  <div class="row"><input type="text" id="xtuser" aria-label="Username" placeholder="Username" style="max-width:200px"><button id="xtsave">Save username</button><button id="xtnew">Make a new password</button></div>
  <p class="hint">Plain HTTP: use this on your home network, or through Tailscale or an HTTPS tunnel when away. Anyone with the username and password can watch your channels, so do not share them. Remote access must be on for other devices to connect.</p></div>
 <div class="card"><h2>Playlist links for IPTV apps</h2><p class="sub">Paste one of these into an IPTV app (TiviMate, IPTV Smarters, VLC, Kodi and similar). The link carries its own secret key, so the app does not need your password. Anyone with the link can read the playlist, which contains your provider logins, so keep it private.</p><div id="plinks"></div><div class="row"><button id="newkey">Make a new key</button></div><p class="hint">A new key stops every link you pasted before. If this page was opened as 127.0.0.1, turn on remote access above so the links use your PC's network address.</p></div>
 <div class="card"><h2>Updates</h2><p class="sub" id="upd-text">Checking...</p><div class="row"><button id="chkupd">Check for updates</button><button id="doupd" class="primary" hidden>Install update</button></div></div>
 <div class="card"><h2>About</h2><p class="sub" id="about">IPTV Scraper</p><div class="row"><button id="quit" class="danger">Quit IPTV Scraper</button></div>
  <p class="hint">Use only streams you have the right to watch. Playlist contents come from third parties.</p></div>
</section>
</main>
<div id="toasts" aria-live="polite"></div>
<dialog id="dlg"><h3 id="dlg-t"></h3><div id="dlg-b" class="mut"></div><div class="row"><button id="dlg-no">Cancel</button><button id="dlg-yes" class="primary">OK</button></div></dialog>
<script>
const $=id=>document.getElementById(id);
const el=(t,txt,cls)=>{const e=document.createElement(t);if(txt!==undefined)e.textContent=txt;if(cls)e.className=cls;return e};
async function api(path,body){
 const opt=body===undefined?{}:{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)};
 const r=await fetch(path,opt);let j={};try{j=await r.json()}catch(e){}
 if(!r.ok&&!j.error)j.error='Request failed ('+r.status+')';return j}
function toast(msg,kind){const t=el('div',msg,'toast '+(kind||''));$('toasts').append(t);setTimeout(()=>t.remove(),kind==='bad'?7000:4000)}
function ask(title,body,yes){return new Promise(res=>{$('dlg-t').textContent=title;$('dlg-b').textContent=body;$('dlg-yes').textContent=yes||'OK';
 const d=$('dlg');const done=v=>{d.close();res(v)};$('dlg-yes').onclick=()=>done(true);$('dlg-no').onclick=()=>done(false);d.oncancel=()=>res(false);d.showModal()})}
function ago(ts){if(!ts)return 'never';const s=Math.max(0,Date.now()/1000-ts);if(s<90)return 'just now';if(s<5400)return Math.round(s/60)+' min ago';if(s<172800)return Math.round(s/3600)+' h ago';return Math.round(s/86400)+' days ago'}
async function copy(text,label){try{await navigator.clipboard.writeText(text);toast((label||'Copied')+' copied','ok')}catch(e){window.prompt('Copy this:',text)}}

/* ---- tabs ---- */
function showTab(name){if(!['channels','sources','settings'].includes(name))name='channels';
 ['channels','sources','settings'].forEach(t=>{$('tab-'+t).hidden=t!==name});
 document.querySelectorAll('nav button').forEach(b=>{if(b.dataset.tab===name)b.setAttribute('aria-current','page');else b.removeAttribute('aria-current')});
 if(name==='settings')loadSettings();location.hash=name}
document.querySelectorAll('nav button').forEach(b=>b.onclick=()=>showTab(b.dataset.tab));

/* ---- channels ---- */
let offset=0,total=0,statusVal='',kindVal='',wasRunning=false,pollTimer,deb;
const qs=()=>new URLSearchParams({q:$('q').value,group:$('group').value,status:statusVal,kind:kindVal});
function row(c){const tr=el('tr'),n=el('td',null,'name');
 if(c.logo&&/^https?:/.test(c.logo)){const i=el('img',null,'logo');i.loading='lazy';i.referrerPolicy='no-referrer';i.alt='';i.src=c.logo;i.onerror=()=>i.remove();n.append(i)}
 n.append(el('span',c.name));const s=el('td'),u=el('td',null,'url');const pl=el('span',c.status==='unknown'?'untested':c.status,'pill '+c.status);if(c.note)pl.title=c.note;s.append(pl);if(c.note&&c.status!=='ok')s.append(el('div',c.note,'err'));
 const link=el('span',c.url);link.title=c.url;u.append(link);u.style.cursor='copy';u.onclick=()=>copy(c.url,'Stream link');
 const a=el('td'),pb=el('button','Play','play');pb.title='Open in your video player';pb.onclick=()=>{location.href='/channel.m3u?id='+c.id};a.append(pb);
 tr.append(n,el('td',c.grp,'mut'),s,u,a);return tr}
async function list(reset){if(reset){offset=0;$('rows').replaceChildren()}
 const r=await api('/api/channels?'+qs()+'&offset='+offset+'&limit=200');if(r.error)return;
 total=r.total;r.rows.forEach(c=>$('rows').append(row(c)));offset+=r.rows.length;
 $('count').textContent=total.toLocaleString()+' match';$('more').hidden=offset>=total;
 const e=$('empty');e.hidden=total>0;if(!total){e.replaceChildren(el('div','No channels to show.'),el('div','Add or refresh sources on the Sources tab, or change your search.','mut'))}}
$('q').addEventListener('input',()=>{clearTimeout(deb);deb=setTimeout(()=>list(true),250)});
$('group').onchange=()=>list(true);
document.querySelectorAll('#status button').forEach(b=>b.onclick=()=>{statusVal=b.dataset.v;document.querySelectorAll('#status button').forEach(x=>x.setAttribute('aria-pressed',x===b));list(true)});
document.querySelectorAll('#kind button').forEach(b=>b.onclick=()=>{kindVal=b.dataset.v;document.querySelectorAll('#kind button').forEach(x=>x.setAttribute('aria-pressed',x===b));list(true)});
$('more').onclick=()=>list(false);
document.addEventListener('keydown',e=>{const t=e.target.tagName;if((e.key==='/'&&!['INPUT','TEXTAREA','SELECT'].includes(t))||(e.key==='k'&&(e.ctrlKey||e.metaKey))){e.preventDefault();showTab('channels');$('q').focus();$('q').select()}});
$('test').onclick=async()=>{const r=await api('/api/test',{q:$('q').value,group:$('group').value,status:statusVal,kind:kindVal,limit:+$('limit').value});if(r.error)toast(r.error,'bad');else if(!r.started)toast('Another task is already running.');else wasRunning=true;load(false)};
$('stop').onclick=async()=>{await api('/api/cancel',{});load(false)};
$('dl').onclick=()=>{location.href='/export.m3u?'+qs()};
$('copy').onclick=()=>copy(playlistBase()+'/export.m3u?'+qs()+'&key='+encodeURIComponent((cfg||{}).playlist_key||''),'Playlist link');

/* ---- sources ---- */
function renderSources(list){const box=$('sources');box.replaceChildren();
 if(!list.length){box.append(el('div','No sources yet. Add one below.','empty'));return}
 list.forEach(s=>{const r=el('div',null,'src'),m=el('div',null,'meta');m.append(el('b',s.name),el('small',s.type==='xtream'?'Xtream account · '+(s.options.host||''):s.type==='file'?'Uploaded file':s.url));
  m.append(el('small',`${s.count.toLocaleString()} ${s.count===1?'channel':'channels'} · updated ${ago(s.updated)}`));if(s.error)m.append(el('div',s.error,'err'));
  if(s.type==='xtream')m.append(account(s));
  const sw=el('label',null,'sw'),cb=el('input');cb.type='checkbox';cb.checked=!!s.enabled;cb.setAttribute('aria-label','Use '+s.name);
  cb.onchange=async()=>{await api(`/api/sources/${s.id}/${cb.checked?'enable':'disable'}`,{});load(true)};sw.append(cb,el('i'));
  const d=el('button','Remove',null);d.className='danger ghost';
  d.onclick=async()=>{if(await ask('Remove source?',`"${s.name}" and its ${s.count.toLocaleString()} channels will be removed from the list.`,'Remove')){await api(`/api/sources/${s.id}/delete`,{});toast('Source removed');load(true)}};
  r.append(sw,m,d);box.append(r)})}
function fmtDate(ts){return new Date(ts*1000).toLocaleDateString(undefined,{year:'numeric',month:'short',day:'numeric'})}
function account(s){const w=el('div'),a=el('div',null,'acct'),n=s.snapshot;
 const f=(k,v,cls)=>{const d=el('div');d.append(el('span',k),el('b',v,cls));a.append(d)};
 if(n){const st=(n.status||'').toLowerCase();const left=n.expires?Math.ceil((n.expires*1000-Date.now())/864e5):null;
  f('Account',n.status+(n.trial?' (trial)':''),st==='active'?'ok-text':'bad-text');
  f('Expires',n.expires?fmtDate(n.expires)+(left!==null?(left<0?' (expired)':` (${left} day${left===1?'':'s'} left)`):''):'No expiry');
  f('Connections',(n.active_connections??'?')+' of '+(n.max_connections??'?')+' in use');
  if(n.server&&n.server.timezone)f('Server time zone',n.server.timezone);
  f('Checked',ago(n.fetched))}
 else f('Account','Not checked yet');
 w.append(a);const act=el('div',null,'actions');
 const rb=el('button','Refresh account info');rb.onclick=async()=>{rb.disabled=true;const r=await api(`/api/xtream/${s.id}/snapshot`,{});if(r.error)toast(r.error,'bad');else toast('Account info updated','ok');load(false)};
 const mk=(label,key)=>{const l=el('label'),sw=el('span',null,'sw'),cb=el('input');cb.type='checkbox';cb.checked=!!s.options[key];
  cb.onchange=async()=>{const body={live:key==='live'?cb.checked:!!s.options.live,movies:key==='movies'?cb.checked:!!s.options.movies};
   const r=await api(`/api/xtream/${s.id}/options`,body);if(r.error){cb.checked=!cb.checked;return toast(r.error,'bad')}
   toast(label+(cb.checked?' will be included.':' removed.')+' Updating...','ok');const rr=await api('/api/refresh',{id:s.id});if(rr.started)wasRunning=true;load(true)};
  sw.append(cb,el('i'));l.append(sw,document.createTextNode(label));return l};
 act.append(rb,mk('Live TV','live'),mk('Movies','movies'));w.append(act);return w}
let presetData=[];
function renderPresets(){const box=$('presets'),f=$('psearch').value.toLowerCase().trim();box.replaceChildren();
 const todo=presetData.filter(p=>!p.added&&(!f||(p.name+' '+p.group).toLowerCase().includes(f)));
 if(!todo.length){box.append(el('p',presetData.every(p=>p.added)?'All suggested sources are added.':'No suggestions match.','hint'));return}
 const groups={};todo.forEach(p=>(groups[p.group]=groups[p.group]||[]).push(p));
 Object.keys(groups).forEach(g=>{box.append(el('div',g,'mut'));const c=el('div',null,'chips');
  groups[g].forEach(p=>{const b=el('button','+ '+p.name);b.title=p.url;b.onclick=async()=>{b.disabled=true;const r=await api('/api/sources',{name:p.name,url:p.url,epg:p.epg});if(r.error){toast(r.error,'bad');b.disabled=false;return}toast('Added '+p.name+'. Downloading...','ok');if((await api('/api/refresh',{})).started)wasRunning=true;load(true)};c.append(b)});box.append(c)})}
$('psearch').oninput=renderPresets;
$('addsports').onclick=async()=>{const b=$('addsports');b.disabled=true;
 const want=['Samsung TV Plus (US)','Plex free channels (US)','Tubi live TV (ALL)','Pluto TV (US)'];let added=0;
 for(const p of presetData.filter(p=>want.includes(p.name)&&!p.added)){const r=await api('/api/sources',{name:p.name,url:p.url,epg:p.epg});if(r.error)toast(r.error,'bad');else added++}
 if(added&&(await api('/api/refresh',{})).started)wasRunning=true;
 toast(added?'Added '+added+' list(s). Downloading...':'Those lists are already added.','ok');
 showTab('channels');$('q').value='';kindVal='sports';document.querySelectorAll('#kind button').forEach(x=>x.setAttribute('aria-pressed',x.dataset.v==='sports'));b.disabled=false;load(true)};
document.querySelectorAll('#addtype button').forEach(b=>b.onclick=()=>{document.querySelectorAll('#addtype button').forEach(x=>x.setAttribute('aria-pressed',x===b));['url','xtream','file','fc'].forEach(t=>$('add-'+t).hidden=t!==b.dataset.v)});
$('addsrc').onclick=async()=>{const r=await api('/api/sources',{name:$('sname').value,url:$('surl').value});if(r.error)return toast(r.error,'bad');$('sname').value=$('surl').value='';toast('Source added. Click Refresh all to download it.','ok');load(true)};
$('addfc').onclick=async()=>{const h=$('fchost').value.trim();if(!h)return toast('Enter the FastChannels server address.','bad');const r=await api('/api/sources',{name:'FastChannels '+(h.replace(/^https?:\/\//,'').split('/')[0]),fastchannels:h,feed:$('fcfeed').value});if(r.error)return toast(r.error,'bad');toast('FastChannels added. Click Refresh all.','ok');load(true)};
$('addx').onclick=async()=>{const b=$('addx');b.disabled=true;b.textContent='Checking...';
 const r=await api('/api/xtream',{name:$('xname').value,host:$('xhost').value,username:$('xuser').value.trim(),password:$('xpass').value,live:$('xlive').checked,movies:$('xmovies').checked});
 b.disabled=false;b.textContent='Test & save';if(r.error)return toast(r.error,'bad');
 $('xpass').value='';$('xname').value=$('xhost').value=$('xuser').value='';toast('Signed in. Downloading channels...','ok');if(r.started)wasRunning=true;load(true)};
$('addf').onclick=async()=>{const f=$('ffile').files[0];if(!f)return toast('Choose a playlist file first.','bad');
 if(f.size>64*1024*1024)return toast('That file is too large (limit 64 MB).','bad');
 const text=await f.text();const r=await api('/api/sources/file',{name:$('fname').value||f.name.replace(/\.[^.]+$/,''),content:text});
 if(r.error)return toast(r.error,'bad');$('ffile').value='';$('fname').value='';toast(r.count.toLocaleString()+(r.count===1?' channel':' channels')+' added from the file.','ok');load(true)};
$('refresh').onclick=async()=>{const r=await api('/api/refresh',{});if(!r.started)toast('Another task is already running.');else wasRunning=true;load(false)};

/* ---- shared state / progress ---- */
async function load(relist){
 const s=await api('/api/state');if(s.error)return;
 $('s-total').textContent=s.stats.total.toLocaleString();$('s-ok').textContent=s.stats.ok.toLocaleString();$('s-dead').textContent=s.stats.dead.toLocaleString();
 renderSources(s.sources);presetData=s.presets;renderPresets();
 const g=$('group'),cur=g.value;g.replaceChildren(new Option('All groups',''));s.groups.forEach(x=>g.append(new Option(x,x)));g.value=cur;
 const j=s.job,p=$('progress');p.hidden=!j.running;
 if(j.running){p.querySelector('i').style.width=(j.total?100*j.done/j.total:0)+'%';
  $('pmsg').textContent=j.kind==='test'?`Testing ${j.done}/${j.total} · ${j.ok} working`:`${j.message||'Working...'} ${j.done}/${j.total}`;
  clearTimeout(pollTimer);pollTimer=setTimeout(()=>load(false),700)}
 ['test','refresh','addsrc','addfc'].forEach(i=>$(i).disabled=j.running);
 if(!j.running&&wasRunning&&j.message)toast(j.message,/fail|error/i.test(j.message)?'bad':'ok');
 if(relist||(wasRunning&&!j.running))await list(true);wasRunning=j.running}

/* ---- settings ---- */
let cfg=null;
function playlistBase(){return cfg&&cfg.remote_now&&cfg.addresses&&cfg.addresses.length?'http://'+cfg.addresses[0]+':'+cfg.port:location.origin}
function renderLinks(){const box=$('plinks');if(!box||!cfg)return;box.replaceChildren();
 [['All channels',''],['Working channels only','status=ok'],['Sports','kind=sports'],['Live TV only','kind=live']].forEach(([label,extra])=>{
  const url=playlistBase()+'/export.m3u?'+(extra?extra+'&':'')+'key='+encodeURIComponent(cfg.playlist_key||'');
  const r=el('div',null,'row grow'),i=el('input');i.type='text';i.readOnly=true;i.value=url;i.setAttribute('aria-label',label+' playlist link');i.style.maxWidth='420px';
  const b=el('button','Copy');b.onclick=()=>copy(url,label+' link');r.append(el('b',label),i,b);box.append(r)})}
$('newkey').onclick=async()=>{if(!await ask('Make a new key?','Links you already pasted into IPTV apps stop working and need the new link.','Make new key'))return;const r=await api('/api/settings/playlist-key',{});if(r.error)return toast(r.error,'bad');cfg.playlist_key=r.playlist_key;renderLinks();toast('New key made. Copy the new links.','ok')};
function renderXt(){const box=$('xtcard');if(!box||!cfg)return;box.replaceChildren();
 const srv=playlistBase();$('xtuser').value=cfg.xt_user||'';
 [['Server',srv],['Username',cfg.xt_user],['Password',cfg.xt_pass]].forEach(([l,v])=>{const r=el('div',null,'row grow'),i=el('input');i.type='text';i.readOnly=true;i.value=v||'';i.setAttribute('aria-label',l);i.style.maxWidth='320px';
  const b=el('button','Copy');b.onclick=()=>copy(v||'',l);r.append(el('b',l),i,b);box.append(r)})}
$('xtsave').onclick=async()=>{const r=await api('/api/settings/xtream-login',{username:$('xtuser').value.trim()});if(r.error)return toast(r.error,'bad');cfg.xt_user=r.xt_user;cfg.xt_pass=r.xt_pass;renderXt();toast('Username saved.','ok')};
$('xtnew').onclick=async()=>{if(!await ask('Make a new password?','Apps using the old password stop working until you enter the new one.','Make new password'))return;const r=await api('/api/settings/xtream-login',{new_password:true});if(r.error)return toast(r.error,'bad');cfg.xt_pass=r.xt_pass;renderXt();toast('New password made.','ok')};
async function loadSettings(){const s=await api('/api/settings');if(s.error)return;cfg=s;
 renderLinks();renderXt();$('remote').checked=s.remote;$('openbrowser').checked=s.open_browser;
 $('remote-state').textContent=s.remote_now?'On: other devices can connect (password required).':'Off: only this PC can open the app.';
 if(s.cli_override)$('remote-state').textContent+=' (this run was started with a command-line override)';
 const a=$('addrs');a.replaceChildren();a.style.display=s.remote_now&&s.addresses.length?'block':'none';
 if(s.remote_now){a.append(el('div','Open one of these on a device on the same Wi-Fi:','mut'));s.addresses.forEach(ip=>{const u=`http://${ip}:${s.port}/`,c=el('span',null,'addr');c.append(el('span',u));const b=el('button','Copy');b.onclick=()=>copy(u,'Address');c.append(b);a.append(c)})}
 $('pwhint').textContent=s.has_password?'A password is saved. Enter a new one to change it.':'No password yet. Set one before turning remote access on.';
 $('firewall').hidden=!s.firewall_supported||!s.remote_now;
 const au=$('autostart');au.checked=s.autostart.enabled;au.disabled=!s.autostart.supported;
 $('auto-hint').textContent=s.autostart.supported?'Runs quietly in the background when you sign in.':'Available in the Windows .exe only.';
 $('about').textContent='IPTV Scraper version '+s.version+(s.port?' · port '+s.port:'');$('ver').textContent='v'+s.version}
async function applyRemote(on){const pw=$('pw').value;
 if(on&&!cfg.has_password&&pw.length<cfg.min_password){$('remote').checked=false;$('pw').focus();return toast('Set a password first (at least '+cfg.min_password+' characters).','bad')}
 const r=await api('/api/settings',{remote:on,password:pw||undefined});
 if(r.error){$('remote').checked=!on;return toast(r.error,'bad')}
 $('pw').value='';toast(on?'Remote access is on. You may be asked to sign in.':'Remote access is off.','ok');
 setTimeout(()=>{loadSettings();load(false)},1200)}
$('remote').onchange=e=>applyRemote(e.target.checked);
$('savepw').onclick=async()=>{const pw=$('pw').value;if(pw.length<cfg.min_password)return toast('Password must be at least '+cfg.min_password+' characters.','bad');
 const r=await api('/api/settings',{password:pw});if(r.error)return toast(r.error,'bad');$('pw').value='';toast('Password saved. You may be asked to sign in again.','ok');setTimeout(loadSettings,1200)};
$('openbrowser').onchange=async e=>{const r=await api('/api/settings',{open_browser:e.target.checked});if(r.error)toast(r.error,'bad')};
$('autostart').onchange=async e=>{const r=await api('/api/settings/autostart',{enabled:e.target.checked});if(r.error){e.target.checked=!e.target.checked;toast(r.error,'bad')}else toast(e.target.checked?'Will start with Windows.':'Will not start with Windows.','ok')};
$('firewall').onclick=async()=>{const r=await api('/api/settings/firewall',{});toast(r.message||r.error,r.ok?'ok':'bad')};
$('quit').onclick=async()=>{if(await ask('Quit IPTV Scraper?','The app stops and this page will no longer work until you start it again.','Quit')){await api('/api/quit',{});document.body.replaceChildren(Object.assign(el('div','IPTV Scraper has stopped. You can close this tab.','empty'),{style:'padding-top:20vh'}))}};

/* ---- updates ---- */
let upd=null;
async function checkUpdate(manual){const u=await api('/api/update'+(manual?'?fresh=1':''));upd=u;const b=$('updbtn'),t=$('upd-text'),d=$('doupd');
 b.hidden=!u.update_available;d.hidden=!u.update_available;
 if(u.update_available){b.textContent='Update to v'+u.latest;t.textContent='Version '+u.latest+' is available (you have '+u.current+').'+(u.notes?' '+u.notes:'')}
 else t.textContent=u.error&&manual?u.error:(u.latest?'You are on the latest version ('+u.current+').':(u.error||'Version '+u.current));
 if(manual&&!u.update_available)toast(u.error||'You are up to date.',u.error?'bad':'ok')}
async function install(){if(!upd||!upd.can_install)return toast('Updating in place works in the Windows .exe only. Download the new version instead.','bad');
 if(!await ask('Install update?','The new version is downloaded and checked, then the app restarts by itself. This page reloads when it is back.','Install'))return;
 toast('Downloading update... this can take a minute');const r=await api('/api/update/apply',{});
 if(!r.restarting)return toast(r.message||r.error,'bad');
 document.body.replaceChildren(Object.assign(el('div','Updating to v'+upd.latest+'... the app is restarting. This page reloads on its own.','empty'),{style:'padding-top:20vh'}));
 const want=upd.latest;let tries=0;
 const poll=async()=>{tries++;try{const u=await (await fetch('/api/settings',{cache:'no-store'})).json();if(u&&u.version===want)return location.reload()}catch(e){}
  if(tries>60)document.body.replaceChildren(Object.assign(el('div','The app did not come back. Start iptv-scraper.exe on the PC, then reload this page.','empty'),{style:'padding-top:20vh'}));else setTimeout(poll,1500)};
 setTimeout(poll,3000)}
document.addEventListener('visibilitychange',()=>{if(!document.hidden)checkUpdate(false)});
$('updbtn').onclick=install;$('doupd').onclick=install;$('chkupd').onclick=()=>checkUpdate(true);

showTab((location.hash||'#channels').slice(1));load(true);loadSettings();checkUpdate(false);
</script></body></html>
"""
