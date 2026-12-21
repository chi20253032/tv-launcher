package com.example.m3etvlauncher.core

import com.example.m3etvlauncher.data.PhoneWidget
import com.example.m3etvlauncher.data.stacks

/**
 * The phone home as pages of cells. Widgets (or stacks of them) take rectangles; folders and then apps fill the
 * cells that are left, in order. A widget that has no place of its own, or whose place is taken or too big for this
 * screen (after turning the phone), goes to the first spot that fits.
 */
class PhoneGrid(val cols: Int, val rows: Int, widgets: List<PhoneWidget>, val folders: Int = 0) {
    data class Placed(val group: List<PhoneWidget>, val page: Int, val col: Int, val row: Int, val w: Int, val h: Int) {
        fun covers(c: Int, r: Int) = c in col until col + w && r in row until row + h
    }

    val placed: List<Placed>
    private val lastWidgetPage: Int
    private val cells = HashMap<Int, List<Int>>()

    init {
        val out = ArrayList<Placed>()
        fun free(p: Placed) = p.col >= 0 && p.row >= 0 && p.col + p.w <= cols && p.row + p.h <= rows &&
            out.none { it.page == p.page && it.col < p.col + p.w && p.col < it.col + it.w && it.row < p.row + p.h && p.row < it.row + it.h }
        val groups = widgets.stacks().map { g ->
            val lead = g.first()
            Placed(g, lead.page.coerceIn(0, MAX_PAGES - 1), lead.col, lead.row, (if (lead.span <= 0) cols else lead.span).coerceIn(1, cols), g.maxOf { it.rows }.coerceIn(1, rows))
        }
        val (fixed, auto) = groups.partition { it.col >= 0 && it.row >= 0 }
        val homeless = ArrayList<Placed>()
        for (p in fixed) p.copy(col = p.col.coerceAtMost(cols - p.w), row = p.row.coerceAtMost(rows - p.h)).let { if (free(it)) out += it else homeless += p }
        for (p in homeless + auto) {
            var page = p.page
            while (true) {
                val spot = (0..rows - p.h).firstNotNullOfOrNull { r -> (0..cols - p.w).firstNotNullOfOrNull { c -> p.copy(page = page, col = c, row = r).takeIf(::free) } }
                if (spot != null) { out += spot; break }
                page++
            }
        }
        placed = out
        lastWidgetPage = out.maxOfOrNull { it.page } ?: 0
    }

    private fun open(page: Int): List<Int> = (0 until cols * rows).filter { i -> placed.none { it.page == page && it.covers(i % cols, i / cols) } }

    /** The first page with room for every folder, so a page full of widgets never hides them. */
    val folderPage: Int = (0..lastWidgetPage + 1).first { it > lastWidgetPage || open(it).size >= folders }
    val folderCells: List<Int> = open(folderPage).take(folders)

    /** Cells for apps on [page], in order. After folders, apps start on a new row. */
    fun appCells(page: Int): List<Int> = cells.getOrPut(page) {
        if (page == folderPage && folderCells.isNotEmpty()) open(page).filter { it / cols > folderCells.last() / cols } else open(page)
    }

    /** Number of the first app slot on [page]. */
    fun start(page: Int): Int = (0 until page).sumOf { appCells(it).size }

    /** Pages needed for [slots] apps and all widgets. */
    fun pages(slots: Int): Int { var n = maxOf(lastWidgetPage, if (folders > 0) folderPage else 0) + 1; while (start(n) < slots) n++; return n }

    /** The app slot at a cell, or null when a widget or folder is there or it is off the page. */
    fun slotAt(page: Int, col: Int, row: Int): Int? {
        if (col !in 0 until cols || row !in 0 until rows) return null
        val i = appCells(page).indexOf(row * cols + col)
        return if (i < 0) null else start(page) + i
    }

    /** Where a dragged widget may go: the nearest allowed cell to ([col], [row]) that no other widget holds. */
    fun widgetSpot(id: Int, page: Int, col: Int, row: Int): Pair<Int, Int>? {
        val me = placed.firstOrNull { p -> p.group.any { it.id == id } } ?: return null
        val c = col.coerceIn(0, cols - me.w); val r = row.coerceIn(0, rows - me.h)
        val hit = placed.any { it !== me && it.page == page && it.col < c + me.w && c < it.col + it.w && it.row < r + me.h && r < it.row + it.h }
        return if (hit) null else c to r
    }

    companion object { const val MAX_PAGES = 12 }
}
