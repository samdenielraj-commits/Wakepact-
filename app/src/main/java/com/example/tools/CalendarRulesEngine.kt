package com.example.tools

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

data class FixedAnnualRule(
    val month: Int, // 1..12
    val day: Int,   // 1..31
    val title: String,
    val category: String = "Observance",
)

data class NthWeekdayRule(
    val month: Int,   // 1..12
    val weekday: Int, // Calendar.SUNDAY (1) .. Calendar.SATURDAY (7)
    val nth: Int,     // 1..5 or -1 for last occurrence in month
    val title: String,
    val category: String = "Observance",
)

data class YearSpecificEvent(
    val date: String, // YYYY-MM-DD
    val title: String,
    val category: String = "Festival",
)

data class SpecialDaysRules(
    val fixedAnnual: List<FixedAnnualRule> = emptyList(),
    val nthWeekday: List<NthWeekdayRule> = emptyList(),
    val byYear: Map<Int, List<YearSpecificEvent>> = emptyMap(),
) {
    fun hasFestivalDataForYear(year: Int): Boolean = byYear.containsKey(year)
}

data class CalendarDayEvent(
    val title: String,
    val category: String,
    val source: String, // "annual", "rule", "festival"
)

object CalendarRulesEngine {

    const val MIN_YEAR = 1900
    const val MAX_YEAR = 2199

    fun parseRulesJson(rawJson: String): Result<SpecialDaysRules> = runCatching {
        val root = JSONObject(rawJson)

        val fixedList = mutableListOf<FixedAnnualRule>()
        val fixedArr = root.optJSONArray("fixedAnnual") ?: JSONArray()
        for (i in 0 until fixedArr.length()) {
            val obj = fixedArr.optJSONObject(i) ?: continue
            val monthDay = obj.optString("monthDay").trim()
            val (month, day) = if (monthDay.contains('-')) {
                val parts = monthDay.split('-')
                (parts.getOrNull(0)?.toIntOrNull() ?: -1) to (parts.getOrNull(1)?.toIntOrNull() ?: -1)
            } else {
                obj.optInt("month", -1) to obj.optInt("day", -1)
            }
            val title = obj.optString("name").ifBlank { obj.optString("title") }.trim()
            val category = obj.optString("type").ifBlank {
                obj.optString("category", "observance")
            }.ifBlank { "observance" }
            if (month in 1..12 && day in 1..31 && title.isNotEmpty()) {
                fixedList.add(FixedAnnualRule(month, day, title, category))
            }
        }

        val nthList = mutableListOf<NthWeekdayRule>()
        val nthArr = root.optJSONArray("nthWeekday") ?: JSONArray()
        for (i in 0 until nthArr.length()) {
            val obj = nthArr.optJSONObject(i) ?: continue
            val month = obj.optInt("month", -1)
            val weekday = parseWeekday(obj.opt("weekday"))
            val nth = obj.optInt("nth", 0)
            val title = obj.optString("name").ifBlank { obj.optString("title") }.trim()
            val category = obj.optString("type").ifBlank {
                obj.optString("category", "observance")
            }.ifBlank { "observance" }
            if (month in 1..12 && weekday in Calendar.SUNDAY..Calendar.SATURDAY &&
                (nth in 1..5 || nth == -1) && title.isNotEmpty()
            ) {
                nthList.add(NthWeekdayRule(month, weekday, nth, title, category))
            }
        }

        val byYearMap = mutableMapOf<Int, MutableList<YearSpecificEvent>>()
        val byYearObj = root.optJSONObject("byYear")
        if (byYearObj != null) {
            val keys = byYearObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val yearInt = key.toIntOrNull() ?: continue
                if (yearInt !in MIN_YEAR..MAX_YEAR) continue
                val events = mutableListOf<YearSpecificEvent>()

                val yearDict = byYearObj.optJSONObject(key)
                val yearArr = byYearObj.optJSONArray(key)
                if (yearDict != null) {
                    val dateKeys = yearDict.keys()
                    while (dateKeys.hasNext()) {
                        val dateStr = dateKeys.next().trim()
                        val rawVal = yearDict.opt(dateStr)
                        when (rawVal) {
                            is String -> {
                                val title = rawVal.trim()
                                if (isValidDateKey(dateStr) && title.isNotEmpty()) {
                                    events.add(YearSpecificEvent(dateStr, title, "festival"))
                                }
                            }
                            is JSONObject -> {
                                val title = rawVal.optString("name").ifBlank { rawVal.optString("title") }.trim()
                                val category = rawVal.optString("type").ifBlank {
                                    rawVal.optString("category", "festival")
                                }.ifBlank { "festival" }
                                if (isValidDateKey(dateStr) && title.isNotEmpty()) {
                                    events.add(YearSpecificEvent(dateStr, title, category))
                                }
                            }
                        }
                    }
                } else if (yearArr != null) {
                    for (i in 0 until yearArr.length()) {
                        val obj = yearArr.optJSONObject(i) ?: continue
                        val dateStr = obj.optString("date").trim()
                        val title = obj.optString("name").ifBlank { obj.optString("title") }.trim()
                        val category = obj.optString("type").ifBlank {
                            obj.optString("category", "festival")
                        }.ifBlank { "festival" }
                        if (isValidDateKey(dateStr) && title.isNotEmpty()) {
                            events.add(YearSpecificEvent(dateStr, title, category))
                        }
                    }
                }
                byYearMap[yearInt] = events
            }
        }

        if (fixedList.isEmpty() && nthList.isEmpty() && byYearMap.isEmpty()) {
            throw IllegalArgumentException("JSON has no valid fixedAnnual, nthWeekday, or byYear entries")
        }

        SpecialDaysRules(
            fixedAnnual = fixedList,
            nthWeekday = nthList,
            byYear = byYearMap,
        )
    }

    fun mergeRules(base: SpecialDaysRules, imported: SpecialDaysRules): SpecialDaysRules {
        val mergedFixed = (base.fixedAnnual + imported.fixedAnnual)
            .distinctBy { "${it.month}-${it.day}-${it.title.lowercase(Locale.ROOT)}" }
        val mergedNth = (base.nthWeekday + imported.nthWeekday)
            .distinctBy { "${it.month}-${it.weekday}-${it.nth}-${it.title.lowercase(Locale.ROOT)}" }
        val mergedByYear = base.byYear.toMutableMap()
        imported.byYear.forEach { (year, events) ->
            val existing = mergedByYear[year].orEmpty()
            mergedByYear[year] = (existing + events)
                .distinctBy { "${it.date}-${it.title.lowercase(Locale.ROOT)}" }
        }
        return SpecialDaysRules(
            fixedAnnual = mergedFixed,
            nthWeekday = mergedNth,
            byYear = mergedByYear,
        )
    }

    fun toExportJson(
        rules: SpecialDaysRules,
        notesByDate: Map<String, List<String>>,
    ): String {
        val root = JSONObject()

        val fixedArr = JSONArray()
        rules.fixedAnnual.forEach { r ->
            fixedArr.put(
                JSONObject()
                    .put("monthDay", String.format(Locale.US, "%02d-%02d", r.month, r.day))
                    .put("name", r.title)
                    .put("type", r.category)
            )
        }
        root.put("fixedAnnual", fixedArr)

        val nthArr = JSONArray()
        rules.nthWeekday.forEach { r ->
            nthArr.put(
                JSONObject()
                    .put("month", r.month)
                    .put("weekday", (r.weekday - Calendar.SUNDAY).coerceIn(0, 6))
                    .put("nth", r.nth)
                    .put("name", r.title)
            )
        }
        root.put("nthWeekday", nthArr)

        val byYearObj = JSONObject()
        rules.byYear.keys.sorted().forEach { year ->
            val yearMapObj = JSONObject()
            rules.byYear[year].orEmpty().sortedBy { it.date }.forEach { ev ->
                val existing = yearMapObj.optString(ev.date)
                yearMapObj.put(
                    ev.date,
                    if (existing.isNotEmpty()) "$existing · ${ev.title}" else ev.title,
                )
            }
            byYearObj.put(year.toString(), yearMapObj)
        }
        root.put("byYear", byYearObj)

        val notesObj = JSONObject()
        notesByDate.keys.sorted().forEach { dateKey ->
            val notes = notesByDate[dateKey].orEmpty()
            if (notes.isNotEmpty()) {
                val arr = JSONArray()
                notes.forEach { arr.put(it) }
                notesObj.put(dateKey, arr)
            }
        }
        root.put("notes", notesObj)

        return root.toString(2)
    }

    fun parseImportedNotes(rawJson: String): Map<String, List<String>> {
        return runCatching {
            val root = JSONObject(rawJson)
            val notesObj = root.optJSONObject("notes") ?: return emptyMap()
            buildMap {
                val keys = notesObj.keys()
                while (keys.hasNext()) {
                    val dateKey = keys.next()
                    if (!isValidDateKey(dateKey)) continue
                    val arr = notesObj.optJSONArray(dateKey) ?: continue
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            val text = arr.optString(i).trim()
                            if (text.isNotEmpty()) add(text)
                        }
                    }
                    if (list.isNotEmpty()) put(dateKey, list)
                }
            }
        }.getOrDefault(emptyMap())
    }

    /**
     * Computes all matching special days / holidays for a specific month (1..12) of any valid year.
     * Guaranteed never to crash on leap years or missing `byYear` entries.
     */
    fun eventsForMonth(
        rules: SpecialDaysRules,
        year: Int,
        month1Based: Int,
    ): Map<String, List<CalendarDayEvent>> {
        if (year !in MIN_YEAR..MAX_YEAR || month1Based !in 1..12) return emptyMap()
        val maxDay = daysInMonth(year, month1Based)
        val map = mutableMapOf<String, MutableList<CalendarDayEvent>>()

        fun addEvent(day: Int, event: CalendarDayEvent) {
            if (day !in 1..maxDay) return
            val key = formatDateKey(year, month1Based, day)
            val bucket = map.getOrPut(key) { mutableListOf() }
            if (bucket.none { it.title.equals(event.title, ignoreCase = true) }) {
                bucket.add(event)
            }
        }

        // Fixed annual rules (safely ignores Feb 29 on non-leap years)
        rules.fixedAnnual.forEach { rule ->
            if (rule.month == month1Based && rule.day in 1..maxDay) {
                addEvent(rule.day, CalendarDayEvent(rule.title, rule.category, "annual"))
            }
        }

        // Nth-weekday rules (e.g. 3rd Monday, last Friday)
        rules.nthWeekday.forEach { rule ->
            if (rule.month == month1Based) {
                val resolvedDay = resolveNthWeekdayDay(year, month1Based, rule.weekday, rule.nth)
                if (resolvedDay != null) {
                    addEvent(resolvedDay, CalendarDayEvent(rule.title, rule.category, "rule"))
                }
            }
        }

        // Year-specific movable festivals from byYear (only when present!)
        val prefix = String.format(Locale.US, "%04d-%02d-", year, month1Based)
        rules.byYear[year].orEmpty().forEach { ev ->
            if (ev.date.startsWith(prefix)) {
                val day = ev.date.substringAfterLast('-').toIntOrNull()
                if (day != null && day in 1..maxDay) {
                    addEvent(day, CalendarDayEvent(ev.title, ev.category, "festival"))
                }
            }
        }

        return map
    }

    fun daysInMonth(year: Int, month1Based: Int): Int {
        val cal = GregorianCalendar(year, month1Based - 1, 1)
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    /** Returns 0 for Sunday .. 6 for Saturday. */
    fun firstDayOfWeekOffset(year: Int, month1Based: Int): Int {
        val cal = GregorianCalendar(year, month1Based - 1, 1)
        return (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
    }

    fun formatDateKey(year: Int, month1Based: Int, day: Int): String =
        String.format(Locale.US, "%04d-%02d-%02d", year, month1Based, day)

    fun isValidDateKey(raw: String): Boolean {
        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(raw)) return false
        val parts = raw.split('-')
        val y = parts[0].toIntOrNull() ?: return false
        val m = parts[1].toIntOrNull() ?: return false
        val d = parts[2].toIntOrNull() ?: return false
        if (y !in MIN_YEAR..MAX_YEAR || m !in 1..12) return false
        return d in 1..daysInMonth(y, m)
    }

    private fun resolveNthWeekdayDay(
        year: Int,
        month1Based: Int,
        targetWeekday: Int,
        nth: Int,
    ): Int? {
        val totalDays = daysInMonth(year, month1Based)
        if (nth == -1) {
            val cal = GregorianCalendar(year, month1Based - 1, totalDays)
            val lastDow = cal.get(Calendar.DAY_OF_WEEK)
            val diff = (lastDow - targetWeekday + 7) % 7
            val day = totalDays - diff
            return day.takeIf { it in 1..totalDays }
        }
        val cal = GregorianCalendar(year, month1Based - 1, 1)
        val firstDow = cal.get(Calendar.DAY_OF_WEEK)
        val firstMatch = 1 + ((targetWeekday - firstDow + 7) % 7)
        val day = firstMatch + ((nth - 1) * 7)
        return day.takeIf { it in 1..totalDays }
    }

    private fun parseWeekday(raw: Any?): Int {
        return when (raw) {
            is String -> when (raw.trim().uppercase(Locale.ROOT).take(3)) {
                "SUN" -> Calendar.SUNDAY
                "MON" -> Calendar.MONDAY
                "TUE" -> Calendar.TUESDAY
                "WED" -> Calendar.WEDNESDAY
                "THU" -> Calendar.THURSDAY
                "FRI" -> Calendar.FRIDAY
                "SAT" -> Calendar.SATURDAY
                else -> -1
            }
            is Number -> {
                // JS Date convention: 0 = Sunday .. 6 = Saturday
                val n = raw.toInt()
                if (n in 0..6) n + 1 else -1
            }
            else -> -1
        }
    }

    private fun weekdayToToken(calWeekday: Int): String = when (calWeekday) {
        Calendar.SUNDAY -> "SUN"
        Calendar.MONDAY -> "MON"
        Calendar.TUESDAY -> "TUE"
        Calendar.WEDNESDAY -> "WED"
        Calendar.THURSDAY -> "THU"
        Calendar.FRIDAY -> "FRI"
        Calendar.SATURDAY -> "SAT"
        else -> "SUN"
    }
}
