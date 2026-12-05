package app.flyrecorder.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import app.flyrecorder.model.Cabin
import app.flyrecorder.model.FlightStatus
import app.flyrecorder.model.TripPurpose
import java.time.Instant

class Converters {
    @TypeConverter fun instantToMillis(value: Instant?): Long? = value?.toEpochMilli()
    @TypeConverter fun millisToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)
    @TypeConverter fun statusToName(value: FlightStatus): String = value.name
    @TypeConverter fun nameToStatus(value: String): FlightStatus =
        FlightStatus.entries.firstOrNull { it.name == value } ?: FlightStatus.Scheduled
    @TypeConverter fun cabinToName(value: Cabin?): String? = value?.name
    @TypeConverter fun nameToCabin(value: String?): Cabin? = Cabin.entries.firstOrNull { it.name == value }
    @TypeConverter fun purposeToName(value: TripPurpose?): String? = value?.name
    @TypeConverter fun nameToPurpose(value: String?): TripPurpose? = TripPurpose.entries.firstOrNull { it.name == value }
}

@Database(
    entities = [FlightEntity::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@TypeConverters(Converters::class)
abstract class FlyDatabase : RoomDatabase() {
    abstract fun flightDao(): FlightDao

    companion object {
        fun create(context: Context): FlyDatabase =
            Room.databaseBuilder(context, FlyDatabase::class.java, "flyrecorder.db").build()
    }
}
