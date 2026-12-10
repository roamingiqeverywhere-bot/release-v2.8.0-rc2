import asyncio
import concurrent.futures
import os
import sys
import time
import unittest

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..")))
from backend.app.core.config import settings
from backend.app.core.db import connect, connect_write_tx, init_db, set_postgres_connection_factory_for_testing
from backend.app.api.endpoints.wallet import redeem_reward_coins, get_my_wallet, RedeemCoinsRequest
from backend.app.api.endpoints.payments import DirectUpiInitiateRequest, BankReconcileRequest
from backend.app.api.endpoints.google_pay_upi import _load_dynamic_upi_config_from_db
from backend.app.core.auth import HTTPException, create_jwt_token

class TestFinalFinancialAndIsolationValidation(unittest.IsolatedAsyncioTestCase):
    def setUp(self):
        tempfile_named = __import__("tempfile").NamedTemporaryFile(suffix=".db", delete=False)
        self.db_path = tempfile_named.name
        tempfile_named.close()
        settings.DATABASE_PATH = self.db_path
        settings.ENVIRONMENT = "development"
        set_postgres_connection_factory_for_testing(None)
        init_db()
        self._seed_test_users()

    def tearDown(self):
        import os
        set_postgres_connection_factory_for_testing(None)
        if os.path.exists(self.db_path):
            try:
                os.unlink(self.db_path)
            except Exception:
                pass

    def _seed_test_users(self):
        now = time.time()
        with connect_write_tx() as c:
            # User 1: Scenario 1 / 2 testing
            c.execute("""
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
                VALUES ('user_scen1', 'scen1@roamingiq.in', 'h', 's', 'Scenario One', 'CUSTOMER', 'ACTIVE', ?)
            """, (now,))
            c.execute("""
                INSERT OR REPLACE INTO user_wallets (user_id, balance_inr, reward_coins, linked_upi_id, member_tier, total_km_explored, visited_places_json, updated_at)
                VALUES ('user_scen1', 1500.0, 750, 'scen1@okhdfcbank', 'Explorer', 100, '[]', ?)
            """, (now,))

            # User 2: Separate scenario (4,500 coins redemption)
            c.execute("""
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
                VALUES ('user_scen2', 'scen2@roamingiq.in', 'h', 's', 'Scenario Two', 'CUSTOMER', 'ACTIVE', ?)
            """, (now,))
            c.execute("""
                INSERT OR REPLACE INTO user_wallets (user_id, balance_inr, reward_coins, linked_upi_id, member_tier, total_km_explored, visited_places_json, updated_at)
                VALUES ('user_scen2', 1500.0, 5000, 'scen2@okhdfcbank', 'Gold Nomad', 500, '[]', ?)
            """, (now,))

            # Brand New User (P0 Clean State)
            c.execute("""
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
                VALUES ('usr_brand_new', 'brandnew@roamingiq.in', 'h', 's', 'Brand New User', 'CUSTOMER', 'ACTIVE', ?)
            """, (now,))

            # Admin User
            c.execute("""
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
                VALUES ('adm_fin', 'adminfin@roamingiq.in', 'h', 's', 'Admin Fin', 'ADMIN', 'ACTIVE', ?)
            """, (now,))

    async def test_01_scenario_1_coin_redemption(self):
        """Scenario 1: Initial wallet ₹1,500, coins 750, redeem 500 coins (100 = ₹50) -> Expected wallet ₹1,750, remaining coins 250."""
        user = {"user_id": "user_scen1", "role": "CUSTOMER"}
        req = RedeemCoinsRequest(coins_to_redeem=500)
        res = await redeem_reward_coins(req, current_user=user)
        self.assertEqual(res["status"], "SUCCESS")
        self.assertEqual(res["redeemed_coins"], 500)
        self.assertEqual(res["cash_credited_inr"], 250.0)
        self.assertEqual(res["new_balance_inr"], 1750.0)
        self.assertEqual(res["remaining_coins"], 250)

        with connect() as c:
            w = c.execute("SELECT balance_inr, reward_coins FROM user_wallets WHERE user_id='user_scen1'").fetchone()
            self.assertEqual(float(w["balance_inr"]), 1750.0)
            self.assertEqual(int(w["reward_coins"]), 250)

            txns = c.execute("SELECT * FROM wallet_transactions WHERE user_id='user_scen1' ORDER BY created_at DESC").fetchall()
            self.assertGreaterEqual(len(txns), 1)
            latest_txn = dict(txns[0])
            self.assertEqual(float(latest_txn["amount_inr"]), 250.0)
            self.assertEqual(int(latest_txn["coins_delta"]), -500)
            self.assertEqual(latest_txn["category"], "COIN_REDEMPTION")

    async def test_02_scenario_2_coin_redemption(self):
        """Scenario 2: Initial wallet ₹1,500, redeem 4,500 coins (separate test dataset) -> Expected wallet ₹3,750, remaining 500 coins."""
        user = {"user_id": "user_scen2", "role": "CUSTOMER"}
        req = RedeemCoinsRequest(coins_to_redeem=4500)
        res = await redeem_reward_coins(req, current_user=user)
        self.assertEqual(res["status"], "SUCCESS")
        self.assertEqual(res["redeemed_coins"], 4500)
        self.assertEqual(res["cash_credited_inr"], 2250.0)
        self.assertEqual(res["new_balance_inr"], 3750.0)
        self.assertEqual(res["remaining_coins"], 500)

        with connect() as c:
            w = c.execute("SELECT balance_inr, reward_coins FROM user_wallets WHERE user_id='user_scen2'").fetchone()
            self.assertEqual(float(w["balance_inr"]), 3750.0)
            self.assertEqual(int(w["reward_coins"]), 500)

    async def test_03_brand_new_user_clean_states_and_isolation(self):
        """P0 Clean Data Audit: Brand new user sees pristine empty states with zero dummy data."""
        user = {"user_id": "usr_brand_new", "role": "CUSTOMER"}
        wallet_res = await get_my_wallet(current_user=user)
        self.assertEqual(wallet_res["status"], "SUCCESS")
        w_info = wallet_res["wallet"]
        self.assertEqual(w_info["balance_inr"], 0.0)
        self.assertEqual(w_info["reward_coins"], 0)
        self.assertEqual(w_info["linked_upi_id"], "")
        self.assertEqual(w_info["trips_taken"], 0)
        self.assertEqual(w_info["active_bookings"], 0)
        self.assertEqual(w_info["community_posts"], 0)
        self.assertEqual(w_info["saved_trips_count"], 0)
        self.assertEqual(len(w_info["transactions"]), 0)
        self.assertEqual(w_info["visited_places"], [])

    async def test_04_automatic_payment_approval_disabled_confirm(self):
        """Confirm live payment approval remains disabled in dynamic upi config."""
        cfg = _load_dynamic_upi_config_from_db()
        self.assertFalse(cfg.get("automatic_payment_approval", True))
        self.assertFalse(cfg.get("live_payments_enabled", True))
