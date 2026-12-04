package com.example

import com.example.data.*
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DirectUpiPaymentIntegrationTest {

  private val verifiedUtrsByTxn = mutableMapOf<String, String>()

  private fun configureMockReconciliationBackend() {
    verifiedUtrsByTxn.clear()
    val client = OkHttpClient.Builder()
      .addInterceptor { chain ->
        val req = chain.request()
        val path = req.url.encodedPath
        val buffer = okio.Buffer()
        req.body?.writeTo(buffer)
        val bodyStr = buffer.readUtf8()
        if (path == "/api/v1/payments/direct-upi/reconcile") {
          val json = JSONObject(bodyStr)
          val txnId = json.optString("transaction_id")
          val utr = json.optString("utr_number")
          val amount = json.optInt("credited_amount_inr", 0)
          val existingTxnForUtr = verifiedUtrsByTxn.entries.find { it.value == utr }?.key
          if (existingTxnForUtr != null && existingTxnForUtr != txnId) {
            return@addInterceptor Response.Builder()
              .request(req)
              .protocol(Protocol.HTTP_1_1)
              .code(409)
              .message("Conflict")
              .body("""{"detail":"Duplicate UTR Error: UTR '$utr' is already claimed by transaction '$existingTxnForUtr'."}""".toResponseBody("application/json".toMediaTypeOrNull()))
              .build()
          }
          val txnObj = RoamingRepository.directUpiTransactions.find { it.transactionId == txnId || it.bookingId == txnId }
          val bookingId = txnObj?.bookingId ?: txnId
          val isIdempotentReplay = existingTxnForUtr == txnId || verifiedUtrsByTxn.containsKey(txnId)
          if (isIdempotentReplay) {
            return@addInterceptor Response.Builder()
              .request(req)
              .protocol(Protocol.HTTP_1_1)
              .code(409)
              .message("Conflict")
              .body("""{"detail":"Duplicate or replayed settlement event rejected: Transaction '$txnId' has already been reconciled."}""".toResponseBody("application/json".toMediaTypeOrNull()))
              .build()
          }
          verifiedUtrsByTxn[txnId] = utr
          val respJson = """{
            "status":"VERIFIED",
            "transaction_id":"$txnId",
            "booking_id":"$bookingId",
            "utr_number":"$utr",
            "confirmed_by":"BANK_RECONCILIATION_WEBHOOK",
            "message":"Verified and reconciled.",
            "ledger_entry":{"id":"ldg_$txnId","booking_id":"$bookingId","payment_method":"DIRECT_UPI","amount_inr":$amount,"transaction_type":"CREDIT","reference_id":"$utr","actor_id":"BANK_RECONCILIATION_WEBHOOK"}
          }"""
          Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(respJson.toResponseBody("application/json".toMediaTypeOrNull()))
            .build()
        } else {
          Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(404)
            .message("Not Found")
            .body("""{"detail":"Not found"}""".toResponseBody("application/json".toMediaTypeOrNull()))
            .build()
        }
      }
      .build()
    BackendClient.configureForTesting("https://test.roamingiq.local/", client)
  }

  @Before
  fun setUp() {
    RoamingRepository.currentSessionUser = null
    RoamingRepository.currentSessionRole = "ADMIN"
    RoamingRepository.backendAuthToken = "jwt_admin_test"
    RoamingRepository.currentOperatorId = null
    RoamingRepository.financialLedger.clear()
    RoamingRepository.directUpiTransactions.clear()
    RoamingRepository.upiAccountConfigs.clear()
    RoamingRepository.upiAccountConfigs.addAll(
      listOf(
        UpiAccountConfig("upi_01", "roamingiq@ptyes", "RoamingIQ", "", isActive = true, isDefault = true, bankName = "Paytm Payments / Yes Bank UPI", accountType = "CURRENT")
      )
    )
    configureMockReconciliationBackend()
  }

  @After
  fun tearDown() {
    BackendClient.reset()
  }

  @Test
  fun test01_direct_upi_active_and_client_razorpay_disabled() {
    // 1. Verify client-side RazorPay instant gateway is disabled
    val rzpStatus = RoamingRepository.getRazorPayConfigStatus()
    assertFalse(rzpStatus.isConfigured)
    assertEquals("", rzpStatus.keyId)

    // 2. Verify Direct UPI active account points to RoamingIQ merchant UPI ID
    val upiAccount = RoamingRepository.getActiveUpiAccount()
    assertNotNull(upiAccount)
    assertEquals("roamingiq@ptyes", upiAccount?.upiId)
    assertEquals("RoamingIQ", upiAccount?.payeeName)
    assertTrue(upiAccount?.isActive == true)
  }

  @Test
  fun test02_admin_upi_account_management() {
    val newUpi = UpiAccountConfig(
      id = "upi_test_01",
      upiId = "roamingiq@axisbank",
      payeeName = "RoamingIQ India Pvt Ltd",
      qrCodeUrl = "https://example.com/qr.png",
      isActive = true,
      isDefault = false
    )

    // Add UPI account as ADMIN
    val (addSuccess, _) = RoamingRepository.addUpiAccount(newUpi, "ADMIN")
    assertTrue(addSuccess)
    assertTrue(RoamingRepository.upiAccountConfigs.any { it.upiId == "roamingiq@axisbank" })

    // Set default UPI account
    val (defSuccess, _) = RoamingRepository.setDefaultUpiAccount("upi_test_01", "ADMIN")
    assertTrue(defSuccess)
    assertEquals("roamingiq@axisbank", RoamingRepository.getActiveUpiAccount()?.upiId)
  }

  @Test
  fun test03_direct_upi_customer_payment_initiation() {
    val booking = BookingRecord(
      bookingId = "RIQ-TEST-UPI-101",
      userId = "user_01",
      itemTitle = "Calangute Beach Villa",
      category = "STAY",
      amountPaidInr = 5000,
      status = "REQUESTED",
      guestName = "Akash Wanve",
      paymentMode = "Direct UPI"
    )

    val txn = RoamingRepository.initiateDirectUpiPayment(booking, "upi_01", "UTR_TEST_101")
    assertNotNull(txn)
    assertEquals("AWAITING_VERIFICATION", txn.status)
    assertEquals("AWAITING_UPI_VERIFICATION", booking.status)
    assertEquals(5000, txn.amountInr)
  }

  @Test
  fun test04_admin_payment_verification_and_booking_confirmation() = runBlocking {
    val booking = BookingRecord(
      bookingId = "RIQ-TEST-UPI-102",
      userId = "user_01",
      itemTitle = "Goa Heritage Tour",
      category = "PACKAGE",
      amountPaidInr = 8500,
      status = "REQUESTED",
      guestName = "Akash Wanve",
      paymentMode = "Direct UPI"
    )

    val txn = RoamingRepository.initiateDirectUpiPayment(booking, "upi_01", "UTR_TEST_102")

    // Client-side / Admin UI confirm button must fail closed
    val (clientSuccess, clientMsg) = RoamingRepository.verifyDirectUpiPayment(
      transactionId = txn.transactionId,
      utrNumber = "UTR_BANK_CONFIRMED_102",
      adminNotes = "Attempted UI click",
      actorRole = "ADMIN"
    )
    assertFalse(clientSuccess)
    assertTrue(clientMsg.contains("disabled", ignoreCase = true))
    assertEquals("AWAITING_VERIFICATION", txn.status)

    // Authoritative backend bank reconciliation endpoint settles booking and ledger
    val verRes = RoamingRepository.reconcileDirectUpiWithBackend(
      transactionId = txn.transactionId,
      utrNumber = "UTR_BANK_CONFIRMED_102",
      creditedAmountInr = 8500,
      bankSignature = "sig_valid_102",
      notes = "Matched with HDFC bank statement webhook"
    )

    assertTrue(verRes.isSuccess)
    assertEquals("VERIFIED", txn.status)
    assertEquals("CONFIRMED", booking.status)

    // Verify Financial Ledger record entry synchronized from backend
    val ledger = RoamingRepository.financialLedger.find { it.bookingId == booking.bookingId }
    assertNotNull(ledger)
    assertEquals("DIRECT_UPI", ledger?.paymentMethod)
    assertEquals(8500, ledger?.amountInr)
  }

  @Test
  fun test05_idempotent_payment_verification_prevention_of_duplicates() = runBlocking {
    val booking = BookingRecord(
      bookingId = "RIQ-TEST-UPI-103",
      userId = "user_01",
      itemTitle = "MSRTC Bus Ticket",
      category = "BUS",
      amountPaidInr = 1200,
      status = "REQUESTED",
      guestName = "Priya Sharma",
      paymentMode = "Direct UPI"
    )

    val txn = RoamingRepository.initiateDirectUpiPayment(booking, "upi_01", "UTR_TEST_103")

    // First Authoritative Settlement via backend endpoint
    val firstRes = RoamingRepository.reconcileDirectUpiWithBackend(
      transactionId = txn.transactionId,
      utrNumber = "UTR_103",
      creditedAmountInr = 1200,
      bankSignature = "sig_103"
    )
    assertTrue(firstRes.isSuccess)
    val initialLedgerCount = RoamingRepository.financialLedger.count { it.bookingId == booking.bookingId }

    // Replayed settlement event must be rejected with 409 Conflict and never duplicate ledger entries
    val secondRes = RoamingRepository.reconcileDirectUpiWithBackend(
      transactionId = txn.transactionId,
      utrNumber = "UTR_103",
      creditedAmountInr = 1200,
      bankSignature = "sig_103"
    )
    assertTrue(secondRes.isFailure)
    assertTrue(secondRes.exceptionOrNull()?.message?.contains("already been reconciled", ignoreCase = true) == true)

    // Ensure ledger entry count was not duplicated
    val finalLedgerCount = RoamingRepository.financialLedger.count { it.bookingId == booking.bookingId }
    assertEquals(initialLedgerCount, finalLedgerCount)
  }

  @Test
  fun test06_duplicate_utr_detection() = runBlocking {
    val txn1 = DirectUpiTransaction(
      transactionId = "UPI-TXN-DUP-01",
      bookingId = "RIQ-B1",
      upiAccountId = "upi_01",
      upiIdUsed = "wanve.akash.63-2@okhdfcbank",
      payeeName = "RoamingIQ",
      amountInr = 2000,
      referenceNumber = "RIQ-B1",
      userSubmittedUtr = "DUP_UTR_9999",
      status = "AWAITING_VERIFICATION"
    )
    RoamingRepository.directUpiTransactions.add(txn1)

    // Settle txn1 with UTR "DUP_UTR_9999" via backend
    val firstRes = RoamingRepository.reconcileDirectUpiWithBackend(txn1.transactionId, "DUP_UTR_9999", 2000, "sig_1")
    assertTrue(firstRes.isSuccess)

    // Attempt to settle another transaction with the SAME UTR "DUP_UTR_9999"
    val txn2 = DirectUpiTransaction(
      transactionId = "UPI-TXN-DUP-02",
      bookingId = "RIQ-B2",
      upiAccountId = "upi_01",
      upiIdUsed = "wanve.akash.63-2@okhdfcbank",
      payeeName = "RoamingIQ",
      amountInr = 3000,
      referenceNumber = "RIQ-B2",
      userSubmittedUtr = "DUP_UTR_9999",
      status = "AWAITING_VERIFICATION"
    )
    RoamingRepository.directUpiTransactions.add(txn2)

    val dupRes = RoamingRepository.reconcileDirectUpiWithBackend(txn2.transactionId, "DUP_UTR_9999", 3000, "sig_2")
    assertTrue(dupRes.isFailure)
    assertTrue(dupRes.exceptionOrNull()?.message?.contains("Duplicate UTR Error") == true)
  }

  @Test
  fun test07_unauthorized_role_rejection() {
    val txn = DirectUpiTransaction(
      transactionId = "UPI-TXN-ROLE-01",
      bookingId = "RIQ-B3",
      upiAccountId = "upi_01",
      upiIdUsed = "wanve.akash.63-2@okhdfcbank",
      payeeName = "RoamingIQ",
      amountInr = 1500,
      referenceNumber = "RIQ-B3",
      status = "AWAITING_VERIFICATION"
    )
    RoamingRepository.directUpiTransactions.add(txn)

    // Operator attempting to verify customer payment
    val (opSuccess, opMsg) = RoamingRepository.verifyDirectUpiPayment(txn.transactionId, "UTR123", "Operator approval", "OPERATOR")
    assertFalse(opSuccess)
    assertTrue(opMsg.contains("Unauthorized"))

    // Customer attempting to verify customer payment
    val (custSuccess, custMsg) = RoamingRepository.verifyDirectUpiPayment(txn.transactionId, "UTR123", "Customer self approval", "CUSTOMER")
    assertFalse(custSuccess)
    assertTrue(custMsg.contains("Unauthorized"))
  }
}
