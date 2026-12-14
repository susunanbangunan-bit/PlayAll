// Perbaikan otomatis PlayAll untuk game RPG Maker MV/MZ & HTML5 di Android.
// - Layar penuh (stretch) tanpa merusak posisi sentuhan
// - Suara: MV memaksa file .m4a di HP, padahal game PC biasanya hanya punya .ogg
// - Video: MV memaksa .mp4 di HP, padahal game PC biasanya hanya punya .webm
window.PlayAllPatch = window.PlayAllPatch || (function () {
  var stretch = !!window.__PA_STRETCH;
  var done = { css: false, audio: false, video: false, touch: false, unlock: false };
  var started = Date.now();

  function addCss() {
    if (done.css || !document.head) return;
    var st = document.createElement('style');
    st.textContent =
      'html,body{margin:0;padding:0;background:#000;overflow:hidden;}' +
      'body.pa-stretch #GameCanvas,body.pa-stretch #GameVideo,body.pa-stretch #UpperCanvas,' +
      'body.pa-stretch #gameCanvas,body.pa-stretch #gameVideo{' +
      'position:absolute !important;left:0 !important;top:0 !important;right:0 !important;bottom:0 !important;' +
      'margin:0 !important;width:100vw !important;height:100vh !important;}';
    document.head.appendChild(st);
    done.css = true;
  }

  function applyClass() {
    if (document.body) document.body.classList.toggle('pa-stretch', stretch);
  }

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
      applyClass();
      addUnlock();
      patchAudio();
      patchVideo();
      patchTouch();
    } catch (e) {}
    if ((done.css && done.audio && done.video && done.touch && document.body) || Date.now() - started > 60000) {
      applyClass();
      clearInterval(timer);
    }
  }, 50);

  return {
    setStretch: function (b) { stretch = !!b; applyClass(); return stretch; },
    pause: function () { var c = audioContext(); if (c && c.suspend) c.suspend(); return 'paused'; },
    resume: function () { unlockAudio(); return 'resumed'; }
  };
})();
