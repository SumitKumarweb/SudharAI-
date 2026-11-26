package com.sudharai.app.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** App-wide session events (blocked, moved device, logged out) observed by the nav host. */
object SessionEvents {
    sealed interface Event {
        data object Blocked : Event
        data object SessionMoved : Event
        data object LoggedOut : Event
    }
    private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 4)
    val events: SharedFlow<Event> = _events
    fun emit(e: Event) { _events.tryEmit(e) }
}

object DeviceInfo {
    val name: String
        get() {
            val m = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
            return if (Build.MODEL.startsWith(Build.MANUFACTURER, ignoreCase = true)) Build.MODEL else "$m ${Build.MODEL}"
        }
}

class ConnectivityObserver(context: Context) {
    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun isOnline(): Boolean {
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    val online: Flow<Boolean> = callbackFlow {
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { trySend(true) }
            override fun onLost(network: Network) { trySend(isOnline()) }
        }
        trySend(isOnline())
        cm.registerNetworkCallback(
            NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), cb
        )
        awaitClose { cm.unregisterNetworkCallback(cb) }
    }.distinctUntilChanged()
}

/** Exam codes shared with the backend. */
object Exams {
    const val SSC_CGL = "SSC_CGL"
    const val SSC_CHSL = "SSC_CHSL"
    fun label(code: String?): String = when (code) {
        SSC_CGL -> "SSC CGL"
        SSC_CHSL -> "SSC CHSL"
        null -> ""
        else -> code.replace('_', ' ')
    }
}
