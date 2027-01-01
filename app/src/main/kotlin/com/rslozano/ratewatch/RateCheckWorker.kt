package com.rslozano.ratewatch

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class RateCheckWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result = when {
        applicationContext.rateWatch.checker.check() -> Result.success()
        runAttemptCount < 2 -> Result.retry()
        else -> Result.failure() // the next periodic run still happens
    }

    companion object {
        const val NAME = "rate-check"

        fun schedule(context: Context, hours: Int) {
            val request = PeriodicWorkRequest.Builder(RateCheckWorker::class.java, hours.toLong(), TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
