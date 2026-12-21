package com.example.m3etvlauncher

import com.example.m3etvlauncher.core.PhoneGrid
import com.example.m3etvlauncher.data.PhoneWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneGridTest {
    @Test fun oldLayoutsLookTheSame() {
        // Full-width widgets without a place stack from the top, as before free placement.
        val g = PhoneGrid(4, 5, listOf(PhoneWidget(1, 2), PhoneWidget(2, 1)), folders = 1)
        assertEquals(listOf(0 to 2, 2 to 1), g.placed.map { it.row to it.h })
        assertEquals(listOf(12), g.folderCells)
        assertEquals(listOf(16, 17, 18, 19), g.appCells(0))
        assertEquals(4, g.start(1)); assertEquals(24, g.start(2))
        assertEquals(2, g.pages(5))
    }

    @Test fun appsFlowAroundAPlacedWidget() {
        val g = PhoneGrid(4, 3, listOf(PhoneWidget(1, 2, col = 1, row = 0, span = 2)))
        assertEquals(listOf(0, 3, 4, 7, 8, 9, 10, 11), g.appCells(0))
        assertEquals(3, g.slotAt(0, 3, 1))
        assertNull(g.slotAt(0, 1, 1))
        assertNull(g.slotAt(0, 0, 3))
    }

    @Test fun nothingOverlapsOnAnyScreen() {
        val ws = listOf(PhoneWidget(1, 3, col = 0, row = 2, span = 3), PhoneWidget(2, 2, col = 2, row = 3, span = 2), PhoneWidget(3, 5), PhoneWidget(4, 1, col = 7, row = 7, span = 1), PhoneWidget(5, 1, page = 2))
        for (cols in 3..8) for (rows in 1..7) {
            val g = PhoneGrid(cols, rows, ws, folders = 3)
            assertEquals(ws.size, g.placed.size)
            assertEquals(minOf(3, cols * rows), g.folderCells.size)
            for (page in 0 until g.pages(40)) {
                val here = g.placed.filter { it.page == page }
                val taken = here.flatMap { p -> (p.row until p.row + p.h).flatMap { r -> (p.col until p.col + p.w).map { r * cols + it } } } +
                    (if (page == g.folderPage) g.folderCells else emptyList()) + g.appCells(page)
                assertEquals("$cols x $rows page $page", taken.size, taken.distinct().size)
                assertTrue(taken.all { it in 0 until cols * rows })
            }
            assertTrue(g.start(g.pages(40)) >= 40)
        }
    }

    @Test fun widgetsMoveOnlyToFreePlaces() {
        val g = PhoneGrid(4, 5, listOf(PhoneWidget(1, 2, col = 0, row = 0, span = 2), PhoneWidget(2, 2, col = 0, row = 3, span = 4)))
        assertEquals(2 to 1, g.widgetSpot(1, 0, 3, 1))
        assertNull(g.widgetSpot(1, 0, 0, 2))
        assertEquals(0 to 1, g.widgetSpot(1, 0, 0, 1))
    }
}
