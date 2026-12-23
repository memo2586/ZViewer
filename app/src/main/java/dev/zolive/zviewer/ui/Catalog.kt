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

internal class Catalog(private val prefs: SharedPreferences) {
    var ratings by mutableStateOf(prefs.all.filterKeys { it.startsWith("score.") }
        .map { it.key.removePrefix("score.") to it.value as Int }.toMap())
        private set

    fun rate(id: String, score: Int?) {
        require(score == null || score in 1..5)
        ratings = if (score == null) ratings - id else ratings + (id to score)
        prefs.edit {
            if (score == null) remove("score.$id") else putInt("score.$id", score)
        }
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
