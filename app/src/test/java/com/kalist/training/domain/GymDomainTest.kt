package com.kalist.training.domain

import com.google.common.truth.Truth.assertThat
import com.kalist.training.data.db.ExerciseSetRow
import com.kalist.training.data.db.LoadType
import com.kalist.training.data.db.MuscleGroup
import com.kalist.training.data.db.SessionStructure
import com.kalist.training.data.db.TargetType
import com.kalist.training.data.db.Template
import com.kalist.training.data.db.TemplateLastUse
import com.kalist.training.data.db.TrainingKind
import com.kalist.training.data.db.WorkSetRow
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class SessionStepsTest {
    @Test fun circuitMatchesTheOriginalOrder() {
        val steps = SessionSteps.steps(SessionStructure.CIRCUIT, listOf(StepSpec(2), StepSpec(1)))
        assertThat(steps).containsExactly(SessionStep(0, 1), SessionStep(1, 1), SessionStep(0, 2)).inOrder()
    }

    @Test fun straightSetsFinishAnExerciseBeforeTheNext() {
        val steps = SessionSteps.steps(SessionStructure.SETS, listOf(StepSpec(2), StepSpec(2)))
        assertThat(steps).containsExactly(
            SessionStep(0, 1, 0), SessionStep(0, 2, 0), SessionStep(1, 1, 1), SessionStep(1, 2, 1),
        ).inOrder()
        // Rest after every set, including between exercises.
        assertThat(SessionSteps.isRestBoundary(steps[0], steps[1])).isTrue()
        assertThat(SessionSteps.isRestBoundary(steps[1], steps[2])).isTrue()
    }

    @Test fun supersetsAlternateAndRestAfterThePair() {
        val specs = listOf(StepSpec(3), StepSpec(2, supersetWithNext = true), StepSpec(3))
        assertThat(SessionSteps.blocks(specs)).containsExactly(listOf(0), listOf(1, 2)).inOrder()
        val steps = SessionSteps.steps(SessionStructure.SETS, specs).drop(3)
        assertThat(steps).containsExactly(
            SessionStep(1, 1, 1), SessionStep(2, 1, 1), SessionStep(1, 2, 1), SessionStep(2, 2, 1), SessionStep(2, 3, 1),
        ).inOrder()
        assertThat(SessionSteps.isRestBoundary(steps[0], steps[1])).isFalse()
        assertThat(SessionSteps.isRestBoundary(steps[1], steps[2])).isTrue()
    }

    @Test fun amrapRepeatsTheCircuit() {
        val steps = SessionSteps.steps(SessionStructure.AMRAP, listOf(StepSpec(1), StepSpec(1)), amrapRounds = 2)
        assertThat(steps.map { it.exerciseIndex to it.round }).containsExactly(0 to 1, 1 to 1, 0 to 2, 1 to 2).inOrder()
    }

    @Test fun amrapScoreCountsFullRoundsPlusExtraReps() {
        val logged = listOf(mapOf(1 to 10, 2 to 10, 3 to 10), mapOf(1 to 8, 2 to 8, 3 to 5), mapOf(1 to 30, 2 to 30))
        val score = Amrap.score(logged, listOf(true, true, false))
        assertThat(score).isEqualTo(AmrapScore(2, 15))
        assertThat(Amrap.roundsToShow(logged)).isEqualTo(4)
        assertThat(Amrap.score(emptyList(), emptyList())).isEqualTo(AmrapScore(0, 0))
    }
}

class RecordsTest {
    private fun row(value: Int, weight: Double?, day: Int) = ExerciseSetRow(day.toLong(), LocalDate.of(2026, 1, day), null, 1, value, weight)

    @Test fun externalLoadsCompareByEstimatedOneRepMax() {
        assertThat(Records.e1rm(100.0, 1)).isEqualTo(100.0)
        assertThat(Records.e1rm(60.0, 10)).isWithin(1e-9).of(80.0)
        val best = Records.best(listOf(row(10, 50.0, 1), row(8, 60.0, 2), row(12, 40.0, 3)), LoadType.EXTERNAL, TargetType.REPS)!!
        assertThat(best.value to best.weight).isEqualTo(8 to 60.0)
    }

    @Test fun bodyweightComparesRepsAndTracksExtraWeightSeparately() {
        val rows = listOf(row(12, null, 1), row(6, 10.0, 2), row(12, 5.0, 3))
        val best = Records.best(rows, LoadType.BODYWEIGHT, TargetType.REPS)!!
        assertThat(best.value).isEqualTo(12)
        assertThat(best.weight).isEqualTo(5.0) // heavier wins the tie
        assertThat(Records.maxWeight(rows)).isEqualTo(10.0)
    }

    @Test fun earliestDateWinsExactTies() {
        val best = Records.best(listOf(row(10, null, 4), row(10, null, 2)), LoadType.BODYWEIGHT, TargetType.REPS)!!
        assertThat(best.date).isEqualTo(LocalDate.of(2026, 1, 2))
    }
}

class PlatesTest {
    private val plates = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)

    @Test fun greedyPlatesPerSide() {
        assertThat(Plates.perSide(82.5, 20.0, plates)!!.perSide).containsExactly(25.0, 5.0, 1.25).inOrder()
        assertThat(Plates.perSide(20.0, 20.0, plates)!!.perSide).isEmpty()
        assertThat(Plates.perSide(15.0, 20.0, plates)).isNull()
    }

    @Test fun reportsWhatCannotBeLoaded() {
        val r = Plates.perSide(61.0, 20.0, listOf(20.0, 10.0))!!
        assertThat(r.perSide).containsExactly(20.0)
        assertThat(r.remainderPerSide).isWithin(1e-9).of(0.5)
    }
}

class WeightPrefillTest {
    @Test fun prefersLoggedThenLastTimeThenTarget() {
        assertThat(Prefill.weight(70.0, listOf(60.0), 1, 50.0, false, 2.5)).isEqualTo(70.0)
        assertThat(Prefill.weight(null, listOf(60.0, 62.5), 2, 50.0, false, 2.5)).isEqualTo(62.5)
        assertThat(Prefill.weight(null, listOf(60.0), 3, 50.0, false, 2.5)).isEqualTo(60.0)
        assertThat(Prefill.weight(null, emptyList(), 1, 50.0, false, 2.5)).isEqualTo(50.0)
        assertThat(Prefill.weight(null, emptyList(), 1, null, false, 2.5)).isNull()
    }

    @Test fun deloadSuggestsTenPercentLighterRoundedToTheStep() {
        assertThat(Prefill.weight(null, listOf(100.0), 1, null, true, 2.5)).isEqualTo(90.0)
        assertThat(Prefill.weight(null, listOf(62.5), 1, null, true, 2.5)).isEqualTo(57.5)
        assertThat(Deload.reducedSets(3)).isEqualTo(2)
        assertThat(Deload.reducedSets(5)).isEqualTo(3)
        assertThat(Deload.reducedSets(1)).isEqualTo(1)
    }
}

class DeloadTest {
    private val today = LocalDate.of(2026, 3, 1)

    private fun rows(exerciseId: Long, values: List<Pair<Int, Double>>): List<WorkSetRow> = values.mapIndexed { i, (v, w) ->
        WorkSetRow(exerciseId * 100 + i, today.minusWeeks(values.size.toLong() - i), exerciseId, MuscleGroup.CHEST, LoadType.EXTERNAL,
            TargetType.REPS, TrainingKind.GYM, false, v, w)
    }

    private val stalledA = rows(1, listOf(5 to 100.0, 5 to 100.0, 4 to 100.0, 5 to 100.0))
    private val stalledB = rows(2, listOf(8 to 60.0, 8 to 60.0, 8 to 60.0, 7 to 60.0, 8 to 60.0))
    private val progressing = rows(3, listOf(8 to 40.0, 8 to 42.5, 8 to 45.0, 8 to 47.5))

    @Test fun stalledMeansNoBetterSetInTheLastThreeSessions() {
        assertThat(Deload.isStalled(Deload.perfByExercise(stalledA).getValue(1))).isTrue()
        assertThat(Deload.isStalled(Deload.perfByExercise(progressing).getValue(3))).isFalse()
        assertThat(Deload.isStalled(Deload.perfByExercise(rows(4, listOf(5 to 100.0, 5 to 100.0, 5 to 100.0))).getValue(4))).isFalse()
    }

    @Test fun suggestsWhenMostExercisesStall() {
        assertThat(Deload.suggestion(stalledA + stalledB + progressing, today, null, null)).containsExactly(1L, 2L)
        // One stalled exercise is not enough.
        assertThat(Deload.suggestion(stalledA + progressing, today, null, null)).isEmpty()
    }

    @Test fun respectsDismissalAndRecentDeloads() {
        val all = stalledA + stalledB
        assertThat(Deload.suggestion(all, today, null, today.plusDays(3))).isEmpty()
        assertThat(Deload.suggestion(all, today, today.minusWeeks(2), null)).isEmpty()
        assertThat(Deload.suggestion(all, today, today.minusWeeks(5), null)).isNotEmpty()
        assertThat(Deload.isActive(today, today)).isTrue()
        assertThat(Deload.isActive(today.minusDays(1), today)).isFalse()
    }

    @Test fun deloadSessionsAreIgnored() {
        val withDeload = stalledA.mapIndexed { i, r -> if (i == stalledA.lastIndex) r.copy(deload = true) else r }
        assertThat(Deload.perfByExercise(withDeload).getValue(1)).hasSize(3)
    }
}

class VolumeTest {
    @Test fun groupsSetsRepsAndTonnage() {
        fun r(session: Long, group: MuscleGroup, load: LoadType, kind: TrainingKind, value: Int, weight: Double?) =
            WorkSetRow(session, LocalDate.of(2026, 1, 5), 1, group, load, TargetType.REPS, kind, false, value, weight)
        val v = Volume.of(
            listOf(
                r(1, MuscleGroup.CHEST, LoadType.EXTERNAL, TrainingKind.GYM, 8, 60.0),
                r(1, MuscleGroup.CHEST, LoadType.EXTERNAL, TrainingKind.GYM, 6, 60.0),
                r(2, MuscleGroup.CHEST, LoadType.BODYWEIGHT, TrainingKind.CALISTHENICS, 15, 10.0),
                r(2, MuscleGroup.BACK, LoadType.BODYWEIGHT, TrainingKind.CALISTHENICS, 8, null),
            )
        )
        val chest = v.groups.first()
        assertThat(chest.group).isEqualTo(MuscleGroup.CHEST)
        assertThat(chest.sets).isEqualTo(3)
        assertThat(chest.reps).isEqualTo(29)
        assertThat(chest.tonnage).isEqualTo(840.0) // extra load on bodyweight is not counted
        assertThat(v.sessionsByKind).containsExactly(TrainingKind.GYM, 1, TrainingKind.CALISTHENICS, 1)
        assertThat(v.setsByKind[TrainingKind.CALISTHENICS]).isEqualTo(2)
        assertThat(v.totalSets).isEqualTo(4)
    }
}

class NextTemplatePerKindTest {
    private fun t(id: Long, kind: TrainingKind, inRotation: Boolean = true) =
        Template(id = id, name = "T$id", colorArgb = 0, kind = kind, inRotation = inRotation, createdAt = Instant.ofEpochSecond(id))

    @Test fun eachKindHasItsOwnRotation() {
        val templates = listOf(t(1, TrainingKind.CALISTHENICS), t(2, TrainingKind.CALISTHENICS), t(3, TrainingKind.GYM), t(4, TrainingKind.GYM))
        val uses = listOf(TemplateLastUse(1, LocalDate.of(2026, 1, 5)), TemplateLastUse(3, LocalDate.of(2026, 1, 6)))
        assertThat(NextTemplate.pick(templates, uses, TrainingKind.CALISTHENICS)!!.id).isEqualTo(2)
        assertThat(NextTemplate.pick(templates, uses, TrainingKind.GYM)!!.id).isEqualTo(4)
        assertThat(NextTemplate.pick(templates.take(2), uses, TrainingKind.GYM)).isNull()
    }
}
