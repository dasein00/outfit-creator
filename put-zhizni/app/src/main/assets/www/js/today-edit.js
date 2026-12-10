/* Редактор главной страницы «Сегодня»: переставить плашки, убрать, добавить, отменить шаг, «Сохранить» / «Отмена».
   Правки идут в черновик; в профиль (p.cards, p.hidden) попадают только по «Сохранить». */
(function () {
  "use strict";
  const A = window.App, { esc } = A;
  let D = null; // { cards, hidden, hist: [], dirty }

  const names = () => A.CARD_NAMES || {};
  const known = () => Object.keys(A.TODAY_CARDS || {});
  A.todayEditing = () => !!D;

  const snap = () => D.hist.push(JSON.stringify([D.cards, D.hidden]));
  A.todayEditStart = () => {
    const p = A.db().profile;
    const cards = p.cards.filter((k) => known().includes(k));
    const hidden = p.hidden.filter((k) => known().includes(k));
    known().forEach((k) => { if (!cards.includes(k)) { cards.push(k); hidden.push(k); } });
    D = { cards, hidden: hidden.filter((k, i, a) => a.indexOf(k) === i), hist: [], dirty: false };
    A.go("today?edit=1");
  };
  const leave = () => { D = null; A.go("today", true); };

  A.todayEditHtml = (d, day) => {
    if (!D) D = { cards: A.db().profile.cards.slice(), hidden: A.db().profile.hidden.slice(), hist: [], dirty: false };
    const C = A.TODAY_CARDS, vis = D.cards.filter((k) => !D.hidden.includes(k));
    let h = '<div class="card te-head nocollapse"><h3>Редактирование главной</h3><p class="small muted">Перетащите плашку за ⠿ или нажмите ↑ ↓, ✕ убирает плашку, внизу — добавление убранных. Пока не нажато «Сохранить», ничего не меняется.</p><button class="btn sm" data-a="teCompact">' + (A._teCompact ? "Показать содержимое плашек" : "Свернуть содержимое (удобнее двигать)") + '</button></div>';
    vis.forEach((k, i) => {
      let body = ""; try { body = C[k](d, day) || ""; } catch (e) { body = '<p class="small muted">Предпросмотр недоступен</p>'; }
      h += '<div class="te-card' + (A._teCompact ? " te-compact" : "") + '"><div class="te-bar"><span class="te-grip" data-k="' + k + '" aria-label="Перетащить">⠿</span><b class="grow">' + esc(names()[k] || k) + '</b><button class="icon-btn" data-a="teUp" data-k="' + k + '" aria-label="Выше"' + (i === 0 ? " disabled" : "") + '>↑</button><button class="icon-btn" data-a="teDown" data-k="' + k + '" aria-label="Ниже"' + (i === vis.length - 1 ? " disabled" : "") + '>↓</button><button class="icon-btn" data-a="teDel" data-k="' + k + '" aria-label="Убрать плашку">✕</button></div><div class="te-body">' + body + "</div></div>";
    });
    if (!vis.length) h += '<div class="card"><p class="small muted">Все плашки убраны. Добавьте нужные ниже.</p></div>';
    const hid = D.cards.filter((k) => D.hidden.includes(k));
    h += '<div class="card nocollapse"><h3>Добавить плашку</h3>' + (hid.length ? '<div class="list">' + hid.map((k) => '<div class="item"><div class="tx"><b>' + esc(names()[k] || k) + '</b></div><button class="btn sm" data-a="teAdd" data-k="' + k + '">+ Добавить</button></div>').join("") + "</div>" : '<p class="small muted">Все плашки уже на главной.</p>') + "</div>";
    h += '<div class="te-foot"><button class="btn ghost" data-a="teUndo"' + (D.hist.length ? "" : " disabled") + '>↶ Шаг назад</button><button class="btn ghost" data-a="teReset">Как было изначально</button><button class="btn" data-a="teCancel">Отмена</button><button class="btn primary" data-a="teSave">Сохранить</button></div>';
    return h;
  };

  const move = (k, dir) => {
    const vis = D.cards.filter((x) => !D.hidden.includes(x)), i = vis.indexOf(k), j = i + dir;
    if (i < 0 || j < 0 || j >= vis.length) return;
    snap(); const a = D.cards.indexOf(vis[i]), b = D.cards.indexOf(vis[j]); [D.cards[a], D.cards[b]] = [D.cards[b], D.cards[a]]; D.dirty = true;
  };
  A.todayEditHandlers = () => ({
    teCompact() { A._teCompact = !A._teCompact; A.refresh(); },
    teUp(b) { move(b.dataset.k, -1); A.refresh(); },
    teDown(b) { move(b.dataset.k, 1); A.refresh(); },
    teDel(b) { snap(); D.hidden.push(b.dataset.k); D.dirty = true; A.refresh(); },
    teAdd(b) { snap(); D.hidden = D.hidden.filter((x) => x !== b.dataset.k); D.cards = D.cards.filter((x) => x !== b.dataset.k); D.cards.push(b.dataset.k); D.dirty = true; A.refresh(); A.toast("Плашка добавлена в конец главной"); },
    teUndo() { const s = D.hist.pop(); if (!s) return; [D.cards, D.hidden] = JSON.parse(s); D.dirty = D.hist.length > 0; A.refresh(); },
    teReset() { A.confirm("Вернуть порядок и набор плашек, как в приложении по умолчанию?", () => { snap(); const def = A.seed().profile; D.cards = def.cards.filter((k) => known().includes(k)); known().forEach((k) => { if (!D.cards.includes(k)) D.cards.push(k); }); D.hidden = D.cards.filter((k) => !def.cards.includes(k)); D.dirty = true; A.refresh(); }, "Вернуть"); },
    teCancel() { if (!D.dirty) return leave(); A.confirm("Отменить все изменения главной?", leave, "Отменить изменения", true); },
    teSave() { const p = A.db().profile; p.cards = D.cards.slice(); p.hidden = D.hidden.slice(); A.save(); A.toast("Главная сохранена"); leave(); }
  });

  /* перетаскивание за ручку ⠿ */
  let drag = null;
  const scroller = (n) => { for (; n && n !== document.body; n = n.parentElement) { const o = getComputedStyle(n).overflowY; if ((o === "auto" || o === "scroll") && n.scrollHeight > n.clientHeight) return n; } return document.scrollingElement; };
  document.addEventListener("pointerdown", (e) => {
    const g = e.target.closest && e.target.closest(".te-grip"); if (!g || !D) return;
    const card = g.closest(".te-card"); e.preventDefault();
    drag = { k: g.dataset.k, card, y0: e.clientY, sc: scroller(card), s0: 0, y: e.clientY }; drag.s0 = drag.sc ? drag.sc.scrollTop : 0;
    card.classList.add("te-drag"); try { g.setPointerCapture(e.pointerId); } catch (_) {}
    drag.iv = setInterval(() => { if (!drag || !drag.sc) return; const edge = 90, vh = window.innerHeight; if (drag.y < edge + 50) drag.sc.scrollTop -= 12; else if (drag.y > vh - edge - 60) drag.sc.scrollTop += 12; place(); }, 16);
  });
  const place = () => { if (drag) drag.card.style.transform = "translateY(" + (drag.y - drag.y0 + (drag.sc ? drag.sc.scrollTop - drag.s0 : 0)) + "px)"; };
  document.addEventListener("pointermove", (e) => { if (!drag) return; drag.y = e.clientY; place(); });
  const end = (e, ok) => {
    if (!drag) return; const d = drag; drag = null; clearInterval(d.iv); d.card.style.transform = ""; d.card.classList.remove("te-drag");
    if (ok) {
      let idx = 0; document.querySelectorAll(".te-card").forEach((c) => { if (c !== d.card) { const r = c.getBoundingClientRect(); if (r.top + r.height / 2 < e.clientY) idx++; } });
      const vis = D.cards.filter((x) => !D.hidden.includes(x)), from = vis.indexOf(d.k);
      if (idx !== from) { snap(); const others = vis.filter((x) => x !== d.k); D.cards = D.cards.filter((x) => x !== d.k); const ref = others[idx]; D.cards.splice(ref ? D.cards.indexOf(ref) : D.cards.length, 0, d.k); D.dirty = true; }
    }
    A.refresh();
  };
  document.addEventListener("pointerup", (e) => end(e, true));
  document.addEventListener("pointercancel", (e) => end(e, false));
})();
