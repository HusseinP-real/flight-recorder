package app.flyrecorder.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FlightDao {
    @Query("SELECT * FROM flights ORDER BY departureScheduled")
    fun observeAll(): Flow<List<FlightEntity>>

    @Query("SELECT * FROM flights WHERE id = :id")
    fun observe(id: Long): Flow<FlightEntity?>

    @Query("SELECT COUNT(*) FROM flights")
    suspend fun count(): Int

    @Insert
    suspend fun insert(flight: FlightEntity): Long

    @Insert
    suspend fun insertAll(flights: List<FlightEntity>)

    @Update
    suspend fun update(flight: FlightEntity)

    @Delete
    suspend fun delete(flight: FlightEntity)
}
