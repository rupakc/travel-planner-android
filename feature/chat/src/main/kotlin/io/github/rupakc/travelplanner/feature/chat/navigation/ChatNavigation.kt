package io.github.rupakc.travelplanner.feature.chat.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.navDeepLink
import androidx.navigation.toRoute
import io.github.rupakc.travelplanner.core.model.navigation.ChatRoute as ChatDestination
import io.github.rupakc.travelplanner.core.model.navigation.CoPilotRoute as CoPilotDestination
import io.github.rupakc.travelplanner.core.model.navigation.DeepLinks
import io.github.rupakc.travelplanner.feature.chat.ChatRoute
import io.github.rupakc.travelplanner.feature.chat.CoPilotRoute

/**
 * Chat graph. [onOpenImport] handles `import_link` (Search "From a link" with the URL),
 * [onOpenMyPlan] opens the shared My Plan (owned by the plan feature) and [onOpenPlan]
 * opens a plan just saved from a chat itinerary. The co-pilot (opened from Results) goes to the full chat through
 * [onOpenCoPilotFullChat] and closes with [onCloseCoPilot].
 */
fun NavGraphBuilder.chatGraph(
    onOpenImport: (url: String) -> Unit,
    onOpenMyPlan: () -> Unit = {},
    onOpenPlan: (planId: Long) -> Unit = {},
    onOpenCoPilotFullChat: () -> Unit = {},
    onCloseCoPilot: () -> Unit = {},
) {
    composable<ChatDestination>(deepLinks = listOf(navDeepLink { uriPattern = DeepLinks.CHAT_PATTERN })) { entry ->
        ChatRoute(
            threadId = entry.toRoute<ChatDestination>().threadId,
            onOpenImport = onOpenImport,
            onOpenMyPlan = onOpenMyPlan,
            onOpenPlan = onOpenPlan,
        )
    }
    composable<CoPilotDestination> { entry ->
        CoPilotRoute(onBack = onCloseCoPilot, onOpenFullChat = onOpenCoPilotFullChat, seed = entry.toRoute<CoPilotDestination>().seed)
    }
}
