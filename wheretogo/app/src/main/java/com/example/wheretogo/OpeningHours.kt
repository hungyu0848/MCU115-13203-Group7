package com.example.wheretogo

import java.util.concurrent.ConcurrentHashMap

/**
 * Reads the common weekly formats of the official free-text opening hours.
 * Anything it does not fully understand gives no windows, so it stays "unknown" instead of a guess.
 */
internal object OpeningHours {
    private const val ALL_DAYS = 127
    private const val DAY_NAMES = "一二三四五六日"
    private const val DAY = "週[$DAY_NAMES]"
    private const val DAYS = "每?$DAY(?:(?:[-、,及和]|與)(?:週)?[$DAY_NAMES])*"
    private const val TIME = "([01]?[0-9]|2[0-4]):([0-5][0-9])"
    private val token = Regex("($DAYS)?:?((?:全天|(?:$TIME-$TIME[,、/]?)+)|(?:公休|休館|休園|休息|不開放|固定公休|休))")
    private val range = Regex("$TIME-$TIME")
    private val allDay = Regex("^(?:全年開放|全日開放|全天開放|全天|每日開放|24小時(?:[,]?(?:開放|開放式空間|全年無休))?|" +
        "開放式空間[,]?無時間限制|開放空間[,]?無時間限制|無時間限制)$")
    private val harmless = Regex("[(](?:需事先預約|須事先預約|請事先預約|需預約|須預約)[)]|全年無休")
    private val cache = ConcurrentHashMap<String, List<OpeningWindow>>()

    /** The official system stores "no fixed hours" as 01:00 to 12:59, which would close a square at noon. */
    fun isPlaceholder(window: OpeningWindow) = window.start == 60 && window.end == 12 * 60 + 59

    fun withoutPlaceholder(text: String) = if (PLACEHOLDER.containsMatchIn(text)) "" else text

    private val PLACEHOLDER = Regex("0?1:00\\s*[-~～–—－至]\\s*12:59")

    fun parse(raw: String): List<OpeningWindow> =
        if (raw.isBlank()) emptyList() else cache.getOrPut(raw) { read(raw) }

    private fun read(raw: String): List<OpeningWindow> {
        val text = raw.replace("&nbsp", "").replace(Regex("[\\s　;；。]+"), "")
            .replace('：', ':').replace('（', '(').replace('）', ')').replace('，', ',')
            .replace(Regex("[~～–—－﹣至]"), "-")
            .replace(Regex("星期|禮拜|周"), "週").replace("週天", "週日")
            .replace(Regex("每日|每天"), "週一-週日").replace("平日", "週一-週五").replace("假日", "週六-週日")
            .replace(Regex("(?:營業|開放|開館|參觀)時間:?"), "")
            .replace(harmless, "").trim(',', '.', '、', ':')
        if (allDay.matches(text)) return listOf(OpeningWindow(ALL_DAYS, 0, 1440))
        if (PLACEHOLDER.containsMatchIn(text)) return emptyList()
        val open = mutableListOf<OpeningWindow>()
        var closed = 0
        var end = 0
        for (match in token.findAll(text)) {
            // Text between the known parts means a condition this parser cannot judge.
            if (text.substring(end, match.range.first).any { it !in ",、()/." }) return emptyList()
            end = match.range.last + 1
            val days = match.groupValues[1].let { if (it.isEmpty()) null else daysOf(it) ?: return emptyList() }
            val value = match.groupValues[2]
            if (value == "全天") open += OpeningWindow(days ?: ALL_DAYS, 0, 1440)
            else if (value[0].isDigit()) for (part in range.findAll(value)) {
                val (startHour, startMinute, endHour, endMinute) = part.destructured
                val start = startHour.toInt() * 60 + startMinute.toInt()
                val finish = endHour.toInt() * 60 + endMinute.toInt()
                if (start >= 1440 || finish > 1440 || start == finish) return emptyList()
                open += OpeningWindow(days ?: ALL_DAYS, start, finish)
            } else closed = closed or (days ?: return emptyList())
        }
        if (text.substring(end).any { it !in ",、()/." }) return emptyList()
        return open.map { it.copy(days = it.days and closed.inv()) }.filter { it.days != 0 }
    }

    private fun daysOf(text: String): Int? {
        val plain = text.replace("每", "").replace("週", "")
        var days = 0
        var index = 0
        while (index < plain.length) {
            val first = DAY_NAMES.indexOf(plain[index])
            if (first < 0) return null
            if (plain.getOrNull(index + 1) == '-') {
                val last = DAY_NAMES.indexOf(plain.getOrNull(index + 2) ?: return null)
                if (last < 0) return null
                var day = first
                while (true) { days = days or (1 shl day); if (day == last) break; day = (day + 1) % 7 }
                index += 3
            } else { days = days or (1 shl first); index++ }
            if (index < plain.length && plain[index] in "、,及和與") index++
        }
        return days
    }
}
