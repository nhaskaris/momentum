package com.eliteonetube.momentum.logic.utils

import com.eliteonetube.momentum.data.TemplateExercise
import com.eliteonetube.momentum.data.TemplateSet
import com.eliteonetube.momentum.ui.screens.workout.PendingSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineMergeTest {
    // A five-exercise routine, three sets each: 8 reps at 60 kg
    private val routine = (1L..5L).map { id ->
        TemplateExercise(id = id, templateId = 1, exerciseId = 100 + id, targetSets = 3, targetReps = 8, targetWeightKg = 60.0, orderIndex = (id - 1).toInt())
    }
    private val routineSets: Map<Long, List<TemplateSet>> = routine.associate { ex ->
        ex.id to (1..3).map { n -> TemplateSet(id = ex.id * 10 + n, templateExerciseId = ex.id, setNumber = n, targetReps = 8, targetWeightKg = 60.0) }
    }

    private fun done(exerciseId: Long, sets: Int, reps: Int, kg: Double) =
        (1..sets).map { PendingSet(exerciseId = exerciseId, setNumber = it, reps = reps, weightKg = kg, isCompleted = true) }

    private fun merge(done: List<PendingSet>) = RoutineMerge.carryNumbers(routine, routineSets, done)

    @Test
    fun doingTwoOfFiveExercises_updatesThoseTwoAndLeavesTheRest() {
        // 2 reps at 70 kg on two of the five exercises
        val result = merge(done(101, 3, 2, 70.0) + done(102, 3, 2, 70.0))

        // Same five exercises, same order, same set counts
        assertEquals(routine.map { it.exerciseId }, result.map { it.first.exerciseId })
        assertEquals(listOf(3, 3, 3, 3, 3), result.map { it.second.size })

        for ((exercise, sets) in result.take(2)) {
            assertEquals(2, exercise.targetReps); assertEquals(70.0, exercise.targetWeightKg, 0.0)
            assertTrue(sets.all { it.targetReps == 2 && it.targetWeightKg == 70.0 })
        }
        for ((exercise, sets) in result.drop(2)) {
            assertEquals(8, exercise.targetReps); assertEquals(60.0, exercise.targetWeightKg, 0.0)
            assertTrue(sets.all { it.targetReps == 8 && it.targetWeightKg == 60.0 })
        }
    }

    @Test
    fun doingFewerSetsThanTheRoutine_updatesOnlyThoseSets() {
        val result = merge(done(101, 2, 5, 65.0))
        val sets = result.first { it.first.exerciseId == 101L }.second
        assertEquals(listOf(5, 5, 8), sets.map { it.targetReps })
        assertEquals(listOf(65.0, 65.0, 60.0), sets.map { it.targetWeightKg })
    }

    @Test
    fun doingMoreSetsThanTheRoutine_ignoresTheExtraOnes() {
        val result = merge(done(101, 5, 6, 62.5))
        val (exercise, sets) = result.first { it.first.exerciseId == 101L }
        assertEquals(3, sets.size)
        assertEquals(3, exercise.targetSets)
        assertTrue(sets.all { it.targetReps == 6 && it.targetWeightKg == 62.5 })
    }

    @Test
    fun eachSetKeepsItsOwnNumbers() {
        val pyramid = listOf(
            PendingSet(101, 1, weightKg = 60.0, reps = 10, isCompleted = true),
            PendingSet(101, 2, weightKg = 70.0, reps = 6, isCompleted = true),
            PendingSet(101, 3, weightKg = 80.0, reps = 3, isCompleted = true)
        )
        val (exercise, sets) = merge(pyramid).first { it.first.exerciseId == 101L }
        assertEquals(listOf(60.0, 70.0, 80.0), sets.map { it.targetWeightKg })
        assertEquals(listOf(10, 6, 3), sets.map { it.targetReps })
        // The exercise's summary follows its first set
        assertEquals(60.0, exercise.targetWeightKg, 0.0)
        assertEquals(10, exercise.targetReps)
    }

    @Test
    fun exercisesNotInTheRoutine_areNotAdded() {
        val result = merge(done(999, 3, 10, 20.0) + done(101, 3, 8, 65.0))
        assertEquals(5, result.size)
        assertTrue(result.none { it.first.exerciseId == 999L })
    }

    @Test
    fun cardioNumbersCarryOver() {
        val cardioRoutine = listOf(TemplateExercise(id = 1, templateId = 1, exerciseId = 200, targetSets = 1, targetReps = 0, targetDurationSeconds = 600, targetDistanceKm = 2.0))
        val cardioSets = mapOf(1L to listOf(TemplateSet(id = 1, templateExerciseId = 1, setNumber = 1, targetReps = 0, targetWeightKg = 0.0, targetDurationSeconds = 600, targetDistanceKm = 2.0)))
        val today = listOf(PendingSet(200, 1, reps = 0, durationSeconds = 1500, distanceKm = 5.0, isCompleted = true))
        val (exercise, sets) = RoutineMerge.carryNumbers(cardioRoutine, cardioSets, today).single()
        assertEquals(1500, sets.single().targetDurationSeconds)
        assertEquals(5.0, sets.single().targetDistanceKm!!, 0.0)
        assertEquals(1500, exercise.targetDurationSeconds)
    }

    @Test
    fun routineWithoutSetRows_getsThemFromToday() {
        val bare = listOf(TemplateExercise(id = 1, templateId = 1, exerciseId = 101, targetSets = 3, targetReps = 8, targetWeightKg = 60.0))
        val (_, sets) = RoutineMerge.carryNumbers(bare, emptyMap(), done(101, 4, 5, 70.0)).single()
        assertEquals(3, sets.size)
        assertTrue(sets.all { it.targetReps == 5 && it.targetWeightKg == 70.0 })
    }

    @Test
    fun nothingDone_leavesTheRoutineAsItWas() {
        val result = merge(emptyList())
        assertEquals(routine.map { it.copy(id = 0) }, result.map { it.first })
        assertEquals(routineSets.values.map { sets -> sets.map { it.copy(id = 0, templateExerciseId = 0) } }, result.map { it.second })
    }

    @Test
    fun unfinishedPlaceholders_areIgnored() {
        // setNumber 0 marks "exercise with no sets yet"
        val result = merge(listOf(PendingSet(exerciseId = 101, setNumber = 0)))
        assertEquals(8, result.first { it.first.exerciseId == 101L }.first.targetReps)
    }
}
