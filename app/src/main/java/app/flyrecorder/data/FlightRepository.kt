package app.flyrecorder.data

import kotlinx.coroutines.flow.Flow

class FlightRepository(private val dao: FlightDao) {
    val flights: Flow<List<FlightEntity>> = dao.observeAll()

    fun flight(id: Long): Flow<FlightEntity?> = dao.observe(id)

    suspend fun add(flight: FlightEntity): Long = dao.insert(flight)

    suspend fun addAll(flights: List<FlightEntity>) = dao.insertAll(flights)

    suspend fun update(flight: FlightEntity) = dao.update(flight)

    suspend fun delete(flight: FlightEntity) = dao.delete(flight)

    /** Debug builds only: fill an empty logbook with sample Australian flights. */
    suspend fun seedIfEmpty(sample: () -> List<FlightEntity>) {
        if (dao.count() == 0) dao.insertAll(sample())
    }
}
