package com.example.gpstrackingapp

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.gpstrackingapp.ui.theme.GPSTrackingAppTheme
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.google.accompanist.permissions.shouldShowRationale
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.Circle

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GPSTrackingAppTheme() {
                AppRoot()
            }
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)
@Composable
fun AppRoot() {
    var statusText by remember { mutableStateOf("Waiting for permission…") }
    var locationText by remember { mutableStateOf("Location unknown") }

    var currentLat by remember { mutableStateOf(40.7128) }
    var currentLng by remember { mutableStateOf(-74.0060) }
    val context = LocalContext.current
    val fusedClient = remember {
        LocationServices.getFusedLocationProviderClient(context)
    }
    val locationRequest = remember {
        LocationRequest.create().apply {
            interval = 5_000
            fastestInterval = 1_000
            priority = Priority.PRIORITY_HIGH_ACCURACY
        }
    }

    val geofence = Geofence.Builder()
        .setRequestId("TestGeofence")
        .setCircularRegion(
            40.7128, // latitude
            -74.0060, // longitude
            100f // radius in meters
        )
        .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT)
        .setExpirationDuration(Geofence.NEVER_EXPIRE)
        .build()

    val geofencingRequest = GeofencingRequest.Builder()
        .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
        .addGeofence(geofence)
        .build()

    val geofencePendingIntent: PendingIntent by lazy {
        val intent = Intent(context, GeofenceReceiver::class.java)
        PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
    }


    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(
            LatLng(currentLat, currentLng),
            15f // zoom level
        )
    }

    val locationCallback = remember {
        object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation
                if (loc != null) {
                    currentLat = loc.latitude
                    currentLng = loc.longitude
                    locationText = "Lat: ${loc.latitude}, Lng: ${loc.longitude}"
                    Log.d("LocationTracker", "Update: ${loc.latitude}, ${loc.longitude}")
                }
            }
        }
    }

    val permissionState = rememberPermissionState(
        android.Manifest.permission.ACCESS_FINE_LOCATION
    )

    LaunchedEffect(permissionState.status) @androidx.annotation.RequiresPermission(allOf = [android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION]) {
        if (permissionState.status.isGranted) {
            fusedClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) {
                    locationText = "Lat: ${loc.latitude}, Lng: ${loc.longitude}"
                }
            }
        }

        val geofencingClient = LocationServices.getGeofencingClient(context)
        if (ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            geofencingClient.addGeofences(
                geofencingRequest,
                geofencePendingIntent
            ).addOnSuccessListener {
                Log.d("Geofence", "Geofence added successfully")
            }.addOnFailureListener { e ->
                Log.e("Geofence", "Failed to add geofence: ${e.message}")
            }
        } else {
            Log.w("Geofence", "Location permission not granted, cannot add geofence")
        }
    }

    DisposableEffect(permissionState.status) {
        if (permissionState.status.isGranted &&
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            statusText = "Location permission granted"

            // Start continuous updates
            fusedClient.requestLocationUpdates(
                locationRequest,
                locationCallback,
                Looper.getMainLooper()
            )
        } else if (permissionState.status.shouldShowRationale) {
            statusText = "Location permission is needed to track your location."
        } else {
            statusText = "Location permission denied permanently. Go to Settings to enable."
        }

        onDispose {
            fusedClient.removeLocationUpdates(locationCallback)
        }
    }


    Box(modifier = Modifier.fillMaxSize()) {

        if (permissionState.status.isGranted) {
            // Map only shows once permission is granted
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState
            ) {
                Marker(
                    state = MarkerState(LatLng(currentLat, currentLng)),
                    title = "You are here"
                )

                Marker(
                    state = MarkerState(LatLng(currentLat, currentLng)),
                    title = "You are here"
                )

                // Draw geofence circle
                Circle(
                    center = LatLng(40.7128, -74.0060),
                    radius = 300.0,
                    strokeColor = Color.Red,
                    fillColor = Color(0x30FF0000), // semi-transparent
                    strokeWidth = 3f
                )
            }
        } else {
            // Permission request overlay
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = statusText)
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = { permissionState.launchPermissionRequest() }) {
                    Text("Request Location Permission")
                }
            }
        }
    }
}
