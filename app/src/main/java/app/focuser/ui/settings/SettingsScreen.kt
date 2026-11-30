package app.focuser.ui.settings

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import app.focuser.ui.components.FocuserFilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.focuser.BuildConfig
import app.focuser.R
import app.focuser.data.cycle.Phase
import app.focuser.data.settings.AppSettings
import app.focuser.data.settings.RingMode
import app.focuser.data.settings.VibrationPatternType
import app.focuser.domain.Feedback
import app.focuser.system.AppPermission
import app.focuser.system.notifications.PhaseEndNotification
import app.focuser.ui.containerViewModel
import app.focuser.ui.rememberAppContainer
import java.time.LocalTime
import java.util.Locale

private typealias Updater = ((AppSettings) -> AppSettings) -> Unit

/** Settings screen (doc-1 sections 2 and 5.5). The language section comes first. */
@Composable
fun SettingsScreen(onOpenOnboarding: () -> Unit = {}) {
    val vm = containerViewModel { SettingsViewModel(it.settingsRepository, it.cycleController) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val windowError by vm.windowError.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        LanguageSection()
        val s = settings ?: return@Column
        HorizontalDivider()
        CycleSection(s, vm::update)
        ScheduleSection(s, windowError, vm::update)
        AlertsSection(s, vm::update)
        PermissionsSection(onOpenOnboarding)
        SectionHeader(stringResource(R.string.settings_section_backup))
        BackupSection { msg -> scope.launch { snackbar.showSnackbar(msg) } }
        if (BuildConfig.DEBUG) {
            SectionHeader(stringResource(R.string.settings_section_debug))
            SwitchRow(stringResource(R.string.settings_test_mode), s.testMode) { v -> vm.update { it.copy(testMode = v) } }
        }
        SectionHeader(stringResource(R.string.settings_section_info))
        ListItem(
            headlineContent = { Text(stringResource(R.string.settings_version)) },
            supportingContent = { Text(BuildConfig.VERSION_NAME) },
        )
    }
    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, supporting: String? = null, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = supporting?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
        modifier = Modifier.clickable { onChange(!checked) },
    )
}

@Composable
private fun StepperRow(title: String, value: Int, range: IntRange, unit: String, onChange: (Int) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { onChange(stepValue(value, -1, range)) }, enabled = value > range.first) { Text("-") }
                Text(
                    "$value $unit".trim(),
                    modifier = Modifier.padding(horizontal = 12.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
                OutlinedButton(onClick = { onChange(stepValue(value, 1, range)) }, enabled = value < range.last) { Text("+") }
            }
        },
    )
}

@Composable
private fun CycleSection(s: AppSettings, update: Updater) {
    val min = stringResource(R.string.settings_unit_min)
    SectionHeader(stringResource(R.string.settings_section_cycle))
    StepperRow(stringResource(R.string.settings_focus_minutes), s.focusMinutes, FOCUS_RANGE, min) { v -> update { it.copy(focusMinutes = v) } }
    StepperRow(stringResource(R.string.settings_break_minutes), s.breakMinutes, BREAK_RANGE, min) { v -> update { it.copy(breakMinutes = v) } }
    SwitchRow(stringResource(R.string.settings_long_break), s.longBreakEnabled) { v -> update { it.copy(longBreakEnabled = v) } }
    if (s.longBreakEnabled) {
        StepperRow(stringResource(R.string.settings_long_break_every), s.longBreakEvery, LONG_BREAK_EVERY_RANGE, "") { v -> update { it.copy(longBreakEvery = v) } }
        StepperRow(stringResource(R.string.settings_long_break_minutes), s.longBreakMinutes, LONG_BREAK_RANGE, min) { v -> update { it.copy(longBreakMinutes = v) } }
    }
    SwitchRow(
        stringResource(R.string.settings_auto_start), s.autoStart,
        stringResource(R.string.settings_auto_start_desc),
    ) { v -> update { it.copy(autoStart = v) } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleSection(s: AppSettings, windowError: Boolean, update: Updater) {
    val locale: Locale = LocalConfiguration.current.locales[0]
    var picking by remember { mutableStateOf<Boolean?>(null) } // true = start, false = end
    SectionHeader(stringResource(R.string.settings_section_schedule))
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_day_start)) },
        trailingContent = { Text(formatTimeOfDay(s.dayStart, locale), style = MaterialTheme.typography.titleMedium) },
        modifier = Modifier.clickable { picking = true },
    )
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_day_end)) },
        trailingContent = { Text(formatTimeOfDay(s.dayEnd, locale), style = MaterialTheme.typography.titleMedium) },
        modifier = Modifier.clickable { picking = false },
    )
    if (windowError) {
        Text(
            stringResource(R.string.settings_error_window),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
    Text(stringResource(R.string.settings_active_days), Modifier.padding(start = 16.dp, top = 12.dp))
    FlowRow(
        Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        orderedDays().forEach { day ->
            FocuserFilterChip(
                selected = day in s.activeDays,
                onClick = { update { it.copy(activeDays = toggleDay(it.activeDays, day)) } },
                label = { Text(dayLabel(day, locale)) },
            )
        }
    }
    picking?.let { isStart ->
        TimePickerDialog(
            initial = if (isStart) s.dayStart else s.dayEnd,
            onDismiss = { picking = null },
            onConfirm = { t ->
                picking = null
                update { if (isStart) it.copy(dayStart = t) else it.copy(dayEnd = t) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(initial: LocalTime, onDismiss: () -> Unit, onConfirm: (LocalTime) -> Unit) {
    val is24h = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val state = rememberTimePickerState(initial.hour, initial.minute, is24h)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state) },
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun AlertsSection(s: AppSettings, update: Updater) {
    val context = LocalContext.current
    val container = rememberAppContainer()
    val defaultAlarm = remember { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) }
    val defaultTitle = stringResource(R.string.settings_sound_default)
    val soundTitle = remember(s.soundUri, defaultTitle) {
        s.soundUri?.let { u ->
            runCatching { RingtoneManager.getRingtone(context, Uri.parse(u))?.getTitle(context) }.getOrNull()
        } ?: defaultTitle
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val picked = result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            val stored = normalizePickedSound(picked?.toString(), defaultAlarm?.toString())
            update { it.copy(soundUri = stored) }
        }
    }

    SectionHeader(stringResource(R.string.settings_section_alerts))
    SwitchRow(stringResource(R.string.settings_sound), s.soundEnabled) { v -> update { it.copy(soundEnabled = v) } }
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_sound_choose)) },
        supportingContent = { Text(soundTitle) },
        modifier = Modifier.clickable {
            val existing = s.soundUri?.let { Uri.parse(it) } ?: defaultAlarm
            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(
                    RingtoneManager.EXTRA_RINGTONE_TYPE,
                    RingtoneManager.TYPE_ALARM or RingtoneManager.TYPE_NOTIFICATION or RingtoneManager.TYPE_RINGTONE,
                )
                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existing)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, defaultAlarm)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, context.getString(R.string.settings_sound_choose))
            picker.launch(intent)
        },
    )
    Text(stringResource(R.string.settings_ring_mode), Modifier.padding(start = 16.dp, top = 8.dp))
    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FocuserFilterChip(s.ringMode == RingMode.SHORT, { update { it.copy(ringMode = RingMode.SHORT) } }, { Text(stringResource(R.string.settings_ring_short)) })
        FocuserFilterChip(s.ringMode == RingMode.UNTIL_STOPPED, { update { it.copy(ringMode = RingMode.UNTIL_STOPPED) } }, { Text(stringResource(R.string.settings_ring_until_stop)) })
    }
    SwitchRow(stringResource(R.string.settings_silent_mode), s.silentMode) { v -> update { it.copy(silentMode = v) } }
    SwitchRow(stringResource(R.string.settings_follow_ringer), s.followRingerMode) { v -> update { it.copy(followRingerMode = v) } }
    SwitchRow(stringResource(R.string.settings_vibration), s.vibrationEnabled) { v -> update { it.copy(vibrationEnabled = v) } }
    if (s.vibrationEnabled) {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VibrationPatternType.entries.forEach { p ->
                val label = when (p) {
                    VibrationPatternType.SHORT -> R.string.settings_vib_short
                    VibrationPatternType.LONG -> R.string.settings_vib_long
                    VibrationPatternType.TRIPLE -> R.string.settings_vib_triple
                }
                FocuserFilterChip(s.vibrationPattern == p, { update { it.copy(vibrationPattern = p) } }, { Text(stringResource(label)) })
            }
        }
    }
    SwitchRow(stringResource(R.string.settings_wake_screen), s.wakeScreen) { v -> update { it.copy(wakeScreen = v) } }
    SwitchRow(stringResource(R.string.settings_ask_task), s.askTaskOnFocusEnd) { v -> update { it.copy(askTaskOnFocusEnd = v) } }
    Button(
        onClick = {
            val feedback = Feedback(Phase.FOCUS, Phase.BREAK, null)
            container.alertLauncher.launch(feedback)
            if (s.wakeScreen) {
                val endsAt = container.clock.now() + s.breakMinutes * 60_000L
                context.startActivity(PhaseEndNotification.alertIntent(context, feedback, null, endsAt))
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
    ) { Text(stringResource(R.string.settings_test_feedback)) }
}

@Composable
private fun PermissionsSection(onOpenOnboarding: () -> Unit) {
    val container = rememberAppContainer()
    var state by remember { mutableStateOf(container.permissionChecker.check()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { state = container.permissionChecker.check() }
    SectionHeader(stringResource(R.string.settings_section_permissions))
    AppPermission.entries.forEach { p ->
        val name = when (p) {
            AppPermission.NOTIFICATIONS -> R.string.perm_notifications_name
            AppPermission.EXACT_ALARMS -> R.string.perm_exact_alarms_name
            AppPermission.FULL_SCREEN_INTENT -> R.string.perm_full_screen_name
            AppPermission.BATTERY_OPTIMIZATION -> R.string.perm_battery_name
        }
        val ok = state.isGranted(p)
        ListItem(
            headlineContent = { Text(stringResource(name)) },
            trailingContent = {
                Text(
                    stringResource(if (ok) R.string.perm_granted else R.string.perm_missing),
                    color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            },
        )
    }
    TextButton(onClick = onOpenOnboarding, modifier = Modifier.padding(horizontal = 8.dp)) {
        Text(stringResource(R.string.settings_permissions_manage))
    }
}
