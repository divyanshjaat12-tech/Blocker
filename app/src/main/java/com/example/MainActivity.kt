package com.example

import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.util.Log
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AppLimit
import com.example.data.BlockedWebsite
import com.example.receiver.BlockDeviceAdminReceiver
import com.example.service.AppBlockService
import com.example.service.BlockerVpnService
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val isFirstSessionBypass = intent.getBooleanExtra(EXTRA_BYPASS_PASSWORD, false)

        setContent {
            MyApplicationTheme {
                val viewModel: MainViewModel = viewModel()
                val isPasswordSet by viewModel.isPasswordSet.collectAsState()

                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        if (!isPasswordSet) {
                            PasswordSetupScreen(onPasswordSaved = { password ->
                                viewModel.savePassword(password)
                                Toast.makeText(this@MainActivity, "Password configured safely!", Toast.LENGTH_SHORT).show()
                            })
                        } else {
                            var isSessionUnlocked by remember { mutableStateOf(isFirstSessionBypass) }

                            if (!isSessionUnlocked) {
                                PasswordVerificationScreen(
                                    onVerify = { password ->
                                        val matches = viewModel.verifyPassword(password)
                                        if (matches) {
                                            isSessionUnlocked = true
                                        }
                                        matches
                                    }
                                )
                            } else {
                                MainControlDashboard(viewModel = viewModel)
                            }
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_BYPASS_PASSWORD = "com.example.MainActivity.BYPASS_PASSWORD"
    }
}

// ==========================================
// 1. Password Setup Screen
// ==========================================
@Composable
fun PasswordSetupScreen(
    onPasswordSaved: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var isPasswordVisible by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(28.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Professional Polish Top Brand Logo
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = "Shield Guard Logo",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
                
                Text(
                    text = "ShieldGuard",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    letterSpacing = (-0.5).sp
                )
                Text(
                    text = "PRO PROTECTION",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 2.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Text(
                    text = "Configure a secure password. This password will be required to change device limits, alter blocked domain rules, or remove protection layers.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center
                )
                
                Spacer(modifier = Modifier.height(28.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMsg = ""
                    },
                    label = { Text("App Lock Password") },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    trailingIcon = {
                        IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                            Icon(
                                if (isPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    )
                )

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        errorMsg = ""
                    },
                    label = { Text("Confirm App Password") },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    )
                )

                if (errorMsg.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMsg,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))

                Button(
                    onClick = {
                        if (password.length < 4) {
                            errorMsg = "Password must be at least 4 characters long."
                        } else if (password != confirmPassword) {
                            errorMsg = "Passwords do not match."
                        } else {
                            onPasswordSaved(password)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(
                        text = "Initialize Blocker Password",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }
}

// ==========================================
// 2. Password Gate Screen
// ==========================================
@Composable
fun PasswordVerificationScreen(
    onVerify: suspend (String) -> Boolean
) {
    var passwordInput by remember { mutableStateOf("") }
    var isPasswordVisible by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(28.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // App Emblem Block
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "ShieldGuard Lock",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
                
                Text(
                    text = "ShieldGuard Core",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    letterSpacing = (-0.5).sp
                )
                Text(
                    text = "ENTER SECURE PASSCODE",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 2.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
                
                Spacer(modifier = Modifier.height(24.dp))

                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = {
                        passwordInput = it
                        errorMsg = ""
                    },
                    label = { Text("App Lock Password") },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    trailingIcon = {
                        IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                            Icon(
                                if (isPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    )
                )

                if (errorMsg.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMsg,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = {
                        scope.launch {
                            val correct = onVerify(passwordInput)
                            if (!correct) {
                                errorMsg = "Incorrect secure password. Please try again."
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "Unlock Security Core",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }
}

// ==========================================
// 3. Main Dashboard Coordinator
// ==========================================
@Composable
fun MainControlDashboard(viewModel: MainViewModel) {
    var activeTab by remember { mutableIntStateOf(0) } // 0 = App limits, 1 = Web Block, 2 = Tech & Info
    val isVpnEnabled by viewModel.isVpnEnabled.collectAsState()
    val isLimiterEnabled by viewModel.isLimiterEnabled.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Professional Polish Top Brand Header (from HTML)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Branded Icon Circle
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = "ShieldGuard",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column {
                    Text(
                        text = "ShieldGuard",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        letterSpacing = (-0.5).sp
                    )
                    Text(
                        text = "PRO PROTECTION",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 1.5.sp
                    )
                }
            }

            // Circular Settings / Action indicator
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = "Security Status indicator",
                    tint = if (isVpnEnabled || isLimiterEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Active Theme Status Card (Direct translation of the HTML design)
        val statusBg = if (isVpnEnabled || isLimiterEnabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        val statusOnColor = if (isVpnEnabled || isLimiterEnabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
        val statusTitle = if (isVpnEnabled && isLimiterEnabled) "Fully Protected" else if (isVpnEnabled || isLimiterEnabled) "Active & Secure" else "Unarmed & Idle"

        Card(
            colors = CardDefaults.cardColors(containerColor = statusBg),
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Protection Status",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = statusOnColor.copy(alpha = 0.7f)
                        )
                        Text(
                            text = statusTitle,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusOnColor
                        )
                    }

                    // VPN Active Badge
                    Box(
                        modifier = Modifier
                            .background(
                                color = if (isVpnEnabled) Color.White.copy(alpha = 0.6f) else MaterialTheme.colorScheme.background.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(20.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (isVpnEnabled) "VPN ON" else "VPN OFF",
                            color = if (isVpnEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Bottom nested sub-card banner
                val subCardColor = if (isVpnEnabled || isLimiterEnabled) Color.White.copy(alpha = 0.40f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
                val subCardOnColor = if (isVpnEnabled || isLimiterEnabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(subCardColor, RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Secure info",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    val bannerDesc = when {
                        isVpnEnabled && isLimiterEnabled -> "Dynamic VPN filter & daily application limit systems are fully armed."
                        isVpnEnabled -> "Global website block filter enabled. Safe web surfing and site interceptions active."
                        isLimiterEnabled -> "Application monitors armed. Apps exceeding designated limits will trigger lock blockades."
                        else -> "Protective armor is currently offline. Enable VPN or app limiters below to run safe workspace mode."
                    }

                    Text(
                        text = bannerDesc,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = subCardOnColor,
                        lineHeight = 16.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Tab Row with Professional Polish colors and pill indicators
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, bottom = 10.dp, start = 16.dp, end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("App Limits", "Websites", "Security & Tech").forEachIndexed { index, title ->
                val isSelected = activeTab == index
                val containerColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                val textColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(containerColor, RoundedCornerShape(20.dp))
                        .clickable { activeTab = index }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        color = textColor
                    )
                }
            }
        }

        Divider(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeTab) {
                0 -> AppLimitsTab(viewModel = viewModel)
                1 -> WebBlockerTab(viewModel = viewModel)
                2 -> UninstallAdminTab(viewModel = viewModel)
            }
        }
    }
}

// ==========================================
// Tab 0: App Limits Screen
// ==========================================
@Composable
fun AppLimitsTab(viewModel: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appLimits by viewModel.appLimits.collectAsState()
    val isLimiterEnabled by viewModel.isLimiterEnabled.collectAsState()
    val isShortsBlockEnabled by viewModel.isShortsBlockEnabled.collectAsState()
    val shortsLimitMinutes by viewModel.shortsLimitMinutes.collectAsState()
    val shortsUsedTodayMs by viewModel.shortsUsedTodayMs.collectAsState()

    var showAddDialog by remember { mutableStateOf(false) }
    var installedAppsList by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var isLoadingApps by remember { mutableStateOf(false) }
    var hasUsageStatsPermission by remember { mutableStateOf(false) }

    // Dialog coordination parameters
    var pendingActionOnSuccess by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showEditLimitForApp by remember { mutableStateOf<AppLimit?>(null) }
    var isAccessibilityEnabled by remember { mutableStateOf(false) }

    LaunchedEffect(isShortsBlockEnabled) {
        while (true) {
            try {
                isAccessibilityEnabled = isAccessibilityServiceEnabled(context, com.example.service.WebAccessibilityService::class.java)
            } catch (e: Exception) {
                Log.e("MainActivity", "Error checking accessibility status", e)
            }
            delay(1000)
        }
    }

    fun checkPermissions() {
        hasUsageStatsPermission = hasUsageStatsPermission(context)
    }

    LaunchedEffect(Unit) {
        checkPermissions()
        isLoadingApps = true
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            val filtered = apps.filter { app ->
                app.packageName != context.packageName &&
                        ((app.flags and ApplicationInfo.FLAG_SYSTEM) == 0 || (app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0)
            }.map { app ->
                val label = pm.getApplicationLabel(app).toString()
                Pair(app.packageName, label)
            }.sortedBy { it.second }
            withContext(Dispatchers.Main) {
                installedAppsList = filtered
                isLoadingApps = false
            }
        }
    }

    Scaffold(
        floatingActionButton = {
            if (isLimiterEnabled && hasUsageStatsPermission) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Limit")
                }
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    shape = RoundedCornerShape(20.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Daily Application Monitor",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Exert control and lock apps that overrun daily limits. Securely backed by password locks.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 16.sp
                            )
                        }
                        Switch(
                            checked = isLimiterEnabled,
                            onCheckedChange = { isChecked ->
                                if (isChecked) {
                                    if (!hasUsageStatsPermission) {
                                        Toast.makeText(context, "System Usage access required!", Toast.LENGTH_LONG).show()
                                        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                                        context.startActivity(intent)
                                    } else {
                                        viewModel.setLimiterEnabled(true)
                                        context.startService(Intent(context, AppBlockService::class.java))
                                    }
                                } else {
                                    viewModel.setLimiterEnabled(false)
                                    val stopIntent = Intent(context, AppBlockService::class.java).apply {
                                        action = AppBlockService.ACTION_STOP
                                    }
                                    context.startService(stopIntent)
                                }
                            }
                        )
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    shape = RoundedCornerShape(20.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Shorts & Reels Blocker",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Instantly intercepts and blocks addictive short-form videos inside YouTube (Shorts), Instagram (Reels), and Snapchat—both in native apps and across all web browsers.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 16.sp
                                )
                            }
                            Switch(
                                checked = isShortsBlockEnabled,
                                onCheckedChange = { isChecked ->
                                    if (isChecked && !hasUsageStatsPermission) {
                                        Toast.makeText(context, "System Usage access required to detect active Shorts feeds!", Toast.LENGTH_LONG).show()
                                        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                                        context.startActivity(intent)
                                    } else {
                                        viewModel.setShortsBlockEnabled(isChecked)
                                        Toast.makeText(context, if (isChecked) "Shorts Blocker Armed" else "Shorts Blocker Deactivated", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }

                        if (isShortsBlockEnabled) {
                            Spacer(modifier = Modifier.height(16.dp))
                            Divider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
                            Spacer(modifier = Modifier.height(12.dp))
                            
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Daily Viewing Allowance",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Set daily minutes allowed for shorts content before block overlays engage.",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        lineHeight = 14.sp
                                    )
                                }
                                
                                var expandedLimitMenu by remember { mutableStateOf(false) }
                                Box {
                                    Surface(
                                        onClick = { expandedLimitMenu = true },
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.padding(start = 8.dp)
                                    ) {
                                        Text(
                                            text = if (shortsLimitMinutes == 0) "Immediate (0m)" else "${shortsLimitMinutes} min",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                    
                                    DropdownMenu(
                                        expanded = expandedLimitMenu,
                                        onDismissRequest = { expandedLimitMenu = false }
                                    ) {
                                        listOf(0, 5, 10, 15, 30, 45, 60).forEach { mins ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(text = if (mins == 0) "Immediate Block" else "$mins Minutes")
                                                },
                                                onClick = {
                                                    viewModel.setShortsLimitMinutes(mins)
                                                    expandedLimitMenu = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            
                            Spacer(modifier = Modifier.height(12.dp))
                            val usedMins = (shortsUsedTodayMs / 1000L / 60L).toInt()
                            val limitMins = shortsLimitMinutes
                            val progressValue = if (limitMins > 0) (shortsUsedTodayMs.toFloat() / (limitMins * 60 * 1000L).toFloat()).coerceIn(0f, 1f) else 1f
                            
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Scrolled today: $usedMins / ${if (limitMins == 0) "0" else limitMins.toString()} min",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (usedMins >= limitMins && limitMins > 0) {
                                        Text(
                                            text = "LIMIT EXCEEDED",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = progressValue,
                                    color = if (progressValue >= 1f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                )
                            }
                        }

                        if (isShortsBlockEnabled && !isAccessibilityEnabled) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Warning,
                                            contentDescription = "Warning Notification",
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Browser Protection Suspended",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "To block short videos inside mobile web browsers (Chrome, Firefox, Opera, etc.), you must enable 'Web & App Blocker Shorts Shield' in Accessibility settings.",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        lineHeight = 15.sp
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Button(
                                        onClick = {
                                            try {
                                                val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                                context.startActivity(intent)
                                            } catch (e: Exception) {
                                                Toast.makeText(context, "Could not open Accessibility Settings", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.onError
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text(
                                            text = "Activate Shorts Shield Service",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isLimiterEnabled && hasUsageStatsPermission && appLimits.isNotEmpty()) {
                item {
                    Text(
                        text = "ACTIVE APPLICATION LIMITS",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.5.sp,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                    )
                }
            }

            if (isLimiterEnabled && !hasUsageStatsPermission) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(text = "System Permission Needed", color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "In order to track active execution times and prevent usage limits overrun, you must grant 'Usage Access' in system settings.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                                    context.startActivity(intent)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text("Open System Permission Settings")
                            }
                        }
                    }
                }
            }

            if (appLimits.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.HourglassEmpty,
                            contentDescription = "No limits",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(text = "No Application Limits Active", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(text = "Click the '+' button to assign a limit to an app.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                    }
                }
            } else {
                items(appLimits) { limit ->
                    AppLimitRow(
                        limit = limit,
                        onDeleteClick = {
                            pendingActionOnSuccess = {
                                viewModel.removeAppLimit(limit.packageName)
                                Toast.makeText(context, "Limit deleted successfully", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onEditClick = {
                            pendingActionOnSuccess = {
                                showEditLimitForApp = limit
                            }
                        }
                    )
                }
            }
        }
    }

    // Modern Compose Password Protection Verification overlay dialog
    if (pendingActionOnSuccess != null) {
        var pwdTrigger by remember { mutableStateOf("") }
        var errorMsgTrigger by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { pendingActionOnSuccess = null },
            title = { Text("Authentication Required") },
            text = {
                Column {
                    Text("Please enter your Blocker Password to authorize changes.")
                    OutlinedTextField(
                        value = pwdTrigger,
                        onValueChange = { pwdTrigger = it; errorMsgTrigger = "" },
                        label = { Text("App Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        isError = errorMsgTrigger.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        singleLine = true
                    )
                    if (errorMsgTrigger.isNotEmpty()) {
                        Text(text = errorMsgTrigger, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            if (viewModel.verifyPassword(pwdTrigger)) {
                                pendingActionOnSuccess?.invoke()
                                pendingActionOnSuccess = null
                            } else {
                                errorMsgTrigger = "Incorrect secure password."
                            }
                        }
                    }
                ) {
                    Text("Verify")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingActionOnSuccess = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Change limit Dialog (requires password previously typed)
    if (showEditLimitForApp != null) {
        val app = showEditLimitForApp!!
        var editMinutes by remember { mutableStateOf(app.limitMinutes.toString()) }
        var editError by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showEditLimitForApp = null },
            title = { Text("Change App Limit") },
            text = {
                Column {
                    Text("Configure daily use window for ${app.appName} (minutes):")
                    OutlinedTextField(
                        value = editMinutes,
                        onValueChange = { editMinutes = it; editError = "" },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        singleLine = true
                    )
                    if (editError.isNotEmpty()) {
                        Text(text = editError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val m = editMinutes.toIntOrNull() ?: 0
                        if (m < 1) {
                            editError = "Must be 1 minute or higher."
                        } else {
                            viewModel.addAppLimit(app.packageName, app.appName, m)
                            showEditLimitForApp = null
                            Toast.makeText(context, "App limit updated!", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("Save Limit")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditLimitForApp = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Add dialog configuration
    if (showAddDialog) {
        var searchQuery by remember { mutableStateOf("") }
        var selectedPackage by remember { mutableStateOf("") }
        var selectedLabel by remember { mutableStateOf("") }
        var limitInput by remember { mutableStateOf("15") }
        var passwordTriggerInput by remember { mutableStateOf("") }
        var dialogError by remember { mutableStateOf("") }

        val searchedApps = installedAppsList.filter {
            it.second.contains(searchQuery, ignoreCase = true) || it.first.contains(searchQuery, ignoreCase = true)
        }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Limit Application Usage") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Adding app limits requires verifying your Blocker Password.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = passwordTriggerInput,
                        onValueChange = { passwordTriggerInput = it; dialogError = "" },
                        label = { Text("Blocker Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Divider()

                    if (selectedPackage.isEmpty()) {
                        Text("1. Select Target Application:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text("Search installed apps") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Box(modifier = Modifier.height(180.dp)) {
                            if (isLoadingApps) {
                                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    items(searchedApps) { app ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(
                                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .clickable {
                                                    selectedPackage = app.first
                                                    selectedLabel = app.second
                                                }
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.PhoneAndroid, contentDescription = null, modifier = Modifier.size(20.dp))
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(text = app.second, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Text("Selected Target: ", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = selectedLabel, fontWeight = FontWeight.Bold)
                            IconButton(onClick = { selectedPackage = ""; selectedLabel = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", tint = MaterialTheme.colorScheme.primary)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text("2. Daily limit in minutes:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        OutlinedTextField(
                            value = limitInput,
                            onValueChange = { limitInput = it; dialogError = "" },
                            label = { Text("Usage limit (minutes)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }

                    if (dialogError.isNotEmpty()) {
                        Text(text = dialogError, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val authentic = viewModel.verifyPassword(passwordTriggerInput)
                            if (!authentic) {
                                dialogError = "Invalid Blocker password."
                            } else if (selectedPackage.isEmpty()) {
                                dialogError = "Please select an app."
                            } else {
                                val minutes = limitInput.toIntOrNull() ?: 0
                                if (minutes < 1) {
                                    dialogError = "Minutes must be 1 or higher."
                                } else {
                                    viewModel.addAppLimit(selectedPackage, selectedLabel, minutes)
                                    showAddDialog = false
                                    Toast.makeText(context, "Assigned daily limit to $selectedLabel!", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                ) {
                    Text("Establish Limit")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun AppLimitRow(
    limit: AppLimit,
    onDeleteClick: () -> Unit,
    onEditClick: () -> Unit
) {
    val usedMin = limit.usedTodayMs / (60 * 1000L)
    val limitMin = limit.limitMinutes.toLong()
    val progress = if (limitMin > 0) (usedMin.toFloat() / limitMin).coerceIn(0f, 1f) else 1f
    val isBlocked = limit.isBlockedNow || progress >= 1f
    val timeLeft = (limitMin - usedMin).coerceAtLeast(0)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    // Left App Icon Box styled from HTML
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(
                                color = if (isBlocked) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(12.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isBlocked) Icons.Default.Block else Icons.Default.PhoneAndroid,
                            contentDescription = null,
                            tint = if (isBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column {
                        Text(
                            text = limit.appName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        
                        // Status styling from HTML
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isBlocked) {
                                Text(
                                    text = "Status: ",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Blocked",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            } else {
                                Text(
                                    text = "Limit: ${limitMin}m • ",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${timeLeft}m left",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (timeLeft <= 5) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                // Smooth operational buttons conforming to M3 specs
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onEditClick,
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit limit", modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = onDeleteClick,
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove limit", modifier = Modifier.size(16.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Progress Indicators showing time limits exceeded
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Daily Limit Progress (${usedMin}m of ${limitMin}m used)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isBlocked) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Hard locked",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = progress,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = if (isBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outlineVariant,
                strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
            )
        }
    }
}

// ==========================================
// Tab 1: Web Blocker View
// ==========================================
@Composable
fun WebBlockerTab(viewModel: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val blockedWebsites by viewModel.blockedWebsites.collectAsState()
    val isVpnEnabled by viewModel.isVpnEnabled.collectAsState()
    val isPornBlockEnabled by viewModel.isPornBlockEnabled.collectAsState()
    val isNudityBlurEnabled by viewModel.isNudityBlurEnabled.collectAsState()

    var domainInput by remember { mutableStateOf("") }
    var domainError by remember { mutableStateOf("") }

    // Dialog state for delete confirmation
    var pendingDeleteActionOnSuccess by remember { mutableStateOf<(() -> Unit)?>(null) }

    val vpnLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            viewModel.setVpnEnabled(true)
            context.startService(Intent(context, BlockerVpnService::class.java))
        } else {
            Toast.makeText(context, "VPN request declined.", Toast.LENGTH_SHORT).show()
        }
    }

    fun startVpn() {
        try {
            val intent = VpnService.prepare(context)
            if (intent != null) {
                vpnLauncher.launch(intent)
            } else {
                viewModel.setVpnEnabled(true)
                context.startService(Intent(context, BlockerVpnService::class.java))
            }
        } catch (e: SecurityException) {
            Log.e("MainActivity", "SecurityException during VPN preparation. Device sandbox package/UID mismatch.", e)
            Toast.makeText(context, "VPN System Access restricted on this sandbox session. Attempting local Blocker fallback...", Toast.LENGTH_LONG).show()
            try {
                viewModel.setVpnEnabled(true)
                context.startService(Intent(context, BlockerVpnService::class.java))
            } catch (ex: Exception) {
                Log.e("MainActivity", "Failed to start fallback VPN blocker service", ex)
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "Error during VPN preparation", e)
            Toast.makeText(context, "VPN initiation failed: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun stopVpn() {
        viewModel.setVpnEnabled(false)
        context.startService(Intent(context, BlockerVpnService::class.java).apply { action = BlockerVpnService.ACTION_STOP })
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Website Protection VPN",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Routs traffic through a local dynamic filter proxy to instantly drop listed websites.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.sp
                        )
                    }
                    Switch(
                        checked = isVpnEnabled,
                        onCheckedChange = { isChecked ->
                            if (isChecked) startVpn() else stopVpn()
                        }
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Adult Content & Porn Blocker",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Forces safe search and intercepts 100% of adult/porn websites across all mobile browsers using Cloudflare Family DNS proxies.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.sp
                        )
                    }
                    Switch(
                        checked = isPornBlockEnabled,
                        onCheckedChange = { isChecked ->
                            viewModel.setPornBlockEnabled(isChecked)
                            if (isVpnEnabled) {
                                stopVpn()
                                scope.launch {
                                    delay(250)
                                    startVpn()
                                }
                            }
                        }
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "AI Nudity Shield (Auto-Blur)",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Shields visual feeds in TeraBox, Telegram, Reddit, Chrome, and Snapchat. Automatically overlays protective blurs when mature/NSFW media is active on-screen.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.sp
                        )
                    }
                    Switch(
                        checked = isNudityBlurEnabled,
                        onCheckedChange = { isChecked ->
                            if (isChecked) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
                                    Toast.makeText(context, "System overlay permission is necessary for Nudity Blur overlays!", Toast.LENGTH_LONG).show()
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:" + context.packageName)
                                    )
                                    context.startActivity(intent)
                                } else {
                                    viewModel.setNudityBlurEnabled(true)
                                    Toast.makeText(context, "AI Nudity Shield activated!", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                viewModel.setNudityBlurEnabled(false)
                                Toast.makeText(context, "Nudity Shield turned off", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Add Blocked Website",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = domainInput,
                            onValueChange = { domainInput = it; domainError = "" },
                            placeholder = { Text("e.g. facebook.com") },
                            isError = domainError.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            )
                        )

                        Button(
                            onClick = {
                                if (domainInput.isEmpty()) {
                                    domainError = "Domain cannot be blank!"
                                } else {
                                    scope.launch {
                                        viewModel.addBlockedWebsite(domainInput)
                                        Toast.makeText(context, "$domainInput added!", Toast.LENGTH_SHORT).show()
                                        domainInput = ""
                                        if (isVpnEnabled) {
                                            stopVpn()
                                            delay(150)
                                            startVpn()
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(56.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add Website")
                        }
                    }
                    if (domainError.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = domainError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            }
        }

        if (blockedWebsites.isNotEmpty()) {
            item {
                Text(
                    text = "BLOCKED SITES REGISTRY",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 1.5.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                )
            }
        }

        if (blockedWebsites.isEmpty()) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(imageVector = Icons.Default.WebAssetOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), modifier = Modifier.size(56.dp))
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(text = "No Websites Blocked", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(text = "Save domains above to intercept their requests.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                }
            }
        } else {
            items(blockedWebsites) { website ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Language,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = website.domain,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        IconButton(
                            onClick = {
                                pendingDeleteActionOnSuccess = {
                                    scope.launch {
                                        viewModel.removeBlockedWebsite(website.domain)
                                        Toast.makeText(context, "${website.domain} removed safely.", Toast.LENGTH_SHORT).show()
                                        if (isVpnEnabled) {
                                            stopVpn()
                                            delay(150)
                                            startVpn()
                                        }
                                    }
                                }
                            },
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }

    if (pendingDeleteActionOnSuccess != null) {
        var pwdVerify by remember { mutableStateOf("") }
        var pwdError by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { pendingDeleteActionOnSuccess = null },
            title = { Text("Unblock Website") },
            text = {
                Column {
                    Text("Please enter your Blocker Password to unblock this domain.")
                    OutlinedTextField(
                        value = pwdVerify,
                        onValueChange = { pwdVerify = it; pwdError = "" },
                        label = { Text("App Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        isError = pwdError.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        singleLine = true
                    )
                    if (pwdError.isNotEmpty()) {
                        Text(pwdError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            if (viewModel.verifyPassword(pwdVerify)) {
                                pendingDeleteActionOnSuccess?.invoke()
                                pendingDeleteActionOnSuccess = null
                            } else {
                                pwdError = "Incorrect password."
                            }
                        }
                    }
                ) {
                    Text("Unblock")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteActionOnSuccess = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

// ==========================================
// Tab 2: Security & Device Admin Panel
// ==========================================
@Composable
fun UninstallAdminTab(viewModel: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isAdminActive by remember { mutableStateOf(false) }
    val componentName = remember { ComponentName(context, BlockDeviceAdminReceiver::class.java) }

    fun checkAdmin() {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        isAdminActive = dpm.isAdminActive(componentName)
    }

    LaunchedEffect(Unit) {
        checkAdmin()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Protected Uninstall Layer", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "To guarantee the protector app can never be deleted or turned off maliciously without entering your passcode, activate the Device Admin switch. Uninstallation can only proceed via the password vault below.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }

        item {
            val adminBg = if (isAdminActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.15f) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.12f)
            val adminBorderColor = if (isAdminActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
            val adminTitleColor = if (isAdminActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error

            Card(
                colors = CardDefaults.cardColors(containerColor = adminBg),
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, adminBorderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(text = "Device Admin Protection", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = adminTitleColor)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = if (isAdminActive) "Armed — Deletion Protection Engaged" else "Unarmed — App can be easily deleted", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = isAdminActive,
                        onCheckedChange = { isChecked ->
                            if (isChecked) {
                                val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, componentName)
                                    putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, context.getString(R.string.device_admin_description))
                                }
                                context.startActivity(intent)
                            } else {
                                Toast.makeText(context, "Cannot turn off admin directly. Authenticate below to release protection.", Toast.LENGTH_LONG).show()
                            }
                        }
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                var uninstallPass by remember { mutableStateOf("") }
                var uninstallError by remember { mutableStateOf("") }

                Column(modifier = Modifier.padding(16.dp)) {
                    Text(text = "Secure Uninstallation Code", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Authorized deletion releases Device Admin, resets active local VPN proxies, stops monitor services, and initiates uninstallation securely.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = uninstallPass,
                        onValueChange = { uninstallPass = it; uninstallError = "" },
                        label = { Text("Confirm App Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        isError = uninstallError.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )
                    if (uninstallError.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = uninstallError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = {
                            scope.launch {
                                if (viewModel.verifyPassword(uninstallPass)) {
                                    Toast.makeText(context, "Deactivating Blocker, please wait...", Toast.LENGTH_SHORT).show()

                                    // 1. Disable active Device Administrator privilege
                                    val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                                    if (dpm.isAdminActive(componentName)) {
                                        dpm.removeActiveAdmin(componentName)
                                    }

                                    // 2. Shut down core tracker tasks
                                    viewModel.setVpnEnabled(false)
                                    context.startService(Intent(context, BlockerVpnService::class.java).apply { action = BlockerVpnService.ACTION_STOP })

                                    viewModel.setLimiterEnabled(false)
                                    context.startService(Intent(context, AppBlockService::class.java).apply { action = AppBlockService.ACTION_STOP })

                                    delay(600)

                                    // 3. Command standard Android Activity deletion package dialog
                                    val uninstallIntent = Intent(Intent.ACTION_DELETE).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                    }
                                    context.startActivity(uninstallIntent)
                                } else {
                                    uninstallError = "Invalid Blocker password."
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text("Authenticate & Decouple Blocker", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

// ==========================================
// 5. Global Helpers
// ==========================================
fun isAccessibilityServiceEnabled(context: Context, serviceClass: Class<*>): Boolean {
    val expectedId = ComponentName(context, serviceClass).flattenToShortString()
    val enabledServicesSetting = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return false
    val colonSplitter = android.text.TextUtils.SimpleStringSplitter(':')
    colonSplitter.setString(enabledServicesSetting)
    while (colonSplitter.hasNext()) {
        val componentNameString = colonSplitter.next()
        if (componentNameString.equals(expectedId, ignoreCase = true)) {
            return true
        }
    }
    return false
}

fun hasUsageStatsPermission(context: Context): Boolean {
    val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName)
    } else {
        @Suppress("DEPRECATION")
        appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName)
    }
    return mode == AppOpsManager.MODE_ALLOWED
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(text = "Hello $name!", modifier = modifier)
}
