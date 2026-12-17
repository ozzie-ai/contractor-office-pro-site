package com.derekflores.contractorofficepro.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.derekflores.contractorofficepro.R
import com.derekflores.contractorofficepro.api.BackendError
import com.derekflores.contractorofficepro.api.QuestionAnswer
import com.derekflores.contractorofficepro.data.RefinementProposal
import com.derekflores.contractorofficepro.domain.Drafting
import com.derekflores.contractorofficepro.domain.OpenQuestion
import com.derekflores.contractorofficepro.model.AppLanguage
import kotlinx.coroutines.launch

private const val NOT_SURE = "\u0000not-sure"

/** Tap an answer for each question (or Not sure / Something else) → the AI proposes changes → pick what to apply. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuestionsScreen(nav: NavController, estimateId: String) {
    val ws = LocalWorkspace.current
    val estimates by ws.repo.store.estimates.rows.collectAsState()
    val estimate = estimates[estimateId] ?: return
    val questions = remember(estimateId) { OpenQuestion.decode(estimate.openQuestions) }
    val picks = remember { mutableStateMapOf<Int, String>() }
    val typed = remember { mutableStateMapOf<Int, String>() }
    val typing = remember { mutableStateMapOf<Int, Boolean>().apply { questions.indices.filter { questions[it].choices.isEmpty() }.forEach { put(it, true) } } }
    var thinking by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<Int?>(null) }
    var proposal by remember { mutableStateOf<RefinementProposal?>(null) }
    val selectedAdds = remember { mutableStateMapOf<Int, Boolean>() }
    val selectedUpdates = remember { mutableStateMapOf<Int, Boolean>() }
    val scope = rememberCoroutineScope()
    val lines = ws.repo.lines(estimateId)

    fun answer(i: Int): String? = if (typing[i] == true) typed[i]?.trim()?.takeIf { it.isNotEmpty() }
                                  else picks[i]?.takeIf { it != NOT_SURE }
    val answered = questions.indices.mapNotNull { i -> answer(i)?.let { QuestionAnswer(questions[i].question, it) } }
    val touched = questions.indices.count { answer(it) != null || picks[it] == NOT_SURE }

    val current = proposal
    ScreenScaffold(
        title = stringResource(if (current == null) R.string.answers_title else R.string.answers_review_title),
        onBack = if (thinking) null else ({ nav.popBackStack() }),
        bottomBar = {
            val mod = Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)
            if (current == null) {
                BigButton(stringResource(if (thinking) R.string.answers_thinking else R.string.answers_update), modifier = mod,
                          icon = Icons.Filled.AutoAwesome, enabled = answered.isNotEmpty() && !thinking && ws.estimates != null,
                          tag = "answers-update", onClick = {
                    val service = ws.estimates ?: return@BigButton
                    thinking = true; failure = null
                    scope.launch {
                        try {
                            val result = Drafting.propose(estimate.internalNotes.orEmpty(), AppLanguage.of(estimate.language), lines, answered, service)
                            result.adds.indices.forEach { selectedAdds[it] = true }
                            result.updates.indices.forEach { selectedUpdates[it] = true }
                            proposal = result
                        } catch (e: BackendError) { failure = e.messageRes } catch (e: Exception) { failure = R.string.ai_error_generic }
                        thinking = false
                    }
                })
            } else {
                val count = selectedAdds.count { it.value } + selectedUpdates.count { it.value }
                BigButton(pluralStringResource(R.plurals.answers_apply, count, count), modifier = mod, tag = "answers-apply", onClick = {
                    ws.repo.apply(current, estimateId, lines, selectedAdds.filter { it.value }.keys, selectedUpdates.filter { it.value }.keys)
                    nav.popBackStack()
                })
            }
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            if (current == null) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    item {
                        Text(stringResource(R.string.answers_hint), fontSize = 19.sp)
                        Text(stringResource(R.string.answers_progress, touched, questions.size), color = Theme.colors.muted,
                             fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
                    }
                    itemsIndexed(questions) { i, q ->
                        val done = answer(i) != null
                        Card(highlighted = done) {
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(if (done) Icons.Filled.CheckCircle else Icons.Filled.HelpOutline, null,
                                     tint = if (done) Theme.colors.success else Theme.colors.accent)
                                Spacer(Modifier.width(10.dp))
                                Text(q.question, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                q.choices.forEach { choice ->
                                    ChoicePill(choice, typing[i] != true && picks[i] == choice, tag = "answer-$i-$choice",
                                               onClick = { typing[i] = false; picks[i] = choice })
                                }
                                ChoicePill(stringResource(R.string.answers_not_sure), typing[i] != true && picks[i] == NOT_SURE,
                                           tag = "answer-$i-not-sure", onClick = { typing[i] = false; picks[i] = NOT_SURE })
                                if (q.choices.isNotEmpty()) ChoicePill(stringResource(R.string.answers_something_else), typing[i] == true,
                                           tag = "answer-$i-other", onClick = { typing[i] = true; picks.remove(i) })
                            }
                            if (typing[i] == true) OutlinedTextField(typed[i].orEmpty(), { typed[i] = it },
                                placeholder = { Text(stringResource(R.string.answers_placeholder)) },
                                modifier = Modifier.fillMaxWidth().testTag("answer-$i"))
                        }
                    }
                    failure?.let { item { Text(stringResource(it), color = Theme.colors.danger) } }
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (current.isEmpty) item { Text(stringResource(R.string.answers_no_changes), color = Theme.colors.muted) }
                    if (current.adds.isNotEmpty()) item { SectionHeader(stringResource(R.string.answers_new_lines)) }
                    itemsIndexed(current.adds) { i, add ->
                        Card(onClick = { selectedAdds[i] = selectedAdds[i] != true }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(selectedAdds[i] == true, { selectedAdds[i] = it }, colors = CheckboxDefaults.colors(checkedColor = Theme.colors.accent))
                                Column(Modifier.weight(1f)) {
                                    Text(add.descriptionEn, fontSize = 17.sp)
                                    add.unitPrice?.let { MoneyText(it, size = 14) }
                                }
                            }
                        }
                    }
                    if (current.updates.isNotEmpty()) item { SectionHeader(stringResource(R.string.answers_changes)) }
                    itemsIndexed(current.updates) { i, update ->
                        val line = lines.getOrNull(update.ref)
                        Card(onClick = { selectedUpdates[i] = selectedUpdates[i] != true }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(selectedUpdates[i] == true, { selectedUpdates[i] = it }, colors = CheckboxDefaults.colors(checkedColor = Theme.colors.accent))
                                Column(Modifier.weight(1f)) {
                                    Text(line?.descriptionEn.orEmpty(), fontSize = 17.sp)
                                    Text("${line?.qty?.stripTrailingZeros()?.toPlainString()} → ${update.quantity ?: ""} ${update.unit ?: line?.unit.orEmpty()}")
                                    Text(update.reasonEn, color = Theme.colors.muted, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                    if (current.exclusions.isNotEmpty()) item {
                        SectionHeader(stringResource(R.string.estimate_exclusions_header))
                        Card { current.exclusions.forEach { Text("•  $it") } }
                    }
                    if (current.remainingQuestions.isNotEmpty()) item {
                        SectionHeader(stringResource(R.string.answers_still_open))
                        Card { current.remainingQuestions.forEach { Text("•  ${it.question}") } }
                    }
                }
            }
            if (thinking) AiGlow()
        }
    }
}
