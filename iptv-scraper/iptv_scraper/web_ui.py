PAGE = r"""<!doctype html>
<html lang="en"><head><meta charset="utf-8"><title>IPTV Scraper</title>
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>
:root{--bg:#0f1218;--card:#181d27;--line:#2a3140;--fg:#e6e9ef;--mut:#8b94a7;--acc:#4f9dff;--ok:#3fb950;--bad:#f85149}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--fg);font:14px/1.45 Segoe UI,system-ui,sans-serif}
header{padding:14px 20px;border-bottom:1px solid var(--line);display:flex;gap:16px;align-items:baseline;flex-wrap:wrap}
h1{font-size:18px;margin:0}#stats{color:var(--mut)}main{padding:16px 20px;max-width:1200px;margin:auto}
.card{background:var(--card);border:1px solid var(--line);border-radius:8px;padding:12px 14px;margin-bottom:14px}
.row{display:flex;gap:8px;flex-wrap:wrap;align-items:center}
input,select,button{background:#10141c;color:var(--fg);border:1px solid var(--line);border-radius:6px;padding:7px 10px;font:inherit}
input[type=text]{min-width:200px}button{cursor:pointer}button.p{background:var(--acc);border-color:var(--acc);color:#04101f;font-weight:600}
button:disabled{opacity:.5;cursor:default}h2{font-size:13px;text-transform:uppercase;letter-spacing:.05em;color:var(--mut);margin:0 0 8px}
table{width:100%;border-collapse:collapse}th,td{text-align:left;padding:6px 8px;border-bottom:1px solid var(--line);vertical-align:middle}
td.n{max-width:380px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}td.u{max-width:300px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;color:var(--mut)}
img.l{width:28px;height:28px;object-fit:contain;vertical-align:middle;margin-right:8px;background:#fff1;border-radius:4px}
.b{padding:1px 8px;border-radius:10px;font-size:12px}.b.ok{background:#3fb95022;color:var(--ok)}.b.dead{background:#f8514922;color:var(--bad)}.b.unknown{background:#8b94a722;color:var(--mut)}
#bar{height:6px;background:var(--line);border-radius:3px;overflow:hidden;margin-top:8px}#bar i{display:block;height:100%;width:0;background:var(--acc)}
.mut{color:var(--mut)}.err{color:var(--bad)}small{color:var(--mut)}
</style></head><body>
<header><h1>IPTV Scraper</h1><span id="stats"></span><span id="upd" style="margin-left:auto"></span></header>
<main>
<div class="card"><h2>Sources</h2><div id="sources"></div>
 <div id="presets" class="row" style="margin-top:8px"></div>
 <div class="row" style="margin-top:10px">
  <input type="text" id="sname" placeholder="Name (optional)"><input type="text" id="surl" placeholder="Playlist URL (.m3u)" style="flex:1">
  <button id="addsrc">Add source</button></div>
 <div class="row" style="margin-top:8px">
  <input type="text" id="fchost" placeholder="FastChannels server, e.g. 192.168.1.50"><input type="text" id="fcfeed" placeholder="Feed slug (optional)">
  <button id="addfc">Add FastChannels</button>
  <button id="refresh" class="p" style="margin-left:auto">Refresh sources</button></div>
</div>
<div class="card"><h2>Channels</h2>
 <div class="row"><input type="text" id="q" placeholder="Search channels, e.g. bbc news" style="flex:1">
  <select id="group"><option value="">All groups</option></select>
  <select id="status"><option value="">Any status</option><option value="ok">Working</option><option value="dead">Dead</option><option value="unknown">Untested</option></select>
  <span id="count" class="mut"></span></div>
 <div class="row" style="margin-top:10px">
  <button id="test" class="p">Test matching channels</button>
  <label class="mut">max <input type="number" id="limit" value="300" min="1" max="5000" style="width:80px"></label>
  <button id="cancel" disabled>Stop</button>
  <button id="dl">Download M3U</button><button id="copy">Copy playlist URL</button>
  <small>Download/URL use the current search, group and status. Choose "Working" to export tested links only.</small></div>
 <div id="bar" hidden><i></i></div><div id="msg" class="mut" style="margin-top:6px"></div>
</div>
<div class="card" style="padding:0"><table><thead><tr><th>Channel</th><th>Group</th><th>Status</th><th>Stream URL</th></tr></thead><tbody id="rows"></tbody></table>
 <div class="row" style="padding:10px"><button id="more" hidden>Load more</button></div></div>
</main>
<script>
const $=id=>document.getElementById(id);let offset=0,total=0,wasRunning=false,tmr;
async function api(path,body){const r=await fetch(path,body===undefined?{}:{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)});return r.json()}
const qs=()=>new URLSearchParams({q:$('q').value,group:$('group').value,status:$('status').value});
function el(t,txt,cls){const e=document.createElement(t);if(txt!==undefined)e.textContent=txt;if(cls)e.className=cls;return e}
function renderSources(list){const box=$('sources');box.replaceChildren();
 list.forEach(s=>{const r=el('div',null,'row');r.style.marginBottom='4px';
  const cb=el('input');cb.type='checkbox';cb.checked=!!s.enabled;cb.onchange=async()=>{await api(`/api/sources/${s.id}/${cb.checked?'enable':'disable'}`,{});load(true)};
  r.append(cb,el('b',s.name),el('span',`${s.count} channels`,'mut'));
  if(s.error)r.append(el('span','Error: '+s.error,'err'));
  const d=el('button','Remove');d.style.marginLeft='auto';d.onclick=async()=>{if(confirm('Remove '+s.name+'?')){await api(`/api/sources/${s.id}/delete`,{});load(true)}};
  r.append(d);box.append(r)})}
function addRows(rows){const tb=$('rows');rows.forEach(c=>{const tr=el('tr'),td=el('td',null,'n');
  if(c.logo&&/^https?:/.test(c.logo)){const i=el('img');i.className='l';i.loading='lazy';i.referrerPolicy='no-referrer';i.src=c.logo;i.onerror=()=>i.remove();td.append(i)}
  td.append(document.createTextNode(c.name));const st=el('td');st.append(el('span',c.status,'b '+c.status));
  const u=el('td',c.url,'u');u.title=c.url;tr.append(td,el('td',c.grp,'mut'),st,u);tb.append(tr)})}
async function list(reset){if(reset){offset=0;$('rows').replaceChildren()}
 const r=await api('/api/channels?'+qs()+'&offset='+offset+'&limit=200');total=r.total;addRows(r.rows);offset+=r.rows.length;
 $('count').textContent=total.toLocaleString()+' matching';$('more').hidden=offset>=total;
 if(!total&&reset){const tr=el('tr'),td=el('td','No channels. Click "Refresh sources" to download playlists.','mut');td.colSpan=4;tr.append(td);$('rows').append(tr)}}
function renderPresets(list){const box=$('presets');const open=box.querySelector('details')?.open;box.replaceChildren();
 const todo=list.filter(p=>!p.added);if(!todo.length)return;
 const d=el('details');d.open=!!open;d.style.width='100%';d.append(el('summary','Suggested sources ('+todo.length+')'));
 const groups={};todo.forEach(p=>(groups[p.group]=groups[p.group]||[]).push(p));
 Object.keys(groups).forEach(g=>{const r=el('div',null,'row');r.style.margin='8px 0';r.append(el('span',g+':','mut'));
  groups[g].forEach(p=>{const b=el('button','+ '+p.name);b.title='Third-party list: '+p.url;
   b.onclick=async()=>{await api('/api/sources',{name:p.name,url:p.url,epg:p.epg});await api('/api/refresh',{});load(true)};r.append(b)});d.append(r)});
 d.append(el('small','Pluto, Samsung, Plex, Roku and Tubi lists are built daily by the community project BuddyChewChew/app-m3u-generator; some streams go through a third-party proxy, and regional lists may only play in that country.'));box.append(d)}
async function load(relist){const s=await api('/api/state');renderSources(s.sources);renderPresets(s.presets);
 $('stats').textContent=`${s.stats.total.toLocaleString()} channels · ${s.stats.ok} working · ${s.stats.dead} dead`;
 const g=$('group'),cur=g.value;g.replaceChildren(new Option('All groups',''));s.groups.forEach(x=>g.append(new Option(x,x)));g.value=cur;
 const j=s.job;$('bar').hidden=!j.running&&!wasRunning;$('bar').firstElementChild.style.width=(j.total?100*j.done/j.total:0)+'%';
 $('msg').textContent=j.running?`${j.message} ${j.done}/${j.total}`+(j.kind==='test'?` · ${j.ok} working`:''):(j.message||'');
 ['test','refresh','addsrc','addfc'].forEach(i=>$(i).disabled=j.running);$('cancel').disabled=!j.running;
 if(j.running){clearTimeout(tmr);tmr=setTimeout(()=>load(false),700)}
 if(relist||(wasRunning&&!j.running))await list(true);wasRunning=j.running}
let deb;['q','group','status'].forEach(i=>$(i).addEventListener('input',()=>{clearTimeout(deb);deb=setTimeout(()=>list(true),250)}));
$('more').onclick=()=>list(false);
$('addsrc').onclick=async()=>{const r=await api('/api/sources',{name:$('sname').value,url:$('surl').value});if(r.error)return alert(r.error);$('sname').value=$('surl').value='';load(true)};
$('addfc').onclick=async()=>{const r=await api('/api/sources',{name:'FastChannels '+$('fchost').value,fastchannels:$('fchost').value,feed:$('fcfeed').value});if(r.error)return alert(r.error);load(true)};
$('refresh').onclick=async()=>{await api('/api/refresh',{});load(false)};
$('test').onclick=async()=>{await api('/api/test',{q:$('q').value,group:$('group').value,status:$('status').value,limit:+$('limit').value});load(false)};
$('cancel').onclick=async()=>{await api('/api/cancel',{});load(false)};
$('dl').onclick=()=>{location.href='/export.m3u?'+qs()};
$('copy').onclick=async()=>{const u=location.origin+'/export.m3u?'+qs();try{await navigator.clipboard.writeText(u);$('msg').textContent='Copied: '+u}catch(e){prompt('Playlist URL',u)}};
async function checkUpdate(){try{const u=await api('/api/update');const b=$('upd');b.replaceChildren();
 b.append(el('small','v'+u.current+' '));
 if(u.update_available){const x=el('button','Update to v'+u.latest,'p');x.disabled=!u.can_install;
  x.title=u.can_install?(u.notes||''):'Download the new .exe manually';
  x.onclick=async()=>{x.disabled=true;x.textContent='Updating...';const r=await api('/api/update/apply',{});alert(r.message);x.textContent=r.message.startsWith('Updated')?'Restart the app':'Update'};b.append(x)}}catch(e){}}
load(true);checkUpdate();
</script></body></html>
"""
