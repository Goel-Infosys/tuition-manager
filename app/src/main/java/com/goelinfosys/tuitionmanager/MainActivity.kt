package com.goelinfosys.tuitionmanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.goelinfosys.tuitionmanager.feature.setup.SetupScreen
import com.goelinfosys.tuitionmanager.ui.AppViewModel
import com.goelinfosys.tuitionmanager.ui.nav.AppNav
import com.goelinfosys.tuitionmanager.ui.theme.TuitionTheme
import com.goelinfosys.tuitionmanager.work.ClassTimeService
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Keep the splash until settings and data are read, so the first frame is the real screen.
        splash.setKeepOnScreenCondition { vm.settings.value == null || vm.snapshot.value == null }
        // E9: a notification tap opens its screen once; turning the phone does not open it again.
        if (savedInstanceState == null) vm.openRoute(intent.getStringExtra(EXTRA_ROUTE))
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val snap by vm.snapshot.collectAsStateWithLifecycle()
            val s = settings ?: return@setContent
            val data = snap ?: return@setContent
            TuitionTheme(s.palette, s.darkMode) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    Crossfade(s.setupDone, label = "setup") { done ->
                        if (done) AppNav(vm, data, s) else SetupScreen(vm, s)
                    }
                }
            }
        }
    }

    /** BR-39: opening the app near a class starts recording its times, whatever the battery setting. */
    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { ClassTimeService.startIfNeeded(application as TuitionApp) }
    }

    /** E9: a notification tapped while the app is already open. */
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        vm.openRoute(intent.getStringExtra(EXTRA_ROUTE))
    }

    companion object {
        const val EXTRA_ROUTE = "route"
    }
}
