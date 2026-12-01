package app.ubdialer.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Handles the Decline and Hang up buttons in call notifications. */
class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_DECLINE -> CallManager.rejectRinging()
            ACTION_HANGUP -> CallManager.hangUpAll()
        }
    }

    companion object {
        const val ACTION_DECLINE = "app.ubdialer.action.DECLINE"
        const val ACTION_HANGUP = "app.ubdialer.action.HANGUP"
    }
}
