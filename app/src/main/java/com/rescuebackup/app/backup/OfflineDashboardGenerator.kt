package com.rescuebackup.app.backup

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class DashboardMediaRef(
    val path: String,
    val name: String,
    val folder: String,
    val sizeBytes: Long,
    val isVideo: Boolean
)

data class DashboardChatPayload(
    val chatName: String,
    val messageCount: Int,
    val messages: List<WhatsAppMessage>
)

object OfflineDashboardGenerator {

    fun escapeJson(value: String): String {
        val sb = StringBuilder(value.length + 16)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '<' -> sb.append("\\u003C")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format(Locale.US, "\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        return sb.toString()
    }

    private fun jsonStr(value: String): String = "\"${escapeJson(value)}\""

    fun buildDashboardDataJs(
        createdAtMillis: Long,
        backupModeLabel: String,
        deviceLabel: String,
        androidVersion: String,
        contacts: List<ContactRecord>,
        media: List<DashboardMediaRef>,
        chats: List<DashboardChatPayload>,
        activityReport: ActivityReportBundle?,
        skippedFiles: List<SkippedFile>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).apply {
            this.timeZone = timeZone
        }
        val sb = StringBuilder(64 * 1024)
        sb.append("window.RESCUE_DATA = {\n")
        sb.append("  \"meta\": {\n")
        sb.append("    \"created\": ${jsonStr(fmt.format(Date(createdAtMillis)))},\n")
        sb.append("    \"mode\": ${jsonStr(backupModeLabel)},\n")
        sb.append("    \"device\": ${jsonStr(deviceLabel)},\n")
        sb.append("    \"android\": ${jsonStr(androidVersion)},\n")
        sb.append("    \"contactsCount\": ${contacts.size},\n")
        sb.append("    \"photosCount\": ${media.count { !it.isVideo }},\n")
        sb.append("    \"videosCount\": ${media.count { it.isVideo }},\n")
        sb.append("    \"chatsCount\": ${chats.size},\n")
        sb.append("    \"skippedCount\": ${skippedFiles.size}\n")
        sb.append("  },\n")

        sb.append("  \"contacts\": [")
        contacts.forEachIndexed { idx, c ->
            if (idx > 0) sb.append(',')
            sb.append("{\"n\":${jsonStr(c.displayName)},\"p\":${jsonStr(c.phones.joinToString(", "))},\"e\":${jsonStr(c.emails.joinToString(", "))},\"o\":${jsonStr(c.organization)}}")
        }
        sb.append("],\n")

        sb.append("  \"media\": [")
        media.forEachIndexed { idx, m ->
            if (idx > 0) sb.append(',')
            sb.append("{\"path\":${jsonStr(m.path)},\"name\":${jsonStr(m.name)},\"folder\":${jsonStr(m.folder)},\"size\":${m.sizeBytes},\"vid\":${m.isVideo}}")
        }
        sb.append("],\n")

        sb.append("  \"chats\": [")
        chats.forEachIndexed { cIdx, chat ->
            if (cIdx > 0) sb.append(',')
            val limited = chat.messages.takeLast(1500)
            sb.append("{\"name\":${jsonStr(chat.chatName)},\"count\":${chat.messageCount},\"msgs\":[")
            limited.forEachIndexed { mIdx, m ->
                if (mIdx > 0) sb.append(',')
                sb.append("{\"d\":${jsonStr(m.date)},\"t\":${jsonStr(m.time)},\"s\":${jsonStr(m.sender)},\"m\":${jsonStr(m.message)}}")
            }
            sb.append("]}")
        }
        sb.append("],\n")

        if (activityReport != null) {
            sb.append("  \"activity\": {\n")
            sb.append("    \"usageGranted\": ${activityReport.usageAccessGranted},\n")
            sb.append("    \"specs\": {")
            activityReport.deviceSpecs.entries.forEachIndexed { idx, (k, v) ->
                if (idx > 0) sb.append(',')
                sb.append("${jsonStr(k)}:${jsonStr(v)}")
            }
            sb.append("},\n")
            sb.append("    \"notes\": [")
            activityReport.unavailableNotes.forEachIndexed { idx, n ->
                if (idx > 0) sb.append(',')
                sb.append(jsonStr(n))
            }
            sb.append("],\n")
            sb.append("    \"screen7\": [")
            activityReport.screenTime7Days.forEachIndexed { idx, e ->
                if (idx > 0) sb.append(',')
                sb.append("{\"app\":${jsonStr(e.appName)},\"pkg\":${jsonStr(e.packageName)},\"ms\":${e.foregroundMillis}}")
            }
            sb.append("],\n")
            sb.append("    \"dataUsage\": {\"days\":${activityReport.dataUsage.periodDays},\"ok\":${activityReport.dataUsage.available},\"wifiRx\":${activityReport.dataUsage.wifiRxBytes},\"wifiTx\":${activityReport.dataUsage.wifiTxBytes},\"mobRx\":${activityReport.dataUsage.mobileRxBytes},\"mobTx\":${activityReport.dataUsage.mobileTxBytes},\"note\":${jsonStr(activityReport.dataUsage.note)}},\n")
            sb.append("    \"apps\": [")
            activityReport.installedApps.forEachIndexed { idx, a ->
                if (idx > 0) sb.append(',')
                sb.append("{\"name\":${jsonStr(a.appName)},\"pkg\":${jsonStr(a.packageName)},\"ver\":${jsonStr(a.versionName)},\"sys\":${a.isSystemApp}}")
            }
            sb.append("]\n")
            sb.append("  },\n")
        } else {
            sb.append("  \"activity\": null,\n")
        }

        sb.append("  \"skipped\": [")
        skippedFiles.forEachIndexed { idx, s ->
            if (idx > 0) sb.append(',')
            sb.append("{\"p\":${jsonStr(s.relativePath)},\"r\":${jsonStr(s.reason)}}")
        }
        sb.append("]\n};\n")
        return sb.toString()
    }

    fun buildDashboardHtml(): String = """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Rescue Backup Vault</title>
<style>
  *{box-sizing:border-box}
  body{margin:0;font-family:system-ui,-apple-system,sans-serif;font-size:14px;background:#fff;color:#111}
  button,input,select{font:inherit}
  #lock{position:fixed;inset:0;background:#fff;display:flex;align-items:center;justify-content:center;padding:20px;z-index:99}
  .lock-box{width:100%;max-width:380px;border:1px solid #ddd;border-radius:10px;padding:28px;text-align:center}
  .otp{display:flex;gap:6px;justify-content:center;margin:18px 0 10px}
  .otp input{width:38px;height:46px;border:1px solid #ccc;border-radius:6px;text-align:center;font-size:20px;outline:none}
  .otp input:focus{border-color:#111}
  .err{min-height:18px;font-size:12px;color:#b91c1c;margin-bottom:10px}
  .btn{background:#111;color:#fff;border:1px solid #111;border-radius:6px;padding:9px 16px;cursor:pointer}
  .btn-light{background:#fff;color:#111;border:1px solid #ccc;border-radius:6px;padding:7px 12px;cursor:pointer}
  .btn-light.active{background:#111;color:#fff;border-color:#111}
  input[type=search],select{border:1px solid #ccc;border-radius:6px;padding:8px 12px;background:#fff;color:#111;outline:none}
  input[type=search]:focus,select:focus{border-color:#111}
  header{border-bottom:1px solid #e5e5e5;padding:12px 20px;display:flex;flex-wrap:wrap;gap:12px;align-items:center;justify-content:space-between}
  header h1{margin:0;font-size:17px}
  .search{flex:1;max-width:380px;min-width:180px}
  nav{border-bottom:1px solid #e5e5e5;padding:10px 20px;display:flex;flex-wrap:wrap;gap:6px;background:#fafafa}
  main{max-width:1160px;margin:0 auto;padding:20px}
  .panel{display:none}.panel.active{display:block}
  .grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:12px;margin-bottom:16px}
  .box{border:1px solid #e5e5e5;border-radius:8px;padding:14px;background:#fff}
  .num{font-size:24px;font-weight:700;margin-top:4px}.lbl{font-size:12px;color:#666}
  table{width:100%;border-collapse:collapse;border:1px solid #e5e5e5}
  th,td{text-align:left;padding:10px 12px;border-bottom:1px solid #eee;vertical-align:top;word-break:break-word}
  th{background:#fafafa;font-size:12px;color:#555}
  .photos{display:grid;grid-template-columns:repeat(auto-fill,minmax(175px,1fr));gap:12px}
  .photo{border:1px solid #e5e5e5;border-radius:6px;overflow:hidden;background:#fafafa;cursor:pointer}
  .photo:hover{border-color:#111}
  .photo img,.photo video{width:100%;height:140px;object-fit:cover;display:block;background:#f0f0f0}
  .photo-meta{padding:8px 10px}
  .photo-name{font-size:12px;font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
  .bar{height:8px;background:#eee;border-radius:4px;margin-top:6px;overflow:hidden}
  .bar>div{height:100%;background:#111}
  .chats{display:grid;grid-template-columns:220px 1fr;gap:14px}
  .msg{border-bottom:1px solid #eee;padding:8px 0;white-space:pre-wrap;word-break:break-word}
  .msg-head{font-size:12px;color:#666}
  #viewer{position:fixed;inset:0;background:rgba(0,0,0,.9);display:none;align-items:center;justify-content:center;flex-direction:column;padding:20px;z-index:120;color:#fff}
  #viewer img,#viewer video{max-width:95vw;max-height:80vh;background:#000}
  @media(max-width:720px){.chats{grid-template-columns:1fr}}
</style>
</head>
<body>
<div id="lock">
  <div class="lock-box">
    <h2 style="margin:0 0 6px">Rescue Backup</h2>
    <div class="lbl">Enter 7-digit password to open report</div>
    <div class="otp" id="otp"></div>
    <div class="err" id="err"></div>
    <button class="btn" style="width:100%" onclick="unlock()">Unlock</button>
  </div>
</div>

<div id="viewer" onclick="if(event.target===this)closeViewer()">
  <div id="viewerMedia"></div>
  <div style="margin-top:12px;display:flex;gap:12px;align-items:center;flex-wrap:wrap">
    <span id="viewerCap" style="font-size:13px"></span>
    <button class="btn-light" onclick="closeViewer()">Close (Esc)</button>
  </div>
</div>

<header>
  <h1>Rescue Backup</h1>
  <input class="search" id="q" type="search" placeholder="Search contacts, photos, chats, apps...">
  <button class="btn-light" onclick="lockApp()">Lock</button>
</header>

<nav>
  <button class="btn-light active" data-t="overview">Overview</button>
  <button class="btn-light" data-t="contacts">Contacts</button>
  <button class="btn-light" data-t="photos">Photos &amp; Videos</button>
  <button class="btn-light" data-t="chats">WhatsApp Chats</button>
  <button class="btn-light" data-t="activity">Activity</button>
  <button class="btn-light" data-t="device">Device</button>
</nav>

<main>
  <section class="panel active" id="p-overview"></section>
  <section class="panel" id="p-contacts"><table id="tContacts"></table></section>
  <section class="panel" id="p-photos">
    <div style="display:flex;flex-wrap:wrap;gap:10px;align-items:center;margin-bottom:12px">
      <select id="folderSel"></select>
      <span class="lbl" id="photoCount"></span>
    </div>
    <div class="photos" id="gPhotos"></div>
    <div style="text-align:center;margin-top:14px"><button class="btn-light" id="loadMore" style="display:none">Load more</button></div>
  </section>
  <section class="panel" id="p-chats"><div class="chats"><div id="chatList"></div><div class="box" id="chatMsgs"></div></div></section>
  <section class="panel" id="p-activity"></section>
  <section class="panel" id="p-device"></section>
</main>

<script src="dashboard_data.js"></script>
<script>
(function(){
  const PIN = "2868170";
  const D = window.RESCUE_DATA || {meta:{},contacts:[],media:[],chats:[],activity:null,skipped:[]};
  const esc = s => String(s ?? '').replace(/[&<>"']/g, m => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[m]));
  const fmtB = b => { b=Number(b||0); return b>=1073741824?(b/1073741824).toFixed(2)+' GB':b>=1048576?(b/1048576).toFixed(1)+' MB':b>=1024?(b/1024).toFixed(1)+' KB':b+' B'; };
  const fmtT = ms => { let s=Math.floor(Number(ms||0)/1000),h=Math.floor(s/3600),m=Math.floor((s%3600)/60); s%=60; return h>0?h+'h '+m+'m':m>0?m+'m '+s+'s':s+'s'; };
  const encodePath = p => p.split('/').map(encodeURIComponent).join('/');

  const otpEl = document.getElementById('otp'), boxes = [];
  for (let i=0;i<7;i++){
    const b = document.createElement('input');
    b.type='password'; b.inputMode='numeric'; b.maxLength=1;
    b.oninput = e => {
      e.target.value = e.target.value.replace(/\D/g,'').slice(-1);
      document.getElementById('err').textContent='';
      if (e.target.value && i<6) boxes[i+1].focus();
      if (boxes.map(x=>x.value).join('').length===7) window.unlock();
    };
    b.onkeydown = e => { if (e.key==='Backspace' && !e.target.value && i>0) boxes[i-1].focus(); };
    otpEl.appendChild(b); boxes.push(b);
  }
  boxes[0].focus();

  window.unlock = () => {
    if (boxes.map(x=>x.value).join('')===PIN) document.getElementById('lock').style.display='none';
    else { document.getElementById('err').textContent='Wrong password'; boxes.forEach(x=>x.value=''); boxes[0].focus(); }
  };
  window.lockApp = () => {
    boxes.forEach(x=>x.value=''); document.getElementById('err').textContent='';
    document.getElementById('lock').style.display='flex'; boxes[0].focus();
  };
  window.openViewer = (path, name, isVid) => {
    const src = encodePath(path);
    document.getElementById('viewerMedia').innerHTML = isVid
      ? `<video src="__JSD__src}" controls autoplay></video>`
      : `<img src="__JSD__src}" alt="__JSD__esc(name)}">`;
    document.getElementById('viewerCap').textContent = name + ' (' + path + ')';
    document.getElementById('viewer').style.display='flex';
  };
  window.closeViewer = () => {
    document.getElementById('viewerMedia').innerHTML='';
    document.getElementById('viewer').style.display='none';
  };
  document.addEventListener('keydown', e => { if (e.key==='Escape') window.closeViewer(); });

  let q='', folder='', chatIdx=0, mediaLimit=120;
  const hit = s => !q || String(s).toLowerCase().includes(q);

  document.querySelectorAll('nav button').forEach(btn => btn.onclick = () => {
    document.querySelectorAll('nav button').forEach(x => x.classList.toggle('active', x===btn));
    document.querySelectorAll('.panel').forEach(p => p.classList.toggle('active', p.id==='p-'+btn.dataset.t));
  });

  function render(){
    const screen = (D.activity && D.activity.screen7) ? D.activity.screen7.slice(0,8) : [];
    const maxMs = Math.max(1, ...screen.map(x=>x.ms));
    document.getElementById('p-overview').innerHTML =
      `<div class="grid">
        <div class="box"><div class="lbl">Contacts</div><div class="num">__JSD__D.meta.contactsCount||0}</div></div>
        <div class="box"><div class="lbl">Photos</div><div class="num">__JSD__D.meta.photosCount||0}</div></div>
        <div class="box"><div class="lbl">Videos</div><div class="num">__JSD__D.meta.videosCount||0}</div></div>
        <div class="box"><div class="lbl">WhatsApp Chats</div><div class="num">__JSD__D.meta.chatsCount||0}</div></div>
        <div class="box"><div class="lbl">Installed Apps</div><div class="num">__JSD__D.activity?D.activity.apps.length:0}</div></div>
      </div>
      <div class="box" style="margin-bottom:14px"><div class="lbl">Backup Info</div>
        <p style="margin:6px 0 0">Created: __JSD__esc(D.meta.created)} | Device: __JSD__esc(D.meta.device)} | Android: __JSD__esc(D.meta.android)} | Mode: __JSD__esc(D.meta.mode)} | Skipped: __JSD__D.meta.skippedCount||0}</p>
      </div>` +
      (screen.length ? `<div class="box"><div class="lbl" style="margin-bottom:8px">Top Screen Time (Last 7 Days)</div>` +
        screen.map(x => `<div style="margin-bottom:10px"><div style="display:flex;justify-content:space-between"><span>__JSD__esc(x.app)}</span><span>__JSD__fmtT(x.ms)}</span></div><div class="bar"><div style="width:__JSD__Math.max(2,(x.ms/maxMs)*100)}%"></div></div></div>`).join('') + `</div>` : '');

    const cRows = D.contacts.filter(c => hit(c.n+' '+c.p+' '+c.e+' '+c.o));
    document.getElementById('tContacts').innerHTML = `<tr><th>Name</th><th>Phones</th><th>Emails</th><th>Organization</th></tr>` +
      cRows.slice(0,1500).map(c => `<tr><td>__JSD__esc(c.n||'(No Name)')}</td><td>__JSD__esc(c.p)}</td><td>__JSD__esc(c.e)}</td><td>__JSD__esc(c.o)}</td></tr>`).join('');

    const folders = Array.from(new Set(D.media.map(m=>m.folder))).sort();
    const sel = document.getElementById('folderSel');
    sel.innerHTML = `<option value="">All folders (__JSD__D.media.length})</option>` +
      folders.map(f => `<option value="__JSD__esc(f)}" __JSD__f===folder?'selected':''}>__JSD__esc(f)}</option>`).join('');
    const pRows = D.media.filter(m => (!folder || m.folder===folder) && hit(m.name+' '+m.folder));
    const pSlice = pRows.slice(0, mediaLimit);
    document.getElementById('photoCount').textContent = `Showing __JSD__pSlice.length} of __JSD__pRows.length}`;
    document.getElementById('gPhotos').innerHTML = pSlice.map(m => {
      const src = encodePath(m.path);
      const preview = m.vid
        ? `<video src="__JSD__src}" muted preload="metadata"></video>`
        : `<img src="__JSD__src}" loading="lazy" alt="__JSD__esc(m.name)}">`;
      return `<div class="photo" data-path="__JSD__esc(m.path)}" data-name="__JSD__esc(m.name)}" data-vid="__JSD__m.vid?1:0}">__JSD__preview}<div class="photo-meta"><div class="photo-name">__JSD__esc(m.name)}</div><div class="lbl">__JSD__esc(m.folder)} • __JSD__fmtB(m.size)}</div></div></div>`;
    }).join('');
    document.querySelectorAll('.photo').forEach(el => {
      el.onclick = () => window.openViewer(el.dataset.path, el.dataset.name, el.dataset.vid==='1');
    });
    const more = document.getElementById('loadMore');
    more.style.display = pRows.length > mediaLimit ? 'inline-block' : 'none';
    more.onclick = () => { mediaLimit += 120; render(); };

    if (!D.chats.length){
      document.getElementById('chatList').innerHTML='';
      document.getElementById('chatMsgs').innerHTML='<div class="lbl">No WhatsApp text chats were included.</div>';
    } else {
      document.getElementById('chatList').innerHTML = D.chats.map((c,i) =>
        `<button class="btn-light __JSD__i===chatIdx?'active':''}" style="width:100%;text-align:left;margin-bottom:6px" data-i="__JSD__i}">__JSD__esc(c.name)} (__JSD__c.count})</button>`
      ).join('');
      document.querySelectorAll('#chatList button').forEach(b => b.onclick = () => { chatIdx=Number(b.dataset.i); render(); });
      const ch = D.chats[chatIdx] || D.chats[0];
      document.getElementById('chatMsgs').innerHTML = `<div style="font-weight:700;margin-bottom:8px">__JSD__esc(ch.name)}</div>` +
        ch.msgs.filter(m => hit(m.s+' '+m.m+' '+m.d)).slice(-400).map(m =>
          `<div class="msg"><div class="msg-head">__JSD__esc(m.s)} • __JSD__esc(m.d)} __JSD__esc(m.t)}</div><div>__JSD__esc(m.m)}</div></div>`
        ).join('');
    }

    const actEl = document.getElementById('p-activity');
    const devEl = document.getElementById('p-device');
    if (!D.activity){
      actEl.innerHTML = '<div class="box lbl">Activity Reports were not enabled for this backup.</div>';
      devEl.innerHTML = '<div class="box lbl">Enable Activity Reports to save device specs.</div>';
    } else {
      const A = D.activity, du = A.dataUsage || {};
      const apps = (A.apps||[]).filter(a => hit(a.name+' '+a.pkg));
      actEl.innerHTML =
        `<div class="grid">
          <div class="box"><div class="lbl">Wi-Fi Data (30d)</div><div class="num">__JSD__du.ok?fmtB(du.wifiRx+du.wifiTx):'N/A'}</div></div>
          <div class="box"><div class="lbl">Mobile Data (30d)</div><div class="num">__JSD__du.ok?fmtB(du.mobRx+du.mobTx):'N/A'}</div></div>
          <div class="box"><div class="lbl">Usage Access</div><div class="num">__JSD__A.usageGranted?'ON':'OFF'}</div></div>
        </div>
        <table><tr><th>App</th><th>Package</th><th>Version</th><th>Type</th></tr>` +
        apps.map(a => `<tr><td>__JSD__esc(a.name)}</td><td>__JSD__esc(a.pkg)}</td><td>__JSD__esc(a.ver)}</td><td>__JSD__a.sys?'System':'User'}</td></tr>`).join('') + `</table>`;

      const specs = Object.entries(A.specs||{}).filter(([k,v]) => hit(k+' '+v));
      devEl.innerHTML = `<table><tr><th>Property</th><th>Value</th></tr>` +
        specs.map(([k,v]) => `<tr><td><strong>__JSD__esc(k)}</strong></td><td>__JSD__esc(v)}</td></tr>`).join('') + `</table>` +
        (A.notes||[]).map(n => `<div class="lbl" style="margin-top:8px">• __JSD__esc(n)}</div>`).join('');
    }
  }

  document.getElementById('folderSel').onchange = e => { folder = e.target.value; mediaLimit = 120; render(); };
  document.getElementById('q').oninput = e => { q = (e.target.value||'').trim().toLowerCase(); mediaLimit = 120; render(); };
  render();
})();
</script>
</body>
</html>
""".replace("__JSD__", 36.toChar().toString() + "{")
}
