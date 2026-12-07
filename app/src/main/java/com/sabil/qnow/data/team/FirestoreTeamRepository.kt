package com.sabil.qnow.data.team

import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.sabil.qnow.domain.queue.DayKey
import com.sabil.qnow.domain.repository.TeamRepository
import com.sabil.qnow.domain.team.TeamMember
import com.sabil.qnow.domain.team.TeamPerson
import com.sabil.qnow.domain.team.TeamShop
import com.sabil.qnow.domain.team.TeamStats
import com.sabil.qnow.domain.team.TeamToken
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** Reads for the QNow team's phone control room. firestore.rules lets only `admins` read users/businessPrivate/admins. */
@Singleton
class FirestoreTeamRepository @Inject constructor(private val db: FirebaseFirestore) : TeamRepository {

    override suspend fun loadShops(): List<TeamShop> = coroutineScope {
        val pub = async { db.collection("businesses").get().await() }
        val priv = async { runCatching { db.collection("businessPrivate").get().await() }.getOrNull() }
        val private = priv.await()?.documents.orEmpty().associateBy { it.id }
        pub.await().documents.map { d ->
            val name = d.getString("name") ?: "?"
            val count = d.getLong("ratingCount")?.toInt() ?: 0
            val p = private[d.id]
            TeamShop(
                id = d.id, name = name, category = d.getString("category").orEmpty(),
                status = d.getString("status") ?: "CLOSED", address = d.getString("address").orEmpty(),
                rating = if (count > 0) (d.getDouble("ratingSum") ?: 0.0) / count else null, ratingCount = count,
                bot = d.getBoolean("bot") == true || TeamStats.isBotName(name),
                createdAtMillis = d.getTimestamp("createdAt")?.toDate()?.time,
                ownerName = p?.getString("ownerName").orEmpty(), phone = p?.getString("phone").orEmpty(),
                utcOffsetMinutes = d.getLong("utcOffsetMinutes")?.toInt() ?: TeamStats.IST,
            )
        }
    }

    override suspend fun loadTokens(shops: List<TeamShop>, days: Int): List<TeamToken> = coroutineScope {
        val now = System.currentTimeMillis()
        shops.map { s ->
            async {
                val from = DayKey.of(now, s.utcOffsetMinutes) - (days - 1)
                runCatching {
                    db.collection("businesses").document(s.id).collection("tokens")
                        .whereGreaterThanOrEqualTo("dayKey", from).get().await().documents
                }.getOrDefault(emptyList()).map { d ->
                    TeamToken(
                        shopId = s.id, dayKey = d.getLong("dayKey") ?: 0, status = d.getString("status").orEmpty(),
                        price = d.getDouble("price") ?: 0.0, source = d.getString("source").orEmpty(),
                        createdAtMillis = d.getTimestamp("createdAt")?.toDate()?.time, paidBy = d.getString("paidBy").orEmpty(),
                    )
                }
            }
        }.awaitAll().flatten()
    }

    override suspend fun loadPeople(): List<TeamPerson> =
        db.collection("users").get().await().documents.map { d ->
            TeamPerson(
                uid = d.id, role = d.getString("role") ?: "CUSTOMER", name = d.getString("displayName").orEmpty(),
                createdAtMillis = d.getTimestamp("createdAt")?.toDate()?.time, bot = d.getBoolean("bot") == true,
            )
        }

    override suspend fun loadTeam(): List<TeamMember> {
        val admins = db.collection("admins").get().await().documents
        if (admins.isEmpty()) return emptyList()
        // Names from their profiles (whereIn takes at most 30 ids at a time).
        val profiles = admins.map { it.id }.chunked(30).flatMap { ids ->
            runCatching { db.collection("users").whereIn(FieldPath.documentId(), ids).get().await().documents }.getOrDefault(emptyList())
        }.associateBy { it.id }
        return admins.map { a ->
            val p = profiles[a.id]
            TeamMember(a.id, p?.getString("displayName").orEmpty(), a.getString("email").orEmpty(), p?.getString("role").orEmpty())
        }
    }
}
