package ua.otboi.app.alarm

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import ua.otboi.app.data.Alarm
import ua.otboi.app.data.AppSettings
import ua.otboi.app.data.Fmt
import ua.otboi.app.data.Live
import ua.otboi.app.data.Status
import ua.otboi.app.data.Store
import ua.otboi.app.data.Wear
import ua.otboi.app.i18n.En
import ua.otboi.app.i18n.Strings
import ua.otboi.app.i18n.T
import kotlin.math.roundToInt

/**
 * Голос при звонке: встроенный синтез речи Android. Интернет не нужен (если голос для языка скачан).
 * Говорит на языке приложения; если на телефоне нет такого голоса — по-английски.
 */
class Voice(ctx: Context) {
    companion object {
        private const val TAG = "bylarik-voice"

        fun log(msg: String) {
            try {
                Log.i(TAG, msg)
            } catch (_: Throwable) {
            }
        }
    }

    /** Что умеет телефон: язык приложения, только английский или ничего. */
    enum class Support { APP_LANGUAGE, ENGLISH_ONLY, NONE }

    private val ready = CompletableDeferred<Boolean>()
    private var tts: TextToSpeech? = try {
        TextToSpeech(ctx.applicationContext) { status -> ready.complete(status == TextToSpeech.SUCCESS) }
    } catch (_: Exception) {
        ready.complete(false)
        null
    }

    private suspend fun awaitReady(): TextToSpeech? {
        val ok = withTimeoutOrNull(8_000L) { ready.await() } ?: false
        if (!ok) log("text-to-speech not ready (no engine or it failed to start)")
        return if (ok) tts else null
    }

    private fun available(t: TextToSpeech, s: Strings): Boolean = try {
        t.isLanguageAvailable(s.locale) >= TextToSpeech.LANG_AVAILABLE
    } catch (_: Exception) {
        false
    }

    /** Язык, на котором реально можно говорить. */
    suspend fun language(): Strings? {
        val t = awaitReady() ?: return null
        val lang = when {
            available(t, T) -> T
            available(t, En) -> En
            else -> null
        }
        log("engine ${try { t.defaultEngine } catch (_: Exception) { "?" }}, app ${T.code}, voice ${lang?.code ?: "none"}")
        return lang
    }

    suspend fun support(): Support {
        val lang = language() ?: return Support.NONE
        return if (lang === T) Support.APP_LANGUAGE else Support.ENGLISH_ONLY
    }

    /** Сказать фразу и дождаться конца. alarm = true — на громкости будильника (слышно и в беззвучном). */
    suspend fun say(text: String, lang: Strings, alarm: Boolean): Boolean {
        val t = awaitReady() ?: return false
        return try {
            t.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(if (alarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            t.language = lang.locale
            t.setSpeechRate(0.95f)
            val done = CompletableDeferred<Boolean>()
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    done.complete(true)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    done.complete(false)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    done.complete(false)
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    done.complete(false)
                }
            })
            val r = t.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), "bylarik-" + System.nanoTime())
            if (r != TextToSpeech.SUCCESS) {
                log("speak() failed: $r")
                return false
            }
            val ok = withTimeoutOrNull(90_000L) { done.await() } ?: false
            log("spoke (${lang.code}, ok=$ok): $text")
            ok
        } catch (e: Exception) {
            log("error: ${e.javaClass.simpleName}")
            false
        }
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    fun shutdown() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }
}

/** Что сказать при звонке. Собирается заново перед каждым разом: время и погода меняются. */
object VoiceText {
    /**
     * lang — язык голоса. reason — готовая фраза причины звонка («Отбой был в 06:40. Пора вставать.»);
     * её говорим, только если голос на языке приложения, иначе статус тревоги строим сами.
     */
    fun build(lang: Strings, s: AppSettings, alarm: Alarm?, reason: String?, now: Long = System.currentTimeMillis()): String {
        val hour = Fmt.zoned(now).hour
        val parts = ArrayList<String>()
        parts += lang.vGreeting(hour)
        parts += lang.vNow(Fmt.hm(now))
        if (alarm != null && alarm.label.isNotBlank()) parts += lang.vLabel(alarm.label)

        if (s.voiceAlert) {
            if (lang === T && !reason.isNullOrBlank()) {
                parts += reason
            } else {
                val r = Store.reading.value
                val fresh = r != null && r.status != Status.UNKNOWN && now - r.at < 30 * 60_000L
                when {
                    !fresh -> {}
                    Live.isAlertForMe(r, s) -> parts += lang.vAlertNow
                    r!!.status == Status.PARTIAL -> parts += lang.vAlertNear
                    else -> parts += lang.vNoAlert
                }
            }
        }

        if (s.voiceWeather && s.weather) {
            val w = Store.weather.value
            if (w != null && w.stateId == s.stateId) {
                parts += lang.vWeather(
                    lang.vTemp(w.temp.roundToInt()),
                    lang.vTemp(w.feels.roundToInt()),
                    lang.weatherCode(w.code).lowercase(lang.locale),
                )
                // Совет, что надеть, собран на языке приложения — говорим его, только если голос на нём же.
                if (lang === T) parts += Wear.advice(w, hour)
            }
        }

        if (s.voiceNote && alarm != null && alarm.note.isNotBlank()) parts += lang.vNote(alarm.note)
        // Каждая часть — отдельное предложение: где нет точки в конце, ставим.
        return parts.map { it.trim() }.filter { it.isNotEmpty() }
            .joinToString(" ") { if (it.last() in ".!?") it else "$it." }
    }
}
