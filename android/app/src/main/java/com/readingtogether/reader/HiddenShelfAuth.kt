package com.readingtogether.reader

import android.app.Activity
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.PowerManager
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.readingtogether.reader.data.ReaderViewModel

/** A successful system challenge opens exactly one shelf visit. No credential or
 * authorization flag is stored in saved instance state or preferences. */
@Suppress("DEPRECATION")
@Composable
internal fun rememberShelfFilter(viewModel: ReaderViewModel, unlocked: Boolean): (String) -> Unit {
    val activity = LocalActivity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var challenge by remember { mutableStateOf<CancellationSignal?>(null) }
    val credential = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (challenge != null && it.resultCode == Activity.RESULT_OK) viewModel.unlockHiddenShelf()
        challenge = null
    }
    DisposableEffect(lifecycle, activity) {
        fun cancel() {
            val pending = challenge
            challenge = null
            pending?.cancel()
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                // Legacy confirmation launches another Activity, which stops ours.
                if (Build.VERSION.SDK_INT >= 29) cancel()
                val asleep = activity?.getSystemService(PowerManager::class.java)?.isInteractive == false
                viewModel.onShelfStopped(asleep)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); cancel(); viewModel.lockHiddenShelf() }
    }
    DisposableEffect(activity, unlocked) {
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        val window = activity?.window
        val protect = unlocked && window != null && window.attributes.flags and flag == 0
        if (protect) window?.addFlags(flag)
        onDispose { if (protect) window?.clearFlags(flag) }
    }
    return select@{ filter ->
        if (filter != "hidden") {
            challenge?.cancel()
            challenge = null
            viewModel.setShelfFilter(filter)
            return@select
        }
        if (unlocked || challenge != null || activity == null) return@select
        val keyguard = activity.getSystemService(KeyguardManager::class.java)
        if (keyguard?.isDeviceSecure != true) {
            viewModel.showToast("请先在系统设置中设置锁屏密码，再解锁隐藏书架")
            return@select
        }
        val signal = CancellationSignal()
        challenge = signal
        try {
            val title = "解锁隐藏书架"
            if (Build.VERSION.SDK_INT >= 29) {
                val prompt = BiometricPrompt.Builder(activity).setTitle(title)
                if (Build.VERSION.SDK_INT >= 30) {
                    prompt.setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL)
                } else prompt.setDeviceCredentialAllowed(true)
                prompt.build().authenticate(signal, activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        if (challenge !== signal) return
                        challenge = null
                        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) viewModel.unlockHiddenShelf()
                    }
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (challenge !== signal) return
                        challenge = null
                        if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED &&
                            errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED) viewModel.showToast(errString.toString())
                    }
                })
            } else {
                credential.launch(checkNotNull(keyguard.createConfirmDeviceCredentialIntent(title, null)))
            }
        } catch (_: RuntimeException) {
            challenge = null
            viewModel.showToast("无法启动系统验证，请检查锁屏设置")
        }
    }
}
