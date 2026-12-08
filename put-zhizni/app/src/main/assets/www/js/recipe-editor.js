/* Редактор рецепта по шагам (устройство DASEIN, вид «Пути жизни»): Главное → Ингредиенты → Шаги → Порции и КБЖУ → Готово.
   ИИ-кнопка на первом шаге заполняет все поля из текста/ссылки. Состояние — в A._re, поля пишутся сразу при вводе. */
(function () {
  "use strict";
  const A = window.App, { esc } = A, U = () => A._rcu;
  const STEPS = ["Главное", "Ингредиенты", "Шаги", "Порции и КБЖУ", "Готово"];
  const drafts = () => (A.db().recipeDrafts = A.db().recipeDrafts || []);
  const mac = (r) => A.recipeMacros(r);

  A.recipeAddMenu = () => A.edit.recipe();

  A.edit.recipe = (r0, opts = {}) => {
    const isNew = !r0 || r0.builtin || opts.copy;
    const r = r0 ? JSON.parse(JSON.stringify(r0)) : { name: "", cat: "Обеды", tags: [], meals: ["lunch"], prep: 10, cook: 20, diff: 1, servings: 2, ingr: [], steps: [], tips: "", notes: "" };
    if (isNew && r0) { delete r.builtin; r.id = null; r.name = r.name + (opts.suffix != null ? opts.suffix : r0.builtin ? " (моя версия)" : " (копия)"); if (r0.img && !r.photo) r.img = r0.img; }
    if (!r.id) r.id = A.uid();
    r.ingr = (r.ingr || []).map(U().norm); r.steps = r.steps || []; r.tags = r.tags || []; r.meals = r.meals || [];
    A._re = { r, opts, isNew, step: 1 };
    A.go("recipeedit");
  };

  const chip = (a, v, label, on) => '<button type="button" class="chip' + (on ? " on" : "") + '" data-a="' + a + '" data-v="' + esc(v) + '">' + label + "</button>";
  const field = (label, inner) => '<div class="fld full"><label>' + label + "</label>" + inner + "</div>";

  function body(S) {
    const r = S.r, u = U();
    if (S.step === 1) {
      return '<button class="btn primary" data-a="ai" style="width:100%;margin-bottom:12px">{{i:sparkles}} Рецепт из видео, Instagram или по ссылке</button>' +
        '<div class="card nocollapse"><div class="form">' + field("Название", '<input data-f="name" value="' + esc(r.name) + '" placeholder="Название">') + "</div>" +
        '<div id="rePh" style="margin-top:10px">' + (r.photo || r.img ? A.recipeThumb(r, "thumb") : "") + '</div><div class="btns" style="margin-top:8px"><button class="btn sm" data-a="photo">{{i:camera}} ' + (r.photo ? "Заменить фото" : "Своё фото") + "</button>" + (r.photo ? '<button class="btn sm ghost" data-a="photoDel">Убрать</button>' : "") + "</div></div>" +
        A.recipeVideosHtml(r) +
        '<div class="card nocollapse"><h3>Категория</h3><div class="chips">' + u.CATS.map((c) => chip("cat", c, c, r.cat === c)).join("") + '</div></div>' +
        '<div class="card nocollapse"><h3>Приём пищи</h3><div class="chips">' + u.SLOTS.map((s) => chip("meal", s[0], s[1], r.meals.includes(s[0]))).join("") + "</div></div>";
    }
    if (S.step === 2) {
      const list = r.ingr;
      return '<div class="card nocollapse"><h3>Ингредиенты</h3>' + (list.length ? "" : '<p class="small muted">Добавьте ингредиенты из базы продуктов — КБЖУ посчитается само. Или вернитесь на шаг 1 и нажмите кнопку с ИИ.</p>') +
        list.map((i, k) => '<div class="row" style="gap:6px;margin:6px 0;flex-wrap:nowrap"><div class="grow small" style="min-width:0"><b>' + esc(i.name) + '</b><br><span class="muted">' + Math.round(i.kcal || 0) + " ккал/100 г · " + u.gFmt(+i.g || 0) + ' г</span></div><input type="number" inputmode="decimal" data-am="' + k + '" value="' + esc(i.amount) + '" style="width:66px"><select data-un="' + k + '" style="width:86px">' + u.UNITS.map((x) => "<option" + (x === i.unit ? " selected" : "") + ">" + x + "</option>").join("") + '</select><button type="button" class="icon-btn" data-a="ingDel" data-i="' + k + '" aria-label="Убрать">{{i:x}}</button></div>').join("") +
        '<div class="fld full" style="margin-top:8px"><input id="iq" placeholder="Добавить: поиск в базе продуктов" autocomplete="off"><div id="il" class="list" style="max-height:240px;overflow:auto"></div></div></div>';
    }
    if (S.step === 3) {
      return '<div class="card nocollapse"><h3>Шаги приготовления</h3>' + (r.steps.length ? "" : '<p class="small muted">Добавьте первый шаг.</p>') +
        r.steps.map((s, i) => '<div class="re-st"><div class="rs-n">' + (i + 1) + '</div><textarea data-st="' + i + '" rows="3">' + esc(s) + '</textarea><div class="re-sa"><button class="icon-btn" data-a="stUp" data-i="' + i + '" aria-label="Выше" style="transform:rotate(180deg)">{{i:chevron-down}}</button><button class="icon-btn" data-a="stDn" data-i="' + i + '" aria-label="Ниже">{{i:chevron-down}}</button><button class="icon-btn" data-a="stDel" data-i="' + i + '" aria-label="Удалить">{{i:x}}</button></div></div>').join("") +
        '<button class="btn sm" data-a="stAdd">+ Шаг</button></div>' +
        '<div class="card nocollapse"><div class="form">' + field("Советы и трюки", '<textarea data-f="tips" rows="2">' + esc(r.tips || "") + "</textarea>") + field("Заметки", '<textarea data-f="notes" rows="2">' + esc(r.notes || "") + "</textarea>") + "</div></div>";
    }
    if (S.step === 4) {
      const tot = A._rcu.macrosOf(r.ingr.map((i) => Object.assign({}, i))), n = Math.max(1, +r.servings || 1);
      return '<div class="card nocollapse"><div class="form">' +
        field("Порций", '<input type="number" inputmode="decimal" data-f="servings" data-n="1" value="' + esc(r.servings) + '">') +
        '<div class="fld"><label>Подготовка, мин</label><input type="number" inputmode="numeric" data-f="prep" data-n="1" value="' + esc(r.prep) + '"></div><div class="fld"><label>Готовка, мин</label><input type="number" inputmode="numeric" data-f="cook" data-n="1" value="' + esc(r.cook) + "\"></div></div>" +
        '<h3 style="margin-top:12px">Сложность</h3><div class="chips">' + u.DIFF.map((d, k) => chip("diff", k + 1, d, (+r.diff || 1) === k + 1)).join("") + "</div>" +
        '<div class="form" style="margin-top:12px">' + field("Теги (через запятую)", '<input data-f="tagsStr" value="' + esc(r.tags.join(", ")) + '" placeholder="быстро, высокобелковые, грузинская кухня">') + "</div></div>" +
        '<div class="card peach nocollapse"><h3>КБЖУ</h3><div class="grid3"><div class="stat"><small>На порцию</small><b id="reK">' + mac(r).kcal + ' ккал</b></div><div class="stat"><small>Б · Ж · У</small><b style="font-size:14px" id="reB">' + Math.round(mac(r).p) + " · " + Math.round(mac(r).f) + " · " + Math.round(mac(r).c) + '</b></div><div class="stat"><small>Вес порции</small><b id="reW">' + Math.round((tot.g || 0) / n) + ' г</b></div></div><p class="small muted" style="margin-top:6px">Вес всех ингредиентов: ' + Math.round(tot.g || 0) + " г.</p></div>";
    }
    const m = mac(r), flt = !r.name.trim();
    return '<div class="card nocollapse"><h2 style="font-size:20px">' + esc(r.name || "Без названия") + '</h2><div class="small muted">' + esc(r.cat) + " · " + ((+r.prep || 0) + (+r.cook || 0)) + " мин · " + (r.servings || 1) + " порц.</div>" + (r.photo || r.img ? '<div style="margin-top:8px">' + A.recipeThumb(r, "thumb") + "</div>" : "") +
      '<div class="grid3" style="margin-top:10px"><div class="stat"><small>Ингредиентов</small><b>' + r.ingr.length + '</b></div><div class="stat"><small>Шагов</small><b>' + r.steps.length + '</b></div><div class="stat"><small>Ккал/порц.</small><b>' + m.kcal + "</b></div></div>" + (flt ? '<div class="warn" style="margin-top:8px">Укажите название на шаге 1.</div>' : "") + (!r.ingr.length ? '<div class="warn" style="margin-top:8px">Нет ингредиентов — КБЖУ будет нулевым.</div>' : "") + "</div>" +
      (!S.isNew ? '<button class="btn danger ghost" data-a="del" style="width:100%">Удалить рецепт</button>' : "");
  }

  A.view("recipeedit", {
    title: () => (A._re && !A._re.isNew ? "Рецепт" : "Новый рецепт"), tab: "more",
    render() {
      const S = A._re;
      if (!S) { setTimeout(() => A.go("recipes", true), 0); return ""; }
      const m = mac(S.r), n = S.step;
      let h = '<div class="re-top"><span class="small muted" style="letter-spacing:.08em">ШАГ ' + n + " ИЗ 5</span><span class=\"re-k\" id=\"reKc\">" + m.kcal + " ккал/порц.</span></div>";
      h += '<div class="re-steps">' + STEPS.map((t, i) => '<button class="re-dot' + (i + 1 === n ? " on" : i + 1 < n ? " ok" : "") + '" data-a="goStep" data-v="' + (i + 1) + '"><i>' + (i + 1) + "</i><span>" + t + "</span></button>").join("") + "</div>";
      h += body(S);
      h += '<div class="re-nav">' + (n === 1 ? '<button class="btn" data-a="toDraft">В черновики</button>' : '<button class="btn" data-a="prev">Назад</button>') + (n < 5 ? '<button class="btn primary" data-a="next">Далее</button>' : '<button class="btn primary" data-a="save">Сохранить рецепт</button>') + "</div>";
      return h;
    },
    bind(el) {
      const S = A._re; if (!S) return;
      const r = S.r, u = U(), regram = (i) => { const pr = A.product(i.name); i.g = A.gramsOf(+i.amount || 0, i.unit, pr ? pr.gpu : 0); };
      A.hydratePhotos(el);
      const live = () => { const m = mac(r), e = el.querySelector("#reKc"); if (e) e.textContent = m.kcal + " ккал/порц."; const k = el.querySelector("#reK"); if (k) { k.textContent = m.kcal + " ккал"; el.querySelector("#reB").textContent = Math.round(m.p) + " · " + Math.round(m.f) + " · " + Math.round(m.c); } };
      const go = (n) => { S.step = n; A.refresh(); window.scrollTo && window.scrollTo(0, 0); };
      el.addEventListener("input", (e) => {
        const t = e.target;
        if (t.dataset.f) { if (t.dataset.f === "tagsStr") r.tags = t.value.split(",").map((x) => x.trim()).filter(Boolean); else r[t.dataset.f] = t.dataset.n ? A.num(t.value, 0) : t.value; live(); }
        else if (t.dataset.st != null) r.steps[+t.dataset.st] = t.value;
        else if (t.dataset.am != null) { const i = r.ingr[+t.dataset.am]; i.amount = A.num(t.value, 0); regram(i); live(); }
      });
      el.addEventListener("change", (e) => { const t = e.target; if (t.dataset.un != null) { const i = r.ingr[+t.dataset.un]; i.unit = t.value; regram(i); A.refresh(); } });
      const q = el.querySelector("#iq"), l = el.querySelector("#il");
      if (q) {
        const src = () => (window.DASEIN_PRODUCTS || []).concat(A.col("foods").map((f) => ({ name: f.name, cat: "Другое", kcal: f.kcal, p: f.p, f: f.f, c: f.c, fib: f.fib || 0, gpu: 0 })));
        q.addEventListener("input", () => {
          const s = q.value.trim().toLowerCase(); if (!s) { l.innerHTML = ""; return; }
          const seen = {}; const res = src().filter((x) => x.name.toLowerCase().includes(s) && !seen[x.name] && (seen[x.name] = 1)).slice(0, 15);
          l.innerHTML = res.map((x, k) => '<div class="item" data-k="' + k + '" style="min-height:38px;padding:4px 2px"><div class="tx"><b>' + esc(x.name) + "</b><small>" + x.kcal + " ккал · Б " + x.p + " Ж " + x.f + " У " + x.c + " · " + esc(x.cat) + "</small></div></div>").join("") + '<div class="item" data-new="1" style="min-height:38px"><div class="tx"><b>+ «' + esc(q.value.trim()) + '» вручную</b><small>без КБЖУ</small></div></div>';
          l._res = res;
        });
        l.addEventListener("click", (e) => { const it = e.target.closest("[data-k],[data-new]"); if (!it) return; const x = it.dataset.new ? { name: q.value.trim(), kcal: 0, p: 0, f: 0, c: 0, fib: 0, cat: "Другое" } : l._res[+it.dataset.k]; const unit = x.gpu > 0 ? "шт" : "г"; const ni = { name: x.name, amount: unit === "шт" ? 1 : 100, unit, g: 0, kcal: x.kcal, p: x.p, f: x.f, c: x.c, fib: x.fib || 0, cat: u.shopCat(x.cat) }; regram(ni); r.ingr.push(ni); A.refresh(); });
      }
      const save = (toDraft) => {
        r.name = (r.name || "").trim(); r.steps = r.steps.map((x) => x.trim()).filter(Boolean); r.servings = Math.max(1, +r.servings || 1); r.diff = +r.diff || 1;
        if (toDraft) {
          const d = S.opts.draftId && drafts().find((x) => x.id === S.opts.draftId);
          if (d) { d.recipe = r; d.ts = Date.now(); } else { A.recipeDraftAdd(r); S.opts.draftId = drafts()[0].id; }
          A.save(); A.toast("Сохранено в черновики"); A._re = null; return A.go("recipes/drafts", true);
        }
        if (!r.name) { A.toast("Укажите название"); return go(1); }
        A.upsert("recipes", r); if (S.opts.onSaved) S.opts.onSaved(r); A.toast("Рецепт сохранён"); A._re = null; A.go("recipes/r/" + r.id, true);
      };
      A.bind(el, {
        ...A.recipeVideoHandlers(r),
        goStep(b) { go(+b.dataset.v); }, next() { go(Math.min(5, S.step + 1)); }, prev() { go(Math.max(1, S.step - 1)); },
        save() { save(false); }, toDraft() { if (!r.name.trim() && !r.ingr.length && !r.steps.length) { A._re = null; return A.go("recipes", true); } save(true); },
        cat(b) { r.cat = b.dataset.v; A.refresh(); },
        meal(b) { const v = b.dataset.v, i = r.meals.indexOf(v); if (i >= 0) r.meals.splice(i, 1); else r.meals.push(v); A.refresh(); },
        diff(b) { r.diff = +b.dataset.v; A.refresh(); },
        ingDel(b) { r.ingr.splice(+b.dataset.i, 1); A.refresh(); },
        stAdd() { r.steps.push(""); A.refresh(); }, stDel(b) { r.steps.splice(+b.dataset.i, 1); A.refresh(); },
        stUp(b) { const i = +b.dataset.i; if (i > 0) { [r.steps[i - 1], r.steps[i]] = [r.steps[i], r.steps[i - 1]]; A.refresh(); } },
        stDn(b) { const i = +b.dataset.i; if (i < r.steps.length - 1) { [r.steps[i + 1], r.steps[i]] = [r.steps[i], r.steps[i + 1]]; A.refresh(); } },
        async photo() { const url = await A.pickPhoto(4 / 3, 900); if (!url) return; const id = A.uid(); await A.photos.put(id, url); r.photo = id; A.refresh(); },
        photoDel() { delete r.photo; A.refresh(); },
        del() { A.confirm("Удалить рецепт?", () => { if (r.photo) A.photos.del(r.photo); A.remove("recipes", r.id); A._re = null; A.go("recipes", true); }, "Удалить", true); },
        ai() {
          A.recipeImportSheet("", { onRecipe(rec, unmatched) {
            ["name", "cat", "tags", "meals", "prep", "cook", "diff", "servings", "ingr", "steps", "tips", "notes", "source"].forEach((k) => { if (rec[k] != null && !(Array.isArray(rec[k]) && !rec[k].length)) r[k] = rec[k]; });
            r.ingr = (r.ingr || []).map(U().norm);
            S.step = 2; A.refresh(); A.toast("ИИ заполнил рецепт — проверьте ингредиенты" + (unmatched && unmatched.length ? ". Нет в базе продуктов: " + unmatched.slice(0, 5).join(", ") : ""));
          } });
        },
      });
    },
  });
})();
