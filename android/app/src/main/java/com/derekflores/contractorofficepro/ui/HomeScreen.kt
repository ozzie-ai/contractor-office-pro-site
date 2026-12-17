package com.derekflores.contractorofficepro.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.derekflores.contractorofficepro.R
import com.derekflores.contractorofficepro.model.Job
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

val ACTIVE_STATUSES = listOf("in_progress", "scheduled", "estimating", "lead")
val DONE_STATUSES = listOf("completed", "cancelled")

/** Jobs tab, laid out like the iPhone: large title, greeting + big New estimate, Active/Done, jobs grouped by status. */
@Composable
fun HomeScreen(nav: NavController) {
    val ws = LocalWorkspace.current
    val store = ws.repo.store
    val jobs by store.jobs.rows.collectAsState()
    val clients by store.clients.rows.collectAsState()
    val estimates by store.estimates.rows.collectAsState()
    val lines by store.lineItems.rows.collectAsState()
    val members by store.members.rows.collectAsState()
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var editingJob by rememberSaveable { mutableStateOf(false) }

    val name = members[ws.repo.memberId]?.displayName?.substringBefore(" ").orEmpty()
    val hour = LocalTime.now().hour
    val greeting = stringResource(when { hour < 12 -> R.string.home_greeting_morning; hour < 18 -> R.string.home_greeting_afternoon
                                         else -> R.string.home_greeting_evening }, name)
    val drafts = estimates.values.filter { it.deletedAt == null && it.status == "draft" }.map { it.id }.toSet()
    val needPrices = lines.values.filter { it.deletedAt == null && it.needsPrice && it.estimateId in drafts }.map { it.estimateId }.toSet().size
    val statuses = if (filter == 0) ACTIVE_STATUSES else DONE_STATUSES
    val sections = statuses.mapNotNull { status ->
        jobs.values.filter { it.deletedAt == null && it.status == status }
            .sortedWith(compareBy<Job> { it.scheduledStart ?: java.time.Instant.MAX }.thenByDescending { it.updatedAt })
            .takeIf { it.isNotEmpty() }?.let { status to it }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = TabBarClearance), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            LargeTitle(stringResource(R.string.jobs_title)) {
                CircleButton(Icons.Filled.Add, stringResource(R.string.jobs_new), { editingJob = true }, tag = "jobs-new")
            }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(greeting, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp)
                NewEstimateButton { nav.navigate(QuickRoute()) }
                if (needPrices > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Error, null, tint = Theme.colors.warning, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(pluralStringResource(R.plurals.home_need_prices, needPrices, needPrices), fontWeight = FontWeight.Medium, fontSize = 15.sp)
                }
                Segmented(listOf(stringResource(R.string.jobs_filter_active), stringResource(R.string.jobs_filter_done)), filter, { filter = it },
                          tag = "jobs-filter")
            }
        }
        if (sections.isEmpty()) item {
            if (filter == 0) EmptyState(Icons.Filled.Construction, stringResource(R.string.jobs_empty_title), stringResource(R.string.jobs_empty_message))
            else EmptyState(Icons.Filled.CheckCircle, stringResource(R.string.jobs_empty_done_title))
        }
        sections.forEach { (status, list) ->
            item(key = status) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Row(Modifier.padding(start = 4.dp, bottom = 6.dp)) { Pill(stringResource(statusTitle(status)), statusColor(status)) }
                    Grouped {
                        list.forEachIndexed { i, job ->
                            if (i > 0) RowDivider()
                            JobRow(job, clients[job.clientId]?.name) { nav.navigate(JobRoute(job.id)) }
                        }
                    }
                }
            }
        }
    }
    if (editingJob) JobEditorSheet(job = null, onDismiss = { editingJob = false }) { nav.navigate(JobRoute(it)) }
}

@Composable
fun NewEstimateButton(onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = Theme.colors.accent, shadowElevation = 3.dp,
            modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp).testTag("home-new-estimate")) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Mic, null, tint = Theme.colors.onAccent,
                 modifier = Modifier.size(52.dp).clip(CircleShape).background(Theme.colors.onAccent.copy(alpha = 0.15f)).padding(13.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.home_new_estimate), color = Theme.colors.onAccent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.home_new_estimate_hint), color = Theme.colors.onAccent.copy(alpha = 0.78f), fontSize = 15.sp)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Theme.colors.onAccent)
        }
    }
}

private val scheduleFormat = DateTimeFormatter.ofPattern("EEE, MMM d · h:mm a").withZone(ZoneId.systemDefault())

@Composable
fun JobRow(job: Job, clientName: String?, onClick: () -> Unit) {
    ListRow(onClick, tag = "job-${job.title}") {
        Column(Modifier.weight(1f)) {
            Text(job.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
            clientName?.let { Text(it, fontSize = 15.sp) }
            job.address?.let { Text(it, fontSize = 15.sp, color = Theme.colors.muted, maxLines = 1) }
            job.scheduledStart?.let { Text(scheduleFormat.format(it), fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = Theme.colors.muted) }
        }
    }
}

fun statusTitle(status: String) = when (status) {
    "estimating" -> R.string.job_status_estimating
    "scheduled" -> R.string.job_status_scheduled
    "in_progress" -> R.string.job_status_in_progress
    "completed" -> R.string.job_status_completed
    "cancelled" -> R.string.job_status_cancelled
    else -> R.string.job_status_lead
}

@Composable
fun statusColor(status: String) = when (status) {
    "estimating" -> Theme.colors.warning
    "scheduled" -> Theme.colors.info
    "in_progress" -> Theme.colors.success
    "completed" -> Theme.colors.success
    "cancelled" -> Theme.colors.muted
    else -> Theme.colors.violet
}
