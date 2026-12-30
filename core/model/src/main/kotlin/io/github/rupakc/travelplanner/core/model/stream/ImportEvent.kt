package io.github.rupakc.travelplanner.core.model.stream

import io.github.rupakc.travelplanner.core.model.importlink.ImportPreview
import kotlinx.serialization.json.JsonObject

/**
 * One `data:` frame of `POST /api/import/extract/stream` (frozen wire contract). Mirrors [SearchEvent]: pure and
 * total, forward-compatible (an unknown `type` or an unknown [Stage.stage] is tolerated, never a crash).
 */
sealed interface ImportStreamEvent {
    /**
     * A progress stage: `reading` (fetch page/caption/metadata), `watching` (model watching the video — video path
     * only), `understanding` (model reading text/caption), `finding` (grounding), `mapping` (building destinations).
     * [stage] is kept as the raw wire string so an unknown stage is tolerated (the client maps it to "Working…").
     * The caption-only path never emits `watching`.
     */
    data class Stage(val stage: String) : ImportStreamEvent

    /** The finished preview. */
    data class Preview(val data: ImportPreview) : ImportStreamEvent

    /** Terminal success. */
    data object Done : ImportStreamEvent

    /**
     * Terminal failure. [errorCode] is identical to the non-stream `_fail(...)` codes (plus `video_unsupported`,
     * `video_live`, `video_private`) so the client reuses the existing import error cards; [error] is the message.
     */
    data class Error(val error: String?, val errorCode: String?) : ImportStreamEvent

    /** Any other `type` (forward compatibility: ignore). */
    data class Unknown(val type: String?, val raw: JsonObject) : ImportStreamEvent
}
