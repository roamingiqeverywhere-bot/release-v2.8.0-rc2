# India accommodation directory (admin pilot)

Separate from operator-managed `stays`, packages, booking/payment inventory and existing destination guides. The website's customer-facing bus, train, flight and hotel controls remain unchanged. Open-data features must never be shown as confirmed availability or price.

## Data source

[Overture Places December 2026 release](https://docs.overturemaps.org/guides/places/), pinned to `2026-12-16.0`. No paid API, key or recurring provider fee. The extract filters the official open dataset by a named lodging taxonomy record with an explicit India address, nonzero source confidence and no permanently closed status, across India's approximate geographic bounds. Includes source ID, subtype, address components, approximate location, confidence, release and reported operating status where supplied. Missing information stays blank. Coverage is not exhaustive; confidence and reported operating status do not verify current operation, rates, room inventory or ownership.

Places uses CDLA Permissive 2.0, Apache 2.0 and CC0 sources. See [per-provider attribution, licenses and notices](https://docs.overturemaps.org/attribution/#places), including [Foursquare copyright/NOTICE](https://opensource.foursquare.com/). Credit: Overture Maps Foundation, overturemaps.org. Do not mix with OSM-derived data without reviewing ODbL obligations. Preserve applicable license text and attribution if distributing the dataset. No customer information, supplier credentials, contacts, ratings, scraped images or invented stock are imported.

## Verify on a preview database first

Run on a workstation; avoid paid CI, remote database reads for the export, or downloading from a production request handler. DuckDB 1.5+ with httpfs installed is required:

```sh
python -m pip install 'duckdb>=1.5'
python backend/scripts/extract_india_accommodation.py --output india_accommodation.csv
# Use --bbox 73.6 15.0 74.2 15.8 for a geographically limited preview, not a full snapshot.
python -m backend.scripts.import_india_accommodation india_accommodation.csv
python -m backend.database.migrations.migrate --validate
# DATABASE_URL must point to a disposable preview database before either command below:
python -m backend.database.migrations.migrate --apply
python -m backend.scripts.import_india_accommodation india_accommodation.csv --apply
```

The import validates every row before database writes, normalizes by stable GERS ID, batches parameterized upserts and uses one transaction. It does not modify operator stays. Default reimport only updates/inserts directory rows. The explicit `--replace-full-snapshot` switch deactivates previously imported directory rows absent from the new full extract; never use it on partial or failed downloads. Confirm row counts, release, category and geographic distribution before refreshing. Refresh monthly with a newer pinned official release after reviewing schema and source terms.

Admin Control Centre → India stay directory; authenticated `GET /api/v1/admin/accommodation-directory?q=Pune&limit=30&offset=0`. Catalog permission required. No public link or booking endpoint. Review source findings and obtain supplier approval before displaying bookable accommodation.

### Alternate official Azure mirror, December 2026 release

If remote DuckDB S3 reads are unavailable, the pinned December snapshot can be extracted via the official Azure mirror using `python -m pip install pyarrow aiohttp` and:

```sh
python backend/scripts/extract_india_accommodation_azure.py --output india_accommodation.csv
```

The two published STAC partition bounds cover India. This fallback verifies each HTTP byte-range, reads complete projected column chunks, filters on the explicit India country code and lodging taxonomy, and writes the finished CSV atomically. Its sparse temporary Parquet files are incomplete and must not be used as general-purpose datasets. This fallback is pinned to the December release; review the official STAC manifest and update file sizes/paths before using a different release.

Redistributed data/API must retain the full upstream notices in [accommodation_licenses](../data/accommodation_licenses), including the [Foursquare OS Places notice](../data/accommodation_licenses/Foursquare-NOTICE.txt), the CDLA Permissive 2.0 agreement, Apache 2.0 license and CC0 text. The transformation selects and normalizes a subset of Overture Places, without changing coordinates, source name or claimed operating status.

Quality handling: extremely long source postal-code strings (over 30 characters) are omitted rather than used as an address or fabricated PIN. The December extract contained 26 such source values; all underlying listings were retained.
