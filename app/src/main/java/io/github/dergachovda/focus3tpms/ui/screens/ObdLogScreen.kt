package io.github.dergachovda.focus3tpms.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.dergachovda.focus3tpms.domain.ObdLogEntry
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class LogFilter(val label: String) {
    ALL("ALL"),
    TX("TX"),
    RX("RX"),
    INFO("INFO"),
    ERR("ERR"),
}

@Composable
fun ObdLogScreen(
    logs: List<ObdLogEntry>,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val clipboardManager = LocalClipboardManager.current

    var selectedFilter by remember { mutableStateOf(LogFilter.ALL) }
    var isFollowing by remember { mutableStateOf(true) }
    var isAutoScrolling by remember { mutableStateOf(false) }

    val filteredLogs = remember(logs, selectedFilter) {
        when (selectedFilter) {
            LogFilter.ALL -> logs
            LogFilter.TX -> logs.filter { it.direction == ObdLogEntry.Direction.TX }
            LogFilter.RX -> logs.filter { it.direction == ObdLogEntry.Direction.RX }
            LogFilter.INFO -> logs.filter { it.direction == ObdLogEntry.Direction.INFO }
            LogFilter.ERR -> logs.filter { it.direction == ObdLogEntry.Direction.ERROR }
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress to listState.canScrollForward }
            .collect { (isScrolling, canScrollForward) ->
                if (isScrolling && canScrollForward && !isAutoScrolling) {
                    isFollowing = false
                }
            }
    }

    LaunchedEffect(filteredLogs.lastOrNull()?.id, isFollowing) {
        if (isFollowing && filteredLogs.isNotEmpty()) {
            try {
                isAutoScrolling = true
                listState.animateScrollToItem(filteredLogs.lastIndex)
            } finally {
                isAutoScrolling = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            Text(
                text = "Raw OBD-II / UDS Log",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (selectedFilter == LogFilter.ALL) {
                    "${logs.size} entries (max 200)"
                } else {
                    "${filteredLogs.size} of ${logs.size} entries (max 200)"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isFollowing) {
                FilledTonalButton(onClick = { isFollowing = false }) {
                    Text("Pause")
                }
            } else {
                OutlinedButton(onClick = { isFollowing = true }) {
                    Text("Follow")
                }
            }
            OutlinedButton(
                onClick = {
                    clipboardManager.setText(AnnotatedString(formatLogsForClipboard(filteredLogs)))
                },
                enabled = filteredLogs.isNotEmpty(),
            ) {
                Text("Copy")
            }
            OutlinedButton(
                onClick = onClearLogs,
                enabled = logs.isNotEmpty(),
            ) {
                Text("Clear")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LogFilter.entries.forEach { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { selectedFilter = filter },
                    label = { Text(filter.label) },
                )
            }
        }

        if (filteredLogs.isEmpty()) {
            Text(
                text = if (logs.isEmpty()) {
                    "No OBD traffic yet. Start Mock mode or connect to an ELM327 adapter to inspect raw AT & UDS 22 frames."
                } else {
                    "No ${selectedFilter.label} entries in the current log buffer."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            SelectionContainer(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(
                        items = filteredLogs,
                        key = { entry -> entry.id },
                    ) { entry ->
                        LogEntryRow(entry)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                    }
                }
            }
        }
    }
}

@Composable
private fun LogEntryRow(entry: ObdLogEntry) {
    val tagColor = when (entry.direction) {
        ObdLogEntry.Direction.TX -> Color(0xFF38BDF8)
        ObdLogEntry.Direction.RX -> Color(0xFF22C55E)
        ObdLogEntry.Direction.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
        ObdLogEntry.Direction.ERROR -> Color(0xFFEF4444)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = formatLogTime(entry.timestampMillis),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = entry.direction.name.padEnd(5),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = tagColor,
        )
        Text(
            text = entry.payload.replace("\r", " "),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(1f),
        )
    }
}

private val LOG_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault())

private fun formatLogTime(timestampMillis: Long): String =
    LOG_TIME_FORMATTER.format(Instant.ofEpochMilli(timestampMillis))

private fun formatLogsForClipboard(entries: List<ObdLogEntry>): String =
    entries.joinToString(separator = "\n") { entry ->
        "${formatLogTime(entry.timestampMillis)} ${entry.direction.name.padEnd(5)} ${entry.payload.replace("\r", " ")}"
    }
