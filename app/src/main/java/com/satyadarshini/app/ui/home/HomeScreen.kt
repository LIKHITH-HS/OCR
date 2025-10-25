package com.satyadarshini.app.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.satyadarshini.app.services.OverlayService
import com.satyadarshini.app.utils.PermissionHelper
import com.satyadarshini.app.utils.NotificationHelper
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.widget.Toast
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember { context.getSharedPreferences("overlay_flow", android.content.Context.MODE_PRIVATE) }
    var notifPermissionGranted by remember { mutableStateOf(
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    ) }
    var pendingStart by remember {
        mutableStateOf(prefs.getBoolean("pending_start", false))
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            notifPermissionGranted = granted || Build.VERSION.SDK_INT < 33
            if (granted) {
                // Start overlay now that we have permission
                if (PermissionHelper.hasOverlayPermission(context)) {
                    val canPost = NotificationHelper.canPostNotifications(context)
                    if (canPost) {
                        OverlayService.startService(context)
                        pendingStart = false
                        prefs.edit().putBoolean("pending_start", false).apply()
                    } else {
                        Toast.makeText(context, "Enable notifications for the app", Toast.LENGTH_SHORT).show()
                        NotificationHelper.openAppNotificationSettings(context)
                    }
                }
            } else {
                Toast.makeText(context, "Notification permission denied", Toast.LENGTH_SHORT).show()
            }
        }
    )

    // Observe lifecycle to handle return from overlay permission screen
    DisposableEffect(lifecycleOwner, pendingStart, notifPermissionGranted) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && (pendingStart || prefs.getBoolean("pending_start", false))) {
                pendingStart = true
                val hasOverlay = PermissionHelper.hasOverlayPermission(context)
                val hasNotif = Build.VERSION.SDK_INT < 33 || NotificationHelper.canPostNotifications(context)
                if (hasOverlay && hasNotif) {
                    OverlayService.startService(context)
                    pendingStart = false
                    prefs.edit().putBoolean("pending_start", false).apply()
                } else if (hasOverlay && Build.VERSION.SDK_INT >= 33 && !NotificationHelper.canPostNotifications(context)) {
                    // Request notifications now if overlay was granted
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
        val lifecycle = lifecycleOwner.lifecycle
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Satyadarshini",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        
        Text(
            text = "Your Verification Assistant",
            fontSize = 18.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom = 32.dp)
        )
        
        Button(
            onClick = {
                if (!PermissionHelper.hasOverlayPermission(context)) {
                    pendingStart = true
                    prefs.edit().putBoolean("pending_start", true).apply()
                    PermissionHelper.requestOverlayPermission(context)
                    return@Button
                }

                if (Build.VERSION.SDK_INT >= 33 && !NotificationHelper.canPostNotifications(context)) {
                    pendingStart = true
                    prefs.edit().putBoolean("pending_start", true).apply()
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    // Final guard: if notifications disabled by user, open settings
                    if (Build.VERSION.SDK_INT >= 26 && !NotificationHelper.canPostNotifications(context)) {
                        Toast.makeText(context, "Enable notifications for the app", Toast.LENGTH_SHORT).show()
                        NotificationHelper.openAppNotificationSettings(context)
                    } else {
                        OverlayService.startService(context)
                        pendingStart = false
                        prefs.edit().putBoolean("pending_start", false).apply()
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            Text(
                text = "Start Overlay",
                fontSize = 16.sp
            )
        }

        OutlinedButton(
            onClick = { OverlayService.stopService(context) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            Text(
                text = "Stop Overlay",
                fontSize = 16.sp
            )
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        Text(
            text = "Tap the button above to start the overlay service manually.",
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

