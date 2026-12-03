package com.sabil.qnow.ui.business

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EventSeat
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import com.sabil.qnow.ui.i18n.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabil.qnow.domain.model.BusinessStatus
import com.sabil.qnow.domain.model.QueueToken
import com.sabil.qnow.domain.model.Service
import com.sabil.qnow.domain.model.TokenSource
import com.sabil.qnow.domain.model.TokenStatus
import com.sabil.qnow.ui.components.EmptyState
import com.sabil.qnow.ui.components.LiveDot
import com.sabil.qnow.ui.components.Pill
import com.sabil.qnow.ui.components.PrimaryButton
import com.sabil.qnow.ui.components.QCard
import com.sabil.qnow.ui.components.SectionHeader
import com.sabil.qnow.ui.components.ShimmerList
import com.sabil.qnow.ui.components.formatMinutes
import com.sabil.qnow.ui.theme.Brand
import com.sabil.qnow.ui.theme.QNowTheme
import com.sabil.qnow.ui.theme.Space
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(onEdit: () -> Unit, onSignOut: () -> Unit, onDisplay: () -> Unit = {}, onPoster: () -> Unit = {}, vm: DashboardViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var walkIn by remember { mutableStateOf(false) }
    // Ticks every second for the grace countdown and time-in-chair labels.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1_000) } }
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.consumeMessage() } }

    val live = s.live
    val context = androidx.compose.ui.platform.LocalContext.current
    /** Ring an app customer from inside QNow; null for walk-ins (no app to ring). */
    fun callFor(t: QueueToken): (() -> Unit)? {
        val holder = s.holders[t.id] ?: return null
        val customerId = holder.customerId ?: return null
        val biz = live?.business ?: return null
        return {
            com.sabil.qnow.ui.call.CallActivity.callCustomer(context, biz.id, t.id, customerId, biz.name, holder.label.ifBlank { "Customer" }, t.number)
        }
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(contentPadding = PaddingValues(bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
            item { DashboardHeader(s, vm, onEdit, onSignOut, onDisplay, onPoster) }
            // Booking requests and coming bookings live in their own Bookings tab, so this page stays
            // just the work in front of the barber.
            if (s.loading || live == null) {
                item { ShimmerList(3, 120.dp, Modifier.padding(horizontal = Space.screen)) }
                return@LazyColumn
            }
            // On a break or closed: say so big and clear in the middle, so nobody misses it.
            if (live.business.status != BusinessStatus.OPEN) {
                item {
                    NotOpenPanel(live.business.status, onOpen = { vm.setStatus(BusinessStatus.OPEN) }, Modifier.padding(horizontal = Space.screen))
                }
                if (s.inChair.isEmpty() && s.waiting.isEmpty()) return@LazyColumn
                item { SectionHeader("Still in your queue", Modifier.padding(horizontal = Space.screen)) }
            } else {
                item {
                    Row(Modifier.padding(horizontal = Space.screen), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        StatTile("${s.waiting.size}", "waiting", Modifier.weight(1f))
                        StatTile(formatMinutes(live.summary.newcomerWaitMinutes), "wait for new", Modifier.weight(1f))
                    }
                }
                item { ChairsTile(live.business.activeChairs, vm::setActiveChairs, Modifier.padding(horizontal = Space.screen)) }
                // Encourage an offer (or show the current one). One tap opens the offer form with ideas.
                item { OfferNudge(Modifier.padding(horizontal = Space.screen)) }
            }
            item { SectionHeader("In the chair", Modifier.padding(horizontal = Space.screen)) }
            if (s.inChair.isEmpty()) {
                item {
                    QCard(Modifier.padding(horizontal = Space.screen).fillMaxWidth()) {
                        Text(
                            if (s.waiting.isEmpty()) "No one in the chair. New tokens will show up here live." else "Chairs are free. Call the next customer.",
                            modifier = Modifier.padding(Space.lg),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            items(s.inChair, key = { it.id }) { t ->
                ServingCard(
                    token = t,
                    label = s.holders[t.id]?.label,
                    now = now,
                    busy = t.id in s.busy,
                    nextLabel = s.callable.firstOrNull()?.label,
                    staff = live.business.staff,
                    onDone = { paid, who -> vm.doneAndNext(t, paid, who) },
                    onNoShow = { vm.noShow(t) },
                    onArrived = { vm.arrived(t) },
                    onSkip = { vm.noShowNow(t) },
                    onCallAgain = { vm.callAgain(t) },
                    onPhone = callFor(t),
                    modifier = Modifier.padding(horizontal = Space.screen).animateItem(),
                )
            }
            if (s.freeChairs > 0 && s.callable.isNotEmpty()) {
                item {
                    PrimaryButton(
                        "Call next · ${s.callable.first().label}",
                        onClick = vm::callNext,
                        icon = Icons.Rounded.PlayArrow,
                        loading = "call-next" in s.busy,
                        height = 64.dp,
                        containerColor = QNowTheme.extended.open,
                        contentColor = Color.White,
                        modifier = Modifier.padding(horizontal = Space.screen).fillMaxWidth(),
                    )
                }
            }
            // A chair is free and nobody is waiting: suggest a booked customer who can come earlier.
            val early = com.sabil.qnow.domain.queue.WaitEstimator.canComeEarly(live.tokens, now, live.business.utcOffsetMinutes)
            if (s.freeChairs > 0 && s.callable.isEmpty() && early.isNotEmpty()) {
                items(early, key = { "early-" + it.id }) { t ->
                    EarlySuggestion(
                        token = t, label = s.holders[t.id]?.label,
                        onPhone = callFor(t), onArrived = { vm.bookingArrived(t) },
                        modifier = Modifier.padding(horizontal = Space.screen).animateItem(),
                    )
                }
            }
            item { SectionHeader("Waiting · ${s.waiting.size}", Modifier.padding(horizontal = Space.screen)) }
            if (s.waiting.isEmpty()) {
                item {
                    EmptyState(
                        Icons.Rounded.EventSeat, "Queue is empty",
                        if (live.business.status == BusinessStatus.OPEN) "Customers who book will appear here instantly."
                        else "You're not open. Switch to Open so customers can book.",
                    )
                }
            }
            items(s.waiting, key = { it.id }) { t ->
                WaitingRow(
                    token = t,
                    label = s.holders[t.id]?.label,
                    waitMinutes = live.summary.estimates[t.id]?.waitMinutes,
                    phase = com.sabil.qnow.domain.queue.BookingSlots.phase(t, now, live.business.utcOffsetMinutes),
                    busy = t.id in s.busy,
                    onArrived = { vm.bookingArrived(t) },
                    onRemove = { vm.removeWaiting(t) },
                    onPhone = callFor(t),
                    modifier = Modifier.padding(horizontal = Space.screen).animateItem(),
                )
            }
        }

        if (live != null) {
            // ONE tap = the next token for someone standing in the shop (no typing). The small ✎
            // next to it opens the old form, for anyone who wants to add a name or a service.
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(Space.screen).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically,
            ) {
                PrimaryButton(
                    "➕ Walk-in token",
                    onClick = { vm.addWalkIn(live.business.services.firstOrNull(), "Walk-in") },
                    icon = Icons.Rounded.PersonAdd,
                    loading = "walk-in" in s.busy,
                    height = 64.dp,
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.weight(1f),
                )
                androidx.compose.material3.FilledTonalIconButton(onClick = { walkIn = true }, modifier = Modifier.size(64.dp)) {
                    Icon(Icons.Rounded.Edit, "Walk-in with name and service")
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
    }

    if (walkIn && live != null) {
        WalkInSheet(
            services = live.business.services,
            staff = live.business.staff,
            onDismiss = { walkIn = false },
            onAdd = { service, label, staff -> vm.addWalkIn(service, label, staff); walkIn = false },
        )
    }
}

@Composable
private fun DashboardHeader(s: DashboardState, vm: DashboardViewModel, onEdit: () -> Unit, onSignOut: () -> Unit, onDisplay: () -> Unit, onPoster: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val voiceOn by vm.voiceOn.collectAsStateWithLifecycle()
    // Break / Closed stop all new customers, so ask once before switching.
    var confirm by remember { mutableStateOf<BusinessStatus?>(null) }
    val biz = s.live?.business
    confirm?.let { target ->
        val onBreak = target == BusinessStatus.ON_BREAK
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirm = null },
            icon = { Icon(if (onBreak) Icons.Rounded.Coffee else Icons.Rounded.DoNotDisturbOn, null) },
            title = { Text(if (onBreak) "Take a break?" else "Close the shop?") },
            text = { Text("New customers will NOT be able to book until you open again.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { vm.setStatus(target); confirm = null }) {
                    Text(if (onBreak) "Yes, take a break" else "Yes, close")
                }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { confirm = null }) { Text("No, stay open") } },
        )
    }
    Box(Modifier.fillMaxWidth().background(QNowTheme.extended.heroGradient)) {
        Column(Modifier.statusBarsPadding().padding(start = Space.screen, end = Space.sm, top = Space.sm, bottom = Space.xl)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LiveDot(Brand.Coral)
                        Spacer(Modifier.width(6.dp))
                        Text("LIVE QUEUE", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
                    }
                    Text(biz?.name ?: "Your business", style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Menu", tint = Color.White) }
                    DropdownMenu(menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (voiceOn) "Voice calling: ON" else "Voice calling: OFF") },
                            leadingIcon = { Icon(if (voiceOn) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff, null) },
                            onClick = { vm.setVoice(!voiceOn); menu = false },
                        )
                        DropdownMenuItem(text = { Text("TV / wall screen") }, leadingIcon = { Icon(Icons.Rounded.Tv, null) }, onClick = { menu = false; onDisplay() })
                        DropdownMenuItem(text = { Text("QR poster for your door") }, leadingIcon = { Icon(Icons.Rounded.QrCode2, null) }, onClick = { menu = false; onPoster() })
                        DropdownMenuItem(text = { Text("Edit profile, services & hours") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { menu = false; onEdit() })
                        DropdownMenuItem(text = { Text("Sign out") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Logout, null) }, onClick = { menu = false; onSignOut() })
                    }
                }
            }
            Spacer(Modifier.height(Space.lg))
            if (biz != null) {
                val options = listOf(
                    Triple(BusinessStatus.OPEN, "Open", Icons.Rounded.Storefront),
                    Triple(BusinessStatus.ON_BREAK, "Break", Icons.Rounded.Coffee),
                    Triple(BusinessStatus.CLOSED, "Closed", Icons.Rounded.DoNotDisturbOn),
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(end = Space.md)) {
                    options.forEachIndexed { i, (status, label, icon) ->
                        val selected = biz.status == status
                        SegmentedButton(
                            selected = selected,
                            onClick = {
                                if (status == biz.status) Unit
                                // Break switches at once (the big notice shows it); only Closed asks first.
                                else if (status != BusinessStatus.CLOSED) vm.setStatus(status)
                                else confirm = status
                            },
                            shape = SegmentedButtonDefaults.itemShape(i, options.size),
                            icon = { Icon(icon, null, Modifier.size(18.dp)) },
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = Color.White,
                                activeContentColor = MaterialTheme.colorScheme.primary,
                                inactiveContainerColor = Color.White.copy(alpha = 0.12f),
                                inactiveContentColor = Color.White,
                                activeBorderColor = Color.White,
                                inactiveBorderColor = Color.White.copy(alpha = 0.3f),
                            ),
                        ) { Text(label) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    QCard(modifier) {
        Column(Modifier.padding(Space.md)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Chairs working right now, with big − and + buttons. + adds a new chair when all are in use. */
@Composable
private fun ChairsTile(active: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    QCard(modifier.fillMaxWidth()) {
        Row(Modifier.padding(Space.md), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.EventSeat, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text("$active", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                Text(if (active == 1) "chair working" else "chairs working", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RoundStepButton("−", enabled = active > 1, label = "Remove a chair") { onChange(active - 1) }
            Spacer(Modifier.width(Space.md))
            RoundStepButton("+", enabled = active < MAX_CHAIRS, label = "Add a chair") { onChange(active + 1) }
        }
    }
}

const val MAX_CHAIRS = 50

@Composable
private fun RoundStepButton(symbol: String, enabled: Boolean, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(56.dp).clip(CircleShape)
            .background(if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = enabled, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, style = MaterialTheme.typography.headlineMedium, color = if (enabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Big, impossible-to-miss notice when the shop is on a break or closed, with one big Open button. */
@Composable
private fun NotOpenPanel(status: BusinessStatus, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val onBreak = status == BusinessStatus.ON_BREAK
    val color = if (onBreak) QNowTheme.extended.onBreak else MaterialTheme.colorScheme.error
    QCard(modifier.fillMaxWidth(), color = color.copy(alpha = 0.14f)) {
        Column(Modifier.padding(horizontal = Space.lg, vertical = Space.xl), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(96.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                Icon(if (onBreak) Icons.Rounded.Coffee else Icons.Rounded.DoNotDisturbOn, null, Modifier.size(56.dp), tint = Color.White)
            }
            Spacer(Modifier.height(Space.lg))
            Text(
                if (onBreak) "You are on a break" else "You are closed",
                style = MaterialTheme.typography.headlineLarge, color = color,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(Space.sm))
            Text(
                if (onBreak) "Customers can still book. They see that you're on a break, and they wait in line below."
                else "Customers can't book a token now. Nobody new will come until you open.",
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(Space.xl))
            PrimaryButton(
                "Open my shop", onClick = onOpen, icon = Icons.Rounded.Storefront, height = 72.dp,
                containerColor = QNowTheme.extended.open, contentColor = Color.White, modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}


/** One barber's big green "done" button: his initial in a circle and his name. One tap = done by him. */
@Composable
private fun BarberDoneButton(st: com.sabil.qnow.domain.model.Staff, wanted: Boolean, busy: Boolean, onClick: () -> Unit) {
    val green = Color(0xFF43A047)
    androidx.compose.material3.Surface(
        onClick = onClick, enabled = !busy,
        shape = MaterialTheme.shapes.medium,
        color = green, contentColor = Color.White,
        border = if (wanted) androidx.compose.foundation.BorderStroke(3.dp, Color(0xFF1B5E20)) else null,
        modifier = Modifier.height(72.dp),
    ) {
        Row(Modifier.padding(horizontal = Space.md), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                Text(st.name.take(1).uppercase(), style = MaterialTheme.typography.headlineSmall, color = Color.White)
            }
            Spacer(Modifier.width(Space.sm))
            Column {
                Text("✓ ${st.name}", style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1)
                if (wanted) Text("asked for", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServingCard(
    token: QueueToken,
    label: String?,
    now: Long,
    busy: Boolean,
    nextLabel: String?,
    staff: List<com.sabil.qnow.domain.model.Staff>,
    onDone: (com.sabil.qnow.domain.model.PaidBy, com.sabil.qnow.domain.model.Staff?) -> Unit,
    onNoShow: () -> Unit,
    onArrived: () -> Unit,
    onSkip: () -> Unit,
    onCallAgain: () -> Unit,
    onPhone: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val grace = token.status == TokenStatus.GRACE
    val container by animateColorAsState(
        if (grace) QNowTheme.extended.onBreak.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerLow, label = "card",
    )
    QCard(modifier.fillMaxWidth(), color = container) {
        Column(Modifier.padding(Space.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(token.label, style = if (token.isBooking) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(Space.md))
                Column(Modifier.weight(1f)) {
                    Text(label ?: "Customer", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(token.serviceName, "~${token.durationMinutes} min", token.staffName?.let { "wants $it" }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onCallAgain) { Icon(Icons.AutoMirrored.Rounded.VolumeUp, "Call ${token.label} again", tint = MaterialTheme.colorScheme.primary) }
                if (onPhone != null) IconButton(onClick = onPhone) { Icon(Icons.Rounded.Call, "Phone this customer", tint = QNowTheme.extended.open) }
                if (grace) {
                    val left = (((token.graceEndsAtMillis ?: now) - now) / 1000).coerceAtLeast(0)
                    Pill("%d:%02d left".format(left / 60, left % 60), QNowTheme.extended.onBreak, live = true)
                } else {
                    val mins = token.calledAtMillis?.let { ((now - it) / 60_000).toInt() } ?: 0
                    Pill("$mins min in chair", QNowTheme.extended.open)
                }
            }
            Spacer(Modifier.height(Space.lg))
            if (grace) {
                Text("Called — waiting for them to arrive. They'll be skipped when time runs out.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(Space.md))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    PrimaryButton("Arrived", onClick = onArrived, icon = Icons.Rounded.HowToReg, enabled = !busy, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = onSkip, enabled = !busy, modifier = Modifier.weight(1f).height(56.dp), shape = MaterialTheme.shapes.medium) {
                        Icon(Icons.Rounded.SkipNext, null)
                        Spacer(Modifier.width(Space.xs))
                        Text("Skip now")
                    }
                }
            } else {
                // How they paid, picked before Done. Cash is the default, so busy staff can just tap Done.
                var paid by remember(token.id) { mutableStateOf(com.sabil.qnow.domain.model.PaidBy.CASH) }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                    Text("Paid by", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    com.sabil.qnow.domain.model.PaidBy.entries.forEach { p ->
                        FilterChip(
                            paid == p, onClick = { paid = p },
                            label = { Text(if (p == com.sabil.qnow.domain.model.PaidBy.CASH) "💵 Cash" else "📱 UPI", style = MaterialTheme.typography.titleSmall) },
                            shape = CircleShape,
                        )
                    }
                }
                Spacer(Modifier.height(Space.sm))
                if (staff.size >= 2) {
                    // Two or more barbers: ONE tap on your own face = done, and it counts for you.
                    Text("✓ Done: tap who cut", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(Space.xs))
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm),
                    ) {
                        // The barber the customer asked for comes first.
                        staff.sortedByDescending { it.id == token.staffId }.forEach { st ->
                            BarberDoneButton(st, wanted = st.id == token.staffId, busy = busy) { onDone(paid, st) }
                        }
                        OutlinedButton(onClick = onNoShow, enabled = !busy, modifier = Modifier.height(72.dp), shape = MaterialTheme.shapes.medium) {
                            Icon(Icons.Rounded.PersonOff, "No-show")
                        }
                    }
                } else Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    PrimaryButton(
                        if (nextLabel != null) "Done · Next $nextLabel" else "Mark done",
                        onClick = { onDone(paid, staff.singleOrNull()) },
                        icon = Icons.Rounded.Check,
                        loading = busy,
                        height = 64.dp,
                        modifier = Modifier.weight(1.6f),
                    )
                    OutlinedButton(onClick = onNoShow, enabled = !busy, modifier = Modifier.weight(1f).height(64.dp), shape = MaterialTheme.shapes.medium) {
                        Icon(Icons.Rounded.PersonOff, null)
                        Spacer(Modifier.width(Space.xs))
                        Text("No-show")
                    }
                }
            }
        }
    }
}

@Composable
internal fun UpcomingBookingRow(token: QueueToken, label: String?, busy: Boolean, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    var confirm by remember { mutableStateOf(false) }
    val d = java.time.LocalDate.ofEpochDay(token.dayKey)
    QCard(modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = Space.md, top = Space.sm, bottom = Space.sm, end = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            // Calendar block: month and day, readable at a glance.
            Column(
                Modifier.size(56.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.primary),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
                Text("${d.dayOfMonth}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimary)
            }
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text("${com.sabil.qnow.domain.model.clockTime(token.bookedFor ?: 0)} · ${label ?: "Customer"}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(token.serviceName, "~${token.durationMinutes} min", token.staffName?.let { "wants $it" }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { confirm = true }, enabled = !busy) { Icon(Icons.Rounded.PersonOff, "Cancel this booking", tint = MaterialTheme.colorScheme.error) }
        }
    }
    if (confirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Cancel this booking?") },
            text = { Text("The customer will see it as cancelled.") },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { confirm = false; onCancel() }) { Text("Cancel booking") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { confirm = false }) { Text("Keep") } },
        )
    }
}

@Composable
private fun WaitingRow(
    token: QueueToken,
    label: String?,
    waitMinutes: Int?,
    phase: com.sabil.qnow.domain.queue.BookingSlots.Phase?,
    busy: Boolean,
    onArrived: () -> Unit,
    onRemove: () -> Unit,
    onPhone: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    val late = phase == com.sabil.qnow.domain.queue.BookingSlots.Phase.LATE
    val orange = Color(0xFFEF6C00)
    val green = Color(0xFF43A047)
    QCard(modifier.fillMaxWidth(), color = if (late) orange.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceContainerLow) {
      Column {
        Row(Modifier.padding(start = Space.lg, top = Space.sm, bottom = Space.sm, end = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            if (token.isBooking) {
                // Booked: a calendar badge and the time, so it's clear without reading.
                Column(Modifier.width(84.dp), horizontalAlignment = Alignment.Start) {
                    com.sabil.qnow.ui.components.CalendarTile(token.dayKey, width = 34.dp)
                    Text(com.sabil.qnow.domain.model.clockTime(token.bookedFor!!), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                }
            } else {
                Text("#${token.number}", style = MaterialTheme.typography.headlineMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, modifier = Modifier.width(84.dp))
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label ?: "Customer", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (token.source == TokenSource.WALK_IN) {
                        Spacer(Modifier.width(Space.sm))
                        Pill("Walk-in", MaterialTheme.colorScheme.secondary)
                    }
                    if (token.isBooking) {
                        Spacer(Modifier.width(Space.sm))
                        // Where the booking stands, by colour: blue booked, green due / here, orange late.
                        when (phase) {
                            com.sabil.qnow.domain.queue.BookingSlots.Phase.DUE -> Pill("Due now", green, live = true)
                            com.sabil.qnow.domain.queue.BookingSlots.Phase.HERE -> Pill("Here ✓", green)
                            com.sabil.qnow.domain.queue.BookingSlots.Phase.LATE -> Pill("Late", orange)
                            else -> when {
                            token.arrivedAtMillis != null -> Pill("Here early ✓", green)
                            token.earlyFromMillis != null -> Pill("🙋 Can come now", green)
                            else -> Pill("Booked", MaterialTheme.colorScheme.primary)
                        }
                        }
                    }
                }
                Text(
                    if (late) "Not here yet. The line goes on; when they come, tap Arrived and they go next."
                    else listOfNotNull(token.serviceName, token.staffName?.let { "wants $it" }, waitMinutes?.let { "in ~${formatMinutes(it)}" }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = if (late) orange else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onPhone != null) IconButton(onClick = onPhone) { Icon(Icons.Rounded.Call, "Phone this customer", tint = QNowTheme.extended.open) }
            // Everything visible, no hidden menu: ✋ arrived (bookings) and a red ✗ to take them off the line.
            if (token.isBooking && token.arrivedAtMillis == null && !late) {
                IconButton(onClick = onArrived) { Icon(Icons.Rounded.HowToReg, "Arrived", tint = green) }
            }
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.Close, "Remove ${token.label}", tint = Color(0xFFE53935)) }
            if (menu) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { menu = false },
                    icon = { Icon(Icons.Rounded.PersonOff, null, tint = Color(0xFFE53935)) },
                    title = { Text("${token.label} ✗ ?") },
                    confirmButton = {
                        androidx.compose.material3.Button(
                            onClick = { menu = false; onRemove() },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935)),
                        ) { Text("✗ Remove") }
                    },
                    dismissButton = { androidx.compose.material3.TextButton(onClick = { menu = false }) { Text("Keep") } },
                )
            }
        }
        // A late booking: one big tap when they walk in, and they go next.
        if (late) {
            PrimaryButton(
                "✋ Arrived", onClick = onArrived, icon = Icons.Rounded.HowToReg, loading = busy,
                containerColor = orange, contentColor = Color.White,
                modifier = Modifier.padding(start = Space.md, end = Space.md, bottom = Space.md).fillMaxWidth(),
            )
        }
      }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun WalkInSheet(
    services: List<Service>,
    staff: List<com.sabil.qnow.domain.model.Staff>,
    onDismiss: () -> Unit,
    onAdd: (Service?, String, com.sabil.qnow.domain.model.Staff?) -> Unit,
) {
    var label by remember { mutableStateOf("") }
    var service by remember { mutableStateOf(services.firstOrNull()) }
    var worker by remember { mutableStateOf<com.sabil.qnow.domain.model.Staff?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = Space.screen).padding(bottom = Space.xl).navigationBarsPadding()) {
            Text("Add a walk-in", style = MaterialTheme.typography.headlineSmall)
            Text("Gives a token to someone without the app.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Space.lg))
            OutlinedTextField(
                value = label,
                onValueChange = { label = it.take(40) },
                label = { Text("Name or note (optional)") },
                supportingText = { Text("Only you see this.") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            )
            if (services.isNotEmpty()) {
                Spacer(Modifier.height(Space.md))
                Text("Service", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(Space.sm))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    services.forEach { sv ->
                        FilterChip(service?.id == sv.id, onClick = { service = sv }, label = { Text("${sv.name} · ${sv.durationMinutes}m") }, shape = CircleShape)
                    }
                }
            }
            if (staff.isNotEmpty()) {
                Spacer(Modifier.height(Space.md))
                Text("Barber", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(Space.sm))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    FilterChip(worker == null, onClick = { worker = null }, label = { Text("Anyone") }, shape = CircleShape)
                    staff.forEach { st -> FilterChip(worker?.id == st.id, onClick = { worker = st }, label = { Text(st.name) }, shape = CircleShape) }
                }
            }
            Spacer(Modifier.height(Space.xl))
            PrimaryButton("Issue token", onClick = { onAdd(service, label, worker) }, icon = Icons.Rounded.PersonAdd, modifier = Modifier.fillMaxWidth())
        }
    }
}
