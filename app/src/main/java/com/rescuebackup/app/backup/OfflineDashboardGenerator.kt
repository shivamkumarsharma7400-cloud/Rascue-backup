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
                '<' -> sb.append("\\u003C") // Safe inside <script> tags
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

        // Contacts
        sb.append("  \"contacts\": [")
        contacts.forEachIndexed { idx, c ->
            if (idx > 0) sb.append(',')
            sb.append("{\"n\":${jsonStr(c.displayName)},\"p\":${jsonStr(c.phones.joinToString(", "))},\"e\":${jsonStr(c.emails.joinToString(", "))},\"o\":${jsonStr(c.organization)}}")
        }
        sb.append("],\n")

        // Media references (relative paths work immediately after extract / inside Direct Folder!)
        sb.append("  \"media\": [")
        media.forEachIndexed { idx, m ->
            if (idx > 0) sb.append(',')
            sb.append("{\"path\":${jsonStr(m.path)},\"name\":${jsonStr(m.name)},\"folder\":${jsonStr(m.folder)},\"size\":${m.sizeBytes},\"vid\":${m.isVideo}}")
        }
        sb.append("],\n")

        // WhatsApp Chats (cap inline dashboard preview at 1,500 msgs per chat so dashboard stays ultra-fast)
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

        // Activity Report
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
            sb.append("    \"screen30\": [")
            activityReport.screenTime30Days.forEachIndexed { idx, e ->
                if (idx > 0) sb.append(',')
                sb.append("{\"app\":${jsonStr(e.appName)},\"pkg\":${jsonStr(e.packageName)},\"ms\":${e.foregroundMillis}}")
            }
            sb.append("],\n")
            val du = activityReport.dataUsage
            sb.append("    \"dataUsage\": {\"days\":${du.periodDays},\"ok\":${du.available},\"wifiRx\":${du.wifiRxBytes},\"wifiTx\":${du.wifiTxBytes},\"mobRx\":${du.mobileRxBytes},\"mobTx\":${du.mobileTxBytes},\"note\":${jsonStr(du.note)}},\n")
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

        // Skipped files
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
<title>Rescue Backup // Offline Vault Dashboard</title>
<style>
  :root{--bg:#060a0e;--panel:#0e151d;--panel2:#131d28;--border:#203142;--green:#00f5a0;--cyan:#00d9f5;--amber:#ffb020;--red:#ff5e73;--text:#e6f0f5;--muted:#7f97aa;}
  *{box-sizing:border-box}
  body{margin:0;background:var(--bg);color:var(--text);font-family:ui-monospace,SFMono-Regular,Consolas,Menlo,monospace;font-size:13px;line-height:1.45}
  header{position:sticky;top:0;z-index:20;background:rgba(6,10,14,.94);border-bottom:1px solid var(--border);padding:12px 18px;display:flex;flex-wrap:wrap;gap:12px;align-items:center;justify-content:space-between;backdrop-filter:blur(8px)}
  .brand{display:flex;align-items:center;gap:10px;font-weight:700;font-size:15px;color:var(--green)}
  .dot{width:9px;height:9px;border-radius:50%;background:var(--green);box-shadow:0 0 10px var(--green)}
  #globalSearch{background:#090f15;border:1px solid var(--border);color:var(--text);padding:8px 12px;border-radius:8px;min-width:260px;flex:1;max-width:440px;font-family:inherit;font-size:13px;outline:none}
  #globalSearch:focus{border-color:var(--green)}
  nav{display:flex;flex-wrap:wrap;gap:6px;padding:10px 18px;border-bottom:1px solid var(--border);background:var(--panel)}
  .tab{background:transparent;border:1px solid var(--border);color:var(--muted);padding:7px 13px;border-radius:8px;cursor:pointer;font-family:inherit;font-size:12px;font-weight:600}
  .tab.active,.tab:hover{border-color:var(--green);color:var(--green);background:rgba(0,245,160,.08)}
  main{max-width:1280px;margin:0 auto;padding:18px}
  .grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(175px,1fr));gap:12px;margin-bottom:16px}
  .card{background:var(--panel);border:1px solid var(--border);border-radius:12px;padding:14px}
  .kpi{font-size:24px;font-weight:700;color:var(--green);margin-top:4px}
  .label{font-size:11px;color:var(--muted);text-transform:uppercase;letter-spacing:.06em}
  table{width:100%;border-collapse:collapse;background:var(--panel);border:1px solid var(--border);border-radius:10px;overflow:hidden}
  th,td{text-align:left;padding:9px 11px;border-bottom:1px solid var(--border);vertical-align:top}
  th{background:var(--panel2);color:var(--cyan);font-size:11px;text-transform:uppercase;position:sticky;top:58px}
  tr:hover td{background:rgba(0,217,245,.04)}
  .media-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(160px,1fr));gap:10px}
  .media-item{background:var(--panel);border:1px solid var(--border);border-radius:10px;overflow:hidden;cursor:pointer;text-decoration:none;color:inherit;display:block}
  .media-item:hover{border-color:var(--green)}
  .media-item img,.media-item video{width:100%;height:125px;object-fit:cover;background:#04070a;display:block}
  .media-cap{padding:6px 8px;font-size:11px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;color:var(--muted)}
  .pill{display:inline-block;padding:2px 8px;border-radius:99px;font-size:11px;border:1px solid var(--border);color:var(--cyan)}
  .chat-layout{display:grid;grid-template-columns:250px 1fr;gap:12px}
  @media(max-width:760px){.chat-layout{grid-template-columns:1fr}}
  .chat-btn{display:block;width:100%;text-align:left;background:var(--panel);border:1px solid var(--border);color:var(--text);padding:9px 11px;border-radius:8px;margin-bottom:6px;cursor:pointer;font-family:inherit;font-size:12px}
  .chat-btn.active{border-color:var(--green);color:var(--green);background:rgba(0,245,160,.08)}
  .msg{background:var(--panel2);border-left:3px solid var(--cyan);padding:8px 10px;border-radius:6px;margin-bottom:6px;white-space:pre-wrap;word-break:break-word}
  .msg.sys{border-left-color:var(--amber);opacity:.85}
  .msg-head{font-size:11px;color:var(--green);margin-bottom:2px}
  .bar-bg{height:10px;background:#080d12;border-radius:99px;overflow:hidden;margin-top:4px;border:1px solid var(--border)}
  .bar-fill{height:100%;background:linear-gradient(90deg,var(--green),var(--cyan))}
  .hidden{display:none}
  .muted{color:var(--muted)}
  .warn{color:var(--amber)}
  .btn-small{background:var(--panel2);border:1px solid var(--border);color:var(--text);padding:6px 10px;border-radius:6px;cursor:pointer;font-family:inherit;font-size:12px}
  .btn-small:hover{border-color:var(--green);color:var(--green)}
  select{background:var(--panel2);border:1px solid var(--border);color:var(--text);padding:7px 10px;border-radius:8px;font-family:inherit;font-size:12px}
</style>
</head>
<body>
<header>
  <div class="brand"><span class="dot"></span><span>root@vault://dashboard</span><span class="pill" id="metaBadge">OFFLINE</span></div>
  <input id="globalSearch" type="search" placeholder="Instant search: contacts, photos, chats, apps...">
</header>
<nav>
  <button class="tab active" data-tab="overview">Overview</button>
  <button class="tab" data-tab="contacts">Contacts</button>
  <button class="tab" data-tab="media">Photos &amp; Videos</button>
  <button class="tab" data-tab="chats">WhatsApp Chats</button>
  <button class="tab" data-tab="activity">Activity &amp; Device</button>
</nav>
<main>
  <section id="tab-overview"></section>
  <section id="tab-contacts" class="hidden"></section>
  <section id="tab-media" class="hidden"></section>
  <section id="tab-chats" class="hidden"></section>
  <section id="tab-activity" class="hidden"></section>
</main>
<script src="dashboard_data.js"></script>
<script>
(function(){
  const D = window.RESCUE_DATA || {meta:{},contacts:[],media:[],chats:[],activity:null,skipped:[]};
  const esc = s => String(s ?? '').replace(/[&<>"']/g, m => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[m]));
  const fmtBytes = b => {
    b = Number(b || 0);
    if (b >= 1073741824) return (b/1073741824).toFixed(2)+' GB';
    if (b >= 1048576) return (b/1048576).toFixed(1)+' MB';
    if (b >= 1024) return (b/1024).toFixed(1)+' KB';
    return b+' B';
  };
  const fmtDur = ms => {
    let s = Math.floor(Number(ms||0)/1000), h = Math.floor(s/3600), m = Math.floor((s%3600)/60); s %= 60;
    return h>0 ? h+'h '+m+'m' : (m>0 ? m+'m '+s+'s' : s+'s');
  };

  let activeTab = 'overview';
  let activeChatIdx = 0;
  let activeFolder = '';
  let mediaLimit = 120;
  let q = '';

  document.getElementById('metaBadge').textContent = (D.meta.device || 'LOCAL') + ' • ' + (D.meta.mode || 'ZIP');

  document.querySelectorAll('.tab').forEach(btn => {
    btn.onclick = () => {
      activeTab = btn.dataset.tab;
      document.querySelectorAll('.tab').forEach(b => b.classList.toggle('active', b===btn));
      ['overview','contacts','media','chats','activity'].forEach(id => {
        document.getElementById('tab-'+id).classList.toggle('hidden', id !== activeTab);
      });
      render();
    };
  });

  document.getElementById('globalSearch').addEventListener('input', e => {
    q = (e.target.value || '').trim().toLowerCase();
    mediaLimit = 120;
    render();
  });

  function renderOverview(){
    const el = document.getElementById('tab-overview');
    const cHits = q ? D.contacts.filter(c => (c.n+' '+c.p+' '+c.e+' '+c.o).toLowerCase().includes(q)).slice(0,20) : [];
    const mHits = q ? D.media.filter(m => (m.name+' '+m.folder).toLowerCase().includes(q)).slice(0,20) : [];
    const aHits = (q && D.activity) ? D.activity.apps.filter(a => (a.name+' '+a.pkg).toLowerCase().includes(q)).slice(0,20) : [];
    let html = `
      <div class="grid">
        <div class="card"><div class="label">Contacts</div><div class="kpi">__JSD__D.meta.contactsCount||0}</div></div>
        <div class="card"><div class="label">Photos</div><div class="kpi">__JSD__D.meta.photosCount||0}</div></div>
        <div class="card"><div class="label">Videos</div><div class="kpi">__JSD__D.meta.videosCount||0}</div></div>
        <div class="card"><div class="label">WA Chats</div><div class="kpi">__JSD__D.meta.chatsCount||0}</div></div>
        <div class="card"><div class="label">Installed Apps</div><div class="kpi">__JSD__D.activity?D.activity.apps.length:0}</div></div>
        <div class="card"><div class="label">Skipped</div><div class="kpi" style="color:__JSD__D.meta.skippedCount?'var(--amber)':'var(--green)'}">__JSD__D.meta.skippedCount||0}</div></div>
      </div>
      <div class="card">
        <div class="label">// archive_metadata</div>
        <p><strong>Created:</strong> __JSD__esc(D.meta.created)} &nbsp;|&nbsp; <strong>Device:</strong> __JSD__esc(D.meta.device)} &nbsp;|&nbsp; <strong>Android:</strong> __JSD__esc(D.meta.android)} &nbsp;|&nbsp; <strong>Mode:</strong> __JSD__esc(D.meta.mode)}</p>
        <p class="muted">Tip: Use the search bar above to search Contacts, Photos, WhatsApp messages, and Installed Apps instantaneously. Everything runs 100% offline in your browser.</p>
      </div>`;
    if (q) {
      html += `<div class="card" style="margin-top:12px"><div class="label">// instant_search_hits for "__JSD__esc(q)}"</div>`;
      html += `<p>Contacts: <strong>__JSD__cHits.length}</strong> | Media: <strong>__JSD__mHits.length}</strong> | Apps: <strong>__JSD__aHits.length}</strong></p>`;
      if (cHits.length) html += `<div><strong>Contacts:</strong> __JSD__cHits.map(c => esc(c.n)+' ('+esc(c.p)+')').join(' • ')}</div>`;
      if (mHits.length) html += `<div style="margin-top:6px"><strong>Media:</strong> __JSD__mHits.map(m => '<a href="'+encodeURI(m.path)+'" target="_blank" style="color:var(--cyan)">'+esc(m.name)+'</a>').join(' • ')}</div>`;
      if (aHits.length) html += `<div style="margin-top:6px"><strong>Apps:</strong> __JSD__aHits.map(a => esc(a.name)+' ('+esc(a.pkg)+')').join(' • ')}</div>`;
      html += `</div>`;
    }
    if (D.skipped && D.skipped.length) {
      html += `<div class="card" style="margin-top:12px;border-color:var(--amber)"><div class="label warn">// skipped_files (__JSD__D.skipped.length})</div>`;
      html += D.skipped.slice(0,50).map(s => `<div>• __JSD__esc(s.p)} <span class="muted">(__JSD__esc(s.r)})</span></div>`).join('');
      html += `</div>`;
    }
    el.innerHTML = html;
  }

  function renderContacts(){
    const el = document.getElementById('tab-contacts');
    const rows = D.contacts.filter(c => !q || (c.n+' '+c.p+' '+c.e+' '+c.o).toLowerCase().includes(q));
    el.innerHTML = `<div class="muted" style="margin-bottom:8px">Showing __JSD__rows.length} of __JSD__D.contacts.length} contacts</div>
    <table><thead><tr><th>Name</th><th>Phones</th><th>Emails</th><th>Organization</th></tr></thead><tbody>` +
    rows.slice(0,1500).map(c => `<tr><td>__JSD__esc(c.n||'(No Name)')}</td><td>__JSD__esc(c.p)}</td><td>__JSD__esc(c.e)}</td><td>__JSD__esc(c.o)}</td></tr>`).join('') +
    `</tbody></table>`;
  }

  function renderMedia(){
    const el = document.getElementById('tab-media');
    const folders = Array.from(new Set(D.media.map(m => m.folder))).sort();
    const filtered = D.media.filter(m => (!activeFolder || m.folder === activeFolder) && (!q || (m.name+' '+m.folder).toLowerCase().includes(q)));
    const slice = filtered.slice(0, mediaLimit);
    let html = `<div style="display:flex;flex-wrap:wrap;gap:10px;align-items:center;margin-bottom:12px">
      <select id="folderSel"><option value="">All folders (__JSD__D.media.length})</option>__JSD__folders.map(f => `<option value="__JSD__esc(f)}" __JSD__f===activeFolder?'selected':''}>__JSD__esc(f)}</option>`).join('')}</select>
      <span class="muted">Showing __JSD__slice.length} of __JSD__filtered.length} files</span>
    </div><div class="media-grid">`;
    html += slice.map(m => `<a class="media-item" href="__JSD__encodeURI(m.path)}" target="_blank" title="__JSD__esc(m.path)}">` +
      (m.vid ? `<video src="__JSD__encodeURI(m.path)}" muted preload="metadata"></video>` : `<img src="__JSD__encodeURI(m.path)}" loading="lazy" alt="__JSD__esc(m.name)}">`) +
      `<div class="media-cap">__JSD__esc(m.name)} (__JSD__fmtBytes(m.size)})</div></a>`).join('');
    html += `</div>`;
    if (filtered.length > mediaLimit) {
      html += `<div style="text-align:center;margin-top:14px"><button class="btn-small" id="loadMoreMedia">Load more (__JSD__filtered.length - mediaLimit} left)</button></div>`;
    }
    el.innerHTML = html;
    document.getElementById('folderSel').onchange = e => { activeFolder = e.target.value; mediaLimit = 120; renderMedia(); };
    const moreBtn = document.getElementById('loadMoreMedia');
    if (moreBtn) moreBtn.onclick = () => { mediaLimit += 120; renderMedia(); };
  }

  function renderChats(){
    const el = document.getElementById('tab-chats');
    if (!D.chats.length) {
      el.innerHTML = `<div class="card muted">No WhatsApp text chats were included in this backup.</div>`;
      return;
    }
    const chat = D.chats[activeChatIdx] || D.chats[0];
    const msgs = chat.msgs.filter(m => !q || (m.s+' '+m.m+' '+m.d).toLowerCase().includes(q));
    let html = `<div class="chat-layout"><div>` +
      D.chats.map((c,i) => `<button class="chat-btn __JSD__i===activeChatIdx?'active':''}" data-i="__JSD__i}">__JSD__esc(c.name)} <span class="muted">(__JSD__c.count})</span></button>`).join('') +
      `</div><div><div class="muted" style="margin-bottom:8px">__JSD__esc(chat.name)} — showing __JSD__msgs.length} messages</div>` +
      msgs.slice(-400).map(m => `<div class="msg __JSD__m.s==='SYSTEM'?'sys':''}"><div class="msg-head">__JSD__esc(m.s)} • __JSD__esc(m.d)} __JSD__esc(m.t)}</div><div>__JSD__esc(m.m)}</div></div>`).join('') +
      `</div></div>`;
    el.innerHTML = html;
    el.querySelectorAll('.chat-btn').forEach(b => b.onclick = () => { activeChatIdx = Number(b.dataset.i); renderChats(); });
  }

  function renderActivity(){
    const el = document.getElementById('tab-activity');
    if (!D.activity) {
      el.innerHTML = `<div class="card muted">Activity Reports were not enabled for this backup.</div>`;
      return;
    }
    const A = D.activity;
    const specRows = Object.entries(A.specs||{}).map(([k,v]) => `<tr><td>__JSD__esc(k)}</td><td>__JSD__esc(v)}</td></tr>`).join('');
    const maxMs = Math.max(1, ...(A.screen7||[]).map(x => x.ms));
    const screenRows = (A.screen7||[]).filter(x => !q || (x.app+' '+x.pkg).toLowerCase().includes(q)).slice(0,40)
      .map(x => `<div style="margin-bottom:8px"><div style="display:flex;justify-content:space-between"><span>__JSD__esc(x.app)}</span><span style="color:var(--green)">__JSD__fmtDur(x.ms)}</span></div><div class="bar-bg"><div class="bar-fill" style="width:__JSD__Math.max(2,(x.ms/maxMs)*100)}%"></div></div></div>`).join('');
    const du = A.dataUsage || {};
    const apps = (A.apps||[]).filter(a => !q || (a.name+' '+a.pkg).toLowerCase().includes(q));
    el.innerHTML = `
      <div class="grid">
        <div class="card"><div class="label">Wi-Fi Data (30d)</div><div class="kpi">__JSD__du.ok?fmtBytes(du.wifiRx+du.wifiTx):'N/A'}</div></div>
        <div class="card"><div class="label">Mobile Data (30d)</div><div class="kpi">__JSD__du.ok?fmtBytes(du.mobRx+du.mobTx):'N/A'}</div></div>
        <div class="card"><div class="label">Usage Access</div><div class="kpi" style="color:__JSD__A.usageGranted?'var(--green)':'var(--amber)'}">__JSD__A.usageGranted?'OK':'OFF'}</div></div>
      </div>
      <div class="card" style="margin-bottom:12px"><div class="label">// device_specs</div><table><tbody>__JSD__specRows}</tbody></table>` +
      (A.notes||[]).map(n => `<div class="muted" style="margin-top:6px">• __JSD__esc(n)}</div>`).join('') + `</div>
      <div class="card" style="margin-bottom:12px"><div class="label">// screen_time_last_7_days</div>__JSD__screenRows||'<div class="muted">Grant Usage Access in Android Settings to collect screen time.</div>'}</div>
      <div class="card"><div class="label">// installed_apps (__JSD__apps.length})</div>
      <table><thead><tr><th>App</th><th>Package</th><th>Version</th><th>Type</th></tr></thead><tbody>` +
      apps.map(a => `<tr><td>__JSD__esc(a.name)}</td><td class="muted">__JSD__esc(a.pkg)}</td><td>__JSD__esc(a.ver)}</td><td>__JSD__a.sys?'System':'User'}</td></tr>`).join('') +
      `</tbody></table></div>`;
  }

  function render(){
    if (activeTab === 'overview') renderOverview();
    else if (activeTab === 'contacts') renderContacts();
    else if (activeTab === 'media') renderMedia();
    else if (activeTab === 'chats') renderChats();
    else if (activeTab === 'activity') renderActivity();
  }
  render();
})();
</script>
</body>
</html>
""".replace("__JSD__", 36.toChar().toString() + "{")
}
