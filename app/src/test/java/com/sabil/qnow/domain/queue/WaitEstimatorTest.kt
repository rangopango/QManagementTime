package com.sabil.qnow.domain.queue

import com.sabil.qnow.domain.model.QueueToken
import com.sabil.qnow.domain.model.TokenSource
import com.sabil.qnow.domain.model.TokenStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class WaitEstimatorTest {

    private val now = 1_000_000_000L

    private fun token(number: Int, status: TokenStatus = TokenStatus.WAITING, minutes: Int = 20, calledMinutesAgo: Int? = null) =
        QueueToken(
            id = "t$number", businessId = "b", dayKey = 1, number = number, status = status,
            serviceId = null, serviceName = null, durationMinutes = minutes, source = TokenSource.APP,
            createdAtMillis = now, calledAtMillis = calledMinutesAgo?.let { now - it * 60_000L },
            graceEndsAtMillis = null, completedAtMillis = null,
        )

    @Test
    fun `one chair adds up the services ahead`() {
        val tokens = listOf(
            token(1, TokenStatus.SERVING, 20, calledMinutesAgo = 5), // 15 left
            token(2, minutes = 10),
            token(3, minutes = 30),
            token(4, minutes = 20),
        )
        val s = WaitEstimator.summarize(tokens, activeChairs = 1, nowMillis = now)
        assertEquals(15, s.estimates.getValue("t2").waitMinutes)
        assertEquals(25, s.estimates.getValue("t3").waitMinutes)
        assertEquals(55, s.estimates.getValue("t4").waitMinutes)
        assertEquals(75, s.newcomerWaitMinutes)
        assertEquals(3, s.estimates.getValue("t4").peopleAhead)
        assertEquals(3, s.estimates.getValue("t4").position)
    }

    @Test
    fun `two chairs share the queue`() {
        val tokens = listOf(
            token(1, TokenStatus.SERVING, 20, calledMinutesAgo = 10), // chair A free in 10
            token(2, minutes = 20), // chair B is idle: starts now
            token(3, minutes = 20), // chair A at 10
            token(4, minutes = 20), // chair B at 20
        )
        val s = WaitEstimator.summarize(tokens, activeChairs = 2, nowMillis = now)
        assertEquals(0, s.estimates.getValue("t2").waitMinutes)
        assertEquals(10, s.estimates.getValue("t3").waitMinutes)
        assertEquals(20, s.estimates.getValue("t4").waitMinutes)
        assertEquals(30, s.newcomerWaitMinutes)
    }

    @Test
    fun `someone running over still holds the chair for a minute`() {
        val tokens = listOf(token(1, TokenStatus.SERVING, 20, calledMinutesAgo = 45), token(2))
        val s = WaitEstimator.summarize(tokens, activeChairs = 1, nowMillis = now)
        assertEquals(1, s.estimates.getValue("t2").waitMinutes)
    }

    @Test
    fun `empty queue means no wait`() {
        val s = WaitEstimator.summarize(emptyList(), activeChairs = 3, nowMillis = now)
        assertEquals(0, s.newcomerWaitMinutes)
        assertEquals(0, s.waitingCount)
    }

    // ---- Bookings: day 20000, the clock at 10:00 (UTC, offset 0).
    private val day = 20_000L
    private fun at(minute: Int) = day * 86_400_000L + minute * 60_000L
    private val ten = at(600)

    private fun walkIn(number: Int, minutes: Int = 20) = token(number, minutes = minutes).copy(dayKey = day)
    private fun booking(id: String, minute: Int, minutes: Int = 30, arrived: Boolean = false) = QueueToken(
        id = id, businessId = "b", dayKey = day, number = 0, status = TokenStatus.WAITING,
        serviceId = null, serviceName = null, durationMinutes = minutes, source = TokenSource.BOOKING,
        createdAtMillis = ten, calledAtMillis = null, graceEndsAtMillis = null, completedAtMillis = null,
        bookedFor = minute, arrivedAtMillis = if (arrived) ten - 60_000L else null,
    )

    @Test
    fun `a booking takes the next free chair at its time and walk-ins wait around it`() {
        // One chair. #1 now, #2 at 20 min; the 10:30 booking is due when the chair frees at 40; #3 after it.
        val tokens = listOf(walkIn(1), walkIn(2), walkIn(3), booking("b1030", 630))
        val s = WaitEstimator.summarize(tokens, activeChairs = 1, nowMillis = ten)
        assertEquals(0, s.estimates.getValue("t1").waitMinutes)
        assertEquals(20, s.estimates.getValue("t2").waitMinutes)
        assertEquals(40, s.estimates.getValue("b1030").waitMinutes)
        assertEquals(70, s.estimates.getValue("t3").waitMinutes)
        assertEquals(90, s.newcomerWaitMinutes)
        // The line people see is the real order, booking included.
        assertEquals(listOf("t1", "t2", "b1030", "t3"), WaitEstimator.displayOrder(tokens, s).map { it.id })
        // Numbers never get gaps: walk-ins keep 1, 2, 3.
        assertEquals(listOf(1, 2, 3), tokens.filter { !it.isBooking }.map { it.number })
    }

    @Test
    fun `a late booking who isn't here doesn't hold up the line`() {
        // Booked 9:40, now 10:00, not here: left out of the waits and the call order.
        val tokens = listOf(booking("b940", 580), walkIn(1), walkIn(2))
        val s = WaitEstimator.summarize(tokens, activeChairs = 1, nowMillis = ten)
        assertEquals(null, s.estimates["b940"])
        assertEquals(0, s.estimates.getValue("t1").waitMinutes)
        assertEquals(listOf("t1", "t2"), WaitEstimator.callOrder(tokens, ten, 0).map { it.id })
        assertEquals(BookingSlots.Phase.LATE, BookingSlots.phase(tokens[0], ten, 0))
        // Shown last to the shop, so they can tap Arrived.
        assertEquals("b940", WaitEstimator.displayOrder(tokens, s).last().id)
    }

    @Test
    fun `a late booking who arrives goes next`() {
        val tokens = listOf(walkIn(1), booking("b940", 580, arrived = true), walkIn(2))
        assertEquals(BookingSlots.Phase.HERE, BookingSlots.phase(tokens[1], ten, 0))
        assertEquals(listOf("b940", "t1", "t2"), WaitEstimator.callOrder(tokens, ten, 0).map { it.id })
        val s = WaitEstimator.summarize(tokens, activeChairs = 1, nowMillis = ten)
        assertEquals(0, s.estimates.getValue("b940").waitMinutes)
        assertEquals(30, s.estimates.getValue("t1").waitMinutes)
    }

    @Test
    fun `a booking within its ten minutes counts as due`() {
        val tokens = listOf(walkIn(1), booking("b955", 595))
        assertEquals(BookingSlots.Phase.DUE, BookingSlots.phase(tokens[1], ten, 0))
        assertEquals(listOf("b955", "t1"), WaitEstimator.callOrder(tokens, ten, 0).map { it.id })
    }

    @Test
    fun `free times respect hours, the half-chairs rule and the shop's own seat count`() {
        val biz = com.sabil.qnow.domain.model.Business(
            id = "b", ownerId = "o", name = "Shop", category = com.sabil.qnow.domain.model.BusinessCategory.BARBER,
            address = "", location = null, geohash = "", thumbnail = null, photoIds = emptyList(), services = emptyList(),
            hours = emptyList(), chairs = 2, activeChairs = 2, status = com.sabil.qnow.domain.model.BusinessStatus.OPEN,
            publicPhone = null, ratingSum = 0, ratingCount = 0, utcOffsetMinutes = 0, graceMinutes = 3,
            queue = com.sabil.qnow.domain.model.QueueCounter(),
        )
        // 2 chairs → 1 bookable seat: 10:30 is taken, so 10:15 (overlaps) and 10:30 aren't free; 11:00 is.
        val taken = listOf(booking("$day-b630-0", 630))
        val free = BookingSlots.freeTimes(biz, day + 1, taken.map { it.copy(dayKey = day + 1) }, 30, ten)
        assert(615 !in free && 630 !in free && 660 in free && 600 in free)
        // The shop lets both chairs take bookings: 10:30 is free again (seat 1).
        val both = BookingSlots.freeTimes(biz.copy(bookingSeats = 2), day + 1, taken.map { it.copy(dayKey = day + 1) }, 30, ten)
        assert(630 in both)
        // The calendar window follows the shop: a year = 366 days.
        assertEquals(366, BookingSlots.days(biz.copy(bookAheadDays = 366), ten).size)
    }

    @Test
    fun `day key follows the business time zone`() {
        // 2026-11-23 20:00 UTC is already the 24th in India (UTC+5:30).
        val millis = java.time.Instant.parse("2026-11-23T20:00:00Z").toEpochMilli()
        val utc = DayKey.of(millis, 0)
        val ist = DayKey.of(millis, 330)
        assertEquals(utc + 1, ist)
        assertEquals("${ist}-7", DayKey.tokenId(ist, 7))
    }
}
