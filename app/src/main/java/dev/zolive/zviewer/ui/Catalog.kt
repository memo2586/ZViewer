package dev.zolive.zviewer.ui

import android.content.SharedPreferences
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.activity.compose.LocalActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import androidx.core.content.edit
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import dev.zolive.zviewer.R
import dev.zolive.zviewer.data.*
import org.json.JSONArray
import kotlin.math.roundToInt

internal data class Filters(val low: Int = 1, val high: Int = 5, val unrated: Boolean = true,
    val selected: Set<BookTag> = emptySet()) {
    private val groups = selected.groupBy { it.type }
    val active get() = low != 1 || high != 5 || !unrated || selected.isNotEmpty()
    fun accepts(score: Int?, tags: Set<BookTag>) =
        (score?.let { it in low..high } ?: unrated) && groups.values.all { it.any(tags::contains) }
}

internal class Catalog(private val prefs: SharedPreferences) {
    private val savedRules = JSONArray(prefs.getString("rules", "[]"))
    var rules by mutableStateOf(List(savedRules.length()) {
        val a = savedRules.getJSONArray(it)
        TagRule(a.getString(0), a.getString(1), a.getString(2), a.optBoolean(3, false))
    })
        private set
    var ratings by mutableStateOf(prefs.all.filterKeys { it.startsWith("score.") }
        .map { it.key.removePrefix("score.") to it.value as Int }.toMap())
        private set
    var filters by mutableStateOf(Filters(prefs.getInt("low", 1), prefs.getInt("high", 5),
        prefs.getBoolean("unrated", true), prefs.getStringSet("tags", emptySet()).orEmpty().map {
            val pair = JSONArray(it)
            BookTag(pair.getString(0), pair.getString(1))
        }.toSet()))
        private set

    fun rate(id: String, score: Int?) {
        require(score == null || score in 1..5)
        ratings = if (score == null) ratings - id else ratings + (id to score)
        prefs.edit {
            if (score == null) remove("score.$id") else putInt("score.$id", score)
        }
    }

    fun update(value: Filters) {
        filters = value
        prefs.edit {
            putInt("low", value.low)
            putInt("high", value.high)
            putBoolean("unrated", value.unrated)
            putStringSet("tags", value.selected.map { JSONArray(listOf(it.type, it.value)).toString() }.toSet())
        }
    }

    fun changeRules(value: List<TagRule>) {
        val removed = (rules - value.toSet()).map { it.type }
        update(filters.copy(selected = filters.selected.filterNot { it.type in removed }.toSet()))
        rules = value
        prefs.edit { putString("rules", JSONArray().apply {
            value.forEach { put(JSONArray(listOf(it.type, it.open, it.close, it.firstOnly))) }
        }.toString()) }
    }
}

internal class CatalogViewModel(app: android.app.Application) : AndroidViewModel(app) {
    val catalog = Catalog(app.getSharedPreferences("catalog", 0))
}

@Composable
internal fun rememberCatalog(): Catalog {
    val owner = LocalActivity.current as ViewModelStoreOwner
    return remember(owner) { ViewModelProvider(owner)[CatalogViewModel::class.java].catalog }
}

@Composable
internal fun RateButton(book: Book, catalog: Catalog, cover: Boolean) {
    var open by remember(book.id) { mutableStateOf(false) }
    val score = catalog.ratings[book.id]
    IconButton(onClick = { open = true }, modifier = Modifier.semantics {
        contentDescription = "为《${book.title}》评分，" + (score?.let { "$it 分" } ?: "未评分")
    }) {
        Surface(shape = RoundedCornerShape(14.dp), color = when {
            score != null -> Color(0xFFFFDF91)
            cover -> Color(0x99000000)
            else -> Color.Transparent
        }) {
            Text(score?.let { "★ $it" } ?: "☆", Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                style = if (score == null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                color = if (score != null) Color(0xFF443008) else if (cover) Color.White else MaterialTheme.colorScheme.onSurface)
        }
    }
    if (open) AlertDialog(onDismissRequest = { open = false }, title = { Text(book.title, maxLines = 2) },
        text = {
            Row(Modifier.fillMaxWidth()) {
                for (i in 1..5) IconButton({ catalog.rate(book.id, i); open = false },
                    Modifier.weight(1f).semantics { contentDescription = "评为 $i 分" }) {
                    Text(if (i <= (score ?: 0)) "★" else "☆", style = MaterialTheme.typography.headlineMedium,
                        color = if (i <= (score ?: 0)) Color(0xFFE3A419) else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }, confirmButton = { TextButton({ open = false }) { Text("取消") } },
        dismissButton = { TextButton({ catalog.rate(book.id, null); open = false }, enabled = score != null) { Text("清除评分") } })
}

@Composable
private fun Action(drawable: Int, label: String, active: Boolean = false, click: () -> Unit) {
    IconButton(click, Modifier.semantics { selected = active }) {
        Icon(painterResource(drawable), label, tint = if (active) Color(0xFF3987ED) else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun FilterButton(active: Boolean, click: () -> Unit) =
    Action(R.drawable.ic_symbol_tune, "打开评分和标签筛选", active, click)

@Composable
internal fun FilterPanel(open: Boolean, catalog: Catalog, tags: Map<String, Set<BookTag>>, close: () -> Unit) {
    val scroll = rememberScrollState()
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    val positions = remember { mutableMapOf<String, ScrollState>() }
    if (!open) return
    val f = catalog.filters
    val known = remember(tags) { tags.values.flatten().toSet() }
    val all = remember(known, f.selected) { known + f.selected }
    val types = remember(catalog.rules) { catalog.rules.map { it.type }.distinct() }
    var editing by remember { mutableStateOf(false) }
    fun select(values: Set<BookTag>) = catalog.update(f.copy(selected = values))
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .38f))) {
        Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = close))
        Surface(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.75f),
            shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End)).padding(horizontal = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("筛选", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    Action(R.drawable.ic_symbol_clear_filters, "清除所有筛选", f.active) { catalog.update(Filters()) }
                    Action(R.drawable.ic_symbol_close, "关闭筛选", click = close)
                }
                Column(Modifier.verticalScroll(scroll).padding(bottom = 24.dp)) {
                    Text("评分    ${f.low} – ${f.high}", style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RangeSlider(f.low.toFloat()..f.high.toFloat(), {
                            catalog.update(f.copy(low = it.start.roundToInt(), high = it.endInclusive.roundToInt()))
                        }, Modifier.weight(1f), valueRange = 1f..5f, steps = 3)
                        Action(R.drawable.ic_symbol_refresh, "重置评分范围") { catalog.update(f.copy(low = 1, high = 5)) }
                        Action(R.drawable.ic_symbol_unrated, "允许包含未评分作品", f.unrated) {
                            catalog.update(f.copy(unrated = !f.unrated))
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("标签", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        TextButton({ editing = true }) { Text("识别规则") }
                    }
                    Row {
                        TextButton({ select(all) }) { Text("全部选中") }
                        TextButton({ select(emptySet()) }) { Text("全部取消") }
                    }
                    if (types.isNotEmpty()) Text("同类匹配任一项，不同类需同时匹配。", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (types.isEmpty()) Text("添加识别规则，从漫画名称中提取标签。", style = MaterialTheme.typography.bodyMedium)
                    for (type in types) key(type) {
                        val values = remember(all, type) { all.filter { it.type == type }.sortedBy { it.value }.toSet() }
                        val shown = expanded[type] == true
                        Row(Modifier.fillMaxWidth().clickable { expanded[type] = !shown },
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(if (shown) R.drawable.ic_symbol_keyboard_arrow_up else R.drawable.ic_symbol_keyboard_arrow_down),
                                if (shown) "收起$type" else "展开$type")
                            Text(type, Modifier.weight(1f), maxLines = 2)
                            Text("${values.count { it in f.selected }}/${values.size}", style = MaterialTheme.typography.labelMedium)
                            Action(R.drawable.ic_log_select_all, "全选$type") { select(f.selected + values) }
                            Action(R.drawable.ic_symbol_close, "取消选择$type") { select(f.selected - values) }
                        }
                        if (shown) {
                            if (values.isEmpty()) Text("尚未识别到标签", style = MaterialTheme.typography.bodySmall)
                            val chipHeight = 48.dp
                            val rowGap = 10.dp
                            FlowRow(Modifier.fillMaxWidth().padding(vertical = 6.dp)
                                .heightIn(max = chipHeight * 3 + rowGap * 2)
                                .verticalScroll(positions.getOrPut(type) { ScrollState(0) }),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(rowGap)) {
                                for (tag in values) {
                                    val checked = tag in f.selected
                                    FilterChip(checked, { select(if (checked) f.selected - tag else f.selected + tag) },
                                        label = { Text(tag.value, maxLines = 1) }, modifier = Modifier.height(chipHeight))
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
    if (editing) RuleEditor(catalog) { editing = false }
}

@Composable
private fun RuleEditor(catalog: Catalog, close: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var left by rememberSaveable { mutableStateOf("") }
    var right by rememberSaveable { mutableStateOf("") }
    var firstOnly by rememberSaveable { mutableStateOf(false) }
    val rule = TagRule(name.trim(), left, right, firstOnly)
    val valid = validRule(rule, catalog.rules)
    AlertDialog(close, title = { Text("标签识别规则") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            catalog.rules.forEach { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${item.open} ${item.type} ${item.close}")
                        if (item.firstOnly) Text("只识别一次", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary)
                    }
                    Action(R.drawable.ic_symbol_close, "删除${item.type}规则") { catalog.changeRules(catalog.rules - item) }
                }
            }
            OutlinedTextField(name, { name = it }, label = { Text("类型，如作者") }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(left, { left = it }, Modifier.weight(1f), singleLine = true, label = { Text("左符号") })
                OutlinedTextField(right, { right = it }, Modifier.weight(1f), singleLine = true, label = { Text("右符号") })
            }
            Row(Modifier.fillMaxWidth().toggleable(firstOnly, role = Role.Switch, onValueChange = { firstOnly = it }),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("只识别一次", style = MaterialTheme.typography.bodyLarge)
                    Text("每部作品只取本规则匹配的第一个非空标签。", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = firstOnly, onCheckedChange = null)
            }
            Text("例如 [作者]、(状态)。每侧限一个字符，所有规则的符号不能重复。", style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = {
        Button({ catalog.changeRules(catalog.rules + rule); name = ""; left = ""; right = ""; firstOnly = false }, enabled = valid) { Text("添加") }
    }, dismissButton = { TextButton(close) { Text("完成") } })
}
