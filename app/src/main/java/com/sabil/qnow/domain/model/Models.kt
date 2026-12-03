package com.sabil.qnow.domain.model

/** Which side of the app a signed-in person uses. Chosen once on first login. */
enum class UserRole { CUSTOMER, BUSINESS }

/**
 * Kinds of queue-based business. Barbers, salons and parlours are version 1. Henna, nails, bridal
 * & makeup and artisans are prototype version 2 ([com.sabil.qnow.core.Prototype.V2]). Each has a
 * picture (emoji) so it reads without words.
 */
enum class BusinessCategory(val label: String, val emoji: String, val enabled: Boolean, val prototypeV2: Boolean = false) {
    BARBER("Barber", "💈", true),
    SALON("Salon", "💇", true),
    PARLOUR("Beauty parlour", "🌸", true),
    HENNA("Henna / Mehndi artist", "🖐️", com.sabil.qnow.core.Prototype.V2, prototypeV2 = true),
    NAILS("Manicure & pedicure", "💅", com.sabil.qnow.core.Prototype.V2, prototypeV2 = true),
    BRIDAL("Bridal & makeup", "👰", com.sabil.qnow.core.Prototype.V2, prototypeV2 = true),
    ARTISAN("Artisan", "🎨", com.sabil.qnow.core.Prototype.V2, prototypeV2 = true),
    CAR_WASH("Car wash", "🚗", false),
    CLINIC("Clinic", "🩺", false),
    OTHER("Other", "🏪", false);

    /** Shown in the app: version 1 always, prototype version 2 only while it's switched on. */
    val visible: Boolean get() = !prototypeV2 || com.sabil.qnow.core.Prototype.V2

    /** Starter services for a new shop of this kind (name, price, minutes); the owner edits them. */
    val starterServices: List<Triple<String, String, String>>
        get() = when (this) {
            HENNA -> listOf(Triple("Mehndi: both hands", "", "60"), Triple("Bridal mehndi", "", "180"), Triple("Arabic design", "", "40"))
            NAILS -> listOf(Triple("Manicure", "", "30"), Triple("Pedicure", "", "40"), Triple("Nail art", "", "45"))
            BRIDAL -> listOf(Triple("Bridal makeup", "", "150"), Triple("Party makeup", "", "60"), Triple("Saree draping", "", "20"))
            ARTISAN -> listOf(Triple("Custom order", "", "60"), Triple("Class / workshop", "", "90"))
            PARLOUR -> listOf(Triple("Facial", "", "40"), Triple("Threading", "", "10"), Triple("Waxing", "", "30"))
            else -> listOf(Triple("Haircut", "", "20"))
        }
}

/** Manual availability switch the business controls from its dashboard. */
enum class BusinessStatus { OPEN, ON_BREAK, CLOSED }

data class GeoLocation(val lat: Double, val lng: Double)

/** Something a business offers, with a price and how long it usually takes. */
data class Service(
    val id: String,
    val name: String,
    val price: Double,
    val durationMinutes: Int,
    /** Who the service is meant for, so customers see what fits the person they book for. */
    val audience: Audience = Audience.ALL,
)

enum class Audience(val label: String) { ALL("Everyone"), MEN("Men"), WOMEN("Women"), KIDS("Kids") }

enum class Gender(val label: String) { MALE("Male"), FEMALE("Female"), OTHER("Other") }

/** Someone a customer books for: themselves, a partner, a parent, or a child. */
data class FamilyMember(
    val id: String,
    val name: String,
    val gender: Gender,
    val isChild: Boolean,
    val age: Int? = null,
) {
    /** Services that suit this person. */
    fun fits(s: Service) = s.audience == Audience.ALL || when {
        isChild -> s.audience == Audience.KIDS
        gender == Gender.MALE -> s.audience == Audience.MEN
        gender == Gender.FEMALE -> s.audience == Audience.WOMEN
        else -> s.audience != Audience.KIDS
    }
}

/** The customer's own details plus the people they book for. Private to the customer. */
data class CustomerProfile(
    val name: String?,
    val gender: Gender?,
    val family: List<FamilyMember>,
) {
    /** "Me" first, then everyone else. */
    fun bookable(): List<FamilyMember> =
        listOf(FamilyMember(SELF_ID, name?.substringBefore(' ')?.ifBlank { null } ?: "Me", gender ?: Gender.OTHER, false)) + family

    companion object { const val SELF_ID = "self" }
}

/** Opening hours for one day, in minutes after midnight (local time of the business). */
data class DayHours(
    val day: Int, // 1 = Monday … 7 = Sunday (java.time.DayOfWeek values)
    val open: Boolean,
    val opensAt: Int = 9 * 60,
    val closesAt: Int = 21 * 60,
)

data class QueueCounter(
    val dayKey: Long = 0,
    val lastNumber: Int = 0,
)

/**
 * Everything a customer is allowed to see about a business. Lives in the public
 * `businesses` collection. Private owner details live in [BusinessPrivate].
 */
data class Business(
    val id: String,
    val ownerId: String,
    val name: String,
    val category: BusinessCategory,
    val address: String,
    val location: GeoLocation?,
    val geohash: String,
    /** Small JPEG (about 240 px) of the first photo, kept in the business doc for lists and pins. */
    val thumbnail: ByteArray?,
    /** Ids of full-size photos in businesses/{id}/photos, in display order. */
    val photoIds: List<String>,
    val services: List<Service>,
    val hours: List<DayHours>,
    val chairs: Int,
    val activeChairs: Int,
    val status: BusinessStatus,
    val publicPhone: String?,
    val ratingSum: Long,
    val ratingCount: Long,
    val utcOffsetMinutes: Int,
    val graceMinutes: Int,
    val queue: QueueCounter,
    /** ISO 4217 code of the shop's country (from its map pin), e.g. INR. Prices are shown in it. */
    val currencyCode: String = "INR",
    /** Set by QNow when the shop pays to be listed first. */
    val sponsorship: Sponsorship? = null,
    /** Barbers / workers customers can ask for. Empty = the shop doesn't offer a choice. */
    val staff: List<Staff> = emptyList(),
    /** Loyalty card: every N finished visits earns [loyaltyReward]. 0 = no loyalty card. */
    val loyaltyEvery: Int = 0,
    val loyaltyReward: String = "",
    /** UPI id customers can pay to from their own UPI app. */
    val upiId: String? = null,
    /** Customers may book a time ahead (the shop can switch this off). */
    val bookingOn: Boolean = true,
    /** Booking requests are confirmed straight away instead of waiting for the shop's yes. */
    val autoAccept: Boolean = false,
    /** How many days ahead customers can book, today included (up to a year). */
    val bookAheadDays: Int = 60,
    /** How many chairs take bookings at the same time; null = about half (walk-ins keep the rest). */
    val bookingSeats: Int? = null,
) {
    val rating: Double get() = if (ratingCount == 0L) 0.0 else ratingSum.toDouble() / ratingCount
    val averageServiceMinutes: Int
        get() = services.map { it.durationMinutes }.average().takeIf { !it.isNaN() }?.toInt() ?: 20
}

/** Someone who works at the shop. Only the first name is public. */
data class Staff(
    val id: String,
    val name: String,
    /** Photos of their work (ids in businesses/{id}/photos), so customers can pick by style. */
    val photoIds: List<String> = emptyList(),
)

/** Owner-only details. Never readable by customers (see firestore.rules). */
data class BusinessPrivate(
    val ownerName: String,
    val phone: String,
    val showPhonePublicly: Boolean,
)

enum class TokenStatus {
    /** A booking the customer asked for; the shop hasn't said yes yet. It holds the time meanwhile. */
    REQUESTED,
    WAITING,
    SERVING,
    /** Called but not at the counter yet; skipped as a no-show when the grace period ends. */
    GRACE,
    DONE,
    NO_SHOW,
    CANCELLED,
    /** The shop couldn't take a booking request (said kindly, with a [DeclineReason]). */
    DECLINED;

    val isActive: Boolean get() = this == WAITING || this == SERVING || this == GRACE

    /** Keeps a booking time taken: asked for, confirmed, or being served. */
    val holdsSlot: Boolean get() = this == REQUESTED || isActive
}

/** Why a shop couldn't take a booking request. Each is told to the customer gently. */
enum class DeclineReason(val emoji: String, val shopLabel: String, val customerText: String) {
    BUSY("⏰", "Already booked then", "That time is already taken. Please pick another time."),
    CLOSED("🚪", "Closed that day", "The shop is closed then. Please pick another day."),
    AWAY("🙏", "Can't make it", "The barber can't make it then. Please pick another time."),
}

/** BOOKING = booked ahead for a set time (no number; shown as "📅 10:30"). */
enum class TokenSource { APP, WALK_IN, BOOKING }

/**
 * A place in a business's queue as everyone can see it: only the number, never who holds it.
 * Who holds it is in a separate owner-only document.
 */
data class QueueToken(
    val id: String,
    val businessId: String,
    val dayKey: Long,
    val number: Int,
    val status: TokenStatus,
    val serviceId: String?,
    val serviceName: String?,
    val durationMinutes: Int,
    val source: TokenSource,
    val createdAtMillis: Long,
    val calledAtMillis: Long?,
    val graceEndsAtMillis: Long?,
    val completedAtMillis: Long?,
    /** Price of the booked service(s) when the token was issued, for the shop's earnings. */
    val price: Double? = null,
    /** The worker the customer asked for; null = anyone. */
    val staffId: String? = null,
    val staffName: String? = null,
    /** How the customer paid, set by the shop when it marks the token done. */
    val paidBy: PaidBy? = null,
    /** Booked ahead: the time on [dayKey], in minutes after the shop's midnight. Null = queue token. */
    val bookedFor: Int? = null,
    /** A booked customer said "I'm here" (or the shop marked them arrived). */
    val arrivedAtMillis: Long? = null,
    /** Which bookable chair ("seat") a booking holds. */
    val seat: Int? = null,
    /** When the shop approved a booking request. */
    val confirmedAtMillis: Long? = null,
    /** Why the shop couldn't take a booking request. */
    val declineReason: DeclineReason? = null,
    /** A booked customer said "I can come earlier": free from this moment, if a chair opens up. */
    val earlyFromMillis: Long? = null,
) {
    val isBooking: Boolean get() = bookedFor != null
    /** Waiting for the shop to say yes. */
    val isRequest: Boolean get() = status == TokenStatus.REQUESTED

    /**
     * "#12" for a queue token, "🗓️ 10:30 AM" for a booking. (Not 📅: that emoji's picture always
     * says "July 17", which misleads people who go by the picture.)
     */
    val label: String get() = bookedFor?.let { "$BOOKING_MARK ${clockTime(it)}" } ?: "#$number"

    companion object {
        /** The spiral-calendar emoji: a calendar with no date printed on it. */
        const val BOOKING_MARK = "🗓️"
    }
}

/** Minutes after midnight as a clock time, e.g. 630 → "10:30 AM". */
fun clockTime(minutes: Int): String {
    val h = (minutes / 60) % 24
    val m = minutes % 60
    val h12 = if (h % 12 == 0) 12 else h % 12
    return "%d:%02d %s".format(h12, m, if (h < 12) "AM" else "PM")
}

enum class PaidBy(val label: String) { CASH("Cash"), UPI("UPI") }

/** Days since 1970 in this phone's time zone. */
fun localDayKey(now: Long = System.currentTimeMillis()): Long =
    (now + java.util.TimeZone.getDefault().getOffset(now)) / 86_400_000L

/**
 * Still in the queue today. Tokens end with the day: one left "waiting" from yesterday is
 * over, so it must not show as live, send alerts or block a new booking.
 */
fun QueueToken.isLiveToday(now: Long = System.currentTimeMillis()): Boolean =
    status.isActive && dayKey >= localDayKey(now) &&
        // A booking for a later day isn't live yet: no tracking or alerts until its day.
        (bookedFor == null || dayKey <= localDayKey(now))

/** A booking for today or a later day that hasn't been cancelled or used (asked for or confirmed). */
fun QueueToken.isUpcomingBooking(now: Long = System.currentTimeMillis()): Boolean =
    bookedFor != null && (status == TokenStatus.WAITING || status == TokenStatus.REQUESTED) && dayKey >= localDayKey(now)

/** A customer's pointer to a token they hold. Only that customer can read it. */
data class MyTokenRef(
    val businessId: String,
    val tokenId: String,
    val number: Int,
    val businessName: String,
    val createdAtMillis: Long,
    val reviewed: Boolean,
    /** Set for a booking: its day and time (minutes after the shop's midnight). */
    val dayKey: Long? = null,
    val bookedFor: Int? = null,
)

/** What the business owner sees about who holds a token. Customers never read this. */
data class TokenHolder(
    val tokenId: String,
    val customerId: String?,
    val label: String,
)

data class Review(
    val id: String,
    val rating: Int,
    val comment: String,
    val createdAtMillis: Long,
)

/** Who an ad or a sponsorship is shown to. Children never get targeted ads (Google Play rules). */
enum class AdAudience(val label: String) { ALL("Everyone"), MEN("Men"), WOMEN("Women") }

/** What tapping an ad does. */
enum class PromoAction(val label: String) { NONE("Nothing"), SHOP("A shop"), LOOKS("Look Studio"), MAP("Map"), LINK("Web link") }

/**
 * A banner on the customer home screen: our own promotions and paid ads from sponsors.
 * Targeting (who, where, when) is checked ON THE PHONE, so nothing about the customer is sent
 * anywhere to pick their ads. Sponsors only ever see the [views] and [taps] totals.
 */
data class Promo(
    val id: String,
    val title: String,
    val subtitle: String,
    val ctaLabel: String,
    val imageUrl: String?,
    val targetBusinessId: String?,
    val priority: Int,
    val active: Boolean = true,
    val audience: AdAudience = AdAudience.ALL,
    /** Only shown within [radiusKm] of this point; null = everywhere. */
    val areaCenter: GeoLocation? = null,
    val radiusKm: Double = 0.0,
    val startsAtMillis: Long? = null,
    val endsAtMillis: Long? = null,
    /** Name of the paying sponsor; null for QNow's own promotions. Shown as "Sponsored". */
    val sponsor: String? = null,
    /** What a tap opens. Older ads without it open [targetBusinessId] when set. */
    val action: PromoAction = if (targetBusinessId != null) PromoAction.SHOP else PromoAction.NONE,
    /** https link for [PromoAction.LINK]. */
    val linkUrl: String? = null,
    val views: Long = 0,
    val taps: Long = 0,
    /** Set when a shop made this offer itself; the QNow team switches it on after a check. */
    val ownerId: String? = null,
) {
    /** Should this customer see the ad? Runs on the phone only. */
    fun showsTo(gender: Gender?, here: GeoLocation?, now: Long): Boolean {
        if (!active) return false
        if (startsAtMillis != null && now < startsAtMillis) return false
        if (endsAtMillis != null && now > endsAtMillis) return false
        when (audience) {
            AdAudience.ALL -> Unit
            AdAudience.MEN -> if (gender != Gender.MALE) return false
            AdAudience.WOMEN -> if (gender != Gender.FEMALE) return false
        }
        val c = areaCenter
        if (c != null && radiusKm > 0) {
            if (here == null || kmBetween(c, here) > radiusKm) return false
        }
        return true
    }
}

/** A shop paying to be listed first (with a "Sponsored" label) for an audience, until a date. */
data class Sponsorship(val audience: AdAudience, val untilMillis: Long, val sponsor: String? = null) {
    fun showsTo(gender: Gender?, now: Long): Boolean = now <= untilMillis && when (audience) {
        AdAudience.ALL -> true
        AdAudience.MEN -> gender == Gender.MALE
        AdAudience.WOMEN -> gender == Gender.FEMALE
    }
}

/** Straight-line distance in km (haversine). */
fun kmBetween(a: GeoLocation, b: GeoLocation): Double {
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLng = Math.toRadians(b.lng - a.lng)
    val h = Math.sin(dLat / 2).let { it * it } +
        Math.cos(Math.toRadians(a.lat)) * Math.cos(Math.toRadians(b.lat)) * Math.sin(dLng / 2).let { it * it }
    return 2 * 6371.0 * Math.asin(Math.sqrt(h))
}

/** A shop photo stored as compressed JPEG bytes in Firestore (no paid file storage). */
class Photo(val id: String, val bytes: ByteArray)

/**
 * A photo in the shop's gallery ("Our work"): a small preview kept in the gallery document, the
 * full photo in businesses/{id}/photos/{same id}, and the barber who did the look.
 */
class GalleryPhoto(
    val id: String,
    val thumb: ByteArray,
    val staffId: String?,
    val staffName: String?,
    /** Short name of the look, e.g. "Skin fade". May be blank. */
    val style: String,
    val createdAtMillis: Long,
)

data class AppUser(
    val uid: String,
    val displayName: String?,
    val role: UserRole?,
)
