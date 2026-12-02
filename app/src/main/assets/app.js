/* Soft Pre-Alarm - UI layer */
var S = null;
var tab = 'home';
var filter = 'all';
var playing = null;
var mixDraft = null;
var mixDraftName = null;
var checkinDraft = { woke: '', loud: '', liked: '' };

function native(){ return (typeof Native !== 'undefined') ? Native : null; }
function load(){
  try { S = JSON.parse(native().state()); } catch(e) { S = null; }
  if (!S) S = { alarmText:'06:45', alarmMin:405, preMin:20, armed:false, days:[2,3,4,5,6],
    baseVolume:70, presets:[], library:[], mix:[], history:[], checkins:[], version:'1.0' };
}
function save(patch){
  native().save(JSON.stringify(patch));
  Object.keys(patch).forEach(function(k){ S[k] = patch[k]; });
  render();
}
function esc(s){ return String(s==null?'':s).replace(/[&<>"]/g, function(c){
  return {'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]; }); }
function two(n){ return (n<10?'0':'')+n; }
function fmt(min){ min = ((min%1440)+1440)%1440; return two(Math.floor(min/60))+':'+two(min%60); }
function toMin(t){ if(!t) return 405; var p = String(t).split(':'); return (+p[0])*60 + (+p[1]||0); }
function presetOf(id){ return (S.presets||[]).filter(function(p){return p.id===id;})[0] || (S.presets||[])[0]; }
function soundOf(id){ return (S.library||[]).filter(function(s){return s.id===id;})[0] || {name:'Sound',blurb:''}; }
function mixName(){
  if (S.presetId === 'custom') return S.mixName || 'My pre-alarm';
  return presetOf(S.presetId) ? presetOf(S.presetId).name : 'Ocean Air';
}
function mixFromPreset(p, pre){
  return ((p && p.mix) || []).map(function(m){
    return { id:m.id, minute: Math.round(m.frac * Math.max(0, pre-1)), level:m.level };
  });
}
function todayStr(){ var d = new Date(); return d.getFullYear()+'-'+two(d.getMonth()+1)+'-'+two(d.getDate()); }

/* ---------- home ---------- */
function dateLine(){
  try { return new Date().toLocaleDateString('en-GB', { weekday:'long', day:'numeric', month:'long' }); }
  catch(e){ return ''; }
}
function homeHTML(){
  var pre = S.preMin, alarm = S.alarmMin, start = alarm - pre;
  var mix = (S.mix && S.mix.length) ? S.mix : mixFromPreset(presetOf(S.presetId), pre);
  var last = (S.history||[])[0];
  var ck = last ? (S.checkins||[]).filter(function(c){return c.date===last.date;})[0] : null;
  var h = '';

  h += '<div class="hero">'
    + '<div class="date">'+esc(dateLine())+'</div>'
    + '<input type="time" class="bigtime" value="'+esc(S.alarmText)+'" data-act="alarm">'
    + '<div class="meta">Pre-alarm '+pre+' min &middot; sound from '+fmt(start)+'</div>'
    + '</div>';

  h += '<div class="sec"><div class="label">Length</div><div class="chips">';
  [5,10,15,20,30,45].forEach(function(m){
    h += '<button class="chip'+(m===pre?' on':'')+'" data-act="pre" data-min="'+m+'">'+m+' min</button>';
  });
  h += '</div></div>';

  var preset = presetOf(S.presetId);
  var desc = (S.presetId === 'custom')
      ? (mix.length + (mix.length === 1 ? ' sound' : ' sounds'))
      : (preset ? preset.desc : '');
  h += '<div class="sec">'
    + '<div class="row between"><div class="grow">'
    +   '<div class="name">'+esc(mixName())+'</div>'
    +   '<div class="sub">'+esc(desc)+'</div></div>'
    +   '<button class="link" data-act="listen">Listen</button>'
    + '</div>'
    + '<div class="tl">';
  mix.forEach(function(m){
    var left = Math.max(0, Math.min(100, (m.minute / Math.max(1, pre)) * 100));
    h += '<div class="tl-mark" style="left:'+left+'%"></div>';
  });
  h += '</div>'
    + '<div class="row between tiny"><span>'+fmt(start)+'</span><span>'+fmt(alarm)+'</span></div>'
    + '<div class="links">'
    +   '<button class="link" data-act="preset-list">Change</button>'
    +   '<button class="link" data-act="builder">Edit</button>'
    +   '<button class="link" data-act="stop-audio">Stop</button>'
    + '</div></div>';

  h += '<div class="sec"><div class="row between">'
    + '<div class="grow"><div class="name">Night</div>'
    + '<div class="sub">'+(S.armed ? ('On &middot; next '+esc(S.nextText)) : 'Off')+'</div></div>'
    + '<div class="switch'+(S.armed?' on':'')+'" data-act="toggle"><span></span></div>'
    + '</div></div>';

  h += '<div class="sec">';
  if (last) {
    h += '<div class="row between"><span class="sub">Last night</span><span class="val">'
      + (last.ok ? (Math.round((last.playedSec||0)/60)+' min &middot; '+esc(last.mixName||'played')) : 'Did not play')
      + '</span></div>';
  }
  h += '<div class="row between" data-act="sleep-sheet" style="cursor:pointer">'
    + '<span class="sub">Sleep Aid</span>'
    + '<span class="val">'+esc(soundOf(S.sleepSound).name)+' &middot; '+S.sleepMinutes+' min</span></div>';
  if (last && last.ok && !ck) {
    h += '<div class="row between" data-act="checkin" style="cursor:pointer">'
      + '<span class="sub">How did you wake up?</span><span class="val accent">Answer</span></div>';
  }
  h += '</div>';

  var issues = [];
  if (!S.notifOk) issues.push(['Notifications are off', 'ask-notif']);
  if (!S.exactOk) issues.push(['Exact alarms are off', 'ask-exact']);
  if (!S.batteryOk) issues.push(['Battery saving is on', 'ask-battery']);
  if (S.lastIssue) issues.push([S.lastIssue, 'diag']);
  if (issues.length) {
    h += '<div class="sec">';
    issues.forEach(function(it){
      h += '<div class="row between issue" data-act="'+it[1]+'" style="cursor:pointer">'
        + '<span class="val">'+esc(it[0])+'</span><span class="val accent">Fix</span></div>';
    });
    h += '</div>';
  }
  return h;
}

/* ---------- sounds ---------- */
function soundsHTML(){
  var h = '<h1>Sounds</h1>';
  h += '<div class="sec"><div class="row between" data-act="builder" style="cursor:pointer">'
    + '<div class="grow"><div class="name">Build your own</div>'
    + '<div class="sub">Per-sound minute and loudness</div></div>'
    + '<span class="val accent">Open</span></div></div>';
  h += '<div class="chips" style="margin-top:18px">';
  [['all','All'],['quiet','Quiet'],['medium','Medium'],['louder','Louder'],['your','Your files']].forEach(function(f){
    h += '<button class="chip'+(filter===f[0]?' on':'')+'" data-act="filter" data-cat="'+f[0]+'">'+f[1]+'</button>';
  });
  h += '</div>';
  var list = (S.library||[]).filter(function(s){ return filter==='all' || s.category===filter; });
  h += '<div class="list">';
  if (!list.length) h += '<div class="item"><span class="s">Nothing here yet.</span></div>';
  list.forEach(function(s){
    var isPlaying = playing === s.id;
    h += '<div class="item">'
      + '<div class="grow"><div class="t">'+esc(s.name)+'</div><div class="s">'+esc(s.blurb)+'</div></div>'
      + '<button class="link" data-act="play-sound" data-id="'+esc(s.id)+'">'+(isPlaying?'Stop':'Play')+'</button>'
      + '<button class="link" data-act="add-mix" data-id="'+esc(s.id)+'">Add</button>';
    if (s.category === 'your') h += '<button class="link" data-act="del-sound" data-id="'+esc(s.id)+'">Delete</button>';
    h += '</div>';
  });
  h += '</div>';
  h += '<div class="sec"><button class="link" data-act="pick-sound">Add your own audio file</button>'
    + '<div class="hint">Your own files stay on this phone. Nothing is uploaded.</div></div>';
  return h;
}

/* ---------- profile ---------- */
function profileHTML(){
  var h = '<h1>Profile</h1>';
  h += '<div class="sec">'
    + '<div class="row between"><span class="name">Base Volume</span><span class="val mono">'+S.baseVolume+'%</span></div>'
    + '<input type="range" min="5" max="100" step="5" value="'+S.baseVolume+'" data-act="base-vol">'
    + '<div class="sub">Sets the phone to this volume before the pre-alarm and puts your old volume back after. Your own volume buttons always win.</div>'
    + '<div class="links"><button class="link" data-act="room">Check in my room, 45 s</button></div>'
    + '</div>';

  h += '<h2>Every morning</h2><div class="sec">'
    + toggleRow('Minutes Call','A voice says how many minutes are left','minutes-call',S.minutesCall)
    + toggleRow('Tap game','15 seconds in the morning','tapgame',S.tapGame)
    + '</div>';

  h += '<h2>Sleep Aid</h2><div class="sec"><div class="row between" data-act="sleep-sheet" style="cursor:pointer">'
    + '<div class="grow"><div class="name">Sleep Aid</div>'
    + '<div class="sub">'+esc(soundOf(S.sleepSound).name)+' &middot; '+S.sleepMinutes+' min'+(S.sleepFade?' &middot; fade':'')+'</div></div>'
    + '<span class="val accent">Open</span></div></div>';

  h += '<h2>Auto Start</h2><div class="sec">'
    + toggleRow('Switch the night on by itself','On the days you choose','auto-start',S.autoStart)
    + '<div class="dayrow">';
  [['Mon',2],['Tue',3],['Wed',4],['Thu',5],['Fri',6],['Sat',7],['Sun',1]].forEach(function(d){
    var on = (S.days||[]).indexOf(d[1]) >= 0;
    h += '<button class="day'+(on?' on':'')+'" data-act="day" data-dow="'+d[1]+'">'+d[0]+'</button>';
  });
  h += '</div><div class="hint">The mornings you want the pre-alarm.</div></div>';

  h += '<h2>Bedtime</h2><div class="sec">'
    + toggleRow('One silent reminder','At '+esc(S.bedtimeText)+', to switch the night on','bedtime-on',S.bedtimeOn)
    + '<div class="row between" style="margin-top:16px"><span class="sub">Reminder time</span>'
    + '<input type="time" value="'+esc(S.bedtimeText)+'" data-act="bedtime-time" '
    + 'style="width:auto;background:transparent;border:0;color:#ECEDF2;font-size:15px;text-align:right;padding:0">'
    + '</div></div>';

  h += '<h2>More</h2><div class="sec">'
    + linkRow('History','Every night the pre-alarm played','history')
    + linkRow('Help &amp; Tips','A guide to every screen','help')
    + linkRow('Diagnostics','Why a night did or did not play','diag')
    + linkRow('Privacy','What leaves this phone','privacy')
    + '</div>';

  h += '<p class="small center" style="margin:24px 0 4px">Version '+esc(S.version)+' &middot; no account, no ads, no microphone</p>';
  return h;
}
function toggleRow(t, s, act, on){
  return '<div class="row between">'
    + '<div class="grow"><div class="name" style="font-size:15px">'+t+'</div><div class="sub">'+s+'</div></div>'
    + '<div class="switch'+(on?' on':'')+'" data-act="'+act+'"><span></span></div></div>';
}
function linkRow(t, s, act){
  return '<div class="row between" data-act="'+act+'" style="cursor:pointer">'
    + '<div class="grow"><div class="name" style="font-size:15px">'+t+'</div><div class="sub">'+s+'</div></div>'
    + '<span class="val accent">Open</span></div>';
}

/* ---------- render ---------- */
function render(){
  document.getElementById('page-home').innerHTML = homeHTML();
  document.getElementById('page-sounds').innerHTML = soundsHTML();
  document.getElementById('page-profile').innerHTML = profileHTML();
  document.querySelectorAll('.tab').forEach(function(b){
    b.classList.toggle('on', b.getAttribute('data-tab') === tab);
  });
  document.querySelectorAll('.page').forEach(function(p){
    p.classList.toggle('on', p.id === 'page-' + tab);
  });
}

/* ---------- sheet ---------- */
function sheet(html){
  document.getElementById('sheetbody').innerHTML = html;
  document.getElementById('sheetwrap').classList.add('on');
}
function closeSheet(){
  document.getElementById('sheetwrap').classList.remove('on');
}
function toast(msg){
  var t = document.getElementById('toast');
  t.textContent = msg;
  t.classList.add('on');
  clearTimeout(window.__tt);
  window.__tt = setTimeout(function(){ t.classList.remove('on'); }, 2200);
}

/* ---------- sheets content ---------- */
function presetSheet(){
  var h = '<h2 style="margin-top:0">Twelve pre-alarms</h2><p class="lead">Pick one, press Listen, done.</p><div class="list">';
  (S.presets||[]).forEach(function(p){
    var names = (p.mix||[]).map(function(m){ return soundOf(m.id).name; }).join(' · ');
    var on = p.id === S.presetId;
    h += '<div class="item"><div class="grow" data-act="pick-preset" data-id="'+esc(p.id)+'">'
      + '<div class="t">'+esc(p.name)+(on?' <span class="s">in use</span>':'')+'</div>'
      + '<div class="s">'+esc(names)+'</div></div>'
      + '<button class="link" data-act="listen-preset" data-id="'+esc(p.id)+'">Listen</button></div>';
  });
  h += '</div>';
  sheet(h);
}

function builderSheet(){
  var pre = S.preMin;
  if (!mixDraft) mixDraft = ((S.mix && S.mix.length) ? S.mix : mixFromPreset(presetOf(S.presetId), pre))
      .map(function(m){ return { id:m.id, minute:m.minute, level:m.level }; });
  var h = '<h2 style="margin-top:0">Build your own</h2>'
    + '<input id="mixname" value="'+esc(mixDraftName != null ? mixDraftName : mixName())+'" placeholder="Name this pre-alarm" '
    + 'style="width:100%;background:transparent;border:0;border-bottom:1px solid var(--line);'
    + 'padding:10px 0;color:var(--txt);font-size:16px">';
  h += '<div style="margin-top:14px">';
  mixDraft.forEach(function(m, i){
    h += '<div style="padding:10px 0;border-bottom:1px solid rgba(255,255,255,.06)">'
      + '<div class="row between"><div class="name" style="font-size:15px">'+esc(soundOf(m.id).name)+'</div>'
      + '<button class="link" data-act="rm-mix" data-i="'+i+'">Remove</button></div>'
      + '<div class="row"><div class="small" style="width:74px">Minute '+m.minute+'</div>'
      + '<input type="range" min="0" max="'+Math.max(0,pre-1)+'" value="'+m.minute+'" data-act="mix-minute" data-i="'+i+'"></div>'
      + '<div class="row"><div class="small" style="width:74px">Loud '+m.level+'%</div>'
      + '<input type="range" min="10" max="100" step="5" value="'+m.level+'" data-act="mix-level" data-i="'+i+'"></div>'
      + '</div>';
  });
  if (!mixDraft.length) h += '<p class="small">No sounds yet. Add one below.</p>';
  h += '</div>';
  h += '<div class="small" style="margin:12px 0 6px">Add a sound</div><div class="chips">';
  (S.library||[]).forEach(function(s){
    h += '<button class="chip" data-act="add-mix-sheet" data-id="'+esc(s.id)+'">+ '+esc(s.name)+'</button>';
  });
  h += '</div>';
  h += '<div class="row mt"><button class="btn primary grow" data-act="save-mix">Save</button>'
    + '<button class="btn ghost" data-act="listen-draft">Listen</button></div>';
  sheet(h);
}

function checkinSheet(){
  var last = (S.history||[])[0];
  var h = '<h2 style="margin-top:0">How did you wake up?</h2>';
  if (last) h += '<p class="lead">'+(last.ok ? ('The pre-alarm played '+Math.round((last.playedSec||0)/60)+' min before your alarm.') : 'The pre-alarm did not play.')+'</p>';
  h += '<div class="small">Waking up felt</div><div class="seg" style="margin-top:6px">';
  [['before','Already awake'],['with','With the alarm'],['through','Slept through']].forEach(function(o){
    h += '<button class="'+(checkinDraft.woke===o[0]?'on':'')+'" data-act="ci-woke" data-v="'+o[0]+'">'+o[1]+'</button>';
  });
  h += '</div>';
  h += '<div class="small" style="margin-top:16px">How loud was it</div><div class="seg" style="margin-top:6px">';
  [['quiet','Too quiet'],['right','Just right'],['loud','Too loud']].forEach(function(o){
    h += '<button class="'+(checkinDraft.loud===o[0]?'on':'')+'" data-act="ci-loud" data-v="'+o[0]+'">'+o[1]+'</button>';
  });
  h += '</div>';
  h += '<div class="small" style="margin-top:16px">Did you like the sounds</div><div class="seg" style="margin-top:6px">';
  [['yes','Yes'],['no','Not really']].forEach(function(o){
    h += '<button class="'+(checkinDraft.liked===o[0]?'on':'')+'" data-act="ci-liked" data-v="'+o[0]+'">'+o[1]+'</button>';
  });
  h += '</div>';
  h += '<button class="btn primary block mt" data-act="ci-save">Save</button>';
  h += '<button class="btn ghost block mt" data-act="close-sheet">Later</button>';
  sheet(h);
}

function sleepSheet(){
  var h = '<h2 style="margin-top:0">Sleep Aid</h2><p class="lead">Sound to fall asleep to. It fades out on its own.</p>';
  h += '<div class="small">Sound</div><div class="chips" style="margin-top:6px">';
  ['ocean-air','soft-rain','night-air','distant-water','wind-trees','river','fire','forest-morning','wind-chimes'].forEach(function(id){
    h += '<button class="chip'+(S.sleepSound===id?' on':'')+'" data-act="sleep-sound" data-id="'+id+'">'+esc(soundOf(id).name)+'</button>';
  });
  h += '</div>';
  h += '<div class="small" style="margin-top:14px">How long</div><div class="chips" style="margin-top:6px">';
  [15,30,60,120,180].forEach(function(m){
    h += '<button class="chip'+(S.sleepMinutes===m?' on':'')+'" data-act="sleep-min" data-min="'+m+'">'+m+' min</button>';
  });
  h += '</div>';
  h += '<div style="margin-top:18px">'
    + toggleRow('Slow fade in and out','Quiet at the start, quiet at the end','sleep-fade',S.sleepFade)+'</div>';
  h += '<div class="row mt"><button class="btn primary grow" data-act="sleep-start">Start</button>'
    + '<button class="btn ghost" data-act="stop-audio">Stop</button></div>';
  sheet(h);
}

function helpSheet(){
  sheet('<h2 style="margin-top:0">Help &amp; Tips</h2>'
   + '<p class="lead">Soft Pre-Alarm is an add-on for your alarm. It does not ring.</p>'
   + '<h2>How it works</h2>'
   + '<p class="small">1. Tell the app when your alarm rings.<br>'
   + '2. Switch the night on before bed.<br>'
   + '3. Sleep. The sound starts on its own, very quiet, and gets louder over the minutes you set. '
   + 'When your alarm rings, you are already on your way up.</p>'
   + '<h2>Two ways to set it up</h2>'
   + '<p class="small"><b>Recommended.</b> Twelve finished pre-alarms. Pick one, press Listen, done.<br>'
   + '<b>Your own.</b> Build one from the library or your own audio files, give it a name, and under Edit '
   + 'move each sound to the minute you want and drag its loudness.</p>'
   + '<h2>Every morning</h2>'
   + '<p class="small">A few quick taps: how waking up felt, how loud it was, whether you liked the sounds. '
   + 'If the volume was off, the app suggests a better base volume. You decide.</p>'
   + '<h2>Good to know</h2>'
   + '<p class="small">• Do not force-stop the app at night. It has to keep running to play in the morning.<br>'
   + '• Before the sound starts the app sets one fixed volume (your Base Volume) and puts your old volume back after. '
   + 'Press the volume buttons during the pre-alarm and your choice stays.<br>'
   + '• With headphones or a speaker connected the sound plays there and the app leaves the volume alone.<br>'
   + '• The notification has a Stop button while a sound plays.<br>'
   + '• If your pre-alarm did not play, the next morning the app tells you why.</p>'
   + '<h2>What we do not do</h2>'
   + '<p class="small">No sleep score. No sleep stages. No percentages. No microphone. No account. '
   + 'No promise that you will jump out of bed. Some mornings you will sleep through the sound and only hear your alarm. '
   + 'That is fine. Your alarm is still there.</p>');
}

function historySheet(){
  var h = '<h2 style="margin-top:0">History</h2>';
  var hist = S.history || [];
  if (!hist.length) h += '<p class="lead">No nights yet. Switch the night on and it will appear here.</p>';
  h += '<div class="list">';
  hist.slice(0,20).forEach(function(e){
    var d = e.date || '';
    h += '<div class="item"><div class="grow"><div class="t">'+esc(d)+' · '+fmt(e.alarmMin||0)+'</div>'
      + '<div class="s">'+(e.ok ? (Math.round((e.playedSec||0)/60)+' min · '+esc(e.mixName||'')) : 'Did not play')
      + (e.issue ? ' · '+esc(e.issue) : '')+'</div></div></div>';
  });
  h += '</div>';
  h += '<button class="btn danger block mt" data-act="clear-history">Clear history</button>';
  sheet(h);
}

function diagSheet(){
  var h = '<h2 style="margin-top:0">Diagnostics</h2>';
  h += '<div class="list">'
    + diagRow('Notifications', S.notifOk, 'ask-notif')
    + diagRow('Exact alarms', S.exactOk, 'ask-exact')
    + diagRow('Battery unrestricted', S.batteryOk, 'ask-battery')
    + '</div>';
  h += '<div class="sec"><div class="label">Last problem</div>'
    + '<div class="sub">'+(S.lastIssue ? esc(S.lastIssue) : 'Nothing reported.')+'</div></div>';
  h += '<div class="sec"><div class="label">Next pre-alarm</div>'
    + '<div class="sub">'+esc(S.nextText)+'</div></div>';
  h += '<p class="small" style="margin-top:18px">If a night does not play, the reason shows here the next morning. The usual causes: the app was '
    + 'force-stopped, battery saving blocked it, or the phone was in Do Not Disturb with media muted.</p>';
  h += '<p class="small center mt">Version '+esc(S.version)+'</p>';
  sheet(h);
}
function diagRow(t, ok, act){
  return '<div class="item"><div class="grow"><div class="t">'+t+'</div></div>'
    + '<span class="val'+(ok?'':' accent')+'">'+(ok?'On':'Off')+'</span>'
    + (ok ? '' : '<button class="link" data-act="'+act+'">Fix</button>')+'</div>';
}

function privacySheet(){
  sheet('<h2 style="margin-top:0">Privacy</h2>'
    + '<p class="lead">Your settings and night history stay on this phone.</p>'
    + '<p class="small">The app has no internet permission at all. Nothing is uploaded, nothing is sold, there are no ads '
    + 'and no account. It never asks for the microphone. The only thing it reads is the audio file you pick yourself, '
    + 'which is copied into the app\'s private storage so the night can play it.</p>'
    + '<p class="small">Uninstalling the app deletes your settings, your history and any audio files you added.</p>');
}

function tapGameSheet(){
  sheet('<h2 style="margin-top:0">Tap game</h2><p class="lead">Tap the circle as often as you can in 15 seconds. '
    + 'It is here to get your hand moving, nothing more.</p>'
    + '<div class="tapgame"><div id="tapcircle">0</div>'
    + '<div class="small" id="taptime">15.0 s</div>'
    + '<button class="btn primary" data-act="tap-start">Start</button></div>');
}

/* ---------- actions ---------- */
document.addEventListener('click', function(ev){
  var el = ev.target.closest('[data-act]');
  if (!el) return;
  var act = el.getAttribute('data-act');
  var id = el.getAttribute('data-id');
  var i = parseInt(el.getAttribute('data-i'), 10);

  switch(act){
    case 'pre':
      var pre = parseInt(el.getAttribute('data-min'), 10);
      var patch = { preMin: pre };
      if (S.presetId !== 'custom') patch.mix = mixFromPreset(presetOf(S.presetId), pre);
      else patch.mix = (S.mix||[]).map(function(m){ return { id:m.id, minute: Math.min(m.minute, pre-1), level:m.level }; });
      save(patch); break;
    case 'listen':
      native().preview(JSON.stringify(S.mix && S.mix.length ? S.mix : mixFromPreset(presetOf(S.presetId), S.preMin)));
      toast('Playing a fast preview of the whole pre-alarm'); break;
    case 'listen-preset':
      native().preview(JSON.stringify(mixFromPreset(presetOf(id), S.preMin)));
      toast('Playing '+presetOf(id).name); break;
    case 'stop-audio':
      native().stopAudio(); playing = null; render(); break;
    case 'toggle':
      native().setArmed(!S.armed);
      S.armed = !S.armed;
      setTimeout(function(){ load(); render(); }, 250);
      toast(S.armed ? 'Night is on. ' + S.nextText : 'Night is off.');
      break;
    case 'preset-list': presetSheet(); break;
    case 'pick-preset':
      var p = presetOf(id);
      save({ presetId:id, mix: mixFromPreset(p, S.preMin) });
      closeSheet(); toast(p.name + ' selected'); break;
    case 'builder': mixDraft = null; mixDraftName = null; builderSheet(); break;
    case 'filter': filter = el.getAttribute('data-cat'); render(); break;
    case 'play-sound':
      if (playing === id) { native().stopAudio(); playing = null; }
      else { native().previewSound(id, 100); playing = id; }
      render(); break;
    case 'add-mix':
      addToMix(id); break;
    case 'add-mix-sheet':
      captureMixName();
      mixDraft = mixDraft || [];
      if (!mixDraft.some(function(m){return m.id===id;}))
        mixDraft.push({ id:id, minute:0, level:100 });
      builderSheet(); break;
    case 'rm-mix':
      captureMixName();
      mixDraft.splice(i,1); builderSheet(); break;
    case 'save-mix':
      var nm = (document.getElementById('mixname')||{}).value || mixDraftName || 'My pre-alarm';
      mixDraft.sort(function(a,b){ return a.minute-b.minute; });
      save({ presetId:'custom', mix: mixDraft, mixName: nm });
      mixDraft = null; mixDraftName = nm; closeSheet(); toast('Saved'); break;
    case 'listen-draft':
      native().preview(JSON.stringify(mixDraft || [])); toast('Playing your draft'); break;
    case 'pick-sound': native().pickSound(); break;
    case 'del-sound': native().deleteSound(id); setTimeout(function(){ load(); render(); }, 300); break;
    case 'checkin': checkinSheet(); break;
    case 'ci-woke': checkinDraft.woke = el.getAttribute('data-v'); checkinSheet(); break;
    case 'ci-loud': checkinDraft.loud = el.getAttribute('data-v'); checkinSheet(); break;
    case 'ci-liked': checkinDraft.liked = el.getAttribute('data-v'); checkinSheet(); break;
    case 'ci-save':
      var entry = { date: todayStr(), woke: checkinDraft.woke, loud: checkinDraft.loud, liked: checkinDraft.liked };
      native().saveCheckin(JSON.stringify(entry));
      var suggest = null;
      if (checkinDraft.loud === 'quiet') suggest = Math.min(100, S.baseVolume + 10);
      if (checkinDraft.loud === 'loud') suggest = Math.max(5, S.baseVolume - 10);
      checkinDraft = { woke:'', loud:'', liked:'' };
      load();
      if (suggest !== null) {
        sheet('<h2 style="margin-top:0">Saved</h2><p class="lead">You said it was '+(suggest>S.baseVolume?'too quiet':'too loud')+'. '
          + 'A base volume of '+suggest+'% would suit you better.</p>'
          + '<button class="btn primary block" data-act="use-suggest" data-vol="'+suggest+'">Use '+suggest+'%</button>'
          + '<button class="btn ghost block mt" data-act="close-sheet">Keep '+S.baseVolume+'%</button>');
      } else { closeSheet(); toast('Thanks. That helps.'); }
      break;
    case 'use-suggest':
      save({ baseVolume: parseInt(el.getAttribute('data-vol'),10) });
      closeSheet(); toast('Base volume updated'); break;
    case 'room': native().checkRoom(); toast('Playing 45 s: start, middle and end'); break;
    case 'minutes-call': save({ minutesCall: !S.minutesCall }); break;
    case 'tapgame': save({ tapGame: !S.tapGame }); break;
    case 'auto-start': save({ autoStart: !S.autoStart }); break;
    case 'bedtime-on': save({ bedtimeOn: !S.bedtimeOn }); break;
    case 'sleep-fade': S.sleepFade = !S.sleepFade; native().save(JSON.stringify({sleepFade:S.sleepFade})); sleepSheet(); break;
    case 'sleep-sheet': sleepSheet(); break;
    case 'sleep-sound': S.sleepSound = id; native().save(JSON.stringify({sleepSound:id})); sleepSheet(); break;
    case 'sleep-min': S.sleepMinutes = parseInt(el.getAttribute('data-min'),10);
      native().save(JSON.stringify({sleepMinutes:S.sleepMinutes})); sleepSheet(); break;
    case 'sleep-start':
      native().sleepAid(S.sleepSound, S.sleepMinutes); closeSheet(); toast('Sleep Aid playing for '+S.sleepMinutes+' min'); break;
    case 'day':
      var dow = parseInt(el.getAttribute('data-dow'),10);
      var days = (S.days||[]).slice();
      var ix = days.indexOf(dow);
      if (ix >= 0) days.splice(ix,1); else days.push(dow);
      days.sort();
      save({ days: days }); break;
    case 'history': historySheet(); break;
    case 'help': helpSheet(); break;
    case 'diag': diagSheet(); break;
    case 'privacy': privacySheet(); break;
    case 'clear-history': native().clearHistory(); load(); closeSheet(); toast('History cleared'); break;
    case 'ask-notif': native().askNotif(); break;
    case 'ask-exact': native().askExact(); break;
    case 'ask-battery': native().askBattery(); break;
    case 'close-sheet': closeSheet(); break;
    case 'tap-start': startTapGame(); break;
    default: break;
  }
});

document.addEventListener('change', function(ev){
  var el = ev.target.closest('[data-act]');
  if (!el) return;
  var act = el.getAttribute('data-act');
  if (act === 'alarm') {
    var m = toMin(el.value);
    var mix = (S.mix||[]);
    save({ alarmMin: m, alarmText: fmt(m) });
    toast('Alarm set to ' + fmt(m));
  } else if (act === 'bedtime-time') {
    var bm = toMin(el.value);
    save({ bedtimeMin: bm, bedtimeText: fmt(bm) });
  }
});

document.addEventListener('input', function(ev){
  var el = ev.target.closest('[data-act]');
  if (!el) return;
  var act = el.getAttribute('data-act');
  if (act === 'base-vol') {
    var v = parseInt(el.value,10);
    S.baseVolume = v;
    native().save(JSON.stringify({ baseVolume: v }));
    var lab = document.querySelector('.val.mono');
    if (lab) lab.textContent = v + '%';
  } else if (act === 'mixname') {
    mixDraftName = el.value;
  } else if (act === 'mix-minute' || act === 'mix-level') {
    var i = parseInt(el.getAttribute('data-i'),10);
    if (!mixDraft || !mixDraft[i]) return;
    if (act === 'mix-minute') { mixDraft[i].minute = parseInt(el.value,10); }
    else { mixDraft[i].level = parseInt(el.value,10); }
  }
});

document.addEventListener('click', function(ev){
  var t = ev.target.closest('[data-tab]');
  if (!t) return;
  tab = t.getAttribute('data-tab');
  closeSheet();
  render();
  window.scrollTo(0,0);
});

/* ---------- tap game ---------- */
var tapState = { running:false, taps:0, end:0 };
function startTapGame(){
  tapState = { running:true, taps:0, end:Date.now()+15000 };
  var c = document.getElementById('tapcircle');
  var tm = document.getElementById('taptime');
  if (!c) return;
  c.textContent = '0';
  c.onclick = function(){
    if (!tapState.running) return;
    tapState.taps++;
    c.textContent = tapState.taps;
    native().vibrate(12);
  };
  var iv = setInterval(function(){
    var left = tapState.end - Date.now();
    if (left <= 0) {
      clearInterval(iv);
      tapState.running = false;
      c.textContent = '&#10003;';
      if (tm) tm.textContent = tapState.taps + ' taps in 15 seconds';
      native().vibrate(120);
    } else if (tm) {
      tm.textContent = (left/1000).toFixed(1) + ' s';
    }
  }, 100);
}

/* ---------- mix helpers ---------- */
function captureMixName(){
  var el = document.getElementById('mixname');
  if (el && el.value) mixDraftName = el.value;
}
function addToMix(id){
  var mix = (S.mix||[]).slice();
  if (mix.some(function(m){ return m.id===id; })) { toast('Already in this pre-alarm'); return; }
  mix.push({ id:id, minute:0, level:100 });
  mix.sort(function(a,b){ return a.minute-b.minute; });
  save({ presetId:'custom', mix:mix });
  toast(soundOf(id).name + ' added');
}

/* ---------- native callbacks ---------- */
window.__native = function(event, data){
  if (event === 'toast') toast(data);
  else if (event === 'armed') { load(); render(); }
  else if (event === 'soundAdded') { load(); render(); toast('Sound added'); }
  else if (event === 'deleted') { load(); render(); }
};
window.__openPage = function(page){
  if (page === 'checkin') checkinSheet();
};
window.__back = function(){
  var wrap = document.getElementById('sheetwrap');
  if (wrap.classList.contains('on')) closeSheet();
  else if (tab !== 'home') { tab = 'home'; render(); }
};

/* ---------- boot ---------- */
load();
render();
setInterval(function(){
  if (document.getElementById('sheetwrap').classList.contains('on')) return;
  if (tab !== 'home') return;
  try {
    var fresh = JSON.parse(native().state());
    if (fresh.armed !== S.armed || fresh.nextText !== S.nextText) { S = fresh; render(); }
  } catch(e) {}
}, 5000);
