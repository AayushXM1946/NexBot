package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.core.AppPreferences
import com.example.core.CryptoVault
import com.example.core.configureAppCheck
import com.example.data.remote.DiscordApiService
import com.example.data.repository.AiStudioRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.BotRepository
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AiStudioScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BotDetailScreen
import com.example.ui.screens.BotsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.attemptAutoSignIn
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DiscordBlurple
import com.example.ui.theme.NexBotTheme
import com.example.ui.theme.StatusOnline
import com.example.ui.viewmodel.AiStudioViewModel
import com.example.ui.viewmodel.BotDetailViewModel
import com.example.ui.viewmodel.BotsViewModel
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.UserProfileViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private object Routes {
    const val DASHBOARD = "dashboard"
    const val BOTS = "bots"
    const val AI_STUDIO = "ai_studio"
    const val ACCOUNT = "account"
    const val BOT_DETAIL = "bot_detail/{botId}"

    fun botDetail(botId: String): String = "bot_detail/$botId"
}

private data class TopLevelTab(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val testTag: String
)

private val TopLevelTabs = listOf(
    TopLevelTab(Routes.DASHBOARD, R.string.nav_dashboard, Icons.Filled.Dashboard, "nav_dashboard"),
    TopLevelTab(Routes.BOTS, R.string.nav_bots, Icons.Filled.SmartToy, "nav_bots"),
    TopLevelTab(Routes.AI_STUDIO, R.string.nav_ai_studio, Icons.Filled.AutoAwesome, "nav_ai_studio"),
    TopLevelTab(Routes.ACCOUNT, R.string.nav_account, Icons.Filled.Person, "nav_account")
)

class MainActivity : ComponentActivity() {

    private val _pendingOAuthUri = MutableStateFlow<Uri?>(null)
    private val pendingOAuthUri: StateFlow<Uri?> = _pendingOAuthUri.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureAppCheck(this, intent)
        captureOAuthDeepLink(intent)

        setContent {
            val context = LocalContext.current
            val appContext = context.applicationContext
            val appPreferences = remember(appContext) { AppPreferences(appContext) }
            val cryptoVault = remember(appContext) { CryptoVault(appContext) }
            val discordApi = remember { DiscordApiService.create() }
            val db = remember(appContext) {
                FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
            }
            val authRepository = remember(db, discordApi, cryptoVault, appPreferences) {
                AuthRepository(db = db, discordApi = discordApi, cryptoVault = cryptoVault, appPreferences = appPreferences)
            }
            val botRepository = remember(db, discordApi, cryptoVault) {
                BotRepository(db = db, discordApi = discordApi, cryptoVault = cryptoVault)
            }
            val aiRepository = remember { AiStudioRepository() }

            val localTheme by appPreferences.themePreferenceFlow.collectAsStateWithLifecycle(initialValue = "dark")
            val savedDiscordClientId by appPreferences.discordClientIdFlow.collectAsStateWithLifecycle(initialValue = "")
            val oauthCallbackUri by pendingOAuthUri.collectAsStateWithLifecycle()

            var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }
            var pendingDiscordLaunchAfterAuth by remember { mutableStateOf(false) }

            DisposableEffect(Unit) {
                val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                    currentUser = firebaseAuth.currentUser
                }
                Firebase.auth.addAuthStateListener(listener)
                onDispose {
                    Firebase.auth.removeAuthStateListener(listener)
                }
            }

            val credentialManager = remember(context) { CredentialManager.create(context) }
            val scope = rememberCoroutineScope()

            LaunchedEffect(Unit) {
                if (Firebase.auth.currentUser == null) {
                    attemptAutoSignIn(
                        context = context,
                        credentialManager = credentialManager,
                        onAuthSuccess = {
                            currentUser = Firebase.auth.currentUser
                        },
                        onUnauthenticated = {},
                        scope = scope
                    )
                }
            }

            val user = currentUser
            if (user == null) {
                NexBotTheme(themePreference = localTheme) {
                    AuthScreen(
                        savedDiscordClientId = savedDiscordClientId,
                        onSaveDiscordClientId = { clientId ->
                            scope.launch { appPreferences.setDiscordClientId(clientId) }
                        },
                        onAuthSuccess = { launchDiscordAfterLogin ->
                            pendingDiscordLaunchAfterAuth = launchDiscordAfterLogin
                            currentUser = Firebase.auth.currentUser
                        }
                    )
                }
            } else {
                key(user.uid) {
                    AuthenticatedStudioApp(
                        firebaseUser = user,
                        localThemePreference = localTheme,
                        pendingDiscordLaunchAfterAuth = pendingDiscordLaunchAfterAuth,
                        onConsumedDiscordLaunchAfterAuth = { pendingDiscordLaunchAfterAuth = false },
                        pendingOAuthUri = oauthCallbackUri,
                        onConsumedOAuthUri = { _pendingOAuthUri.value = null },
                        authRepository = authRepository,
                        botRepository = botRepository,
                        aiRepository = aiRepository,
                        appPreferences = appPreferences,
                        onLaunchExternalIntent = { externalIntent ->
                            startActivity(externalIntent)
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureOAuthDeepLink(intent)
    }

    private fun captureOAuthDeepLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "nexbot" && data.host == "oauth") {
            _pendingOAuthUri.value = data
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedStudioApp(
    firebaseUser: FirebaseUser,
    localThemePreference: String,
    pendingDiscordLaunchAfterAuth: Boolean,
    onConsumedDiscordLaunchAfterAuth: () -> Unit,
    pendingOAuthUri: Uri?,
    onConsumedOAuthUri: () -> Unit,
    authRepository: AuthRepository,
    botRepository: BotRepository,
    aiRepository: AiStudioRepository,
    appPreferences: AppPreferences,
    onLaunchExternalIntent: (Intent) -> Unit
) {
    val uid = firebaseUser.uid
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val userProfileViewModel: UserProfileViewModel = viewModel(
        key = "profile_$uid",
        factory = viewModelFactory {
            initializer {
                UserProfileViewModel(
                    authRepository = authRepository,
                    appPreferences = appPreferences,
                    currentUserId = uid
                )
            }
        }
    )

    val botsViewModel: BotsViewModel = viewModel(
        key = "bots_$uid",
        factory = viewModelFactory {
            initializer {
                BotsViewModel(
                    botRepository = botRepository,
                    currentUserId = uid
                )
            }
        }
    )

    val aiStudioViewModel: AiStudioViewModel = viewModel(
        key = "ai_$uid",
        factory = viewModelFactory {
            initializer {
                AiStudioViewModel(
                    aiRepository = aiRepository,
                    botRepository = botRepository,
                    currentUserId = uid
                )
            }
        }
    )

    val profileState by userProfileViewModel.profileState.collectAsStateWithLifecycle()
    val discordClientId by userProfileViewModel.discordClientId.collectAsStateWithLifecycle()
    val isProfileBusy by userProfileViewModel.isBusy.collectAsStateWithLifecycle()
    val profileFeedback by userProfileViewModel.feedbackMessage.collectAsStateWithLifecycle()

    val botsState by botsViewModel.botsState.collectAsStateWithLifecycle()
    val isBotsBusy by botsViewModel.isBusy.collectAsStateWithLifecycle()
    val botsFeedback by botsViewModel.feedback.collectAsStateWithLifecycle()

    val aiCommandState by aiStudioViewModel.commandState.collectAsStateWithLifecycle()
    val aiEmbedState by aiStudioViewModel.embedState.collectAsStateWithLifecycle()
    val aiWelcomeModState by aiStudioViewModel.welcomeModState.collectAsStateWithLifecycle()
    val aiFeedback by aiStudioViewModel.applyMessage.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    var openConnectBotInitially by remember { mutableStateOf(false) }

    LaunchedEffect(uid) {
        val result = authRepository.ensureUserProfile(firebaseUser)
        if (result.isFailure) {
            snackbarHostState.showSnackbar(
                result.exceptionOrNull()?.localizedMessage ?: "Failed to sync cloud profile."
            )
        }
    }

    LaunchedEffect(uid, pendingOAuthUri) {
        if (pendingOAuthUri != null) {
            val uriToProcess = pendingOAuthUri
            onConsumedOAuthUri()
            userProfileViewModel.processDiscordCallback(uriToProcess)
        }
    }

    LaunchedEffect(pendingDiscordLaunchAfterAuth, discordClientId) {
        if (pendingDiscordLaunchAfterAuth) {
            onConsumedDiscordLaunchAfterAuth()
            val activeClientId = appPreferences.getDiscordClientId()
            if (activeClientId.isNotBlank()) {
                userProfileViewModel.launchDiscordOAuth(
                    clientId = activeClientId,
                    includeEmail = false,
                    onLaunchIntent = onLaunchExternalIntent
                )
            } else {
                navController.navigate(Routes.ACCOUNT) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
                snackbarHostState.showSnackbar("Enter your Discord Application Client ID in Account to finish linking Discord.")
            }
        }
    }

    LaunchedEffect(profileFeedback) {
        profileFeedback?.let { msg ->
            userProfileViewModel.clearFeedback()
            snackbarHostState.showSnackbar(msg)
        }
    }
    LaunchedEffect(botsFeedback) {
        botsFeedback?.let { msg ->
            botsViewModel.clearFeedback()
            snackbarHostState.showSnackbar(msg)
        }
    }
    LaunchedEffect(aiFeedback) {
        aiFeedback?.let { msg ->
            aiStudioViewModel.clearApplyMessage()
            snackbarHostState.showSnackbar(msg)
        }
    }

    val activeTheme = (profileState as? UiState.Success)?.data?.themePreference ?: localThemePreference
    val profile = (profileState as? UiState.Success)?.data
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isTopLevelRoute = TopLevelTabs.any { it.route == currentRoute }

    NexBotTheme(themePreference = activeTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    if (isTopLevelRoute) {
                        TopAppBar(
                            title = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        color = DiscordBlurple,
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.SmartToy,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = stringResource(R.string.app_name),
                                            style = MaterialTheme.typography.titleLarge
                                        )
                                        Text(
                                            text = if (profile?.discordLinked == true && !profile.discordUsername.isNullOrBlank()) {
                                                "Discord @${profile.discordUsername}"
                                            } else {
                                                "Bot Studio"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (profile?.discordLinked == true) StatusOnline else CyberCyan
                                        )
                                    }
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                    }
                },
                bottomBar = {
                    if (isTopLevelRoute && !useRail) {
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            TopLevelTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag(tab.testTag)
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
                    if (isTopLevelRoute && useRail) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            TopLevelTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag("${tab.testTag}_rail")
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = Routes.DASHBOARD,
                            modifier = Modifier
                                .widthIn(max = 960.dp)
                                .fillMaxSize()
                        ) {
                            composable(Routes.DASHBOARD) {
                                DashboardScreen(
                                    profileState = profileState,
                                    botsState = botsState,
                                    onConnectDiscordClick = {
                                        if (discordClientId.isNotBlank()) {
                                            userProfileViewModel.launchDiscordOAuth(
                                                clientId = discordClientId,
                                                includeEmail = false,
                                                onLaunchIntent = onLaunchExternalIntent
                                            )
                                        } else {
                                            navController.navigate(Routes.ACCOUNT) {
                                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Add your Discord OAuth Client ID first.")
                                            }
                                        }
                                    },
                                    onOpenConnectBot = {
                                        openConnectBotInitially = true
                                        navController.navigate(Routes.BOTS) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    onOpenAiStudio = {
                                        navController.navigate(Routes.AI_STUDIO) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    onOpenBot = { botId ->
                                        navController.navigate(Routes.botDetail(botId))
                                    },
                                    onNavigateToBots = {
                                        navController.navigate(Routes.BOTS) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                )
                            }

                            composable(Routes.BOTS) {
                                BotsScreen(
                                    botsState = botsState,
                                    isBusy = isBotsBusy,
                                    showConnectModalInitially = openConnectBotInitially,
                                    onDismissInitialModal = { openConnectBotInitially = false },
                                    onConnectBot = { token, prefix, onDone ->
                                        botsViewModel.connectBot(token, prefix, onDone)
                                    },
                                    onReverifyBot = { bot -> botsViewModel.reverifyBot(bot) },
                                    onDeleteBot = { botId -> botsViewModel.deleteBot(botId) },
                                    onOpenBot = { botId -> navController.navigate(Routes.botDetail(botId)) }
                                )
                            }

                            composable(Routes.AI_STUDIO) {
                                AiStudioScreen(
                                    botsState = botsState,
                                    commandState = aiCommandState,
                                    embedState = aiEmbedState,
                                    welcomeModState = aiWelcomeModState,
                                    onGenerateCommand = { goal, botName ->
                                        aiStudioViewModel.generateCommand(goal, botName)
                                    },
                                    onGenerateEmbed = { topic, botName ->
                                        aiStudioViewModel.generateEmbed(topic, botName)
                                    },
                                    onGenerateWelcomeMod = { vibe, botName ->
                                        aiStudioViewModel.generateWelcomeAndMod(vibe, botName)
                                    },
                                    onApplyCommand = { bot, draft ->
                                        aiStudioViewModel.applyCommandDraftToBot(bot, draft)
                                    },
                                    onApplyEmbed = { bot, draft ->
                                        aiStudioViewModel.applyEmbedDraftToBot(bot, draft)
                                    },
                                    onApplyWelcomeMod = { bot, draft ->
                                        aiStudioViewModel.applyWelcomeAndModDraftToBot(bot, draft)
                                    }
                                )
                            }

                            composable(Routes.ACCOUNT) {
                                AccountScreen(
                                    profileState = profileState,
                                    discordClientId = discordClientId,
                                    isBusy = isProfileBusy,
                                    onSaveDiscordClientId = { clientId ->
                                        userProfileViewModel.saveDiscordClientId(clientId)
                                    },
                                    onLinkDiscord = { clientId, includeEmail ->
                                        userProfileViewModel.launchDiscordOAuth(
                                            clientId = clientId,
                                            includeEmail = includeEmail,
                                            onLaunchIntent = onLaunchExternalIntent
                                        )
                                    },
                                    onSyncDiscord = { userProfileViewModel.syncDiscordProfile() },
                                    onUnlinkDiscord = { userProfileViewModel.unlinkDiscord() },
                                    onThemeChange = { theme -> userProfileViewModel.setThemePreference(theme) },
                                    onDeleteAccount = {
                                        userProfileViewModel.deleteAccount(
                                            onDeleted = {
                                                // AuthStateListener switches back to AuthScreen automatically
                                            }
                                        )
                                    }
                                )
                            }

                            composable(
                                route = Routes.BOT_DETAIL,
                                arguments = listOf(navArgument("botId") { type = NavType.StringType })
                            ) { backStackEntry ->
                                val botId = backStackEntry.arguments?.getString("botId") ?: ""
                                val detailViewModel: BotDetailViewModel = viewModel(
                                    key = "bot_detail_${uid}_$botId",
                                    factory = viewModelFactory {
                                        initializer {
                                            BotDetailViewModel(
                                                botRepository = botRepository,
                                                currentUserId = uid,
                                                botId = botId
                                            )
                                        }
                                    }
                                )
                                val botState by detailViewModel.botState.collectAsStateWithLifecycle()
                                val modulesState by detailViewModel.modulesState.collectAsStateWithLifecycle()
                                val commandsState by detailViewModel.commandsState.collectAsStateWithLifecycle()
                                val snapshotsState by detailViewModel.snapshotsState.collectAsStateWithLifecycle()
                                val liveCommands by detailViewModel.liveDiscordCommands.collectAsStateWithLifecycle()
                                val isDetailBusy by detailViewModel.isBusy.collectAsStateWithLifecycle()
                                val detailFeedback by detailViewModel.feedback.collectAsStateWithLifecycle()

                                LaunchedEffect(detailFeedback) {
                                    detailFeedback?.let { msg ->
                                        detailViewModel.clearFeedback()
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                }

                                BotDetailScreen(
                                    botState = botState,
                                    modulesState = modulesState,
                                    commandsState = commandsState,
                                    snapshotsState = snapshotsState,
                                    liveDiscordCommands = liveCommands,
                                    isBusy = isDetailBusy,
                                    userId = uid,
                                    onBack = { navController.popBackStack() },
                                    onReverify = { detailViewModel.reverify(it) },
                                    onRotateToken = { bot, token -> detailViewModel.rotateToken(bot, token) },
                                    onUpdateIdentity = { name, desc, prefix, status, actType, actText ->
                                        detailViewModel.updateIdentity(name, desc, prefix, status, actType, actText)
                                    },
                                    onSaveModule = { detailViewModel.saveModule(it) },
                                    onSaveCommand = { cmd, onDone -> detailViewModel.saveCommand(cmd, onDone) },
                                    onDeleteCommand = { detailViewModel.deleteCommand(it) },
                                    onPublishCommands = { bot, cmds -> detailViewModel.publishCommands(bot, cmds) },
                                    onFetchLiveCommands = { detailViewModel.fetchLiveCommands(it) },
                                    onCreateSnapshot = { bot, label, mods, cmds ->
                                        detailViewModel.createSnapshot(bot, label, mods, cmds)
                                    },
                                    onExportJson = { bot, mods, cmds ->
                                        detailViewModel.exportConfigJson(bot, mods, cmds)
                                    },
                                    onImportJson = { json -> detailViewModel.importConfigJson(json) },
                                    onDeleteBot = {
                                        detailViewModel.deleteBot {
                                            navController.popBackStack()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
