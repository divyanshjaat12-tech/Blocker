package com.example.service

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainActivity
import com.example.data.AppDatabase
import com.example.data.AppRepository
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BlockOverlayActivity : ComponentActivity() {

    private lateinit var repository: AppRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = AppDatabase.getDatabase(this)
        repository = AppRepository(db.appDao())

        val appName = intent.getStringExtra(EXTRA_APP_NAME) ?: "This Application"
        val limitPackage = intent.getStringExtra(EXTRA_PACKAGE_NAME) ?: ""

        setContent {
            MyApplicationTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    BlockScreenContent(
                        appName = appName,
                        packageName = limitPackage,
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }

    @Composable
    fun BlockScreenContent(appName: String, packageName: String, modifier: Modifier = Modifier) {
        var passwordInput by remember { mutableStateOf("") }
        var isPasswordVisible by remember { mutableStateOf(false) }
        var errorMessage by remember { mutableStateOf("") }
        val scope = rememberCoroutineScope()

        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 32.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Warning",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Usage Limit Reached",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "You have exceeded your daily usage limit set for $appName.",
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center,
                        lineHeight = 22.sp
                    )
                }
            }

            Text(
                text = "Enter Password to unlock or edit limit details",
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            OutlinedTextField(
                value = passwordInput,
                onValueChange = {
                    passwordInput = it
                    errorMessage = ""
                },
                label = { Text("Password") },
                leadingIcon = {
                    Icon(Icons.Default.Lock, contentDescription = "Password Lock")
                },
                trailingIcon = {
                    val icon = if (isPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff
                    val desc = if (isPasswordVisible) "Hide password" else "Show password"
                    IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                        Icon(icon, contentDescription = desc)
                    }
                },
                visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                isError = errorMessage.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                singleLine = true
            )

            if (errorMessage.isNotEmpty()) {
                Text(
                    text = errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Button to go back to safety (Closes target application and returns to device Home Screen)
                FilledTonalButton(
                    onClick = { goHome() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Exit App")
                }

                // Unlock application temporarily if password checks out
                Button(
                    onClick = {
                        scope.launch {
                            val isCorrect = repository.checkPassword(passwordInput)
                            if (isCorrect) {
                                // Add 15 minutes extension to the target app limit synchronously and finish
                                withContext(Dispatchers.IO) {
                                    if (packageName == "shorts_block") {
                                        // Set 15m unlock grace epoch
                                        repository.setShortsUnlockTime(System.currentTimeMillis() + 15 * 60 * 1000L)
                                    } else {
                                        val limit = repository.getAppLimit(packageName)
                                        if (limit != null) {
                                            // Reset block and append a temporary time buffer of 15 minutes
                                            repository.addOrUpdateAppLimit(
                                                packageName = packageName,
                                                appName = limit.appName,
                                                limitMinutes = limit.limitMinutes + 15
                                            )
                                            // Update to unblocked state flag
                                            repository.updateAppUsage(
                                                packageName = packageName,
                                                usedMs = limit.usedTodayMs,
                                                dateString = limit.lastUpdatedDate,
                                                isBlockedNow = false
                                            )
                                        }
                                    }
                                }
                                Toast.makeText(
                                    this@BlockOverlayActivity,
                                    if (packageName == "shorts_block") "Temporary 15m Shorts scrolling extension activated!" else "Added 15 minutes to $appName!",
                                    Toast.LENGTH_SHORT
                                ).show()
                                finish()
                            } else {
                                errorMessage = "Incorrect secure password. Please try again."
                            }
                        }
                    },
                    modifier = Modifier.weight(1.2f)
                ) {
                    Text("Unlock (+15m)")
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Text button to launch details and adjust configuration directly
            TextButton(
                onClick = {
                    scope.launch {
                        val isCorrect = repository.checkPassword(passwordInput)
                        if (isCorrect) {
                            val editIntent = Intent(this@BlockOverlayActivity, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                                putExtra(MainActivity.EXTRA_BYPASS_PASSWORD, true)
                            }
                            startActivity(editIntent)
                            finish()
                        } else {
                            errorMessage = "Enter the Web & App Blocker password above to manage limits."
                        }
                    }
                }
            ) {
                Text("Manage App & Web Limits")
            }
        }
    }

    private fun goHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }

    override fun onBackPressed() {
        // Enforce lockout by preventing the use of system back button to escape
        goHome()
    }

    companion object {
        const val EXTRA_APP_NAME = "com.example.service.BlockOverlayActivity.APP_NAME"
        const val EXTRA_PACKAGE_NAME = "com.example.service.BlockOverlayActivity.PACKAGE_NAME"
    }
}
