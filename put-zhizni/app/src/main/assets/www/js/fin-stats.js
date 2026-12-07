/* Финансы: чистые расчёты без DOM (тесты: put-zhizni/tests/fin-stats.test.js).
   Периоды, суммы по дням/неделям/месяцам, календарь трат, ввод суммы выражением, вклад и кредит, слияние категорий.
   Операции: { kind: "out"|"in"|"move", amt, date: "ГГГГ-ММ-ДД", cat }. Переводы между счетами в доходы/расходы не входят. */
(function (root) {
  "use strict";
  const pad = (n) => String(n).padStart(2, "0");
  const iso = (d) => d.getFullYear() + "-" + pad(d.getMonth() + 1) + "-" + pad(d.getDate());
  const parse = (s) => { const [y, m, d] = s.split("-").map(Number); return new Date(y, m - 1, d); };
  const addDays = (s, n) => { const d = parse(s); d.setDate(d.getDate() + n); return iso(d); };
  const daysBetween = (a, b) => Math.round((parse(b) - parse(a)) / 864e5);
  const lastDay = (y, m) => new Date(y, m, 0).getDate();

  /* Ключи периодов как в DASEIN: y:2026, m:2026-10, d:90, all, c:от:до. Возвращает {from,to,key} (all: from = null). */
  const period = (key, todayIso) => {
    key = key || "m:" + todayIso.slice(0, 7);
    const t = todayIso;
    if (key === "all") return { key, from: null, to: t };
    let m;
    if ((m = /^y:(\d{4})$/.exec(key))) return { key, from: m[1] + "-01-01", to: m[1] + "-12-31" };
    if ((m = /^m:(\d{4})-(\d{2})$/.exec(key))) return { key, from: m[1] + "-" + m[2] + "-01", to: m[1] + "-" + m[2] + "-" + pad(lastDay(+m[1], +m[2])) };
    if ((m = /^d:(\d{1,4})$/.exec(key))) { const n = Math.max(1, +m[1]); return { key, from: addDays(t, -(n - 1)), to: t }; }
    if ((m = /^c:(\d{4}-\d{2}-\d{2}):(\d{4}-\d{2}-\d{2})$/.exec(key))) return m[1] <= m[2] ? { key, from: m[1], to: m[2] } : { key, from: m[2], to: m[1] };
    return period("m:" + t.slice(0, 7), t);
  };
  /* Сдвиг месяца/года на шаг (‹ ›); для остальных периодов — без изменений. */
  const shift = (key, step) => {
    let m;
    if ((m = /^y:(\d{4})$/.exec(key))) return "y:" + (+m[1] + step);
    if ((m = /^m:(\d{4})-(\d{2})$/.exec(key))) { const d = new Date(+m[1], +m[2] - 1 + step, 1); return "m:" + d.getFullYear() + "-" + pad(d.getMonth() + 1); }
    return key;
  };
  const inPeriod = (tx, p) => tx.filter((t) => (!p.from || t.date >= p.from) && t.date <= p.to);
  const total = (tx, kind) => tx.reduce((s, t) => s + (t.kind === kind ? +t.amt || 0 : 0), 0);

  /* Как группировать столбики: до 35 дней — по дням, до 190 — по неделям, иначе по месяцам. */
  const autoGroup = (p, firstDate) => {
    const from = p.from || firstDate || p.to, n = daysBetween(from, p.to) + 1;
    return n <= 35 ? "day" : n <= 190 ? "week" : "month";
  };
  const weekStart = (s) => { const d = parse(s); d.setDate(d.getDate() - ((d.getDay() + 6) % 7)); return iso(d); };
  const bucketKey = (date, group) => group === "day" ? date : group === "week" ? weekStart(date) : date.slice(0, 7);
  /* Столбики: непрерывный ряд (пустые промежутки = 0). */
  const series = (tx, kind, p, group, firstDate) => {
    const from = p.from || firstDate || p.to, to = p.to, map = {};
    tx.forEach((t) => { if (t.kind === kind) { const k = bucketKey(t.date, group); map[k] = (map[k] || 0) + (+t.amt || 0); } });
    const out = [];
    let cur = bucketKey(from, group), end = bucketKey(to, group), guard = 0;
    while (cur <= end && guard++ < 2000) {
      out.push({ k: cur, v: map[cur] || 0 });
      cur = group === "day" ? addDays(cur, 1) : group === "week" ? addDays(cur, 7) : (() => { const [y, m] = cur.split("-").map(Number); const d = new Date(y, m, 1); return d.getFullYear() + "-" + pad(d.getMonth() + 1); })();
    }
    return out;
  };
  const byCategory = (tx, kind) => {
    const map = {}; tx.forEach((t) => { if (t.kind === kind) map[t.cat] = (map[t.cat] || 0) + (+t.amt || 0); });
    return Object.entries(map).map(([cat, v]) => ({ cat, v })).sort((a, b) => b.v - a.v);
  };
  /* Изменение к предыдущему периоду такой же длины: {pct, prev}; pct = null, если раньше было 0. */
  const change = (cur, prev) => ({ prev, pct: prev > 0 ? Math.round(((cur - prev) / prev) * 100) : null });
  const prevPeriod = (p) => {
    if (!p.from) return null;
    let m;
    if ((m = /^y:(\d{4})$/.exec(p.key))) return period("y:" + (+m[1] - 1), p.to);
    if (/^m:/.test(p.key)) return period(shift(p.key, -1), p.to);
    const n = daysBetween(p.from, p.to) + 1;
    return { key: "c:" + addDays(p.from, -n) + ":" + addDays(p.from, -1), from: addDays(p.from, -n), to: addDays(p.from, -1) };
  };

  /* Календарь трат: недели с понедельника, ячейки {date|null, v}. */
  const calendar = (tx, mk, kind) => {
    const [y, m] = mk.split("-").map(Number), n = lastDay(y, m), lead = (new Date(y, m - 1, 1).getDay() + 6) % 7, sums = {};
    tx.forEach((t) => { if (t.kind === (kind || "out") && t.date.slice(0, 7) === mk) sums[t.date] = (sums[t.date] || 0) + (+t.amt || 0); });
    const cells = []; for (let i = 0; i < lead; i++) cells.push({ date: null, v: 0 });
    for (let d = 1; d <= n; d++) { const date = mk + "-" + pad(d); cells.push({ date, day: d, v: sums[date] || 0 }); }
    while (cells.length % 7) cells.push({ date: null, v: 0 });
    return cells;
  };
  /* Сумма в клетке: 850 / 1,2к / 15к / 1,3м. */
  const short = (v) => {
    v = Math.round(v); if (v < 1000) return String(v);
    const f = (x, u) => (x >= 10 ? String(Math.round(x)) : String(Math.round(x * 10) / 10).replace(".", ",")) + u;
    return v < 1e6 ? f(v / 1000, "к") : f(v / 1e6, "м");
  };

  /* Ввод суммы выражением: «120+45-10», «2*350», «(100+20)/3», запятая = десятичная. Без eval. null — не выражение. */
  const evalSum = (str) => {
    const s = String(str == null ? "" : str).replace(/\s+/g, "").replace(/,/g, ".").replace(/[×х]/gi, "*").replace(/[÷:]/g, "/");
    if (!s || !/^[0-9+\-*/().]+$/.test(s)) return null;
    let i = 0;
    const num = () => { const m = /^\d*\.?\d+|^\d+\./.exec(s.slice(i)); if (!m) throw 0; i += m[0].length; return parseFloat(m[0]); };
    const atom = () => { if (s[i] === "(") { i++; const v = expr(); if (s[i++] !== ")") throw 0; return v; } if (s[i] === "-") { i++; return -atom(); } if (s[i] === "+") { i++; return atom(); } return num(); };
    const term = () => { let v = atom(); while (s[i] === "*" || s[i] === "/") { const o = s[i++]; const r = atom(); if (o === "/" && r === 0) throw 0; v = o === "*" ? v * r : v / r; } return v; };
    const expr = () => { let v = term(); while (s[i] === "+" || s[i] === "-") { const o = s[i++]; const r = term(); v = o === "+" ? v + r : v - r; } return v; };
    try { const v = expr(); if (i !== s.length || !Number.isFinite(v)) return null; return Math.round(v * 100) / 100; } catch (e) { return null; }
  };

  /* Калькуляторы. */
  const loan = (principal, ratePct, months) => {
    const n = Math.round(months), r = ratePct / 100 / 12;
    if (!(principal > 0) || !(n > 0)) return null;
    const pay = r === 0 ? principal / n : (principal * r) / (1 - Math.pow(1 + r, -n));
    return { payment: Math.round(pay * 100) / 100, total: Math.round(pay * n * 100) / 100, over: Math.round((pay * n - principal) * 100) / 100 };
  };
  const deposit = (principal, ratePct, months, monthlyAdd, capitalize) => {
    let bal = principal || 0, put = principal || 0; const r = ratePct / 100 / 12; let acc = 0;
    for (let i = 0; i < Math.round(months); i++) {
      bal += monthlyAdd || 0; put += monthlyAdd || 0;
      const inc = bal * r; if (capitalize) bal += inc; else acc += inc;
    }
    const end = bal + acc;
    return { end: Math.round(end * 100) / 100, put: Math.round(put * 100) / 100, income: Math.round((end - put) * 100) / 100 };
  };

  /* Слияние категорий: операции, бюджеты, регулярные платежи переходят в «to»; бюджет суммируется. Возвращает число изменённых операций. */
  const mergeCats = (db, from, to) => {
    if (!from || !to || from === to) return 0;
    let n = 0; (db.tx || []).forEach((t) => { if (t.cat === from) { t.cat = to; n++; } });
    (db.recurring || []).forEach((r) => { if (r.cat === from) r.cat = to; });
    const B = db.budgets || {}; if (B[from]) { B[to] = (B[to] || 0) + B[from]; delete B[from]; }
    ["out", "in"].forEach((k) => { const L = db.cats && db.cats[k]; if (L) { const i = L.findIndex((c) => c.name === from); if (i >= 0) L.splice(i, 1); } });
    return n;
  };

  const F = { period, shift, inPeriod, total, autoGroup, series, byCategory, change, prevPeriod, calendar, short, evalSum, loan, deposit, mergeCats, daysBetween };
  if (typeof module !== "undefined" && module.exports) module.exports = F;
  else root.PzFin = F;
})(typeof window !== "undefined" ? window : this);
