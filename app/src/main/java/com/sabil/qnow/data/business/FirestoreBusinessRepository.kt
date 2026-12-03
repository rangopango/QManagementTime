package com.sabil.qnow.data.business

import com.firebase.geofire.GeoFireUtils
import com.firebase.geofire.GeoLocation as FireGeo
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Blob
import com.sabil.qnow.domain.model.Photo
import com.sabil.qnow.domain.repository.PhotoDraft
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import com.sabil.qnow.data.firebase.Paths
import com.sabil.qnow.data.firebase.business
import com.sabil.qnow.data.firebase.observe
import com.sabil.qnow.data.firebase.toBusiness
import com.sabil.qnow.data.firebase.toBusinessPrivate
import com.sabil.qnow.data.firebase.toGalleryPhoto
import com.sabil.qnow.data.firebase.toMap
import com.sabil.qnow.domain.model.Business
import com.sabil.qnow.domain.model.BusinessPrivate
import com.sabil.qnow.domain.model.BusinessStatus
import com.sabil.qnow.domain.model.GeoLocation
import com.sabil.qnow.domain.repository.BusinessDraft
import com.sabil.qnow.domain.repository.BusinessRepository
import com.sabil.qnow.util.ImageCompressor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.TimeZone
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Firestore reads are the free tier's main limit, so shops show at most this many photos. */
private const val MAX_PHOTOS = 6
/** Gallery previews: sharp in a 3-across grid, still small (about 20–40 KB). */
private const val GALLERY_THUMB_SIDE = 420

@Singleton
class FirestoreBusinessRepository @Inject constructor(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val compressor: ImageCompressor,
) : BusinessRepository {

    private fun uid() = auth.currentUser?.uid ?: error("Not signed in")

    override fun observeBusiness(id: String): Flow<Business?> =
        db.business(id).observe().map { it?.toBusiness() }

    /** A business account owns exactly one business, stored under the owner's uid. */
    override fun observeMyBusiness(): Flow<Business?> = observeBusiness(uid())

    override suspend fun myPrivateDetails(): BusinessPrivate? =
        db.collection(Paths.BUSINESS_PRIVATE).document(uid()).get().await().toBusinessPrivate()

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeNearby(center: GeoLocation, radiusKm: Double): Flow<List<Business>> {
        val radiusM = radiusKm * 1000
        val bounds = GeoFireUtils.getGeoHashQueryBounds(FireGeo(center.lat, center.lng), radiusM)
        if (bounds.isEmpty()) return flowOf(emptyList())
        val flows = bounds.map { b ->
            db.collection(Paths.BUSINESSES).orderBy("geohash").startAt(b.startHash).endAt(b.endHash)
                .limit(60).observe()
                .map { snap -> snap.documents.mapNotNull { it.toBusiness() } }
        }
        return combine(flows) { parts ->
            parts.toList().flatten()
                .distinctBy { it.id }
                // Prototype version 2 kinds (henna, nails, bridal, artisan) only while it's switched on.
                .filter { it.category.visible }
                .filter { biz ->
                    val loc = biz.location ?: return@filter false
                    GeoFireUtils.getDistanceBetween(FireGeo(loc.lat, loc.lng), FireGeo(center.lat, center.lng)) <= radiusM
                }
        }
    }

    override suspend fun saveBusiness(draft: BusinessDraft) {
        val ownerId = uid()
        val ref = db.business(ownerId)
        // Photos are compressed JPEG bytes kept in Firestore, so no paid file storage is needed.
        val photos = draft.photos.take(MAX_PHOTOS).map { p ->
            when (p) {
                is PhotoDraft.Saved -> Photo(p.photo.id, p.photo.bytes) to false
                is PhotoDraft.New -> Photo(UUID.randomUUID().toString(), compressor.compress(p.uri)) to true
            }
        }
        val thumbnail = photos.firstOrNull()?.first?.bytes?.let { compressor.compress(it, ImageCompressor.THUMB_SIDE) }
        val existing = ref.get().await()
        val removedIds = (existing.get("photoIds") as? List<*>).orEmpty().filterIsInstance<String>() - photos.map { it.first.id }.toSet()
        val geohash = GeoFireUtils.getGeoHashForLocation(FireGeo(draft.location.lat, draft.location.lng))
        val offset = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000
        val chairs = draft.chairs.coerceIn(1, 50)

        val public = mutableMapOf<String, Any?>(
            "ownerId" to ownerId,
            "name" to draft.name.trim(),
            "category" to draft.category.name,
            "address" to draft.address.trim(),
            "lat" to draft.location.lat,
            "lng" to draft.location.lng,
            "geohash" to geohash,
            "photoIds" to photos.map { it.first.id },
            "thumbnail" to thumbnail?.let { Blob.fromBytes(it) },
            "services" to draft.services.map { it.toMap() },
            "hours" to draft.hours.map { it.toMap() },
            "chairs" to chairs,
            "graceMinutes" to draft.graceMinutes.coerceIn(1, 15),
            "currency" to draft.currencyCode,
            "publicPhone" to if (draft.showPhonePublicly) draft.phone.trim() else null,
            "utcOffsetMinutes" to offset,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (!existing.exists()) {
            public += mapOf(
                "status" to BusinessStatus.CLOSED.name,
                "activeChairs" to chairs,
                "ratingSum" to 0,
                "ratingCount" to 0,
                "queue" to mapOf("dayKey" to 0, "lastNumber" to 0),
                "createdAt" to FieldValue.serverTimestamp(),
            )
        } else {
            val active = existing.getLong("activeChairs")?.toInt() ?: chairs
            public["activeChairs"] = active.coerceIn(1, chairs)
        }
        val private = mapOf(
            "ownerId" to ownerId,
            "ownerName" to draft.ownerName.trim(),
            "phone" to draft.phone.trim(),
            "showPhonePublicly" to draft.showPhonePublicly,
        )
        db.runBatch { batch ->
            batch.set(ref, public, SetOptions.merge())
            batch.set(db.collection(Paths.BUSINESS_PRIVATE).document(ownerId), private)
        }.await()
        // One write per photo keeps each request small.
        photos.filter { it.second }.forEach { (photo, _) ->
            ref.collection(Paths.PHOTOS).document(photo.id).set(mapOf(
                "data" to Blob.fromBytes(photo.bytes),
                "createdAt" to FieldValue.serverTimestamp(),
            )).await()
        }
        removedIds.forEach { ref.collection(Paths.PHOTOS).document(it).delete().await() }
    }

    override suspend fun photos(business: Business): List<Photo> = coroutineScope {
        business.photoIds.map { id ->
            async {
                runCatching { db.business(business.id).collection(Paths.PHOTOS).document(id).get().await() }
                    .getOrNull()?.getBlob("data")?.toBytes()?.let { Photo(id, it) }
            }
        }.awaitAll().filterNotNull()
    }

    override suspend fun setStatus(status: BusinessStatus) {
        db.business(uid()).update("status", status.name).await()
    }

    override suspend fun setActiveChairs(count: Int) {
        db.business(uid()).update("activeChairs", count).await()
    }

    override suspend fun setChairs(active: Int, total: Int) {
        val t = total.coerceIn(1, 50)
        db.business(uid()).update(mapOf("chairs" to t, "activeChairs" to active.coerceIn(1, t))).await()
    }

    override suspend fun saveLoyalty(every: Int, reward: String) {
        db.business(uid()).update(mapOf("loyaltyEvery" to every.coerceIn(0, 50), "loyaltyReward" to reward.trim().take(60))).await()
    }

    override suspend fun saveUpi(upiId: String) {
        db.business(uid()).update("upiId", upiId.trim().take(60).ifBlank { null }).await()
    }

    override suspend fun saveBookingSettings(on: Boolean, aheadDays: Int, seats: Int?, autoAccept: Boolean) {
        db.business(uid()).update(mapOf(
            "bookingOn" to on,
            "bookAheadDays" to aheadDays.coerceIn(1, com.sabil.qnow.domain.queue.BookingSlots.MAX_DAYS),
            "bookingSeats" to seats?.coerceIn(1, 50),
            "autoAccept" to autoAccept,
        )).await()
    }

    // ---- Gallery. Each photo: a small preview + who did it in gallery/{id}, the full photo in photos/{id}.

    private fun galleryOf(businessId: String) = db.business(businessId).collection(Paths.GALLERY)

    override suspend fun gallery(businessId: String, limit: Int): List<com.sabil.qnow.domain.model.GalleryPhoto> =
        galleryOf(businessId).orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .limit(limit.toLong()).get().await().documents.mapNotNull { it.toGalleryPhoto() }

    override fun observeMyGallery(): Flow<List<com.sabil.qnow.domain.model.GalleryPhoto>> =
        galleryOf(uid()).orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .limit(BusinessRepository.GALLERY_MAX.toLong()).observe()
            .map { snap -> snap.documents.mapNotNull { it.toGalleryPhoto() } }

    override suspend fun addGalleryPhoto(uri: android.net.Uri, staff: com.sabil.qnow.domain.model.Staff?, style: String) {
        val ref = db.business(uid())
        val id = "look-" + UUID.randomUUID().toString()
        val full = compressor.compress(uri)
        val thumb = compressor.compress(full, GALLERY_THUMB_SIDE)
        // Full photo first, so the preview never points at a photo that isn't there.
        ref.collection(Paths.PHOTOS).document(id).set(mapOf(
            "data" to Blob.fromBytes(full),
            "createdAt" to FieldValue.serverTimestamp(),
        )).await()
        galleryOf(ref.id).document(id).set(mapOf(
            "thumb" to Blob.fromBytes(thumb),
            "staffId" to staff?.id,
            "staffName" to staff?.name?.take(40),
            "style" to style.trim().take(40),
            "createdAt" to FieldValue.serverTimestamp(),
        )).await()
    }

    override suspend fun removeGalleryPhoto(photoId: String) {
        val ref = db.business(uid())
        galleryOf(ref.id).document(photoId).delete().await()
        ref.collection(Paths.PHOTOS).document(photoId).delete().await()
    }

    /** Each barber has at most 3 work photos (every photo is a read for each customer who looks). */
    override suspend fun addStaffPhoto(staffId: String, uri: android.net.Uri) {
        val ref = db.business(uid())
        val staff = ref.get().await().toBusiness()?.staff.orEmpty()
        val member = staff.firstOrNull { it.id == staffId } ?: return
        if (member.photoIds.size >= 3) return
        val photo = Photo("staff-" + UUID.randomUUID().toString(), compressor.compress(uri))
        ref.collection(Paths.PHOTOS).document(photo.id).set(mapOf(
            "data" to Blob.fromBytes(photo.bytes),
            "createdAt" to FieldValue.serverTimestamp(),
        )).await()
        saveStaff(staff.map { if (it.id == staffId) it.copy(photoIds = it.photoIds + photo.id) else it })
    }

    override suspend fun removeStaffPhoto(staffId: String, photoId: String) {
        val ref = db.business(uid())
        val staff = ref.get().await().toBusiness()?.staff.orEmpty()
        saveStaff(staff.map { if (it.id == staffId) it.copy(photoIds = it.photoIds - photoId) else it })
        ref.collection(Paths.PHOTOS).document(photoId).delete().await()
    }

    override suspend fun loadPhotos(businessId: String, ids: List<String>): List<Photo> = coroutineScope {
        ids.map { id ->
            async {
                runCatching { db.business(businessId).collection(Paths.PHOTOS).document(id).get().await() }
                    .getOrNull()?.getBlob("data")?.toBytes()?.let { Photo(id, it) }
            }
        }.awaitAll().filterNotNull()
    }

    override suspend fun saveStaff(staff: List<com.sabil.qnow.domain.model.Staff>) {
        db.business(uid()).update("staff", staff.take(20).map { it.toMap() }).await()
    }
}
