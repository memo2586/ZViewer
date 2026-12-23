package dev.zolive.zviewer.reader

/** Map physical page numbers to rows. Unknown dimensions and videos take a whole row. */
internal class Spreads(val widths: IntArray, available: Int) {
    private val starts = mutableListOf<Int>()
    private val rows = IntArray(widths.size)
    init {
        var space = 0
        for (page in widths.indices) {
            val width = widths[page]
            if (width > space) {
                starts.add(page)
                space = available
            }
            space -= width
            rows[page] = starts.lastIndex
        }
    }
    val count get() = starts.size
    fun row(page: Int) = rows[page]
    fun first(row: Int) = starts[row]
    fun pages(page: Int): IntRange {
        val row = row(page)
        return first(row) until (starts.getOrNull(row + 1) ?: widths.size)
    }
}
