/* Telas e controle remoto. */
var VERSION = '1.10.0';
var NEWS = 'Versão 1.10.0 (Samsung)\n- Nas séries, cada episódio mostra o que já foi assistido ou quanto falta, e cada temporada tem um tracinho de avanço. Segure OK no botão da temporada para marcar ou desmarcar.\n\nVersão 1.9.0 (Samsung)\n- Nas séries, os episódios agora são separados por temporada, com um botão para cada uma. A tela abre na temporada do último episódio que você viu.\n\nVersão 1.8.2 (Samsung)\n- Em "Continuar assistindo", segure OK para tirar o item da lista.\n\nVersão 1.8.1 (Samsung)\n- Corrigido: o campo de busca às vezes cobria a data e a engrenagem.\n- A proporção agora pula as opções que não mudam nada no vídeo aberto.\n\nVersão 1.8.0 (Samsung)\n- Em filmes e séries há um botão de proporção na faixa: cada OK passa para a próxima.\n- A faixa de baixo ficou mais baixa e mais transparente.\n- A janela de Tela e legenda abre no canto, sem escurecer o vídeo.\n- Proporção Automática: o app lê o tamanho do vídeo e coloca as tarjas sozinho.\n- A proporção que você escolher num filme ou série fica guardada só para ele.\n- Ajuste na proporção 21:9.\n\nVersão 1.7.0 (Samsung)\n- Em Filmes e Séries há um grupo novo, "Adicionados recentemente", com os 100 títulos mais novos do servidor.\n\nVersão 1.6.0 (Samsung)\n- Canal ao vivo: ao apertar OK, o primeiro botão volta para o último canal que você viu (OK, OK). Vale canal assistido por 10 segundos ou mais.\n\nVersão 1.5.0 (Samsung)\n- Canal ao vivo: ao apertar OK, a faixa de baixo mostra o programa que está passando, quanto falta e o próximo.\n- Na tela inicial: dia, data e hora, com a busca ao lado (ela cresce quando você clica).\n- Engrenagem: no fim do menu aparece quando vence a assinatura (em amarelo quando faltar 7 dias ou menos).\n\nVersão 1.4.0 (Samsung)\n- Os grupos de Adultos agora pedem uma senha de 4 números, criada por você na primeira vez. Os canais deles também somem de Todos, Favoritos, busca e Continuar assistindo. Para trocar: ⚙ → Senha dos canais adultos.\n\nVersão 1.3.1 (Samsung)\n- Corrigido: a ficha do filme ou da série ficava na frente do vídeo depois de apertar Assistir.\n\nVersão 1.3.0 (Samsung)\n- Depois de atualizar, a TV mostra sozinha tudo o que mudou desde a versão que você tinha.\n\nVersão 1.2.0 (Samsung)\n- O app agora se atualiza sozinho ao abrir. Também há ⚙ → Procurar atualização.\n\nVersão 1.1.0 (Samsung)\n- Favoritos e "continuar assistindo" sincronizados com o Fire TV: ⚙ → Sincronizar, com o mesmo código da casa.\n\nVersão 1.0.0 (Samsung)\n- Primeira versão para TV Samsung: canais, filmes, séries, favoritos, busca, guia, continuar assistindo, ajustes de tela e legenda.\n- Ainda sem trailer.';
var GERALDO = ['GLOBO TV ANHANGUERA PALMAS HD+', 'SBT SP HD+', 'BAND SP HD+', 'TV CULTURA HD+', 'TV DIARIO FORTALEZA HD+', 'SPORTV HD+', 'SPORTV 2 HD+', 'SPORTV 3 HD+', 'FISH TV HD+', 'ESPN HD+', 'ESPN 2 HD+', 'ESPN 3 HD+', 'ESPN 4 HD+', 'ESPN 5 HD+', 'ESPN 6 HD+', 'ANIMAL PLANET HD+', 'HISTORY CHANNEL HD+', 'H2 HD+', 'ARTE 1 HD+', 'CURTA! HD+', 'FOOD NETWORK HD+', 'GNT HD+', 'MODO VIAGEM HD+', 'MULTISHOW HD+', 'GLOBO NEWS HD+'];
var KEY = { LEFT: 37, UP: 38, RIGHT: 39, DOWN: 40, OK: 13, BACK: 10009, ESC: 27, PLAYPAUSE: 10252, PLAY: 415, PAUSE: 19, STOP: 413, RW: 412, FF: 417, CHUP: 427, CHDOWN: 428, INFO: 457, IME_DONE: 65376, IME_CANCEL: 65385 };
var $ = function (id) { return document.getElementById(id); };
function esc(s) { return String(s === undefined ? '' : s).replace(/[&<>"]/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]; }); }
function norm(s) { s = String(s).trim().toLowerCase(); return s.normalize ? s.normalize('NFD').replace(/[\u0300-\u036f]/g, '') : s.replace(/[áàâãä]/g, 'a').replace(/[éèêë]/g, 'e').replace(/[íìîï]/g, 'i').replace(/[óòôõö]/g, 'o').replace(/[úùûü]/g, 'u').replace(/ç/g, 'c'); }
var toastTimer;
function toast(m) { $('toast').textContent = m; $('toast').style.display = 'block'; clearTimeout(toastTimer); toastTimer = setTimeout(function () { $('toast').style.display = 'none'; }, 3500); }

/* Lista que desenha só o que está na tela (são milhares de itens). */
function VList(el) { this.el = el; this.items = []; this.i = 0; this.top = 0; this.cols = 1; this.h = 100; this.draw = null; this.active = false; }
VList.prototype.set = function (items, opt) { this.items = items; this.h = opt.h; this.cols = opt.cols || 1; this.draw = opt.draw; this.i = Math.min(opt.i || 0, Math.max(0, items.length - 1)); this.top = 0; this.render(); };
VList.prototype.render = function () {
  var rows = Math.floor((this.el.clientHeight + 9) / (this.h + 9)), row = Math.floor(this.i / this.cols), total = Math.ceil(this.items.length / this.cols);
  if (row < this.top) this.top = row;
  if (row >= this.top + rows) this.top = row - rows + 1;
  var w = Math.floor((this.el.clientWidth - 16 - (this.cols - 1) * 9) / this.cols), html = '', n, end = Math.min(this.items.length, (this.top + rows) * this.cols);
  for (n = this.top * this.cols; n < end; n++) {
    var d = this.draw(this.items[n], n);
    html += '<div class="row ' + d.cls + (this.active && n === this.i ? ' focus' : '') + '" style="left:' + (n % this.cols) * (w + 9) + 'px;top:' + (Math.floor(n / this.cols) - this.top) * (this.h + 9) + 'px;width:' + w + 'px;height:' + this.h + 'px">' + d.html + '</div>';
  }
  if (total > rows) { var H = this.el.clientHeight; html += '<div class="sb" style="top:' + this.top / total * H + 'px;height:' + Math.max(30, rows / total * H) + 'px"></div>'; }
  this.el.innerHTML = html;
};
VList.prototype.current = function () { return this.items[this.i]; };

var S = { profile: null, catalog: null, tab: 'live', cat: {}, query: '', zone: 'items', top: 0, lastId: null, page: null, loading: false };
var cats, grid, eps = null, epg = {}, epgBusy = {}, epgActive = 0, searchTimer;
var TABS = ['live', 'movies', 'series'], TAB_NAMES = { live: 'Ao vivo', movies: 'Filmes', series: 'Séries' };

/* ---------- senha dos grupos de adultos (cada TV guarda a sua) ---------- */
function isAdult(group) { return norm(group || '').indexOf('adultos') >= 0; }
function isLockedKey(key) { return !!key && key.indexOf('cat:') === 0 && isAdult(key.slice(4)); }
function open(list) { return list.filter(function (x) { return !isAdult(x.group); }); }
/* Teclado numérico na tela: setas e OK, ou os números do controle. */
function askPin(title, done) {
  var typed = '', keys = ['1', '2', '3', '4', '5', '6', '7', '8', '9', 'Apagar', '0', 'Cancelar'], actions = {};
  function paintDots() { $('modal').querySelector('.dots').textContent = [0, 1, 2, 3].map(function (n) { return n < typed.length ? '●' : '○'; }).join('  '); }
  function press(key) {
    if (key === 'Cancelar') return closeModal();
    if (key === 'Apagar') typed = typed.slice(0, -1); else typed += key;
    paintDots();
    if (typed.length === 4) { closeModal(); done(typed); }
  }
  keys.forEach(function (key, n) { actions['k' + n] = function () { press(key); }; });
  openModal('<h2>' + title + '</h2><div class="dots"></div><div class="pad">' + keys.map(function (key, n) { return btn('k' + n, key); }).join('') + '</div>', actions, { top: 200, keys: function (k) {
    var digit = k >= 48 && k <= 57 ? k - 48 : k >= 96 && k <= 105 ? k - 96 : -1;
    if (digit >= 0) { press(String(digit)); return true; }
    var step = k === KEY.LEFT ? -1 : k === KEY.RIGHT ? 1 : k === KEY.UP ? -3 : k === KEY.DOWN ? 3 : 0;
    if (!step) return false;
    modal.i = (modal.i + step + 12) % 12; paintModal(); return true;
  } });
  paintDots();
}
function createPin(done) {
  askPin('Crie uma senha de 4 números', function (first) {
    askPin('Repita a senha', function (second) {
      if (first !== second) return toast('As senhas não são iguais. Tente de novo.');
      Store.set('pin', first); toast('Senha salva nesta TV.'); done();
    });
  });
}
function withPin(title, done) {
  var pin = Store.get('pin', null);
  if (!pin) return createPin(done);
  askPin(title, function (typed) { if (typed === pin) done(); else toast('Senha incorreta.'); });
}
function unlock() {
  withPin('Digite a senha', function () { S.unlocked = true; renderItems(); if (grid.items.length) S.zone = 'items'; paint(); });
}
function changePin() {
  closeModal();
  if (Store.get('pin', null)) withPin('Digite a senha atual', function () { createPin(function () {}); });
  else createPin(function () {});
}

/* ---------- tela principal ---------- */
function continueItems(all) {
  if (S.tab === 'live') return [];
  var seen = {}, a = Progress.all();
  Object.keys(a).forEach(function (id) { if (Progress.resumable(a[id])) { var k = a[id].parent || id; seen[k] = Math.max(seen[k] || 0, a[id].at); } });
  return all.filter(function (x) { return seen[x.id]; }).sort(function (a, b) { return seen[b.id] - seen[a.id]; });
}
/* Dentro de "Continuar assistindo" (sem busca), segurar OK tira da lista em vez de favoritar. */
function inContinueList() { return !norm(S.query) && S.cat[S.tab] === 'continue'; }
function entries() {
  var data = S.catalog[S.tab], all = open(data.items), fav = Fav.ids(), count = {}, favN = 0, cont = continueItems(all).length, out = [];
  data.items.forEach(function (x) { count[x.group] = (count[x.group] || 0) + 1; });
  all.forEach(function (x) { if (fav[x.id]) favN++; });
  if (cont) out.push({ key: 'continue', label: '▶ Continuar assistindo', n: cont });
  out.push({ key: 'fav', label: '★ Favoritos', n: favN }, { key: 'all', label: 'Todos', n: all.length });
  var recent = S.tab === 'live' ? 0 : recentItems(all).length;
  if (recent) out.push({ key: 'recent', label: 'Adicionados recentemente', n: recent });
  data.cats.forEach(function (c) { if (count[c]) out.push({ key: 'cat:' + c, label: (isAdult(c) ? '🔒 ' : '') + c, n: count[c] }); });
  var key = S.cat[S.tab];
  if (!out.some(function (e) { return e.key === key; })) {
    key = S.tab === 'live' && favN ? 'fav' : cont ? 'continue' : favN ? 'fav' : (out[2] || out[1]).key;
    S.cat[S.tab] = key;
  }
  return out;
}
function render(keep) {
  if (!S.catalog) return;
  var list = entries(), i = 0;
  list.forEach(function (e, n) { if (e.key === S.cat[S.tab]) i = n; });
  cats.set(list, { h: 74, i: i, draw: function (e) { return { cls: 'cat' + (e.key === S.cat[S.tab] ? ' sel' : ''), html: '<b>' + e.n + '</b>' + esc(e.label) }; } });
  renderItems(keep);
}
function renderItems(keep) {
  var everything = S.catalog[S.tab].items, all = open(everything), key = S.cat[S.tab], fav = Fav.ids(), items, label, q = norm(S.query);
  var locked = !q && isLockedKey(key) && !S.unlocked;
  if (q) { items = all.filter(function (x) { if (x.n === undefined) x.n = norm(x.name); return x.n.indexOf(q) >= 0; }); label = 'Busca: "' + S.query.trim() + '"'; }
  else if (key === 'continue') { items = continueItems(all); label = 'Continuar assistindo'; }
  else if (key === 'fav') { items = all.filter(function (x) { return fav[x.id]; }); label = 'Favoritos'; }
  else if (key === 'all') { items = all; label = 'Todos'; }
  else if (key === 'recent') { items = recentItems(all); label = 'Adicionados recentemente'; }
  else { items = locked ? [] : everything.filter(function (x) { return x.group === key.slice(4); }); label = key.slice(4); }
  $('status').textContent = TAB_NAMES[S.tab] + ' • ' + label + ' • ' + (locked ? '🔒 protegido: aperte OK para digitar a senha' : items.length + ' itens');
  $('hint').textContent = inContinueList() ? 'Segure OK para tirar da lista' : 'Segure OK para favoritar';
  var stars = q || key !== 'fav';
  var posters = S.tab !== 'live';
  grid.set(items, { h: posters ? 440 : 100, cols: posters ? 5 : 1, i: keep ? grid.i : 0, draw: function (x) {
    var star = stars && Fav.has(x.id) ? '★ ' : '';
    var img = x.logo ? '<img src="' + esc(x.logo) + '" onerror="this.style.display=\'none\'">' : '';
    if (posters) return { cls: 'poster', html: img + '<div class="t">' + star + esc(x.name) + '</div>' };
    var line = '', bar = '', now = Date.now(), l = epg[x.id];
    if (l && now < l.until) {
      var cur = null, next = null;
      l.list.forEach(function (p) { if (p.start <= now && now < p.end) cur = p; else if (p.start > now && !next) next = p; });
      if (cur) { line = cur.title + (next ? '  •  A seguir: ' + next.title : ''); bar = '<div class="bar" style="width:' + Math.round((now - cur.start) / (cur.end - cur.start) * 600) + 'px"></div>'; }
    } else requestEpg(x);
    return { cls: 'ch', html: img + '<div class="t">' + star + esc(x.name) + '</div><div class="e">' + esc(line) + '</div>' + bar };
  } });
  paint();
}
/* Guia: só dos canais visíveis, um de cada vez (o servidor limita conexões). */
/* "now": pedido da faixa do canal que está tocando; os da lista esperam o vídeo fechar. */
function requestEpg(item, now) {
  if (S.profile.type !== 'xtream' || epgBusy[item.id] || (!now && (epgActive >= 2 || Player.active()))) return;
  epgBusy[item.id] = true; epgActive++;
  function end(list) {
    var now = Date.now(), until = now + 30 * 60000;
    list.forEach(function (p) { if (p.start <= now && now < p.end) until = p.end; });
    epg[item.id] = { list: list, until: until }; delete epgBusy[item.id]; epgActive--;
    if (Player.active()) { if ($('hud').style.display === 'block') drawHud(); }
    else if (S.tab === 'live') grid.render();
  }
  Xtream.json(S.profile, 'get_short_epg', '&stream_id=' + item.rid + '&limit=4', function (v) {
    end(((v && v.epg_listings) || []).map(function (e) {
      return { title: Xtream.epgText(e.title), start: Number(e.start_timestamp) * 1000, end: Number(e.stop_timestamp || e.end_timestamp) * 1000 };
    }).filter(function (p) { return p.start && p.end; }));
  }, function () { end([]); });
}
var TOP = ['tab:live', 'tab:movies', 'tab:series', 'search', 'menu'];
function paint() {
  Array.prototype.forEach.call(document.querySelectorAll('#top .btn'), function (b) {
    var f = b.getAttribute('data-f');
    var focus = S.zone === 'top' && TOP[S.top] === f;
    b.className = 'btn' + (f.indexOf('tab:') === 0 ? ' tab' : '') + (f === 'tab:' + S.tab ? ' on' : '') + (focus ? ' focus' : '');
  });
  cats.active = S.zone === 'cats'; grid.active = S.zone === 'items';
  cats.render(); grid.render();
}
function goToStart() {
  S.tab = 'live'; S.unlocked = false; S.cat = {}; S.query = ''; S.zone = 'items'; S.lastId = null; $('search').value = '';
  if (S.catalog) { render(); if (!grid.items.length) { S.zone = 'cats'; paint(); } }
}
function load() {
  S.catalog = null; epg = {}; Last.reset(); S.loading = true;
  cats.set([], { h: 74, draw: null }); grid.set([], { h: 100, draw: null });
  $('status').textContent = 'Carregando conteúdo…';
  S.zone = 'top'; S.top = 4; paint();
  var started = Date.now(), p = S.profile;
  function ok(c) {
    S.loading = false; S.catalog = c;
    Log.add('CATALOGO', 'pronto em ' + Math.round((Date.now() - started) / 1000) + 's: ao vivo ' + c.live.items.length + ', filmes ' + c.movies.items.length + ', séries ' + c.series.items.length);
    goToStart();
    showNewsIfUpdated();
  }
  function fail(m) { S.loading = false; Log.add('CATALOGO', 'falha ao carregar: ' + m); $('status').textContent = m + ' (abra ⚙ para conferir a fonte)'; }
  if (p.type === 'xtream') Xtream.catalog(p, ok, fail); else httpText(p.m3u, function (t) { ok(M3U.parse(t)); }, fail);
}

/* ---------- sincronização ---------- */
function refreshAfterSync(changed) {
  if (!changed || !S.catalog || Player.active() || modal) return;
  if (S.page) return paintPage();
  var none = !grid.items.length && S.zone !== 'top';
  if (none) S.cat = {};
  render(true);
  if (grid.items.length && S.zone === 'cats' && none) { S.zone = 'items'; paint(); }
}
function syncNow() { Sync.onChange = refreshAfterSync; Sync.run(refreshAfterSync); }
function openSync() {
  openModal('<h2>Código da casa (o mesmo em todos os aparelhos)</h2><label>O mesmo código das regras do banco</label><input id="code" type="text" autocapitalize="off" autocorrect="off" value="' + esc(Sync.code()) + '">' +
    btn('save', 'Salvar e sincronizar') + btn('cancel', 'Cancelar'), {
      save: function () {
        var c = $('modal').querySelector('#code').value.trim();
        if (!Sync.validCode(c)) return toast('O código não pode ter . $ # [ ] nem /');
        Store.set('synccode', c); closeModal();
        Sync.run(function (changed, error) { toast(error ? 'Não consegui sincronizar: ' + error : 'Sincronizado com os outros aparelhos.'); refreshAfterSync(changed); });
      },
      cancel: closeModal
    });
}

/* ---------- janelas (menu, configuração, ajustes, log) ---------- */
var modal = null;
function openModal(html, actions, opt) {
  opt = opt || {};
  $('modal').innerHTML = '<div class="box" style="top:' + (opt.top || 80) + 'px">' + html + '</div>';
  $('modal').className = opt.cls || '';
  $('modal').style.display = 'block';
  modal = { actions: actions, i: opt.i || 0, onBack: opt.onBack, keys: opt.keys };
  paintModal();
}
function focusables() { return $('modal').querySelectorAll('[data-a],input'); }
function paintModal() {
  Array.prototype.forEach.call(focusables(), function (el, n) {
    el.className = 'btn' + (n === modal.i ? ' focus' : '');
    if (el.tagName === 'INPUT' && n !== modal.i) el.blur();
  });
}
function closeModal() { $('modal').style.display = 'none'; $('modal').innerHTML = ''; modal = null; }
function btn(a, t) { return '<div data-a="' + a + '">' + esc(t) + '</div>'; }
function modalKey(k) {
  var list = focusables(), el = list[modal.i];
  if (modal.keys && modal.keys(k)) return;
  if (k === KEY.UP) { modal.i = (modal.i + list.length - 1) % list.length; paintModal(); }
  else if (k === KEY.DOWN) { modal.i = (modal.i + 1) % list.length; paintModal(); }
  else if (k === KEY.OK) {
    if (el.tagName === 'INPUT') el.focus(); else modal.actions[el.getAttribute('data-a')](modal.i);
  } else if (k === KEY.BACK) { var b = modal.onBack; if (b) b(); else closeModal(); }
}
function openSetup() {
  var p = S.profile || { type: 'xtream', server: 'http://livebr.in', username: '', password: '', m3u: '' };
  var type = p.type, val = { server: p.server || 'http://livebr.in', username: p.username || '', password: p.password || '', m3u: p.m3u || '' };
  function read() { Array.prototype.forEach.call($('modal').querySelectorAll('input'), function (i) { val[i.id] = i.value.trim(); }); }
  function show(focus) {
    function inp(id, label, t) { return '<label>' + label + '</label><input id="' + id + '" type="' + (t || 'text') + '" value="' + esc(val[id]) + '">'; }
    openModal('<h2>Configurar fonte</h2>' + btn('type', 'Tipo: ' + (type === 'xtream' ? 'Xtream Codes' : 'Lista M3U/M3U8')) +
      (type === 'xtream' ? inp('server', 'Servidor') + inp('username', 'Usuário') + inp('password', 'Senha', 'password') : inp('m3u', 'Link completo da lista')) +
      btn('save', 'Salvar e abrir') + btn('cancel', 'Cancelar'), {
        type: function () { read(); type = type === 'xtream' ? 'm3u' : 'xtream'; show(0); },
        save: function () {
          read();
          if (type === 'xtream' ? !(val.server && val.username && val.password) : !val.m3u) return toast('Preencha todos os campos.');
          S.profile = { type: type, server: val.server, username: val.username, password: val.password, m3u: val.m3u };
          Store.set('profile', S.profile); closeModal(); load();
        },
        cancel: function () { if (S.profile) closeModal(); else exit(); }
      }, { i: focus, onBack: function () { if (S.profile) closeModal(); else exit(); } });
  }
  show(1);
}
function showNews(title, text) {
  openModal('<h2>' + esc(title) + '</h2><pre>' + esc(text) + '</pre>' + btn('ok', 'Fechar (▲ ▼ rolam o texto)'), { ok: closeModal }, { keys: function (k) {
    if (k !== KEY.UP && k !== KEY.DOWN) return false;
    $('modal').querySelector('pre').scrollTop += k === KEY.DOWN ? 300 : -300;
    return true;
  } });
}
function versionNumber(v) { var p = v.split('.'); return p[0] * 1000000 + p[1] * 1000 + (+p[2]); }
/* Seções das novidades mais novas do que a última versão vista. */
function unseenNews(text, seen) {
  return text.split('\n\n').filter(function (block) {
    var m = block.match(/^Versão (\d+\.\d+\.\d+)/);
    return m && versionNumber(m[1]) > versionNumber(seen);
  }).join('\n\n');
}
/* Uma vez depois de atualizar. Quem já usava antes deste registro tinha a 1.2.0. */
function showNewsIfUpdated() {
  if (modal || Player.active()) return;
  var seen = Store.get('newsseen', Store.get('profile', null) ? '1.2.0' : VERSION);
  Store.set('newsseen', VERSION);
  var text = unseenNews(NEWS, seen);
  if (text) showNews('O que há de novo', text);
}
function checkUpdate() {
  toast('Procurando atualização...');
  httpText(window.REMOTE_URL + 'version.json?t=' + Date.now(), function (raw) {
    var v = '';
    try { v = JSON.parse(raw).version; } catch (e) {}
    if (!v) return toast('Não consegui conferir a versão.');
    if (v === VERSION) return toast('Você já está na versão mais nova (' + VERSION + ').');
    location.reload();
  }, function () { toast('Não consegui conferir. Veja a internet da TV.'); });
}
function openMenu() {
  var h = '<h2>Meu Player TV ' + VERSION + '</h2>' + btn('screen', 'Ajustes de tela e legenda') + btn('log', 'Ver log de diagnóstico') +
    btn('source', 'Configurar fonte') + btn('sync', Sync.code() ? 'Sincronização ligada (código da casa)' : 'Sincronizar favoritos entre aparelhos') + btn('pin', 'Senha dos canais adultos') + btn('news', 'Novidades das versões') + btn('reload', 'Recarregar a lista') + btn('update', 'Procurar atualização');
  var canRestore = S.catalog && !Store.get('geraldo', false);
  if (canRestore) h += btn('restore', 'Restaurar favoritos do Geraldo (25 canais)');
  h += '<div id="expiry"></div>';
  openModal(h, {
    screen: function () { openScreenSettings(); }, log: openLog, source: openSetup, sync: openSync, pin: changePin,
    news: function () { showNews('Novidades das versões', NEWS); },
    reload: function () { closeModal(); load(); },
    update: function () { closeModal(); checkUpdate(); },
    restore: function () {
      var by = {}, ids = [], miss = [];
      function key(s) { return norm(s).replace(/\s+/g, ' '); }
      S.catalog.live.items.forEach(function (x) { if (!by[key(x.name)]) by[key(x.name)] = x.id; });
      GERALDO.forEach(function (n) { if (by[key(n)]) ids.push(by[key(n)]); else miss.push(n); });
      Fav.addAll(ids); Store.set('geraldo', true); closeModal(); goToStart(); syncNow();
      toast(ids.length + ' de ' + GERALDO.length + ' canais nos favoritos.' + (miss.length ? ' Não achei: ' + miss.join(', ') : ''));
    }
  });
  showExpiry();
}
/* Vencimento da assinatura, no fim do menu. */
function showExpiry() {
  if (!S.profile || S.profile.type !== 'xtream') return;
  Xtream.json(S.profile, '', '', function (v) {
    var seconds = v && v.user_info && Number(v.user_info.exp_date), box = $('modal').querySelector('#expiry');
    if (!seconds || !box) return;
    var e = Info.expiry(seconds, Date.now());
    box.textContent = '📅 ' + e.text; box.className = e.soon ? 'soon' : ''; box.style.display = 'block';
  }, function () {});
}
function openLog() {
  var lines = Store.get('log', []), start = 0;
  function show() { openModal('<h2>Log de diagnóstico</h2><pre>' + esc(lines.slice(start, start + 14).join('\n') || 'Sem registros.') + '</pre>' + btn('ok', 'Fechar (◀ ▶ mudam de página)') + btn('clear', 'Limpar log'), {
    ok: closeModal, clear: function () { Store.set('log', []); closeModal(); }
  }, { keys: function (k) {
    if (k === KEY.RIGHT && start + 14 < lines.length) { start += 14; show(); return true; }
    if (k === KEY.LEFT && start > 0) { start -= 14; show(); return true; }
  } }); }
  show();
}
function openScreenSettings(focus) {
  var s = Screen.get();
  function nextAspect(d) { return Player.active() ? Player.nextAspect(s.aspect, d) : (s.aspect + 6 + d) % 6; }
  function apply(k, v, i) {
    Screen.set(k, v); applyMargin(); if (Player.active()) Player.layout();
    openScreenSettings(i);
  }
  openModal('<h2>Tela e legenda (◀ ▶ mudam o valor)</h2>' + btn('margin', 'Margem de segurança: ' + s.margin + '%') + btn('aspect', 'Proporção: ' + ASPECTS[s.aspect]) +
    btn('size', 'Tamanho da imagem: ' + s.size + '%') + btn('sub', 'Legenda: ' + SUBS[s.sub][0]) + btn('subSize', 'Tamanho da legenda: ' + SUB_SIZES[s.subSize][0]) +
    btn('reset', 'Restaurar o padrão') + btn('ok', 'Fechar'), {
      margin: function (i) { apply('margin', (s.margin + 1) % 11, i); }, aspect: function (i) { apply('aspect', nextAspect(1), i); },
      size: function (i) { apply('size', s.size >= 100 ? 50 : s.size + 5, i); }, sub: function (i) { apply('sub', (s.sub + 1) % 6, i); },
      subSize: function (i) { apply('subSize', (s.subSize + 1) % 4, i); },
      reset: function (i) { Screen.reset(); apply('margin', 4, i); }, ok: closeModal
    }, { i: focus || 0, cls: Player.active() ? 'side' : '', top: Player.active() ? 60 : 0, keys: function (k) {
      if (k !== KEY.LEFT && k !== KEY.RIGHT) return false;
      var d = k === KEY.RIGHT ? 1 : -1, i = modal.i;
      var name = focusables()[i].getAttribute('data-a');
      if (name === 'margin') apply(name, Math.max(0, Math.min(10, s.margin + d)), i);
      else if (name === 'size') apply(name, Math.max(50, Math.min(100, s.size + 5 * d)), i);
      else if (name === 'aspect') apply(name, nextAspect(d), i);
      else if (name === 'sub') apply(name, (s.sub + 6 + d) % 6, i);
      else if (name === 'subSize') apply(name, Math.max(0, Math.min(3, s.subSize + d)), i);
      return true;
    } });
}
/* Margem de segurança: encolhe um pouco os menus, sem cortar as bordas. */
function applyMargin() {
  var k = 1 - Screen.get().margin / 100 * 2;
  ['app', 'page', 'hud'].forEach(function (id) { if (id !== 'hud') { $(id).style.transform = $(id).style.webkitTransform = 'scale(' + k + ')'; } });
  $('hud').style.paddingLeft = $('hud').style.paddingRight = (1920 * Screen.get().margin / 100 + 40) + 'px';
  /* embaixo vale metade da margem, para a faixa ficar baixa */
  $('hud').style.paddingBottom = (1080 * Screen.get().margin / 200 + 8) + 'px';
}

/* ---------- relógio e busca na barra de cima ---------- */
function layoutTop() {
  /* com a tela inicial escondida (ficha aberta) as medidas vêm zeradas e a busca cobriria a data e a ⚙ */
  if (!$('clock').offsetWidth) return;
  var typing = document.activeElement === $('search');
  $('clock').style.visibility = typing ? 'hidden' : 'visible';
  var left = typing ? 554 : 554 + $('clock').offsetWidth + 56;
  $('search').style.left = left + 'px';
  /* 1840 é a largura da barra; o que sobra à direita é da engrenagem */
  $('search').style.width = (1840 - left - document.querySelector('#top .btn:last-child').offsetWidth - 12) + 'px';
}
function tickClock() {
  if (Player.active()) return;
  var text = Info.clock(Date.now());
  if ($('clock').textContent === text) return;
  $('clock').textContent = text; layoutTop();
}
/* Programação dentro da faixa do canal ao vivo. */
function epgHtml() {
  var c = live.list[live.i], now = Date.now(), l = epg[c.id], cur = null, next = null;
  if (S.profile.type !== 'xtream') return '';
  if (!l || now >= l.until) { requestEpg(c, true); if (!l) return '<strong>Carregando programação…</strong>'; }
  l.list.forEach(function (p) { if (p.start <= now && now < p.end) cur = p; else if (p.start > now && !next) next = p; });
  if (!cur && !next) return '<strong>Programação não informada</strong>';
  var h = cur ? '<div><small>' + Info.remaining(cur.end - now) + '</small><em>AGORA • ' + Info.hour(cur.start) + ' – ' + Info.hour(cur.end) + '</em><strong>' + esc(cur.title) + '</strong></div>' +
    '<div class="line"><i style="width:' + Math.round((now - cur.start) / (cur.end - cur.start) * 100) + '%"></i></div>' : '<div><strong>Programação atual não informada</strong></div>';
  return h + (next ? '<div><em>A SEGUIR • ' + Info.hour(next.start) + '</em>' + esc(next.title) + '</div>' : '');
}
/* Ocupa o espaço livre à direita dos botões, sem aumentar a altura da faixa. */
function drawEpg() {
  var html = epgHtml(), buttons = $('hud').querySelectorAll('.btn');
  if (!html) return;
  var box = document.createElement('div'), last = buttons[buttons.length - 1];
  box.className = 'epg'; box.innerHTML = html;
  box.style.left = (last.offsetLeft + last.offsetWidth + 40) + 'px';
  box.style.right = $('hud').style.paddingRight;
  $('hud').appendChild(box);
}

/* ---------- ficha de filme e de série ---------- */
function openPage(item) {
  var series = item.kind === 'series';
  var page = S.page = { item: item, i: 0, zone: 'buttons', series: series };
  var el = $('page'); el.className = series ? 'series' : ''; el.style.display = 'block'; $('app').style.display = 'none';
  el.innerHTML = (item.logo ? '<img class="cover" src="' + esc(item.logo) + '">' : '') +
    '<div class="info"><h1>' + esc(item.name) + '</h1><div class="meta">' + esc(item.group) + '</div><div class="plot">Carregando…</div><div class="credits"></div><div id="pbtns"></div></div>' +
    (series ? '<div id="seasons"></div><div id="episodes" class="list"></div>' : '');
  eps = series ? new VList($('episodes')) : null;
  paintPage();
  function fill(d, noPlot) {
    if (S.page !== page) return;
    var meta = [d.year, d.genre, series ? '' : d.duration, d.rating ? 'Nota ' + d.rating : ''].filter(Boolean).join('  •  ');
    if (meta) el.querySelector('.meta').textContent = meta;
    el.querySelector('.plot').textContent = d.plot || noPlot;
    el.querySelector('.credits').textContent = [d.director ? 'Direção: ' + d.director : '', d.cast ? 'Elenco: ' + d.cast : ''].filter(Boolean).join('\n');
    var img = el.querySelector('img.cover'); if (img && d.cover) img.src = d.cover;
  }
  if (series) {
    Xtream.json(S.profile, 'get_series_info', '&series_id=' + item.rid, function (v) {
      if (S.page !== page) return;
      fill(Xtream.details(v.info), 'O servidor não enviou sinopse para esta série.');
      var list = Xtream.episodes(S.profile, v);
      if (!list.length) toast('O servidor não forneceu episódios para esta série.');
      if (list.length) { setSeasons(page, list); page.zone = 'eps'; paintPage(); }
    }, function (m) { if (S.page === page) el.querySelector('.plot').textContent = m; });
  } else if (S.profile.type === 'xtream') {
    Xtream.json(S.profile, 'get_vod_info', '&vod_id=' + item.rid, function (v) { fill(Xtream.details(v && v.info), 'O servidor não enviou sinopse para este título.'); },
      function () { fill({}, 'Não consegui buscar a ficha.'); });
  } else fill({}, '');
}
/* Um botão por temporada; a lista mostra só os episódios da escolhida. */
function setSeasons(page, list) {
  page.all = list; page.seasons = []; page.s = 0;
  list.forEach(function (x) { if (page.seasons.indexOf(x.season) < 0) page.seasons.push(x.season); });
  seedWatched(page, list);
  /* Abre no episódio mexido por último (se já foi assistido, no seguinte); sem nenhum, depois do último assistido. */
  var saved = Progress.all(), last = Store.get('lastep', {})[page.item.id], found = -1, best = 0, seenUpTo = -1;
  list.forEach(function (x, n) {
    var at = Math.max(saved[x.id] ? saved[x.id].at : 0, last && last.id === x.id ? last.at : 0);
    if (at > best) { best = at; found = n; }
    if (Seen.has(x.id)) seenUpTo = n;
  });
  var index = found < 0 ? seenUpTo + 1 : Seen.has(list[found].id) ? found + 1 : found;
  var start = list[Math.min(index, list.length - 1)];
  $('episodes').className = 'list' + (page.seasons.length > 1 ? ' seasoned' : '');
  showSeason(page.seasons.indexOf(start.season), start);
}
/* Pedido do Geraldo: em Emily em Paris, temporadas 1 a 5 e o primeiro episódio da 6 já começam assistidos. */
function seedWatched(page, list) {
  if (!Sync.code() || norm(page.item.name).indexOf('emily em paris') !== 0) return;
  var marked = list.filter(function (x) { return (x.season >= 1 && x.season <= 5) || (x.season === 6 && x.num === 1); });
  if (!Seen.seed(marked.map(function (x) { return x.id; }))) return;
  marked.forEach(function (x) { if (x.season === 6) Progress.clear(x.id); });
  syncNow();
}
function watchOf(x) {
  var p = Progress.get(x.id);
  if (Progress.resumable(p) && p.dur > 0) return { pct: p.pos * 100 / p.dur, label: 'Faltam ' + Math.max(1, Math.ceil((p.dur - p.pos) / 60000)) + ' min' };
  return Seen.has(x.id) ? { pct: 100, label: '✓ Assistido' } : null;
}
/* Segurar OK no botão da temporada: marca toda como assistida ou desmarca. */
function toggleSeason() {
  var p = S.page, season = p.seasons[p.s];
  var ids = p.all.filter(function (x) { return x.season === season; }).map(function (x) { return x.id; });
  var mark = !ids.every(Seen.has);
  Seen.set(ids, mark);
  if (mark) ids.forEach(Progress.clear);
  toast((season ? 'Temporada ' + season : 'Especiais') + (mark ? ': marcada como assistida' : ': marca removida'));
  paintPage();
  syncNow();
}
function showSeason(n, start) {
  var page = S.page, season = page.seasons[n];
  var list = page.all.filter(function (x) { return x.season === season; });
  page.s = n;
  eps.set(list, { h: 100, i: start ? list.indexOf(start) : 0, draw: function (x) {
    var img = x.logo ? '<img src="' + esc(x.logo) + '" onerror="this.style.display=\'none\'">' : '';
    var w = watchOf(x);
    return { cls: 'ch', html: img + '<div class="t">' + (Fav.has(x.id) ? '★ ' : '') + esc(x.name) + '</div><div class="e">' + esc(x.group) + (w ? '  •  ' + w.label : '') + '</div>' +
      (w ? '<div class="seen"><i style="width:' + w.pct + '%"></i></div>' : '') };
  } });
}
function paintSeasons() {
  var p = S.page, box = $('seasons');
  if (!box || !p.seasons || p.seasons.length < 2) return;
  var first = Math.max(0, Math.min(p.s - 3, p.seasons.length - 6));
  box.innerHTML = (first > 0 ? '<span>‹</span>' : '') + p.seasons.slice(first, first + 6).map(function (number, k) {
    var n = first + k;
    var all = p.all.filter(function (x) { return x.season === number; });
    var share = all.filter(function (x) { return Seen.has(x.id); }).length / all.length;
    return '<div class="btn' + (n === p.s ? ' on' + (p.zone === 'seasons' ? ' focus' : '') : '') + '">' + (number ? 'Temp. ' + number : 'Especiais') + '<span class="mark"><i style="width:' + share * 100 + '%"></i></span></div>';
  }).join('') + (first + 6 < p.seasons.length ? '<span>›</span>' : '');
}
function pageButtons() {
  var fav = Fav.has(S.page.item.id), list = [];
  if (!S.page.series) list.push(['play', 'Assistir']);
  list.push(['fav', fav ? '★ Tirar dos favoritos' : '☆ Favoritar']);
  return list;
}
function paintPage() {
  var p = S.page;
  $('pbtns').innerHTML = pageButtons().map(function (b, n) { return '<div class="btn' + (p.zone === 'buttons' && n === p.i ? ' focus' : '') + '">' + esc(b[1]) + '</div>'; }).join('');
  if (eps && eps.draw) { eps.active = p.zone === 'eps'; eps.render(); }
  paintSeasons();
}
function closePage() { S.page = null; eps = null; $('page').style.display = 'none'; $('app').style.display = ''; layoutTop(); render(true); }
function pageKey(k) {
  var p = S.page, b = pageButtons();
  if (k === KEY.BACK) return closePage();
  if (p.zone === 'seasons') {
    if (k === KEY.LEFT) { if (p.s > 0) showSeason(p.s - 1); else p.zone = 'buttons'; }
    else if (k === KEY.RIGHT && p.s < p.seasons.length - 1) showSeason(p.s + 1);
    else if (k === KEY.DOWN) p.zone = 'eps';
  } else if (p.zone === 'eps') {
    if (k === KEY.LEFT) p.zone = 'buttons';
    else if (k === KEY.UP && eps.i > 0) eps.i--;
    else if (k === KEY.UP && p.seasons.length > 1) p.zone = 'seasons';
    else if (k === KEY.DOWN && eps.i < eps.items.length - 1) eps.i++;
  } else {
    if (k === KEY.LEFT && p.i > 0) p.i--;
    else if (k === KEY.RIGHT) { if (p.i < b.length - 1) p.i++; else if (eps && eps.items.length) p.zone = 'eps'; }
  }
  paintPage();
}

/* ---------- reprodução ---------- */
var live = null, hudTimer, zapTimer, bannerTimer, hudI = 0;
function play(item, parent) {
  S.lastId = item.id;
  function go(startAt) {
    Log.add('ABRIR', item.kind + ' ' + (item.rid || ''));
    var isLive = item.kind === 'live';
    live = isLive ? { list: grid.items.filter(function (x) { return x.kind === 'live'; }) } : null;
    if (isLive) { live.i = live.list.indexOf(item); watching(item, live.list); }
    Player.start({
      url: item.url, live: isLive, id: isLive ? null : item.id, parent: parent, startAt: startAt,
      onTick: function () { if ($('hud').style.display === 'block') drawHud(); },
      onEnd: function () { Progress.clear(item.id); Seen.finished(item.id); stopPlayback(true); },
      onError: function () { toast('Não foi possível reproduzir este item.'); }
    });
    if (isLive) banner(item);
  }
  var saved = item.kind === 'live' ? null : Progress.get(item.id);
  if (!Progress.resumable(saved)) return go(0);
  openModal('<h2>Você parou em ' + Progress.format(saved.pos) + '</h2>' + btn('cont', 'Continuar de ' + Progress.format(saved.pos)) + btn('zero', 'Começar do início'), {
    cont: function () { closeModal(); go(saved.pos); },
    zero: function () { closeModal(); Progress.clear(item.id); go(0); }
  }, { top: 340 });
}
function banner(c) {
  $('banner').textContent = (live.i + 1) + '/' + live.list.length + '  ' + c.name + '\n▲ ◀ canal anterior   ▼ ▶ próximo canal';
  $('banner').style.display = 'block'; clearTimeout(bannerTimer);
  bannerTimer = setTimeout(function () { $('banner').style.display = 'none'; }, 4000);
}
/* Mostra o nome na hora e só troca o vídeo quando o usuário para de apertar. */
function zap(step) {
  if (!live || !live.list.length) return;
  live.i = (live.i + step + live.list.length) % live.list.length;
  var c = live.list[live.i];
  S.lastId = c.id; hideHud(); banner(c);
  clearTimeout(zapTimer);
  var list = live.list;
  zapTimer = setTimeout(function () { if (Player.active() && Player.url() !== c.url) { watching(c, list); Player.tune(c.url); } }, 600);
}
function watching(channel, list) { Last.watching(channel, list, Date.now(), !channel || !isAdult(channel.group)); }
function previousChannel() { return live ? Last.previous(live.list[live.i].id) : null; }
/* Botão "⇄": volta ao último canal; as setas passam a seguir a lista dele. */
function goLast() {
  var p = previousChannel();
  if (!p) return;
  clearTimeout(zapTimer);
  live = { list: p.list, i: p.list.indexOf(p.channel) };
  S.lastId = p.channel.id; hideHud(); banner(p.channel);
  watching(p.channel, p.list); Player.tune(p.channel.url);
}
function hudButtons() {
  var p = previousChannel(), pause = Player.paused() ? '▶ Continuar' : p ? '❚❚ Pausa' : '❚❚ Pausar';
  var list = live ? [['pause', pause]] : [['rw', '◀◀ 10s'], ['pause', pause], ['ff', '10s ▶▶']];
  if (p) list.unshift(['last', '⇄ ' + esc(p.channel.name)]);
  list.push(['gear', p ? '⚙ Tela' : '⚙ Tela e legenda']);
  if (!live) list.push(['aspect', '▭ ' + ASPECTS_SHORT[Screen.get().aspect]]);
  if (Player.audios().length > 1) list.push(['audio', 'Idioma do áudio']);
  return list;
}
function drawHud() {
  var d = Player.duration(), p = Player.position();
  $('hud').innerHTML = (live ? '' : '<div class="time">' + Progress.format(p) + ' / ' + Progress.format(d) + '</div><div class="track"><i style="width:' + (d ? p / d * 100 : 0) + '%"></i></div>') +
    hudButtons().map(function (b, n) { return '<div class="btn' + (b[0] === 'last' ? ' last' : previousChannel() ? ' small' : '') + (n === hudI ? ' focus' : '') + '">' + b[1] + '</div>'; }).join('');
  if (live) drawEpg();
}
function showHud() {
  $('hud').style.display = 'block'; drawHud(); clearTimeout(hudTimer);
  hudTimer = setTimeout(function () { if (!Player.paused()) hideHud(); }, 5000);
}
function hideHud() { $('hud').style.display = 'none'; }
function stopPlayback(ended) {
  clearTimeout(zapTimer); hideHud(); $('banner').style.display = 'none';
  watching(null);
  Player.stop();
  syncNow();
  tickClock();
  if (S.page) paintPage();
  else {
    render(true);
    grid.items.forEach(function (x, n) { if (x.id === S.lastId) grid.i = n; });
    paint();
  }
}
function playerKey(k) {
  var shown = $('hud').style.display === 'block';
  if (k === KEY.BACK || k === KEY.STOP) { if (shown && k === KEY.BACK) return hideHud(); return stopPlayback(); }
  if (k === KEY.PLAYPAUSE || k === KEY.PLAY || k === KEY.PAUSE) { if (!(k === KEY.PLAY && !Player.paused()) && !(k === KEY.PAUSE && Player.paused())) Player.toggle(); return showHud(); }
  if (live && (k === KEY.CHUP || k === KEY.CHDOWN)) return zap(k === KEY.CHUP ? -1 : 1);
  if (k === KEY.INFO) return openScreenSettings();
  if (k === KEY.RW || k === KEY.FF) { Player.seek(k === KEY.RW ? -10000 : 10000); return showHud(); }
  if (!shown) {
    if (live && (k === KEY.UP || k === KEY.LEFT)) return zap(-1);
    if (live && (k === KEY.DOWN || k === KEY.RIGHT)) return zap(1);
    if (!live && (k === KEY.LEFT || k === KEY.RIGHT)) { Player.seek(k === KEY.LEFT ? -10000 : 10000); return showHud(); }
    hudI = live ? 0 : 1; return showHud();
  }
  var b = hudButtons();
  if (k === KEY.LEFT) hudI = (hudI + b.length - 1) % b.length;
  if (k === KEY.RIGHT) hudI = (hudI + 1) % b.length;
  if (k === KEY.OK) {
    var a = b[Math.min(hudI, b.length - 1)][0];
    if (a === 'last') return goLast();
    if (a === 'pause') Player.toggle();
    if (a === 'rw') Player.seek(-10000);
    if (a === 'ff') Player.seek(10000);
    if (a === 'gear') { hideHud(); return openScreenSettings(); }
    if (a === 'aspect') { Screen.set('aspect', Player.nextAspect(Screen.get().aspect, 1)); Player.layout(); }
    if (a === 'audio') {
      var actions = {}, html = '<h2>Idioma do áudio</h2>';
      Player.audios().forEach(function (t, n) { html += btn('a' + n, t.label); actions['a' + n] = function () { Player.setAudio(t.index); closeModal(); }; });
      hideHud(); return openModal(html, actions, { top: 300 });
    }
  }
  showHud();
}

/* ---------- controle remoto ---------- */
function activate() {
  if (S.zone === 'top') {
    var f = TOP[S.top];
    if (f === 'menu') return openMenu();
    if (f === 'search') return $('search').focus();
    S.tab = f.slice(4); S.unlocked = false; S.query = ''; $('search').value = ''; return render();
  }
  if (S.zone === 'cats') {
    if (isLockedKey(S.cat[S.tab]) && !S.unlocked) return unlock();
    S.zone = 'items'; if (!grid.items.length) S.zone = 'cats'; return paint();
  }
  var item = grid.current();
  if (!item) return;
  S.lastId = item.id;
  if (item.kind === 'live' || (item.kind === 'episode' && S.profile.type === 'm3u')) play(item); else openPage(item);
}
function longOk() {
  if (S.page && S.page.zone === 'seasons') return toggleSeason();
  var item = S.page ? (S.page.zone === 'eps' ? eps.current() : null) : (S.zone === 'items' ? grid.current() : null);
  if (!item) return;
  if (!S.page && inContinueList()) { Progress.remove(item.id); toast('Removido de Continuar assistindo'); }
  else toast(Fav.toggle(item.id) ? 'Adicionado aos favoritos' : 'Removido dos favoritos');
  if (S.page) paintPage(); else render(true);
  syncNow();
}
function shortOk() {
  if (!S.page) return activate();
  if (S.page.zone === 'seasons') { S.page.zone = 'eps'; return paintPage(); }
  if (S.page.zone === 'eps') {
    var last = Store.get('lastep', {});
    last[S.page.item.id] = { id: eps.current().id, at: Date.now() };
    Store.set('lastep', last);
    return play(eps.current(), S.page.item.id);
  }
  var a = pageButtons()[S.page.i][0];
  if (a === 'play') play(S.page.item); else { Fav.toggle(S.page.item.id); paintPage(); syncNow(); }
}
function setCategory() {
  var e = cats.current(); S.cat[S.tab] = e.key; if (!isLockedKey(e.key)) S.unlocked = false; S.query = ''; $('search').value = '';
  renderItems(); paint();
}
function mainKey(k, repeat) {
  if (k === KEY.BACK) {
    if (S.zone !== 'top') { S.zone = 'top'; S.top = TABS.indexOf(S.tab); return paint(); }
    return openModal('<h2>Sair do Meu Player TV?</h2>' + btn('no', 'Ficar') + btn('yes', 'Sair'), { no: closeModal, yes: exit }, { top: 340 });
  }
  if (S.zone === 'top') {
    if (k === KEY.LEFT && S.top > 0) S.top--;
    if (k === KEY.RIGHT && S.top < TOP.length - 1) S.top++;
    if (k === KEY.DOWN && S.catalog) S.zone = grid.items.length ? 'items' : 'cats';
  } else if (S.zone === 'cats') {
    if (k === KEY.UP) { if (cats.i > 0) { cats.i--; setCategory(); } else S.zone = 'top'; }
    if (k === KEY.DOWN && cats.i < cats.items.length - 1) { cats.i++; setCategory(); }
    if (k === KEY.RIGHT && isLockedKey(S.cat[S.tab]) && !S.unlocked) return unlock();
    if (k === KEY.RIGHT && grid.items.length) S.zone = 'items';
  } else {
    var c = grid.cols, n = grid.items.length, lastRow = Math.floor((n - 1) / c) * c;
    if (k === KEY.LEFT) { if (grid.i % c === 0) S.zone = 'cats'; else grid.i--; }
    if (k === KEY.RIGHT && grid.i % c < c - 1 && grid.i < n - 1) grid.i++;
    if (k === KEY.UP) { if (grid.i >= c) grid.i -= c; else S.zone = 'top'; }
    /* ▼ no último volta para o primeiro; segurando o botão, para no último */
    if (k === KEY.DOWN) { if (grid.i >= lastRow) { if (!repeat) grid.i = 0; } else grid.i = Math.min(n - 1, grid.i + c); }
    if (k === KEY.CHUP) grid.i = Math.max(0, grid.i - 8 * c);
    if (k === KEY.CHDOWN) grid.i = Math.min(n - 1, grid.i + 8 * c);
  }
  paint();
}
function exit() { try { tizen.application.getCurrentApplication().exit(); } catch (e) { closeModal(); } }

var okTimer = null, okHeld = false;
document.addEventListener('keydown', function (ev) {
  var k = ev.keyCode === KEY.ESC ? KEY.BACK : ev.keyCode, a = document.activeElement;
  if (a && a.tagName === 'INPUT') {
    /* teclado da TV aberto: só tratamos concluir, cancelar e sair do campo */
    if (k === KEY.IME_DONE || k === KEY.IME_CANCEL || k === KEY.OK || k === KEY.BACK || (modal && (k === KEY.UP || k === KEY.DOWN))) {
      ev.preventDefault(); a.blur();
      if (a.id === 'search') { clearTimeout(searchTimer); S.query = a.value; if (S.catalog) { renderItems(); if (grid.items.length) S.zone = 'items'; paint(); } }
      else if (k === KEY.UP || k === KEY.DOWN) modalKey(k);
      else if (k === KEY.IME_DONE || k === KEY.OK) modalKey(KEY.DOWN);
    }
    return;
  }
  ev.preventDefault();
  if (modal) return modalKey(k);
  if (Player.active()) { if (k === KEY.OK && ev.repeat) return; return playerKey(k); }
  if (k === KEY.OK) {
    /* OK curto abre; segurar favorita */
    if (ev.repeat || okTimer || okHeld) return;
    okTimer = setTimeout(function () { okTimer = null; okHeld = true; longOk(); }, 700);
    return;
  }
  if (S.page) pageKey(k); else mainKey(k, ev.repeat);
});
document.addEventListener('keyup', function (ev) {
  if (ev.keyCode !== KEY.OK) return;
  okHeld = false;
  if (okTimer) { clearTimeout(okTimer); okTimer = null; shortOk(); }
});
document.addEventListener('visibilitychange', function () {
  if (document.hidden) { if (Player.active()) stopPlayback(); }
  else { if (modal) closeModal(); if (S.page) closePage(); goToStart(); syncNow(); }
});

window.startApp = function () {
  Player.init();
  cats = new VList($('cats')); grid = new VList($('items'));
  cats.draw = grid.draw = function () { return { cls: '', html: '' }; };
  try { ['MediaPlayPause', 'MediaPlay', 'MediaPause', 'MediaStop', 'MediaRewind', 'MediaFastForward', 'ChannelUp', 'ChannelDown', 'Info'].forEach(function (n) { tizen.tvinputdevice.registerKey(n); }); } catch (e) {}
  $('search').addEventListener('input', function () {
    clearTimeout(searchTimer);
    searchTimer = setTimeout(function () { S.query = $('search').value; if (S.catalog) renderItems(); }, 350);
  });
  $('search').addEventListener('focus', layoutTop);
  $('search').addEventListener('blur', layoutTop);
  applyMargin();
  tickClock(); setInterval(tickClock, 5000);
  S.profile = Store.get('profile', null);
  paint();
  if (S.profile) load(); else { Store.set('newsseen', VERSION); openSetup(); }
  syncNow();
};
