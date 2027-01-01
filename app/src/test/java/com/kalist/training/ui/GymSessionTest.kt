package com.kalist.training.ui

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.kalist.training.MainActivity
import com.kalist.training.TestClock
import com.kalist.training.data.db.SessionStatus
import com.kalist.training.data.db.SessionStructure
import com.kalist.training.data.db.Template
import com.kalist.training.data.db.TemplateExercise
import com.kalist.training.data.db.TrainingKind
import com.kalist.training.data.repo.ExerciseRepository
import com.kalist.training.data.repo.Seeder
import com.kalist.training.data.repo.SessionRepository
import com.kalist.training.data.repo.TemplateRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Duration
import javax.inject.Inject

@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = "w400dp-h860dp-xhdpi")
class GymSessionTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    @Inject lateinit var seeder: Seeder
    @Inject lateinit var sessions: SessionRepository
    @Inject lateinit var templates: TemplateRepository
    @Inject lateinit var exercises: ExerciseRepository
    @Inject lateinit var clock: TestClock

    @Before fun setUp() {
        hilt.inject()
        runBlocking { seeder.seedIfNeeded() }
    }

    /** Bench press (barbell, last set AMRAP) in a superset with weighted pull-ups, with a warm-up. */
    @Test fun loadsWarmupsSupersetAndMaxRepsSet() {
        val sessionId = runBlocking {
            val all = exercises.observeAll().first()
            val bench = all.single { it.name == "Bench press" }
            val pullups = all.single { it.name == "Pull-ups" }
            val t = templates.save(
                Template(name = "Push pull", colorArgb = 0xFF4F5BD5.toInt(), restSeconds = 60, kind = TrainingKind.GYM, structure = SessionStructure.SETS),
                listOf(
                    TemplateExercise(templateId = 0, exerciseId = bench.id, position = 0, targetSets = 2, targetMin = 5, targetMax = 8,
                        targetWeight = 60.0, lastSetAmrap = true, supersetWithNext = true),
                    TemplateExercise(templateId = 0, exerciseId = pullups.id, position = 1, targetSets = 2, targetMin = 5, targetMax = 8, targetWeight = 10.0),
                ),
            )
            sessions.startFromTemplate(t)
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitForText("Resume")
            compose.onAllNodesWithText("Resume").onFirst().performClick()
            compose.waitForText("Bench press")
            compose.waitForText("Per side: 20")
            compose.waitForText("Exercise 1 / 1 · Superset")
            compose.screenshot("21-gym-session")

            compose.onNodeWithText("+ Warm-up").performScrollTo().performClick()
            compose.waitForDb { runBlocking { sessions.getWithExercises(sessionId)!!.sortedExercises[0].warmupLogs.size == 1 } }
            compose.onNodeWithText("Log set").performScrollTo().performClick()

            // Superset: straight to pull-ups, no rest.
            compose.waitForText("Extra weight")
            compose.waitForText("+10 kg")
            compose.screenshot("22-superset-extra-weight")
            compose.onNodeWithText("Log set").performScrollTo().performClick()

            // Rest after the pair, then the bench's last set is a max-reps set.
            compose.waitForText("Rest")
            compose.onNodeWithText("Skip").performClick()
            compose.waitForText("AMRAP: as many clean reps as possible")
            compose.screenshot("23-max-reps-set")

            val logs = runBlocking { sessions.getWithExercises(sessionId)!!.sortedExercises }
            assertThat(logs[0].sortedLogs.single().weight).isEqualTo(60.0)
            assertThat(logs[0].warmupLogs.single().weight).isEqualTo(60.0)
            assertThat(logs[1].sortedLogs.single().weight).isEqualTo(10.0)
        }
    }

    /** Timed AMRAP: start the clock, do a round, time runs out, partial reps are saved and scored. */
    @Test fun timedAmrapIsScored() {
        val sessionId = runBlocking {
            val amrap = templates.getAll().single { it.structure == SessionStructure.AMRAP }
            sessions.startFromTemplate(amrap.id)
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitForText("Resume")
            compose.onAllNodesWithText("Resume").onFirst().performClick()
            compose.waitForText("Start the clock")
            compose.screenshot("24-amrap-start")
            compose.onNodeWithText("Start the clock").performClick()
            compose.waitForText("Done")
            repeat(3) { i ->
                compose.onNodeWithText("Done").performScrollTo().performClick()
                // The AMRAP clock keeps the UI busy: give the save a moment on the main looper.
                repeat(20) { idleMain(); Thread.sleep(50) }
                compose.waitForDb { runBlocking { sessions.getWithExercises(sessionId)!!.sortedExercises.sumOf { it.sortedLogs.size } == i + 1 } }
            }
            compose.waitForText("Round 2")
            compose.waitForText("Score: 1 round + 0")
            compose.screenshot("25-amrap-running")

            clock.advance(Duration.ofMinutes(13))
            compose.waitForText("Time!")
            repeat(5) { compose.onNode(hasContentDescription("Increase Reps")).performClick() }
            compose.screenshot("26-amrap-time-up")
            compose.onNodeWithText("Save and finish").performClick()
            compose.waitForText("Score: 1 round + 5")
            compose.onAllNodesWithText("Finish").onLast().performClick()
            compose.waitForText("Session summary")
            compose.waitForText("Ring push-ups")
            compose.waitForText("Score: 1 round + 5")
            compose.screenshot("27-amrap-summary")

            val s = runBlocking { sessions.getWithExercises(sessionId)!! }
            assertThat(s.session.status).isEqualTo(SessionStatus.COMPLETED)
            assertThat(s.sortedExercises[0].sortedLogs.map { it.value }).containsExactly(8, 5).inOrder()
        }
    }

    @Test fun volumeScreenShowsMuscleGroups() {
        runBlocking {
            val t = templates.getAll().first { it.kind == TrainingKind.GYM }
            val id = sessions.startFromTemplate(t.id)
            sessions.getWithExercises(id)!!.sortedExercises.take(2).forEach { e ->
                sessions.logSet(e.sessionExercise.id, 1, 5, 80.0)
                sessions.logSet(e.sessionExercise.id, 2, 5, 80.0)
            }
            sessions.finish(id, 8, null)
            clock.advance(Duration.ofHours(1))
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.openTab("Calendar")
            compose.waitForText("Next gym session:")
            compose.onNode(hasContentDescription("Weekly volume")).performClick()
            compose.waitForText("Legs")
            compose.waitForText("Chest")
            compose.screenshot("28-volume")
        }
    }
}
