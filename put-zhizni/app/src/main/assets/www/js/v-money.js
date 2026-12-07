/* Финансы: счета, доходы и расходы, бюджеты, цели накоплений, регулярные платежи, финплан месяца. */
(function () {
  "use strict";
  const A = window.App;
  const { esc, today, fmtN, fmtShort, fmtDate, money, sum, pad } = A;
  A.edit = A.edit || {};
  const PAL = ["#8E7CC3", "#7F9C7A", "#EFA984", "#C9A45C", "#E3899A", "#7DB0D6", "#B6A6D9", "#9CC5A1", "#F3C29F", "#D8C08A", "#EBB0BC", "#A9CBE5", "#C9C3D3"];

  A.edit.tx = (t) => {
    const isNew = !t || !t.id;
    t = Object.assign({ kind: "out", date: today(), amt: "", cat: "Еда", sub: "", acc: (A.col("accounts")[1] || A.col("accounts")[0] || {}).id || "", note: "", src: "" }, t || {});
    const fields = () => [
      { k: "kind", label: "Тип", type: "chips", opts: [["out", "Расход"], ["in", "Доход"], ["move", "Перевод"]] },
      { k: "amt", label: "Сумма, ₽ (можно считать: 120+45-10)", type: "text", req: true }, { k: "date", label: "Дата", type: "date" },
      { k: "cat", label: "Категория", type: "select", opts: t.kind === "in" ? A.incCats() : A.expCats() },
      { k: "sub", label: t.kind === "in" ? "Источник" : "Подкатегория" },
      { k: "acc", label: t.kind === "move" ? "Со счёта" : "Счёт", type: "select", opts: A.col("accounts").map((a) => [a.id, a.name]) },
      { k: "to", label: "На счёт (для перевода)", type: "select", opts: [["", "—"]].concat(A.col("accounts").map((a) => [a.id, a.name])) },
      { k: "note", label: "Комментарий", type: "textarea" }
    ];
    const open = () => {
      const w = A.formSheet(isNew ? (t.kind === "in" ? "Доход" : t.kind === "move" ? "Перевод" : "Расход") : "Операция", fields(), t, (o) => {
        Object.assign(t, o);
        const amt = A.parseAmount(t.amt); if (!(amt > 0)) { A.toast("Не получилось посчитать сумму"); return false; } t.amt = amt;
        if (t.kind === "move" && (!t.to || t.to === t.acc)) { A.toast("Выберите другой счёт"); return false; }
        A.upsert("tx", t); A.budgetWarn(t); A.refresh();
      }, isNew ? {} : { onDelete: () => { A.remove("tx", t.id); A.refresh(); } });
      // смена типа перестраивает список категорий
      w.querySelector('.chips[data-field="kind"]').addEventListener("click", (e) => {
        const c = e.target.closest(".chip"); if (!c || c.dataset.v === t.kind) return;
        Object.assign(t, A.readForm(w, fields())); t.kind = c.dataset.v; t.cat = t.kind === "in" ? A.incCats()[0] : A.expCats()[0];
        A.closeSheet(); setTimeout(open, 230);
      });
      const amt = w.querySelector('[name="amt"]'); if (amt && isNew) setTimeout(() => amt.focus(), 250);
    };
    open();
  };
  A.edit.account = (a) => A.formSheet(a ? "Счёт" : "Новый счёт", [
    { k: "emoji", label: "Иконка", type: "icon" }, { k: "name", label: "Название", req: true },
    { k: "type", label: "Тип", type: "select", opts: [["cash", "Кошелёк / наличные"], ["card", "Банковская карта"], ["savings", "Сбережения"], ["crypto", "Крипто"], ["other", "Другое"]] },
    { k: "start", label: "Начальный баланс, ₽", type: "number" },
    { k: "color", label: "Цвет", type: "chips", opts: A.PAL.map((c) => [c, "●"]) },
    { k: "card4", label: "Последние 4 цифры карты (для импорта SMS)", ph: "1234" },
    { k: "archived", label: "Архив", type: "check", text: "Счёт в архиве" }
  ], a || { type: "card", start: 0, emoji: "{{i:credit-card}}", color: A.PAL[A.col("accounts").length % A.PAL.length] }, (o) => { A.upsert("accounts", Object.assign(a || {}, o)); A.refresh(); },
    Object.assign({ after: (w) => w.querySelectorAll('.chips[data-field="color"] .chip').forEach((c) => (c.style.color = c.dataset.v)) }, a ? { onDelete: () => { if (A.col("tx").some((t) => t.acc === a.id)) { A.toast("По счёту есть операции — лучше отправьте его в архив"); return; } A.remove("accounts", a.id); A.refresh(); } } : {}));
  A.accIcon = (a) => a.emoji || ({ cash: "{{i:banknote}}", card: "{{i:credit-card}}", savings: "{{i:landmark}}", crypto: "{{i:coins}}" }[a.type] || "{{i:wallet}}");
  // Предупреждение при приближении к лимиту категории или общего бюджета.
  A.budgetWarn = (t) => {
    if (t.kind !== "out") return;
    const B = A.db().budgets, mk = t.date.slice(0, 7), out = A.monthTx(mk).filter((x) => x.kind === "out");
    const msgs = [];
    const chk = (name, spent, lim) => { if (!lim) return; const p = spent / lim; if (p >= 1) msgs.push("{{i:triangle-alert}} «" + name + "»: лимит превышен (" + Math.round(p * 100) + "%)"); else if (p >= 0.85) msgs.push("«" + name + "»: израсходовано " + Math.round(p * 100) + "% лимита"); };
    chk(t.cat, sum(out.filter((x) => x.cat === t.cat).map((x) => x.amt)), B[t.cat]);
    chk("Общий бюджет", sum(out.map((x) => x.amt)), B.__total);
    if (msgs.length) setTimeout(() => A.toast(msgs.join(" · ")), 300);
  };
  A.edit.saving = (g) => A.formSheet(g ? "Цель накоплений" : "Новая цель", [{ k: "name", label: "Название", req: true, full: true }, { k: "target", label: "Целевая сумма", type: "number", req: true }, { k: "cur", label: "Накоплено сейчас", type: "number" }, { k: "deadline", label: "Срок", type: "date" }, { k: "monthly", label: "Регулярный взнос в месяц", type: "number" }, { k: "why", label: "Какую ценность обслуживает", full: true }], g || {}, (o) => { A.upsert("savings", Object.assign(g || {}, o)); A.refresh(); }, g ? { onDelete: () => { A.remove("savings", g.id); A.refresh(); } } : {});
  A.edit.recurring = (r) => A.formSheet(r && r.id ? "Регулярная операция" : "Новая регулярная операция", [
    { k: "name", label: "Название", req: true, full: true, ph: "Подписка, аренда, связь…" }, { k: "amt", label: "Сумма", type: "number", req: true },
    { k: "kind", label: "Тип", type: "select", opts: [["out", "Расход"], ["in", "Доход"]] }, { k: "cat", label: "Категория", type: "select", opts: () => A.expCats().concat(A.incCats()) },
    { k: "acc", label: "Счёт", type: "select", opts: A.col("accounts").map((a) => [a.id, a.name]) },
    { k: "period", label: "Период", type: "select", opts: [["month", "Ежемесячно"], ["week", "Еженедельно"], ["year", "Ежегодно"]] },
    { k: "next", label: "Следующая дата", type: "date", req: true },
    { k: "auto", label: "Запись", type: "check", text: "Создавать операцию автоматически в срок" },
    { k: "notifyDays", label: "Уведомить заранее", type: "select", opts: [[0, "в день платежа"], [1, "за 1 день"], [2, "за 2 дня"], [3, "за 3 дня"], [7, "за неделю"]] },
    { k: "active", label: "Статус", type: "check", text: "Активен" }
  ], Object.assign({ kind: "out", cat: "Подписки", period: "month", next: today(), active: true, auto: false, notifyDays: 1 }, r || {}), (o) => { o.notifyDays = +o.notifyDays || 0; const x = Object.assign(r || {}, o); x.dom = A.parse(x.next).getDate(); A.upsert("recurring", x); A.processRecurring(); A.syncReminders(); A.refresh(); }, r && r.id ? { onDelete: () => { A.remove("recurring", r.id); A.syncReminders(); A.refresh(); } } : {});

  const monthNav = (mk) => '<div class="datenav"><button class="icon-btn" data-a="mnav" data-v="-1">‹</button><div class="dn-t" style="display:flex;align-items:center;justify-content:center">' + esc(A.monthTitle(mk)) + '</div><button class="icon-btn" data-a="mnav" data-v="1">›</button></div>';

  A.view("money", {
    title: "Финансы",
    actions(el) { el.innerHTML = '<button class="icon-btn" onclick="App.edit.tx({kind:\'out\'})" aria-label="Расход">−</button><button class="icon-btn" onclick="App.edit.tx({kind:\'in\'})" aria-label="Доход">{{i:plus}}</button>'; },
    render(el, r) {
      const tab = r.args[0] || "overview", mk = r.params.m || today().slice(0, 7);
      const tx = A.monthTx(mk), inc = sum(tx.filter((t) => t.kind === "in").map((t) => t.amt)), out = sum(tx.filter((t) => t.kind === "out").map((t) => t.amt));
      const B = A.db().budgets;
      let h = A.seg([["overview", "Обзор"], ["ops", "Операции"], ["fout", "Расходы"], ["fin", "Доходы"], ["fcal", "Календарь"], ["sber", "Сбербанк"], ["budget", "Бюджет"], ["reports", "Отчёты"], ["fcalc", "Калькуляторы"], ["save", "Накопления"], ["rec", "Регулярные"], ["cats", "Категории"], ["import", "Импорт"], ["plan", "План месяца"]], tab, "tab");
      if (!["save", "rec", "cats", "import", "reports", "sber", "fout", "fin", "fcal", "fcalc"].includes(tab)) h += monthNav(mk);
      const byCat = {}; tx.filter((t) => t.kind === "out").forEach((t) => (byCat[t.cat] = (byCat[t.cat] || 0) + t.amt));
      if (tab === "overview") {
        h += '<div class="grid3"><div class="stat"><small>Доходы</small><b style="color:var(--good)">' + money(inc) + '</b></div><div class="stat"><small>Расходы</small><b style="color:var(--bad)">' + money(out) + '</b></div><div class="stat"><small>Разница</small><b>' + money(inc - out) + "</b></div></div>";
        h += '<div class="card" style="margin-top:12px"><h3>Счета<span class="sp"></span><button class="link" data-a="newAcc">+ счёт</button></h3>' + A.col("accounts").filter((a) => !a.archived).map((a) => '<div class="item" data-a="acc" data-id="' + a.id + '" style="border-left:4px solid ' + (a.color || "var(--line)") + ';padding-left:8px"><div class="ic">' + A.icon(A.accIcon(a)) + '</div><div class="tx"><b>' + esc(a.name) + "</b><small>" + ({ cash: "кошелёк", card: "карта" + (a.card4 ? " ··" + esc(a.card4) : ""), savings: "сбережения", crypto: "крипто", other: "" }[a.type] || "") + '</small></div><b class="num">' + money(A.accBalance(a)) + "</b></div>").join("") + '<div class="row between" style="margin-top:6px"><span class="muted">Итого</span><b>' + money(sum(A.col("accounts").filter((a) => !a.archived).map(A.accBalance))) + "</b></div>" + (A.col("accounts").some((a) => a.archived) ? '<details class="small" style="margin-top:6px"><summary class="muted">Архив счетов</summary>' + A.col("accounts").filter((a) => a.archived).map((a) => '<div class="item" data-a="acc" data-id="' + a.id + '"><div class="tx"><b>' + esc(a.name) + '</b></div><b class="num">' + money(A.accBalance(a)) + "</b></div>").join("") + "</details>" : "") + "</div>";
        if (Object.keys(byCat).length) h += '<div class="card"><h3>Расходы по категориям</h3>' + A.charts.donut(Object.entries(byCat).sort((a, b) => b[1] - a[1]).map(([n, v]) => ({ name: n, v, color: A.catColor(n) })), fmtN(out), "₽ за месяц") + "</div>";
        const budgets = Object.keys(B).filter((c) => B[c] > 0 && c !== "__total");
        if (B.__total) { const p2 = out / B.__total; h += '<div class="card"><h3>Общий бюджет</h3><div class="row small"><span class="grow">Потрачено</span><b>' + money(out) + " / " + money(B.__total) + "</b></div>" + A.bar(p2, p2 > 1 ? "var(--bad)" : p2 > 0.85 ? "var(--warn)" : "var(--sage)") + (p2 > 0.85 ? '<p class="small" style="color:var(--bad);margin-top:6px">' + (p2 > 1 ? "Лимит превышен" : "Близко к лимиту") + "</p>" : "") + "</div>"; }
        if (budgets.length) h += '<div class="card"><h3>Бюджеты</h3>' + budgets.map((c) => { const f = byCat[c] || 0, p = f / B[c]; return '<div style="margin:8px 0"><div class="row small"><span class="grow">' + esc(c) + "</span><b>" + money(f) + " / " + money(B[c]) + "</b></div>" + A.bar(p, p > 1 ? "var(--bad)" : p > 0.85 ? "var(--warn)" : "var(--sage)") + "</div>"; }).join("") + "</div>";
        const months = []; for (let i = 5; i >= 0; i--) { const d = new Date(); d.setDate(1); d.setMonth(d.getMonth() - i); const k = d.getFullYear() + "-" + pad(d.getMonth() + 1); const t2 = A.monthTx(k); months.push({ x: A.MON_SHORT[d.getMonth()], i: sum(t2.filter((t) => t.kind === "in").map((t) => t.amt)), o: sum(t2.filter((t) => t.kind === "out").map((t) => t.amt)) }); }
        h += '<div class="card"><h3>Расходы по месяцам</h3>' + A.charts.bars(months.map((m) => ({ x: m.x, v: m.o })), { color: "#E3899A", fmt: money }) + "</div>";
        h += '<div class="card tint"><p class="small">Деньги — средство свободы. Раз в месяц фиксируй доход, обязательные расходы, накопления и свободные деньги. Резерв — это «фонд свободы».</p></div>';
      } else if (A.finIsExtra(tab)) {
        h += A.finTabHtml(tab, r);
      } else if (tab === "ops") {
        if (A.native && A.native.bankAccess && !A.native.bankAccess()) h += '<div class="card tint"><div class="row"><span class="grow small">{{i:landmark}} Операции Сбербанка могут попадать сюда сами — из уведомлений СберБанк Онлайн и SMS 900.</span><button class="btn sm primary" data-a="bankSetup">Настроить</button></div></div>';
        const qq = (r.params.q || "").toLowerCase();
        const src = qq ? A.col("tx").filter((t) => [t.cat, t.sub, t.note].join(" ").toLowerCase().includes(qq)) : tx;
        h += '<input id="txq" data-c="txq" placeholder="{{i:search}} Поиск по категории или заметке (по всей истории)" value="' + esc(r.params.q || "") + '" style="margin-bottom:10px">' + (qq ? '<div class="small muted" style="margin-bottom:8px">Найдено: ' + src.length + " · сумма расходов " + money(sum(src.filter((t) => t.kind === "out").map((t) => t.amt))) + "</div>" : "");
        const list = src.slice().sort((a, b) => (b.date > a.date ? 1 : b.date < a.date ? -1 : 0));
        let last = "";
        h += '<div class="card"><div class="list">' + (list.length ? list.map((t) => { let s = ""; if (t.date !== last) { last = t.date; s += '<div class="small muted" style="margin-top:8px">' + fmtDate(t.date, { dow: true }) + "</div>"; } const acc = A.byId("accounts", t.acc); return s + '<div class="item" data-a="tx" data-id="' + t.id + '"><span class="dot" style="background:' + A.catColor(t.cat) + '"></span><div class="tx"><b>' + esc(t.kind === "move" ? "Перевод" : t.cat) + (t.src === "sms" ? " {{i:mail}}" : t.src === "push" ? " {{i:bell}}" : t.src === "import" ? " {{i:download}}" : "") + "</b><small>" + esc([t.sub, t.note, acc && acc.name].filter(Boolean).join(" · ")) + '</small></div><b class="num" style="color:' + (t.kind === "in" ? "var(--good)" : t.kind === "move" ? "var(--ink2)" : "var(--ink)") + '">' + (t.kind === "in" ? "+" : t.kind === "out" ? "−" : "") + money(t.amt) + "</b></div>"; }).join("") : A.empty("Операций за месяц нет")) + "</div></div>";
        h += '<button class="fab" data-a="newTx" aria-label="Добавить операцию">+</button>';
      } else if (tab === "budget") {
        h += '<div class="card"><h3>Месячные лимиты</h3><p class="small muted">План / факт / остаток / процент использования.</p><table class="tbl"><tr><th>Категория</th><th class="r">Лимит</th><th class="r">Факт</th><th class="r">Остаток</th></tr>' +
          A.expCats().map((c) => { const f = byCat[c] || 0, l = B[c] || 0; return "<tr><td>" + esc(c) + '</td><td class="r"><input data-c="bud" data-k="' + esc(c) + '" type="number" inputmode="numeric" value="' + (l || "") + '" style="width:90px;min-height:34px;padding:4px 8px;text-align:right"></td><td class="r">' + fmtN(f) + '</td><td class="r" style="color:' + (l && f > l ? "var(--bad)" : "inherit") + '">' + (l ? fmtN(l - f) + "<br><small>" + Math.round((f / l) * 100) + "%</small>" : "—") + "</td></tr>"; }).join("") +
          '<tr><td><b>Общий бюджет</b><br><small class="muted">на все расходы</small></td><td class="r"><input data-c="bud" data-k="__total" type="number" inputmode="numeric" value="' + (B.__total || "") + '" style="width:90px;min-height:34px;padding:4px 8px;text-align:right"></td><td class="r">' + fmtN(out) + '</td><td class="r">' + (B.__total ? fmtN(B.__total - out) + "<br><small>" + Math.round((out / B.__total) * 100) + "%</small>" : "—") + "</td></tr>" + '<tr><td><b>Сумма лимитов</b></td><td class="r"><b>' + fmtN(sum(Object.entries(B).filter(([k]) => k !== "__total").map(([, v]) => v))) + '</b></td><td class="r"><b>' + fmtN(out) + '</b></td><td class="r"></td></tr></table><p class="small muted">При 85% лимита и при превышении появится предупреждение.</p></div>';
      } else if (tab === "save") {
        h += '<div class="card"><h3>Цели накоплений<span class="sp"></span><button class="btn sm primary" data-a="newSave">+</button></h3>' + A.col("savings").map((g) => { const p = g.target ? g.cur / g.target : 0; const left = Math.max(0, g.target - g.cur); const months = g.monthly ? Math.ceil(left / g.monthly) : null; return '<div style="padding:10px 0;border-bottom:1px solid var(--line)"><div class="row" data-a="save" data-id="' + g.id + '"><div class="grow"><b>' + esc(g.name) + '</b><div class="small muted">' + money(g.cur) + " из " + money(g.target) + (g.deadline ? " · срок " + fmtDate(g.deadline) : "") + (months ? " · ≈ " + months + " мес. при взносе " + money(g.monthly) : "") + "</div></div><b>" + Math.round(p * 100) + "%</b></div>" + A.bar(p, "var(--gold)") + '<div class="btns"><button class="btn sm" data-a="dep" data-id="' + g.id + '">+ пополнить</button></div></div>'; }).join("") + "</div>";
      } else if (tab === "rec") {
        const rs = A.col("recurring");
        h += '<div class="card"><h3>Подписки и регулярные платежи<span class="sp"></span><button class="btn sm primary" data-a="newRec">+</button></h3>' + (rs.length ? rs.map((r2) => '<div class="item" data-a="rec" data-id="' + r2.id + '"><div class="ic">↻</div><div class="tx"><b>' + esc(r2.name) + "</b><small>" + ({ month: "ежемесячно", week: "еженедельно", year: "ежегодно" }[r2.period] || "") + " · следующий " + (r2.next ? fmtDate(r2.next) : "—") + (r2.auto ? " · авто" : " · напоминание") + (r2.active ? "" : " · выключен") + '</small></div><b class="num">' + money(r2.amt) + "</b></div>").join("") : A.empty("Нет регулярных платежей")) +
          '<p class="small muted">Если включено «автоматически», в день платежа создаётся запись операции. Иначе приходит напоминание.</p></div>';
        const monthly = sum(rs.filter((x) => x.active && x.kind !== "in").map((x) => (x.period === "week" ? x.amt * 4.33 : x.period === "year" ? x.amt / 12 : x.amt)));
        h += '<div class="stat"><small>Регулярные расходы в месяц (оценка)</small><b>' + money(monthly) + "</b></div>";
      } else if (tab === "reports") {
        const months = []; for (let i = 11; i >= 0; i--) { const d = new Date(); d.setDate(1); d.setMonth(d.getMonth() - i); const k = d.getFullYear() + "-" + pad(d.getMonth() + 1); const t2 = A.monthTx(k); const inc2 = sum(t2.filter((t) => t.kind === "in").map((t) => t.amt)), out2 = sum(t2.filter((t) => t.kind === "out").map((t) => t.amt)); months.push({ k, x: A.MON_SHORT[d.getMonth()], i: inc2, o: out2 }); }
        const per = r.params.per || "q", ms = per === "q" ? months.slice(-3) : months;
        h += A.seg([["q", "Квартал"], ["y", "Год"]], per, "rper");
        h += '<div class="card"><h3>Доходы и расходы</h3>' + A.charts.line([{ name: "Доходы", color: "#5DAE7B", data: ms.map((m) => ({ x: m.x, v: m.i })) }, { name: "Расходы", color: "#E3899A", data: ms.map((m) => ({ x: m.x, v: m.o })) }], { min: 0 }) + "</div>";
        h += '<div class="card"><h3>Сводка по месяцам</h3><table class="tbl"><tr><th>Месяц</th><th class="r">Доход</th><th class="r">Расход</th><th class="r">Остаток</th></tr>' + ms.slice().reverse().map((m) => "<tr><td>" + esc(A.monthTitle(m.k)) + '</td><td class="r">' + fmtN(m.i) + '</td><td class="r">' + fmtN(m.o) + '</td><td class="r" style="color:' + (m.i - m.o >= 0 ? "var(--good)" : "var(--bad)") + '">' + fmtN(m.i - m.o) + "</td></tr>").join("") + '<tr><td><b>Итого</b></td><td class="r"><b>' + fmtN(sum(ms.map((m) => m.i))) + '</b></td><td class="r"><b>' + fmtN(sum(ms.map((m) => m.o))) + '</b></td><td class="r"><b>' + fmtN(sum(ms.map((m) => m.i - m.o))) + "</b></td></tr></table></div>";
        const pc = {}; A.col("tx").filter((t) => t.kind === "out" && t.date.slice(0, 7) >= ms[0].k).forEach((t) => (pc[t.cat] = (pc[t.cat] || 0) + t.amt));
        if (Object.keys(pc).length) h += '<div class="card"><h3>Разбор по категориям за период</h3>' + A.charts.donut(Object.entries(pc).sort((a, b) => b[1] - a[1]).map(([n, v]) => ({ name: n, v, color: A.catColor(n) })), fmtN(sum(Object.values(pc))), "₽") + "</div>";
        const m1 = r.params.a || months[10].k, m2 = r.params.b || months[11].k;
        const catOf = (k) => { const o = {}; A.monthTx(k).filter((t) => t.kind === "out").forEach((t) => (o[t.cat] = (o[t.cat] || 0) + t.amt)); return o; };
        const c1 = catOf(m1), c2 = catOf(m2), cs = [...new Set(Object.keys(c1).concat(Object.keys(c2)))];
        h += '<div class="card"><h3>Сравнение месяцев</h3><div class="row"><select data-c="cmpA" class="grow">' + months.map((m) => '<option value="' + m.k + '"' + (m.k === m1 ? " selected" : "") + ">" + A.monthTitle(m.k) + "</option>").join("") + '</select><span>vs</span><select data-c="cmpB" class="grow">' + months.map((m) => '<option value="' + m.k + '"' + (m.k === m2 ? " selected" : "") + ">" + A.monthTitle(m.k) + "</option>").join("") + '</select></div><table class="tbl" style="margin-top:8px"><tr><th>Категория</th><th class="r">' + A.MON_SHORT[+m1.slice(5) - 1] + '</th><th class="r">' + A.MON_SHORT[+m2.slice(5) - 1] + '</th><th class="r">Δ</th></tr>' + cs.map((c) => { const a = c1[c] || 0, b2 = c2[c] || 0; return "<tr><td>" + esc(c) + '</td><td class="r">' + fmtN(a) + '</td><td class="r">' + fmtN(b2) + '</td><td class="r" style="color:' + (b2 > a ? "var(--bad)" : "var(--good)") + '">' + (b2 - a > 0 ? "+" : "") + fmtN(b2 - a) + "</td></tr>"; }).join("") + '<tr><td><b>Всего</b></td><td class="r"><b>' + fmtN(sum(Object.values(c1))) + '</b></td><td class="r"><b>' + fmtN(sum(Object.values(c2))) + '</b></td><td class="r"><b>' + fmtN(sum(Object.values(c2)) - sum(Object.values(c1))) + "</b></td></tr></table></div>";
      } else if (tab === "cats") {
        const C = A.db().cats;
        [["out", "Категории расходов"], ["in", "Категории доходов"]].forEach(([k, n]) => {
          h += '<div class="card"><h3>' + n + '<span class="sp"></span><button class="btn sm" data-a="catAdd" data-k="' + k + '">+</button></h3><div class="list">' + C[k].map((c, i) => '<div class="item"><span class="dot" style="background:' + c.color + ';width:16px;height:16px"></span><div class="tx tap" data-a="catEdit" data-k="' + k + '" data-i="' + i + '"><b>' + esc(c.name) + "</b><small>операций: " + A.col("tx").filter((t) => t.cat === c.name).length + '</small></div><button class="icon-btn" data-a="catMerge" data-k="' + k + '" data-i="' + i + '" aria-label="Слить с другой категорией" title="Слить с другой категорией">{{i:layers}}</button><button class="icon-btn" data-a="catUp" data-k="' + k + '" data-i="' + i + '" aria-label="Выше">↑</button></div>').join("") + "</div></div>";
        });
      } else if (tab === "import") {
        const L = A.col("importLog").slice().reverse();
        h += '<div class="card"><h3>{{i:notebook}} Импорт из тетради или файла</h3><p class="small">Вставьте строки из тетради или загрузите CSV/JSON. Формат строки свободный: сумма, дата и категория в любом порядке, например<br><code>12.09 350 еда Пятёрочка</code> · <code>+50000 зарплата 05.09</code> · <code>такси 420</code>.</p><textarea id="impT" rows="6" placeholder="Каждая операция — с новой строки"></textarea><div class="btns"><button class="btn primary" data-a="impParse">Разобрать</button><button class="btn" data-a="impFile">Загрузить CSV / JSON</button><button class="btn" data-a="impPhoto">{{i:camera}} Фото страницы</button></div><p class="small muted">Фото страницы сохраняется рядом с полем ввода, чтобы удобно переносить записи. Автоматическое распознавание рукописного текста без интернета в приложении недоступно.</p><div id="impPh"></div></div>';
        h += A.bankCard();
        h += '<div class="card"><h3>История импорта</h3>' + (L.length ? L.map((x) => '<div class="item"><div class="tx"><b>' + esc(x.source) + " · " + x.count + " опер.</b><small>" + new Date(x.at).toLocaleString("ru-RU") + " · " + (x.undone ? "отменён" : "сумма " + money(x.total || 0)) + "</small></div>" + (x.undone ? "" : '<button class="btn sm ghost" data-a="impUndo" data-id="' + x.id + '">Отменить</button>') + "</div>").join("") : A.empty("Импорта ещё не было")) + "</div>";
      } else if (tab === "sber") {
        h += sberHtml(r);
      } else if (tab === "plan") {
        const P = (A.db().finplan[mk] = A.db().finplan[mk] || {});
        const rows = [["inc", "Доход", inc], ["must", "Обязательные расходы", null], ["save", "Накопления / резерв", null], ["free", "Свободные деньги", null], ["inv", "Инвестиции / крупные цели", null]];
        h += '<div class="card"><h3>Финансовый план на месяц</h3><table class="tbl"><tr><th></th><th class="r">План</th><th class="r">Факт</th></tr>' + rows.map(([k, n, fact]) => "<tr><td>" + n + '</td><td class="r"><input data-c="fp" data-k="' + k + '" type="number" inputmode="numeric" value="' + esc(P[k] ?? "") + '" style="width:100px;min-height:34px;padding:4px 8px;text-align:right"></td><td class="r">' + (fact != null ? fmtN(fact) : '<input data-c="fp" data-k="' + k + '_f" type="number" inputmode="numeric" value="' + esc(P[k + "_f"] ?? "") + '" style="width:100px;min-height:34px;padding:4px 8px;text-align:right">') + "</td></tr>").join("") +
          '<tr><td><b>Итого (доход − распределено)</b></td><td class="r"><b>' + fmtN((+P.inc || 0) - (+P.must || 0) - (+P.save || 0) - (+P.free || 0) - (+P.inv || 0)) + "</b></td><td></td></tr></table>" +
          '<div class="fld full" style="margin-top:10px"><label>Цель по накоплениям</label><input data-c="fp" data-k="goal" value="' + esc(P.goal || "") + '"></div></div>';
      }
      return h;
    },
    bind(el, r) {
      const tab = r.args[0] || "overview";
      const mk = () => A.route().params.m || today().slice(0, 7);
      if (A.finIsExtra(tab)) A.finTabBind(el, r);
      A.bind(el, {
        tab(b) { A.go("money/" + b.dataset.v + (A.route().params.m ? "?m=" + A.route().params.m : ""), true); },
        mnav(b) { let [y, m] = mk().split("-").map(Number); m += +b.dataset.v; if (m < 1) { m = 12; y--; } if (m > 12) { m = 1; y++; } A.go("money/" + tab + "?m=" + y + "-" + pad(m), true); },
        tx(b) { A.edit.tx(A.byId("tx", b.dataset.id)); }, newTx() { A.edit.tx({ kind: "out" }); },
        acc(b) { A.edit.account(A.byId("accounts", b.dataset.id)); }, newAcc() { A.edit.account(); },
        newSave() { A.edit.saving(); }, save(b) { A.edit.saving(A.byId("savings", b.dataset.id)); },
        dep(b) { const g = A.byId("savings", b.dataset.id); A.formSheet("Пополнить: " + g.name, [{ k: "v", label: "Сумма", type: "number", req: true }], {}, (o) => { g.cur = (+g.cur || 0) + o.v; A.save(); A.toast("Накоплено " + money(g.cur)); A.refresh(); }); },
        newRec() { A.edit.recurring(); }, rec(b) { A.edit.recurring(A.byId("recurring", b.dataset.id)); },
        txq(b) { A.go("money/ops?q=" + encodeURIComponent(b.value.trim()), true); },
        bud(b) { const v = A.num(b.value, 0); if (v > 0) A.db().budgets[b.dataset.k] = v; else delete A.db().budgets[b.dataset.k]; A.save(); A.refresh(); },
        rper(b) { A.go("money/reports?per=" + b.dataset.v, true); },
        cmpA(b) { A.go("money/reports?per=" + (A.route().params.per || "q") + "&a=" + b.value + "&b=" + (A.route().params.b || ""), true); },
        cmpB(b) { A.go("money/reports?per=" + (A.route().params.per || "q") + "&b=" + b.value + "&a=" + (A.route().params.a || ""), true); },
        catAdd(b) { A.editCat(b.dataset.k); }, catEdit(b) { A.editCat(b.dataset.k, +b.dataset.i); },
        catMerge(b) { A.mergeCatDialog(b.dataset.k, A.db().cats[b.dataset.k][+b.dataset.i].name); },
        catUp(b) { const L = A.db().cats[b.dataset.k], i = +b.dataset.i; if (i > 0) { [L[i - 1], L[i]] = [L[i], L[i - 1]]; A.save(); A.refresh(); } },
        impParse() { A.importPreview(A.parseTxText(el.querySelector("#impT").value), "Тетрадь (текст)"); },
        async impFile() { const t = await A.pickFile(); if (!t) return; let rows; try { const j = JSON.parse(t); rows = (Array.isArray(j) ? j : j.tx || []).map((x) => ({ date: x.date || today(), amt: Math.abs(+x.amt || +x.amount || +x.sum || 0), kind: x.kind || ((+x.amt || +x.amount || 0) < 0 ? "out" : x.type === "income" ? "in" : "out"), cat: x.cat || x.category || "Другое", note: x.note || x.comment || "" })).filter((x) => x.amt); } catch (e) { rows = A.parseTxText(t); } A.importPreview(rows, "Файл"); },
        async impPhoto() { const url = await A.pickPhoto(3 / 4, 1200); if (!url) return; el.querySelector("#impPh").innerHTML = '<img src="' + url + '" style="width:100%;border-radius:10px;margin-top:8px" alt="Фото страницы">'; },
        impUndo(b) { const x = A.byId("importLog", b.dataset.id); A.confirm("Удалить " + x.count + " импортированных операций?", () => { A.db().tx = A.col("tx").filter((t) => !(x.txIds || []).includes(t.id)); x.undone = true; A.save(); A.refresh(); }, "Отменить импорт", true); },
        smsOn(b) { A.db().profile.smsImport = b.checked; A.save(); if (b.checked) A.smsImport(false); },
        bankAccess() { A.native.openBankAccess(); A.toast("Найдите «Путь жизни» и разрешите доступ"); },
        appSettings() { A.native.openAppSettings(); },
        bankSetup() { A.go("money/import"); },
        bankRebind() { try { A.native.bankRebind(); } catch (e) {} A.toast("Служба перезапускается…"); setTimeout(() => A.refresh(), 1500); },
        bankPaste() {
          A.formSheet("Вставить SMS от 900", [{ k: "t", label: "Текст одного или нескольких SMS (каждое с новой строки)", type: "textarea", rows: 10, full: true }], {}, (o) => {
            // каждая строка — отдельное SMS; строки-продолжения («Баланс …», со строчной буквы) приклеиваем к предыдущей
            const msgs = []; String(o.t || "").split(/\n/).map((x) => x.trim()).filter(Boolean).forEach((l) => { if (msgs.length && (/^(баланс|доступно|остаток)/i.test(l) || /^[a-zа-яё]/.test(l))) msgs[msgs.length - 1] += " " + l; else msgs.push(l); });
            const rows = msgs.map((m) => A.parseSberSms(m, Date.now())).filter(Boolean);
            if (!rows.length) return A.toast("Операций в тексте не найдено");
            setTimeout(() => A.importPreview(rows, "SMS (вставлено вручную)", { src: "sms" }), 350); // после закрытия формы
          });
        },
        bankNow() { A.bankSync(true); if (A.db().profile.smsImport || (A.native.smsAllowed && A.native.smsAllowed())) A.smsImport(false); },
        smsScan() { A.smsImport(true); },
        sbF(b) { A.go("money/sber?f=" + b.dataset.v + (A.route().params.q ? "&q=" + encodeURIComponent(A.route().params.q) : ""), true); },
        sbQ(b) { A.go("money/sber?f=" + (A.route().params.f || "all") + "&q=" + encodeURIComponent(b.value.trim()), true); },
        sbHist(b) { A.smsImport(true, +b.dataset.v); },
        fp(b) { const P = A.db().finplan[mk()]; P[b.dataset.k] = b.type === "number" ? (b.value === "" ? null : A.num(b.value)) : b.value; A.save(); if (b.type === "number") A.refresh(); }
      });
    }
  });

  A.editCat = (k, i) => {
    const L = A.db().cats[k], c = i != null ? L[i] : { name: "", color: A.PAL[L.length % A.PAL.length] };
    A.formSheet(i != null ? "Категория" : "Новая категория", [{ k: "name", label: "Название", req: true, full: true }, { k: "color", label: "Цвет", type: "chips", opts: A.PAL.map((x) => [x, "●"]) }], c, (o) => {
      if (i != null && o.name !== c.name) A.col("tx").forEach((t) => { if (t.cat === c.name) t.cat = o.name; });
      if (i != null && o.name !== c.name && A.db().budgets[c.name]) { A.db().budgets[o.name] = A.db().budgets[c.name]; delete A.db().budgets[c.name]; }
      Object.assign(c, o); if (i == null) L.push(c); A.save(); A.refresh();
    }, Object.assign({ after: (w) => w.querySelectorAll('.chips[data-field="color"] .chip').forEach((x) => (x.style.color = x.dataset.v)) }, i != null ? { onDelete: () => { L.splice(i, 1); A.save(); A.refresh(); } } : {}));
  };

  /* ---------- разбор строк «сумма / дата / категория» ---------- */
  const guessCat = (text, kind) => {
    const t = text.toLowerCase();
    const rules = [["Еда", /пят[её]рочк|pyaterochk|магнит|magnit|перекр[её]ст|perekrest|вкусвилл|vkusvill|лента|lenta|ашан|auchan|дикси|dixy|продукт|еда|кафе|cafe|ресторан|restoran|кофе|coffee|самокат|samokat|яндекс.?лавк|lavka|food|burger|kfc|бургер|пицц|pizza|суши|sushi/], ["Транспорт", /такси|taxi|метро|metro|транспорт|бензин|азс|лукойл|lukoil|газпромн|gazprom|автобус|парковк|parking|мосгортранс|тройка/], ["Здоровье", /аптек|apteka|клиник|врач|анализ|стомат|zdrav|здоров/], ["Одежда", /одежд|zara|h&m|uniqlo|lamoda|wildberries|обувь|gloria/], ["Красота", /салон|маникюр|красот|косметик|летуаль|letu|zolotoe yabloko|золотое яблоко|парикмах/], ["Развлечения", /кино|cinema|театр|концерт|билет|игр/], ["Подписки", /подписк|netflix|кинопоиск|kinopoisk|spotify|yandex.?plus|плюс|ivi|okko|apple\.com|google/], ["Жильё", /жкх|квартплат|аренд|коммунал|электроэнерг|мосэнерго|свет|газ\b|вода\b/], ["Обучение", /курс|обучен|школ|книг|литрес|litres/], ["Дом", /леруа|leroy|икеа|ikea|hoff|хозтовар|дом\b/], ["Подарки", /подар|цвет/]];
    if (kind === "in") return /зарплат|аванс|оклад|salary/.test(t) ? "Зарплата" : /кешб|cashback|процент/.test(t) ? "Проценты / кешбэк" : "Другое";
    for (const [c, re] of rules) if (re.test(t) && A.expCats().includes(c)) return c;
    return A.expCats().includes("Другое") ? "Другое" : A.expCats()[0];
  };
  A.guessCat = guessCat;
  A.parseTxText = (text) => {
    const y = new Date().getFullYear(), out = [];
    text.split(/\n+/).map((l) => l.trim()).filter(Boolean).forEach((line) => {
      let date = today(), rest = line;
      const dm = /(\d{1,2})[./](\d{1,2})(?:[./](\d{2,4}))?/.exec(rest);
      if (dm) { const yy = dm[3] ? (dm[3].length === 2 ? 2000 + +dm[3] : +dm[3]) : y; date = yy + "-" + pad(+dm[2]) + "-" + pad(+dm[1]); rest = rest.replace(dm[0], " "); }
      const am = /([+-]?)\s*(\d[\d\s]*(?:[.,]\d{1,2})?)\s*(?:р|₽|руб)?/i.exec(rest);
      if (!am) return;
      const amt = A.num(am[2].replace(/\s/g, ""), 0); if (!amt) return;
      rest = rest.replace(am[0], " ").replace(/\s+/g, " ").trim();
      const kind = am[1] === "+" || /зарплат|доход|аванс|зачисл|подар(ок|или) мне/i.test(rest) ? "in" : "out";
      const words = rest.split(" ");
      const cats = kind === "in" ? A.incCats() : A.expCats();
      let cat = cats.find((c) => words.some((w) => w.toLowerCase() === c.toLowerCase() || c.toLowerCase().startsWith(w.toLowerCase()) && w.length > 2));
      if (!cat) cat = guessCat(rest, kind);
      out.push({ date, amt, kind, cat, note: rest });
    });
    return out;
  };
  // Предпросмотр: пользователь проверяет строки и подтверждает импорт.
  A.importPreview = (rows, source, opts = {}) => {
    if (!rows.length) { A.toast("Не нашла операций в тексте"); return; }
    const acc = (A.col("accounts").find((a) => a.type === "card") || A.col("accounts")[0] || {}).id || "";
    const body = '<p class="small muted">Проверьте строки: снимите галочку с лишних, поправьте категорию.</p><div class="list">' + rows.map((x, i) => '<div class="item" style="gap:6px"><input type="checkbox" data-i="' + i + '" checked style="width:22px;min-height:22px"><div class="tx"><b style="color:' + (x.kind === "in" ? "var(--good)" : "var(--ink)") + '">' + (x.kind === "in" ? "+" : "−") + money(x.amt) + " · " + fmtShort(x.date) + "</b><small>" + esc(x.note || "") + '</small></div><select data-ci="' + i + '" style="width:130px;min-height:34px;padding:2px 6px">' + (x.kind === "in" ? A.incCats() : A.expCats()).map((c) => "<option" + (c === x.cat ? " selected" : "") + ">" + esc(c) + "</option>").join("") + "</select></div>").join("") + "</div>";
    A.sheet("Импорт: " + rows.length + " операций", body, { buttons: [{ label: "Отмена", cls: "ghost" }, { label: "Импортировать", cls: "primary", onClick: (w) => {
      const ids = [];
      rows.forEach((x, i) => { if (!w.querySelector('[data-i="' + i + '"]').checked) return; x.cat = w.querySelector('[data-ci="' + i + '"]').value; const t = A.upsert("tx", { date: x.date, amt: x.amt, kind: x.kind, cat: x.cat, sub: x.sub || "", note: x.note || "", acc: x.acc || acc, src: opts.src || "import", smsId: x.smsId }); ids.push(t.id); });
      A.upsert("importLog", { at: new Date().toISOString(), source, count: ids.length, txIds: ids, total: sum(rows.filter((x, i) => w.querySelector('[data-i="' + i + '"]').checked && x.kind === "out").map((x) => x.amt)) });
      A.toast("Импортировано: " + ids.length); A.refresh();
    } }] });
  };

  /* ---------- SMS Сбербанка ---------- */
  // Разбор SMS 900 и уведомлений СберБанк Онлайн: покупки, зарплата, переводы людям и от людей, наличные, возвраты, кешбэк.
  const ensureCat = (kind, name) => {
    const db = A.db(); if (!db.cats) return name;
    const list = kind === "in" ? db.cats.in : db.cats.out;
    if (!list.some((c) => c.name === name)) { list.push({ name, color: A.PAL[list.length % A.PAL.length] }); A.save(); }
    return name;
  };
  const AMT = /(\d{1,3}(?:[ ]\d{3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?)\s?(?:₽|руб(?:\.|лей|ля|ль)?|р\.?|RUB)(?![а-яёa-z])/gi;
  A.parseSber = (raw, ts) => {
    const b = String(raw || "").replace(/[    ]/g, " ").replace(/\s+/g, " ").trim();
    const low = b.toLowerCase();
    if (/код|пароль|никому не сообщайте|вход в сбербанк|отказ|недостаточно средств|не выполнен/.test(low)) return null;
    // первая сумма, перед которой не стоит «баланс» / «доступно»
    let am = null; AMT.lastIndex = 0; let m;
    while ((m = AMT.exec(b))) { const before = low.slice(Math.max(0, m.index - 14), m.index); if (/(баланс|доступно|остаток|лимит)[:\s]*$/.test(before)) continue; am = m; break; }
    if (!am) return null;
    const amt = A.num(am[1].replace(/ /g, ""), 0); if (!amt) return null;
    const after = b.slice(am.index + am[0].length).split(/баланс|доступно|остаток/i)[0].replace(/(?:карт[аы]?|card|mir|мир|visa|ecmc)[\s-]*\*?\d{4}/gi, "").replace(/^[\s.,:;–-]+|[\s.,:;–-]+$/g, "").trim();
    const card = /(?:\*|мир|mir|visa|ecmc|maestro|mastercard|сч[её]т|карт[аы]?|platinum)[\s-]*\*?(\d{4})(?!\d)/i.exec(b);
    const accObj = card ? A.col("accounts").find((a) => a.card4 === card[1]) : null;
    const d = ts ? A.iso(new Date(+ts)) : today();
    const base = { date: d, amt, sub: "Сбербанк", acc: accObj ? accObj.id : "" };
    const who = (s) => (s || "").replace(/^(на имя|получател[ья]:?|клиенту|для|от)\s+/i, "").replace(/\s*(через сбп|по номеру телефона).*$/i, "").slice(0, 60).trim();
    if (/между (своими|вашими) сч|на (свой|ваш) (вклад|сч[её]т)|перевод (себе|на копилку)|в копилку/.test(low)) return Object.assign(base, { kind: "move", cat: "Перевод", note: after.slice(0, 60) });
    if (/зарплат|аванс|заработн|оплата труда/.test(low)) return Object.assign(base, { kind: "in", cat: ensureCat("in", "Зарплата"), note: after.slice(0, 60) || "Зарплата" });
    if (/кешб[эе]к|кэшб[эе]к/.test(low)) return Object.assign(base, { kind: "in", cat: ensureCat("in", "Проценты / кешбэк"), note: "Кешбэк" });
    if (/капитализац|выплата процент|проценты по вклад/.test(low)) return Object.assign(base, { kind: "in", cat: ensureCat("in", "Проценты / кешбэк"), note: "Проценты" });
    if (/возврат|отмена покупки/.test(low)) return Object.assign(base, { kind: "in", cat: ensureCat("in", "Возвраты"), note: after.slice(0, 60) });
    const fromM = /(?:перевод от|поступил перевод от|зачислен перевод от|от)\s+([А-ЯЁA-Z][^\d,.;]{1,40}?[А-ЯЁA-Z]\.?)(?=[\s.,;]|$)/.exec(b) || /^([А-ЯЁ][а-яё]+(?:\s[А-ЯЁ][а-яё]+)?\s[А-ЯЁ]\.)\s+(?:перев[её]л|отправил)/.exec(b);
    if (/перевод от|перев[её]л\(?а?\)? вам|отправил\(?а?\)? вам|поступил перевод|зачислен перевод|входящий перевод/.test(low))
      return Object.assign(base, { kind: "in", cat: ensureCat("in", "Переводы от людей"), note: fromM ? who(fromM[1]) : "Перевод" });
    if (/зачислен|поступлен|пополнен|\+\s?\d/.test(low)) return Object.assign(base, { kind: "in", cat: ensureCat("in", "Другое"), note: after.slice(0, 60) });
    if (/выдача|сняти[ея] налич|банкомат|\batm\b/.test(low)) return Object.assign(base, { kind: "out", cat: ensureCat("out", "Наличные"), note: "Снятие наличных" });
    if (/перевод|перев[её]л|отправлен/.test(low) && !/оплат/.test(low)) {
      const toM = /(?:на имя|получател[ья]:?|клиенту|для)\s+([^\d,.;]{2,40})/i.exec(b);
      return Object.assign(base, { kind: "out", cat: ensureCat("out", "Переводы людям"), note: who(toM ? toM[1] : after) || "Перевод" });
    }
    if (/покупк|оплат|списан|плат[её]ж|автоплат|подписк/.test(low)) {
      const merchant = after || b.slice(0, am.index).replace(/^\S+\s+\d{1,2}:\d{2}\s*/, "").trim();
      return Object.assign(base, { kind: "out", cat: guessCat(merchant + " " + b, "out"), note: merchant.slice(0, 60) });
    }
    return null;
  };
  /* ---------- Подраздел «Сбербанк»: вся история операций, пришедших из уведомлений и SMS 900 ---------- */
  const isSber = (t) => t.sub === "Сбербанк" || t.src === "push" || t.src === "sms" || !!t.smsId || !!t.pushId;
  const sberHtml = (r) => {
    const f = r.params.f || "all", q = (r.params.q || "").toLowerCase();
    const all = A.col("tx").filter(isSber);
    let L = all.filter((t) => f === "all" || (f === "out" ? t.kind === "out" && !/Перевод/.test(t.cat) : f === "in" ? t.kind === "in" : /Перевод/.test(t.cat) || t.kind === "move"));
    if (q) L = L.filter((t) => [t.cat, t.note, t.sub].join(" ").toLowerCase().includes(q));
    L.sort((a, b) => (b.date + (b.ts || 0) > a.date + (a.ts || 0) ? 1 : -1));
    const tin = sum(all.filter((t) => t.kind === "in").map((t) => t.amt)), tout = sum(all.filter((t) => t.kind === "out").map((t) => t.amt));
    const first = all.reduce((m, t) => (!m || t.date < m ? t.date : m), "");
    let h = '<div class="card tint"><h3>{{i:landmark}} Сбербанк</h3><p class="small">Все операции, которые пришли из уведомлений СберБанк Онлайн и SMS 900' + (first ? ", с " + fmtDate(first) : "") + '. Всего: <b>' + all.length + "</b>.</p>" +
      '<div class="grid3"><div class="stat"><small>Поступления</small><b style="color:var(--good)">' + money(tin) + '</b></div><div class="stat"><small>Расходы</small><b style="color:var(--bad)">' + money(tout) + '</b></div><div class="stat"><small>Разница</small><b>' + money(tin - tout) + "</b></div></div>" +
      '<div class="btns" style="margin-top:10px"><button class="btn sm primary" data-a="bankNow">{{i:refresh-cw}} Синхронизировать</button></div>' +
      '<p class="small" style="margin:10px 0 4px"><b>Загрузить историю из SMS 900</b> — операции появятся в списке для проверки перед добавлением:</p><div class="chips">' +
      [[30, "месяц"], [90, "3 месяца"], [180, "полгода"], [365, "год"], [1095, "3 года"]].map(([d, n]) => '<button class="chip" data-a="sbHist" data-v="' + d + '">' + n + "</button>").join("") + "</div></div>";
    h += A.seg([["all", "Все"], ["out", "Покупки"], ["in", "Поступления"], ["tr", "Переводы"]], f, "sbF");
    h += '<input data-c="sbQ" placeholder="Поиск: магазин, человек, категория" value="' + esc(r.params.q || "") + '" style="margin:10px 0">';
    if (!L.length) h += A.empty(all.length ? "Ничего не найдено" : "Операций из Сбербанка пока нет — включите доступ к уведомлениям ниже или загрузите историю SMS");
    // по месяцам: итог месяца и список операций
    const byM = {}; L.forEach((t) => (byM[t.date.slice(0, 7)] = byM[t.date.slice(0, 7)] || []).push(t));
    Object.keys(byM).sort().reverse().forEach((k) => {
      const M = byM[k], i2 = sum(M.filter((t) => t.kind === "in").map((t) => t.amt)), o2 = sum(M.filter((t) => t.kind === "out").map((t) => t.amt));
      h += '<div class="card"><h3>' + esc(A.monthTitle(k)) + '<span class="sp"></span><small><span style="color:var(--good)">+' + fmtN(i2) + '</span> · <span style="color:var(--bad)">−' + fmtN(o2) + "</span></small></h3><div class=\"list\">" +
        M.map((t) => '<div class="item" data-a="tx" data-id="' + t.id + '"><span class="dot" style="background:' + A.catColor(t.cat) + '"></span><div class="tx"><b>' + esc(t.note || t.cat) + "</b><small>" + esc(fmtDate(t.date) + " · " + t.cat) + (t.src === "sms" ? " · SMS" : t.src === "push" ? " · push" : "") + '</small></div><b class="num" style="color:' + (t.kind === "in" ? "var(--good)" : "var(--ink)") + '">' + (t.kind === "in" ? "+" : t.kind === "out" ? "−" : "") + money(t.amt) + "</b></div>").join("") + "</div></div>";
    });
    h += A.bankCard();
    return h;
  };
  A.bankCard = () => {
    const paste = '<button class="btn sm" data-a="bankPaste">{{i:clipboard-list}} Вставить текст SMS</button>';
    if (!A.native) return '<div class="card"><h3>{{i:landmark}} Синхронизация со Сбербанком</h3><p class="small muted">Автоматическая синхронизация доступна в Android-приложении. Здесь можно вставить текст SMS вручную.</p><div class="btns">' + paste + "</div></div>";
    const N = A.native, p = A.db().profile;
    const push = N.bankAccess ? N.bankAccess() : false, sms = N.smsAllowed ? N.smsAllowed() : false;
    const ok = (v) => '<b style="color:' + (v ? "var(--good)" : "var(--bad)") + '">' + (v ? "включено" : "выключено") + "</b>";
    return '<div class="card"><h3>{{i:landmark}} Синхронизация со Сбербанком</h3>' +
      '<p class="small">Покупки, зарплата, переводы людям и от людей, снятие наличных, возвраты и кешбэк записываются в финансы автоматически — из уведомлений приложения СберБанк Онлайн и из SMS от 900. Приложение ничего не отправляет в интернет.</p>' +
      '<div class="item"><div class="tx"><b>Уведомления СберБанк Онлайн</b><small>основной способ: работает и без SMS-оповещений</small></div>' + ok(push) + "</div>" +
      '<div class="item"><div class="tx"><b>SMS от 900</b><small>история за 30 дней и новые SMS</small></div>' + ok(sms) + "</div>" +
      '<div class="btns" style="margin-top:8px">' + (push ? "" : '<button class="btn sm primary" data-a="bankAccess">Включить доступ к уведомлениям</button>') + '<button class="btn sm" data-a="bankNow">Синхронизировать сейчас</button><button class="btn sm" data-a="smsScan">SMS за 30 дней</button></div>' +
      '<label class="switch" style="margin-top:8px"><input type="checkbox" data-c="smsOn"' + (p.smsImport ? " checked" : "") + '><span></span>Читать SMS 900 при каждом открытии</label>' +
      (p.bankLast ? '<p class="small muted">Последняя синхронизация: ' + new Date(p.bankLast).toLocaleString("ru-RU") + "</p>" : "") +
      (!push || !sms ? '<details class="small" style="margin-top:8px"><summary><b>Не получается включить?</b></summary><ol style="padding-left:18px;margin:6px 0">' +
        "<li>Android 13 и новее блокирует доступ к уведомлениям и SMS у приложений, установленных не из магазина: переключатель серый или пишет «Ограниченная настройка».</li>" +
        '<li>Нажмите «Настройки приложения» ниже → меню ⋮ в правом верхнем углу → <b>«Разрешить ограниченные настройки»</b> и подтвердите.</li>' +
        "<li>Вернитесь и снова нажмите «Включить доступ к уведомлениям» → «Путь жизни» → разрешить. Для SMS — «Разрешения» → «SMS» → разрешить.</li>" +
        "<li>В приложении СберБанк Онлайн должны быть включены push-уведомления об операциях (Профиль → Настройки → Уведомления).</li>" +
        '<li>Номер карты: укажите последние 4 цифры в счёте — операции попадут на нужный счёт.</li></ol><button class="btn sm" data-a="appSettings">Настройки приложения</button></details>' : "") +
      (push && N.bankConnected && !N.bankConnected() ? '<div class="warn small" style="margin-top:8px">Доступ выдан, но служба чтения уведомлений сейчас не запущена системой (бывает после обновления приложения или из-за экономии батареи). <button class="link" data-a="bankRebind">Перезапустить службу</button>. Если не помогает — выключите и снова включите доступ к уведомлениям, а в настройках батареи разрешите приложению работу в фоне.</div>' : "") +
      '<div class="btns" style="margin-top:8px">' + paste + "</div>" + bankDebugHtml() + "</div>";
  };
  // журнал: что служба увидела в уведомлениях банка и SMS и что с этим сделала
  const bankDebugHtml = () => {
    if (!A.native || !A.native.bankDebug) return "";
    let L = []; try { L = JSON.parse(A.native.bankDebug() || "[]"); } catch (e) {}
    const rows = L.slice(-12).reverse();
    return '<details class="small" style="margin-top:8px"><summary><b>Что пришло от банка</b> (' + L.length + ')</summary>' +
      (rows.length ? rows.map((x) => '<div class="item" style="min-height:0;padding:6px 0"><div class="tx"><b style="font-size:12.5px">' + esc(new Date(x.ts).toLocaleString("ru-RU", { day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit" })) + " · " + esc(x.title || x.pkg) + '</b><small style="white-space:normal">' + esc(x.text) + "</small></div><span class=\"tag\">" + esc(x.v) + "</span></div>").join("")
        : '<p class="muted">Пока ничего. Если вы недавно получили SMS 900 или push от Сбера, а здесь пусто — служба не получает уведомления: проверьте доступ и нажмите «Перезапустить службу».</p>') + "</details>";
  };
  A.parseSberSms = (body, ts) => { const x = A.parseSber(body, ts); return x && x.kind !== "move" ? x : null; };

  // Очередь операций из уведомлений Сбербанка и SMS 900 (Android): разбор, защита от дублей, запись.
  A.bankSync = (manual) => {
    if (!A.native || !A.native.bankQueue) return 0;
    let list = []; try { list = JSON.parse(A.native.bankQueue() || "[]"); } catch (e) { list = []; }
    const tx = A.col("tx"), known = new Set(tx.map((t) => t.pushId).filter(Boolean)), done = [], added = [];
    list.forEach((q) => {
      done.push(q.id);
      if (known.has(q.id)) return;
      const x = A.parseSber((q.src === "push" ? q.title + " " : "") + q.text, q.ts); if (!x) return;
      // одна операция часто приходит и пушем, и SMS: совпадают дата, сумма и направление
      if (tx.some((t) => t.date === x.date && Math.abs(t.amt - x.amt) < 0.01 && t.kind === x.kind && (t.src === "push" || t.src === "sms") && Math.abs((t.ts || 0) - q.ts) < 15 * 60000)) return;
      if (x.kind === "move") return;
      const acc = x.acc || (A.col("accounts")[0] || {}).id || "";
      added.push(A.upsert("tx", Object.assign({}, x, { acc, src: q.src === "push" ? "push" : "sms", pushId: q.id, ts: q.ts })));
    });
    if (done.length) A.native.bankAck(JSON.stringify(done));
    const p = A.db().profile; p.bankLast = new Date().toISOString();
    if (added.length) {
      A.upsert("importLog", { at: new Date().toISOString(), source: "Сбербанк (уведомления и SMS)", count: added.length, txIds: added.map((t) => t.id), total: sum(added.filter((t) => t.kind === "out").map((t) => t.amt)) });
      A.toast("Из Сбербанка добавлено операций: " + added.length);
      if (manual) A.refresh(); else A.bgRefresh();
    } else if (manual) A.toast(list.length ? "Новых операций нет — всё уже в финансах" : "Очередь пуста: новые операции появятся после уведомлений банка");
    A.save();
    return added.length;
  };
  A.smsImport = async (manual, days) => {
    if (!A.native || !A.native.smsList) { if (manual) A.toast("История SMS доступна только в приложении на телефоне"); return; }
    if (manual) A.toast("Читаю SMS 900" + (days ? " за " + days + " дн." : "") + "…");
    const raw = await A.nativeCall("sms", () => A.native.smsList(days || (manual ? 30 : 3)));
    let list; try { list = JSON.parse(raw); } catch (e) { if (manual) A.toast("Нет доступа к SMS — разрешите чтение SMS"); return; }
    const known = new Set(A.col("tx").map((t) => t.smsId).filter(Boolean));
    const rows = list.filter((m) => !known.has(m.id)).map((m) => { const x = A.parseSberSms(m.body, m.date); if (x) x.smsId = m.id; return x; }).filter(Boolean);
    if (!rows.length) { if (manual) A.toast("Новых операций в SMS не найдено"); return; }
    if (manual) return A.importPreview(rows, "SMS 900", { src: "sms" });
    // Автоматический режим: добавляем сразу, запись в истории импорта позволяет отменить.
    const acc = (A.col("accounts").find((a) => a.type === "card") || {}).id || "";
    const ids = rows.map((x) => A.upsert("tx", Object.assign({ src: "sms" }, x, { acc: x.acc || acc })).id);
    A.upsert("importLog", { at: new Date().toISOString(), source: "SMS 900 (авто)", count: ids.length, txIds: ids, total: sum(rows.filter((x) => x.kind === "out").map((x) => x.amt)) });
    A.toast("Из SMS добавлено операций: " + ids.length);
  };
})();
