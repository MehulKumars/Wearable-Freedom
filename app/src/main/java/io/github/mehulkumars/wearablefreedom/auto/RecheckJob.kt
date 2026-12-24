package io.github.mehulkumars.wearablefreedom.auto

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import io.github.mehulkumars.wearablefreedom.App
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Checks the rules once more, a little later. */
class RecheckJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as App
        work = app.scope.launch {
            var again = false
            try {
                val outcome = RuleKeeper(app).apply()
                Reminder.after(app, outcome)
                again = outcome.afterCall
            } finally {
                if (again) afterCall(app, running = params.jobId)
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    companion object {
        private const val LEAVING = 1
        private const val CALL_A = 2
        private const val CALL_B = 3

        /** Earphones drop out for a second now and then, so wait before giving calls to the watch. */
        fun afterLeaving(context: Context) = schedule(context, LEAVING, seconds = 10)

        /**
         * Looks again in a minute, for as long as the call lasts. Scheduling a job under the number
         * of a running one stops that one, so two numbers take turns.
         */
        fun afterCall(context: Context, running: Int = CALL_B) =
            schedule(context, if (running == CALL_A) CALL_B else CALL_A, seconds = 60)

        private fun schedule(context: Context, id: Int, seconds: Long) {
            val job = JobInfo.Builder(id, ComponentName(context, RecheckJob::class.java))
                .setMinimumLatency(seconds * 1_000)
                .setOverrideDeadline(seconds * 2_000)
                .build()
            context.getSystemService(JobScheduler::class.java).schedule(job)
        }
    }
}
