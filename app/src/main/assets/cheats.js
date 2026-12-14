// Menu cheat PlayAll untuk game RPG Maker MV & MZ.
// Disuntikkan ke dalam game lewat WebView. Hanya untuk game offline/single-player.
window.PlayAllCheat = window.PlayAllCheat || (function () {
  var state = { god: false, through: false, noEncounter: false, patched: false };
  var NOT_READY = 'Masuk ke dalam game dulu (jangan di layar judul / menu awal).';

  function inGame() {
    return typeof $gameParty !== 'undefined' && $gameParty &&
      typeof $gameParty.members === 'function' && $gameParty.members().length > 0 &&
      typeof $gamePlayer !== 'undefined' && $gamePlayer;
  }

  function num(v, def) {
    v = Number(v);
    return isFinite(v) ? Math.floor(v) : def;
  }

  // Pasang "kait" sekali saja untuk fitur yang bisa dinyalakan/dimatikan.
  function patch() {
    if (state.patched || typeof Game_Action === 'undefined') return;

    var hpDamage = Game_Action.prototype.executeHpDamage;
    Game_Action.prototype.executeHpDamage = function (target, value) {
      if (state.god && target && target.isActor() && value > 0) value = 0;
      return hpDamage.call(this, target, value);
    };

    var mpDamage = Game_Action.prototype.executeMpDamage;
    Game_Action.prototype.executeMpDamage = function (target, value) {
      if (state.god && target && target.isActor() && value > 0) value = 0;
      return mpDamage.call(this, target, value);
    };

    var floorDamage = Game_Actor.prototype.executeFloorDamage;
    Game_Actor.prototype.executeFloorDamage = function () {
      if (!state.god) floorDamage.call(this);
    };

    var regenHp = Game_Battler.prototype.regenerateHp;
    Game_Battler.prototype.regenerateHp = function () {
      var before = this.hp;
      regenHp.call(this);
      if (state.god && this.isActor() && this.hp < before) this.setHp(before);
    };

    var canEncounter = Game_Player.prototype.canEncounter;
    Game_Player.prototype.canEncounter = function () {
      return state.noEncounter ? false : canEncounter.call(this);
    };

    var isThrough = Game_Player.prototype.isThrough;
    Game_Player.prototype.isThrough = function () {
      return state.through || isThrough.call(this);
    };

    state.patched = true;
  }

  function onOff(v) { return v ? 'ON' : 'OFF'; }

  return {
    gold: function (n) {
      if (!inGame()) return NOT_READY;
      $gameParty.gainGold(num(n, 0));
      return 'Uang sekarang: ' + $gameParty.gold();
    },

    level: function (n) {
      if (!inGame()) return NOT_READY;
      n = num(n, 1);
      var out = [];
      $gameParty.members().forEach(function (a) {
        a.changeLevel(Math.max(1, Math.min(a.level + n, a.maxLevel())), false);
        a.recoverAll();
        out.push(a.name() + ' Lv' + a.level);
      });
      return out.join(', ');
    },

    stats: function (n) {
      if (!inGame()) return NOT_READY;
      n = num(n, 50);
      $gameParty.members().forEach(function (a) {
        a.addParam(0, n * 10); // HP maks
        a.addParam(1, n * 10); // MP maks
        for (var i = 2; i <= 7; i++) a.addParam(i, n); // ATK DEF MAT MDF AGI LUK
        a.recoverAll();
      });
      return 'Stat semua anggota party +' + n + ' (HP/MP +' + (n * 10) + ')';
    },

    heal: function () {
      if (!inGame()) return NOT_READY;
      $gameParty.members().forEach(function (a) { a.recoverAll(); });
      return 'HP & MP party penuh';
    },

    items: function () {
      if (!inGame()) return NOT_READY;
      var total = 0;
      // Hanya item biasa (bukan key item) supaya alur cerita tidak rusak.
      $dataItems.forEach(function (it) {
        if (it && it.name && it.itypeId === 1) { $gameParty.gainItem(it, 99); total++; }
      });
      $dataWeapons.forEach(function (it) {
        if (it && it.name) { $gameParty.gainItem(it, 1); total++; }
      });
      $dataArmors.forEach(function (it) {
        if (it && it.name) { $gameParty.gainItem(it, 1); total++; }
      });
      return total + ' jenis item, senjata & armor ditambahkan';
    },

    god: function () {
      if (!inGame()) return NOT_READY;
      patch();
      state.god = !state.god;
      return 'God mode: ' + onOff(state.god);
    },

    through: function () {
      if (!inGame()) return NOT_READY;
      patch();
      state.through = !state.through;
      return 'Tembus tembok: ' + onOff(state.through);
    },

    noEncounter: function () {
      if (!inGame()) return NOT_READY;
      patch();
      state.noEncounter = !state.noEncounter;
      return 'Tanpa musuh acak: ' + onOff(state.noEncounter);
    },

    setVar: function (id, value) {
      if (!inGame()) return NOT_READY;
      id = num(id, 0);
      if (id <= 0) return 'Nomor variabel tidak valid';
      $gameVariables.setValue(id, num(value, 0));
      var label = ($dataSystem.variables && $dataSystem.variables[id]) || '';
      return 'Variabel #' + id + (label ? ' (' + label + ')' : '') + ' = ' + $gameVariables.value(id);
    },

    setSwitch: function (id, on) {
      if (!inGame()) return NOT_READY;
      id = num(id, 0);
      if (id <= 0) return 'Nomor switch tidak valid';
      $gameSwitches.setValue(id, !!on);
      var label = ($dataSystem.switches && $dataSystem.switches[id]) || '';
      return 'Switch #' + id + (label ? ' (' + label + ')' : '') + ' = ' + onOff($gameSwitches.value(id));
    },

    status: function () {
      return 'God: ' + onOff(state.god) + ' | Tembus: ' + onOff(state.through) +
        ' | Tanpa musuh: ' + onOff(state.noEncounter);
    }
  };
})();
