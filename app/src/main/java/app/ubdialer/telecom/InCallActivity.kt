package app.ubdialer.telecom

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.telecom.CallAudioState
import android.telecom.TelecomManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ubdialer.UbApp
import app.ubdialer.core.CallerInfo
import app.ubdialer.core.Format
import app.ubdialer.core.SpamLevel
import app.ubdialer.core.ThemeMode
import app.ubdialer.ui.components.InfoChips
import app.ubdialer.ui.components.UbAvatar
import app.ubdialer.ui.theme.UbColors
import app.ubdialer.ui.theme.UbTheme
import kotlinx.coroutines.delay

/** The screen shown for incoming, outgoing and ongoing calls once UB Dialer is the default phone app. */
class InCallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent)
        setContent {
            val calls by CallManager.calls.collectAsState()
            val infos by CallManager.infos.collectAsState()
            val audio by CallManager.audio.collectAsState()
            LaunchedEffect(calls.isEmpty()) {
                if (calls.isEmpty()) {
                    delay(700) // let the final state show briefly
                    if (CallManager.calls.value.isEmpty()) finish()
                }
            }
            UbTheme(ThemeMode.DARK) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    val primary = calls.firstOrNull { it.isRinging } ?: calls.firstOrNull()
                    if (primary == null) {
                        Text("Call ended", Modifier.align(Alignment.Center), style = MaterialTheme.typography.titleLarge)
                    } else {
                        CallPane(primary, infos[primary.number], audio, calls.size > 1)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        if (intent?.action == ACTION_ANSWER) CallManager.answerRinging()
    }

    companion object {
        const val ACTION_ANSWER = "app.ubdialer.action.ANSWER"
    }
}

@Composable
private fun CallPane(call: CallSnapshot, info: CallerInfo?, audio: CallAudioState?, hasOther: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var showPad by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(call.isActive) { while (call.isActive) { now = System.currentTimeMillis(); delay(1000) } }

    val name = info?.displayName
    val statusText = when {
        call.isRinging -> "Incoming call"
        call.isDialing -> "Calling…"
        call.isHolding -> "On hold"
        call.isActive -> if (call.connectTimeMillis > 0) Format.duration((now - call.connectTimeMillis) / 1000) else "Connected"
        else -> "Call ended"
    }
    val sim = remember(call.id) { simLabel(context, call) }
    val muted = audio?.isMuted == true
    val speaker = audio?.route == CallAudioState.ROUTE_SPEAKER

    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(48.dp))
        UbAvatar(name ?: call.number, null, 112.dp, info?.spamLevel ?: SpamLevel.NONE)
        Spacer(Modifier.height(16.dp))
        Text(name ?: call.number.ifEmpty { "Unknown caller" }, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        if (name != null) Text(call.number, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (name == null && info != null) {
            Text(listOfNotNull(info.meta.countryName, info.meta.numberType).joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(statusText, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp), fontSize = 18.sp)
        sim?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        InfoChips(info, Modifier.padding(top = 8.dp))
        if (info != null && info.spamLevel != SpamLevel.NONE) {
            Text(
                info.spamSummary ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = if (info.spamLevel == SpamLevel.HIGH) UbColors.Danger else UbColors.Warning,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp)
            )
        }
        if (hasOther) Text("Another call is in progress", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))

        Spacer(Modifier.weight(1f))

        if (call.isRinging) {
            Row(Modifier.fillMaxWidth().padding(bottom = 48.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                RoundButton(Icons.Filled.CallEnd, "Decline", UbColors.Danger, 72.dp) { CallManager.rejectRinging() }
                RoundButton(Icons.Filled.Call, "Answer", UbColors.Success, 72.dp) { CallManager.answerRinging() }
            }
        } else {
            if (showPad) DtmfPad(call)
            Row(Modifier.fillMaxWidth().padding(bottom = 24.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                ToggleButton(if (muted) Icons.Filled.MicOff else Icons.Filled.Mic, "Mute", muted) { CallManager.setMuted(!muted) }
                ToggleButton(Icons.Filled.Dialpad, "Keypad", showPad) { showPad = !showPad }
                ToggleButton(Icons.Filled.VolumeUp, "Speaker", speaker) { CallManager.setSpeaker(!speaker) }
                ToggleButton(if (call.isHolding) Icons.Filled.PlayArrow else Icons.Filled.Pause, if (call.isHolding) "Resume" else "Hold", call.isHolding, enabled = call.canHold) {
                    CallManager.hold(call.call, !call.isHolding)
                }
            }
            Box(Modifier.padding(bottom = 48.dp)) {
                RoundButton(Icons.Filled.CallEnd, "End call", UbColors.Danger, 72.dp) { call.call.disconnect() }
            }
        }
    }
}

@Composable
private fun DtmfPad(call: CallSnapshot) {
    val keys = listOf("123", "456", "789", "*0#")
    Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        keys.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.align(Alignment.CenterHorizontally)) {
                row.forEach { ch ->
                    Box(
                        Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable {
                                // A short tone for each press.
                                CallManager.dtmfDown(call.call, ch)
                                CallManager.dtmfUp(call.call)
                            },
                        contentAlignment = Alignment.Center
                    ) { Text(ch.toString(), fontSize = 22.sp) }
                }
            }
        }
    }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, color: Color, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size).clip(CircleShape).background(color).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = Color.White, modifier = Modifier.size(32.dp))
        }
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun ToggleButton(icon: ImageVector, label: String, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(60.dp).clip(CircleShape)
                .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, label, tint = if (on) MaterialTheme.colorScheme.onPrimary else if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
    }
}

private fun simLabel(context: Context, call: CallSnapshot): String? = try {
    val handle = call.call.details?.accountHandle ?: return null
    val tm = context.getSystemService(TelecomManager::class.java)
    tm?.getPhoneAccount(handle)?.label?.toString()
} catch (_: Exception) {
    null
}
