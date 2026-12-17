package com.derekflores.contractorofficepro.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Inventory2
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.derekflores.contractorofficepro.R
import com.derekflores.contractorofficepro.data.LineDraft
import com.derekflores.contractorofficepro.domain.Calculator
import com.derekflores.contractorofficepro.domain.OpenQuestion
import com.derekflores.contractorofficepro.domain.Readiness
import com.derekflores.contractorofficepro.model.AppLanguage
import com.derekflores.contractorofficepro.model.LineItem
import com.derekflores.contractorofficepro.pdf.EstimatePdf
import java.math.BigDecimal
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EstimateScreen(nav: NavController, estimateId: String) {
    val ws = LocalWorkspace.current
    val store = ws.repo.store
    val estimates by store.estimates.rows.collectAsState()
    val allLines by store.lineItems.rows.collectAsState()
    val estimate = estimates[estimateId]?.takeIf { it.deletedAt == null } ?: run {
        ScreenScaffold(stringResource(R.string.estimate_title), { nav.popBackStack() }) {
            Text(stringResource(R.string.estimate_not_found), Modifier.padding(24.dp))
        }
        return
    }
    val lines = allLines.values.filter { it.estimateId == estimateId && it.deletedAt == null }.sortedBy { it.position }
    val questions = OpenQuestion.decode(estimate.openQuestions)
    var editing by remember { mutableStateOf<LineItem?>(null) }
    var addingLine by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var confirmingDelete by remember { mutableStateOf(false) }
    val materialRows by store.materials.rows.collectAsState()
    val materials = materialRows.values.filter { it.estimateId == estimateId && it.deletedAt == null }
    var buildingMaterials by remember { mutableStateOf(false) }
    var materialsFailure by remember { mutableStateOf<Int?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val needsAttention = lines.any { it.preliminary || it.needsPrice || it.needsQuantity }

    ScreenScaffold(
        title = stringResource(R.string.estimate_title), onBack = { nav.popBackStack() },
        bottomBar = {
            BigButton(stringResource(if (estimate.status == "sent") R.string.send_again else R.string.send_to_customer), { sending = true },
                      icon = Icons.AutoMirrored.Filled.Send, tag = "send-to-customer",
                      modifier = Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp))
        },
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Card {
                    if (estimate.status == "sent" && estimate.sentAt != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Verified, null, tint = Theme.colors.success)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.send_sent_on, DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                                .withZone(ZoneId.systemDefault()).format(estimate.sentAt)), fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Text(stringResource(R.string.estimate_total).uppercase(), color = Theme.colors.muted, fontSize = 13.sp)
                    MoneyText(estimate.total, size = 38, weight = FontWeight.SemiBold, tag = "estimate-total")
                    HorizontalDivider(color = Theme.colors.border)
                    TotalRow(stringResource(R.string.estimate_subtotal), estimate.subtotal)
                    if (estimate.tax.signum() > 0) TotalRow(stringResource(R.string.estimate_tax), estimate.tax)
                    if (needsAttention) Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, null, tint = Theme.colors.warning, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.estimate_preliminary_banner), color = Theme.colors.warning, fontSize = 13.sp)
                    }
                }
            }
            if (questions.isNotEmpty()) item {
                SectionHeader(stringResource(R.string.estimate_questions_header))
                Card {
                    questions.forEach { Text("•  ${it.question}", color = Theme.colors.muted) }
                    BigButton(stringResource(R.string.answers_open), { nav.navigate(QuestionsRoute(estimateId)) },
                              icon = Icons.Filled.TouchApp, tag = "answer-questions")
                    PrivateHint()
                }
            }
            item {
                Grouped(stringResource(R.string.estimate_lines_header)) {
                    lines.forEach { line -> LineRow(line) { editing = line }; RowDivider() }
                    ListRow({ addingLine = true }, chevron = false) {
                        Icon(Icons.Filled.Add, null, tint = Theme.colors.accent); Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.estimate_add_line), color = Theme.colors.accent, fontSize = 17.sp)
                    }
                }
            }
            item {
                Grouped(stringResource(R.string.materials_header), stringResource(R.string.materials_footer)) {
                    if (materials.isNotEmpty()) {
                        ListRow({ nav.navigate(MaterialsRoute(estimateId)) }) {
                            Icon(Icons.Filled.Inventory2, null, tint = Theme.colors.accent, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.materials_title), fontSize = 17.sp, modifier = Modifier.weight(1f))
                            Text(stringResource(R.string.materials_progress, materials.count { it.purchased }, materials.size), fontSize = 13.sp, color = Theme.colors.muted)
                        }
                        RowDivider()
                    }
                    ListRow({
                        val service = ws.estimates ?: return@ListRow
                        buildingMaterials = true; materialsFailure = null
                        scope.launch {
                            try {
                                val list = com.derekflores.contractorofficepro.domain.MaterialsDrafting.draft(estimate, lines, service)
                                ws.repo.replaceMaterials(estimateId, list)
                                nav.navigate(MaterialsRoute(estimateId))
                            } catch (e: com.derekflores.contractorofficepro.api.BackendError) { materialsFailure = e.messageRes
                            } catch (e: Exception) { materialsFailure = R.string.ai_error_generic }
                            buildingMaterials = false
                        }
                    }, chevron = false, tag = "build-materials") {
                        Icon(Icons.Filled.AutoAwesome, null, tint = Theme.colors.accent, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
                        Text(stringResource(when { buildingMaterials -> R.string.materials_building; materials.isEmpty() -> R.string.materials_build
                                                   else -> R.string.materials_rebuild }), color = Theme.colors.accent, fontSize = 17.sp)
                    }
                    materialsFailure?.let { Text(stringResource(it), color = Theme.colors.danger, modifier = Modifier.padding(16.dp)) }
                }
            }
            estimate.exclusions?.takeIf { it.isNotBlank() }?.let { exclusions ->
                item {
                    SectionHeader(stringResource(R.string.estimate_exclusions_header))
                    Card { exclusions.lines().filter { it.isNotBlank() }.forEach { Text("•  $it") } }
                }
            }
            estimate.internalNotes?.let { notes ->
                item {
                    SectionHeader(stringResource(R.string.estimate_notes_header))
                    Card { Text(notes, color = Theme.colors.muted); PrivateHint() }
                }
            }
            item {
                Grouped { ListRow({ confirmingDelete = true }, chevron = false) {
                    Text(stringResource(R.string.estimate_delete), color = Theme.colors.danger, fontSize = 17.sp) } }
            }
        }
    }

    if (editing != null || addingLine) {
        LineEditorSheet(editing, onDismiss = { editing = null; addingLine = false },
            onSave = { draft, remember -> ws.repo.saveLine(draft, editing?.id, estimateId, remember); editing = null; addingLine = false },
            onConfirm = { line -> ws.repo.confirmPrice(line.id); editing = null },
            onDelete = { line -> ws.repo.deleteLine(line.id); editing = null })
    }
    if (sending) SendSheet(estimateId, lines) { sending = false }
    if (buildingMaterials) AiGlow()
    if (confirmingDelete) AlertDialog(
        onDismissRequest = { confirmingDelete = false },
        title = { Text(stringResource(R.string.estimate_delete_confirm)) },
        confirmButton = { TextButton({ ws.repo.deleteEstimate(estimateId); confirmingDelete = false; nav.popBackStack() }) {
            Text(stringResource(R.string.common_delete), color = Theme.colors.danger) } },
        dismissButton = { TextButton({ confirmingDelete = false }) { Text(stringResource(R.string.common_cancel)) } },
    )
}

@Composable
private fun TotalRow(label: String, amount: BigDecimal) {
    Row { Text(label, color = Theme.colors.muted, modifier = Modifier.weight(1f)); MoneyText(amount, size = 15) }
}

@Composable
private fun PrivateHint() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Lock, null, tint = Theme.colors.muted, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(stringResource(R.string.estimate_private_hint), color = Theme.colors.muted, fontSize = 12.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LineRow(line: LineItem, onClick: () -> Unit) {
    // Show the line in the phone's language (Spanish-speaking contractors read the Spanish description).
    val phoneLanguage = if (androidx.compose.ui.text.intl.Locale.current.language == "es") AppLanguage.ES else AppLanguage.EN
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp).testTag("line-${line.descriptionEn}"),
           verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(line.description(phoneLanguage), fontSize = 17.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${line.qty.stripTrailingZeros().toPlainString()} ${com.derekflores.contractorofficepro.domain.unitLabel(line.unit, phoneLanguage)} × ${money(line.unitPrice)}",
                 fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = Theme.colors.muted, modifier = Modifier.weight(1f))
            MoneyText(line.lineTotal, size = 16, weight = FontWeight.SemiBold)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { PriceBadge(line) }
    }
}

@Composable
fun PriceBadge(line: LineItem) {
    val c = Theme.colors
    when {
        line.needsQuantity -> Pill(stringResource(R.string.estimate_badge_needs_quantity), c.danger)
        line.priceSource == "contractor" -> Pill(stringResource(R.string.estimate_badge_your_price), c.success)
        line.priceSource == "reference" -> Pill(stringResource(if (line.preliminary) R.string.estimate_badge_reference_preliminary
                                                               else R.string.estimate_badge_reference), c.warning)
        line.isAiBallpark -> Pill(stringResource(R.string.estimate_badge_ai_ballpark), c.violet, Icons.Filled.AutoAwesome)
        line.needsPrice -> Pill(stringResource(R.string.estimate_badge_needs_price), c.danger)
        else -> Pill(stringResource(R.string.estimate_badge_edited), c.info)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LineEditorSheet(line: LineItem?, onDismiss: () -> Unit, onSave: (LineDraft, Boolean) -> Unit,
                            onConfirm: (LineItem) -> Unit, onDelete: (LineItem) -> Unit) {
    val start = remember(line?.id) { line?.let(LineDraft::of) ?: LineDraft() }
    var en by remember(line?.id) { mutableStateOf(start.descriptionEn) }
    var es by remember(line?.id) { mutableStateOf(start.descriptionEs) }
    var qty by remember(line?.id) { mutableStateOf(start.qty.takeIf { it.signum() != 0 }?.stripTrailingZeros()?.toPlainString().orEmpty()) }
    var unit by remember(line?.id) { mutableStateOf(start.unit) }
    var price by remember(line?.id) { mutableStateOf(start.unitPrice.takeIf { it.signum() != 0 }?.stripTrailingZeros()?.toPlainString().orEmpty()) }
    fun dec(text: String) = text.trim().replace(",", ".").ifEmpty { "0" }.toBigDecimalOrNull()
    val draft = LineDraft(en, es, dec(qty) ?: BigDecimal.ZERO, unit, dec(price) ?: BigDecimal.ZERO)
    val valid = draft.isValid && dec(qty) != null && dec(price) != null
    val priceUnchanged = line != null && line.unitPrice.compareTo(draft.unitPrice) == 0

    var remember by remember(line?.id) { mutableStateOf(false) }
    val canRemember = line?.taskCode != null && draft.unitPrice.signum() > 0
    androidx.compose.runtime.LaunchedEffect(price) { if (line != null && !priceUnchanged && canRemember) remember = true }

    EditorSheet(stringResource(if (line == null) R.string.estimate_add_line else R.string.line_edit_title), onDismiss,
                canSave = valid, onSave = { onSave(draft, remember && canRemember) }) {
        Grouped {
            FormField(en, { en = it }, stringResource(R.string.line_field_description_en), singleLine = false); RowDivider()
            FormField(es, { es = it }, stringResource(R.string.line_field_description_es), singleLine = false)
        }
        Grouped(footer = line?.priceNote) {
            LabeledField(stringResource(R.string.line_field_quantity), qty, { qty = it }, KeyboardType.Decimal); RowDivider()
            LabeledField(stringResource(R.string.line_field_unit), unit, { unit = it }); RowDivider()
            LabeledField(stringResource(R.string.line_field_unit_price), price, { price = it }, KeyboardType.Decimal, prefix = "$", tag = "line-unit-price"); RowDivider()
            ListRow(chevron = false) {
                Text(stringResource(R.string.estimate_total), Modifier.weight(1f), fontSize = 17.sp)
                MoneyText(Calculator.lineTotal(draft.qty, draft.unitPrice), weight = FontWeight.Bold)
            }
        }
        if (line != null && line.isAiBallpark && priceUnchanged) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.AutoAwesome, null, tint = Theme.colors.violet, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.line_ai_ballpark_title).uppercase(), color = Theme.colors.violet, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                BigButton(stringResource(R.string.line_confirm_price), { onConfirm(line) }, icon = Icons.Filled.CheckCircle, tag = "line-confirm-price")
                Text(stringResource(R.string.line_ai_ballpark_hint), color = Theme.colors.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 8.dp))
            }
        }
        if (canRemember) Grouped(footer = stringResource(R.string.line_remember_price_hint)) {
            ToggleRow(stringResource(R.string.line_remember_price), remember, { remember = it })
        }
        if (line != null) Grouped { ListRow({ onDelete(line) }, chevron = false) {
            Text(stringResource(R.string.common_delete), color = Theme.colors.danger, fontSize = 17.sp) } }
    }
}

/** English PDF / Spanish PDF → share (text, email, WhatsApp) → "Did you send it?" → marked Sent. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SendSheet(estimateId: String, lines: List<LineItem>, onDismiss: () -> Unit) {
    val ws = LocalWorkspace.current
    val context = LocalContext.current
    var sharedLanguage by remember { mutableStateOf<AppLanguage?>(null) }
    var askSent by remember { mutableStateOf(false) }
    val share = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { askSent = true }

    val store = ws.repo.store
    val job = store.estimates[estimateId]?.let { store.jobs[it.jobId] }
    val client = store.clients[job?.clientId]
    // Customer communications go out in the customer's language (their preference, else the business default).
    val customerLanguage = ws.repo.customerLanguage(job)
    val otherLanguage = if (customerLanguage == AppLanguage.ES) AppLanguage.EN else AppLanguage.ES

    fun send(language: AppLanguage) {
        val estimate = store.estimates[estimateId] ?: return
        val input = EstimatePdf.input(estimate, lines, ws.repo.organization, client, job, language)
        val (subject, body) = EstimatePdf.message(context, language, input.businessName, client?.name)
        sharedLanguage = language
        share.launch(EstimatePdf.shareIntent(context, EstimatePdf.render(context, input, language), language, input.number, subject, body))
    }

    @Composable
    fun languageName(l: AppLanguage) = stringResource(if (l == AppLanguage.ES) R.string.language_es else R.string.language_en)

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Theme.colors.canvas) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp).automationTags(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when (val readiness = Readiness.check(lines)) {
                Readiness.Ready -> {
                    Text(stringResource(R.string.send_title), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.send_subtitle), color = Theme.colors.muted)
                    val guesses = Readiness.unconfirmedAiPrices(lines)
                    if (guesses > 0) Row(Modifier.fillMaxWidth().background(Theme.colors.violet.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                        .padding(12.dp).testTag("send-ai-warning"), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.AutoAwesome, null, tint = Theme.colors.violet)
                        Spacer(Modifier.width(8.dp))
                        Text(pluralStringResource(R.plurals.send_ai_prices, guesses, guesses), color = Theme.colors.violet, fontWeight = FontWeight.Medium)
                    }
                    if (client != null) Text(stringResource(R.string.send_recommended, client.name, languageName(customerLanguage)),
                                             fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    BigButton(stringResource(R.string.send_in_language, languageName(customerLanguage)), { send(customerLanguage) },
                              icon = Icons.Filled.Description, minHeight = 64.dp, tag = "send-${customerLanguage.code}")
                    TextButton({ send(otherLanguage) }, Modifier.fillMaxWidth().testTag("send-${otherLanguage.code}")) {
                        Text(stringResource(R.string.send_other_language, languageName(otherLanguage)), fontSize = 16.sp, color = Theme.colors.accent)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Lock, null, tint = Theme.colors.muted, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.send_privacy), color = Theme.colors.muted, fontSize = 13.sp)
                    }
                }
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, null, tint = Theme.colors.warning)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.send_blocked_title), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Theme.colors.warning)
                    }
                    Text(when (readiness) {
                        Readiness.Empty -> stringResource(R.string.send_blocked_empty)
                        is Readiness.Missing -> if (readiness.prices > 0) pluralStringResource(R.plurals.send_blocked_prices, readiness.prices, readiness.prices)
                                                else pluralStringResource(R.plurals.send_blocked_quantities, readiness.quantities, readiness.quantities)
                        else -> ""
                    }, fontSize = 18.sp)
                    BigButton(stringResource(R.string.send_fix_now), onDismiss)
                }
            }
        }
    }
    if (askSent) AlertDialog(
        onDismissRequest = { askSent = false },
        title = { Text(stringResource(R.string.send_did_you_send)) },
        confirmButton = { TextButton({
            sharedLanguage?.let { ws.repo.markSent(estimateId, it) }
            askSent = false; onDismiss()
        }) { Text(stringResource(R.string.send_mark_sent)) } },
        dismissButton = { TextButton({ askSent = false }) { Text(stringResource(R.string.send_not_yet)) } },
    )
}
