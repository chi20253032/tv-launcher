package com.example.m3etvlauncher

import com.example.m3etvlauncher.core.Calc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalcTest {
    @Test fun basics() {
        assertEquals("7", Calc.eval("1+2*3"))
        assertEquals("9", Calc.eval("(1+2)*3"))
        assertEquals("2.5", Calc.eval("5/2"))
        assertEquals("1024", Calc.eval("2^10"))
        assertEquals("-3", Calc.eval("-1-2"))
        assertEquals("12", Calc.eval("３×４"))
        assertEquals("1000", Calc.eval("1,000*1"))
    }
    @Test fun notExpressions() {
        assertNull(Calc.eval("youtube"))
        assertNull(Calc.eval("123"))
        assertNull(Calc.eval("1/0"))
        assertNull(Calc.eval("(1+"))
        assertNull(Calc.eval("+"))
    }
}
