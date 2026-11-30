package app.focuser.ui.onboarding

import android.Manifest
import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.focuser.R
import app.focuser.system.AppPermission
import app.focuser.ui.containerViewModel
import app.focuser.ui.rememberAppContainer

@StringRes
private fun nameRes(p: AppPermission): Int = when (p) {
    AppPermission.NOTIFICATIONS -> R.string.perm_notifications_name
    AppPermission.EXACT_ALARMS -> R.string.perm_exact_alarms_name
    AppPermission.FULL_SCREEN_INTENT -> R.string.perm_full_screen_name
    AppPermission.BATTERY_OPTIMIZATION -> R.string.perm_battery_name
}

@StringRes
private fun descRes(p: AppPermission): Int = when (p) {
    AppPermission.NOTIFICATIONS -> R.string.perm_notifications_desc
    AppPermission.EXACT_ALARMS -> R.string.perm_exact_alarms_desc
    AppPermission.FULL_SCREEN_INTENT -> R.string.perm_full_screen_desc
    AppPermission.BATTERY_OPTIMIZATION -> R.string.perm_battery_desc
}

@Composable
fun OnboardingScreen(onContinue: () -> Unit) {
    val checker = rememberAppContainer().permissionChecker
    val vm = containerViewModel { OnboardingViewModel(it.permissionChecker, it.settingsRepository) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showSamsung by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.refresh()
    }

    fun grant(p: AppPermission) {
        val intent = checker.settingsIntent(p)
        if (intent == null) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(checker.appDetailsIntent())
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.onboarding_intro), style = MaterialTheme.typography.bodyLarge)
        AppPermission.entries.forEach { p ->
            PermissionCard(p, granted = state.isGranted(p), onGrant = { grant(p) })
        }
        TextButton(onClick = { showSamsung = true }) {
            Text(stringResource(R.string.onboarding_samsung_link))
        }
        Button(
            onClick = { vm.complete(onContinue) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.onboarding_continue)) }
    }

    if (showSamsung) {
        AlertDialog(
            onDismissRequest = { showSamsung = false },
            title = { Text(stringResource(R.string.samsung_title)) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        R.string.samsung_step_battery,
                        R.string.samsung_step_background,
                        R.string.samsung_step_notifications,
                        R.string.samsung_step_special,
                        R.string.samsung_step_edge,
                        R.string.samsung_step_dnd,
                    ).forEachIndexed { i, res -> Text("${i + 1}. ${stringResource(res)}") }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSamsung = false }) { Text(stringResource(R.string.alert_ok)) }
            },
        )
    }
}

@Composable
private fun PermissionCard(p: AppPermission, granted: Boolean, onGrant: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(nameRes(p)), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(descRes(p)), style = MaterialTheme.typography.bodyMedium)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    stringResource(if (granted) R.string.perm_granted else R.string.perm_missing),
                    color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelLarge,
                )
                if (!granted) {
                    OutlinedButton(onClick = onGrant) { Text(stringResource(R.string.perm_grant)) }
                }
            }
        }
    }
}
