package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.AttendanceRepository
import com.example.data.LeaveStatus
import com.example.data.UiState
import com.example.data.WorkSchedule
import com.example.data.signOutUser
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.EmployeeDashboardScreen
import com.example.ui.screens.EmployeesScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LeaveScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.ScheduleScreen
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    HOME("Beranda", Icons.Filled.Home, Icons.Outlined.Home, "tab_home"),
    HISTORY("Riwayat", Icons.Filled.History, Icons.Outlined.History, "tab_history"),
    LEAVE("Izin", Icons.Filled.EventNote, Icons.Outlined.EventNote, "tab_leave"),
    ADMIN("Admin", Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings, "tab_admin"),
    EMPLOYEES("Tim", Icons.Filled.Groups, Icons.Outlined.Groups, "tab_employees"),
    SCHEDULE("Jadwal", Icons.Filled.Schedule, Icons.Outlined.Schedule, "tab_schedule"),
    REPORTS("Laporan", Icons.Filled.Assessment, Icons.Outlined.Assessment, "tab_reports"),
    NOTIFICATIONS("Notif", Icons.Filled.Notifications, Icons.Filled.Notifications, "tab_notifications"),
    PROFILE("Profil", Icons.Filled.Person, Icons.Outlined.Person, "tab_profile")
}

@Composable
fun AppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedShell(
                currentUserId = user.uid,
                userEmail = user.email ?: "",
                emailVerified = user.isEmailVerified
            )
        }
    }
}

@Composable
private fun AuthenticatedShell(
    currentUserId: String,
    userEmail: String,
    emailVerified: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: AttendanceViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                AttendanceViewModel(
                    repository = AttendanceRepository(db),
                    currentUserId = currentUserId,
                    initialEmail = userEmail,
                    initialEmailVerified = emailVerified
                )
            }
        }
    )

    val bootstrapReady by viewModel.bootstrapReady.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val defaultScheduleState by viewModel.defaultSchedule.collectAsStateWithLifecycle()
    val schedulesState by viewModel.schedules.collectAsStateWithLifecycle()
    val holidaysState by viewModel.holidays.collectAsStateWithLifecycle()
    val employeesState by viewModel.employees.collectAsStateWithLifecycle()
    val allUsersState by viewModel.allUsers.collectAsStateWithLifecycle()
    val adminsState by viewModel.admins.collectAsStateWithLifecycle()
    val attendanceState by viewModel.attendanceRecords.collectAsStateWithLifecycle()
    val locationsState by viewModel.attendanceLocations.collectAsStateWithLifecycle()
    val leavesState by viewModel.leaveRequests.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notifications.collectAsStateWithLifecycle()
    val auditLogsState by viewModel.auditLogs.collectAsStateWithLifecycle()

    LaunchedEffect(snackbarMsg) {
        val msg = snackbarMsg
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    val navTabs = remember(isAdmin) {
        if (isAdmin) {
            listOf(AppTab.ADMIN, AppTab.HOME, AppTab.EMPLOYEES, AppTab.REPORTS, AppTab.PROFILE)
        } else {
            listOf(AppTab.HOME, AppTab.HISTORY, AppTab.LEAVE, AppTab.PROFILE)
        }
    }

    var currentTab by remember(isAdmin) {
        mutableStateOf(if (isAdmin) AppTab.ADMIN else AppTab.HOME)
    }

    // BackHandler returns secondary tabs to main tab cleanly
    val homeTab = if (isAdmin) AppTab.ADMIN else AppTab.HOME
    BackHandler(enabled = currentTab != homeTab) {
        currentTab = homeTab
    }

    val profile = (profileState as? UiState.Success)?.data
    val defaultSchedule = (defaultScheduleState as? UiState.Success)?.data ?: WorkSchedule(id = "default")
    val schedules = (schedulesState as? UiState.Success)?.data ?: emptyList()
    val holidays = (holidaysState as? UiState.Success)?.data ?: emptyList()
    val employees = (employeesState as? UiState.Success)?.data ?: emptyList()
    val allUsers = (allUsersState as? UiState.Success)?.data ?: emptyList()
    val admins = (adminsState as? UiState.Success)?.data ?: emptyList()
    val attendanceList = (attendanceState as? UiState.Success)?.data ?: emptyList()
    val locations = (locationsState as? UiState.Success)?.data ?: emptyList()
    val leaves = (leavesState as? UiState.Success)?.data ?: emptyList()
    val notifications = (notificationsState as? UiState.Success)?.data ?: emptyList()
    val auditLogs = (auditLogsState as? UiState.Success)?.data ?: emptyList()

    val unreadCount = remember(notifications) { notifications.count { !it.readFlag } }
    val pendingLeaveCount = remember(leaves) { leaves.count { it.parsedStatus() == LeaveStatus.PENDING } }
    val effectiveSchedule = remember(schedules, defaultSchedule, currentUserId) {
        schedules.firstOrNull { it.employeeUserId == currentUserId } ?: defaultSchedule
    }

    if (!bootstrapReady) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        val mainContent: @Composable (Modifier) -> Unit = { modifier ->
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.widthIn(max = 880.dp).fillMaxSize()) {
                    when (currentTab) {
                        AppTab.HOME -> EmployeeDashboardScreen(
                            profile = profile,
                            currentUserId = currentUserId,
                            isAdmin = isAdmin,
                            schedule = effectiveSchedule,
                            attendanceList = attendanceList,
                            unreadNotificationCount = unreadCount,
                            isBusy = isBusy,
                            onCheckIn = viewModel::checkIn,
                            onCheckOut = viewModel::checkOut,
                            onNavigateLeave = { currentTab = AppTab.LEAVE },
                            onNavigateHistory = { currentTab = AppTab.HISTORY },
                            onNavigateNotifications = { currentTab = AppTab.NOTIFICATIONS },
                            onShowMessage = viewModel::showMessage
                        )

                        AppTab.HISTORY -> HistoryScreen(
                            currentUserId = currentUserId,
                            attendanceList = attendanceList,
                            onLoadPhoto = viewModel::loadPhoto
                        )

                        AppTab.LEAVE -> LeaveScreen(
                            employeeName = profile?.displayName?.ifBlank { userEmail } ?: userEmail,
                            currentUserId = currentUserId,
                            isAdmin = isAdmin,
                            requests = leaves,
                            isBusy = isBusy,
                            onSubmitLeave = viewModel::submitLeave,
                            onReviewLeave = viewModel::reviewLeave,
                            onDeletePending = viewModel::deletePendingLeave,
                            onShowMessage = viewModel::showMessage
                        )

                        AppTab.ADMIN -> if (isAdmin) {
                            AdminDashboardScreen(
                                employees = employees,
                                attendanceList = attendanceList,
                                locations = locations,
                                pendingLeaveCount = pendingLeaveCount,
                                onLoadPhoto = viewModel::loadPhoto,
                                onCorrectAttendance = viewModel::correctAttendance,
                                onOpenLeaveTab = { currentTab = AppTab.LEAVE }
                            )
                        }

                        AppTab.EMPLOYEES -> if (isAdmin) {
                            EmployeesScreen(
                                employees = employees,
                                allUsers = allUsers,
                                admins = admins,
                                currentUserId = currentUserId,
                                isBusy = isBusy,
                                onSaveEmployee = viewModel::saveEmployee,
                                onDeleteEmployee = viewModel::deleteEmployee,
                                onToggleAdminRole = viewModel::toggleAdminRole
                            )
                        }

                        AppTab.SCHEDULE -> if (isAdmin) {
                            ScheduleScreen(
                                defaultSchedule = defaultSchedule,
                                schedules = schedules,
                                employees = employees,
                                holidays = holidays,
                                isBusy = isBusy,
                                onSaveSchedule = viewModel::saveSchedule,
                                onDeleteSchedule = viewModel::deleteSchedule,
                                onAddHoliday = viewModel::addHoliday,
                                onDeleteHoliday = viewModel::deleteHoliday
                            )
                        }

                        AppTab.REPORTS -> if (isAdmin) {
                            ReportsScreen(
                                attendanceList = attendanceList,
                                auditLogs = auditLogs,
                                onShowMessage = viewModel::showMessage
                            )
                        }

                        AppTab.NOTIFICATIONS -> NotificationsScreen(
                            notifications = notifications,
                            onMarkRead = viewModel::markNotificationRead
                        )

                        AppTab.PROFILE -> ProfileScreen(
                            profile = profile,
                            email = userEmail,
                            isAdmin = isAdmin,
                            onSignOut = {
                                signOutUser(credentialManager, scope)
                            }
                        )
                    }
                }
            }
        }

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        navTabs.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (isAdmin && currentTab == AppTab.ADMIN) {
                    androidx.compose.material3.FloatingActionButton(
                        onClick = { currentTab = AppTab.SCHEDULE },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("open_schedule_fab")
                    ) {
                        Icon(Icons.Filled.Schedule, contentDescription = "Atur jadwal kerja WIB")
                    }
                }
            }
        ) { innerPadding ->
            if (useRail) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail {
                        val railTabs = if (isAdmin) {
                            listOf(AppTab.ADMIN, AppTab.HOME, AppTab.EMPLOYEES, AppTab.SCHEDULE, AppTab.LEAVE, AppTab.REPORTS, AppTab.PROFILE)
                        } else {
                            navTabs
                        }
                        railTabs.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                    mainContent(Modifier.weight(1f))
                }
            } else {
                mainContent(Modifier.padding(innerPadding))
            }
        }
    }
}
