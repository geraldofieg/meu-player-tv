/*
 * Partida do app na TV Samsung: busca a versão mais nova no GitHub a cada abertura.
 * Se não conseguir (sem internet, arquivo com erro), usa a cópia que veio no instalador.
 * Este arquivo, o index.html e o config.xml só mudam reinstalando o app.
 */
(function () {
  var REMOTE = 'https://raw.githubusercontent.com/geraldofieg/meu-player-tv/main/tizen/';
  var LOCAL = { version: '1.10.0', files: ['style.css', 'view.js', 'core.js', 'player.js', 'app.js'] };

  function get(url, done, fail) {
    var x = new XMLHttpRequest(), ended = false;
    function err() { if (!ended) { ended = true; fail(); } }
    x.open('GET', url, true);
    x.timeout = 6000;
    x.onload = function () {
      if (x.status !== 200 && x.status !== 0) return err();
      if (!x.responseText) return err();
      ended = true; done(x.responseText);
    };
    x.onerror = x.ontimeout = err;
    x.send();
  }
  function add(tag, name, text) {
    var el = document.createElement(tag);
    if (text !== undefined) el.textContent = text;
    else if (tag === 'link') { el.rel = 'stylesheet'; el.href = name; }
    else { el.src = name; el.async = false; }
    document.head.appendChild(el);
    return el;
  }
  function installed() {
    var left = 0;
    LOCAL.files.forEach(function (name) {
      var css = /\.css$/.test(name);
      left++;
      add(css ? 'link' : 'script', name).onload = function () { if (!--left) window.startApp(); };
    });
  }
  function fallback() {
    try { sessionStorage.setItem('useInstalled', '1'); } catch (e) { return; }
    location.reload();
  }
  function remote() {
    var stamp = '?t=' + Date.now();
    get(REMOTE + 'version.json' + stamp, function (raw) {
      var manifest, texts = {}, left;
      try { manifest = JSON.parse(raw); left = manifest.files.length; } catch (e) { return installed(); }
      var failed = false;
      manifest.files.forEach(function (name) {
        get(REMOTE + name + stamp, function (text) {
          texts[name] = text;
          if (--left || failed) return;
          /* só aplica depois de baixar tudo, para nunca misturar versões */
          try {
            manifest.files.forEach(function (n) { add(/\.css$/.test(n) ? 'style' : 'script', n, texts[n]); });
            window.startApp();
          } catch (e) { fallback(); }
        }, function () { if (!failed) { failed = true; installed(); } });
      });
    }, installed);
  }

  var useInstalled = false;
  try { useInstalled = sessionStorage.getItem('useInstalled') === '1'; sessionStorage.removeItem('useInstalled'); } catch (e) {}
  window.REMOTE_URL = REMOTE;
  if (useInstalled) installed(); else remote();
})();
