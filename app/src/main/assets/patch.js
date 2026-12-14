// Perbaikan otomatis PlayAll untuk game RPG Maker MV/MZ & HTML5 di Android.
// - Ukuran layar: asli (pas layar), 720p / 1080p / 2K, atau stretch — posisi sentuhan tetap akurat
// - Suara: MV memaksa file .m4a di HP, padahal game PC biasanya hanya punya .ogg
// - Video: MV memaksa .mp4 di HP, padahal game PC biasanya hanya punya .webm
// - Bahasa: game multi-bahasa sering memilih bahasa dari bahasa sistem; di sini dipaksa sesuai pilihan
(function () {
  if (window.__PA_LANG_DONE) return;
  var lang = window.__PA_LANG || 'en-US';
  try {
    Object.defineProperty(navigator, 'language', { get: function () { return lang; }, configurable: true });
    Object.defineProperty(navigator, 'languages', { get: function () { return [lang, lang.split('-')[0]]; }, configurable: true });
    Object.defineProperty(navigator, 'userLanguage', { get: function () { return lang; }, configurable: true });
    Object.defineProperty(navigator, 'browserLanguage', { get: function () { return lang; }, configurable: true });
  } catch (e) {}
  window.__PA_LANG_DONE = true;
})();

window.PlayAllPatch = window.PlayAllPatch || (function () {
  var mode = window.__PA_MODE || 'fit';
  var done = { css: false, audio: false, video: false, touch: false, unlock: false, size: false };
  var modeStyle = null;
  var SEL = '#GameCanvas,#GameVideo,#UpperCanvas,#gameCanvas,#gameVideo';
  var BASE = 'position:absolute !important;left:0 !important;top:0 !important;right:0 !important;' +
    'bottom:0 !important;margin:auto !important;';
  var started = Date.now();

  function addCss() {
    if (done.css || !document.head) return;
    var st = document.createElement('style');
    st.textContent = 'html,body{margin:0;padding:0;background:#000;overflow:hidden;}';
    document.head.appendChild(st);
    modeStyle = document.createElement('style');
    document.head.appendChild(modeStyle);
    done.css = true;
  }

  // Ukuran game di layar.
  //  fit     : biarkan game mengatur sendiri (ukuran asli, pas layar, tidak gepeng)
  //  stretch : penuhi layar
  //  720/1080/1440 : tinggi game = sekian piksel layar (rasio tetap), maksimal sebesar layar
  function applyMode() {
    if (!modeStyle) return false;
    if (mode === 'stretch') {
      modeStyle.textContent = SEL + '{' + BASE + 'width:100vw !important;height:100vh !important;}';
      return true;
    }
    var target = parseInt(mode, 10);
    if (!target) { modeStyle.textContent = ''; return true; }
    if (typeof Graphics === 'undefined' || !Graphics._width || !Graphics._height) return false;
    var dpr = window.devicePixelRatio || 1;
    var h = target / dpr;
    var w = h * Graphics._width / Graphics._height;
    var s = Math.min(1, window.innerWidth / w, window.innerHeight / h);
    w = Math.floor(w * s);
    h = Math.floor(h * s);
    modeStyle.textContent = SEL + '{' + BASE + 'width:' + w + 'px !important;height:' + h + 'px !important;}';
    return true;
  }
  window.addEventListener('resize', function () { applyMode(); });

  function patchAudio() {
    if (done.audio || typeof AudioManager === 'undefined' || !AudioManager.audioFileExt) return;
    var orig = AudioManager.audioFileExt;
    AudioManager.audioFileExt = function () {
      try {
        if (typeof WebAudio !== 'undefined' && WebAudio.canPlayOgg && WebAudio.canPlayOgg()) return '.ogg';
      } catch (e) {}
      return orig.call(this);
    };
    done.audio = true;
  }

  function patchVideo() {
    if (done.video || typeof Game_Interpreter === 'undefined' || !Game_Interpreter.prototype.videoFileExt) return;
    var orig = Game_Interpreter.prototype.videoFileExt;
    Game_Interpreter.prototype.videoFileExt = function () {
      try {
        if (typeof Graphics !== 'undefined' && Graphics.canPlayVideoType && Graphics.canPlayVideoType('video/webm')) return '.webm';
      } catch (e) {}
      return orig.call(this);
    };
    done.video = true;
  }

  // Posisi sentuhan dihitung dari ukuran kanvas yang sebenarnya,
  // jadi tetap akurat walau layar di-stretch.
  function patchTouch() {
    if (done.touch || typeof Graphics === 'undefined' || !Graphics.pageToCanvasX) return;
    Graphics.pageToCanvasX = function (x) {
      var c = this._canvas;
      if (!c) return 0;
      var r = c.getBoundingClientRect();
      return Math.round((x - r.left) * this._width / (r.width || 1));
    };
    Graphics.pageToCanvasY = function (y) {
      var c = this._canvas;
      if (!c) return 0;
      var r = c.getBoundingClientRect();
      return Math.round((y - r.top) * this._height / (r.height || 1));
    };
    done.touch = true;
  }

  function audioContext() {
    try {
      if (typeof WebAudio !== 'undefined' && WebAudio._context) return WebAudio._context;
    } catch (e) {}
    return null;
  }

  function unlockAudio() {
    var c = audioContext();
    if (c && c.state !== 'running' && c.resume) c.resume();
  }

  function addUnlock() {
    if (done.unlock) return;
    document.addEventListener('touchstart', unlockAudio, true);
    document.addEventListener('touchend', unlockAudio, true);
    document.addEventListener('mousedown', unlockAudio, true);
    document.addEventListener('keydown', unlockAudio, true);
    done.unlock = true;
  }

  var timer = setInterval(function () {
    try {
      addCss();
      if (!done.size) done.size = applyMode();
      addUnlock();
      patchAudio();
      patchVideo();
      patchTouch();
    } catch (e) {}
    if ((done.css && done.audio && done.video && done.touch && done.size) || Date.now() - started > 60000) {
      applyMode();
      clearInterval(timer);
    }
  }, 50);

  return {
    setMode: function (m) { mode = String(m || 'fit'); applyMode(); return mode; },
    pause: function () { var c = audioContext(); if (c && c.suspend) c.suspend(); return 'paused'; },
    resume: function () { unlockAudio(); return 'resumed'; }
  };
})();
