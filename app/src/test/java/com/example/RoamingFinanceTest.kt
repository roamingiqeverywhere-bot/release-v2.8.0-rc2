package com.example

import com.example.data.BookingRecord
import com.example.data.FirestoreService
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoamingFinanceTest {

  @Test
  fun `test 12 percent commission calculation`() {
    val gross = 10000
    val commission = FirestoreService.calculateCommission(gross)
    assertEquals(1200, commission)
  }

  @Test
  fun `test operator payable calculation`() {
    val gross = 10000
    val payable = FirestoreService.calculateOperatorPayable(gross)
    assertEquals(8800, payable)
  }

  @Test
  fun `test settlement summary reconciliation`() {
    val bookings = listOf(
      BookingRecord("b1", "user_1", "Bus Trip", "BUS", 5000, "CONFIRMED", "2026-10-26", "REF-1", "op_1"),
      BookingRecord("b2", "user_2", "Stay Resort", "STAY", 15000, "CONFIRMED", "2026-10-26", "REF-2", "op_2")
    )
    val summary = FirestoreService.generateSettlementReport(bookings)
    assertEquals(2, summary.totalBookings)
    assertEquals(20000, summary.grossCollectionInr)
    assertEquals(2400, summary.totalCommissionInr)
    assertEquals(17600, summary.operatorPayableInr)
    assertEquals("BALANCED", summary.reconciliationStatus)
  }
}
