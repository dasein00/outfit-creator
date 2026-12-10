package com.dasein.poryadok.system

import kotlin.math.ceil
import kotlin.math.floor

/**
 * Состав тела по формуле производителя весов (семейство Fitdays/Icomon, «WLA07»). Коэффициенты восстановлены проектом openScale
 * (GPL-3.0) из библиотеки производителя; на весах Kitfort КТ-808 результат совпадает с экраном весов и приложением Fitdays.
 */
object BodyFormula {
    data class Result(val fat: Double, val muscle: Double, val bone: Double, val water: Double)

    // рост, вес, возраст, сопротивление, константа — [женщина, мужчина]
    private val FAT = arrayOf(intArrayOf(-3332, 7509, 196, 72, 227193), intArrayOf(-3315, 6216, 183, 85, 225540))
    private val MUSCLE = arrayOf(intArrayOf(31860, 19340, -2060, -1320, -1645560), intArrayOf(28670, 38940, -4080, -1235, -1576650))
    private val WATER = arrayOf(intArrayOf(87700, 297300, 12800, -6030, 517500), intArrayOf(93900, 375800, -3200, -6925, 97000))

    private fun round1(v: Double): Double {
        var tenth = (v % 1.0) * 10
        tenth = if (tenth % 1.0 > 0.5) ceil(tenth) else floor(tenth)
        return v.toLong() + tenth / 10
    }

    fun wla07(w: Double, h: Int, z: Double, age: Int, male: Boolean): Result {
        fun reg(c: Array<IntArray>): Double {
            val k = c[if (male) 1 else 0]
            return (h * k[0] + w * k[1] + age * k[2] + z * k[3] + k[4]) / 10000.0
        }
        val fat = (reg(FAT) / w * 100).coerceIn(5.0, 45.0)
        val mr = reg(MUSCLE) / 10
        val res = w * (1 - fat / 100) - mr
        val mk = if (res >= 4) mr + res - 4 else if (res > 1) mr else mr + res - 1
        val mp = mk / w * 100
        val bone = round1((w - fat * w / 100 - mk).coerceIn(1.0, 4.0))
        val wr = reg(WATER) / w
        val rs = mp - wr
        val water = if (rs >= 32) mp - 32 else if (rs > 5) wr else mp - 5
        return Result(round1(fat), round1(mp), bone, round1(water.coerceIn(20.0, 85.0)))
    }
}
