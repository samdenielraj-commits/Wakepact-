package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.alarm.AlarmToneCatalog
import com.example.alarm.AlarmToneOption

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmToneSelector(
    selectedToneId: String,
    customToneUri: String,
    customToneName: String,
    previewingToneId: String?,
    onSelectTone: (toneId: String) -> Unit,
    onPreviewTone: (toneId: String, customUri: String) -> Unit,
    onStopPreview: () -> Unit,
    onImportCustomTone: (Uri) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            onStopPreview()
            onImportCustomTone(uri)
        }
    }

    val toneOptions = remember(customToneUri, customToneName) {
        buildList {
            addAll(AlarmToneCatalog.builtInTones)
            if (customToneUri.isNotBlank() && customToneName.isNotBlank()) {
                add(
                    AlarmToneOption(
                        id = AlarmToneCatalog.TONE_CUSTOM,
                        title = customToneName,
                        description = "Uploaded custom audio file",
                        rawResId = null,
                    )
                )
            }
        }
    }

    val selectedOption = remember(selectedToneId, customToneName, toneOptions) {
        toneOptions.firstOrNull { it.id == selectedToneId }
            ?: AlarmToneCatalog.resolveOption(selectedToneId, customToneName)
    }

    val isPreviewingSelected = previewingToneId == selectedOption.id

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Alarm Tone",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (isPreviewingSelected) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "Playing preview",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Previewing",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
        }

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
        ) {
            OutlinedTextField(
                value = selectedOption.title,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = if (selectedOption.id == AlarmToneCatalog.TONE_CUSTOM) {
                            Icons.Rounded.AudioFile
                        } else {
                            Icons.Rounded.MusicNote
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                },
                supportingText = {
                    Text(
                        text = selectedOption.description,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                shape = RoundedCornerShape(16.dp),
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
                    .testTag("alarm_tone_dropdown"),
            )

            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                toneOptions.forEach { option ->
                    val isCurrent = option.id == selectedOption.id
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = option.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                )
                                Text(
                                    text = option.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (option.id == AlarmToneCatalog.TONE_CUSTOM) {
                                    Icons.Rounded.AudioFile
                                } else {
                                    Icons.Rounded.MusicNote
                                },
                                contentDescription = null,
                                tint = if (isCurrent) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        },
                        onClick = {
                            expanded = false
                            if (option.id != selectedToneId) {
                                onStopPreview()
                                onSelectTone(option.id)
                            }
                        },
                        modifier = Modifier.testTag("tone_option_${option.id}"),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = {
                    if (isPreviewingSelected) {
                        onStopPreview()
                    } else {
                        val uri = if (selectedOption.id == AlarmToneCatalog.TONE_CUSTOM) customToneUri else ""
                        onPreviewTone(selectedOption.id, uri)
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("preview_alarm_tone_button"),
            ) {
                Icon(
                    imageVector = if (isPreviewingSelected) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPreviewingSelected) "Stop tone preview" else "Preview alarm tone",
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isPreviewingSelected) "Stop" else "Preview",
                    maxLines = 1,
                )
            }

            OutlinedButton(
                onClick = {
                    audioPickerLauncher.launch(
                        arrayOf("audio/mpeg", "audio/wav", "audio/x-wav", "audio/*")
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .border(
                        width = 0.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0f),
                        shape = RoundedCornerShape(14.dp),
                    )
                    .testTag("upload_custom_tone_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.UploadFile,
                    contentDescription = "Upload custom MP3 or WAV tone",
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (customToneUri.isNotBlank()) "Replace Audio" else "Upload Audio",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
