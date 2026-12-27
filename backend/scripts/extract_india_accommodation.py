"""Extract explicitly India-addressed lodging from a pinned Overture Places release.

Run offline on a workstation, not on Cloud Run. No credentials or paid API.
The CSV contains source records, not availability or reservations.
"""
import argparse
import os
from pathlib import Path
import uuid
import re

DEFAULT_RELEASE = "2026-12-16.0"


def extract(output: Path, release: str, bbox: tuple[float, float, float, float] | None = None) -> None:
    import duckdb
    if not re.fullmatch(r"\d{4}-\d{2}-\d{2}\.\d+", release):
        raise ValueError("Invalid release")
    bounds = bbox or (67.0, 6.0, 98.0, 38.0)
    west, south, east, north = map(float, bounds)
    if not (-180 <= west < east <= 180 and -90 <= south < north <= 90):
        raise ValueError("Invalid bounds")
    db = duckdb.connect()
    if os.getenv("DUCKDB_EXTENSION_DIRECTORY"):
        db.execute("SET extension_directory = ?", [os.environ["DUCKDB_EXTENSION_DIRECTORY"]])
    db.execute("INSTALL httpfs")
    db.execute("LOAD httpfs")
    db.execute("SET s3_region='us-west-2'")
    db.execute("SET threads=4")
    source = f"s3://overturemaps-us-west-2/release/{release}/theme=places/type=place/*"
    # Country code, not bounding box alone, is authoritative for this extract.
    query = f"""
        WITH candidates AS (
            SELECT id AS source_id, names.primary AS name,
                   taxonomy.primary AS category,
                   list_filter(addresses, lambda a: a.country = 'IN')[1] AS addr,
                   bbox.xmin AS longitude, bbox.ymin AS latitude,
                   confidence, coalesce(operating_status, 'unknown') AS operating_status
            FROM read_parquet('{source}', hive_partitioning=1)
            WHERE bbox.xmin BETWEEN {west} AND {east}
              AND bbox.ymin BETWEEN {south} AND {north}
              AND list_contains(taxonomy.hierarchy, 'lodging')
              AND list_count(list_filter(addresses, lambda a: a.country = 'IN')) > 0
              AND names.primary IS NOT NULL AND trim(names.primary) <> ''
              AND confidence IS NOT NULL AND confidence > 0
              AND coalesce(operating_status, 'unknown') <> 'permanently_closed'
        )
        SELECT source_id, name, category,
               coalesce(addr.locality, '') AS locality,
               coalesce(addr.region, '') AS region,
               coalesce(addr.freeform, '') AS address,
               coalesce(addr.postcode, '') AS postcode,
               latitude, longitude, confidence, operating_status,
               '{release}' AS source_release, 'IN' AS country
        FROM candidates
        QUALIFY row_number() OVER (PARTITION BY source_id ORDER BY confidence DESC) = 1
    """
    # Never expose an interrupted export as a complete snapshot.
    temp = output.with_name(f".{output.name}.{uuid.uuid4().hex}.partial")
    try:
        db.sql(query).write_csv(str(temp))
        if temp.stat().st_size <= 130:
            raise RuntimeError("No lodging records returned")
        temp.replace(output)
        print(f"Exported {output.name}")
    finally:
        temp.unlink(missing_ok=True)
        db.close()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--release", default=DEFAULT_RELEASE)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--bbox", nargs=4, type=float, help="Optional preview bounds: west south east north")
    args = parser.parse_args()
    extract(args.output, args.release, tuple(args.bbox) if args.bbox else None)
