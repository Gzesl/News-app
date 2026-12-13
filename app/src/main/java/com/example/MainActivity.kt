package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.data.update.UpdateCheckWorker
import com.example.data.update.UpdateNotifications
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.ime
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.MainTab
import com.example.ui.MainViewModel
import com.example.ui.NabdhUiState
import com.example.ui.UpdateUiState
import com.example.ui.UpdateViewModel
import com.example.ui.components.ArticleReaderDialog
import com.example.ui.components.FullSummaryDialog
import com.example.ui.components.UpdateBanner
import com.example.ui.components.UpdateDialog
import com.example.ui.components.UpdateLaunchEffect
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.DailyBriefingScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.InterestsSettingsScreen
import com.example.ui.theme.InkBackground
import com.example.ui.theme.Amber
import com.example.ui.theme.Hairline
import com.example.ui.components.Masthead
import androidx.compose.material3.HorizontalDivider
import com.example.ui.theme.HadeethTheme
import com.example.ui.theme.AmberBright
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {

    // Same instances the composables get from viewModel() (activity-scoped).
    private val mainViewModel: MainViewModel by viewModels()
    private val updateViewModel: UpdateViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UpdateNotifications.ensureChannel(this)
        UpdateCheckWorker.schedule(this)
        if (savedInstanceState == null) handleUpdateIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK)
        )
        setContent {
            HadeethTheme {
                NabdhApp(viewModel = mainViewModel, updateViewModel = updateViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleUpdateIntent(intent)
    }

    /** A tap on the "update available" notification opens the update flow in Settings. */
    private fun handleUpdateIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(UpdateNotifications.EXTRA_OPEN_UPDATE, false) != true) return
        intent.removeExtra(UpdateNotifications.EXTRA_OPEN_UPDATE)
        mainViewModel.selectTab(MainTab.INTERESTS)
        updateViewModel.onOpenedFromNotification()
    }
}

/** Asks once per launch for POST_NOTIFICATIONS on Android 13+ (needed for update alerts). */
@Composable
private fun RequestNotificationPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

private data class NavTabItem(
    val tab: MainTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val NAV_TABS = listOf(
    NavTabItem(
        tab = MainTab.DISCOVER,
        labelRes = R.string.nav_discover,
        selectedIcon = Icons.Rounded.Explore,
        unselectedIcon = Icons.Outlined.Explore,
        testTag = "nav_tab_discover"
    ),
    NavTabItem(
        tab = MainTab.BRIEFING,
        labelRes = R.string.nav_briefing,
        selectedIcon = Icons.Rounded.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_tab_briefing"
    ),
    NavTabItem(
        tab = MainTab.ASSISTANT,
        labelRes = R.string.nav_assistant,
        selectedIcon = Icons.Rounded.Forum,
        unselectedIcon = Icons.Outlined.Forum,
        testTag = "nav_tab_assistant"
    ),
    NavTabItem(
        tab = MainTab.INTERESTS,
        labelRes = R.string.nav_interests,
        selectedIcon = Icons.Rounded.Tune,
        unselectedIcon = Icons.Outlined.Tune,
        testTag = "nav_tab_interests"
    )
)

@Composable
fun NabdhApp(
    viewModel: MainViewModel = viewModel(),
    updateViewModel: UpdateViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val updateState by updateViewModel.state.collectAsStateWithLifecycle()
    val updateLaunchRequest by updateViewModel.launchRequest.collectAsStateWithLifecycle()

    RequestNotificationPermission()

    UpdateLaunchEffect(
        launchRequest = updateLaunchRequest,
        onConsumed = updateViewModel::consumeLaunchRequest,
        onPermissionScreenClosed = updateViewModel::onInstallPermissionResult,
        onLaunchFailed = updateViewModel::reportError
    )

    if (updateState.showUpdateDialog) {
        UpdateDialog(
            state = updateState,
            onUpdateNow = updateViewModel::startUpdate,
            onDismiss = updateViewModel::dismissUpdateDialog
        )
    }

    if (uiState.currentTab != MainTab.DISCOVER) {
        BackHandler {
            viewModel.selectTab(MainTab.DISCOVER)
        }
    }

    uiState.readerArticle?.let { article ->
        val readerContent by viewModel.readerContent.collectAsStateWithLifecycle()
        ArticleReaderDialog(
            article = article,
            content = readerContent,
            onClose = { viewModel.closeArticleReader() },
            onRetry = { viewModel.retryArticleReader() },
            onAskAi = { viewModel.askAiAboutArticle(it) }
        )
    }

    val summaryArticle by viewModel.summaryArticle.collectAsStateWithLifecycle()
    summaryArticle?.let { article ->
        val fullSummary by viewModel.fullSummary.collectAsStateWithLifecycle()
        FullSummaryDialog(
            article = article,
            state = fullSummary,
            onClose = { viewModel.closeFullSummary() },
            onRetry = { viewModel.retryFullSummary() },
            onReadArticle = { viewModel.readFromSummary(it) }
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(InkBackground)
    ) {
        val useRail = maxWidth >= 680.dp

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = SlateSurface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    NAV_TABS.forEach { item ->
                        val selected = uiState.currentTab == item.tab
                        val label = stringResource(item.labelRes)
                        NavigationRailItem(
                            selected = selected,
                            onClick = { viewModel.selectTab(item.tab) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = label
                                )
                            },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = Amber,
                                selectedTextColor = Amber,
                                indicatorColor = AmberContainer,
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextSecondary
                            ),
                            modifier = Modifier.testTag(item.testTag)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NabdhScreenContent(
                        uiState = uiState,
                        viewModel = viewModel,
                        updateState = updateState,
                        updateViewModel = updateViewModel,
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxSize()
                    )
                }
            }
        } else {
            val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            Scaffold(
                containerColor = InkBackground,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    // Chat-style screens: while the keyboard is open, hide the bottom bar so the
                    // input sits right above the keyboard and the conversation keeps its room.
                    if (!imeVisible) {
                        // Flat broadcast-style bar: crisp hairline on top, amber active tab.
                        Column(modifier = Modifier.background(SlateSurface)) {
                            HorizontalDivider(thickness = 1.dp, color = Hairline)
                            NavigationBar(
                                containerColor = SlateSurface,
                                tonalElevation = 0.dp,
                                modifier = Modifier.navigationBarsPadding()
                            ) {
                                NAV_TABS.forEach { item ->
                                    val selected = uiState.currentTab == item.tab
                                    val label = stringResource(item.labelRes)
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(item.tab) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = Amber,
                                            selectedTextColor = Amber,
                                            indicatorColor = AmberContainer,
                                            unselectedIconColor = TextMuted,
                                            unselectedTextColor = TextSecondary
                                        ),
                                        modifier = Modifier.testTag(item.testTag)
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                NabdhScreenContent(
                    uiState = uiState,
                    viewModel = viewModel,
                    updateState = updateState,
                    updateViewModel = updateViewModel,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        // The padding above already includes the keyboard (or the bottom bar);
                        // consume it so screens using imePadding() don't add it a second time.
                        .consumeWindowInsets(innerPadding)
                )
            }
        }
    }
}

@Composable
private fun NabdhScreenContent(
    uiState: NabdhUiState,
    viewModel: MainViewModel,
    updateState: UpdateUiState,
    updateViewModel: UpdateViewModel,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Masthead()
        val release = updateState.availableRelease
        if (updateState.showBanner && release != null) {
            UpdateBanner(
                versionName = release.versionName,
                onOpen = updateViewModel::openUpdateDialog,
                onDismiss = updateViewModel::dismissBanner
            )
        }
        TabContent(
            uiState = uiState,
            viewModel = viewModel,
            updateState = updateState,
            updateViewModel = updateViewModel,
            modifier = Modifier
                .weight(1f)
                .fillMaxSize()
        )
    }
}

@Composable
private fun TabContent(
    uiState: NabdhUiState,
    viewModel: MainViewModel,
    updateState: UpdateUiState,
    updateViewModel: UpdateViewModel,
    modifier: Modifier = Modifier
) {
    val refreshProgress by viewModel.refreshProgress.collectAsStateWithLifecycle()
    when (uiState.currentTab) {
        MainTab.DISCOVER -> DiscoverScreen(
            uiState = uiState,
            refreshProgress = refreshProgress,
            onRefresh = viewModel::refreshFeed,
            onSelectTopic = viewModel::selectTopicFilter,
            onToggleUnreadOnly = viewModel::toggleUnreadOnly,
            onReadArticle = viewModel::openArticleReader,
            onSummarizeArticle = viewModel::summarizeArticle,
            onFullSummary = viewModel::openFullSummary,
            onAskAi = viewModel::askAiAboutArticle,
            onGoToSettings = { viewModel.selectTab(MainTab.INTERESTS) },
            onDismissError = viewModel::dismissFeedError,
            onSelectFeedMode = viewModel::selectFeedMode,
            onAddSource = viewModel::addCustomSource,
            onToggleSource = viewModel::setCustomSourceEnabled,
            onDeleteSource = viewModel::deleteCustomSource,
            onTestSource = viewModel::testCustomSource,
            modifier = modifier
        )

        MainTab.BRIEFING -> DailyBriefingScreen(
            uiState = uiState,
            onGenerateBriefing = viewModel::generateDailyBriefing,
            onGoToSettings = { viewModel.selectTab(MainTab.INTERESTS) },
            modifier = modifier
        )

        MainTab.ASSISTANT -> AiAssistantScreen(
            uiState = uiState,
            onSendMessage = viewModel::sendChatMessage,
            onClearChat = viewModel::clearChat,
            onClearFocusedArticle = viewModel::clearFocusedArticle,
            onGoToSettings = { viewModel.selectTab(MainTab.INTERESTS) },
            modifier = modifier
        )

        MainTab.INTERESTS -> InterestsSettingsScreen(
            uiState = uiState,
            onAddTopic = viewModel::addTopic,
            onRemoveTopic = viewModel::removeTopic,
            onAddMuted = viewModel::addMutedKeyword,
            onRemoveMuted = viewModel::removeMutedKeyword,
            onSelectLanguage = viewModel::setPreferredLanguage,
            onSaveApiKey = viewModel::saveApiKey,
            onVerifyAndSaveApiKey = viewModel::verifyAndSaveApiKey,
            onClearApiKey = viewModel::clearApiKey,
            onClearCache = viewModel::clearCache,
            updateState = updateState,
            onCheckForUpdates = { updateViewModel.checkForUpdates() },
            onOpenUpdateDialog = updateViewModel::openUpdateDialog,
            onAddCustomSource = viewModel::addCustomSource,
            onToggleCustomSource = viewModel::setCustomSourceEnabled,
            onDeleteCustomSource = viewModel::deleteCustomSource,
            onTestCustomSource = viewModel::testCustomSource,
            onSelectGeminiModel = viewModel::setGeminiModel,
            onToggleGeminiFallback = viewModel::setGeminiAutoFallback,
            modifier = modifier
        )
    }
}
