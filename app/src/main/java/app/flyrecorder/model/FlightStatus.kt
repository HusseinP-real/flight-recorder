package app.flyrecorder.model

/** Flight status as stored in the database (by name). UI labels and icons live in StatusBadge. */
enum class FlightStatus { Scheduled, OnTime, Delayed, Boarding, EnRoute, Landed, Cancelled }
