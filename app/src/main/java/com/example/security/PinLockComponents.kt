package com.example.security

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.launch

@Composable
fun AppLockVaultScreen(
    biometricEnabled: Boolean,
    title: String = "NovaRead Pro Locked",
    subtitle: String = "Enter your 4-digit PIN to unlock your library",
    onVerifyPin: suspend (String) -> Boolean,
    onUnlocked: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val biometricReady = remember(context) {
        BiometricHelper.checkAvailability(context) == BiometricAvailability.READY
    }
    val canUseBiometric = biometricEnabled && biometricReady && activity != null
    val scope = rememberCoroutineScope()

    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun launchBiometric() {
        if (activity != null && biometricEnabled && biometricReady) {
            BiometricHelper.authenticate(
                activity = activity,
                title = title,
                subtitle = "Use your fingerprint to unlock",
                negativeButtonText = "Use PIN",
                onSuccess = onUnlocked,
                onErrorOrCancel = { /* Fall back seamlessly to PIN keypad */ }
            )
        }
    }

    LaunchedEffect(canUseBiometric) {
        if (canUseBiometric) {
            launchBiometric()
        }
    }

    Surface(
        color = Color(0xFF0E131F),
        contentColor = Color(0xFFFBF7EE),
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1A233A))
                    .border(1.5.dp, Color(0xFFE8B86D), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Locked",
                    tint = Color(0xFFE8B86D),
                    modifier = Modifier.size(34.dp)
                )
            }

            Spacer(Modifier.height(18.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                text = errorMsg ?: subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = if (errorMsg != null) Color(0xFFEF9A9A) else Color(0xFF9AA3B5),
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(26.dp))
            PinDotsIndicator(pinLength = pin.length, totalDots = 4, isError = errorMsg != null)
            Spacer(Modifier.height(30.dp))

            PinNumericKeypad(
                showBiometricButton = canUseBiometric,
                onDigit = { digit ->
                    if (pin.length < 4) {
                        errorMsg = null
                        val next = pin + digit
                        pin = next
                        if (next.length == 4) {
                            scope.launch {
                                if (onVerifyPin(next)) {
                                    onUnlocked()
                                } else {
                                    errorMsg = "Incorrect PIN. Try again."
                                    pin = ""
                                }
                            }
                        }
                    }
                },
                onBackspace = {
                    if (pin.isNotEmpty()) {
                        pin = pin.dropLast(1)
                        errorMsg = null
                    }
                },
                onBiometricClick = { launchBiometric() }
            )
        }
    }
}

@Composable
fun ShelfUnlockDialog(
    shelfName: String,
    biometricEnabled: Boolean,
    onVerifyPin: suspend (String) -> Boolean,
    onUnlocked: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val biometricReady = remember(context) {
        BiometricHelper.checkAvailability(context) == BiometricAvailability.READY
    }
    val canUseBiometric = biometricEnabled && biometricReady && activity != null
    val scope = rememberCoroutineScope()

    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun launchBiometric() {
        if (activity != null && biometricEnabled && biometricReady) {
            BiometricHelper.authenticate(
                activity = activity,
                title = "Unlock \"$shelfName\" Shelf",
                subtitle = "Authenticate to view private books",
                negativeButtonText = "Use PIN",
                onSuccess = onUnlocked,
                onErrorOrCancel = { }
            )
        }
    }

    LaunchedEffect(canUseBiometric) {
        if (canUseBiometric) launchBiometric()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.width(8.dp))
                Text("Private Shelf: $shelfName")
            }
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = errorMsg ?: "Enter your 4-digit PIN to open this shelf",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (errorMsg != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(16.dp))
                PinDotsIndicator(pinLength = pin.length, totalDots = 4, isError = errorMsg != null, darkSurface = false)
                Spacer(Modifier.height(18.dp))
                PinNumericKeypad(
                    showBiometricButton = canUseBiometric,
                    darkSurface = false,
                    onDigit = { digit ->
                        if (pin.length < 4) {
                            errorMsg = null
                            val next = pin + digit
                            pin = next
                            if (next.length == 4) {
                                scope.launch {
                                    if (onVerifyPin(next)) {
                                        onUnlocked()
                                    } else {
                                        errorMsg = "Incorrect PIN"
                                        pin = ""
                                    }
                                }
                            }
                        }
                    },
                    onBackspace = {
                        if (pin.isNotEmpty()) {
                            pin = pin.dropLast(1)
                            errorMsg = null
                        }
                    },
                    onBiometricClick = { launchBiometric() }
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun PinSetupDialog(
    isChangingExisting: Boolean,
    onDismiss: () -> Unit,
    onPinConfirmed: (String) -> Unit
) {
    var step by remember { mutableStateOf(1) }
    var firstPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val activePin = if (step == 1) firstPin else confirmPin

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when {
                    step == 1 && isChangingExisting -> "Set New 4-Digit PIN"
                    step == 1 -> "Create 4-Digit PIN"
                    else -> "Confirm 4-Digit PIN"
                }
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = errorMsg ?: if (step == 1) "Choose a 4-digit PIN for your library vault" else "Re-enter your 4-digit PIN to confirm",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (errorMsg != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(16.dp))
                PinDotsIndicator(pinLength = activePin.length, totalDots = 4, isError = errorMsg != null, darkSurface = false)
                Spacer(Modifier.height(18.dp))
                PinNumericKeypad(
                    showBiometricButton = false,
                    darkSurface = false,
                    onDigit = { digit ->
                        errorMsg = null
                        if (step == 1 && firstPin.length < 4) {
                            firstPin += digit
                            if (firstPin.length == 4) {
                                step = 2
                            }
                        } else if (step == 2 && confirmPin.length < 4) {
                            confirmPin += digit
                            if (confirmPin.length == 4) {
                                if (confirmPin == firstPin) {
                                    onPinConfirmed(confirmPin)
                                } else {
                                    errorMsg = "PINs did not match. Try again."
                                    firstPin = ""
                                    confirmPin = ""
                                    step = 1
                                }
                            }
                        }
                    },
                    onBackspace = {
                        errorMsg = null
                        if (step == 1 && firstPin.isNotEmpty()) {
                            firstPin = firstPin.dropLast(1)
                        } else if (step == 2 && confirmPin.isNotEmpty()) {
                            confirmPin = confirmPin.dropLast(1)
                        }
                    },
                    onBiometricClick = {}
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun PinDotsIndicator(
    pinLength: Int,
    totalDots: Int,
    isError: Boolean,
    darkSurface: Boolean = true
) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        repeat(totalDots) { idx ->
            val filled = idx < pinLength
            val dotColor by animateColorAsState(
                targetValue = when {
                    isError -> Color(0xFFEF5350)
                    filled -> Color(0xFFE8B86D)
                    darkSurface -> Color(0xFF2B354D)
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                },
                label = "pinDot"
            )
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(
                        width = 1.dp,
                        color = if (filled) Color(0xFFE8B86D) else Color(0x559AA3B5),
                        shape = CircleShape
                    )
            )
        }
    }
}

@Composable
private fun PinNumericKeypad(
    showBiometricButton: Boolean,
    darkSurface: Boolean = true,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onBiometricClick: () -> Unit
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9")
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { digit ->
                    KeypadButton(label = digit, darkSurface = darkSurface, onClick = { onDigit(digit) })
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showBiometricButton) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(if (darkSurface) Color(0xFF1A233A) else MaterialTheme.colorScheme.secondaryContainer)
                        .clickable(onClick = onBiometricClick)
                        .testTag("pin_biometric_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Fingerprint,
                        contentDescription = "Unlock with fingerprint",
                        tint = Color(0xFFE8B86D),
                        modifier = Modifier.size(30.dp)
                    )
                }
            } else {
                Spacer(Modifier.size(64.dp))
            }
            KeypadButton(label = "0", darkSurface = darkSurface, onClick = { onDigit("0") })
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBackspace)
                    .testTag("pin_backspace_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Backspace",
                    tint = if (darkSurface) Color(0xFFD2C9B8) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun KeypadButton(
    label: String,
    darkSurface: Boolean,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(if (darkSurface) Color(0xFF161D2E) else MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                width = 1.dp,
                color = if (darkSurface) Color(0xFF2B354D) else MaterialTheme.colorScheme.outlineVariant,
                shape = CircleShape
            )
            .clickable(onClick = onClick)
            .testTag("pin_key_$label")
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (darkSurface) Color(0xFFFBF7EE) else MaterialTheme.colorScheme.onSurface
        )
    }
}
