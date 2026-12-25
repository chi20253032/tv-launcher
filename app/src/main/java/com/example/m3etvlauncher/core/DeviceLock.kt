package com.example.m3etvlauncher.core

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal

/** Asks for the phone's own lock: fingerprint, face, PIN or pattern. The app never sees or stores any of them. */
object DeviceLock {
    fun available(ctx: Context) = ctx.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    /** Older Android answers through the activity's result; set by MainActivity. */
    var confirmCredential: ((android.content.Intent, (Boolean) -> Unit) -> Unit)? = null

    fun ask(a: Activity, title: String, onResult: (Boolean) -> Unit) {
        if (!available(a)) return onResult(false)
        if (Build.VERSION.SDK_INT >= 30) {
            BiometricPrompt.Builder(a).setTitle(tr(title))
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL).build()
                .authenticate(CancellationSignal(), a.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult?) = onResult(true)
                    override fun onAuthenticationError(code: Int, msg: CharSequence?) = onResult(false)
                })
        } else {
            @Suppress("DEPRECATION") val i = a.getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent(tr(title), null)
            val f = confirmCredential
            if (i == null || f == null) onResult(false) else f(i, onResult)
        }
    }
}
