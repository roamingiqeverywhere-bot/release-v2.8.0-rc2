"""
RoamingIQ 2.5.0 — Genuine Excel (.xlsx) Import, Validation, Preview, Template & Export Service.

Uses `openpyxl` when installed; falls back to a standards-compliant pure-Python OOXML
(`.xlsx`) reader/writer using `zipfile` + `xml.etree.ElementTree` so real `.xlsx` workbooks
work identically in Cloud Run production and isolated local test environments.

PostgreSQL/SQLite is always the single source of truth; Excel is strictly a controlled,
transaction-safe Admin import/export interface. Existing records are NEVER silently overwritten.
"""

import io
import json
import time
import uuid
import zipfile
from xml.etree import ElementTree as ET
from xml.sax.saxutils import escape as xml_escape
from typing import Any, Dict, List, Optional, Tuple

from ..core.cache import cache
from ..core.db import connect

try:
    import openpyxl  # type: ignore
    HAS_OPENPYXL = True
except ImportError:
    openpyxl = None
    HAS_OPENPYXL = False


# ============================================================================
# Module Schemas & Template Definitions
# ============================================================================
EXCEL_MODULES: Dict[str, Dict[str, Any]] = {
    "destinations": {
        "sheet_name": "Destinations",
        "columns": [
            "id", "name", "state", "country", "latitude", "longitude",
            "overview", "description", "highlights", "categories", "tags",
            "cover_image_url", "best_seasons", "transport_access", "status",
        ],
        "required": ["name", "state"],
        "example_row": [
            "dest_custom_01", "Coorg Coffee Highlands", "Karnataka", "India", "12.3375", "75.8069",
            "Misty coffee estates and river valleys.", "Detailed editorial overview.",
            "Estate Walk|Abbey Falls", "Nature|Hill Station", "coffee|hills",
            "", "October to March", "Highway via Mysuru", "DRAFT",
        ],
    },
    "packages": {
        "sheet_name": "Packages",
        "columns": [
            "id", "title", "destination", "category", "description", "price_inr",
            "discounted_price_inr", "duration_days", "duration_nights",
            "min_group_size", "max_group_size", "highlights", "inclusions",
            "exclusions", "cover_image_url", "status",
        ],
        "required": ["title", "destination", "price_inr", "duration_days"],
        "example_row": [
            "pkg_custom_01", "Sahyadri Eco Retreat 3D/2N", "Sahyadri Valley Reserve", "Nature",
            "Guided eco retreat in Western Ghats.", "7999", "6999", "3", "2",
            "2", "16", "Sunrise Ridge|Forest Walk", "Stay|Breakfast|Guide",
            "Personal expenses", "", "DRAFT",
        ],
    },
    "activities": {
        "sheet_name": "Activities",
        "columns": [
            "id", "title", "category", "location", "destination", "duration",
            "price_inr", "difficulty", "description", "highlights", "inclusions",
            "available_slots", "operator_id", "image_url", "status",
        ],
        "required": ["title", "destination", "location", "price_inr"],
        "example_row": [
            "act_custom_01", "Guided Ridge Trek", "Adventure", "Valley Trailhead",
            "Sahyadri Valley Reserve", "4 Hours", "1499", "Moderate",
            "Certified naturalist guided trail.", "Summit View|Birding",
            "Guide|Water", "15", "", "", "DRAFT",
        ],
    },
    "itineraries": {
        "sheet_name": "Itineraries",
        "columns": [
            "id", "title", "destination_id", "destination_name", "package_id",
            "duration_days", "summary", "days_json", "tags", "status",
        ],
        "required": ["title", "destination_name", "duration_days"],
        "example_row": [
            "itin_custom_01", "Sahyadri 2-Day Immersion", "dest_sahyadri_reserve",
            "Sahyadri Valley Reserve", "", "2", "Two-day eco-conservation itinerary.",
            '[{"day_number":1,"title":"Arrival & Ridge Walk","timings":"09:00-18:00","meals":"Lunch, Dinner"}]',
            "nature|eco", "DRAFT",
        ],
    },
    "stays": {
        "sheet_name": "Stays",
        "columns": [
            "id", "operator_id", "name", "category", "location", "destination",
            "price_per_night_inr", "available_rooms", "amenities", "description",
            "image_url", "status",
        ],
        "required": ["name", "location", "destination", "price_per_night_inr"],
        "example_row": [
            "stay_custom_01", "op_default", "Ridge Eco Lodge", "Eco Resort",
            "Valley Road", "Sahyadri Valley Reserve", "3500", "8",
            "WiFi|Breakfast|Parking", "Solar-powered hillside cabins.", "", "DRAFT",
        ],
    },
    "transport": {
        "sheet_name": "Transport",
        "columns": [
            "id", "operator_id", "operator_name", "origin", "destination",
            "vehicle_type", "bus_type", "departure_time", "arrival_time",
            "duration", "price_inr", "total_seats", "available_seats", "status",
        ],
        "required": ["operator_name", "origin", "destination", "price_inr"],
        "example_row": [
            "sched_custom_01", "op_default", "Sahyadri Express", "Pune",
            "Sahyadri Valley Reserve", "BUS", "AC Seater", "07:00 AM", "10:30 AM",
            "3h 30m", "650", "32", "24", "PUBLISHED",
        ],
    },
}


# ============================================================================
# Pure-Python OOXML (.xlsx) Reader & Writer (with openpyxl fast-path)
# ============================================================================
def _col_letter(col_idx_1based: int) -> str:
    res = ""
    n = col_idx_1based
    while n > 0:
        n, rem = divmod(n - 1, 26)
        res = chr(65 + rem) + res
    return res


def build_xlsx_bytes(
    sheet_name: str,
    headers: List[str],
    rows: List[List[Any]],
    extra_sheets: Optional[List[Tuple[str, List[str], List[List[Any]]]]] = None,
) -> bytes:
    """Builds a genuine Microsoft Excel (.xlsx) workbook in memory."""
    all_sheets = [(sheet_name[:31] or "Sheet1", headers, rows)]
    if extra_sheets:
        for sname, sh, sr in extra_sheets:
            all_sheets.append((sname[:31] or "Info", sh, sr))

    if HAS_OPENPYXL:
        wb = openpyxl.Workbook()
        first = True
        for sname, sh, sr in all_sheets:
            ws = wb.active if first else wb.create_sheet(title=sname)
            ws.title = sname
            first = False
            ws.append(list(sh))
            for r in sr:
                ws.append([("" if v is None else v) for v in r])
        buf = io.BytesIO()
        wb.save(buf)
        return buf.getvalue()

    # Standards-compliant OOXML (.xlsx) pure-Python writer (inline strings)
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        ct_overrides = [
            '<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>',
            '<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>',
        ]
        wb_sheets_xml = []
        wb_rels_xml = [
            '<Relationship Id="rIdStyles" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>'
        ]

        for idx, (sname, sh, sr) in enumerate(all_sheets, start=1):
            ct_overrides.append(
                f'<Override PartName="/xl/worksheets/sheet{idx}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>'
            )
            wb_sheets_xml.append(
                f'<sheet name="{xml_escape(sname)}" sheetId="{idx}" r:id="rId{idx}"/>'
            )
            wb_rels_xml.append(
                f'<Relationship Id="rId{idx}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet{idx}.xml"/>'
            )

            all_rows = [sh] + sr
            row_xmls = []
            for r_i, row_vals in enumerate(all_rows, start=1):
                cells = []
                for c_i, val in enumerate(row_vals, start=1):
                    ref = f"{_col_letter(c_i)}{r_i}"
                    if val is None or val == "":
                        cells.append(f'<c r="{ref}" t="inlineStr"><is><t></t></is></c>')
                    elif isinstance(val, bool):
                        cells.append(f'<c r="{ref}" t="inlineStr"><is><t>{"TRUE" if val else "FALSE"}</t></is></c>')
                    elif isinstance(val, (int, float)):
                        cells.append(f'<c r="{ref}"><v>{val}</v></c>')
                    else:
                        text = xml_escape(str(val))
                        cells.append(f'<c r="{ref}" t="inlineStr"><is><t xml:space="preserve">{text}</t></is></c>')
                row_xmls.append(f'<row r="{r_i}">{"".join(cells)}</row>')

            sheet_xml = (
                '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
                '<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">'
                f'<sheetData>{"".join(row_xmls)}</sheetData>'
                "</worksheet>"
            )
            zf.writestr(f"xl/worksheets/sheet{idx}.xml", sheet_xml.encode("utf-8"))

        content_types = (
            '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
            '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
            '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
            '<Default Extension="xml" ContentType="application/xml"/>'
            f'{"".join(ct_overrides)}'
            "</Types>"
        )
        root_rels = (
            '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
            '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
            '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>'
            "</Relationships>"
        )
        workbook_xml = (
            '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
            '<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" '
            'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">'
            f'<sheets>{"".join(wb_sheets_xml)}</sheets>'
            "</workbook>"
        )
        wb_rels = (
            '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
            '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
            f'{"".join(wb_rels_xml)}'
            "</Relationships>"
        )
        styles_xml = (
            '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
            '<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">'
            '<fonts count="1"><font><sz val="11"/><name val="Calibri"/></font></fonts>'
            '<fills count="1"><fill><patternFill patternType="none"/></fill></fills>'
            '<borders count="1"><border/></borders>'
            '<cellXfs count="1"><xf/></cellXfs>'
            "</styleSheet>"
        )
        zf.writestr("[Content_Types].xml", content_types.encode("utf-8"))
        zf.writestr("_rels/.rels", root_rels.encode("utf-8"))
        zf.writestr("xl/workbook.xml", workbook_xml.encode("utf-8"))
        zf.writestr("xl/_rels/workbook.xml.rels", wb_rels.encode("utf-8"))
        zf.writestr("xl/styles.xml", styles_xml.encode("utf-8"))

    return buf.getvalue()


def parse_xlsx_bytes(raw_bytes: bytes) -> Tuple[List[str], List[Dict[str, Any]]]:
    """Parses the first worksheet of an `.xlsx` file into (headers, list_of_row_dicts)."""
    if not raw_bytes:
        raise ValueError("Empty Excel file")

    if HAS_OPENPYXL:
        wb = openpyxl.load_workbook(io.BytesIO(raw_bytes), data_only=True)
        ws = wb.active
        all_rows = list(ws.iter_rows(values_only=True))
        if not all_rows:
            return [], []
        headers = [str(c or "").strip() for c in all_rows[0]]
        records: List[Dict[str, Any]] = []
        for row_vals in all_rows[1:]:
            if not any(v is not None and str(v).strip() != "" for v in row_vals):
                continue
            rec = {}
            for idx, h in enumerate(headers):
                if h:
                    rec[h] = "" if idx >= len(row_vals) or row_vals[idx] is None else str(row_vals[idx]).strip()
            records.append(rec)
        return headers, records

    with zipfile.ZipFile(io.BytesIO(raw_bytes), "r") as zf:
        shared_strings: List[str] = []
        if "xl/sharedStrings.xml" in zf.namelist():
            sst_root = ET.fromstring(zf.read("xl/sharedStrings.xml"))
            for si in sst_root.iter():
                if si.tag.endswith("}si") or si.tag == "si":
                    parts = [t.text or "" for t in si.iter() if t.tag.endswith("}t") or t.tag == "t"]
                    shared_strings.append("".join(parts))

        sheet_candidates = sorted(
            n for n in zf.namelist()
            if n.startswith("xl/worksheets/sheet") and n.endswith(".xml")
        )
        if not sheet_candidates:
            raise ValueError("No worksheet found inside .xlsx archive")

        sheet_root = ET.fromstring(zf.read(sheet_candidates[0]))

        def _col_to_index(cell_ref: str) -> int:
            letters = "".join(ch for ch in cell_ref if ch.isalpha()).upper()
            idx = 0
            for ch in letters:
                idx = idx * 26 + (ord(ch) - 64)
            return max(0, idx - 1)

        matrix: List[List[str]] = []
        for row_el in sheet_root.iter():
            if not (row_el.tag.endswith("}row") or row_el.tag == "row"):
                continue
            row_cells: Dict[int, str] = {}
            col_cursor = 0
            for c_el in row_el:
                if not (c_el.tag.endswith("}c") or c_el.tag == "c"):
                    continue
                ref = c_el.attrib.get("r", "")
                c_idx = _col_to_index(ref) if ref else col_cursor
                col_cursor = c_idx + 1
                ctype = c_el.attrib.get("t", "")
                val = ""
                if ctype == "inlineStr":
                    texts = [t.text or "" for t in c_el.iter() if t.tag.endswith("}t") or t.tag == "t"]
                    val = "".join(texts)
                elif ctype == "s":
                    v_el = next((el for el in c_el if el.tag.endswith("}v") or el.tag == "v"), None)
                    if v_el is not None and (v_el.text or "").isdigit():
                        s_idx = int(v_el.text)
                        val = shared_strings[s_idx] if s_idx < len(shared_strings) else ""
                else:
                    v_el = next((el for el in c_el if el.tag.endswith("}v") or el.tag == "v"), None)
                    val = (v_el.text or "") if v_el is not None else ""
                row_cells[c_idx] = val.strip()

            if row_cells:
                max_c = max(row_cells.keys()) + 1
                matrix.append([row_cells.get(i, "") for i in range(max_c)])

        if not matrix:
            return [], []
        headers = [h.strip() for h in matrix[0]]
        records = []
        for r in matrix[1:]:
            if not any(cell.strip() for cell in r):
                continue
            rec = {}
            for idx, h in enumerate(headers):
                if h:
                    rec[h] = r[idx].strip() if idx < len(r) else ""
            records.append(rec)
        return headers, records


def _split_pipe(val: Any) -> List[str]:
    if isinstance(val, list):
        return [str(x).strip() for x in val if str(x).strip()]
    raw = str(val or "").strip()
    if not raw:
        return []
    if raw.startswith("["):
        try:
            arr = json.loads(raw)
            if isinstance(arr, list):
                return [str(x).strip() for x in arr if str(x).strip()]
        except Exception:
            pass
    sep = "|" if "|" in raw else ","
    return [p.strip() for p in raw.split(sep) if p.strip()]


def _to_int(val: Any, default: int = 0) -> int:
    try:
        return int(float(str(val).strip()))
    except Exception:
        return default


def _to_float_opt(val: Any) -> Optional[float]:
    raw = str(val or "").strip()
    if not raw:
        return None
    try:
        return float(raw)
    except Exception:
        return None


# ============================================================================
# Template Generation, Preview, Transaction-Safe Import & Live DB Export
# ============================================================================
class ExcelIntegrationService:

    def get_supported_modules(self) -> List[str]:
        return list(EXCEL_MODULES.keys())

    def generate_template(self, module: str) -> Tuple[str, bytes]:
        mod = (module or "").strip().lower()
        if mod not in EXCEL_MODULES:
            raise ValueError(f"Unsupported Excel module '{module}'. Supported: {', '.join(EXCEL_MODULES.keys())}")
        spec = EXCEL_MODULES[mod]
        guide_rows = [
            ["module", mod],
            ["required_columns", ", ".join(spec["required"])],
            ["list_separator", "Use '|' (pipe) to separate list values such as highlights or tags."],
            ["conflict_policy", "Default is SKIP (never silently overwrites existing records). Pass UPDATE explicitly to update existing IDs."],
        ]
        data = build_xlsx_bytes(
            spec["sheet_name"],
            spec["columns"],
            [spec["example_row"]],
            extra_sheets=[("Instructions", ["Field", "Rule"], guide_rows)],
        )
        return f"roamingiq_{mod}_template.xlsx", data

    def _apply_column_mapping(
        self,
        raw_rows: List[Dict[str, Any]],
        column_mapping: Optional[Dict[str, str]],
    ) -> List[Dict[str, Any]]:
        if not column_mapping:
            return [{k.strip().lower(): v for k, v in r.items()} for r in raw_rows]
        mapped_rows: List[Dict[str, Any]] = []
        for r in raw_rows:
            out: Dict[str, Any] = {}
            for src_col, val in r.items():
                target_col = column_mapping.get(src_col) or column_mapping.get(src_col.strip()) or src_col
                out[target_col.strip().lower()] = val
            mapped_rows.append(out)
        return mapped_rows

    def _record_exists(self, c, module: str, row: Dict[str, Any]) -> Tuple[bool, Optional[str]]:
        rec_id = str(row.get("id") or "").strip()
        if module == "destinations":
            if rec_id:
                ex = c.execute("SELECT id FROM destinations WHERE id = ?", (rec_id,)).fetchone()
                if ex:
                    return True, ex["id"]
            name = str(row.get("name") or "").strip()
            if name:
                ex = c.execute("SELECT id FROM destinations WHERE LOWER(name) = ?", (name.lower(),)).fetchone()
                if ex:
                    return True, ex["id"]
            return False, None
        if module == "packages":
            if rec_id:
                ex = c.execute("SELECT id FROM packages WHERE id = ?", (rec_id,)).fetchone()
                if ex:
                    return True, ex["id"]
            title = str(row.get("title") or "").strip()
            dest = str(row.get("destination") or "").strip()
            if title and dest:
                ex = c.execute("SELECT id FROM packages WHERE LOWER(title)=? AND LOWER(destination)=?", (title.lower(), dest.lower())).fetchone()
                if ex:
                    return True, ex["id"]
            return False, None
        if module == "activities":
            if rec_id:
                ex = c.execute("SELECT id FROM activities WHERE id = ?", (rec_id,)).fetchone()
                if ex:
                    return True, ex["id"]
            title = str(row.get("title") or "").strip()
            dest = str(row.get("destination") or "").strip()
            if title and dest:
                ex = c.execute("SELECT id FROM activities WHERE LOWER(title)=? AND LOWER(destination)=?", (title.lower(), dest.lower())).fetchone()
                if ex:
                    return True, ex["id"]
            return False, None
        if module == "itineraries":
            if rec_id:
                ex = c.execute("SELECT id FROM itineraries WHERE id = ?", (rec_id,)).fetchone()
                if ex:
                    return True, ex["id"]
            title = str(row.get("title") or "").strip()
            if title:
                ex = c.execute("SELECT id FROM itineraries WHERE LOWER(title)=?", (title.lower(),)).fetchone()
                if ex:
                    return True, ex["id"]
            return False, None
        if module == "stays":
            if rec_id:
                ex = c.execute("SELECT id FROM stays WHERE id = ?", (rec_id,)).fetchone()
                if ex:
                    return True, ex["id"]
            name = str(row.get("name") or "").strip()
            dest = str(row.get("destination") or "").strip()
            if name and dest:
                ex = c.execute("SELECT id FROM stays WHERE LOWER(name)=? AND LOWER(destination)=?", (name.lower(), dest.lower())).fetchone()
                if ex:
                    return True, ex["id"]
            return False, None
        if module == "transport":
            if rec_id:
                ex = c.execute("SELECT id FROM private_bus_schedules WHERE id = ?", (rec_id,)).fetchone()
                if ex:
                    return True, ex["id"]
            return False, None
        return False, None

    def _validate_foreign_keys(self, c, module: str, row: Dict[str, Any]) -> List[str]:
        errors: List[str] = []
        if module in ("packages", "activities", "stays"):
            dest = str(row.get("destination") or "").strip()
            if dest:
                d_row = c.execute(
                    "SELECT id FROM destinations WHERE LOWER(name)=? OR LOWER(id)=? OR LOWER(slug)=?",
                    (dest.lower(), dest.lower(), dest.lower()),
                ).fetchone()
                if not d_row:
                    errors.append(f"Referenced destination '{dest}' not found in destinations table")
        if module == "itineraries":
            dest_id = str(row.get("destination_id") or "").strip()
            dest_name = str(row.get("destination_name") or "").strip()
            if dest_id:
                d_row = c.execute("SELECT id FROM destinations WHERE id=?", (dest_id,)).fetchone()
                if not d_row:
                    errors.append(f"Referenced destination_id '{dest_id}' not found")
            elif dest_name:
                d_row = c.execute("SELECT id FROM destinations WHERE LOWER(name)=?", (dest_name.lower(),)).fetchone()
                if not d_row:
                    errors.append(f"Referenced destination_name '{dest_name}' not found")
            pkg_id = str(row.get("package_id") or "").strip()
            if pkg_id:
                p_row = c.execute("SELECT id FROM packages WHERE id=?", (pkg_id,)).fetchone()
                if not p_row:
                    errors.append(f"Referenced package_id '{pkg_id}' not found")
        op_id = str(row.get("operator_id") or "").strip()
        if op_id and op_id != "op_default" and module in ("stays", "activities", "transport"):
            op_row = c.execute("SELECT id FROM operators WHERE id=?", (op_id,)).fetchone()
            if not op_row:
                errors.append(f"Referenced operator_id '{op_id}' not found in operators table")
        return errors

    def _validate_rows(
        self,
        c,
        module: str,
        rows: List[Dict[str, Any]],
        conflict_policy: str = "SKIP",
        validate_fk: bool = True,
    ) -> List[Dict[str, Any]]:
        spec = EXCEL_MODULES[module]
        policy = (conflict_policy or "SKIP").strip().upper()
        if policy not in ("SKIP", "REJECT", "UPDATE"):
            raise ValueError("conflict_policy must be SKIP, REJECT, or UPDATE")

        seen_in_file = set()
        results: List[Dict[str, Any]] = []

        for idx, row in enumerate(rows, start=2):  # Row 1 = header
            row_errors: List[str] = []
            for req in spec["required"]:
                if not str(row.get(req) or "").strip():
                    row_errors.append(f"Missing required field '{req}'")

            # Numeric sanity checks
            for num_col in ("price_inr", "price_per_night_inr", "duration_days", "available_slots", "available_rooms", "total_seats", "available_seats"):
                if num_col in row and str(row.get(num_col) or "").strip() != "":
                    if _to_int(row[num_col], -1) < 0:
                        row_errors.append(f"Invalid non-negative integer for '{num_col}'")

            if validate_fk and not row_errors:
                row_errors.extend(self._validate_foreign_keys(c, module, row))

            # File-internal duplicate key check
            dedupe_key = (
                str(row.get("id") or "").strip().lower()
                or str(row.get("name") or row.get("title") or "").strip().lower()
            )
            if dedupe_key and dedupe_key in seen_in_file:
                row_errors.append(f"Duplicate row within uploaded file for key '{dedupe_key}'")
            elif dedupe_key:
                seen_in_file.add(dedupe_key)

            exists, existing_id = self._record_exists(c, module, row)
            action = "INSERT"
            if row_errors:
                action = "ERROR"
            elif exists:
                if policy == "SKIP":
                    action = "SKIP_DUPLICATE"
                elif policy == "REJECT":
                    action = "ERROR"
                    row_errors.append(f"Duplicate record already exists in database (id='{existing_id}')")
                elif policy == "UPDATE":
                    action = "UPDATE"

            results.append({
                "row_number": idx,
                "action": action,
                "existing_id": existing_id,
                "errors": row_errors,
                "normalized": row,
            })
        return results

    def preview_import(
        self,
        module: str,
        raw_bytes: bytes,
        column_mapping: Optional[Dict[str, str]] = None,
        conflict_policy: str = "SKIP",
        validate_fk: bool = True,
    ) -> Dict[str, Any]:
        mod = (module or "").strip().lower()
        if mod not in EXCEL_MODULES:
            raise ValueError(f"Unsupported Excel module '{module}'")
        headers, raw_rows = parse_xlsx_bytes(raw_bytes)
        mapped = self._apply_column_mapping(raw_rows, column_mapping)
        with connect() as c:
            row_reports = self._validate_rows(c, mod, mapped, conflict_policy=conflict_policy, validate_fk=validate_fk)
        return {
            "status": "PREVIEW_READY",
            "module": mod,
            "detected_headers": headers,
            "expected_columns": EXCEL_MODULES[mod]["columns"],
            "conflict_policy": conflict_policy.upper(),
            "total_rows": len(row_reports),
            "ready_to_insert": sum(1 for r in row_reports if r["action"] == "INSERT"),
            "ready_to_update": sum(1 for r in row_reports if r["action"] == "UPDATE"),
            "duplicates_to_skip": sum(1 for r in row_reports if r["action"] == "SKIP_DUPLICATE"),
            "error_rows": sum(1 for r in row_reports if r["action"] == "ERROR"),
            "rows": row_reports,
        }

    def _write_single_row(self, c, module: str, row: Dict[str, Any], existing_id: Optional[str], actor_id: str, now: float) -> str:
        if module == "destinations":
            from .destination_service import _slugify
            rec_id = existing_id or str(row.get("id") or "").strip() or f"dest_{uuid.uuid4().hex[:10]}"
            name = str(row["name"]).strip()
            slug = _slugify(name)
            st = str(row.get("status") or "DRAFT").strip().upper()
            if st not in ("DRAFT", "PUBLISHED", "ARCHIVED"):
                st = "DRAFT"
            is_pub = 1 if st == "PUBLISHED" else 0
            ex_slug = c.execute("SELECT id FROM destinations WHERE slug=?", (slug,)).fetchone()
            if ex_slug and ex_slug["id"] != rec_id:
                slug = f"{slug}-{uuid.uuid4().hex[:4]}"
            c.execute(
                """
                INSERT OR REPLACE INTO destinations (
                    id, slug, name, state, country, latitude, longitude, overview, description,
                    history_culture, highlights_json, categories_json, tags_json, cover_image_url,
                    gallery_json, top_attractions_json, famous_foods_json, popular_stay_areas_json,
                    best_seasons, weather_notes, local_experiences_json, transport_access,
                    safety_tips_json, source_url, license_attribution, verified_date,
                    status, review_status, is_published, created_at, updated_at
                ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                (
                    rec_id, slug, name, str(row.get("state") or "").strip(),
                    str(row.get("country") or "India").strip(),
                    _to_float_opt(row.get("latitude")), _to_float_opt(row.get("longitude")),
                    str(row.get("overview") or "").strip(), str(row.get("description") or row.get("overview") or "").strip(),
                    "", json.dumps(_split_pipe(row.get("highlights"))),
                    json.dumps(_split_pipe(row.get("categories"))),
                    json.dumps(_split_pipe(row.get("tags"))),
                    str(row.get("cover_image_url") or "").strip(), "[]", "[]", "[]", "[]",
                    str(row.get("best_seasons") or "").strip(), "", "[]",
                    str(row.get("transport_access") or "").strip(), "[]", "",
                    "RoamingIQ Excel Import", time.strftime("%Y-%m-%d"),
                    st, "VERIFIED", is_pub, now, now,
                ),
            )
            return rec_id

        if module == "packages":
            rec_id = existing_id or str(row.get("id") or "").strip() or f"pkg_{uuid.uuid4().hex[:10]}"
            st = str(row.get("status") or "DRAFT").strip().upper()
            if st not in ("DRAFT", "PUBLISHED", "ARCHIVED"):
                st = "DRAFT"
            c.execute(
                """
                INSERT OR REPLACE INTO packages (
                    id, title, destination, category, description, highlights_json,
                    cover_image_url, gallery_json, price_inr, discounted_price_inr,
                    duration_days, duration_nights, inclusions_json, exclusions_json,
                    terms_json, cancellation_policy, itinerary_json, min_group_size,
                    max_group_size, is_featured, is_trending, is_recommended, status,
                    booking_deadline_days, created_at, updated_at
                ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                (
                    rec_id, str(row["title"]).strip(), str(row["destination"]).strip(),
                    str(row.get("category") or "Curated").strip(),
                    str(row.get("description") or "").strip(),
                    json.dumps(_split_pipe(row.get("highlights"))),
                    str(row.get("cover_image_url") or "").strip(), "[]",
                    _to_int(row.get("price_inr"), 0),
                    _to_int(row.get("discounted_price_inr"), 0),
                    max(1, _to_int(row.get("duration_days"), 1)),
                    max(0, _to_int(row.get("duration_nights"), max(0, _to_int(row.get("duration_days"), 1) - 1))),
                    json.dumps(_split_pipe(row.get("inclusions"))),
                    json.dumps(_split_pipe(row.get("exclusions"))),
                    "[]", "Free cancellation up to 7 days before departure.", "[]",
                    max(1, _to_int(row.get("min_group_size"), 1)),
                    max(1, _to_int(row.get("max_group_size"), 20)),
                    0, 0, 0, st, 3, now, now,
                ),
            )
            return rec_id

        if module == "activities":
            rec_id = existing_id or str(row.get("id") or "").strip() or f"act_{uuid.uuid4().hex[:10]}"
            st = str(row.get("status") or "DRAFT").strip().upper()
            if st not in ("DRAFT", "PUBLISHED", "ARCHIVED"):
                st = "DRAFT"
            c.execute(
                """
                INSERT OR REPLACE INTO activities (
                    id, title, category, location, destination, duration, price_inr,
                    discounted_price_inr, rating, difficulty, image_url, gallery_json,
                    description, highlights_json, inclusions_json, is_group_booking,
                    is_standalone, linked_package_id, availability_type, available_slots,
                    schedules_json, status, operator_id, created_at, updated_at
                ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                (
                    rec_id, str(row["title"]).strip(), str(row.get("category") or "Experience").strip(),
                    str(row["location"]).strip(), str(row["destination"]).strip(),
                    str(row.get("duration") or "2 Hours").strip(), _to_int(row.get("price_inr"), 0),
                    0, 0.0, str(row.get("difficulty") or "Easy").strip(),
                    str(row.get("image_url") or "").strip(), "[]",
                    str(row.get("description") or "").strip(),
                    json.dumps(_split_pipe(row.get("highlights"))),
                    json.dumps(_split_pipe(row.get("inclusions"))),
                    1, 1, None, "ADMIN_MANAGED",
                    max(0, _to_int(row.get("available_slots"), 10)),
                    "[]", st, str(row.get("operator_id") or "").strip(), now, now,
                ),
            )
            return rec_id

        if module == "itineraries":
            rec_id = existing_id or str(row.get("id") or "").strip() or f"itin_{uuid.uuid4().hex[:10]}"
            st = str(row.get("status") or "DRAFT").strip().upper()
            if st not in ("DRAFT", "PUBLISHED", "ARCHIVED"):
                st = "DRAFT"
            is_pub = 1 if st == "PUBLISHED" else 0
            raw_days = str(row.get("days_json") or "[]").strip()
            try:
                days_parsed = json.loads(raw_days) if raw_days else []
                if not isinstance(days_parsed, list):
                    days_parsed = []
            except Exception:
                days_parsed = []
            c.execute(
                """
                INSERT OR REPLACE INTO itineraries (
                    id, title, destination_id, destination_name, package_id, duration_days,
                    summary, days_json, cover_image_url, tags_json, status, is_published,
                    created_by, created_at, updated_at
                ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                (
                    rec_id, str(row["title"]).strip(), str(row.get("destination_id") or "").strip(),
                    str(row["destination_name"]).strip(), str(row.get("package_id") or "").strip(),
                    max(1, _to_int(row.get("duration_days"), 1)),
                    str(row.get("summary") or "").strip(),
                    json.dumps(days_parsed, ensure_ascii=False), "",
                    json.dumps(_split_pipe(row.get("tags"))), st, is_pub, actor_id, now, now,
                ),
            )
            return rec_id

        if module == "stays":
            rec_id = existing_id or str(row.get("id") or "").strip() or f"stay_{uuid.uuid4().hex[:10]}"
            st = str(row.get("status") or "DRAFT").strip().upper()
            if st not in ("DRAFT", "PUBLISHED", "PENDING_APPROVAL"):
                st = "DRAFT"
            c.execute(
                """
                INSERT OR REPLACE INTO stays (
                    id, operator_id, name, category, location, destination, price_per_night_inr,
                    rating, image_url, gallery_json, amenities_json, description, rooms_json,
                    available_rooms, is_verified, status, approval_status, created_at, updated_at
                ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,1,?,?,?,?)
                """,
                (
                    rec_id, str(row.get("operator_id") or "op_admin").strip(),
                    str(row["name"]).strip(), str(row.get("category") or "Hotel").strip(),
                    str(row["location"]).strip(), str(row["destination"]).strip(),
                    _to_int(row.get("price_per_night_inr"), 0), 0.0,
                    str(row.get("image_url") or "").strip(), "[]",
                    json.dumps(_split_pipe(row.get("amenities"))),
                    str(row.get("description") or "").strip(), "[]",
                    max(0, _to_int(row.get("available_rooms"), 5)),
                    st, "APPROVED", now, now,
                ),
            )
            return rec_id

        if module == "transport":
            rec_id = existing_id or str(row.get("id") or "").strip() or f"sched_{uuid.uuid4().hex[:10]}"
            origin = str(row["origin"]).strip()
            destination = str(row["destination"]).strip()
            route_id = f"rt_{origin.lower().replace(' ', '_')}_{destination.lower().replace(' ', '_')}"
            c.execute(
                """
                INSERT OR IGNORE INTO private_bus_routes (
                    id, origin_city_id, destination_city_id, origin_name, destination_name,
                    distance_km, est_duration, is_active, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, 1, ?, ?)
                """,
                (
                    route_id, origin.lower().replace(" ", "_"), destination.lower().replace(" ", "_"),
                    origin, destination, 100, str(row.get("duration") or "4h").strip(), now, now,
                ),
            )
            fare = _to_int(row.get("price_inr"), 0)
            seats = max(1, _to_int(row.get("total_seats"), 30))
            avail = max(0, _to_int(row.get("available_seats"), seats))
            st = str(row.get("status") or "PUBLISHED").strip().upper()
            is_act = 1 if st == "PUBLISHED" else 0
            c.execute(
                """
                INSERT OR REPLACE INTO private_bus_schedules (
                    id, route_id, operator_id, operator_name, bus_type, departure_time, arrival_time,
                    duration, min_fare_inr, max_fare_inr, typical_capacity, live_available_seats,
                    is_active, verification_status, approval_status, vehicle_type, updated_at
                ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                (
                    rec_id, route_id, str(row.get("operator_id") or "op_admin").strip(),
                    str(row["operator_name"]).strip(), str(row.get("bus_type") or "AC Seater").strip(),
                    str(row.get("departure_time") or "08:00 AM").strip(),
                    str(row.get("arrival_time") or "12:00 PM").strip(),
                    str(row.get("duration") or "4h").strip(),
                    fare, fare, f"{seats} seats", avail, is_act,
                    "ADMIN_IMPORTED", "APPROVED", str(row.get("vehicle_type") or "BUS").strip().upper(), now,
                ),
            )
            return rec_id

        raise ValueError(f"Unsupported module {module}")

    def execute_import(
        self,
        module: str,
        raw_bytes: bytes,
        filename: str = "upload.xlsx",
        actor_id: str = "admin",
        column_mapping: Optional[Dict[str, str]] = None,
        conflict_policy: str = "SKIP",
        validate_fk: bool = True,
        atomic: bool = True,
    ) -> Dict[str, Any]:
        mod = (module or "").strip().lower()
        if mod not in EXCEL_MODULES:
            raise ValueError(f"Unsupported Excel module '{module}'")
        headers, raw_rows = parse_xlsx_bytes(raw_bytes)
        mapped = self._apply_column_mapping(raw_rows, column_mapping)
        job_id = f"xlsx_{uuid.uuid4().hex[:10]}"
        now = time.time()

        inserted = 0
        updated = 0
        skipped = 0
        failed = 0
        final_rows: List[Dict[str, Any]] = []

        with connect() as c:
            validation = self._validate_rows(c, mod, mapped, conflict_policy=conflict_policy, validate_fk=validate_fk)
            has_errors = any(r["action"] == "ERROR" for r in validation)

            if atomic and has_errors:
                failed = sum(1 for r in validation if r["action"] == "ERROR")
                skipped = sum(1 for r in validation if r["action"] != "ERROR")
                final_rows = [
                    {
                        "row_number": r["row_number"],
                        "status": "FAILED" if r["action"] == "ERROR" else "ROLLED_BACK",
                        "errors": r["errors"],
                    }
                    for r in validation
                ]
                job_status = "FAILED_ROLLED_BACK"
            else:
                for r in validation:
                    if r["action"] == "ERROR":
                        failed += 1
                        final_rows.append({"row_number": r["row_number"], "status": "FAILED", "errors": r["errors"]})
                    elif r["action"] == "SKIP_DUPLICATE":
                        skipped += 1
                        final_rows.append({
                            "row_number": r["row_number"],
                            "status": "SKIPPED_DUPLICATE",
                            "existing_id": r["existing_id"],
                            "errors": [],
                        })
                    elif r["action"] in ("INSERT", "UPDATE"):
                        rec_id = self._write_single_row(c, mod, r["normalized"], r["existing_id"], actor_id, now)
                        if r["action"] == "INSERT":
                            inserted += 1
                        else:
                            updated += 1
                        final_rows.append({"row_number": r["row_number"], "status": r["action"] + "ED", "id": rec_id, "errors": []})
                job_status = "COMPLETED" if failed == 0 else "COMPLETED_WITH_ERRORS"

            c.execute(
                """
                INSERT OR REPLACE INTO excel_import_jobs (
                    id, module, filename, actor_id, conflict_policy, status,
                    total_rows, inserted_rows, updated_rows, skipped_rows, failed_rows,
                    row_report_json, created_at
                ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                (
                    job_id, mod, filename, actor_id, conflict_policy.upper(), job_status,
                    len(validation), inserted, updated, skipped, failed,
                    json.dumps(final_rows, ensure_ascii=False), now,
                ),
            )

        if inserted > 0 or updated > 0:
            cache.clear()

        return {
            "status": job_status,
            "job_id": job_id,
            "module": mod,
            "filename": filename,
            "conflict_policy": conflict_policy.upper(),
            "total_rows": len(validation),
            "inserted_rows": inserted,
            "updated_rows": updated,
            "skipped_rows": skipped,
            "failed_rows": failed,
            "row_report": final_rows,
        }

    def list_history(self, module: Optional[str] = None, limit: int = 50) -> List[Dict[str, Any]]:
        safe_limit = max(1, min(int(limit or 50), 200))
        with connect() as c:
            if module and module.strip():
                rows = c.execute(
                    "SELECT * FROM excel_import_jobs WHERE module = ? ORDER BY created_at DESC LIMIT ?",
                    (module.strip().lower(), safe_limit),
                ).fetchall()
            else:
                rows = c.execute(
                    "SELECT * FROM excel_import_jobs ORDER BY created_at DESC LIMIT ?",
                    (safe_limit,),
                ).fetchall()
        out = []
        for r in rows:
            d = dict(r)
            try:
                d["row_report"] = json.loads(d.pop("row_report_json", "[]") or "[]")
            except Exception:
                d["row_report"] = []
            out.append(d)
        return out

    def export_module(self, module: str) -> Tuple[str, bytes, int]:
        mod = (module or "").strip().lower()
        if mod not in EXCEL_MODULES:
            raise ValueError(f"Unsupported Excel module '{module}'")
        spec = EXCEL_MODULES[mod]
        cols = spec["columns"]
        export_rows: List[List[Any]] = []

        with connect() as c:
            if mod == "destinations":
                db_rows = c.execute("SELECT * FROM destinations WHERE status != 'ARCHIVED' ORDER BY updated_at DESC").fetchall()
                for r in db_rows:
                    d = dict(r)
                    export_rows.append([
                        d["id"], d["name"], d.get("state", ""), d.get("country", "India"),
                        d.get("latitude", ""), d.get("longitude", ""),
                        d.get("overview", ""), d.get("description", ""),
                        "|".join(_split_pipe(d.get("highlights_json"))),
                        "|".join(_split_pipe(d.get("categories_json"))),
                        "|".join(_split_pipe(d.get("tags_json"))),
                        d.get("cover_image_url", ""), d.get("best_seasons", ""),
                        d.get("transport_access", ""), d.get("status", "DRAFT"),
                    ])
            elif mod == "packages":
                db_rows = c.execute("SELECT * FROM packages WHERE status != 'ARCHIVED' ORDER BY created_at DESC").fetchall()
                for r in db_rows:
                    d = dict(r)
                    export_rows.append([
                        d["id"], d["title"], d["destination"], d["category"], d["description"],
                        d["price_inr"], d.get("discounted_price_inr", 0), d["duration_days"],
                        d["duration_nights"], d.get("min_group_size", 1), d.get("max_group_size", 20),
                        "|".join(_split_pipe(d.get("highlights_json"))),
                        "|".join(_split_pipe(d.get("inclusions_json"))),
                        "|".join(_split_pipe(d.get("exclusions_json"))),
                        d.get("cover_image_url", ""), d.get("status", "DRAFT"),
                    ])
            elif mod == "activities":
                db_rows = c.execute("SELECT * FROM activities WHERE status != 'ARCHIVED' ORDER BY created_at DESC").fetchall()
                for r in db_rows:
                    d = dict(r)
                    export_rows.append([
                        d["id"], d["title"], d["category"], d["location"], d["destination"],
                        d["duration"], d["price_inr"], d.get("difficulty", "Easy"),
                        d.get("description", ""), "|".join(_split_pipe(d.get("highlights_json"))),
                        "|".join(_split_pipe(d.get("inclusions_json"))),
                        d.get("available_slots", 0), d.get("operator_id", ""),
                        d.get("image_url", ""), d.get("status", "DRAFT"),
                    ])
            elif mod == "itineraries":
                db_rows = c.execute("SELECT * FROM itineraries WHERE status != 'ARCHIVED' ORDER BY updated_at DESC").fetchall()
                for r in db_rows:
                    d = dict(r)
                    export_rows.append([
                        d["id"], d["title"], d.get("destination_id", ""), d.get("destination_name", ""),
                        d.get("package_id", ""), d.get("duration_days", 1), d.get("summary", ""),
                        d.get("days_json", "[]"), "|".join(_split_pipe(d.get("tags_json"))),
                        d.get("status", "DRAFT"),
                    ])
            elif mod == "stays":
                db_rows = c.execute("SELECT * FROM stays WHERE status != 'DELETED' ORDER BY updated_at DESC").fetchall()
                for r in db_rows:
                    d = dict(r)
                    export_rows.append([
                        d["id"], d.get("operator_id", ""), d["name"], d["category"],
                        d["location"], d["destination"], d["price_per_night_inr"],
                        d.get("available_rooms", 0), "|".join(_split_pipe(d.get("amenities_json"))),
                        d.get("description", ""), d.get("image_url", ""), d.get("status", "DRAFT"),
                    ])
            elif mod == "transport":
                db_rows = c.execute(
                    """
                    SELECT s.*, r.origin_name, r.destination_name
                    FROM private_bus_schedules s
                    JOIN private_bus_routes r ON s.route_id = r.id
                    ORDER BY s.id ASC
                    """
                ).fetchall()
                for r in db_rows:
                    d = dict(r)
                    cap = "".join(ch for ch in str(d.get("typical_capacity") or "30") if ch.isdigit()) or "30"
                    export_rows.append([
                        d["id"], d.get("operator_id", ""), d["operator_name"],
                        d["origin_name"], d["destination_name"],
                        d.get("vehicle_type", "BUS"), d["bus_type"], d["departure_time"],
                        d["arrival_time"], d["duration"], d["min_fare_inr"],
                        int(cap), d.get("live_available_seats", 0),
                        "PUBLISHED" if d.get("is_active") else "DRAFT",
                    ])

        data = build_xlsx_bytes(spec["sheet_name"], cols, export_rows)
        return f"roamingiq_{mod}_export.xlsx", data, len(export_rows)


excel_service = ExcelIntegrationService()
