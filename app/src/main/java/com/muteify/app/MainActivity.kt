package com.muteify.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muteify.app.core.common.AppLocale
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.MuteifyTheme
import com.muteify.app.data.local.UserPreferences
import com.muteify.app.feature.onboarding.OnboardingScreen
import com.muteify.app.feature.update.UpdateDialog
import com.muteify.app.navigation.MuteifyApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(AppLocale.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Back on the first screen sends the app to the background instead of closing it, so
        // the player (which lives in this activity) keeps playing. Screens with a back stack
        // register their own callbacks later, which take priority over this one.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                moveTaskToBack(true)
            }
        })

        val container = (application as MuteifyApplication).container
        val preferencesRepository = container.preferences
        var preferencesLoaded = false
        splash.setKeepOnScreenCondition { !preferencesLoaded }

        setContent {
            val preferences: UserPreferences? by preferencesRepository.preferences
                .collectAsStateWithLifecycle(initialValue = null)
            val scope = rememberCoroutineScope()
            MuteifyTheme {
                Surface(Modifier.fillMaxSize(), color = MuteifyColors.Background, contentColor = MuteifyColors.TextPrimary) {
                    val prefs = preferences ?: return@Surface
                    preferencesLoaded = true
                    if (prefs.onboardingDone) {
                        MuteifyApp()
                        UpdateDialog()
                    } else {
                        OnboardingScreen(
                            onFinish = { name -> scope.launch { preferencesRepository.completeOnboarding(name) } },
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Every return to the app, not only a cold start: playback keeps the process alive.
        (application as MuteifyApplication).container.updater.checkIfDue()
    }

    override fun onStop() {
        super.onStop()
        // A downloaded update installs while nobody is looking and nothing is playing.
        if (!isChangingConfigurations) (application as MuteifyApplication).container.updater.onAppBackgrounded()
    }
}
