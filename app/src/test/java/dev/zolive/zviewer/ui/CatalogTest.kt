package dev.zolive.zviewer.ui

import dev.zolive.zviewer.data.*
import dev.zolive.zviewer.reader.Spreads
import org.junit.Assert.*
import org.junit.Test

class CatalogTest {
    private val author = TagRule("作者", "[", "]")
    private val status = TagRule("状态", "(", ")")
    private val parser = TagParser(listOf(author, status))

    @Test fun nestedAndMalformedTitles() {
        assertEquals(setOf(BookTag("作者", "作者(备注)")), parser.parse("[作者(备注)]漫画名"))
        assertEquals(setOf(BookTag("作者", "甲"), BookTag("状态", "完结")), parser.parse("[甲]漫画名(完结)"))
        for (title in listOf("[作者(备注])漫画名", "[甲]名(完结", "[][甲])", "[]")) assertTrue(parser.parse(title).isEmpty())
    }

    @Test fun firstMatchIsPerRuleAndPerTitle() {
        val first = TagParser(listOf(author.copy(firstOnly = true), status, TagRule("作者", "《", "》", true)))
        assertEquals(setOf(BookTag("作者", "作者名")), first.parse("[作者名][261212]漫画名"))
        assertEquals(setOf(BookTag("作者", "甲(注)"), BookTag("作者", "乙"), BookTag("状态", "短篇"), BookTag("状态", "完结")),
            first.parse("[][甲(注)][日期]《乙》《丙》(短篇)(完结)"))
        assertTrue(first.parse("[甲][错误(顺序])").isEmpty())
        assertEquals(2, parser.parse("[甲][乙]").size)
    }

    @Test fun symbolsAreUniqueAcrossBothSides() {
        assertFalse(validRule(TagRule("乙", "]", ">"), listOf(author)))
        assertFalse(validRule(TagRule("乙", "<", "<"), emptyList()))
        assertTrue(validRule(TagRule("乙", "《", "》"), listOf(author)))
    }

    @Test fun ratingAndTagGroupsIntersect() {
        val f = Filters(2, 4, false, parser.parse("[甲][乙](连载)"))
        assertTrue(f.accepts(2, parser.parse("[乙](连载)")))
        assertFalse(f.accepts(4, parser.parse("[甲]")))
        assertFalse(f.accepts(null, parser.parse("[甲](连载)")))
        assertFalse(f.accepts(5, parser.parse("[甲](连载)")))
        assertTrue(Filters().accepts(null, emptySet()))
    }

    @Test fun fitRowsPreserveOrder() {
        val rows = Spreads(intArrayOf(800,400,500,700,500,500), 1000)
        assertEquals(listOf(0..0,1..2,3..3,4..5), List(rows.count) { rows.pages(rows.first(it)) })
        assertEquals(1, rows.row(2))
        assertEquals(1, Spreads(intArrayOf(200,300,500),1000).count)
    }
}
