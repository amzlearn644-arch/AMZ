package com.amz.messenger.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/**
 * Delivers a push only after the message row is committed. WorkManager keeps
 * the request alive if the sender leaves Rozhinagram or Android reclaims its process.
 */
class PushNotificationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val messageId = inputData.getString(INPUT_MESSAGE_ID)?.takeIf { it.isNotBlank() }
            ?: return Result.failure()
        return try {
            ChatRepository().dispatchPushNotification(messageId)
            Result.success()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("Rozhinagram-Push", "Push delivery will be retried", error)
            Result.retry()
        }
    }

    companion object {
        const val INPUT_MESSAGE_ID = "message_id"

        fun enqueue(context: Context, messageId: String) {
            if (messageId.isBlank()) return
            val request = OneTimeWorkRequestBuilder<PushNotificationWorker>()
                .setInputData(workDataOf(INPUT_MESSAGE_ID to messageId))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                "rozhinagram-push-$messageId",
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}
