package app.flyrecorder.data.brand

import android.content.Context
import android.graphics.Bitmap
import androidx.palette.graphics.Palette
import app.flyrecorder.ui.components.airlineLogoUrl
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * An airline's brand colour: the hand-made table first, then the main colour of its logo (androidx
 * Palette), remembered per IATA code so each logo is looked at once. Null when there's no colour
 * (no logo, or a failed load; a failed load is not remembered, so it's tried again next time).
 */
class AirlineColors(private val context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("airline_colours", Context.MODE_PRIVATE)
    private val mutex = Mutex()

    /** What's known without loading anything: the table or an earlier logo pick (0 = the logo had none). */
    fun known(iata: String): Int? {
        val code = iata.uppercase()
        AirlineBrandColors[code]?.let { return it }
        return if (prefs.contains(code)) prefs.getInt(code, 0).takeIf { it != 0 } else null
    }

    suspend fun seed(iata: String): Int? {
        val code = iata.uppercase()
        if (code.length != 2) return null
        AirlineBrandColors[code]?.let { return it }
        return mutex.withLock {
            if (prefs.contains(code)) return@withLock prefs.getInt(code, 0).takeIf { it != 0 }
            val bitmap = loadLogo(code) ?: return@withLock null
            val picked = withContext(Dispatchers.Default) { pick(bitmap) }
            prefs.edit().putInt(code, picked ?: 0).apply()
            picked
        }
    }

    private suspend fun loadLogo(code: String): Bitmap? {
        val request = ImageRequest.Builder(context)
            .data(airlineLogoUrl(code, 128))
            .allowHardware(false)
            .build()
        val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return null
        return result.image.toBitmap()
    }

    /** The logo's most vivid colour, else its most common one; white backgrounds are ignored. */
    private fun pick(bitmap: Bitmap): Int? {
        val palette = Palette.from(bitmap)
            .clearFilters()
            .addFilter { _, hsl -> hsl[2] in 0.08f..0.92f } // not near-white or near-black
            .generate()
        val swatch = palette.vibrantSwatch ?: palette.darkVibrantSwatch ?: palette.dominantSwatch
        return swatch?.rgb
    }
}
