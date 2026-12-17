package com.derekflores.contractorofficepro.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** A borderless text field inside a grouped card row, like an iOS Form TextField. */
@Composable
fun FormField(value: String, onChange: (String) -> Unit, placeholder: String, keyboard: KeyboardType = KeyboardType.Text,
              singleLine: Boolean = true, tag: String? = null, align: TextAlign = TextAlign.Start) {
    val color = androidx.compose.material3.LocalContentColor.current
    Box(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 13.dp)) {
        BasicTextField(
            value, onChange, singleLine = singleLine, maxLines = if (singleLine) 1 else 8,
            textStyle = TextStyle(fontFamily = Inter, fontSize = 17.sp, color = color, textAlign = align),
            cursorBrush = SolidColor(Theme.colors.accent), keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            modifier = Modifier.fillMaxWidth().let { if (tag != null) it.testTag(tag) else it },
            decorationBox = { inner ->
                if (value.isEmpty()) Text(placeholder, fontSize = 17.sp, color = Theme.colors.muted.copy(alpha = 0.7f),
                                          textAlign = align, modifier = Modifier.fillMaxWidth())
                inner()
            },
        )
    }
}

/** "Label ...... [value]" text field row (numbers, units). */
@Composable
fun LabeledField(label: String, value: String, onChange: (String) -> Unit, keyboard: KeyboardType = KeyboardType.Text,
                 prefix: String? = null, tag: String? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 17.sp)
        Spacer(Modifier.width(8.dp))
        if (prefix != null) Text(prefix, color = Theme.colors.muted, fontSize = 17.sp)
        Box(Modifier.weight(1f)) { FormField(value, onChange, "", keyboard, tag = tag, align = TextAlign.End) }
    }
}

/** iOS-style picker row: label, current value, tap to choose. */
@Composable
fun <T> PickerRow(label: String, selected: T, options: List<T>, title: @Composable (T) -> String, onSelect: (T) -> Unit, tag: String? = null) {
    var open by remember { mutableStateOf(false) }
    Box {
        ListRow({ open = true }, chevron = false, tag = tag) {
            Text(label, Modifier.weight(1f), fontSize = 17.sp)
            Text(title(selected), color = Theme.colors.muted, fontSize = 17.sp)
            Icon(Icons.Filled.UnfoldMore, null, tint = Theme.colors.muted, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(open, { open = false }, modifier = Modifier.align(Alignment.TopEnd)) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(title(option), fontSize = 17.sp) }, onClick = { open = false; onSelect(option) })
            }
        }
    }
}

@Composable
fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, hint: String? = null, tag: String? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 17.sp)
            if (hint != null) Text(hint, fontSize = 13.sp, color = Theme.colors.muted)
        }
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Theme.colors.success),
               modifier = if (tag != null) Modifier.testTag(tag) else Modifier)
    }
}

/** Date + time row using the phone's own pickers. */
@Composable
fun DateTimeRow(label: String, value: Instant, onChange: (Instant) -> Unit) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val local = LocalDateTime.ofInstant(value, zone)
    ListRow({
        DatePickerDialog(context, { _, y, m, d ->
            TimePickerDialog(context, { _, h, min ->
                onChange(LocalDateTime.of(y, m + 1, d, h, min).atZone(zone).toInstant())
            }, local.hour, local.minute, false).show()
        }, local.year, local.monthValue - 1, local.dayOfMonth).show()
    }, chevron = false) {
        Text(label, Modifier.weight(1f), fontSize = 17.sp)
        Text(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(local),
             color = Theme.colors.accent, fontSize = 16.sp)
    }
}

/** Full-height editor sheet with a Cancel/Title/Save header, like an iOS form sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorSheet(title: String, onDismiss: () -> Unit, canSave: Boolean, onSave: () -> Unit, saveLabel: String? = null,
                content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                     containerColor = Theme.colors.canvas, dragHandle = null) {
        Column(Modifier.fillMaxSize().imePadding().automationTags()) {
            SheetHeader(title, onDismiss, saveLabel ?: androidx.compose.ui.res.stringResource(com.derekflores.contractorofficepro.R.string.common_save),
                        canSave, onSave)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 40.dp),
                   verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(18.dp), content = content)
        }
    }
}
