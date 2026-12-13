package com.example.m3etvlauncher.core

/** Tiny calculator for the drawer search: + - * / ^ % and parentheses. Returns null unless the text is a real expression. */
object Calc {
    fun eval(input: String): String? {
        val s = input.replace('×', '*').replace('÷', '/').replace('－', '-').replace('＋', '+').replace(" ", "")
            .map { if (it in '０'..'９') '0' + (it - '０') else it }.joinToString("")
        if (s.isEmpty() || !s.any { it in "+-*/^%" } || !s.all { it.isDigit() || it in "+-*/^%().," }) return null
        if (s.none { it.isDigit() }) return null
        return runCatching {
            val p = P(s.replace(",", "")); val v = p.expr(); if (p.i != p.s.length || v.isNaN() || v.isInfinite()) return null
            if (v == Math.rint(v) && kotlin.math.abs(v) < 1e15) v.toLong().toString()
            else "%.10f".format(java.util.Locale.US, v).trimEnd('0').trimEnd('.')
        }.getOrNull()
    }

    private class P(val s: String) {
        var i = 0
        fun expr(): Double { var v = term(); while (i < s.length && s[i] in "+-") { val o = s[i++]; val r = term(); v = if (o == '+') v + r else v - r }; return v }
        fun term(): Double { var v = pow(); while (i < s.length && s[i] in "*/%") { val o = s[i++]; val r = pow(); v = when (o) { '*' -> v * r; '/' -> v / r; else -> v % r } }; return v }
        fun pow(): Double { val b = unary(); return if (i < s.length && s[i] == '^') { i++; Math.pow(b, pow()) } else b }
        fun unary(): Double = if (i < s.length && s[i] == '-') { i++; -unary() } else if (i < s.length && s[i] == '+') { i++; unary() } else atom()
        fun atom(): Double {
            if (i < s.length && s[i] == '(') { i++; val v = expr(); require(i < s.length && s[i] == ')'); i++; return v }
            val st = i; while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            require(i > st); return s.substring(st, i).toDouble()
        }
    }
}
