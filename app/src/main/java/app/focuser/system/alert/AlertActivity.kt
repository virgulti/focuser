package app.focuser.system.alert

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.focuser.FocuserApp
import kotlinx.coroutines.launch
import app.focuser.ui.components.TaskPickerContent
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import app.focuser.ui.theme.FocuserTheme
import app.focuser.R
import app.focuser.core.formatHhMm
import app.focuser.data.cycle.Phase
import app.focuser.system.notifications.PhaseEndNotification
import app.focuser.system.notifications.phaseColor
import app.focuser.system.notifications.phaseEndTitleRes

private data class AlertUi(val newPhase: Phase, val phaseEndsAt: Long, val blockId: Long?, val suggestion: String? = null)

/** Full-screen end-of-phase screen (doc-2 section 8): shown over the lock screen, OK stops the alert. */
class AlertActivity : ComponentActivity() {
    private var ui by mutableStateOf(AlertUi(Phase.IDLE, 0L, null))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        ui = parse(intent)
        setContent {
            AlertScreen(
                ui,
                onOk = { finish() },
                onAssign = { taskId ->
                    ui.blockId?.let { id ->
                        val c = (application as FocuserApp).container
                        c.appScope.launch { c.cycleController.assignBlock(id, taskId) }
                    }
                    finish()
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        ui = parse(intent)
    }

    private fun parse(intent: Intent) = AlertUi(
        newPhase = intent.getStringExtra(PhaseEndNotification.EXTRA_NEW_PHASE)
            ?.let { runCatching { Phase.valueOf(it) }.getOrNull() } ?: Phase.IDLE,
        phaseEndsAt = intent.getLongExtra(PhaseEndNotification.EXTRA_PHASE_ENDS_AT, 0L),
        blockId = intent.getLongExtra(PhaseEndNotification.EXTRA_BLOCK_ID, -1L).takeIf { it >= 0 },
        suggestion = intent.getStringExtra(PhaseEndNotification.EXTRA_SUGGESTION),
    )

    override fun onDestroy() {
        if (isFinishing) {
            val container = (application as FocuserApp).container
            container.alertLauncher.stop()
            container.cycleNotifier.clearPhaseEnd()
        }
        super.onDestroy()
    }
}

@Composable
private fun AlertScreen(ui: AlertUi, onOk: () -> Unit, onAssign: (Long?) -> Unit) = FocuserTheme {
    Column(
        modifier = Modifier.fillMaxSize().background(phaseColor(ui.newPhase)).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(phaseEndTitleRes(ui.newPhase)),
            color = Color.White, fontSize = 44.sp, lineHeight = 52.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        if (ui.newPhase != Phase.IDLE && ui.phaseEndsAt > 0) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.phase_end_until, formatHhMm(ui.phaseEndsAt)),
                color = Color.White, fontSize = 24.sp, textAlign = TextAlign.Center,
            )
        }
        if (ui.suggestion != null) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.notif_break_idea, ui.suggestion),
                color = Color.White, fontSize = 22.sp, textAlign = TextAlign.Center,
            )
        }
        if (ui.blockId != null) {
            Spacer(Modifier.height(16.dp))
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            ) {
                TaskPickerContent(onPick = onAssign, onSkip = onOk, modifier = Modifier.padding(vertical = 12.dp))
            }
        }
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onOk,
            modifier = Modifier.fillMaxWidth().height(72.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
        ) { Text(stringResource(R.string.alert_ok), fontSize = 24.sp, fontWeight = FontWeight.Bold) }
    }
}
