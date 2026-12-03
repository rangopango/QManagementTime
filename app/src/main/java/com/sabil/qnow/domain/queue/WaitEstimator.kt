package com.sabil.qnow.domain.queue

import com.sabil.qnow.domain.model.QueueToken
import com.sabil.qnow.domain.model.TokenStatus
import kotlin.math.ceil
import kotlin.math.max

/**
 * Estimates waits by simulating the chairs.
 *
 * Every active chair has a "free at" time. Chairs serving someone are busy for the rest of
 * that service; idle chairs are free now. Whenever a chair frees up it takes, in this order:
 *  1. a booking whose time has come (earliest booking first), otherwise
 *  2. the next queue token by number.
 * If only bookings are left, the chair waits for the booking's time. So walk-ins see honest
 * waits that include bookings coming up, and a booked customer goes next at their time.
 *
 * A booked customer who is more than [BookingSlots.LATE_MINUTES] late and hasn't said "I'm here"
 * is left out: the line moves on without them, and nobody's wait counts a person who isn't there.
 * Once they arrive they go next.
 */
object WaitEstimator {

    data class Estimate(
        val tokenId: String,
        val position: Int,       // 1 = next to be called
        val peopleAhead: Int,    // includes people in the chairs right now
        val waitMinutes: Int,
    )

    data class QueueSummary(
        val estimates: Map<String, Estimate>,
        /** Wait for someone who joins the back of the queue now. */
        val newcomerWaitMinutes: Int,
        val waitingCount: Int,
        val servingNumbers: List<Int>,
    )

    fun summarize(tokens: List<QueueToken>, activeChairs: Int, nowMillis: Long, utcOffsetMinutes: Int = 0): QueueSummary {
        val inChair = tokens.filter { it.status == TokenStatus.SERVING || it.status == TokenStatus.GRACE }
        val waiting = tokens.filter { it.status == TokenStatus.WAITING }
        val nowMinute = BookingSlots.minuteOfDay(nowMillis, utcOffsetMinutes)
        val normal = waiting.filter { !it.isBooking }.sortedBy { it.number }
        // Minutes from now until each booking's time (0 if it's already due). Late no-shows are left out.
        val booked = waiting.filter { it.isBooking && BookingSlots.phase(it, nowMillis, utcOffsetMinutes) != BookingSlots.Phase.LATE }
            .sortedBy { it.bookedFor }
            .map { it to (it.bookedFor!! - nowMinute).coerceAtLeast(0).toDouble() }

        val freeAt = DoubleArray(max(1, activeChairs))
        inChair.map { remainingMinutes(it, nowMillis) }
            .sortedDescending()
            .forEachIndexed { i, minutes -> freeAt[i % freeAt.size] += minutes }

        val estimates = LinkedHashMap<String, Estimate>()
        var newcomer: Double? = null
        var ni = 0
        var bi = 0
        var index = 0
        // The newcomer is an imaginary person after the last queue token.
        while (ni <= normal.size || bi < booked.size) {
            val slot = freeAt.indices.minBy { freeAt[it] }
            val t = freeAt[slot]
            val nextBooking = booked.getOrNull(bi)
            val takeBooking = nextBooking != null && (nextBooking.second <= t || (ni >= normal.size && newcomer != null))
            if (takeBooking) {
                val (token, at) = nextBooking!!
                val start = max(t, at)
                estimates[token.id] = Estimate(token.id, index + 1, index + inChair.size, ceil(start).toInt())
                freeAt[slot] = start + token.durationMinutes
                bi++; index++
            } else if (ni < normal.size) {
                val token = normal[ni]
                estimates[token.id] = Estimate(token.id, index + 1, index + inChair.size, ceil(t).toInt())
                freeAt[slot] = t + token.durationMinutes
                ni++; index++
            } else {
                if (newcomer == null) newcomer = t
                ni++ // done with queue tokens; the loop ends once bookings are placed too
                if (bi >= booked.size) break
            }
        }
        return QueueSummary(
            estimates = estimates,
            newcomerWaitMinutes = ceil(newcomer ?: freeAt.min()).toInt(),
            waitingCount = waiting.size,
            servingNumbers = inChair.map { it.number }.sorted(),
        )
    }

    /**
     * Who the barber should call next, in order: bookings whose time has come (on time, or late
     * but here now), then queue tokens by number. Bookings not due yet, and late ones who
     * haven't arrived, are left out.
     */
    fun callOrder(tokens: List<QueueToken>, nowMillis: Long, utcOffsetMinutes: Int): List<QueueToken> {
        val waiting = tokens.filter { it.status == TokenStatus.WAITING }
        val due = waiting.filter {
            it.isBooking && BookingSlots.phase(it, nowMillis, utcOffsetMinutes).let { p -> p == BookingSlots.Phase.DUE || p == BookingSlots.Phase.HERE }
        }.sortedBy { it.bookedFor }
        val normal = waiting.filter { !it.isBooking }.sortedBy { it.number }
        // Booked for later but already here early: they only fill a free chair, after everyone waiting.
        val earlyHere = waiting.filter {
            it.isBooking && it.arrivedAtMillis != null && BookingSlots.phase(it, nowMillis, utcOffsetMinutes) == BookingSlots.Phase.UPCOMING
        }.sortedBy { it.bookedFor }
        return due + normal + earlyHere
    }

    /** Booked for later, said "I can come earlier", not at the shop yet: the barber may call them in. */
    fun canComeEarly(tokens: List<QueueToken>, nowMillis: Long, utcOffsetMinutes: Int): List<QueueToken> =
        tokens.filter {
            it.status == TokenStatus.WAITING && it.isBooking && it.earlyFromMillis != null && it.arrivedAtMillis == null &&
                BookingSlots.phase(it, nowMillis, utcOffsetMinutes) == BookingSlots.Phase.UPCOMING
        }.sortedBy { it.bookedFor }

    /**
     * Everyone waiting, in the order they'll really be served: numbers and today's bookings
     * mixed by when each one gets a chair (so #7 can see the 📅 4:30 ahead of them), then late
     * bookings who aren't here yet.
     */
    fun displayOrder(tokens: List<QueueToken>, summary: QueueSummary): List<QueueToken> {
        val waiting = tokens.filter { it.status == TokenStatus.WAITING }
        val placed = waiting.filter { it.id in summary.estimates }.sortedBy { summary.estimates.getValue(it.id).position }
        val late = waiting.filter { it.id !in summary.estimates }.sortedBy { it.bookedFor ?: 0 }
        return placed + late
    }

    private fun remainingMinutes(token: QueueToken, nowMillis: Long): Double {
        val started = token.calledAtMillis ?: return token.durationMinutes.toDouble()
        val elapsed = (nowMillis - started) / 60_000.0
        // Someone running over still needs a little time; never assume a chair is free early.
        return (token.durationMinutes - elapsed).coerceIn(1.0, max(1.0, token.durationMinutes.toDouble()))
    }
}
