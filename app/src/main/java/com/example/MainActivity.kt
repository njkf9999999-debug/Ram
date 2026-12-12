package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.firebase.ChatAndCommunityRepository
import com.example.data.firebase.FeedAndContentRepository
import com.example.data.firebase.ProfileAndSocialRepository
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.data.network.NetworkMonitor
import com.example.data.prefs.UserPreferences
import com.example.ui.LinkupViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.GoogleAuthHelper
import com.example.ui.auth.OnboardingProfileScreen
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LinkupAvatar
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.formatRelativeTime
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CreatePostScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HomeFeedScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.LinkupTheme
import com.example.ui.theme.ThemeMode
import com.example.util.StringsL10n
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class LinkupTab {
    HOME, EXPLORE, CREATE, CHAT, PROFILE
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LinkupAppRoot()
        }
    }
}

@Composable
fun LinkupAppRoot() {
    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val activeUser = currentUser
    if (activeUser == null) {
        LinkupTheme(themeMode = ThemeMode.DARK) {
            AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        }
    } else {
        key(activeUser.uid) {
            AuthenticatedSession(user = activeUser)
        }
    }
}

@Composable
private fun AuthenticatedSession(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val db = remember(context) {
        val dbId = context.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(dbId)
    }
    val profileRepo = remember(db) { ProfileAndSocialRepository(db) }
    val feedRepo = remember(db) { FeedAndContentRepository(db) }
    val chatRepo = remember(db) { ChatAndCommunityRepository(db) }
    val prefs = remember(context) { UserPreferences(context) }
    val networkMonitor = remember(context) { NetworkMonitor(context) }

    val vm: LinkupViewModel = viewModel(
        key = user.uid,
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return LinkupViewModel(
                    currentUserId = user.uid,
                    currentUserEmail = user.email.orEmpty(),
                    profileRepo = profileRepo,
                    feedRepo = feedRepo,
                    chatRepo = chatRepo,
                    prefs = prefs,
                    networkMonitor = networkMonitor
                ) as T
            }
        }
    )

    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val language by vm.language.collectAsStateWithLifecycle()
    val myProfileState by vm.myProfileState.collectAsStateWithLifecycle()
    val isOnline by vm.isOnline.collectAsStateWithLifecycle()

    val signOutAction: () -> Unit = {
        GoogleAuthHelper.signOut(credentialManager = credentialManager, scope = scope)
    }

    LinkupTheme(themeMode = themeMode) {
        when (val state = myProfileState) {
            is UiState.Loading -> {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Connecting to LINKUP Cloud...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            is UiState.Error -> {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Unable to load profile", style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = signOutAction) {
                            Text("Sign Out & Retry")
                        }
                    }
                }
            }

            is UiState.Success -> {
                val myProfile = state.data
                if (myProfile == null) {
                    OnboardingProfileScreen(
                        onCreateProfile = { username, displayName, bio, category, avatarData ->
                            vm.createInitialProfile(username, displayName, bio, category, avatarData)
                        },
                        onSignOut = signOutAction
                    )
                } else {
                    MainLinkupShell(
                        viewModel = vm,
                        feedRepo = feedRepo,
                        myProfile = myProfile,
                        language = language,
                        isOnline = isOnline,
                        onSignOut = signOutAction
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainLinkupShell(
    viewModel: LinkupViewModel,
    feedRepo: FeedAndContentRepository,
    myProfile: PublicProfile,
    language: String,
    isOnline: Boolean,
    onSignOut: () -> Unit
) {
    var activeTab by remember { mutableStateOf(LinkupTab.HOME) }
    var createInitialMode by remember { mutableStateOf("LINK") }
    var exploreInitialQuery by remember { mutableStateOf("") }
    var inspectedUserId by remember { mutableStateOf<String?>(null) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showAdminDashboard by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val selectedProfile by viewModel.selectedProfile.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()

    val unreadMessagesCount = remember(conversationsState, myProfile.userId) {
        (conversationsState as? UiState.Success)?.data?.sumOf {
            (it.unreadCounts[myProfile.userId] ?: 0L).toInt()
        } ?: 0
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val openProfileOverlay: (String) -> Unit = { uid ->
        if (uid == myProfile.userId) {
            inspectedUserId = null
            showAdminDashboard = false
            activeTab = LinkupTab.PROFILE
        } else {
            inspectedUserId = uid
            viewModel.inspectProfile(uid)
        }
    }

    val navItems = listOf(
        Triple(LinkupTab.HOME, StringsL10n.tabHome(language), Icons.Default.Home),
        Triple(LinkupTab.EXPLORE, StringsL10n.tabExplore(language), Icons.Default.Explore),
        Triple(LinkupTab.CREATE, StringsL10n.tabCreate(language), Icons.Default.AddCircle),
        Triple(LinkupTab.CHAT, StringsL10n.tabChat(language), Icons.AutoMirrored.Filled.Chat),
        Triple(LinkupTab.PROFILE, StringsL10n.tabProfile(language), Icons.Default.Person)
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail && inspectedUserId == null && !showAdminDashboard) {
                    NavigationBar {
                        navItems.forEach { (tab, label, icon) ->
                            val isSelected = activeTab == tab
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = {
                                    if (tab == LinkupTab.CREATE) createInitialMode = "LINK"
                                    activeTab = tab
                                },
                                icon = {
                                    if (tab == LinkupTab.CHAT && unreadMessagesCount > 0) {
                                        BadgedBox(badge = { Badge { Text("$unreadMessagesCount") } }) {
                                            Icon(icon, contentDescription = label)
                                        }
                                    } else {
                                        Icon(icon, contentDescription = label)
                                    }
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && inspectedUserId == null && !showAdminDashboard) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        navItems.forEach { (tab, label, icon) ->
                            val isSelected = activeTab == tab
                            NavigationRailItem(
                                selected = isSelected,
                                onClick = {
                                    if (tab == LinkupTab.CREATE) createInitialMode = "LINK"
                                    activeTab = tab
                                },
                                icon = {
                                    if (tab == LinkupTab.CHAT && unreadMessagesCount > 0) {
                                        BadgedBox(badge = { Badge { Text("$unreadMessagesCount") } }) {
                                            Icon(icon, contentDescription = label)
                                        }
                                    } else {
                                        Icon(icon, contentDescription = label)
                                    }
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (!isOnline) {
                        OfflineStatusBanner(message = StringsL10n.offlineBanner(language))
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when {
                            showAdminDashboard && viewModel.isAdmin -> {
                                AdminDashboardScreen(
                                    viewModel = viewModel,
                                    onInspectProfile = { uid ->
                                        showAdminDashboard = false
                                        openProfileOverlay(uid)
                                    },
                                    onBack = { showAdminDashboard = false }
                                )
                            }

                            inspectedUserId != null -> {
                                BackHandler {
                                    inspectedUserId = null
                                    viewModel.inspectProfile(null)
                                }
                                val profile = selectedProfile
                                if (profile == null) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator()
                                    }
                                } else {
                                    ProfileScreen(
                                        targetProfile = profile,
                                        isMe = profile.userId == myProfile.userId,
                                        viewModel = viewModel,
                                        feedRepo = feedRepo,
                                        myProfile = myProfile,
                                        onBack = {
                                            inspectedUserId = null
                                            viewModel.inspectProfile(null)
                                        },
                                        onInspectProfile = openProfileOverlay,
                                        onStartDirectChat = { target ->
                                            viewModel.startDirectChat(myProfile, target) {
                                                inspectedUserId = null
                                                viewModel.inspectProfile(null)
                                                activeTab = LinkupTab.CHAT
                                            }
                                        },
                                        onOpenAdminDashboard = {},
                                        onSignOut = onSignOut
                                    )
                                }
                            }

                            else -> {
                                when (activeTab) {
                                    LinkupTab.HOME -> {
                                        HomeFeedScreen(
                                            viewModel = viewModel,
                                            feedRepo = feedRepo,
                                            myProfile = myProfile,
                                            language = language,
                                            onNavigateToCreate = { mode ->
                                                createInitialMode = mode
                                                activeTab = LinkupTab.CREATE
                                            },
                                            onInspectProfile = openProfileOverlay,
                                            onOpenNotifications = { showNotificationsSheet = true },
                                            onSearchHashtag = { tag ->
                                                exploreInitialQuery = "#$tag"
                                                activeTab = LinkupTab.EXPLORE
                                            }
                                        )
                                    }

                                    LinkupTab.EXPLORE -> {
                                        ExploreScreen(
                                            viewModel = viewModel,
                                            myProfile = myProfile,
                                            initialQuery = exploreInitialQuery,
                                            onInspectProfile = openProfileOverlay,
                                            onOpenGroupChat = {
                                                activeTab = LinkupTab.CHAT
                                            }
                                        )
                                    }

                                    LinkupTab.CREATE -> {
                                        CreatePostScreen(
                                            viewModel = viewModel,
                                            myProfile = myProfile,
                                            initialMode = createInitialMode,
                                            onPublished = { activeTab = LinkupTab.HOME }
                                        )
                                    }

                                    LinkupTab.CHAT -> {
                                        ChatScreen(
                                            viewModel = viewModel,
                                            myProfile = myProfile
                                        )
                                    }

                                    LinkupTab.PROFILE -> {
                                        ProfileScreen(
                                            targetProfile = myProfile,
                                            isMe = true,
                                            viewModel = viewModel,
                                            feedRepo = feedRepo,
                                            myProfile = myProfile,
                                            onInspectProfile = openProfileOverlay,
                                            onStartDirectChat = {},
                                            onOpenAdminDashboard = { showAdminDashboard = true },
                                            onSignOut = onSignOut
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Notifications Modal Sheet
    if (showNotificationsSheet) {
        ModalBottomSheet(onDismissRequest = { showNotificationsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Notifications", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (notifications.any { !it.read }) {
                        TextButton(onClick = { viewModel.markAllNotificationsRead() }) {
                            Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Mark all read")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (notifications.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Default.Notifications,
                        title = "You're all caught up",
                        subtitle = "Likes, comments, new followers, and friend requests will appear here."
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(notifications, key = { it.id }) { item ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.markNotificationRead(item.id)
                                        showNotificationsSheet = false
                                        if (item.actorId.isNotBlank()) {
                                            openProfileOverlay(item.actorId)
                                        }
                                    },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (item.read) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LinkupAvatar(imageData = item.actorAvatar, displayName = item.actorName, size = 38.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.message, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            text = formatRelativeTime(item.createdAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}
