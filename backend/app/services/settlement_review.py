"""Read-only booking evidence. This service cannot create a payment or transfer."""
from collections import Counter

QUERY = """
WITH ledger AS (
 SELECT booking_id,
 SUM(CASE WHEN transaction_type='CREDIT' THEN amount_inr ELSE 0 END) AS credits,
 SUM(CASE WHEN transaction_type='DEBIT' THEN amount_inr ELSE 0 END) AS debits,
 SUM(CASE WHEN transaction_type='CREDIT' THEN 1 ELSE 0 END) AS credit_count
 FROM financial_ledger GROUP BY booking_id
), paid AS (
 SELECT b.id,COUNT(*) AS matched
 FROM bookings b JOIN payment_orders po ON po.booking_id=b.id AND po.user_id=b.user_id
 WHERE po.verified_at IS NOT NULL AND po.currency='INR'
 AND po.status IN ('CAPTURED','SUCCESS','PAID','VERIFIED','BANK_SETTLED')
 AND po.amount_paise=b.amount_paid_inr*100
 GROUP BY b.id
)
SELECT b.id,b.reference_number,b.status,b.category,b.amount_paid_inr,b.operator_id,
 o.business_name,b.date,b.checkout_date,l.credits,l.debits,l.credit_count,p.matched,
 i.total_amount_inr AS invoiced,
 CASE WHEN EXISTS(SELECT 1 FROM membership_entitlements m
  WHERE m.booking_id=b.id AND m.user_id=b.user_id) THEN 1 ELSE 0 END AS granted
FROM bookings b LEFT JOIN ledger l ON l.booking_id=b.id
 LEFT JOIN paid p ON p.id=b.id LEFT JOIN operators o ON o.id=b.operator_id
 LEFT JOIN invoices i ON i.booking_id=b.id AND i.user_id=b.user_id
WHERE b.amount_paid_inr>0 AND (l.booking_id IS NOT NULL OR p.id IS NOT NULL OR
 b.status IN ('CONFIRMED','PAID','COMPLETED','REFUND_PENDING','REFUNDED','ACCEPTED',
 'PAYMENT_PENDING','AWAITING_UPI_VERIFICATION','PAYMENT_FAILED'))
ORDER BY b.created_at DESC,b.id DESC LIMIT 501
"""


def classify(row):
    amount = row["amount_paid_inr"]
    if row["debits"] or row["status"] in ("REFUND_PENDING", "REFUNDED", "CANCELLED"):
        return "Refund or cancellation review"
    if not row["credit_count"]:
        return "Missing ledger credit" if row["matched"] or row["status"] in ("PAID", "CONFIRMED", "COMPLETED") else "Awaiting payment evidence"
    if row["credit_count"] != 1 or row["credits"] != amount or row["matched"] != 1:
        return "Check payment and ledger match"
    if row["status"] not in ("CONFIRMED", "PAID", "COMPLETED"):
        return "Check booking confirmation"
    if row["invoiced"] != amount:
        return "Check invoice"
    if row["category"] in ("MEMBERSHIP", "ITINERARY_PASS", "SUBSCRIPTION"):
        return "Pass issued" if row["granted"] else "Check pass grant"
    if row["status"] != "COMPLETED":
        return "Awaiting service completion"
    if not row["operator_id"] or not row["business_name"]:
        return "Check supplier assignment"
    return "Review partner terms"


def review(connection):
    rows = connection.execute(QUERY).fetchall()
    cases = []
    for row in rows[:500]:
        cases.append({"reference": row["reference_number"] or row["id"],
                      "operator": row["business_name"], "operator_id": row["operator_id"],
                      "amount": row["amount_paid_inr"], "issue": classify(row)})
    return {"cases": cases, "limited": len(rows) > 500,
            "counts": dict(Counter(c["issue"] for c in cases))}
