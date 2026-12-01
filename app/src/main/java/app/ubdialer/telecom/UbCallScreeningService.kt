package app.ubdialer.telecom

import android.telecom.Call
import android.telecom.CallScreeningService
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.ubdialer.R
import app.ubdialer.UbApp
import app.ubdialer.core.AutoBlockMode
import app.ubdialer.core.IdentityResolver
import app.ubdialer.core.SpamLevel
import app.ubdialer.system.Emergency
import app.ubdialer.system.Roles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Android asks this service about incoming calls from numbers that are not in the contacts.
 * It rejects calls only for numbers on the user's block list, or (only if the user switched it on)
 * numbers that downloaded lists mark as high severity. If anything goes wrong the call is allowed.
 * Emergency numbers are never rejected.
 */
class UbCallScreeningService : CallScreeningService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onScreenCall(callDetails: Call.Details) {
        val allow = CallResponse.Builder().build()
        if (callDetails.callDirection != Call.Details.DIRECTION_INCOMING) {
            respondToCall(callDetails, allow)
            return
        }
        val number = callDetails.handle?.schemeSpecificPart.orEmpty()
        if (number.isEmpty()) {
            respondToCall(callDetails, allow)
            return
        }
        scope.launch {
            val response = try {
                withTimeout(3_500) { decide(number) }
            } catch (e: Exception) {
                allow
            }
            respondToCall(callDetails, response)
        }
    }

    private suspend fun decide(number: String): CallResponse {
        val allow = CallResponse.Builder().build()
        if (Emergency.isEmergency(this, number)) return allow

        val container = (application as UbApp).container
        val settings = container.settings.settings.first()
        val info = container.identity.identify(number, container.region.current())

        if (IdentityResolver.shouldReject(info, settings.autoBlock, isEmergency = false)) {
            return CallResponse.Builder()
                .setDisallowCall(true)
                .setRejectCall(true)
                .setSkipCallLog(false) // the user can still see what was rejected
                .setSkipNotification(true)
                .build()
        }

        // When UB Dialer is the default phone app its own call screen shows the warning.
        if (settings.callerIdEnabled && settings.spamWarnings &&
            info.spamLevel != SpamLevel.NONE && !Roles.isDefaultDialer(this)
        ) {
            postSpamWarning(number, info.spamLevel, info.spamSummary, info.meta.countryName)
        }
        return allow
    }

    private fun postSpamWarning(number: String, level: SpamLevel, summary: String?, country: String?) {
        val title = if (level == SpamLevel.HIGH) "Reported as spam: $number" else "Suspected spam: $number"
        val text = summary ?: country ?: "Community data, not verified."
        val n = NotificationCompat.Builder(this, UbApp.CHANNEL_SPAM)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .build()
        try {
            NotificationManagerCompat.from(this).notify(number.hashCode(), n)
        } catch (_: SecurityException) {
            // Notification permission not granted.
        }
    }
}
