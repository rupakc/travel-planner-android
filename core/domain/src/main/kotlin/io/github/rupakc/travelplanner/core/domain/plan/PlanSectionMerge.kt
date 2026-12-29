package io.github.rupakc.travelplanner.core.domain.plan

import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.plan.PlanSelectionsSerializer
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject

/**
 * Conflict-safe, section-level merge for collaborative plan edits — the Kotlin twin of the web
 * `frontend/src/utils/collab.js`. Pure: no I/O, deterministic, fully unit-tested.
 *
 * A plan's selections are a flat map of top-level sections (`flights`, `hotel`, `activities`, …).
 * When two people edit different sections at once we must send only the sections that changed, so a
 * stale whole-selections write can never clobber a section the other person just touched. The
 * backend merges the patch onto the server's current selections and bumps the version.
 */
object PlanSectionMerge {
    /**
     * The sections whose value in [current] differs from [base], as a patch to PUT. A section present
     * in [base] but gone from [current] maps to [JsonNull] (the backend treats that as "clear it"),
     * matching the web helper exactly.
     */
    fun changedSections(base: JsonObject, current: JsonObject): JsonObject =
        buildJsonObject {
            for (key in base.keys + current.keys) {
                val before = base[key]
                val after = current[key]
                if (before != after) put(key, after ?: JsonNull)
            }
        }

    /** [changedSections] over two [PlanSelections] (encoded to their wire JSON first). */
    fun changedSections(base: PlanSelections, current: PlanSelections): JsonObject =
        changedSections(PlanSelectionsSerializer.toJson(base), PlanSelectionsSerializer.toJson(current))

    /** True when [current] differs from [base] at any top-level section. */
    fun isDirty(base: PlanSelections, current: PlanSelections): Boolean = changedSections(base, current).isNotEmpty()

    /** The outcome of rebasing local edits onto the server's latest selections. */
    data class Rebased(val selections: PlanSelections, val patch: JsonObject)

    /**
     * After a 409 conflict: re-apply the sections the user changed (the [base]→[mine] patch) on top of
     * the [server]'s current selections. Returns the merged selections to show the user and the [patch]
     * to retry with. The user's own edited sections win within those sections; every other section
     * keeps the server's newer value.
     */
    fun rebase(server: PlanSelections, base: PlanSelections, mine: PlanSelections): Rebased {
        val patch = changedSections(base, mine)
        val serverJson = PlanSelectionsSerializer.toJson(server)
        val merged =
            buildJsonObject {
                serverJson.forEach { (key, value) -> put(key, value) }
                patch.forEach { (key, value) -> put(key, value) }
            }
        return Rebased(PlanSelectionsSerializer.fromJson(merged), patch)
    }
}
