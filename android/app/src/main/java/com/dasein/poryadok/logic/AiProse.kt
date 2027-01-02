package com.dasein.poryadok.logic

internal object AiProse {
    private val heading = Regex("""^(\s*)#{1,6}\s+""")
    private val bullet = Regex("""^(\s*)\*\s+""")
    private val emphasis = Regex("""(?<![\p{L}\d*])(\*{1,3})(?=\S)([^*]*?\S)\1(?![\p{L}\d*])""")

    fun clean(text: String): String {
        var fence: String? = null
        return text.lineSequence().joinToString("\n") { line ->
            val start = line.trimStart()
            val marker = start.take(3)
            when {
                fence != null -> line.also { if (marker == fence) fence = null }
                marker == "```" || marker == "~~~" -> line.also { fence = marker }
                start.matches(Regex("""\*{3,}\s*""")) -> ""
                else -> line.replace(heading, "$1").replace(bullet, "$1• ")
                    .split('`').mapIndexed { i, part ->
                        if (i % 2 == 1) part else part.replace(emphasis, "$2")
                    }.joinToString("`")
            }
        }
    }
}
