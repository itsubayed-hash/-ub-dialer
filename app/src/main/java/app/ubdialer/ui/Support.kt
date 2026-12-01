package app.ubdialer.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.ubdialer.UbApp
import app.ubdialer.core.NumberUtils
import app.ubdialer.data.AppContainer
import app.ubdialer.system.CallPlacer
import app.ubdialer.system.Emergency
import app.ubdialer.system.SimOption
import kotlinx.coroutines.launch

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer not provided") }

object Perms {
    val CONTACTS = arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    val CALL_LOG = arrayOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG)
    val CALLING = arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE)
    val NOTIFICATIONS = arrayOf(Manifest.permission.POST_NOTIFICATIONS)

    fun granted(context: Context, perms: Array<String>) = perms.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    fun openAppSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

class PermState(val granted: Boolean, val request: () -> Unit)

/** Tracks a group of runtime permissions. Re-checks whenever the screen resumes. */
@Composable
fun rememberPerms(perms: Array<String>, onChanged: (Boolean) -> Unit = {}): PermState {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(Perms.granted(context, perms)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val now = Perms.granted(context, perms)
        if (now != granted) { granted = now; onChanged(now) }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val now = Perms.granted(context, perms)
        granted = now
        onChanged(now)
    }
    return PermState(granted) { launcher.launch(perms) }
}

/** Places real calls: asks for the phone permission, chooses a SIM when needed, and never blocks emergency numbers. */
class CallLauncher(
    private val context: Context,
    private val container: AppContainer,
    private val askPermission: () -> Unit
) {
    var chooser by mutableStateOf<String?>(null)
    var sims by mutableStateOf<List<SimOption>>(emptyList())
    var error by mutableStateOf<String?>(null)
    private var waiting: String? = null
    var defaultSimId: String? = null

    fun call(number: String) {
        val dial = NumberUtils.cleanDialString(number)
        if (dial.isEmpty()) return
        if (!Perms.granted(context, Perms.CALLING)) {
            waiting = dial
            askPermission()
            return
        }
        proceed(dial)
    }

    fun permissionResult() {
        val w = waiting ?: return
        waiting = null
        if (Perms.granted(context, arrayOf(Manifest.permission.CALL_PHONE))) proceed(w)
        else error = "Calling needs the Phone permission."
    }

    private fun proceed(dial: String) {
        if (Emergency.isEmergency(context, dial)) {
            place(dial, null); return
        }
        val list = container.sims.list()
        sims = list
        val preferred = list.firstOrNull { it.id == defaultSimId }
        when {
            list.size > 1 && preferred == null -> chooser = dial
            else -> place(dial, preferred ?: list.firstOrNull())
        }
    }

    fun choose(sim: SimOption) {
        val dial = chooser ?: return
        chooser = null
        place(dial, sim)
    }

    private fun place(dial: String, sim: SimOption?) {
        if (!CallPlacer.place(context, dial, sim)) error = "Could not start the call."
    }
}

@Composable
fun rememberCallLauncher(defaultSimId: String?): CallLauncher {
    val context = LocalContext.current
    val container = LocalContainer.current
    var holder by remember { mutableStateOf<CallLauncher?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        holder?.permissionResult()
    }
    val state = remember { CallLauncher(context, container) { launcher.launch(Perms.CALLING) } }
    holder = state
    state.defaultSimId = defaultSimId
    return state
}

@Composable
fun CallLauncherDialogs(launcher: CallLauncher) {
    launcher.chooser?.let { dial ->
        AlertDialog(
            onDismissRequest = { launcher.chooser = null },
            title = { Text("Call with which SIM?") },
            text = { Text(dial) },
            confirmButton = {
                androidx.compose.foundation.layout.Column {
                    launcher.sims.forEach { sim ->
                        TextButton(onClick = { launcher.choose(sim) }) { Text(sim.label) }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { launcher.chooser = null }) { Text("Cancel") } }
        )
    }
    launcher.error?.let { msg ->
        AlertDialog(
            onDismissRequest = { launcher.error = null },
            title = { Text("Call not started") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { launcher.error = null }) { Text("OK") } }
        )
    }
}

@Composable
fun rememberAppScope() = rememberCoroutineScope()

fun Context.ubApp(): UbApp = applicationContext as UbApp
