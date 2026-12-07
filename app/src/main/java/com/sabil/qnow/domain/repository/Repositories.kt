package com.sabil.qnow.domain.repository

import android.app.Activity
import android.net.Uri
import com.sabil.qnow.domain.model.AppUser
import com.sabil.qnow.domain.model.Business
import com.sabil.qnow.domain.model.BusinessPrivate
import com.sabil.qnow.domain.model.BusinessStatus
import com.sabil.qnow.domain.model.GeoLocation
import com.sabil.qnow.domain.model.MyTokenRef
import com.sabil.qnow.domain.model.Promo
import com.sabil.qnow.domain.model.QueueToken
import com.sabil.qnow.domain.model.Review
import com.sabil.qnow.domain.model.Service
import com.sabil.qnow.domain.model.TokenHolder
import com.sabil.qnow.domain.model.UserRole
import kotlinx.coroutines.flow.Flow

sealed interface PhoneAuthStep {
    data class CodeSent(val verificationId: String) : PhoneAuthStep
    /** Android verified the number by itself (instant verification or SMS auto-read). */
    data object AutoVerified : PhoneAuthStep
}

interface AuthRepository {
    val currentUserId: String?
    val authState: Flow<String?>
    fun sendPhoneCode(activity: Activity, phoneNumber: String): Flow<PhoneAuthStep>
    suspend fun verifyPhoneCode(verificationId: String, code: String)
    suspend fun signInWithGoogle(activity: Activity)
    suspend fun signOut()
    /** What the signed-in account looks like, for the profile header. */
    fun account(): AccountInfo?
}

data class AccountInfo(
    val name: String?,
    val email: String?,
    val phone: String?,
    val photoUrl: String?,
    val signedInWith: String,
)

/** Deleting an account needs a fresh sign-in; the UI asks the user to sign in again. */
class RecentLoginRequiredException : IllegalStateException("Please sign in again, then delete your account.")

interface UserRepository {
    fun observeUser(uid: String): Flow<AppUser?>
    suspend fun chooseRole(role: UserRole, displayName: String?)
    suspend fun updateDisplayName(name: String)
    fun observeProfile(): Flow<com.sabil.qnow.domain.model.CustomerProfile>
    suspend fun saveProfile(gender: com.sabil.qnow.domain.model.Gender?, family: List<com.sabil.qnow.domain.model.FamilyMember>)
    /** Removes the customer's private data (profile, favourites, token history) and the login itself. */
    suspend fun deleteCustomerAccount()
}

data class BusinessDraft(
    val ownerName: String,
    val phone: String,
    val showPhonePublicly: Boolean,
    val name: String,
    val category: com.sabil.qnow.domain.model.BusinessCategory,
    val address: String,
    val location: GeoLocation,
    /** Photos to keep, in order: already-saved ones (by id) and newly picked ones. */
    val photos: List<PhotoDraft>,
    val services: List<Service>,
    val hours: List<com.sabil.qnow.domain.model.DayHours>,
    val chairs: Int,
    val graceMinutes: Int,
    val currencyCode: String,
)

sealed interface PhotoDraft {
    data class Saved(val photo: com.sabil.qnow.domain.model.Photo) : PhotoDraft
    data class New(val uri: Uri) : PhotoDraft
}

interface BusinessRepository {
    fun observeBusiness(id: String): Flow<Business?>
    fun observeMyBusiness(): Flow<Business?>
    suspend fun myPrivateDetails(): BusinessPrivate?
    fun observeNearby(center: GeoLocation, radiusKm: Double): Flow<List<Business>>
    suspend fun photos(business: Business): List<com.sabil.qnow.domain.model.Photo>
    suspend fun saveBusiness(draft: BusinessDraft)
    suspend fun setStatus(status: BusinessStatus)
    suspend fun setActiveChairs(count: Int)
    /** Sets chairs in use and the shop's total chairs together (total ≥ active). */
    suspend fun setChairs(active: Int, total: Int)
    /** Replaces the shop's list of barbers / workers. */
    suspend fun saveStaff(staff: List<com.sabil.qnow.domain.model.Staff>)
    /** Adds a photo of a barber's work (compressed, kept in Firestore). Returns the new photo id. */
    suspend fun addStaffPhoto(staffId: String, uri: Uri)
    suspend fun removeStaffPhoto(staffId: String, photoId: String)
    /** Loads photos by id from a shop (shop or barber photos). */
    suspend fun loadPhotos(businessId: String, ids: List<String>): List<com.sabil.qnow.domain.model.Photo>
    /** Loyalty card: every [every] visits the customer gets [reward]. 0 = off. */
    suspend fun saveLoyalty(every: Int, reward: String)
    /** The shop's UPI id (e.g. name@okaxis) so customers can pay from their UPI app. Blank = off. */
    suspend fun saveUpi(upiId: String)
    /**
     * Booking ahead: on/off, how many days ahead (1–366), how many chairs take bookings
     * (null = about half), and whether requests are confirmed without the shop's yes.
     */
    suspend fun saveBookingSettings(on: Boolean, aheadDays: Int, seats: Int?, autoAccept: Boolean)

    // ---- Gallery ("Our work"): photos of looks the shop's barbers have done.
    /** The shop's gallery, newest first (small previews only; one read per photo). */
    suspend fun gallery(businessId: String, limit: Int = GALLERY_MAX): List<com.sabil.qnow.domain.model.GalleryPhoto>
    /** The signed-in shop's own gallery, live. */
    fun observeMyGallery(): Flow<List<com.sabil.qnow.domain.model.GalleryPhoto>>
    suspend fun addGalleryPhoto(uri: Uri, staff: com.sabil.qnow.domain.model.Staff?, style: String)
    suspend fun removeGalleryPhoto(photoId: String)

    companion object {
        /** Every photo is a read for each customer who opens the gallery, so keep it modest. */
        const val GALLERY_MAX = 30
    }
}

class AlreadyInQueueException : IllegalStateException("You already have a token here")
class BusinessNotOpenException : IllegalStateException("This business isn't taking tokens right now")
class SlotTakenException : IllegalStateException("That time was just booked by someone else")

interface QueueRepository {
    /** Today's active tokens (waiting, in a chair, or in their grace period) for a business. */
    fun observeLiveQueue(businessId: String, dayKey: Long): Flow<List<QueueToken>>
    fun observeToken(businessId: String, tokenId: String): Flow<QueueToken?>
    fun observeMyTokens(): Flow<List<MyTokenRef>>

    /** Issues the next number in a transaction, so two people can never get the same token. */
    /** [forName] is who the token is for (e.g. a child); only the shop sees it. */
    /** [staff] is the worker the customer asked for (null = anyone). */
    suspend fun bookToken(business: Business, service: Service?, forName: String? = null, staff: com.sabil.qnow.domain.model.Staff? = null): MyTokenRef
    /** Books a set time on a later day (or later today). Confirmed straight away. */
    suspend fun bookAhead(business: Business, service: Service?, dayKey: Long, startMinute: Int, forName: String? = null, staff: com.sabil.qnow.domain.model.Staff? = null): MyTokenRef
    /** Every token on one day (to work out which booking times are still free). */
    suspend fun tokensOn(businessId: String, dayKey: Long): List<QueueToken>
    /** Bookings from [fromDayKey] on (any status), for the shop's Bookings list. */
    fun observeBookings(businessId: String, fromDayKey: Long): Flow<List<QueueToken>>
    /** Who holds each token from [fromDayKey] on (shop owner only). */
    fun observeHoldersFrom(businessId: String, fromDayKey: Long): Flow<Map<String, TokenHolder>>
    suspend fun cancelToken(businessId: String, tokenId: String)
    /** A booked customer is at the shop ("I'm here"), set by the customer or the shop. */
    suspend fun checkIn(businessId: String, tokenId: String)
    /** A booked customer can come earlier, from now: the shop may call them in when a chair is free. */
    suspend fun comeEarly(businessId: String, tokenId: String)
    /** The shop says yes to a booking request. */
    suspend fun approveBooking(businessId: String, tokenId: String)
    /** The shop can't take a booking request; the customer is told kindly why. */
    suspend fun declineBooking(businessId: String, tokenId: String, reason: com.sabil.qnow.domain.model.DeclineReason)
    /** Marks a finished visit on the customer's own record (for the loyalty card). */
    suspend fun markVisitDone(businessId: String, tokenId: String)
    /** How many finished visits this customer has had at a shop. */
    fun observeVisitCount(businessId: String): Flow<Int>

    // Business side
    fun observeHolders(businessId: String, dayKey: Long): Flow<Map<String, TokenHolder>>
    /** Every token (any status) from [fromDayKey] up to today, for the shop's summary and history. */
    fun observeHistory(businessId: String, fromDayKey: Long): Flow<List<QueueToken>>
    suspend fun addWalkIn(business: Business, service: Service?, label: String, staff: com.sabil.qnow.domain.model.Staff? = null): Int
    /** Marks a token done and, in the same write, moves [next] (if any) into the free chair. */
    suspend fun complete(businessId: String, tokenId: String, next: QueueToken?, paidBy: com.sabil.qnow.domain.model.PaidBy? = null, doneBy: com.sabil.qnow.domain.model.Staff? = null)
    /** Fills free chairs with the lowest waiting numbers. */
    suspend fun callNext(businessId: String, tokens: List<QueueToken>)
    suspend fun startGrace(business: Business, tokenId: String)
    suspend fun markArrived(businessId: String, tokenId: String)
    suspend fun markNoShow(businessId: String, tokenId: String)
}

interface FavouritesRepository {
    fun observeFavouriteIds(): Flow<Set<String>>
    suspend fun setFavourite(businessId: String, favourite: Boolean)
}

interface ReviewRepository {
    fun observeReviews(businessId: String): Flow<List<Review>>
    suspend fun submitReview(businessId: String, tokenId: String, rating: Int, comment: String)
}

data class SupportTicket(
    val id: String, val category: String, val message: String, val status: String, val createdAtMillis: Long, val reply: String?,
    val appVersion: String = "", val device: String = "",
)

/** QNow team only: one-time reads for the phone control room (no live listeners, Spark-friendly). */
interface TeamRepository {
    suspend fun loadShops(): List<com.sabil.qnow.domain.team.TeamShop>
    /** Every shop's tokens from `days` days ago onwards (one query per shop). */
    suspend fun loadTokens(shops: List<com.sabil.qnow.domain.team.TeamShop>, days: Int): List<com.sabil.qnow.domain.team.TeamToken>
    suspend fun loadPeople(): List<com.sabil.qnow.domain.team.TeamPerson>
    suspend fun loadTeam(): List<com.sabil.qnow.domain.team.TeamMember>
}

/** Customer helpline: requests go to the QNow team, who answer them in the Team hub. */
interface SupportRepository {
    suspend fun submit(category: String, message: String)
    fun observeMine(): Flow<List<SupportTicket>>
    /** QNow team only: every help request, newest first. */
    fun observeAll(): Flow<List<SupportTicket>>
    /** QNow team only: answer a request (the customer sees it in Help), or close it. */
    suspend fun reply(id: String, text: String?, close: Boolean)
}

/** What the QNow team fills in to create or edit an ad. */
data class PromoDraft(
    val title: String,
    val subtitle: String,
    val ctaLabel: String,
    val imageUrl: String?,
    val targetBusinessId: String?,
    val audience: com.sabil.qnow.domain.model.AdAudience,
    val area: com.sabil.qnow.domain.model.GeoLocation?,
    val radiusKm: Double,
    val days: Int?,
    val sponsor: String?,
    val priority: Int,
    val action: com.sabil.qnow.domain.model.PromoAction = com.sabil.qnow.domain.model.PromoAction.NONE,
    val linkUrl: String? = null,
)

/** What a shop fills in for its own offer. */
data class OfferDraft(
    val shopName: String,
    val title: String,
    val subtitle: String,
    val audience: com.sabil.qnow.domain.model.AdAudience,
    val days: Int,
)

interface PromoRepository {
    /** Live ads for customers (targeting is applied on the phone). */
    fun observePromos(): Flow<List<Promo>>
    /** Counts one view / tap. Totals only: nothing about the customer is saved. */
    suspend fun recordView(promoId: String)
    suspend fun recordTap(promoId: String)

    // ---- A shop's own offers. They open that shop and go live after the QNow team switches them on.
    fun observeMyOffers(): Flow<List<Promo>>
    suspend fun saveMyOffer(id: String?, draft: OfferDraft)
    suspend fun pauseMyOffer(id: String)
    suspend fun deleteMyOffer(id: String)

    // ---- QNow team (admin) only; the security rules refuse everyone else.
    fun observeIsAdmin(): Flow<Boolean>
    fun observeAllPromos(): Flow<List<Promo>>
    suspend fun savePromo(id: String?, draft: PromoDraft)
    suspend fun setPromoActive(id: String, active: Boolean)
    suspend fun deletePromo(id: String)
    /** Shops a sponsorship or an ad can point to. */
    suspend fun allShops(): List<com.sabil.qnow.domain.model.Business>
    suspend fun setSponsor(businessId: String, audience: com.sabil.qnow.domain.model.AdAudience, days: Int, sponsor: String?)
    suspend fun clearSponsor(businessId: String)
}

interface LocationRepository {
    suspend fun lastKnownLocation(): GeoLocation?
    suspend fun geocode(query: String): GeoLocation?
    suspend fun reverseGeocode(location: GeoLocation): String?
    /** Two-letter country code (e.g. IN) at a point on the map. */
    suspend fun countryCode(location: GeoLocation): String?
}
