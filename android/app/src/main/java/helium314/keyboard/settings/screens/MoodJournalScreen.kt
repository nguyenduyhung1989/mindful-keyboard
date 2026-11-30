// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.mindful.DaySummary
import helium314.keyboard.latin.mindful.Mood
import helium314.keyboard.latin.mindful.MoodJournal
import helium314.keyboard.latin.mindful.wordRes
import helium314.keyboard.settings.SearchScreen
import helium314.keyboard.settings.dialogs.ConfirmationDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** "Nhật ký cảm xúc": today in words, the last 7 days as stacked bars, and the way to delete the journal. */
@Composable
fun MoodJournalScreen(onClickBack: () -> Unit) {
    SearchScreen(
        onClickBack = onClickBack,
        title = { Text(stringResource(R.string.mindful_journal_title)) },
        filteredItems = { emptyList<Unit>() },
        itemContent = { },
        icon = { }, // nothing to search here
        content = { JournalContent(Modifier.verticalScroll(rememberScrollState())) },
    )
}

private const val DAYS_SHOWN = 7

/** What the screen shows. [hasEvents] is true when there is anything in the file, even older than the 7 days. */
private data class JournalState(val days: List<DaySummary>, val hasEvents: Boolean)

/** One color per mood, picked to be readable on a light and on a dark background; the words next to them carry the meaning too. */
private fun Mood.chartColor(): Color = when (this) {
    Mood.POSITIVE -> Color(0xFF43A047)
    Mood.ANGRY -> Color(0xFFE53935)
    Mood.SAD -> Color(0xFF1E88E5)
    Mood.STRESSED -> Color(0xFFFB8C00)
    Mood.NEUTRAL -> Color.Gray
}

/** From the bottom of a bar up. */
private val STACK_ORDER = listOf(Mood.POSITIVE, Mood.STRESSED, Mood.SAD, Mood.ANGRY)

/** The order of the words in "2 lần đang nóng, 1 lần buồn, 3 lần vui". */
private val SENTENCE_ORDER = listOf(Mood.ANGRY, Mood.STRESSED, Mood.SAD, Mood.POSITIVE)

@Composable
private fun JournalContent(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var state by remember { mutableStateOf<JournalState?>(null) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var version by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(version) {
        state = withContext(Dispatchers.IO) {
            val journal = MoodJournal.getInstance(ctx)
            JournalState(journal.dailySummary(DAYS_SHOWN), journal.events().isNotEmpty())
        }
    }

    val current = state ?: return
    val days = current.days
    Column(modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (days.all { it.total == 0 }) {
            Text(stringResource(R.string.mindful_journal_empty), style = MaterialTheme.typography.bodyLarge)
        } else {
            Text(stringResource(R.string.mindful_journal_today), style = MaterialTheme.typography.titleLarge)
            Text(todayText(days.last()), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.mindful_journal_week), style = MaterialTheme.typography.titleLarge)
            WeekChart(days)
            Legend()
            if (MoodJournal.needsGentleTips(days)) GentleCard()
        }
        if (current.hasEvents) {
            OutlinedButton(onClick = { showDeleteDialog = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.mindful_journal_clear), color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (showDeleteDialog) {
        ConfirmationDialog(
            onDismissRequest = { showDeleteDialog = false },
            onConfirmed = {
                state = JournalState(days.map { DaySummary(it.dayStartMillis, it.counts.mapValues { 0 }) }, false) // answer at once
                scope.launch {
                    withContext(Dispatchers.IO) { MoodJournal.getInstance(ctx).clear() }
                    version++
                }
                Toast.makeText(ctx, R.string.mindful_journal_cleared, Toast.LENGTH_LONG).show()
            },
            title = { Text(stringResource(R.string.mindful_journal_clear_question)) },
            confirmButtonText = stringResource(R.string.mindful_journal_clear_yes),
            cancelButtonText = stringResource(R.string.mindful_journal_clear_no),
            content = { Text(stringResource(R.string.mindful_journal_clear_message)) },
        )
    }
}

/** "2 lần đang nóng, 1 lần buồn, 3 lần vui", or a line saying there is nothing today. */
@Composable
private fun todayText(today: DaySummary): String {
    return countsText(today) ?: stringResource(R.string.mindful_journal_today_none)
}

@Composable
internal fun countsText(day: DaySummary): String? {
    val resources = LocalContext.current.resources
    LocalConfiguration.current
    val parts = SENTENCE_ORDER.mapNotNull { mood ->
        val count = day.counts[mood] ?: 0
        val word = mood.wordRes()
        if (count > 0 && word != null) resources.getQuantityString(R.plurals.mindful_count_phrase, count, count, resources.getString(word)) else null
    }
    return if (parts.isEmpty()) null else parts.joinToString(", ")
}

@Composable
private fun WeekChart(days: List<DaySummary>) {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val weekday = remember(locale) { SimpleDateFormat("EEE", locale) }
    val date = remember(locale) { SimpleDateFormat("d/M", locale) }
    val axisColor = MaterialTheme.colorScheme.outline
    val maxTotal = maxOf(1, days.maxOf { it.total })
    val description = days.map { day -> // map is inline, so the texts can be read inside
        stringResource(R.string.mindful_chart_day, "${weekday.format(Date(day.dayStartMillis))} ${date.format(Date(day.dayStartMillis))}",
            countsText(day) ?: stringResource(R.string.mindful_chart_day_none))
    }.joinToString(". ")
    val chartDescription = stringResource(R.string.mindful_chart_description) + ". " + description

    Column(Modifier.fillMaxWidth().semantics { contentDescription = chartDescription }) {
        Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            val slot = size.width / days.size
            val barWidth = slot * 0.6f
            val baseline = size.height
            days.forEachIndexed { i, day ->
                val left = i * slot + (slot - barWidth) / 2
                var bottom = baseline
                for (mood in STACK_ORDER) {
                    val count = day.counts[mood] ?: 0
                    if (count == 0) continue
                    val h = (size.height - 4.dp.toPx()) * count / maxTotal
                    drawRect(mood.chartColor(), Offset(left, bottom - h), Size(barWidth, h))
                    bottom -= h
                }
            }
            drawLine(axisColor, Offset(0f, baseline), Offset(size.width, baseline), strokeWidth = 2.dp.toPx())
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            days.forEachIndexed { i, day ->
                val isToday = i == days.lastIndex
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val style = MaterialTheme.typography.bodySmall
                    val weight = if (isToday) FontWeight.Bold else FontWeight.Normal
                    Text(weekday.format(Date(day.dayStartMillis)), style = style, fontWeight = weight, textAlign = TextAlign.Center, maxLines = 1)
                    Text(date.format(Date(day.dayStartMillis)), style = style, fontWeight = weight, textAlign = TextAlign.Center, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Legend() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(listOf(Mood.ANGRY, Mood.STRESSED), listOf(Mood.SAD, Mood.POSITIVE)).forEach { rowMoods ->
            Row(Modifier.fillMaxWidth()) {
                rowMoods.forEach { mood ->
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(18.dp).background(mood.chartColor(), RoundedCornerShape(4.dp)))
                        val word = mood.wordRes()?.let { stringResource(it) } ?: ""
                        Text(word.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

/** Shown when at least 3 of the last 7 days had more heavy moments than light ones. Plain tips, nothing medical. */
@Composable
private fun GentleCard() {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.mindful_tips_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.mindful_tips_intro), style = MaterialTheme.typography.bodyLarge)
            listOf(R.string.mindful_tip_walk, R.string.mindful_tip_sleep, R.string.mindful_tip_talk).forEach {
                Text("•  " + stringResource(it), style = MaterialTheme.typography.bodyLarge)
            }
            Text(stringResource(R.string.mindful_tips_long), style = MaterialTheme.typography.bodyLarge)
        }
    }
}
