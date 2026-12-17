package com.derekflores.contractorofficepro.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.derekflores.contractorofficepro.R
import com.derekflores.contractorofficepro.domain.LeftoverShare
import com.derekflores.contractorofficepro.domain.MaterialCategory
import com.derekflores.contractorofficepro.domain.StockMatcher
import com.derekflores.contractorofficepro.domain.Store
import com.derekflores.contractorofficepro.model.MaterialItem
import com.derekflores.contractorofficepro.model.StockItem
import java.math.BigDecimal

fun BigDecimal.plain(): String = stripTrailingZeros().toPlainString()

/** Bill of materials for one estimate: grouped by category, check off what's bought, shop each item, use leftovers. */
@Composable
fun MaterialsScreen(nav: NavController, estimateId: String) {
    val ws = LocalWorkspace.current
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val all by ws.repo.store.materials.rows.collectAsState()
    val stockRows by ws.repo.store.stock.rows.collectAsState()
    val items = all.values.filter { it.estimateId == estimateId && it.deletedAt == null }.sortedBy { it.position }
    val stock = stockRows.values.filter { it.deletedAt == null }
    val bought = items.count { it.purchased }
    var editing by remember { mutableStateOf<MaterialItem?>(null) }
    var adding by remember { mutableStateOf(false) }
    var savingLeftovers by remember { mutableStateOf(false) }
    val usedNote = stringResource(R.string.truck_used_from_truck)
    val groups = items.groupBy { it.category }.toList().sortedBy { MaterialCategory.order.indexOf(it.first).let { i -> if (i < 0) 99 else i } }

    fun share() {
        val text = items.joinToString("\n") { m ->
            val specs = m.specifications?.let { " (" + it.replace("\n", ", ") + ")" }.orEmpty()
            "${if (m.purchased) "☑︎" else "☐"} ${if (m.qty.signum() == 0) "?" else m.qty.plain()} ${m.unit} – ${m.nameEn}$specs"
        }
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }, null))
    }

    ScreenScaffold(stringResource(R.string.materials_title), { nav.popBackStack() },
                   actions = { CircleButton(Icons.Filled.Share, stringResource(R.string.materials_share), ::share) }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item {
                Grouped {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.materials_progress, bought, items.size), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        LinearProgressIndicator({ if (items.isEmpty()) 0f else bought / items.size.toFloat() }, Modifier.fillMaxWidth(),
                                                color = Theme.colors.success, trackColor = Theme.colors.border)
                        Text(stringResource(R.string.materials_disclaimer), fontSize = 12.sp, color = Theme.colors.muted)
                    }
                }
            }
            groups.forEach { (category, list) ->
                item(key = category) {
                    Grouped(stringResource(MaterialCategory.title(category))) {
                        list.forEachIndexed { i, m ->
                            if (i > 0) RowDivider()
                            MaterialRow(m, if (m.purchased) null else StockMatcher.match(m, stock),
                                onToggle = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); ws.repo.togglePurchased(m.id) },
                                onEdit = { editing = m },
                                onShop = { url -> context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) },
                                onUse = { s -> ws.repo.useFromTruck(s.id, m.id, usedNote) })
                        }
                    }
                }
            }
            item {
                Grouped { ListRow({ adding = true }, chevron = false) {
                    Icon(Icons.Filled.Add, null, tint = Theme.colors.accent); Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.materials_add), color = Theme.colors.accent, fontSize = 17.sp) } }
            }
            if (items.isNotEmpty()) item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BigButton(stringResource(R.string.leftovers_open), { savingLeftovers = true }, icon = Icons.Filled.Inventory2, tag = "leftovers-open")
                    Text(stringResource(R.string.leftovers_open_hint), fontSize = 13.sp, color = Theme.colors.muted, modifier = Modifier.padding(horizontal = 8.dp))
                }
            }
        }
    }
    if (editing != null || adding) MaterialEditorSheet(editing, estimateId) { editing = null; adding = false }
    if (savingLeftovers) LeftoversSheet(estimateId, items) { savingLeftovers = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MaterialRow(m: MaterialItem, onTruck: StockItem?, onToggle: () -> Unit, onEdit: () -> Unit, onShop: (String) -> Unit, onUse: (StockItem) -> Unit) {
    var shopping by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.Top) {
        IconButton(onToggle, Modifier.size(36.dp)) {
            Icon(if (m.purchased) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                 stringResource(if (m.purchased) R.string.materials_mark_not_bought else R.string.materials_mark_bought),
                 tint = if (m.purchased) Theme.colors.success else Theme.colors.muted)
        }
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Column(Modifier.fillMaxWidth().clickable(onClick = onEdit)) {
                Text(m.nameEn, fontSize = 17.sp, color = if (m.purchased) Theme.colors.muted else androidx.compose.ui.graphics.Color.Unspecified,
                     textDecoration = if (m.purchased) TextDecoration.LineThrough else null)
                Text("${if (m.qty.signum() == 0) "?" else m.qty.plain()} ${m.unit}", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = Theme.colors.muted)
                m.specifications?.let { Text(it.replace("\n", " · "), fontSize = 12.sp, color = Theme.colors.muted) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Tags wrap on their own line if needed; "Shop" keeps its size.
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (m.evidence == "inferred") Pill(stringResource(R.string.materials_inferred), Theme.colors.warning)
                    if (m.qty.signum() == 0) Pill(stringResource(R.string.estimate_badge_needs_quantity), Theme.colors.danger)
                }
                Box {
                    Row(Modifier.clip(CircleShape).clickable { shopping = true }.padding(6.dp).testTag("shop-${m.nameEn}"),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.ShoppingCart, null, tint = Theme.colors.accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.materials_shop), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Theme.colors.accent, softWrap = false)
                    }
                    DropdownMenu(shopping, { shopping = false }) {
                        Store.entries.forEach { store ->
                            store.url(m.searchQuery)?.let { url -> DropdownMenuItem(text = { Text(store.label) }, onClick = { shopping = false; onShop(url) }) }
                        }
                    }
                }
            }
            if (onTruck != null) Row(Modifier.fillMaxWidth().background(Theme.colors.success.copy(alpha = 0.1f), RoundedCornerShape(10.dp)).padding(8.dp),
                                     verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Inventory2, null, tint = Theme.colors.success, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.truck_you_have, "${onTruck.qty.plain()} ${onTruck.unit}"), fontSize = 13.sp,
                     fontWeight = FontWeight.SemiBold, color = Theme.colors.success, modifier = Modifier.weight(1f))
                Surface(onClick = { onUse(onTruck) }, shape = CircleShape, color = Theme.colors.success,
                        modifier = Modifier.testTag("use-from-truck-${m.nameEn}")) {
                    Text(stringResource(R.string.truck_use_it), Modifier.padding(horizontal = 12.dp, vertical = 6.dp), fontSize = 13.sp,
                         fontWeight = FontWeight.Bold, color = Theme.colors.onAccent)
                }
            }
            m.note?.let { Text(it, fontSize = 11.sp, color = Theme.colors.muted) }
        }
    }
}


@Composable
private fun MaterialEditorSheet(item: MaterialItem?, estimateId: String, onDismiss: () -> Unit) {
    val ws = LocalWorkspace.current
    var en by remember { mutableStateOf(item?.nameEn.orEmpty()) }
    var es by remember { mutableStateOf(item?.nameEs.orEmpty()) }
    var qty by remember { mutableStateOf(item?.qty?.takeIf { it.signum() != 0 }?.plain() ?: if (item == null) "1" else "") }
    var unit by remember { mutableStateOf(item?.unit ?: "each") }
    var specs by remember { mutableStateOf(item?.specifications.orEmpty()) }
    var search by remember { mutableStateOf(item?.searchQuery.orEmpty()) }
    val q = qty.trim().replace(",", ".").ifEmpty { "0" }.toBigDecimalOrNull()
    EditorSheet(stringResource(if (item == null) R.string.materials_add else R.string.materials_edit), onDismiss,
                canSave = en.isNotBlank() && q != null && q.signum() >= 0, onSave = {
        ws.repo.saveMaterial(item?.id, estimateId, en, es, q ?: BigDecimal.ZERO, unit, specs, search); onDismiss()
    }) {
        Grouped {
            FormField(en, { en = it }, stringResource(R.string.material_field_name), singleLine = false); RowDivider()
            FormField(es, { es = it }, stringResource(R.string.material_field_name_es), singleLine = false)
        }
        Grouped {
            LabeledField(stringResource(R.string.line_field_quantity), qty, { qty = it }, KeyboardType.Decimal); RowDivider()
            LabeledField(stringResource(R.string.line_field_unit), unit, { unit = it }); RowDivider()
            FormField(specs, { specs = it }, stringResource(R.string.material_field_specs), singleLine = false)
        }
        Grouped(footer = stringResource(R.string.material_field_search_hint)) {
            FormField(search, { search = it }, stringResource(R.string.material_field_search))
        }
        if (item != null) Grouped { ListRow({ ws.repo.deleteMaterial(item.id); onDismiss() }, chevron = false) {
            Text(stringResource(R.string.common_delete), color = Theme.colors.danger, fontSize = 17.sp) } }
    }
}

/** "Job done? What's left over?" One card per material with big buttons: None / A little / Half / Most / All of it. */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LeftoversSheet(estimateId: String, materials: List<MaterialItem>, onDismiss: () -> Unit) {
    val ws = LocalWorkspace.current
    val items = remember { materials.sortedWith(compareBy({ if (it.purchased) 0 else 1 }, { it.position })) }
    val shares = remember { mutableStateMapOf<String, LeftoverShare>() }
    fun amount(m: MaterialItem): BigDecimal {
        val share = shares[m.id] ?: LeftoverShare.NONE
        if (m.qty.signum() == 0) return if (share == LeftoverShare.NONE) BigDecimal.ZERO else BigDecimal.ONE
        return share.amount(m.qty, m.unit)
    }
    val amounts = items.associate { it.id to amount(it) }.filterValues { it.signum() > 0 }

    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Theme.colors.canvas, dragHandle = null,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Box(Modifier.fillMaxSize().automationTags()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { SheetHeader(stringResource(R.string.leftovers_title), onDismiss) }
                item { Text(stringResource(R.string.leftovers_hint), fontSize = 19.sp) }
                items.forEach { m ->
                    item(key = m.id) {
                        val left = amount(m)
                        Card(highlighted = left.signum() > 0) {
                            Row {
                                Text(m.nameEn, Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                if (m.qty.signum() > 0) Text("${m.qty.plain()} ${m.unit}", fontFamily = FontFamily.Monospace, color = Theme.colors.muted, fontSize = 14.sp)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                (if (m.qty.signum() == 0) listOf(LeftoverShare.NONE, LeftoverShare.ALL) else LeftoverShare.entries).forEach { share ->
                                    ChoicePill(stringResource(share.title), (shares[m.id] ?: LeftoverShare.NONE) == share,
                                               { shares[m.id] = share }, tag = "leftover-${m.nameEn}-${share.name.lowercase()}")
                                }
                            }
                            if (left.signum() > 0 && m.qty.signum() > 0) Text(stringResource(R.string.leftovers_about, "${left.plain()} ${m.unit}"),
                                fontWeight = FontWeight.SemiBold, color = Theme.colors.success)
                        }
                    }
                }
            }
            BigButton(pluralStringResource(R.plurals.leftovers_save, amounts.size, amounts.size), {
                ws.repo.saveLeftovers(amounts, items, estimateId); onDismiss()
            }, icon = Icons.Filled.Inventory2, enabled = amounts.isNotEmpty(), tag = "leftovers-save",
               modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp))
        }
    }
}
