package com.fantrative.transactionflow.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Utilitas tanggal/waktu berbasis zona waktu lokal perangkat. */
object DateUtils {

    val ZONE: ZoneId get() = ZoneId.systemDefault()

    val MONTH_NAMES_ID = arrayOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember"
    )

    val MONTH_SHORT_ID = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
    )

    val DAY_NAMES_ID = arrayOf(
        "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu"
    )

    val DAY_SHORT_ID = arrayOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")

    fun today(): LocalDate = LocalDate.now(ZONE)
    fun now(): LocalDateTime = LocalDateTime.now(ZONE)

    /** Kunci tanggal ISO "yyyy-MM-dd" — aman untuk query leksikografis Firestore. */
    fun dateKey(date: LocalDate): String = date.toString()

    fun parseDateKey(key: String): LocalDate? =
        runCatching { LocalDate.parse(key) }.getOrNull()

    fun epochMillis(date: LocalDate, time: LocalTime = LocalTime.MIDNIGHT): Long =
        date.atTime(time).atZone(ZONE).toInstant().toEpochMilli()

    fun localDateFromMillis(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(ZONE).toLocalDate()

    /** "12 Des 2025" */
    fun formatForDisplay(date: LocalDate): String =
        "${date.dayOfMonth} ${MONTH_SHORT_ID[date.monthValue - 1]} ${date.year}"

    /** "12 Des 2025, 14.30" */
    fun formatDateTimeForDisplay(date: LocalDate, time: LocalTime): String =
        "${formatForDisplay(date)}, ${formatTime(time)}"

    /** "Desember 2025" */
    fun formatMonthYear(date: LocalDate): String =
        "${MONTH_NAMES_ID[date.monthValue - 1]} ${date.year}"

    /** "14.30" (konvensi Indonesia memakai titik). */
    fun formatTime(time: LocalTime): String =
        "%02d.%02d".format(time.hour, time.minute)

    /** Senin sebagai awal pekan. */
    fun weekStart(date: LocalDate): LocalDate = date.with(DayOfWeek.MONDAY)

    fun weekEnd(date: LocalDate): LocalDate = weekStart(date).plusDays(6)

    fun monthStart(date: LocalDate): LocalDate = date.withDayOfMonth(1)

    fun monthEnd(date: LocalDate): LocalDate = date.withDayOfMonth(date.lengthOfMonth())

    fun yearStart(date: LocalDate): LocalDate = date.withDayOfYear(1)

    fun yearEnd(date: LocalDate): LocalDate = date.withDayOfYear(date.lengthOfYear())

    fun daysBetween(from: LocalDate, to: LocalDate): Long =
        ChronoUnit.DAYS.between(from, to)

    fun daysInMonth(yearMonth: YearMonth): Int = yearMonth.lengthOfMonth()

    /** Waktu berikutnya pukul hour:minute (hari ini bila belum lewat, jika lewat besok). */
    fun nextInstanceOf(hour: Int, minute: Int, from: LocalDateTime = now()): LocalDateTime {
        val target = from.toLocalDate().atTime(hour, minute)
        return if (!target.isBefore(from)) target else target.plusDays(1)
    }
}
