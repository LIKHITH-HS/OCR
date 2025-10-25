package com.satyadarshini.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import android.content.Intent
import com.satyadarshini.app.ui.onboarding.OnboardingScreen
import com.satyadarshini.app.ui.home.HomeScreen
import com.satyadarshini.app.ui.permissions.PermissionProgressScreen
import com.satyadarshini.app.utils.PermissionHelper

@Composable
fun AppNavHost(
    navController: NavHostController,
    onOnboardingFinished: () -> Unit,
) {
    NavHost(
        navController = navController,
        startDestination = NavRoutes.Onboarding1
    ) {
        composable(NavRoutes.Onboarding1) {
            OnboardingScreen(
                title = "Assistive Overlay",
                subtitle = "A floating button like AssistiveTouch for quick access",
                page = 1,
                total = 3,
                onNext = { navController.navigate(NavRoutes.Onboarding2) },
                onSkip = onOnboardingFinished,
                isLast = false
            )
        }
        composable(NavRoutes.Onboarding2) {
            OnboardingScreen(
                title = "Smart Verification",
                subtitle = "Verify News, Ads, Companies, and URLs with one tap",
                page = 2,
                total = 3,
                onNext = { navController.navigate(NavRoutes.Onboarding3) },
                onSkip = onOnboardingFinished,
                isLast = false
            )
        }
        composable(NavRoutes.Onboarding3) {
            OnboardingScreen(
                title = "Private & Helpful",
                subtitle = "We respect your privacy. Enable overlay permission to begin.",
                page = 3,
                total = 3,
                onNext = { navController.navigate(NavRoutes.PermissionProgress) },
                onSkip = { navController.navigate(NavRoutes.PermissionProgress) },
                isLast = true
            )
        }
        composable(NavRoutes.PermissionProgress) {
            val context = LocalContext.current
            val lifecycleOwner = LocalLifecycleOwner.current
            var isOverlayGranted by remember { mutableStateOf(false) }
            var isAccessibilityGranted by remember { mutableStateOf(false) }
            var currentStep by remember { mutableIntStateOf(1) }
            val totalSteps = 2

            // Function to check and update permissions
            fun checkPermissions() {
                try {
                    isOverlayGranted = PermissionHelper.hasOverlayPermission(context)
                    isAccessibilityGranted = PermissionHelper.hasAccessibilityPermission(context)
                    currentStep = when {
                        isOverlayGranted && !isAccessibilityGranted -> 2
                        else -> 1
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            // Check permissions on composition
            LaunchedEffect(Unit) {
                checkPermissions()
            }

            // Listen for lifecycle events to recheck permissions when returning from settings
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> {
                            // Small delay to ensure system has updated permission state
                            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                checkPermissions()
                            }, 300)
                        }
                        else -> {}
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            PermissionProgressScreen(
                currentStep = currentStep,
                totalSteps = totalSteps,
                isOverlayPermissionGranted = isOverlayGranted,
                isAccessibilityPermissionGranted = isAccessibilityGranted,
                onRequestOverlayPermission = {
                    PermissionHelper.requestOverlayPermission(context)
                },
                onRequestAccessibilityPermission = {
                    PermissionHelper.requestAccessibilityPermission(context)
                },
                onContinueToHome = {
                    onOnboardingFinished()
                    navController.navigate(NavRoutes.Home) {
                        popUpTo(0)
                    }
                }
            )
        }
        composable(NavRoutes.Home) {
            HomeScreen()
        }
    }
}
