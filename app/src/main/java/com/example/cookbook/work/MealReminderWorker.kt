package com.example.cookbook.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.cookbook.domain.model.MealSlot
import com.example.cookbook.domain.repository.MealPlanRepository
import com.example.cookbook.domain.repository.RecipeRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** Daily reminder listing the next planned meal(s) for today. */
@HiltWorker
class MealReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val mealPlan: MealPlanRepository,
    private val recipes: RecipeRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val today = LocalDate.now()
        val now = LocalTime.now()
        val entries = mealPlan.getRange(today, today).sortedBy { it.slot.ordinal }
        if (entries.isEmpty()) return Result.success()
        val upcoming = entries.filter { slotTime(it.slot) >= now }.ifEmpty { entries }
        val next = upcoming.first()
        val title = recipes.getRecipe(next.recipeId)?.title ?: return Result.success()
        val others = upcoming.size - 1
        val text = buildString {
            append("${next.slot.label}: $title")
            if (others > 0) append(" (+$others more planned today)")
        }
        Notifications.post(applicationContext, Notifications.CHANNEL_REMINDERS, REMINDER_ID, "Next meal", text)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "daily-meal-reminder"
        private const val REMINDER_ID = 42

        fun slotTime(slot: MealSlot): LocalTime = when (slot) {
            MealSlot.BREAKFAST -> LocalTime.of(8, 0)
            MealSlot.LUNCH -> LocalTime.of(12, 30)
            MealSlot.SNACK -> LocalTime.of(15, 30)
            MealSlot.DINNER -> LocalTime.of(19, 0)
        }

        fun initialDelay(now: LocalDateTime, hour: Int, minute: Int): Duration {
            var next = now.toLocalDate().atTime(hour, minute)
            if (!next.isAfter(now)) next = next.plusDays(1)
            return Duration.between(now, next)
        }

        fun schedule(context: Context, hour: Int, minute: Int) {
            val request = PeriodicWorkRequestBuilder<MealReminderWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(initialDelay(LocalDateTime.now(), hour, minute).toMinutes(), TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
