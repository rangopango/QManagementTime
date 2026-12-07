package com.sabil.qnow.ui.customer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sabil.qnow.domain.model.Promo
import com.sabil.qnow.domain.repository.SupportRepository
import com.sabil.qnow.domain.repository.SupportTicket
import com.sabil.qnow.ui.components.Pill
import com.sabil.qnow.ui.components.QCard
import com.sabil.qnow.ui.i18n.Text
import com.sabil.qnow.ui.theme.QNowTheme
import com.sabil.qnow.ui.theme.Space
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

@HiltViewModel
class HelpDeskViewModel @Inject constructor(private val support: SupportRepository) : ViewModel() {
    val tickets = support.observeAll().catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun reply(t: SupportTicket, text: String) = viewModelScope.launch { runCatching { support.reply(t.id, text, close = false) } }
    fun close(t: SupportTicket) = viewModelScope.launch { runCatching { support.reply(t.id, null, close = true) } }
}

/**
 * The QNow team's own place in the app (team accounts only): every shop offer (live straight
 * away; switch off anything wrong), customers' help requests (answer them here), and the ads and
 * sponsored shops for marketing.
 */
@Composable
fun TeamHubScreen(
    onBack: () -> Unit,
    ads: AdsViewModel = hiltViewModel(),
    help: HelpDeskViewModel = hiltViewModel(),
    control: TeamControlViewModel = hiltViewModel(),
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val promos by ads.promos.collectAsStateWithLifecycle()
    val shops by ads.shops.collectAsStateWithLifecycle()
    val tickets by help.tickets.collectAsStateWithLifecycle()
    val shopOffers = promos.filter { it.ownerId != null }.sortedByDescending { it.startsAtMillis ?: 0 }
    val open = tickets.count { it.status == "OPEN" }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxWidth().background(QNowTheme.extended.heroGradient).statusBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White) }
                Column {
                    Text("QNow Team", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Text("Run QNow from your phone", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                }
            }
            PrimaryScrollableTabRow(selectedTabIndex = tab, containerColor = Color.Transparent, contentColor = Color.White, edgePadding = Space.sm) {
                Tab(tab == 0, onClick = { tab = 0 }, text = { Text("📊 Overview") })
                Tab(tab == 1, onClick = { tab = 1 }, text = { Text("🏪 Shops") })
                Tab(tab == 2, onClick = { tab = 2 }, text = { Text("👥 Customers") })
                Tab(tab == 3, onClick = { tab = 3 }, text = { Text("🛡️ Team") })
                Tab(tab == 4, onClick = { tab = 4 }, text = { Text("🏷️ Offers · ${shopOffers.size}") })
                Tab(tab == 5, onClick = { tab = 5 }, text = {
                    BadgedBox(badge = { if (open > 0) Badge(containerColor = Color(0xFFE53935)) { Text("$open", color = Color.White) } }) {
                        Text("💬 Help")
                    }
                })
                Tab(tab == 6, onClick = { tab = 6 }, text = { Text("📢 Ads") })
            }
        }
        if (tab <= 2) TeamControlBar(control)
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> TeamOverviewTab(control)
                1 -> TeamShopsTab(control)
                2 -> TeamCustomersTab(control)
                3 -> TeamMembersTab(control)
                4 -> ShopOffersList(shopOffers, shopName = { id -> shops.firstOrNull { it.id == id }?.name }, onToggle = ads::setActive, onDelete = ads::delete)
                5 -> HelpList(tickets, onReply = help::reply, onClose = help::close)
                else -> AdsScreen(onBack = onBack, header = false, vm = ads)
            }
        }
    }
}

@Composable
private fun ShopOffersList(offers: List<Promo>, shopName: (String?) -> String?, onToggle: (Promo, Boolean) -> Unit, onDelete: (Promo) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(Space.screen), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        item {
            Text(
                "Shop offers go live straight away. Switch one off if it's rude, fake or misleading.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (offers.isEmpty()) item { Text("No shop offers yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(offers, key = { it.id }) { p ->
            val now = System.currentTimeMillis()
            val ended = p.endsAtMillis != null && p.endsAtMillis < now
            var confirm by remember { mutableStateOf(false) }
            QCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Space.lg)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("🏷️ ${p.title}", style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(shopName(p.targetBusinessId) ?: p.sponsor ?: "A shop", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        if (ended) Pill("Ended", MaterialTheme.colorScheme.onSurfaceVariant)
                        else Switch(checked = p.active, onCheckedChange = { onToggle(p, it) })
                    }
                    if (p.subtitle.isNotBlank()) Text(p.subtitle, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "${p.views} views · ${p.taps} taps" + (p.startsAtMillis?.let { " · started " + DateFormat.getDateInstance(DateFormat.SHORT).format(Date(it)) } ?: ""),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { confirm = true }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
            }
            if (confirm) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { confirm = false },
                    title = { Text("Delete \"${p.title}\"?") },
                    text = { Text("It disappears for customers and for the shop.") },
                    confirmButton = { TextButton(onClick = { confirm = false; onDelete(p) }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
                    dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
                )
            }
        }
    }
}

@Composable
private fun HelpList(tickets: List<SupportTicket>, onReply: (SupportTicket, String) -> Unit, onClose: (SupportTicket) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(Space.screen), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        if (tickets.isEmpty()) item { Text("No help requests yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(tickets, key = { it.id }) { t ->
            var answer by remember(t.id) { mutableStateOf("") }
            val (pill, colour) = when (t.status) {
                "OPEN" -> "New" to Color(0xFFE53935)
                "ANSWERED" -> "Answered" to Color(0xFF43A047)
                else -> "Closed" to MaterialTheme.colorScheme.onSurfaceVariant
            }
            QCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Space.lg)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t.category, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Pill(pill, colour)
                    }
                    Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(t.createdAtMillis)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(Space.xs))
                    Text(t.message, style = MaterialTheme.typography.bodyMedium)
                    if (t.appVersion.isNotBlank() || t.device.isNotBlank()) {
                        Text("App ${t.appVersion} · ${t.device}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    t.reply?.let {
                        Spacer(Modifier.height(Space.xs))
                        Text("You replied: $it", style = MaterialTheme.typography.bodySmall, color = Color(0xFF2E7D32))
                    }
                    if (t.status != "CLOSED") {
                        Spacer(Modifier.height(Space.sm))
                        OutlinedTextField(
                            answer, { answer = it.take(1000) }, label = { Text("Your reply (the customer sees it in Help)") },
                            modifier = Modifier.fillMaxWidth(),
                            trailingIcon = {
                                IconButton(onClick = { onReply(t, answer); answer = "" }, enabled = answer.isNotBlank()) {
                                    Icon(Icons.AutoMirrored.Rounded.Send, "Send reply")
                                }
                            },
                        )
                        Row { Spacer(Modifier.weight(1f)); TextButton(onClick = { onClose(t) }) { Text("✓ Mark solved") } }
                    }
                }
            }
        }
    }
}
