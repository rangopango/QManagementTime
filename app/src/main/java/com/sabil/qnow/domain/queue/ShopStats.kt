package com.sabil.qnow.domain.queue

import com.sabil.qnow.domain.model.Business
import com.sabil.qnow.domain.model.QueueToken
import com.sabil.qnow.domain.model.TokenSource
import com.sabil.qnow.domain.model.TokenStatus

/** One day's numbers for the shop owner. */
data class DayStats(
    val dayKey: Long,
    val served: Int,
    val noShows: Int,
    val cancelled: Int,
    val walkIns: Int,
    val appBookings: Int,
    val earnings: Double,
    /** Part of [earnings] marked as paid by UPI (the rest is cash or not marked). */
    val upiEarnings: Double = 0.0,
    /** Average minutes from taking a token to being called; null when nobody was called. */
    val averageWaitMinutes: Int?,
    /** Hour of day (0–23) with the most tokens; null on an empty day. */
    val busiestHour: Int?,
    val byStaff: List<StaffStats>,
) {
    val total: Int get() = served + noShows + cancelled
}

data class StaffStats(val name: String, val served: Int, val earnings: Double)

object ShopStats {

    /** What one finished token earned: its saved price, or (older tokens) its service's price. */
    fun earned(t: QueueToken, business: Business): Double =
        t.price?.takeIf { it > 0 } ?: business.services.firstOrNull { it.id == t.serviceId }?.price ?: 0.0

    fun day(dayKey: Long, tokens: List<QueueToken>, business: Business): DayStats {
        val day = tokens.filter { it.dayKey == dayKey }
        val done = day.filter { it.status == TokenStatus.DONE }
        // Bookings are made days ahead, so "time from booking to chair" isn't a wait: leave them out.
        val waits = day.filter { !it.isBooking }.mapNotNull { t -> t.calledAtMillis?.let { ((it - t.createdAtMillis) / 60_000).toInt().coerceAtLeast(0) } }
        val offsetMs = business.utcOffsetMinutes * 60_000L
        val busiest = day.groupingBy { (((it.createdAtMillis + offsetMs) % 86_400_000L) / 3_600_000L).toInt() }
            .eachCount().maxByOrNull { it.value }?.key
        val byStaff = done.filter { it.staffName != null }
            .groupBy { it.staffName!! }
            .map { (name, list) -> StaffStats(name, list.size, list.sumOf { earned(it, business) }) }
            .sortedByDescending { it.served }
        return DayStats(
            dayKey = dayKey,
            served = done.size,
            noShows = day.count { it.status == TokenStatus.NO_SHOW },
            cancelled = day.count { it.status == TokenStatus.CANCELLED },
            walkIns = day.count { it.source == TokenSource.WALK_IN },
            appBookings = day.count { it.source == TokenSource.APP },
            earnings = done.sumOf { earned(it, business) },
            upiEarnings = done.filter { it.paidBy == com.sabil.qnow.domain.model.PaidBy.UPI }.sumOf { earned(it, business) },
            averageWaitMinutes = if (waits.isEmpty()) null else waits.average().toInt(),
            busiestHour = busiest,
            byStaff = byStaff,
        )
    }

    /**
     * Newest day first: today, then every day with at least one token since [fromDayKey].
     * Empty days are skipped so long ranges (a year, all time) stay short.
     */
    fun days(fromDayKey: Long, todayKey: Long, tokens: List<QueueToken>, business: Business): List<DayStats> {
        val byDay = tokens.filter { it.dayKey in fromDayKey..todayKey }.groupBy { it.dayKey }
        return (byDay.keys + todayKey).sortedDescending().map { day(it, byDay[it].orEmpty(), business) }
    }
}
