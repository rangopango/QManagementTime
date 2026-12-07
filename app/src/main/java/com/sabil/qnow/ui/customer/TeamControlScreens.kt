package com.sabil.qnow.ui.customer

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sabil.qnow.domain.repository.TeamRepository
import com.sabil.qnow.domain.team.ShopRow
import com.sabil.qnow.domain.team.TeamMember
import com.sabil.qnow.domain.team.TeamOverview
import com.sabil.qnow.domain.team.TeamPerson
import com.sabil.qnow.domain.team.TeamShop
import com.sabil.qnow.domain.team.TeamStats
import com.sabil.qnow.domain.team.TeamToken
import com.sabil.qnow.ui.components.Pill
import com.sabil.qnow.ui.components.QCard
import com.sabil.qnow.ui.i18n.Text
import com.sabil.qnow.ui.theme.Space
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject

private val Green = Color(0xFF16A34A)
private val Amber = Color(0xFFD97706)
private val Red = Color(0xFFDC2626)
private val Blue = Color(0xFF2563EB)
private val Pink = Color(0xFFDB2777)
private val Grey = Color(0xFF9CA3AF)
private val CategoryEmoji = mapOf("BARBER" to "💈", "SALON" to "💇", "PARLOUR" to "🌸", "HENNA" to "🌿", "NAILS" to "💅", "BRIDAL" to "👰", "ARTISAN" to "🎨")

/**
 * The QNow team's control room on the phone: the same numbers as the laptop's QNow Control.
 * Reads once and keeps the data until 🔄 is pressed (Spark plan: 50k free reads a day).
 */
@HiltViewModel
class TeamControlViewModel @Inject constructor(private val repo: TeamRepository) : ViewModel() {
    data class Loaded(
        val shops: List<TeamShop> = emptyList(),
        val tokens: List<TeamToken> = emptyList(),
        val people: List<TeamPerson> = emptyList(),
        val team: List<TeamMember> = emptyList(),
        val tokenDays: Int = 0,
        val problem: String? = null,
    )

    val days = MutableStateFlow(30)
    val bots = MutableStateFlow(false)
    val loading = MutableStateFlow(false)
    val data = MutableStateFlow<Loaded?>(null)

    val overview: StateFlow<TeamOverview?> = combine(data, days, bots) { d, n, b ->
        d?.let { TeamStats.overview(it.shops, it.tokens, it.people, n, b) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val shopRows: StateFlow<List<ShopRow>> = combine(data, days, bots) { d, n, b ->
        d?.let { TeamStats.shopRows(it.shops, it.tokens, n, b) }.orEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init { load() }

    /** A shorter period reuses what's loaded; a longer one loads more. */
    fun setDays(n: Int) {
        days.value = n
        if (n > (data.value?.tokenDays ?: 0)) load()
    }

    fun toggleBots() { bots.value = !bots.value }

    fun refresh() = load()

    private fun load() = viewModelScope.launch {
        if (loading.value) return@launch
        loading.value = true
        val n = maxOf(days.value, 30)
        data.value = coroutineScope {
            val shops = runCatching { repo.loadShops() }
            val people = async { runCatching { repo.loadPeople() } }
            val team = async { runCatching { repo.loadTeam() } }
            val tokens = shops.getOrNull()?.let { runCatching { repo.loadTokens(it, n) } }
            val problem = listOf(shops, people.await(), team.await(), tokens).firstNotNullOfOrNull { it?.exceptionOrNull() }
            Loaded(
                shops = shops.getOrDefault(emptyList()), tokens = tokens?.getOrNull().orEmpty(),
                people = people.await().getOrDefault(emptyList()), team = team.await().getOrDefault(emptyList()),
                tokenDays = n, problem = problem?.message,
            )
        }
        loading.value = false
    }
}

// ---------- shared bits ----------

private val inr: NumberFormat = NumberFormat.getIntegerInstance(Locale("en", "IN"))
private fun money(v: Double) = "₹" + inr.format(Math.round(v))
private fun num(v: Int) = inr.format(v)
private val ist: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
private fun dateOf(millis: Long?) = millis?.let { SimpleDateFormat("d MMM yyyy", Locale.getDefault()).apply { timeZone = ist }.format(Date(it)) } ?: "—"
private fun dayLabel(day: Long) = SimpleDateFormat("d MMM", Locale.getDefault()).apply { timeZone = ist }
    .format(Date(day * 86_400_000L - TeamStats.IST * 60_000L))

/** Period chips, bots on/off and refresh. */
@Composable
fun TeamControlBar(vm: TeamControlViewModel) {
    val days by vm.days.collectAsStateWithLifecycle()
    val bots by vm.bots.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.screen, vertical = Space.sm),
        horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(1 to "📅 Today", 7 to "7 days", 30 to "30 days", 90 to "90 days").forEach { (n, label) ->
            FilterChip(selected = days == n, onClick = { vm.setDays(n) }, label = { Text(label) })
        }
        FilterChip(selected = bots, onClick = vm::toggleBots, label = { Text(if (bots) "🤖 Bots shown" else "🤖 Bots hidden") })
        if (loading) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
        else FilterChip(selected = false, onClick = vm::refresh, label = { Text("🔄 Refresh") })
    }
}

@Composable
private fun Problem(text: String?) {
    if (text == null) return
    QCard(Modifier.fillMaxWidth(), color = Amber.copy(alpha = 0.12f)) {
        Text("⚠️ Some data couldn't load: $text", Modifier.padding(Space.lg), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Loading() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

@Composable
private fun Tile(icon: String, value: String, label: String, color: Color, modifier: Modifier = Modifier) {
    QCard(modifier) {
        Row(Modifier.padding(Space.md), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp, 44.dp).clip(CircleShape).background(color))
            Column(Modifier.padding(start = Space.md)) {
                Text("$icon $value", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
        }
    }
}

@Composable
private fun Tiles(tiles: List<@Composable (Modifier) -> Unit>) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        tiles.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                pair.forEach { it(Modifier.weight(1f)) }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

/** A plain bar chart with the biggest value and the first/last labels. */
@Composable
private fun Bars(title: String, values: List<Double>, labels: List<String>, color: Color, fmt: (Double) -> String) {
    val max = values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    QCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.lg)) {
            Row {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text("top ${fmt(max)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Canvas(Modifier.fillMaxWidth().height(110.dp).padding(top = Space.sm)) {
                val w = size.width / values.size.coerceAtLeast(1)
                values.forEachIndexed { i, v ->
                    val h = (v / max * size.height).toFloat()
                    if (h > 0f) drawRoundRect(
                        color, topLeft = Offset(i * w + w * 0.12f, size.height - h),
                        size = Size(w * 0.76f, h), cornerRadius = CornerRadius(4f, 4f),
                    )
                }
            }
            if (labels.isNotEmpty()) Row {
                Text(labels.first(), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(labels.last(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---------- tabs ----------

@Composable
fun TeamOverviewTab(vm: TeamControlViewModel) {
    val o by vm.overview.collectAsStateWithLifecycle()
    val d by vm.data.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    val ov = o ?: return Loading()
    val per = if (days == 1) "today" else "$days days"
    val labels = ov.series.map { dayLabel(it.day) }
    LazyColumn(contentPadding = PaddingValues(Space.screen), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        item { Problem(d?.problem) }
        item {
            Tiles(listOf<@Composable (Modifier) -> Unit>(
                { m -> Tile("🏪", num(ov.shops), "Shops", MaterialTheme.colorScheme.primary, m) },
                { m -> Tile("🟢", num(ov.open), "Open now · ${ov.onBreak} on break", Green, m) },
                { m -> Tile("👥", num(ov.customers), "Customers", Blue, m) },
                { m -> Tile("🎫", num(ov.today.tokens), "Tokens today", Pink, m) },
                { m -> Tile("✅", num(ov.today.served), "Served today", Green, m) },
                { m -> Tile("💰", money(ov.today.takings), "Shop takings today", Amber, m) },
                { m -> Tile("💰", money(ov.week.takings), "Takings 7 days", Amber, m) },
                { m -> Tile("💰", money(ov.period.takings), "Takings $per", Amber, m) },
                { m -> Tile("🆕", num(ov.period.signups), "New customers $per", Blue, m) },
                { m -> Tile("🗓️", num(ov.bookings), "Bookings $per", MaterialTheme.colorScheme.primary, m) },
                { m -> Tile("🚫", num(ov.noShows), "No-shows $per", Red, m) },
                { m -> Tile("🏦", "—", "QNow income (not charging yet)", Grey, m) },
            ))
        }
        if (days > 1) {
            item { Bars("🎫 Tokens per day", ov.series.map { it.tokens.toDouble() }, labels, Pink) { num(it.toInt()) } }
            item { Bars("💰 Shop takings per day", ov.series.map { it.takings }, labels, Amber, ::money) }
            item { Bars("🆕 New customers per day", ov.series.map { it.signups.toDouble() }, labels, Blue) { num(it.toInt()) } }
        }
        item { Bars("⏰ Busiest hours", ov.hours.map { it.toDouble() }, listOf("12 am", "11 pm"), MaterialTheme.colorScheme.primary) { num(it.toInt()) } }
        item {
            QCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text("🏆 Top shops ($per)", style = MaterialTheme.typography.titleSmall)
                    if (ov.topShops.isEmpty()) Text("No finished visits yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ov.topShops.forEachIndexed { i, r ->
                        Row {
                            Text("${i + 1}. ${CategoryEmoji[r.shop.category] ?: "🏬"} ${r.shop.name}", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("✅ ${r.served}  ${money(r.takings)}", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        item {
            QCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text("💳 How customers paid", style = MaterialTheme.typography.titleSmall)
                    if (ov.paidBy.isEmpty()) Text("No paid visits yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ov.paidBy.forEach { (k, v) ->
                        Row {
                            Text(when (k) { "CASH" -> "💵 Cash"; "UPI" -> "📱 UPI"; else -> "❔ Not said" }, Modifier.weight(1f))
                            Text(money(v), fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Text("🏬 Shops by type", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Space.sm))
                    ov.byCategory.entries.sortedByDescending { it.value }.forEach { (k, v) ->
                        Row { Text("${CategoryEmoji[k] ?: "🏬"} $k", Modifier.weight(1f)); Text("$v") }
                    }
                }
            }
        }
    }
}

@Composable
fun TeamShopsTab(vm: TeamControlViewModel) {
    val rows by vm.shopRows.collectAsStateWithLifecycle()
    val d by vm.data.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    if (d == null) return Loading()
    val context = LocalContext.current
    val per = if (days == 1) "today" else "$days days"
    LazyColumn(contentPadding = PaddingValues(Space.screen), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        item { Problem(d?.problem) }
        item { Text("🏪 ${rows.size} shops · numbers for $per", style = MaterialTheme.typography.titleSmall) }
        items(rows, key = { it.shop.id }) { r ->
            val s = r.shop
            val (color, word) = when (s.status) { "OPEN" -> Green to "Open"; "ON_BREAK" -> Amber to "Break"; else -> Grey to "Closed" }
            QCard(
                Modifier.fillMaxWidth(),
                onClick = if (s.phone.isNotBlank()) ({ context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${s.phone}"))) }) else null,
            ) {
                Column(Modifier.padding(Space.lg)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${CategoryEmoji[s.category] ?: "🏬"} ${s.name}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Pill(word, color)
                    }
                    if (s.bot) Text("🤖 Bot shop", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "🎫 ${r.tokens}   ✅ ${r.served}   💰 ${money(r.takings)}   " + (s.rating?.let { "⭐ %.1f (%d)".format(it, s.ratingCount) } ?: "⭐ —"),
                        style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                    )
                    val owner = listOf(s.ownerName, s.phone.takeIf { it.isNotBlank() }?.let { "📞 $it" }).filterNot { it.isNullOrBlank() }.joinToString("  ")
                    if (owner.isNotBlank()) Text(owner, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    Text("Joined ${dateOf(s.createdAtMillis)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun TeamCustomersTab(vm: TeamControlViewModel) {
    val d by vm.data.collectAsStateWithLifecycle()
    val bots by vm.bots.collectAsStateWithLifecycle()
    val loaded = d ?: return Loading()
    val week = System.currentTimeMillis() - 7 * 86_400_000L
    val people = loaded.people.filter { it.role != "BUSINESS" && (bots || !it.bot) }.sortedByDescending { it.createdAtMillis ?: 0 }
    LazyColumn(contentPadding = PaddingValues(Space.screen), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        item { Problem(loaded.problem) }
        item {
            Tiles(listOf<@Composable (Modifier) -> Unit>(
                { m -> Tile("👥", num(people.size), "Customers", Blue, m) },
                { m -> Tile("🆕", num(people.count { (it.createdAtMillis ?: 0) > week }), "Joined this week", Green, m) },
                { m -> Tile("🏪", num(loaded.people.count { it.role == "BUSINESS" }), "Shop accounts", Amber, m) },
            ))
        }
        item { Text("Emails are shown only in QNow Control on the laptop.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(people, key = { it.uid }) { p ->
            QCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (p.bot) "🤖" else "👤", style = MaterialTheme.typography.titleLarge)
                    Column(Modifier.weight(1f).padding(start = Space.md)) {
                        Text(p.name.ifBlank { "No name" }, style = MaterialTheme.typography.titleMedium)
                        Text("Joined ${dateOf(p.createdAtMillis)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if ((p.createdAtMillis ?: 0) > week) Pill("New", Green)
                }
            }
        }
    }
}

@Composable
fun TeamMembersTab(vm: TeamControlViewModel) {
    val d by vm.data.collectAsStateWithLifecycle()
    val loaded = d ?: return Loading()
    LazyColumn(contentPadding = PaddingValues(Space.screen), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        item { Problem(loaded.problem) }
        item { Text("🛡️ These accounts see QNow Team. Add or remove people in QNow Control on the laptop.", style = MaterialTheme.typography.bodyMedium) }
        if (loaded.team.isEmpty()) item { Text("Nobody listed yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(loaded.team, key = { it.uid }) { m ->
            QCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (m.role == "BUSINESS") "🏪" else "👤", style = MaterialTheme.typography.titleLarge)
                    Column(Modifier.weight(1f).padding(start = Space.md)) {
                        Text(m.name.ifBlank { m.email.ifBlank { "Team member" } }, style = MaterialTheme.typography.titleMedium)
                        if (m.email.isNotBlank() && m.name.isNotBlank()) Text(m.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Pill("Team", Green)
                }
            }
        }
    }
}
