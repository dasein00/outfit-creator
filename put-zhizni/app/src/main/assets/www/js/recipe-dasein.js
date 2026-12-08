/* Рецепты по устройству DASEIN: строки каталога, черновики, шаги с таймерами, оценка. Вид — «Пути жизни». */
(function () {
  const A = window.App, esc = A.esc || ((s) => String(s == null ? "" : s).replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c])));
  const db = () => A.db();

  /* ---- строка каталога ---- */
  A.recipeRowHtml = (x) => {
    const m = A.recipeMacros(x), fav = db().favs[x.id], arch = A.recArchived && A.recArchived()[x.id];
    const tags = (x.tags || []).filter((t) => !/ кухня$/.test(t)).slice(0, 3).map((t) => "#" + esc(t)).join(" ");
    return '<div class="rrow"><a class="rr-th" href="#/recipes/r/' + x.id + '">' + A.recipeThumb(x, "thumb") + '</a><a class="rr-b" href="#/recipes/r/' + x.id + '"><b>' + esc(x.name) + "</b><span>" +
      ((+x.prep || 0) + (+x.cook || 0)) + " мин · " + (x.servings || 1) + " порц. · " + m.kcal + " ккал</span><span>Б " + Math.round(m.p) + " · Ж " + Math.round(m.f) + " · У " + Math.round(m.c) + "</span>" + (tags ? '<span class="rr-t">' + tags + "</span>" : "") + "</a>" +
      '<div class="rr-a"><button class="icon-btn" data-a="rfav" data-id="' + x.id + '" style="color:' + (fav ? "var(--gold)" : "var(--ink2)") + '" aria-label="Избранное">{{i:' + (fav ? "star" : "star-off") + '}}</button><button class="icon-btn" data-a="rarch" data-id="' + x.id + '" aria-label="' + (arch ? "Вернуть" : "В архив") + '">{{i:' + (arch ? "rotate-ccw" : "archive") + "}}</button></div></div>";
  };

  /* ---- черновики ---- */
  const drafts = () => (db().recipeDrafts = db().recipeDrafts || []);
  A.recipeDraftAdd = (recipe, src) => { drafts().unshift({ id: "d" + Date.now().toString(36), ts: Date.now(), src: src || "", recipe }); A.save(); };
  A.recipeDraftsHtml = () => {
    const L = drafts();
    if (!L.length) return A.empty("Черновиков нет. Сюда попадают рецепты, разобранные из текста или Instagram, пока вы их не проверили и не сохранили.");
    return '<div class="small muted" style="margin-bottom:8px">Проверьте рецепт и сохраните — он перейдёт в каталог.</div>' + L.map((d) => '<div class="rrow"><div class="rr-th">' + A.recipeThumb(d.recipe, "thumb") + '</div><a class="rr-b" data-a="dOpen" data-id="' + d.id + '"><b>' + esc(d.recipe.name || "Без названия") + "</b><span>" + (d.recipe.ingr || []).length + " ингр. · " + (d.recipe.steps || []).length + " шагов</span><span>" + new Date(d.ts).toLocaleDateString("ru-RU") + '</span></a><div class="rr-a"><button class="icon-btn" data-a="dDel" data-id="' + d.id + '" aria-label="Удалить">{{i:x}}</button></div></div>').join("");
  };
  A.recipeDraftHandlers = () => ({
    dOpen(b) { const d = drafts().find((x) => x.id === b.dataset.id); if (!d) return; A.edit.recipe(d.recipe, { copy: true, suffix: "", draftId: d.id, onSaved() { db().recipeDrafts = drafts().filter((x) => x.id !== d.id); A.save(); } }); },
    dDel(b) { A.confirm("Удалить черновик?", () => { db().recipeDrafts = drafts().filter((x) => x.id !== b.dataset.id); A.save(); A.refresh(); }, "Удалить", true); },
  });

  /* ---- шаги с отметкой и таймерами ---- */
  const done = () => (A._stepsDone = A._stepsDone || {});
  const timers = () => (A._stepTimers = A._stepTimers || {});
  const fmt = (s) => Math.floor(s / 60) + ":" + String(s % 60).padStart(2, "0");
  A.recipeStepsHtml = (rc) => {
    const st = rc.steps || [], dn = done()[rc.id] || {}, R = window.PzRecipeImport;
    if (!st.length) return '<div class="card"><h3>Приготовление</h3><p class="small muted">Шаги не добавлены</p></div>';
    return '<div class="card"><h3>Приготовление</h3><div class="small muted" style="margin-bottom:6px">Нажмите на шаг, чтобы отметить его выполненным.</div>' + st.map((s, i) => {
      const mn = R ? R.stepMinutes(s) : 0, key = rc.id + ":" + i, tm = timers()[key];
      return '<div class="rstep' + (dn[i] ? " done" : "") + '" data-a="stepDone" data-i="' + i + '"><div class="rs-n">' + (dn[i] ? "{{i:check}}" : i + 1) + '</div><div class="rs-t">' + esc(s) + "</div>" +
        (mn ? '<button class="btn sm' + (tm ? " primary" : "") + '" data-a="stepTimer" data-i="' + i + '" data-m="' + mn + '" data-tm="' + key + '">{{i:timer}} ' + (tm ? fmt(Math.max(0, Math.round((tm.end - Date.now()) / 1000))) : mn + " мин") + "</button>" : "") + "</div>";
    }).join("") + "</div>";
  };
  const tick = () => {
    const T = timers(), keys = Object.keys(T);
    keys.forEach((k) => {
      const t = T[k], left = Math.round((t.end - Date.now()) / 1000), el = document.querySelector('[data-tm="' + k + '"]');
      if (left <= 0) { clearInterval(t.iv); delete T[k]; A.toast("Таймер: " + t.name + " — время вышло"); try { navigator.vibrate && navigator.vibrate([300, 150, 300]); } catch (e) {} if (el) el.innerHTML = "{{i:timer}} " + t.m + " мин"; if (el) el.classList.remove("primary"); if (window.A_icons) {} A.refresh(); }
      else if (el) { const sv = el.firstElementChild ? el.firstElementChild.outerHTML : ""; el.innerHTML = sv + " " + fmt(left); }
    });
  };
  A.recipeStepHandlers = (rc) => ({
    stepDone(b, e) { if (e && e.target && e.target.closest("[data-a=stepTimer]")) return; const d = (done()[rc.id] = done()[rc.id] || {}); d[b.dataset.i] = !d[b.dataset.i]; b.classList.toggle("done", !!d[b.dataset.i]); const n = b.querySelector(".rs-n"); if (n) n.textContent = d[b.dataset.i] ? "✓" : +b.dataset.i + 1; },
    stepTimer(b, e) {
      if (e && e.stopPropagation) e.stopPropagation();
      const key = b.dataset.tm, T = timers();
      if (T[key]) { clearInterval(T[key].iv); delete T[key]; A.refresh(); return; }
      const m = +b.dataset.m; T[key] = { end: Date.now() + m * 60000, m, name: "шаг " + (+b.dataset.i + 1) + " — " + rc.name, iv: setInterval(tick, 1000) };
      try { navigator.wakeLock && navigator.wakeLock.request("screen").catch(() => {}); } catch (e2) {}
      A.toast("Таймер на " + m + " мин запущен"); A.refresh();
    },
  });

  /* ---- оценка ---- */
  A.recipeRatingHtml = (rc) => {
    const v = (db().recRating || {})[rc.id] || 0;
    return '<div class="card nocollapse"><h3>Моя оценка</h3><div class="stars">' + [1, 2, 3, 4, 5].map((n) => '<button class="icon-btn" data-a="rate" data-v="' + n + '" style="color:' + (n <= v ? "var(--gold)" : "var(--ink2)") + '" aria-label="' + n + '">{{i:' + (n <= v ? "star" : "star-off") + "}}</button>").join("") + "</div></div>";
  };
  A.recipeRatingHandlers = (rc) => ({ rate(b) { const r = (db().recRating = db().recRating || {}), v = +b.dataset.v; if (r[rc.id] === v) delete r[rc.id]; else r[rc.id] = v; A.save(); A.refresh(); } });
})();
