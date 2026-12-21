package dev.yggdrasil.app

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ScrapeEntryPoint {
    fun scraping(): ScrapingControl
}

/**
 * One slice of the background scrape. It handles a batch of games and, if more remain, queues the next slice, so a long run is a chain
 * of short jobs that survive the app being closed or the device restarting.
 */
class ScrapeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val scraping = EntryPointAccessors.fromApplication(applicationContext, ScrapeEntryPoint::class.java).scraping()
        return when (scraping.runBatch(BATCH)) {
            BatchEnd.More -> {
                scraping.start(append = true)
                Result.success()
            }
            BatchEnd.Retry -> Result.retry()
            BatchEnd.Done, BatchEnd.Stop -> Result.success()
        }
    }

    private companion object {
        const val BATCH = 25
    }
}
