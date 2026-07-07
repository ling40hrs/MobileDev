package com.example.devicefeaturedemo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.devicefeaturedemo.databinding.ActivityMainBinding
import java.io.File

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var binding: ActivityMainBinding
    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null
    private var isSensorListening = false
    private var photoUri: Uri? = null
    private var currentLocation: Location? = null

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCamera()
        } else {
            showPermissionRationale("Camera", Manifest.permission.CAMERA, ::launchCamera)
        }
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            getLocation()
        } else {
            showPermissionRationale("Location", Manifest.permission.ACCESS_FINE_LOCATION, ::getLocation)
        }
    }

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            binding.imgPhoto.setImageURI(photoUri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        if (accelerometer == null) {
            binding.btnReadSensor.isEnabled = false
            binding.btnReadSensor.text = getString(R.string.no_accelerometer)
        }

        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
            binding.btnCapturePhoto.isEnabled = false
            binding.btnCapturePhoto.text = getString(R.string.no_camera)
        }

        binding.btnCapturePhoto.setOnClickListener { checkCameraPermission() }
        binding.btnGetLocation.setOnClickListener { checkLocationPermission() }
        binding.btnReadSensor.setOnClickListener { toggleSensor() }
    }

    override fun onResume() {
        super.onResume()
        if (isSensorListening) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    override fun onPause() {
        super.onPause()
        if (isSensorListening) {
            sensorManager.unregisterListener(this)
        }
    }

    // ── Camera ──────────────────────────────────────────────────────

    private fun checkCameraPermission() {
        when {
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED -> {
                launchCamera()
            }
            shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) -> {
                showPermissionRationale("Camera", Manifest.permission.CAMERA, ::launchCamera)
            }
            else -> cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun launchCamera() {
        val photoFile = File.createTempFile("photo_", ".jpg", cacheDir)
        photoUri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", photoFile)
        takePictureLauncher.launch(photoUri!!)
    }

    // ── GPS / Location ──────────────────────────────────────────────

    private fun checkLocationPermission() {
        when {
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED -> {
                getLocation()
            }
            shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION) -> {
                showPermissionRationale("Location", Manifest.permission.ACCESS_FINE_LOCATION, ::getLocation)
            }
            else -> locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    private fun getLocation() {
        val locationManager = getSystemService(LOCATION_SERVICE) as LocationManager

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                currentLocation = location
                binding.tvLatitude.text = "Latitude: ${location.latitude}"
                binding.tvLongitude.text = "Longitude: ${location.longitude}"
                locationManager.removeUpdates(this)
            }

            @Deprecated("Deprecated in API")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        val lastKnown = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            ?: locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)

        if (lastKnown != null) {
            currentLocation = lastKnown
            binding.tvLatitude.text = "Latitude: ${lastKnown.latitude}"
            binding.tvLongitude.text = "Longitude: ${lastKnown.longitude}"
        } else {
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                0L,
                0f,
                listener,
                mainLooper
            )
            binding.tvLatitude.text = "Latitude: acquiring..."
            binding.tvLongitude.text = "Longitude: acquiring..."
        }
    }

    // ── Accelerometer Sensor ────────────────────────────────────────

    private fun toggleSensor() {
        if (isSensorListening) {
            sensorManager.unregisterListener(this)
            isSensorListening = false
            binding.btnReadSensor.text = getString(R.string.btn_read_sensor)
        } else {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_NORMAL)
            isSensorListening = true
            binding.btnReadSensor.text = getString(R.string.btn_stop_sensor)
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val values = event.values
        binding.tvAccelX.text = "X: %.4f m/s²".format(values[0])
        binding.tvAccelY.text = "Y: %.4f m/s²".format(values[1])
        binding.tvAccelZ.text = "Z: %.4f m/s²".format(values[2])
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    // ── Permission Helpers ──────────────────────────────────────────

    private fun showPermissionRationale(feature: String, permission: String, onGrant: () -> Unit) {
        AlertDialog.Builder(this)
            .setTitle("${feature} Permission Required")
            .setMessage(
                if (feature == "Camera") getString(R.string.permission_rationale_camera)
                else getString(R.string.permission_rationale_location)
            )
            .setPositiveButton("Grant") { _, _ ->
                cameraPermissionLauncher.launch(permission)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
