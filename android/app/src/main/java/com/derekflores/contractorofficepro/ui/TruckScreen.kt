package com.derekflores.contractorofficepro.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stairs
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.derekflores.contractorofficepro.R
import com.derekflores.contractorofficepro.api.BackendError
import com.derekflores.contractorofficepro.domain.MaterialCategory
import com.derekflores.contractorofficepro.domain.ToolCategory
import com.derekflores.contractorofficepro.domain.ToolFinding
import com.derekflores.contractorofficepro.domain.ToolPick
import com.derekflores.contractorofficepro.media.PhotoStore
import com.derekflores.contractorofficepro.model.AppLanguage
import com.derekflores.contractorofficepro.model.StockItem
import com.derekflores.contractorofficepro.model.Tool
import kotlinx.coroutines.launch
import java.math.BigDecimal

/** "My truck": leftover materials and tools, one tab, two segments (same as the iPhone). */
@Composable
fun TruckScreen() {
    var section by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        LargeTitle(stringResource(R.string.truck_title))
        Segmented(listOf(stringResource(R.string.truck_leftovers), stringResource(R.string.truck_tools)), section, { section = it },
                  Modifier.padding(horizontal = 16.dp), tag = "truck-section")
        Spacer(Modifier.height(12.dp))
        if (section == 0) LeftoversList() else ToolsGrid()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LeftoversList() {
    val ws = LocalWorkspace.current
    val rows by ws.repo.store.stock.rows.collectAsState()
    val stock = rows.values.filter { it.deletedAt == null }.sortedBy { it.nameEn }
    var editing by remember { mutableStateOf<StockItem?>(null) }
    var adding by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = TabBarClearance),
               verticalArrangement = Arrangement.spacedBy(18.dp)) {
        if (stock.isEmpty()) item { EmptyState(Icons.Filled.Inventory2, stringResource(R.string.leftovers_empty_title), stringResource(R.string.leftovers_empty_hint)) }
        stock.groupBy { it.category }.toList().sortedBy { it.first }.forEach { (category, list) ->
            item(key = category) {
                Grouped(stringResource(MaterialCategory.title(category))) {
                    list.forEachIndexed { i, s ->
                        if (i > 0) RowDivider()
                        // Swipe left when it's used up (like the iPhone), or tap to edit.
                        val dismiss = rememberSwipeToDismissBoxState()
                        LaunchedEffect(dismiss.currentValue) {
                            if (dismiss.currentValue == SwipeToDismissBoxValue.EndToStart) ws.repo.deleteStock(s.id)
                        }
                        SwipeToDismissBox(dismiss, enableDismissFromStartToEnd = false, backgroundContent = {
                            Box(Modifier.fillMaxSize().background(Theme.colors.danger).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterEnd) {
                                Text(stringResource(R.string.leftovers_used_up), color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }) {
                            Box(Modifier.background(Theme.colors.surface)) {
                                ListRow({ editing = s }, chevron = false, tag = "stock-${s.nameEn}") {
                                    Column(Modifier.weight(1f)) {
                                        Text(s.nameEn, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                                        s.specifications?.let { Text(it.replace("\n", " · "), fontSize = 12.sp, color = Theme.colors.muted) }
                                    }
                                    Text("${s.qty.plain()} ${s.unit}", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Grouped(footer = stringResource(R.string.leftovers_footer)) { ListRow({ adding = true }, chevron = false) {
                Icon(Icons.Filled.Add, null, tint = Theme.colors.accent); Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.leftovers_add), color = Theme.colors.accent, fontSize = 17.sp) } }
        }
    }
    if (editing != null || adding) StockEditorSheet(editing) { editing = null; adding = false }
}

@Composable
private fun StockEditorSheet(item: StockItem?, onDismiss: () -> Unit) {
    val ws = LocalWorkspace.current
    var name by remember { mutableStateOf(item?.nameEn.orEmpty()) }
    var qty by remember { mutableStateOf(item?.qty?.plain() ?: "1") }
    var unit by remember { mutableStateOf(item?.unit ?: "each") }
    var note by remember { mutableStateOf(item?.note.orEmpty()) }
    val q = qty.trim().replace(",", ".").toBigDecimalOrNull()
    EditorSheet(stringResource(if (item == null) R.string.leftovers_add else R.string.leftovers_edit), onDismiss,
                canSave = name.isNotBlank() && q != null && q.signum() >= 0, onSave = {
        ws.repo.saveStock(item?.id, name, q ?: BigDecimal.ZERO, unit, note); onDismiss()
    }) {
        Grouped { FormField(name, { name = it }, stringResource(R.string.material_field_name), singleLine = false) }
        Grouped {
            LabeledField(stringResource(R.string.line_field_quantity), qty, { qty = it }, KeyboardType.Decimal, tag = "stock-qty"); RowDivider()
            LabeledField(stringResource(R.string.line_field_unit), unit, { unit = it }); RowDivider()
            FormField(note, { note = it }, stringResource(R.string.tool_field_notes), singleLine = false)
        }
        if (item != null) Grouped { ListRow({ ws.repo.deleteStock(item.id); onDismiss() }, chevron = false) {
            Text(stringResource(R.string.leftovers_used_up), color = Theme.colors.danger, fontSize = 17.sp) } }
    }
}

fun toolIcon(category: String): ImageVector = when (category) {
    "power_tool" -> Icons.Filled.ElectricBolt
    "hand_tool" -> Icons.Filled.Build
    "cutting" -> Icons.Filled.ContentCut
    "measuring" -> Icons.Filled.Straighten
    "tester" -> Icons.Filled.Speed
    "ladder" -> Icons.Filled.Stairs
    "plumbing_tool" -> Icons.Filled.WaterDrop
    "safety" -> Icons.Filled.HealthAndSafety
    "storage" -> Icons.Filled.Inventory2
    else -> Icons.Filled.Construction
}

@Composable
private fun ToolsGrid() {
    val ws = LocalWorkspace.current
    val rows by ws.repo.store.tools.rows.collectAsState()
    val tools = rows.values.filter { it.deletedAt == null }.sortedBy { it.nameEn }
    var search by rememberSaveable { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Tool?>(null) }
    var addingByHand by remember { mutableStateOf(false) }
    val q = search.trim().lowercase()
    val shown = if (q.isEmpty()) tools else tools.filter { t ->
        listOf(t.nameEn, t.nameEs, t.brand.orEmpty(), t.holder.orEmpty(), t.serialNumber.orEmpty()).any { it.lowercase().contains(q) }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = TabBarClearance),
               verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Surface(onClick = { adding = true }, shape = RoundedCornerShape(26.dp), color = Theme.colors.accent, shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 84.dp).testTag("tools-add-photos")) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CameraAlt, null, tint = Theme.colors.onAccent, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(stringResource(R.string.tools_add_from_photos), color = Theme.colors.onAccent, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.tools_add_from_photos_hint), color = Theme.colors.onAccent.copy(alpha = 0.85f), fontSize = 15.sp)
                    }
                }
            }
        }
        if (tools.isEmpty()) item { Text(stringResource(R.string.tools_empty_hint), color = Theme.colors.muted, fontSize = 16.sp) }
        else {
            item { SearchFieldInline(search, { search = it }, stringResource(R.string.tools_search)) }
            item { Text(pluralStringResource(R.plurals.tools_count, tools.size, tools.size), fontWeight = FontWeight.SemiBold, color = Theme.colors.muted) }
            shown.chunked(2).forEach { pair ->
                item(key = pair.first().id) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { t -> ToolCard(t, Modifier.weight(1f)) { editing = t } }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            TextButton({ addingByHand = true }, Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.tools_add_by_hand), fontSize = 17.sp)
            }
        }
    }
    if (adding) AddToolsSheet { adding = false }
    if (editing != null || addingByHand) ToolEditorSheet(editing) { editing = null; addingByHand = false }
}

@Composable
private fun SearchFieldInline(value: String, onChange: (String) -> Unit, placeholder: String) {
    Surface(shape = RoundedCornerShape(12.dp), color = Theme.colors.border.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Search, null, tint = Theme.colors.muted, modifier = Modifier.size(20.dp))
            FormField(value, onChange, placeholder)
        }
    }
}

@Composable
private fun ToolCard(tool: Tool, modifier: Modifier, onClick: () -> Unit) {
    val ws = LocalWorkspace.current
    Card(modifier.testTag("tool-${tool.nameEn}"), onClick = onClick) {
        Box(Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(12.dp)).background(Theme.colors.accentSoft), contentAlignment = Alignment.Center) {
            val photo = tool.photoFileName?.let { ws.repo.photos.thumbnail(it, 400) }
            if (photo != null) Image(photo.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Icon(toolIcon(tool.category), null, tint = Theme.colors.accent, modifier = Modifier.size(36.dp))
        }
        Text(tool.nameEn, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
        tool.brand?.let { Text(it, fontSize = 12.sp, color = Theme.colors.muted) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (tool.holder == null) Icons.Filled.Inventory2 else Icons.Filled.Person, null,
                 tint = if (tool.holder == null) Theme.colors.muted else Theme.colors.warning, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(tool.holder ?: stringResource(R.string.tools_in_truck), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                 color = if (tool.holder == null) Theme.colors.muted else Theme.colors.warning, maxLines = 1)
        }
    }
}

private class PendingToolPhoto(val bytes: ByteArray) {
    val id = java.util.UUID.randomUUID().toString()
    val thumb = PhotoStore.decode(bytes, 240)
}

/** Bulk inventory: up to 20 photos → the AI lists the tools → uncheck mistakes → add them all. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddToolsSheet(onDismiss: () -> Unit) {
    val ws = LocalWorkspace.current
    val scope = rememberCoroutineScope()
    var photos by remember { mutableStateOf(listOf<PendingToolPhoto>()) }
    val picks = remember { mutableStateListOf<ToolPick>() }
    var reviewing by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    var finding by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var failure by remember { mutableStateOf<Int?>(null) }
    val count = picks.filter { it.id in selected }.sumOf { it.quantity.coerceAtLeast(1) }

    ModalBottomSheet(onDismissRequest = { if (!finding) onDismiss() }, containerColor = Theme.colors.canvas, dragHandle = null,
                     sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Box(Modifier.fillMaxSize().automationTags()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { SheetHeader(stringResource(R.string.tools_add_from_photos), { if (!finding) onDismiss() }) }
                if (!reviewing) {
                    item { Text(stringResource(R.string.tools_photos_hint), fontSize = 19.sp) }
                    if (photos.isNotEmpty()) item {
                        PhotoStrip(photos.mapNotNull { p -> p.thumb?.let { Thumb(p.id, it) } }) { id -> photos = photos.filterNot { it.id == id } }
                        Text(stringResource(R.string.tools_photo_count, photos.size, 20), color = Theme.colors.muted, modifier = Modifier.padding(top = 6.dp))
                    }
                    item { PhotoButtons(remaining = 20 - photos.size) { added -> photos = (photos + added.map(::PendingToolPhoto)).take(20) } }
                    failure?.let { item { Text(stringResource(it), color = Theme.colors.danger) } }
                    if (ws.estimates == null) item { Text(stringResource(R.string.ai_error_not_configured), color = Theme.colors.warning) }
                } else {
                    item { Text(pluralStringResource(R.plurals.tools_found_header, picks.size, picks.size).uppercase(), color = Theme.colors.muted, fontSize = 13.sp) }
                    item {
                        Grouped(footer = stringResource(R.string.tools_review_hint)) {
                            picks.forEachIndexed { i, pick ->
                                if (i > 0) RowDivider()
                                val on = pick.id in selected
                                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(if (on) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null,
                                         tint = if (on) Theme.colors.accent else Theme.colors.muted,
                                         modifier = Modifier.size(30.dp).clip(CircleShape)
                                             .clickable { if (on) selected.remove(pick.id) else selected.add(pick.id) }
                                             .testTag("tool-pick-${pick.nameEn}"))
                                    Spacer(Modifier.width(10.dp))
                                    photos.getOrNull(pick.photoIndex)?.thumb?.let {
                                        Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)))
                                        Spacer(Modifier.width(10.dp))
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Box(Modifier.padding(start = 0.dp)) {
                                            androidx.compose.foundation.text.BasicTextField(pick.nameEn, { v -> picks[i] = pick.copy(nameEn = v) },
                                                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Inter, fontSize = 17.sp, fontWeight = FontWeight.Medium,
                                                    color = androidx.compose.material3.LocalContentColor.current), singleLine = true)
                                        }
                                        Text(listOfNotNull(if (pick.quantity > 1) "×${pick.quantity}" else null, pick.brand, stringResource(ToolCategory.title(pick.category)))
                                            .joinToString(" · "), fontSize = 12.sp, color = Theme.colors.muted)
                                        if (pick.note.isNotBlank()) Text(pick.note, fontSize = 11.sp, color = Theme.colors.warning)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val mod = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp)
            if (!reviewing) BigButton(
                if (finding) stringResource(R.string.tools_finding, progress, photos.size) else stringResource(R.string.tools_find),
                {
                    val service = ws.estimates ?: return@BigButton
                    finding = true; failure = null; progress = 0
                    scope.launch {
                        try {
                            val found = ToolFinding.find(photos.map { it.bytes }, AppLanguage.of(ws.repo.organization?.defaultLanguage), service) { progress = it }
                            picks.clear(); picks.addAll(found); selected.clear(); selected.addAll(found.map { it.id }); reviewing = true
                        } catch (e: BackendError) { failure = e.messageRes } catch (e: Exception) { failure = R.string.ai_error_generic }
                        finding = false
                    }
                }, icon = Icons.Filled.AutoAwesome, enabled = photos.isNotEmpty() && !finding && ws.estimates != null, tag = "tools-find", modifier = mod)
            else BigButton(pluralStringResource(R.plurals.tools_add_count, count, count), {
                ws.repo.addTools(picks.filter { it.id in selected && it.nameEn.isNotBlank() }, photos.map { it.bytes }); onDismiss()
            }, enabled = count > 0, tag = "tools-add-selected", modifier = mod)
            if (finding) AiGlow()
        }
    }
}

/** Edit a tool and, mostly, say who has it with one tap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolEditorSheet(tool: Tool?, onDismiss: () -> Unit) {
    val ws = LocalWorkspace.current
    val start = remember { tool ?: Tool(orgId = ws.repo.orgId, nameEn = "") }
    var name by remember { mutableStateOf(start.nameEn) }
    var nameEs by remember { mutableStateOf(start.nameEs) }
    var category by remember { mutableStateOf(start.category) }
    var brand by remember { mutableStateOf(start.brand.orEmpty()) }
    var model by remember { mutableStateOf(start.model.orEmpty()) }
    var serial by remember { mutableStateOf(start.serialNumber.orEmpty()) }
    var holder by remember { mutableStateOf(start.holder.orEmpty()) }
    var notes by remember { mutableStateOf(start.notes.orEmpty()) }
    var typingHolder by remember { mutableStateOf(false) }
    var newPhoto by remember { mutableStateOf<ByteArray?>(null) }
    var confirmingDelete by remember { mutableStateOf(false) }
    val holders = remember { ws.repo.toolHolders().let { if (holder.isNotBlank() && holder !in it) listOf(holder) + it else it } }
    val photo = newPhoto?.let { PhotoStore.decode(it, 800) } ?: start.photoFileName?.let { ws.repo.photos.thumbnail(it, 800) }

    EditorSheet(stringResource(if (tool == null) R.string.tools_add_by_hand else R.string.tools_edit), onDismiss, canSave = name.isNotBlank(), onSave = {
        ws.repo.saveTool(start.copy(nameEn = name, nameEs = nameEs, category = category, brand = brand, model = model, serialNumber = serial,
                                    holder = holder, notes = notes), newPhoto)
        onDismiss()
    }) {
        Grouped {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                photo?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(12.dp))) }
                PhotoButtons(remaining = 1) { newPhoto = it.firstOrNull() }
            }
        }
        Grouped(stringResource(R.string.tools_who_has_it)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoicePill(stringResource(R.string.tools_in_truck), holder.isBlank() && !typingHolder, { holder = ""; typingHolder = false })
                    holders.forEach { h -> ChoicePill(h, holder == h && !typingHolder, { holder = h; typingHolder = false }) }
                    ChoicePill(stringResource(R.string.tools_someone_else), typingHolder, { typingHolder = true; holder = "" }, tag = "tools-someone-else")
                }
                if (typingHolder) Surface(shape = RoundedCornerShape(12.dp), color = Theme.colors.canvas) {
                    FormField(holder, { holder = it }, stringResource(R.string.tools_holder_placeholder), tag = "tool-holder")
                }
            }
        }
        Grouped {
            FormField(name, { name = it }, stringResource(R.string.tool_field_name), tag = "tool-name"); RowDivider()
            FormField(nameEs, { nameEs = it }, stringResource(R.string.tool_field_name_es)); RowDivider()
            PickerRow(stringResource(R.string.tool_field_category), category, ToolCategory.all, { stringResource(ToolCategory.title(it)) }, { category = it })
        }
        Grouped(footer = stringResource(R.string.tool_field_serial_hint)) {
            FormField(brand, { brand = it }, stringResource(R.string.tool_field_brand)); RowDivider()
            FormField(model, { model = it }, stringResource(R.string.tool_field_model)); RowDivider()
            FormField(serial, { serial = it.uppercase() }, stringResource(R.string.tool_field_serial)); RowDivider()
            FormField(notes, { notes = it }, stringResource(R.string.tool_field_notes), singleLine = false)
        }
        if (tool != null) Grouped { ListRow({ confirmingDelete = true }, chevron = false) {
            Text(stringResource(R.string.tools_delete), color = Theme.colors.danger, fontSize = 17.sp) } }
    }
    if (confirmingDelete && tool != null) AlertDialog(onDismissRequest = { confirmingDelete = false },
        title = { Text(stringResource(R.string.tools_delete_confirm)) },
        confirmButton = { TextButton({ ws.repo.deleteTool(tool.id); confirmingDelete = false; onDismiss() }) {
            Text(stringResource(R.string.common_delete), color = Theme.colors.danger) } },
        dismissButton = { TextButton({ confirmingDelete = false }) { Text(stringResource(R.string.common_cancel)) } })
}
