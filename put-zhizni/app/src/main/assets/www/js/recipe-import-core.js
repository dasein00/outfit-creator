/* Рецепт из текста или описания к посту (Instagram и т.п.): чистая логика без DOM (тесты: tests/recipe-import.test.js).
   Два пути: ИИ (buildPrompt → parseAi) и разбор без ИИ (parseText). Результат превращается в рецепт приложения (toRecipe):
   продукты сопоставляются с базой, чтобы посчитать КБЖУ; несопоставленные возвращаются списком. */
(function (root) {
  "use strict";
  const CATS = ["Завтраки", "Обеды", "Ужины", "Перекусы", "Кухни мира", "Супы", "Салаты", "Гарниры", "Десерты", "Напитки", "Выпечка", "Заготовки"];
  const SLOT = { завтрак: "breakfast", брантч: "brunch", бранч: "brunch", обед: "lunch", полдник: "afternoon", ужин: "dinner", перекус: "snack", breakfast: "breakfast", brunch: "brunch", lunch: "lunch", afternoon: "afternoon", dinner: "dinner", snack: "snack" };
  const norm = (s) => String(s || "").toLowerCase().replace(/ё/g, "е").replace(/\s+/g, " ").trim();

  const instagramUrl = (text) => { const m = /https?:\/\/(?:www\.)?instagram\.com\/(?:p|reel|reels|tv)\/[A-Za-z0-9_-]+[^\s]*/i.exec(String(text || "")); return m ? m[0].replace(/[).,;]+$/, "") : ""; };

  /* Убирает ссылки, упоминания, «N лайков»; хэштеги уходят в теги. */
  const cleanCaption = (text) => {
    let t = String(text || "").replace(/\r/g, "");
    const tags = [];
    t = t.replace(/(^|\s)#([\p{L}\p{N}_]+)/gu, (_, sp, h) => { const w = h.replace(/_/g, " ").toLowerCase(); if (!/^\d+$/.test(w) && !tags.includes(w)) tags.push(w); return sp; });
    t = t.replace(/https?:\/\/\S+/g, "").replace(/(^|\s)@[\w.]+/g, "$1").replace(/^.*\b\d[\d\s.,]*\s*(лайк|комментар|likes?|comments?)\S*.*$/gim, "").replace(/[ \t]+\n/g, "\n").replace(/\n{3,}/g, "\n\n").trim();
    return { text: t.slice(0, 6000), tags: tags.slice(0, 6) };
  };

  const UNIT_MAP = [[/^(г|гр|грамм[а-яё]*|g)\.?$/i, "г"], [/^(кг|kg)\.?$/i, "кг"], [/^(мл|ml)\.?$/i, "мл"], [/^(л|литр[а-яё]*)\.?$/i, "л"], [/^(шт|штук[а-яё]*|штуки)\.?$/i, "шт"], [/^(ст\.?\s?л\.?|столов[а-яё]+\s+лож[а-яё]+)$/i, "ст.л."], [/^(ч\.?\s?л\.?|чайн[а-яё]+\s+лож[а-яё]+)$/i, "ч.л."], [/^(стакан[а-яё]*|cup)$/i, "стакан"], [/^щепотк[а-яё]*$/i, "щепотка"]];
  const unitOf = (u) => { u = String(u || "").trim(); for (const [re, v] of UNIT_MAP) if (re.test(u)) return v; return ""; };
  const num = (v) => { const n = parseFloat(String(v).replace(",", ".").replace(/\s/g, "")); return Number.isFinite(n) ? n : 0; };
  const FRAC = { "½": 0.5, "¼": 0.25, "¾": 0.75 };

  /* «Курица — 500 г», «500 г курицы», «2 яйца», «соль по вкусу» → { name, amount, unit } */
  const parseIngredient = (line) => {
    let s = String(line || "").replace(/^[\s\-–—•*·▪✔✅☑🔸🔹👉\uFE0F]+/u, "").replace(/^\d+[.)]\s+(?=\p{L})/u, "").trim();
    if (!s) return null;
    s = s.replace(/[½¼¾]/g, (c) => " " + FRAC[c]);
    if (/по вкусу/i.test(s)) return { name: s.replace(/[-–—:,]?\s*по вкусу\.?/i, "").trim() || s, amount: 0, unit: "по вкусу" };
    const U = "(?:г|гр|грамм[а-яё]*|кг|мл|л|литр[а-яё]*|шт|штук[а-яё]*|ст\\.?\\s?л\\.?|ч\\.?\\s?л\\.?|стакан[а-яё]*|щепотк[а-яё]*)";
    let m = new RegExp("^(.+?)\\s*[—–:\\-,(]\\s*(\\d+(?:[.,]\\d+)?)\\s*(" + U + ")?\\)?\\.?\\s*$", "i").exec(s);
    if (m) return { name: m[1].replace(/[,:]$/, "").trim(), amount: num(m[2]), unit: unitOf(m[3]) || "шт" };
    m = new RegExp("^(\\p{L}.*?\\p{L})\\s+(\\d+(?:[.,]\\d+)?)\\s*(" + U + ")?\\.?\\s*$", "iu").exec(s);
    if (m) return { name: m[1].trim(), amount: num(m[2]), unit: unitOf(m[3]) || "шт" };
    m = new RegExp("^(\\d+(?:[.,]\\d+)?)\\s*(" + U + ")?\\.?\\s+(.+)$", "i").exec(s);
    if (m) return { name: m[3].replace(/^(?:\()?/, "").trim(), amount: num(m[1]), unit: unitOf(m[2]) || "шт" };
    return { name: s.replace(/[.;,]$/, ""), amount: 0, unit: "по вкусу" };
  };

  /* Разбор без ИИ: разделы «Ингредиенты» и «Приготовление», остальное — описание. */
  const parseText = (text) => {
    const lines = String(text || "").split("\n").map((l) => l.trim());
    const H_ING = /^(?:[^\p{L}]*)(ингредиент[а-яё]*|состав|продукты|нам понадобится|понадобится)(?![\p{L}])/iu, H_STEP = /^(?:[^\p{L}]*)(приготовлени[а-яё]*|способ приготовления|как готовить|рецепт|шаги|инструкция|готовим)(?![\p{L}])/iu;
    let mode = "title", name = "", ing = [], steps = [], notes = [];
    for (const l of lines) {
      if (!l) continue;
      if (H_ING.test(l) && l.length < 60) { mode = "ing"; continue; }
      if (H_STEP.test(l) && l.length < 60) { mode = "step"; continue; }
      if (mode === "title") { if (!name) name = l.replace(/^[^\p{L}\p{N}]+/u, "").replace(/[!.]+$/, "").slice(0, 80); else notes.push(l); continue; }
      if (mode === "ing") { const i = parseIngredient(l); if (i && i.name) ing.push(i); continue; }
      if (mode === "step") { steps.push(l.replace(/^[\s\d]+[.)]\s*|^[•*\-–—]\s*/u, "").trim()); }
    }
    return { name, ingredients: ing, steps: steps.filter(Boolean), notes: notes.join(" ").slice(0, 500) };
  };

  const buildPrompt = (caption, productNames) => "Ты помогаешь вести кулинарную книгу. Ниже описание рецепта (например, подпись к видео в Instagram). Извлеки рецепт и ответь ТОЛЬКО одним JSON-объектом без пояснений и без markdown.\n" +
    'Схема: {"name":"название по-русски","category":"одна из: ' + CATS.join(", ") + '","meals":["завтрак|обед|ужин|перекус"],"servings":число порций,"prepMin":минут подготовки,"cookMin":минут готовки,"difficulty":1|2|3,' +
    '"ingredients":[{"name":"продукт в именительном падеже, без прилагательных-прилагательных лишних","amount":число,"unit":"г|кг|мл|л|шт|ст.л.|ч.л.|стакан|щепотка|по вкусу"}],"steps":["каждый шаг отдельной строкой"],"tips":"советы или пусто","tags":["короткие теги строчными"]}\n' +
    "Правила: ничего не выдумывай, бери только то, что есть в тексте; если количества нет — amount 0 и unit «по вкусу»; текст на иностранном языке переведи на русский, меры переведи в метрические (г, мл); имена продуктов по возможности выбирай из списка: " + (productNames || []).slice(0, 220).join(", ") + ".\n\nОписание:\n" + caption;

  const parseAi = (text) => {
    let t = String(text || "").replace(/```(?:json)?/gi, "");
    const a = t.indexOf("{"), b = t.lastIndexOf("}"); if (a < 0 || b <= a) return null;
    try { const o = JSON.parse(t.slice(a, b + 1)); return o && typeof o === "object" ? o : null; } catch (e) { return null; }
  };

  /* Общие слова → обычный продукт (иначе «мука» превратится в «рисовую муку» просто из-за длины названия). */
  const GENERIC = { "мука": "Мука пшеничная", "муки": "Мука пшеничная", "масло": "Растительное масло", "масла": "Растительное масло", "молоко": "Молоко 1,5%", "молока": "Молоко 1,5%", "сметана": "Сметана 10%", "сметаны": "Сметана 10%", "творог": "Творог 5%", "творога": "Творог 5%", "сливки": "Сливки 10%", "рис": "Рис белый", "риса": "Рис белый", "курица": "Куриное филе", "курицы": "Куриное филе", "сахар": "Сахар", "сахара": "Сахар" };
  /* Продукт из базы по названию из рецепта. */
  const matchProduct = (name, products) => {
    const q = norm(name).replace(/[^\p{L}\p{N}% ,.]/gu, ""); if (!q) return null;
    const list = products.map((p) => [norm(p.name), p]);
    let hit = list.find(([n]) => n === q); if (hit) return hit[1];
    if (GENERIC[q]) { hit = list.find(([n]) => n === norm(GENERIC[q])); if (hit) return hit[1]; }
    const stem = (w) => w.replace(/(ами|ями|ов|ев|ей|ом|ем|ах|ях|ый|ий|ой|ая|яя|ое|ее|ые|ие|а|я|у|ю|ы|и|е|о)$/u, "");
    const qw = q.split(" ").filter((w) => w.length > 2).map(stem);
    if (!qw.length) return null;
    let best = null, bs = 0;
    for (const [n, p] of list) {
      const nw = n.split(/[ ,]+/).filter((w) => w.length > 2).map(stem);
      const common = qw.filter((w) => nw.some((x) => x === w || (w.length > 4 && x.startsWith(w.slice(0, 5))))).length;
      if (!common) continue;
      const score = common / qw.length + common / Math.max(nw.length, 1) * 0.5 - Math.abs(n.length - q.length) / 200 + (n.startsWith(q.slice(0, 4)) ? 0.1 : 0);
      if (score > bs) { bs = score; best = p; }
    }
    return bs >= 0.6 ? best : null;
  };

  const clamp = (v, lo, hi, d) => { v = Math.round(num(v)); return v ? Math.min(hi, Math.max(lo, v)) : d; };
  /* Итог → рецепт приложения. ctx: { products, gramsOf(amount, unit, gpu), source } */
  const toRecipe = (o, ctx) => {
    o = o || {}; const unmatched = [], ingr = [];
    (Array.isArray(o.ingredients) ? o.ingredients : []).slice(0, 60).forEach((raw) => {
      if (!raw || !String(raw.name || "").trim()) return;
      let name = String(raw.name).trim().replace(/^./, (c) => c.toUpperCase()), unit = unitOf(raw.unit) || (/по вкусу/i.test(raw.unit || "") ? "по вкусу" : "г"), amount = Math.max(0, num(raw.amount));
      if (!amount && unit !== "по вкусу") unit = "по вкусу";
      const pr = matchProduct(name, ctx.products || []);
      const i = { name: pr ? pr.name : name, amount, unit, g: 0, kcal: pr ? pr.kcal : 0, p: pr ? pr.p : 0, f: pr ? pr.f : 0, c: pr ? pr.c : 0, fib: pr ? pr.fib || 0 : 0, cat: pr ? pr.cat : "Другое" };
      i.g = unit === "по вкусу" ? 0 : ctx.gramsOf(amount, unit, pr ? pr.gpu : 0);
      if (!pr) unmatched.push(name);
      ingr.push(i);
    });
    const meals = (Array.isArray(o.meals) ? o.meals : []).map((m) => SLOT[norm(m)]).filter(Boolean).filter((x, i, a) => a.indexOf(x) === i);
    const cat = CATS.find((c) => norm(c) === norm(o.category)) || "Обеды";
    const tags = (Array.isArray(o.tags) ? o.tags : []).map((t) => norm(t).replace(/^#/, "")).filter(Boolean).slice(0, 8);
    const steps = (Array.isArray(o.steps) ? o.steps : []).map((s) => String(s).replace(/^\s*\d+[.)]\s*/, "").trim()).filter(Boolean).slice(0, 40);
    const recipe = { name: String(o.name || "Новый рецепт").trim().slice(0, 90), cat, tags, meals: meals.length ? meals : [cat === "Завтраки" ? "breakfast" : cat === "Перекусы" ? "snack" : "lunch"], prep: clamp(o.prepMin, 0, 600, 10), cook: clamp(o.cookMin, 0, 1200, 20), diff: clamp(o.difficulty, 1, 3, 1), servings: clamp(o.servings, 1, 50, 2), ingr, steps, tips: String(o.tips || "").slice(0, 600), notes: "" };
    if (ctx.source) recipe.source = ctx.source;
    return { recipe, unmatched };
  };

  /* Поиск как в DASEIN: слова через пробел (все должны встретиться), "точная фраза", -исключение. */
  const parseQuery = (q) => {
    const pos = [], neg = [];
    String(q || "").replace(/"([^"]+)"|(-?)(\S+)/g, (m, phrase, minus, word) => { const t = norm(phrase || word); if (!t) return m; if (!phrase && minus) neg.push(t); else pos.push(t); return m; });
    return { pos, neg };
  };
  const matches = (hay, pq) => { const h = norm(hay); return pq.pos.every((t) => h.includes(t)) && !pq.neg.some((t) => h.includes(t)); };
  /* Минуты в тексте шага: «3 минуты», «10–15 мин», «1 час», «полчаса» → число или 0. */
  const stepMinutes = (text) => {
    const t = norm(text);
    if (/полчаса|пол часа/.test(t)) return 30;
    const m = /(\d+(?:[.,]\d+)?)(?:\s*[-–—]\s*(\d+(?:[.,]\d+)?))?\s*(минут|мин(?![а-яё])|час)/.exec(t);
    if (!m) return 0;
    const v = parseFloat((m[2] || m[1]).replace(",", ".")); const x = /час/.test(m[3]) ? v * 60 : v;
    return Math.min(600, Math.max(0, Math.round(x)));
  };

  const R = { parseQuery, matches, stepMinutes, CATS, instagramUrl, cleanCaption, parseIngredient, parseText, buildPrompt, parseAi, matchProduct, toRecipe, unitOf };
  if (typeof module !== "undefined" && module.exports) module.exports = R; else root.PzRecipeImport = R;
})(typeof window !== "undefined" ? window : this);
