package com.rslozano.ratewatch

import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** The phone's language, but always with Latin digits so dates match the rates beside them. */
private fun locale() = Locale.Builder().setLocale(Locale.getDefault()).setUnicodeLocaleKeyword("nu", "latn").build()

/** Rate dates are calendar days in UTC, so they are shown in UTC to avoid slipping a day. */
fun formatDate(epoch: Long): String =
    DateFormat.getDateInstance(DateFormat.MEDIUM, locale()).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(epoch * 1000)).let(::isolated)

fun formatTime(epoch: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale()).format(Date(epoch * 1000)).let(::isolated)

fun formatPercent(value: Double, decimals: Int = 2): String = ltr(String.format(Locale.US, "%+.${decimals}f%%", value))

/** Keeps a date in its own reading direction, whatever the text around it. */
private fun isolated(text: String) = "\u2068$text\u2069"

fun ltr(text: String) = "\u2066$text\u2069"
