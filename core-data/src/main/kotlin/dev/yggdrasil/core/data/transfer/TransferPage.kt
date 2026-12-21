package dev.yggdrasil.core.data.transfer

/** The upload page served at `/`. One file, no outside scripts, so it works on any network. */
object TransferPage {
    const val HTML: String =
        """<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Yggdrasil Transfer</title>
<style>
body{margin:0;background:#0b0c10;color:#e8e6df;font:16px system-ui,sans-serif;padding:24px;max-width:720px;margin:auto}
h1{color:#deb76b;letter-spacing:2px;font-size:28px;margin:0 0 4px}
p{color:#9a98a0;margin:4px 0 16px}
input,select,button{font:inherit;padding:10px 12px;border-radius:10px;border:1px solid #2a2c36;background:#171821;color:#e8e6df}
button{background:#deb76b;color:#17130a;border:0;font-weight:600;cursor:pointer}
label{display:block;margin:8px 0;color:#9a98a0}
#drop{margin:16px 0;border:2px dashed #3a3c48;border-radius:16px;padding:36px;text-align:center;color:#9a98a0}
#drop.over{border-color:#deb76b;color:#deb76b}
.row{background:#14151c;border-radius:12px;padding:10px 14px;margin:8px 0}
.bar{height:6px;background:#2a2c36;border-radius:3px;margin-top:8px;overflow:hidden}
.bar i{display:block;height:100%;background:#deb76b;width:0}
.ok{color:#7fd18b}.bad{color:#ff8a80}
#login,#main{display:none}
</style></head><body>
<h1>YGGDRASIL TRANSFER</h1>
<p>Send games to your Thor. Files go into the folder for the system you pick.</p>
<div id="login"><p>Enter the PIN shown on the Thor.</p>
<input id="pin" inputmode="numeric" maxlength="8" placeholder="PIN"> <button id="go">Connect</button> <span id="lerr" class="bad"></span></div>
<div id="main">
<label>System <select id="sys"></select></label>
<label id="wherebox">Save to <select id="where"></select></label>
<div id="drop">Drop game files here, or <button id="pick">choose files</button><input id="files" type="file" multiple hidden></div>
<div id="list"></div></div>
<script>
var pin = sessionStorage.getItem('pin') || '', systems = [], busy = false, queue = [], MAXTRY = 6;
function el(id){return document.getElementById(id)}
function enc(s){return encodeURIComponent(s)}
function api(method, url, body, headers, onprog, cb){
  var x = new XMLHttpRequest(); x.open(method, url); x.setRequestHeader('X-Pin', pin);
  for (var h in headers) x.setRequestHeader(h, headers[h]);
  if (onprog) x.upload.onprogress = function(e){ if (e.lengthComputable) onprog(e.loaded) };
  x.onload = function(){ cb(x.status, x.responseText) }; x.onerror = function(){ cb(0, 'Connection lost') };
  x.send(body);
}
function byId(id){ return systems.filter(function(s){ return s.id === id })[0] }
function gb(b){ return Math.round(b / 1073741824) + ' GB' }
function defaultRoot(id){
  var s = byId(id), here = s.places.filter(function(w){ return w.exists })[0];
  return here ? here.root : (s.places[0] ? s.places[0].root : 0);
}
function fillPlaces(){
  var s = byId(el('sys').value), p = el('where');
  p.innerHTML = s.places.map(function(w){
    return '<option value="' + w.root + '">' + w.label + ' · ' + gb(w.free) + ' free' + (w.exists ? '' : ' (new folder)') + '</option>';
  }).join('');
  p.value = defaultRoot(s.id);
  el('wherebox').style.display = s.places.length > 1 ? '' : 'none';
}
function connect(){
  api('GET', '/api/systems', null, {}, null, function(code, text){
    if (code === 200) {
      sessionStorage.setItem('pin', pin); systems = JSON.parse(text).systems;
      el('sys').innerHTML = systems.map(function(s){ return '<option value="' + s.id + '">' + s.name + '</option>' }).join('');
      el('sys').onchange = fillPlaces; fillPlaces();
      el('login').style.display = 'none'; el('main').style.display = 'block';
    } else {
      el('login').style.display = 'block'; el('main').style.display = 'none';
      el('lerr').textContent = pin ? (code === 429 ? text : 'Wrong PIN') : '';
    }
  });
}
function guess(name){
  var ext = name.split('.').pop().toLowerCase(), cur = el('sys').value;
  if (byId(cur).extensions.indexOf(ext) >= 0) return cur;
  var other = systems.filter(function(s){ return s.extensions.indexOf(ext) >= 0 })[0];
  return other ? other.id : cur;
}
function add(files){
  for (var i = 0; i < files.length; i++) {
    var f = files[i], sys = guess(f.name), row = document.createElement('div');
    row.className = 'row'; row.innerHTML = '<b></b> <span></span><div class="bar"><i></i></div>';
    row.firstChild.textContent = f.name; el('list').prepend(row);
    queue.push({file: f, system: sys, root: sys === el('sys').value ? el('where').value : defaultRoot(sys),
      label: row.querySelector('span'), bar: row.querySelector('i'), overwrite: false});
  }
  next();
}
function next(){ if (busy || !queue.length) return; busy = true; run(queue.shift(), 0) }
function finish(job, text, ok){
  job.label.textContent = text; job.label.className = ok ? 'ok' : 'bad';
  if (ok) job.bar.style.width = '100%';
  busy = false; next();
}
function retry(job, tries){
  if (tries >= MAXTRY) return finish(job, 'Connection lost. Choose the file again to carry on from where it stopped.', false);
  job.label.textContent = 'Connection lost, trying again...';
  setTimeout(function(){ run(job, tries + 1) }, 2000);
}
function run(job, tries){
  var q = '?system=' + enc(job.system) + '&root=' + job.root + '&name=' + enc(job.file.name) + '&size=' + job.file.size + (job.overwrite ? '&overwrite=1' : '');
  api('GET', '/api/check' + q, null, {}, null, function(code, text){
    if (code === 409 && !job.overwrite && confirm(text + '. Replace it?')) { job.overwrite = true; return run(job, tries) }
    if (code === 0) return retry(job, tries);
    if (code !== 200) return finish(job, text, false);
    send(job, q, JSON.parse(text).resume || 0, tries);
  });
}
function send(job, q, offset, tries){
  var size = job.file.size;
  if (offset > 0) job.label.textContent = 'Carrying on from ' + Math.round(offset * 100 / size) + '%';
  api('PUT', '/api/upload' + q, job.file.slice(offset), {'X-Offset': offset, 'X-Total': size}, function(loaded){
    var p = Math.round((offset + loaded) * 100 / size); job.bar.style.width = p + '%'; job.label.textContent = p + '%';
  }, function(code, text){
    if (code === 200) return finish(job, 'Done', true);
    if (code === 0 || code === 416) return retry(job, tries);
    finish(job, text, false);
  });
}
el('go').onclick = function(){ pin = el('pin').value; connect() };
el('pick').onclick = function(){ el('files').click() };
el('files').onchange = function(){ add(this.files); this.value = '' };
var drop = el('drop');
drop.ondragover = function(e){ e.preventDefault(); drop.className = 'over' };
drop.ondragleave = function(){ drop.className = '' };
drop.ondrop = function(e){ e.preventDefault(); drop.className = ''; add(e.dataTransfer.files) };
connect();
</script></body></html>
"""
}
