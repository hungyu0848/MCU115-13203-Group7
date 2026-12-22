package com.example.wheretogo

import java.text.Normalizer

/**
 * Finds the ordinary adult ticket in the official fee data.
 * Anything conditional or unclear stays unknown instead of becoming a guess.
 */
internal object TicketPrice {
    private const val MONEY = "(?:NT\\$?\\.?|TWD|\\$)?([1-9][0-9]{1,3})(?![0-9~%])"
    private val adultName = Regex("(?:全票|成人票|一般票|普通票|個人票)$")
    private val freeName = Regex("^(?:免費|免門票|免收門票|無門票|無需門票|無入場費)")
    private val FREE_ROWS = setOf("免費", "免費入場", "免費參觀", "免門票")
    private val brackets = Regex("[(【][^()【】]*[)】]")
    private val adult = Regex("(?:全票|成人票|普通門票|普通票|一般票)[:每人張售價為]*${MONEY}元?")
    private val entrance = Regex("(?:門票|入場券|入場費|參觀券)[:每人張為]*${MONEY}元?")
    private val perPerson = Regex("每人(?:收取|收費)?(?:NT\\$?\\.?|\\$)?([1-9][0-9]{1,3})(?:元|/人|$)")
    private val whole = Regex("^(?:NT\\$|\\$)?([1-9][0-9]{1,3})(?:元)?(?:/人)?(?:$|[,;。])")
    private val anyMoney = Regex("[1-9][0-9]{1,3}元|\\$[1-9]")

    /** Null means the price is not known; zero means the data clearly says it is free. */
    fun resolve(text: String, rows: List<Pair<String, Int>>, free: Boolean): Int? {
        val listed = rows.filter { (name, price) -> price > 0 && adultName.containsMatchIn(name.trim()) }
            .map { it.second }.distinct()
        if (listed.size == 1) return listed.single()
        read(text)?.let { return it }
        // Some places are flagged free although they list a charge, so the charge wins.
        if (rows.any { it.second > 0 } || anyMoney.containsMatchIn(clean(text))) return null
        return if (free || freeName.containsMatchIn(text.trim()) ||
            rows.any { (name, price) -> price == 0 && name.trim() in FREE_ROWS }) 0 else null
    }

    fun read(raw: String): Int? {
        if (raw.isBlank()) return null
        var text = clean(raw)
        while (brackets.containsMatchIn(text)) text = text.replace(brackets, "")
        fun only(pattern: Regex) = pattern.findAll(text).map { it.groupValues[1].toInt() }.distinct().toList()
        adult.find(text)?.let { return it.groupValues[1].toInt() }
        entrance.find(text)?.let { return it.groupValues[1].toInt() }
        // A price that changes with the day or the package is not one ticket.
        if ("平日" in text && "假日" in text) return null
        return only(perPerson).singleOrNull() ?: whole.find(text)?.groupValues?.get(1)?.toInt()
    }

    private fun clean(raw: String) = Normalizer.normalize(raw, Normalizer.Form.NFKC)
        .replace(Regex("\\s+"), "").replace(Regex("(?<=[0-9]),(?=[0-9]{3})"), "")
}
