package com.app.games

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RunnerObstacleAndAnswerTest {

    @Test
    fun answerGateGrading_matchesExactLockedQuestionAcrossSequentialGates() {
        val gateQuestions = listOf(
            GameQuestion(
                id = "q1",
                prompt = "وحدة قياس شدة التيار؟",
                options = listOf("الأمبير", "الفولت", "الأوم"),
                correctIndex = 0
            ),
            GameQuestion(
                id = "q2",
                prompt = "وحدة قياس فرق الجهد؟",
                options = listOf("الأمبير", "الفولت", "الأوم"),
                correctIndex = 1
            ),
            GameQuestion(
                id = "q3",
                prompt = "وحدة قياس المقاومة؟",
                options = listOf("الأمبير", "الفولت", "الأوم"),
                correctIndex = 2
            )
        )

        gateQuestions.forEach { q ->
            for (lane in 0..2) {
                val actual = RunnerCollisionEvaluator.isAnswerGateCorrect(lane, q)
                assertEquals(
                    "Gate ${q.id} lane=$lane should match correctIndex=${q.correctIndex}",
                    lane == q.correctIndex,
                    actual
                )
            }
        }
    }

    @Test
    fun obstacleCollision_tireStackAndBarricade_clearedByJump_hitOnGround() {
        listOf(ObstacleType.TIRE_STACK, ObstacleType.LOW_BARRICADE).forEach { type ->
            assertEquals(
                ObstacleHitOutcome.NO_CONTACT,
                RunnerCollisionEvaluator.evaluateObstacle(0, 1, type, 0f, false)
            )
            assertEquals(
                ObstacleHitOutcome.HIT_OBSTACLE,
                RunnerCollisionEvaluator.evaluateObstacle(1, 1, type, 0f, false)
            )
            assertEquals(
                ObstacleHitOutcome.HIT_OBSTACLE,
                RunnerCollisionEvaluator.evaluateObstacle(1, 1, type, 0.10f, true)
            )
            assertEquals(
                ObstacleHitOutcome.CLEARED_BY_JUMP,
                RunnerCollisionEvaluator.evaluateObstacle(1, 1, type, 0.65f, false)
            )
        }
    }

    @Test
    fun obstacleCollision_overheadBeam_clearedBySlide_hitWhenStandingOrJumping() {
        assertEquals(
            ObstacleHitOutcome.CLEARED_BY_SLIDE,
            RunnerCollisionEvaluator.evaluateObstacle(2, 2, ObstacleType.OVERHEAD_BEAM, 0f, true)
        )
        assertEquals(
            ObstacleHitOutcome.HIT_OBSTACLE,
            RunnerCollisionEvaluator.evaluateObstacle(2, 2, ObstacleType.OVERHEAD_BEAM, 0f, false)
        )
        assertEquals(
            ObstacleHitOutcome.HIT_OBSTACLE,
            RunnerCollisionEvaluator.evaluateObstacle(2, 2, ObstacleType.OVERHEAD_BEAM, 0.8f, false)
        )
        assertEquals(
            ObstacleHitOutcome.NO_CONTACT,
            RunnerCollisionEvaluator.evaluateObstacle(1, 2, ObstacleType.OVERHEAD_BEAM, 0f, false)
        )
    }

    @Test
    fun obstacleCollision_tallBlocker_alwaysHitsSameLane_safeInAdjacentLane() {
        assertEquals(
            ObstacleHitOutcome.HIT_OBSTACLE,
            RunnerCollisionEvaluator.evaluateObstacle(1, 1, ObstacleType.TALL_BLOCKER, 1.0f, false)
        )
        assertEquals(
            ObstacleHitOutcome.HIT_OBSTACLE,
            RunnerCollisionEvaluator.evaluateObstacle(1, 1, ObstacleType.TALL_BLOCKER, 0f, true)
        )
        assertEquals(
            ObstacleHitOutcome.NO_CONTACT,
            RunnerCollisionEvaluator.evaluateObstacle(0, 1, ObstacleType.TALL_BLOCKER, 0f, false)
        )
    }

    @Test
    fun waveGenerator_alwaysGuaranteesPassablePathAcrossAll20Stages() {
        val rng = Random(42)
        for (stage in 1..TOTAL_GAME_STAGES) {
            for (waveId in 1..10) {
                val wave = ObstacleWaveGenerator.generateWave(
                    waveId = waveId,
                    stageNumber = stage,
                    nextObstacleIdStart = waveId * 100L,
                    nextCoinIdStart = waveId * 1000L,
                    random = rng
                )
                assertTrue("Wave must spawn at least 1 obstacle", wave.obstacles.isNotEmpty())
                val occupiedLanes = wave.obstacles.map { it.lane }.toSet()
                assertTrue(
                    "Stage $stage Wave $waveId must leave at least 1 completely open lane, occupied=$occupiedLanes",
                    occupiedLanes.size <= 2
                )
                val tallBlockers = wave.obstacles.count { it.type == ObstacleType.TALL_BLOCKER }
                assertFalse("Must never spawn 3 simultaneous tall blockers", tallBlockers >= 3)
            }
        }
    }

    @Test
    fun dynamicWorldAtmosphere_evolvesAsPlayerAdvancesThroughStage() {
        val palette = StageThemeEngine.paletteFor(1)
        val z0 = RunnerWorld3DRenderer.atmosphereForProgress(0, 6, false, palette)
        val z1 = RunnerWorld3DRenderer.atmosphereForProgress(2, 6, false, palette)
        val z2 = RunnerWorld3DRenderer.atmosphereForProgress(4, 6, false, palette)
        val z3 = RunnerWorld3DRenderer.atmosphereForProgress(5, 6, false, palette)
        val boss = RunnerWorld3DRenderer.atmosphereForProgress(6, 6, true, palette)

        assertEquals(0, z0.zoneIndex)
        assertEquals(1, z1.zoneIndex)
        assertEquals(2, z2.zoneIndex)
        assertEquals(3, z3.zoneIndex)
        assertEquals(4, boss.zoneIndex)
        assertNotEquals(z0.zoneTitleAr, z1.zoneTitleAr)
        assertNotEquals(z2.trackAccent, boss.trackAccent)
    }
}
