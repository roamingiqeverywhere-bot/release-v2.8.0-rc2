import sqlite3
import unittest
from app.services.settlement_review import review


class Evidence(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        self.addCleanup(self.db.close)
        self.db.row_factory = sqlite3.Row
        self.db.executescript("""
            CREATE TABLE bookings(id,user_id,reference_number,status,category,amount_paid_inr,operator_id,date,checkout_date,created_at);
            CREATE TABLE financial_ledger(booking_id,transaction_type,amount_inr);
            CREATE TABLE payment_orders(booking_id,user_id,verified_at,currency,status,amount_paise);
            CREATE TABLE invoices(booking_id,user_id,total_amount_inr);
            CREATE TABLE operators(id,business_name);
            CREATE TABLE membership_entitlements(booking_id,user_id);
            INSERT INTO bookings VALUES('b','u','ref','CONFIRMED','MEMBERSHIP',99,'o','','',1);
            INSERT INTO operators VALUES('o','Provider');
        """)

    def issue(self):
        start = self.db.total_changes
        data = review(self.db)
        self.assertEqual(self.db.total_changes, start)
        self.assertEqual(len(data['cases']), 1)
        return data["cases"][0]["issue"]

    def test_pass(self):
        self.assertEqual(self.issue(), "Missing ledger credit")
        self.db.execute("INSERT INTO financial_ledger VALUES('b','CREDIT',99)")
        self.assertEqual(self.issue(), "Check payment and ledger match")
        self.db.execute("INSERT INTO payment_orders VALUES('b','u',1,'INR','SUCCESS',9900)")
        self.assertEqual(self.issue(), "Check invoice")
        self.db.execute("INSERT INTO invoices VALUES('b','u',99)")
        self.db.execute("INSERT INTO membership_entitlements VALUES('b','other')")
        self.assertEqual(self.issue(), "Check pass grant")
        self.db.execute("INSERT INTO membership_entitlements VALUES('b','u')")
        self.assertEqual(self.issue(), "Pass issued")

    def test_supplier(self):
        self.db.executescript("""
          UPDATE bookings SET category='PACKAGE';
          INSERT INTO financial_ledger VALUES('b','CREDIT',99);
          INSERT INTO payment_orders VALUES('b','u',1,'INR','SUCCESS',9900);
          INSERT INTO invoices VALUES('b','u',99);
        """)
        self.assertEqual(self.issue(), "Awaiting service completion")
        self.db.execute("UPDATE bookings SET status='COMPLETED'")
        self.assertEqual(self.issue(), "Review partner terms")
        self.db.execute("INSERT INTO financial_ledger VALUES('b','DEBIT',10)")
        self.assertEqual(self.issue(), "Refund or cancellation review")

    def test_mismatch(self):
        self.db.executescript("""
         INSERT INTO financial_ledger VALUES('b','CREDIT',99);
         INSERT INTO payment_orders VALUES('b','u',1,'INR','SUCCESS',9901);
         INSERT INTO payment_orders VALUES('b','v',1,'INR','SUCCESS',9900);
        """)
        self.assertEqual(self.issue(), "Check payment and ledger match")
