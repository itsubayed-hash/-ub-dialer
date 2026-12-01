package app.ubdialer.telecom

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import app.ubdialer.core.CallerInfo
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A snapshot of one live call, safe to show in the UI. */
data class CallSnapshot(
    val id: Int,
    val call: Call,
    val state: Int,
    val number: String,
    val connectTimeMillis: Long,
    val canHold: Boolean,
    val isIncoming: Boolean
) {
    val isRinging get() = state == Call.STATE_RINGING
    val isActive get() = state == Call.STATE_ACTIVE
    val isHolding get() = state == Call.STATE_HOLDING
    val isDialing get() = state == Call.STATE_DIALING || state == Call.STATE_CONNECTING || state == Call.STATE_NEW
}

/** Holds the live calls handed to us by Android and the actions the UI can take on them. */
object CallManager {
    private val live = CopyOnWriteArrayList<Call>()

    private val _calls = MutableStateFlow<List<CallSnapshot>>(emptyList())
    val calls: StateFlow<List<CallSnapshot>> = _calls.asStateFlow()

    private val _infos = MutableStateFlow<Map<String, CallerInfo>>(emptyMap())
    val infos: StateFlow<Map<String, CallerInfo>> = _infos.asStateFlow()

    private val _audio = MutableStateFlow<CallAudioState?>(null)
    val audio: StateFlow<CallAudioState?> = _audio.asStateFlow()

    @Volatile
    var service: InCallService? = null

    fun add(call: Call) {
        if (!live.contains(call)) live.add(call)
        refresh()
    }

    fun remove(call: Call) {
        live.remove(call)
        refresh()
    }

    fun refresh() {
        _calls.value = live.map { snapshot(it) }
    }

    fun setInfo(number: String, info: CallerInfo) {
        _infos.value = _infos.value + (number to info)
    }

    fun setAudio(state: CallAudioState?) {
        _audio.value = state
    }

    private fun snapshot(call: Call): CallSnapshot {
        @Suppress("DEPRECATION")
        val state = call.state
        val details = call.details
        val number = details?.handle?.schemeSpecificPart.orEmpty()
        return CallSnapshot(
            id = System.identityHashCode(call),
            call = call,
            state = state,
            number = number,
            connectTimeMillis = details?.connectTimeMillis ?: 0L,
            canHold = details != null && (details.callCapabilities and Call.Details.CAPABILITY_HOLD) != 0,
            isIncoming = details?.callDirection == Call.Details.DIRECTION_INCOMING
        )
    }

    fun ringing(): Call? = live.firstOrNull { it.stateCompat() == Call.STATE_RINGING }

    private fun Call.stateCompat(): Int {
        @Suppress("DEPRECATION")
        return state
    }

    fun answerRinging() {
        ringing()?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun rejectRinging() {
        ringing()?.reject(false, null)
    }

    fun hangUpAll() {
        live.forEach { runCatching { it.disconnect() } }
    }

    fun hold(call: Call, hold: Boolean) {
        if (hold) call.hold() else call.unhold()
    }

    fun setMuted(muted: Boolean) {
        service?.setMuted(muted)
    }

    fun setSpeaker(on: Boolean) {
        service?.setAudioRoute(if (on) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_WIRED_OR_EARPIECE)
    }

    fun dtmfDown(call: Call, digit: Char) {
        call.playDtmfTone(digit)
    }

    fun dtmfUp(call: Call) {
        call.stopDtmfTone()
    }
}
