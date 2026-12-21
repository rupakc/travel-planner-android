package io.github.rupakc.travelplanner.core.data.impl

import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.data.repository.JourneyFlagsRepository
import io.github.rupakc.travelplanner.core.data.repository.PlanNameRepository
import io.github.rupakc.travelplanner.core.domain.plan.generatePlanName
import io.github.rupakc.travelplanner.core.model.plan.PlanNameRequest
import io.github.rupakc.travelplanner.core.network.api.PlanNameApi
import io.github.rupakc.travelplanner.core.network.apiCall
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

@Singleton
class PlanNameRepositoryImpl
    @Inject
    constructor(
        private val api: PlanNameApi,
        private val flags: JourneyFlagsRepository,
    ) : PlanNameRepository {
        override suspend fun autoName(request: PlanNameRequest, fallbackRandom: Random): String {
            // The local fallback uses the city of the (possibly multi-city) destination, never an IATA code.
            val fallbackCity = request.destination?.takeIf(String::isNotBlank) ?: request.destinations?.lastOrNull { it.isNotBlank() }
            val fallback = { generatePlanName(fallbackCity, request.interests, request.departureDate, fallbackRandom) }
            if (!flags.flags().planNamer) return fallback()
            return when (val result = apiCall { api.planName(request) }) {
                is AppResult.Success -> result.value.name?.trim()?.takeIf(String::isNotEmpty) ?: fallback()
                is AppResult.Failure -> fallback()
            }
        }
    }
