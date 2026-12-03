package com.sabil.qnow.ui.business

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Surface
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabil.qnow.domain.model.AdAudience
import com.sabil.qnow.domain.model.Promo
import com.sabil.qnow.domain.queue.DayStats
import com.sabil.qnow.ui.components.EmptyState
import com.sabil.qnow.ui.components.Pill
import com.sabil.qnow.ui.components.PrimaryButton
import com.sabil.qnow.ui.components.QCard
import com.sabil.qnow.ui.components.SectionHeader
import com.sabil.qnow.ui.components.ShimmerList
import com.sabil.qnow.ui.components.formatPrice
import com.sabil.qnow.ui.i18n.Text
import com.sabil.qnow.ui.theme.QNowTheme
import com.sabil.qnow.ui.theme.Space
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Coloured header used by the seller's Summary, Offers and Staff tabs. */
@Composable
internal fun SellerHeader(title: String, subtitle: String) {
    Box(Modifier.fillMaxWidth().background(QNowTheme.extended.heroGradient)) {
        Column(Modifier.statusBarsPadding().padding(start = Space.screen, end = Space.screen, top = Space.lg, bottom = Space.xl)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
        }
    }
}

@Composable
private fun NumberTile(value: String, label: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    QCard(modifier) {
        Column(Modifier.padding(Space.md)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun dayLabel(dayKey: Long, todayKey: Long): String = when (dayKey) {
    todayKey -> "Today"
    todayKey - 1 -> "Yesterday"
    else -> LocalDate.ofEpochDay(dayKey).format(DateTimeFormatter.ofPattern("EEE, d MMM"))
}

private fun hourLabel(h: Int): String {
    val from = if (h % 12 == 0) 12 else h % 12
    val to = if ((h + 1) % 12 == 0) 12 else (h + 1) % 12
    return "$from–$to ${if (h + 1 < 12 || h + 1 == 24) "AM" else "PM"}"
}

// ---------------------------------------------------------------- Summary & earnings

/** One barber: a big initial, ✂️ how many, 💵 how much (today), and the longer range under it. */
@Composable
private fun BarberStatCard(name: String, served: Int, money: String, rangeLine: String?, modifier: Modifier = Modifier) {
    QCard(modifier.fillMaxWidth()) {
        Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(QNowTheme.extended.open), contentAlignment = Alignment.Center) {
                Text(name.take(1).uppercase(), style = MaterialTheme.typography.headlineSmall, color = Color.White)
            }
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                if (rangeLine != null) Text(rangeLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("✂️ $served", style = MaterialTheme.typography.titleLarge)
                Text("💵 $money", style = MaterialTheme.typography.titleMedium, color = QNowTheme.extended.open)
            }
        }
    }
}

/**
 * The rush graph: one bar per hour of the day, height = how many customers came then, colour from
 * green (quiet) to red (rush). Big hour numbers under it. No reading needed.
 */
@Composable
private fun RushGraph(byHour: List<Int>, rangeLabel: String, modifier: Modifier = Modifier) {
    val first = byHour.indexOfFirst { it > 0 }.takeIf { it >= 0 } ?: 9
    val last = byHour.indexOfLast { it > 0 }.takeIf { it >= 0 } ?: 21
    val from = minOf(first, 9).coerceAtLeast(0)
    val to = maxOf(last, 20).coerceAtMost(23)
    val max = byHour.maxOrNull()?.coerceAtLeast(1) ?: 1
    QCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.lg)) {
            Text("🕒 Busy hours · $rangeLabel", style = MaterialTheme.typography.titleMedium)
            Text("Tall red = rush · short green = quiet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Space.md))
            Row(Modifier.fillMaxWidth().height(140.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (h in from..to) {
                    val v = byHour[h]
                    val f = v.toFloat() / max
                    val colour = androidx.compose.ui.graphics.lerp(Color(0xFF43A047), Color(0xFFE53935), f)
                    Box(
                        Modifier.weight(1f).fillMaxHeight(f.coerceAtLeast(0.03f))
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)).background(colour),
                    )
                }
            }
            Spacer(Modifier.height(Space.xs))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (h in from..to) {
                    Text(
                        if (h % 3 == 0) "${if (h % 12 == 0) 12 else h % 12}" else "",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f),
                    )
                }
            }
            val busiest = byHour.withIndex().maxByOrNull { it.value }?.takeIf { it.value > 0 }
            if (busiest != null) {
                Spacer(Modifier.height(Space.sm))
                Text("🔥 Busiest: ${hourLabel(busiest.index)}", style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
fun SummaryScreen(vm: SummaryViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val currency = s.business?.currencyCode ?: "INR"
    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentPadding = PaddingValues(bottom = Space.xl), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        item { SellerHeader("Summary", "How your shop is doing") }
        val today = s.today
        if (s.loading || today == null) {
            item { ShimmerList(3, 100.dp, Modifier.padding(horizontal = Space.screen)) }
            return@LazyColumn
        }
        item { SectionHeader("Today", Modifier.padding(horizontal = Space.screen)) }
        item {
            Column(Modifier.padding(horizontal = Space.screen), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    NumberTile(formatPrice(today.earnings, currency), "earned today", Modifier.weight(1f), QNowTheme.extended.open)
                    NumberTile("${today.served}", "customers served", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    NumberTile("${today.noShows}", "no-shows", Modifier.weight(1f), MaterialTheme.colorScheme.error)
                    NumberTile(today.averageWaitMinutes?.let { "$it min" } ?: "–", "average wait", Modifier.weight(1f))
                    NumberTile(today.busiestHour?.let(::hourLabel) ?: "–", "busiest time", Modifier.weight(1f))
                }
                Text(
                    "💵 Cash ${formatPrice(today.earnings - today.upiEarnings, currency)}  ·  📱 UPI ${formatPrice(today.upiEarnings, currency)}",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    "${today.appBookings} booked in the app · ${today.walkIns} walk-ins · ${today.cancelled} cancelled",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // Each barber's own day: his face, how many he cut, the money he made. Readable without words.
        if (today.byStaff.isNotEmpty()) {
            item { SectionHeader("✂️ Each barber · today", Modifier.padding(horizontal = Space.screen)) }
            items(today.byStaff, key = { "staff-" + it.name }) { st ->
                val range = s.staffRange.firstOrNull { it.name == st.name }
                BarberStatCard(st.name, st.served, formatPrice(st.earnings, currency), range?.let { "${s.range.label}: ✂️ ${it.served} · 💵 ${formatPrice(it.earnings, currency)}" }, Modifier.padding(horizontal = Space.screen))
            }
        }
        // When the shop is busy, hour by hour: tall red bars = rush, short green bars = quiet.
        item { RushGraph(s.byHour, s.range.label, Modifier.padding(horizontal = Space.screen)) }
        item {
            Column(Modifier.padding(horizontal = Space.screen)) {
                SectionHeader("History")
                Spacer(Modifier.height(Space.sm))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    StatsRange.entries.forEach { r ->
                        FilterChip(s.range == r, onClick = { vm.setRange(r) }, label = { Text(r.label) }, shape = CircleShape)
                    }
                }
                Spacer(Modifier.height(Space.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    NumberTile(formatPrice(s.rangeEarnings, currency), "total earned", Modifier.weight(1f), QNowTheme.extended.open)
                    NumberTile("${s.rangeServed}", "served", Modifier.weight(1f))
                    NumberTile("${s.rangeNoShows}", "no-shows", Modifier.weight(1f), MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(Space.xs))
                val upi = s.days.sumOf { it.upiEarnings }
                Text(
                    "💵 Cash ${formatPrice(s.rangeEarnings - upi, currency)}  ·  📱 UPI ${formatPrice(upi, currency)}",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(s.days, key = { "day-" + it.dayKey }) { d -> DayRow(d, today.dayKey, currency, Modifier.padding(horizontal = Space.screen)) }
    }
}

@Composable
private fun DayRow(d: DayStats, todayKey: Long, currency: String, modifier: Modifier = Modifier) {
    QCard(modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = Space.lg, vertical = Space.md), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(dayLabel(d.dayKey, todayKey), style = MaterialTheme.typography.titleSmall)
                Text(
                    if (d.total == 0) "No customers" else "${d.served} served · ${d.noShows} no-shows",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(formatPrice(d.earnings, currency), style = MaterialTheme.typography.titleMedium, color = if (d.earnings > 0) QNowTheme.extended.open else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------- Staff

/** Shows a JPEG kept as bytes (shop and barber photos). */
@Composable
fun PhotoThumb(bytes: ByteArray?, modifier: Modifier = Modifier) {
    val bitmap = remember(bytes) { bytes?.let { runCatching { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull() } }
    Box(modifier.clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (bitmap != null) {
            androidx.compose.foundation.Image(bitmap, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        }
    }
}

@Composable
fun StaffScreen(header: Boolean = true, vm: StaffViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val photos by vm.photos.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var name by remember { mutableStateOf("") }
    var confirmRemove by remember { mutableStateOf<com.sabil.qnow.domain.model.Staff?>(null) }
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.consumeMessage() } }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(contentPadding = PaddingValues(bottom = Space.xl), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            if (header) item { SellerHeader("Staff", "Your barbers. Customers can pick who they want.") }
            else item { Spacer(Modifier.height(Space.sm)) }
            item {
                Row(Modifier.padding(horizontal = Space.screen), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it.take(40) },
                        label = { Text("Name") }, singleLine = true, shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(Space.sm))
                    PrimaryButton("Add", onClick = { vm.add(name); name = "" }, icon = Icons.Rounded.PersonAdd, enabled = name.isNotBlank() && !s.saving)
                }
            }
            if (!s.loading && s.staff.isEmpty()) {
                item { EmptyState(Icons.Rounded.Group, "No staff added", "Add your barbers by name. Customers will then be able to choose one when they book.") }
            }
            items(s.staff, key = { it.id }) { st ->
                val picker = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
                ) { uri -> if (uri != null) vm.addPhoto(st.id, uri) }
                QCard(Modifier.padding(horizontal = Space.screen).fillMaxWidth()) {
                    Column(Modifier.padding(start = Space.lg, end = Space.xs, top = Space.xs, bottom = Space.md)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(st.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            IconButton(onClick = { confirmRemove = st }) { Icon(Icons.Rounded.Delete, "Remove ${st.name}") }
                        }
                        Text("📷 Show ${st.name}'s work in the Gallery tab: tag each photo with their name.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        // Older photos added here before the Gallery existed: still shown, and removable.
                        if (st.photoIds.isNotEmpty()) Spacer(Modifier.height(Space.sm))
                        if (st.photoIds.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                            st.photoIds.forEach { pid ->
                                Box {
                                    PhotoThumb(photos[pid]?.bytes, Modifier.size(84.dp))
                                    Box(
                                        Modifier.align(Alignment.TopEnd).padding(2.dp).size(26.dp).clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.55f))
                                            .clickable(onClickLabel = "Remove photo") { vm.removePhoto(st.id, pid) },
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(Icons.Rounded.Close, null, Modifier.size(16.dp), tint = Color.White) }
                                }
                            }
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = Space.lg))
    }

    confirmRemove?.let { st ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = { Text("Remove ${st.name}?") },
            text = { Text("Customers won't be able to pick them any more. Today's tokens stay as they are.") },
            confirmButton = { TextButton(onClick = { vm.remove(st.id); confirmRemove = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmRemove = null }) { Text("Cancel") } },
        )
    }
}

// ---------------------------------------------------------------- Offers

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OffersScreen(vm: OffersViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<Promo?>(null) }
    var creating by remember { mutableStateOf(false) }
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.consumeMessage() } }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(contentPadding = PaddingValues(bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            item { SellerHeader("Offers & rewards", "Bring customers in, and keep them coming back") }
            item { LoyaltySettings(s.loyaltyEvery, s.loyaltyReward, vm::saveLoyalty, Modifier.padding(horizontal = Space.screen)) }
            item { UpiSettings(s.upiId, vm::saveUpi, Modifier.padding(horizontal = Space.screen)) }
            item { SectionHeader("Home screen offers", Modifier.padding(horizontal = Space.screen)) }
            item {
                Text(
                    "Your offer appears as a banner for customers. Tapping it opens your shop. QNow checks each offer before it goes live.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Space.screen),
                )
            }
            if (!s.loading && s.offers.isEmpty()) {
                item { EmptyState(Icons.Rounded.Campaign, "No offers yet", "For example: “20% off haircuts this week”.") }
            }
            items(s.offers, key = { it.id }) { p ->
                OfferCard(p, onEdit = { editing = p }, onPause = { vm.pause(p.id) }, onDelete = { vm.delete(p.id) }, modifier = Modifier.padding(horizontal = Space.screen))
            }
        }
        PrimaryButton(
            "New offer", onClick = { creating = true }, icon = Icons.Rounded.Add, height = 60.dp,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(Space.screen).fillMaxWidth(),
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
    }

    if (creating || editing != null) {
        OfferSheet(
            existing = editing, saving = s.saving,
            onDismiss = { creating = false; editing = null },
            onSave = { title, sub, audience, days -> vm.save(editing?.id, title, sub, audience, days) { creating = false; editing = null } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LoyaltySettings(every: Int, reward: String, onSave: (Int, String) -> Unit, modifier: Modifier = Modifier) {
    var pickEvery by remember(every) { mutableStateOf(every) }
    var text by remember(reward) { mutableStateOf(reward) }
    QCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CardGiftcard, null, tint = QNowTheme.extended.open)
                Spacer(Modifier.width(Space.sm))
                Text("Loyalty card", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (every > 0) Pill("On", QNowTheme.extended.open)
            }
            Text(
                "Customers get a stamp for every visit. After enough stamps they get your reward.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Space.md))
            Text("Reward after", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(Space.xs))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                FilterChip(pickEvery == 0, onClick = { pickEvery = 0 }, label = { Text("Off") }, shape = CircleShape)
                listOf(5, 6, 8, 10).forEach { n -> FilterChip(pickEvery == n, onClick = { pickEvery = n }, label = { Text("$n visits") }, shape = CircleShape) }
            }
            if (pickEvery > 0) {
                Spacer(Modifier.height(Space.sm))
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(60) },
                    label = { Text("Reward") }, placeholder = { Text("Free haircut") },
                    singleLine = true, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(Space.md))
            PrimaryButton(
                "Save loyalty card", onClick = { onSave(pickEvery, text.ifBlank { "Free haircut" }) },
                enabled = pickEvery != every || text != reward, modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun UpiSettings(upiId: String?, onSave: (String) -> Unit, modifier: Modifier = Modifier) {
    var text by remember(upiId) { mutableStateOf(upiId.orEmpty()) }
    QCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CurrencyRupee, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(Space.sm))
                Text("UPI payments", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (upiId != null) Pill("On", QNowTheme.extended.open)
            }
            Text(
                "Customers can pay you from GPay, PhonePe or Paytm with one tap. Money goes straight to your bank. QNow takes nothing.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Space.sm))
            OutlinedTextField(
                value = text, onValueChange = { text = it.take(60).trim() },
                label = { Text("Your UPI ID") }, placeholder = { Text("yourname@okaxis") },
                singleLine = true, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(Space.md))
            PrimaryButton("Save UPI ID", onClick = { onSave(text) }, enabled = text != upiId.orEmpty(), modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun OfferCard(p: Promo, onEdit: () -> Unit, onPause: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val now = System.currentTimeMillis()
    val ended = p.endsAtMillis != null && p.endsAtMillis < now
    var confirmDelete by remember { mutableStateOf(false) }
    QCard(modifier.fillMaxWidth(), onClick = onEdit) {
        Column(Modifier.padding(Space.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                when {
                    ended -> Pill("Ended", MaterialTheme.colorScheme.onSurfaceVariant)
                    p.active -> Pill("Live", QNowTheme.extended.open, live = true)
                    else -> Pill("Waiting for QNow", QNowTheme.extended.onBreak)
                }
            }
            if (p.subtitle.isNotBlank()) Text(p.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Space.sm))
            val left = p.endsAtMillis?.let { ((it - now) / 86_400_000L).coerceAtLeast(0) }
            Text(
                listOfNotNull(
                    "${p.views} views · ${p.taps} taps",
                    p.audience.takeIf { it != AdAudience.ALL }?.let { "for ${it.label.lowercase()}" },
                    if (!ended && left != null) "$left days left" else null,
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (p.active && !ended) TextButton(onClick = onPause) { Icon(Icons.Rounded.Pause, null); Spacer(Modifier.width(Space.xs)); Text("Pause") }
                TextButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.Delete, null); Spacer(Modifier.width(Space.xs)); Text("Delete") }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this offer?") },
            text = { Text("It stops showing to customers straight away.") },
            confirmButton = { TextButton(onClick = { onDelete(); confirmDelete = false }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/**
 * On the barber's Queue page: a nudge to run an offer (customers see it on the home screen and on
 * the shop's page; no notifications are sent). Shows the current offer when there is one.
 */
@Composable
fun OfferNudge(modifier: Modifier = Modifier, vm: OffersViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val current = s.offers.firstOrNull { it.endsAtMillis == null || it.endsAtMillis > now }
    Surface(
        onClick = { creating = true },
        shape = MaterialTheme.shapes.large,
        color = Color(0xFFFFF3E0),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFFB74D)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
            Text("🏷️", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                if (current == null) {
                    Text("Bring in more customers", style = MaterialTheme.typography.titleMedium, color = Color(0xFF5D4037))
                    Text("Give an offer, like \"20% off haircuts\". Customers see it in QNow.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF5D4037))
                } else {
                    Text("Your offer: ${current.title}", style = MaterialTheme.typography.titleMedium, color = Color(0xFF5D4037), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (current.active) "Live: customers can see it · ${current.views} views" else "Waiting for QNow to check it",
                        style = MaterialTheme.typography.bodySmall, color = Color(0xFF5D4037),
                    )
                }
            }
            Spacer(Modifier.width(Space.sm))
            Pill(if (current == null) "+ Offer" else "+ New", QNowTheme.extended.open)
        }
    }
    if (creating) {
        OfferSheet(
            existing = null, saving = s.saving,
            onDismiss = { creating = false },
            onSave = { title, sub, audience, days -> vm.save(null, title, sub, audience, days) { creating = false } },
        )
    }
}

/** Ready-made offer ideas: one tap fills the title. Any offer the shop likes is fine. */
private val OFFER_IDEAS = listOf(
    "20% off haircuts", "Free beard trim with any haircut", "₹50 off for students",
    "Kids haircut ₹99 on Sundays", "Happy hours 2–5 PM: 15% off", "Bring a friend: both get 10% off",
    "Free head massage today", "Facial + cleanup combo ₹499",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun OfferSheet(existing: Promo?, saving: Boolean, onDismiss: () -> Unit, onSave: (String, String, AdAudience, Int) -> Unit) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var subtitle by remember { mutableStateOf(existing?.subtitle.orEmpty()) }
    var audience by remember { mutableStateOf(existing?.audience ?: AdAudience.ALL) }
    var days by remember { mutableStateOf(7) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = Space.screen).padding(bottom = Space.xl).navigationBarsPadding()) {
            Text(if (existing == null) "New offer" else "Edit offer", style = MaterialTheme.typography.headlineSmall)
            if (existing != null) {
                Text("Saving sends it to QNow to check again.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(Space.md))
            // Clues: tap an idea to start from it, then change it however you like.
            // One tap on an idea sends it (for the days picked below, 7 by default). Or write your own.
            Text("💡 Tap one to send it", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(Space.xs))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                OFFER_IDEAS.forEach { idea ->
                    Surface(
                        onClick = { if (!saving) onSave(idea, "", AdAudience.ALL, days) },
                        shape = MaterialTheme.shapes.medium, color = Color(0xFFFFF3E0),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFFB74D)),
                    ) {
                        Text("🏷️ $idea", style = MaterialTheme.typography.titleSmall, color = Color(0xFF5D4037), modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
                    }
                }
            }
            Spacer(Modifier.height(Space.sm))
            Text("✍️ Or write your own:", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(Space.md))
            OutlinedTextField(
                value = title, onValueChange = { title = it.take(60) },
                label = { Text("Your offer") }, placeholder = { Text("20% off haircuts") },
                singleLine = true, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(Space.sm))
            OutlinedTextField(
                value = subtitle, onValueChange = { subtitle = it.take(120) },
                label = { Text("Details (optional)") }, placeholder = { Text("Mon–Thu, before 5 PM") },
                shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(Space.md))
            Text("Show to", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(Space.xs))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                AdAudience.entries.forEach { a -> FilterChip(audience == a, onClick = { audience = a }, label = { Text(a.label) }, shape = CircleShape) }
            }
            Spacer(Modifier.height(Space.md))
            Text("Run for", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(Space.xs))
            // Quick picks, or any number of days with − / + (1 to 30, the longest an offer may run).
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                listOf(1, 3, 7, 14, 30).forEach { d ->
                    FilterChip(days == d, onClick = { days = d }, label = { Text(if (d == 1) "1 day" else "$d days") }, shape = CircleShape)
                }
            }
            Spacer(Modifier.height(Space.xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.FilledTonalIconButton(onClick = { days = (days - 1).coerceAtLeast(1) }, enabled = days > 1) {
                    Icon(Icons.Rounded.Remove, "One day less")
                }
                Text(
                    if (days == 1) "1 day" else "$days days",
                    style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = Space.lg),
                )
                androidx.compose.material3.FilledTonalIconButton(onClick = { days = (days + 1).coerceAtMost(30) }, enabled = days < 30) {
                    Icon(Icons.Rounded.Add, "One day more")
                }
            }
            Spacer(Modifier.height(Space.xl))
            PrimaryButton(
                "Send for checking", onClick = { onSave(title, subtitle, audience, days) },
                icon = Icons.AutoMirrored.Rounded.Send, loading = saving, enabled = title.isNotBlank(), modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
