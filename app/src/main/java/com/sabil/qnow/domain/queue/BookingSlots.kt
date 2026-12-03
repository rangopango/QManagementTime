package com.sabil.qnow.domain.queue

import com.sabil.qnow.domain.model.Business
import com.sabil.qnow.domain.model.QueueToken
import com.sabil.qnow.domain.model.TokenStatus
import java.time.LocalDate

/**
 * Which times a customer can book ahead, and where a booking stands on its day.
 *
 * Only some chairs ("seats") can be booked at any moment, so walk-ins always keep chairs. The
 * shop picks how many; by default about half (1–2 chairs → 1 seat, 3–4 → 2, …).
 * firestore.rules enforces the same limit. A time is free when fewer bookings than seats
 * overlap it, inside the shop's opening hours.
 */
object BookingSlots {
    /** Times are offered every 15 minutes. */
    const val STEP = 15
    /** Bookings for later today must be at least this far ahead. */
    private const val LEAD_MINUTES = 30
    /** The furthest a shop can open its calendar: a year. */
    const val MAX_DAYS = 366
    const val DEFAULT_DAYS = 60
    /**
     * A booked customer who isn't there this many minutes after their time loses their turn until
     * they arrive, so one late person never holds up the whole line.
     */
    const val LATE_MINUTES = 10
    /** Live tracking (the ongoing notification) starts this long before a booking. */
    const val TRACK_BEFORE_MINUTES = 90

    /** Choices the shop gets for how far ahead people can book. */
    val AHEAD_CHOICES = listOf(14, 30, 60, 180, 366)

    fun defaultSeats(chairs: Int): Int = ((chairs + 1) / 2).coerceAtLeast(1)

    /** How many chairs can be booked at the same time. */
    fun seats(biz: Business): Int = (biz.bookingSeats ?: defaultSeats(biz.chairs)).coerceIn(1, biz.chairs.coerceAtLeast(1))

    /**
     * A booking's id: "{day}-b{minute}-{seat}", and "-{n}" after it when that time and seat were
     * booked before and freed (cancelled or declined), so a freed time can be booked again.
     * firestore.rules only lets "-{n}" be written once the one before it is freed.
     */
    fun bookingId(dayKey: Long, minute: Int, seat: Int, attempt: Int): String =
        if (attempt == 0) "$dayKey-b$minute-$seat" else "$dayKey-b$minute-$seat-$attempt"

    /** The seat a booking holds (the "seat" field; older bookings only have it in the id). */
    private fun seatOf(t: QueueToken): Int? = t.seat ?: t.id.substringAfter("-b", "").split('-').getOrNull(1)?.toIntOrNull()

    private fun attemptOf(t: QueueToken): Int = t.id.substringAfter("-b", "").split('-').getOrNull(2)?.toIntOrNull() ?: 0

    /** Which try this would be for [minute] and [seat] on that day: 0 if never booked, else one more. */
    fun nextAttempt(dayTokens: List<QueueToken>, minute: Int, seat: Int): Int =
        dayTokens.filter { it.bookedFor == minute && seatOf(it) == seat }.maxOfOrNull { attemptOf(it) + 1 } ?: 0

    private fun overlaps(t: QueueToken, start: Int, duration: Int): Boolean {
        val s = t.bookedFor ?: return false
        return s < start + duration && start < s + t.durationMinutes
    }

    /**
     * The first free seat for [start]..[start]+[duration], or null if that time is fully booked.
     * A request waiting for the shop's yes keeps its time too (first come, first asked).
     */
    fun freeSeat(dayTokens: List<QueueToken>, biz: Business, start: Int, duration: Int): Int? {
        val used = dayTokens
            .filter { it.isBooking && it.status.holdsSlot && overlaps(it, start, duration) }
            .mapNotNull(::seatOf).toSet()
        return (0 until seats(biz)).firstOrNull { it !in used }
    }

    /** A request the shop never answered before its time: it didn't become a booking. */
    fun requestExpired(t: QueueToken, nowMillis: Long, utcOffsetMinutes: Int): Boolean {
        val at = t.bookedFor ?: return false
        return t.status == TokenStatus.REQUESTED && nowMillis > startMillis(t.dayKey, at, utcOffsetMinutes)
    }

    /** How many days the shop's calendar shows, today included. */
    fun horizon(biz: Business): Int = biz.bookAheadDays.coerceIn(1, MAX_DAYS)

    /** Today and the next days the shop takes bookings for, as the shop's day keys. */
    fun days(biz: Business, nowMillis: Long): List<Long> {
        val today = DayKey.of(nowMillis, biz.utcOffsetMinutes)
        return (0 until horizon(biz)).map { today + it }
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

    /** The moment a booking starts, as epoch millis. */
    fun startMillis(dayKey: Long, minute: Int, utcOffsetMinutes: Int): Long =
        dayKey * 86_400_000L + minute * 60_000L - utcOffsetMinutes * 60_000L

    /** Where a waiting booking stands right now, on its own day. */
    enum class Phase {
        /** Its time hasn't come yet. */
        UPCOMING,
        /** Its time has come: the customer goes to the next free chair. */
        DUE,
        /** More than [LATE_MINUTES] past its time and not here: the line goes on without them. */
        LATE,
        /** Its time has come (or passed) and the customer is here: they go next. */
        HERE,
    }

    fun phase(t: QueueToken, nowMillis: Long, utcOffsetMinutes: Int): Phase? {
        val at = t.bookedFor ?: return null
        if (t.status != TokenStatus.WAITING) return null
        val today = DayKey.of(nowMillis, utcOffsetMinutes)
        if (t.dayKey > today) return Phase.UPCOMING
        val now = if (t.dayKey < today) Int.MAX_VALUE / 2 else minuteOfDay(nowMillis, utcOffsetMinutes)
        return when {
            now < at -> Phase.UPCOMING
            t.arrivedAtMillis != null -> Phase.HERE
            now <= at + LATE_MINUTES -> Phase.DUE
            else -> Phase.LATE
        }
    }

    /** Within the hour and a half before a booking (or later that day): worth following live. */
    fun isNear(t: QueueToken, nowMillis: Long, utcOffsetMinutes: Int): Boolean {
        val at = t.bookedFor ?: return true
        return nowMillis >= startMillis(t.dayKey, at, utcOffsetMinutes) - TRACK_BEFORE_MINUTES * 60_000L
    }
}
