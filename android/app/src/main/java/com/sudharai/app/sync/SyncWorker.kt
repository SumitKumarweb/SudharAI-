package com.sudharai.app.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.sudharai.app.SudharApp
import com.sudharai.app.data.remote.ApiJson
import com.sudharai.app.data.remote.SubmitRequest
import retrofit2.HttpException
import java.io.IOException

/** Uploads answers saved while offline. The server de-duplicates on clientSubmissionId. */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as SudharApp).container
        if (!c.session.isLoggedIn()) return Result.success()
        for (item in c.db.studyDao().pending()) {
            val req = runCatching { ApiJson.decodeFromString<SubmitRequest>(item.json) }.getOrNull()
            if (req == null) { c.db.studyDao().deletePending(item.clientSubmissionId); continue }
            try {
                if (req.sessionType == "DIAGNOSTIC") c.api.submitDiagnostic(req) else c.api.submitAttempts(req)
                c.db.studyDao().deletePending(item.clientSubmissionId)
            } catch (e: IOException) {
                return Result.retry()
            } catch (e: HttpException) {
                // 4xx = permanently bad payload (e.g. expired session) -> drop; 5xx -> retry later
                if (e.code() in 400..499) c.db.studyDao().deletePending(item.clientSubmissionId) else return Result.retry()
            }
        }
        return Result.success()
    }
}
