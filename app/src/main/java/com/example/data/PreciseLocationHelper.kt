package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import java.util.concurrent.atomic.AtomicBoolean

object PreciseLocationHelper {
    private const val GOOD_ACCURACY_METERS = 35f
    private const val REFINED_ACCURACY_METERS = 25f
    private const val CURRENT_FIX_DURATION_MS = 8_000L
    private const val REFINEMENT_TIMEOUT_MS = 7_000L
    private const val MAX_REFINEMENT_UPDATES = 4

    val LOCATION_PERMISSIONS: Array<String> = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    fun hasFineLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    fun hasCoarseLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    fun hasAnyLocationPermission(context: Context): Boolean =
        hasFineLocationPermission(context) || hasCoarseLocationPermission(context)

    fun selectBetterLocation(currentBest: Location?, candidate: Location?): Location? {
        if (candidate == null) return currentBest
        if (!candidate.latitude.isFinite() || !candidate.longitude.isFinite()) return currentBest
        if (currentBest == null) return candidate
        val candAcc = if (candidate.hasAccuracy() && candidate.accuracy > 0f) candidate.accuracy else Float.MAX_VALUE
        val bestAcc = if (currentBest.hasAccuracy() && currentBest.accuracy > 0f) currentBest.accuracy else Float.MAX_VALUE
        return if (candAcc <= bestAcc) candidate else currentBest
    }

    /**
     * Fetches a fresh, high-accuracy GPS fix rather than blindly returning a stale coarse lastLocation.
     * When ACCESS_FINE_LOCATION is granted and the initial fix is coarse (> 35m), runs a short
     * high-accuracy refinement window (up to 7s / 4 updates) and delivers the most accurate fix.
     */
    @SuppressLint("MissingPermission")
    fun fetchAccurateLocation(
        context: Context,
        fusedLocationClient: FusedLocationProviderClient,
        onSuccess: (Double, Double) -> Unit,
        onUnavailable: () -> Unit
    ) {
        if (!hasAnyLocationPermission(context)) {
            onUnavailable()
            return
        }

        val hasFine = hasFineLocationPermission(context)
        val delivered = AtomicBoolean(false)
        val mainHandler = Handler(Looper.getMainLooper())

        fun deliverSuccess(location: Location) {
            if (delivered.compareAndSet(false, true)) {
                onSuccess(location.latitude, location.longitude)
            }
        }

        fun deliverUnavailable() {
            if (delivered.compareAndSet(false, true)) {
                onUnavailable()
            }
        }

        fun fallbackToLastLocation(initialCandidate: Location?) {
            if (initialCandidate != null) {
                deliverSuccess(initialCandidate)
                return
            }
            try {
                fusedLocationClient.lastLocation
                    .addOnSuccessListener { last ->
                        if (last != null && last.latitude.isFinite() && last.longitude.isFinite()) {
                            deliverSuccess(last)
                        } else {
                            deliverUnavailable()
                        }
                    }
                    .addOnFailureListener {
                        deliverUnavailable()
                    }
            } catch (_: SecurityException) {
                deliverUnavailable()
            }
        }

        fun refineWithHighAccuracyUpdates(initialCandidate: Location?) {
            var bestLocation: Location? = initialCandidate
            var updateCount = 0
            lateinit var callback: LocationCallback

            val finishRefinement = Runnable {
                try {
                    fusedLocationClient.removeLocationUpdates(callback)
                } catch (_: Throwable) {
                }
                fallbackToLastLocation(bestLocation)
            }

            callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    if (delivered.get()) {
                        fusedLocationClient.removeLocationUpdates(this)
                        return
                    }
                    updateCount++
                    for (loc in result.locations) {
                        bestLocation = selectBetterLocation(bestLocation, loc)
                    }
                    val current = bestLocation
                    val reachedTargetAccuracy =
                        current != null && current.hasAccuracy() && current.accuracy in 0.1f..REFINED_ACCURACY_METERS
                    if (reachedTargetAccuracy || updateCount >= MAX_REFINEMENT_UPDATES) {
                        mainHandler.removeCallbacks(finishRefinement)
                        fusedLocationClient.removeLocationUpdates(this)
                        fallbackToLastLocation(bestLocation)
                    }
                }
            }

            val refinedRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000L)
                .setMinUpdateIntervalMillis(500L)
                .setGranularity(Granularity.GRANULARITY_FINE)
                .setMaxUpdates(MAX_REFINEMENT_UPDATES)
                .setDurationMillis(REFINEMENT_TIMEOUT_MS)
                .build()

            try {
                mainHandler.postDelayed(finishRefinement, REFINEMENT_TIMEOUT_MS + 250L)
                fusedLocationClient.requestLocationUpdates(
                    refinedRequest,
                    callback,
                    Looper.getMainLooper()
                ).addOnFailureListener {
                    mainHandler.removeCallbacks(finishRefinement)
                    fallbackToLastLocation(bestLocation)
                }
            } catch (_: SecurityException) {
                mainHandler.removeCallbacks(finishRefinement)
                deliverUnavailable()
            }
        }

        val currentRequest = CurrentLocationRequest.Builder()
            .setPriority(
                if (hasFine) Priority.PRIORITY_HIGH_ACCURACY
                else Priority.PRIORITY_BALANCED_POWER_ACCURACY
            )
            .setGranularity(Granularity.GRANULARITY_PERMISSION_LEVEL)
            .setMaxUpdateAgeMillis(if (hasFine) 5_000L else 30_000L)
            .setDurationMillis(CURRENT_FIX_DURATION_MS)
            .build()

        val tokenSource = CancellationTokenSource()
        try {
            fusedLocationClient.getCurrentLocation(currentRequest, tokenSource.token)
                .addOnSuccessListener { fresh ->
                    if (fresh != null &&
                        fresh.latitude.isFinite() &&
                        fresh.longitude.isFinite() &&
                        (!hasFine || (fresh.hasAccuracy() && fresh.accuracy in 0.1f..GOOD_ACCURACY_METERS))
                    ) {
                        deliverSuccess(fresh)
                    } else if (hasFine) {
                        refineWithHighAccuracyUpdates(fresh)
                    } else {
                        fallbackToLastLocation(fresh)
                    }
                }
                .addOnFailureListener {
                    if (hasFine) {
                        refineWithHighAccuracyUpdates(null)
                    } else {
                        fallbackToLastLocation(null)
                    }
                }
        } catch (_: SecurityException) {
            deliverUnavailable()
        }
    }
}
