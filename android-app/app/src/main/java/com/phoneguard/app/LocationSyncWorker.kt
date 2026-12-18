
package com.phoneguard.app

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

object LocationSync {

    private const val WORK_NAME = "phoneguard-location-sync"

    val queueLock = Any()

    enum class SyncResult {
    COMPLETE,
    RETRY,
    REJECTED,
    AUTH_REQUIRED,
    PERMANENT_ERROR
}

    private fun preferences(context: Context) =
        EncryptedSharedPreferences.create(
            context.applicationContext,
            "phoneguard_secure_prefs",
            MasterKey.Builder(context.applicationContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )

    fun enqueue(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<LocationSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                30,
                TimeUnit.SECONDS
            )
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }

    fun getPendingLocations(context: Context): JSONArray {
        synchronized(queueLock) {
            val stored = preferences(context)
                .getString("pending_locations", "[]")

            return JSONArray(stored)
        }
    }

    private fun removePendingLocation(
    context: Context,
    queueId: String
): Boolean {
    synchronized(queueLock) {
        val prefs = preferences(context)

        val current = JSONArray(
            prefs.getString("pending_locations", "[]")
        )

        val updated = JSONArray()

        for (i in 0 until current.length()) {
            val item = current.getJSONObject(i)

            if (item.optString("queue_id") != queueId) {
                updated.put(item)
            }
        }

        return prefs.edit()
            .putString("pending_locations", updated.toString())
            .commit()
    }
}


private fun archiveRejectedLocation(
    context: Context,
    queueId: String
): Boolean {
    synchronized(queueLock) {
        val prefs = preferences(context)

        val pending = JSONArray(
            prefs.getString("pending_locations", "[]")
        )

        val failed = JSONArray(
            prefs.getString("failed_locations", "[]")
        )

        val updatedPending = JSONArray()

        for (i in 0 until pending.length()) {
            val item = pending.getJSONObject(i)

            if (item.optString("queue_id") == queueId) {
                val archived = JSONObject(item.toString())
                archived.put("failure_reason", "Server rejected location")
                archived.put("failed_at", System.currentTimeMillis())
                failed.put(archived)
            } else {
                updatedPending.put(item)
            }
        }

        return prefs.edit()
            .putString("pending_locations", updatedPending.toString())
            .putString("failed_locations", failed.toString())
            .commit()
    }
}


private fun uploadLocation(
    context: Context,
    payload: JSONObject,
    queueId: String
): SyncResult {
    val token = preferences(context)
    .getString("device_token", null)
    ?.takeIf { it.isNotBlank() }
    ?: return SyncResult.AUTH_REQUIRED

    var connection: HttpURLConnection? = null

    return try {
        connection = (
            URL("${BuildConfig.API_BASE_URL}/api/locations/").openConnection()
            as HttpURLConnection
        )

        connection.requestMethod = "POST"
        connection.connectTimeout = 15000
        connection.readTimeout = 15000
        connection.doOutput = true

        connection.setRequestProperty(
            "Authorization",
            "Bearer $token"
        )
        connection.setRequestProperty(
            "Content-Type",
            "application/json"
        )

        val requestPayload = JSONObject(payload.toString())
        requestPayload.put("client_location_id", queueId)

        connection.outputStream.use {
            it.write(requestPayload.toString().toByteArray())
        }

        val responseCode = connection.responseCode

        when {
    responseCode in 200..299 ->
        SyncResult.COMPLETE

    responseCode == 401 ||
    responseCode == 403 ->
        SyncResult.AUTH_REQUIRED

    responseCode == 408 ||
    responseCode == 429 ||
    responseCode >= 500 ->
        SyncResult.RETRY

    responseCode in 400..499 ->
        SyncResult.REJECTED

    else -> SyncResult.RETRY
}
    } catch (e: Exception) {
        SyncResult.RETRY
    } finally {
        connection?.disconnect()
    }
}


    fun syncPendingLocations(context: Context): SyncResult {

    // Take a snapshot while holding the lock.
    // New locations can be saved immediately after this.
    val pending = synchronized(queueLock) {
        JSONArray(
            preferences(context)
                .getString("pending_locations", "[]")
        )
    }

    // Upload outside the lock.
    for (i in 0 until pending.length()) {
        val item = pending.getJSONObject(i)
        val queueId = item.getString("queue_id")
        val payload = item.getJSONObject("payload")

        when (uploadLocation(context, payload, queueId)) {

            SyncResult.COMPLETE -> {
    if (!removePendingLocation(context, queueId)) {
        return SyncResult.RETRY
    }
}

SyncResult.REJECTED -> {
    if (!archiveRejectedLocation(context, queueId)) {
        return SyncResult.RETRY
    }
}

SyncResult.AUTH_REQUIRED -> {
    return SyncResult.AUTH_REQUIRED
}

SyncResult.RETRY -> {
    return SyncResult.RETRY
}

            SyncResult.PERMANENT_ERROR -> {
                return SyncResult.PERMANENT_ERROR
            }
        }
    }

    return SyncResult.COMPLETE
    }
}

class LocationSyncWorker(
    context: Context,
    workerParams: WorkerParameters
) : Worker(context, workerParams) {

    override fun doWork(): Result {
        return when (
            LocationSync.syncPendingLocations(applicationContext)
        ) {
            LocationSync.SyncResult.COMPLETE ->
                Result.success()

            LocationSync.SyncResult.RETRY ->
                Result.retry()

            LocationSync.SyncResult.REJECTED ->
    Result.success()

LocationSync.SyncResult.AUTH_REQUIRED ->
    Result.failure()

LocationSync.SyncResult.PERMANENT_ERROR ->
    Result.retry()
        }
    }
}
