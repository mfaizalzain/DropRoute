package com.fmz.droproute.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fmz.droproute.domain.parser.MalaysianLabelParser

data class StopFormData(
    val stopId: Long? = null,
    val fullAddress: String = "",
    val unitOrBuilding: String = "",
    val recipientName: String = "",
    val phoneNumber: String = "",
    val note: String = "",
    val parcelCount: Int = 1,
    val presetLatitude: Double? = null,
    val presetLongitude: Double? = null
)

private val QUICK_NOTE_CHIPS = listOf(
    "Leave at guardhouse",
    "Call on arrival",
    "Lobby drop-off",
    "COD"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditStopSheet(
    title: String,
    initialData: StopFormData,
    confirmButtonLabel: String = "Save Stop",
    showPasteAction: Boolean = true,
    isSaving: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (StopFormData) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    var fullAddress by remember(initialData) { mutableStateOf(initialData.fullAddress) }
    var unitOrBuilding by remember(initialData) { mutableStateOf(initialData.unitOrBuilding) }
    var recipientName by remember(initialData) { mutableStateOf(initialData.recipientName) }
    var phoneNumber by remember(initialData) { mutableStateOf(initialData.phoneNumber) }
    var note by remember(initialData) { mutableStateOf(initialData.note) }
    var parcelCount by remember(initialData) { mutableIntStateOf(initialData.parcelCount.coerceAtLeast(1)) }
    var presetLat by remember(initialData) { mutableStateOf(initialData.presetLatitude) }
    var presetLng by remember(initialData) { mutableStateOf(initialData.presetLongitude) }
    var pasteFeedback by remember { mutableStateOf<String?>(null) }

    fun applyParsedText(raw: String) {
        val parsed = MalaysianLabelParser.parse(raw)
        if (parsed.fullAddress.isNotBlank()) fullAddress = parsed.fullAddress
        if (!parsed.unitOrBuilding.isNullOrBlank()) unitOrBuilding = parsed.unitOrBuilding
        if (!parsed.recipientName.isNullOrBlank()) recipientName = parsed.recipientName
        if (!parsed.phoneNumber.isNullOrBlank()) phoneNumber = parsed.phoneNumber
        if (!parsed.note.isNullOrBlank()) note = parsed.note
        if (parsed.parcelCount > 1) parcelCount = parsed.parcelCount
        if (parsed.extractedLatitude != null && parsed.extractedLongitude != null) {
            presetLat = parsed.extractedLatitude
            presetLng = parsed.extractedLongitude
            pasteFeedback = "Parsed address & GPS pin"
        } else {
            pasteFeedback = "Auto-parsed from pasted text"
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        enabled = !isSaving
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete stop",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Delete",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (showPasteAction) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = {
                            val clipText = clipboardManager.getText()?.text
                            if (!clipText.isNullOrBlank()) {
                                applyParsedText(clipText)
                            } else {
                                pasteFeedback = "Clipboard is empty"
                            }
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Paste & Auto-Fill")
                    }

                    if (fullAddress.contains("\n") || fullAddress.contains("http", ignoreCase = true)) {
                        FilledTonalButton(
                            onClick = { applyParsedText(fullAddress) },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Parse")
                        }
                    }
                }

                if (pasteFeedback != null) {
                    Text(
                        text = pasteFeedback!!,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            OutlinedTextField(
                value = fullAddress,
                onValueChange = { fullAddress = it },
                label = { Text("Full Address *") },
                placeholder = { Text("e.g. No. 12, Jalan SS15/4, 47500 Subang Jaya, Selangor") },
                minLines = 2,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = unitOrBuilding,
                onValueChange = { unitOrBuilding = it },
                label = { Text("Unit / Condo / Building") },
                placeholder = { Text("e.g. Blok B, Level 12, Unit 03") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = recipientName,
                    onValueChange = { recipientName = it },
                    label = { Text("Recipient") },
                    placeholder = { Text("Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.weight(1f)
                )

                OutlinedTextField(
                    value = phoneNumber,
                    onValueChange = { phoneNumber = it },
                    label = { Text("Phone (MY)") },
                    placeholder = { Text("012-3456789") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.weight(1f)
                )
            }

            // Parcel count stepper for grouping multiple boxes at one condo/building
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Inventory2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Column {
                        Text(
                            text = "Parcels at this stop",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Group multiple parcels for same unit/condo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = { if (parcelCount > 1) parcelCount-- },
                        enabled = parcelCount > 1 && !isSaving,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease parcel count")
                    }
                    Text(
                        text = "$parcelCount",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    FilledTonalIconButton(
                        onClick = { if (parcelCount < 99) parcelCount++ },
                        enabled = !isSaving,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase parcel count")
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Delivery Note") },
                placeholder = { Text("e.g. Leave at guardhouse") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QUICK_NOTE_CHIPS.forEach { chip ->
                    AssistChip(
                        onClick = {
                            note = if (note.isBlank()) chip else "$note, $chip"
                        },
                        label = { Text(chip) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    onConfirm(
                        StopFormData(
                            stopId = initialData.stopId,
                            fullAddress = fullAddress.trim(),
                            unitOrBuilding = unitOrBuilding.trim(),
                            recipientName = recipientName.trim(),
                            phoneNumber = phoneNumber.trim(),
                            note = note.trim(),
                            parcelCount = parcelCount,
                            presetLatitude = presetLat,
                            presetLongitude = presetLng
                        )
                    )
                },
                enabled = fullAddress.isNotBlank() && !isSaving,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Geocoding & Saving...")
                } else {
                    Text(
                        text = confirmButtonLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
