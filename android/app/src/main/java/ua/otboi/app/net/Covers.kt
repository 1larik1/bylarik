package ua.otboi.app.net

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Обложки песен и плейлистов: маленький квадрат, хранится в кеше приложения. */
object Covers {
    private const val SIDE = 176
    private const val MAX_BYTES = 3_000_000
    private val memory = LruCache<String, ImageBitmap>(80)

    fun cached(url: String): ImageBitmap? = if (url.isBlank()) null else memory.get(url)

    suspend fun load(ctx: Context, url: String): ImageBitmap? {
        if (!url.startsWith("https://")) return null
        memory.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(ctx.cacheDir, "covers").apply { mkdirs() }
                val file = File(dir, name(url))
                val bmp = if (file.exists()) {
                    BitmapFactory.decodeFile(file.path)
                } else {
                    square(download(url))?.also { b -> file.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) } }
                }
                bmp?.asImageBitmap()?.also { memory.put(url, it) }
            }.getOrNull()
        }
    }

    private fun name(url: String): String =
        MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) } + ".jpg"

    private fun download(url: String): ByteArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        try {
            if (conn.responseCode !in 200..299) return ByteArray(0)
            val out = ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val buf = ByteArray(16_384)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_BYTES) return ByteArray(0)
                }
            }
            return out.toByteArray()
        } finally {
            conn.disconnect()
        }
    }

    /** Середина картинки квадратом: у YouTube обложка лежит по центру широкого кадра. */
    private fun square(bytes: ByteArray): Bitmap? {
        if (bytes.isEmpty()) return null
        val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val side = minOf(src.width, src.height)
        val cut = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        return if (side == SIDE) cut else Bitmap.createScaledBitmap(cut, SIDE, SIDE, true)
    }
}
