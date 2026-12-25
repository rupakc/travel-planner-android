package io.github.rupakc.travelplanner.core.model.chat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** Whether a follow-up chip asks a question or runs a tool (api-contract §4.4 `chips`). */
enum class ChipKind {
    QUESTION,
    ACTION,
    ;

    companion object {
        /** Wire value → kind; an unknown kind is treated as a question (tap sends its [CopilotChip.prompt]/label). */
        fun fromWire(value: String?): ChipKind = if (value == "action") ACTION else QUESTION
    }
}

/**
 * One typed follow-up chip from a `chips` event (api-contract §4.4). Server-localized: [label] and [confirmText]
 * are rendered as-is, like a backend `detail` string (keeps 7-language parity in one place). Chips are
 * actions/suggestions, **never a trust/verification signal** — never styled as the verification chip.
 *
 * - [ChipKind.QUESTION]: tapping sends [prompt] (fallback [label]) as a new user message.
 * - [ChipKind.ACTION]: tapping invokes [tool] with [args]. When [confirm] is true the client shows a two-step
 *   confirm with [confirmText], then re-posts with `action{tool,args,confirmToken}`; [confirmToken] is paired in
 *   from the matching `confirm_required` event by the reducer (null until then, or for a read-only tool).
 */
@Serializable
data class CopilotChip(
    val id: String,
    val kind: ChipKind,
    val label: String,
    val prompt: String? = null,
    val tool: String? = null,
    val args: JsonObject? = null,
    val confirm: Boolean = false,
    @SerialName("confirm_text") val confirmText: String? = null,
    /**
     * The token to send back with `action{}` on confirm. The server often mints it directly onto a confirm:true
     * chip (the action_chips path, e.g. the "Undo" chip of add_best_value_package, whose turn emits no
     * `confirm_required`), so it IS read off the wire. When a chip arrives without one (the propose path, where the
     * token rode on a separate `confirm_required` event), the reducer pairs it in. Null for a read-only tool.
     */
    @SerialName("confirm_token") val confirmToken: String? = null,
) {
    /** The prompt a question chip sends when tapped (never blank: falls back to the label). */
    val questionPrompt: String get() = prompt?.takeIf { it.isNotBlank() } ?: label

    /** The action a tappable action chip runs, or null for a question chip / a chip missing its tool. */
    fun toAction(): CopilotAction? {
        val name = tool?.takeIf { it.isNotBlank() } ?: return null
        if (kind != ChipKind.ACTION) return null
        return CopilotAction(tool = name, args = args ?: EMPTY_ARGS, confirmToken = confirmToken)
    }

    private companion object {
        val EMPTY_ARGS = JsonObject(emptyMap())
    }
}
