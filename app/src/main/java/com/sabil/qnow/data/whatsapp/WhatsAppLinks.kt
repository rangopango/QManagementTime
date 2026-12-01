package com.sabil.qnow.data.whatsapp

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * WhatsApp queue updates, the free way: the customer sends QNow one WhatsApp message (with a
 * one-time code), which opens WhatsApp's free 24-hour reply window. The QNow sender (a free
 * Cloudflare Worker, see tools/whatsapp) then messages them as their token moves.
 *
 * The app only writes the code and which token it belongs to. The phone number never passes
 * through the app or other customers: the sender learns it from the message the customer sends.
 */
@Singleton
class WhatsAppLinks @Inject constructor(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
) {
    /** QNow's WhatsApp number (digits only), or null while WhatsApp updates aren't set up. */
    suspend fun number(): String? = runCatching {
        db.document("settings/whatsapp").get().await().getString("number")
            ?.filter { it.isDigit() }?.takeIf { it.length >= 8 }
    }.getOrNull()

    /** Creates a one-time code for this token and returns it. */
    suspend fun createLink(businessId: String, tokenId: String): String {
        val uid = auth.currentUser?.uid ?: error("Not signed in")
        val code = (1..8).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("")
        db.collection("waLinks").document(code).set(
            mapOf("uid" to uid, "businessId" to businessId, "tokenId" to tokenId, "createdAt" to FieldValue.serverTimestamp()),
        ).await()
        return code
    }

    private companion object {
        // No 0/O or 1/I so codes are easy to read.
        const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = SecureRandom()
    }
}
