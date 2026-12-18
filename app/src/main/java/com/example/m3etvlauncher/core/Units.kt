package com.example.m3etvlauncher.core

/** Unit conversion for the search: "10 km mi", "5インチ cm", "100F C", "2 lb kg". */
object Units {
    private data class U(val kind: String, val toBase: (Double) -> Double, val fromBase: (Double) -> Double)
    private fun lin(kind: String, f: Double) = U(kind, { it * f }, { it / f })
    private val units: Map<String, U> = buildMap {
        listOf("mm" to 0.001, "cm" to 0.01, "m" to 1.0, "km" to 1000.0, "in" to 0.0254, "インチ" to 0.0254, "ft" to 0.3048, "フィート" to 0.3048,
            "yd" to 0.9144, "mi" to 1609.344, "マイル" to 1609.344).forEach { (k, f) -> put(k, lin("len", f)) }
        listOf("mg" to 0.001, "g" to 1.0, "kg" to 1000.0, "lb" to 453.59237, "ポンド" to 453.59237, "oz" to 28.349523125, "オンス" to 28.349523125)
            .forEach { (k, f) -> put(k, lin("mass", f)) }
        listOf("ml" to 0.001, "l" to 1.0, "gal" to 3.785411784, "ガロン" to 3.785411784).forEach { (k, f) -> put(k, lin("vol", f)) }
        val c = U("temp", { it }, { it }); val f = U("temp", { (it - 32) * 5 / 9 }, { it * 9 / 5 + 32 }); val k = U("temp", { it - 273.15 }, { it + 273.15 })
        put("c", c); put("℃", c); put("度", c); put("f", f); put("℉", f); put("k", k)
        listOf("kb" to 1e3, "mb" to 1e6, "gb" to 1e9, "tb" to 1e12).forEach { (n, v) -> put(n, lin("data", v)) }
    }
    private val re = Regex("""^\s*(-?\d+(?:\.\d+)?)\s*([^\d\s]+?)\s*(?:to|in|→|->|は|を|から)?\s*([^\d\s]+?)\s*(?:に|で|へ)?\s*$""", RegexOption.IGNORE_CASE)

    /** "10 km = 6.2137 mi", or null when [q] isn't a conversion. */
    fun convert(q: String): String? {
        val m = re.find(q) ?: return null
        val v = m.groupValues[1].toDoubleOrNull() ?: return null
        val a = units[m.groupValues[2].lowercase()] ?: return null
        val bKey = m.groupValues[3].lowercase(); val b = units[bKey] ?: return null
        if (a.kind != b.kind || m.groupValues[2].lowercase() == bKey) return null
        val r = b.fromBase(a.toBase(v))
        val s = if (kotlin.math.abs(r) >= 1000 || r == Math.floor(r)) "%,.2f".format(r).trimEnd('0').trimEnd('.') else "%.4f".format(r).trimEnd('0').trimEnd('.')
        return "${m.groupValues[1]} ${m.groupValues[2]} = $s ${m.groupValues[3]}"
    }
}
