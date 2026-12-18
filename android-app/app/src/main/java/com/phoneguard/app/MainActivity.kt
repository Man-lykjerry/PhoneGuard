
package com.phoneguard.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.BatteryManager
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import org.json.JSONArray

class MainActivity : Activity() {

    companion object {
        private const val LOCATION_PERMISSION_REQUEST = 1001
    }

    private lateinit var statusText: TextView
    private lateinit var locationText: TextView
    private lateinit var enrollmentInput: EditText

    private val locationClient by lazy {
        LocationServices.getFusedLocationProviderClient(this)
    }
    private val connectivityManager by lazy {
    getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
}

private var networkCallbackRegistered = false

private val networkCallback =
    object : ConnectivityManager.NetworkCallback() {

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities
        ) {
            if (
                networkCapabilities.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_INTERNET
                ) &&
                networkCapabilities.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_VALIDATED
                )
            ) {
                runOnUiThread {
                    retryPendingLocations()
                }
            }
        }
    }

    private fun securePreferences() =
        EncryptedSharedPreferences.create(
            this,
            "phoneguard_secure_prefs",
            MasterKey.Builder(this)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )


private fun saveLocationForLater(payload: JSONObject): Boolean {
    val savedSuccessfully = synchronized(LocationSync.queueLock) {
        val preferences = securePreferences()

        val existing = preferences.getString(
            "pending_locations",
            "[]"
        )

        val queue = JSONArray(existing)

        val item = JSONObject()
            .put(
                "queue_id",
                java.util.UUID.randomUUID().toString()
            )
            .put("payload", payload)

        queue.put(item)

        preferences.edit()
            .putString("pending_locations", queue.toString())
            .commit()
    }

    if (savedSuccessfully) {
        LocationSync.enqueue(this)
    }

    return savedSuccessfully
}

private fun getPendingLocations(): JSONArray {
    synchronized(LocationSync.queueLock) {
        val saved = securePreferences()
            .getString("pending_locations", "[]")

        return JSONArray(saved)
    }
}







private fun retryPendingLocations() {
    LocationSync.enqueue(this)
}


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(35, 35, 35, 35)
            setBackgroundColor(Color.rgb(12, 18, 30))
        }

        val title = TextView(this).apply {
            text = "PHONEGUARD"
            textSize = 30f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "Your phone. Your security."
            textSize = 16f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }

        enrollmentInput = EditText(this).apply {
            hint = "Enter enrollment code"
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setPadding(16, 12, 16, 12)
        }

        val registerButton = Button(this).apply {
            text = "Register This Device"
            setOnClickListener {
                val code = enrollmentInput.text.toString().trim()

                if (code.isEmpty()) {
                    statusText.text = "Enter the enrollment code first."
                } else {
                    registerDevice(code)
                }
            }
        }

        statusText = TextView(this).apply {
            text = "Device not registered yet."
            textSize = 15f
            setTextColor(Color.YELLOW)
            gravity = Gravity.CENTER
            setPadding(0, 25, 0, 15)
        }

        locationText = TextView(this).apply {
            text = "Your location will appear here."
            textSize = 14f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 15, 0, 20)
        }

        val locationButton = Button(this).apply {
            text = "Send My Current Location"
            setOnClickListener {
                requestLocationPermission()
            }
        }

        layout.addView(title)
        layout.addView(subtitle)

        layout.addView(
            enrollmentInput,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 35
            }
        )

        layout.addView(registerButton)
        layout.addView(statusText)
        layout.addView(locationText)
        layout.addView(locationButton)

        setContentView(layout)

        try {
            if (securePreferences().getString("device_token", null) != null) {
                statusText.text = "This device is already registered."
            }
        } catch (_: Exception) {
            statusText.text = "Secure storage could not be opened."
        }
    }

    private fun registerDevice(enrollmentCode: String) {
        statusText.text = "Registering device..."

        Thread {
            var connection: HttpURLConnection? = null

            try {
                connection = URL("${BuildConfig.API_BASE_URL}/api/devices/register/")
                    .openConnection() as HttpURLConnection

                connection.requestMethod = "POST"
                connection.connectTimeout = 15000
                connection.readTimeout = 15000
                connection.doOutput = true
                connection.setRequestProperty(
                    "Content-Type",
                    "application/json"
                )
                connection.setRequestProperty(
                    "X-Enrollment-Code",
                    enrollmentCode
                )

                val body = JSONObject()
                    .put("name", android.os.Build.MODEL)
                    .put("platform", "android")
                    .toString()

                connection.outputStream.use {
                    it.write(body.toByteArray(Charsets.UTF_8))
                }

                val responseCode = connection.responseCode
                val responseText = (
                    if (responseCode in 200..299) {
                        connection.inputStream
                    } else {
                        connection.errorStream
                    }
                )?.bufferedReader()?.use { it.readText() } ?: ""

                if (responseCode !in 200..299) {
                    throw Exception(
                        "Server returned $responseCode: $responseText"
                    )
                }

                val response = JSONObject(responseText)
                val token = response.getString("device_token")
                val deviceId = response.getString("device_id")

                securePreferences().edit()
                    .putString("device_token", token)
                    .putString("device_id", deviceId)
                    .apply()
                    // Sync any locations saved before registration.
                    LocationSync.enqueue(this)

                runOnUiThread {
                    enrollmentInput.text.clear()
                    statusText.text = "Device registered successfully!"
                    locationText.text =
                        "You can now send this device's location."
                }

            } catch (error: Exception) {
                runOnUiThread {
                    statusText.text =
                        "Registration failed: ${error.localizedMessage}"
                }
            } finally {
                connection?.disconnect()
            }
        }.start()
    }

    private fun requestLocationPermission() {
        val fine = Manifest.permission.ACCESS_FINE_LOCATION
        val coarse = Manifest.permission.ACCESS_COARSE_LOCATION

        if (
            checkSelfPermission(fine) == PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(coarse) == PackageManager.PERMISSION_GRANTED
        ) {
            getCurrentLocation()
        } else {
            requestPermissions(
                arrayOf(fine, coarse),
                LOCATION_PERMISSION_REQUEST
            )
        }
    }

    private fun getCurrentLocation() {
        val token = try {
            securePreferences().getString("device_token", null)
        } catch (_: Exception) {
            null
        }

        if (token.isNullOrBlank()) {
            statusText.text = "Register this device before sending location."
            return
        }

        statusText.text = "Getting your current location..."
        locationText.text = "Please wait."

        val hasFine = checkSelfPermission(
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val hasCoarse = checkSelfPermission(
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) {
            statusText.text = "Location permission is required."
            return
        }

        try {
            val cancellation = CancellationTokenSource()

            locationClient.getCurrentLocation(
                Priority.PRIORITY_HIGH_ACCURACY,
                cancellation.token
            ).addOnSuccessListener { location ->

                if (location != null) {
                    locationText.text =
                        "Latitude: ${location.latitude}\n\n" +
                        "Longitude: ${location.longitude}\n\n" +
                        "Accuracy: ${location.accuracy} metres"

                    uploadLocation(
                        token,
                        location.latitude,
                        location.longitude,
                        location.accuracy
                    )
                } else {
                    statusText.text = "Location unavailable."
                    locationText.text =
                        "Check that the phone's location services are enabled."
                }

            }.addOnFailureListener { error ->
                statusText.text = "Could not retrieve location."
                locationText.text =
                    error.localizedMessage ?: "Unknown error."
            }

        } catch (_: SecurityException) {
            statusText.text = "Location permission error."
        }
    }



private fun uploadLocation(
    token: String,
    latitude: Double,
    longitude: Double,
    accuracy: Float
) {
    statusText.text = "Preparing location update..."

    Thread {
        try {
            val batteryIntent = registerReceiver(
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            )

            val level = batteryIntent?.getIntExtra(
                BatteryManager.EXTRA_LEVEL,
                -1
            ) ?: -1

            val scale = batteryIntent?.getIntExtra(
                BatteryManager.EXTRA_SCALE,
                -1
            ) ?: -1

            val batteryLevel = if (level >= 0 && scale > 0) {
                (level * 100) / scale
            } else {
                null
            }

            val payload = JSONObject()
                .put("latitude", latitude)
                .put("longitude", longitude)
                .put("accuracy_meters", accuracy.toDouble())
                .put("recorded_at", Instant.now().toString())

            if (batteryLevel != null) {
                payload.put("battery_level", batteryLevel)
            }

            // Save first so a failed or interrupted upload
            // cannot lose this location update.
            val saved = saveLocationForLater(payload)

            if (!saved) {
                runOnUiThread {
                    statusText.text = "Could not save location securely. Please try again."
                }
                return@Thread
            }
            val pendingCount = getPendingLocations().length()

            runOnUiThread {
                locationText.text =
                    "Latitude: $latitude\n\n" +
                    "Longitude: $longitude\n\n" +
                    "Accuracy: $accuracy metres\n\n" +
                    "$pendingCount location update(s) waiting to upload."

                statusText.text = "Location saved. Syncing..."
            }


        } catch (error: Exception) {
            runOnUiThread {
                statusText.text =
                    "Could not process location: ${error.localizedMessage}"
            }
        }
    }.start()
}

override fun onStart() {
    super.onStart()

    try {
        if (!networkCallbackRegistered) {
            connectivityManager.registerDefaultNetworkCallback(
                networkCallback
            )

            networkCallbackRegistered = true
        }

        // Retry saved locations whenever PhoneGuard opens.
        retryPendingLocations()

    } catch (error: Exception) {
        statusText.text =
            "Network monitoring error: ${error.localizedMessage}"
    }
}

override fun onStop() {
    if (networkCallbackRegistered) {
        try {
            connectivityManager.unregisterNetworkCallback(
                networkCallback
            )
        } catch (_: Exception) {
            // Ignore an already-unregistered callback.
        }

        networkCallbackRegistered = false
    }

    super.onStop()
}


    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (requestCode == LOCATION_PERMISSION_REQUEST) {
            val granted = grantResults.any {
                it == PackageManager.PERMISSION_GRANTED
            }

            if (granted) {
                getCurrentLocation()
            } else {
                statusText.text = "Location permission denied."
            }
        }
    }
}
