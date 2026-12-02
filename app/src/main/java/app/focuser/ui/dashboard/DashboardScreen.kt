package app.focuser.ui.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import app.focuser.ui.components.verticalScrollbar
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import app.focuser.ui.components.FilterIcon
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import app.focuser.data.db.TaskStat
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.focuser.R
import app.focuser.core.formatHhMm
import app.focuser.core.formatMmSs
import app.focuser.data.cycle.CycleState
import app.focuser.data.cycle.Phase
import app.focuser.domain.DailySummary
import app.focuser.domain.pickSuggestions
import app.focuser.ui.containerViewModel
import app.focuser.ui.rememberAppContainer
import app.focuser.ui.theme.PhaseColors
import app.focuser.ui.theme.UnassignedGray
import app.focuser.ui.theme.weightColor
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun phaseColor(phase: Phase): Color = when (phase) {
    Phase.FOCUS -> PhaseColors.Focus
    Phase.BREAK -> PhaseColors.Break
    Phase.LONG_BREAK -> PhaseColors.LongBreak
    Phase.IDLE -> PhaseColors.Idle
}

private fun phaseNameRes(phase: Phase): Int = when (phase) {
    Phase.FOCUS -> R.string.notif_title_focus
    Phase.BREAK -> R.string.notif_title_break
    Phase.LONG_BREAK -> R.string.notif_title_long_break
    Phase.IDLE -> R.string.phase_idle
}

private enum class Confirm { RESET, STOP }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(onOpenHistory: () -> Unit) {
    val container = rememberAppContainer()
    val vm = containerViewModel {
        DashboardViewModel(it.cycleController, it.settingsRepository, it.focusBlockRepository, it.clock, it.suggestionRepository)
    }
    val ui by vm.state.collectAsState()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshDay() }
    val clock = container.clock

    // Re-evaluated every second, only while a phase is running and not paused.
    var now by remember { mutableLongStateOf(clock.now()) }
    LaunchedEffect(ui.cycle.phase, ui.cycle.isPaused, ui.cycle.phaseEndsAt) {
        now = clock.now()
        while (shouldTick(ui.cycle)) {
            delay(1000L - (clock.now() % 1000L))
            now = clock.now()
        }
    }

    var confirm by remember { mutableStateOf<Confirm?>(null) }
    val zone = remember { ZoneId.systemDefault() }
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()

    // Top part (phase, commands, summary, break ideas, filters) stays fixed; only the ranking scrolls,
    // with a scrollbar in the right margin as visual feedback.
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PhaseCard(
                cycle = ui.cycle,
                now = now,
                zone = zone,
                nextStart = nextStartMillis(ui.cycle, ui.settings, now, zone),
                locale = locale,
                silent = ui.settings.silentMode,
                onToggleSilent = vm::toggleSilent,
            )
            CommandRow(
                commands = commandsFor(ui.cycle),
                onStart = vm::start, onPause = vm::pause, onResume = vm::resume,
                onReset = { confirm = Confirm.RESET }, onStop = { confirm = Confirm.STOP },
            )
            // During a break the ideas card takes the place of the summary (no performance focus
            // while resting), in exactly the same height: the summary stays laid out but invisible.
            val onBreak = ui.cycle.phase == Phase.BREAK || ui.cycle.phase == Phase.LONG_BREAK
            Box {
                TodaySummaryCard(
                    ui.today, locale,
                    modifier = if (onBreak) Modifier.alpha(0f).clearAndSetSemantics {} else Modifier,
                )
                if (onBreak) {
                    val picks = remember(ui.enabledSuggestions, ui.cycle.phaseStartedAt) {
                        pickSuggestions(ui.enabledSuggestions, ui.cycle.phaseStartedAt)
                    }
                    BreakIdeasCard(picks.map { it.text }, Modifier.matchParentSize())
                }
            }
            // One segmented bar for the period filters (TASK-31). The funnel icon is the bar's first,
            // narrow, non-clickable segment: same height, primary background, white icon.
            val filters = StatsFilter.entries
            val segments = filters.size + 1
            val iconShape = SegmentedButtonDefaults.itemShape(index = 0, count = segments)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.width(48.dp).height(ButtonDefaults.MinHeight)
                        .background(MaterialTheme.colorScheme.primary, iconShape)
                        .border(1.dp, MaterialTheme.colorScheme.primary, iconShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        FilterIcon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                // -1dp: the shared edge is drawn once, as between the other segments.
                SingleChoiceSegmentedButtonRow(Modifier.weight(1f).offset(x = (-1).dp)) {
                    filters.forEachIndexed { i, f ->
                        SegmentedButton(
                            selected = ui.filter == f,
                            onClick = { vm.setFilter(f) },
                            shape = SegmentedButtonDefaults.itemShape(index = i + 1, count = segments),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = MaterialTheme.colorScheme.primary,
                                activeContentColor = MaterialTheme.colorScheme.onPrimary,
                                activeBorderColor = MaterialTheme.colorScheme.primary,
                                inactiveBorderColor = MaterialTheme.colorScheme.outline,
                            ),
                            label = { Text(stringResource(filterLabel(f)), maxLines = 1) },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        // Ranking: gap between rows is exactly divider + 6dp above and below.
        val scroll = rememberScrollState()
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScrollbar(scroll).verticalScroll(scroll),
        ) {
            if (ui.stats.isEmpty() && ui.unassigned == 0) {
                Text(
                    stringResource(R.string.dashboard_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 16.dp).fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
            ui.stats.forEachIndexed { i, stat ->
                if (i > 0) RankingDivider()
                TaskRankingRow(stat)
            }
            if (ui.unassigned > 0) {
                if (ui.stats.isNotEmpty()) RankingDivider()
                // Unassigned blocks: gray tiles (20% black), tap opens History to assign them.
                RankingRow(
                    title = stringResource(R.string.dashboard_unassigned, ui.unassigned),
                    blocks = ui.unassigned,
                    tileColor = UnassignedGray,
                    modifier = Modifier.clickable(onClick = onOpenHistory),
                )
            }
        }
    }

    confirm?.let { c ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = {
                Text(stringResource(if (c == Confirm.RESET) R.string.confirm_reset_title else R.string.confirm_stop_title))
            },
            text = {
                Text(stringResource(if (c == Confirm.RESET) R.string.confirm_reset_text else R.string.confirm_stop_text))
            },
            confirmButton = {
                TextButton(onClick = {
                    if (c == Confirm.RESET) vm.reset() else vm.stop()
                    confirm = null
                }) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

private fun filterLabel(f: StatsFilter): Int = when (f) {
    StatsFilter.TODAY -> R.string.filter_today
    StatsFilter.WEEK -> R.string.filter_week
    StatsFilter.ALL -> R.string.filter_all
}

@Composable
private fun PhaseCard(
    cycle: CycleState,
    now: Long,
    zone: ZoneId,
    nextStart: Long?,
    locale: Locale,
    silent: Boolean,
    onToggleSilent: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = phaseColor(cycle.phase), contentColor = Color.White),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(Modifier.fillMaxWidth().padding(24.dp)) {
            SilentToggle(silent, onToggleSilent, Modifier.align(Alignment.TopEnd))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(phaseNameRes(cycle.phase)), fontSize = 32.sp, fontWeight = FontWeight.Bold)
                if (cycle.phase != Phase.IDLE) {
                    Text(
                        formatMmSs(remainingMillis(cycle, now)),
                        fontSize = 72.sp,
                        fontWeight = FontWeight.Light,
                    )
                    if (cycle.isPaused) {
                        Text(stringResource(R.string.dashboard_paused), style = MaterialTheme.typography.titleMedium)
                    }
                    phaseEndMillis(cycle, now)?.let {
                        Text(stringResource(R.string.dashboard_ends_at, formatHhMm(it, zone)))
                    }
                } else if (nextStart != null) {
                    val fmt = DateTimeFormatter.ofPattern("EEE HH:mm", locale)
                    Text(
                        stringResource(
                            R.string.dashboard_next_start,
                            fmt.format(Instant.ofEpochMilli(nextStart).atZone(zone)),
                        ),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Text(
                    stringResource(R.string.dashboard_focus_today, focusNumberToday(cycle)),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun SilentToggle(silent: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val desc = stringResource(if (silent) R.string.silent_on else R.string.silent_off)
    IconButton(onClick = onToggle, modifier = modifier) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Notifications, contentDescription = desc, tint = Color.White)
            if (silent) {
                Canvas(Modifier.size(24.dp)) {
                    drawLine(
                        Color.White, Offset(2.dp.toPx(), 2.dp.toPx()),
                        Offset(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
                        strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}

@Composable
private fun CommandRow(
    commands: Commands,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onReset: () -> Unit,
    onStop: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (commands.start) Button(onClick = onStart, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.action_start))
        }
        if (commands.pause) Button(onClick = onPause, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.action_pause))
        }
        if (commands.resume) Button(onClick = onResume, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.action_resume))
        }
        if (commands.reset) OutlinedButton(onClick = onReset, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.action_reset))
        }
        if (commands.stop) OutlinedButton(onClick = onStop, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.action_stop))
        }
    }
}

@Composable
private fun TodaySummaryCard(summary: DailySummary, locale: Locale, modifier: Modifier = Modifier) {
    val productivity = summary.productivity?.let { String.format(locale, "%.1f", it) }
        ?: stringResource(R.string.dashboard_today_none)
    // Three separate side-by-side cards, one per value (no title).
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SummaryValue(stringResource(R.string.dashboard_today_xp), summary.xp.toString(), Modifier.weight(1f))
        SummaryValue(
            stringResource(R.string.dashboard_today_blocks), summary.assignedBlocks.toString(), Modifier.weight(1f),
        )
        SummaryValue(stringResource(R.string.dashboard_today_productivity), productivity, Modifier.weight(1f))
    }
}

@Composable
private fun RankingDivider() {
    HorizontalDivider(Modifier.padding(vertical = 6.dp))
}

/** Ranking row: "Name (n) · m XP" and one tile per block in the task's weight color (TASK-29). */
@Composable
private fun TaskRankingRow(stat: TaskStat) {
    RankingRow(
        title = stringResource(R.string.dashboard_task_header, stat.name, stat.blocks, stat.xp),
        blocks = stat.blocks,
        tileColor = weightColor(stat.weight, MaterialTheme.colorScheme.primary),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RankingRow(title: String, blocks: Int, tileColor: Color, modifier: Modifier = Modifier) {
    val tilesDesc = pluralStringResource(R.plurals.dashboard_blocks_tiles, blocks, blocks)
    Column(
        modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        FlowRow(
            modifier = Modifier.semantics { contentDescription = tilesDesc },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(blocks) {
                Box(Modifier.size(14.dp).background(tileColor, RoundedCornerShape(4.dp)))
            }
        }
    }
}

@Composable
private fun SummaryValue(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun BreakIdeasCard(ideas: List<String>, modifier: Modifier = Modifier) {
    // In the summary's slot: compact, two ideas on one line each (what fits that height).
    Card(modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Text(stringResource(R.string.dashboard_break_ideas), style = MaterialTheme.typography.titleSmall)
            if (ideas.isEmpty()) {
                Text(stringResource(R.string.dashboard_break_ideas_empty), style = MaterialTheme.typography.bodyMedium)
            } else {
                ideas.take(2).forEach {
                    Text(
                        "\u2022 $it", style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
