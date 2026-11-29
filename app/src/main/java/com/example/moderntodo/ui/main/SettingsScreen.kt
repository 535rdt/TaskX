package com.example.moderntodo.ui.main

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import coil.compose.AsyncImage
import com.example.moderntodo.receiver.AlarmReceiver
import com.example.moderntodo.util.SettingsRepository
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val themeMode by SettingsRepository.themeFlow.collectAsState(initial = "System")
    val notificationsEnabled by SettingsRepository.notificationsEnabledFlow.collectAsState(initial = true)
    val defaultTime by SettingsRepository.defaultReminderTimeFlow.collectAsState(initial = 32400000L) // 9:00 AM
    val defaultRingtoneUri by SettingsRepository.defaultRingtoneUriFlow.collectAsState(initial = null)
    val defaultAlarmRingtoneUri by SettingsRepository.defaultAlarmRingtoneUriFlow.collectAsState(initial = null)
    val defaultAlarmEnabled by SettingsRepository.defaultAlarmEnabledFlow.collectAsState(initial = true)
    val showUpcomingThreeDays by SettingsRepository.showUpcomingThreeDaysFlow.collectAsState(initial = false)
    val showCompletedSection by SettingsRepository.showCompletedSectionFlow.collectAsState(initial = true)
    val showTaskCountdown by SettingsRepository.showTaskCountdownFlow.collectAsState(initial = true)

    val currentEmail by SettingsRepository.userEmailFlow.collectAsState()
    val currentName by SettingsRepository.userNameFlow.collectAsState()
    val currentPhotoUri by SettingsRepository.userPhotoUriFlow.collectAsState()
    val displayEmail = currentEmail ?: "taskx.user@local"
    val displayName = currentName ?: "TaskX User"

    var pickingSettingsSoundType by remember { mutableStateOf("notification") }

    // Audio preview state
    var currentlyPlayingSoundType by remember { mutableStateOf<String?>(null) }
    var activeRingtone by remember { mutableStateOf<Ringtone?>(null) }

    fun stopRingtonePreview() {
        try {
            activeRingtone?.stop()
        } catch (_: Exception) {}
        activeRingtone = null
        currentlyPlayingSoundType = null
    }

    fun playRingtonePreview(type: String, uriStr: String?) {
        if (currentlyPlayingSoundType == type) {
            stopRingtonePreview()
            return
        }
        stopRingtonePreview()
        try {
            val uri = if (uriStr.isNullOrBlank()) {
                if (type == "alarm") {
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                } else {
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                }
            } else {
                Uri.parse(uriStr)
            }
            val r = RingtoneManager.getRingtone(context, uri)
            r?.play()
            activeRingtone = r
            currentlyPlayingSoundType = type
        } catch (e: Exception) {
            Toast.makeText(context, "Could not preview sound", Toast.LENGTH_SHORT).show()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopRingtonePreview()
        }
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val uri: Uri? = result.data?.let { data ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                }
            }
            if (pickingSettingsSoundType == "alarm") {
                SettingsRepository.setDefaultAlarmRingtoneUri(uri?.toString())
                Toast.makeText(context, "Default alarm sound updated", Toast.LENGTH_SHORT).show()
            } else {
                SettingsRepository.setDefaultRingtoneUri(uri?.toString())
                Toast.makeText(context, "Default notification sound updated", Toast.LENGTH_SHORT).show()
            }
        }
    }

    var showThemeDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    val sysNotificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
    val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        alarmManager?.canScheduleExactAlarms() ?: true
    } else true

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Preferences & System Configuration",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Hero User Profile Card
            UserProfileHeroCard(
                displayName = displayName,
                displayEmail = displayEmail,
                photoUri = currentPhotoUri,
                onAccountClick = { showAccountDialog = true }
            )

            // 2. Personalization & Appearance
            SettingsCardGroup(title = "Appearance & Interface") {
                ModernSettingsRow(
                    icon = Icons.Outlined.Palette,
                    iconTint = Color(0xFF8B5CF6),
                    iconContainerColor = Color(0xFF8B5CF6).copy(alpha = 0.12f),
                    title = "Theme",
                    subtitle = "$themeMode mode active",
                    trailing = {
                        TextBadge(
                            text = themeMode,
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    onClick = { showThemeDialog = true }
                )

                HorizontalDivider(
                    modifier = Modifier.padding(start = 68.dp, end = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                )

                ModernSettingsRow(
                    icon = Icons.Outlined.Smartphone,
                    iconTint = Color(0xFF6366F1),
                    iconContainerColor = Color(0xFF6366F1).copy(alpha = 0.12f),
                    title = "Navigation Bar & Shortcuts",
                    subtitle = "Quick Add, gestures & navigation menu",
                    trailing = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    },
                    onClick = {
                        Toast.makeText(context, "Navigation & Shortcuts configured", Toast.LENGTH_SHORT).show()
                    }
                )
            }

            // 3. Task Display & Lists
            SettingsCardGroup(title = "Task Display & Lists") {
                ModernSettingsRow(
                    icon = Icons.Outlined.Upcoming,
                    iconTint = Color(0xFF10B981),
                    iconContainerColor = Color(0xFF10B981).copy(alpha = 0.12f),
                    title = "Show Repeat Tasks 3 Days Early",
                    subtitle = if (showUpcomingThreeDays)
                        "Upcoming repeat tasks due in 3 days show in list"
                    else
                        "Repeat tasks only appear on their due date",
                    trailing = {
                        Switch(
                            checked = showUpcomingThreeDays,
                            onCheckedChange = { newState ->
                                SettingsRepository.setShowUpcomingThreeDays(newState)
                                Toast.makeText(
                                    context,
                                    if (newState) "Repeat tasks advance view turned ON"
                                    else "Repeat tasks will only show on their due date",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    },
                    onClick = {
                        val newState = !showUpcomingThreeDays
                        SettingsRepository.setShowUpcomingThreeDays(newState)
                    }
                )

                HorizontalDivider(
                    modifier = Modifier.padding(start = 68.dp, end = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                )

                ModernSettingsRow(
                    icon = Icons.Outlined.CheckCircleOutline,
                    iconTint = Color(0xFF14B8A6),
                    iconContainerColor = Color(0xFF14B8A6).copy(alpha = 0.12f),
                    title = "Completed Tasks Section",
                    subtitle = if (showCompletedSection) "Visible on home screen" else "Hidden from home screen",
                    trailing = {
                        Switch(
                            checked = showCompletedSection,
                            onCheckedChange = { newState ->
                                SettingsRepository.setShowCompletedSection(newState)
                            }
                        )
                    },
                    onClick = {
                        SettingsRepository.setShowCompletedSection(!showCompletedSection)
                    }
                )

                HorizontalDivider(
                    modifier = Modifier.padding(start = 68.dp, end = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                )

                ModernSettingsRow(
                    icon = Icons.Outlined.Timer,
                    iconTint = Color(0xFFF59E0B),
                    iconContainerColor = Color(0xFFF59E0B).copy(alpha = 0.12f),
                    title = "Live Task Countdown",
                    subtitle = if (showTaskCountdown) "Countdown badge visible on tasks" else "Countdown badge hidden on tasks",
                    trailing = {
                        Switch(
                            checked = showTaskCountdown,
                            onCheckedChange = { newState ->
                                SettingsRepository.setShowTaskCountdown(newState)
                            }
                        )
                    },
                    onClick = {
                        SettingsRepository.setShowTaskCountdown(!showTaskCountdown)
                    }
                )
            }

            // 4. Notifications & Audio
            SettingsCardGroup(title = "Notifications & Audio") {
                // Default Notification Sound with preview button
                ModernSettingsRow(
                    icon = Icons.Outlined.MusicNote,
                    iconTint = Color(0xFF0EA5E9),
                    iconContainerColor = Color(0xFF0EA5E9).copy(alpha = 0.12f),
                    title = "Default Notification Sound",
                    subtitle = SettingsRepository.getRingtoneTitle(context, defaultRingtoneUri),
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { playRingtonePreview("notification", defaultRingtoneUri) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (currentlyPlayingSoundType == "notification")
                                        Icons.Outlined.Stop
                                    else
                                        Icons.Outlined.PlayArrow,
                                    contentDescription = "Preview Notification Sound",
                                    tint = if (currentlyPlayingSoundType == "notification")
                                        MaterialTheme.colorScheme.error
                                    else
                                        MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                        }
                    },
                    onClick = {
                        stopRingtonePreview()
                        pickingSettingsSoundType = "notification"
                        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION or RingtoneManager.TYPE_RINGTONE)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Default Notification Sound")
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                            if (!defaultRingtoneUri.isNullOrBlank()) {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(defaultRingtoneUri))
                            }
                        }
                        ringtonePickerLauncher.launch(intent)
                    }
                )

                HorizontalDivider(
                    modifier = Modifier.padding(start = 68.dp, end = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                )

                // Default Alarm Sound with preview button
                ModernSettingsRow(
                    icon = Icons.Outlined.Alarm,
                    iconTint = Color(0xFFF43F5E),
                    iconContainerColor = Color(0xFFF43F5E).copy(alpha = 0.12f),
                    title = "Default Full Alarm Sound",
                    subtitle = SettingsRepository.getRingtoneTitle(context, defaultAlarmRingtoneUri),
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { playRingtonePreview("alarm", defaultAlarmRingtoneUri) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (currentlyPlayingSoundType == "alarm")
                                        Icons.Outlined.Stop
                                    else
                                        Icons.Outlined.PlayArrow,
                                    contentDescription = "Preview Alarm Sound",
                                    tint = if (currentlyPlayingSoundType == "alarm")
                                        MaterialTheme.colorScheme.error
                                    else
                                        MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                        }
                    },
                    onClick = {
                        stopRingtonePreview()
                        pickingSettingsSoundType = "alarm"
                        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM or RingtoneManager.TYPE_RINGTONE)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Default Alarm Sound")
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                            if (!defaultAlarmRingtoneUri.isNullOrBlank()) {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(defaultAlarmRingtoneUri))
                            }
                        }
                        ringtonePickerLauncher.launch(intent)
                    }
                )

                HorizontalDivider(
                    modifier = Modifier.padding(start = 68.dp, end = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                )

                // Default Full Alarm for Tasks switch
                ModernSettingsRow(
                    icon = Icons.Outlined.AlarmOn,
                    iconTint = Color(0xFFEA580C),
                    iconContainerColor = Color(0xFFEA580C).copy(alpha = 0.12f),
                    title = "Full Alarm by Default",
                    subtitle = if (defaultAlarmEnabled)
                        "Full alarm screen enabled when adding tasks"
                    else
                        "Notification only by default (full alarm off)",
                    trailing = {
                        Switch(
                            checked = defaultAlarmEnabled,
                            onCheckedChange = { newState ->
                                SettingsRepository.setDefaultAlarmEnabled(newState)
                            }
                        )
                    },
                    onClick = {
                        SettingsRepository.setDefaultAlarmEnabled(!defaultAlarmEnabled)
                    }
                )

                HorizontalDivider(
                    modifier = Modifier.padding(start = 68.dp, end = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                )

                // In-App Notifications
                ModernSettingsRow(
                    icon = Icons.Outlined.Notifications,
                    iconTint = Color(0xFF6366F1),
                    iconContainerColor = Color(0xFF6366F1).copy(alpha = 0.12f),
                    title = "Task Notifications",
                    subtitle = if (notificationsEnabled) "Active in TaskX" else "Disabled in TaskX",
                    trailing = {
                        Switch(
                            checked = notificationsEnabled,
                            onCheckedChange = { newState ->
                                SettingsRepository.setNotificationsEnabled(newState)
                            }
                        )
                    },
                    onClick = {
                        SettingsRepository.setNotificationsEnabled(!notificationsEnabled)
                    }
                )

                HorizontalDivider(
                    modifier = Modifier.padding(start = 68.dp, end = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                )

                // Default Reminder Time
                val formattedTime = run {
                    val cal = Calendar.getInstance().apply {
                        timeInMillis = 0
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        add(Calendar.MILLISECOND, defaultTime.toInt())
                    }
                    SimpleDateFormat("h:mm a", Locale.getDefault()).format(cal.time)
                }

                ModernSettingsRow(
                    icon = Icons.Outlined.Schedule,
                    iconTint = Color(0xFF0284C7),
                    iconContainerColor = Color(0xFF0284C7).copy(alpha = 0.12f),
                    title = "Default Reminder Time",
                    subtitle = "New tasks without time will default to $formattedTime",
                    trailing = {
                        TextBadge(
                            text = formattedTime,
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    onClick = {
                        val cal = Calendar.getInstance().apply {
                            timeInMillis = 0
                            set(Calendar.HOUR_OF_DAY, 0)
                            set(Calendar.MINUTE, 0)
                            add(Calendar.MILLISECOND, defaultTime.toInt())
                        }
                        android.app.TimePickerDialog(
                            context,
                            { _, h, m ->
                                SettingsRepository.setDefaultReminderTime((h * 3600000L) + (m * 60000L))
                            },
                            cal.get(Calendar.HOUR_OF_DAY),
                            cal.get(Calendar.MINUTE),
                            false
                        ).show()
                    }
                )

                HorizontalDivider(
                    modifier = Modifier.padding(start = 68.dp, end = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                )

                // Test Alert Button
                ModernSettingsRow(
                    icon = Icons.Outlined.NotificationsActive,
                    iconTint = Color(0xFFA855F7),
                    iconContainerColor = Color(0xFFA855F7).copy(alpha = 0.12f),
                    title = "Test Notification & Alert Sound",
                    subtitle = "Trigger instant test reminder with active sound",
                    trailing = {
                        FilledTonalButton(
                            onClick = {
                                AlarmReceiver.showNotification(
                                    context = context,
                                    taskId = 88888,
                                    title = "TaskX Reminder Test",
                                    desc = "Your task notification & sound alert is working perfectly!",
                                    ringtoneUriStr = defaultRingtoneUri,
                                    hasAlarm = false
                                )
                                Toast.makeText(context, "Test alert sent with custom sound!", Toast.LENGTH_SHORT).show()
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Test", style = MaterialTheme.typography.labelMedium)
                        }
                    },
                    onClick = {
                        AlarmReceiver.showNotification(
                            context = context,
                            taskId = 88888,
                            title = "TaskX Reminder Test",
                            desc = "Your task notification & sound alert is working perfectly!",
                            ringtoneUriStr = defaultRingtoneUri,
                            hasAlarm = false
                        )
                        Toast.makeText(context, "Test alert sent with custom sound!", Toast.LENGTH_SHORT).show()
                    }
                )
            }

            // 5. System Permissions & Health
            SettingsCardGroup(title = "System Permissions") {
                ModernSettingsRow(
                    icon = if (sysNotificationsEnabled) Icons.Outlined.CheckCircle else Icons.Outlined.Warning,
                    iconTint = if (sysNotificationsEnabled) Color(0xFF10B981) else Color(0xFFEF4444),
                    iconContainerColor = (if (sysNotificationsEnabled) Color(0xFF10B981) else Color(0xFFEF4444)).copy(alpha = 0.12f),
                    title = "Phone Notification Permission",
                    subtitle = if (sysNotificationsEnabled) "Granted by Android OS" else "Blocked! Tap to enable in system settings",
                    trailing = {
                        PermissionStatusBadge(
                            isGranted = sysNotificationsEnabled,
                            grantedText = "Granted",
                            blockedText = "Blocked"
                        )
                    },
                    onClick = {
                        try {
                            val intent = Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                            }
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            Toast.makeText(context, "Open Phone Settings > Apps > TaskX > Notifications", Toast.LENGTH_LONG).show()
                        }
                    }
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 68.dp, end = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                    )

                    ModernSettingsRow(
                        icon = if (canScheduleExact) Icons.Outlined.CheckCircle else Icons.Outlined.Warning,
                        iconTint = if (canScheduleExact) Color(0xFF10B981) else Color(0xFFF59E0B),
                        iconContainerColor = (if (canScheduleExact) Color(0xFF10B981) else Color(0xFFF59E0B)).copy(alpha = 0.12f),
                        title = "Exact Alarms & Reminders",
                        subtitle = if (canScheduleExact) "Allowed for exact second timing" else "Restricted! Tap to enable exact alerts",
                        trailing = {
                            PermissionStatusBadge(
                                isGranted = canScheduleExact,
                                grantedText = "Allowed",
                                blockedText = "Restricted"
                            )
                        },
                        onClick = {
                            try {
                                val intent = Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                Toast.makeText(context, "Open Phone Settings > Apps > Special Access > Alarms & Reminders", Toast.LENGTH_LONG).show()
                            }
                        }
                    )
                }
            }

            // 6. About & Account
            SettingsCardGroup(title = "About & Account") {
                ModernSettingsRow(
                    icon = Icons.AutoMirrored.Outlined.HelpOutline,
                    iconTint = Color(0xFF64748B),
                    iconContainerColor = Color(0xFF64748B).copy(alpha = 0.12f),
                    title = "Help & Support",
                    subtitle = "Shortcuts, tips and documentation",
                    trailing = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                    },
                    onClick = {
                        Toast.makeText(context, "TaskX Help Center & Guides", Toast.LENGTH_SHORT).show()
                    }
                )

                HorizontalDivider(
                    modifier = Modifier.padding(start = 68.dp, end = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                )

                ModernSettingsRow(
                    icon = Icons.Outlined.Info,
                    iconTint = Color(0xFF3B82F6),
                    iconContainerColor = Color(0xFF3B82F6).copy(alpha = 0.12f),
                    title = "About TaskX",
                    subtitle = "Version 1.4.0 (Build 4)",
                    trailing = {
                        TextBadge(
                            text = "v1.4.0",
                            color = MaterialTheme.colorScheme.secondary
                        )
                    },
                    onClick = { showAboutDialog = true }
                )

                HorizontalDivider(
                    modifier = Modifier.padding(start = 68.dp, end = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                )

                ModernSettingsRow(
                    icon = Icons.AutoMirrored.Outlined.ExitToApp,
                    iconTint = MaterialTheme.colorScheme.error,
                    iconContainerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                    title = "Log Out",
                    subtitle = "Signed in as $displayEmail",
                    titleColor = MaterialTheme.colorScheme.error,
                    trailing = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                        )
                    },
                    onClick = { showLogoutDialog = true }
                )
            }

            // App Footer
            AppFooter(version = "1.4.0")

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // Modern Dialogs
    if (showThemeDialog) {
        ModernThemeDialog(
            currentTheme = themeMode,
            onDismiss = { showThemeDialog = false },
            onSelectTheme = { selected ->
                SettingsRepository.setTheme(selected)
                showThemeDialog = false
            }
        )
    }

    if (showAccountDialog) {
        ModernAccountDialog(
            name = displayName,
            email = displayEmail,
            photoUri = currentPhotoUri,
            onDismiss = { showAccountDialog = false }
        )
    }

    if (showAboutDialog) {
        ModernAboutDialog(onDismiss = { showAboutDialog = false })
    }

    if (showLogoutDialog) {
        ModernLogoutDialog(
            email = displayEmail,
            onDismiss = { showLogoutDialog = false },
            onConfirmLogout = {
                SettingsRepository.logout(context) {
                    showLogoutDialog = false
                    onBack()
                }
            }
        )
    }
}

// ==========================================
// Reusable Modern UI Components
// ==========================================

@Composable
fun UserProfileHeroCard(
    displayName: String,
    displayEmail: String,
    photoUri: String?,
    onAccountClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onAccountClick)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                shape = RoundedCornerShape(20.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.tertiary
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (!photoUri.isNullOrBlank()) {
                    AsyncImage(
                        model = photoUri,
                        contentDescription = "Profile Photo",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                } else {
                    val initial = displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "U"
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = displayEmail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                // Supabase Sync Active Badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF10B981).copy(alpha = 0.12f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF10B981))
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Supabase Cloud Active",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF059669)
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Account Details",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
fun SettingsCardGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.1.sp),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)
        )
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(18.dp)
                )
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                content()
            }
        }
    }
}

@Composable
fun ModernSettingsRow(
    icon: ImageVector,
    iconTint: Color,
    iconContainerColor: Color,
    title: String,
    subtitle: String? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    trailing: @Composable (() -> Unit)? = null,
    onClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Squircle Icon Container
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconContainerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = titleColor
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
            }
        }

        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun TextBadge(text: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = color.copy(alpha = 0.7f),
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
fun PermissionStatusBadge(isGranted: Boolean, grantedText: String, blockedText: String) {
    val bg = if (isGranted) Color(0xFF10B981).copy(alpha = 0.12f) else Color(0xFFEF4444).copy(alpha = 0.12f)
    val fg = if (isGranted) Color(0xFF059669) else Color(0xFFDC2626)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(fg)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = if (isGranted) grantedText else blockedText,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg
        )
    }
}

@Composable
fun AppFooter(version: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "TaskX • Modern To-Do & Reminders",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Version $version (Release Build)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )
    }
}

// ==========================================
// Modern Dialog Implementations
// ==========================================

@Composable
fun ModernThemeDialog(
    currentTheme: String,
    onDismiss: () -> Unit,
    onSelectTheme: (String) -> Unit
) {
    val themes = listOf(
        Triple("System", "Follow Android system setting", Icons.Outlined.BrightnessAuto),
        Triple("Light", "Clean, high-contrast light theme", Icons.Outlined.LightMode),
        Triple("Dark", "Sleek, battery-friendly dark theme", Icons.Outlined.DarkMode)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Palette,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Select Appearance",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                themes.forEach { (mode, desc, icon) ->
                    val isSelected = currentTheme.equals(mode, ignoreCase = true)
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected)
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                            else
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectTheme(mode) }
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected)
                                    MaterialTheme.colorScheme.primary
                                else
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                                shape = RoundedCornerShape(14.dp)
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$mode Mode",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                )
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}

@Composable
fun ModernAccountDialog(
    name: String,
    email: String,
    photoUri: String?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text("Account Details", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.tertiary
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (!photoUri.isNullOrBlank()) {
                        AsyncImage(
                            model = photoUri,
                            contentDescription = "Profile Photo",
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    } else {
                        val initial = name.firstOrNull()?.uppercaseChar()?.toString() ?: "U"
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(text = name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(text = email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Spacer(modifier = Modifier.height(16.dp))

                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Cloud Sync", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Supabase Active", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Color(0xFF059669))
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Realtime Status", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Connected", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
fun ModernAboutDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text("About TaskX", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "TaskX • Modern ToDo App",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Version 1.4.0 (Build 4)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "A full-featured, cloud-synchronized task manager with intelligent repeat intervals, full-screen alarms, custom notification ringtones, and offline-first Room caching.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "• Built with Jetpack Compose & Material 3\n• Realtime Supabase Cloud Synchronization\n• Full Alarm & Custom Sound Alerts\n• GitHub: 535rdt/TaskX",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Awesome")
            }
        }
    )
}

@Composable
fun ModernLogoutDialog(
    email: String,
    onDismiss: () -> Unit,
    onConfirmLogout: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ExitToApp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text("Log Out of TaskX?", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        },
        text = {
            Text(
                text = "Are you sure you want to log out from $email? Your local cached tasks will remain safe.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmLogout,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Log Out")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
