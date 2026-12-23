package dev.zolive.zviewer

import androidx.activity.ComponentActivity
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.zolive.zviewer.data.*
import dev.zolive.zviewer.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class FilterPanelTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun firstOnlyIsOptionalAndPersistsWithOldRules() {
        val prefs = rule.activity.getSharedPreferences("catalog-test", 0)
        prefs.edit().clear().putString("rules", """[["状态","(",")"]]""").commit()
        val catalog = Catalog(prefs)
        assertFalse(catalog.rules.single().firstOnly)
        rule.setContent { FilterPanel(true, catalog, emptyMap()) {} }
        rule.onNodeWithText("识别规则").performClick()
        val inputs = rule.onAllNodes(hasSetTextAction())
        inputs[0].performTextInput("作者")
        inputs[1].performTextInput("[")
        inputs[2].performTextInput("]")
        rule.onNode(isToggleable()).performScrollTo().assertIsOff().performClick()
        rule.onNodeWithText("添加").performClick()
        rule.onNode(isToggleable()).assertIsOff()
        val rules = Catalog(prefs).rules
        assertEquals(listOf(false, true), rules.map { it.firstOnly })
        assertEquals(setOf(BookTag("作者", "甲")), TagParser(rules).parse("[甲][261212]漫画名"))
    }

    @Test fun tagsScrollAndSelectionSurviveClosing() {
        val prefs = rule.activity.getSharedPreferences("catalog-test", 0)
        prefs.edit().clear().commit()
        val catalog = Catalog(prefs)
        catalog.changeRules(listOf(TagRule("作者", "[", "]"), TagRule("状态", "(", ")")))
        val parser = TagParser(catalog.rules)
        val tags = (100..199).associate { "$it" to parser.parse("[作者$it](连载)") }
        val open = mutableStateOf(true)
        rule.setContent {
            Button({ open.value = true }) { Text("重新筛选") }
            FilterPanel(open.value, catalog, tags) { open.value = false }
        }
        rule.onNodeWithText("作者100").assertDoesNotExist()
        rule.onNodeWithText("作者").performClick()
        rule.onNodeWithText("作者199").performScrollTo().performClick()
        rule.onNodeWithContentDescription("关闭筛选").performClick()
        rule.onNodeWithText("重新筛选").performClick()
        rule.onNodeWithText("作者199").assertIsDisplayed().assertIsSelected()
        assertTrue(Catalog(prefs).filters.accepts(null, tags.getValue("199")))
        assertFalse(Catalog(prefs).filters.accepts(null, tags.getValue("198")))
        rule.onNodeWithContentDescription("全选作者").performClick()
        assertEquals(100, catalog.filters.selected.size)
        rule.onNodeWithText("全部选中").performClick()
        assertEquals(101, catalog.filters.selected.size)
        rule.onNodeWithText("全部取消").performClick()
        assertFalse(catalog.filters.active)
    }
}
