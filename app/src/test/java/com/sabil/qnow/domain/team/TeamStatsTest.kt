package com.sabil.qnow.domain.team

import com.sabil.qnow.domain.queue.DayKey
import org.junit.Assert.assertEquals
import org.junit.Test

class TeamStatsTest {
    // 8 Dec 2026, 12:00 IST
    private val now = 1796713200000L
    private val today = DayKey.of(now, TeamStats.IST)

    private fun shop(id: String, bot: Boolean = false, status: String = "OPEN") =
        TeamShop(id, if (bot) "[Bot] $id" else id, "BARBER", status, "", null, 0, bot, null, "", "", 330)

    private fun token(shop: String, day: Long, status: String, price: Double = 0.0, source: String = "WALK_IN") =
        TeamToken(shop, day, status, price, source, now, if (status == "DONE") "CASH" else "")

    private val shops = listOf(shop("real"), shop("bot", bot = true, status = "CLOSED"))
    private val tokens = listOf(
        token("real", today, "DONE", 100.0),
        token("real", today, "WAITING"),
        token("real", today, "REQUESTED", source = "BOOKING"),
        token("real", today - 3, "DONE", 50.0, source = "BOOKING"),
        token("real", today - 40, "DONE", 999.0),          // outside 30 days
        token("bot", today, "DONE", 500.0),
    )
    private val people = listOf(
        TeamPerson("a", "CUSTOMER", "A", now, false),
        TeamPerson("b", "BUSINESS", "B", now, false),
        TeamPerson("c", "CUSTOMER", "C", now - 10 * 86_400_000L, true),
    )

    @Test fun botsHiddenByDefault() {
        val o = TeamStats.overview(shops, tokens, people, 30, withBots = false, nowMillis = now)
        assertEquals(1, o.shops)
        assertEquals(1, o.open)
        assertEquals(1, o.customers)
        assertEquals(Totals(tokens = 2, served = 1, takings = 100.0, signups = 1), o.today)
        assertEquals(Totals(tokens = 3, served = 2, takings = 150.0, signups = 1), o.period)
        assertEquals(1, o.bookings) // the request doesn't count until approved
        assertEquals(30, o.series.size)
        assertEquals(today, o.series.last().day)
        assertEquals(150.0, o.paidBy["CASH"]!!, 0.0)
    }

    @Test fun botsShownWhenAsked() {
        val o = TeamStats.overview(shops, tokens, people, 30, withBots = true, nowMillis = now)
        assertEquals(2, o.shops)
        assertEquals(2, o.customers)
        assertEquals(600.0, o.today.takings, 0.0)
        assertEquals("bot", o.topShops.first().shop.id)
    }

    @Test fun shopRowsSortedByTakings() {
        val rows = TeamStats.shopRows(shops, tokens, 7, withBots = true, nowMillis = now)
        assertEquals(listOf("bot", "real"), rows.map { it.shop.id })
        assertEquals(3, rows[1].tokens)
        assertEquals(150.0, rows[1].takings, 0.0)
    }
}
