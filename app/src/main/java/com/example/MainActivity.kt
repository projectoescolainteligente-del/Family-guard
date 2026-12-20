package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import com.example.auth.attemptAutoSignIn
import com.example.data.local.AppPreferences
import com.example.data.model.UserRole
import com.example.security.configureAppCheck
import com.example.ui.FamilyGuardRoot
import com.example.ui.theme.FamilyGuardTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Mandatory Firebase App Check wiring with launch intent before any UI/ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val preferences = AppPreferences(applicationContext)

        setContent {
            val prefs by preferences.prefsFlow.collectAsState(
                initial = com.example.data.local.LocalPrefsState()
            )
            var autoSignInChecked by remember { mutableStateOf(Firebase.auth.currentUser != null) }

            LaunchedEffect(Unit) {
                if (!autoSignInChecked) {
                    // Let the first Compose frame render and commit its surface before Play Services IPC.
                    withFrameNanos { }
                    delay(200)
                    val credentialManager = CredentialManager.create(this@MainActivity)
                    attemptAutoSignIn(
                        context = this@MainActivity,
                        credentialManager = credentialManager,
                        onAuthSuccess = { autoSignInChecked = true },
                        onUnauthenticated = { autoSignInChecked = true },
                        scope = this
                    )
                }
            }

            FamilyGuardTheme(darkTheme = prefs.darkThemeEnabled) {
                FamilyGuardRoot(
                    preferences = preferences,
                    initialRole = UserRole.fromRaw(prefs.selectedRole)
                )
            }
        }
    }
}
