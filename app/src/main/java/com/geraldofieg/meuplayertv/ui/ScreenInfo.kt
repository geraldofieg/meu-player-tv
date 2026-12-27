package com.geraldofieg.meuplayertv.ui

import com.geraldofieg.meuplayertv.model.EpgEntry
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Textos do relógio, da programação e do vencimento (sem nada de tela, para dar para testar). */
object ScreenInfo {
    private val BR = Locale("pt", "BR")

    private fun format(pattern: String, millis: Long, zone: TimeZone): String =
        SimpleDateFormat(pattern, BR).apply { timeZone = zone }.format(Date(millis))

    /** "Domingo, 27/12/2026   17:13"; no celular estreito, "Dom, 27/12/2026   17:13". */
    fun clock(now: Long, short: Boolean, zone: TimeZone = TimeZone.getDefault()): String {
        var day = format(if (short) "EEE" else "EEEE", now, zone).removeSuffix(".")
        day = day.replaceFirstChar { it.uppercase(BR) }
        return "$day, ${format("dd/MM/yyyy   HH:mm", now, zone)}"
    }

    fun hour(millis: Long, zone: TimeZone = TimeZone.getDefault()): String = format("HH:mm", millis, zone)

    /** Programa que está no ar e o que vem depois. */
    fun program(list: List<EpgEntry>, now: Long): Pair<EpgEntry?, EpgEntry?> {
        val current = list.firstOrNull { it.startMillis <= now && now < it.endMillis }
        val next = list.firstOrNull { it !== current && it.startMillis >= (current?.endMillis ?: now) }
        return current to next
    }

    fun remaining(millis: Long): String {
        val minutes = ((millis + 59_999) / 60_000).coerceAtLeast(0)
        return if (minutes < 60) "termina em $minutes min" else "termina em %dh%02d".format(minutes / 60, minutes % 60)
    }

    private fun dayNumber(millis: Long, zone: TimeZone): Long {
        val local = Calendar.getInstance(zone).apply { timeInMillis = millis }
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }
        return utc.timeInMillis / 86_400_000
    }

    /** Texto do vencimento e se está perto (7 dias ou menos, ou já vencido). */
    fun expiry(expirySeconds: Long, now: Long, zone: TimeZone = TimeZone.getDefault()): Pair<String, Boolean> {
        val date = format("dd/MM/yyyy", expirySeconds * 1000, zone)
        val days = dayNumber(expirySeconds * 1000, zone) - dayNumber(now, zone)
        val text = when {
            expirySeconds * 1000 <= now -> "Assinatura venceu em $date"
            days <= 0 -> "Assinatura vence hoje ($date)"
            days == 1L -> "Assinatura vence em $date • falta 1 dia"
            else -> "Assinatura vence em $date • faltam $days dias"
        }
        return text to (days <= 7)
    }
}
