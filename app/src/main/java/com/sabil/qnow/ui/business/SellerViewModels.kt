package com.sabil.qnow.ui.business

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabil.qnow.domain.model.AdAudience
import com.sabil.qnow.domain.model.Business
import com.sabil.qnow.domain.model.Promo
import com.sabil.qnow.domain.model.Staff
import com.sabil.qnow.domain.queue.DayKey
import com.sabil.qnow.domain.queue.DayStats
import com.sabil.qnow.domain.queue.ShopStats
import com.sabil.qnow.domain.repository.BusinessRepository
import com.sabil.qnow.domain.repository.OfferDraft
import com.sabil.qnow.domain.repository.PromoRepository
import com.sabil.qnow.domain.repository.QueueRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

// ---------------------------------------------------------------- Summary & earnings

/** [days] = null means all time. */
enum class StatsRange(val label: String, val days: Int?) {
    WEEK("7 days", 7), MONTH("30 days", 30), QUARTER("90 days", 90), YEAR("1 year", 365), ALL("All time", null);

    fun fromDay(today: Long): Long = days?.let { today - it + 1 } ?: 0L
}

data class SummaryState(
    val loading: Boolean = true,
    val business: Business? = null,
    val range: StatsRange = StatsRange.WEEK,
    /** Newest first; [days].first() is today. */
    val days: List<DayStats> = emptyList(),
    /** Each barber's customers and money over the chosen range (by who tapped Done). */
    val staffRange: List<com.sabil.qnow.domain.queue.StaffStats> = emptyList(),
    /** How many customers came in each hour of the day (0–23), over the chosen range: the rush graph. */
    val byHour: List<Int> = List(24) { 0 },
) {
    val today: DayStats? get() = days.firstOrNull()
    val rangeEarnings: Double get() = days.sumOf { it.earnings }
    val rangeServed: Int get() = days.sumOf { it.served }
    val rangeNoShows: Int get() = days.sumOf { it.noShows }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SummaryViewModel @Inject constructor(
    businesses: BusinessRepository,
    queue: QueueRepository,
) : ViewModel() {
    private val range = MutableStateFlow(StatsRange.WEEK)
    private val business = businesses.observeMyBusiness().filterNotNull()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1)

    /**
     * The business doc changes on every booking (its counter), so the history query only
     * restarts when the shop or the range changes. Otherwise each booking would re-read
     * every token of the month (free tier read limit).
     */
    private val tokens = combine(business.distinctUntilChangedBy { it.id to it.utcOffsetMinutes }, range) { b, r -> b to r }
        .flatMapLatest { (b, r) ->
            val today = DayKey.of(System.currentTimeMillis(), b.utcOffsetMinutes)
            queue.observeHistory(b.id, r.fromDay(today)).map { r to it }
        }
        .catch { emit(range.value to emptyList()) }

    val state: StateFlow<SummaryState> = combine(business, tokens) { b, (r, list) ->
        val today = DayKey.of(System.currentTimeMillis(), b.utcOffsetMinutes)
        val inRange = list.filter { it.dayKey in r.fromDay(today)..today }
        val done = inRange.filter { it.status == com.sabil.qnow.domain.model.TokenStatus.DONE }
        val staffRange = done.filter { it.staffName != null }.groupBy { it.staffName!! }
            .map { (name, l) -> com.sabil.qnow.domain.queue.StaffStats(name, l.size, l.sumOf { ShopStats.earned(it, b) }) }
            .sortedByDescending { it.served }
        val offsetMs = b.utcOffsetMinutes * 60_000L
        val hours = IntArray(24)
        inRange.filter { it.status != com.sabil.qnow.domain.model.TokenStatus.CANCELLED && it.status != com.sabil.qnow.domain.model.TokenStatus.DECLINED }
            .forEach { t ->
                // A booking counts at its booked hour; a token at the hour it was taken.
                val h = t.bookedFor?.let { it / 60 } ?: (Math.floorMod(t.createdAtMillis + offsetMs, 86_400_000L) / 3_600_000L).toInt()
                hours[h.coerceIn(0, 23)]++
            }
        SummaryState(
            loading = false, business = b, range = r, days = ShopStats.days(r.fromDay(today), today, list, b),
            staffRange = staffRange, byHour = hours.toList(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SummaryState())

    fun setRange(r: StatsRange) { range.value = r }
}

// ---------------------------------------------------------------- Staff

data class StaffState(val loading: Boolean = true, val staff: List<Staff> = emptyList(), val saving: Boolean = false, val message: String? = null)

@HiltViewModel
class StaffViewModel @Inject constructor(private val businesses: BusinessRepository) : ViewModel() {
    private val extra = MutableStateFlow(StaffState())
    val state: StateFlow<StaffState> = combine(businesses.observeMyBusiness(), extra) { b, e ->
        e.copy(loading = false, staff = b?.staff.orEmpty())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StaffState())

    fun add(name: String) {
        val clean = name.trim().take(40)
        if (clean.isBlank()) return
        if (state.value.staff.size >= 20) { extra.update { it.copy(message = "You can add up to 20 people.") }; return }
        save(state.value.staff + Staff(UUID.randomUUID().toString().take(12), clean))
    }

    fun remove(id: String) = save(state.value.staff.filterNot { it.id == id })

    /** Loaded work photos per barber, by photo id. */
    val photos = MutableStateFlow<Map<String, com.sabil.qnow.domain.model.Photo>>(emptyMap())

    init {
        viewModelScope.launch {
            businesses.observeMyBusiness().collect { b ->
                val ids = b?.staff.orEmpty().flatMap { it.photoIds }.filterNot { it in photos.value }
                if (b != null && ids.isNotEmpty()) {
                    val loaded = runCatching { businesses.loadPhotos(b.id, ids) }.getOrDefault(emptyList())
                    photos.update { it + loaded.associateBy { p -> p.id } }
                }
            }
        }
    }

    fun addPhoto(staffId: String, uri: android.net.Uri) {
        extra.update { it.copy(saving = true) }
        viewModelScope.launch {
            runCatching { businesses.addStaffPhoto(staffId, uri) }
                .onFailure { extra.update { it.copy(message = "Couldn't add the photo. Check your connection.") } }
            extra.update { it.copy(saving = false) }
        }
    }

    fun removePhoto(staffId: String, photoId: String) = viewModelScope.launch {
        runCatching { businesses.removeStaffPhoto(staffId, photoId) }
    }

    private fun save(list: List<Staff>) {
        extra.update { it.copy(saving = true) }
        viewModelScope.launch {
            runCatching { businesses.saveStaff(list) }
                .onFailure { extra.update { it.copy(message = "Couldn't save. Check your connection.") } }
            extra.update { it.copy(saving = false) }
        }
    }

    fun consumeMessage() = extra.update { it.copy(message = null) }
}

// ---------------------------------------------------------------- Offers

data class OffersState(
    val loading: Boolean = true,
    val shopName: String = "",
    val offers: List<Promo> = emptyList(),
    val saving: Boolean = false,
    val message: String? = null,
    val loyaltyEvery: Int = 0,
    val loyaltyReward: String = "",
    val upiId: String? = null,
)

@HiltViewModel
class OffersViewModel @Inject constructor(
    private val businesses: BusinessRepository,
    private val promos: PromoRepository,
) : ViewModel() {
    private val extra = MutableStateFlow(OffersState())
    val state: StateFlow<OffersState> = combine(businesses.observeMyBusiness(), promos.observeMyOffers(), extra) { b, list, e ->
        e.copy(
            loading = false, shopName = b?.name.orEmpty(), offers = list,
            loyaltyEvery = b?.loyaltyEvery ?: 0, loyaltyReward = b?.loyaltyReward.orEmpty(), upiId = b?.upiId,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OffersState())

    fun saveLoyalty(every: Int, reward: String) = viewModelScope.launch {
        runCatching { businesses.saveLoyalty(every, reward) }
            .onSuccess { extra.update { it.copy(message = if (every == 0) "Loyalty card turned off" else "Loyalty card saved") } }
            .onFailure { extra.update { it.copy(message = "Couldn't save. Check your connection.") } }
    }

    fun saveUpi(id: String) {
        val clean = id.trim()
        if (clean.isNotEmpty() && !Regex("^[\\w.\\-]{2,}@[a-zA-Z][\\w.\\-]{1,}$").matches(clean)) {
            extra.update { it.copy(message = "That doesn't look like a UPI ID. It looks like name@bank.") }
            return
        }
        viewModelScope.launch {
            runCatching { businesses.saveUpi(clean) }
                .onSuccess { extra.update { it.copy(message = if (clean.isEmpty()) "UPI payments turned off" else "UPI ID saved") } }
                .onFailure { extra.update { it.copy(message = "Couldn't save. Check your connection.") } }
        }
    }

    fun save(id: String?, title: String, subtitle: String, audience: AdAudience, days: Int, onDone: () -> Unit) {
        if (title.isBlank()) { extra.update { it.copy(message = "Write a short title for your offer.") }; return }
        extra.update { it.copy(saving = true) }
        viewModelScope.launch {
            runCatching { promos.saveMyOffer(id, OfferDraft(state.value.shopName, title, subtitle, audience, days)) }
                .onSuccess {
                    extra.update { it.copy(message = "Sent! QNow will check it and switch it on.") }
                    onDone()
                }
                .onFailure { extra.update { it.copy(message = "Couldn't save. Check your connection.") } }
            extra.update { it.copy(saving = false) }
        }
    }

    fun pause(id: String) = viewModelScope.launch { runCatching { promos.pauseMyOffer(id) } }
    fun delete(id: String) = viewModelScope.launch { runCatching { promos.deleteMyOffer(id) } }
    fun consumeMessage() = extra.update { it.copy(message = null) }
}
