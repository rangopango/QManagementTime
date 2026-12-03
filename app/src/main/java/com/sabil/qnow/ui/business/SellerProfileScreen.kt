package com.sabil.qnow.ui.business

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sabil.qnow.BuildConfig
import com.sabil.qnow.data.local.AppLanguage
import com.sabil.qnow.data.local.AppSettings
import com.sabil.qnow.data.local.ThemeMode
import com.sabil.qnow.domain.model.Business
import com.sabil.qnow.domain.model.BusinessPrivate
import com.sabil.qnow.domain.repository.AuthRepository
import com.sabil.qnow.domain.repository.BusinessRepository
import com.sabil.qnow.ui.components.StatusPill
import com.sabil.qnow.ui.customer.ConfirmDialog
import com.sabil.qnow.ui.customer.SectionTitle
import com.sabil.qnow.ui.customer.SettingRow
import com.sabil.qnow.ui.customer.SettingsGroup
import com.sabil.qnow.ui.customer.ThemeDialog
import com.sabil.qnow.ui.customer.openNotificationSettings
import com.sabil.qnow.ui.i18n.Text
import com.sabil.qnow.ui.theme.QNowTheme
import com.sabil.qnow.ui.theme.Space
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SellerProfileViewModel @Inject constructor(
    private val businesses: BusinessRepository,
    private val auth: AuthRepository,
    private val settings: AppSettings,
) : ViewModel() {
    val savingBooking = MutableStateFlow(false)
    val bookingError = MutableStateFlow<String?>(null)

    /** Book-ahead rules for the shop. */
    fun saveBooking(on: Boolean, days: Int, seats: Int?, autoAccept: Boolean, done: () -> Unit) = viewModelScope.launch {
        savingBooking.value = true
        runCatching { businesses.saveBookingSettings(on, days, seats, autoAccept) }
            .onSuccess { bookingError.value = null; done() }
            .onFailure { bookingError.value = "Couldn't save. Check your connection and try again." }
        savingBooking.value = false
    }
    val business = businesses.observeMyBusiness().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val owner = MutableStateFlow<BusinessPrivate?>(null)
    val account = auth.account()
    val voice = settings.voiceCalls.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val theme = settings.theme.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.SYSTEM)
    val language = settings.language.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppLanguage.EN)

    init { viewModelScope.launch { owner.value = runCatching { businesses.myPrivateDetails() }.getOrNull() } }

    fun setVoice(on: Boolean) = viewModelScope.launch { settings.setVoiceCalls(on) }
    fun setTheme(mode: ThemeMode) = viewModelScope.launch { settings.setTheme(mode) }
    fun setLanguage(lang: AppLanguage) = viewModelScope.launch { settings.setLanguage(lang) }
    fun signOut() = viewModelScope.launch { auth.signOut() }
}

private enum class SellerDialog { THEME, LANGUAGE, SIGN_OUT, BOOKING }

/** "2 weeks", "1 month", "1 year" for the book-ahead window. */
fun aheadLabel(days: Int): String = when {
    days >= 365 -> "1 year"
    days >= 180 -> "6 months"
    days >= 60 -> "${days / 30} months"
    days >= 30 -> "1 month"
    days % 7 == 0 -> "${days / 7} weeks"
    else -> "$days days"
}

/** The seller's own page: shop details, tools (poster, TV screen, voice), settings and sign out. */
@Composable
fun SellerProfileScreen(
    onEdit: () -> Unit,
    onPoster: () -> Unit,
    onDisplay: () -> Unit,
    onOffers: () -> Unit = {},
    vm: SellerProfileViewModel = hiltViewModel(),
) {
    val biz by vm.business.collectAsStateWithLifecycle()
    val owner by vm.owner.collectAsStateWithLifecycle()
    val voice by vm.voice.collectAsStateWithLifecycle()
    val theme by vm.theme.collectAsStateWithLifecycle()
    val language by vm.language.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var dialog by remember { mutableStateOf<SellerDialog?>(null) }

    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentPadding = PaddingValues(bottom = Space.xxl)) {
        item { ShopHeader(biz) }

        item { SectionTitle("My shop") }
        item {
            SettingsGroup {
                SettingRow(Icons.Rounded.Edit, "Edit shop details", "Name, address, services & prices, hours, chairs, photos", onClick = onEdit)
                SettingRow(Icons.Rounded.Person, "Owner", owner?.ownerName?.ifBlank { null } ?: vm.account?.name ?: "-", showArrow = false)
                SettingRow(Icons.Rounded.Call, "Phone", owner?.phone?.ifBlank { null } ?: "-", showArrow = false)
                biz?.let { b ->
                    if (b.ratingCount > 0) SettingRow(Icons.Rounded.Star, "Rating", "%.1f ★ from %d reviews".format(b.rating, b.ratingCount), showArrow = false)
                }
            }
        }

        // Booking ahead: on/off, how far ahead, and how many chairs take bookings.
        biz?.let { b ->
            item { SectionTitle("Booking ahead") }
            item {
                SettingsGroup {
                    val seats = com.sabil.qnow.domain.queue.BookingSlots.seats(b)
                    SettingRow(
                        Icons.Rounded.CalendarMonth, "Customers can book a time",
                        if (b.bookingOn) "Up to ${aheadLabel(b.bookAheadDays)} ahead · $seats of ${b.chairs} chair${if (b.chairs == 1) "" else "s"} · " +
                            (if (b.autoAccept) "accepted automatically" else "you approve each one")
                        else "Off: only tokens for today",
                        onClick = { dialog = SellerDialog.BOOKING },
                    )
                }
            }
        }

        item { SectionTitle("Shop tools") }
        item {
            SettingsGroup {
                SettingRow(Icons.Rounded.QrCode2, "QR poster for your door", "Customers scan it to get a token, no app needed", onClick = onPoster)
                SettingRow(Icons.Rounded.Star, "Offers, loyalty card & UPI", "Home-screen offers, rewards for regulars, pay by UPI", onClick = onOffers)
                SettingRow(Icons.Rounded.Tv, "TV / wall screen", "Big \"Now serving\" numbers for your shop", onClick = onDisplay)
                SettingRow(
                    Icons.AutoMirrored.Rounded.VolumeUp, "Voice calling",
                    if (voice) "Numbers are called out loud" else "Off",
                    trailing = { Switch(checked = voice, onCheckedChange = { vm.setVoice(it) }) },
                    onClick = { vm.setVoice(!voice) },
                )
                biz?.let { b ->
                    SettingRow(Icons.Rounded.Share, "Share booking link", "For WhatsApp, Instagram and Google Maps") {
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(android.content.Intent.EXTRA_TEXT, "Get your token at ${b.name} without waiting in line: ${shopLink(b.id)}")
                        context.startActivity(android.content.Intent.createChooser(send, "Share link"))
                    }
                }
            }
        }

        item { SectionTitle("Settings") }
        item {
            SettingsGroup {
                SettingRow(Icons.Rounded.Language, "Language", language.nativeName) { dialog = SellerDialog.LANGUAGE }
                SettingRow(Icons.Rounded.DarkMode, "Appearance", theme.label) { dialog = SellerDialog.THEME }
                SettingRow(Icons.Rounded.Notifications, "Notifications", "Sound and alerts") { openNotificationSettings(context) }
            }
        }

        item { SectionTitle("Account") }
        item {
            SettingsGroup {
                SettingRow(Icons.Rounded.VerifiedUser, "Signed in with", vm.account?.signedInWith ?: "-", showArrow = false)
                val updates: com.sabil.qnow.ui.update.UpdateViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
                com.sabil.qnow.ui.update.AppVersionRow(updates)
                SettingRow(Icons.AutoMirrored.Rounded.Logout, "Sign out", null, tint = MaterialTheme.colorScheme.error) { dialog = SellerDialog.SIGN_OUT }
            }
        }
    }

    when (dialog) {
        SellerDialog.THEME -> ThemeDialog(theme, onDismiss = { dialog = null }) { vm.setTheme(it); dialog = null }
        SellerDialog.SIGN_OUT -> ConfirmDialog(
            "Sign out?", "Your shop, queue and earnings stay saved. Sign in again with the same account to see them.",
            "Sign out", onDismiss = { dialog = null },
        ) { dialog = null; vm.signOut() }
        SellerDialog.LANGUAGE -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Choose language") },
            text = {
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                    AppLanguage.entries.forEach { lang ->
                        Row(
                            Modifier.fillMaxWidth().selectable(selected = lang == language, onClick = { vm.setLanguage(lang); dialog = null }).padding(vertical = Space.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = lang == language, onClick = null)
                            Spacer(Modifier.width(Space.sm))
                            Column {
                                androidx.compose.material3.Text(lang.nativeName, style = MaterialTheme.typography.titleMedium)
                                if (lang != AppLanguage.EN) androidx.compose.material3.Text(lang.englishName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Done") } },
        )
        SellerDialog.BOOKING -> biz?.let { b ->
            val saving by vm.savingBooking.collectAsStateWithLifecycle()
            val error by vm.bookingError.collectAsStateWithLifecycle()
            BookingSettingsDialog(b, saving, error, onDismiss = { dialog = null }) { on, days, seats, auto ->
                vm.saveBooking(on, days, seats, auto) { dialog = null }
            }
        }
        null -> Unit
    }
}

/**
 * Book-ahead settings in one small window: a big switch, how far ahead (chips), and how many
 * chairs take bookings (− / +), with a plain line saying what walk-ins keep.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun BookingSettingsDialog(
    biz: Business,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (Boolean, Int, Int?, Boolean) -> Unit,
) {
    var on by remember { mutableStateOf(biz.bookingOn) }
    var auto by remember { mutableStateOf(biz.autoAccept) }
    var days by remember { mutableStateOf(com.sabil.qnow.domain.queue.BookingSlots.AHEAD_CHOICES.minBy { kotlin.math.abs(it - biz.bookAheadDays) }) }
    var seats by remember { mutableStateOf(com.sabil.qnow.domain.queue.BookingSlots.seats(biz)) }
    val green = Color(0xFF43A047)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { androidx.compose.material3.Icon(Icons.Rounded.CalendarMonth, null, tint = green) },
        title = { Text("Booking ahead") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Customers can book a time", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Switch(checked = on, onCheckedChange = { on = it })
                }
                if (on) {
                    Spacer(Modifier.size(Space.md))
                    // You approve each request (default), or they're confirmed straight away.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Accept automatically", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (auto) "Bookings are confirmed straight away" else "Off: you approve each request ✓",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = auto, onCheckedChange = { auto = it })
                    }
                    Spacer(Modifier.size(Space.lg))
                    Text("How far ahead?", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.size(Space.xs))
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.sm),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.sm),
                    ) {
                        com.sabil.qnow.domain.queue.BookingSlots.AHEAD_CHOICES.forEach { d ->
                            androidx.compose.material3.FilterChip(
                                selected = d == days, onClick = { days = d },
                                label = { Text(aheadLabel(d)) }, shape = CircleShape,
                            )
                        }
                    }
                    Spacer(Modifier.size(Space.lg))
                    Text("Chairs that take bookings", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.size(Space.xs))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.FilledTonalIconButton(onClick = { seats = (seats - 1).coerceAtLeast(1) }, enabled = seats > 1) {
                            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Remove, "Fewer")
                        }
                        Text("$seats", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = Space.lg))
                        androidx.compose.material3.FilledTonalIconButton(onClick = { seats = (seats + 1).coerceAtMost(biz.chairs) }, enabled = seats < biz.chairs) {
                            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Add, "More")
                        }
                        Text(" of ${biz.chairs}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.size(Space.xs))
                    val free = biz.chairs - seats
                    Text(
                        if (free > 0) "Walk-ins always keep $free chair${if (free == 1) "" else "s"}, so the line keeps moving."
                        else "Every chair can be booked. Walk-ins wait for gaps between bookings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (free > 0) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFFEF6C00),
                    )
                }
                if (error != null) {
                    Spacer(Modifier.size(Space.sm))
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.Button(
                onClick = { onSave(on, days, seats.takeIf { it != com.sabil.qnow.domain.queue.BookingSlots.defaultSeats(biz.chairs) }, auto) },
                enabled = !saving,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = green, contentColor = Color.White),
            ) { Text(if (saving) "Saving…" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ShopHeader(biz: Business?) {
    Box(Modifier.fillMaxWidth().background(QNowTheme.extended.heroGradient)) {
        Row(Modifier.statusBarsPadding().padding(start = Space.screen, end = Space.screen, top = Space.lg, bottom = Space.xl), verticalAlignment = Alignment.CenterVertically) {
            PhotoThumb(biz?.thumbnail, Modifier.size(72.dp).then(Modifier))
            Spacer(Modifier.width(Space.lg))
            Column(Modifier.weight(1f)) {
                Text(biz?.name ?: "Your shop", style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(biz?.address.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (biz != null) {
                    Spacer(Modifier.size(Space.xs))
                    StatusPill(biz.status)
                }
            }
        }
    }
}
