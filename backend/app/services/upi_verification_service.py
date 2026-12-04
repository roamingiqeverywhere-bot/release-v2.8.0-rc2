"""
UpiVerificationProvider abstraction for RoamingIQ Direct Google Pay UPI.

Security & Honesty Invariant:
RoamingIQ uses direct Google Pay UPI intent (`roamingiq@ptyes`) without payment
gateway API credentials. Client-returned Google Pay intent results (`SUCCESS`,
`SUBMITTED`, etc.) are NEVER trusted as proof of bank settlement.

Unless an automated bank/PSP settlement verifier or signed bank reconciliation
webhook is explicitly configured, `NoOpPspVerificationProvider` keeps submitted/
success client callbacks in `PENDING_VERIFICATION` until an active DB-verified
administrator records bank reconciliation evidence or a signed bank webhook
confirms credit.
"""

import hashlib
import hmac
from abc import ABC, abstractmethod
from dataclasses import dataclass
from typing import Optional

from ..core.config import settings


@dataclass(frozen=True)
class VerificationResult:
    verification_status: str
    provider_name: str
    verified: bool
    reason: str
    evidence_summary: str = ""


class UpiVerificationProvider(ABC):
    provider_name: str = "BASE"

    @abstractmethod
    def supports_automated_verification(self) -> bool:
        """Returns True only when a genuine server-side bank/PSP verification API is configured."""

    @abstractmethod
    def verify_transaction(
        self,
        *,
        payment_id: str,
        transaction_ref: str,
        amount_inr: int,
        merchant_vpa: str,
        upi_txn_id: str = "",
        approval_ref_no: str = "",
        gpay_status: str = "",
    ) -> VerificationResult:
        """Evaluates client-reported UPI response without fabricating bank confirmation."""


class NoOpPspVerificationProvider(UpiVerificationProvider):
    """
    Default verification provider when no Paytm/bank merchant status API is available.
    Truthfully marks client-reported SUCCESS/SUBMITTED as PENDING_VERIFICATION.
    """

    provider_name = "NO_PSP_API_CONFIGURED"

    def supports_automated_verification(self) -> bool:
        return False

    def verify_transaction(
        self,
        *,
        payment_id: str,
        transaction_ref: str,
        amount_inr: int,
        merchant_vpa: str,
        upi_txn_id: str = "",
        approval_ref_no: str = "",
        gpay_status: str = "",
    ) -> VerificationResult:
        norm = (gpay_status or "").strip().upper()
        if norm in ("SUCCESS", "SUBMITTED", "PENDING"):
            return VerificationResult(
                verification_status="PENDING_VERIFICATION",
                provider_name=self.provider_name,
                verified=False,
                reason=(
                    "Google Pay returned a client completion response, but automated bank/PSP "
                    "settlement verification is not configured. Payment remains PENDING_VERIFICATION "
                    "until reconciled by an administrator or signed bank webhook."
                ),
                evidence_summary=f"client_status={norm};upi_txn_id={upi_txn_id or 'none'}",
            )
        if norm in ("CANCELLED", "CANCELED", "USER_CANCELLED"):
            return VerificationResult(
                verification_status="CANCELLED",
                provider_name=self.provider_name,
                verified=False,
                reason="Payment was cancelled in Google Pay before completion.",
                evidence_summary=f"client_status={norm}",
            )
        if norm in ("FAILURE", "FAILED", "DECLINED", "REJECTED"):
            return VerificationResult(
                verification_status="FAILED",
                provider_name=self.provider_name,
                verified=False,
                reason="Payment failed in Google Pay.",
                evidence_summary=f"client_status={norm}",
            )
        return VerificationResult(
            verification_status="MANUAL_REVIEW",
            provider_name=self.provider_name,
            verified=False,
            reason=(
                "Google Pay returned an ambiguous or interrupted response; "
                "flagged for manual reconciliation review."
            ),
            evidence_summary=f"client_status={norm or 'UNKNOWN'}",
        )


class BankHmacReconciliationVerifier:
    """
    Verifies cryptographic HMAC-SHA256 bank reconciliation webhook signatures
    when `BANK_RECONCILIATION_SECRET` is configured.
    """

    @staticmethod
    def is_configured() -> bool:
        return bool((settings.BANK_RECONCILIATION_SECRET or "").strip())

    @staticmethod
    def verify_signature(
        *,
        payment_id: str,
        transaction_ref: str,
        utr_number: str,
        credited_amount_inr: int,
        merchant_vpa: str,
        provided_signature: Optional[str],
    ) -> bool:
        secret = (settings.BANK_RECONCILIATION_SECRET or "").strip()
        if not secret or not provided_signature:
            return False
        sig = provided_signature.strip()
        candidates = [
            f"{payment_id}|{transaction_ref}|{utr_number}|{credited_amount_inr}|{merchant_vpa}",
            f"{payment_id}|{utr_number}|{credited_amount_inr}|{merchant_vpa}",
            f"{payment_id}|{utr_number}|{credited_amount_inr}",
        ]
        for msg in candidates:
            expected = hmac.new(secret.encode("utf-8"), msg.encode("utf-8"), hashlib.sha256).hexdigest()
            if hmac.compare_digest(expected, sig):
                return True
        return False


default_upi_verification_provider: UpiVerificationProvider = NoOpPspVerificationProvider()
