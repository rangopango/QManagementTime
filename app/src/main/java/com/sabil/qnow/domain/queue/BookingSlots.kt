package com.sabil.qnow.domain.queue

import com.sabil.qnow.domain.model.Business
import com.sabil.qnow.domain.model.QueueToken
import java.time.LocalDate

/**
 * Which times a customer can book ahead.
 *
 * Only about half the chairs ("seats") can be booked at any moment, so walk-ins always keep
 * chairs: 1–2 chairs → 1 seat, 3–4 → 2, and so on. firestore.rules enforces the same limit.
 * A time is free when fewer bookings than seats overlap it, inside the shop's opening hours.
 */
object BookingSlots {
    /** Times are offered every 15 minutes. */
    const val STEP = 15
    /** Bookings for later today must be at least this far ahead. */
    private const val LEAD_MINUTES = 30
    const val DAYS_AHEAD = 14

    fun seats(chairs: Int): Int = ((chairs + 1) / 2).coerceAtLeast(1)

    /** The seat number in a booking id "{day}-b{minute}-{seat}". */
    private fun seatOf(t: QueueToken): Int? = t.id.substringAfterLast('-').toIntOrNull()

    private fun overlaps(t: QueueToken, start: Int, duration: Int): Boolean {
        val s = t.bookedFor ?: return false
        return s < start + duration && start < s + t.durationMinutes
    }

    /** The first free seat for [start]..[start]+[duration], or null if that time is fully booked. */
    fun freeSeat(dayTokens: List<QueueToken>, biz: Business, start: Int, duration: Int): Int? {
        val used = dayTokens
            .filter { it.isBooking && it.status.isActive && overlaps(it, start, duration) }
            .mapNotNull(::seatOf).toSet()
        return (0 until seats(biz.chairs)).firstOrNull { it !in used }
    }

    /** Today and the next days, as the shop's day keys. */
    fun days(biz: Business, nowMillis: Long): List<Long> {
        val today = DayKey.of(nowMillis, biz.utcOffsetMinutes)
        return (0 until DAYS_AHEAD).map { today + it }
    }

    /** Opening hours on [dayKey] as minutes after midnight, or null when the shop is closed that day. */
    fun hoursOn(biz: Business, dayKey: Long): IntRange? {
        val dow = LocalDate.ofEpochDay(dayKey).dayOfWeek.value
        if (biz.hours.isEmpty()) return 9 * 60 until 21 * 60
        val h = biz.hours.firstOrNull { it.day == dow } ?: return null
        return if (h.open && h.closesAt > h.opensAt) h.opensAt until h.closesAt else null
    }

    /** Free start times on [dayKey] for a visit of [duration] minutes. */
    fun freeTimes(biz: Business, dayKey: Long, dayTokens: List<QueueToken>, duration: Int, nowMillis: Long): List<Int> {
        val hours = hoursOn(biz, dayKey) ?: return emptyList()
        val today = DayKey.of(nowMillis, biz.utcOffsetMinutes)
        val earliest = if (dayKey == today) minuteOfDay(nowMillis, biz.utcOffsetMinutes) + LEAD_MINUTES else 0
        var start = ((maxOf(hours.first, earliest) + STEP - 1) / STEP) * STEP
        val out = mutableListOf<Int>()
        while (start + duration <= hours.last + 1) {
            if (freeSeat(dayTokens, biz, start, duration) != null) out += start
            start += STEP
        }
        return out
    }

    fun minuteOfDay(nowMillis: Long, utcOffsetMinutes: Int): Int =
        (Math.floorMod(nowMillis + utcOffsetMinutes * 60_000L, 86_400_000L) / 60_000L).toInt()
}
