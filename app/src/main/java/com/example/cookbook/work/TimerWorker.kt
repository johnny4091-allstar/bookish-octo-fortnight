package com.example.cookbook.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/** Fires a "timer done" notification; scheduled with an initial delay equal to the timer length. */
class TimerWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val title = inputData.getString(KEY_TITLE) ?: "Timer done"
        val text = inputData.getString(KEY_TEXT) ?: "Your cooking timer has finished."
        val id = inputData.getInt(KEY_ID, 1000)
        Notifications.post(applicationContext, Notifications.CHANNEL_TIMERS, id, title, text)
        return Result.success()
    }

    companion object {
        private const val KEY_TITLE = "title"
        private const val KEY_TEXT = "text"
        private const val KEY_ID = "id"

        fun workName(recipeId: Long, stepIndex: Int) = "timer-$recipeId-$stepIndex"

        fun schedule(context: Context, recipeId: Long, stepIndex: Int, seconds: Long, recipeTitle: String) {
            val request = OneTimeWorkRequestBuilder<TimerWorker>()
                .setInitialDelay(seconds, TimeUnit.SECONDS)
                .setInputData(
                    workDataOf(
                        KEY_TITLE to "Timer done: step ${stepIndex + 1}",
                        KEY_TEXT to "$recipeTitle — step ${stepIndex + 1} is ready.",
                        KEY_ID to (1000 + (recipeId * 100 + stepIndex).toInt()),
                    ),
                )
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(workName(recipeId, stepIndex), ExistingWorkPolicy.REPLACE, request)
        }

        fun cancel(context: Context, recipeId: Long, stepIndex: Int) {
            WorkManager.getInstance(context).cancelUniqueWork(workName(recipeId, stepIndex))
        }
    }
}
