package com.sabil.qnow.domain.team

import com.sabil.qnow.domain.queue.DayKey

/** What the QNow team's control room reads. Only team accounts can load these (firestore.rules). */
data class TeamShop(
    val id: String,
    val name: String,
    val category: String,
    val status: String,
    val address: String,
    val rating: Double?,
    val ratingCount: Int,
    val bot: Boolean,
    val createdAtMillis: Long?,
    val ownerName: String,
    val phone: String,
    val utcOffsetMinutes: Int,
)

data class TeamToken(
    val shopId: String,
    val dayKey: Long,
    val status: String,
    val price: Double,
    val source: String,
    val createdAtMillis: Long?,
    val paidBy: String,
)

data class TeamPerson(val uid: String, val role: String, val name: String, val createdAtMillis: Long?, val bot: Boolean)

data class TeamMember(val uid: String, val name: String, val email: String, val role: String)

data class DayRow(val day: Long, val tokens: Int, val served: Int, val takings: Double, val signups: Int)

data class Totals(val tokens: Int = 0, val served: Int = 0, val takings: Double = 0.0, val signups: Int = 0)

data class ShopRow(val shop: TeamShop, val tokens: Int, val served: Int, val takings: Double)

data class TeamOverview(
    val days: Int,
    val today: Totals,
    val week: Totals,
    val period: Totals,
    val series: List<DayRow>,
    val hours: List<Int>,
    val topShops: List<ShopRow>,
    val paidBy: Map<String, Double>,
    val byCategory: Map<String, Int>,
    val noShows: Int,
    val bookings: Int,
    val shops: Int,
    val open: Int,
    val onBreak: Int,
    val customers: Int,
)

/** The same numbers as the laptop's QNow Control (tools/control), worked out on the phone. */
object TeamStats {
    const val IST = 330

    /** Tokens that really entered a queue (a request still waiting or a declined one doesn't count). */
    fun issued(t: TeamToken) = t.status != "REQUESTED" && t.status != "DECLINED"

    fun isBotName(name: String) = name.startsWith("[Bot]")

    fun overview(
        shopsAll: List<TeamShop>,
        tokensAll: List<TeamToken>,
        people: List<TeamPerson>,
        days: Int,
        withBots: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
    ): TeamOverview {
        val shops = shopsAll.filter { withBots || !it.bot }
        val ids = shops.map { it.id }.toSet()
        val today = DayKey.of(nowMillis, IST)
        val first = today - days + 1
        val tokens = tokensAll.filter { it.shopId in ids && it.dayKey in first..today }

        val tok = IntArray(days); val served = IntArray(days); val takings = DoubleArray(days); val signups = IntArray(days)
        val hours = IntArray(24)
        val perShop = HashMap<String, Pair<Int, Double>>()
        val paidBy = LinkedHashMap<String, Double>()
        var noShows = 0
        var bookings = 0
        for (t in tokens) {
            val i = (t.dayKey - first).toInt()
            if (issued(t)) {
                tok[i]++
                t.createdAtMillis?.let { hours[hourOf(it)]++ }
                if (t.source == "BOOKING") bookings++
            }
            if (t.status == "NO_SHOW") noShows++
            if (t.status == "DONE") {
                served[i]++
                takings[i] += t.price
                val (n, m) = perShop[t.shopId] ?: (0 to 0.0)
                perShop[t.shopId] = (n + 1) to (m + t.price)
                val k = t.paidBy.ifBlank { "NOT_SAID" }
                paidBy[k] = (paidBy[k] ?: 0.0) + t.price
            }
        }
        val customers = people.filter { it.role != "BUSINESS" && (withBots || !it.bot) }
        for (p in customers) {
            val at = p.createdAtMillis ?: continue
            val i = (DayKey.of(at, IST) - first).toInt()
            if (i in 0 until days) signups[i]++
        }
        val series = (0 until days).map { DayRow(first + it, tok[it], served[it], takings[it], signups[it]) }
        fun total(n: Int) = series.takeLast(n).fold(Totals()) { a, r ->
            Totals(a.tokens + r.tokens, a.served + r.served, a.takings + r.takings, a.signups + r.signups)
        }
        val byId = shops.associateBy { it.id }
        val top = perShop.mapNotNull { (id, v) -> byId[id]?.let { ShopRow(it, 0, v.first, v.second) } }
            .sortedWith(compareByDescending<ShopRow> { it.takings }.thenByDescending { it.served }).take(10)

        return TeamOverview(
            days = days, today = total(1), week = total(minOf(7, days)), period = total(days), series = series,
            hours = hours.toList(), topShops = top, paidBy = paidBy,
            byCategory = shops.groupingBy { it.category }.eachCount(),
            noShows = noShows, bookings = bookings, shops = shops.size,
            open = shops.count { it.status == "OPEN" }, onBreak = shops.count { it.status == "ON_BREAK" },
            customers = customers.size,
        )
    }

    /** Every shop with its numbers for the period, best earners first. */
    fun shopRows(shopsAll: List<TeamShop>, tokensAll: List<TeamToken>, days: Int, withBots: Boolean, nowMillis: Long = System.currentTimeMillis()): List<ShopRow> {
        val first = DayKey.of(nowMillis, IST) - days + 1
        val byShop = tokensAll.filter { it.dayKey >= first }.groupBy { it.shopId }
        return shopsAll.filter { withBots || !it.bot }.map { s ->
            val ts = byShop[s.id].orEmpty()
            val done = ts.filter { it.status == "DONE" }
            ShopRow(s, ts.count(::issued), done.size, done.sumOf { it.price })
        }.sortedWith(compareByDescending<ShopRow> { it.takings }.thenByDescending { it.tokens })
    }

    private fun hourOf(millis: Long) = (Math.floorMod(millis + IST * 60_000L, 86_400_000L) / 3_600_000L).toInt()
}
