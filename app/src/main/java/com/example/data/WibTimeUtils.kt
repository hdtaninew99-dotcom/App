package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object WibTimeUtils {
    val WIB_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Jakarta")
    private val LOCALE_ID = Locale.Builder().setLanguage("id").setRegion("ID").build()

    fun todayDateKey(now: Date = Date()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = WIB_TIME_ZONE
        return sdf.format(now)
    }

    fun currentTimeHm(now: Date = Date()): String {
        val sdf = SimpleDateFormat("HH:mm", Locale.US)
        sdf.timeZone = WIB_TIME_ZONE
        return sdf.format(now)
    }

    fun currentTimeHms(now: Date = Date()): String {
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.US)
        sdf.timeZone = WIB_TIME_ZONE
        return sdf.format(now)
    }

    fun formatReadableDate(now: Date = Date()): String {
        val sdf = SimpleDateFormat("EEEE, dd MMMM yyyy", LOCALE_ID)
        sdf.timeZone = WIB_TIME_ZONE
        return sdf.format(now)
    }

    fun formatDateKeyReadable(dateKey: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = WIB_TIME_ZONE }
            val parsed = parser.parse(dateKey) ?: return dateKey
            val out = SimpleDateFormat("dd MMM yyyy", LOCALE_ID).apply { timeZone = WIB_TIME_ZONE }
            out.format(parsed)
        } catch (_: Exception) {
            dateKey
        }
    }

    fun formatDateKeyShort(dateKey: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = WIB_TIME_ZONE }
            val parsed = parser.parse(dateKey) ?: return dateKey
            val out = SimpleDateFormat("EEE, dd MMM", LOCALE_ID).apply { timeZone = WIB_TIME_ZONE }
            out.format(parsed)
        } catch (_: Exception) {
            dateKey
        }
    }

    fun currentDayOfWeekIso(now: Date = Date()): Int {
        val cal = Calendar.getInstance(WIB_TIME_ZONE).apply { time = now }
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
    }

    fun dayLabel(isoDay: Int): String = when (isoDay) {
        1 -> "Sen"
        2 -> "Sel"
        3 -> "Rab"
        4 -> "Kam"
        5 -> "Jum"
        6 -> "Sab"
        7 -> "Min"
        else -> "-"
    }

    fun parseMinutesFromHm(hm: String): Int {
        val parts = hm.split(":")
        if (parts.size != 2) return 0
        val h = parts[0].toIntOrNull() ?: 0
        val m = parts[1].toIntOrNull() ?: 0
        return h * 60 + m
    }

    fun computeLateMinutes(checkInHm: String, scheduleCheckInHm: String, toleranceMinutes: Int): Long {
        val actual = parseMinutesFromHm(checkInHm)
        val scheduled = parseMinutesFromHm(scheduleCheckInHm)
        val diff = actual - (scheduled + toleranceMinutes)
        return if (diff > 0) diff.toLong() else 0L
    }

    fun computeWorkDurationMinutes(checkInHm: String, checkOutHm: String): Long {
        if (checkInHm.isBlank() || checkOutHm.isBlank()) return 0L
        val diff = parseMinutesFromHm(checkOutHm) - parseMinutesFromHm(checkInHm)
        return diff.coerceIn(0, 1440).toLong()
    }

    fun formatDuration(minutes: Long): String {
        if (minutes <= 0L) return "-"
        val h = minutes / 60
        val m = minutes % 60
        return if (h > 0) "${h}j ${m}m" else "${m}m"
    }

    fun shiftDateKey(dateKey: String, deltaDays: Int): String {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = WIB_TIME_ZONE }
            val date = sdf.parse(dateKey) ?: Date()
            val cal = Calendar.getInstance(WIB_TIME_ZONE).apply {
                time = date
                add(Calendar.DAY_OF_MONTH, deltaDays)
            }
            sdf.format(cal.time)
        } catch (_: Exception) {
            todayDateKey()
        }
    }

    fun monthPrefix(dateKey: String = todayDateKey()): String = dateKey.take(7)

    fun isDateInLastNDays(dateKey: String, referenceDateKey: String, days: Int): Boolean {
        val start = shiftDateKey(referenceDateKey, -(days - 1))
        return dateKey in start..referenceDateKey
    }

    fun isValidHm(hm: String): Boolean =
        Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(hm)

    fun isValidDateKey(key: String): Boolean =
        Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(key)
}
