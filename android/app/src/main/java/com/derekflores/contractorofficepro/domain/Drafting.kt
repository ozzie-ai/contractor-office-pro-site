package com.derekflores.contractorofficepro.domain

import com.derekflores.contractorofficepro.api.BackendError
import com.derekflores.contractorofficepro.api.CurrentLine
import com.derekflores.contractorofficepro.api.EstimateService
import com.derekflores.contractorofficepro.api.ImageBody
import com.derekflores.contractorofficepro.api.InterpretRequest
import com.derekflores.contractorofficepro.api.PriceRequest
import com.derekflores.contractorofficepro.api.QuestionAnswer
import com.derekflores.contractorofficepro.api.RefineRequest
import com.derekflores.contractorofficepro.data.EstimateDraft
import com.derekflores.contractorofficepro.data.RefinementProposal
import com.derekflores.contractorofficepro.model.AppLanguage
import com.derekflores.contractorofficepro.model.LineItem

/** AI step, then pricing. The model never prices: ballparks are code-computed on the server from AI cost inputs. */
object Drafting {
    enum class Phase { READING, PRICING }

    suspend fun draft(notes: String, language: AppLanguage, trade: Trade?, images: List<ImageBody>,
                      service: EstimateService, onPhase: (Phase) -> Unit = {}): EstimateDraft {
        onPhase(Phase.READING)
        val interpretation = service.interpret(
            InterpretRequest(notes, language.code, trade?.code, images.take(6))).interpretation
        if (interpretation.tasks.isEmpty()) throw BackendError.NothingFound
        onPhase(Phase.PRICING)
        val pricing = service.price(PriceRequest(interpretation.tasks))
        return EstimateDraft(interpretation, pricing)
    }

    /** `lines` order defines each line's ref. */
    suspend fun propose(notes: String, language: AppLanguage, lines: List<LineItem>, answers: List<QuestionAnswer>,
                        service: EstimateService): RefinementProposal {
        val current = lines.mapIndexed { ref, line ->
            CurrentLine(ref, line.taskCode, line.descriptionEn, line.qty.takeIf { it.signum() != 0 }?.toDouble(), line.unit)
        }
        val changes = service.refine(RefineRequest(notes, language.code, current, answers)).changes
        val priced = if (changes.add.isEmpty()) emptyList() else service.price(PriceRequest(changes.add)).lines
        return RefinementProposal(answers, priced, changes.update.filter { it.ref in lines.indices }, changes.exclusions,
                                  changes.openQuestions)
    }
}
