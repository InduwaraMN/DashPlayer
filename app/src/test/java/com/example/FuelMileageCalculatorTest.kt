package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.example.data.FuelLogEntity
import com.example.fuel.FuelMileageState
import com.example.fuel.FuelUnit
import com.example.ui.components.FuelMileageDialog
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FuelMileageCalculatorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun testFuelMileageCalculationMetricAndImperial() {
        val metricState = FuelMileageState(
            fuelUnit = FuelUnit.LITERS,
            isTracking = true,
            startFuelLiters = 30.0,
            addedFuelLiters = 10.0,
            distanceKm = 520.0
        )

        assertEquals(40.0, metricState.totalFuelLiters, 0.001)
        assertEquals(40.0, metricState.totalFuelDisplay, 0.001)
        assertEquals(13.0, metricState.economyValue, 0.001) // 520 / 40 = 13.0 km/L
        assertEquals(7.692, metricState.litersPer100Km, 0.01)

        // Convert to gallons/MPG (10 gal = 37.85411784 L, 300 mi = 482.803 km)
        val imperialState = FuelMileageState(
            fuelUnit = FuelUnit.GALLONS,
            isTankEmptyFinalized = true,
            startFuelLiters = FuelUnit.GALLONS.toLiters(8.0),
            addedFuelLiters = FuelUnit.GALLONS.toLiters(2.0),
            distanceKm = FuelUnit.GALLONS.distanceToKm(300.0)
        )
        assertEquals(10.0, imperialState.totalFuelDisplay, 0.01)
        assertEquals(300.0, imperialState.distanceDisplay, 0.01)
        assertEquals(30.0, imperialState.economyValue, 0.05) // 300 / 10 = 30.0 MPG
    }

    @Test
    fun testFuelMileageDialogButtonsAndCallbacks() {
        var startedAmount: Double? = null
        var addedAmount: Double? = null
        var fuelEmptyCalled = false

        val state = FuelMileageState(
            fuelUnit = FuelUnit.LITERS,
            isTracking = true,
            startFuelLiters = 40.0,
            addedFuelLiters = 10.0,
            distanceKm = 600.0
        )

        composeRule.setContent {
            FuelMileageDialog(
                fuelState = state,
                fuelLogs = listOf(
                    FuelLogEntity(
                        id = 1L,
                        startFuelLiters = 35.0,
                        addedFuelLiters = 5.0,
                        totalFuelLiters = 40.0,
                        distanceKm = 560.0,
                        kmPerLiter = 14.0
                    )
                ),
                speedState = com.example.speedometer.SpeedometerState(hasGpsFix = true),
                onStartFuelAmount = { startedAmount = it },
                onAddFuel = { addedAmount = it },
                onFuelEmpty = { fuelEmptyCalled = true },
                onResetSession = {},
                onChangeFuelUnit = {},
                onSetManualDistance = {},
                onDeleteFuelLog = {},
                onClearAllFuelLogs = {},
                onDismiss = {}
            )
        }

        composeRule.onNodeWithTag("fuel_mileage_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("fuel_economy_readout").assertIsDisplayed()
        composeRule.onNodeWithTag("fuel_gps_status_pill").assertIsDisplayed()
        composeRule.onNodeWithText("GPS LIVE").assertIsDisplayed()
        composeRule.onNodeWithText("GPS DISTANCE ✎").assertIsDisplayed()
        composeRule.onNodeWithText("600.00 km").assertIsDisplayed()
        composeRule.onNodeWithText("12.0").assertIsDisplayed() // 600 / 50 = 12.0 km/L
        composeRule.onNodeWithTag("start_fuel_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("add_fuel_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("fuel_empty_button").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("fuel_amount_input").performScrollTo().performTextReplacement("35.5")
        composeRule.onNodeWithTag("start_fuel_button").performScrollTo().performClick()
        assertEquals(35.5, startedAmount ?: 0.0, 0.001)

        composeRule.onNodeWithTag("fuel_amount_input").performScrollTo().performTextReplacement("12.0")
        composeRule.onNodeWithTag("add_fuel_button").performScrollTo().performClick()
        assertEquals(12.0, addedAmount ?: 0.0, 0.001)

        composeRule.onNodeWithTag("fuel_empty_button").performScrollTo().performClick()
        assertTrue(fuelEmptyCalled)
    }

    @Test
    fun testTappingFuelAmountInputDoesNotCrash() {
        var startedAmount: Double? = null
        val state = FuelMileageState(fuelUnit = FuelUnit.LITERS)
        composeRule.setContent {
            FuelMileageDialog(
                fuelState = state,
                fuelLogs = emptyList(),
                onStartFuelAmount = { startedAmount = it },
                onAddFuel = {},
                onFuelEmpty = {},
                onResetSession = {},
                onChangeFuelUnit = {},
                onSetManualDistance = {},
                onDeleteFuelLog = {},
                onClearAllFuelLogs = {},
                onDismiss = {}
            )
        }

        composeRule.onNodeWithTag("fuel_amount_input")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fuel_amount_input")
            .performTextReplacement("28.5")
        composeRule.onNodeWithTag("start_fuel_button")
            .performScrollTo()
            .performClick()
        assertEquals(28.5, startedAmount ?: 0.0, 0.001)
    }
}
