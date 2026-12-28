"""Validate an OSM directory snapshot; dry-run unless --apply is supplied."""
import argparse
import csv
from pathlib import Path
from backend.app.services.hotel_discovery import clean_osm, import_osm_snapshot

if __name__=="__main__":
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("csv_file",type=Path);p.add_argument("--apply",action="store_true");p.add_argument("--replace-full-snapshot",action="store_true")
    a=p.parse_args()
    with a.csv_file.open(encoding="utf-8",newline="") as f: rows=list(csv.DictReader(f))
    cleaned=[clean_osm(r) for r in rows]
    if not cleaned or len({r[0] for r in cleaned})!=len(cleaned) or len({r[-1] for r in cleaned})!=1: p.error("Empty, duplicate or mixed-release snapshot")
    print(f"Validated {len(cleaned)} OSM listings")
    if a.apply: print(f"Imported {import_osm_snapshot(rows,replace=a.replace_full_snapshot)} listings")
