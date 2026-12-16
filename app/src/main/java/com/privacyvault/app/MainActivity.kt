package com.privacyvault.app

import android.os.Bundle
import android.view.WindowManager
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.activity.compose.setContent
import com.privacyvault.app.di.AppContainer
import com.privacyvault.app.logic.ShakeSensitivity
import com.privacyvault.app.security.ShakeDetector
import com.privacyvault.app.ui.auth.CalculatorScreen
import com.privacyvault.app.ui.auth.LockScreen
import com.privacyvault.app.ui.auth.SetupScreen
import com.privacyvault.app.ui.navigation.VaultNavHost
import com.privacyvault.app.ui.theme.HidexTheme
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private lateinit var container: AppContainer
    private lateinit var shake: ShakeDetector
    private var resumed = false
    private var shakeWanted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        container = (application as VaultApp).container
        // Screenshot / screen-recording / recent-apps thumbnail prevention (can be switched off in Settings).
        applySecure(container.prefs.screenshotBlock.value)
        shake = ShakeDetector(this) { if (!container.session.shakeSuspended) container.session.lock() }

        lifecycleScope.launch {
            container.prefs.screenshotBlock.collect { applySecure(it) }
        }

        // Shake-to-lock follows the setting live (the old version only started it on the next app resume).
        lifecycleScope.launch {
            combine(container.prefs.shake, container.prefs.shakeSensitivity, container.session.unlocked) { on, sens, unlocked ->
                Triple(on, sens, unlocked)
            }.collect { (on, sens, unlocked) ->
                shake.sensitivity = ShakeSensitivity.fromOrdinal(sens)
                shakeWanted = on && unlocked
                if (resumed && shakeWanted) shake.start() else shake.stop()
            }
        }

        // Purge Bin items older than 30 days each time the vault is unlocked.
        lifecycleScope.launch {
            container.session.unlocked.collect { if (it) container.repo.purgeExpired() }
        }

        setContent {
            val mode by container.prefs.themeMode.collectAsStateWithLifecycle()
            HidexTheme(mode) { AppRoot(container) }
        }
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        container.session.onActivityResume()
        if (shakeWanted) shake.start()
    }

    override fun onPause() {
        super.onPause()
        resumed = false
        shake.stop()
        // Auto-lock the moment the app is minimized.
        container.session.onActivityPause(isChangingConfigurations)
    }
}

private fun MainActivity.applySecure(block: Boolean) {
    if (block) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
}

@Composable
private fun AppRoot(c: AppContainer) {
    val setupDone by c.prefs.setupDone.collectAsStateWithLifecycle()
    val unlocked by c.session.unlocked.collectAsStateWithLifecycle()
    val disguise by c.prefs.disguise.collectAsStateWithLifecycle()

    val state = when {
        !setupDone -> 0
        !unlocked -> if (disguise) 1 else 2
        else -> 3
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Crossfade(targetState = state, label = "root") {
            when (it) {
                0 -> SetupScreen()
                1 -> CalculatorScreen()
                2 -> LockScreen()
                else -> VaultNavHost()
            }
        }
    }
}
