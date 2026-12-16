package io.github.rupakc.travelplanner.feature.chat.di

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.rupakc.travelplanner.feature.chat.CoPilotPrompts
import io.github.rupakc.travelplanner.feature.chat.CoPilotQuickActions
import io.github.rupakc.travelplanner.feature.chat.R
import javax.inject.Inject

/** Quick-action prompts from the string resources (the web copy), in the app's current language. */
internal class ResourceCoPilotPrompts
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : CoPilotPrompts {
        override fun forKey(key: String): String? =
            when (key) {
                CoPilotQuickActions.LIGHTER -> R.string.copilot_quick_lighter
                CoPilotQuickActions.RAIN -> R.string.copilot_quick_rain
                CoPilotQuickActions.FOOD -> R.string.copilot_quick_food
                CoPilotQuickActions.HIDDEN -> R.string.copilot_quick_hidden
                else -> null
            }?.let(context::getString)
    }

@Module
@InstallIn(SingletonComponent::class)
internal abstract class CoPilotModule {
    @Binds abstract fun prompts(impl: ResourceCoPilotPrompts): CoPilotPrompts
}
