// Тесты расчётов финансов (выдуманные данные): node --test put-zhizni/tests/*.test.js
const test = require("node:test");
const assert = require("node:assert/strict");
const F = require("../app/src/main/assets/www/js/fin-stats.js");

test("evalSum: выражения и мусор", () => {
  assert.equal(F.evalSum("120+45-10"), 155);
  assert.equal(F.evalSum("2*350"), 700);
  assert.equal(F.evalSum("(100+20)/3"), 40);
  assert.equal(F.evalSum("12,5+0,5"), 13);
  assert.equal(F.evalSum("-5+10"), 5);
  assert.equal(F.evalSum("1/0"), null);
  assert.equal(F.evalSum("abc"), null);
  assert.equal(F.evalSum("1+"), null);
  assert.equal(F.evalSum("alert(1)"), null);
  assert.equal(F.evalSum(""), null);
});
test("period: месяц, год, N дней, свой, всё время", () => {
  assert.deepEqual(F.period("m:2024-02", "2026-05-10"), { key: "m:2024-02", from: "2024-02-01", to: "2024-02-29" });
  assert.equal(F.period("y:2026", "2026-05-10").to, "2026-12-31");
  assert.deepEqual(F.period("d:7", "2026-03-03"), { key: "d:7", from: "2026-02-25", to: "2026-03-03" });
  assert.equal(F.period("c:2026-05-10:2026-05-01", "2026-06-01").from, "2026-05-01");
  assert.equal(F.period("all", "2026-06-01").from, null);
  assert.equal(F.period("мусор", "2026-06-01").key, "m:2026-06");
});
test("shift и prevPeriod через границу года", () => {
  assert.equal(F.shift("m:2026-01", -1), "m:2025-12");
  assert.equal(F.shift("m:2026-12", 1), "m:2027-01");
  assert.equal(F.shift("y:2026", -1), "y:2025");
  assert.equal(F.prevPeriod(F.period("m:2026-01", "2026-01-15")).from, "2025-12-01");
  assert.equal(F.prevPeriod(F.period("d:10", "2026-03-10")).to, "2026-02-28");
});
test("series: пустые дни = 0, недели с понедельника, месяцы", () => {
  const tx = [{ kind: "out", amt: 100, date: "2026-03-02" }, { kind: "out", amt: 50, date: "2026-03-04" }, { kind: "in", amt: 999, date: "2026-03-04" }, { kind: "move", amt: 7, date: "2026-03-04" }];
  const d = F.series(tx, "out", F.period("d:7", "2026-03-08"), "day");
  assert.equal(d.length, 7); assert.equal(d.reduce((s, x) => s + x.v, 0), 150);
  const w = F.series(tx, "out", F.period("m:2026-03", "2026-03-31"), "week");
  assert.equal(w[0].k, "2026-02-23"); assert.equal(w.find((x) => x.k === "2026-03-02").v, 150);
  const m = F.series(tx, "out", F.period("y:2026", "2026-12-31"), "month");
  assert.equal(m.length, 12); assert.equal(m[2].v, 150);
  assert.equal(F.total(tx, "out"), 150);
});
test("autoGroup", () => {
  assert.equal(F.autoGroup(F.period("m:2026-03", "2026-03-31")), "day");
  assert.equal(F.autoGroup(F.period("d:90", "2026-03-31")), "week");
  assert.equal(F.autoGroup(F.period("y:2026", "2026-12-31")), "month");
});
test("calendar: сдвиг первой недели и сумма по дню", () => {
  const c = F.calendar([{ kind: "out", amt: 850, date: "2026-03-01" }, { kind: "out", amt: 50, date: "2026-03-01" }], "2026-03", "out");
  assert.equal(c.length % 7, 0); assert.equal(c.findIndex((x) => x.date === "2026-03-01"), 6); assert.equal(c[6].v, 900);
});
test("short: 850 / 1,2к / 15к / 1,3м", () => {
  assert.deepEqual([850, 1200, 15000, 1300000].map(F.short), ["850", "1,2к", "15к", "1,3м"]);
});
test("loan и deposit", () => {
  const l = F.loan(120000, 0, 12); assert.equal(l.payment, 10000); assert.equal(l.over, 0);
  const l2 = F.loan(100000, 12, 12); assert.ok(Math.abs(l2.payment - 8884.88) < 0.5);
  assert.equal(F.loan(0, 5, 12), null);
  const d = F.deposit(100000, 12, 12, 0, true); assert.ok(Math.abs(d.end - 112682.5) < 1);
  assert.equal(F.deposit(1000, 10, 12, 100, false).put, 2200);
});
test("mergeCats: операции, бюджет, список категорий", () => {
  const db = { tx: [{ cat: "Кафе" }, { cat: "Еда" }], budgets: { Кафе: 3000, Еда: 10000 }, recurring: [{ cat: "Кафе" }], cats: { out: [{ name: "Кафе" }, { name: "Еда" }], in: [] } };
  assert.equal(F.mergeCats(db, "Кафе", "Еда"), 1);
  assert.equal(db.tx[0].cat, "Еда"); assert.equal(db.budgets.Еда, 13000); assert.equal(db.budgets.Кафе, undefined);
  assert.deepEqual(db.cats.out.map((c) => c.name), ["Еда"]); assert.equal(db.recurring[0].cat, "Еда");
  assert.equal(F.mergeCats(db, "Еда", "Еда"), 0);
});
