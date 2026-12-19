package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.alarm.FriendAlertDispatcher
import com.example.data.FriendEntity
import com.example.ui.MainUiState
import com.example.ui.components.BuddyAvatar
import com.example.ui.components.StatusPill
import com.example.ui.theme.BuddyAvatarColors
import com.example.ui.theme.LocalSemanticColors

@Composable
fun BuddiesScreen(
    uiState: MainUiState,
    onAddFriend: () -> Unit,
    onEditFriend: (FriendEntity) -> Unit,
    onSetPrimary: (FriendEntity) -> Unit,
    onDeleteFriend: (FriendEntity) -> Unit,
    onSendTestSms: (FriendEntity) -> Unit,
    onOpenSettings: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val semantic = LocalSemanticColors.current
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("buddies_list"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 16.dp,
            bottom = contentPadding.calculateBottomPadding() + 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Trusted Buddies",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Friends alerted when an alarm is missed",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // SMS Backend Readiness Card
        item {
            val apiConfigured = uiState.preferences.smsApiBaseUrl.isNotBlank()
            val cardColor = if (apiConfigured) semantic.awakeContainer else semantic.warningContainer
            val accent = if (apiConfigured) semantic.awake else semantic.warning
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = cardColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(22.dp)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (apiConfigured) Icons.Rounded.VerifiedUser else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = accent,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (apiConfigured) "SMS Backend Connected" else "Configure SMS Backend",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (apiConfigured) {
                                "Alerts POST to /api/send-sms via ${uiState.preferences.smsApiBaseUrl}"
                            } else {
                                "Add your Node/Express server URL in Settings for automatic Twilio or MSG91 SMS."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!apiConfigured) {
                        FilledTonalButton(
                            onClick = onOpenSettings,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("configure_sms_api_button"),
                        ) {
                            Text("Set URL")
                        }
                    }
                }
            }
        }

        if (uiState.friends.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, semantic.cardBorder, RoundedCornerShape(26.dp)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_buddy_empty_1797681785140),
                            contentDescription = "Two friends connected by a glowing signal",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(156.dp)
                                .clip(RoundedCornerShape(26.dp)),
                        )
                        Text(
                            text = "Add someone who's got your back",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Pick a roommate, partner, or best friend from your contacts or enter their number manually.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = onAddFriend,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.testTag("empty_add_buddy_button"),
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Add Trusted Buddy")
                        }
                    }
                }
            }
        } else {
            items(uiState.friends, key = { it.id }) { friend ->
                BuddyCard(
                    friend = friend,
                    onEdit = { onEditFriend(friend) },
                    onSetPrimary = { onSetPrimary(friend) },
                    onDelete = { onDeleteFriend(friend) },
                    onTestSms = { onSendTestSms(friend) },
                    onOpenMessages = {
                        FriendAlertDispatcher.openSmsComposer(
                            context,
                            friend.phone,
                            "Hey ${friend.name}, I added you as my SR WakePact alarm buddy!",
                        )
                    },
                    onCall = { FriendAlertDispatcher.openDialer(context, friend.phone) },
                )
            }
        }
    }
}

@Composable
private fun BuddyCard(
    friend: FriendEntity,
    onEdit: () -> Unit,
    onSetPrimary: () -> Unit,
    onDelete: () -> Unit,
    onTestSms: () -> Unit,
    onOpenMessages: () -> Unit,
    onCall: () -> Unit,
) {
    val semantic = LocalSemanticColors.current
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (friend.isPrimary) 1.5.dp else 1.dp,
                color = if (friend.isPrimary) MaterialTheme.colorScheme.primary else semantic.cardBorder,
                shape = RoundedCornerShape(24.dp),
            )
            .testTag("buddy_card_${friend.id}"),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                BuddyAvatar(friend = friend, size = 54.dp, showPrimaryBadge = true)
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = friend.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (friend.isPrimary) {
                            StatusPill(
                                text = "PRIMARY",
                                color = MaterialTheme.colorScheme.primary,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                            )
                        }
                    }
                    Text(
                        text = friend.relationship,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = friend.phone,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("edit_buddy_${friend.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit ${friend.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onTestSms,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("test_sms_buddy_${friend.id}"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Test SMS", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenMessages,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Messages", maxLines = 1)
                }
                IconButton(
                    onClick = onCall,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = "Call ${friend.name}",
                        tint = semantic.awake,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onSetPrimary,
                    enabled = !friend.isPrimary,
                    modifier = Modifier.testTag("set_primary_buddy_${friend.id}"),
                ) {
                    Icon(
                        imageVector = if (friend.isPrimary) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (friend.isPrimary) "Default Buddy" else "Make Primary")
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_buddy_${friend.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove ${friend.name}",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendEditorSheet(
    existingFriend: FriendEntity?,
    onDismiss: () -> Unit,
    onSave: (FriendEntity) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current

    var name by remember { mutableStateOf(existingFriend?.name.orEmpty()) }
    var phone by remember { mutableStateOf(existingFriend?.phone.orEmpty()) }
    var relationship by remember { mutableStateOf(existingFriend?.relationship ?: "Best Friend") }
    var colorIndex by remember { mutableIntStateOf(existingFriend?.avatarColorIndex ?: 0) }
    var isPrimary by remember { mutableStateOf(existingFriend?.isPrimary ?: false) }
    var nameError by remember { mutableStateOf(false) }
    var phoneError by remember { mutableStateOf(false) }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data ?: return@rememberLauncherForActivityResult
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            )
            runCatching {
                context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                        val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                        if (nameIdx >= 0) name = cursor.getString(nameIdx).orEmpty()
                        if (numIdx >= 0) phone = cursor.getString(numIdx).orEmpty()
                        nameError = false
                        phoneError = false
                    }
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (existingFriend == null) "Add Trusted Buddy" else "Edit Buddy",
                    style = MaterialTheme.typography.headlineMedium,
                )
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }

            // Zero-permission Android Contact Picker Intent
            OutlinedButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_PICK).apply {
                        type = ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE
                    }
                    runCatching { contactPickerLauncher.launch(intent) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("pick_from_contacts_button"),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(Icons.Rounded.Contacts, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Pick from Contacts")
            }

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it.take(40)
                    nameError = false
                },
                label = { Text("Friend's name") },
                isError = nameError,
                supportingText = if (nameError) { { Text("Enter a name") } } else null,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("buddy_name_input"),
            )

            OutlinedTextField(
                value = phone,
                onValueChange = {
                    phone = it.take(24)
                    phoneError = false
                },
                label = { Text("Mobile phone number") },
                placeholder = { Text("+1 555 019 2834") },
                isError = phoneError,
                supportingText = if (phoneError) { { Text("Enter a valid phone number") } } else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("buddy_phone_input"),
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Relationship", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("Best Friend", "Roommate", "Partner", "Family", "Sibling", "Coworker").forEach { rel ->
                        FilterChip(
                            selected = relationship == rel,
                            onClick = { relationship = rel },
                            label = { Text(rel) },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Avatar accent", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BuddyAvatarColors.forEachIndexed { idx, color ->
                        val selected = idx == colorIndex
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (selected) 3.dp else 0.dp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    shape = CircleShape,
                                )
                                .clickable { colorIndex = idx },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected color",
                                    tint = MaterialTheme.colorScheme.background,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Set as primary buddy", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Used by default for new alarms",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = isPrimary, onCheckedChange = { isPrimary = it })
            }

            Button(
                onClick = {
                    val trimmedName = name.trim()
                    val trimmedPhone = phone.trim()
                    nameError = trimmedName.isEmpty()
                    phoneError = trimmedPhone.filter { it.isDigit() }.length < 3
                    if (!nameError && !phoneError) {
                        onSave(
                            FriendEntity(
                                id = existingFriend?.id ?: 0L,
                                name = trimmedName,
                                phone = trimmedPhone,
                                relationship = relationship,
                                avatarColorIndex = colorIndex,
                                isPrimary = isPrimary,
                                smsEnabled = true,
                                createdAt = existingFriend?.createdAt ?: System.currentTimeMillis(),
                            )
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_buddy_button"),
                shape = RoundedCornerShape(18.dp),
            ) {
                Text(
                    text = if (existingFriend == null) "Save Buddy" else "Update Buddy",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}
