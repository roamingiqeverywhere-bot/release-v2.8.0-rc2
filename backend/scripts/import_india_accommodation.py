"""Import a validated Overture CSV into the separate directory (dry-run by default)."""
import argparse
import csv
from pathlib import Path
from backend.app.services.accommodation_directory import clean, import_snapshot

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("csv_file", type=Path)
    parser.add_argument("--apply", action="store_true")
    parser.add_argument("--replace-full-snapshot", action="store_true",
                        help="Deactivate old rows, only after a fully verified nationwide extract.")
    args = parser.parse_args()
    with args.csv_file.open(newline="", encoding="utf-8") as f:
        rows = list(csv.DictReader(f))
    if not rows:
        parser.error("No listings")
    unique = {clean(row)[0] for row in rows}
    if len(unique) != len(rows):
        parser.error("Duplicate source IDs")
    releases = {row["source_release"] for row in rows}
    if len(releases) != 1:
        parser.error("Mixed source releases")
    print(f"Validated {len(rows)} directory records from {next(iter(releases))}")
    if args.apply:
        print(f"Imported {import_snapshot(rows, replace=args.replace_full_snapshot)} records")
    else:
        print("Dry run only; database unchanged.")

if __name__ == "__main__":
    main()
