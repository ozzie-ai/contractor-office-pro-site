package com.derekflores.contractorofficepro.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.FormatPaint
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.House
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import com.derekflores.contractorofficepro.R
import com.derekflores.contractorofficepro.api.BackendError
import com.derekflores.contractorofficepro.domain.Drafting
import com.derekflores.contractorofficepro.domain.NoteComposer
import com.derekflores.contractorofficepro.domain.Trade
import com.derekflores.contractorofficepro.media.PhotoStore
import com.derekflores.contractorofficepro.model.AppLanguage
import com.derekflores.contractorofficepro.voice.VoiceRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private class PendingPhoto(val bytes: ByteArray) {
    val id = UUID.randomUUID().toString()
    val thumb: Bitmap? = PhotoStore.decode(bytes, 240)
}

fun Trade.icon(): ImageVector = when (this) {
    Trade.ELECTRICAL -> Icons.Filled.Bolt
    Trade.PLUMBING -> Icons.Filled.WaterDrop
    Trade.PAINTING -> Icons.Filled.FormatPaint
    Trade.CONCRETE -> Icons.Filled.Layers
    Trade.HANDYMAN -> Icons.Filled.Handyman
    Trade.REMODEL -> Icons.Filled.House
    Trade.CLEANING -> Icons.Filled.CleaningServices
}

/**
 * Guided new estimate: one question per screen, big buttons. Trade → client → describe (talk, tap quick picks,
 * add photos) → the AI drafts → the estimate opens. For an existing job only the describe step is shown.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickEstimateScreen(nav: NavController, jobId: String?) {
    val ws = LocalWorkspace.current
    val repo = ws.repo
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clients by repo.store.clients.rows.collectAsState()
    val existingJob = jobId?.let { repo.store.jobs[it] }

    var step by remember { mutableIntStateOf(if (jobId != null) 2 else 0) }
    var trade by remember { mutableStateOf<Trade?>(null) }
    var clientId by remember { mutableStateOf<String?>(null) }
    var addingClient by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newPhone by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    // Notes are in the contractor's language (the app's); documents go out in the customer's.
    var language by remember { mutableStateOf(AppLanguageSetting.current()) }
    var newClientLanguage by remember { mutableStateOf(AppLanguage.of(repo.organization?.defaultLanguage)) }
    var photos by remember { mutableStateOf(listOf<PendingPhoto>()) }
    var phase by remember { mutableStateOf<Drafting.Phase?>(null) }
    var failure by remember { mutableStateOf<Int?>(null) }
    val firstStep = if (jobId != null) 2 else 0

    fun back() { if (step > firstStep) { step--; failure = null } else nav.popBackStack() }
    BackHandler(enabled = phase == null) { back() }

    ScreenScaffold(title = "", onBack = if (phase == null) ::back else null) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                if (jobId == null) StepDots(step, 3)
                AnimatedContent(step, label = "step", transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally { if (forward) it / 3 else -it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { if (forward) -it / 3 else it / 3 } + fadeOut())
                }) { current ->
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                           verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        when (current) {
                            0 -> {
                                Title(stringResource(R.string.quick_what_kind))
                                Trade.entries.chunked(2).forEach { row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        row.forEach { option ->
                                            TradeTile(option, selected = trade == option, Modifier.weight(1f)) { trade = option; step = 1 }
                                        }
                                        if (row.size == 1) Box(Modifier.weight(1f))
                                    }
                                }
                            }
                            1 -> {
                                Title(stringResource(R.string.quick_who_for))
                                if (addingClient) {
                                    BigField(stringResource(R.string.client_field_name), newName, tag = "client-name") { newName = it }
                                    BigField(stringResource(R.string.client_field_phone), newPhone, KeyboardType.Phone) { newPhone = it }
                                    Text(stringResource(R.string.client_speaks), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        AppLanguage.entries.forEach { l ->
                                            ChoicePill(AppLanguageSetting.nativeName(l), newClientLanguage == l, { newClientLanguage = l },
                                                       modifier = Modifier.weight(1f), tag = "client-speaks-${l.code}")
                                        }
                                    }
                                    BigButton(stringResource(R.string.quick_continue), { clientId = null; step = 2 },
                                              enabled = newName.isNotBlank(), tag = "client-continue")
                                } else {
                                    BigButton(stringResource(R.string.quick_new_client), { addingClient = true }, icon = Icons.Filled.PersonAdd,
                                              tag = "new-client")
                                    clients.values.filter { it.deletedAt == null }.sortedByDescending { it.updatedAt }.take(6).forEach { c ->
                                        Card(onClick = { clientId = c.id; step = 2 }) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(c.name, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                                                    c.phone?.let { Text(it, color = Theme.colors.muted) }
                                                }
                                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Theme.colors.muted)
                                            }
                                        }
                                    }
                                }
                                TextButton(onClick = { clientId = null; newName = ""; addingClient = false; step = 2 },
                                           modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.quick_skip), fontSize = 17.sp, color = Theme.colors.muted)
                                }
                            }
                            else -> {
                                Title(stringResource(R.string.quick_tell_me))
                                trade?.let { t ->
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        t.picks.forEach { pick ->
                                            val label = stringResource(pick)
                                            ChoicePill(label, selected = false, leading = Icons.Filled.Add, tag = "pick-$label",
                                                       onClick = { notes = NoteComposer.append(label, notes) })
                                        }
                                    }
                                }
                                VoiceNotes(notes, language) { notes = it }
                                Text(stringResource(R.string.photos_add_title), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                                val thumbs = photos.mapNotNull { p -> p.thumb?.let { Thumb(p.id, it) } }
                                if (thumbs.isNotEmpty()) PhotoStrip(thumbs) { id -> photos = photos.filterNot { it.id == id } }
                                PhotoButtons(remaining = 6 - photos.size) { added -> photos = photos + added.map(::PendingPhoto) }
                                LanguagePicker(language) { language = it }
                                failure?.let { Text(stringResource(it), color = Theme.colors.danger) }
                                BigButton(
                                    text = stringResource(when (phase) {
                                        Drafting.Phase.READING -> R.string.estimate_draft_reading
                                        Drafting.Phase.PRICING -> R.string.estimate_draft_pricing
                                        null -> R.string.quick_make_estimate
                                    }),
                                    icon = Icons.Filled.AutoAwesome, minHeight = 64.dp, tag = "make-estimate",
                                    enabled = notes.trim().length >= 5 && phase == null && ws.estimates != null,
                                    onClick = {
                                        val service = ws.estimates ?: return@BigButton
                                        failure = null
                                        scope.launch {
                                            try {
                                                val images = withContext(Dispatchers.Default) { photos.mapNotNull { PhotoStore.aiImage(it.bytes) } }
                                                val draft = Drafting.draft(notes, language, trade, images, service) { phase = it }
                                                val estimate = if (existingJob != null) {
                                                    photos.forEach { repo.addPhoto(it.bytes, existingJob.id) }
                                                    repo.createEstimate(existingJob, notes, repo.customerLanguage(existingJob), draft)
                                                } else {
                                                    val t = trade ?: Trade.HANDYMAN
                                                    repo.createQuickEstimate(t, context.getString(t.title), clientId?.let { clients[it] },
                                                        if (addingClient) newName else null, if (addingClient) newPhone else null,
                                                        notes, newClientLanguage, photos.map { it.bytes }, draft)
                                                }
                                                nav.navigate(EstimateRoute(estimate.id)) {
                                                    popUpTo<QuickRoute> { inclusive = true }
                                                }
                                            } catch (e: BackendError) {
                                                failure = e.messageRes
                                            } catch (e: Exception) {
                                                failure = R.string.ai_error_generic
                                            } finally {
                                                phase = null
                                            }
                                        }
                                    },
                                )
                                if (ws.estimates == null) Text(stringResource(R.string.ai_error_not_configured), color = Theme.colors.warning)
                            }
                        }
                    }
                }
            }
            if (phase != null) AiGlow()
        }
    }
}

@Composable
private fun Title(text: String) = Text(text, fontSize = 32.sp, fontWeight = FontWeight.Bold, lineHeight = 38.sp)

@Composable
private fun StepDots(current: Int, total: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center) {
        repeat(total) { index ->
            val width by animateDpAsState(if (index == current) 28.dp else 10.dp, label = "dot")
            Box(Modifier.padding(horizontal = 4.dp).height(10.dp).width(width).clip(CircleShape)
                .background(if (index <= current) Theme.colors.accent else Theme.colors.border))
        }
    }
}

@Composable
private fun TradeTile(trade: Trade, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = Theme.colors
    Column(
        modifier.heightIn(min = 112.dp).clip(RoundedCornerShape(18.dp))
            .background(if (selected) colors.accent else colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick).padding(12.dp).testTag("trade-${trade.code}"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(trade.icon(), null, tint = if (selected) colors.onAccent else colors.accent, modifier = Modifier.size(36.dp))
        Text(stringResource(trade.title), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
             color = if (selected) colors.onAccent else Color.Unspecified, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
fun BigField(label: String, value: String, keyboard: KeyboardType = KeyboardType.Text, tag: String? = null, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(fontSize = 19.sp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Theme.colors.surface, focusedContainerColor = Theme.colors.surface),
        modifier = Modifier.fillMaxWidth().let { if (tag != null) it.testTag(tag) else it })
}

/** Big microphone + notes box. Dictation is appended; typing still works. */
@Composable
fun VoiceNotes(notes: String, language: AppLanguage, onChange: (String) -> Unit) {
    val context = LocalContext.current
    val recorder = remember { VoiceRecorder(context) }
    val recording by recorder.isRecording.collectAsState()
    val heard by recorder.transcript.collectAsState()
    val failure by recorder.failure.collectAsState()
    var base by remember { mutableStateOf(notes) }
    var denied by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        if (granted) { base = notes; recorder.start(language) }
    }
    LaunchedEffect(heard) { if (recording || heard.isNotEmpty()) onChange(NoteComposer.append(heard, base)) }
    DisposableEffect(Unit) { onDispose { recorder.stop() } }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.size(88.dp).clip(CircleShape).background(if (recording) Theme.colors.danger else Theme.colors.accent)
                .clickable {
                    if (recording) recorder.stop()
                    else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        base = notes; recorder.start(language)
                    } else permission.launch(Manifest.permission.RECORD_AUDIO)
                }.testTag("voice-button"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (recording) Icons.Filled.Stop else Icons.Filled.Mic, null,
                 tint = if (recording) Color.White else Theme.colors.onAccent, modifier = Modifier.size(40.dp))
        }
        Text(stringResource(if (recording) R.string.voice_tap_to_stop else R.string.voice_tap_to_talk), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        val error = when {
            denied || failure == VoiceRecorder.Failure.PERMISSION -> R.string.voice_error_permission
            failure == VoiceRecorder.Failure.UNAVAILABLE -> R.string.voice_error_unavailable
            failure == VoiceRecorder.Failure.MICROPHONE -> R.string.voice_error_microphone
            else -> null
        }
        error?.let { Text(stringResource(it), color = Theme.colors.danger, textAlign = TextAlign.Center, fontSize = 14.sp) }
        OutlinedTextField(notes, { onChange(it); if (!recording) base = it }, placeholder = { Text(stringResource(R.string.voice_notes_placeholder)) },
            minLines = 4, maxLines = 10,
            colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Theme.colors.surface, focusedContainerColor = Theme.colors.surface),
            modifier = Modifier.fillMaxWidth().testTag("quick-notes"))
    }
}
