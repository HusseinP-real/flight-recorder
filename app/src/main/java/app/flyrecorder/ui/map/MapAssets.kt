package app.flyrecorder.ui.map

import android.content.Context
import app.flyrecorder.data.CountryShapes

/** Country outlines read once per process and shared by the Map tab and the year in review. */
object MapAssets {
    @Volatile private var countries: CountryShapes? = null

    /** Blocking: call off the main thread. */
    fun countries(context: Context): CountryShapes =
        countries ?: synchronized(this) {
            countries ?: CountryShapes.read(context.assets.open("countries.bin")).also { countries = it }
        }
}
