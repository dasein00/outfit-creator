/* Рецепты: «Рецепт из текста или Instagram» (ИИ заполняет ингредиенты и шаги) и свои видео в карточке рецепта.
   Разбор — в recipe-import-core.js (с тестами). Видео: файлы хранит оболочка (Android.saveVideoChunk), ссылки — в данных. */
(function () {
  "use strict";
  const A = window.App, R = window.PzRecipeImport, { esc } = A;

  const prodList = () => (window.DASEIN_PRODUCTS || []).concat(A.col("foods").map((f) => ({ name: f.name, cat: "Другое", kcal: f.kcal, p: f.p, f: f.f, c: f.c, fib: f.fib || 0, gpu: 0 })));

  /* ---------- рецепт из текста / Instagram ---------- */
  A.recipeAddMenu = () => {
    const w = A.sheet("Новый рецепт", '<div class="list"><div class="item tap" data-m="blank"><div class="tx"><b>Пустой рецепт</b><small>Заполнить самой</small></div></div><div class="item tap" data-m="text"><div class="tx"><b>Из текста или Instagram</b><small>Вставьте описание — ИИ заполнит ингредиенты, шаги и время</small></div></div></div>');
    w.addEventListener("click", (e) => { const it = e.target.closest("[data-m]"); if (!it) return; A.closeSheet(); if (it.dataset.m === "blank") A.edit.recipe(); else A.recipeImportSheet(); });
  };

  A.recipeImportSheet = (prefill, opts = {}) => {
    const hasAi = A.ai && A.ai.ready();
    const w = A.sheet("Описание блюда", '<p class="small muted">Instagram, YouTube и другие сайты не отдают страницы без входа, поэтому текст нужно вставить: откройте пост или описание видео → удерживайте подпись → «Копировать» → вставьте ниже. Ссылка сохранится в рецепте.</p>' +
      '<div class="form"><div class="fld"><label>Ссылка на пост или видео (необязательно)</label><input id="riUrl" placeholder="https://www.instagram.com/reel/…" inputmode="url"></div><div class="fld"><label>Текст из поста: ингредиенты и граммы</label><textarea id="riText" rows="8" placeholder="Название, ингредиенты, шаги…">' + esc(prefill || "") + '</textarea></div></div>' +
      (hasAi ? "" : '<div class="warn">Ключ ИИ не добавлен (Настройки → ИИ-помощник) — разберу простым способом: он понимает разделы «Ингредиенты» и «Приготовление».</div>') +
      '<div id="riMsg" class="small muted" style="margin:6px 0"></div>' +
      '<div class="btns"><button class="btn primary" id="riGo" style="width:100%">{{i:sparkles}} ' + (hasAi ? "Сгенерировать рецепт" : "Разобрать") + '</button>' + (hasAi ? '<button class="btn" id="riPlain" style="width:100%">Разобрать без ИИ</button>' : "") + '</div>');
    const txt = w.querySelector("#riText"), url = w.querySelector("#riUrl"), msg = w.querySelector("#riMsg");
    txt.addEventListener("input", () => { const u = R.instagramUrl(txt.value); if (u && !url.value) url.value = u; });
    const finish = (data, how) => {
      const ctx = { products: prodList(), gramsOf: A.gramsOf, source: url.value.trim() || R.instagramUrl(txt.value) };
      const { recipe, unmatched } = R.toRecipe(data, ctx);
      if (!recipe.ingr.length && !recipe.steps.length) { msg.textContent = "Не нашла ингредиенты и шаги. Проверьте, что вставлен весь текст рецепта."; return false; }
      A.closeSheet();
      if (opts.onRecipe) { opts.onRecipe(recipe, unmatched); return true; }
      A.recipeDraftAdd(recipe, data.source || ctx.source);
      A.go("recipes/drafts");
      A.toast(how + " — рецепт в черновиках" + (unmatched.length ? ". Нет в базе продуктов: " + unmatched.slice(0, 6).join(", ") : ". Откройте, проверьте и сохраните"));
      return true;
    };
    const plain = () => {
      const c = R.cleanCaption(txt.value), p = R.parseText(c.text);
      finish({ name: p.name, ingredients: p.ingredients, steps: p.steps, tags: c.tags, tips: p.notes }, "Разобрала без ИИ");
    };
    w.querySelector("#riPlain") && (w.querySelector("#riPlain").onclick = () => { if (!txt.value.trim()) return (msg.textContent = "Вставьте текст"); plain(); });
    w.querySelector("#riGo").onclick = async (ev) => {
      if (!txt.value.trim()) return (msg.textContent = "Вставьте текст рецепта");
      if (!hasAi) return plain();
      const b = ev.currentTarget; b.disabled = true; msg.textContent = "ИИ разбирает рецепт…";
      const c = R.cleanCaption(txt.value);
      try {
        const ans = await A.ai.ask(R.buildPrompt(c.text, prodList().map((p) => p.name)), { max: 2500, temperature: 0.2 });
        const o = R.parseAi(ans);
        if (!o) { msg.textContent = "ИИ ответил не по форме — разбираю простым способом."; b.disabled = false; return plain(); }
        if (!(o.tags && o.tags.length)) o.tags = c.tags;
        finish(o, "ИИ заполнил рецепт");
      } catch (e) { msg.textContent = (e && e.message ? e.message : "Ошибка ИИ") + " — можно нажать «Без ИИ»."; }
      b.disabled = false;
    };
  };

  /* ---------- видео ---------- */
  const store = () => (A.db().recVideos = A.db().recVideos || {});
  const vids = (id) => store()[id] || [];
  const native = () => window.Android && window.Android.saveVideoChunk;
  const CH = 1.5 * 1024 * 1024, MAX = 600 * 1024 * 1024;
  const sizeFmt = (b) => (b > 1048576 ? Math.round(b / 104857.6) / 10 + " МБ" : Math.round(b / 1024) + " КБ");

  const nativeVid = () => !!(window.Android && window.Android.playVideo);

  const busy = () => (A._vidBusy = A._vidBusy || {});
  const vtile = (v, i) => {
    let th = false; try { th = window.Android.videoThumb(v.id, v.ext); } catch (_) {}
    const bz = busy()[v.id];
    return '<div style="margin:10px 0"><div class="vtile" data-a="vidPlay" data-i="' + i + '">' + (th ? '<img class="vth" src="/videos/' + esc(v.id) + '_t.jpg?s=' + (v.size || 0) + '" alt="" onerror="this.remove()">' : "") + '<span>{{i:play}}</span></div><div class="row small muted" style="justify-content:space-between;align-items:center"><span>' + esc((v.name || "Видео").slice(0, 28)) + " · " + (bz ? "сжимаю…" : sizeFmt(v.size || 0)) + "</span><span>" + (!bz && !v.cmp && window.Android.compressVideo ? '<button class="btn sm ghost" data-a="vidPress" data-i="' + i + '">Сжать</button>' : "") + '<button class="btn sm ghost" data-a="vidDel" data-i="' + i + '">Удалить</button></span></div></div>';
  };
  window.__vidDone = (id, ok, ext, size) => {
    delete busy()[id];
    Object.values(store()).forEach((L) => L.forEach((v) => { if (v.id === id) { v.cmp = 1; if (ok) { v.ext = ext; v.size = size; } } }));
    A.save(); A.toast(ok ? "Видео сжато до " + sizeFmt(size) : "Видео уже достаточно компактное"); try { A.refresh(); } catch (_) {}
  };
  const press = (v) => { busy()[v.id] = 1; A.toast("Сжимаю видео в фоне — можно пользоваться приложением"); window.Android.compressVideo(v.id, v.ext); };

  A.recipeVideosHtml = (rc) => {
    const L = vids(rc.id);
    let h = '<div class="card"><h3>{{i:camera}} Видео</h3>';
    if (!L.length) h += '<p class="small muted">Добавьте своё видео из галереи или ссылку на ролик (YouTube, VK, Instagram…).</p>';
    h += L.map((v, i) => v.kind === "file"
      ? (nativeVid() ? vtile(v, i) : '<div style="margin:10px 0"><video controls playsinline preload="metadata" style="width:100%;border-radius:12px;background:#000" src="/videos/' + esc(v.id) + "." + esc(v.ext) + '"></video><div class="row small muted" style="justify-content:space-between"><span>' + esc(v.name || "Видео") + " · " + sizeFmt(v.size || 0) + '</span><button class="btn sm ghost" data-a="vidDel" data-i="' + i + '">Удалить</button></div></div>')
      : '<div class="item" style="margin:6px 0"><div class="tx"><a href="' + esc(v.url) + '" target="_blank" rel="noopener"><b>' + esc(v.title || v.url) + '</b></a><small>' + esc(v.url.replace(/^https?:\/\/(www\.)?/, "").slice(0, 50)) + '</small></div><button class="icon-btn" data-a="vidDel" data-i="' + i + '" aria-label="Удалить">{{i:x}}</button></div>').join("");
    return h + '<button class="btn sm" data-a="vidAdd">+ Добавить видео</button></div>';
  };

  const sendFile = async (file, id, ext, onProgress) => {
    for (let o = 0, first = true; o < file.size || first; o += CH, first = false) {
      const b64 = await new Promise((res, rej) => { const fr = new FileReader(); fr.onerror = () => rej(fr.error); fr.onload = () => res(String(fr.result).split(",")[1] || ""); fr.readAsDataURL(file.slice(o, o + CH)); });
      if (!window.Android.saveVideoChunk(id, ext, b64, first)) throw new Error("Не удалось записать файл (мало места?)");
      onProgress(Math.min(1, (o + CH) / file.size)); await new Promise((r) => setTimeout(r, 0));
    }
  };

  A.recipeVideoHandlers = (rc) => ({
    vidAdd() {
      const w = A.sheet("Добавить видео", '<div class="list"><div class="item tap" data-m="file"><div class="tx"><b>Файл с телефона</b><small>Видео сохранится в приложении (займёт место на телефоне)</small></div></div><div class="item tap" data-m="link"><div class="tx"><b>Ссылка</b><small>YouTube, VK, Rutube, Instagram…</small></div></div></div><div id="vProg" class="small muted" style="margin-top:8px"></div>');
      w.addEventListener("click", (e) => {
        const it = e.target.closest("[data-m]"); if (!it) return;
        if (it.dataset.m === "link") { A.closeSheet(); return A.formSheet("Ссылка на видео", [{ k: "url", label: "Адрес", req: true, ph: "https://…" }, { k: "title", label: "Название (необязательно)" }], { url: "", title: "" }, (o) => { const u = o.url.trim(); if (!/^https?:\/\//i.test(u)) { A.toast("Адрес должен начинаться с http"); return false; } (store()[rc.id] = vids(rc.id).concat([{ id: A.uid(), kind: "link", url: u, title: (o.title || "").trim() }])); A.save(); A.refresh(); }); }
        if (!native()) return (w.querySelector("#vProg").textContent = "Загрузка файлов работает только в приложении на телефоне.");
        const inp = document.createElement("input"); inp.type = "file"; inp.accept = "video/*";
        inp.onchange = async () => {
          const f = inp.files[0]; if (!f) return;
          if (f.size > MAX) return (w.querySelector("#vProg").textContent = "Файл больше 600 МБ — сожмите или вставьте ссылку.");
          const id = "v" + Date.now().toString(36), ext = (f.name.split(".").pop() || "mp4").toLowerCase(), pr = w.querySelector("#vProg");
          try {
            await sendFile(f, id, ext, (x) => (pr.textContent = "Сохраняю: " + Math.round(x * 100) + "%"));
            store()[rc.id] = vids(rc.id).concat([{ id, kind: "file", ext: /^(mp4|webm|mov|mkv|3gp|m4v)$/.test(ext) ? ext : "mp4", name: f.name.slice(0, 60), size: f.size }]); A.save(); A.closeSheet(); A.toast("Видео добавлено"); A.refresh(); if (window.Android.compressVideo) press(store()[rc.id].slice(-1)[0]);
          } catch (err) { try { window.Android.deleteVideo(id); } catch (_) {} pr.textContent = err.message || "Ошибка"; }
        };
        inp.click();
      });
    },
    vidPress(b) { const v = vids(rc.id)[+b.dataset.i]; if (v && !busy()[v.id]) { press(v); A.refresh(); } },
    vidPlay(b) { const v = vids(rc.id)[+b.dataset.i]; if (!v) return; if (!window.Android.playVideo(v.id + "." + v.ext)) A.toast("Не удалось открыть видео"); },
    vidDel(b) { const i = +b.dataset.i, v = vids(rc.id)[i]; if (!v) return; A.confirm("Удалить видео?" + (v.kind === "file" ? " Файл будет стёрт с телефона." : ""), () => { if (v.kind === "file" && window.Android && window.Android.deleteVideo) window.Android.deleteVideo(v.id); store()[rc.id].splice(i, 1); A.save(); A.refresh(); }, "Удалить", true); }
  });
})();
