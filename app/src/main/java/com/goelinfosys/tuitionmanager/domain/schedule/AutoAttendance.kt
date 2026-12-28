package com.goelinfosys.tuitionmanager.domain.schedule

import java.time.LocalTime
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class Place(val lat: Double, val lng: Double)

data class Fix(val lat: Double, val lng: Double, val accuracyMetres: Float)

/** A planned or marked class today, with the student's saved place if there is one, and the times already saved (BR-39). */
data class AutoCandidate(val dayClass: DayClass, val place: Place?, val arrived: LocalTime? = null, val left: LocalTime? = null)

/**
 * BR-10 to BR-12. Auto attendance marks a class "held" only when:
 * - the class is scheduled for now (from [graceStartMinutes] after start until its end),
 * - it is not marked yet (a teacher's mark always wins),
 * - the student has a saved place and the phone is within [radiusMetres] of it.
 * A visit with no class at that time (a birthday party) matches nothing and marks nothing.
 * Two students at the same place are told apart by their own class times.
 */
object AutoAttendance {
    const val DEFAULT_RADIUS_METRES = 150.0
    const val GRACE_START_MINUTES = 5L

    fun toMark(
        now: LocalTime,
        fix: Fix,
        candidates: List<AutoCandidate>,
        radiusMetres: Double = DEFAULT_RADIUS_METRES,
        graceStartMinutes: Long = GRACE_START_MINUTES,
    ): List<DayClass> {
        // A poor fix (worse than the radius) is not trusted.
        if (fix.accuracyMetres > radiusMetres) return emptyList()
        return candidates.filter { c ->
            val dc = c.dayClass
            val place = c.place ?: return@filter false
            dc.status == null &&
                !now.isBefore(dc.start.plusMinutes(graceStartMinutes)) &&
                now.isBefore(dc.end) &&
                distanceMetres(place.lat, place.lng, fix.lat, fix.lng) <= radiusMetres
        }.map { it.dayClass }
    }

    /** Haversine distance in metres. */
    fun distanceMetres(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        return 2 * r * asin(sqrt(a))
    }
}
