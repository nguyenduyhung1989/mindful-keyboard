// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import helium314.keyboard.latin.R
import helium314.keyboard.latin.mindful.CheckInAnswer
import helium314.keyboard.latin.mindful.DaySummary
import helium314.keyboard.latin.mindful.MindfulPolicy
import helium314.keyboard.latin.mindful.MindfulSettings
import helium314.keyboard.latin.mindful.MoodJournal
import helium314.keyboard.latin.mindful.labelRes
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.NextScreenIcon
import helium314.keyboard.latin.utils.mkAccent
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.GroupedRow
import helium314.keyboard.settings.GroupedRows
import helium314.keyboard.settings.LocalGroupAccent
import helium314.keyboard.settings.SearchScreen
import helium314.keyboard.settings.dialogs.ListPickerDialog
import helium314.keyboard.settings.preferences.Preference
import helium314.keyboard.settings.preferences.PreferenceCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** "Chánh niệm", the second tab: how do you feel today, the journal, and the switches of the mindfulness layer. */
@Composable
fun MindfulnessScreen(onClickBack: () -> Unit, onClickJournal: () -> Unit) {
    SearchScreen(
        onClickBack = onClickBack,
        title = { Text(stringResource(R.string.mindful_title)) },
        filteredItems = { emptyList<Unit>() },
        itemContent = { },
        icon = { }, // nothing to search here
        topLevel = true,
        content = { MindfulnessContent(onClickJournal, Modifier.verticalScroll(rememberScrollState())) },
    )
}

@Composable
private fun MindfulnessContent(onClickJournal: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val prefs = ctx.prefs()
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf(MindfulSettings.from(prefs)) }
    var showHoursDialog by rememberSaveable { mutableStateOf(false) }
    var answered by rememberSaveable { mutableStateOf<CheckInAnswer?>(null) }
    var answerSaved by rememberSaveable { mutableStateOf(true) }
    var today by remember { mutableStateOf<DaySummary?>(null) }
    var version by remember { mutableIntStateOf(0) }
    val on = settings.enabled // the rows under the master switch rest when it is off

    // the summary of today follows the journal, also after an answer given here
    LaunchedEffect(version) {
        today = withContext(Dispatchers.IO) { MoodJournal.getInstance(ctx).dailySummary(1).last() }
    }

    fun change(key: String, value: Boolean) {
        prefs.edit { putBoolean(key, value) }
        settings = MindfulSettings.from(prefs)
    }

    // the same as an answer on the keyboard: it goes to the journal (when the journal is on) and counts as today's check-in
    fun answer(answer: CheckInAnswer) {
        val current = MindfulSettings.from(prefs)
        val event = MindfulPolicy().checkInEvent(current, answer)
        MindfulSettings.markCheckIn(prefs, System.currentTimeMillis())
        answered = answer
        answerSaved = event != null
        scope.launch {
            withContext(Dispatchers.IO) { event?.let { MoodJournal.getInstance(ctx).record(it) } }
            version++
        }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        if (on)
            CheckInHero(answered, answerSaved, ::answer, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        else
            MindfulnessOffHero({ change(Settings.PREF_MINDFUL_ENABLED, true) }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

        // today, and the way to the journal
        CompositionLocalProvider(LocalGroupAccent provides 0) {
            Spacer(Modifier.height(16.dp))
            val positions = GroupedRows.positions(2)
            GroupedRow(positions[0]) { TodaySummary(today) }
            // always open: looking at the journal, or deleting it, must not depend on the switch
            GroupedRow(positions[1]) {
                Preference(
                    name = stringResource(R.string.mindful_journal_row_title),
                    description = stringResource(R.string.mindful_journal_row_summary),
                    onClick = onClickJournal,
                ) { NextScreenIcon() }
            }
        }

        CompositionLocalProvider(LocalGroupAccent provides 1) {
            PreferenceCategory(stringResource(R.string.mk_mind_group_settings))
            val positions = GroupedRows.positions(5)
            GroupedRow(positions[0]) {
                SwitchRow(
                    title = stringResource(R.string.mindful_master_title),
                    summary = stringResource(R.string.mindful_master_summary),
                    checked = settings.enabled,
                    enabled = true,
                ) { change(Settings.PREF_MINDFUL_ENABLED, it) }
            }
            GroupedRow(positions[1]) {
                SwitchRow(
                    title = stringResource(R.string.mindful_nudges_title),
                    summary = stringResource(R.string.mindful_nudges_summary),
                    checked = settings.nudges,
                    enabled = on,
                ) { change(Settings.PREF_MINDFUL_NUDGES, it) }
            }
            GroupedRow(positions[2]) {
                SwitchRow(
                    title = stringResource(R.string.mindful_send_pause_title),
                    summary = stringResource(R.string.mindful_send_pause_summary),
                    checked = settings.sendPause,
                    enabled = on,
                ) { change(Settings.PREF_MINDFUL_SEND_PAUSE, it) }
            }
            GroupedRow(positions[3]) {
                Preference(
                    name = stringResource(R.string.mindful_check_in_title),
                    description = stringResource(R.string.mindful_check_in_summary),
                    onClick = { if (on) showHoursDialog = true },
                    modifier = Modifier.alpha(if (on) 1f else DISABLED_ALPHA),
                    value = { Text(stringResource(checkInHoursName(settings.checkInHours)), style = MaterialTheme.typography.bodyLarge) },
                )
            }
            GroupedRow(positions[4]) {
                SwitchRow(
                    title = stringResource(R.string.mindful_journal_switch_title),
                    summary = stringResource(R.string.mindful_journal_switch_summary),
                    checked = settings.journal,
                    enabled = on,
                ) { change(Settings.PREF_MINDFUL_JOURNAL, it) }
            }
        }
        Text(
            stringResource(R.string.mindful_check_in_night_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 12.dp).alpha(if (on) 1f else DISABLED_ALPHA),
        )
        Text(
            stringResource(R.string.mindful_privacy),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 12.dp),
        )
        Spacer(Modifier.height(16.dp))
    }

    if (showHoursDialog) {
        ListPickerDialog(
            onDismissRequest = { showHoursDialog = false },
            items = MindfulSettings.CHECK_IN_HOURS_CHOICES,
            selectedItem = settings.checkInHours,
            title = { Text(stringResource(R.string.mindful_check_in_title)) },
            getItemName = { stringResource(checkInHoursName(it)) },
            onItemSelected = {
                prefs.edit { putInt(Settings.PREF_MINDFUL_CHECK_IN_HOURS, it) }
                settings = MindfulSettings.from(prefs)
            },
        )
    }
}

private const val DISABLED_ALPHA = 0.4f

private fun checkInHoursName(hours: Int): Int = when (hours) {
    0 -> R.string.mindful_check_in_off
    2 -> R.string.mindful_check_in_2h
    24 -> R.string.mindful_check_in_24h
    else -> R.string.mindful_check_in_4h
}

/** "How are you feeling today?" with the five answers as big friendly chips. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheckInHero(answered: CheckInAnswer?, saved: Boolean, onAnswer: (CheckInAnswer) -> Unit, modifier: Modifier = Modifier) {
    val accent = mkAccent(0)
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(accent.container)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(stringResource(R.string.mindful_checkin_question), style = MaterialTheme.typography.titleLarge, color = accent.onContainer)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            maxItemsInEachRow = 3,
            modifier = Modifier.fillMaxWidth(),
        ) {
            CheckInAnswer.entries.forEach { answer ->
                val label = stringResource(answer.labelRes())
                val selected = answer == answered
                Surface(
                    onClick = { onAnswer(answer) },
                    modifier = Modifier.weight(1f).heightIn(min = 88.dp).semantics { contentDescription = label },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
                ) {
                    Column(
                        Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(answer.emoji, fontSize = 34.sp)
                        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        val note = when {
            answered == null -> stringResource(R.string.mk_mind_hero_hint)
            saved -> stringResource(R.string.mindful_checkin_thanks)
            else -> stringResource(R.string.mindful_checkin_thanks) + " " + stringResource(R.string.mk_mind_hero_not_saved)
        }
        Text(note, style = MaterialTheme.typography.bodyMedium, color = accent.onContainer)
    }
}

/** What the hero says when mindfulness is off: one button turns it on. */
@Composable
private fun MindfulnessOffHero(onTurnOn: () -> Unit, modifier: Modifier = Modifier) {
    val accent = mkAccent(2)
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(accent.container)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.mk_mind_off_title), style = MaterialTheme.typography.titleLarge, color = accent.onContainer)
        Text(stringResource(R.string.mk_mind_off_text), style = MaterialTheme.typography.bodyLarge, color = accent.onContainer)
        Button(onClick = onTurnOn, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = CircleShape) {
            Text(stringResource(R.string.mindful_master_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** The small "today" box: the counts of the journal in words. */
@Composable
private fun TodaySummary(today: DaySummary?) {
    Column(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.Center) {
        Text(
            stringResource(R.string.mindful_journal_today),
            style = MaterialTheme.typography.titleSmall,
            color = mkAccent(LocalGroupAccent.current).title,
        )
        val words = today?.let { countsText(it) } ?: stringResource(R.string.mindful_journal_today_none)
        Text(words, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 2.dp))
    }
}

/** A settings row with a big switch; when [enabled] is false it is dimmed and does nothing. */
@Composable
private fun SwitchRow(title: String, summary: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Preference(
        name = title,
        description = summary,
        onClick = { if (enabled) onChange(!checked) },
        modifier = Modifier.alpha(if (enabled) 1f else DISABLED_ALPHA),
    ) {
        Switch(checked = checked, enabled = enabled, onCheckedChange = onChange)
    }
}
