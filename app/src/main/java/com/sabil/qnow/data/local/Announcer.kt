package com.sabil.qnow.data.local

import android.content.Context
import android.speech.tts.TextToSpeech
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Calls token numbers out loud in the shop ("Token number 13, please come") in the app's
 * language, so staff who can't read never have to look at the screen. Uses the phone's own
 * text-to-speech: free and works offline. Falls back to English if the language isn't installed.
 */
@Singleton
class Announcer @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settings: AppSettings,
) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private val pending = mutableListOf<Int>()
    @Volatile private var voiceOn = true
    @Volatile private var language = AppLanguage.EN

    init {
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
        scope.launch { settings.voiceCalls.collect { voiceOn = it } }
        scope.launch { settings.language.collect { language = it } }
    }

    private fun ensure() {
        if (tts != null) return
        tts = TextToSpeech(context) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                pending.toList().forEach(::speakNow); pending.clear()
                pendingSpeech.toList().forEach { it() }; pendingSpeech.clear()
            }
        }
    }

    private val handled = mutableSetOf<String>()

    /**
     * Called with the tokens now in a chair. The first time (screen just opened) they're only
     * remembered; after that each newly called token is announced once, even if two screens watch.
     */
    @Synchronized
    fun onServing(tokens: List<Pair<String, Int>>, firstLook: Boolean) {
        tokens.forEach { (id, number) -> if (handled.add(id) && !firstLook) call(number) }
    }

    /** Announces one token number. Does nothing if the owner turned voice calls off. */
    fun call(number: Int) {
        // Bookings have no number (0); the barber calls them by name.
        if (!enabled() || number <= 0) return
        ensure()
        if (ready) speakNow(number) else pending += number
    }

    fun enabled(): Boolean = voiceOn

    private fun speakNow(number: Int) {
        val engine = tts ?: return
        val (locale, text) = phrase(language, number)
        val ok = engine.setLanguage(locale)
        val usable = ok != TextToSpeech.LANG_MISSING_DATA && ok != TextToSpeech.LANG_NOT_SUPPORTED
        if (!usable) engine.setLanguage(Locale.ENGLISH)
        val say = if (usable) text else english(number)
        // Said twice: shops are noisy.
        engine.speak(say, TextToSpeech.QUEUE_ADD, null, "call-$number-a")
        engine.speak(say, TextToSpeech.QUEUE_ADD, null, "call-$number-b")
    }

    /**
     * "New booking request" said out loud on the shop's device, so a barber who can't read knows to
     * open the Bookings tab (the one with the red ❗).
     */
    fun sayBookingRequest() {
        if (!enabled()) return
        ensure()
        val (locale, text) = when (language) {
            AppLanguage.HI -> Locale("hi", "IN") to "नई बुकिंग आई है। बुकिंग देखिए।"
            AppLanguage.BN -> Locale("bn", "IN") to "নতুন বুকিং এসেছে। বুকিং দেখুন।"
            AppLanguage.AS -> Locale("as", "IN") to "নতুন বুকিং আহিছে। বুকিং চাওক।"
            else -> Locale("en", "IN") to "New booking request. Please check bookings."
        }
        val speak = {
            val engine = tts
            if (engine != null) {
                val ok = engine.setLanguage(locale)
                val usable = ok != TextToSpeech.LANG_MISSING_DATA && ok != TextToSpeech.LANG_NOT_SUPPORTED
                if (!usable) engine.setLanguage(Locale.ENGLISH)
                engine.speak(if (usable) text else "New booking request. Please check bookings.", TextToSpeech.QUEUE_ADD, null, "request-${System.nanoTime()}")
            }
        }
        if (ready) speak() else pendingSpeech += speak
    }

    private val pendingSpeech = mutableListOf<() -> Unit>()

    private fun english(n: Int) = "Token number $n, please come."

    private fun phrase(lang: AppLanguage, n: Int): Pair<Locale, String> = when (lang) {
        AppLanguage.HI -> Locale("hi", "IN") to "टोकन नंबर $n, कृपया आइए।"
        AppLanguage.BN -> Locale("bn", "IN") to "টোকেন নম্বর $n, অনুগ্রহ করে আসুন।"
        AppLanguage.MR -> Locale("mr", "IN") to "टोकन नंबर $n, कृपया या."
        AppLanguage.GU -> Locale("gu", "IN") to "ટોકન નંબર $n, કૃપા કરીને આવો."
        AppLanguage.PA -> Locale("pa", "IN") to "ਟੋਕਨ ਨੰਬਰ $n, ਕਿਰਪਾ ਕਰਕੇ ਆਓ।"
        AppLanguage.TA -> Locale("ta", "IN") to "டோக்கன் எண் $n, தயவுசெய்து வாருங்கள்."
        AppLanguage.TE -> Locale("te", "IN") to "టోకెన్ నంబర్ $n, దయచేసి రండి."
        AppLanguage.KN -> Locale("kn", "IN") to "ಟೋಕನ್ ಸಂಖ್ಯೆ $n, ದಯವಿಟ್ಟು ಬನ್ನಿ."
        AppLanguage.ML -> Locale("ml", "IN") to "ടോക്കൺ നമ്പർ $n, ദയവായി വരൂ."
        AppLanguage.UR -> Locale("ur", "IN") to "ٹوکن نمبر $n، براہ کرم تشریف لائیں۔"
        AppLanguage.OR -> Locale("or", "IN") to "ଟୋକେନ ନମ୍ବର $n, ଦୟାକରି ଆସନ୍ତୁ।"
        AppLanguage.AS -> Locale("as", "IN") to "টোকেন নম্বৰ $n, অনুগ্ৰহ কৰি আহক।"
        AppLanguage.NE -> Locale("ne", "NP") to "टोकन नम्बर $n, कृपया आउनुहोस्।"
        else -> Locale("en", "IN") to english(n)
    }
}
