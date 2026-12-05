import time
import uuid
from typing import List, Optional, Dict, Any

try:
    from fastapi import APIRouter, Depends, Query
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def get(self, *args, **kwargs): return lambda f: f
        def post(self, *args, **kwargs): return lambda f: f
        def put(self, *args, **kwargs): return lambda f: f
        def delete(self, *args, **kwargs): return lambda f: f
    def Depends(d=None): return d
    def Query(default=None, **kwargs): return default

try:
    from pydantic import BaseModel
except ImportError:
    class BaseModel:
        def __init__(self, **data):
            for k, v in data.items():
                setattr(self, k, v)
        def dict(self):
            return self.__dict__

from ...core.auth import get_current_user, HTTPException
from ...core.db import connect

router = APIRouter(prefix="/expenses", tags=["Trip Expense Tracker & Split Calculator"])

VALID_CATEGORIES = {"Transport", "Stay", "Food", "Activities", "Shopping", "Other"}


class ExpenseSplitInput(BaseModel):
    participant_name: str
    participant_user_id: Optional[str] = ""
    share_amount_inr: Optional[float] = None
    is_settled: bool = False


class CreateExpenseRequest(BaseModel):
    trip_id: str = "general"
    title: str
    category: str = "Other"
    amount_inr: float
    currency: str = "INR"
    paid_by: str
    split_type: str = "EQUAL"  # EQUAL or CUSTOM
    expense_date: str = ""
    notes: str = ""
    participants: List[ExpenseSplitInput] = []


class SettleSplitRequest(BaseModel):
    is_settled: bool = True


def _ensure_expense_tables(c):
    if getattr(c, "dialect", "sqlite") == "postgresql":
        # Production/PostgreSQL schema is managed exclusively by explicit SQL migrations (001-005).
        return
    c.execute("""
    CREATE TABLE IF NOT EXISTS trip_expenses (
        id TEXT PRIMARY KEY,
        trip_id TEXT NOT NULL DEFAULT 'general',
        user_id TEXT NOT NULL,
        title TEXT NOT NULL,
        category TEXT NOT NULL DEFAULT 'Other',
        amount_inr REAL NOT NULL,
        currency TEXT NOT NULL DEFAULT 'INR',
        paid_by TEXT NOT NULL,
        split_type TEXT NOT NULL DEFAULT 'EQUAL',
        expense_date TEXT NOT NULL DEFAULT '',
        notes TEXT DEFAULT '',
        created_at REAL NOT NULL,
        updated_at REAL NOT NULL
    )
    """)
    c.execute("""
    CREATE TABLE IF NOT EXISTS trip_expense_splits (
        id TEXT PRIMARY KEY,
        expense_id TEXT NOT NULL,
        participant_name TEXT NOT NULL,
        participant_user_id TEXT DEFAULT '',
        share_amount_inr REAL NOT NULL,
        is_settled INTEGER NOT NULL DEFAULT 0,
        settled_at REAL,
        FOREIGN KEY(expense_id) REFERENCES trip_expenses(id) ON DELETE CASCADE
    )
    """)


def _hydrate_expenses(c, rows) -> List[Dict[str, Any]]:
    result = []
    for r in rows:
        exp = dict(r)
        split_rows = c.execute(
            "SELECT * FROM trip_expense_splits WHERE expense_id = ? ORDER BY participant_name ASC",
            (exp["id"],),
        ).fetchall()
        splits = []
        for s in split_rows:
            sd = dict(s)
            sd["is_settled"] = bool(sd.get("is_settled"))
            splits.append(sd)
        exp["splits"] = splits
        result.append(exp)
    return result


def _compute_summary(expenses: List[Dict[str, Any]]) -> Dict[str, Any]:
    total_spend = round(sum(float(e.get("amount_inr") or 0.0) for e in expenses), 2)
    by_category: Dict[str, float] = {}
    settled_total = 0.0
    unsettled_total = 0.0
    participant_balances: Dict[str, Dict[str, float]] = {}

    for e in expenses:
        cat = e.get("category") or "Other"
        amt = float(e.get("amount_inr") or 0.0)
        by_category[cat] = round(by_category.get(cat, 0.0) + amt, 2)
        payer = (e.get("paid_by") or "Me").strip()
        participant_balances.setdefault(payer, {"paid": 0.0, "owed": 0.0, "net": 0.0})
        participant_balances[payer]["paid"] = round(participant_balances[payer]["paid"] + amt, 2)

        for s in e.get("splits", []):
            pname = (s.get("participant_name") or "Traveller").strip()
            share = float(s.get("share_amount_inr") or 0.0)
            participant_balances.setdefault(pname, {"paid": 0.0, "owed": 0.0, "net": 0.0})
            participant_balances[pname]["owed"] = round(participant_balances[pname]["owed"] + share, 2)
            if s.get("is_settled"):
                settled_total += share
            else:
                unsettled_total += share

    for pname, bal in participant_balances.items():
        bal["net"] = round(bal["paid"] - bal["owed"], 2)

    return {
        "total_spend_inr": total_spend,
        "expense_count": len(expenses),
        "settled_amount_inr": round(settled_total, 2),
        "pending_amount_inr": round(unsettled_total, 2),
        "by_category": by_category,
        "participant_balances": participant_balances,
    }


@router.get("", dependencies=[Depends(get_current_user)])
async def list_trip_expenses(
    trip_id: Optional[str] = Query(default=None),
    category: Optional[str] = Query(default=None),
    current_user: dict = Depends(get_current_user),
):
    trip_id = getattr(trip_id, "default", trip_id)
    category = getattr(category, "default", category)
    uid = current_user.get("user_id") or current_user.get("sub") or ""
    with connect() as c:
        _ensure_expense_tables(c)
        q = "SELECT * FROM trip_expenses WHERE user_id = ?"
        params: List[Any] = [uid]
        if trip_id and trip_id.strip():
            q += " AND trip_id = ?"
            params.append(trip_id.strip())
        if category and category.strip() and category.strip().lower() != "all":
            q += " AND category = ?"
            params.append(category.strip())
        q += " ORDER BY created_at DESC"
        rows = c.execute(q, params).fetchall()
        expenses = _hydrate_expenses(c, rows)

    return {
        "status": "SUCCESS",
        "expenses": expenses,
        "summary": _compute_summary(expenses),
    }


@router.get("/summary", dependencies=[Depends(get_current_user)])
async def get_trip_expenses_summary(
    trip_id: Optional[str] = Query(default=None),
    current_user: dict = Depends(get_current_user),
):
    uid = current_user.get("user_id") or current_user.get("sub") or ""
    with connect() as c:
        _ensure_expense_tables(c)
        q = "SELECT * FROM trip_expenses WHERE user_id = ?"
        params: List[Any] = [uid]
        if trip_id and trip_id.strip():
            q += " AND trip_id = ?"
            params.append(trip_id.strip())
        rows = c.execute(q, params).fetchall()
        expenses = _hydrate_expenses(c, rows)
    return {"status": "SUCCESS", "summary": _compute_summary(expenses)}


@router.post("", dependencies=[Depends(get_current_user)])
async def create_trip_expense(
    req: CreateExpenseRequest,
    current_user: dict = Depends(get_current_user),
):
    uid = current_user.get("user_id") or current_user.get("sub") or ""
    title = (req.title or "").strip()
    paid_by = (req.paid_by or "").strip()
    if not title:
        raise HTTPException(status_code=422, detail="Expense title is required.")
    if not paid_by:
        raise HTTPException(status_code=422, detail="paid_by is required.")
    if req.amount_inr <= 0:
        raise HTTPException(status_code=422, detail="amount_inr must be greater than 0.")

    category = (req.category or "Other").strip()
    if category not in VALID_CATEGORIES:
        category = "Other"

    split_type = (req.split_type or "EQUAL").strip().upper()
    if split_type not in ("EQUAL", "CUSTOM"):
        raise HTTPException(status_code=422, detail="split_type must be EQUAL or CUSTOM.")

    participants = list(req.participants or [])
    if not participants:
        participants = [ExpenseSplitInput(participant_name=paid_by, share_amount_inr=req.amount_inr, is_settled=True)]

    computed_splits = []
    if split_type == "EQUAL":
        per_person = round(req.amount_inr / len(participants), 2)
        running = 0.0
        for idx, p in enumerate(participants):
            share = round(req.amount_inr - running, 2) if idx == len(participants) - 1 else per_person
            running += share
            is_payer = p.participant_name.strip().lower() == paid_by.lower()
            computed_splits.append({
                "id": f"spl_{uuid.uuid4().hex[:10]}",
                "participant_name": p.participant_name.strip() or f"Traveller {idx + 1}",
                "participant_user_id": (p.participant_user_id or "").strip(),
                "share_amount_inr": share,
                "is_settled": 1 if (p.is_settled or is_payer) else 0,
            })
    else:
        total_custom = round(sum(float(p.share_amount_inr or 0.0) for p in participants), 2)
        if abs(total_custom - round(req.amount_inr, 2)) > 1.0:
            raise HTTPException(
                status_code=422,
                detail=f"Custom split shares (Rs.{total_custom}) must sum to expense amount (Rs.{req.amount_inr}).",
            )
        for idx, p in enumerate(participants):
            share = round(float(p.share_amount_inr or 0.0), 2)
            if share < 0:
                raise HTTPException(status_code=422, detail="Split share cannot be negative.")
            is_payer = p.participant_name.strip().lower() == paid_by.lower()
            computed_splits.append({
                "id": f"spl_{uuid.uuid4().hex[:10]}",
                "participant_name": p.participant_name.strip() or f"Traveller {idx + 1}",
                "participant_user_id": (p.participant_user_id or "").strip(),
                "share_amount_inr": share,
                "is_settled": 1 if (p.is_settled or is_payer) else 0,
            })

    exp_id = f"exp_{uuid.uuid4().hex[:10]}"
    now = time.time()
    expense_date = (req.expense_date or "").strip() or time.strftime("%Y-%m-%d")

    with connect() as c:
        _ensure_expense_tables(c)
        c.execute(
            """
            INSERT INTO trip_expenses (
                id, trip_id, user_id, title, category, amount_inr, currency,
                paid_by, split_type, expense_date, notes, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                exp_id,
                (req.trip_id or "general").strip(),
                uid,
                title,
                category,
                round(float(req.amount_inr), 2),
                (req.currency or "INR").strip().upper(),
                paid_by,
                split_type,
                expense_date,
                (req.notes or "").strip(),
                now,
                now,
            ),
        )
        for sp in computed_splits:
            c.execute(
                """
                INSERT INTO trip_expense_splits (
                    id, expense_id, participant_name, participant_user_id,
                    share_amount_inr, is_settled, settled_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    sp["id"],
                    exp_id,
                    sp["participant_name"],
                    sp["participant_user_id"],
                    sp["share_amount_inr"],
                    sp["is_settled"],
                    now if sp["is_settled"] else None,
                ),
            )
        row = c.execute("SELECT * FROM trip_expenses WHERE id = ?", (exp_id,)).fetchone()
        created = _hydrate_expenses(c, [row])[0]

    return {"status": "SUCCESS", "expense": created}


@router.put("/{expense_id}/splits/{split_id}/settle", dependencies=[Depends(get_current_user)])
async def settle_expense_split(
    expense_id: str,
    split_id: str,
    req: SettleSplitRequest,
    current_user: dict = Depends(get_current_user),
):
    uid = current_user.get("user_id") or current_user.get("sub") or ""
    role = (current_user.get("role") or "CUSTOMER").upper()
    now = time.time()

    with connect() as c:
        _ensure_expense_tables(c)
        exp = c.execute("SELECT id, user_id FROM trip_expenses WHERE id = ?", (expense_id,)).fetchone()
        if not exp:
            raise HTTPException(status_code=404, detail="Expense not found.")
        if exp["user_id"] != uid and role not in ("ADMIN", "SUPERADMIN"):
            raise HTTPException(status_code=403, detail="Access denied to modify this expense.")
        sp = c.execute(
            "SELECT id FROM trip_expense_splits WHERE id = ? AND expense_id = ?",
            (split_id, expense_id),
        ).fetchone()
        if not sp:
            raise HTTPException(status_code=404, detail="Expense split not found.")
        settled_int = 1 if req.is_settled else 0
        c.execute(
            "UPDATE trip_expense_splits SET is_settled = ?, settled_at = ? WHERE id = ?",
            (settled_int, now if settled_int else None, split_id),
        )
        c.execute("UPDATE trip_expenses SET updated_at = ? WHERE id = ?", (now, expense_id))
        updated = _hydrate_expenses(
            c,
            [c.execute("SELECT * FROM trip_expenses WHERE id = ?", (expense_id,)).fetchone()],
        )[0]

    return {"status": "SUCCESS", "expense": updated}


@router.delete("/{expense_id}", dependencies=[Depends(get_current_user)])
async def delete_trip_expense(
    expense_id: str,
    current_user: dict = Depends(get_current_user),
):
    uid = current_user.get("user_id") or current_user.get("sub") or ""
    role = (current_user.get("role") or "CUSTOMER").upper()

    with connect() as c:
        _ensure_expense_tables(c)
        exp = c.execute("SELECT id, user_id FROM trip_expenses WHERE id = ?", (expense_id,)).fetchone()
        if not exp:
            raise HTTPException(status_code=404, detail="Expense not found.")
        if exp["user_id"] != uid and role not in ("ADMIN", "SUPERADMIN"):
            raise HTTPException(status_code=403, detail="Access denied to delete this expense.")
        c.execute("DELETE FROM trip_expense_splits WHERE expense_id = ?", (expense_id,))
        c.execute("DELETE FROM trip_expenses WHERE id = ?", (expense_id,))

    return {"status": "SUCCESS", "deleted_expense_id": expense_id}
