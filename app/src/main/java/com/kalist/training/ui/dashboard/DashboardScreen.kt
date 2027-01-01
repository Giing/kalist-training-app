package com.kalist.training.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalist.training.R
import com.kalist.training.data.db.Session
import com.kalist.training.data.db.Template
import com.kalist.training.domain.Motivation
import com.kalist.training.domain.MotivationPicker
import com.kalist.training.ui.food.DaySummaryCard
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onOpenActive: (Long) -> Unit,
    onOpenSession: (Long) -> Unit,
    onOpenFood: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.ui.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.openActive.collect(onOpenActive) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.Black) },
                actions = { IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, stringResource(R.string.nav_settings)) } },
            )
        },
    ) { padding ->
        val ui = state ?: return@Scaffold
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "greeting") { Greeting(ui) }
            item(key = "motivation") { MotivationCard(ui.motivation) }
            item(key = "streaks") { StreakRow(ui) }
            item(key = "week") { WeekStrip(ui) }
            item(key = "training") {
                TrainingCard(ui, onStart = viewModel::start, onOpen = viewModel::open, onOpenSession = onOpenSession)
            }
            item(key = "food") {
                DaySummaryCard(ui.todayMacros, ui.goals) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.dash_nutrition_today), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        TextButton(onClick = onOpenFood) {
                            Icon(Icons.Outlined.Restaurant, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.dash_log_food))
                        }
                    }
                }
            }
            item(key = "quote") { QuoteCard(ui) }
        }
    }
}

@Composable
private fun Greeting(ui: DashboardUi) {
    val greeting = stringResource(
        when (ui.hour) {
            in 5..11 -> R.string.dash_greeting_morning
            in 12..17 -> R.string.dash_greeting_afternoon
            else -> R.string.dash_greeting_evening
        },
    )
    Column(Modifier.padding(top = 4.dp)) {
        Text(greeting, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            ui.today.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)).replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun motivationText(m: Motivation): String = when (m) {
    is Motivation.LoggingMilestone -> pluralStringResource(R.plurals.motiv_logging_milestone, m.days, m.days)
    is Motivation.TrainedToday -> stringResource(R.string.motiv_trained_today, m.sessionsThisWeek, m.weeklyGoal)
    Motivation.WeeklyGoalReached -> stringResource(R.string.motiv_weekly_goal_reached)
    is Motivation.StreakAtRisk -> pluralStringResource(R.plurals.motiv_streak_at_risk, m.days, m.days)
    is Motivation.ProteinLeft -> stringResource(R.string.motiv_protein_left, m.grams)
    is Motivation.OnTargetStreak -> pluralStringResource(R.plurals.motiv_on_target, m.days, m.days)
    is Motivation.SessionsLeft -> pluralStringResource(R.plurals.motiv_sessions_left, m.sessions, m.sessions, m.daysLeft)
    is Motivation.ComeBack -> pluralStringResource(R.plurals.motiv_come_back, m.days, m.days)
    is Motivation.TrainingWeeks -> pluralStringResource(R.plurals.motiv_training_weeks, m.weeks, m.weeks)
    Motivation.FirstStep -> stringResource(R.string.motiv_first_step)
    Motivation.MorningStart -> stringResource(R.string.motiv_default)
}

private fun Motivation.icon(): ImageVector = when (this) {
    is Motivation.LoggingMilestone, Motivation.WeeklyGoalReached, is Motivation.TrainingWeeks -> Icons.Outlined.EmojiEvents
    is Motivation.StreakAtRisk, is Motivation.OnTargetStreak -> Icons.Outlined.LocalFireDepartment
    is Motivation.ProteinLeft -> Icons.Outlined.Restaurant
    else -> Icons.Outlined.AutoAwesome
}

@Composable
private fun MotivationCard(m: Motivation) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(m.icon(), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
            Text(
                motivationText(m),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 14.dp),
            )
        }
    }
}

@Composable
private fun StreakRow(ui: DashboardUi) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StreakTile(
            icon = Icons.Outlined.LocalFireDepartment,
            value = ui.trainingWeeks.current,
            unit = pluralStringResource(R.plurals.dash_weeks, ui.trainingWeeks.current),
            label = stringResource(R.string.dash_streak_training),
            best = ui.trainingWeeks.best,
            warning = null,
            modifier = Modifier.weight(1f),
        )
        StreakTile(
            icon = Icons.Outlined.Restaurant,
            value = ui.logging.current,
            unit = pluralStringResource(R.plurals.dash_days, ui.logging.current),
            label = stringResource(R.string.dash_streak_logging),
            best = ui.logging.best,
            warning = if (ui.logging.atRisk) stringResource(R.string.dash_streak_log_today) else null,
            modifier = Modifier.weight(1f),
        )
        StreakTile(
            icon = Icons.Outlined.TrackChanges,
            value = ui.onTarget.current,
            unit = pluralStringResource(R.plurals.dash_days, ui.onTarget.current),
            label = stringResource(R.string.dash_streak_on_target),
            best = ui.onTarget.best,
            warning = null,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StreakTile(icon: ImageVector, value: Int, unit: String, label: String, best: Int, warning: String?, modifier: Modifier) {
    val description = "$label: $value $unit. " + stringResource(R.string.dash_best, best)
    Card(
        modifier.fillMaxHeight().clearAndSetSemantics { contentDescription = description + (warning?.let { ". $it" } ?: "") },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(12.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = if (value > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
            Text("$value", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
            Text(unit, style = MaterialTheme.typography.labelMedium)
            Text(label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.dash_best, best), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (warning != null) {
                Text(warning, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun WeekStrip(ui: DashboardUi) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.dash_last_7_days), style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                ui.week.forEach { day ->
                    val isToday = day.date == ui.today
                    val dayName = day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                    val status = listOfNotNull(
                        stringResource(R.string.dash_legend_trained).takeIf { day.trained },
                        stringResource(R.string.dash_legend_logged).takeIf { day.logged && !day.onTarget },
                        stringResource(R.string.dash_legend_on_target).takeIf { day.onTarget },
                    ).joinToString(", ")
                    Column(
                        Modifier.weight(1f).clearAndSetSemantics { contentDescription = "$dayName ${day.date.dayOfMonth}: $status" },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            dayName.take(3).replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                            color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val primary = MaterialTheme.colorScheme.primary
                        Box(
                            Modifier.size(30.dp)
                                .background(if (day.trained) primary else Color.Transparent, CircleShape)
                                .border(if (isToday) 2.dp else 1.dp, if (day.trained || isToday) primary else MaterialTheme.colorScheme.outlineVariant, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (day.trained) {
                                Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                            } else {
                                Text("${day.date.dayOfMonth}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        val foodColor = when {
                            day.onTarget -> Color(0xFF2E9D5B)
                            day.logged -> MaterialTheme.colorScheme.outline
                            else -> Color.Transparent
                        }
                        Box(Modifier.size(8.dp).background(foodColor, CircleShape))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Legend(MaterialTheme.colorScheme.primary, stringResource(R.string.dash_legend_trained))
                Legend(MaterialTheme.colorScheme.outline, stringResource(R.string.dash_legend_logged))
                Legend(Color(0xFF2E9D5B), stringResource(R.string.dash_legend_on_target))
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(" $label", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TrainingCard(ui: DashboardUi, onStart: (Template) -> Unit, onOpen: (Session) -> Unit, onOpenSession: (Long) -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.dash_training_today), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                Text(
                    stringResource(R.string.calendar_week_progress, ui.sessionsThisWeek, ui.weeklyGoal),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when {
                ui.inProgress != null -> SessionLine(ui.inProgress, stringResource(R.string.calendar_in_progress)) {
                    Button(onClick = { onOpen(ui.inProgress) }) { Text(stringResource(R.string.calendar_resume)) }
                }
                ui.doneToday != null -> SessionLine(ui.doneToday, stringResource(R.string.dash_done_today)) {
                    TextButton(onClick = { onOpenSession(ui.doneToday.id) }) { Text(stringResource(R.string.dash_view)) }
                }
                ui.plannedToday != null -> SessionLine(ui.plannedToday, stringResource(R.string.dash_planned_today)) {
                    Button(onClick = { onOpen(ui.plannedToday) }) {
                        Icon(Icons.Filled.PlayArrow, null)
                        Text(stringResource(R.string.dash_start))
                    }
                }
                ui.suggested.isEmpty() -> Text(stringResource(R.string.dash_no_template), style = MaterialTheme.typography.bodyMedium)
                else -> {
                    Text(stringResource(R.string.dash_suggested), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ui.suggested.forEach { template ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(12.dp).background(Color(template.colorArgb), CircleShape))
                            Text(template.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 8.dp))
                            FilledTonalButton(onClick = { onStart(template) }) {
                                Icon(Icons.Filled.PlayArrow, null)
                                Text(stringResource(R.string.dash_start))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionLine(session: Session, status: String, action: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(Color(session.templateColorSnapshot), CircleShape))
        Column(Modifier.weight(1f).padding(start = 8.dp)) {
            Text(session.templateNameSnapshot, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        action()
    }
}

@Composable
private fun QuoteCard(ui: DashboardUi) {
    val quotes = stringArrayResource(R.array.motivation_quotes)
    if (quotes.isEmpty()) return
    val quote = quotes[MotivationPicker.quoteIndex(ui.today, quotes.size)]
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.padding(16.dp)) {
            Icon(Icons.Outlined.FormatQuote, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.padding(start = 12.dp)) {
                Text(stringResource(R.string.dash_quote_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp))
                Text(quote, style = MaterialTheme.typography.bodyLarge, fontStyle = FontStyle.Italic)
            }
        }
    }
}
