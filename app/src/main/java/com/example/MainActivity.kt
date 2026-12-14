package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Person
import com.example.ui.icons.ChatBubble
import com.example.ui.icons.ChatBubbleOutline
import com.example.ui.icons.FaceRetouchingNatural
import com.example.ui.icons.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import com.example.ui.icons.WarningAmber
import androidx.compose.material3.Surface
import com.example.ads.SosiaAdsManager
import com.example.data.AdminFirestoreRepository
import com.example.data.GlobalSosiaMatch
import com.example.data.ReportTargetType
import com.example.data.SosiaFirestoreRepository
import com.example.data.WorldCityPreset
import com.example.firebase.authStateFlow
import com.example.firebase.configureAppCheck
import com.example.firebase.signOut
import com.example.loyalty.LoyaltyReminderManager
import com.example.ui.AdminViewModel
import com.example.ui.SosiaViewModel
import com.example.ui.StreamState
import com.example.ui.components.PublishProfileDialog
import com.example.ui.components.SosiaAdBanner
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatConversationScreen
import com.example.ui.screens.ChatsInboxScreen
import com.example.ui.screens.GlobalAtlasScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.MaintenanceModeScreen
import com.example.ui.screens.ScanScreen
import com.example.ui.theme.DesignSystemPreferenceStore
import com.example.ui.theme.LocalSosiaDesignTokens
import com.example.ui.theme.SosiaDesignSystem
import com.example.ui.theme.SosiaTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent BEFORE any UI, ViewModel, or Firebase calls.
        configureAppCheck(this, intent)
        SosiaAdsManager.initializeConsentAndAds(this)
        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            var activeDesignSystem by remember(context) {
                mutableStateOf(DesignSystemPreferenceStore.loadCached(context))
            }
            SosiaTheme(designSystem = activeDesignSystem) {
                SosiaAppRoot(
                    onDesignSystemChanged = { resolved ->
                        if (activeDesignSystem != resolved) {
                            activeDesignSystem = resolved
                        }
                    },
                )
            }
        }
    }
}

private enum class SosiaDestination(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTagName: String,
) {
    SCAN(
        labelRes = R.string.nav_scan,
        selectedIcon = Icons.Filled.FaceRetouchingNatural,
        unselectedIcon = Icons.Outlined.FaceRetouchingNatural,
        testTagName = "nav_tab_scan",
    ),
    GLOBAL(
        labelRes = R.string.nav_global,
        selectedIcon = Icons.Filled.Public,
        unselectedIcon = Icons.Outlined.Public,
        testTagName = "nav_tab_global",
    ),
    CHATS(
        labelRes = R.string.nav_chats,
        selectedIcon = Icons.Filled.ChatBubble,
        unselectedIcon = Icons.Outlined.ChatBubbleOutline,
        testTagName = "nav_tab_chats",
    ),
    HISTORY(
        labelRes = R.string.nav_history,
        selectedIcon = Icons.Filled.Person,
        unselectedIcon = Icons.Outlined.Person,
        testTagName = "nav_tab_history",
    ),
}

@Composable
private fun SosiaAppRoot(
    onDesignSystemChanged: (SosiaDesignSystem) -> Unit,
) {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* AuthStateFlow triggers transition automatically */ })
    } else {
        key(user.uid) {
            SosiaAuthenticatedShell(
                currentUserId = user.uid,
                currentUserName = user.displayName?.takeIf { it.isNotBlank() } ?: "Sosia Explorer",
                currentUserEmail = user.email,
                currentUserAvatarUrl = user.photoUrl?.toString(),
                onDesignSystemChanged = onDesignSystemChanged,
            )
        }
    }
}

@Composable
private fun SosiaAuthenticatedShell(
    currentUserId: String,
    currentUserName: String,
    currentUserEmail: String?,
    currentUserAvatarUrl: String?,
    onDesignSystemChanged: (SosiaDesignSystem) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }

    val viewModel: SosiaViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val versionName = runCatching {
                    app.packageManager.getPackageInfo(app.packageName, 0).versionName
                }.getOrNull().orEmpty().ifBlank { "1.0" }
                SosiaViewModel(
                    firestoreRepo = SosiaFirestoreRepository(db),
                    adminRepo = AdminFirestoreRepository(db),
                    currentUserId = currentUserId,
                    currentUserName = currentUserName,
                    currentUserEmail = currentUserEmail,
                    currentUserAvatarUrl = currentUserAvatarUrl,
                    appVersion = versionName,
                    localeTag = Locale.getDefault().toLanguageTag(),
                )
            }
        },
    )

    var selectedTab by rememberSaveable { mutableStateOf(SosiaDestination.SCAN) }
    var showPublishDialog by remember { mutableStateOf(false) }
    var showAdminPanel by rememberSaveable { mutableStateOf(false) }
    var pendingAtlasMatch by remember { mutableStateOf<GlobalSosiaMatch?>(null) }

    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val ownProfileState by viewModel.ownProfileState.collectAsStateWithLifecycle()
    val activeChatTarget by viewModel.activeChatTarget.collectAsStateWithLifecycle()
    val activeChatMessagesState by viewModel.activeChatMessagesState.collectAsStateWithLifecycle()
    val isSendingMessage by viewModel.isSendingMessage.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val featureFlags by viewModel.featureFlags.collectAsStateWithLifecycle()
    val loyaltyStatus by viewModel.loyaltyStatus.collectAsStateWithLifecycle()
    val isAdsInitialized by SosiaAdsManager.isSdkInitialized.collectAsStateWithLifecycle()
    val canRequestAds by SosiaAdsManager.canRequestAds.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(featureFlags.designSystemTheme) {
        val resolved = SosiaDesignSystem.fromWireValue(featureFlags.designSystemTheme)
        DesignSystemPreferenceStore.saveCached(context, resolved)
        onDesignSystemChanged(resolved)
    }

    LaunchedEffect(featureFlags.loyaltyEnabled) {
        LoyaltyReminderManager.syncRemoteLoyaltyFlag(context, featureFlags.loyaltyEnabled)
    }

    LaunchedEffect(loyaltyStatus.lastCheckInDate, loyaltyStatus.currentStreak) {
        if (loyaltyStatus.lastCheckInDate.isNotBlank()) {
            LoyaltyReminderManager.recordLocalCheckIn(
                context = context,
                lastCheckInDate = loyaltyStatus.lastCheckInDate,
                currentStreak = loyaltyStatus.currentStreak,
            )
        }
    }

    LaunchedEffect(featureFlags.rewardedAdsEnabled, isAdsInitialized, canRequestAds) {
        if (featureFlags.rewardedAdsEnabled && isAdsInitialized && canRequestAds) {
            SosiaAdsManager.preloadRewardedAd(context)
        }
    }

    LaunchedEffect(statusBanner) {
        val message = statusBanner
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearStatusBanner()
        }
    }

    if (showAdminPanel && isAdmin) {
        val adminViewModel: AdminViewModel = viewModel(
            key = "admin_$currentUserId",
            factory = viewModelFactory {
                initializer {
                    AdminViewModel(
                        adminRepo = viewModel.adminRepo,
                        adminEmail = currentUserEmail.orEmpty(),
                    )
                }
            },
        )
        AdminDashboardScreen(
            adminViewModel = adminViewModel,
            onBack = { showAdminPanel = false },
        )
        return
    }

    if (featureFlags.maintenanceMode && !isAdmin) {
        MaintenanceModeScreen(
            onSignOutClick = {
                signOut(credentialManager = credentialManager, scope = scope)
            },
        )
        return
    }

    val currentChat = activeChatTarget
    if (currentChat != null) {
        ChatConversationScreen(
            target = currentChat,
            messagesState = activeChatMessagesState,
            currentUserId = currentUserId,
            isSending = isSendingMessage,
            snackbarHostState = snackbarHostState,
            onSendMessage = viewModel::sendChatMessage,
            onReportChat = { reason, details ->
                viewModel.reportContent(
                    context = context,
                    reportedUserId = currentChat.otherUserId,
                    targetType = ReportTargetType.CHAT,
                    reason = reason,
                    targetId = currentChat.chatId,
                    details = details,
                )
            },
            onBlockUser = {
                viewModel.blockUser(
                    context = context,
                    targetUserId = currentChat.otherUserId,
                    displayName = currentChat.otherDisplayName,
                )
            },
            onBack = viewModel::closeActiveChat,
        )
        return
    }

    // Back button from secondary tabs returns cleanly to the Scan home tab
    BackHandler(enabled = selectedTab != SosiaDestination.SCAN) {
        selectedTab = SosiaDestination.SCAN
    }

    val activeDesign = LocalSosiaDesignTokens.current.designSystem
    val useCrispSurfaceNav = activeDesign == SosiaDesignSystem.TINDER || activeDesign == SosiaDesignSystem.MATCHA
    val navContainerColor = if (useCrispSurfaceNav) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val navBarItemColors = if (useCrispSurfaceNav) {
        NavigationBarItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.primary,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        NavigationBarItemDefaults.colors()
    }
    val navRailItemColors = if (useCrispSurfaceNav) {
        NavigationRailItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.primary,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        NavigationRailItemDefaults.colors()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (featureFlags.bannerAdsEnabled) {
                            SosiaAdBanner()
                        }
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = navContainerColor,
                        ) {
                            SosiaDestination.entries.forEach { destination ->
                                val selected = selectedTab == destination
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { selectedTab = destination },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                                            contentDescription = stringResource(destination.labelRes),
                                        )
                                    },
                                    label = { Text(stringResource(destination.labelRes)) },
                                    colors = navBarItemColors,
                                    modifier = Modifier.testTag(destination.testTagName),
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = navContainerColor,
                    ) {
                        SosiaDestination.entries.forEach { destination ->
                            val selected = selectedTab == destination
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = destination },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                                        contentDescription = stringResource(destination.labelRes),
                                    )
                                },
                                label = { Text(stringResource(destination.labelRes)) },
                                colors = navRailItemColors,
                                modifier = Modifier.testTag(destination.testTagName),
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                    if (featureFlags.maintenanceMode && isAdmin) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAdminPanel = true },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Text(
                                    text = stringResource(R.string.admin_maintenance_bypass_banner),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        when (selectedTab) {
                            SosiaDestination.SCAN -> {
                                ScanScreen(
                                    viewModel = viewModel,
                                    onOpenGlobalAtlas = { selectedTab = SosiaDestination.GLOBAL },
                                    onOpenPublishDialog = { showPublishDialog = true },
                                    onSelectGlobalMatch = { match ->
                                        pendingAtlasMatch = match
                                        selectedTab = SosiaDestination.GLOBAL
                                    },
                                )
                            }

                            SosiaDestination.GLOBAL -> {
                                GlobalAtlasScreen(
                                    viewModel = viewModel,
                                    initialSelectedMatch = pendingAtlasMatch,
                                    onClearInitialSelectedMatch = { pendingAtlasMatch = null },
                                    onNavigateToScan = { selectedTab = SosiaDestination.SCAN },
                                    onOpenPublishDialog = { showPublishDialog = true },
                                    onOpenChatWithMatch = { match -> viewModel.openChatWithMatch(match) },
                                    onOpenChatWithProfile = { profile -> viewModel.openChatWithProfile(profile) },
                                )
                            }

                            SosiaDestination.CHATS -> {
                                ChatsInboxScreen(
                                    viewModel = viewModel,
                                    onOpenGlobalAtlas = { selectedTab = SosiaDestination.GLOBAL },
                                )
                            }

                            SosiaDestination.HISTORY -> {
                                HistoryScreen(
                                    viewModel = viewModel,
                                    onOpenScanTab = { selectedTab = SosiaDestination.SCAN },
                                    onOpenPublishDialog = { showPublishDialog = true },
                                    onOpenAdminPanel = { showAdminPanel = true },
                                    onSignOutClick = {
                                        signOut(credentialManager = credentialManager, scope = scope)
                                    },
                                )
                            }
                        }
                    }

                    if (useNavigationRail && featureFlags.bannerAdsEnabled) {
                        SosiaAdBanner()
                    }
                }
            }
        }
    }

    if (showPublishDialog) {
        val existingProfile = (ownProfileState as? StreamState.Success)?.data
        val existingPreset = existingProfile?.takeIf { it.city.isNotBlank() && it.country.isNotBlank() }?.let {
            WorldCityPreset(
                city = it.city,
                country = it.country,
                latitude = it.latitude,
                longitude = it.longitude,
            )
        }
        PublishProfileDialog(
            initialAlias = existingProfile?.displayName ?: currentUserName,
            initialCityPreset = existingPreset,
            onDismiss = { showPublishDialog = false },
            onConfirm = { alias, cityPreset ->
                showPublishDialog = false
                viewModel.publishOwnProfile(
                    context = context,
                    displayName = alias,
                    cityPreset = cityPreset,
                    isPublic = true,
                )
            },
        )
    }
}
