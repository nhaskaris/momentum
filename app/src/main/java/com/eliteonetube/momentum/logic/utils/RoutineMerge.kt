package com.eliteonetube.momentum.logic.utils

import com.eliteonetube.momentum.data.TemplateExercise
import com.eliteonetube.momentum.data.TemplateSet
import com.eliteonetube.momentum.ui.screens.workout.PendingSet

/**
 * Carries what was done in a workout into its routine without touching the routine's shape.
 * Used when someone finishes a changed workout with "keep the routine's exercises": their new
 * weights and reps should still show up next time.
 */
object RoutineMerge {
    /**
     * The routine's exercises and sets, with today's numbers written into every set that exists in both.
     *
     * - Exercises that weren't done keep their targets as they were.
     * - Sets beyond what the routine has are ignored, and routine sets that weren't done keep their targets,
     *   so no exercise, order or set count ever changes.
     * - Exercises done today that the routine doesn't have are left out.
     *
     * [setsByExercise] is keyed by [TemplateExercise.id]; [done] holds only sets that were logged.
     * The result carries id 0 throughout, ready for `replaceTemplateContents`.
     */
    fun carryNumbers(
        exercises: List<TemplateExercise>,
        setsByExercise: Map<Long, List<TemplateSet>>,
        done: List<PendingSet>
    ): List<Pair<TemplateExercise, List<TemplateSet>>> {
        val doneByExercise = done.filter { it.setNumber > 0 }.groupBy { it.exerciseId }
        return exercises.sortedBy { it.orderIndex }.map { exercise ->
            val oldSets = setsByExercise[exercise.id].orEmpty().sortedBy { it.setNumber }
            val today = doneByExercise[exercise.exerciseId]?.associateBy { it.setNumber }
            if (today == null) {
                return@map exercise.copy(id = 0) to oldSets.map { it.copy(id = 0, templateExerciseId = 0) }
            }

            // A routine saved without per-set rows gets them from today's sets, up to its set count
            val baseSets = oldSets.ifEmpty {
                (1..exercise.targetSets).map { n ->
                    TemplateSet(templateExerciseId = 0, setNumber = n, targetReps = exercise.targetReps, targetWeightKg = exercise.targetWeightKg,
                        targetDurationSeconds = exercise.targetDurationSeconds, targetDistanceKm = exercise.targetDistanceKm)
                }
            }
            val merged = baseSets.map { set ->
                val d = today[set.setNumber]
                if (d == null) set.copy(id = 0, templateExerciseId = 0)
                else set.copy(
                    id = 0, templateExerciseId = 0,
                    targetReps = d.reps,
                    targetWeightKg = d.weightKg,
                    targetDurationSeconds = d.durationSeconds ?: set.targetDurationSeconds,
                    targetDistanceKm = d.distanceKm ?: set.targetDistanceKm
                )
            }
            // The exercise's own summary targets mirror its first set, as when a routine is saved from a workout
            val first = merged.first()
            exercise.copy(
                id = 0,
                targetReps = first.targetReps,
                targetWeightKg = first.targetWeightKg,
                targetDurationSeconds = first.targetDurationSeconds,
                targetDistanceKm = first.targetDistanceKm
            ) to merged
        }
    }
}
