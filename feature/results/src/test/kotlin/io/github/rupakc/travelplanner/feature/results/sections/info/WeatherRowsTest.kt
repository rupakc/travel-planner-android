package io.github.rupakc.travelplanner.feature.results.sections.info

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.section.WeatherData
import io.github.rupakc.travelplanner.core.model.section.WeatherDay
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Weather forecast rows (#3): every day present as a full-width aligned row, tolerant of missing fields, any width/font scale. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "w411dp-h2400dp")
class WeatherRowsTest {
    @get:Rule val compose = createComposeRule()

    private val week =
        WeatherData(
            days =
                (1..7).map { d ->
                    WeatherDay(
                        date = "2027-05-0$d",
                        city = "Lisbon, Portugal",
                        description = if (d == 3) "Heavy showers with gusty afternoon thunderstorms" else "Sunny",
                        weatherCode = if (d == 3) 95 else 0,
                        tempHighC = 20.0 + d,
                        tempLowC = 12.0 + d,
                        precipitationMm = if (d == 3) 14.2 else 0.0,
                        windKmh = 10.0 + d,
                        isPoor = d == 3,
                    )
                },
            poorWeatherDayCount = 1,
        )

    private fun render(data: WeatherData, fontScale: Float = 1f) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                TravelTheme(themeMode = ThemeMode.LIGHT) {
                    Column(Modifier.verticalScroll(rememberScrollState())) { WeatherBody(data) }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `every day is a row with a full description for TalkBack`() {
        render(week)
        compose.onAllNodesWithTag("weather_day", useUnmergedTree = true).assertCountEquals(7)
        compose.onNodeWithContentDescription("Heavy showers", substring = true).assertExists()
        compose.onNodeWithContentDescription("rain 14.2 mm", substring = true).assertExists()
        compose.onNodeWithContentDescription("wind 13 km/h", substring = true).assertExists()
        compose.onNodeWithContentDescription("Poor weather", substring = true).assertExists()
    }

    @Test
    fun `rows fill the available width`() {
        render(WeatherData(days = week.days.take(2)))
        compose.onAllNodesWithTag("weather_day", useUnmergedTree = true)[0].assertWidthIsEqualTo(411.dp)
    }

    @Test
    @Config(qualifiers = "w900dp-h1200dp")
    fun `wide screens show the aligned column header`() {
        render(week)
        compose.onNodeWithTag("weather_header", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithTag("weather_day", useUnmergedTree = true).assertCountEquals(7)
    }

    @Test
    @Config(qualifiers = "w900dp-h4000dp")
    fun `large font scale folds rows into two lines without dropping days`() {
        render(week, fontScale = 2f)
        compose.onNodeWithTag("weather_header", useUnmergedTree = true).assertDoesNotExist()
        compose.onAllNodesWithTag("weather_day", useUnmergedTree = true).assertCountEquals(7)
    }

    @Test
    fun `days with missing fields still render`() {
        val sparse =
            TravelJson.decodeFromString(
                WeatherData.serializer(),
                """{"days":[{"date":"2027-05-01"},{"description":"Cloudy"},{"date":"not-a-date","temp_high_c":"n/a","wind_kmh":null},{}]}""",
            )
        render(sparse)
        compose.onAllNodesWithTag("weather_day", useUnmergedTree = true).assertCountEquals(4)
        compose.onNodeWithContentDescription("Cloudy", substring = true).assertExists()
    }

    @Test
    fun `rain chance is shown only when the backend sends it`() {
        val data =
            TravelJson.decodeFromString(
                WeatherData.serializer(),
                """{"days":[{"date":"2027-05-01","description":"Showers","precipitation_mm":3,"precipitation_probability":70}]}""",
            )
        assertEquals(70.0, data.days.single().precipitationProbability)
        render(data)
        compose.onNodeWithContentDescription("70% chance of rain", substring = true).assertExists()
    }

    @Test
    fun `temperature scale and range fractions`() {
        assertNull(tempScale(emptyList()))
        assertNull(tempScale(listOf(WeatherDay(date = "x"))))
        val scale = tempScale(listOf(WeatherDay(tempLowC = 10.0, tempHighC = 20.0), WeatherDay(tempLowC = 15.0, tempHighC = 30.0)))
        assertEquals(TempScale(10.0, 30.0), scale)
        val f = rangeFractions(15.0, 25.0, scale)
        assertNotNull(f)
        assertEquals(0.25f, f!!.start, 1e-6f)
        assertEquals(0.5f, f.width, 1e-6f)
        // A single value still draws a small visible marker inside the track.
        val single = rangeFractions(null, 30.0, scale)!!
        assertTrue(single.width > 0f && single.start + single.width <= 1f + 1e-6f)
        // A flat forecast never divides by zero.
        assertEquals(TempScale(18.0, 19.0), tempScale(listOf(WeatherDay(tempLowC = 18.0, tempHighC = 18.0))))
        assertNull(rangeFractions(null, null, scale))
        assertNull(rangeFractions(10.0, 20.0, null))
    }

    @Test
    fun `weekday is localized and null when unparseable`() {
        assertEquals("Sat", weekdayShort("2027-05-01", Locale.US))
        assertNull(weekdayShort("soon", Locale.US))
        assertNull(weekdayShort(null, Locale.US))
    }
}
