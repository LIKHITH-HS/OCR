package com.satyadarshini.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.navigation.compose.rememberNavController
import com.satyadarshini.app.ui.navigation.AppNavHost
import com.satyadarshini.app.ui.navigation.NavRoutes
import com.satyadarshini.app.ui.theme.SatyadarshiniTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Android 12+ SplashScreen API
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)

        setContent {
            SatyadarshiniTheme {
                Surface {
                    val navController = rememberNavController()
                    var isFirstLaunch by remember { mutableStateOf(true) }

                    LaunchedEffect(Unit) {
                        // Very simple first-launch check via SharedPreferences
                        val prefs = getSharedPreferences("onboarding", MODE_PRIVATE)
                        val seen = prefs.getBoolean("seen", false)
                        isFirstLaunch = !seen
                        // Keep splash only briefly if needed
                        splash.setKeepOnScreenCondition { false }
                        if (!isFirstLaunch) {
                            navController.navigate(NavRoutes.Home) {
                                popUpTo(0)
                            }
                        }
                    }

                    AppNavHost(
                        navController = navController,
                        onOnboardingFinished = {
                            getSharedPreferences("onboarding", MODE_PRIVATE)
                                .edit().putBoolean("seen", true).apply()
                            navController.navigate(NavRoutes.Home) {
                                popUpTo(0)
                            }
                        }
                    )
                }
            }
        }
    }
}
