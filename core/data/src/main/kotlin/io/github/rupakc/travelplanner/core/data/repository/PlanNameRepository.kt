package io.github.rupakc.travelplanner.core.data.repository

import io.github.rupakc.travelplanner.core.model.plan.PlanNameRequest
import kotlin.random.Random

/**
 * Catchy auto plan name (batch-4 #7). [autoName] asks `POST /api/plan-name` for an engaging, code-free name
 * when `features.plan_namer` is on and the call succeeds; otherwise it returns the deterministic local
 * generator's name. Both paths use the city name the caller passes in [PlanNameRequest] — never an airport
 * code — so the result never shows a bare IATA code. A user's edited name always wins (checked by the caller).
 */
interface PlanNameRepository {
    suspend fun autoName(request: PlanNameRequest, fallbackRandom: Random = Random.Default): String
}
