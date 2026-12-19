package com.najimwifi.app.ui.security

import com.najimwifi.app.ui.common.TRANSIENT_FEEDBACK_MILLIS
import com.najimwifi.app.ui.theme.softOutlinedTextFieldColors
import com.najimwifi.app.ui.theme.najimCardBorder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.activity.compose.LocalActivity
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.najimwifi.app.security.LockPolicy
import kotlinx.coroutines.delay

/** Lock gate and temporary security controls inside the existing Settings tab. */
@Composable
fun LoginScreen(
    viewModel: SecurityViewModel,
    modifier: Modifier = Modifier,
    embedded: Boolean = false
) {
    val state by viewModel.state.collectAsState()
    val activity = LocalActivity.current as? FragmentActivity
    var available by remember(activity) { mutableStateOf(activity?.let(::biometricAvailable) == true) }
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) available = activity?.let(::biometricAvailable) == true
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }
    var biometricPassword by remember { mutableStateOf("") }
    var username by remember(state.username, state.locked) {
        mutableStateOf(state.username)
    }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var currentPassword by remember { mutableStateOf("") }
    var newUsername by remember(state.username) { mutableStateOf(state.username) }
    var policy by remember(state.policy) {
        mutableStateOf(if (state.policy == LockPolicy.OFF) LockPolicy.IMMEDIATE else state.policy)
    }
    var policyExpanded by remember { mutableStateOf(false) }
    var updatePolicySelection by remember(state.policy) { mutableStateOf(state.policy) }
    var updatePolicyExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        if (state.message != null) {
            password = ""
            confirm = ""
            currentPassword = ""
        }
    }

    LaunchedEffect(state.message, state.error) {
        if (state.message != null || state.error != null) {
            delay(TRANSIENT_FEEDBACK_MILLIS)
            // A genuine persistent storage error is not dismissed by this method.
            viewModel.dismissFeedback()
        }
    }

    Column(
        modifier = modifier
            .then(if (embedded) Modifier.fillMaxWidth() else Modifier.fillMaxSize().verticalScroll(rememberScrollState()))
            .padding(horizontal = if (embedded) 4.dp else 20.dp, vertical = if (embedded) 8.dp else 24.dp),
        verticalArrangement = Arrangement.spacedBy(if (embedded) 14.dp else 16.dp)
    ) {
        // Header Section
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (state.locked) "فتح قفل إدارة مبيعات الشبكة" else "حماية التطبيق",
                style = MaterialTheme.typography.headlineSmall, // Tajawal Bold
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            
            state.error?.let {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f))
                ) {
                    Text(
                        it,
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            
            state.message?.let {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                ) {
                    Text(
                        it,
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        when {
            state.locked -> {
                if (state.biometricEnabled) {
                    if (available && activity != null) {
                        OutlinedButton(onClick = { viewModel.unlockBiometric(activity) },
                            enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                            Text("فتح القفل بالبصمة")
                        }
                    } else Text("البصمة الآمنة غير متاحة؛ استخدم كلمة المرور")
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("اسم المستخدم") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Person, null, modifier = Modifier.padding(end = 8.dp)) }, // Added padding
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = softOutlinedTextFieldColors()
                )
                SecretField("كلمة المرور", password) { password = it }
                
                Spacer(Modifier.height(8.dp))
                
                Button(
                    onClick = { viewModel.unlock(username, password) },
                    enabled = !state.busy && username.isNotBlank() && password.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text(
                        if (state.busy) "جارٍ التحقق..." else "فتح القفل",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            !state.configured -> {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("اسم المستخدم الجديد") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Person, null, modifier = Modifier.padding(end = 8.dp)) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = softOutlinedTextFieldColors()
                )
                SecretField("كلمة مرور جديدة", password) { password = it }
                SecretField("تأكيد كلمة المرور", confirm) { confirm = it }
                
                OutlinedButton(
                    onClick = { policyExpanded = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Schedule, null, Modifier.size(20.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(
                            "القفل: ${policy.label}",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                    }
                }
                DropdownMenu(
                    expanded = policyExpanded,
                    onDismissRequest = { policyExpanded = false }
                ) {
                    LockPolicy.entries.filter { it.isEnabled }.forEach { choice ->
                        DropdownMenuItem(
                            text = { Text(choice.label) },
                            onClick = {
                                policy = choice
                                policyExpanded = false
                            }
                        )
                    }
                }
                
                Spacer(Modifier.height(8.dp))
                
                Button(
                    onClick = { viewModel.activate(username, password, confirm, policy) },
                    enabled = !state.busy && username.isNotBlank() && password.isNotEmpty() && confirm.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text(
                        "تفعيل تسجيل الدخول المحلي",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            else -> {
                // User Info Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = najimCardBorder()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "معلومات الحساب",
                            style = MaterialTheme.typography.titleLarge, // Tajawal Bold
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "اسم المستخدم: ${state.username}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "إعداد القفل: ${state.policy.label}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        
                        if (state.policy.isEnabled) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = viewModel::lockNow,
                                enabled = !state.busy,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    "قفل التطبيق الآن",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                if (state.policy.isEnabled) {
                    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow, border = najimCardBorder()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("فتح القفل بالبصمة", style = MaterialTheme.typography.titleLarge)
                            if (!available) Text("البصمة الآمنة غير متاحة على الجهاز أو لم تُسجل بعد")
                            if (state.biometricEnabled) {
                                Text("مفعّل — كلمة المرور تبقى متاحة")
                                OutlinedButton(onClick = viewModel::disableBiometric, enabled = !state.busy,
                                    modifier = Modifier.fillMaxWidth()) { Text("إيقاف البصمة") }
                            } else if (available && activity != null) {
                                SecretField("كلمة المرور الحالية", biometricPassword) { biometricPassword = it }
                                Button(onClick = {
                                    viewModel.enableBiometric(activity, biometricPassword)
                                    biometricPassword = ""
                                }, enabled = !state.busy && biometricPassword.isNotEmpty(),
                                    modifier = Modifier.fillMaxWidth()) { Text("تفعيل فتح القفل بالبصمة") }
                            }
                        }
                    }
                }

                // Policy Update Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = najimCardBorder()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "تغيير مدة القفل أو إيقافه",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        
                        OutlinedButton(
                            onClick = { updatePolicyExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Schedule, null, Modifier.size(20.dp))
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    updatePolicySelection.label,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Icon(Icons.Rounded.ArrowDropDown, null)
                            }
                        }
                        DropdownMenu(
                            expanded = updatePolicyExpanded,
                            onDismissRequest = { updatePolicyExpanded = false }
                        ) {
                            LockPolicy.entries.forEach { choice ->
                                DropdownMenuItem(
                                    text = { Text(choice.label) },
                                    onClick = {
                                        updatePolicySelection = choice
                                        updatePolicyExpanded = false
                                    }
                                )
                            }
                        }
                        
                        SecretField("كلمة المرور الحالية", currentPassword) { currentPassword = it }
                        
                        Button(
                            onClick = { viewModel.updatePolicy(currentPassword, updatePolicySelection) },
                            enabled = !state.busy && currentPassword.isNotEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                "حفظ إعداد القفل",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Credentials Update Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = najimCardBorder()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "تحديث اسم المستخدم وكلمة المرور",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        
                        OutlinedTextField(
                            value = newUsername,
                            onValueChange = { newUsername = it },
                            label = { Text("اسم المستخدم الجديد") },
                            leadingIcon = { Icon(Icons.Rounded.Person, null, modifier = Modifier.padding(end = 8.dp)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = softOutlinedTextFieldColors()
                        )
                        SecretField("كلمة مرور جديدة", password) { password = it }
                        SecretField("تأكيد كلمة المرور الجديدة", confirm) { confirm = it }
                        SecretField("كلمة المرور الحالية", currentPassword) { currentPassword = it }
                        
                        Button(
                            onClick = {
                                viewModel.updateCredentials(currentPassword, newUsername, password, confirm)
                            },
                            enabled = !state.busy && currentPassword.isNotEmpty() && password.isNotEmpty() && confirm.isNotEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                "تحديث بيانات الدخول",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SecretField(
    label: String,
    value: String,
    onChange: (String) -> Unit
) {
    var passwordVisible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        leadingIcon = {
            Icon(
                if ("استرداد" in label) Icons.Rounded.Key else Icons.Rounded.Lock,
                contentDescription = null,
                modifier = Modifier.padding(end = 8.dp) // Added padding
            )
        },
        trailingIcon = {
            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                Icon(
                    if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (passwordVisible) "إخفاء كلمة المرور" else "إظهار كلمة المرور"
                )
            }
        },
        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = softOutlinedTextFieldColors()
    )
}