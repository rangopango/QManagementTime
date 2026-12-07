package com.sabil.qnow.data.demo

import com.sabil.qnow.domain.queue.DayKey
import com.sabil.qnow.domain.repository.TeamRepository
import com.sabil.qnow.domain.team.TeamMember
import com.sabil.qnow.domain.team.TeamPerson
import com.sabil.qnow.domain.team.TeamShop
import com.sabil.qnow.domain.team.TeamStats
import com.sabil.qnow.domain.team.TeamToken
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/** Made-up numbers so the phone control room can be tried in demo mode. */
@Singleton
class DemoTeamRepository @Inject constructor() : TeamRepository {
    private val day = 86_400_000L
    private val now get() = System.currentTimeMillis()

    override suspend fun loadShops() = listOf(
        TeamShop("d1", "Demo Barber", "BARBER", "OPEN", "Main Road", 4.6, 12, false, now - 60 * day, "Rafi", "+910000000001", TeamStats.IST),
        TeamShop("d2", "Demo Salon", "SALON", "ON_BREAK", "Park Road", 4.2, 5, false, now - 20 * day, "Mina", "+910000000002", TeamStats.IST),
        TeamShop("d3", "Demo Parlour", "PARLOUR", "CLOSED", "Club Road", null, 0, false, now - 3 * day, "Asha", "", TeamStats.IST),
    )

    override suspend fun loadTokens(shops: List<TeamShop>, days: Int): List<TeamToken> {
        val rnd = Random(7)
        val today = DayKey.of(now, TeamStats.IST)
        return shops.flatMap { s ->
            (0 until days).flatMap { back ->
                List(rnd.nextInt(0, 8)) {
                    val done = rnd.nextInt(10) < 7
                    TeamToken(
                        s.id, today - back, if (done) "DONE" else "WAITING", if (done) listOf(50.0, 80.0, 150.0).random(rnd) else 0.0,
                        if (rnd.nextInt(5) == 0) "BOOKING" else "WALK_IN", now - back * day - rnd.nextLong(0, 10 * 3_600_000L),
                        if (done) listOf("CASH", "UPI").random(rnd) else "",
                    )
                }
            }
        }
    }

    override suspend fun loadPeople() = List(14) { i ->
        TeamPerson("p$i", if (i < 3) "BUSINESS" else "CUSTOMER", "Demo person ${i + 1}", now - i * 2 * day, false)
    }

    override suspend fun loadTeam() = listOf(TeamMember("p0", "Demo owner", "owner@example.com", "CUSTOMER"))
}
