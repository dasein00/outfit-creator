// Тесты разбора рецепта из текста (выдуманные рецепты): node --test put-zhizni/tests/*.test.js
const test = require("node:test");
const assert = require("node:assert/strict");
const R = require("../app/src/main/assets/www/js/recipe-import-core.js");
const gramsOf = (a, u, gpu) => ({ "г": a, "мл": a, "кг": a * 1000, "л": a * 1000, "шт": a * (gpu > 0 ? gpu : 100), "ст.л.": a * 15, "ч.л.": a * 5, "стакан": a * 200, "щепотка": 1 }[u] || 0);
const PRODUCTS = [
  { name: "Куриное филе", kcal: 110, p: 23, f: 1.9, c: 0, fib: 0, gpu: 0, cat: "Мясо" },
  { name: "Яйцо куриное", kcal: 157, p: 12.7, f: 11.5, c: 0.7, fib: 0, gpu: 55, cat: "Молочные продукты" },
  { name: "Мука пшеничная", kcal: 334, p: 10, f: 1, c: 70, fib: 3, gpu: 0, cat: "Бакалея" },
  { name: "Мука рисовая", kcal: 366, p: 6, f: 1.4, c: 80, fib: 2, gpu: 0, cat: "Бакалея" },
  { name: "Сметана 10%", kcal: 119, p: 3, f: 10, c: 3, fib: 0, gpu: 0, cat: "Молочные продукты" }
];

test("instagramUrl находит ссылку на пост", () => {
  assert.equal(R.instagramUrl("смотри https://www.instagram.com/reel/AbC_123/?igsh=xyz). круто"), "https://www.instagram.com/reel/AbC_123/?igsh=xyz");
  assert.equal(R.instagramUrl("https://example.com/p/1"), "");
});
test("cleanCaption: хэштеги в теги, ссылки и упоминания убраны", () => {
  const r = R.cleanCaption("Паста за 10 минут 🍝 @chef_anna\nhttps://instagram.com/p/x\n1 234 лайка\n#рецепт #быстро_и_вкусно #2024");
  assert.deepEqual(r.tags, ["рецепт", "быстро и вкусно"]);
  assert.ok(!/@|http|лайк|#/.test(r.text)); assert.ok(r.text.startsWith("Паста за 10 минут"));
});
test("parseIngredient: разные записи", () => {
  assert.deepEqual(R.parseIngredient("Куриное филе — 500 г"), { name: "Куриное филе", amount: 500, unit: "г" });
  assert.deepEqual(R.parseIngredient("• 2 ст.л. сметаны"), { name: "сметаны", amount: 2, unit: "ст.л." });
  assert.deepEqual(R.parseIngredient("3 яйца"), { name: "яйца", amount: 3, unit: "шт" });
  assert.deepEqual(R.parseIngredient("Соль по вкусу"), { name: "Соль", amount: 0, unit: "по вкусу" });
  assert.deepEqual(R.parseIngredient("мука - 200гр"), { name: "мука", amount: 200, unit: "г" });
  assert.equal(R.parseIngredient("   "), null);
});
test("parseText: разделы и шаги без ИИ", () => {
  const r = R.parseText("Куриные оладьи!\nОчень нежные.\n\nИнгредиенты:\n- Куриное филе — 400 г\n- 2 яйца\n- Мука — 3 ст.л.\n\nПриготовление:\n1. Измельчите филе.\n2) Смешайте с яйцом и мукой.\n3. Жарьте по 3 минуты.");
  assert.equal(r.name, "Куриные оладьи"); assert.equal(r.ingredients.length, 3); assert.equal(r.steps.length, 3);
  assert.equal(r.steps[1], "Смешайте с яйцом и мукой."); assert.equal(r.ingredients[2].unit, "ст.л.");
});
test("parseAi: JSON в обёртке и мусор", () => {
  assert.equal(R.parseAi('Вот:\n```json\n{"name":"Суп"}\n```').name, "Суп");
  assert.equal(R.parseAi("не json"), null); assert.equal(R.parseAi('{"a":'), null);
});
test("matchProduct: падежи и порядок слов", () => {
  assert.equal(R.matchProduct("куриное филе", PRODUCTS).name, "Куриное филе");
  assert.equal(R.matchProduct("яйца", PRODUCTS).name, "Яйцо куриное");
  assert.equal(R.matchProduct("сметаны", PRODUCTS).name, "Сметана 10%");
  assert.equal(R.matchProduct("муки", PRODUCTS).name, "Мука пшеничная");
  assert.equal(R.matchProduct("шафран", PRODUCTS), null);
});
test("toRecipe: КБЖУ из базы, несопоставленные отдельно, значения ограничены", () => {
  const { recipe, unmatched } = R.toRecipe({ name: "Оладьи", category: "Завтраки", meals: ["завтрак"], servings: 4, prepMin: 10, cookMin: 15, difficulty: 9, ingredients: [{ name: "Куриное филе", amount: 400, unit: "г" }, { name: "Яйца", amount: 2, unit: "шт" }, { name: "Шафран", amount: 1, unit: "щепотка" }, { name: "Соль", amount: 0, unit: "по вкусу" }], steps: ["1. Смешать", "Пожарить"], tags: ["#Быстро"] }, { products: PRODUCTS, gramsOf, source: "https://www.instagram.com/p/x/" });
  assert.equal(recipe.cat, "Завтраки"); assert.deepEqual(recipe.meals, ["breakfast"]); assert.equal(recipe.diff, 3);
  assert.equal(recipe.ingr[0].g, 400); assert.equal(recipe.ingr[0].kcal, 110); assert.equal(recipe.ingr[1].g, 110);
  assert.deepEqual(unmatched, ["Шафран", "Соль"]); assert.deepEqual(recipe.steps, ["Смешать", "Пожарить"]); assert.deepEqual(recipe.tags, ["быстро"]);
  assert.equal(recipe.source, "https://www.instagram.com/p/x/");
});
test("toRecipe: пустой ответ не ломает", () => { const r = R.toRecipe(null, { products: [], gramsOf }); assert.equal(r.recipe.ingr.length, 0); assert.equal(r.recipe.servings, 2); });

test("поиск: слова, фразы, исключения", () => {
  const h = "Куриные оладьи Завтраки быстро мука яйцо";
  assert.ok(R.matches(h, R.parseQuery("оладьи яйцо")));
  assert.ok(R.matches(h, R.parseQuery('"куриные оладьи"')));
  assert.ok(!R.matches(h, R.parseQuery('"оладьи куриные"')));
  assert.ok(!R.matches(h, R.parseQuery("оладьи -мука")));
  assert.ok(R.matches(h, R.parseQuery("оладьи -сыр")));
  assert.ok(R.matches(h, R.parseQuery("")));
});
test("stepMinutes", () => {
  assert.equal(R.stepMinutes("Жарьте по 3 минуты с каждой стороны"), 3);
  assert.equal(R.stepMinutes("Тушите 10–15 мин"), 15);
  assert.equal(R.stepMinutes("Запекайте 1 час"), 60);
  assert.equal(R.stepMinutes("Варите полчаса"), 30);
  assert.equal(R.stepMinutes("Перемешайте"), 0);
});

test("ингредиент в формате «Название 200 г»", () => {
  const R = require("../app/src/main/assets/www/js/recipe-import-core.js");
  assert.deepEqual(R.parseIngredient("Свёкла 200 г"), { name: "Свёкла", amount: 200, unit: "г" });
  assert.deepEqual(R.parseIngredient("Яйца 3"), { name: "Яйца", amount: 3, unit: "шт" });
});
