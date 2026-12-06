// Тесты оформления: node --test put-zhizni/tests/*.test.js
const test = require("node:test");
const assert = require("node:assert/strict");
const L = require("../app/src/main/assets/www/js/look-core.js");

test("normalize: мусор превращается в стандартные настройки", () => {
  assert.deepEqual(L.normalize(null), L.DEFAULT);
  assert.deepEqual(L.normalize({ bg: 999, fx: "x", round: -5, scale: 500, text: "red", font: "?", icons: 1 }), Object.assign({}, L.DEFAULT, { round: 0, scale: 130, bg: L.BG.length - 1 }));
});
test("стандартные настройки не дают цветового CSS", () => {
  assert.equal(L.css({}), "");
  assert.ok(L.isDefault({}));
});
test("все цвета фона читаются со стандартным текстом (WCAG 4,5:1)", () => {
  for (const dark of [false, true]) {
    const ink = L.BASE[dark ? "dark" : "light"].ink;
    for (const b of L.BG) if (b[dark ? 2 : 1]) assert.ok(L.readable(ink, b[dark ? 2 : 1]), b[0] + (dark ? " тёмная" : " светлая"));
    for (const v of L.VELVET) for (const c of v[dark ? 2 : 1]) assert.ok(L.readable(ink, c), v[0]);
  }
});
test("плохо читаемый цвет текста заменяется стандартным", () => {
  assert.equal(L.textOk({ text: "#F0F0F0" }, false), false);
  assert.equal(L.inkFor(L.normalize({ text: "#F0F0F0" }), false).ink, L.BASE.light.ink);
  assert.equal(L.textOk({ text: "#101010" }, false), true);
});
test("контрастный режим: чёрный/белый текст", () => {
  assert.equal(L.inkFor(L.normalize({ contrast: true }), false).ink, "#000000");
  assert.equal(L.inkFor(L.normalize({ contrast: true }), true).ink, "#FFFFFF");
});
test("праздничная тема стоит выше: цвета только вне .hol", () => {
  const c = L.css({ bg: 3, card: "haze" });
  assert.ok(c.split("\n").every((l) => l.includes(":not(.hol)")));
});
test("файл оформления: туда и обратно, чужое отвергается", () => {
  const f = L.exportFile({ bg: 2, font: "serif" }, [{ name: "Моё", look: { fx: "aurora" } }]);
  const r = L.parseFile(f);
  assert.equal(r.look.bg, 2); assert.equal(r.saved[0].look.fx, "aurora");
  assert.equal(L.parseFile("{}"), null); assert.equal(L.parseFile("не json"), null);
  assert.ok(!/pin|token|key/i.test(f));
});
