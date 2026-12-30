package io.github.rupakc.travelplanner.core.model.stream

import io.github.rupakc.travelplanner.core.model.chat.ChatItinerary
import io.github.rupakc.travelplanner.core.model.chat.ChipKind
import io.github.rupakc.travelplanner.core.model.chat.CopilotChip
import io.github.rupakc.travelplanner.core.model.chat.TripMapCity
import io.github.rupakc.travelplanner.core.model.importlink.ImportPreview
import io.github.rupakc.travelplanner.core.model.json.EmptyJsonObject
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.json.lenientDouble
import io.github.rupakc.travelplanner.core.model.search.LayoverDetailsBatch
import io.github.rupakc.travelplanner.core.model.section.ConfidenceData
import io.github.rupakc.travelplanner.core.model.section.DataSource
import io.github.rupakc.travelplanner.core.model.section.PricingAdvisorData
import io.github.rupakc.travelplanner.core.model.section.SectionDecoder
import io.github.rupakc.travelplanner.core.model.section.SectionId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Decodes one SSE `data:` payload (the JSON after `data: `) into a typed event.
 * Pure and total: malformed JSON → `null` (skip the line, as the web does),
 * unknown `type` → `Unknown`.
 */
object EventDecoder {
    fun parseObject(payload: String, json: Json = TravelJson): JsonObject? =
        runCatching { json.parseToJsonElement(payload) }.getOrNull() as? JsonObject

    fun decodeSearch(payload: String, json: Json = TravelJson): SearchEvent? = parseObject(payload, json)?.let { decodeSearch(it, json) }

    fun decodeSearch(obj: JsonObject, json: Json = TravelJson): SearchEvent {
        val type = obj.string("type")
        val source = DataSource.fromWire(obj.string("source"))
        val data = obj["data"] as? JsonObject ?: EmptyJsonObject
        SectionId.fromWire(type)?.let { id ->
            return SearchEvent.Section(id, source, SectionDecoder.decode(id, data, json), data)
        }
        return when (type) {
            "confidence" -> {
                SearchEvent.Confidence(
                    runCatching { json.decodeFromJsonElement(ConfidenceData.serializer(), data) }.getOrElse { ConfidenceData() },
                    source,
                )
            }

            "pricing_advisor" -> {
                SearchEvent.PricingAdvisor(
                    runCatching { json.decodeFromJsonElement(PricingAdvisorData.serializer(), data) }.getOrElse { PricingAdvisorData() },
                    source,
                )
            }

            "agent_status" -> {
                SearchEvent.AgentStatus(
                    agent = obj.string("agent").orEmpty(),
                    status = obj.string("status").orEmpty(),
                    phase = obj.string("phase"),
                    round = obj.int("round"),
                    maxRounds = obj.int("max_rounds"),
                    high = obj.int("high"),
                )
            }

            "layover_details" -> {
                SearchEvent.LayoverDetailsPrefetch(
                    runCatching { json.decodeFromJsonElement(LayoverDetailsBatch.serializer(), data) }.getOrElse { LayoverDetailsBatch() },
                )
            }

            "done" -> {
                SearchEvent.Done
            }

            else -> {
                SearchEvent.Unknown(type, obj)
            }
        }
    }

    fun decodeImport(payload: String, json: Json = TravelJson): ImportStreamEvent? = parseObject(payload, json)?.let { decodeImport(it, json) }

    /**
     * Decodes one `POST /api/import/extract/stream` frame. Mirrors [decodeSearch]: malformed JSON → `null` (skip the
     * line), unknown `type` → [ImportStreamEvent.Unknown], unknown `stage` kept verbatim (tolerated by the client).
     */
    fun decodeImport(obj: JsonObject, json: Json = TravelJson): ImportStreamEvent =
        when (obj.string("type")) {
            "stage" -> {
                ImportStreamEvent.Stage(obj.string("stage").orEmpty())
            }

            "preview" -> {
                val data = obj["data"] as? JsonObject ?: EmptyJsonObject
                ImportStreamEvent.Preview(
                    runCatching { json.decodeFromJsonElement(ImportPreview.serializer(), data) }.getOrElse { ImportPreview() },
                )
            }

            "done" -> {
                ImportStreamEvent.Done
            }

            "error" -> {
                ImportStreamEvent.Error(obj.string("error"), obj.string("error_code"))
            }

            else -> {
                ImportStreamEvent.Unknown(obj.string("type"), obj)
            }
        }

    fun decodeChat(payload: String, json: Json = TravelJson): ChatEvent? = parseObject(payload, json)?.let { decodeChat(it, json) }

    @Suppress("CyclomaticComplexMethod")
    fun decodeChat(obj: JsonObject, json: Json = TravelJson): ChatEvent {
        val type = obj.string("type")
        decodeCopilotEvent(type, obj)?.let { return it }
        return when (type) {
            "delta" -> {
                ChatEvent.Delta(obj.string("text").orEmpty())
            }

            "suggestions" -> {
                ChatEvent.Suggestions(
                    (obj["chips"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }.orEmpty(),
                )
            }

            "session_context_update" -> {
                ChatEvent.SessionContextUpdate(obj["context"] as? JsonObject ?: EmptyJsonObject)
            }

            "plan_action" -> {
                ChatEvent.PlanAction(
                    action = PlanActionType.fromWire(obj.string("action")),
                    field = obj.string("field").orEmpty(),
                    data = obj["data"] as? JsonObject,
                )
            }

            "planning_start" -> {
                ChatEvent.PlanningStart(obj.string("destination"))
            }

            "trip_map" -> {
                ChatEvent.TripMap(
                    origin = obj.string("origin"),
                    originLat = lenientDouble(obj["origin_lat"]),
                    originLng = lenientDouble(obj["origin_lng"]),
                    cities =
                        (obj["cities"] as? JsonArray)?.mapNotNull { el ->
                            runCatching { json.decodeFromJsonElement(TripMapCity.serializer(), el) }.getOrNull()
                        }.orEmpty(),
                    departureDate = obj.string("departure_date"),
                    returnDate = obj.string("return_date"),
                    numTravelers = lenientDouble(obj["num_travelers"])?.toInt(),
                )
            }

            "itinerary_generating" -> {
                ChatEvent.ItineraryGenerating
            }

            "comprehensive_itinerary" -> {
                decodeItinerary(obj, json)
            }

            "agent_status" -> {
                ChatEvent.AgentStatus(obj.string("agent").orEmpty(), obj.string("status").orEmpty())
            }

            "section_result" -> {
                val name = obj.string("section").orEmpty()
                val id = SectionId.fromWire(name)
                val data = obj["data"] as? JsonObject ?: EmptyJsonObject
                ChatEvent.SectionResult(name, id, DataSource.fromWire(obj.string("source")), id?.let { SectionDecoder.decode(it, data, json) }, data)
            }

            "planning_done" -> {
                ChatEvent.PlanningDone
            }

            "import_link" -> {
                obj.string("url")?.let { ChatEvent.ImportLink(it, obj.string("href")) } ?: ChatEvent.Unknown(type, obj)
            }

            "error" -> {
                ChatEvent.Error(obj.string("text"))
            }

            "message", "result" -> {
                ChatEvent.Message(obj.string("text").orEmpty())
            }

            "done" -> {
                ChatEvent.Done
            }

            else -> {
                ChatEvent.Unknown(type, obj)
            }
        }
    }

    /**
     * The Co-pilot v2 additive events (api-contract §4.4), or null when [type] is not one of them (the caller then
     * falls through to the v1 events). An event missing a required field becomes [ChatEvent.Unknown] (safe-ignored).
     */
    private fun decodeCopilotEvent(type: String?, obj: JsonObject): ChatEvent? =
        when (type) {
            "tool_proposed" -> {
                obj.string("tool")?.let { tool ->
                    ChatEvent.ToolProposed(obj.string("id").orEmpty(), tool, obj["args"] as? JsonObject ?: EmptyJsonObject, obj.bool("side_effect") ?: false)
                } ?: ChatEvent.Unknown(type, obj)
            }

            "tool_result" -> {
                obj.string("tool")?.let { tool ->
                    ChatEvent.ToolResult(obj.string("id").orEmpty(), tool, obj.bool("ok") ?: false, obj["data"] as? JsonObject, obj.string("summary"))
                } ?: ChatEvent.Unknown(type, obj)
            }

            "confirm_required" -> {
                val tool = obj.string("tool")
                val token = obj.string("confirm_token")
                if (tool == null || token.isNullOrBlank()) {
                    ChatEvent.Unknown(type, obj)
                } else {
                    ChatEvent.ConfirmRequired(
                        id = obj.string("id").orEmpty(),
                        tool = tool,
                        args = obj["args"] as? JsonObject ?: EmptyJsonObject,
                        label = obj.string("label"),
                        confirmText = obj.string("confirm_text"),
                        confirmToken = token,
                        expiresIn = obj.int("expires_in"),
                    )
                }
            }

            "chips" -> {
                ChatEvent.Chips((obj["chips"] as? JsonArray).orEmptyArray().mapNotNull { decodeChip(it) })
            }

            else -> {
                null
            }
        }

    private fun decodeItinerary(obj: JsonObject, json: Json): ChatEvent.ComprehensiveItinerary {
        val data = obj["data"] as? JsonObject ?: EmptyJsonObject
        val error = data.string("error")
        val itinerary = if (error != null) null else runCatching { json.decodeFromJsonElement(ChatItinerary.serializer(), data) }.getOrNull()
        return ChatEvent.ComprehensiveItinerary(itinerary, error ?: if (itinerary == null) "" else null, data)
    }

    private fun JsonObject.string(key: String): String? =
        when (val el: JsonElement? = this[key]) {
            null, JsonNull -> null
            is JsonPrimitive -> el.contentOrNull
            else -> null
        }

    /** A whole number, written as a number or as text; anything else (missing, null, a fraction, a word) is null. */
    private fun JsonObject.int(key: String): Int? = string(key)?.trim()?.toIntOrNull()

    /** A boolean written as a JSON boolean or the text "true"/"false"; anything else is null. */
    private fun JsonObject.bool(key: String): Boolean? =
        when (string(key)?.trim()?.lowercase()) {
            "true" -> true
            "false" -> false
            else -> null
        }

    private fun JsonArray?.orEmptyArray(): List<JsonElement> = this ?: emptyList()

    /** One `chips[]` entry. A chip with no id or label is dropped (nothing useful to render or tap). */
    private fun decodeChip(element: JsonElement): CopilotChip? {
        val obj = element as? JsonObject ?: return null
        val id = obj.string("id")?.takeIf { it.isNotBlank() } ?: return null
        val label = obj.string("label")?.takeIf { it.isNotBlank() } ?: return null
        return CopilotChip(
            id = id,
            kind = ChipKind.fromWire(obj.string("kind")),
            label = label,
            prompt = obj.string("prompt"),
            tool = obj.string("tool"),
            args = obj["args"] as? JsonObject,
            confirm = obj.bool("confirm") ?: false,
            confirmText = obj.string("confirm_text"),
            // The server may mint the token directly onto a confirm:true chip (the action_chips path, e.g. the
            // "Undo" chip of add_best_value_package, which emits no confirm_required). Read it; the reducer still
            // pairs in a token from a confirm_required event for chips that arrive without one (the propose path).
            confirmToken = obj.string("confirm_token"),
        )
    }
}
