/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.markup.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import org.lunaris.markup.R
import org.lunaris.markup.text.TextModels

@Composable
fun ConfirmDialog(
    @StringRes title: Int,
    @StringRes message: Int,
    @StringRes confirm: Int,
    @StringRes dismiss: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_delete), contentDescription = null) },
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(message)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
            ) {
                Text(stringResource(confirm))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(dismiss)) } },
    )
}

@Composable
fun TextDialog(initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    val focus = remember { FocusRequester() }
    var value by
        rememberSaveable(stateSaver = TextFieldValue.Saver) {
            mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
        }
    val title = if (initial.isEmpty()) R.string.action_add_text else R.string.action_edit_text
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                placeholder = { Text(stringResource(R.string.text_hint)) },
                shape = MaterialTheme.shapes.large,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            LaunchedEffect(focus) { focus.requestFocus() }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(value.text.trim()) },
                enabled = value.text.isNotBlank(),
            ) {
                Text(stringResource(R.string.done))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun TextModelDialog(
    downloading: Boolean,
    progress: () -> Float,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    val size = Formatter.formatShortFileSize(LocalContext.current, TextModels.TOTAL_BYTES)
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = !downloading),
        icon = { Icon(painterResource(R.drawable.ic_scan_text), contentDescription = null) },
        title = { Text(stringResource(R.string.model_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.model_message, size))
                if (downloading) {
                    LinearProgressIndicator(progress, Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(onDownload, enabled = !downloading) {
                Text(stringResource(R.string.model_download))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun CopyTextDialog(text: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val label = stringResource(R.string.action_copy_text)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_scan_text), contentDescription = null) },
        title = { Text(label) },
        text = {
            SelectionContainer(Modifier.verticalScroll(rememberScrollState())) {
                Text(text, Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    context
                        .getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText(label, text))
                    onDismiss()
                }
            ) {
                Text(stringResource(R.string.copy_all))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
fun ColorDialog(initial: Int, onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    val start =
        remember(initial) {
            FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) }
        }
    var hue by rememberSaveable { mutableFloatStateOf(start[0]) }
    var saturation by rememberSaveable { mutableFloatStateOf(start[1]) }
    var brightness by rememberSaveable { mutableFloatStateOf(start[2]) }
    val color = Color.hsv(hue, saturation, brightness)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_custom_color)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(72.dp).background(color, MaterialTheme.shapes.extraLarge))
                GradientSlider(
                    label = R.string.color_hue,
                    value = hue,
                    range = 0f..360f,
                    colors = List(7) { Color.hsv(it * 60f, 1f, 1f) },
                    onChange = { hue = it },
                )
                GradientSlider(
                    label = R.string.color_saturation,
                    value = saturation,
                    range = 0f..1f,
                    colors =
                        listOf(
                            Color.hsv(hue, 0f, brightness),
                            Color.hsv(hue, 1f, brightness),
                        ),
                    onChange = { saturation = it },
                )
                GradientSlider(
                    label = R.string.color_brightness,
                    value = brightness,
                    range = 0f..1f,
                    colors = listOf(Color.Black, Color.hsv(hue, saturation, 1f)),
                    onChange = { brightness = it },
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(color.toArgb()) }) { Text(stringResource(R.string.done)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GradientSlider(
    @StringRes label: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    colors: List<Color>,
    onChange: (Float) -> Unit,
) {
    val description = stringResource(label)
    Column(Modifier.fillMaxWidth()) {
        Text(
            description,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.semantics { contentDescription = description },
            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.onSurface),
            track = {
                Box(
                    Modifier.fillMaxWidth()
                        .height(16.dp)
                        .background(Brush.horizontalGradient(colors), CircleShape)
                )
            },
        )
    }
}
