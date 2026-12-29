package io.github.rupakc.travelplanner.navigation

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.net.toUri
import androidx.core.util.Consumer
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.rupakc.travelplanner.AuthGate
import io.github.rupakc.travelplanner.R
import io.github.rupakc.travelplanner.core.data.telemetry.ConsentPromptState
import io.github.rupakc.travelplanner.core.designsystem.component.LocalContentBottomBarHeight
import io.github.rupakc.travelplanner.core.designsystem.component.LocalUiEventSink
import io.github.rupakc.travelplanner.core.designsystem.component.TpIconButton
import io.github.rupakc.travelplanner.core.designsystem.component.UiEventKind
import io.github.rupakc.travelplanner.core.designsystem.component.UiEventSink
import io.github.rupakc.travelplanner.core.designsystem.component.bottomBarInsets
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.config.MapTilesConfig
import io.github.rupakc.travelplanner.core.model.game.GameDelta
import io.github.rupakc.travelplanner.core.model.navigation.AccountChangePasswordRoute
import io.github.rupakc.travelplanner.core.model.navigation.AccountRoute
import io.github.rupakc.travelplanner.core.model.navigation.AlertPrefsRoute
import io.github.rupakc.travelplanner.core.model.navigation.AlertsRoute
import io.github.rupakc.travelplanner.core.model.navigation.AppRoute
import io.github.rupakc.travelplanner.core.model.navigation.ChangePasswordRoute
import io.github.rupakc.travelplanner.core.model.navigation.ChatRoute
import io.github.rupakc.travelplanner.core.model.navigation.CheckEmailRoute
import io.github.rupakc.travelplanner.core.model.navigation.ForgotPasswordRoute
import io.github.rupakc.travelplanner.core.model.navigation.GlobalSearchRoute
import io.github.rupakc.travelplanner.core.model.navigation.HomeRoute
import io.github.rupakc.travelplanner.core.model.navigation.IdeaRoute
import io.github.rupakc.travelplanner.core.model.navigation.LoginRoute
import io.github.rupakc.travelplanner.core.model.navigation.MyPlanRoute
import io.github.rupakc.travelplanner.core.model.navigation.MyProfileRoute
import io.github.rupakc.travelplanner.core.model.navigation.MySharesRoute
import io.github.rupakc.travelplanner.core.model.navigation.NearbyRoute
import io.github.rupakc.travelplanner.core.model.navigation.NotificationsRoute
import io.github.rupakc.travelplanner.core.model.navigation.OauthUsernameRoute
import io.github.rupakc.travelplanner.core.model.navigation.OnboardingRoute
import io.github.rupakc.travelplanner.core.model.navigation.PlanDetailRoute
import io.github.rupakc.travelplanner.core.model.navigation.PlansRoute
import io.github.rupakc.travelplanner.core.model.navigation.ProfileRoute
import io.github.rupakc.travelplanner.core.model.navigation.PublishIdeaRoute
import io.github.rupakc.travelplanner.core.model.navigation.ResetPasswordRoute
import io.github.rupakc.travelplanner.core.model.navigation.ResultsRoute
import io.github.rupakc.travelplanner.core.model.navigation.SearchRoute
import io.github.rupakc.travelplanner.core.model.navigation.SettingsRoute
import io.github.rupakc.travelplanner.core.model.navigation.ShareCreateRoute
import io.github.rupakc.travelplanner.core.model.navigation.ShareOpenLinkRoute
import io.github.rupakc.travelplanner.core.model.navigation.ShareRoute
import io.github.rupakc.travelplanner.core.model.navigation.SignUpRoute
import io.github.rupakc.travelplanner.core.model.navigation.SocialRoute
import io.github.rupakc.travelplanner.core.model.navigation.TripRoute
import io.github.rupakc.travelplanner.core.model.navigation.VerifyEmailRoute
import io.github.rupakc.travelplanner.core.model.navigation.YouRoute
import io.github.rupakc.travelplanner.core.model.settings.ConsentChoice
import io.github.rupakc.travelplanner.core.model.share.ShareKind
import io.github.rupakc.travelplanner.core.model.social.IdeaKind
import io.github.rupakc.travelplanner.core.ui.game.GameDeltaHost
import io.github.rupakc.travelplanner.core.ui.itinerary.LocalCoPilotPanel
import io.github.rupakc.travelplanner.core.ui.map.LocalInAppMapsEnabled
import io.github.rupakc.travelplanner.core.ui.map.LocalMapTiles
import io.github.rupakc.travelplanner.core.ui.privacy.ConsentPrompt
import io.github.rupakc.travelplanner.core.ui.rememberLinkOpener
import io.github.rupakc.travelplanner.core.ui.share.LocalShareLauncher
import io.github.rupakc.travelplanner.core.ui.share.ShareLauncher
import io.github.rupakc.travelplanner.core.ui.social.IdeaLauncher
import io.github.rupakc.travelplanner.core.ui.social.LocalIdeaLauncher
import io.github.rupakc.travelplanner.feature.account.navigation.accountGraph
import io.github.rupakc.travelplanner.feature.alerts.NotificationBellAction
import io.github.rupakc.travelplanner.feature.alerts.navigation.alertsGraph
import io.github.rupakc.travelplanner.feature.auth.navigation.AuthNavActions
import io.github.rupakc.travelplanner.feature.auth.navigation.authGraph
import io.github.rupakc.travelplanner.feature.chat.navigation.chatGraph
import io.github.rupakc.travelplanner.feature.chat.ui.CoPilotPanel
import io.github.rupakc.travelplanner.feature.home.navigation.homeGraph
import io.github.rupakc.travelplanner.feature.nearby.navigation.nearbyGraph
import io.github.rupakc.travelplanner.feature.onboarding.navigation.onboardingGraph
import io.github.rupakc.travelplanner.feature.plan.navigation.planGraph
import io.github.rupakc.travelplanner.feature.play.navigation.H2hDestination
import io.github.rupakc.travelplanner.feature.play.navigation.playGraph
import io.github.rupakc.travelplanner.feature.results.navigation.resultsGraph
import io.github.rupakc.travelplanner.feature.search.navigation.searchGraph
import io.github.rupakc.travelplanner.feature.settings.navigation.settingsGraph
import io.github.rupakc.travelplanner.feature.share.myshares.mySharesGraph
import io.github.rupakc.travelplanner.feature.share.navigation.shareCreateGraph
import io.github.rupakc.travelplanner.feature.share.navigation.shareGraph
import io.github.rupakc.travelplanner.feature.share.navigation.shareOpenGraph
import io.github.rupakc.travelplanner.feature.social.navigation.socialGraph
import io.github.rupakc.travelplanner.feature.social.navigation.socialProfileGraph
import io.github.rupakc.travelplanner.feature.trips.journal.journalTabContent
import io.github.rupakc.travelplanner.feature.trips.money.moneyTabContent
import io.github.rupakc.travelplanner.feature.trips.navigation.tripsGraph
import io.github.rupakc.travelplanner.feature.trips.offline.OfflinePackTabContent
import io.github.rupakc.travelplanner.feature.trips.offline.offlinePackDestination
import io.github.rupakc.travelplanner.feature.trips.recap.recapTabContent
import io.github.rupakc.travelplanner.feature.trips.today.todayTabContent
import io.github.rupakc.travelplanner.feature.trips.trip.TripTab
import io.github.rupakc.travelplanner.feature.trips.trip.TripTabContent
import io.github.rupakc.travelplanner.feedback.FeedbackHost
import io.github.rupakc.travelplanner.feedback.FeedbackLauncherFab
import kotlinx.coroutines.delay

/**
 * Root of the UI: auth gate + NavHost + adaptive navigation suite, with the telemetry hooks: [uiEventSink] is
 * provided to every screen, [screenTracker] follows the destination, and the consent prompt sits above everything.
 */
@Composable
fun TravelApp(
    gate: AuthGate,
    navController: NavHostController = rememberNavController(),
    uiEventSink: UiEventSink = LocalUiEventSink.current,
    screenTracker: NavController.OnDestinationChangedListener? = null,
    consentPrompt: ConsentPromptState = ConsentPromptState.Hidden,
    onConsentChoice: (ConsentChoice) -> Unit = {},
    onCloseConsent: () -> Unit = {},
    shell: ShellMode = ShellMode(),
) {
    // Nothing is composed until the gate has decided (the splash covers LOADING): a NavHost composed now would start
    // Home, whose screens fetch plans / recent searches / taste profile without a session (E2E O3).
    val start = startDestinationFor(gate, shell.home) ?: return
    if (screenTracker != null) {
        DisposableEffect(navController, screenTracker) {
            navController.addOnDestinationChangedListener(screenTracker)
            onDispose { navController.removeOnDestinationChangedListener(screenTracker) }
        }
    }
    // Share links 2.0 entry points read this; null (no `features.sharing`) keeps the legacy plan share and hides the rest.
    val shareLauncher =
        remember(navController, shell.sharing) {
            if (shell.sharing) {
                object : ShareLauncher {
                    override fun open(kind: ShareKind, planId: Long?) {
                        navController.navigate(ShareCreateRoute(kind.wire.orEmpty(), planId))
                    }

                    override fun openQuiz(sessionId: String) {
                        navController.navigate(ShareCreateRoute(ShareKind.QUIZ.wire.orEmpty(), null, sessionId))
                    }
                }
            } else {
                null
            }
        }
    // "Share as an idea" entry points read this; null (no `features.social`) hides them.
    val ideaLauncher =
        remember(navController, shell.social) {
            if (shell.social) {
                IdeaLauncher {
                    planId,
                    kind,
                    ->
                    navController.navigate(PublishIdeaRoute(planId, kind.wire ?: IdeaKind.PLAN.wire.orEmpty()))
                }
            } else {
                null
            }
        }
    CompositionLocalProvider(
        LocalUiEventSink provides uiEventSink,
        LocalShareLauncher provides shareLauncher,
        LocalCoPilotPanel provides { seed, nonce, intent, onFull, onClose, mod -> CoPilotPanel(seed, nonce, onFull, onClose, mod, seedIntent = intent) },
        LocalIdeaLauncher provides ideaLauncher,
        LocalInAppMapsEnabled provides true,
        LocalMapTiles provides shell.mapTiles,
    ) {
        Box(Modifier.fillMaxSize()) {
            val feedbackBackStack by navController.currentBackStackEntryAsState()
            val feedbackPage =
                remember(feedbackBackStack) {
                    feedbackBackStack?.destination?.route?.substringAfterLast('.')?.substringBefore('/')?.substringBefore('?')
                        ?.lowercase() ?: "app"
                }
            // The trip co-pilot docks over every signed-in destination (web `CoPilotProvider`): the host provides the
            // openers and the sheet, scoped to this shell's (activity) ViewModel owner so one conversation persists.
            // It is always available because the co-pilot is now the single conversational + planning surface (Chat is
            // no longer a tab); "Open in full chat" expands it to feature:chat's screen. `features.workspace_v2`
            // (shell.coPilot) still gates only Results' own top-bar launcher. The feedback sheet (web `FeedbackWidget`)
            // is hosted the same way, reachable from every signed-in screen.
            CoPilotHost(available = true, onOpenFullChat = { navController.navigate(ChatRoute()) }) {
                FeedbackHost(page = feedbackPage) {
                    TravelAppContent(gate, remember { start }, navController, shell)
                }
            }
            // Over every destination (Login and Share included), above the system navigation bar.
            ConsentHost(consentPrompt, onConsentChoice, onCloseConsent, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/**
 * What the feature flags and the home rule decide about the shell: [journey] swaps the tabs (Trips, Explore, Alerts, Play, You),
 * [home] is where a signed-in user starts (Home for the classic shell, Explore for the journey shell), [gameEnabled] shows
 * celebrations, [offlinePack] the Offline tab.
 */
data class ShellMode(
    val journey: Boolean = false,
    val home: AppRoute = HomeRoute,
    val gameEnabled: Boolean = false,
    val offlinePack: Boolean = false,
    /** Share links 2.0 is on (`features.sharing >= 1`). */
    val sharing: Boolean = false,
    /** Profiles and the ideas feed are on (`features.social >= 1`). */
    val social: Boolean = false,
    /** Quizzes, head-to-head and boards exist on the server (`features.play >= 1`; the game gate is separate). */
    val play: Boolean = false,
    /** The trip co-pilot is on (`features.workspace_v2`): Results offers it. */
    val coPilot: Boolean = false,
    /** The `/api/config` `map` block (English-label tiles) for the Itinerary Studio map; null keeps OpenStreetMap. */
    val mapTiles: MapTilesConfig? = null,
    /** Trip Optimization can re-plan with selected suggestions (`features.optimization_replan`). */
    val optimizationReplan: Boolean = false,
    /** Hero images on result cards (`features.item_images`); off keeps cards photo-less with no `/item-images` asks. */
    val itemImages: Boolean = false,
)

/** The non-modal consent card: first run (no close button), reopened choices (current choice selected), or nothing. */
@Composable
internal fun ConsentHost(
    prompt: ConsentPromptState,
    onChoice: (ConsentChoice) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentAllowed =
        when (prompt) {
            ConsentPromptState.Hidden -> return
            ConsentPromptState.FirstRun -> null
            is ConsentPromptState.Reopened -> prompt.allowed
        }
    ConsentPrompt(
        currentAllowed = currentAllowed,
        onAllow = { onChoice(ConsentChoice.GRANTED) },
        onDeny = { onChoice(ConsentChoice.DENIED) },
        onClose = onClose,
        modifier =
            modifier
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(TravelTheme.spacing.md)
                .widthIn(max = CONSENT_MAX_WIDTH)
                .fillMaxWidth(),
    )
}

private val CONSENT_MAX_WIDTH = 560.dp

/** The medium-width breakpoint: at or above it NavigationSuiteScaffold uses a side rail, below it a bottom bar. */
private val NAV_RAIL_MIN_WIDTH = 600.dp

@Composable
private fun TravelAppContent(gate: AuthGate, startDestination: AppRoute, navController: NavHostController, shell: ShellMode) {
    val shellViewModel: ShellViewModel = hiltViewModel()
    val services: ShellServicesViewModel = hiltViewModel()
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    // singleTask activity: deep links that arrive while running come through onNewIntent.
    val activity = LocalActivity.current as? ComponentActivity
    // Deep links held behind the auth gate (kept on Login, replayed once READY; see DeepLinkHold).
    val deepLinks = remember(shellViewModel) { DeepLinkHold(shellViewModel, DeepLinkIntents.heldLink(activity?.intent)) }
    val currentGate by rememberUpdatedState(gate)
    DisposableEffect(activity, navController) {
        val listener =
            Consumer<Intent> { intent ->
                deepLinks.onIntent(DeepLinkIntents.heldLink(intent))
                navController.handleDeepLink(intent)
                // An emailed verify / reset link opens its screen when no gate screen stands in the way (signed out or ready).
                DeepLinkIntents.accountLink(intent)?.takeIf { currentGate.opensAccountLinks() }?.let(navController::openLink)
                deepLinks.afterHandled(currentGate)
            }
        activity?.addOnNewIntentListener(listener)
        onDispose { activity?.removeOnNewIntentListener(listener) }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    // Custom Tab hand-off for linking a sign-in method from the account area (http/https only).
    val linkOpener = rememberLinkOpener()
    val expiredMessage = stringResource(R.string.session_expired)
    LaunchedEffect(shellViewModel) {
        shellViewModel.sessionExpired.collect { snackbarHostState.showSnackbar(expiredMessage) }
    }
    val droppedMessage = stringResource(R.string.outbox_dropped)
    LaunchedEffect(shellViewModel) {
        shellViewModel.droppedWrites.collect { snackbarHostState.showSnackbar(droppedMessage) }
    }

    // Auth gate: re-checked whenever the gate or the destination changes (also after Back from a deep link).
    LaunchedEffect(gate, destination?.id) {
        // Read the live destination: a launch deep link is applied when the NavHost sets its graph.
        val current = navController.currentDestination ?: return@LaunchedEffect
        val entry = navController.currentBackStackEntry
        val retakingQuiz = current.hasRoute(OnboardingRoute::class) && entry?.toRoute<OnboardingRoute>()?.fromSettings == true
        val target = gateTarget(gate, current, retakingQuiz, shell.home)
        val replay = deepLinks.onGateCheck(gate, target, current.isGateScreen() || current.isSignedOutScreen(), shell.home)
        target ?: return@LaunchedEffect
        navController.navigate(target) { popUpTo(0) { inclusive = true } }
        replay?.let(navController::openLink)
    }

    ShellEffects(gate, services, navController, activity, snackbarHostState, shell)

    val tabs = remember(shell.journey) { TopLevelDestination.forJourney(shell.journey) }
    val coachSeen by services.coachSeen.collectAsStateWithLifecycle()

    val topLevel = tabs.firstOrNull { destination.isOn(it) } ?: TopLevelDestination.YOU.takeIf { shell.journey && destination.isOn(PlansRoute::class) }
    val tip = CoachMarks.tipFor(topLevel, coachSeen, shell.journey && gate == AuthGate.READY)
    // The global co-pilot launcher shows on signed-in screens, but not where it would be redundant or out of place
    // (Results has its own top-bar launcher; the full chat is the co-pilot writ large; gate / sign-up / share screens).
    val showCoPilotFab = showCoPilotLauncher(gate, destination)
    val showFeedbackFab = showFeedbackLauncher(gate, destination)
    // Near me brings its own top bar (title, back, refresh), so the shell suppresses its bar on that tab to avoid two.
    val showShellTopBar = topLevel != TopLevelDestination.NEARBY
    TravelAppScaffold(
        currentTopLevel = topLevel,
        showNavigation = gate == AuthGate.READY && topLevel != null,
        showTopBar = showShellTopBar,
        tabs = tabs,
        showSettingsAction = !shell.journey,
        fab = { FloatingLaunchers(showCoPilotFab, showFeedbackFab) },
        belowBar = {
            VerifyBanner()
            if (topLevel == TopLevelDestination.EXPLORE) {
                ExploreEntries(onOpenIdeas = navController.feedEntry(shell.social))
            }
            tip?.let {
                CoachMarkCard(it, onGotIt = { services.markCoachSeen(setOf(it.id)) }, onSkipAll = { services.markCoachSeen(CoachMarks.ALL_IDS) })
            }
        },
        onNavigate = { navController.navigateToTopLevel(it) },
        onOpenSettings = { navController.navigate(SettingsRoute) },
        onOpenSearch = { navController.navigate(GlobalSearchRoute) },
        bell = { NotificationBellAction(onOpen = { navController.navigate(NotificationsRoute) }) },
        snackbarHostState = snackbarHostState,
    ) {
        NavHost(navController = navController, startDestination = startDestination, modifier = Modifier.fillMaxSize()) {
            authGraph(
                onLoggedIn = {},
                onPasswordChanged = {},
                onBack = { navController.popBackStack() },
                actions =
                    AuthNavActions(
                        toSignUp = { navController.navigate(SignUpRoute) },
                        toForgotPassword = { navController.navigate(ForgotPasswordRoute) },
                        toCheckEmail = { email -> navController.navigate(CheckEmailRoute(email)) },
                        toLogin = { navController.navigate(LoginRoute) { popUpTo(0) { inclusive = true } } },
                        toOauthUsername = { navController.navigate(OauthUsernameRoute) },
                    ),
            )
            // First run: onboarding marks itself complete and the gate opens Home; a Settings re-run pops back.
            onboardingGraph(onFinished = { fromSettings -> if (fromSettings) navController.popBackStack() })
            homeGraph(
                onPlanTrip = { navController.navigateToTopLevel(TopLevelDestination.SEARCH) },
                onOpenNearby = { navController.navigate(NearbyRoute) },
                onOpenPlan = { navController.navigate(PlanDetailRoute(it)) },
                onNavigate = { route -> navController.navigateTo(route) },
                onBack = { navController.popBackStack() },
            )
            searchGraph(onSearchStarted = {
                navController.navigate(ResultsRoute)
            })
            resultsGraph(
                onBack = { navController.popBackStack() },
                onOpenMyPlan = { navController.navigate(MyPlanRoute) },
                onOpenAlerts = { navController.navigateToTopLevel(TopLevelDestination.ALERTS) },
                coPilotAvailable = shell.coPilot,
                optimizationReplan = shell.optimizationReplan,
                itemImagesEnabled = shell.itemImages,
            )
            planGraph(
                onOpenPlan = { navController.navigate(PlanDetailRoute(it)) },
                onBack = { navController.popBackStack() },
                onOpenResults = { navController.navigate(ResultsRoute) },
                onPlanTrip = { navController.navigateToTopLevel(TopLevelDestination.SEARCH) },
                onOpenTrips = { navController.navigateToTopLevel(TopLevelDestination.PLANS) },
            )
            chatGraph(
                onOpenImport = { url ->
                    navController.navigate(
                        SearchRoute(mode = io.github.rupakc.travelplanner.core.model.navigation.SearchModes.IMPORT, importUrl = url),
                    )
                },
                onOpenMyPlan = { navController.navigate(MyPlanRoute) },
                onOpenPlan = { navController.navigate(PlanDetailRoute(it)) },
                // The full chat replaces the co-pilot (Back from it returns to Results).
                onOpenCoPilotFullChat = {
                    navController.popBackStack()
                    navController.navigate(ChatRoute())
                },
                onCloseCoPilot = { navController.popBackStack() },
            )
            alertsGraph(
                onReplan = { navController.navigate(ResultsRoute) },
                onBack = { navController.popBackStack() },
                onOpenAlert = { kind, watchId ->
                    // Replace any Alerts entry above the inbox instead of stacking another.
                    navController.navigate(AlertsRoute(kind = kind, watchId = watchId)) {
                        popUpTo<AlertsRoute> { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onSearch = { navController.navigateToTopLevel(TopLevelDestination.SEARCH) },
                onOpenPrefs = { navController.navigate(AlertPrefsRoute) },
                onOpenTrip = { navController.navigate(TripRoute(it, tab = TripTab.Today.id)) { launchSingleTop = true } },
                onOpenFeed = navController.feedEntry(shell.social),
                onOpenIdea = navController.ideaEntry(shell.social),
                onOpenProfile = navController.profileEntry(shell.social),
                // The match screen hides itself when Play is off, so no flag check here.
                onOpenH2h = { navController.navigate(H2hDestination(it)) { launchSingleTop = true } },
                // The Play tab hides itself (-> Trips / Home) when the game is off.
                onOpenPlay = { navController.openPlay() },
            )
            settingsGraph(
                onBack = { navController.popBackStack() },
                onRetakeQuiz = { navController.navigate(OnboardingRoute(fromSettings = true)) },
                // Settings signs out itself (AuthRepository.logout unregisters the push token); the gate then shows Login.
                onSignOut = {},
                // feature:auth (team A1) registers AccountChangePasswordRoute.
                onChangePassword = { navController.navigate(AccountChangePasswordRoute) },
                onNavigate = { route -> navController.navigateTo(route) },
            )
            nearbyGraph(onBack = { navController.popBackStack() })
            tripsGraph(
                onOpenTrip = { navController.navigate(TripRoute(it)) },
                onPlanTrip = { navController.navigateToTopLevel(TopLevelDestination.EXPLORE) },
                onBack = { navController.popBackStack() },
                onOpenPlanner = { navController.navigate(ResultsRoute) },
                onPlanIt = { navController.navigateToTopLevel(TopLevelDestination.EXPLORE) },
                tabContent =
                    tripTabContent(shell.offlinePack, onAddExpense = { id ->
                        navController.navigate(TripRoute(id, tab = TripTab.Money.id)) { launchSingleTop = true }
                    }, onWhereNext = { navController.navigateToTopLevel(TopLevelDestination.EXPLORE) }, onPlanThis = { place ->
                        navController.navigateToTopLevel(SearchRoute(destination = place))
                    }),
            )
            offlinePackDestination(onBack = { navController.popBackStack() })
            // The Play tab hides itself when the game is off (the flag or the user's hide_game setting): leave for Trips / Home.
            playGraph(
                onHidden = { navController.navigateToTopLevel(if (shell.journey) TopLevelDestination.TRIPS else TopLevelDestination.HOME) },
                navController = navController,
                quizEnabled = shell.play,
                onOpenProfile = { navController.navigate(MyProfileRoute) }.takeIf { shell.social },
            )
            accountGraph(
                onBack = { navController.popBackStack() },
                onChangePassword = { navController.navigate(AccountChangePasswordRoute) },
                onOpenSessions = { navController.navigate(io.github.rupakc.travelplanner.core.model.navigation.SessionsRoute) },
                // The session is already cleared (account delete, sign out everywhere): the gate shows Login.
                onSignedOut = {},
                onLinkProvider = linkOpener,
            )
            composable<YouRoute> {
                YouScreen(
                    onOpenAccount = { navController.navigate(AccountRoute) },
                    onOpenSavedPlans = { navController.navigate(PlansRoute) },
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                    onOpenShares = if (shell.sharing) ({ navController.navigate(MySharesRoute) }) else null,
                    onOpenShareLink = { navController.navigate(ShareOpenLinkRoute) },
                    onOpenProfile = if (shell.social) ({ navController.navigate(MyProfileRoute) }) else null,
                )
            }
            shareOpenGraph(onBack = { navController.popBackStack() }, onOpen = { navController.navigate(ShareRoute(it)) })
            shareCreateGraph(onClose = { navController.popBackStack() })
            mySharesGraph(onBack = { navController.popBackStack() })
            // Social (profile, feed): the entry points are gated on `shell.social`; the screens land with the feature tasks.
            // A deep link or notification into a social screen while `shell.social` is false (hide_community) lands on home.
            val leaveSocial: () -> Unit = { navController.navigate(shell.home) { popUpTo(0) { inclusive = true } } }
            socialGraph(
                onBack = { navController.popBackStack() },
                onNavigate = { route -> navController.navigateTo(route) },
                enabled = shell.social,
                onBlocked = leaveSocial,
            )
            socialProfileGraph(
                onBack = { navController.popBackStack() },
                onNavigate = { route -> navController.navigateTo(route) },
                enabled = shell.social,
                onBlocked = leaveSocial,
            )
            shareGraph(
                onBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(if (gate == AuthGate.READY) shell.home else LoginRoute) { popUpTo(0) { inclusive = true } }
                    }
                },
                onOpenPlan = { navController.navigate(PlanDetailRoute(it)) },
                onPlanTrip = {
                    if (gate == AuthGate.READY) {
                        navController.navigateToTopLevel(TopLevelDestination.SEARCH)
                    } else {
                        navController.navigate(LoginRoute) { popUpTo(0) { inclusive = true } }
                    }
                },
            )
        }
    }
}

/**
 * The shell's one-shot effects: the verify / reset link that launched the app, the server-driven onboarding check and the
 * game celebrations. Split from [TravelAppContent] to keep each readable.
 */
@Composable
private fun ShellEffects(
    gate: AuthGate,
    services: ShellServicesViewModel,
    navController: NavHostController,
    activity: ComponentActivity?,
    snackbarHostState: SnackbarHostState,
    shell: ShellMode,
) {
    // A verify / reset link that launched the app: the gate has decided (nothing is composed before), so open it now, once.
    var launchLinkHandled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(gate) {
        if (launchLinkHandled || !gate.opensAccountLinks()) return@LaunchedEffect
        launchLinkHandled = true
        DeepLinkIntents.accountLink(activity?.intent)?.let(navController::openLink)
    }

    // The server says onboarding is not done (e.g. a new sign-in on this device): once per process, then it sends `done`.
    LaunchedEffect(gate) {
        if (gate == AuthGate.READY && services.shouldShowOnboarding()) navController.navigate(OnboardingRoute(fromSettings = true))
    }

    // Game celebrations: one delta at a time, each given the length of a snackbar before the next replaces it.
    var gameDelta by remember { mutableStateOf<GameDelta?>(null) }
    LaunchedEffect(services) {
        services.gameDeltas.collect { delta ->
            gameDelta = delta
            delay(GAME_DELTA_WINDOW_MS)
            gameDelta = null
        }
    }
    GameDeltaHost(gameDelta, snackbarHostState, shell.gameEnabled, onConsumed = {})
}

/** Stateless shell: navigation suite (bar / rail by window size) + top bar with Settings. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TravelAppScaffold(
    currentTopLevel: TopLevelDestination?,
    showNavigation: Boolean,
    onNavigate: (TopLevelDestination) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit = {},
    /** The shell's top app bar + [belowBar]; false for a tab (e.g. Near me) whose own screen brings its top bar. */
    showTopBar: Boolean = true,
    /** The tabs of the bar / rail (journey on or off). */
    tabs: List<TopLevelDestination> = TopLevelDestination.forJourney(false),
    /** Classic shell: Settings sits in the top bar. Journey: it is reached from You. */
    showSettingsAction: Boolean = true,
    /** Content between the top bar and the screen: Explore's entries and the coach mark. */
    belowBar: @Composable () -> Unit = {},
    /** Notifications bell (top bar action); empty in previews and tests. */
    bell: @Composable () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    /** A floating overlay over the screen (the global co-pilot launcher); aligns itself within the body Box. */
    fab: @Composable BoxScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    val sink = LocalUiEventSink.current
    // Shared holder for the current screen's own bottom-bar height (e.g. the results My Plan bar). The bar writes it,
    // the floating launchers below read it to sit above the bar rather than over its content (item 7). One instance
    // for the shell, provided around both the content and the launchers so the value reaches the launchers.
    val contentBottomBarHeight = remember { mutableStateOf(0.dp) }
    val body: @Composable (Boolean) -> Unit = { liftedByBottomBar ->
        // Edge-to-edge: the system navigation bar sits behind the content. Where a bottom navigation bar already
        // lifts the body above those buttons, consume the navigation-bar inset for the whole body, so a bottom-anchored
        // control inside a screen (via Modifier.bottomBarInsets()) or its own Scaffold bottomBar adds nothing and is
        // never padded twice; where there is no bottom bar (rail at expanded widths, or a full-screen route) the inset
        // survives and those controls clear the bar. This is what makes bottomBarInsets() safe to apply unconditionally.
        val consumeBottomInset = if (liftedByBottomBar) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier
        CompositionLocalProvider(LocalContentBottomBarHeight provides contentBottomBarHeight) {
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().then(consumeBottomInset)) {
                    if (showNavigation && currentTopLevel != null && showTopBar) {
                        TopAppBar(
                            title = { Text(stringResource(currentTopLevel.labelRes), modifier = Modifier.semantics { heading() }) },
                            actions = {
                                TopBarAction(Icons.Filled.Search, stringResource(R.string.nav_global_search), "nav.global_search", onOpenSearch)
                                bell()
                                if (showSettingsAction) {
                                    TopBarAction(
                                        Icons.Filled.Settings,
                                        stringResource(R.string.nav_settings),
                                        "nav.settings",
                                        onOpenSettings,
                                    )
                                }
                            },
                            // Above the screen below it: a list item scrolled under the bar must not count as covering
                            // the bar's 48 dp actions (accessibility services read the z-order, not the clip).
                            modifier = Modifier.zIndex(1f),
                        )
                    }
                    if (showNavigation && currentTopLevel != null && showTopBar) belowBar()
                    content()
                }
                // The launchers add navigation-bar inset padding (via bottomBarInsets) so they clear the system nav
                // buttons; the same consume as the body keeps them from being padded twice when a bottom bar lifts them.
                Box(Modifier.fillMaxSize().then(consumeBottomInset)) {
                    fab()
                }
                SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // NavigationSuiteScaffold shows a bottom navigation bar below the medium breakpoint and a side rail at or
        // above it; only the bottom bar lifts the body above the system navigation bar.
        val liftedByBottomBar = showNavigation && maxWidth < NAV_RAIL_MIN_WIDTH
        if (!showNavigation) {
            body(false)
        } else {
            ShellNavigationSuite(tabs, currentTopLevel, onNavigate, sink) { body(liftedByBottomBar) }
        }
    }
}

/** The adaptive navigation suite (bottom bar below the medium breakpoint, side rail at or above it) around [content]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShellNavigationSuite(
    tabs: List<TopLevelDestination>,
    currentTopLevel: TopLevelDestination?,
    onNavigate: (TopLevelDestination) -> Unit,
    sink: UiEventSink,
    content: @Composable () -> Unit,
) {
    NavigationSuiteScaffold(
        navigationSuiteItems = {
            tabs.forEach { dest ->
                item(
                    selected = dest == currentTopLevel,
                    onClick = {
                        runCatching { sink.onUiEvent(UiEventKind.TAP, dest.telemetryId, null) }
                        onNavigate(dest)
                    },
                    icon = { Icon(dest.icon, contentDescription = null) },
                    label = { Text(stringResource(dest.labelRes)) },
                )
            }
        },
    ) { content() }
}

/**
 * One top-bar action. Its layout bounds are the full 48 x 48 dp target (Material's IconButton is a 40 dp container
 * with the rest as touch padding, which the Accessibility Test Framework measured as too small; E2E O2).
 */
@Composable
private fun TopBarAction(icon: ImageVector, label: String, tid: String, onClick: () -> Unit) {
    TpIconButton(onClick = onClick, tid = tid, modifier = Modifier.size(TravelTheme.spacing.minTouchTarget)) {
        Icon(icon, contentDescription = label)
    }
}

private fun NavDestination?.isOn(dest: TopLevelDestination): Boolean = isOn(dest.routeClass)

private fun NavDestination?.isOn(route: kotlin.reflect.KClass<out AppRoute>): Boolean = this?.hierarchy?.any { it.hasRoute(route) } == true

/**
 * The NavHost's start: the screen the decided gate shows first, so a signed-out start never composes Home (whose
 * screens make authed requests). Null while the gate is LOADING: compose nothing yet. Later gate changes navigate.
 */
internal fun startDestinationFor(gate: AuthGate, home: AppRoute = HomeRoute): AppRoute? =
    when (gate) {
        AuthGate.LOADING -> null
        AuthGate.SIGNED_OUT -> LoginRoute
        AuthGate.MUST_CHANGE_PASSWORD -> ChangePasswordRoute
        AuthGate.NEEDS_ONBOARDING -> OnboardingRoute()
        AuthGate.READY -> home
    }

/** Where the gate must send the user from [current], or null to stay. The public share viewer is always allowed. */
internal fun gateTarget(gate: AuthGate, current: NavDestination, retakingQuiz: Boolean, home: AppRoute): AppRoute? {
    if (current.hasRoute(ShareRoute::class)) return null
    return when (gate) {
        AuthGate.LOADING -> null
        AuthGate.SIGNED_OUT -> LoginRoute.takeUnless { current.isSignedOutScreen() }
        AuthGate.MUST_CHANGE_PASSWORD -> ChangePasswordRoute.takeUnless { current.hasRoute(ChangePasswordRoute::class) }
        AuthGate.NEEDS_ONBOARDING -> OnboardingRoute().takeUnless { current.hasRoute(OnboardingRoute::class) }
        AuthGate.READY -> home.takeIf { current.isGateScreen() && !retakingQuiz }
    }
}

/** Login and the account screens a signed-out user moves between (sign-up, check email, verify, forgot / reset, social username). */
private fun NavDestination.isSignedOutScreen(): Boolean =
    hasRoute(LoginRoute::class) ||
        hasRoute(SignUpRoute::class) ||
        hasRoute(CheckEmailRoute::class) ||
        hasRoute(VerifyEmailRoute::class) ||
        hasRoute(ForgotPasswordRoute::class) ||
        hasRoute(ResetPasswordRoute::class) ||
        hasRoute(OauthUsernameRoute::class)

/** An emailed link opens its screen when signed out or ready; behind another gate screen it is held and replayed. */
private fun AuthGate.opensAccountLinks(): Boolean = this == AuthGate.SIGNED_OUT || this == AuthGate.READY

private fun NavHostController.openLink(link: String) {
    val account = DeepLinkIntents.accountRoute(link)
    if (account != null) navigate(account) else handleDeepLink(Intent(Intent.ACTION_VIEW, link.toUri()))
}

/** How long a celebration owns the host before the next one: the length of a short snackbar. */
private const val GAME_DELTA_WINDOW_MS = 4_500L

private val offlinePackTab: TripTabContent = { trip, modifier -> OfflinePackTabContent(trip.id, modifier) }

/** The trip tabs this task wires (Overview and Prep are built in); Offline only when the server allows the pack. */
private fun tripTabContent(
    offlinePack: Boolean,
    onAddExpense: (Long) -> Unit,
    onWhereNext: () -> Unit,
    onPlanThis: (String) -> Unit,
): Map<TripTab, TripTabContent> =
    buildMap {
        put(TripTab.Today, todayTabContent(onAddExpense = onAddExpense))
        put(TripTab.Money, moneyTabContent())
        put(TripTab.Journal, journalTabContent())
        put(TripTab.Recap, recapTabContent(onWhereNext = onWhereNext, onPlanThis = onPlanThis))
        if (offlinePack) put(TripTab.Offline, offlinePackTab)
    }

private fun NavDestination.isGateScreen(): Boolean =
    hasRoute(LoginRoute::class) || hasRoute(ChangePasswordRoute::class) || hasRoute(OnboardingRoute::class)

/**
 * Whether the global co-pilot launcher shows on this destination: everywhere a signed-in user can be, except the
 * gate / signed-out screens, the public Share page, the full chat (the co-pilot's own home) and Results (its own
 * top-bar launcher already opens the co-pilot there).
 */
private fun NavDestination.allowsCoPilotLauncher(): Boolean =
    !isGateScreen() &&
        !isSignedOutScreen() &&
        !hasRoute(ShareRoute::class) &&
        !hasRoute(ChatRoute::class) &&
        !hasRoute(ResultsRoute::class)

/**
 * Whether the global co-pilot launcher FAB should show for the gate and destination. The co-pilot is always available (it
 * is now the single conversational + planning surface that replaces the Chat tab), so only the gate and the destination
 * decide — the `features.workspace_v2` flag no longer gates reachability of chat.
 */
private fun showCoPilotLauncher(gate: AuthGate, destination: NavDestination?): Boolean =
    gate == AuthGate.READY && destination?.allowsCoPilotLauncher() == true

/** Whether the global feedback launcher FAB should show: on every signed-in screen except the gate / sign-up / share screens. */
private fun showFeedbackLauncher(gate: AuthGate, destination: NavDestination?): Boolean =
    gate == AuthGate.READY && destination != null && !destination.isGateScreen() && !destination.isSignedOutScreen() && !destination.hasRoute(ShareRoute::class)

/**
 * The shell's floating launchers over the screen: the co-pilot (bottom-end) and feedback (bottom-start), on the same
 * level. Both clear the system navigation bar via `Modifier.bottomBarInsets()`; where a bottom navigation bar already
 * lifts them clear of it the body consumes that inset, so this never double-pads.
 */
@Composable
private fun BoxScope.FloatingLaunchers(showCoPilot: Boolean, showFeedback: Boolean) {
    // A screen's own bottom bar (the results "My Plan" bar) publishes its height; the launchers then rest just above
    // it instead of floating over its content, which was hiding the My Plan count/total (item 7). That height already
    // clears the system navigation bar, so we lift by it INSTEAD of bottomBarInsets(); with no such bar (the usual
    // case) we fall back to clearing the nav bar as before.
    val contentBar = LocalContentBottomBarHeight.current.value
    val liftAboveBottomBar: Modifier = if (contentBar > 0.dp) Modifier.padding(bottom = contentBar) else Modifier.bottomBarInsets()
    if (showCoPilot) {
        CoPilotLauncherFab(
            Modifier.align(Alignment.BottomEnd).then(liftAboveBottomBar).padding(TravelTheme.spacing.gutter),
        )
    }
    if (showFeedback) {
        FeedbackLauncherFab(
            Modifier.align(Alignment.BottomStart).then(liftAboveBottomBar).padding(TravelTheme.spacing.gutter),
        )
    }
}

/** Alerts' daily-quiz row: switches to the Play tab (it hides itself when the game is off). */
internal fun NavHostController.openPlay() = navigateToTopLevel(TopLevelDestination.PLAY)

private fun NavHostController.navigateToTopLevel(dest: TopLevelDestination) = navigateToTopLevel(dest.route)

/**
 * Switches to a top-level tab (popUpTo start with saveState, launchSingleTop, restoreState). A route
 * with arguments (e.g. `SearchRoute(mode = "compare")`) is not restored from the tab's saved state,
 * so its arguments arrive.
 */
private fun NavHostController.navigateToTopLevel(route: AppRoute) {
    val restore = restoresTabState(route)
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = restore
        restoreState = restore
    }
}

/** Opens the ideas feed, or null (no entry shown) when `features.social` is off. */
private fun NavHostController.feedEntry(enabled: Boolean): (() -> Unit)? = if (enabled) ({ navigate(SocialRoute) { launchSingleTop = true } }) else null

/** Opens one idea, or null (no entry) when `features.social` is off. */
private fun NavHostController.ideaEntry(enabled: Boolean): ((Long) -> Unit)? =
    if (enabled) ({ id -> navigate(IdeaRoute(id)) { launchSingleTop = true } }) else null

/** Opens one public profile by handle, or null (no entry) when `features.social` is off. */
private fun NavHostController.profileEntry(enabled: Boolean): ((String) -> Unit)? =
    if (enabled) ({ handle -> navigate(ProfileRoute(handle)) { launchSingleTop = true } }) else null

/** Top-level routes switch tabs; everything else is pushed. */
private fun NavHostController.navigateTo(route: AppRoute) {
    if (isTopLevelRoute(route)) navigateToTopLevel(route) else navigate(route)
}

/** True when [route] is one of the navigation-suite destinations (with or without arguments). */
internal fun isTopLevelRoute(route: AppRoute): Boolean = TopLevelDestination.entries.any { it.routeClass.isInstance(route) }

/** True when [route] is a tab's plain route, so its saved state may be restored. */
internal fun restoresTabState(route: AppRoute): Boolean = TopLevelDestination.entries.any { it.route == route }
