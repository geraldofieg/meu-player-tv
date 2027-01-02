/* Dados: armazenamento, log, leitura do Xtream e do M3U. JavaScript antigo (ES5) para TVs mais velhas. */
var Store = {
  get: function (k, d) { try { var v = localStorage.getItem(k); return v === null ? d : JSON.parse(v); } catch (e) { return d; } },
  set: function (k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch (e) { Log.add('ERRO', 'não foi possível salvar ' + k); } }
};
function mask(s) {
  var p = Store.get('profile', null);
  s = String(s).replace(/(password=|username=)[^&"'\s]+/gi, '$1***').replace(/\/(live|movie|series)\/[^\/\s]+\/[^\/\s]+\//g, '/$1/***/***/');
  if (p && p.password) s = s.split(p.password).join('***');
  return s;
}
var Log = {
  add: function (tag, msg) {
    var l = Store.get('log', []);
    l.unshift(new Date().toLocaleString() + ' [' + tag + '] ' + mask(msg));
    try { localStorage.setItem('log', JSON.stringify(l.slice(0, 120))); } catch (e) {}
  }
};
window.onerror = function (m, src, line) { Log.add('ERRO', m + ' @' + String(src).split('/').pop() + ':' + line); };

/* Favoritos e "continuar de onde parou" (mesmas regras do app do Fire TV). */
var Fav = {
  ids: function () { return Store.get('favorites', {}); },
  has: function (id) { return !!Fav.ids()[id]; },
  toggle: function (id) { var f = Fav.ids(); var add = !f[id]; if (add) f[id] = 1; else delete f[id]; Store.set('favorites', f); Fav.stamp([id]); return add; },
  addAll: function (list) { var f = Fav.ids(), fresh = list.filter(function (id) { return !f[id]; }); list.forEach(function (id) { f[id] = 1; }); Store.set('favorites', f); Fav.stamp(fresh); },
  stamp: function (list) { var t = Store.get('favtimes', {}); list.forEach(function (id) { t[id] = Date.now(); }); Store.set('favtimes', t); },
  /* {id: [marcado, quando]}; favorito antigo, sem data, vale 1 */
  state: function () {
    var f = Fav.ids(), t = Store.get('favtimes', {}), out = {};
    Object.keys(f).forEach(function (id) { out[id] = [1, t[id] || 1]; });
    Object.keys(t).forEach(function (id) { if (!f[id]) out[id] = [0, t[id]]; });
    return out;
  },
  applyRemote: function (remote) {
    var f = Fav.ids(), t = Store.get('favtimes', {}), local = Fav.state(), changed = false;
    Object.keys(remote).forEach(function (id) {
      var on = remote[id][0], at = remote[id][1];
      if (local[id] && local[id][1] >= at) return;
      if (!!on !== !!f[id]) changed = true;
      if (on) f[id] = 1; else delete f[id];
      t[id] = at;
    });
    Store.set('favorites', f); Store.set('favtimes', t);
    return changed;
  }
};
var Progress = {
  all: function () { return Store.get('progress', {}); },
  finished: function (pos, dur) { return dur > 0 && (dur - pos < 60000 || pos * 100 / dur >= 95); },
  resumable: function (p) { return !!p && p.pos >= 15000 && !Progress.finished(p.pos, p.dur); },
  get: function (id) { return Progress.all()[id]; },
  save: function (id, pos, dur, parent) {
    if (Progress.finished(pos, dur)) { Seen.finished(id); return Progress.clear(id); }
    if (pos < 15000) return;
    var a = Progress.all(), r = Store.get('removed', {});
    a[id] = { pos: pos, dur: dur, at: Date.now(), parent: parent || '' }; delete r[id];
    Store.set('progress', a); Store.set('removed', r);
  },
  clear: function (id) {
    var a = Progress.all(); if (!a[id]) return;
    var r = Store.get('removed', {}); delete a[id]; r[id] = Date.now();
    Store.set('progress', a); Store.set('removed', r);
  },
  /* Tira um filme, ou todos os episódios de uma série, do "continuar assistindo". */
  remove: function (itemId) {
    var a = Progress.all();
    Object.keys(a).forEach(function (id) { if (id === itemId || a[id].parent === itemId) Progress.clear(id); });
  },
  /* {id: [posição, duração, quando, série]}; posição 0 = removido */
  state: function () {
    var a = Progress.all(), r = Store.get('removed', {}), out = {};
    Object.keys(r).forEach(function (id) { out[id] = [0, 0, r[id], '']; });
    Object.keys(a).forEach(function (id) { out[id] = [a[id].pos, a[id].dur, a[id].at, a[id].parent || '']; });
    return out;
  },
  applyRemote: function (remote) {
    var a = Progress.all(), r = Store.get('removed', {}), local = Progress.state(), changed = false;
    Object.keys(remote).forEach(function (id) {
      var v = remote[id];
      if (local[id] && local[id][2] >= v[2]) return;
      if (v[0] > 0) { a[id] = { pos: v[0], dur: v[1], at: v[2], parent: v[3] || '' }; delete r[id]; }
      else { delete a[id]; r[id] = v[2]; }
      changed = true;
    });
    Store.set('progress', a); Store.set('removed', r);
    return changed;
  },
  format: function (ms) {
    var t = Math.max(0, Math.floor(ms / 1000)), h = Math.floor(t / 3600), m = Math.floor(t % 3600 / 60), s = t % 60;
    function p(n) { return n < 10 ? '0' + n : '' + n; }
    return (h ? h + ':' : '') + p(m) + ':' + p(s);
  }
};

/* Episódios já assistidos: {id: [marcado, quando]}; entre aparelhos vale a mudança mais nova. */
var Seen = {
  state: function () { return Store.get('watched', {}); },
  has: function (id) { var v = Seen.state()[id]; return !!v && !!v[0]; },
  set: function (ids, on, at) { var s = Seen.state(); ids.forEach(function (id) { s[id] = [on ? 1 : 0, at || Date.now()]; }); Store.set('watched', s); },
  finished: function (id) { if (String(id).indexOf('xtream:episode:') === 0) Seen.set([id], true); },
  /* marca inicial, com data "antiga": não passa por cima de escolha já feita */
  seed: function (ids) { var s = Seen.state(), fresh = ids.filter(function (id) { return !s[id]; }); if (fresh.length) Seen.set(fresh, true, 1); return fresh.length > 0; },
  applyRemote: function (remote) {
    var s = Seen.state(), changed = false;
    Object.keys(remote).forEach(function (id) { if (!s[id] || remote[id][1] > s[id][1]) { s[id] = remote[id]; changed = true; } });
    Store.set('watched', s);
    return changed;
  }
};

/* Favoritos e "continuar assistindo" iguais em todos os aparelhos. Usuário e senha do IPTV não são enviados. */
var Sync = {
  /* Realtime Database do projeto "meu-player". As regras só abrem casas/<código>; o código nunca fica no repositório. */
  base: 'https://meu-player-977a3-default-rtdb.firebaseio.com/casas/', busy: false, again: false,
  code: function () { return Store.get('synccode', ''); },
  validCode: function (c) { return !/[.$#\[\]\/]/.test(c); },
  run: function (done) {
    var code = Sync.code();
    if (!code) return;
    if (Sync.busy) { Sync.again = true; return; }
    Sync.busy = true;
    var url = Sync.base + encodeURIComponent(code) + '.json';
    function end(changed, error) {
      Sync.busy = false;
      if (error) Log.add('SYNC', 'não sincronizou: ' + error);
      if (done) done(changed, error);
      if (Sync.again) { Sync.again = false; Sync.run(Sync.onChange); }
    }
    function call(method, body, ok, fail) {
      var x = new XMLHttpRequest(), ended = false;
      function err(m) { if (!ended) { ended = true; fail(m); } }
      x.open(method, url, true);
      x.timeout = 20000;
      if (body) x.setRequestHeader('Content-Type', 'application/json');
      x.onload = function () {
        var v;
        if (x.status === 401 || x.status === 403) return err('o código não confere com o do banco');
        if (x.status !== 200) return err('o servidor respondeu com HTTP ' + x.status);
        try { v = JSON.parse(x.responseText); } catch (e) { return err('resposta inválida do banco'); }
        ended = true; ok(v || {});
      };
      x.onerror = x.ontimeout = function () { err('sem conexão'); };
      x.send(body);
    }
    /* 1) busca e aplica o que for mais novo; 2) manda só o que o aparelho tem de mais novo. */
    call('GET', null, function (v) {
      var fav = v.fav || {}, prog = v.prog || {}, seen = v.seen || {};
      var a = Fav.applyRemote(fav), b = Progress.applyRemote(prog), c = Seen.applyRemote(seen), changed = a || b || c;
      var out = {}, n = 0, f = Fav.state(), p = Progress.state();
      Object.keys(f).forEach(function (id) { if (!fav[id] || f[id][1] > fav[id][1]) { out['fav/' + id] = f[id]; n++; } });
      Object.keys(p).forEach(function (id) { if (!prog[id] || p[id][2] > prog[id][2]) { out['prog/' + id] = p[id]; n++; } });
      var w = Seen.state();
      Object.keys(w).forEach(function (id) { if (!seen[id] || w[id][1] > seen[id][1]) { out['seen/' + id] = w[id]; n++; } });
      if (!n) return end(changed);
      call('PATCH', JSON.stringify(out), function () { end(changed); }, function (m) { end(changed, m); });
    }, function (m) { end(false, m); });
  }
};

/* GET de texto, seguindo páginas de desvio em HTML/JavaScript (até 3 saltos). */
function httpText(url, done, fail, hops) {
  var x = new XMLHttpRequest(), ended = false;
  function err(m) { if (!ended) { ended = true; fail(m); } }
  x.open('GET', url, true);
  x.timeout = 90000;
  x.onload = function () {
    if (x.status && (x.status < 200 || x.status >= 300)) return err('O servidor respondeu com HTTP ' + x.status + '.');
    var body = x.responseText || '';
    if (body.replace(/^\s+/, '').charAt(0) === '<' && (hops || 0) < 3) {
      var m = /(?:window\.)?location(?:\.href)?\s*=\s*["']([^"']+)["']/i.exec(body) ||
        /location\.replace\(\s*["']([^"']+)["']/i.exec(body) || /http-equiv=["']?refresh["']?[^>]*url=([^"'>\s]+)/i.exec(body);
      if (m) return httpText(resolveUrl(url, m[1]), done, fail, (hops || 0) + 1);
    }
    ended = true; done(body);
  };
  x.onerror = function () { err('Não consegui falar com o servidor. Confira a internet e o endereço.'); };
  x.ontimeout = function () { err('O servidor demorou demais para responder.'); };
  x.send();
}
function resolveUrl(base, t) {
  if (/^https?:/i.test(t)) return t;
  var m = /^(https?:\/\/[^\/]+)([^?#]*)/i.exec(base);
  if (t.charAt(0) === '/') return m[1] + t;
  return m[1] + m[2].replace(/[^\/]*$/, '') + t;
}

var Xtream = {
  base: function (p) { var s = p.server.replace(/^\s+|\s+$/g, ''); if (!/^https?:\/\//i.test(s)) s = 'http://' + s; return s.replace(/\/+$/, '') + '/'; },
  api: function (p, action, extra) {
    return Xtream.base(p) + 'player_api.php?username=' + encodeURIComponent(p.username) + '&password=' + encodeURIComponent(p.password) + '&action=' + action + (extra || '');
  },
  json: function (p, action, extra, done, fail) {
    httpText(Xtream.api(p, action, extra), function (raw) {
      var v;
      try { v = JSON.parse(raw); } catch (e) { return fail('O servidor não respondeu em JSON para ' + action + '. Começo da resposta: ' + mask(raw.slice(0, 300))); }
      if (v && v.user_info && Number(v.user_info.auth) === 0) return fail('O servidor recusou o usuário ou a senha.');
      done(v);
    }, fail);
  },
  list: function (p, action, done, fail) {
    Xtream.json(p, action, '', function (v) {
      var keys = [action, 'categories', 'data', 'result', 'items', 'available_channels'], i;
      if (Array.isArray(v)) return done(v);
      for (i = 0; v && i < keys.length; i++) if (Array.isArray(v[keys[i]])) return done(v[keys[i]]);
      fail('O servidor devolveu um formato inesperado em ' + action + '.');
    }, fail);
  },
  stream: function (p, bucket, id, ext) {
    ext = String(ext || 'mp4').toLowerCase().replace(/[^a-z0-9]/g, '').slice(0, 8) || 'mp4';
    return Xtream.base(p) + bucket + '/' + encodeURIComponent(p.username) + '/' + encodeURIComponent(p.password) + '/' + id + '.' + ext;
  },
  /* Um tipo por vez: o servidor permite poucas conexões ao mesmo tempo. */
  catalog: function (p, done, fail) {
    var out = {}, specs = [
      ['live', 'get_live_categories', 'get_live_streams'],
      ['movies', 'get_vod_categories', 'get_vod_streams'],
      ['series', 'get_series_categories', 'get_series']
    ];
    (function next(n) {
      if (n === specs.length) return done(out);
      var s = specs[n];
      Xtream.list(p, s[1], function (cats) {
        Xtream.list(p, s[2], function (streams) {
          var names = {}, order = [], used = {}, items = [];
          cats.forEach(function (c) { names[c.category_id] = String(c.category_name || '').trim(); order.push(names[c.category_id]); });
          streams.forEach(function (it) {
            var id = s[0] === 'series' ? it.series_id : it.stream_id;
            if (id === undefined || id === null) return;
            var group = names[it.category_id] || (it.category_ids && names[it.category_ids[0]]) || 'Sem categoria';
            var o = { group: group, rid: id, name: String(it.name || ('Item ' + id)), logo: (s[0] === 'series' ? it.cover : it.stream_icon) || '', added: Number(s[0] === 'series' ? it.last_modified : it.added) || 0 };
            if (s[0] === 'live') { o.id = 'xtream:live:' + id; o.kind = 'live'; o.url = Xtream.stream(p, 'live', id, 'ts'); }
            else if (s[0] === 'movies') { o.id = 'xtream:movie:' + id; o.kind = 'movie'; o.url = Xtream.stream(p, 'movie', id, it.container_extension); }
            else { o.id = 'xtream:series:' + id; o.kind = 'series'; }
            used[group] = 1; items.push(o);
          });
          var cl = order.filter(function (g, i) { return used[g] && order.indexOf(g) === i; });
          Object.keys(used).forEach(function (g) { if (cl.indexOf(g) < 0) cl.push(g); });
          out[s[0]] = { items: items, cats: cl };
          next(n + 1);
        }, fail);
      }, fail);
    })(0);
  },
  details: function (info) {
    info = info || {};
    function t() { for (var i = 0; i < arguments.length; i++) { var v = info[arguments[i]]; if (v !== undefined && v !== null) { v = String(v).trim(); if (v && v.toLowerCase() !== 'null') return v; } } return ''; }
    var rating = t('rating', 'rating_5based'), cover = t('cover_big', 'movie_image', 'cover');
    var year = /\d{4}/.exec(t('releasedate', 'releaseDate', 'release_date', 'year'));
    return { plot: t('plot', 'description', 'overview'), genre: t('genre'), year: year ? year[0] : '', duration: t('duration'),
      rating: rating === '0' ? '' : rating, cast: t('cast', 'actors'), director: t('director'), cover: /^http/i.test(cover) ? cover : '' };
  },
  episodes: function (p, root) {
    var out = [], eps = root.episodes || {};
    Object.keys(eps).forEach(function (k) {
      (eps[k] || []).forEach(function (e, i) {
        if (e.id === undefined) return;
        var season = Number(e.season || (Array.isArray(eps) ? Number(k) + 1 : k)) || 0, num = Number(e.episode_num || i + 1);
        out.push({ id: 'xtream:episode:' + e.id, kind: 'episode', name: e.title || ('Episódio ' + num), season: season, num: num,
          group: 'Temporada ' + season + ' • Episódio ' + num, logo: (e.info && e.info.movie_image) || '',
          url: Xtream.stream(p, 'series', e.id, e.container_extension) });
      });
    });
    return out.sort(function (a, b) { return a.season - b.season || a.num - b.num; });
  },
  epgText: function (v) {
    v = String(v || '');
    if (v && v.length % 4 === 0 && /^[A-Za-z0-9+\/]+={0,2}$/.test(v)) { try { return decodeURIComponent(escape(atob(v))).trim(); } catch (e) {} }
    return v.trim();
  }
};

var M3U = {
  hash: function (s) { var a = 5381, b = 52711, i, c; for (i = 0; i < s.length; i++) { c = s.charCodeAt(i); a = (a * 33 ^ c) >>> 0; b = (b * 31 ^ c) >>> 0; } return a.toString(16) + b.toString(16); },
  parse: function (text) {
    var out = { live: { items: [], cats: [] }, movies: { items: [], cats: [] }, series: { items: [], cats: [] } }, info = null;
    text.split(/\r?\n/).forEach(function (raw) {
      var line = raw.trim();
      if (/^#EXTINF/i.test(line)) { info = line; return; }
      if (!line || line.charAt(0) === '#' || info === null) return;
      var attr = {}, re = /([\w-]+)="([^"]*)"/g, m, head = info; info = null;
      if (!/^https?:\/\//i.test(line)) return;
      while ((m = re.exec(head))) attr[m[1].toLowerCase()] = m[2];
      var name = attr['tvg-name'] || head.slice(head.lastIndexOf(',') + 1).trim() || 'Sem nome';
      var group = attr['group-title'] || 'Sem categoria', d = (group + ' ' + name).toLowerCase(), kind = 'live';
      if (/série|series|seriado|temporada|season|episode|episódio/.test(d) || /s\d{1,2}e\d{1,3}|temporada\s*\d+|epis[oó]dio\s*\d+/i.test(name)) kind = 'series';
      else if (/filme|movie|cinema|vod/.test(d) || /\.(mp4|mkv|avi|mov)$/i.test(line.split('?')[0])) kind = 'movie';
      var tab = kind === 'movie' ? 'movies' : kind;
      /* série em lista M3U é um vídeo direto, sem tela de temporadas */
      out[tab].items.push({ id: 'm3u:' + M3U.hash(line), kind: kind === 'series' ? 'episode' : kind, name: name, group: group, logo: attr['tvg-logo'] || '', url: line });
      if (out[tab].cats.indexOf(group) < 0) out[tab].cats.push(group);
    });
    return out;
  }
};

/* Textos do relógio, do vencimento e do tempo restante (iguais aos do Fire TV). */
/* "Último canal": só conta o canal assistido por 10 segundos ou mais (quem só passa pelas setas não entra). */
var Last = {
  MIN: 10000, seen: [], now: null,
  /* avisa o canal que começou a passar (null = fechou o vídeo); "keep" falso é canal que não se guarda (adultos) */
  watching: function (channel, list, at, keep) {
    var c = Last.now;
    if (c && channel && c.channel.id === channel.id) return;
    if (c && c.keep && at - c.at >= Last.MIN) {
      Last.seen = [c].concat(Last.seen.filter(function (x) { return x.channel.id !== c.channel.id; })).slice(0, 3);
    }
    Last.now = channel ? { channel: channel, list: list, at: at, keep: keep !== false } : null;
  },
  /* o mais recente que não é o canal da tela */
  previous: function (id) {
    for (var i = 0; i < Last.seen.length; i++) if (Last.seen[i].channel.id !== id) return Last.seen[i];
    return null;
  },
  reset: function () { Last.seen = []; Last.now = null; }
};

/* "Adicionados recentemente": os 100 mais novos pela data do servidor; Reel Short fica só no grupo dele. */
function recentItems(items) {
  return items.filter(function (x) { return x.added > 0 && !/(reel|rio) ?short/i.test(x.group); })
    .sort(function (a, b) { return b.added - a.added; }).slice(0, 100);
}

var Info = {
  two: function (n) { return (n < 10 ? '0' : '') + n; },
  date: function (d) { return Info.two(d.getDate()) + '/' + Info.two(d.getMonth() + 1) + '/' + d.getFullYear(); },
  hour: function (ms) { var d = new Date(ms); return Info.two(d.getHours()) + ':' + Info.two(d.getMinutes()); },
  clock: function (now) {
    var d = new Date(now), days = ['Domingo', 'Segunda-feira', 'Terça-feira', 'Quarta-feira', 'Quinta-feira', 'Sexta-feira', 'Sábado'];
    return days[d.getDay()] + ', ' + Info.date(d) + '\u00a0\u00a0\u00a0' + Info.hour(now);
  },
  remaining: function (ms) {
    var m = Math.max(0, Math.ceil(ms / 60000));
    return m < 60 ? 'termina em ' + m + ' min' : 'termina em ' + Math.floor(m / 60) + 'h' + Info.two(m % 60);
  },
  expiry: function (seconds, now) {
    var e = new Date(seconds * 1000), n = new Date(now), date = Info.date(e);
    var days = Math.round((Date.UTC(e.getFullYear(), e.getMonth(), e.getDate()) - Date.UTC(n.getFullYear(), n.getMonth(), n.getDate())) / 86400000);
    var text = seconds * 1000 <= now ? 'Assinatura venceu em ' + date : days <= 0 ? 'Assinatura vence hoje (' + date + ')' :
      'Assinatura vence em ' + date + (days === 1 ? ' • falta 1 dia' : ' • faltam ' + days + ' dias');
    return { text: text, soon: days <= 7 };
  }
};
