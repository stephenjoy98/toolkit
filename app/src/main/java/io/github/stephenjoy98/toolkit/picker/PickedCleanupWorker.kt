package io.github.stephenjoy98.toolkit.picker

import android.content.Context
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Deletes the picture picker's handed-over pictures an hour after each one, whether or not Toolkit is opened again, so
 * "Toolkit deletes its copy after an hour" holds. The asking app has had its read grant by then and keeps its own copy if it
 * wants one. [PickedPicture.cleanUp] does the deleting (anything over an hour old); WorkManager runs it even after a restart.
 */
class PickedCleanupWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        PickedPicture.cleanUp(applicationContext)
        return Result.success()
    }

    companion object {
        /** One job per picture handed over, an hour (and a minute, so the file is surely old enough) after it. */
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueue(
                OneTimeWorkRequestBuilder<PickedCleanupWorker>().setInitialDelay(61, TimeUnit.MINUTES).addTag("picked-cleanup").build()
            )
        }
    }
}
