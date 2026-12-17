package com.fmz.droproute.domain.optimizer

import com.fmz.droproute.data.local.StopEntity
import com.fmz.droproute.data.local.needsPin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class OptimizedRouteResult(
    val orderedStops: List<StopEntity>,
    val totalDistanceKm: Double,
    val unpinnedCount: Int
)

/**
 * On-device delivery route optimizer using Haversine distance,
 * Nearest Neighbor construction, and 2-opt local search refinement.
 *
 * Easily handles 50-150+ courier stops in milliseconds offline.
 */
object RouteOptimizer {

    private const val EARTH_RADIUS_KM = 6371.0088
    private const val EPSILON_KM = 1e-6
    private const val MAX_TWO_OPT_PASSES = 64

    fun haversineDistanceKm(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        if (lat1 == lat2 && lon1 == lon2) return 0.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val a = sin(dLat / 2.0).pow(2) +
            cos(rLat1) * cos(rLat2) * sin(dLon / 2.0).pow(2)
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return EARTH_RADIUS_KM * c
    }

    fun optimize(
        startLat: Double,
        startLng: Double,
        stops: List<StopEntity>,
        returnToStart: Boolean = false
    ): OptimizedRouteResult {
        if (stops.isEmpty()) {
            return OptimizedRouteResult(
                orderedStops = emptyList(),
                totalDistanceKm = 0.0,
                unpinnedCount = 0
            )
        }

        val (unpinned, pinned) = stops.partition { it.needsPin }
        if (pinned.isEmpty()) {
            val renumbered = unpinned.mapIndexed { idx, stop ->
                stop.copy(sequenceOrder = idx + 1)
            }
            return OptimizedRouteResult(
                orderedStops = renumbered,
                totalDistanceKm = 0.0,
                unpinnedCount = unpinned.size
            )
        }

        // Precompute distance matrix where index 0 = start (rider GPS), 1..n = pinned stops
        val n = pinned.size
        val lats = DoubleArray(n + 1).apply {
            this[0] = startLat
            for (i in 0 until n) this[i + 1] = pinned[i].latitude
        }
        val lngs = DoubleArray(n + 1).apply {
            this[0] = startLng
            for (i in 0 until n) this[i + 1] = pinned[i].longitude
        }

        val dist = Array(n + 1) { i ->
            DoubleArray(n + 1) { j ->
                if (i == j) 0.0 else haversineDistanceKm(lats[i], lngs[i], lats[j], lngs[j])
            }
        }

        // Step 1: Nearest Neighbor tour starting from node 0
        val tour = buildNearestNeighborTour(n, dist)

        // Step 2: 2-opt local improvement
        if (tour.size >= 2) {
            improveWithTwoOpt(tour, dist, returnToStart)
        }

        // Compute total route distance
        val totalDistance = calculateTourDistance(tour, dist, returnToStart)

        // Combine optimized pinned stops first, followed by "Pin needed" stops at the tail
        val orderedPinned = tour.map { nodeIdx -> pinned[nodeIdx - 1] }
        val combined = (orderedPinned + unpinned).mapIndexed { index, stop ->
            stop.copy(sequenceOrder = index + 1)
        }

        return OptimizedRouteResult(
            orderedStops = combined,
            totalDistanceKm = totalDistance,
            unpinnedCount = unpinned.size
        )
    }

    private fun buildNearestNeighborTour(n: Int, dist: Array<DoubleArray>): IntArray {
        val visited = BooleanArray(n + 1)
        val tour = IntArray(n)
        var current = 0

        for (step in 0 until n) {
            var nearest = -1
            var bestDist = Double.MAX_VALUE
            for (candidate in 1..n) {
                if (!visited[candidate]) {
                    val d = dist[current][candidate]
                    if (d < bestDist) {
                        bestDist = d
                        nearest = candidate
                    }
                }
            }
            visited[nearest] = true
            tour[step] = nearest
            current = nearest
        }
        return tour
    }

    /**
     * In-place 2-opt refinement on node indices [tour[0], ..., tour[m-1]],
     * anchored at start node 0 (and optionally returning to node 0).
     */
    private fun improveWithTwoOpt(
        tour: IntArray,
        dist: Array<DoubleArray>,
        returnToStart: Boolean
    ) {
        val m = tour.size
        var improved = true
        var passes = 0

        while (improved && passes < MAX_TWO_OPT_PASSES) {
            improved = false
            passes++

            for (i in 0 until m - 1) {
                val prevNode = if (i == 0) 0 else tour[i - 1]
                val nodeI = tour[i]

                for (k in i + 1 until m) {
                    val nodeK = tour[k]
                    val nextNode = when {
                        k < m - 1 -> tour[k + 1]
                        returnToStart -> 0
                        else -> -1
                    }

                    val currentCost = dist[prevNode][nodeI] +
                        if (nextNode >= 0) dist[nodeK][nextNode] else 0.0
                    val swappedCost = dist[prevNode][nodeK] +
                        if (nextNode >= 0) dist[nodeI][nextNode] else 0.0

                    if (swappedCost + EPSILON_KM < currentCost) {
                        reverseSegment(tour, i, k)
                        improved = true
                        break
                    }
                }
                if (improved) break
            }
        }
    }

    private fun reverseSegment(arr: IntArray, start: Int, end: Int) {
        var l = start
        var r = end
        while (l < r) {
            val tmp = arr[l]
            arr[l] = arr[r]
            arr[r] = tmp
            l++
            r--
        }
    }

    private fun calculateTourDistance(
        tour: IntArray,
        dist: Array<DoubleArray>,
        returnToStart: Boolean
    ): Double {
        if (tour.isEmpty()) return 0.0
        var total = dist[0][tour[0]]
        for (i in 0 until tour.size - 1) {
            total += dist[tour[i]][tour[i + 1]]
        }
        if (returnToStart) {
            total += dist[tour.last()][0]
        }
        return total
    }
}
