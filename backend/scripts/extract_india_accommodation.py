"""Extract explicitly India-addressed lodging from a pinned Overture Places release.

Run offline on a workstation, not on Cloud Run. No credentials or paid API.
The CSV contains source records, not availability or reservations.
"""
import argparse
import os
import json
from urllib.request import urlopen
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import uuid
import re

DEFAULT_RELEASE = "2026-12-16.0"
# Verified against published STAC item bounds: only partitions 12 and 14 intersect India.
DEFAULT_PARTS = [
    "part-00012-f053aff0-1e3d-5802-b17e-c77ff8b7145b-c000.zstd.parquet",
    "part-00014-eaca0026-27cc-5d1d-8b78-6c053ff70ca1-c000.zstd.parquet",
]

def source_files(release, bounds):
    prefix = f"https://overturemaps-us-west-2.s3.us-west-2.amazonaws.com/release/{release}/theme=places/type=place/"
    west, south, east, north = bounds
    if release == DEFAULT_RELEASE and 67 <= west < east <= 98 and 6 <= south < north <= 38:
        return [prefix + part for part in DEFAULT_PARTS]
    stac = f"https://stac.overturemaps.org/{release}/places/place/"
    def fetch(url):
        if not url.startswith(stac):
            raise ValueError("Unexpected source URL")
        with urlopen(url, timeout=45) as response:
            return json.load(response)
    collection = fetch(stac + "collection.json")
    urls = [link["href"] for link in collection["links"] if link["rel"] == "item"]
    if not urls or len(urls) != collection["partition:file_count"]:
        raise RuntimeError("Incomplete STAC partition manifest")
    with ThreadPoolExecutor(max_workers=6) as pool:
        items = list(pool.map(fetch, urls))
    files = []
    for item in items:
        x1, y1, x2, y2 = item["bbox"]
        if x1 <= east and x2 >= west and y1 <= north and y2 >= south:
            url = item["assets"]["aws"]["href"]
            if not url.startswith(prefix) or not re.fullmatch(r"part-[a-zA-Z0-9.-]+\.parquet", url.removeprefix(prefix)):
                raise ValueError("Unexpected GeoParquet path")
            files.append(url)
    if not files:
        raise RuntimeError("No matching partitions")
    return files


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
    source = source_files(release, (west, south, east, north))
    source_sql = "[" + ", ".join(repr(url) for url in source) + "]"
    # Country code, not bounding box alone, is authoritative for this extract.
    query = f"""
        WITH candidates AS (
            SELECT id AS source_id, names.primary AS name,
                   taxonomy.primary AS category,
                   list_filter(addresses, lambda a: a.country = 'IN')[1] AS addr,
                   bbox.xmin AS longitude, bbox.ymin AS latitude,
                   confidence, coalesce(operating_status, 'unknown') AS operating_status, coalesce(websites[1], '') AS website, coalesce(phones[1], '') AS phone
            FROM read_parquet({source_sql}, hive_partitioning=1)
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
               CASE WHEN length(trim(coalesce(addr.postcode, ''))) <= 30 THEN coalesce(addr.postcode, '') ELSE '' END AS postcode,
               latitude, longitude, confidence, operating_status, website, phone,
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
