package com.rupeeorbit.app.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {
    private val indianLocale: Locale = Locale.forLanguageTag("en-IN")

    fun rupee(amount: Double, showDecimals: Boolean = false): String {
        val nf = NumberFormat.getCurrencyInstance(indianLocale)
        nf.maximumFractionDigits = if (showDecimals) 2 else 0
        nf.minimumFractionDigits = if (showDecimals) 2 else 0
        val formatted = nf.format(abs(amount))
        return if (amount < 0) "-$formatted" else formatted
    }

    fun compactRupee(amount: Double): String {
        val absVal = abs(amount)
        return when {
            absVal >= 1_00_00_000 -> String.format(indianLocale, "₹%.1fCr", absVal / 1_00_00_000.0)
            absVal >= 1_00_000 -> String.format(indianLocale, "₹%.1fL", absVal / 1_00_000.0)
            absVal >= 1_000 -> {
                val k = absVal / 1_000.0
                if (k == k.toLong().toDouble()) "₹${k.toLong()}k"
                else String.format(indianLocale, "₹%.1fk", k)
            }
            else -> "₹${absVal.toLong()}"
        }
    }

    fun dateShort(millis: Long): String =
        SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(millis))

    fun dateMedium(millis: Long): String =
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(millis))

    fun dateTimeShort(millis: Long): String =
        SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(millis))

    fun monthYear(year: Int, monthZeroBased: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
    }

    fun dayKey(millis: Long): Triple<Int, Int, Int> {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return Triple(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
    }

    fun startOfDay(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun startOfWeek(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = startOfDay(millis)
            set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
        }
        return cal.timeInMillis
    }

    fun startOfMonth(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = startOfDay(millis)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.timeInMillis
    }

    fun advanceDate(millis: Long, days: Int = 0, weeks: Int = 0, months: Int = 0, years: Int = 0): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            if (days != 0) add(Calendar.DAY_OF_MONTH, days)
            if (weeks != 0) add(Calendar.WEEK_OF_YEAR, weeks)
            if (months != 0) add(Calendar.MONTH, months)
            if (years != 0) add(Calendar.YEAR, years)
        }
        return cal.timeInMillis
    }
}
