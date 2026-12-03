package com.dasein.poryadok.logic

/** Нужно ли переводить рецепт: в нём в основном не кириллица (латиница, иероглифы, армянский, грузинский…). */
object RecipeLanguage {
    private fun foreignPart(text: String): Boolean {
        var cyr = 0
        var latin = 0
        var other = 0
        for (c in text) {
            if (!c.isLetter()) continue
            when (Character.UnicodeScript.of(c.code)) {
                Character.UnicodeScript.CYRILLIC -> cyr++
                Character.UnicodeScript.LATIN -> latin++
                else -> other++
            }
        }
        // Пары латинских слов мало (бренд, «sous-vide»); иероглифам и другим письменностям хватает нескольких знаков.
        return (latin >= 12 && latin > cyr * 1.5) || (other >= 6 && other > cyr)
    }

    /** Названия продуктов и этапы проверяются и порознь: русские продукты с английскими этапами тоже переводятся. */
    fun needsTranslation(name: String, ingredients: List<String>, steps: List<String>): Boolean {
        val ing = ingredients.joinToString(" ")
        val st = steps.joinToString(" ")
        return foreignPart("$name $ing $st") || foreignPart(ing) || foreignPart(st)
    }
}
