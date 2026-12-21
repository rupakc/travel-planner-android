package io.github.rupakc.travelplanner.feature.results.sections.info

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelShape
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.WeatherDay
import io.github.rupakc.travelplanner.core.ui.watch.currentLocale
import io.github.rupakc.travelplanner.feature.results.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Weather forecast as one full-width row per day (web components/results/WeatherForecast.jsx).
 * Every row and the header share one set of column weights, so day · icon · conditions ·
 * low–high range · rain · wind line up across all days at any width. Compact widths (or large
 * font scales) fold each row into two lines: day / icon / range, then conditions + rain + wind,
 * wrapping instead of clipping. Colours, type, shapes and spacing come from TravelTheme.
 */

/** Overall low/high of the forecast so every day's range bar shares one scale. */
internal data class TempScale(val lo: Double, val hi: Double)

internal fun tempScale(days: List<WeatherDay>): TempScale? {
    val values = days.flatMap { listOfNotNull(it.tempLowC, it.tempHighC) }.filter(Double::isFinite)
    val lo = values.minOrNull() ?: return null
    val hi = values.max()
    return TempScale(lo, if (hi == lo) lo + 1 else hi)
}

/** Range-bar geometry as fractions of the track: [start] offset and [width] (≥ a visible minimum). */
internal data class RangeFractions(val start: Float, val width: Float)

internal fun rangeFractions(low: Double?, high: Double?, scale: TempScale?): RangeFractions? {
    if (scale == null) return null
    val a = (low ?: high)?.takeIf(Double::isFinite) ?: return null
    val b = (high ?: low)?.takeIf(Double::isFinite) ?: return null
    val span = scale.hi - scale.lo
    val start = ((minOf(a, b) - scale.lo) / span).coerceIn(0.0, 1.0).toFloat()
    val width = (abs(b - a) / span).toFloat().coerceIn(MIN_BAR_FRACTION, (1f - start).coerceAtLeast(MIN_BAR_FRACTION))
    val clampedStart = start.coerceAtMost(1f - width)
    return RangeFractions(clampedStart, width)
}

/** "Mon" in the user's locale for an ISO date; null when unparseable. */
internal fun weekdayShort(iso: String?, locale: Locale): String? {
    if (iso.isNullOrBlank()) return null
    return try {
        DateTimeFormatter.ofPattern("EEE", locale).format(LocalDate.parse(iso.take(ISO_DATE_LENGTH)))
    } catch (_: DateTimeParseException) {
        null
    }
}

private const val ISO_DATE_LENGTH = 10
private const val MIN_BAR_FRACTION = 0.04f

/** Below this (font-scale-adjusted) width a row folds into two lines. */
private val WideRowMinWidth = 520.dp

private object WeatherRowDimens {
    val Icon = 40.dp
    val RowMinHeight = 56.dp
    val Bar = 6.dp
    val BarMinWidth = 24.dp
    val Border = 1.dp
}

/** Column weights shared by the header and every row (wide layout). */
private object Wide {
    const val DAY = 1.1f
    const val COND = 1.7f
    const val TEMP = 2.1f
    const val RAIN = 0.9f
    const val WIND = 0.9f
}

/** Column weights of the compact first line. */
private object Compact {
    const val DAY = 1f
    const val TEMP = 1.4f
}

/** All [days] as aligned full-width rows; [scale] is shared by the whole forecast. */
@Composable
internal fun WeatherDayList(days: List<WeatherDay>, scale: TempScale?, keyPrefix: String, modifier: Modifier = Modifier) {
    if (days.isEmpty()) return
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val wide = maxWidth / fontScale >= WideRowMinWidth
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
            if (wide) WeatherHeader()
            days.forEachIndexed { i, day ->
                key("$keyPrefix-${day.city.orEmpty()}-${day.date.orEmpty()}-$i") { WeatherDayRow(day, scale, wide) }
            }
        }
    }
}

/** Column headings (wide only; compact rows carry their own units). Decorative for TalkBack: rows read in full. */
@Composable
private fun WeatherHeader() {
    val style = TravelTheme.typography.labelSmall
    val color = TravelTheme.colors.onSurfaceVariant
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = TravelTheme.spacing.md)
            .clearAndSetSemantics { testTag = "weather_header" },
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.weather_row_col_day), Modifier.weight(Wide.DAY), style = style, color = color, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(WeatherRowDimens.Icon))
        Text(stringResource(R.string.weather_row_col_conditions), Modifier.weight(Wide.COND), style = style, color = color, fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(R.string.weather_row_col_temp),
            Modifier.weight(Wide.TEMP),
            style = style,
            color = color,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.weather_row_col_rain),
            Modifier.weight(Wide.RAIN),
            style = style,
            color = color,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.weather_row_col_wind),
            Modifier.weight(Wide.WIND),
            style = style,
            color = color,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
    }
}

/** Display strings of one day, built once per row. */
private data class DayTexts(
    val weekday: String,
    val date: String,
    val emoji: String,
    val condition: String,
    val low: Double?,
    val high: Double?,
    val rain: String,
    val rainWet: Boolean,
    val wind: String,
    val poor: Boolean,
    val a11y: String,
)

@Composable
private fun dayTexts(day: WeatherDay): DayTexts {
    val locale = currentLocale()
    val weekday = weekdayShort(day.date, locale)
    val date = shortDate(day.date, locale)
    val high = day.tempHighC?.takeIf(Double::isFinite)
    val low = day.tempLowC?.takeIf(Double::isFinite)
    val mm = day.precipitationMm?.takeIf(Double::isFinite)
    val chance = day.precipitationProbability?.takeIf(Double::isFinite)?.roundToInt()?.coerceIn(0, PERCENT)
    val wind = day.windKmh?.takeIf(Double::isFinite)?.roundToInt()
    val mmText = mm?.let { stringResource(R.string.weather_row_rain_mm, String.format(locale, "%.1f", it)) }
    val rain =
        listOfNotNull(mmText, chance?.let { stringResource(R.string.weather_row_rain_chance, it) })
            .joinToString(" · ")
            .ifEmpty { DASH }
    val windText = wind?.let { stringResource(R.string.weather_row_wind_kmh, it) }
    val condition = day.description?.trim().orEmpty()
    val poor = day.isPoor == true
    val poorLabel = stringResource(R.string.weather_poor_marker)
    val a11y =
        listOfNotNull(
            listOfNotNull(weekday, date).joinToString(" ").ifBlank { null },
            day.city?.takeIf { it.isNotBlank() }?.let(::cityName),
            condition.ifEmpty { null },
            high?.let { stringResource(R.string.weather_row_a11y_high, it.roundToInt()) },
            low?.let { stringResource(R.string.weather_row_a11y_low, it.roundToInt()) },
            mmText?.let { stringResource(R.string.weather_row_a11y_rain, it) },
            chance?.let { stringResource(R.string.weather_row_a11y_chance, it) },
            windText?.let { stringResource(R.string.weather_row_a11y_wind, it) },
            poorLabel.takeIf { poor },
        ).joinToString(", ")
    return DayTexts(
        weekday = weekday ?: date ?: DASH,
        date = if (weekday != null) date.orEmpty() else "",
        emoji = weatherEmoji(day.weatherCode),
        condition = condition,
        low = low,
        high = high,
        rain = rain,
        rainWet = (mm ?: 0.0) > 0.0 || (chance ?: 0) > 0,
        wind = windText ?: DASH,
        poor = poor,
        a11y = a11y,
    )
}

private const val DASH = "—"
private const val PERCENT = 100

@Composable
private fun WeatherDayRow(day: WeatherDay, scale: TempScale?, wide: Boolean) {
    val t = dayTexts(day)
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = WeatherRowDimens.RowMinHeight)
                .clearAndSetSemantics {
                    testTag = "weather_day"
                    contentDescription = t.a11y
                },
        shape = TravelShape.ItemCard,
        color = if (t.poor) TravelTheme.extendedColors.warningContainer else TravelTheme.colors.surface,
        border = BorderStroke(WeatherRowDimens.Border, if (t.poor) TravelTheme.extendedColors.warningBorder else TravelTheme.colors.outlineVariant),
    ) {
        val padding = Modifier.padding(horizontal = TravelTheme.spacing.md, vertical = TravelTheme.spacing.sm)
        if (wide) {
            Row(
                padding.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DayCell(t, Modifier.weight(Wide.DAY), stacked = true)
                IconCell(t)
                ConditionCell(t, Modifier.weight(Wide.COND))
                TempRangeCell(t, scale, Modifier.weight(Wide.TEMP))
                MetaText(t.rain, Modifier.weight(Wide.RAIN), wet = t.rainWet, prefix = RAIN_GLYPH, center = true)
                MetaText(t.wind, Modifier.weight(Wide.WIND), wet = false, prefix = WIND_GLYPH, center = true)
            }
        } else {
            Column(padding.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xxs)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DayCell(t, Modifier.weight(Compact.DAY), stacked = false)
                    IconCell(t)
                    TempRangeCell(t, scale, Modifier.weight(Compact.TEMP))
                }
                CompactMetaLine(t)
            }
        }
    }
}

private const val RAIN_GLYPH = "💧"
private const val WIND_GLYPH = "💨"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayCell(t: DayTexts, modifier: Modifier, stacked: Boolean) {
    val dayText: @Composable () -> Unit = {
        Text(t.weekday, style = TravelTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = TravelTheme.colors.onSurface)
    }
    val dateText: @Composable () -> Unit = {
        if (t.date.isNotEmpty()) Text(t.date, style = TravelTheme.typography.labelSmall, color = TravelTheme.colors.onSurfaceVariant)
    }
    if (stacked) {
        Column(modifier) {
            dayText()
            dateText()
        }
    } else {
        FlowRow(
            modifier,
            horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            dayText()
            dateText()
        }
    }
}

@Composable
private fun IconCell(t: DayTexts) {
    Box(Modifier.width(WeatherRowDimens.Icon), contentAlignment = Alignment.Center) {
        Text(t.emoji, style = TravelTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ConditionCell(t: DayTexts, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xxs)) {
        Text(
            t.condition.ifEmpty { DASH },
            style = TravelTheme.typography.bodySmall,
            color = TravelTheme.colors.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (t.poor) PoorTag()
    }
}

@Composable
private fun PoorTag() {
    Text(
        stringResource(R.string.weather_poor_marker),
        style = TravelTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = TravelTheme.extendedColors.onWarningContainer,
    )
}

/** "12° ━━━ 21°": low, a bar on the shared scale, high (each side wraps rather than clipping). */
@Composable
private fun TempRangeCell(t: DayTexts, scale: TempScale?, modifier: Modifier) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            t.low?.let { "${it.roundToInt()}°" } ?: DASH,
            style = TravelTheme.typography.bodyMedium,
            color = TravelTheme.colors.onSurfaceVariant,
            textAlign = TextAlign.End,
        )
        RangeBar(rangeFractions(t.low, t.high, scale))
        Text(
            t.high?.let { "${it.roundToInt()}°" } ?: DASH,
            style = TravelTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = TravelTheme.colors.onSurface,
        )
    }
}

@Composable
private fun RowScope.RangeBar(fractions: RangeFractions?) {
    val track = Modifier.weight(1f).widthIn(min = WeatherRowDimens.BarMinWidth).height(WeatherRowDimens.Bar)
    if (fractions == null) {
        Spacer(track)
        return
    }
    val gradient = Brush.horizontalGradient(listOf(TravelTheme.extendedColors.info, TravelTheme.extendedColors.warning))
    Row(track.clip(TravelShape.Pill).background(TravelTheme.colors.surfaceVariant)) {
        if (fractions.start > 0f) Spacer(Modifier.weight(fractions.start))
        Box(Modifier.weight(fractions.width).fillMaxHeight().clip(TravelShape.Pill).background(gradient))
        val rest = 1f - fractions.start - fractions.width
        if (rest > 0f) Spacer(Modifier.weight(rest))
    }
}

@Composable
private fun MetaText(text: String, modifier: Modifier, wet: Boolean, prefix: String, center: Boolean) {
    Text(
        "$prefix $text",
        modifier = modifier,
        style = TravelTheme.typography.labelMedium,
        color = if (wet) TravelTheme.extendedColors.info else TravelTheme.colors.onSurfaceVariant,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactMetaLine(t: DayTexts) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xxs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(t.condition.ifEmpty { DASH }, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurface)
        if (t.poor) PoorTag()
        MetaText(t.rain, Modifier, wet = t.rainWet, prefix = RAIN_GLYPH, center = false)
        MetaText(t.wind, Modifier, wet = false, prefix = WIND_GLYPH, center = false)
    }
}
