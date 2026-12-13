package com.kalist.training.domain

import com.kalist.training.data.db.SessionStructure

/** What the step builder needs to know about one exercise of a session. */
data class StepSpec(val targetSets: Int, val supersetWithNext: Boolean = false)

/**
 * One set to perform. [round] is the set index for that exercise; [block] groups exercises done
 * together (the whole circuit, one exercise, or a superset).
 */
data class SessionStep(val exerciseIndex: Int, val round: Int, val block: Int = 0)

object SessionSteps {
    fun steps(structure: SessionStructure, specs: List<StepSpec>, amrapRounds: Int = 1): List<SessionStep> = when (structure) {
        SessionStructure.CIRCUIT -> Circuit.steps(specs.map { it.targetSets }).map { SessionStep(it.exerciseIndex, it.round, 0) }
        SessionStructure.AMRAP -> buildList {
            for (round in 1..amrapRounds.coerceAtLeast(1)) specs.indices.forEach { add(SessionStep(it, round, 0)) }
        }
        SessionStructure.SETS -> buildList {
            blocks(specs).forEachIndexed { block, members ->
                val rounds = members.maxOf { specs[it].targetSets }
                for (round in 1..rounds) members.forEach { i -> if (round <= specs[i].targetSets) add(SessionStep(i, round, block)) }
            }
        }
    }

    /** Consecutive exercises linked with "superset with next" form one block. */
    fun blocks(specs: List<StepSpec>): List<List<Int>> {
        val blocks = mutableListOf<MutableList<Int>>()
        specs.forEachIndexed { i, _ ->
            if (i > 0 && specs[i - 1].supersetWithNext) blocks.last().add(i) else blocks.add(mutableListOf(i))
        }
        return blocks
    }

    /** Rest is taken when the next step starts a new round or another block. */
    fun isRestBoundary(current: SessionStep, next: SessionStep?): Boolean =
        next != null && (next.round != current.round || next.block != current.block)
}

/** Score of an AMRAP: full rounds plus the reps of the unfinished round. */
data class AmrapScore(val rounds: Int, val extraReps: Int)

object Amrap {
    /** [logged]: per exercise (skipped ones excluded), the value logged for each round. [countsReps]: REPS exercises. */
    fun score(logged: List<Map<Int, Int>>, countsReps: List<Boolean>): AmrapScore {
        if (logged.isEmpty()) return AmrapScore(0, 0)
        var rounds = 0
        while (logged.all { (rounds + 1) in it }) rounds++
        val extra = logged.indices.sumOf { i -> if (countsReps[i]) logged[i][rounds + 1] ?: 0 else 0 }
        return AmrapScore(rounds, extra)
    }

    /** Rounds to show: every round started so far plus the next one. */
    fun roundsToShow(logged: List<Map<Int, Int>>): Int = (logged.maxOfOrNull { it.keys.maxOrNull() ?: 0 } ?: 0) + 1
}
