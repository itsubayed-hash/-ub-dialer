package app.ubdialer.telecom

import android.app.PendingIntent
import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import app.ubdialer.R
import app.ubdialer.UbApp
import app.ubdialer.core.CallerInfo
import app.ubdialer.core.SpamLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Android sends every call to this service once UB Dialer is the default phone app.
 * Emergency calls are always handled by the phone's built-in dialer, not by us.
 */
class UbInCallService : InCallService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val callbacks = HashMap<Call, Call.Callback>()

    override fun onCreate() {
        super.onCreate()
        CallManager.service = this
    }

    override fun onDestroy() {
        if (CallManager.service === this) CallManager.service = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                CallManager.refresh()
                onStateUpdate(call)
            }

            override fun onDetailsChanged(call: Call, details: Call.Details) {
                CallManager.refresh()
            }
        }
        callbacks[call] = callback
        call.registerCallback(callback)
        CallManager.add(call)
        identify(call)
        onStateUpdate(call)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        callbacks.remove(call)?.let { call.unregisterCallback(it) }
        CallManager.remove(call)
        val nm = NotificationManagerCompat.from(this)
        nm.cancel(ID_INCOMING)
        if (CallManager.calls.value.isEmpty()) nm.cancel(ID_ONGOING) else postOngoing()
    }

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        CallManager.setAudio(audioState)
    }

    private fun onStateUpdate(call: Call) {
        @Suppress("DEPRECATION")
        when (call.state) {
            Call.STATE_RINGING -> postIncoming()
            Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_ACTIVE, Call.STATE_HOLDING -> {
                NotificationManagerCompat.from(this).cancel(ID_INCOMING)
                postOngoing()
                if (call.state == Call.STATE_DIALING || call.state == Call.STATE_CONNECTING) tryOpenUi()
            }
            else -> Unit
        }
    }

    private fun identify(call: Call) {
        val number = call.details?.handle?.schemeSpecificPart.orEmpty()
        if (number.isEmpty()) return
        scope.launch {
            val container = (application as UbApp).container
            val settings = container.settings.settings.first()
            if (!settings.callerIdEnabled) return@launch
            val info = withContext(Dispatchers.IO) {
                container.identity.identify(number, container.region.current())
            }
            CallManager.setInfo(number, if (settings.spamWarnings) info else info.withoutSpam())
            if (CallManager.ringing() != null) postIncoming()
        }
    }

    private fun uiIntent(action: String? = null): PendingIntent {
        val intent = Intent(this, InCallActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (action != null) intent.action = action
        return PendingIntent.getActivity(
            this, if (action == null) 0 else 1, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun receiverIntent(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            this, requestCode,
            Intent(this, CallActionReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun describe(number: String, info: CallerInfo?): Pair<String, String> {
        val title = info?.displayName ?: number.ifEmpty { "Unknown caller" }
        val warning = when (info?.spamLevel) {
            SpamLevel.HIGH -> "Reported as spam"
            SpamLevel.LOW -> "Suspected spam"
            else -> null
        }
        val line = listOfNotNull(
            warning,
            info?.takeIf { it.displayName == null }?.meta?.countryName,
            number.takeIf { info?.displayName != null && it.isNotEmpty() }
        ).joinToString(" · ").ifEmpty { "Incoming call" }
        return title to line
    }

    private fun postIncoming() {
        val call = CallManager.ringing() ?: return
        val number = call.details?.handle?.schemeSpecificPart.orEmpty()
        val (title, text) = describe(number, CallManager.infos.value[number])
        val person = Person.Builder().setName(title).setImportant(true).build()
        val notification = NotificationCompat.Builder(this, UbApp.CHANNEL_INCOMING)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(uiIntent())
            .setFullScreenIntent(uiIntent(), true)
            .setStyle(
                NotificationCompat.CallStyle.forIncomingCall(
                    person,
                    receiverIntent(CallActionReceiver.ACTION_DECLINE, 10),
                    uiIntent(InCallActivity.ACTION_ANSWER)
                )
            )
            .build()
        notifySafely(ID_INCOMING, notification)
    }

    private fun postOngoing() {
        val call = CallManager.calls.value.firstOrNull { !it.isRinging } ?: return
        val info = CallManager.infos.value[call.number]
        val title = info?.displayName ?: call.number.ifEmpty { "Call" }
        val person = Person.Builder().setName(title).setImportant(true).build()
        val notification = NotificationCompat.Builder(this, UbApp.CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(title)
            .setContentText(if (call.isHolding) "On hold" else "Ongoing call")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(uiIntent())
            .setStyle(
                NotificationCompat.CallStyle.forOngoingCall(
                    person, receiverIntent(CallActionReceiver.ACTION_HANGUP, 11)
                )
            )
            .build()
        notifySafely(ID_ONGOING, notification)
    }

    private fun notifySafely(id: Int, notification: android.app.Notification) {
        try {
            NotificationManagerCompat.from(this).notify(id, notification)
        } catch (_: SecurityException) {
            // Notification permission not granted; the call itself still works.
        }
    }

    private fun tryOpenUi() {
        try {
            startActivity(
                Intent(this, InCallActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        } catch (_: Exception) {
            // Android may block starting a screen from the background. The ongoing call
            // notification lets the user open it.
        }
    }

    companion object {
        const val ID_INCOMING = 1001
        const val ID_ONGOING = 1002
    }
}
