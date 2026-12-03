package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.RuleActionMode
import com.example.data.RuleElementType
import com.example.data.ScreenRuleEntity
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ElementEditorSheet(
    scopeDisplayName: String,
    elementType: String,
    originalText: String,
    existingRule: ScreenRuleEntity?,
    onDismiss: () -> Unit,
    onSaveText: (String) -> Unit,
    onHideElement: () -> Unit,
    onSaveImage: (Uri?) -> Unit,
    onRestoreOriginal: (() -> Unit)?
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val initialMode = when {
        existingRule != null -> existingRule.actionMode
        elementType == RuleElementType.IMAGE -> RuleActionMode.REPLACE_IMAGE
        else -> RuleActionMode.REPLACE_TEXT
    }

    var selectedMode by remember { mutableStateOf(initialMode) }
    var textValue by remember {
        mutableStateOf(
            when {
                existingRule != null && existingRule.actionMode == RuleActionMode.REPLACE_TEXT -> existingRule.newText
                elementType == RuleElementType.TEXT -> originalText
                else -> ""
            }
        )
    }
    var pickedImageUri by remember { mutableStateOf<Uri?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedImageUri = uri
            selectedMode = RuleActionMode.REPLACE_IMAGE
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("element_editor_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (elementType == RuleElementType.IMAGE) Icons.Rounded.Image else Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tahlil qilish",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$scopeDisplayName • ${if (elementType == RuleElementType.IMAGE) "Rasm elementi" else "Matn elementi"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Original value preview box
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(12.dp)
            ) {
                Text(
                    text = "ASL QIYMAT",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = originalText.ifBlank { "(Boʻsh qiymat)" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val modes = listOf(
                RuleActionMode.REPLACE_TEXT to "Matn",
                RuleActionMode.HIDE to "Oʻchirish",
                RuleActionMode.REPLACE_IMAGE to "Rasm"
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                modes.forEachIndexed { index, (mode, label) ->
                    SegmentedButton(
                        selected = selectedMode == mode,
                        onClick = { selectedMode = mode },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                        modifier = Modifier.testTag("mode_tab_$mode")
                    ) {
                        Text(label, maxLines = 1)
                    }
                }
            }

            when (selectedMode) {
                RuleActionMode.REPLACE_TEXT -> {
                    OutlinedTextField(
                        value = textValue,
                        onValueChange = { textValue = it },
                        label = { Text("Yangi matn") },
                        placeholder = { Text("Matnni kiriting...") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_text_input")
                    )
                }

                RuleActionMode.HIDE -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.1f))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                                RoundedCornerShape(14.dp)
                            )
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = "Bu element sahifadan butunlay oʻchiriladi va keyingi kirishlarda ham koʻrinmaydi.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                RuleActionMode.REPLACE_IMAGE -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val previewModel: Any? = pickedImageUri
                            ?: existingRule?.customImagePath?.takeIf { it.isNotBlank() }?.let { File(it) }

                        if (previewModel != null) {
                            AsyncImage(
                                model = previewModel,
                                contentDescription = "Tanlangan rasm",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline,
                                        RoundedCornerShape(14.dp)
                                    )
                            )
                        }

                        FilledTonalButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("pick_photo_button")
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (previewModel == null) "Telefondan rasm tanlash" else "Boshqa rasm tanlash")
                        }
                    }
                }
            }

            if (existingRule != null && onRestoreOriginal != null) {
                TextButton(
                    onClick = onRestoreOriginal,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.tertiary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("restore_original_button")
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Asl holatiga qaytarish")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("editor_cancel_button")
                ) {
                    Text("Bekor qilish")
                }

                val canConfirm = when (selectedMode) {
                    RuleActionMode.REPLACE_TEXT -> textValue.isNotBlank()
                    RuleActionMode.HIDE -> true
                    RuleActionMode.REPLACE_IMAGE -> pickedImageUri != null ||
                        !existingRule?.customImagePath.isNullOrBlank()
                    else -> false
                }

                Button(
                    onClick = {
                        when (selectedMode) {
                            RuleActionMode.REPLACE_TEXT -> onSaveText(textValue.trim())
                            RuleActionMode.HIDE -> onHideElement()
                            RuleActionMode.REPLACE_IMAGE -> onSaveImage(pickedImageUri)
                        }
                    },
                    enabled = canConfirm,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("editor_ok_button")
                ) {
                    Icon(
                        imageVector = if (selectedMode == RuleActionMode.HIDE) Icons.Rounded.DeleteOutline else Icons.Rounded.Check,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
