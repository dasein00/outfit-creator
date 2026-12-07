/* Финансы, как в DASEIN: вкладки «Расходы», «Доходы», «Календарь», «Калькуляторы», слияние категорий.
   Расчёты — в fin-stats.js (PzFin, с тестами). Вкладки подключаются в v-money.js через A.finTabHtml / A.finTabBind. */
(function () {
  "use strict";
  const A = window.App, F = window.PzFin, { esc, today, money, sum, fmtDate } = A;

  A.FIN_EXTRA_TABS = [["fout", "Расходы"], ["fin", "Доходы"], ["fcal", "Календарь"], ["fcalc", "Калькуляторы"]];
  const isExtra = (tab) => A.FIN_EXTRA_TABS.some((t) => t[0] === tab);
  A.finIsExtra = isExtra;

  const PER = [["m", "Месяц"], ["y", "Год"], ["d30", "30 дн."], ["d90", "90 дн."], ["all", "Всё"], ["c", "Свой"]];
  const perType = (key) => (/^m:/.test(key) ? "m" : /^y:/.test(key) ? "y" : key === "d:30" ? "d30" : key === "d:90" ? "d90" : key === "all" ? "all" : "c");
  const keyOfType = (t, cur) => (t === "m" ? (/^m:/.test(cur) ? cur : "m:" + today().slice(0, 7)) : t === "y" ? "y:" + today().slice(0, 4) : t === "d30" ? "d:30" : t === "d90" ? "d:90" : t === "all" ? "all" : cur);
  const label = (p) => {
    let m;
    if ((m = /^m:(\d{4})-(\d{2})$/.exec(p.key))) return A.monthTitle(m[1] + "-" + m[2]);
    if (/^y:/.test(p.key)) return p.key.slice(2) + " год";
    if (p.key === "all") return "Всё время";
    return fmtDate(p.from) + " — " + fmtDate(p.to);
  };
  const xLabel = (k, g) => (g === "day" ? String(+k.slice(8)) : g === "week" ? k.slice(8) + "." + k.slice(5, 7) : A.MON_SHORT[+k.slice(5, 7) - 1]);
  const arrow = (cur, prev, goodUp) => {
    const c = F.change(cur, prev); if (c.pct == null) return "";
    const up = c.pct >= 0, good = goodUp ? up : !up;
    return '<small style="color:var(' + (c.pct === 0 ? "--ink2" : good ? "--good" : "--bad") + ')">' + (up ? "↑ " : "↓ ") + Math.abs(c.pct) + "% к прошлому периоду</small>";
  };
  const pkey = (r) => r.params.p || "m:" + today().slice(0, 7);
  const go = (tab, key) => A.go("money/" + tab + "?p=" + encodeURIComponent(key), true);

  const periodBar = (key) => {
    const t = perType(key);
    let h = A.seg(PER, t, "fper");
    if (t === "m" || t === "y") h += '<div class="datenav"><button class="icon-btn" data-a="fshift" data-v="-1" aria-label="Назад">‹</button><div class="dn-t" style="display:flex;align-items:center;justify-content:center">' + esc(label(F.period(key, today()))) + '</div><button class="icon-btn" data-a="fshift" data-v="1" aria-label="Вперёд">›</button></div>';
    else h += '<div class="small muted" style="text-align:center;margin:-4px 0 10px">' + esc(label(F.period(key, today()))) + "</div>";
    return h;
  };

  const flowHtml = (tab, r) => {
    const kind = tab === "fout" ? "out" : "in", key = pkey(r), p = F.period(key, today());
    const all = A.col("tx"), tx = F.inPeriod(all, p), cat = r.params.cat || "";
    const first = all.length ? all.reduce((m, t) => (t.date < m ? t.date : m), all[0].date) : p.to;
    const shown = cat ? tx.filter((t) => t.cat === cat) : tx;
    const cur = F.total(shown, kind), pp = F.prevPeriod(p), prev = pp ? F.total(F.inPeriod(all, pp).filter((t) => !cat || t.cat === cat), kind) : 0;
    const g = r.params.g || F.autoGroup(p, first), ser = F.series(shown, kind, p, g, first);
    const cats = F.byCategory(tx, kind), n = shown.filter((t) => t.kind === kind).length;
    const days = Math.max(1, F.daysBetween(p.from || first, p.to) + 1);
    let h = periodBar(key);
    h += '<div class="card"><div class="row" style="justify-content:space-between;align-items:flex-end"><div><div class="small muted">' + (kind === "out" ? "Расходы" : "Доходы") + (cat ? " · " + esc(cat) : "") + '</div><div class="big" style="color:var(' + (kind === "out" ? "--ink" : "--good") + ')">' + money(cur) + "</div>" + arrow(cur, prev, kind === "in") + '</div><div style="text-align:right" class="small muted">операций: ' + n + "<br>в день ≈ " + money(Math.round(cur / days)) + "</div></div></div>";
    h += '<div class="card"><h3>По ' + (g === "day" ? "дням" : g === "week" ? "неделям" : "месяцам") + "</h3>" + A.seg([["day", "Дни"], ["week", "Недели"], ["month", "Месяцы"]], g, "fgroup") + A.charts.bars(ser.map((s) => ({ x: xLabel(s.k, g), v: s.v })), { color: kind === "out" ? "#E3899A" : "#7F9C7A", fmt: money, h: 150 }) + "</div>";
    if (cats.length) {
      h += '<div class="card"><h3>По категориям</h3>' + (cat ? '<button class="chip on" data-a="fcat" data-v="">' + esc(cat) + " ✕</button>" : "") + '<div class="list">' + cats.map((c) => '<div class="item" data-a="fcat" data-v="' + esc(c.cat) + '"><span class="dot" style="background:' + A.catColor(c.cat) + '"></span><div class="tx"><b>' + esc(c.cat) + '</b></div><div style="text-align:right"><b>' + money(c.v) + '</b><div class="small muted">' + Math.round((c.v / (F.total(tx, kind) || 1)) * 100) + "%</div></div></div>").join("") + "</div></div>";
    }
    const list = shown.filter((t) => t.kind === kind).sort((a, b) => (a.date < b.date ? 1 : a.date > b.date ? -1 : 0)).slice(0, 40);
    if (list.length) h += '<div class="card"><h3>Последние операции</h3><div class="list">' + list.map((t) => '<div class="item" data-a="ftx" data-id="' + t.id + '"><span class="dot" style="background:' + A.catColor(t.cat) + '"></span><div class="tx"><b>' + esc(t.cat) + (t.sub ? " · " + esc(t.sub) : "") + "</b><small>" + fmtDate(t.date, { dow: true }) + (t.note ? " · " + esc(t.note) : "") + "</small></div><b>" + money(t.amt) + "</b></div>").join("") + "</div></div>";
    else h += '<div class="card"><p class="small muted">За этот период операций нет.</p></div>';
    return h;
  };

  const calHtml = (r) => {
    const mk = (r.params.m || today().slice(0, 7)), kind = r.params.k === "in" ? "in" : "out";
    const cells = F.calendar(A.col("tx"), mk, kind), total = sum(cells.map((c) => c.v)), max = Math.max(1, ...cells.map((c) => c.v));
    const sel = r.params.d || "";
    let h = '<div class="datenav"><button class="icon-btn" data-a="cmnav" data-v="-1" aria-label="Назад">‹</button><div class="dn-t" style="display:flex;align-items:center;justify-content:center">' + esc(A.monthTitle(mk)) + '</div><button class="icon-btn" data-a="cmnav" data-v="1" aria-label="Вперёд">›</button></div>';
    h += A.seg([["out", "Расходы"], ["in", "Доходы"]], kind, "ckind");
    h += '<div class="card"><div class="small muted">За месяц</div><div class="big">' + money(total) + '</div><div class="fcal">' + ["пн", "вт", "ср", "чт", "пт", "сб", "вс"].map((d) => '<i class="h">' + d + "</i>").join("") + cells.map((c) => c.date ? '<button class="d' + (c.date === sel ? " sel" : "") + (c.date === today() ? " now" : "") + '" data-a="cday" data-v="' + c.date + '" style="' + (c.v ? "background:rgba(" + (kind === "out" ? "227,137,154" : "127,156,122") + "," + (0.12 + 0.5 * c.v / max).toFixed(2) + ")" : "") + '"><span>' + c.day + "</span><b>" + (c.v ? F.short(c.v) : "") + "</b></button>" : "<i></i>").join("") + "</div></div>";
    if (sel) {
      const rows = A.col("tx").filter((t) => t.date === sel && (t.kind === kind));
      h += '<div class="card"><h3>' + fmtDate(sel, { dow: true }) + '</h3><div class="list">' + (rows.length ? rows.map((t) => '<div class="item" data-a="ftx" data-id="' + t.id + '"><span class="dot" style="background:' + A.catColor(t.cat) + '"></span><div class="tx"><b>' + esc(t.cat) + "</b><small>" + esc(t.note || t.sub || "") + "</small></div><b>" + money(t.amt) + "</b></div>").join("") : '<p class="small muted">Операций нет.</p>') + "</div></div>";
    }
    return h;
  };

  const calcHtml = (r) => {
    const w = r.params.w || "loan", v = (k, d) => (r.params[k] != null && r.params[k] !== "" ? r.params[k] : d);
    let h = A.seg([["loan", "Кредит"], ["dep", "Вклад"]], w, "cwhich"), res = "";
    if (w === "loan") {
      const x = F.loan(+v("a", 0), +v("r", 0), +v("n", 0));
      res = x ? '<div class="grid3"><div class="stat"><small>Платёж в месяц</small><b>' + money(x.payment) + '</b></div><div class="stat"><small>Всего выплат</small><b>' + money(x.total) + '</b></div><div class="stat"><small>Переплата</small><b style="color:var(--bad)">' + money(x.over) + "</b></div></div>" : '<p class="small muted">Введите сумму и срок.</p>';
      h += '<div class="card"><div class="form"><div class="fld"><label>Сумма кредита, ₽</label><input inputmode="decimal" data-c="cin" data-k="a" value="' + esc(v("a", "")) + '"></div><div class="fld"><label>Ставка, % годовых</label><input inputmode="decimal" data-c="cin" data-k="r" value="' + esc(v("r", "")) + '"></div><div class="fld"><label>Срок, мес.</label><input inputmode="numeric" data-c="cin" data-k="n" value="' + esc(v("n", "")) + '"></div></div><p class="small muted">Аннуитетный платёж. Расчёт приблизительный, без комиссий и страховок.</p></div>';
    } else {
      const x = F.deposit(+v("a", 0), +v("r", 0), +v("n", 0), +v("m", 0), v("cap", "1") === "1");
      res = +v("n", 0) > 0 ? '<div class="grid3"><div class="stat"><small>Итого</small><b>' + money(x.end) + '</b></div><div class="stat"><small>Вложено</small><b>' + money(x.put) + '</b></div><div class="stat"><small>Доход</small><b style="color:var(--good)">' + money(x.income) + "</b></div></div>" : '<p class="small muted">Введите срок.</p>';
      h += '<div class="card"><div class="form"><div class="fld"><label>Начальная сумма, ₽</label><input inputmode="decimal" data-c="cin" data-k="a" value="' + esc(v("a", "")) + '"></div><div class="fld"><label>Ставка, % годовых</label><input inputmode="decimal" data-c="cin" data-k="r" value="' + esc(v("r", "")) + '"></div><div class="fld"><label>Срок, мес.</label><input inputmode="numeric" data-c="cin" data-k="n" value="' + esc(v("n", "")) + '"></div><div class="fld"><label>Пополнение в месяц, ₽</label><input inputmode="decimal" data-c="cin" data-k="m" value="' + esc(v("m", "")) + '"></div></div><label class="switch"><input type="checkbox" data-c="ccap"' + (v("cap", "1") === "1" ? " checked" : "") + "><span></span>Проценты прибавляются к вкладу (капитализация)</label></div>";
    }
    return h + '<div class="card" id="cres">' + res + "</div>";
  };

  A.finTabHtml = (tab, r) => (tab === "fout" || tab === "fin" ? flowHtml(tab, r) : tab === "fcal" ? calHtml(r) : calcHtml(r));

  A.finTabBind = (el, r) => {
    const tab = r.args[0], q = () => A.route().params;
    const setP = (o) => { const p = Object.assign({}, q(), o); const s = Object.entries(p).filter(([, x]) => x !== "" && x != null).map(([k, x]) => k + "=" + encodeURIComponent(x)).join("&"); A.go("money/" + tab + (s ? "?" + s : ""), true); };
    A.bind(el, {
      fper(b) { const t = b.dataset.v; if (t === "c") { A.formSheet("Свой период", [{ k: "a", label: "С", type: "date" }, { k: "b", label: "По", type: "date" }], { a: today().slice(0, 8) + "01", b: today() }, (o) => { setP({ p: "c:" + o.a + ":" + o.b }); }); return; } setP({ p: keyOfType(t, pkey(A.route())) }); },
      fshift(b) { setP({ p: F.shift(pkey(A.route()), +b.dataset.v) }); },
      fgroup(b) { setP({ g: b.dataset.v }); },
      fcat(b) { setP({ cat: b.dataset.v === q().cat ? "" : b.dataset.v }); },
      ftx(b) { A.edit.tx(A.byId("tx", b.dataset.id)); },
      cmnav(b) { setP({ m: F.shift("m:" + (q().m || today().slice(0, 7)), +b.dataset.v).slice(2), d: "" }); },
      ckind(b) { setP({ k: b.dataset.v }); },
      cday(b) { setP({ d: q().d === b.dataset.v ? "" : b.dataset.v }); },
      cwhich(b) { A.go("money/fcalc?w=" + b.dataset.v, true); },
      cin(b) { const o = {}; o[b.dataset.k] = b.value; const p = Object.assign({}, q(), o); history.replaceState(null, "", "#/money/fcalc?" + Object.entries(p).map(([k, x]) => k + "=" + encodeURIComponent(x)).join("&")); const rr = A.route(); const box = el.querySelector("#cres"); const tmp = document.createElement("div"); tmp.innerHTML = calcHtml(rr); const nb = tmp.querySelector("#cres"); if (nb && box) box.innerHTML = nb.innerHTML; },
      ccap(b) { setP({ cap: b.checked ? "1" : "0" }); }
    });
  };

  /* Слияние категорий: кнопка в «Категории» → выбрать, во что влить. */
  A.mergeCatDialog = (kind, name) => {
    const opts = (A.db().cats[kind] || []).map((c) => c.name).filter((n) => n !== name);
    if (!opts.length) return A.toast("Нет другой категории для слияния");
    const n = A.col("tx").filter((t) => t.cat === name).length;
    A.formSheet("Слить «" + name + "»", [{ k: "to", label: "Влить в категорию", type: "select", opts: opts.map((x) => [x, x]) }], { to: opts[0] }, (o) => {
      A.confirm("Перенести " + n + " операций из «" + name + "» в «" + o.to + "»? Категория «" + name + "» будет удалена, лимит бюджета сложится.", () => { const k = F.mergeCats(A.db(), name, o.to); A.save(); A.toast("Перенесено операций: " + k); A.refresh(); }, "Слить");
    }, { saveLabel: "Далее" });
  };
  /* Сумма выражением: «120+45-10» → 155 (если это не обычное число). */
  A.parseAmount = (v) => { const s = String(v == null ? "" : v).trim(); if (!s) return null; const n = Number(s.replace(",", ".")); if (/^\d+([.,]\d+)?$/.test(s) && Number.isFinite(n)) return n; return F.evalSum(s); };
})();
