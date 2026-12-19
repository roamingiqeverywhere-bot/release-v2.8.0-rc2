package com.example.data

import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import org.json.JSONObject
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

// ==========================================
// AUTHENTICATION DTOs
// ==========================================

data class BackendFirebaseExchangeRequest(
    val id_token: String,
    val full_name: String? = null,
    val phone: String? = null
)

data class BackendLoginRequest(
    val email: String,
    val password: String
)

data class BackendRegisterRequest(
    val email: String,
    val password: String,
    val full_name: String,
    val phone: String = ""
)

data class BackendAuthResponse(
    val status: String = "",
    val user_id: String? = null,
    val operator_id: String? = null,
    val business_name: String? = null,
    val category: String? = null,
    val email: String = "",
    val full_name: String? = null,
    val role: String = "CUSTOMER",
    val token: String = ""
)

data class BackendMeUser(
    val user_id: String = "",
    val email: String = "",
    val full_name: String = "",
    val phone: String? = "",
    val role: String = "CUSTOMER",
    val operator_id: String? = null,
    val is_admin: Boolean = false,
    val account_status: String = "ACTIVE",
    val avatar_url: String? = null
)

data class BackendMeResponse(
    val status: String = "",
    val user: BackendMeUser? = null
)

data class BackendOperatorRegisterRequest(
    val business_name: String,
    val category: String,
    val contact_name: String,
    val contact_email: String,
    val password: String
)

data class BackendPasswordResetRequest(
    val email: String,
    val phone: String
)

data class BackendPasswordResetResponse(
    val status: String = "",
    val smtp_configured: Boolean = false,
    val email_dispatched: Boolean = false,
    val delivery_status: String = "",
    val delivery_notice: String = "",
    val message: String = ""
)

data class BackendPasswordResetConfirmRequest(
    val token: String,
    val new_password: String
)

data class BackendGenericStatusResponse(
    val status: String = "",
    val message: String = "",
    val id: String? = null,
    val new_status: String? = null
)

// ==========================================
// PACKAGES DTOs
// ==========================================

data class BackendPackageDeparture(
    val departure_date: String = "",
    val available_slots: Int = 0,
    val total_capacity: Int = 0,
    val status: String = "OPEN"
)

data class BackendPackageItem(
    val id: String = "",
    val title: String = "",
    val destination: String = "",
    val category: String = "",
    val description: String = "",
    val highlights: List<String> = emptyList(),
    val itinerary: List<Map<String, Any?>> = emptyList(),
    val cover_image_url: String = "",
    val gallery: List<String> = emptyList(),
    val price_inr: Int = 0,
    val discounted_price_inr: Int = 0,
    val duration_days: Int = 1,
    val duration_nights: Int = 0,
    val inclusions: List<String> = emptyList(),
    val exclusions: List<String> = emptyList(),
    val terms: List<String> = emptyList(),
    val cancellation_policy: String = "",
    val min_group_size: Int = 1,
    val max_group_size: Int = 20,
    val booked_count: Int = 0,
    val is_featured: Boolean = false,
    val is_trending: Boolean = false,
    val is_recommended: Boolean = false,
    val status: String = "PUBLISHED",
    val booking_deadline_days: Int = 3,
    val departures: List<BackendPackageDeparture> = emptyList()
)

data class BackendPackagesListResponse(
    val packages: List<BackendPackageItem> = emptyList(),
    val total: Int = 0
)

// ==========================================
// BOOKINGS & INVOICE DTOs
// ==========================================

data class CreateBookingRequest(
    val item_id: String,
    val item_title: String,
    val category: String,
    val amount_paid_inr: Int,
    val operator_id: String,
    val date: String,
    val guest_name: String,
    val sub_item_id: String? = "",
    val payment_mode: String? = "UNPAID",
    val passenger_count: Int? = 1,
    val passenger_phone: String? = "",
    val notes: String? = ""
)

data class BookingResponse(
    val status: String,
    val booking_id: String,
    val reference_number: String,
    val booking_status: String,
    val message: String
)

data class BackendBookingRecord(
    val id: String = "",
    val user_id: String = "",
    val operator_id: String = "",
    val item_id: String = "",
    val item_title: String = "",
    val category: String = "",
    val amount_paid_inr: Int = 0,
    val status: String = "",
    val date: String = "",
    val reference_number: String = "",
    val guest_name: String = "",
    val sub_item_id: String? = "",
    val payment_mode: String? = "UNPAID",
    val passenger_count: Int? = 1,
    val passenger_phone: String? = "",
    val notes: String? = "",
    val created_at: Double = 0.0
)

data class UpdateBookingStatusRequest(
    val status: String,
    val reason: String? = ""
)

data class UpdateBookingStatusResponse(
    val status: String = "",
    val booking_id: String = "",
    val previous_status: String = "",
    val new_status: String = "",
    val message: String = ""
)

data class BackendInvoiceRecord(
    val id: String = "",
    val invoice_number: String = "",
    val booking_id: String = "",
    val user_id: String = "",
    val customer_name: String = "",
    val item_title: String = "",
    val category: String = "",
    val base_amount_inr: Int = 0,
    val tax_amount_inr: Int = 0,
    val fee_amount_inr: Int = 0,
    val total_amount_inr: Int = 0,
    val payment_status: String = "PAID",
    val issued_at: Double = 0.0
)

data class BackendInvoiceResponse(
    val status: String = "",
    val invoice: BackendInvoiceRecord? = null
)

// ==========================================
// DIRECT UPI PAYMENTS DTOs
// ==========================================

data class BackendDirectUpiInitiateRequest(
    val booking_id: String,
    val amount_inr: Int? = null,
    val item_title: String? = null,
    val category: String? = null,
    val reference_number: String? = null,
    val plan_id: String? = null
)

data class BackendDirectUpiInitiateResponse(
    val status: String = "",
    val transaction_id: String = "",
    val booking_id: String = "",
    val upi_id: String = "",
    val payee_name: String = "",
    val amount_inr: Int = 0,
    val reference_number: String = "",
    val message: String = ""
)

data class BackendDirectUpiTransactionDto(
    val id: String = "",
    val booking_id: String = "",
    val user_id: String = "",
    val customer_name: String = "",
    val upi_id: String = "",
    val payee_name: String = "",
    val amount_inr: Int = 0,
    val reference_number: String = "",
    val utr_number: String? = "",
    val status: String = "AWAITING_UPI_VERIFICATION",
    val initiated_by: String = "",
    val verified_by: String? = null,
    val bank_reference: String? = null,
    val admin_notes: String? = null,
    val created_at: Double = 0.0,
    val verified_at: Double? = null
)

data class BackendDirectUpiListResponse(
    val status: String = "",
    val reconciliation_configured: Boolean = false,
    val transactions: List<BackendDirectUpiTransactionDto> = emptyList()
)

data class BackendDirectUpiUtrSubmitRequest(
    val utr_number: String,
    val notes: String = ""
)

data class BackendDirectUpiUtrSubmitResponse(
    val status: String = "",
    val transaction_id: String = "",
    val booking_id: String = "",
    val utr_number: String = "",
    val booking_status: String = "",
    val message: String = ""
)

data class BackendDirectUpiStatusResponse(
    val status: String = "",
    val transaction_id: String = "",
    val booking_id: String = "",
    val transaction_status: String = "",
    val booking_status: String = "",
    val utr_number: String = "",
    val reference_number: String = "",
    val amount_inr: Int = 0,
    val verified_by: String = "",
    val verified_at: Double? = null,
    val invoice_number: String? = null,
    val reconciliation_configured: Boolean = false
)

data class BackendDirectUpiReconcileRequest(
    val transaction_id: String,
    val utr_number: String,
    val credited_amount_inr: Int,
    val merchant_upi_id: String = "roamingiq@ptyes",
    val bank_source: String = "BANK_RECONCILIATION_WEBHOOK",
    val notes: String = ""
)

data class BackendFinancialLedgerEntryDto(
    val id: String = "",
    val booking_id: String = "",
    val transaction_id: String = "",
    val payment_method: String = "DIRECT_UPI",
    val amount_inr: Int = 0,
    val transaction_type: String = "CREDIT",
    val reference_id: String = "",
    val initiated_by: String = "",
    val confirmed_by: String = "",
    val created_at: Double = 0.0
)

// PayPur Primary Payment Gateway DTOs
data class BackendPayPurInitiateRequest(
    val booking_id: String,
    val amount_inr: Double? = null,
    val item_title: String? = null,
    val category: String? = null,
    val plan_id: String? = null,
    val firstname: String? = null,
    val email: String? = null,
    val phone: String? = null
)

data class BackendPayPurInitiateResponse(
    val status: String = "",
    val order_id: String = "",
    val booking_id: String = "",
    val pay_url: String = "",
    val amount: String = "",
    val amount_inr: Int = 0,
    val gateway: String = "PAYPUR",
    val detail: String? = null
)

data class BackendPayPurStatusResponse(
    val status: String = "",
    val verification_status: String = "",
    val order_id: String = "",
    val txn_id: String? = null,
    val booking_id: String = "",
    val amount_inr: Double = 0.0
)

data class BackendPayPurAdminConfigResponse(
    val primary_gateway: String = "PAYPUR",
    val paypur_enabled: Boolean = false,
    val payu_enabled: Boolean = false,
    val api_key_configured: Boolean = false,
    val signing_secret_configured: Boolean = false,
    val masked_api_key: String = "",
    val base_url: String = "",
    val fallback_direct_upi_enabled: Boolean = false,
    val legacy_razorpay_read_only: Boolean = true
)

data class BackendPayPurTransactionDto(
    val id: String = "",
    val order_id: String = "",
    val txn_id: String? = null,
    val booking_id: String = "",
    val user_id: String = "",
    val amount_inr: Double = 0.0,
    val currency: String = "INR",
    val product_info: String = "",
    val status: String = "",
    val verification_status: String = "",
    val created_at: Double = 0.0,
    val updated_at: Double = 0.0
)

data class BackendPayPurAdminTransactionsResponse(
    val transactions: List<BackendPayPurTransactionDto> = emptyList(),
    val count: Int = 0
)

data class BackendPayPurAdminReconcileResponse(
    val status: String = "",
    val order_id: String = "",
    val txn_id: String? = null,
    val booking_id: String? = null,
    val booking_status: String? = null,
    val duplicate_prevented: Boolean = false,
    val reason: String? = null
)

data class BackendMembershipEntitlementDto(
    val id: String = "",
    val user_id: String = "",
    val plan_id: String = "",
    val booking_id: String = "",
    val status: String = "ACTIVE",
    val granted_by: String = "",
    val granted_at: Double = 0.0
)

// ==========================================
// PAYU HOSTED CHECKOUT & GATEWAY GOVERNANCE DTOs
// ==========================================

data class BackendPayUCreateOrderRequest(
    val booking_id: String,
    val amount_inr: Int? = null,
    val item_title: String? = null,
    val category: String? = null,
    val plan_id: String? = null,
    val firstname: String = "",
    val email: String = "",
    val phone: String = ""
)

data class BackendPayUCreateOrderResponse(
    val status: String = "",
    val txnid: String = "",
    val booking_id: String = "",
    val amount_inr: Int = 0,
    val original_amount_inr: Int = 0,
    val discount_amount_inr: Int = 0,
    val action_url: String = "",
    val key: String = "",
    val productinfo: String = "",
    val firstname: String = "",
    val email: String = "",
    val phone: String = "",
    val surl: String = "",
    val furl: String = "",
    val hash: String = "",
    val udf1: String = "",
    val udf2: String = "",
    val udf3: String = "",
    val udf4: String = "",
    val udf5: String = "",
    val message: String = ""
)

data class BackendPayUVerifyRequest(
    val txnid: String
)

data class BackendPayUVerifyResponse(
    val status: String = "",
    val txnid: String = "",
    val booking_id: String = "",
    val booking_status: String = "",
    val amount_inr: Int = 0,
    val bank_ref_num: String = "",
    val payment_mode: String = "",
    val message: String = ""
)

data class BackendGatewayConfigResponse(
    val primary_gateway: String = "PAYU",
    val payu_enabled: Boolean = true,
    val payu_env: String = "test",
    val direct_upi_fallback_enabled: Boolean = true,
    val merchant_key_configured: Boolean = false,
    val merchant_salt_configured: Boolean = false,
    val active_receiving_upi: String = "roamingiq@dbs",
    val updated_at: Double = 0.0
)

data class BackendGatewayConfigUpdateRequest(
    val primary_gateway: String,
    val payu_enabled: Boolean,
    val payu_env: String,
    val direct_upi_fallback_enabled: Boolean
)

data class BackendPayUTransactionDto(
    val id: String = "",
    val txnid: String = "",
    val booking_id: String = "",
    val user_id: String = "",
    val amount_inr: Double = 0.0,
    val original_amount_inr: Double = 0.0,
    val discount_amount_inr: Double = 0.0,
    val currency: String = "INR",
    val product_info: String = "",
    val firstname: String = "",
    val email: String = "",
    val phone: String = "",
    val gateway_reference_id: String? = "",
    val bank_ref_num: String? = "",
    val payment_mode: String? = "",
    val status: String = "INITIATED",
    val verification_status: String = "PENDING_VERIFICATION",
    val environment: String = "TEST",
    val created_at: Double = 0.0,
    val verified_at: Double? = null
)

data class BackendPayUTransactionsListResponse(
    val count: Int = 0,
    val transactions: List<BackendPayUTransactionDto> = emptyList()
)

data class BackendPayUReconcileResponse(
    val status: String = "",
    val txnid: String = "",
    val booking_status: String = "",
    val ledger_credited: Boolean = false,
    val message: String = ""
)

data class BackendDirectUpiReconcileResponse(
    val status: String = "",
    val transaction_id: String = "",
    val booking_id: String = "",
    val utr_number: String = "",
    val booking_status: String = "",
    val initiated_by: String = "",
    val confirmed_by: String = "",
    val message: String = "",
    val booking: BackendBookingRecord? = null,
    val invoice: BackendInvoiceRecord? = null,
    val ledger_entry: BackendFinancialLedgerEntryDto? = null,
    val membership_entitlement: BackendMembershipEntitlementDto? = null
)

data class BackendFinancialLedgerListResponse(
    val status: String = "",
    val reconciliation_configured: Boolean = false,
    val entries: List<BackendFinancialLedgerEntryDto> = emptyList()
)

// Razorpay Authoritative Checkout DTOs (Client NEVER sends or trusts final payment amount)
data class BackendRazorpayCredentialsStatusResponse(
    val gateway: String = "Razorpay",
    val merchant_configured: Boolean = false,
    val key_id_present: Boolean = false,
    val key_secret_present: Boolean = false,
    val supported_methods: List<String> = emptyList(),
    val mode: String = "TEST_SIMULATION",
    val notice: String = ""
)

data class BackendRazorpayCreateOrderRequest(
    val booking_id: String,
    val currency: String = "INR"
)

data class BackendRazorpayCreateOrderResponse(
    val status: String = "",
    val mode: String = "",
    val order_id: String = "",
    val amount_inr: Int = 0,
    val amount_paise: Int = 0,
    val currency: String = "INR",
    val key_id: String = "",
    val booking_id: String = "",
    val notice: String? = null
)

data class BackendRazorpayVerifyRequest(
    val booking_id: String,
    val razorpay_order_id: String,
    val razorpay_payment_id: String,
    val razorpay_signature: String
)

data class BackendRazorpayVerifyResponse(
    val status: String = "",
    val booking_id: String = "",
    val order_id: String = "",
    val payment_id: String = "",
    val booking_status: String = "",
    val mode: String = "",
    val category: String = "",
    val duplicate_prevented: Boolean = false
)

// Google Pay–Only Direct UPI DTOs (/api/payments/upi/* & /api/admin/payments/*)
data class BackendGooglePayUpiInitiateRequest(
    val booking_id: String,
    val amount_inr: Int? = null,
    val item_title: String? = null,
    val category: String? = null,
    val plan_id: String? = null,
    val force_new_attempt: Boolean = false
)

data class BackendGooglePayUpiInitiateResponse(
    val status: String = "INITIATED",
    val verification_status: String = "INITIATED",
    val booking_status: String = "PAYMENT_PENDING",
    val payment_id: String = "",
    val transaction_id: String = "",
    val booking_id: String = "",
    val transaction_ref: String = "",
    val reference_number: String = "",
    val merchant_vpa: String = "roamingiq@ptyes",
    val payee_name: String = "RoamingIQ",
    val amount_inr: Int = 0,
    val currency: String = "INR",
    val payment_app: String = "GOOGLE_PAY",
    val payment_app_package: String = "com.google.android.apps.nbu.paisa.user",
    val upi_intent_uri: String = "",
    val initiated_at: Double = 0.0,
    val expires_at: Double? = null,
    val verification_automated: Boolean = false,
    val message: String = ""
)

data class BackendGooglePayUpiResponseRequest(
    val payment_id: String,
    val transaction_ref: String,
    val status: String,
    val upi_txn_id: String = "",
    val approval_ref_no: String = "",
    val response_code: String = "",
    val amount: String? = null,
    val raw_response: String = "",
    val failure_reason: String = ""
)

data class BackendGooglePayPaymentDto(
    val payment_id: String = "",
    val transaction_id: String = "",
    val booking_id: String = "",
    val user_id: String = "",
    val customer_name: String = "",
    val transaction_ref: String = "",
    val reference_number: String = "",
    val merchant_vpa: String = "roamingiq@ptyes",
    val upi_id: String = "roamingiq@ptyes",
    val payee_name: String = "RoamingIQ",
    val amount_inr: Int = 0,
    val currency: String = "INR",
    val payment_app: String = "GOOGLE_PAY",
    val payment_app_package: String = "com.google.android.apps.nbu.paisa.user",
    val upi_txn_id: String = "",
    val utr_number: String = "",
    val gpay_response_status: String = "",
    val gpay_approval_ref_no: String = "",
    val status: String = "",
    val verification_status: String = "PENDING_VERIFICATION",
    val booking_status: String? = null,
    val item_title: String? = null,
    val category: String? = null,
    val failure_reason: String = "",
    val reconciliation_evidence: String = "",
    val verified_by: String = "",
    val admin_notes: String = "",
    val initiated_at: Double? = null,
    val response_received_at: Double? = null,
    val verified_at: Double? = null,
    val expires_at: Double? = null,
    val created_at: Double? = null,
    val updated_at: Double? = null,
    val invoice_number: String? = null,
    val verification_automated: Boolean = false,
    val duplicate_prevented: Boolean = false,
    val message: String = ""
)

data class BackendBookingPaymentStatusResponse(
    val booking_id: String = "",
    val booking_status: String = "",
    val payment_mode: String = "",
    val amount_inr: Int = 0,
    val verification_status: String = "INITIATED",
    val payment_id: String? = null,
    val transaction_ref: String? = null,
    val merchant_vpa: String = "roamingiq@ptyes",
    val payee_name: String = "RoamingIQ",
    val latest_payment: BackendGooglePayPaymentDto? = null,
    val invoice_number: String? = null,
    val verification_automated: Boolean = false
)

data class BackendLegacyRazorpayOrderDto(
    val order_id: String = "",
    val booking_id: String = "",
    val user_id: String = "",
    val gateway: String = "RAZORPAY",
    val amount_inr: Int = 0,
    val currency: String = "INR",
    val status: String = "",
    val payment_id: String? = null,
    val mode: String = "",
    val created_at: Double = 0.0,
    val verified_at: Double? = null
)

data class BackendAdminGooglePayListResponse(
    val status: String = "",
    val merchant_vpa: String = "roamingiq@ptyes",
    val payee_name: String = "RoamingIQ",
    val payment_app_package: String = "com.google.android.apps.nbu.paisa.user",
    val reconciliation_configured: Boolean = false,
    val transactions: List<BackendGooglePayPaymentDto> = emptyList(),
    val legacy_razorpay_orders: List<BackendLegacyRazorpayOrderDto> = emptyList()
)

data class BackendAdminGooglePayReconcileRequest(
    val action: String = "APPROVE",
    val verification_evidence: String,
    val utr_number: String? = null,
    val credited_amount_inr: Int? = null,
    val merchant_vpa: String? = "roamingiq@ptyes",
    val notes: String = ""
)

data class BackendAdminGooglePayReconcileResponse(
    val payment_id: String = "",
    val transaction_id: String = "",
    val booking_id: String = "",
    val transaction_ref: String = "",
    val verification_status: String = "",
    val booking_status: String? = null,
    val upi_txn_id: String = "",
    val utr_number: String = "",
    val reconciliation_evidence: String = "",
    val verified_by: String = "",
    val message: String = "",
    val booking: BackendBookingRecord? = null,
    val invoice: BackendInvoiceRecord? = null,
    val ledger_entry: BackendFinancialLedgerEntryDto? = null,
    val membership_entitlement: BackendMembershipEntitlementDto? = null
)

data class BackendPaymentAuditLogDto(
    val id: String = "",
    val payment_id: String = "",
    val booking_id: String = "",
    val actor_id: String = "",
    val actor_role: String = "",
    val event_type: String = "",
    val previous_status: String = "",
    val new_status: String = "",
    val details_json: String = "",
    val created_at: Double = 0.0
)

data class BackendAdminPaymentAuditHistoryResponse(
    val payment_id: String = "",
    val audit_logs: List<BackendPaymentAuditLogDto> = emptyList()
)

// ==========================================
// MEDIA REGISTRY DTOs
// ==========================================

data class BackendMediaAssetDto(
    val id: String = "",
    val public_id: String = "",
    val url: String = "",
    val secure_url: String = "",
    val resource_type: String = "image",
    val category: String = "",
    val folder: String = "",
    val entity_id: String = "",
    val target_entity_id: String = "",
    val uploader_id: String = "",
    val uploader_role: String = "ADMIN",
    val approval_status: String = "APPROVED",
    val storage_provider: String = "CLOUDINARY"
)

data class BackendMediaListResponse(
    val assets: List<BackendMediaAssetDto> = emptyList(),
    val total: Int = 0
)

data class BackendMediaUploadResponse(
    val status: String = "",
    val url: String = "",
    val secure_url: String = "",
    val public_id: String = "",
    val id: String = "",
    val asset_id: String = "",
    val folder: String = "",
    val approval_status: String = "APPROVED"
)

data class BackendMediaSignatureRequest(
    val folder: String = "destinations",
    val resource_type: String = "image",
    val listing_id: String? = null,
    val target_entity_type: String? = null
)

data class BackendMediaSignatureResponse(
    val cloud_name: String = "",
    val api_key: String = "",
    val timestamp: Long = 0L,
    val folder: String = "",
    val signature: String = "",
    val approval_status: String = "APPROVED",
    val upload_url: String = ""
)

data class BackendMediaRecordRequest(
    val public_id: String,
    val secure_url: String,
    val folder: String = "destinations",
    val resource_type: String = "image",
    val filename: String = "upload.jpg",
    val mime_type: String = "image/jpeg",
    val size_bytes: Int = 0,
    val listing_id: String? = null,
    val target_entity_type: String? = null
)

data class BackendMediaRecordResponse(
    val status: String = "",
    val asset_id: String = "",
    val public_id: String = "",
    val secure_url: String = "",
    val uploader_id: String = "",
    val approval_status: String = "APPROVED"
)

data class BackendMediaApprovalRequest(
    val status: String,
    val reason: String = ""
)

// ==========================================
// FRESH START BLUEPRINT DTOs (UPI ADMIN VERIFY, CREDIT LEDGER, RAG KNOWLEDGE, TRIP EXPENSES)
// ==========================================
data class BackendAdminDirectUpiVerifyRequest(
    val action: String = "APPROVE",
    val utr_number: String? = null,
    val credited_amount_inr: Int? = null,
    val notes: String = ""
)

data class BackendCreditWalletEntryDto(
    val user_id: String = "",
    val email: String? = "",
    val full_name: String? = "",
    val total_credits_granted: Int = 0,
    val used_credits: Int = 0,
    val available_credits: Int = 0,
    val updated_at: Double = 0.0
)

data class BackendMembershipAuditLogEntryDto(
    val id: String = "",
    val actor_id: String = "",
    val action: String = "",
    val details: String = "",
    val timestamp: Double = 0.0
)

data class BackendAdminCreditsLedgerResponse(
    val status: String = "",
    val wallets: List<BackendCreditWalletEntryDto> = emptyList(),
    val audit_logs: List<BackendMembershipAuditLogEntryDto> = emptyList()
)

data class BackendKnowledgeDocumentDto(
    val id: String = "",
    val title: String = "",
    val content: String = "",
    val source_url: String? = null,
    val source_type: String = "admin_guide",
    val region: String? = "",
    val tags: List<String> = emptyList(),
    val review_status: String = "VERIFIED",
    val category: String = "GENERAL",
    val file_format: String = "txt",
    val filename: String = "",
    val version: Int = 1,
    val processing_status: String = "PROCESSED",
    val is_enabled: Boolean = true,
    val chunk_size: Int = 600,
    val chunk_count: Int = 0
)

data class BackendKnowledgeUploadRequest(
    val title: String,
    val filename: String = "guide.txt",
    val content: String? = null,
    val file_base64: String? = null,
    val category: String = "GENERAL",
    val region: String = "",
    val tags: List<String> = emptyList(),
    val chunk_size: Int = 600,
    val replace_existing: Boolean = false
)

data class BackendKnowledgeToggleRequest(
    val is_enabled: Boolean
)

data class BackendKnowledgeReprocessRequest(
    val chunk_size: Int? = null,
    val content: String? = null
)

data class BackendKnowledgeListResponse(
    val status: String = "",
    val count: Int = 0,
    val documents: List<BackendKnowledgeDocumentDto> = emptyList()
)

data class BackendKnowledgeUpsertRequest(
    val id: String? = null,
    val title: String,
    val content: String,
    val source_url: String? = null,
    val source_type: String = "admin_guide",
    val region: String? = "",
    val tags: List<String> = emptyList()
)

data class BackendKnowledgeUpsertResponse(
    val ok: Boolean = false,
    val status: String = "",
    val id: String = ""
)

data class BackendKnowledgeReindexResponse(
    val status: String = "",
    val documents_reindexed: Int = 0,
    val chunks_created: Int = 0
)

data class BackendRagCitationDto(
    val id: String = "",
    val title: String = "",
    val region: String = "",
    val source_type: String = "",
    val review_status: String = "VERIFIED"
)

data class BackendRagPreviewResponse(
    val status: String = "",
    val query: String = "",
    val destination: String = "",
    val grounded: Boolean = false,
    val citations: List<BackendRagCitationDto> = emptyList()
)

data class BackendExpenseSplitInput(
    val participant_name: String,
    val participant_user_id: String = "",
    val share_amount_inr: Double? = null,
    val is_settled: Boolean = false
)

data class BackendExpenseSplitDto(
    val id: String = "",
    val expense_id: String = "",
    val participant_name: String = "",
    val participant_user_id: String = "",
    val share_amount_inr: Double = 0.0,
    val is_settled: Boolean = false,
    val settled_at: Double? = null
)

data class BackendTripExpenseDto(
    val id: String = "",
    val trip_id: String = "general",
    val user_id: String = "",
    val title: String = "",
    val category: String = "Other",
    val amount_inr: Double = 0.0,
    val currency: String = "INR",
    val paid_by: String = "",
    val split_type: String = "EQUAL",
    val expense_date: String = "",
    val notes: String = "",
    val splits: List<BackendExpenseSplitDto> = emptyList()
)

data class BackendExpenseSummaryDto(
    val total_spend_inr: Double = 0.0,
    val expense_count: Int = 0,
    val settled_amount_inr: Double = 0.0,
    val pending_amount_inr: Double = 0.0,
    val by_category: Map<String, Double> = emptyMap()
)

data class BackendTripExpensesListResponse(
    val status: String = "",
    val expenses: List<BackendTripExpenseDto> = emptyList(),
    val summary: BackendExpenseSummaryDto = BackendExpenseSummaryDto()
)

data class BackendTripExpenseCreateRequest(
    val trip_id: String = "general",
    val title: String,
    val category: String = "Other",
    val amount_inr: Double,
    val currency: String = "INR",
    val paid_by: String,
    val split_type: String = "EQUAL",
    val expense_date: String = "",
    val notes: String = "",
    val participants: List<BackendExpenseSplitInput> = emptyList()
)

data class BackendTripExpenseSingleResponse(
    val status: String = "",
    val expense: BackendTripExpenseDto? = null
)

data class BackendSettleSplitRequest(
    val is_settled: Boolean = true
)

// ==========================================
// ACTIVITIES & PACKAGES ADMIN DTOs
// ==========================================

data class BackendActivityDto(
    val id: String = "",
    val title: String = "",
    val category: String = "",
    val location: String = "",
    val destination: String = "",
    val duration: String = "",
    val price_inr: Int = 0,
    val discounted_price_inr: Int? = null,
    val rating: Double? = 4.6,
    val difficulty: String? = "Moderate",
    val image_url: String = "",
    val gallery: List<String> = emptyList(),
    val description: String = "",
    val highlights: List<String> = emptyList(),
    val inclusions: List<String> = emptyList(),
    val is_group_booking: Boolean = false,
    val is_standalone: Boolean = true,
    val linked_package_id: String? = null,
    val availability_type: String = "Daily",
    val available_slots: Int = 20,
    val schedules: List<String> = emptyList(),
    val status: String = "PUBLISHED"
)

data class BackendActivitiesListResponse(
    val activities: List<BackendActivityDto> = emptyList(),
    val total: Int = 0
)

data class BackendActivityCreateRequest(
    val title: String,
    val category: String,
    val location: String,
    val destination: String,
    val duration: String,
    val price_inr: Int,
    val discounted_price_inr: Int? = null,
    val rating: Double? = 4.6,
    val difficulty: String? = "Moderate",
    val image_url: String = "",
    val gallery: List<String> = emptyList(),
    val description: String = "",
    val highlights: List<String> = emptyList(),
    val inclusions: List<String> = emptyList(),
    val is_group_booking: Boolean = false,
    val is_standalone: Boolean = true,
    val linked_package_id: String? = null,
    val availability_type: String = "Daily",
    val available_slots: Int = 20,
    val schedules: List<String> = emptyList(),
    val status: String = "PUBLISHED"
)

data class BackendActivityCreateResponse(
    val status: String = "",
    val activity_id: String = "",
    val message: String = ""
)

data class BackendPackageCreateRequest(
    val title: String,
    val destination: String,
    val category: String,
    val description: String = "",
    val highlights: List<String> = emptyList(),
    val cover_image_url: String = "",
    val gallery: List<String> = emptyList(),
    val price_inr: Int,
    val discounted_price_inr: Int? = null,
    val duration_days: Int = 3,
    val duration_nights: Int = 2,
    val inclusions: List<String> = emptyList(),
    val exclusions: List<String> = emptyList(),
    val terms: List<String> = emptyList(),
    val cancellation_policy: String = "Full refund 7 days prior to departure",
    val itinerary: List<Map<String, Any>> = emptyList(),
    val min_group_size: Int = 1,
    val max_group_size: Int = 20,
    val is_featured: Boolean = false,
    val is_trending: Boolean = false,
    val is_recommended: Boolean = false,
    val status: String = "PUBLISHED",
    val booking_deadline_days: Int = 3,
    val departure_dates: List<String> = emptyList()
)

data class BackendPackageMutationResponse(
    val status: String = "",
    val package_id: String? = null,
    val new_package_id: String? = null,
    val title: String? = null,
    val message: String = ""
)

// ==========================================
// MEMBERSHIPS & CUSTOM TRIPS DTOs
// ==========================================

data class BackendMembershipPlanDto(
    val plan_id: String = "",
    val title: String = "",
    val price_inr: Int = 0,
    val duration_days: Int = 30,
    val credits: Int = 0,
    val description: String = ""
)

data class BackendMembershipPlansResponse(
    val status: String = "",
    val plans: List<BackendMembershipPlanDto> = emptyList()
)

data class BackendMembershipOrderDto(
    val booking_id: String = "",
    val plan_id: String = "",
    val item_title: String = "",
    val amount_paid_inr: Int = 0,
    val booking_status: String = "",
    val transaction_id: String? = null,
    val transaction_status: String? = null,
    val created_at: Double = 0.0
)

data class BackendMyMembershipsResponse(
    val status: String = "",
    val user_id: String = "",
    val active_entitlements: List<BackendMembershipEntitlementDto> = emptyList(),
    val membership_orders: List<BackendMembershipOrderDto> = emptyList()
)

data class BackendTripRequestCreate(
    val owner_id: String? = null,
    val origin: String = "Pune",
    val destination: String = "Goa",
    val start_date: String? = null,
    val duration_days: Int = 3,
    val travellers: Int = 1,
    val budget_inr: Double? = null,
    val preferences: List<String> = emptyList(),
    val notes: String? = null
)

data class BackendTripRequestResponse(
    val id: String = "",
    val owner_id: String = "",
    val support_thread_id: String = "",
    val status: String = "",
    val message: String = ""
)

data class BackendTripRequestItemDto(
    val id: String = "",
    val created_at: Double = 0.0,
    val owner_id: String = "",
    val origin: String = "Pune",
    val destination: String = "Goa",
    val start_date: String? = null,
    val duration_days: Int = 3,
    val travellers: Int = 1,
    val budget_inr: Double? = 6000.0,
    val preferences: List<String> = emptyList(),
    val notes: String? = "",
    val status: String = "received",
    val proposal: Map<String, @JvmSuppressWildcards Any?>? = null,
    val admin_notes: String? = "",
    val assigned_consultant: String? = ""
)

data class BackendTripRequestsListResponse(
    val status: String = "",
    val requests: List<BackendTripRequestItemDto> = emptyList(),
    val total: Int = 0
)

data class BackendTripProposalRequest(
    val title: String,
    val total_price_inr: Int,
    val duration_days: Int = 3,
    val accommodation_summary: String = "",
    val transport_summary: String = "",
    val activities_summary: String = "",
    val inclusions: List<String> = emptyList(),
    val exclusions: List<String> = emptyList(),
    val assigned_consultant: String = "RoamingIQ Travel Specialist",
    val admin_notes: String = "",
    val status: String = "PROPOSAL_SENT"
)

data class BackendTripProposalResponse(
    val status: String = "",
    val request_id: String = "",
    val request_status: String = "",
    val proposal: Map<String, @JvmSuppressWildcards Any?>? = null,
    val message: String = ""
)

data class BackendTripRequestStatusUpdateRequest(
    val status: String,
    val admin_notes: String = ""
)

data class BackendUpdateProfileRequest(
    val full_name: String? = null,
    val phone: String? = null,
    val bio: String? = null,
    val avatar_url: String? = null
)

data class BackendUpdateProfileResponse(
    val status: String = "",
    val user: Map<String, Any?> = emptyMap()
)

data class BackendProfilePhotoResponse(
    val status: String = "",
    val avatar_url: String = ""
)

data class BackendTripPlanRequest(
    val origin: String = "Pune",
    val destination: String,
    val duration_days: Int = 3,
    val travellers: Int = 2,
    val budget_inr: Double = 15000.0,
    val travel_style: String = "Balanced",
    val interests: List<String> = emptyList()
)

data class BackendTripPlanResponse(
    val destination: String = "",
    val duration_days: Int = 3,
    val estimated_total_cost_inr: Double = 0.0,
    val within_budget: Boolean = true,
    val summary: String = "",
    val days: List<Map<String, Any?>> = emptyList(),
    val gemini_configured: Boolean = false,
    val ai_mode: String = "OFFLINE_DETERMINISTIC_FALLBACK"
)

data class BackendResearchChatRequest(
    val message: String,
    val destination: String? = null,
    val budget_inr: Double? = null,
    val duration_days: Int? = null
)

data class BackendResearchChatResponse(
    val answer: String = "",
    val reply: String = "",
    val mode: String = "",
    val gemini_configured: Boolean = false,
    val citations: List<Map<String, Any?>> = emptyList(),
    val warnings: List<String> = emptyList(),
    val cached: Boolean = false
)

data class BackendSavedItineraryDto(
    val id: String = "",
    val user_id: String = "",
    val title: String = "",
    val destination: String = "",
    val origin: String = "Pune",
    val duration_days: Int = 3,
    val travellers_count: Int = 2,
    val budget_inr: Int = 6000,
    val plan_json: String = "{}",
    val created_at: Double = 0.0
)

data class BackendSavedItinerariesListResponse(
    val status: String = "",
    val itineraries: List<BackendSavedItineraryDto> = emptyList()
)

data class BackendSaveItineraryRequest(
    val id: String? = null,
    val title: String,
    val destination: String,
    val origin: String = "Pune",
    val duration_days: Int = 3,
    val travellers_count: Int = 2,
    val budget_inr: Int = 6000,
    val plan_json: String = "{}"
)

data class BackendDestinationDto(
    val id: String = "",
    val slug: String = "",
    val name: String = "",
    val state: String = "Maharashtra",
    val country: String = "India",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val category: String = "",
    val categories: List<String> = emptyList(),
    val highlights: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val tagline: String = "",
    val short_description: String = "",
    val description: String = "",
    val overview: String = "",
    val history_culture: String = "",
    val top_attractions: List<String> = emptyList(),
    val popular_for: List<String> = emptyList(),
    val famous_foods: List<String> = emptyList(),
    val popular_stay_areas: List<String> = emptyList(),
    val best_season: String = "",
    val best_seasons: String = "",
    val best_time_to_visit: String = "",
    val image_url: String? = null,
    val cover_image_url: String? = null,
    val hero_image_url: String? = null,
    val avg_cost_per_day_inr: Int = 0,
    val budget_per_day_inr: Double = 0.0,
    val rating: Double = 4.6,
    val weather_notes: String = "",
    val local_experiences: List<String> = emptyList(),
    val transport_access: String = "",
    val safety_tips: List<String> = emptyList(),
    val status: String = "PUBLISHED",
    val is_published: Boolean = true
)

data class BackendDestinationsCatalogResponse(
    val status: String = "SUCCESS",
    val destinations: List<BackendDestinationDto> = emptyList(),
    val page: Int = 1,
    val limit: Int = 20,
    val total: Int = 0,
    val has_more: Boolean = false
)

// Step 3: Real AI Travel Planner & Concierge DTOs
data class BackendAiItineraryRequest(
    val destination: String,
    val origin: String = "Pune",
    val days: Int = 3,
    val travelers: Int = 2,
    val budget_per_person_inr: Int = 7500,
    val mood: String = "Balanced",
    val interests: List<String> = emptyList()
)

data class BackendAiSlotItemDto(
    val time: String = "09:00 AM",
    val title: String = "",
    val description: String = "",
    val location: String = "",
    val estimated_cost_inr: Int = 0
)

data class BackendAiDayPlanDto(
    val day: Int = 1,
    val title: String = "",
    val area_focus: String = "",
    val estimated_cost_inr: Int = 0,
    val morning: List<BackendAiSlotItemDto> = emptyList(),
    val afternoon: List<BackendAiSlotItemDto> = emptyList(),
    val evening: List<BackendAiSlotItemDto> = emptyList(),
    val meals: List<String> = emptyList()
)

data class BackendAiBudgetSummaryDto(
    val stay_inr: Int = 0,
    val transport_inr: Int = 0,
    val food_inr: Int = 0,
    val activities_inr: Int = 0,
    val total_inr: Int = 0,
    val per_person_inr: Int = 0,
    val within_budget: Boolean = true,
    val notes: String = ""
)

data class BackendAiItineraryPayloadDto(
    val title: String = "",
    val destination: String = "",
    val origin: String = "Pune",
    val overview: String = "",
    val days: List<BackendAiDayPlanDto> = emptyList(),
    val estimated_cost_inr: Int = 0,
    val travel_tips: List<String> = emptyList(),
    val budget_summary: BackendAiBudgetSummaryDto = BackendAiBudgetSummaryDto()
)

data class BackendAiItineraryResponse(
    val status: String = "SUCCESS",
    val source: String = "ai",
    val cached: Boolean = false,
    val notice: String? = null,
    val itinerary: BackendAiItineraryPayloadDto? = null
)

data class BackendAiChatHistoryItem(
    val role: String = "user",
    val content: String = ""
)

data class BackendAiChatRequest(
    val message: String,
    val destination: String? = null,
    val history: List<BackendAiChatHistoryItem> = emptyList()
)

data class BackendAiChatResponse(
    val status: String = "SUCCESS",
    val source: String = "ai",
    val reply: String = "",
    val suggested_prompts: List<String> = emptyList()
)

data class BackendSaveTripRequest(
    val id: String? = null,
    val title: String,
    val destination: String,
    val params: Map<String, @JvmSuppressWildcards Any?> = emptyMap(),
    val itinerary: Map<String, @JvmSuppressWildcards Any?> = emptyMap()
)

data class BackendSavedTripDto(
    val id: String = "",
    val user_id: String = "",
    val title: String = "",
    val destination: String = "",
    val params: Map<String, @JvmSuppressWildcards Any?> = emptyMap(),
    val itinerary: Map<String, @JvmSuppressWildcards Any?> = emptyMap(),
    val created_at: Double = 0.0
)

data class BackendSavedTripsListResponse(
    val status: String = "SUCCESS",
    val trips: List<BackendSavedTripDto> = emptyList(),
    val total: Int = 0
)

data class BackendSaveTripResponse(
    val status: String = "SUCCESS",
    val trip: BackendSavedTripDto? = null
)

data class BackendItineraryDayDto(
    val day_number: Int = 1,
    val title: String = "",
    val activities: List<String> = emptyList(),
    val attractions: List<String> = emptyList(),
    val timings: String = "",
    val description: String = "",
    val travel_instructions: String = "",
    val meals: String = "",
    val stay_id: String? = null,
    val transport_id: String? = null
)

data class BackendItineraryDto(
    val id: String = "",
    val title: String = "",
    val destination_id: String? = null,
    val destination_name: String = "",
    val package_id: String? = null,
    val duration_days: Int = 1,
    val summary: String = "",
    val days: List<BackendItineraryDayDto> = emptyList(),
    val tags: List<String> = emptyList(),
    val status: String = "PUBLISHED",
    val created_at: Double = 0.0,
    val updated_at: Double = 0.0
)

data class BackendItinerariesListResponse(
    val status: String = "",
    val total: Int = 0,
    val itineraries: List<BackendItineraryDto> = emptyList()
)

data class BackendBrandingDto(
    val brand_name: String = "RoamingIQ",
    // Legacy response compatibility; the PostgreSQL CMS writes brand_name.
    val app_name: String = "",
    val tagline: String = "Travel Smarter. Explore More.",
    val supporting_tagline: String = "",
    val main_logo_url: String = "",
    val splash_logo_url: String = "",
    val login_logo_url: String = "",
    val splash_background_url: String = "",
    val login_background_url: String = "",
    val primary_color_hex: String = "#F28C28",
    val secondary_color_hex: String = "#2DD4BF",
    val background_color_hex: String = "#172B3A",
    val card_color_hex: String = "#1E3547",
    val contact_email: String = "",
    val contact_phone: String = "",
    val welcome_message: String = "",
    val login_button_text: String = "Continue",
    val hero_title: String = "Plan Your Next Journey",
    val hero_subtitle: String = "",
    val hero_banner_url: String = "",
    val branding_version: Int = 1
)

data class BackendBrandingResponse(
    val status: String = "",
    val branding: BackendBrandingDto? = null
)

data class BackendExcelModuleDto(
    val module: String = "",
    val sheet_name: String = "",
    val columns: List<String> = emptyList(),
    val required_columns: List<String> = emptyList(),
    val template_endpoint: String = "",
    val export_endpoint: String = ""
)

data class BackendExcelModulesResponse(
    val status: String = "",
    val modules: List<BackendExcelModuleDto> = emptyList()
)

data class BackendExcelImportJobDto(
    val id: String = "",
    val module: String = "",
    val filename: String = "",
    val status: String = "",
    val total_rows: Int = 0,
    val inserted_rows: Int = 0,
    val updated_rows: Int = 0,
    val skipped_rows: Int = 0,
    val failed_rows: Int = 0,
    val created_at: Double = 0.0
)

data class BackendExcelHistoryResponse(
    val status: String = "",
    val jobs: List<BackendExcelImportJobDto> = emptyList()
)

data class BackendOperatorInventoryResponse(
    val status: String = "",
    val operator_id: String = "",
    val stays: List<BackendStayDto> = emptyList(),
    val bus_schedules: List<BackendBusScheduleDto> = emptyList()
)

data class BackendOperatorReportsResponse(
    val status: String = "",
    val operator_id: String = "",
    val total_bookings: Int = 0,
    val confirmed_bookings: Int = 0,
    val pending_bookings: Int = 0,
    val gross_booking_volume_inr: Int = 0,
    val stays_count: Int = 0,
    val schedules_count: Int = 0
)

data class BackendStatusPatchRequest(
    val status: String
)

data class BackendApprovalActionRequest(
    val action: String,
    val reason: String = ""
)

data class BackendAvailabilityPatchRequest(
    val available_rooms: Int? = null,
    val available_seats: Int? = null,
    val price_per_night_inr: Int? = null,
    val price_inr: Int? = null,
    val is_active: Boolean? = null
)

data class BackendBookingNotesPatchRequest(
    val operational_notes: String
)

data class BackendSavedItemDto(
    val user_id: String = "",
    val item_id: String = "",
    val item_type: String = "DESTINATION",
    val title: String = "",
    val subtitle: String = "",
    val image_url: String = "",
    val price_label: String = "",
    val created_at: Double = 0.0
)

data class BackendSavedItemsListResponse(
    val status: String = "",
    val items: List<BackendSavedItemDto> = emptyList(),
    val saved_destination_ids: List<String> = emptyList(),
    val saved_place_ids: List<String> = emptyList(),
    val saved_activity_ids: List<String> = emptyList()
)

data class BackendSavedItemToggleRequest(
    val item_id: String,
    val item_type: String,
    val title: String = "",
    val subtitle: String = "",
    val image_url: String = "",
    val price_label: String = ""
)

data class BackendSavedItemToggleResponse(
    val status: String = "",
    val saved: Boolean = false,
    val item_id: String = "",
    val item_type: String = "",
    val items: List<BackendSavedItemDto> = emptyList()
)

data class BackendStayDto(
    val id: String = "",
    val operator_id: String = "",
    val name: String = "",
    val category: String = "Resort",
    val location: String = "",
    val destination: String = "",
    val price_per_night_inr: Int = 0,
    val rating: Double = 4.7,
    val reviews_count: Int = 24,
    val image_url: String = "",
    val gallery: List<String> = emptyList(),
    val amenities: List<String> = emptyList(),
    val rooms: List<Map<String, @JvmSuppressWildcards Any?>> = emptyList(),
    val policies: String = "",
    val description: String = "",
    val available_rooms: Int = 5,
    val is_verified: Boolean = true,
    val status: String = "PUBLISHED"
)

data class BackendStaysListResponse(
    val status: String = "",
    val stays: List<BackendStayDto> = emptyList(),
    val total: Int = 0
)

data class BackendStayUpsertRequest(
    val id: String? = null,
    val operator_id: String? = null,
    val name: String,
    val category: String = "Resort",
    val location: String,
    val destination: String,
    val price_per_night_inr: Int,
    val rating: Double = 4.7,
    val reviews_count: Int = 24,
    val image_url: String = "",
    val gallery: List<String> = emptyList(),
    val amenities: List<String> = emptyList(),
    val rooms: List<Map<String, @JvmSuppressWildcards Any?>> = emptyList(),
    val policies: String = "",
    val description: String = "",
    val available_rooms: Int = 5,
    val status: String = "PUBLISHED"
)

data class BackendStayMutationResponse(
    val status: String = "",
    val stay: BackendStayDto? = null,
    val message: String? = null
)

data class BackendBusScheduleDto(
    val schedule_id: String = "",
    val id: String = "",
    val route_id: String = "",
    val origin_city: String = "",
    val destination_city: String = "",
    val origin: String = "",
    val destination: String = "",
    val operator_id: String = "",
    val operator_name: String = "",
    val bus_type: String = "",
    val departure_time: String = "",
    val arrival_time: String = "",
    val duration_label: String = "",
    val duration: String = "",
    val total_seats: Int = 36,
    val available_seats: Int = 20,
    val fare_inr: Int = 800,
    val price_inr: Double = 0.0,
    val rating: Double = 4.5,
    val amenities: List<String> = emptyList(),
    val boarding_points: List<String> = emptyList(),
    val dropping_points: List<String> = emptyList(),
    val is_enabled: Boolean = true,
    val is_active: Boolean = true
)

data class BackendBusSearchResponse(
    val origin: String = "",
    val destination: String = "",
    val total_buses_found: Int = 0,
    val schedules: List<BackendBusScheduleDto> = emptyList()
)

data class BackendBusSchedulesListResponse(
    val status: String = "",
    val buses: List<BackendBusScheduleDto> = emptyList(),
    val schedules: List<BackendBusScheduleDto> = emptyList(),
    val total_results: Int = 0,
    val total: Int = 0
)

data class BackendBusScheduleUpsertRequest(
    val id: String? = null,
    val route_id: String? = null,
    val origin: String = "",
    val destination: String = "",
    val origin_city: String,
    val destination_city: String,
    val operator_id: String? = null,
    val operator_name: String,
    val bus_type: String = "AC Sleeper (2+1)",
    val departure_time: String = "22:00",
    val arrival_time: String = "06:00",
    val duration: String = "8h 00m",
    val duration_label: String = "8h 00m",
    val total_seats: Int = 36,
    val available_seats: Int = 24,
    val price_inr: Int = 950,
    val fare_inr: Int = 950,
    val rating: Double = 4.6,
    val amenities: List<String> = emptyList(),
    val boarding_points: List<String> = emptyList(),
    val dropping_points: List<String> = emptyList(),
    val is_active: Boolean = true,
    val is_enabled: Boolean = true
)

data class BackendNotificationItemDto(
    val id: String = "",
    val user_id: String = "",
    val title: String = "",
    val body: String = "",
    val message: String = "",
    val category: String = "SYSTEM",
    val type: String = "SYSTEM",
    val is_read: Boolean = false,
    val created_at: Double = 0.0
)

data class BackendMyNotificationsResponse(
    val status: String = "",
    val notifications: List<BackendNotificationItemDto> = emptyList(),
    val unread_count: Int = 0
)

data class BackendCommunityUserProfileResponse(
    val user_id: String = "",
    val full_name: String = "",
    val handle: String = "",
    val avatar: String = "",
    val bio: String = "",
    val is_verified_traveller: Boolean = false,
    val posts_count: Int = 0,
    val followers_count: Int = 0,
    val following_count: Int = 0,
    val is_following: Boolean = false,
    val posts: List<BackendCommunityPostDto> = emptyList()
)

data class BackendAdminReportsResponse(
    val total_registered_users: Int = 0,
    val active_verified_operators: Int = 0,
    val pending_operators_count: Int = 0,
    val total_bookings_count: Int = 0,
    val confirmed_bookings_count: Int = 0,
    val pending_bookings_count: Int = 0,
    val cancelled_bookings_count: Int = 0,
    val gross_booking_volume_inr: Int = 0,
    val verified_ledger_credits_inr: Int = 0,
    val estimated_platform_revenue_inr: Int = 0,
    val pending_upi_reconciliation_count: Int = 0,
    val total_packages_count: Int = 0,
    val total_activities_count: Int = 0,
    val open_support_threads_count: Int = 0,
    val pending_moderation_reports_count: Int = 0
)

data class BackendAdminMembershipPlanDto(
    val plan_id: String = "",
    val title: String = "",
    val price_inr: Int = 0,
    val duration_days: Int = 30,
    val credits: Int = 0,
    val description: String = "",
    val features: List<String> = emptyList(),
    val is_active: Boolean = true
)

data class BackendAdminMembershipAuditLogDto(
    val id: String = "",
    val actor_id: String = "",
    val action: String = "",
    val details: String = "",
    val timestamp: Double = 0.0
)

data class BackendAdminMembershipStatsResponse(
    val status: String = "",
    val plans: List<BackendAdminMembershipPlanDto> = emptyList(),
    val active_subscribers_count: Int = 0,
    val total_destination_unlocks: Int = 0,
    val free_itinerary_ids: List<String> = emptyList(),
    val subscribers: List<Map<String, @JvmSuppressWildcards Any?>> = emptyList(),
    val credit_wallets: List<Map<String, @JvmSuppressWildcards Any?>> = emptyList(),
    val audit_logs: List<BackendAdminMembershipAuditLogDto> = emptyList()
)

data class BackendAdminStatusResponse(
    val status: String = "",
    val environment: String = "",
    val provider_status: Map<String, @JvmSuppressWildcards Any?> = emptyMap(),
    val cache_stats: Map<String, @JvmSuppressWildcards Any?> = emptyMap(),
    val prompt_version: String = "",
    val rate_limit_per_minute: Int = 20
)

data class BackendAdminUsageResponse(
    val total_events: Int = 0,
    val cache_hits: Int = 0,
    val cache_hit_rate: Double = 0.0
)

data class BackendPlatformSettingsDto(
    val commission_rate: Int = 10,
    val cancellation_window_hours: Int = 24,
    val supported_cities: List<String> = listOf("Pune", "Mumbai", "Goa", "Dapoli", "Alibaug", "Mahabaleshwar"),
    val service_fee_percentage: Double = 0.0
)

data class BackendPlatformSettingsResponse(
    val status: String = "",
    val settings: BackendPlatformSettingsDto? = null,
    val message: String = ""
)

data class BackendFreeItinerariesRequest(
    val destination_ids: List<String>
)

data class BackendAdminGrantMembershipRequest(
    val user_id: String,
    val plan_id: String,
    val reason: String = "Promotional grant"
)

data class BackendAdminCancelMembershipRequest(
    val reason: String = "Admin manual cancellation"
)

data class BackendAdminCreditAdjustRequest(
    val user_id: String,
    val adjustment: Int,
    val reason: String
)

data class BackendAdminCreditAdjustResponse(
    val status: String = "",
    val user_id: String = "",
    val total_credits_granted: Int = 0,
    val used_credits: Int = 0,
    val available_credits: Int = 0
)

data class BackendKnowledgeStatusRequest(
    val review_status: String
)

data class BackendAnnouncementItemDto(
    val id: String = "",
    val title: String = "",
    val content: String = "",
    val author: String = "RoamingIQ Admin Central",
    val created_at: Double = 0.0
)

data class BackendCommunityAnnouncementsResponse(
    val status: String = "",
    val announcements: List<BackendAnnouncementItemDto> = emptyList(),
    val total: Int = 0
)

data class BackendAdminMembershipPlanUpdateRequest(
    val title: String,
    val price_inr: Int,
    val duration_days: Int,
    val credits: Int,
    val description: String,
    val features: List<String> = emptyList(),
    val is_active: Boolean = true
)

data class BackendContentReportDto(
    val id: String = "",
    val reporter_id: String = "",
    val target_type: String = "POST",
    val target_id: String = "",
    val reason: String = "",
    val status: String = "PENDING",
    val created_at: Double = 0.0
)

data class BackendAdminCommunityReportsResponse(
    val status: String = "",
    val reports: List<BackendContentReportDto> = emptyList(),
    val flagged_posts: List<BackendCommunityPostDto> = emptyList(),
    val posts: List<BackendCommunityPostDto> = emptyList()
)

data class BackendCommunityModerationRequest(
    val action: String,
    val reason: String = ""
)

// ==========================================
// COMMUNITY DTOs
// ==========================================

data class BackendCommunityPostDto(
    val id: String = "",
    val user_id: String = "",
    val author_name: String = "",
    val author_handle: String = "",
    val author_avatar: String = "",
    val is_verified_traveller: Boolean = false,
    val post_type: String = "TEXT",
    val caption: String = "",
    val media_urls: List<String> = emptyList(),
    val destination_tag: String? = null,
    val package_tag_id: String? = null,
    val package_tag_title: String? = null,
    val hashtags: List<String> = emptyList(),
    val likes_count: Int = 0,
    val comments_count: Int = 0,
    val is_liked: Boolean = false,
    val is_saved: Boolean = false,
    val created_at: Double = 0.0
)

data class BackendCommunityFeedResponse(
    val posts: List<BackendCommunityPostDto> = emptyList(),
    val total: Int = 0
)

data class BackendPostCreateRequest(
    val caption: String,
    val media_urls: List<String> = emptyList(),
    val post_type: String = "TEXT",
    val destination_tag: String? = null,
    val package_tag_id: String? = null,
    val package_tag_title: String? = null,
    val hashtags: List<String> = emptyList()
)

data class BackendPostCreateResponse(
    val status: String = "",
    val post_id: String = "",
    val is_verified_traveller: Boolean = false,
    val message: String = ""
)

data class BackendToggleLikeResponse(
    val liked: Boolean = false,
    val likes_count: Int = 0
)

data class BackendCommentDto(
    val id: String = "",
    val post_id: String = "",
    val user_id: String = "",
    val author_name: String = "",
    val comment_text: String = "",
    val created_at: Double = 0.0
)

data class BackendCommentsListResponse(
    val comments: List<BackendCommentDto> = emptyList(),
    val total: Int = 0
)

data class BackendCommentCreateRequest(
    val comment_text: String,
    val parent_comment_id: String? = null
)

data class BackendCommentCreateResponse(
    val status: String = "",
    val comment: BackendCommentDto? = null
)

data class BackendFollowResponse(
    val following: Boolean = false,
    val followers_count: Int = 0
)

data class BackendReportRequest(
    val target_type: String,
    val target_id: String,
    val reason: String
)

data class BackendBlockRequest(
    val blocked_user_id: String
)

// ==========================================
// DIRECT CHAT & GROUP TRIP COMMUNITY DTOs
// ==========================================

data class BackendChatUserDto(
    val user_id: String = "",
    val full_name: String = "",
    val email: String = "",
    val avatar: String = ""
)

data class BackendChatUsersSearchResponse(
    val users: List<BackendChatUserDto> = emptyList()
)

data class BackendConversationDto(
    val id: String = "",
    val other_user_id: String = "",
    val other_user_name: String = "",
    val other_user_avatar: String = "",
    val last_message: String = "",
    val last_time: Double = 0.0,
    val unread_count: Int = 0
)

data class BackendConversationsResponse(
    val conversations: List<BackendConversationDto> = emptyList()
)

data class BackendChatMessageDto(
    val id: String = "",
    val conversation_id: String = "",
    val sender_id: String = "",
    val sender_name: String = "",
    val receiver_id: String = "",
    val message_text: String = "",
    val media_url: String? = null,
    val timestamp: Double = 0.0,
    val is_delivered: Boolean = true,
    val is_read: Boolean = false
)

data class BackendConversationMessagesResponse(
    val messages: List<BackendChatMessageDto> = emptyList(),
    val total: Int = 0
)

data class BackendSendMessageRequest(
    val receiver_id: String,
    val message_text: String,
    val media_url: String? = null
)

data class BackendSendMessageResponse(
    val status: String = "",
    val conversation_id: String = "",
    val message: BackendChatMessageDto? = null
)

data class BackendGroupAnnouncementDto(
    val id: String = "",
    val title: String = "",
    val body: String = "",
    val created_at: Double = 0.0
)

data class BackendGroupMemberDto(
    val user_id: String = "",
    val full_name: String = "",
    val email: String = ""
)

data class BackendGroupMessageDto(
    val id: String = "",
    val sender_id: String = "",
    val sender_name: String = "",
    val message_text: String = "",
    val media_url: String? = null,
    val created_at: Double = 0.0
)

data class BackendGroupTripResponse(
    val group_trip_id: String = "",
    val package_id: String = "",
    val trip_title: String = "",
    val destination: String = "",
    val departure_date: String = "",
    val max_capacity: Int = 20,
    val confirmed_count: Int = 0,
    val is_authorized_member: Boolean = false,
    val announcements: List<BackendGroupAnnouncementDto> = emptyList(),
    val members: List<BackendGroupMemberDto> = emptyList(),
    val messages: List<BackendGroupMessageDto> = emptyList()
)

data class BackendGroupTripPostRequest(
    val message_text: String,
    val media_url: String? = null
)

data class BackendGroupTripPostResponse(
    val status: String = "",
    val message: BackendGroupMessageDto? = null
)

// ==========================================
// SUPPORT DTOs
// ==========================================

data class BackendSupportThreadDto(
    val id: String = "",
    val user_id: String = "",
    val customer_name: String = "",
    val user_name: String = "",
    val user_email: String = "",
    val subject: String = "",
    val category: String = "GENERAL",
    val status: String = "OPEN",
    val assigned_to: String? = null,
    val messages_count: Int = 0,
    val updated_at: Double = 0.0,
    val created_at: Double = 0.0
)

data class BackendSupportThreadsListResponse(
    val threads: List<BackendSupportThreadDto> = emptyList(),
    val total: Int = 0
)

data class BackendSupportMessageDto(
    val id: String = "",
    val thread_id: String = "",
    val sender_id: String = "",
    val sender_name: String = "",
    val sender_role: String = "CUSTOMER",
    val message_text: String = "",
    val attachment_url: String? = null,
    val is_internal_note: Boolean = false,
    val created_at: Double = 0.0
)

data class BackendSupportThreadDetailResponse(
    val thread: BackendSupportThreadDto? = null,
    val messages: List<BackendSupportMessageDto> = emptyList()
)

data class BackendSupportThreadCreateRequest(
    val subject: String,
    val message: String,
    val category: String? = "GENERAL",
    val attachment_url: String? = null,
    val target_user_id: String? = null
)

data class BackendSupportThreadCreateResponse(
    val status: String = "",
    val thread_id: String = "",
    val message: String = ""
)

data class BackendSupportReplyRequest(
    val message_text: String,
    val attachment_url: String? = null,
    val is_internal_note: Boolean = false,
    val new_status: String? = null
)

data class BackendSupportReplyResponse(
    val status: String = "",
    val message_id: String = "",
    val updated_status: String = ""
)

data class BackendSupportStatusUpdateRequest(
    val status: String,
    val assigned_to: String? = null
)

// ==========================================
// OPERATOR & ADMIN DTOs
// ==========================================

data class BackendOperatorProfileDto(
    val id: String = "",
    val business_name: String = "",
    val category: String = "",
    val contact_name: String = "",
    val contact_email: String = "",
    val status: String = "SUBMITTED",
    val created_at: Double = 0.0
)

data class BackendAdminCreateOperatorRequest(
    val business_name: String,
    val category: String,
    val contact_name: String,
    val contact_email: String,
    val password: String,
    val operator_type: String = ""
)

data class BackendAdminCreateOperatorResponse(
    val status: String = "",
    val operator_id: String = "",
    val business_name: String = "",
    val category: String = "",
    val operator_type: String = "",
    val contact_name: String = "",
    val contact_email: String = "",
    val created_at: Double = 0.0
)

data class BackendOperatorBookingActionRequest(
    val action: String,
    val reason: String? = ""
)

data class BackendOperatorBookingActionResponse(
    val status: String = "",
    val booking_id: String = "",
    val new_status: String = "",
    val message: String = ""
)

data class BackendOperatorSettlementsDto(
    val operator_id: String = "",
    val commission_rate_percent: Int = 10,
    val total_gross_volume_inr: Int = 0,
    val platform_commission_inr: Int = 0,
    val net_payable_inr: Int = 0,
    val settlement_status: String = "SETTLED",
    val next_settlement_cycle: String = ""
)

data class BackendAdminUserDto(
    val id: String = "",
    val email: String = "",
    val full_name: String = "",
    val phone: String? = "",
    val role: String = "CUSTOMER",
    val status: String = "ACTIVE",
    val created_at: Double = 0.0
)

data class BackendAdminStatusUpdateRequest(
    val status: String,
    val reason: String? = ""
)

data class BackendAdminAllotCoinsRequest(
    val coins_delta: Int,
    val reason: String = "Admin allotment"
)

data class BackendAdminAllotWalletRequest(
    val amount_inr: Double,
    val reason: String = "Admin promotional credit"
)

// ==========================================
data class BackendPackageServiceRequest(val departure_date:String,val service_type:String,val supplier_name:String="",val service_name:String="",val booking_method:String="ADMIN_ASSISTED",val booking_url:String="",val service_date:String="",val quantity:Int=1,val unit_cost_inr:Int=0,val customer_price_inr:Int=0,val currency:String="INR",val availability_status:String="UNVERIFIED",val confirmation_status:String="PENDING",val cancellation_terms:String="",val evidence_url:String="",val notes:String="")
data class BackendPackageServiceDto(val id:String="",val package_id:String="",val departure_date:String="",val service_type:String="",val supplier_name:String="",val service_name:String="",val booking_method:String="",val booking_url:String="",val service_date:String="",val quantity:Int=1,val unit_cost_inr:Int=0,val customer_price_inr:Int=0,val currency:String="INR",val availability_status:String="UNVERIFIED",val confirmation_status:String="PENDING",val cancellation_terms:String="",val evidence_url:String="",val notes:String="")
data class BackendPackageServicesResponse(val package_id:String="",val departure_date:String="",val services:List<BackendPackageServiceDto> = emptyList())
data class BackendPackageServiceMutationResponse(val status:String="",val service:BackendPackageServiceDto?=null)
data class BackendPackageBookingConfigDto(val package_id:String="",val booking_method:String="ADMIN_CONFIRMED",val customer_booking_enabled:Boolean=false,val payment_enabled:Boolean=false,val minimum_confirmed_services:Int=1,val customer_terms:String="")
data class BackendPackageBookingConfigResponse(val config:BackendPackageBookingConfigDto=BackendPackageBookingConfigDto())
data class BackendPackageReadinessResponse(val package_id:String="",val departures:Map<String,Map<String,Any?>> = emptyMap(),val customer_booking_enabled:Boolean=false,val payment_enabled:Boolean=false)

data class BackendAiConfig(
    val enabled: Boolean = true,
    val primary_provider: String = "openai",
    val fallback_provider: String = "gemini",
    val openai_model: String = "gpt-4.1-mini",
    val gemini_model: String = "gemini-1.5-flash",
    val temperature: Double = 0.3,
    val max_output_tokens: Int = 1200,
    val daily_limit_per_user: Int = 20,
    val system_instructions: String = "",
    val require_admin_approval_for_publish: Boolean = true,
    val allow_ai_package_drafts: Boolean = true,
    val credentials: BackendAiCredentials? = null
)
data class BackendAiCredentials(
    val openai_configured: Boolean = false,
    val gemini_configured: Boolean = false,
    val secrets_managed_outside_admin_api: Boolean = true
)
data class BackendAiConfigResponse(
    val status: String = "",
    val config: BackendAiConfig = BackendAiConfig()
)

// RETROFIT API INTERFACE
// ==========================================

interface RoamingAuthoritativeApi {
    @GET("api/v1/admin/ai/config")
    suspend fun getAdminAiConfig(@Header("Authorization") token: String): BackendAiConfigResponse

    @PUT("api/v1/admin/ai/config")
    suspend fun updateAdminAiConfig(
        @Header("Authorization") token: String,
        @Body request: BackendAiConfig
    ): BackendAiConfigResponse

    // Authentication
    @POST("api/v1/auth/firebase/exchange")
    suspend fun exchangeFirebaseToken(@Body request: BackendFirebaseExchangeRequest): BackendAuthResponse

    @POST("api/v1/auth/register")
    suspend fun registerCustomer(@Body request: BackendRegisterRequest): BackendAuthResponse

    @POST("api/v1/auth/login")
    suspend fun loginCustomer(@Body request: BackendLoginRequest): BackendAuthResponse

    @POST("api/v1/auth/admin/login")
    suspend fun loginAdmin(@Body request: BackendLoginRequest): BackendAuthResponse

    @POST("api/v1/auth/operator/login")
    suspend fun loginOperator(@Body request: BackendLoginRequest): BackendAuthResponse

    @POST("api/v1/auth/operator/register")
    suspend fun registerOperator(@Body request: BackendOperatorRegisterRequest): BackendAuthResponse

    @POST("api/v1/auth/reset-password")
    suspend fun resetPassword(@Body request: BackendPasswordResetRequest): BackendPasswordResetResponse

    @POST("api/v1/auth/reset-password/confirm")
    suspend fun confirmPasswordReset(@Body request: BackendPasswordResetConfirmRequest): BackendGenericStatusResponse

    @GET("api/v1/auth/me")
    suspend fun getMe(@Header("Authorization") token: String): BackendMeResponse

    @PUT("api/v1/auth/me/profile")
    suspend fun updateMyProfile(
        @Header("Authorization") token: String,
        @Body request: BackendUpdateProfileRequest
    ): BackendUpdateProfileResponse

    // Packages
    @GET("api/v1/packages")
    suspend fun listPackages(
        @Query("category") category: String? = null,
        @Query("search") search: String? = null,
        @Query("max_price") maxPrice: Int? = null
    ): BackendPackagesListResponse

    @GET("api/v1/packages/{package_id}")
    suspend fun getPackageDetail(@Path("package_id") packageId: String): BackendPackageItem

    @POST("api/v1/packages")
    suspend fun createPackage(
        @Header("Authorization") token: String,
        @Body request: BackendPackageCreateRequest
    ): BackendPackageMutationResponse

    @POST("api/v1/packages/{package_id}/duplicate")
    suspend fun duplicatePackage(
        @Header("Authorization") token: String,
        @Path("package_id") packageId: String
    ): BackendPackageMutationResponse

    @PUT("api/v1/packages/{package_id}")
    suspend fun updatePackage(
        @Header("Authorization") token: String,
        @Path("package_id") packageId: String,
        @Body request: BackendPackageCreateRequest
    ): BackendPackageMutationResponse

    @DELETE("api/v1/packages/{package_id}")
    suspend fun deletePackage(
        @Header("Authorization") token: String,
        @Path("package_id") packageId: String
    ): BackendPackageMutationResponse

    // Activities
    @GET("api/v1/activities")
    suspend fun listActivities(
        @Query("category") category: String? = null,
        @Query("destination") destination: String? = null,
        @Query("is_standalone") isStandalone: Boolean? = null,
        @Query("search") search: String? = null
    ): BackendActivitiesListResponse

    @POST("api/v1/activities")
    suspend fun createActivity(
        @Header("Authorization") token: String,
        @Body request: BackendActivityCreateRequest
    ): BackendActivityCreateResponse

    @PUT("api/v1/activities/{activity_id}")
    suspend fun updateActivity(
        @Header("Authorization") token: String,
        @Path("activity_id") activityId: String,
        @Body request: BackendActivityCreateRequest
    ): BackendGenericStatusResponse

    @DELETE("api/v1/activities/{activity_id}")
    suspend fun deleteActivity(
        @Header("Authorization") token: String,
        @Path("activity_id") activityId: String
    ): BackendGenericStatusResponse

    // Bookings
    @POST("api/v1/bookings")
    suspend fun createBooking(
        @Header("Authorization") token: String,
        @Body request: CreateBookingRequest
    ): BookingResponse

    @GET("api/v1/bookings")
    suspend fun listBookings(
        @Header("Authorization") token: String,
        @Query("category") category: String? = null
    ): List<BackendBookingRecord>

    @GET("api/v1/bookings/{booking_id}")
    suspend fun getBookingDetail(
        @Header("Authorization") token: String,
        @Path("booking_id") bookingId: String
    ): BackendBookingRecord

    @POST("api/v1/bookings/{booking_id}/status")
    suspend fun updateBookingStatus(
        @Header("Authorization") token: String,
        @Path("booking_id") bookingId: String,
        @Body request: UpdateBookingStatusRequest
    ): UpdateBookingStatusResponse

    @GET("api/v1/bookings/{booking_id}/invoice")
    suspend fun getBookingInvoice(
        @Header("Authorization") token: String,
        @Path("booking_id") bookingId: String
    ): BackendInvoiceResponse

    // PayPur Primary Payment Gateway
    @POST("api/v1/payments/paypur/initiate")
    suspend fun initiatePayPurPayment(
        @Header("Authorization") token: String,
        @Body request: BackendPayPurInitiateRequest
    ): BackendPayPurInitiateResponse

    @GET("api/v1/payments/paypur/status/{txn_id}")
    suspend fun getPayPurPaymentStatus(
        @Header("Authorization") token: String,
        @Path("txn_id") txnIdOrOrderId: String
    ): BackendPayPurStatusResponse

    @GET("api/v1/admin/payments/paypur/config")
    suspend fun adminGetPayPurConfig(
        @Header("Authorization") token: String
    ): BackendPayPurAdminConfigResponse

    @GET("api/v1/admin/payments/paypur/transactions")
    suspend fun adminListPayPurTransactions(
        @Header("Authorization") token: String,
        @Query("status") status: String? = null,
        @Query("limit") limit: Int = 50
    ): BackendPayPurAdminTransactionsResponse

    @POST("api/v1/admin/payments/paypur/{txn_id}/reconcile")
    suspend fun adminReconcilePayPurTransaction(
        @Header("Authorization") token: String,
        @Path("txn_id") orderId: String
    ): BackendPayPurAdminReconcileResponse

    // Memberships & Historical Payment Lookup (Read-Only)
    @GET("api/v1/payments/memberships/plans")
    suspend fun listMembershipPlans(): BackendMembershipPlansResponse

    @GET("api/v1/payments/memberships/me")
    suspend fun getMyMemberships(
        @Header("Authorization") token: String
    ): BackendMyMembershipsResponse

    @POST("api/v1/payments/direct-upi/initiate")
    suspend fun initiateDirectUpi(
        @Header("Authorization") token: String,
        @Body request: BackendDirectUpiInitiateRequest
    ): BackendDirectUpiInitiateResponse

    @GET("api/v1/payments/direct-upi/transactions")
    suspend fun listDirectUpiTransactions(
        @Header("Authorization") token: String
    ): BackendDirectUpiListResponse

    @GET("api/v1/payments/direct-upi/{transaction_id}")
    suspend fun getDirectUpiStatus(
        @Header("Authorization") token: String,
        @Path("transaction_id") transactionId: String
    ): BackendDirectUpiStatusResponse

    @POST("api/v1/payments/direct-upi/{transaction_id}/submit-utr")
    suspend fun submitDirectUpiUtr(
        @Header("Authorization") token: String,
        @Path("transaction_id") transactionId: String,
        @Body request: BackendDirectUpiUtrSubmitRequest
    ): BackendDirectUpiUtrSubmitResponse

    @POST("api/v1/payments/direct-upi/reconcile")
    suspend fun reconcileDirectUpi(
        @Header("Authorization") token: String?,
        @Header("X-Bank-Signature") bankSignature: String?,
        @Body request: BackendDirectUpiReconcileRequest
    ): BackendDirectUpiReconcileResponse

    @POST("api/v1/payments/direct-upi/{transaction_id}/admin-verify")
    suspend fun adminVerifyDirectUpi(
        @Header("Authorization") token: String,
        @Path("transaction_id") transactionId: String,
        @Body request: BackendAdminDirectUpiVerifyRequest
    ): BackendDirectUpiReconcileResponse

    @GET("api/v1/payments/financial-ledger")
    suspend fun getFinancialLedger(
        @Header("Authorization") token: String
    ): BackendFinancialLedgerListResponse

    // Razorpay Authoritative Order Creation & Verification
    @GET("api/v1/payments/credentials-status")
    suspend fun getRazorpayCredentialsStatus(): BackendRazorpayCredentialsStatusResponse

    @POST("api/v1/payments/create-order")
    suspend fun createRazorpayOrder(
        @Header("Authorization") token: String,
        @Body request: BackendRazorpayCreateOrderRequest
    ): BackendRazorpayCreateOrderResponse

    @POST("api/v1/payments/verify")
    suspend fun verifyRazorpayPayment(
        @Header("Authorization") token: String,
        @Body request: BackendRazorpayVerifyRequest
    ): BackendRazorpayVerifyResponse

    // Trips, AI Planner & Saved Itineraries
    @POST("api/v1/trips/requests")
    suspend fun createTripRequest(
        @Header("Authorization") token: String,
        @Body request: BackendTripRequestCreate
    ): BackendTripRequestResponse

    @GET("api/v1/trips/requests")
    suspend fun listTripRequests(
        @Header("Authorization") token: String
    ): BackendTripRequestsListResponse

    @POST("api/v1/trips/requests/{request_id}/proposal")
    suspend fun sendTripRequestProposal(
        @Header("Authorization") token: String,
        @Path("request_id") requestId: String,
        @Body request: BackendTripProposalRequest
    ): BackendTripProposalResponse

    @PUT("api/v1/trips/requests/{request_id}/status")
    suspend fun updateTripRequestStatus(
        @Header("Authorization") token: String,
        @Path("request_id") requestId: String,
        @Body request: BackendTripRequestStatusUpdateRequest
    ): BackendGenericStatusResponse

    @POST("api/v1/trips/plan")
    suspend fun planTrip(
        @Header("Authorization") token: String? = null,
        @Body request: BackendTripPlanRequest
    ): BackendTripPlanResponse

    @POST("api/v1/research/chat")
    suspend fun researchChat(
        @Header("Authorization") token: String? = null,
        @Body request: BackendResearchChatRequest
    ): BackendResearchChatResponse

    @GET("api/v1/trips/itineraries")
    suspend fun listSavedItineraries(
        @Header("Authorization") token: String
    ): BackendSavedItinerariesListResponse

    @POST("api/v1/trips/itineraries")
    suspend fun saveItinerary(
        @Header("Authorization") token: String,
        @Body request: BackendSaveItineraryRequest
    ): BackendGenericStatusResponse

    @DELETE("api/v1/trips/itineraries/{itinerary_id}")
    suspend fun deleteSavedItinerary(
        @Header("Authorization") token: String,
        @Path("itinerary_id") itineraryId: String
    ): BackendGenericStatusResponse

    // Destinations & Saved Bookmarks
    @GET("api/v1/destinations")
    suspend fun listDestinations(
        @Query("category") category: String? = null,
        @Query("search") search: String? = null,
        @Query("page") page: Int? = null,
        @Query("limit") limit: Int? = null
    ): List<BackendDestinationDto>

    @GET("api/v1/destinations/catalog")
    suspend fun listDestinationsCatalog(
        @Query("category") category: String? = null,
        @Query("search") search: String? = null,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20
    ): BackendDestinationsCatalogResponse

    // Step 3: Real AI Travel Planner, Concierge Chat & Saved Trips
    @POST("api/v1/ai/itinerary")
    suspend fun generateAiItinerary(
        @Header("Authorization") token: String,
        @Body request: BackendAiItineraryRequest
    ): BackendAiItineraryResponse

    @POST("api/v1/ai/chat")
    suspend fun sendAiChat(
        @Header("Authorization") token: String,
        @Body request: BackendAiChatRequest
    ): BackendAiChatResponse

    @GET("api/v1/ai/saved-trips")
    suspend fun listSavedTrips(
        @Header("Authorization") token: String
    ): BackendSavedTripsListResponse

    @POST("api/v1/ai/saved-trips")
    suspend fun saveTrip(
        @Header("Authorization") token: String,
        @Body request: BackendSaveTripRequest
    ): BackendSaveTripResponse

    @DELETE("api/v1/ai/saved-trips/{trip_id}")
    suspend fun deleteSavedTrip(
        @Header("Authorization") token: String,
        @Path("trip_id") tripId: String
    ): BackendGenericStatusResponse

    @POST("api/v1/destinations")
    suspend fun upsertDestination(
        @Header("Authorization") token: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>
    ): Map<String, Any?>

    @PUT("api/v1/destinations/{dest_id}")
    suspend fun updateDestination(
        @Header("Authorization") token: String,
        @Path("dest_id") destId: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>
    ): Map<String, Any?>

    @GET("api/v1/destinations/saved/me")
    suspend fun getMySavedItems(
        @Header("Authorization") token: String
    ): BackendSavedItemsListResponse

    @POST("api/v1/destinations/saved/toggle")
    suspend fun toggleSavedItem(
        @Header("Authorization") token: String,
        @Body request: BackendSavedItemToggleRequest
    ): BackendSavedItemToggleResponse

    // Stays & Properties
    @GET("api/v1/operators/stays")
    suspend fun listStays(
        @Query("destination") destination: String? = null,
        @Query("category") category: String? = null,
        @Query("operator_id") operatorId: String? = null,
        @Query("search") search: String? = null
    ): BackendStaysListResponse

    @POST("api/v1/operators/stays")
    suspend fun upsertStay(
        @Header("Authorization") token: String,
        @Body request: BackendStayUpsertRequest
    ): BackendStayMutationResponse

    @PUT("api/v1/operators/stays/{stay_id}")
    suspend fun updateStay(
        @Header("Authorization") token: String,
        @Path("stay_id") stayId: String,
        @Body request: BackendStayUpsertRequest
    ): BackendStayMutationResponse

    @DELETE("api/v1/operators/stays/{stay_id}")
    suspend fun deleteStay(
        @Header("Authorization") token: String,
        @Path("stay_id") stayId: String
    ): BackendGenericStatusResponse

    // Buses & Schedules
    @GET("api/v1/buses/search")
    suspend fun searchBuses(
        @Query("origin") origin: String,
        @Query("destination") destination: String,
        @Query("date") date: String? = null
    ): BackendBusSearchResponse

    @GET("api/v1/buses/schedules")
    suspend fun listBusSchedules(
        @Query("origin") origin: String? = null,
        @Query("destination") destination: String? = null,
        @Query("operator_id") operatorId: String? = null
    ): BackendBusSchedulesListResponse

    @POST("api/v1/buses/schedules")
    suspend fun upsertBusSchedule(
        @Header("Authorization") token: String,
        @Body request: BackendBusScheduleUpsertRequest
    ): Map<String, Any?>

    // Notifications
    @GET("api/v1/notifications/me")
    suspend fun getMyNotifications(
        @Header("Authorization") token: String
    ): BackendMyNotificationsResponse

    @PUT("api/v1/notifications/{notification_id}/read")
    suspend fun markNotificationRead(
        @Header("Authorization") token: String,
        @Path("notification_id") notificationId: String
    ): BackendGenericStatusResponse

    @POST("api/v1/notifications/mark-all-read")
    suspend fun markAllNotificationsRead(
        @Header("Authorization") token: String
    ): BackendGenericStatusResponse

    @DELETE("api/v1/notifications/clear")
    suspend fun clearMyNotifications(
        @Header("Authorization") token: String
    ): BackendGenericStatusResponse

    // Community
    @GET("api/v1/community/posts")
    suspend fun listCommunityPosts(
        @Query("destination") destination: String? = null,
        @Query("hashtag") hashtag: String? = null,
        @Query("search") search: String? = null,
        @Query("current_user_id") currentUserId: String? = null
    ): BackendCommunityFeedResponse

    @POST("api/v1/community/posts")
    suspend fun createCommunityPost(
        @Header("Authorization") token: String,
        @Body request: BackendPostCreateRequest
    ): BackendPostCreateResponse

    @POST("api/v1/community/posts/{post_id}/like")
    suspend fun toggleCommunityLike(
        @Header("Authorization") token: String,
        @Path("post_id") postId: String
    ): BackendToggleLikeResponse

    @GET("api/v1/community/posts/{post_id}/comments")
    suspend fun listCommunityComments(
        @Path("post_id") postId: String
    ): BackendCommentsListResponse

    @POST("api/v1/community/posts/{post_id}/comments")
    suspend fun addCommunityComment(
        @Header("Authorization") token: String,
        @Path("post_id") postId: String,
        @Body request: BackendCommentCreateRequest
    ): BackendCommentCreateResponse

    @POST("api/v1/community/follow/{target_user_id}")
    suspend fun toggleFollowUser(
        @Header("Authorization") token: String,
        @Path("target_user_id") targetUserId: String
    ): BackendFollowResponse

    @GET("api/v1/community/users/{user_id}/profile")
    suspend fun getUserCommunityProfile(
        @Path("user_id") userId: String,
        @Query("viewer_id") viewerId: String? = null
    ): BackendCommunityUserProfileResponse

    @POST("api/v1/community/report")
    suspend fun reportCommunityContent(
        @Header("Authorization") token: String,
        @Body request: BackendReportRequest
    ): BackendGenericStatusResponse

    @POST("api/v1/community/block")
    suspend fun blockCommunityUser(
        @Header("Authorization") token: String,
        @Body request: BackendBlockRequest
    ): BackendGenericStatusResponse

    @GET("api/v1/community/announcements")
    suspend fun listCommunityAnnouncements(): BackendCommunityAnnouncementsResponse

    // Direct Chat & Group Trips
    @GET("api/v1/chat/users/search")
    suspend fun searchChatUsers(
        @Header("Authorization") token: String,
        @Query("q") query: String = ""
    ): BackendChatUsersSearchResponse

    @GET("api/v1/chat/conversations")
    suspend fun listConversations(
        @Header("Authorization") token: String
    ): BackendConversationsResponse

    @GET("api/v1/chat/conversations/{conversation_id}/messages")
    suspend fun getConversationMessages(
        @Header("Authorization") token: String,
        @Path("conversation_id") conversationId: String
    ): BackendConversationMessagesResponse

    @POST("api/v1/chat/messages")
    suspend fun sendChatMessage(
        @Header("Authorization") token: String,
        @Body request: BackendSendMessageRequest
    ): BackendSendMessageResponse

    @GET("api/v1/chat/group-trips/{package_id}")
    suspend fun getGroupTripCommunity(
        @Header("Authorization") token: String,
        @Path("package_id") packageId: String
    ): BackendGroupTripResponse

    @POST("api/v1/chat/group-trips/{package_id}/messages")
    suspend fun postGroupTripMessage(
        @Header("Authorization") token: String,
        @Path("package_id") packageId: String,
        @Body request: BackendGroupTripPostRequest
    ): BackendGroupTripPostResponse

    // Support
    @GET("api/v1/support/threads")
    suspend fun listSupportThreads(
        @Header("Authorization") token: String,
        @Query("status_filter") statusFilter: String? = null
    ): BackendSupportThreadsListResponse

    @GET("api/v1/support/threads/{thread_id}")
    suspend fun getSupportThreadDetail(
        @Header("Authorization") token: String,
        @Path("thread_id") threadId: String
    ): BackendSupportThreadDetailResponse

    @POST("api/v1/support/threads")
    suspend fun createSupportThread(
        @Header("Authorization") token: String,
        @Body request: BackendSupportThreadCreateRequest
    ): BackendSupportThreadCreateResponse

    @POST("api/v1/support/threads/{thread_id}/reply")
    suspend fun replySupportThread(
        @Header("Authorization") token: String,
        @Path("thread_id") threadId: String,
        @Body request: BackendSupportReplyRequest
    ): BackendSupportReplyResponse

    @PUT("api/v1/support/threads/{thread_id}/status")
    suspend fun updateSupportThreadStatus(
        @Header("Authorization") token: String,
        @Path("thread_id") threadId: String,
        @Body request: BackendSupportStatusUpdateRequest
    ): BackendGenericStatusResponse

    // Operators
    @GET("api/v1/operators/me/profile")
    suspend fun getOperatorProfile(
        @Header("Authorization") token: String
    ): BackendOperatorProfileDto

    @GET("api/v1/operators/me/bookings")
    suspend fun getOperatorBookings(
        @Header("Authorization") token: String
    ): List<BackendBookingRecord>

    @POST("api/v1/operators/me/bookings/{booking_id}/action")
    suspend fun performOperatorBookingAction(
        @Header("Authorization") token: String,
        @Path("booking_id") bookingId: String,
        @Body request: BackendOperatorBookingActionRequest
    ): BackendOperatorBookingActionResponse

    @GET("api/v1/operators/me/settlements")
    suspend fun getOperatorSettlements(
        @Header("Authorization") token: String
    ): BackendOperatorSettlementsDto

    // Admin holiday package operations
    @GET("api/v1/admin/package-operations/packages/{package_id}/services")
    suspend fun getPackageOperationsServices(@Header("Authorization") token:String,@Path("package_id") packageId:String,@Query("departure_date") departureDate:String):BackendPackageServicesResponse
    @POST("api/v1/admin/package-operations/packages/{package_id}/services")
    suspend fun createPackageOperationsService(@Header("Authorization") token:String,@Path("package_id") packageId:String,@Body request:BackendPackageServiceRequest):BackendPackageServiceMutationResponse
    @PATCH("api/v1/admin/package-operations/services/{service_id}")
    suspend fun updatePackageOperationsService(@Header("Authorization") token:String,@Path("service_id") serviceId:String,@Body request:Map<String,@JvmSuppressWildcards Any?>):BackendPackageServiceMutationResponse
    @GET("api/v1/admin/package-operations/packages/{package_id}/booking-config")
    suspend fun getPackageOperationsBookingConfig(@Header("Authorization") token:String,@Path("package_id") packageId:String):BackendPackageBookingConfigResponse
    @PUT("api/v1/admin/package-operations/packages/{package_id}/booking-config")
    suspend fun updatePackageOperationsBookingConfig(@Header("Authorization") token:String,@Path("package_id") packageId:String,@Body request:Map<String,@JvmSuppressWildcards Any?>):Map<String,Any?>
    @GET("api/v1/admin/package-operations/packages/{package_id}/readiness")
    suspend fun getPackageOperationsReadiness(@Header("Authorization") token:String,@Path("package_id") packageId:String):BackendPackageReadinessResponse

    // Admin
    @GET("api/v1/admin/bookings")
    suspend fun listAdminBookings(
        @Header("Authorization") token: String,
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0
    ): List<BackendBookingRecord>

    @GET("api/v1/admin/users")
    suspend fun listAdminUsers(
        @Header("Authorization") token: String
    ): List<BackendAdminUserDto>

    @POST("api/v1/admin/users/{user_id}/status")
    suspend fun updateAdminUserStatus(
        @Header("Authorization") token: String,
        @Path("user_id") userId: String,
        @Body request: BackendAdminStatusUpdateRequest
    ): BackendGenericStatusResponse

    @POST("api/v1/admin/users/{user_id}/allot-coins")
    suspend fun adminAllotCoins(
        @Header("Authorization") token: String,
        @Path("user_id") userId: String,
        @Body request: BackendAdminAllotCoinsRequest
    ): BackendGenericStatusResponse

    @POST("api/v1/admin/users/{user_id}/allot-wallet")
    suspend fun adminAllotWallet(
        @Header("Authorization") token: String,
        @Path("user_id") userId: String,
        @Body request: BackendAdminAllotWalletRequest
    ): BackendGenericStatusResponse

    @GET("api/v1/admin/operators")
    suspend fun listAdminOperators(
        @Header("Authorization") token: String
    ): List<BackendOperatorProfileDto>

    @POST("api/v1/admin/operators")
    suspend fun createAdminOperator(
        @Header("Authorization") token: String,
        @Body request: BackendAdminCreateOperatorRequest
    ): BackendAdminCreateOperatorResponse

    @POST("api/v1/admin/operators/{operator_id}/status")
    suspend fun updateAdminOperatorStatus(
        @Header("Authorization") token: String,
        @Path("operator_id") operatorId: String,
        @Body request: BackendAdminStatusUpdateRequest
    ): BackendGenericStatusResponse

    @GET("api/v1/admin/reports")
    suspend fun getAdminReports(
        @Header("Authorization") token: String
    ): BackendAdminReportsResponse

    @GET("api/v1/admin/membership-stats")
    suspend fun getAdminMembershipStats(
        @Header("Authorization") token: String
    ): BackendAdminMembershipStatsResponse

    @PUT("api/v1/admin/membership-plans/{plan_id}")
    suspend fun updateAdminMembershipPlan(
        @Header("Authorization") token: String,
        @Path("plan_id") planId: String,
        @Body request: BackendAdminMembershipPlanUpdateRequest
    ): Map<String, Any?>

    @GET("api/v1/admin/community/reports")
    suspend fun getAdminCommunityReports(
        @Header("Authorization") token: String
    ): BackendAdminCommunityReportsResponse

    @POST("api/v1/admin/community/posts/{post_id}/moderate")
    suspend fun moderateCommunityPost(
        @Header("Authorization") token: String,
        @Path("post_id") postId: String,
        @Body request: BackendCommunityModerationRequest
    ): BackendGenericStatusResponse

    @GET("api/v1/admin/status")
    suspend fun getAdminStatus(
        @Header("Authorization") token: String
    ): BackendAdminStatusResponse

    @GET("api/v1/admin/usage")
    suspend fun getAdminUsage(
        @Header("Authorization") token: String
    ): BackendAdminUsageResponse

    @POST("api/v1/admin/usage/reset")
    suspend fun resetAdminUsage(
        @Header("Authorization") token: String
    ): BackendGenericStatusResponse

    @POST("api/v1/admin/cache/clear")
    suspend fun clearAdminCache(
        @Header("Authorization") token: String
    ): BackendGenericStatusResponse

    @GET("api/v1/admin/settings")
    suspend fun getAdminSettings(
        @Header("Authorization") token: String
    ): BackendPlatformSettingsResponse

    @PUT("api/v1/admin/settings")
    suspend fun updateAdminSettings(
        @Header("Authorization") token: String,
        @Body request: BackendPlatformSettingsDto
    ): BackendPlatformSettingsResponse

    @PUT("api/v1/admin/free-itineraries")
    suspend fun updateFreeItineraries(
        @Header("Authorization") token: String,
        @Body request: BackendFreeItinerariesRequest
    ): Map<String, Any?>

    @POST("api/v1/admin/memberships/grant")
    suspend fun grantAdminMembership(
        @Header("Authorization") token: String,
        @Body request: BackendAdminGrantMembershipRequest
    ): Map<String, Any?>

    @POST("api/v1/admin/memberships/{user_id}/cancel")
    suspend fun cancelAdminMembership(
        @Header("Authorization") token: String,
        @Path("user_id") userId: String,
        @Body request: BackendAdminCancelMembershipRequest
    ): BackendGenericStatusResponse

    @POST("api/v1/admin/credits/adjust")
    suspend fun adjustAdminCredits(
        @Header("Authorization") token: String,
        @Body request: BackendAdminCreditAdjustRequest
    ): BackendAdminCreditAdjustResponse

    @GET("api/v1/admin/credits/ledger")
    suspend fun getAdminCreditsLedger(
        @Header("Authorization") token: String,
        @Query("user_id") userId: String? = null,
        @Query("limit") limit: Int = 100
    ): BackendAdminCreditsLedgerResponse

    // Knowledge Base & PostgreSQL RAG Manager
    @GET("api/v1/knowledge/documents")
    suspend fun listKnowledgeDocuments(
        @Header("Authorization") token: String,
        @Query("limit") limit: Int = 100
    ): BackendKnowledgeListResponse

    @POST("api/v1/knowledge/documents")
    suspend fun upsertKnowledgeDocument(
        @Header("Authorization") token: String,
        @Body request: BackendKnowledgeUpsertRequest
    ): BackendKnowledgeUpsertResponse

    @DELETE("api/v1/knowledge/documents/{doc_id}")
    suspend fun deleteKnowledgeDocument(
        @Header("Authorization") token: String,
        @Path("doc_id") docId: String
    ): BackendGenericStatusResponse

    @POST("api/v1/knowledge/reindex")
    suspend fun reindexKnowledgeBase(
        @Header("Authorization") token: String
    ): BackendKnowledgeReindexResponse

    @GET("api/v1/knowledge/rag-preview")
    suspend fun previewKnowledgeRag(
        @Header("Authorization") token: String,
        @Query("q") query: String,
        @Query("destination") destination: String? = null,
        @Query("limit") limit: Int = 5
    ): BackendRagPreviewResponse

    @PUT("api/v1/knowledge/documents/{doc_id}/status")
    suspend fun updateKnowledgeStatus(
        @Header("Authorization") token: String,
        @Path("doc_id") docId: String,
        @Body request: BackendKnowledgeStatusRequest
    ): BackendGenericStatusResponse

    // Trip Expense Tracker & Split Calculator
    @GET("api/v1/expenses")
    suspend fun listTripExpenses(
        @Header("Authorization") token: String,
        @Query("trip_id") tripId: String? = null,
        @Query("category") category: String? = null
    ): BackendTripExpensesListResponse

    @POST("api/v1/expenses")
    suspend fun createTripExpense(
        @Header("Authorization") token: String,
        @Body request: BackendTripExpenseCreateRequest
    ): BackendTripExpenseSingleResponse

    @PUT("api/v1/expenses/{expense_id}/splits/{split_id}/settle")
    suspend fun settleTripExpenseSplit(
        @Header("Authorization") token: String,
        @Path("expense_id") expenseId: String,
        @Path("split_id") splitId: String,
        @Body request: BackendSettleSplitRequest
    ): BackendTripExpenseSingleResponse

    @DELETE("api/v1/expenses/{expense_id}")
    suspend fun deleteTripExpense(
        @Header("Authorization") token: String,
        @Path("expense_id") expenseId: String
    ): BackendGenericStatusResponse

    // Media Assets (Role-Based Upload & Approval Governance)
    @Multipart
    @POST("api/v1/media/upload")
    suspend fun uploadMedia(
        @Header("Authorization") token: String,
        @Part file: MultipartBody.Part,
        @Part("folder") folder: RequestBody,
        @Part("listing_id") listingId: RequestBody? = null
    ): BackendMediaUploadResponse

    @Multipart
    @POST("api/v1/media/profile-photo")
    suspend fun uploadProfilePhoto(
        @Header("Authorization") token: String,
        @Part file: MultipartBody.Part
    ): BackendProfilePhotoResponse

    @DELETE("api/v1/media/profile-photo")
    suspend fun removeProfilePhoto(
        @Header("Authorization") token: String
    ): BackendProfilePhotoResponse

    @GET("api/v1/media/assets")
    suspend fun listMediaAssets(
        @Header("Authorization") token: String? = null,
        @Query("folder") folder: String? = null,
        @Query("approval_status") approvalStatus: String? = null,
        @Query("listing_id") listingId: String? = null
    ): BackendMediaListResponse

    @POST("api/v1/media/assets/{asset_id}/approval")
    suspend fun reviewMediaAssetApproval(
        @Header("Authorization") token: String,
        @Path("asset_id") assetId: String,
        @Body request: BackendMediaApprovalRequest
    ): BackendGenericStatusResponse

    @DELETE("api/v1/media/{asset_id}")
    suspend fun deleteMediaAsset(
        @Header("Authorization") token: String,
        @Path("asset_id") assetId: String
    ): Map<String, Any>

    @POST("api/v1/media/signature")
    suspend fun getUploadSignature(
        @Header("Authorization") token: String,
        @Body request: BackendMediaSignatureRequest
    ): BackendMediaSignatureResponse

    @POST("api/v1/media/record")
    suspend fun recordUploadedMedia(
        @Header("Authorization") token: String,
        @Body request: BackendMediaRecordRequest
    ): BackendMediaRecordResponse

    // Destinations Status & Safe Dependency-Checked Delete
    @PATCH("api/v1/destinations/{dest_id}/status")
    suspend fun updateDestinationStatus(
        @Header("Authorization") token: String,
        @Path("dest_id") destId: String,
        @Body request: BackendStatusPatchRequest
    ): Map<String, @JvmSuppressWildcards Any?>

    @DELETE("api/v1/destinations/{dest_id}")
    suspend fun deleteDestination(
        @Header("Authorization") token: String,
        @Path("dest_id") destId: String
    ): BackendGenericStatusResponse

    // Admin & Published Itineraries
    @GET("api/v1/itineraries")
    suspend fun listItineraries(
        @Query("destination_id") destinationId: String? = null,
        @Query("destination_name") destinationName: String? = null,
        @Query("status") status: String? = null
    ): BackendItinerariesListResponse

    @POST("api/v1/itineraries")
    suspend fun createItinerary(
        @Header("Authorization") token: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>
    ): Map<String, @JvmSuppressWildcards Any?>

    @PATCH("api/v1/itineraries/{itinerary_id}/status")
    suspend fun updateItineraryStatus(
        @Header("Authorization") token: String,
        @Path("itinerary_id") itineraryId: String,
        @Body request: BackendStatusPatchRequest
    ): BackendGenericStatusResponse

    @DELETE("api/v1/itineraries/{itinerary_id}")
    suspend fun deleteItinerary(
        @Header("Authorization") token: String,
        @Path("itinerary_id") itineraryId: String
    ): BackendGenericStatusResponse

    // DB-Backed App Branding & Inventory Approvals
    @GET("api/v1/admin/branding/public")
    suspend fun getPublicBranding(): BackendBrandingResponse

    @PUT("api/v1/admin/branding")
    suspend fun updateAdminBranding(
        @Header("Authorization") token: String,
        @Body request: BackendBrandingDto
    ): BackendBrandingResponse

    @POST("api/v1/admin/stays/{stay_id}/approval")
    suspend fun reviewOperatorStayApproval(
        @Header("Authorization") token: String,
        @Path("stay_id") stayId: String,
        @Body request: BackendApprovalActionRequest
    ): BackendGenericStatusResponse

    @POST("api/v1/admin/buses/{schedule_id}/approval")
    suspend fun reviewOperatorBusApproval(
        @Header("Authorization") token: String,
        @Path("schedule_id") scheduleId: String,
        @Body request: BackendApprovalActionRequest
    ): BackendGenericStatusResponse

    // Excel Import/Export CMS
    @GET("api/v1/excel/modules")
    suspend fun getExcelModules(
        @Header("Authorization") token: String
    ): BackendExcelModulesResponse

    @GET("api/v1/excel/history")
    suspend fun getExcelImportHistory(
        @Header("Authorization") token: String,
        @Query("limit") limit: Int = 50
    ): BackendExcelHistoryResponse

    // Knowledge Upload, Toggle & Reprocess
    @POST("api/v1/knowledge/upload")
    suspend fun uploadKnowledgeDocument(
        @Header("Authorization") token: String,
        @Body request: BackendKnowledgeUploadRequest
    ): Map<String, @JvmSuppressWildcards Any?>

    @PUT("api/v1/knowledge/documents/{doc_id}/toggle")
    suspend fun toggleKnowledgeDocument(
        @Header("Authorization") token: String,
        @Path("doc_id") docId: String,
        @Body request: BackendKnowledgeToggleRequest
    ): Map<String, @JvmSuppressWildcards Any?>

    @POST("api/v1/knowledge/documents/{doc_id}/reprocess")
    suspend fun reprocessKnowledgeDocument(
        @Header("Authorization") token: String,
        @Path("doc_id") docId: String,
        @Body request: BackendKnowledgeReprocessRequest
    ): Map<String, @JvmSuppressWildcards Any?>

    // Operator Inventory, Availability, Operational Notes & Reports
    @GET("api/v1/operators/me/inventory")
    suspend fun getOperatorInventory(
        @Header("Authorization") token: String
    ): BackendOperatorInventoryResponse

    @PATCH("api/v1/operators/me/stays/{stay_id}/availability")
    suspend fun updateOperatorStayAvailability(
        @Header("Authorization") token: String,
        @Path("stay_id") stayId: String,
        @Body request: BackendAvailabilityPatchRequest
    ): BackendGenericStatusResponse

    @PATCH("api/v1/operators/me/buses/{schedule_id}/availability")
    suspend fun updateOperatorBusAvailability(
        @Header("Authorization") token: String,
        @Path("schedule_id") scheduleId: String,
        @Body request: BackendAvailabilityPatchRequest
    ): BackendGenericStatusResponse

    @PATCH("api/v1/operators/me/bookings/{booking_id}/notes")
    suspend fun updateOperatorBookingNotes(
        @Header("Authorization") token: String,
        @Path("booking_id") bookingId: String,
        @Body request: BackendBookingNotesPatchRequest
    ): BackendGenericStatusResponse

    @GET("api/v1/operators/me/reports")
    suspend fun getOperatorReports(
        @Header("Authorization") token: String
    ): BackendOperatorReportsResponse

    // Push Notification FCM Token Lifecycle
    @POST("api/v1/notifications/register-token")
    suspend fun registerNotificationToken(
        @Header("Authorization") token: String,
        @Body request: BackendRegisterFcmTokenRequest
    ): BackendGenericStatusResponse

    @POST("api/v1/notifications/refresh-token")
    suspend fun refreshNotificationToken(
        @Header("Authorization") token: String,
        @Body request: BackendRegisterFcmTokenRequest
    ): BackendGenericStatusResponse

    @POST("api/v1/notifications/unregister-token")
    suspend fun unregisterNotificationToken(
        @Header("Authorization") token: String,
        @Body request: BackendUnregisterFcmTokenRequest
    ): BackendGenericStatusResponse

    @GET("api/v1/notifications/devices")
    suspend fun listNotificationDevices(
        @Header("Authorization") token: String
    ): BackendFcmDevicesListResponse

    // Private Operational Storage (Firebase Storage via FastAPI JWT + RBAC)
    @GET("api/v1/storage/status")
    suspend fun getPrivateStorageStatus(
        @Header("Authorization") token: String
    ): BackendPrivateStorageStatusResponse

    @Multipart
    @POST("api/v1/storage/upload")
    suspend fun uploadPrivateDocument(
        @Header("Authorization") token: String,
        @Part file: MultipartBody.Part,
        @Part("category") category: RequestBody,
        @Part("booking_id") bookingId: RequestBody? = null,
        @Part("support_thread_id") supportThreadId: RequestBody? = null,
        @Part("operator_id") operatorId: RequestBody? = null
    ): BackendPrivateStorageUploadResponse

    @GET("api/v1/storage/files")
    suspend fun listPrivateDocuments(
        @Header("Authorization") token: String,
        @Query("category") category: String? = null,
        @Query("booking_id") bookingId: String? = null,
        @Query("support_thread_id") supportThreadId: String? = null,
        @Query("limit") limit: Int = 50
    ): BackendPrivateStorageListResponse

    @GET("api/v1/storage/files/{file_id}")
    suspend fun getPrivateDocumentMetadata(
        @Header("Authorization") token: String,
        @Path("file_id") fileId: String
    ): BackendPrivateStorageUploadResponse

    @GET("api/v1/storage/files/{file_id}/download-url")
    suspend fun getPrivateDocumentDownloadUrl(
        @Header("Authorization") token: String,
        @Path("file_id") fileId: String,
        @Query("expires_in") expiresIn: Int? = null
    ): BackendPrivateStorageDownloadUrlResponse

    @DELETE("api/v1/storage/files/{file_id}")
    suspend fun deletePrivateDocument(
        @Header("Authorization") token: String,
        @Path("file_id") fileId: String
    ): BackendGenericStatusResponse

    // Direct APK Distribution Metadata
    @GET("api/v1/app/apk-metadata")
    suspend fun getApkDistributionMetadata(): BackendApkMetadataResponse

    // Authoritative Refunds Lifecycle
    @POST("api/v1/payments/refunds/request")
    suspend fun requestRefund(
        @Header("Authorization") token: String,
        @Body request: BackendRefundRequestPayload
    ): BackendRefundActionResponse

    @GET("api/v1/payments/refunds")
    suspend fun listRefunds(
        @Header("Authorization") token: String,
        @Query("status") status: String? = null
    ): BackendRefundsListResponse

    @POST("api/v1/payments/refunds/{refund_id}/process")
    suspend fun processRefund(
        @Header("Authorization") token: String,
        @Path("refund_id") refundId: String,
        @Body request: BackendRefundProcessPayload
    ): BackendRefundActionResponse
}

data class BackendRegisterFcmTokenRequest(
    val user_id: String,
    val fcm_token: String,
    val device_type: String = "ANDROID",
    val device_id: String? = null
)

data class BackendUnregisterFcmTokenRequest(
    val user_id: String,
    val fcm_token: String? = null,
    val device_id: String? = null
)

data class BackendFcmDeviceDto(
    val id: String = "",
    val device_id: String = "",
    val device_type: String = "ANDROID",
    val platform: String = "ANDROID",
    val token_fingerprint: String = "",
    val is_active: Boolean = true,
    val updated_at: Double = 0.0
)

data class BackendFcmDevicesListResponse(
    val status: String = "",
    val user_id: String = "",
    val devices: List<BackendFcmDeviceDto> = emptyList(),
    val count: Int = 0
)

data class BackendPrivateStorageFileDto(
    val id: String = "",
    val object_path: String = "",
    val bucket: String = "",
    val category: String = "",
    val owner_user_id: String = "",
    val operator_id: String = "",
    val booking_id: String = "",
    val support_thread_id: String = "",
    val filename: String = "",
    val content_type: String = "",
    val size_bytes: Int = 0,
    val sha256: String = "",
    val storage_provider: String = "FIREBASE_STORAGE",
    val visibility: String = "PRIVATE",
    val created_at: Double = 0.0
)

data class BackendPrivateStorageStatusDto(
    val provider: String = "FIREBASE_STORAGE",
    val bucket: String = "",
    val configured: Boolean = false,
    val public_media_provider: String = "CLOUDINARY",
    val signed_url_ttl_seconds: Int = 300,
    val max_file_bytes: Int = 15728640
)

data class BackendPrivateStorageStatusResponse(
    val status: String = "",
    val storage: BackendPrivateStorageStatusDto? = null
)

data class BackendPrivateStorageUploadResponse(
    val status: String = "",
    val file: BackendPrivateStorageFileDto? = null
)

data class BackendPrivateStorageListResponse(
    val status: String = "",
    val files: List<BackendPrivateStorageFileDto> = emptyList(),
    val count: Int = 0
)

data class BackendPrivateStorageDownloadUrlResponse(
    val status: String = "",
    val file_id: String = "",
    val filename: String = "",
    val content_type: String = "",
    val size_bytes: Int = 0,
    val visibility: String = "PRIVATE",
    val delivery_mode: String = "",
    val download_url: String = "",
    val expires_in_seconds: Int = 300,
    val expires_at: Double = 0.0
)

data class BackendApkMetadataResponse(
    val package_name: String = "",
    val version_name: String = "",
    val version_code: Int = 0,
    val release_ready: Boolean = false,
    val signing_status: String = "",
    val build_type: String = "",
    val found: Boolean = false,
    val size_bytes: Long = 0L,
    val size_text: String = "",
    val sha256: String = "",
    val download_url: String? = null,
    val debug_download_url: String? = null
)

data class BackendRefundRequestPayload(
    val booking_id: String,
    val reason: String,
    val amount_inr: Int? = null
)

data class BackendRefundProcessPayload(
    val decision: String,
    val gateway_refund_id: String? = null,
    val admin_notes: String? = null
)

data class BackendRefundDto(
    val id: String = "",
    val booking_id: String = "",
    val user_id: String = "",
    val payment_transaction_id: String = "",
    val payment_method: String = "",
    val amount_inr: Int = 0,
    val reason: String = "",
    val status: String = "",
    val gateway_refund_id: String = "",
    val requested_by: String = "",
    val processed_by: String = "",
    val admin_notes: String = "",
    val created_at: Double = 0.0,
    val updated_at: Double = 0.0,
    val processed_at: Double? = null
)

data class BackendRefundsListResponse(
    val status: String = "",
    val refunds: List<BackendRefundDto> = emptyList()
)

data class BackendRefundActionResponse(
    val status: String = "",
    val refund_id: String = "",
    val booking_id: String = "",
    val booking_status: String = "",
    val gateway_refund_id: String? = null,
    val refund: BackendRefundDto? = null
)

data class BackendSupportedUpiAppDto(
    val code: String = "",
    val name: String = "",
    val `package`: String = "",
    val enabled: Boolean = true
)

data class BackendActiveUpiConfigResponse(
    val status: String = "SUCCESS",
    val upi_id: String = "roamingiq@dbs",
    val merchant_vpa: String = "roamingiq@dbs",
    val payee_name: String = "AKASH NANDKUMAR WANVE",
    val bank_name: String = "DBS Bank",
    val account_mode: String = "MERCHANT",
    val configuration_status: String = "ACTIVE",
    val verification_status: String = "VERIFIED",
    val live_payments_enabled: Boolean = false,
    val observer_enabled: Boolean = false,
    val automatic_payment_approval: Boolean = false,
    val whitelisted_bank_packages: List<String> = emptyList(),
    val supported_apps: List<BackendSupportedUpiAppDto> = emptyList(),
    val message: String? = null
)

data class BackendAdminUpiConfigUpdateRequest(
    val upi_id: String,
    val payee_name: String,
    val bank_name: String = "DBS Bank",
    val account_mode: String = "MERCHANT",
    val live_payments_enabled: Boolean = false,
    val observer_enabled: Boolean = false,
    val automatic_payment_approval: Boolean = false,
    val whitelisted_bank_packages: List<String>? = null,
    val supported_apps: List<BackendSupportedUpiAppDto>? = null,
    val reauth_confirmed: Boolean = true
)

data class BackendObserverDeviceRegisterRequest(
    val device_id: String,
    val device_name: String = "Merchant Android Observer",
    val app_version: String = "2.8.0",
    val notification_listener_granted: Boolean = true
)

data class BackendObserverDeviceDto(
    val device_id: String = "",
    val device_name: String = "Merchant Android Observer",
    val app_version: String = "2.8.0",
    val notification_listener_granted: Boolean = true,
    val registered_by: String = "",
    val last_heartbeat_at: Double = 0.0,
    val revoked: Boolean = false,
    val status: String = "ONLINE"
)

data class BackendObserverDeviceRegisterResponse(
    val status: String = "SUCCESS",
    val device: BackendObserverDeviceDto? = null
)

data class BackendObserverCreditIngestRequest(
    val device_id: String,
    val bank_package: String,
    val notification_title: String = "",
    val notification_text: String,
    val amount_inr: Int? = null,
    val utr_number: String = "",
    val observed_at: Double? = null
)

data class BackendObserverObservationDto(
    val observation_id: String = "",
    val device_id: String = "",
    val bank_package: String = "",
    val amount_inr: Int = 0,
    val utr_number: String = "",
    val sanitized_text: String = "",
    val observed_at: Double = 0.0,
    val ingested_at: Double = 0.0,
    val match_type: String = "NO_MATCH",
    val confidence: String = "NONE",
    val matched_payment_id: String? = null,
    val matched_booking_id: String? = null,
    val candidate_payment_ids: List<String> = emptyList(),
    val duplicate_alert: Boolean = false,
    val requires_admin_verification: Boolean = true
)

data class BackendObserverCreditIngestResponse(
    val status: String = "SUCCESS",
    val match_type: String = "NO_MATCH",
    val confidence: String = "NONE",
    val matched_payment_id: String? = null,
    val matched_booking_id: String? = null,
    val requires_admin_verification: Boolean = true,
    val observation: BackendObserverObservationDto? = null,
    val message: String? = null,
    val reason: String? = null
)

data class BackendAdminObserverObservationsResponse(
    val status: String = "SUCCESS",
    val active_upi_id: String = "roamingiq@dbs",
    val payee_name: String = "AKASH NANDKUMAR WANVE",
    val bank_name: String = "DBS Bank",
    val observer_enabled: Boolean = false,
    val automatic_payment_approval: Boolean = false,
    val devices: List<BackendObserverDeviceDto> = emptyList(),
    val observations: List<BackendObserverObservationDto> = emptyList(),
    val unmatched_credits: List<BackendObserverObservationDto> = emptyList(),
    val duplicate_alerts: List<BackendObserverObservationDto> = emptyList()
)

class BackendUnavailableException(message: String, cause: Throwable? = null) : java.io.IOException(message, cause)

data class BackendUrlValidationResult(
    val isValid: Boolean,
    val normalizedUrl: String = "",
    val errorMessage: String = ""
)

data class BackendHealthCheckResult(
    val environment: AppEnvironment,
    val configuredUrl: String,
    val isConfigured: Boolean,
    val isHttps: Boolean,
    val dnsResolved: Boolean,
    val resolvedHostIp: String?,
    val reachable: Boolean,
    val httpStatusCode: Int?,
    val statusMessage: String
) {
    val summaryMessage: String get() = statusMessage
}

object BackendClient {
    const val DEFAULT_PRODUCTION_URL = "https://roamingiq-backend-824410808428.asia-south1.run.app"
    private const val INVALID_TYPO_PROD_HOST = "roamingiq-backend-82441088428.asia-south1.run.app"
    private const val PREFS_GATEWAY = "roamingiq_backend_gateway_prefs"
    private const val KEY_PROD_URL = "gateway_url_production"
    private const val KEY_PREVIEW_URL = "gateway_url_preview"
    private const val INTERNAL_UNCONFIGURED_SENTINEL = "https://unconfigured.roamingiq.invalid/"

    private val SECRET_DB_PREFIXES = listOf("postgres://", "postgresql://", "mongodb://", "mysql://", "redis://")
    private val SECRET_TOKEN_PREFIXES = listOf("sk_", "pk_", "rk_", "rzp_", "whsec_", "cf_", "ghp_", "xoxb-")
    private val PLACEHOLDER_HOST_MARKERS = listOf(".invalid", ".example", "example.com", "example.org", "example.net", "your-subdomain", "your-worker", "<", ">")
    private val LOOPBACK_HOSTS = setOf("127.0.0.1", "localhost", "10.0.2.2")

    val PRODUCTION_BASE_URL: String
        get() = getConfiguredBaseUrl(AppEnvironment.PRODUCTION)

    val PREVIEW_BASE_URL: String
        get() = getConfiguredBaseUrl(AppEnvironment.PREVIEW)

    @Volatile
    private var appContext: android.content.Context? = null

    @Volatile
    private var runtimeProdUrlOverride: String = ""

    @Volatile
    private var runtimePreviewUrlOverride: String = ""

    @Volatile
    private var runtimeProdValidationError: String = ""

    @Volatile
    private var runtimePreviewValidationError: String = ""

    @Volatile
    private var lastGetApiValidationError: String = ""

    private val verifiedHealthByEnv =
        java.util.concurrent.ConcurrentHashMap<AppEnvironment, Pair<String, BackendHealthCheckResult>>()

    private val healthProbeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlightHealthProbes =
        java.util.concurrent.ConcurrentHashMap<Pair<AppEnvironment, String>, Deferred<BackendHealthCheckResult>>()

    private val _gatewayHealthSnapshotFlow =
        MutableStateFlow<Map<AppEnvironment, Pair<String, BackendHealthCheckResult>>>(emptyMap())
    val gatewayHealthSnapshotFlow: StateFlow<Map<AppEnvironment, Pair<String, BackendHealthCheckResult>>> =
        _gatewayHealthSnapshotFlow.asStateFlow()

    private val _gatewayConfigVersionFlow = MutableStateFlow(0)
    val gatewayConfigVersionFlow: StateFlow<Int> = _gatewayConfigVersionFlow.asStateFlow()

    private fun publishHealthSnapshot() {
        _gatewayHealthSnapshotFlow.value = verifiedHealthByEnv.toMap()
    }

    private fun bumpConfigVersion() {
        _gatewayConfigVersionFlow.value = _gatewayConfigVersionFlow.value + 1
    }

    @Volatile
    var authTokenProvider: (() -> String?)? = null

    fun getRemoteHealthStatus(env: AppEnvironment = RoamingRepository.activeEnvironment): BackendHealthCheckResult? {
        val currentUrl = getConfiguredBaseUrl(env)
        if (currentUrl.isBlank()) return null
        val entry = verifiedHealthByEnv[env] ?: return null
        return if (entry.first == currentUrl) entry.second else null
    }

    fun isRemoteGatewayHealthy(env: AppEnvironment = RoamingRepository.activeEnvironment): Boolean {
        return getRemoteHealthStatus(env)?.reachable == true
    }

    private fun redactSecretLikeTokens(raw: String): String {
        if (raw.isBlank()) return raw
        return raw
            .replace(Regex("AIza[A-Za-z0-9_-]{6,}"), "AIza...[REDACTED]")
            .replace(Regex("(?i)Bearer\\s+[A-Za-z0-9._-]+"), "Bearer [REDACTED]")
            .replace(Regex("eyJ[A-Za-z0-9_-]{6,}\\.[A-Za-z0-9_-]{4,}(\\.[A-Za-z0-9_-]*)?"), "eyJ...[REDACTED]")
            .replace(Regex("(?i)(?:postgres|postgresql|mongodb|mysql|redis)://[^\\s]+"), "[DB_URI_REDACTED]")
            .replace(Regex("(?i)\\b(?:sk|pk|rk|rzp|whsec|cf|ghp)_[A-Za-z0-9_-]{6,}"), "[TOKEN_REDACTED]")
    }

    fun init(context: android.content.Context) {
        val ctx = context.applicationContext
        appContext = ctx
        try {
            val prefs = ctx.getSharedPreferences(PREFS_GATEWAY, android.content.Context.MODE_PRIVATE)
            val savedProd = prefs.getString(KEY_PROD_URL, "")?.trim().orEmpty()
            if (savedProd.isNotBlank()) {
                val check = validateBackendUrl(savedProd, AppEnvironment.PRODUCTION, allowBlank = false)
                val savedHost = try { java.net.URI(check.normalizedUrl).host?.lowercase().orEmpty() } catch (_: Exception) { "" }
                if (check.isValid && savedHost != INVALID_TYPO_PROD_HOST) {
                    runtimeProdUrlOverride = check.normalizedUrl
                    runtimeProdValidationError = ""
                } else {
                    runtimeProdUrlOverride = ""
                    runtimeProdValidationError = ""
                    prefs.edit().remove(KEY_PROD_URL).apply()
                }
            } else {
                runtimeProdUrlOverride = ""
                runtimeProdValidationError = ""
            }

            val savedPreview = prefs.getString(KEY_PREVIEW_URL, "")?.trim().orEmpty()
            if (savedPreview.isNotBlank()) {
                val check = validateBackendUrl(savedPreview, AppEnvironment.PREVIEW, allowBlank = false)
                if (check.isValid) {
                    runtimePreviewUrlOverride = check.normalizedUrl
                    runtimePreviewValidationError = ""
                } else {
                    runtimePreviewUrlOverride = ""
                    runtimePreviewValidationError = check.errorMessage
                    prefs.edit().remove(KEY_PREVIEW_URL).apply()
                }
            } else {
                runtimePreviewUrlOverride = ""
                runtimePreviewValidationError = ""
            }
            bumpConfigVersion()
        } catch (_: Exception) {
        }
    }

    fun validateBackendUrl(
        raw: String,
        env: AppEnvironment = RoamingRepository.activeEnvironment,
        allowBlank: Boolean = false
    ): BackendUrlValidationResult {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) {
            return if (allowBlank) {
                BackendUrlValidationResult(isValid = true, normalizedUrl = "", errorMessage = "")
            } else {
                BackendUrlValidationResult(
                    isValid = false,
                    normalizedUrl = "",
                    errorMessage = defaultUnconfiguredMessage(env)
                )
            }
        }
        if (trimmed.any { it.isWhitespace() || it.isISOControl() }) {
            return BackendUrlValidationResult(
                isValid = false,
                errorMessage = "Invalid Backend URL for ${env.displayName}: URL must not contain whitespace or control characters."
            )
        }

        val lower = trimmed.lowercase()
        when {
            trimmed.startsWith("AIza", ignoreCase = true) ->
                return BackendUrlValidationResult(
                    isValid = false,
                    errorMessage = "Invalid Backend URL for ${env.displayName}: Google API key (AIza...) detected where an HTTPS gateway URL is required. Keep Google API keys in GOOGLE_MAPS_API_KEY/GEMINI_API_KEY and set ${if (env == AppEnvironment.PRODUCTION) "ROAMINGIQ_API_BASE_URL" else "ROAMINGIQ_PREVIEW_API_BASE_URL"} to your HTTPS Worker URL."
                )
            trimmed.startsWith("eyJ") || lower.startsWith("bearer ") || lower.startsWith("basic ") ->
                return BackendUrlValidationResult(
                    isValid = false,
                    errorMessage = "Invalid Backend URL for ${env.displayName}: Auth token/JWT detected where an HTTPS backend gateway URL is required."
                )
            SECRET_DB_PREFIXES.any { lower.startsWith(it) } ->
                return BackendUrlValidationResult(
                    isValid = false,
                    errorMessage = "Invalid Backend URL for ${env.displayName}: Database connection URI detected where an HTTPS backend gateway URL is required."
                )
            SECRET_TOKEN_PREFIXES.any { lower.startsWith(it) } ->
                return BackendUrlValidationResult(
                    isValid = false,
                    errorMessage = "Invalid Backend URL for ${env.displayName}: API token/secret detected where an HTTPS backend gateway URL is required."
                )
            !lower.startsWith("https://") && !lower.startsWith("http://") ->
                return BackendUrlValidationResult(
                    isValid = false,
                    errorMessage = "Invalid Backend URL for ${env.displayName}: URL must include an explicit https:// scheme (e.g. https://<worker-name>.<subdomain>.workers.dev)."
                )
        }

        val parsed = try {
            java.net.URI(trimmed)
        } catch (_: Exception) {
            null
        }
        val scheme = parsed?.scheme?.lowercase().orEmpty()
        val host = parsed?.host?.lowercase().orEmpty()
        if (parsed == null || host.isBlank() || parsed.rawAuthority.isNullOrBlank()) {
            return BackendUrlValidationResult(
                isValid = false,
                errorMessage = "Invalid Backend URL for ${env.displayName}: Malformed URL structure."
            )
        }
        if (!parsed.userInfo.isNullOrBlank()) {
            return BackendUrlValidationResult(
                isValid = false,
                errorMessage = "Invalid Backend URL for ${env.displayName}: Embedded credentials are not allowed in backend URLs."
            )
        }
        if (!parsed.rawQuery.isNullOrBlank() || !parsed.rawFragment.isNullOrBlank()) {
            return BackendUrlValidationResult(
                isValid = false,
                errorMessage = "Invalid Backend URL for ${env.displayName}: Base URL must not include query parameters or fragments."
            )
        }
        if (scheme != "https" && scheme != "http") {
            return BackendUrlValidationResult(
                isValid = false,
                errorMessage = "Invalid Backend URL for ${env.displayName}: Unsupported URL scheme '$scheme'."
            )
        }

        val isLoopback = host in LOOPBACK_HOSTS
        val isWildcardOrLocal = host == "0.0.0.0" || host == "::1" || host == "[::1]" || host.endsWith(".local")

        if (PLACEHOLDER_HOST_MARKERS.any { host.contains(it) } || host == "workers.dev") {
            return BackendUrlValidationResult(
                isValid = false,
                errorMessage = "Invalid Backend URL for ${env.displayName}: Placeholder or incomplete domain '$host' is not permitted."
            )
        }

        if (env == AppEnvironment.PRODUCTION) {
            if (scheme != "https") {
                return BackendUrlValidationResult(
                    isValid = false,
                    errorMessage = "Invalid Backend URL for Production: An https:// URL is strictly required."
                )
            }
            if (isLoopback || isWildcardOrLocal || !host.contains(".")) {
                return BackendUrlValidationResult(
                    isValid = false,
                    errorMessage = "Invalid Backend URL for Production: Host '$host' is a local or non-public address and is rejected in Production."
                )
            }
        } else {
            if (scheme == "http" && !isLoopback) {
                return BackendUrlValidationResult(
                    isValid = false,
                    errorMessage = "Invalid Backend URL for ${env.displayName}: http:// is only permitted for local loopback hosts (127.0.0.1, localhost, 10.0.2.2); use https:// for remote endpoints."
                )
            }
            if (isWildcardOrLocal || (!isLoopback && !host.contains("."))) {
                return BackendUrlValidationResult(
                    isValid = false,
                    errorMessage = "Invalid Backend URL for ${env.displayName}: Host '$host' is invalid."
                )
            }
        }

        var normalized = "$scheme://${parsed.rawAuthority}${parsed.rawPath.orEmpty()}".trimEnd('/')
        var stripped = true
        while (stripped) {
            stripped = false
            when {
                normalized.endsWith("/api/v1/health", ignoreCase = true) -> {
                    normalized = normalized.dropLast("/api/v1/health".length).trimEnd('/')
                    stripped = true
                }
                normalized.endsWith("/api/v1", ignoreCase = true) -> {
                    normalized = normalized.dropLast("/api/v1".length).trimEnd('/')
                    stripped = true
                }
                normalized.endsWith("/health", ignoreCase = true) -> {
                    normalized = normalized.dropLast("/health".length).trimEnd('/')
                    stripped = true
                }
            }
        }
        return BackendUrlValidationResult(isValid = true, normalizedUrl = normalized, errorMessage = "")
    }

    private fun defaultUnconfiguredMessage(env: AppEnvironment): String {
        val envVarName = if (env == AppEnvironment.PRODUCTION) {
            "ROAMINGIQ_API_BASE_URL"
        } else {
            "ROAMINGIQ_PREVIEW_API_BASE_URL"
        }
        return "Backend Gateway URL is not configured for ${env.displayName}. Deploy the Cloudflare Worker gateway (<worker-name>.<your-subdomain>.workers.dev) and configure the HTTPS URL in Backend Gateway Settings (or build with $envVarName)."
    }

    @Volatile
    private var buildConfigProdUrlOverrideForTesting: String? = null

    @Volatile
    private var buildConfigPreviewUrlOverrideForTesting: String? = null

    fun setBuildConfigUrlOverrideForTesting(env: AppEnvironment, url: String?) {
        when (env) {
            AppEnvironment.PRODUCTION -> buildConfigProdUrlOverrideForTesting = url
            AppEnvironment.PREVIEW, AppEnvironment.DEMO -> buildConfigPreviewUrlOverrideForTesting = url
        }
        verifiedHealthByEnv.remove(env)
        publishHealthSnapshot()
        bumpConfigVersion()
        retrofit = null
    }

    private fun buildConfigUrlRaw(env: AppEnvironment): String = when (env) {
        AppEnvironment.PRODUCTION -> {
            buildConfigProdUrlOverrideForTesting?.trim()
                ?: com.example.BuildConfig.API_BASE_URL.trim().ifBlank { DEFAULT_PRODUCTION_URL }
        }
        AppEnvironment.PREVIEW, AppEnvironment.DEMO -> {
            buildConfigPreviewUrlOverrideForTesting?.trim()
                ?: com.example.BuildConfig.PREVIEW_API_BASE_URL.trim()
        }
    }

    private fun buildConfigStatusNote(env: AppEnvironment): String = when (env) {
        AppEnvironment.PRODUCTION -> try {
            com.example.BuildConfig.API_BASE_URL_STATUS.trim()
        } catch (_: Throwable) {
            ""
        }
        AppEnvironment.PREVIEW, AppEnvironment.DEMO -> try {
            com.example.BuildConfig.PREVIEW_API_BASE_URL_STATUS.trim()
        } catch (_: Throwable) {
            ""
        }
    }

    fun getConfigurationDiagnostic(
        env: AppEnvironment = RoamingRepository.activeEnvironment,
        explicitUrl: String? = null
    ): String {
        if (!explicitUrl.isNullOrBlank()) {
            val check = validateBackendUrl(explicitUrl, env, allowBlank = false)
            if (!check.isValid) return check.errorMessage
        }
        val runtimeErr = when (env) {
            AppEnvironment.PRODUCTION -> runtimeProdValidationError
            AppEnvironment.PREVIEW, AppEnvironment.DEMO -> runtimePreviewValidationError
        }
        if (runtimeErr.isNotBlank()) return runtimeErr

        val rawBuild = buildConfigUrlRaw(env)
        if (rawBuild.isNotBlank()) {
            val check = validateBackendUrl(rawBuild, env, allowBlank = false)
            if (!check.isValid) return check.errorMessage
        }

        val buildStatus = buildConfigStatusNote(env)
        if (buildStatus.isNotBlank()) return buildStatus

        return defaultUnconfiguredMessage(env)
    }

    fun normalizeGatewayUrl(
        raw: String,
        env: AppEnvironment = AppEnvironment.PREVIEW
    ): String {
        val check = validateBackendUrl(raw, env = env, allowBlank = true)
        return if (check.isValid) check.normalizedUrl else ""
    }

    fun validateGatewayUrlForEnvironment(
        raw: String,
        env: AppEnvironment = RoamingRepository.activeEnvironment
    ): Pair<Boolean, String> {
        val check = validateBackendUrl(raw, env = env, allowBlank = true)
        return if (check.isValid) {
            Pair(true, check.normalizedUrl)
        } else {
            Pair(false, check.errorMessage)
        }
    }

    fun hasRuntimeGatewayOverride(env: AppEnvironment = RoamingRepository.activeEnvironment): Boolean {
        return when (env) {
            AppEnvironment.PRODUCTION -> runtimeProdUrlOverride.isNotBlank()
            AppEnvironment.PREVIEW, AppEnvironment.DEMO -> runtimePreviewUrlOverride.isNotBlank()
        }
    }

    fun trySetRuntimeGatewayUrl(
        url: String,
        env: AppEnvironment = RoamingRepository.activeEnvironment
    ): BackendUrlValidationResult {
        if (url.isBlank()) {
            when (env) {
                AppEnvironment.PRODUCTION -> {
                    runtimeProdUrlOverride = ""
                    runtimeProdValidationError = ""
                    appContext?.getSharedPreferences(PREFS_GATEWAY, android.content.Context.MODE_PRIVATE)
                        ?.edit()?.remove(KEY_PROD_URL)?.apply()
                }
                AppEnvironment.PREVIEW, AppEnvironment.DEMO -> {
                    runtimePreviewUrlOverride = ""
                    runtimePreviewValidationError = ""
                    appContext?.getSharedPreferences(PREFS_GATEWAY, android.content.Context.MODE_PRIVATE)
                        ?.edit()?.remove(KEY_PREVIEW_URL)?.apply()
                }
            }
            lastGetApiValidationError = ""
            verifiedHealthByEnv.remove(env)
            publishHealthSnapshot()
            bumpConfigVersion()
            retrofit = null
            return BackendUrlValidationResult(isValid = true, normalizedUrl = "", errorMessage = "")
        }

        val check = validateBackendUrl(url, env = env, allowBlank = false)
        if (!check.isValid) {
            when (env) {
                AppEnvironment.PRODUCTION -> {
                    runtimeProdUrlOverride = ""
                    runtimeProdValidationError = check.errorMessage
                    appContext?.getSharedPreferences(PREFS_GATEWAY, android.content.Context.MODE_PRIVATE)
                        ?.edit()?.remove(KEY_PROD_URL)?.apply()
                }
                AppEnvironment.PREVIEW, AppEnvironment.DEMO -> {
                    runtimePreviewUrlOverride = ""
                    runtimePreviewValidationError = check.errorMessage
                    appContext?.getSharedPreferences(PREFS_GATEWAY, android.content.Context.MODE_PRIVATE)
                        ?.edit()?.remove(KEY_PREVIEW_URL)?.apply()
                }
            }
            lastGetApiValidationError = check.errorMessage
            publishHealthSnapshot()
            bumpConfigVersion()
            retrofit = null
            return check
        }

        when (env) {
            AppEnvironment.PRODUCTION -> {
                runtimeProdUrlOverride = check.normalizedUrl
                runtimeProdValidationError = ""
                appContext?.getSharedPreferences(PREFS_GATEWAY, android.content.Context.MODE_PRIVATE)
                    ?.edit()?.putString(KEY_PROD_URL, check.normalizedUrl)?.apply()
            }
            AppEnvironment.PREVIEW, AppEnvironment.DEMO -> {
                runtimePreviewUrlOverride = check.normalizedUrl
                runtimePreviewValidationError = ""
                appContext?.getSharedPreferences(PREFS_GATEWAY, android.content.Context.MODE_PRIVATE)
                    ?.edit()?.putString(KEY_PREVIEW_URL, check.normalizedUrl)?.apply()
            }
        }
        lastGetApiValidationError = ""
        verifiedHealthByEnv.remove(env)
        publishHealthSnapshot()
        bumpConfigVersion()
        retrofit = null
        return check
    }

    fun setRuntimeGatewayUrl(url: String, env: AppEnvironment = RoamingRepository.activeEnvironment) {
        trySetRuntimeGatewayUrl(url, env)
    }

    fun getConfiguredBaseUrl(env: AppEnvironment = RoamingRepository.activeEnvironment): String {
        overrideBaseUrl?.takeIf { it.isNotBlank() && overrideClient != null }?.let { return it.trimEnd('/') }
        val runtimeValidationErr = when (env) {
            AppEnvironment.PRODUCTION -> runtimeProdValidationError
            AppEnvironment.PREVIEW, AppEnvironment.DEMO -> runtimePreviewValidationError
        }
        if (runtimeValidationErr.isNotBlank()) {
            return ""
        }
        val runtimeCandidate = when (env) {
            AppEnvironment.PRODUCTION -> runtimeProdUrlOverride
            AppEnvironment.PREVIEW, AppEnvironment.DEMO -> runtimePreviewUrlOverride
        }
        if (runtimeCandidate.isNotBlank()) {
            val check = validateBackendUrl(runtimeCandidate, env, allowBlank = false)
            if (check.isValid) return check.normalizedUrl
        }
        val buildCandidate = buildConfigUrlRaw(env)
        if (buildCandidate.isNotBlank()) {
            val check = validateBackendUrl(buildCandidate, env, allowBlank = false)
            if (check.isValid) return check.normalizedUrl
        }
        return ""
    }

    fun resolveBaseUrlForEnvironment(env: AppEnvironment = AppEnvironment.resolveDefaultEnvironment()): String {
        return getConfiguredBaseUrl(env)
    }

    fun getDefaultProductionUrl(): String = DEFAULT_PRODUCTION_URL

    fun isBackendEndpointConfigured(
        env: AppEnvironment = RoamingRepository.activeEnvironment,
        explicitBaseUrl: String? = null
    ): Boolean {
        if (overrideClient != null && !overrideBaseUrl.isNullOrBlank()) return true
        val raw = explicitBaseUrl?.trim()?.takeIf { it.isNotBlank() && !it.contains("unconfigured.roamingiq.invalid") }
            ?: getConfiguredBaseUrl(env)
        if (raw.isBlank()) return false
        return validateBackendUrl(raw, env = env, allowBlank = false).isValid
    }

    fun isUsingTestOverride(): Boolean = overrideClient != null

    private object LenientBooleanJsonAdapter : JsonAdapter<Boolean>() {
        override fun fromJson(reader: JsonReader): Boolean {
            return when (reader.peek()) {
                JsonReader.Token.BOOLEAN -> reader.nextBoolean()
                JsonReader.Token.NUMBER -> reader.nextDouble() != 0.0
                JsonReader.Token.STRING -> {
                    val v = reader.nextString().trim().lowercase()
                    v == "true" || v == "1" || v == "yes"
                }
                JsonReader.Token.NULL -> {
                    reader.nextNull<Any>()
                    false
                }
                else -> {
                    reader.skipValue()
                    false
                }
            }
        }

        override fun toJson(writer: JsonWriter, value: Boolean?) {
            if (value == null) {
                writer.nullValue()
            } else {
                writer.value(value)
            }
        }
    }

    private val moshi: Moshi = Moshi.Builder()
        .add(Boolean::class.javaPrimitiveType!!, LenientBooleanJsonAdapter)
        .add(Boolean::class.javaObjectType, LenientBooleanJsonAdapter)
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val defaultHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val original = chain.request()
            val activeEnv = RoamingRepository.activeEnvironment
            if (overrideClient == null && original.url.host.equals("unconfigured.roamingiq.invalid", ignoreCase = true)) {
                val reason = lastGetApiValidationError.takeIf { it.isNotBlank() }
                    ?: getConfigurationDiagnostic(activeEnv)
                throw BackendUnavailableException(reason)
            }
            val existingAuth = original.header("Authorization")
            val provided = authTokenProvider?.invoke()?.trim().orEmpty()
            val req = if (existingAuth.isNullOrBlank() && provided.isNotBlank()) {
                val headerVal = if (provided.startsWith("Bearer ", ignoreCase = true)) provided else "Bearer $provided"
                original.newBuilder().header("Authorization", headerVal).build()
            } else {
                original
            }
            var response = chain.proceed(req)
            val isIdempotentRead = req.method.equals("GET", ignoreCase = true) || req.method.equals("HEAD", ignoreCase = true)
            if (isIdempotentRead && response.code in listOf(502, 503, 504)) {
                response.close()
                try { Thread.sleep(1500) } catch (_: InterruptedException) {}
                response = chain.proceed(req)
            }
            response
        }
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var overrideClient: OkHttpClient? = null

    @Volatile
    private var overrideBaseUrl: String? = null

    @Volatile
    private var retrofit: Retrofit? = null

    private fun clearInFlightHealthProbes() {
        val active = inFlightHealthProbes.values.toList()
        inFlightHealthProbes.clear()
        active.forEach { it.cancel() }
    }

    fun warmUpHealthAsync(env: AppEnvironment = RoamingRepository.activeEnvironment) {
        if (overrideClient != null) return
        if (!isBackendEndpointConfigured(env)) return
        if (isRemoteGatewayHealthy(env)) return
        healthProbeScope.launch {
            try {
                verifyBackendConnectivity(env = env)
            } catch (_: Exception) {
            }
        }
    }

    fun configureForTesting(baseUrl: String, client: OkHttpClient = OkHttpClient()) {
        clearInFlightHealthProbes()
        overrideBaseUrl = baseUrl
        overrideClient = client
        lastGetApiValidationError = ""
        verifiedHealthByEnv.clear()
        publishHealthSnapshot()
        bumpConfigVersion()
        retrofit = null
    }

    fun reset() {
        clearInFlightHealthProbes()
        overrideBaseUrl = null
        overrideClient = null
        buildConfigProdUrlOverrideForTesting = null
        buildConfigPreviewUrlOverrideForTesting = null
        runtimeProdUrlOverride = ""
        runtimePreviewUrlOverride = ""
        runtimeProdValidationError = ""
        runtimePreviewValidationError = ""
        lastGetApiValidationError = ""
        verifiedHealthByEnv.clear()
        publishHealthSnapshot()
        bumpConfigVersion()
        retrofit = null
    }

    fun getApi(baseUrl: String = ""): RoamingAuthoritativeApi {
        val testOverride = overrideBaseUrl?.takeIf { it.isNotBlank() && overrideClient != null }
        val effectiveBase = if (testOverride != null) {
            if (testOverride.endsWith("/")) testOverride else "$testOverride/"
        } else {
            val activeEnv = RoamingRepository.activeEnvironment
            val explicit = baseUrl.trim()
            val candidate = if (explicit.isNotBlank()) explicit else getConfiguredBaseUrl(activeEnv)
            val validation = validateBackendUrl(candidate, env = activeEnv, allowBlank = false)
            if (!validation.isValid) {
                lastGetApiValidationError = if (explicit.isNotBlank()) {
                    validation.errorMessage
                } else {
                    getConfigurationDiagnostic(activeEnv)
                }
                INTERNAL_UNCONFIGURED_SENTINEL
            } else {
                lastGetApiValidationError = ""
                "${validation.normalizedUrl}/"
            }
        }
        val current = retrofit
        if (current == null || current.baseUrl().toString() != effectiveBase) {
            retrofit = Retrofit.Builder()
                .baseUrl(effectiveBase)
                .client(overrideClient ?: defaultHttpClient)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
        }
        return retrofit!!.create(RoamingAuthoritativeApi::class.java)
    }

    suspend fun verifyBackendConnectivity(
        customUrl: String? = null,
        env: AppEnvironment = RoamingRepository.activeEnvironment
    ): BackendHealthCheckResult = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val hasCustom = !customUrl.isNullOrBlank()
        val candidate = if (hasCustom) customUrl!!.trim() else getConfiguredBaseUrl(env)
        val validation = validateBackendUrl(candidate, env = env, allowBlank = false)
        if (!validation.isValid) {
            val msg = if (hasCustom) validation.errorMessage else getConfigurationDiagnostic(env)
            return@withContext BackendHealthCheckResult(
                environment = env,
                configuredUrl = "",
                isConfigured = false,
                isHttps = false,
                dnsResolved = false,
                resolvedHostIp = null,
                reachable = false,
                httpStatusCode = null,
                statusMessage = msg
            )
        }
        val rawUrl = validation.normalizedUrl
        if (!hasCustom && overrideClient == null) {
            val probeKey = env to rawUrl
            inFlightHealthProbes[probeKey]?.takeIf { it.isActive }?.let { existing ->
                return@withContext existing.await()
            }
            val deferred = healthProbeScope.async {
                executeHealthProbe(rawUrl = rawUrl, env = env)
            }
            val prev = inFlightHealthProbes.putIfAbsent(probeKey, deferred)
            if (prev != null && prev.isActive) {
                deferred.cancel()
                return@withContext prev.await()
            }
            return@withContext try {
                deferred.await()
            } finally {
                inFlightHealthProbes.remove(probeKey, deferred)
            }
        }
        return@withContext executeHealthProbe(rawUrl = rawUrl, env = env)
    }

    private suspend fun executeHealthProbe(
        rawUrl: String,
        env: AppEnvironment
    ): BackendHealthCheckResult {
        val parsedUri = try { java.net.URI(rawUrl) } catch (_: Exception) { null }
        val host = parsedUri?.host.orEmpty()
        val scheme = parsedUri?.scheme?.lowercase().orEmpty()
        val isHttps = scheme == "https"
        val isTestOverride = overrideClient != null
        val resolvedIp = if (isTestOverride) "127.0.0.1" else null

        val healthUrl = "$rawUrl/api/v1/health"
        val probeClient = if (isTestOverride) {
            overrideClient!!.newBuilder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .build()
        } else {
            defaultHttpClient.newBuilder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .build()
        }

        fun singleProbe(url: String): Pair<Int, String> {
            val req = okhttp3.Request.Builder().url(url).get().build()
            return probeClient.newCall(req).execute().use { resp ->
                val c = resp.code
                val txt = try { resp.body?.string().orEmpty() } catch (_: Exception) { "" }
                c to txt
            }
        }

        val maxAttempts = 2
        val retryDelayMs = if (isTestOverride) 0L else 1500L
        var lastException: Exception? = null
        var lastCode = 0
        var lastBody = ""

        for (attempt in 1..maxAttempts) {
            try {
                var (code, bodyText) = singleProbe(healthUrl)
                if (code == 404) {
                    val fallback = singleProbe("$rawUrl/health")
                    code = fallback.first
                    bodyText = fallback.second
                }
                lastCode = code
                lastBody = bodyText
                lastException = null

                val transientHttp = code in listOf(502, 503, 504)
                if (!transientHttp || attempt == maxAttempts) {
                    break
                }
            } catch (e: Exception) {
                lastException = e
                val isRetriable = e !is javax.net.ssl.SSLException && (
                    e is java.net.SocketTimeoutException ||
                        e is java.net.ConnectException ||
                        e is java.net.UnknownHostException ||
                        e is java.io.IOException
                    )
                if (!isRetriable || attempt == maxAttempts) {
                    break
                }
            }
            if (retryDelayMs > 0L) {
                delay(retryDelayMs)
            }
        }

        val error = lastException
        if (error != null) {
            val safeHost = redactSecretLikeTokens(host)
            val isDnsFailure = error is java.net.UnknownHostException
            val failResult = BackendHealthCheckResult(
                environment = env,
                configuredUrl = rawUrl,
                isConfigured = true,
                isHttps = isHttps,
                dnsResolved = !isDnsFailure && resolvedIp != null,
                resolvedHostIp = resolvedIp,
                reachable = false,
                httpStatusCode = null,
                statusMessage = if (isDnsFailure) {
                    "DNS failure for '$safeHost': Unable to resolve backend host. Verify internet connectivity and backend availability."
                } else {
                    parseApiError(error)
                }
            )
            verifiedHealthByEnv[env] = rawUrl to failResult
            publishHealthSnapshot()
            return failResult
        }

        val bodyJson = try { if (lastBody.isNotBlank()) JSONObject(lastBody) else null } catch (_: Exception) { null }
        val upstreamUnconfigured = bodyJson?.has("upstream_configured") == true &&
            !bodyJson.optBoolean("upstream_configured", true)
        val statusDegraded = bodyJson?.optString("status").orEmpty().contains("degraded", ignoreCase = true) ||
            (bodyJson?.has("ready") == true && !bodyJson.optBoolean("ready", true))
        val ok = lastCode in 200..299 && !upstreamUnconfigured && !statusDegraded
        val detailMsg = bodyJson?.optString("detail")?.takeIf { it.isNotBlank() }
            ?: bodyJson?.optString("upstream_error")?.takeIf { it.isNotBlank() }
        val result = BackendHealthCheckResult(
            environment = env,
            configuredUrl = rawUrl,
            isConfigured = true,
            isHttps = isHttps,
            dnsResolved = true,
            resolvedHostIp = resolvedIp,
            reachable = ok,
            httpStatusCode = lastCode,
            statusMessage = if (ok) {
                "Connected to $rawUrl (HTTP $lastCode OK, IP ${resolvedIp ?: "resolved"})."
            } else if (!detailMsg.isNullOrBlank()) {
                "Gateway $rawUrl responded with HTTP $lastCode: ${redactSecretLikeTokens(detailMsg)}"
            } else if (upstreamUnconfigured || statusDegraded) {
                "Gateway $rawUrl reported backend upstream unavailable (HTTP $lastCode)."
            } else {
                "Gateway $rawUrl responded with HTTP $lastCode."
            }
        )
        verifiedHealthByEnv[env] = rawUrl to result
        publishHealthSnapshot()
        return result
    }

    fun extractHttpErrorCode(t: Throwable): Int? = (t as? HttpException)?.code()

    fun parseApiError(t: Throwable): String {
        if (t is BackendUnavailableException) {
            return redactSecretLikeTokens(t.message ?: "Backend Gateway URL is not configured.")
        }
        if (t is java.net.UnknownHostException) {
            val rawMsg = redactSecretLikeTokens(t.message.orEmpty())
            return "Backend DNS lookup failed ($rawMsg). Verify internet connectivity and backend host availability."
        }
        if (t is java.net.SocketTimeoutException) {
            return "Backend connection timed out. Please verify network connectivity and backend health."
        }
        if (t is javax.net.ssl.SSLException) {
            return "HTTPS/TLS verification failed when connecting to backend: ${redactSecretLikeTokens(t.message.orEmpty())}"
        }
        if (t is java.net.ConnectException) {
            return "Cannot connect to backend server (${redactSecretLikeTokens(t.message.orEmpty())}). Verify the backend service is online."
        }
        if (t is HttpException) {
            val raw = try {
                t.response()?.errorBody()?.string() ?: ""
            } catch (_: Exception) {
                ""
            }
            if (raw.isNotBlank()) {
                try {
                    val json = JSONObject(raw)
                    val detail = json.optString("detail").ifBlank { json.optString("message") }
                    if (detail.isNotBlank()) return redactSecretLikeTokens(detail)
                } catch (_: Exception) {
                }
            }
            return "Server returned HTTP ${t.code()}"
        }
        return redactSecretLikeTokens(t.message ?: "Unable to connect to RoamingIQ server")
    }
}
