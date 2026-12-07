package com.example.ui.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ArabicTimeFormatter {
    fun formatRelativeTime(timestampMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diffMillis = (nowMillis - timestampMillis).coerceAtLeast(0L)
        val minutes = diffMillis / 60_000L
        val hours = minutes / 60L
        val days = hours / 24L

        return when {
            minutes < 1 -> "الآن"
            minutes == 1L -> "منذ دقيقة"
            minutes == 2L -> "منذ دقيقتين"
            minutes in 3..10 -> "منذ $minutes دقائق"
            minutes < 60 -> "منذ $minutes دقيقة"
            hours == 1L -> "منذ ساعة"
            hours == 2L -> "منذ ساعتين"
            hours in 3..10 -> "منذ $hours ساعات"
            hours < 24 -> "منذ $hours ساعة"
            days == 1L -> "منذ يوم"
            days == 2L -> "منذ يومين"
            days in 3..10 -> "منذ $days أيام"
            else -> {
                val sdf = SimpleDateFormat("d MMM", Locale.forLanguageTag("ar"))
                sdf.format(Date(timestampMillis))
            }
        }
    }

    fun formatDateTime(timestampMillis: Long): String {
        val sdf = SimpleDateFormat("hh:mm a • d MMM", Locale.forLanguageTag("ar"))
        return sdf.format(Date(timestampMillis))
    }
}
