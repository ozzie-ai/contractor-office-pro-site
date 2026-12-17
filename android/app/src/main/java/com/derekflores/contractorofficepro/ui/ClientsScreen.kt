package com.derekflores.contractorofficepro.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.derekflores.contractorofficepro.R
import com.derekflores.contractorofficepro.domain.ContactLinks
import com.derekflores.contractorofficepro.model.Client

@Composable
fun ClientsScreen(nav: NavController) {
    val ws = LocalWorkspace.current
    val clients by ws.repo.store.clients.rows.collectAsState()
    var search by rememberSaveable { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    val list = clients.values.filter { it.deletedAt == null && (search.isBlank() || it.name.contains(search.trim(), ignoreCase = true)) }
        .sortedBy { it.name.lowercase() }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = TabBarClearance), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            LargeTitle(stringResource(R.string.clients_title)) {
                CircleButton(Icons.Filled.Add, stringResource(R.string.clients_new), { adding = true }, tag = "clients-new")
            }
        }
        item { SearchField(search, { search = it }, stringResource(R.string.clients_search)) }
        if (list.isEmpty()) item {
            if (search.isBlank()) EmptyState(Icons.Filled.Groups, stringResource(R.string.clients_empty_title), stringResource(R.string.clients_empty_message)) {
                BigButton(stringResource(R.string.clients_new), { adding = true })
            } else EmptyState(Icons.Filled.Search, "“${search.trim()}”")
        } else item {
            Grouped(modifier = Modifier.padding(horizontal = 16.dp)) {
                list.forEachIndexed { i, c ->
                    if (i > 0) RowDivider()
                    ListRow({ nav.navigate(ClientRoute(c.id)) }, tag = "client-${c.name}") {
                        Column(Modifier.weight(1f)) {
                            Text(c.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            c.phone?.let { Text(it, fontSize = 15.sp, fontFamily = FontFamily.Monospace, color = Theme.colors.muted) }
                        }
                        if (c.preferredLanguage == "es") LanguageBadge()
                    }
                }
            }
        }
    }
    if (adding) ClientEditorSheet(null, onDismiss = { adding = false }) { nav.navigate(ClientRoute(it)) }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String) {
    Surface(shape = RoundedCornerShape(12.dp), color = Theme.colors.border.copy(alpha = 0.55f),
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Search, null, tint = Theme.colors.muted, modifier = Modifier.size(20.dp))
            FormField(value, onChange, placeholder, tag = "search")
        }
    }
}

@Composable
fun ClientScreen(nav: NavController, clientId: String) {
    val ws = LocalWorkspace.current
    val context = LocalContext.current
    val clients by ws.repo.store.clients.rows.collectAsState()
    val jobs by ws.repo.store.jobs.rows.collectAsState()
    var editing by remember { mutableStateOf(false) }
    var newJob by remember { mutableStateOf(false) }
    var confirmingDelete by remember { mutableStateOf(false) }
    val client = clients[clientId]?.takeIf { it.deletedAt == null } ?: return
    val theirJobs = jobs.values.filter { it.clientId == clientId && it.deletedAt == null }.sortedByDescending { it.updatedAt }
    fun open(uri: String?) { uri?.let { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) } }

    ScreenScaffold(client.name, { nav.popBackStack() }, actions = { PillButton(stringResource(R.string.common_edit), { editing = true }) }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ContactAction(stringResource(R.string.client_action_call), Icons.Filled.Call, ContactLinks.phone(client.phone), Modifier.weight(1f), ::open)
                    ContactAction(stringResource(R.string.client_action_text), Icons.Filled.Sms, ContactLinks.sms(client.phone), Modifier.weight(1f), ::open)
                    ContactAction(stringResource(R.string.client_action_email), Icons.Filled.Email, ContactLinks.email(client.email), Modifier.weight(1f), ::open)
                }
            }
            item {
                Grouped(stringResource(R.string.client_section_contact)) {
                    LabeledRow(stringResource(R.string.client_field_phone), client.phone); RowDivider()
                    LabeledRow(stringResource(R.string.client_field_email), client.email); RowDivider()
                    LabeledRow(stringResource(R.string.client_field_address), client.address)
                }
            }
            item {
                Grouped(stringResource(R.string.client_section_details)) {
                    LabeledRow(stringResource(R.string.client_field_language), stringResource(if (client.preferredLanguage == "es") R.string.language_es else R.string.language_en))
                    RowDivider()
                    LabeledRow(stringResource(R.string.client_field_sms_consent), stringResource(smsTitle(client.smsConsent)))
                    if (client.isSenior65Plus) { RowDivider(); LabeledRow(stringResource(R.string.client_field_senior), "✓") }
                    client.notes?.let { RowDivider(); Text(it, Modifier.padding(16.dp), fontSize = 17.sp) }
                }
            }
            item {
                Grouped(stringResource(R.string.client_section_jobs)) {
                    theirJobs.forEach { job ->
                        ListRow({ nav.navigate(JobRoute(job.id)) }) {
                            Text(job.title, Modifier.weight(1f), fontSize = 17.sp)
                            Pill(stringResource(statusTitle(job.status)), statusColor(job.status))
                        }
                        RowDivider()
                    }
                    if (theirJobs.isEmpty()) { Text(stringResource(R.string.client_no_jobs), Modifier.padding(16.dp), color = Theme.colors.muted); RowDivider() }
                    ListRow({ newJob = true }, chevron = false) {
                        Icon(Icons.Filled.Add, null, tint = Theme.colors.accent)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.client_new_job), color = Theme.colors.accent, fontSize = 17.sp)
                    }
                }
            }
            item {
                Grouped { ListRow({ confirmingDelete = true }, chevron = false) {
                    Text(stringResource(R.string.common_delete), color = Theme.colors.danger, fontSize = 17.sp) } }
            }
        }
    }
    if (editing) ClientEditorSheet(client, onDismiss = { editing = false })
    if (newJob) JobEditorSheet(null, onDismiss = { newJob = false }, clientId = clientId) { nav.navigate(JobRoute(it)) }
    if (confirmingDelete) AlertDialog(onDismissRequest = { confirmingDelete = false },
        title = { Text(stringResource(R.string.client_delete_confirm)) }, text = { Text(stringResource(R.string.client_delete_message)) },
        confirmButton = { TextButton({ ws.repo.deleteClient(clientId); confirmingDelete = false; nav.popBackStack() }) {
            Text(stringResource(R.string.common_delete), color = Theme.colors.danger) } },
        dismissButton = { TextButton({ confirmingDelete = false }) { Text(stringResource(R.string.common_cancel)) } })
}

fun smsTitle(consent: String) = when (consent) {
    "granted" -> R.string.client_sms_granted
    "revoked" -> R.string.client_sms_revoked
    else -> R.string.client_sms_unknown
}

@Composable
private fun ContactAction(label: String, icon: ImageVector, uri: String?, modifier: Modifier, open: (String?) -> Unit) {
    Surface(onClick = { open(uri) }, enabled = uri != null, shape = RoundedCornerShape(16.dp), color = Theme.colors.surface,
            border = BorderStroke(1.dp, Theme.colors.border), modifier = modifier.heightIn(min = 64.dp)) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, null, tint = if (uri != null) Theme.colors.accent else Theme.colors.muted)
            Text(label, fontSize = 13.sp, color = if (uri != null) Theme.colors.accent else Theme.colors.muted)
        }
    }
}

@Composable
fun ClientEditorSheet(client: Client?, onDismiss: () -> Unit, onCreated: (String) -> Unit = {}) {
    val ws = LocalWorkspace.current
    val start = remember { client ?: Client(orgId = ws.repo.orgId, name = "", preferredLanguage = ws.repo.organization?.defaultLanguage ?: "en") }
    var name by remember { mutableStateOf(start.name) }
    var phone by remember { mutableStateOf(start.phone.orEmpty()) }
    var email by remember { mutableStateOf(start.email.orEmpty()) }
    var address by remember { mutableStateOf(start.address.orEmpty()) }
    var language by remember { mutableStateOf(start.preferredLanguage) }
    var sms by remember { mutableStateOf(start.smsConsent) }
    var senior by remember { mutableStateOf(start.isSenior65Plus) }
    var notes by remember { mutableStateOf(start.notes.orEmpty()) }
    val emailOk = email.isBlank() || ("@" in email && "." in email && " " !in email.trim())

    EditorSheet(stringResource(if (client == null) R.string.clients_new else R.string.clients_edit), onDismiss,
                canSave = name.isNotBlank() && emailOk, onSave = {
        // Record when consent changed (texting rules need it).
        val consentAt = if (sms != start.smsConsent) com.derekflores.contractorofficepro.util.now() else start.smsConsentAt
        ws.repo.saveClient(start.copy(name = name, phone = phone, email = email, address = address, preferredLanguage = language,
                                      smsConsent = sms, smsConsentAt = consentAt, isSenior65Plus = senior, notes = notes))
        onDismiss()
        if (client == null) onCreated(start.id)
    }) {
        Grouped(stringResource(R.string.client_section_contact), if (!emailOk) stringResource(R.string.client_error_email) else null) {
            FormField(name, { name = it }, stringResource(R.string.client_field_name), tag = "client-name-field"); RowDivider()
            FormField(phone, { phone = it }, stringResource(R.string.client_field_phone), KeyboardType.Phone); RowDivider()
            FormField(email, { email = it }, stringResource(R.string.client_field_email), KeyboardType.Email); RowDivider()
            FormField(address, { address = it }, stringResource(R.string.client_field_address), singleLine = false)
        }
        Grouped(stringResource(R.string.client_section_details), stringResource(R.string.client_field_senior_hint)) {
            PickerRow(stringResource(R.string.client_field_language), language, listOf("en", "es"),
                      { stringResource(if (it == "es") R.string.language_es else R.string.language_en) }, { language = it })
            RowDivider()
            PickerRow(stringResource(R.string.client_field_sms_consent), sms, listOf("unknown", "granted", "revoked"), { stringResource(smsTitle(it)) }, { sms = it })
            RowDivider()
            ToggleRow(stringResource(R.string.client_field_senior), senior, { senior = it })
        }
        Grouped { FormField(notes, { notes = it }, stringResource(R.string.client_field_notes), singleLine = false) }
    }
}
