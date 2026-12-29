package com.rigtex.nav

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.CopyOnWriteArraySet

object NavigationStateHolder {

    data class Snapshot(
        val listenerConnected: Boolean = false,
        val keepAliveRunning: Boolean = false,
        val heartbeatCount: Int = 0,
        val isNavigating: Boolean = false,
        val direction: DirectionArt.Type = DirectionArt.Type.DEFAULT,
        val distance: String? = null,
        val distanceMeters: Int? = null,
        val road: String = "",
        val etaSummary: String = "",
        val formattedTitle: String = "",
        val formattedArt: String = "",
        val formattedRoad: String = "",
        val formattedEta: String = "",
        val lastUpdatedElapsedMs: Long = 0L,
        val lastForwardedElapsedMs: Long = 0L,
        val forwardedCount: Int = 0,
        val deliveryNote: String = ""
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<(Snapshot) -> Unit>()

    @Volatile
    private var current: Snapshot = Snapshot()

    fun getSnapshot(): Snapshot = current

    fun addListener(listener: (Snapshot) -> Unit) {
        listeners.add(listener)
        val snap = current
        mainHandler.post { listener(snap) }
    }

    fun removeListener(listener: (Snapshot) -> Unit) {
        listeners.remove(listener)
    }

    fun setListenerConnected(connected: Boolean) {
        update {
            if (connected) {
                copy(listenerConnected = true)
            } else {
                copy(
                    listenerConnected = false,
                    isNavigating = false,
                    deliveryNote = ""
                )
            }
        }
    }

    fun setKeepAliveRunning(running: Boolean) {
        update { copy(keepAliveRunning = running) }
    }

    fun onKeepAliveHeartbeat() {
        val next = current.copy(
            keepAliveRunning = true,
            heartbeatCount = current.heartbeatCount + 1
        )
        current = next
    }

    fun onNavigationTick(
        direction: DirectionArt.Type,
        distance: String?,
        distanceMeters: Int?,
        road: String,
        etaSummary: String,
        formatted: DirectionArt.FormattedNav,
        forwardedToBand: Boolean,
        deliveryNote: String
    ) {
        val now = SystemClock.elapsedRealtime()
        update {
            copy(
                listenerConnected = true,
                isNavigating = true,
                direction = direction,
                distance = distance,
                distanceMeters = distanceMeters,
                road = road,
                etaSummary = etaSummary,
                formattedTitle = formatted.title,
                formattedArt = formatted.art,
                formattedRoad = formatted.shortRoad,
                formattedEta = formatted.shortEta,
                lastUpdatedElapsedMs = now,
                lastForwardedElapsedMs = if (forwardedToBand) now else lastForwardedElapsedMs,
                forwardedCount = if (forwardedToBand) forwardedCount + 1 else forwardedCount,
                deliveryNote = deliveryNote
            )
        }
    }

    fun refreshFormatting(style: DirectionArt.Style, showEta: Boolean) {
        val snap = current
        if (!snap.isNavigating) return
        val formatted = DirectionArt.formatParts(
            style = style,
            distance = snap.distance,
            direction = snap.direction,
            roadOrDetail = snap.road,
            etaSummary = if (showEta) snap.etaSummary else ""
        )
        update {
            copy(
                formattedTitle = formatted.title,
                formattedArt = formatted.art,
                formattedRoad = formatted.shortRoad,
                formattedEta = formatted.shortEta
            )
        }
    }

    fun clearNavigation() {
        update {
            copy(
                isNavigating = false,
                direction = DirectionArt.Type.DEFAULT,
                distance = null,
                distanceMeters = null,
                road = "",
                etaSummary = "",
                formattedTitle = "",
                formattedArt = "",
                formattedRoad = "",
                formattedEta = "",
                lastUpdatedElapsedMs = 0L,
                deliveryNote = ""
            )
        }
    }

    private fun update(transform: Snapshot.() -> Snapshot) {
        val next = current.transform()
        current = next
        mainHandler.post {
            for (listener in listeners) {
                listener(next)
            }
        }
    }
}
