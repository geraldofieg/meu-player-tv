/* Player: usa o AVPlay da Samsung; no computador (teste) usa o <video>. */
var ASPECTS = ['Automático (sem deformar)', 'Forçar 16:9', 'Forçar 4:3', 'Forçar 21:9 (cinema)', 'Preencher a tela (corta as bordas)', 'Esticar até as bordas (deforma)'];
var ASPECTS_SHORT = ['Automático', '16:9', '4:3', '21:9', 'Preencher', 'Esticar'];
var SUBS = [
  ['Branca com contorno preto', '#fff', 'transparent', '#000', true], ['Branca com sombra', '#fff', 'transparent', '#000', false],
  ['Branca sobre faixa preta', '#fff', 'rgba(0,0,0,.8)', '', false], ['Amarela com contorno preto', '#FFEB3B', 'transparent', '#000', true],
  ['Preta com contorno branco', '#000', 'transparent', '#fff', true], ['Preta sobre faixa clara', '#000', 'rgba(255,255,255,.87)', '', false]
];
var SUB_SIZES = [['Pequena', 43], ['Média', 58], ['Grande', 76], ['Muito grande', 97]];
var Screen = {
  /* Em filme e série a proporção é guardada por título (começa sempre no Automático); o resto vale para tudo. */
  get: function () {
    var d = { margin: 4, aspect: 0, size: 100, sub: 0, subSize: 1 }, s = Store.get('screen', {}), t = Player.title();
    Object.keys(s).forEach(function (k) { d[k] = s[k]; });
    if (t) d.aspect = Store.get('aspects', {})[t] || 0;
    return d;
  },
  set: function (k, v) {
    var t = Player.title();
    if (k === 'aspect' && t) { var m = Store.get('aspects', {}); m[t] = v; return Store.set('aspects', m); }
    var s = Store.get('screen', {}); s[k] = v; Store.set('screen', s);
  },
  reset: function () {
    var t = Player.title(), m = Store.get('aspects', {});
    if (t) { delete m[t]; Store.set('aspects', m); }
    Store.set('screen', {});
  }
};

var Player = (function () {
  var av = null, video, o = null, timer = null, subTimer = null, lastSave = 0;
  function init() { video = document.getElementById('video'); av = window.webapis && webapis.avplay ? webapis.avplay : null; }
  function rect(aspect) {
    var s = Screen.get(); if (aspect !== undefined) s.aspect = aspect;
    var W = 1920 * s.size / 100, H = 1080 * s.size / 100, r = [0, 16 / 9, 4 / 3, 21 / 9][s.aspect];
    if (!s.aspect) r = videoRatio(); /* Automático: o formato em que o vídeo chega */
    if (r) { if (W / H > r) W = H * r; else H = W / r; }
    return [Math.round((1920 - W) / 2), Math.round((1080 - H) / 2), Math.round(W), Math.round(H)];
  }
  function videoSize() {
    try {
      if (!av) return video.videoWidth ? [video.videoWidth, video.videoHeight] : null;
      var v = av.getCurrentStreamInfo().filter(function (t) { return t.type === 'VIDEO'; })[0], x = JSON.parse(v.extra_info);
      return +x.Width > 0 && +x.Height > 0 ? [+x.Width, +x.Height] : null;
    } catch (e) { return null; }
  }
  function videoRatio() { var v = videoSize(); return v ? v[0] / v[1] : 0; }
  /* Próxima proporção que muda de fato a imagem: pula as que ocupam a mesma área de uma anterior. */
  function nextAspect(current, step) {
    var keys = ASPECTS.map(function (x, i) { return videoRatio() ? rect(i).join(',') : String(i); });
    var list = keys.map(function (k, i) { return i; }).filter(function (i) { return keys.indexOf(keys[i]) === i; });
    return list[(list.indexOf(keys.indexOf(keys[current])) + step + list.length) % list.length];
  }
  function layout() {
    var s = Screen.get(), r = rect();
    var el = av ? document.getElementById('av') : video;
    el.style.left = r[0] + 'px'; el.style.top = r[1] + 'px'; el.style.width = r[2] + 'px'; el.style.height = r[3] + 'px';
    if (av) {
      var mode = s.aspect === 0 && !videoRatio() ? 'PLAYER_DISPLAY_MODE_LETTER_BOX' : 'PLAYER_DISPLAY_MODE_FULL_SCREEN';
      if (s.aspect === 4) mode = 'PLAYER_DISPLAY_MODE_CROPPED_FULL';
      try { av.setDisplayMethod(mode); } catch (e2) { Log.add('PLAYER', 'modo de tela não aceito: ' + mode); }
      /* a área vai por último: aplicada antes do modo, o 21:9 não mudava a imagem na TV */
      try { av.setDisplayRect(r[0], r[1], r[2], r[3]); } catch (e) {}
      Log.add('PLAYER', 'tela: ' + ASPECTS_SHORT[s.aspect] + ', área ' + r.join(',') + ', vídeo ' + (videoSize() || ['?']).join('x'));
    } else video.style.objectFit = ['contain', 'fill', 'fill', 'fill', 'cover', 'fill'][s.aspect];
    var st = SUBS[s.sub], span = document.querySelector('#sub span'), c = st[3];
    span.style.color = st[1]; span.style.background = st[2]; span.style.fontSize = SUB_SIZES[s.subSize][1] + 'px';
    span.style.textShadow = !c ? 'none' : st[4] ? '-3px -3px 0 ' + c + ',3px -3px 0 ' + c + ',-3px 3px 0 ' + c + ',3px 3px 0 ' + c : '4px 4px 4px ' + c;
  }
  function showSub(text, ms) {
    var box = document.getElementById('sub');
    box.style.display = text ? 'block' : 'none';
    box.firstChild.textContent = String(text).replace(/<br\s*\/?>/gi, '\n').replace(/<[^>]*>/g, '');
    clearTimeout(subTimer);
    subTimer = setTimeout(function () { box.style.display = 'none'; }, ms || 4000);
  }
  function saver(on) {
    try {
      var st = webapis.appcommon.AppCommonScreenSaverState;
      webapis.appcommon.setScreenSaver(on ? st.SCREEN_SAVER_ON : st.SCREEN_SAVER_OFF);
    } catch (e) {}
  }
  function close() {
    if (av) { try { av.stop(); } catch (e) {} try { av.close(); } catch (e2) {} }
    else { video.pause(); video.removeAttribute('src'); video.load(); }
  }
  function fail(e) {
    if (!o) return;
    Log.add('PLAYER', 'erro ao reproduzir: ' + (e && e.name ? e.name : e));
    /* canal ao vivo que não abre em .ts: tenta a versão .m3u8 do mesmo canal */
    if (o.live && !o.triedHls && /\/live\/.*\.ts$/.test(o.url)) { o.triedHls = true; o.url = o.url.replace(/\.ts$/, '.m3u8'); return open(0); }
    if (o.onError) o.onError();
  }
  function open(startMs) {
    close(); showSub('');
    var el = av ? document.getElementById('av') : video, session = o;
    el.style.display = 'block';
    if (!av) {
      video.src = o.url;
      video.onloadedmetadata = function () { layout(); if (startMs) video.currentTime = startMs / 1000; };
      video.onended = function () { if (o && o.onEnd) o.onEnd(); };
      video.onerror = function () { fail('video'); };
      var pl = video.play(); if (pl && pl['catch']) pl['catch'](function () {});
      return layout();
    }
    try {
      av.open(o.url);
      try { av.setStreamingProperty('USER_AGENT', 'Mozilla/5.0 (Linux; Android 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36'); } catch (e0) {}
      av.setListener({
        onstreamcompleted: function () { if (o === session && o.onEnd) o.onEnd(); },
        onerror: function (e) { if (o === session) fail(e); },
        onsubtitlechange: function (dur, text) { if (o === session) showSub(text, Number(dur)); }
      });
      layout();
      av.prepareAsync(function () {
        if (o !== session) return;
        layout();
        if (startMs) { try { av.seekTo(startMs); } catch (e) {} }
        av.play();
        layout(); /* algumas TVs só informam o tamanho do vídeo depois de começar */
      }, function (e) { if (o === session) fail(e); });
    } catch (e) { fail(e); }
  }
  return {
    init: init, layout: layout, nextAspect: nextAspect,
    active: function () { return !!o; },
    title: function () { return o && !o.live ? o.parent || o.id : null; },
    start: function (opts) {
      o = opts; document.body.className = 'playing'; saver(false); open(opts.startAt || 0);
      clearInterval(timer);
      timer = setInterval(function () {
        if (o && o.onTick) o.onTick();
        if (o && o.id && Date.now() - lastSave > 10000) Player.save();
      }, 1000);
    },
    tune: function (url) { o.url = url; o.triedHls = false; open(0); },
    url: function () { return o && o.url; },
    position: function () { try { return av ? av.getCurrentTime() : Math.floor(video.currentTime * 1000); } catch (e) { return 0; } },
    duration: function () { try { var d = av ? av.getDuration() : Math.floor(video.duration * 1000); return d > 0 ? d : 0; } catch (e) { return 0; } },
    paused: function () { try { return av ? av.getState() === 'PAUSED' : video.paused; } catch (e) { return false; } },
    toggle: function () { if (Player.paused()) { if (av) av.play(); else video.play(); } else { if (av) av.pause(); else video.pause(); } },
    seek: function (delta) {
      var t = Math.max(0, Player.position() + delta), d = Player.duration(); if (d) t = Math.min(t, d - 1000);
      try { if (av) av.seekTo(t); else video.currentTime = t / 1000; } catch (e) {}
    },
    audios: function () {
      if (!av) return [];
      try {
        return av.getTotalTrackInfo().filter(function (t) { return t.type === 'AUDIO'; }).map(function (t, i) {
          var lang = ''; try { lang = JSON.parse(t.extra_info).language; } catch (e) {}
          return { index: t.index, label: lang ? 'Áudio ' + (i + 1) + ' • ' + lang : 'Áudio ' + (i + 1) };
        });
      } catch (e) { return []; }
    },
    setAudio: function (index) { try { av.setSelectTrack('AUDIO', index); } catch (e) { Log.add('PLAYER', 'não troquei o áudio: ' + e.name); } },
    save: function () {
      if (!o || !o.id) return;
      lastSave = Date.now();
      var p = Player.position(), d = Player.duration();
      if (p > 0) Progress.save(o.id, p, d, o.parent);
    },
    stop: function () {
      if (!o) return;
      Player.save(); clearInterval(timer); o = null; close(); showSub(''); saver(true);
      document.getElementById('av').style.display = 'none'; video.style.display = 'none';
      document.body.className = '';
    }
  };
})();
