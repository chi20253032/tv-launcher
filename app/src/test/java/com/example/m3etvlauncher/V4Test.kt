package com.example.m3etvlauncher

import com.example.m3etvlauncher.core.FullCompile
import com.example.m3etvlauncher.core.UpdateCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V4Test {
    @Test fun versions() {
        assertTrue(UpdateCheck.isNewer("4.0.0", "3.7.0"))
        assertTrue(UpdateCheck.isNewer("3.10.0", "3.9.2"))
        assertFalse(UpdateCheck.isNewer("3.7.0", "3.7.0"))
        assertFalse(UpdateCheck.isNewer("3.6.9", "3.7.0"))
        assertFalse(UpdateCheck.isNewer("3.7.0-beta.3", "3.7.0"))
    }
    @Test fun compileStatus() {
        assertEquals("speed", FullCompile.parse("      arm64: [status=speed] [reason=cmdline]"))
        assertEquals("speed-profile", FullCompile.parse("x86_64: [status=speed-profile] [reason=install-dm]"))
        assertEquals(null, FullCompile.parse("nothing here"))
    }
}
