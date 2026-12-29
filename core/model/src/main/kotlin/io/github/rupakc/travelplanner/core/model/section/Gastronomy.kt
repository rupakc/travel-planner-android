package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.EmptyJsonObject
import io.github.rupakc.travelplanner.core.model.json.LenientBoolean
import io.github.rupakc.travelplanner.core.model.json.LenientDouble
import io.github.rupakc.travelplanner.core.model.json.LenientInt
import io.github.rupakc.travelplanner.core.model.json.LenientString
import io.github.rupakc.travelplanner.core.model.json.LenientStringList
import io.github.rupakc.travelplanner.core.model.json.RawBacked
import io.github.rupakc.travelplanner.core.model.json.RawBackedListSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonObject

/**
 * Gastronomy (web Gastronomy): dining and food exploration for the destination — restaurants and eateries
 * ([results], grouped by [Eatery.kind]), street-food markets ([streetFoodMarkets]), must-try local dishes
 * ([mustTryDishes]) and food-ordering/delivery apps ([deliveryApps]). Any eatery that is Michelin-starred
 * or world-renowned is also highlighted in its own sub-section; that block is hidden when there is none.
 */
@Serializable
data class GastronomyData(
    @Serializable(with = EateryListSerializer::class) val results: List<Eatery> = emptyList(),
    @SerialName("street_food_markets") val streetFoodMarkets: List<FoodMarket> = emptyList(),
    @SerialName("must_try_dishes") val mustTryDishes: List<Dish> = emptyList(),
    @SerialName("delivery_apps") val deliveryApps: List<DeliveryApp> = emptyList(),
    /**
     * Multi-city coverage note (additive, server-side `coverage.py`): the requested stops that came back with
     * zero items, as display city strings in trip order. Non-empty only on a multi-city trip when one or more
     * stops were empty; absent → empty on single-city trips, when nothing was missing, and on older backends.
     */
    @SerialName("missing_cities") val missingCities: LenientStringList = emptyList(),
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData

/**
 * One dining line item. [kind] discriminates the sub-section it leads (`restaurant`, `fine_dining`,
 * `local_chain`, `international_chain`, `street_food`). [dietary] lists the diets served (Vegan, Vegetarian,
 * Mixed…); [calorieLevel] and [carbonLevel] are high/medium/low labels. [priceTier] / [priceNote] are shown
 * verbatim (never parsed into a number). [mustTry] names the dishes to order here. [michelinStars] and
 * [worldRenowned] mark the celebrated places; [infoUrl] / [mapsUrl] / [reservationUrl] are learn-more, map and
 * reservation links.
 */
@Serializable
data class Eatery(
    val name: String? = null,
    val cuisine: String? = null,
    val category: String? = null,
    val description: String? = null,
    val neighbourhood: String? = null,
    val address: String? = null,
    val city: String? = null,
    /** restaurant | fine_dining | local_chain | international_chain | street_food. */
    val kind: String? = null,
    val dietary: LenientStringList = emptyList(),
    /** high | medium | low. */
    @SerialName("calorie_level") val calorieLevel: LenientString = null,
    @SerialName("price_tier") val priceTier: LenientString = null,
    @SerialName("price_note") val priceNote: LenientString = null,
    val rating: LenientDouble = null,
    @SerialName("review_count") val reviewCount: LenientInt = null,
    /** Dishes to order here (web "Must try"). */
    @SerialName("must_try") val mustTry: LenientStringList = emptyList(),
    @SerialName("michelin_stars") val michelinStars: LenientInt = null,
    @SerialName("world_renowned") val worldRenowned: LenientBoolean = null,
    @SerialName("hidden_gem") val hiddenGem: LenientBoolean = null,
    val exotic: LenientBoolean = null,
    /** low | medium | high. */
    @SerialName("carbon_level") val carbonLevel: LenientString = null,
    val highlights: LenientStringList = emptyList(),
    @SerialName("why_eat") val whyEat: String? = null,
    /** Detail-modal text (C4): fuller than [description]; absent on older backends. */
    val about: LenientString = null,
    @SerialName("opening_hours") val openingHours: LenientString = null,
    @SerialName("best_time") val bestTime: String? = null,
    @SerialName("info_url") val infoUrl: String? = null,
    @SerialName("maps_url") val mapsUrl: String? = null,
    @SerialName("reservation_url") val reservationUrl: String? = null,
    /** Real image (C5); absent → clients draw a labelled illustration. */
    @Serializable(with = LenientItemImageSerializer::class) val image: ItemImage? = null,
    /** Per-item verification (C3); absent on older backends. */
    @Serializable(with = LenientItemVerificationSerializer::class) val verification: ItemVerification? = null,
    @Transient override val raw: JsonObject = EmptyJsonObject,
) : RawBacked<Eatery> {
    override fun withRaw(raw: JsonObject): Eatery = copy(raw = raw)

    /** True when this eatery is worth a dedicated highlight (Michelin-starred or world-renowned). */
    val isCelebrated: Boolean get() = (michelinStars ?: 0) > 0 || worldRenowned == true
}

object EateryListSerializer : RawBackedListSerializer<Eatery>(Eatery.serializer())

/** A street-food market or food hall: where it is, when it opens and what it is known for. */
@Serializable
data class FoodMarket(
    val name: String? = null,
    val description: String? = null,
    val location: String? = null,
    val city: String? = null,
    val hours: LenientString = null,
    val specialties: LenientStringList = emptyList(),
    @SerialName("info_url") val infoUrl: String? = null,
    @SerialName("maps_url") val mapsUrl: String? = null,
    @Serializable(with = LenientItemImageSerializer::class) val image: ItemImage? = null,
)

/** A must-try local dish or street food: where to try it, its diet fit, calorie and carbon labels. */
@Serializable
data class Dish(
    val name: String? = null,
    val description: String? = null,
    @SerialName("where_to_try") val whereToTry: String? = null,
    val dietary: LenientStringList = emptyList(),
    @SerialName("calorie_level") val calorieLevel: LenientString = null,
    @SerialName("carbon_level") val carbonLevel: LenientString = null,
    val exotic: LenientBoolean = null,
)

/** A food-ordering / delivery app (Uber Eats, Wolt…): what it covers and where to get it. */
@Serializable
data class DeliveryApp(
    val name: String? = null,
    val description: String? = null,
    @SerialName("coverage_note") val coverageNote: String? = null,
    @SerialName("website_url") val websiteUrl: String? = null,
    @SerialName("android_url") val androidUrl: String? = null,
    @SerialName("ios_url") val iosUrl: String? = null,
    @SerialName("info_url") val infoUrl: String? = null,
)
