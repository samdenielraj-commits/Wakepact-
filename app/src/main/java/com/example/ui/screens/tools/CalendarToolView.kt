package com.example.ui.screens.tools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.CalendarUiData
import com.example.tools.CalendarRulesEngine
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSemanticColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

private val WEEKDAY_HEADERS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

@Composable
fun CalendarToolView(
    data: CalendarUiData,
    onAddNote: (dateKey: String, note: String) -> Unit,
    onDeleteNote: (dateKey: String, index: Int) -> Unit,
    onImportJsonUri: (Uri) -> Unit,
    onExportJsonUri: (Uri) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val semantic = LocalSemanticColors.current

    val todayCal = remember { Calendar.getInstance() }
    val todayYear = todayCal.get(Calendar.YEAR)
    val todayMonth = todayCal.get(Calendar.MONTH) + 1
    val todayDay = todayCal.get(Calendar.DAY_OF_MONTH)
    val todayKey = remember { CalendarRulesEngine.formatDateKey(todayYear, todayMonth, todayDay) }

    var displayedYear by remember { mutableIntStateOf(todayYear.coerceIn(CalendarRulesEngine.MIN_YEAR, CalendarRulesEngine.MAX_YEAR)) }
    var displayedMonth by remember { mutableIntStateOf(todayMonth) } // 1..12
    var selectedDateKey by remember { mutableStateOf(todayKey) }
    var showAddNoteDialog by remember { mutableStateOf(false) }
    var noteDraft by remember { mutableStateOf("") }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) onImportJsonUri(uri)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri != null) onExportJsonUri(uri)
    }

    val monthEvents = remember(data.rules, displayedYear, displayedMonth) {
        CalendarRulesEngine.eventsForMonth(data.rules, displayedYear, displayedMonth)
    }

    val monthTitle = remember(displayedYear, displayedMonth) {
        val cal = GregorianCalendar(displayedYear, displayedMonth - 1, 1)
        SimpleDateFormat("MMMM", Locale.getDefault()).format(cal.time)
    }
    val daysInMonth = remember(displayedYear, displayedMonth) {
        CalendarRulesEngine.daysInMonth(displayedYear, displayedMonth)
    }
    val startOffset = remember(displayedYear, displayedMonth) {
        CalendarRulesEngine.firstDayOfWeekOffset(displayedYear, displayedMonth)
    }

    val hasFestivalDataForYear = data.rules.hasFestivalDataForYear(displayedYear)

    // Ensure selected date details render safely even across year changes
    val selectedParts = remember(selectedDateKey) {
        val parts = selectedDateKey.split('-')
        Triple(
            parts.getOrNull(0)?.toIntOrNull() ?: displayedYear,
            parts.getOrNull(1)?.toIntOrNull() ?: displayedMonth,
            parts.getOrNull(2)?.toIntOrNull() ?: 1,
        )
    }
    val selectedCal = remember(selectedParts) {
        val (y, m, d) = selectedParts
        val maxD = CalendarRulesEngine.daysInMonth(y, m)
        GregorianCalendar(y, m - 1, d.coerceIn(1, maxD))
    }
    val selectedFormattedDate = remember(selectedCal) {
        SimpleDateFormat("MMMM d, yyyy", Locale.getDefault()).format(selectedCal.time)
    }
    val selectedWeekday = remember(selectedCal) {
        SimpleDateFormat("EEEE", Locale.getDefault()).format(selectedCal.time)
    }
    val selectedMonthEvents = remember(data.rules, selectedParts) {
        CalendarRulesEngine.eventsForMonth(data.rules, selectedParts.first, selectedParts.second)
    }
    val selectedEvents = selectedMonthEvents[selectedDateKey].orEmpty()
    val selectedNotes = data.notesByDate[selectedDateKey].orEmpty()

    val jumpToToday: () -> Unit = {
        displayedYear = todayYear.coerceIn(CalendarRulesEngine.MIN_YEAR, CalendarRulesEngine.MAX_YEAR)
        displayedMonth = todayMonth
        selectedDateKey = todayKey
    }

    val shiftMonth: (Int) -> Unit = { delta ->
        var nextM = displayedMonth + delta
        var nextY = displayedYear
        if (nextM < 1) {
            nextM = 12
            nextY -= 1
        } else if (nextM > 12) {
            nextM = 1
            nextY += 1
        }
        if (nextY in CalendarRulesEngine.MIN_YEAR..CalendarRulesEngine.MAX_YEAR) {
            displayedYear = nextY
            displayedMonth = nextM
        }
    }

    val shiftYear: (Int) -> Unit = { delta ->
        val nextY = (displayedYear + delta).coerceIn(CalendarRulesEngine.MIN_YEAR, CalendarRulesEngine.MAX_YEAR)
        displayedYear = nextY
        val safeDay = selectedParts.third.coerceAtMost(CalendarRulesEngine.daysInMonth(nextY, displayedMonth))
        selectedDateKey = CalendarRulesEngine.formatDateKey(nextY, displayedMonth, safeDay)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("calendar_tool_view"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 4.dp,
            bottom = contentPadding.calculateBottomPadding() + 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Month / Year Header & Today Button
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.cardBorder, RoundedCornerShape(24.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Year Switcher + Today Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { shiftYear(-1) },
                                enabled = displayedYear > CalendarRulesEngine.MIN_YEAR,
                                modifier = Modifier.testTag("calendar_prev_year"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = "Previous year",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(
                                text = displayedYear.toString(),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("calendar_year_label"),
                            )
                            IconButton(
                                onClick = { shiftYear(1) },
                                enabled = displayedYear < CalendarRulesEngine.MAX_YEAR,
                                modifier = Modifier.testTag("calendar_next_year"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Next year",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }

                        FilledTonalButton(
                            onClick = jumpToToday,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("calendar_today_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Today")
                        }
                    }

                    // Month Switcher Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { shiftMonth(-1) },
                            modifier = Modifier.testTag("calendar_prev_month"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Previous month",
                            )
                        }
                        Text(
                            text = "$monthTitle $displayedYear",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("calendar_month_label"),
                        )
                        IconButton(
                            onClick = { shiftMonth(1) },
                            modifier = Modifier.testTag("calendar_next_month"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Next month",
                            )
                        }
                    }

                    // Weekday Headers
                    Row(modifier = Modifier.fillMaxWidth()) {
                        WEEKDAY_HEADERS.forEachIndexed { idx, header ->
                            Text(
                                text = header,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (idx == 0 || idx == 6) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    // Monthly Grid
                    val totalCells = startOffset + daysInMonth
                    val rows = (totalCells + 6) / 7
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (rowIdx in 0 until rows) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                for (colIdx in 0 until 7) {
                                    val cellIndex = rowIdx * 7 + colIdx
                                    val dayNum = cellIndex - startOffset + 1
                                    if (dayNum in 1..daysInMonth) {
                                        val dateKey = CalendarRulesEngine.formatDateKey(
                                            displayedYear,
                                            displayedMonth,
                                            dayNum,
                                        )
                                        val isToday = dateKey == todayKey
                                        val isSelected = dateKey == selectedDateKey
                                        val hasSpecial = monthEvents[dateKey].orEmpty().isNotEmpty()
                                        val hasNote = data.notesByDate[dateKey].orEmpty().isNotEmpty()

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    when {
                                                        isSelected -> MaterialTheme.colorScheme.primary
                                                        isToday -> MaterialTheme.colorScheme.primaryContainer
                                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.45f)
                                                    }
                                                )
                                                .clickable { selectedDateKey = dateKey }
                                                .testTag("calendar_day_$dateKey"),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center,
                                            ) {
                                                Text(
                                                    text = dayNum.toString(),
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontFeatureSettings = "tnum",
                                                    ),
                                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                                    color = when {
                                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                                        isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                                                        else -> MaterialTheme.colorScheme.onSurface
                                                    },
                                                )
                                                if (hasSpecial || hasNote) {
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                        if (hasSpecial) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(5.dp)
                                                                    .background(
                                                                        if (isSelected) MaterialTheme.colorScheme.onPrimary
                                                                        else MaterialTheme.colorScheme.primary,
                                                                        CircleShape,
                                                                    )
                                                            )
                                                        }
                                                        if (hasNote) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(5.dp)
                                                                    .background(
                                                                        if (isSelected) MaterialTheme.colorScheme.onPrimary
                                                                        else semantic.awake,
                                                                        CircleShape,
                                                                    )
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        Spacer(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Dot Legend
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Special day",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(semantic.awake, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "User note",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Missing byYear Fallback Banner
        if (!hasFestivalDataForYear) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = semantic.warningContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, semantic.warning.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                        .testTag("calendar_missing_year_banner"),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = semantic.warning,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "Festival dates not added for this year yet — add a note or import JSON",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    noteDraft = ""
                                    showAddNoteDialog = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("calendar_fallback_add_note"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add Note", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    importLauncher.launch(arrayOf("application/json", "text/plain"))
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("calendar_fallback_import_json"),
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Import JSON", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Selected Date Detail Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.cardBorder, RoundedCornerShape(24.dp))
                    .testTag("calendar_selected_date_card"),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedFormattedDate,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "$selectedWeekday · $selectedDateKey",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                noteDraft = ""
                                showAddNoteDialog = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("calendar_add_note_button"),
                        ) {
                            Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Note")
                        }
                    }

                    // Holidays / Observances
                    if (selectedEvents.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Holidays & Observances",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            selectedEvents.forEach { ev ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Event,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = ev.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                        StatusPill(
                                            text = ev.category.uppercase(Locale.ROOT),
                                            color = MaterialTheme.colorScheme.primary,
                                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "No holidays or observances listed for this date.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    // User Notes
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Your Notes",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (selectedNotes.isEmpty()) {
                            Text(
                                text = "No notes saved for this day.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            selectedNotes.forEachIndexed { idx, note ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = semantic.awakeContainer.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = note,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(
                                            onClick = { onDeleteNote(selectedDateKey, idx) },
                                            modifier = Modifier.testTag("calendar_delete_note_$idx"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete note",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Import / Export JSON Actions Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.cardBorder, RoundedCornerShape(20.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Special Days Data (JSON)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Covered festival years: ${
                            data.rules.byYear.keys.sorted().joinToString(", ").ifEmpty { "None" }
                        }. Import or export `specialDaysRules.json` (includes notes).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                importLauncher.launch(arrayOf("application/json", "text/plain"))
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("calendar_import_json_button"),
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import JSON", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                exportLauncher.launch("specialDaysRules.json")
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("calendar_export_json_button"),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export JSON", maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    if (showAddNoteDialog) {
        AlertDialog(
            onDismissRequest = { showAddNoteDialog = false },
            title = { Text("Add Note · $selectedFormattedDate") },
            text = {
                OutlinedTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it.take(300) },
                    label = { Text("Reminder, birthday, or note") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calendar_note_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (noteDraft.isNotBlank()) {
                            onAddNote(selectedDateKey, noteDraft)
                        }
                        showAddNoteDialog = false
                    },
                    enabled = noteDraft.isNotBlank(),
                    modifier = Modifier.testTag("calendar_save_note_button"),
                ) {
                    Text("Save Note")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddNoteDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
