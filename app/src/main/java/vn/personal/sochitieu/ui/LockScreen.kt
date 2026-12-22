package vn.personal.sochitieu.ui

import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun canUseBiometric(activity: FragmentActivity) = Build.VERSION.SDK_INT >= 28 &&
    BiometricManager.from(activity).canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

fun askBiometric(activity: FragmentActivity, onSuccess: () -> Unit) {
    val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
    }
    BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(
        BiometricPrompt.PromptInfo.Builder().setTitle("Mở khóa Sổ Chi Tiêu").setNegativeButtonText("Dùng mã PIN")
            .setAllowedAuthenticators(BIOMETRIC_WEAK).build(),
    )
}

@Composable
fun LockScreen(activity: FragmentActivity, onUnlock: () -> Unit) {
    val settings = rememberContainer().settings
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val biometric = settings.biometricEnabled && canUseBiometric(activity)

    LaunchedEffect(Unit) { if (biometric) askBiometric(activity, onUnlock) }
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Nhập mã PIN", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(
                pin, { pin = digitsOnly(it); error = null }, singleLine = true, label = { Text("Mã PIN") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                isError = error != null, supportingText = error?.let { { Text(it) } },
            )
            Button(enabled = pin.length >= 4 && !checking, onClick = {
                checking = true
                scope.launch {
                    val ok = withContext(Dispatchers.Default) { settings.checkPin(pin) }
                    checking = false
                    if (ok) onUnlock() else {
                        val wait = settings.pinWaitMs()
                        error = if (wait > 0) "Sai nhiều lần. Thử lại sau ${wait / 1000 + 1} giây." else "Mã PIN không đúng."
                        pin = ""
                    }
                }
            }) { Text("Mở khóa") }
            if (biometric) TextButton(onClick = { askBiometric(activity, onUnlock) }) { Text("Dùng vân tay") }
        }
    }
}
