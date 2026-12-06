/* Оформление в стиле DASEIN — чистые функции без DOM (проверяются тестами: put-zhizni/tests/look.test.js).
   Настройки хранятся в db.profile.look; значения по умолчанию = стандартный вид «Пути жизни».
   Цвета применяются CSS-переменными (см. look.js), праздничные темы стоят выше пользовательских цветов. */
(function (root) {
  "use strict";

  /* Цвета фона: [название, светлая тема, тёмная тема] */
  const BG = [
    ["Как в теме", "", ""],
    ["Молоко", "#FAF8F5", "#1E1D20"],
    ["Лён", "#F6F0E6", "#221F1B"],
    ["Дымка лаванды", "#F1EDF9", "#1F1B2B"],
    ["Мята", "#EBF4EE", "#18221D"],
    ["Небо", "#EAF2F9", "#182230"],
    ["Пудра", "#FAEEF0", "#2A1B20"],
    ["Персик", "#FBEFE5", "#2A1E17"],
    ["Фисташка", "#F0F4E3", "#1F2416"],
    ["Графит", "#ECECEF", "#17171A"],
    ["Чернила", "#F3EEE6", "#211D18"]
  ];

  /* «Глубокие» градиенты: [название, светлый [от, до], тёмный [от, до]] */
  const VELVET = [
    ["Бархат сливы", ["#F3E9F5", "#E4D6EE"], ["#2A1633", "#170C1E"]],
    ["Океан", ["#E3EFF8", "#CFE3F2"], ["#0F2740", "#08131F"]],
    ["Лес", ["#E4F1E6", "#D0E6D4"], ["#10301F", "#08170F"]],
    ["Бордо", ["#F7E6E9", "#EDD0D6"], ["#3A1220", "#1B0910"]],
    ["Латунь", ["#F6EEDC", "#EBDDBB"], ["#32270F", "#17110A"]],
    ["Сумерки", ["#EAE8F7", "#D6D2EF"], ["#1D1A3D", "#0E0C1F"]]
  ];

  const FX = [["none", "Без эффекта"], ["aurora", "Аврора"], ["mesh", "Сетка света"], ["grain", "Зерно"], ["velvet", "Бархат"]];
  const CARD = [["solid", "Плотные"], ["glass", "Стекло"], ["haze", "Дымка"], ["grad", "Градиент"], ["line", "Контур"]];
  const FONT = [
    ["system", "Системный"],
    ["serif", "Классика с засечками"],
    ["book", "Книжный"],
    ["round", "Округлый"],
    ["mono", "Моноширинный"],
    ["hand", "Рукописные заголовки"]
  ];
  const STACK = {
    system: null,
    serif: '"Noto Serif", Georgia, "Times New Roman", serif',
    book: 'Charter, "Bitstream Charter", "Noto Serif", Georgia, serif',
    round: 'ui-rounded, "SF Pro Rounded", "Varela Round", Nunito, system-ui, sans-serif',
    mono: 'ui-monospace, "Roboto Mono", "Droid Sans Mono", Menlo, Consolas, monospace',
    hand: null
  };
  const HAND = '"Segoe Print", "Bradley Hand", "Dancing Script", cursive';
  const ICONS = [["asis", "Как нарисованы"], ["accent", "В цвет акцента"], ["ink", "Контрастные"], ["soft", "Мягкие"]];

  const DEFAULT = { bg: 0, fx: "none", velvet: 0, card: "solid", round: 16, text: "", scale: 100, font: "system", contrast: false, icons: "asis", anim: true };

  const HEX = /^#[0-9a-fA-F]{6}$/;
  const int = (v, lo, hi, d) => { v = Math.round(Number(v)); return Number.isFinite(v) ? Math.min(hi, Math.max(lo, v)) : d; };
  const pick = (v, list, d) => (list.some((x) => x[0] === v) ? v : d);

  /* Любой вход (в том числе из чужого файла) превращается в безопасные настройки. */
  const normalize = (o) => {
    o = o && typeof o === "object" ? o : {};
    return {
      bg: int(o.bg, 0, BG.length - 1, 0),
      fx: pick(o.fx, FX, "none"),
      velvet: int(o.velvet, 0, VELVET.length - 1, 0),
      card: pick(o.card, CARD, "solid"),
      round: int(o.round, 0, 28, 16),
      text: typeof o.text === "string" && HEX.test(o.text) ? o.text.toUpperCase() : "",
      scale: int(o.scale, 85, 130, 100),
      font: pick(o.font, FONT, "system"),
      contrast: o.contrast === true,
      icons: pick(o.icons, ICONS, "asis"),
      anim: o.anim !== false
    };
  };
  const isDefault = (cfg, key) => (key ? normalize(cfg)[key] === DEFAULT[key] : JSON.stringify(normalize(cfg)) === JSON.stringify(DEFAULT));

  /* ---------- контраст (WCAG) ---------- */
  const rgb = (h) => { h = String(h).replace("#", ""); return [0, 2, 4].map((i) => parseInt(h.slice(i, i + 2), 16)); };
  const hex = (c) => "#" + c.map((x) => Math.round(Math.min(255, Math.max(0, x))).toString(16).padStart(2, "0")).join("");
  const lum = (h) => { const [r, g, b] = rgb(h).map((v) => { v /= 255; return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4); }); return 0.2126 * r + 0.7152 * g + 0.0722 * b; };
  const ratio = (a, b) => { const x = lum(a), y = lum(b); return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05); };
  const readable = (fg, bg) => ratio(fg, bg) >= 4.5;
  const mix = (a, b, t) => { const x = rgb(a), y = rgb(b); return hex(x.map((v, i) => v + (y[i] - v) * t)); };

  /* Базовые цвета стандартных тем (как в app.css) — нужны для проверки контраста. */
  const BASE = { light: { bg: "#FBF7F2", card: "#FFFFFF", ink: "#2E2A36", ink2: "#6D6679", line: "#E9E2EE" }, dark: { bg: "#1C1A22", card: "#2A2733", ink: "#EEEAF4", ink2: "#A8A1B6", line: "#3A3645" } };

  /* Основной цвет фона для проверки: у градиента — худшая из двух точек. */
  const bgStops = (cfg, dark) => {
    if (cfg.fx === "velvet") return VELVET[cfg.velvet][dark ? 2 : 1];
    const b = BG[cfg.bg]; return [b[dark ? 2 : 1] || BASE[dark ? "dark" : "light"].bg];
  };
  /* Цвет текста для темы: свой, если читается на всех точках фона, иначе стандартный (с пометкой). */
  const inkFor = (cfg, dark) => {
    const base = BASE[dark ? "dark" : "light"];
    const stops = bgStops(cfg, dark).concat(cfg.card === "line" ? [] : [base.card]);
    let ink = cfg.text || base.ink, fallback = false;
    if (cfg.text && !stops.every((s) => readable(cfg.text, s))) { ink = base.ink; fallback = true; }
    if (cfg.contrast) ink = dark ? "#FFFFFF" : "#000000";
    return { ink, fallback };
  };
  const textOk = (cfg, dark) => !inkFor(normalize(cfg), dark).fallback;

  /* ---------- CSS ---------- */
  const GRAIN = "url(\"data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='160' height='160'%3E%3Cfilter id='n'%3E%3CfeTurbulence type='fractalNoise' baseFrequency='.85' numOctaves='2' stitchTiles='stitch'/%3E%3C/filter%3E%3Crect width='160' height='160' filter='url(%23n)' opacity='.5'/%3E%3C/svg%3E\")";

  const themeBlock = (cfg, dark) => {
    const base = BASE[dark ? "dark" : "light"], d = [];
    const b = BG[cfg.bg][dark ? 2 : 1];
    const fx = cfg.fx;
    let bgc = base.bg;
    if (fx === "velvet") bgc = VELVET[cfg.velvet][dark ? 2 : 1][0];
    else if (b) bgc = b;
    if (bgc !== base.bg) d.push("--bg:" + bgc, "--bg2:" + mix(bgc, dark ? "#FFFFFF" : "#000000", dark ? 0.06 : 0.04));
    const { ink } = inkFor(cfg, dark);
    if (cfg.text || cfg.contrast) d.push("--ink:" + ink);
    if (cfg.contrast) d.push("--ink2:" + (dark ? "#E4E0EC" : "#2A2630"), "--line:" + (dark ? "#6A6478" : "#8A8398"));
    // Плашки
    const card = base.card, accent2 = "var(--accent2)";
    if (cfg.card === "glass") d.push("--card:" + (dark ? "rgba(42,39,51,.62)" : "rgba(255,255,255,.62)"));
    else if (cfg.card === "haze") d.push("--card:" + mix(card, dark ? "#B3A4E6" : "#8E7CC3", dark ? 0.1 : 0.07));
    else if (cfg.card === "line") d.push("--card:transparent");
    void accent2;
    return d.join(";");
  };

  const css = (input) => {
    const cfg = normalize(input), out = [];
    // Общие свойства (праздничные темы их не трогают)
    const g = [];
    if (cfg.round !== 16) g.push("--radius:" + cfg.round + "px");
    if (cfg.scale !== 100) g.push("--zs:" + (cfg.scale / 100));
    if (cfg.font !== "system") {
      if (cfg.font === "hand") g.push("--serif:" + HAND);
      else g.push("--sans:" + STACK[cfg.font], "--serif:" + STACK[cfg.font]);
    }
    if (g.length) out.push(":root{" + g.join(";") + "}");
    if (cfg.scale !== 100) out.push(".main,.sheet,.topbar h1{zoom:var(--zs)}");
    if (!cfg.anim) out.push("html.noanim *,html.noanim *::before,html.noanim *::after{animation:none!important;transition:none!important;scroll-behavior:auto!important}");
    // Цвета: только вне праздничной темы
    for (const dark of [false, true]) {
      const sel = ':root[data-theme="' + (dark ? "dark" : "light") + '"]:not(.hol)';
      const t = themeBlock(cfg, dark);
      if (t) out.push(sel + "{" + t + "}");
      const fx = cfg.fx;
      let bgd = "";
      if (fx === "velvet") { const v = VELVET[cfg.velvet][dark ? 2 : 1]; bgd = "linear-gradient(165deg," + v[0] + "," + v[1] + ") fixed"; }
      else if (fx === "aurora") bgd = "radial-gradient(120% 60% at 0% 0%,var(--accent2),transparent 60%),radial-gradient(90% 50% at 100% 100%,var(--accent2),transparent 60%),var(--bg) fixed";
      else if (fx === "mesh") bgd = "radial-gradient(40% 30% at 15% 10%,var(--accent2),transparent),radial-gradient(35% 28% at 90% 35%,var(--bg2),transparent),radial-gradient(45% 30% at 30% 95%,var(--accent2),transparent),var(--bg) fixed";
      else if (fx === "grain") bgd = GRAIN + ",var(--bg)";
      if (bgd) out.push(sel + "{background:" + bgd + (fx === "grain" ? ";background-blend-mode:" + (dark ? "soft-light" : "multiply") : "") + "}");
      if (fx !== "none") out.push(sel + " body," + sel + " .topbar{background:transparent}");
    }
    // Плашки: оформление, не зависящее от цвета
    const cs = ':root:not(.hol):not(.lite) ';
    if (cfg.card === "glass") out.push(cs + ".card{backdrop-filter:blur(14px);-webkit-backdrop-filter:blur(14px);border:1px solid var(--line)}");
    if (cfg.card === "line") out.push(":root:not(.hol) .card{border:1.5px solid var(--line);box-shadow:none}");
    if (cfg.card === "grad") out.push(":root:not(.hol) .card{background:linear-gradient(145deg,var(--card),var(--accent2))}");
    if (cfg.contrast) out.push(".card{border:1px solid var(--line)}");
    // Иконки
    if (cfg.icons === "accent") out.push(".main .ti,.menu-grid a>span{color:var(--accent)}");
    if (cfg.icons === "ink") out.push(".main .ti,.menu-grid a>span{color:var(--ink)}");
    if (cfg.icons === "soft") out.push(".main .ti,.menu-grid a>span{color:var(--ink2)}");
    return out.join("\n");
  };

  /* ---------- «Мои оформления» и файл оформления ---------- */
  const FILE_KIND = "pz-look";
  const exportFile = (cfg, saved) => JSON.stringify({ kind: FILE_KIND, v: 1, look: normalize(cfg), saved: (saved || []).map((s) => ({ name: String(s.name || "").slice(0, 40), look: normalize(s.look) })) }, null, 1);
  /* Возвращает { look, saved } или null, если файл — не оформление. Записей и ключей в файле нет. */
  const parseFile = (text) => {
    let o; try { o = JSON.parse(text); } catch (e) { return null; }
    if (!o || o.kind !== FILE_KIND || !o.look) return null;
    return { look: normalize(o.look), saved: Array.isArray(o.saved) ? o.saved.slice(0, 30).map((s) => ({ name: String((s && s.name) || "Оформление").slice(0, 40), look: normalize(s && s.look) })) : [] };
  };

  const L = { BG, VELVET, FX, CARD, FONT, ICONS, DEFAULT, BASE, normalize, isDefault, ratio, readable, mix, inkFor, textOk, css, exportFile, parseFile };
  if (typeof module !== "undefined" && module.exports) module.exports = L;
  else root.PzLook = L;
})(typeof window !== "undefined" ? window : this);
