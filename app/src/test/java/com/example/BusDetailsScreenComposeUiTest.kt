package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.data.*
import com.example.ui.screens.BusDetailsScreen
import com.example.ui.screens.SeaterLayoutView
import com.example.ui.screens.SleeperDeckView
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BusDetailsScreenComposeUiTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun testSleeper44LowerDeckDirectUIRendering() {
    val sleeperTemplate = RoamingRepository.getBusTemplate("TEMPLATE_SLEEPER_44")
    val lowerDeckSeats = sleeperTemplate.seats.filter { it.deck == "LOWER" }
    assertEquals("Lower deck must contain 22 berths", 22, lowerDeckSeats.size)

    // Render & Verify Lower Deck UI (22 Berths: 8 Single, 14 Double)
    composeTestRule.setContent {
      MyApplicationTheme {
        SleeperDeckView(
          deckName = "Lower Deck",
          deckSeats = lowerDeckSeats,
          selectedSeatIds = emptyList(),
          onSeatClick = {}
        )
      }
    }

    var lowerCount = 0
    for (i in 1..8) {
      composeTestRule.onNodeWithTag("seat_L$i").assertExists()
      lowerCount++
    }
    for (i in 1..7) {
      composeTestRule.onNodeWithTag("seat_L${i}A").assertExists()
      composeTestRule.onNodeWithTag("seat_L${i}B").assertExists()
      lowerCount += 2
    }
    assertEquals(22, lowerCount)
  }

  @Test
  fun testSleeper44UpperDeckDirectUIRendering() {
    val sleeperTemplate = RoamingRepository.getBusTemplate("TEMPLATE_SLEEPER_44")
    val upperDeckSeats = sleeperTemplate.seats.filter { it.deck == "UPPER" }
    assertEquals("Upper deck must contain 22 berths", 22, upperDeckSeats.size)

    // Render & Verify Upper Deck UI (22 Berths: 8 Single, 14 Double)
    composeTestRule.setContent {
      MyApplicationTheme {
        SleeperDeckView(
          deckName = "Upper Deck",
          deckSeats = upperDeckSeats,
          selectedSeatIds = emptyList(),
          onSeatClick = {}
        )
      }
    }

    var upperCount = 0
    for (i in 1..8) {
      composeTestRule.onNodeWithTag("seat_U$i").assertExists()
      upperCount++
    }
    for (i in 1..7) {
      composeTestRule.onNodeWithTag("seat_U${i}A").assertExists()
      composeTestRule.onNodeWithTag("seat_U${i}B").assertExists()
      upperCount += 2
    }
    assertEquals(22, upperCount)
  }

  @Test
  fun testSeater45LayoutViewDirectUIRendering() {
    val seaterTemplate = RoamingRepository.getBusTemplate("TEMPLATE_SEATER_45")
    assertEquals("Seater template must contain 45 seats", 45, seaterTemplate.seats.size)

    composeTestRule.setContent {
      MyApplicationTheme {
        SeaterLayoutView(
          seats = seaterTemplate.seats,
          selectedSeatIds = emptyList(),
          onSeatClick = {}
        )
      }
    }

    // Verify All 45 Seats rendered in semantics tree
    var seatCount = 0
    for (i in 1..45) {
      val sid = String.format("S%02d", i)
      composeTestRule.onNodeWithTag("seat_$sid").assertExists()
      seatCount++
    }
    assertEquals("Seater layout must display 45 seats", 45, seatCount)
  }

  @Test
  fun testFullBusDetailsScreenUIRendering() {
    val bus = RoamingRepository.buses.first { !it.busType.contains("Seater", ignoreCase = true) }

    composeTestRule.setContent {
      MyApplicationTheme {
        BusDetailsScreen(
          bus = bus,
          onBack = {},
          onBookingConfirmed = {}
        )
      }
    }

    // Verify Review & Pay Button is rendered
    composeTestRule.onNodeWithTag("confirm_bus_booking_button").assertExists()

    // Verify Legend Labels
    composeTestRule.onNodeWithText("Available").assertExists()
    composeTestRule.onNodeWithText("Selected").assertExists()
  }

  @Test
  fun testSleeper44FullRendering() {
    val sleeperTemplate = RoamingRepository.getBusTemplate("TEMPLATE_SLEEPER_44")
    
    composeTestRule.setContent {
      MyApplicationTheme {
        Column {
            TabRow(selectedTabIndex = 0) { Tab(selected = true, onClick = {}) { Text("Lower") } }
            SleeperDeckView(
              deckName = "Lower Deck",
              deckSeats = sleeperTemplate.seats.filter { it.deck == "LOWER" },
              selectedSeatIds = emptyList(),
              onSeatClick = {}
            )
        }
      }
    }

    // Verify all 22 lower deck berths
    for (i in 1..8) {
      composeTestRule.onNodeWithTag("seat_L$i").assertExists()
    }
    for (i in 1..7) {
      composeTestRule.onNodeWithTag("seat_L${i}A").assertExists()
      composeTestRule.onNodeWithTag("seat_L${i}B").assertExists()
    }
  }
}
