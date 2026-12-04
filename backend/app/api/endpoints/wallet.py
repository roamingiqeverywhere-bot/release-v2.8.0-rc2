import json
import time
import uuid
import re
from typing import Dict, Any, Optional, List
try:
    from fastapi import APIRouter, Depends, HTTPException
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
        def put(self, *args, **kwargs): return lambda f: f
        def delete(self, *args, **kwargs): return lambda f: f
    def Depends(dependency=None): return dependency
    class HTTPException(Exception):
        def __init__(self, status_code: int, detail: str = ""):
            super().__init__(detail)
            self.status_code = status_code
            self.detail = detail

try:
    from pydantic import BaseModel
except ImportError:
    class BaseModel:
        def __init__(self, **data):
            for k, v in data.items():
                setattr(self, k, v)
        def dict(self):
            return self.__dict__

from ...core.db import connect, connect_write_tx, lock_row_clause
from ...core.auth import get_current_user, log_security_event

router = APIRouter(prefix="/wallet", tags=["RoamingIQ Wallet & RoamingCoins"])

class LinkUpiRequest(BaseModel):
    linked_upi_id: str

class VisitedPlaceRequest(BaseModel):
    place_name: str
    km_distance: Optional[int] = 0

class RedeemCoinsRequest(BaseModel):
    coins_to_redeem: int


def _get_or_create_user_wallet_in_tx(c, user_id: str, now: float) -> Dict[str, Any]:
    row = c.execute("SELECT * FROM user_wallets WHERE user_id=?", (user_id,)).fetchone()
    if row:
        return dict(row)
    c.execute("""
        INSERT OR IGNORE INTO user_wallets (
            user_id, balance_inr, reward_coins, linked_upi_id, member_tier,
            total_km_explored, visited_places_json, updated_at
        ) VALUES (?, 0.0, 0, '', 'Explorer', 0, '[]', ?)
    """, (user_id, now))
    row = c.execute("SELECT * FROM user_wallets WHERE user_id=?", (user_id,)).fetchone()
    return dict(row) if row else {
        "user_id": user_id,
        "balance_inr": 0.0,
        "reward_coins": 0,
        "linked_upi_id": "",
        "member_tier": "Explorer",
        "total_km_explored": 0,
        "visited_places_json": "[]",
        "updated_at": now,
    }


@router.get("/me")
async def get_my_wallet(current_user: Dict[str, Any] = Depends(get_current_user)):
    user_id = current_user.get("user_id")
    if not user_id:
        raise HTTPException(status_code=401, detail="Authentication required")

    now = time.time()
    with connect() as c:
        w_dict = _get_or_create_user_wallet_in_tx(c, user_id, now)

        # Compute dynamic activity stats from database
        trips_count = c.execute(
            "SELECT COUNT(*) FROM bookings WHERE user_id=? AND status IN ('CONFIRMED', 'PAID')",
            (user_id,)
        ).fetchone()[0]

        active_bookings_count = c.execute(
            "SELECT COUNT(*) FROM bookings WHERE user_id=? AND status IN ('REQUESTED', 'PENDING_OPERATOR_CONFIRMATION', 'ACCEPTED', 'PAYMENT_PENDING', 'AWAITING_UPI_VERIFICATION')",
            (user_id,)
        ).fetchone()[0]

        try:
            posts_count = c.execute(
                "SELECT COUNT(*) FROM community_posts WHERE user_id=? AND status='ACTIVE'",
                (user_id,)
            ).fetchone()[0]
        except Exception:
            posts_count = 0

        try:
            saved_count = c.execute(
                "SELECT COUNT(*) FROM saved_trips WHERE user_id=?",
                (user_id,)
            ).fetchone()[0]
        except Exception:
            saved_count = 0

        # Retrieve recent transactions
        tx_rows = c.execute(
            "SELECT * FROM wallet_transactions WHERE user_id=? ORDER BY created_at DESC LIMIT 50",
            (user_id,)
        ).fetchall()

    try:
        visited_places = json.loads(w_dict.get("visited_places_json") or "[]")
    except Exception:
        visited_places = []

    transactions = []
    for r in tx_rows:
        transactions.append({
            "id": r["id"],
            "amount_inr": float(r["amount_inr"] or 0.0),
            "coins_delta": int(r["coins_delta"] or 0),
            "transaction_type": r["transaction_type"],
            "category": r["category"],
            "description": r["description"],
            "reference_id": r["reference_id"] or "",
            "created_at": float(r["created_at"]),
        })

    return {
        "status": "SUCCESS",
        "wallet": {
            "user_id": user_id,
            "balance_inr": round(float(w_dict.get("balance_inr") or 0.0), 2),
            "reward_coins": int(w_dict.get("reward_coins") or 0),
            "linked_upi_id": w_dict.get("linked_upi_id") or "",
            "member_tier": w_dict.get("member_tier") or "Explorer",
            "total_km_explored": int(w_dict.get("total_km_explored") or 0),
            "visited_places": visited_places,
            "trips_taken": int(trips_count),
            "active_bookings": int(active_bookings_count),
            "community_posts": int(posts_count),
            "saved_trips_count": int(saved_count),
            "transactions": transactions,
            "updated_at": float(w_dict.get("updated_at") or now),
        }
    }


@router.put("/me/upi")
async def update_my_linked_upi(
    body: LinkUpiRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    user_id = current_user.get("user_id")
    if not user_id:
        raise HTTPException(status_code=401, detail="Authentication required")

    upi_id = (body.linked_upi_id or "").strip()
    if upi_id and not re.match(r"^[\w.\-_]{2,256}@[a-zA-Z]{2,64}$", upi_id):
        raise HTTPException(status_code=422, detail="Invalid UPI ID format (e.g. username@okhdfcbank)")

    now = time.time()
    with connect_write_tx() as c:
        _get_or_create_user_wallet_in_tx(c, user_id, now)
        c.execute("UPDATE user_wallets SET linked_upi_id=?, updated_at=? WHERE user_id=?", (upi_id, now, user_id))

    log_security_event("WALLET_UPI_UPDATED", user_id, "CUSTOMER", "SUCCESS", f"User updated linked UPI to {upi_id}")
    return {"status": "SUCCESS", "linked_upi_id": upi_id, "message": "Linked UPI ID updated successfully"}


@router.post("/me/visited-places")
async def add_visited_place(
    body: VisitedPlaceRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    user_id = current_user.get("user_id")
    if not user_id:
        raise HTTPException(status_code=401, detail="Authentication required")

    place = (body.place_name or "").strip()
    if not place:
        raise HTTPException(status_code=422, detail="Place name cannot be empty")

    now = time.time()
    with connect_write_tx() as c:
        w_dict = _get_or_create_user_wallet_in_tx(c, user_id, now)
        try:
            places = json.loads(w_dict.get("visited_places_json") or "[]")
        except Exception:
            places = []

        if place not in places:
            places.append(place)

        new_km = int(w_dict.get("total_km_explored") or 0) + max(0, int(body.km_distance or 0))

        c.execute(
            "UPDATE user_wallets SET visited_places_json=?, total_km_explored=?, updated_at=? WHERE user_id=?",
            (json.dumps(places), new_km, now, user_id),
        )

    return {
        "status": "SUCCESS",
        "visited_places": places,
        "total_km_explored": new_km,
        "message": f"Added {place} to visited places",
    }


@router.post("/me/redeem-coins")
async def redeem_reward_coins(
    body: RedeemCoinsRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """
    Redeems RoamingCoins for wallet cash credits.
    Enforces minimum 100 coins (100 coins = Rs.50 cash balance).
    """
    user_id = current_user.get("user_id")
    if not user_id:
        raise HTTPException(status_code=401, detail="Authentication required")

    coins = body.coins_to_redeem
    if coins < 100:
        raise HTTPException(status_code=422, detail="Minimum redemption is 100 RoamingCoins")
    if coins % 100 != 0:
        raise HTTPException(status_code=422, detail="Coins to redeem must be in multiples of 100")

    cash_credit = float((coins // 100) * 50.0)
    now = time.time()
    tx_id = f"wtx_rc_{uuid.uuid4().hex[:10]}"

    with connect_write_tx() as c:
        row_lock = lock_row_clause(c)
        w_row = c.execute(f"SELECT * FROM user_wallets WHERE user_id=?{row_lock}", (user_id,)).fetchone()
        if not w_row:
            raise HTTPException(status_code=400, detail="Wallet not found")

        current_coins = int(w_row["reward_coins"] or 0)
        current_bal = float(w_row["balance_inr"] or 0.0)

        if current_coins < coins:
            raise HTTPException(
                status_code=400,
                detail=f"Insufficient coins: you have {current_coins} coins, required {coins} coins"
            )

        new_coins = current_coins - coins
        new_bal = round(current_bal + cash_credit, 2)

        c.execute(
            "UPDATE user_wallets SET reward_coins=?, balance_inr=?, updated_at=? WHERE user_id=?",
            (new_coins, new_bal, now, user_id),
        )

        c.execute("""
            INSERT INTO wallet_transactions (
                id, user_id, amount_inr, coins_delta, transaction_type,
                category, description, reference_id, created_at
            ) VALUES (?, ?, ?, ?, 'CREDIT', 'COIN_REDEMPTION', ?, '', ?)
        """, (
            tx_id,
            user_id,
            cash_credit,
            -coins,
            f"Redeemed {coins} RoamingCoins for Rs.{cash_credit:.2f} wallet balance",
            now,
        ))

    log_security_event(
        "COINS_REDEEMED",
        user_id,
        "CUSTOMER",
        "SUCCESS",
        f"Redeemed {coins} coins for Rs.{cash_credit:.2f} (new balance Rs.{new_bal})",
    )

    return {
        "status": "SUCCESS",
        "redeemed_coins": coins,
        "cash_credited_inr": cash_credit,
        "new_balance_inr": new_bal,
        "remaining_coins": new_coins,
        "message": f"Successfully converted {coins} RoamingCoins to ₹{cash_credit:.2f} wallet balance!",
    }
