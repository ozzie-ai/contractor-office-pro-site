package com.derekflores.contractorofficepro.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.derekflores.contractorofficepro.R
import com.derekflores.contractorofficepro.domain.ContactLinks
import com.derekflores.contractorofficepro.model.Job
import com.derekflores.contractorofficepro.util.nilIfBlank
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

val ALL_STATUSES = listOf("lead", "estimating", "scheduled", "in_progress", "completed", "cancelled")

/** One job: status, client, address, estimates (big AI button), photos, schedule, notes. Same layout as the iPhone. */
@Composable
fun JobScreen(nav: NavController, jobId: String) {
    val ws = LocalWorkspace.current
    val context = LocalContext.current
    val store = ws.repo.store
    val jobs by store.jobs.rows.collectAsState()
    val clients by store.clients.rows.collectAsState()
    val estimates by store.estimates.rows.collectAsState()
    val media by store.media.rows.collectAsState()
    var editing by remember { mutableStateOf(false) }
    var confirmingDelete by remember { mutableStateOf(false) }
    val job = jobs[jobId]?.takeIf { it.deletedAt == null } ?: return
    val client = clients[job.clientId]
    val photos = media.values.filter { it.jobId == jobId && it.deletedAt == null && it.kind == "photo" }.sortedBy { it.capturedAt }
    val thumbs = photos.mapNotNull { m -> m.localFileName?.let(ws.repo.photos::thumbnail)?.let { Thumb(m.id, it) } }
    val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())
    val dateTime = DateTimeFormatter.ofPattern("EEE, MMM d · h:mm a").withZone(ZoneId.systemDefault())

    ScreenScaffold(job.title, { nav.popBackStack() }, actions = { PillButton(stringResource(R.string.common_edit), { editing = true }) }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item {
                Grouped {
                    PickerRow(stringResource(R.string.job_field_status), job.status, ALL_STATUSES, { stringResource(statusTitle(it)) },
                              { ws.repo.setStatus(jobId, it) }, tag = "job-status")
                    RowDivider()
                    if (client != null) LabeledRow(stringResource(R.string.job_field_client),
                        if (client.deletedAt == null) client.name else stringResource(R.string.job_deleted_client)) { nav.navigate(ClientRoute(client.id)) }
                    else LabeledRow(stringResource(R.string.job_field_client), stringResource(R.string.job_no_client))
                    job.address?.let { address ->
                        RowDivider()
                        ListRow({ ContactLinks.maps(address)?.let { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) } }) {
                            Icon(Icons.Filled.Map, null, tint = Theme.colors.accent, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.job_action_open_maps), fontSize = 17.sp, color = Theme.colors.accent, modifier = Modifier.weight(1f))
                            Text(address, color = Theme.colors.muted, fontSize = 15.sp, maxLines = 2)
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val list = estimates.values.filter { it.jobId == jobId && it.deletedAt == null }.sortedByDescending { it.createdAt }
                    Grouped(stringResource(R.string.estimates_header)) {
                        list.forEachIndexed { i, e ->
                            if (i > 0) RowDivider()
                            ListRow({ nav.navigate(EstimateRoute(e.id)) }) {
                                Text(stringResource(R.string.estimate_row_title, dateFormat.format(e.createdAt)), Modifier.weight(1f), fontSize = 17.sp)
                                MoneyText(e.total, weight = FontWeight.SemiBold)
                            }
                        }
                        if (list.isNotEmpty()) RowDivider()
                        ListRow({ nav.navigate(EstimateRoute(ws.repo.createBlankEstimate(jobId).id)) }, chevron = false) {
                            Icon(Icons.Filled.NoteAdd, null, tint = Theme.colors.accent, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.estimate_new_blank), color = Theme.colors.accent, fontSize = 17.sp)
                        }
                    }
                    BigButton(stringResource(R.string.estimate_new_with_ai), { nav.navigate(QuickRoute(jobId)) }, icon = Icons.Filled.AutoAwesome,
                              tag = "job-new-estimate")
                }
            }
            item {
                Grouped(stringResource(R.string.photos_header), stringResource(R.string.photos_hint)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (thumbs.isNotEmpty()) PhotoStrip(thumbs) { ws.repo.deletePhoto(it) }
                        PhotoButtons(remaining = 30 - photos.size) { added -> added.forEach { ws.repo.addPhoto(it, jobId) } }
                    }
                }
            }
            job.scheduledStart?.let { start ->
                item {
                    Grouped(stringResource(R.string.job_section_schedule)) {
                        LabeledRow(stringResource(R.string.job_field_start), dateTime.format(start))
                        job.scheduledEnd?.let { RowDivider(); LabeledRow(stringResource(R.string.job_field_end), dateTime.format(it)) }
                    }
                }
            }
            job.notes?.let { notes -> item { Grouped(stringResource(R.string.job_section_notes)) { Text(notes, Modifier.padding(16.dp), fontSize = 17.sp) } } }
            item {
                Grouped { ListRow({ confirmingDelete = true }, chevron = false) {
                    Text(stringResource(R.string.common_delete), color = Theme.colors.danger, fontSize = 17.sp) } }
            }
        }
    }
    if (editing) JobEditorSheet(job, onDismiss = { editing = false })
    if (confirmingDelete) AlertDialog(onDismissRequest = { confirmingDelete = false },
        title = { Text(stringResource(R.string.job_delete_confirm)) },
        confirmButton = { TextButton({ ws.repo.deleteJob(jobId); confirmingDelete = false; nav.popBackStack() }) {
            Text(stringResource(R.string.common_delete), color = Theme.colors.danger) } },
        dismissButton = { TextButton({ confirmingDelete = false }) { Text(stringResource(R.string.common_cancel)) } })
}

/** New/edit job sheet: edits a copy; Save writes it. Picking a client fills an empty address. */
@Composable
fun JobEditorSheet(job: Job?, onDismiss: () -> Unit, clientId: String? = null, onCreated: (String) -> Unit = {}) {
    val ws = LocalWorkspace.current
    val clients by ws.repo.store.clients.rows.collectAsState()
    val start = remember { job ?: Job(orgId = ws.repo.orgId, clientId = clientId, title = "", assignedTo = ws.repo.memberId,
                                       address = clientId?.let { clients[it]?.address }) }
    var title by remember { mutableStateOf(start.title) }
    var client by remember { mutableStateOf(start.clientId) }
    var address by remember { mutableStateOf(start.address.orEmpty()) }
    var status by remember { mutableStateOf(start.status) }
    val defaultStart = remember { LocalDateTime.now().plusDays(1).withHour(8).truncatedTo(ChronoUnit.HOURS).atZone(ZoneId.systemDefault()).toInstant() }
    var hasSchedule by remember { mutableStateOf(start.scheduledStart != null) }
    var from by remember { mutableStateOf(start.scheduledStart ?: defaultStart) }
    var to by remember { mutableStateOf(start.scheduledEnd ?: (start.scheduledStart ?: defaultStart).plus(8, ChronoUnit.HOURS)) }
    var notes by remember { mutableStateOf(start.notes.orEmpty()) }
    val scheduleOk = !hasSchedule || !to.isBefore(from)
    val live = clients.values.filter { it.deletedAt == null }.sortedBy { it.name }

    EditorSheet(stringResource(if (job == null) R.string.jobs_new else R.string.jobs_edit), onDismiss,
                canSave = title.isNotBlank() && scheduleOk, onSave = {
        val saved = start.copy(title = title, clientId = client, address = address.nilIfBlank(), status = status,
                               scheduledStart = if (hasSchedule) from else null, scheduledEnd = if (hasSchedule) to else null,
                               notes = notes.nilIfBlank())
        ws.repo.saveJob(saved)
        onDismiss()
        if (job == null) onCreated(saved.id)
    }) {
        Grouped {
            FormField(title, { title = it }, stringResource(R.string.job_field_title), tag = "job-title")
            RowDivider()
            PickerRow(stringResource(R.string.job_field_client), client, listOf<String?>(null) + live.map { it.id },
                      { id -> id?.let { clients[it]?.name } ?: stringResource(R.string.common_none) }, { id ->
                client = id
                if (address.isBlank()) id?.let { clients[it]?.address }?.let { address = it }
            })
            RowDivider()
            FormField(address, { address = it }, stringResource(R.string.job_field_address), singleLine = false)
            RowDivider()
            PickerRow(stringResource(R.string.job_field_status), status, ALL_STATUSES, { stringResource(statusTitle(it)) }, { status = it })
        }
        Grouped(stringResource(R.string.job_section_schedule),
                if (!scheduleOk) stringResource(R.string.job_error_end_before_start) else null) {
            ToggleRow(stringResource(R.string.job_field_has_schedule), hasSchedule, { hasSchedule = it })
            if (hasSchedule) {
                RowDivider(); DateTimeRow(stringResource(R.string.job_field_start), from) { from = it; if (to.isBefore(it)) to = it.plus(8, ChronoUnit.HOURS) }
                RowDivider(); DateTimeRow(stringResource(R.string.job_field_end), to) { to = it }
            }
        }
        Grouped(stringResource(R.string.job_section_notes)) {
            FormField(notes, { notes = it }, stringResource(R.string.job_field_notes), singleLine = false)
        }
    }
}
