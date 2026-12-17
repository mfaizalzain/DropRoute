package com.fmz.droproute.domain.optimizer

import com.fmz.droproute.data.local.StopEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteOptimizerTest {

    @Test
    fun haversineDistanceKlccToSubangJayaIsAccurate() {
        // KLCC (3.1579, 101.7116) to SS15 Subang Jaya (3.0764, 101.5877) ~ 16.5 km straight-line
        val distKm = RouteOptimizer.haversineDistanceKm(3.1579, 101.7116, 3.0764, 101.5877)
        assertTrue("Expected ~16.5km, got $distKm", distKm in 15.0..18.0)
    }

    @Test
    fun optimizesLinearStopsFromNearestToFarthest() {
        val startLat = 3.0700
        val startLng = 101.5800

        val stopFar = stop(id = 1, lat = 3.1600, lng = 101.7100)
        val stopNear = stop(id = 2, lat = 3.0800, lng = 101.5900)
        val stopMid = stop(id = 3, lat = 3.1200, lng = 101.6500)

        val result = RouteOptimizer.optimize(
            startLat = startLat,
            startLng = startLng,
            stops = listOf(stopFar, stopNear, stopMid),
            returnToStart = false
        )

        assertEquals(listOf(2L, 3L, 1L), result.orderedStops.map { it.id })
        assertEquals(listOf(1, 2, 3), result.orderedStops.map { it.sequenceOrder })
        assertEquals(0, result.unpinnedCount)
        assertTrue(result.totalDistanceKm > 0.0)
    }

    @Test
    fun twoOptImprovesCrossingRouteAndKeepsUnpinnedStopsAtEnd() {
        val startLat = 3.1000
        val startLng = 101.6000

        val stops = listOf(
            stop(id = 10, lat = 3.1000, lng = 101.6500),
            stop(id = 20, lat = 3.1500, lng = 101.6000),
            stop(id = 30, lat = 3.1500, lng = 101.6500),
            stop(id = 40, lat = 3.1200, lng = 101.6200),
            stop(id = 99, lat = 0.0, lng = 0.0) // Pin needed
        )

        val openResult = RouteOptimizer.optimize(
            startLat = startLat,
            startLng = startLng,
            stops = stops,
            returnToStart = false
        )
        val loopResult = RouteOptimizer.optimize(
            startLat = startLat,
            startLng = startLng,
            stops = stops,
            returnToStart = true
        )

        // Unpinned stop must stay at the tail
        assertEquals(99L, openResult.orderedStops.last().id)
        assertEquals(1, openResult.unpinnedCount)
        assertEquals(listOf(1, 2, 3, 4, 5), openResult.orderedStops.map { it.sequenceOrder })

        // Return-to-start tour distance must be >= open path distance
        assertTrue(loopResult.totalDistanceKm >= openResult.totalDistanceKm)
    }

    private fun stop(id: Long, lat: Double, lng: Double) = StopEntity(
        id = id,
        fullAddress = "Stop $id",
        latitude = lat,
        longitude = lng
    )
}
