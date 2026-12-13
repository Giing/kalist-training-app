package com.kalist.training.domain

import com.kalist.training.data.db.Template
import com.kalist.training.data.db.TemplateLastUse
import com.kalist.training.data.db.TrainingKind

object NextTemplate {
    /**
     * Least recently used rotation template. Templates never completed come first (in creation order),
     * so with A and B the result alternates A-B-A, B-A-B, ... naturally. Calisthenics and gym
     * templates have separate rotations.
     */
    fun pick(templates: List<Template>, lastUses: List<TemplateLastUse>, kind: TrainingKind = TrainingKind.CALISTHENICS): Template? {
        val ofKind = templates.filter { it.kind == kind }
        val candidates = ofKind.filter { it.inRotation }.ifEmpty { ofKind }
        val last = lastUses.associate { it.templateId to it.lastDate }
        return candidates.minWithOrNull(
            compareBy<Template>(
                { last[it.id] != null },
                { last[it.id] },
                { it.createdAt },
                { it.id },
            )
        )
    }
}
