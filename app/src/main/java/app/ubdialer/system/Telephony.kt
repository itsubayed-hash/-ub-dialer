package app.ubdialer.system

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import app.ubdialer.core.NumberUtils
import app.ubdialer.data.settings.SettingsRepository
import java.util.Locale
import kotlinx.coroutines.flow.first

data class SimOption(val id: String, val label: String, val handle: PhoneAccountHandle)

class SimRepository(private val context: Context) {

    fun list(): List<SimOption> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED
        ) return emptyList()
        val tm = context.getSystemService(TelecomManager::class.java) ?: return emptyList()
        return try {
            tm.callCapablePhoneAccounts.mapNotNull { handle ->
                val account = tm.getPhoneAccount(handle) ?: return@mapNotNull null
                if (!account.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION)) return@mapNotNull null
                val tail = account.address?.schemeSpecificPart?.takeLast(4)?.let { " ••$it" }.orEmpty()
                SimOption(idOf(handle), (account.label?.toString() ?: "SIM") + tail, handle)
            }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    companion object {
        fun idOf(handle: PhoneAccountHandle) = handle.componentName.flattenToString() + "|" + handle.id
    }
}

object CallPlacer {
    /** Starts a real call through Android Telecom. Returns false if the permission is missing. */
    fun place(context: Context, dialString: String, sim: SimOption?): Boolean {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE)
            != PackageManager.PERMISSION_GRANTED
        ) return false
        val tm = context.getSystemService(TelecomManager::class.java) ?: return false
        val extras = Bundle()
        if (sim != null) extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, sim.handle)
        return try {
            tm.placeCall(Uri.fromParts("tel", dialString, null), extras)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}

object Roles {
    fun isDefaultDialer(context: Context): Boolean = held(context, RoleManager.ROLE_DIALER)
    fun isCallScreeningHeld(context: Context): Boolean = held(context, RoleManager.ROLE_CALL_SCREENING)

    private fun held(context: Context, role: String): Boolean {
        val rm = context.getSystemService(RoleManager::class.java) ?: return false
        return rm.isRoleAvailable(role) && rm.isRoleHeld(role)
    }

    /** The system dialog where the user decides. We never change defaults silently. */
    fun dialerRequest(context: Context): Intent? = request(context, RoleManager.ROLE_DIALER)
    fun screeningRequest(context: Context): Intent? = request(context, RoleManager.ROLE_CALL_SCREENING)

    private fun request(context: Context, role: String): Intent? {
        val rm = context.getSystemService(RoleManager::class.java) ?: return null
        return if (rm.isRoleAvailable(role) && !rm.isRoleHeld(role)) rm.createRequestRoleIntent(role) else null
    }
}

/** Picks the country used to read numbers typed without a country code. */
class RegionProvider(private val context: Context, private val settings: SettingsRepository) {
    suspend fun current(): String {
        val tm = context.getSystemService(TelephonyManager::class.java)
        val fromSim = tm?.simCountryIso?.uppercase(Locale.ROOT)?.takeIf { it.length == 2 }
        val fromNetwork = tm?.networkCountryIso?.uppercase(Locale.ROOT)?.takeIf { it.length == 2 }
        if (fromSim != null) return fromSim
        if (fromNetwork != null) return fromNetwork
        val fromLocale = Locale.getDefault().country.takeIf { it.length == 2 }
        if (fromLocale != null) return fromLocale
        return settings.settings.first().priorityCountries.firstOrNull() ?: "US"
    }
}

object Emergency {
    /** True when Android itself treats [number] as an emergency number. Used to never interfere. */
    fun isEmergency(context: Context, number: String): Boolean {
        val dial = NumberUtils.cleanDialString(number)
        if (dial.isEmpty()) return false
        val tm = context.getSystemService(TelephonyManager::class.java)
        val platform = try {
            tm?.isEmergencyNumber(dial) ?: false
        } catch (_: Exception) {
            false
        }
        return platform || NumberUtils.isLikelyEmergency(dial)
    }
}
