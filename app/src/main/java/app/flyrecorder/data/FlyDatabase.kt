package app.flyrecorder.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import app.flyrecorder.model.FlightStatus
import java.time.Instant

class Converters {
    @TypeConverter fun instantToMillis(value: Instant?): Long? = value?.toEpochMilli()
    @TypeConverter fun millisToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)
    @TypeConverter fun statusToName(value: FlightStatus): String = value.name
    @TypeConverter fun nameToStatus(value: String): FlightStatus =
        FlightStatus.entries.firstOrNull { it.name == value } ?: FlightStatus.Scheduled
}

@Database(entities = [FlightEntity::class], version = 1, exportSchema = true)
@TypeConverters(Converters::class)
abstract class FlyDatabase : RoomDatabase() {
    abstract fun flightDao(): FlightDao

    companion object {
        fun create(context: Context): FlyDatabase =
            Room.databaseBuilder(context, FlyDatabase::class.java, "flyrecorder.db").build()
    }
}
