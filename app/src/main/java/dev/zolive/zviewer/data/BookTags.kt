package dev.zolive.zviewer.data

internal data class TagRule(val type: String, val open: String, val close: String, val firstOnly: Boolean = false)
internal data class BookTag(val type: String, val value: String)

internal fun validRule(rule: TagRule, others: List<TagRule>): Boolean {
    val symbols = listOf(rule.open, rule.close)
    return rule.type.isNotBlank() && rule.open != rule.close &&
        symbols.all { it.isNotBlank() && it.codePointCount(0, it.length) == 1 } &&
        others.none { it.open in symbols || it.close in symbols }
}

internal class TagParser(rules: List<TagRule>) {
    private val opens = rules.associateBy { it.open }
    private val closes = rules.map { it.close }.toSet()

    fun parse(title: String): Set<BookTag> {
        val stack = mutableListOf<TagRule>()
        val tags = mutableSetOf<BookTag>()
        val matched = mutableSetOf<TagRule>()
        var start = 0
        var i = 0
        while (i < title.length) {
            val next = i + Character.charCount(title.codePointAt(i))
            val token = title.substring(i, next)
            val rule = opens[token]
            if (rule != null) {
                if (stack.isEmpty()) start = next
                stack.add(rule)
            } else if (token in closes) {
                if (stack.lastOrNull()?.close != token) return emptySet()
                val outer = stack.removeAt(stack.lastIndex)
                if (stack.isEmpty()) {
                    val value = title.substring(start, i).trim()
                    if (value.isNotEmpty() && (!outer.firstOnly || matched.add(outer))) {
                        tags.add(BookTag(outer.type, value))
                    }
                }
            }
            i = next
        }
        return if (stack.isEmpty()) tags else emptySet()
    }
}
