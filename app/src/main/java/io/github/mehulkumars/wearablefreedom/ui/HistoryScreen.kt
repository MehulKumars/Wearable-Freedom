package io.github.mehulkumars.wearablefreedom.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.mehulkumars.wearablefreedom.R
import io.github.mehulkumars.wearablefreedom.store.Entry
import io.github.mehulkumars.wearablefreedom.store.Mark
import java.time.Instant
import java.time.ZoneId

/** What happened and why, so that nobody has to guess whether a rule worked. */
@Composable
fun HistoryScreen(state: UiState, actions: Actions) {
    val days = remember(state.history) {
        state.history.groupBy { Instant.ofEpochMilli(it.at).atZone(ZoneId.systemDefault()).toLocalDate() }
    }
    LazyColumn(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(start = EDGE, end = EDGE, top = 28.dp, bottom = 28.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.tab_history),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.displaySmall,
                )
                if (state.history.isNotEmpty()) QuietButton(stringResource(R.string.clear), actions.clearHistory)
            }
        }
        if (state.history.isEmpty()) item {
            Text(
                stringResource(if (state.setup.keepHistory) R.string.no_history else R.string.history_off),
                Modifier.padding(top = 16.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        for ((_, entries) in days) {
            item { Heading(dayOf(entries.first().at), Modifier.padding(top = 24.dp, bottom = 4.dp)) }
            items(entries) { EntryRow(it, state) }
        }
    }
}

@Composable
private fun EntryRow(entry: Entry, state: UiState) {
    val look = entry.device?.let(state.setup.looks::get)
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        when (entry.mark) {
            Mark.PROBLEM -> Node(R.drawable.ic_warn, MaterialTheme.colorScheme.error, size = 36.dp)
            Mark.RULE -> Node(R.drawable.ic_rules, MaterialTheme.colorScheme.primary, size = 36.dp)
            Mark.CALL -> Node(R.drawable.ic_call, look?.let { wire(it.colour) } ?: MaterialTheme.colorScheme.primary, size = 36.dp)
            Mark.CONNECTED, Mark.LEFT -> Node(
                look?.let { iconOf(it.kind) } ?: R.drawable.ic_earphones,
                look?.let { wire(it.colour) } ?: MaterialTheme.colorScheme.primary,
                size = 36.dp,
                hollow = entry.mark == Mark.LEFT,
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).padding(top = 6.dp)) {
            Text(entry.title, style = MaterialTheme.typography.bodyLarge)
            if (entry.detail.isNotEmpty()) Quiet(entry.detail, Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(12.dp))
        Quiet(timeOf(entry.at), Modifier.padding(top = 8.dp))
    }
}

@Composable
fun timeOf(at: Long): String = DateUtils.formatDateTime(LocalContext.current, at, DateUtils.FORMAT_SHOW_TIME)

/** The time, with the day when it was not today. */
@Composable
fun momentOf(at: Long): String = if (DateUtils.isToday(at)) timeOf(at) else dayOf(at)

@Composable
private fun dayOf(at: Long): String = when {
    DateUtils.isToday(at) -> stringResource(R.string.today)
    DateUtils.isToday(at + DateUtils.DAY_IN_MILLIS) -> stringResource(R.string.yesterday)
    else -> DateUtils.formatDateTime(LocalContext.current, at, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL)
}
