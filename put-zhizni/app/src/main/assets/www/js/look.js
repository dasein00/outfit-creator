/* Оформление как в DASEIN: фон, плашки, скругление, шрифт, размер текста, иконки, «Мои оформления», файл оформления.
   Логика — в look-core.js (с тестами). Здесь: применение к странице и экран настроек «Оформление: расширенное». */
(function () {
  "use strict";
  const A = window.App, L = window.PzLook, { esc } = A;

  const cfg = () => { const p = A.db().profile; p.look = L.normalize(p.look); return p.look; };
  const saved = () => { const p = A.db().profile; return (p.looks = Array.isArray(p.looks) ? p.looks : []); };

  /* Применение: один <style>, его правила не действуют, пока включена праздничная тема (:not(.hol)). */
  A.lookApply = () => {
    let st = document.getElementById("pzLook");
    if (!st) { st = document.createElement("style"); st.id = "pzLook"; document.head.appendChild(st); }
    const c = cfg();
    st.textContent = L.css(c);
    document.documentElement.classList.toggle("noanim", !c.anim);
  };

  const set = (k, v, refresh) => { cfg()[k] = v; A.db().profile.look = L.normalize(cfg()); A.save(); A.lookApply(); if (refresh !== false) A.refresh(); };
  const reset = (title, keys, action) => keys.some((k) => !L.isDefault(cfg(), k)) ? '<button class="btn sm ghost" data-a="' + action + '">Как в теме</button>' : "";
  const head = (t, btn) => '<div class="row" style="justify-content:space-between;margin:2px 0 8px"><h3 style="margin:0">' + t + "</h3>" + (btn || "") + "</div>";
  const swatch = (c, on, act, v, title) => '<button class="lk-sw' + (on ? " on" : "") + '" data-a="' + act + '" data-v="' + v + '" title="' + esc(title) + '" aria-label="' + esc(title) + '" style="background:' + c + '"></button>';

  A.lookSettingsHtml = () => {
    const c = cfg(), dark = document.documentElement.dataset.theme === "dark", i = dark ? 2 : 1;
    const bad = c.text && !L.textOk(c, dark);
    let h = '<div class="card lk-prev nocollapse"><h3>Предпросмотр</h3><p class="small muted">Так выглядят плашки, текст и кнопки с вашими настройками.</p><div class="chips"><span class="chip on">Выбрано</span><span class="chip">Обычная</span></div><div class="btns" style="margin-top:8px"><button class="btn primary">Кнопка</button><button class="btn ghost">Вторая</button></div></div>';
    // Мои оформления
    const sv = saved();
    h += '<div class="card">' + head("Мои оформления", '<button class="btn sm" data-a="lkSave">Сохранить текущее</button>') +
      (sv.length ? '<div class="list">' + sv.map((s, n) => '<div class="item"><div class="tx"><b>' + esc(s.name) + '</b></div><button class="btn sm" data-a="lkUse" data-i="' + n + '">Применить</button><button class="icon-btn" data-a="lkDel" data-i="' + n + '" aria-label="Удалить">{{i:x}}</button></div>').join("") + "</div>" : '<p class="small muted">Настройте вид и нажмите «Сохранить текущее» — потом его можно включить одним нажатием.</p>') + "</div>";
    // Фон
    h += '<div class="card">' + head("Фон", reset("", ["bg", "fx", "velvet"], "lkResetBg")) +
      '<div class="lk-sws">' + L.BG.map((b, n) => swatch(n === 0 ? L.BASE[dark ? "dark" : "light"].bg : b[i], c.bg === n && c.fx !== "velvet", "lkBg", n, b[0])).join("") + "</div>" +
      '<p class="small muted" style="margin:10px 0 6px">Эффект</p>' + A.seg(L.FX, c.fx, "lkFx") +
      (c.fx === "velvet" ? '<p class="small muted" style="margin:4px 0 6px">«Глубокие» цвета</p><div class="lk-sws">' + L.VELVET.map((v, n) => swatch("linear-gradient(160deg," + v[i][0] + "," + v[i][1] + ")", c.velvet === n, "lkVel", n, v[0])).join("") + "</div>" : "") +
      "</div>";
    // Плашки
    h += '<div class="card">' + head("Плашки", reset("", ["card", "round"], "lkResetCard")) + A.seg(L.CARD, c.card, "lkCard") +
      '<label class="small muted" style="display:block;margin:10px 0 2px">Скругление: <b id="lkRv">' + c.round + '</b> px</label><input type="range" min="0" max="28" step="1" value="' + c.round + '" data-c="lkRound" data-live style="width:100%"></div>';
    // Текст
    h += '<div class="card">' + head("Текст и шрифт", reset("", ["text", "scale", "font", "contrast"], "lkResetText")) +
      '<div class="row" style="gap:10px;margin-bottom:8px"><span class="grow">Цвет текста</span><input type="color" data-c="lkText" value="' + (c.text || L.BASE[dark ? "dark" : "light"].ink).toLowerCase() + '" style="width:44px;height:36px;border:0;background:none"><button class="btn sm ghost" data-a="lkTextOff">Сброс</button></div>' +
      (bad ? '<div class="warn" style="margin-bottom:8px">Этот цвет плохо читается на выбранном фоне — показан стандартный. Выберите контрастнее.</div>' : "") +
      '<label class="switch"><input type="checkbox" data-c="lkContrast"' + (c.contrast ? " checked" : "") + "><span></span>Повышенная контрастность</label>" +
      '<label class="small muted" style="display:block;margin:8px 0 2px">Размер текста: <b id="lkSv">' + c.scale + '</b>%</label><input type="range" min="85" max="130" step="5" value="' + c.scale + '" data-c="lkScale" data-live style="width:100%">' +
      '<p class="small muted" style="margin:10px 0 6px">Шрифт</p><div class="chips">' + L.FONT.map((f) => '<button class="chip' + (c.font === f[0] ? " on" : "") + '" data-a="lkFont" data-v="' + f[0] + '">' + f[1] + "</button>").join("") + '</div><p class="small muted">Берутся шрифты, которые есть на телефоне, — набор может немного отличаться.</p></div>';
    // Иконки и анимация
    h += '<div class="card">' + head("Иконки и анимация", reset("", ["icons", "anim"], "lkResetIc")) + A.seg(L.ICONS, c.icons, "lkIcons") +
      '<label class="switch"><input type="checkbox" data-c="lkAnim"' + (c.anim ? " checked" : "") + "><span></span>Анимация переходов</label></div>";
    // Файл и сброс
    h += '<div class="card">' + head("Файл оформления") + '<p class="small muted">Сохраняет только настройки вида (без записей и личных данных). Можно перенести на другой телефон.</p><div class="btns"><button class="btn" data-a="lkExport">{{i:download}} Сохранить файл</button><button class="btn" data-a="lkImport">{{i:folder}} Загрузить файл</button></div>' +
      (L.isDefault(c) ? "" : '<button class="btn ghost" style="margin-top:8px" data-a="lkResetAll">Всё как в теме</button>') + "</div>";
    h += '<p class="small muted">Праздничные темы (Новый год, Хэллоуин) в сезон стоят поверх этих цветов; обычный вид возвращается сам.</p>';
    return h;
  };

  A.lookSettingsBind = (el) => {
    const keys = (ks) => () => { ks.forEach((k) => (cfg()[k] = L.DEFAULT[k])); A.db().profile.look = L.normalize(cfg()); A.save(); A.lookApply(); A.refresh(); };
    A.bind(el, {
      lkBg(b) { cfg().bg = +b.dataset.v; if (cfg().fx === "velvet") cfg().fx = "none"; set("bg", +b.dataset.v); },
      lkFx(b) { set("fx", b.dataset.v); },
      lkVel(b) { cfg().fx = "velvet"; set("velvet", +b.dataset.v); },
      lkCard(b) { set("card", b.dataset.v); },
      lkRound(b) { cfg().round = +b.value; el.querySelector("#lkRv").textContent = b.value; A.db().profile.look = L.normalize(cfg()); A.save(); A.lookApply(); },
      lkText(b) { set("text", b.value.toUpperCase()); },
      lkTextOff() { set("text", ""); },
      lkContrast(b) { set("contrast", b.checked); },
      lkScale(b) { cfg().scale = +b.value; el.querySelector("#lkSv").textContent = b.value; A.db().profile.look = L.normalize(cfg()); A.save(); A.lookApply(); },
      lkFont(b) { set("font", b.dataset.v); },
      lkIcons(b) { set("icons", b.dataset.v); },
      lkAnim(b) { set("anim", b.checked, false); },
      lkResetBg: keys(["bg", "fx", "velvet"]), lkResetCard: keys(["card", "round"]), lkResetText: keys(["text", "scale", "font", "contrast"]), lkResetIc: keys(["icons", "anim"]), lkResetAll: keys(Object.keys(L.DEFAULT)),
      lkSave() {
        A.formSheet("Сохранить оформление", [{ k: "name", label: "Название", type: "text", req: true }], { name: "" }, (o) => { saved().push({ id: "l" + Date.now().toString(36), name: o.name.trim().slice(0, 40), look: Object.assign({}, cfg()) }); A.save(); A.toast("Оформление сохранено"); A.refresh(); });
      },
      lkUse(b) { const s = saved()[+b.dataset.i]; if (!s) return; A.db().profile.look = L.normalize(s.look); A.save(); A.lookApply(); A.refresh(); },
      lkDel(b) { A.confirm("Удалить это оформление?", () => { saved().splice(+b.dataset.i, 1); A.save(); A.refresh(); }, "Удалить", true); },
      lkExport() { A.download("put-zhizni-look.json", "application/json", L.exportFile(cfg(), saved())); },
      async lkImport() {
        const txt = await A.pickFile(); if (!txt) return;
        const r = L.parseFile(txt); if (!r) return A.toast("Это не файл оформления");
        A.db().profile.look = r.look; r.saved.forEach((s) => saved().push({ id: "l" + Date.now().toString(36) + Math.random().toString(36).slice(2, 5), name: s.name, look: s.look }));
        A.save(); A.lookApply(); A.toast("Оформление загружено"); A.refresh();
      }
    });
  };
})();
