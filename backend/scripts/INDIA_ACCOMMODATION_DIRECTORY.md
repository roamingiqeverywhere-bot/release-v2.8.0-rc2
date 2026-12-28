# India accommodation directory and keyless public hotel finder

Separate from operator-managed `stays`, packages, booking/payment inventory and existing destination guides. The customer-facing `/hotels/` finder uses these independent directory tables. Existing sellable bus, train, flight and hotel controls remain unchanged. Open-data features must never be shown as confirmed availability or price.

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

Admin inspection endpoint: `GET /api/v1/admin/accommodation-directory?q=Pune&limit=30&offset=0`, catalog permission required. Public `GET /api/v1/hotel-discovery?q=Pune&source=all&limit=25&offset=0` is gated by the distinct `website_hotel_discovery_enabled` branding setting (disabled by default). No hotel booking or payment endpoint. Enable from Admin → Branding only after both verified datasets are loaded and the preview passes.

### Alternate official Azure mirror, December 2026 release

If remote DuckDB S3 reads are unavailable, the pinned December snapshot can be extracted via the official Azure mirror using `python -m pip install pyarrow aiohttp` and:

```sh
python backend/scripts/extract_india_accommodation_azure.py --output india_accommodation.csv
```

The two published STAC partition bounds cover India. This fallback verifies each HTTP byte-range, reads complete projected column chunks, filters on the explicit India country code and lodging taxonomy, and writes the finished CSV atomically. Its sparse temporary Parquet files are incomplete and must not be used as general-purpose datasets. This fallback is pinned to the December release; review the official STAC manifest and update file sizes/paths before using a different release.

Redistributed data/API must retain the full upstream notices in [accommodation_licenses](../data/accommodation_licenses), including the [Foursquare OS Places notice](../data/accommodation_licenses/Foursquare-NOTICE.txt), the CDLA Permissive 2.0 agreement, Apache 2.0 license and CC0 text. The transformation selects and normalizes a subset of Overture Places, without changing coordinates, source name or claimed operating status.

Quality handling: extremely long source postal-code strings (over 30 characters) are omitted rather than used as an address or fabricated PIN. The December extract contained 26 such source values; all underlying listings were retained.

## OpenStreetMap / Geofabrik

Download the complete pinned India extract with its checksum (not per-customer live Overpass calls):

```sh
curl -fL -O https://download.geofabrik.de/asia/india/india-261227.osm.pbf
curl -fL -O https://download.geofabrik.de/asia/india/india-261227.osm.pbf.md5
md5sum -c india-261227.osm.pbf.md5
python -m pip install osmium
python -m backend.scripts.extract_india_osm_accommodation india-261227.osm.pbf india_osm_accommodation.csv --release 2026-12-27
python -m backend.scripts.import_india_osm_accommodation india_osm_accommodation.csv
# Only on verified preview first:
python -m backend.scripts.import_india_osm_accommodation india_osm_accommodation.csv --apply
```

OSM data is licensed under the [Open Database License](https://www.openstreetmap.org/copyright) and credited to OpenStreetMap contributors. Keep it independently extractable from Overture. The OSM CSV includes explicitly tagged named lodging entities; nearest settlements are marked `Near …`, inferred addresses are not invented, and all contact details are unverified public property tags. The extract boundary is determined by Geofabrik and its coverage is not a census or political border assertion. Publish the exact ODbL snapshot (or a compliant redistribution mechanism) with the public finder; keep the copyright and download link current whenever refreshed. Combined search suppresses only exact same-name, same-category cross-source matches within a conservative coordinate tolerance when OSM does not lose contact information; original records remain independently searchable and attributed. Other duplicates may remain.

### Price display and release order

All API rows have `booking_supported=false`, `price_inr=null`, `available_rooms=null`, and `availability_state=NOT_VERIFIED`. India-level planning ranges come from NCHM illustrative pricing segments and an India travel budget guide. They are **not** individual property prices or live quotes. For unclassified accommodation, display price unknown. No dynamic checkout, availability claims, payment or supplier costs. The public user can open the mapped location and any public property contact link.

1. Verify ordered migrations against current main and a preview database; do not overwrite the previously used 022/023 migrations or actual operator data.
2. Import the complete validated Overture and OSM snapshots using a direct database connection in the existing authorized environment. Verify coverage and storage/compute budget before enabling. The reader uses the configured DB, not a public third-party API.
3. Deploy backend first. Test public endpoint disabled; use Admin Branding to enable hotel finder in the preview; smoke test city, state, property, pagination and source filters. Then deploy website. Do not enable production discovery until both datasets imported and public search works through the existing gateway.
4. No additional billing or paid CI. No APK rebuild. If production backend deployment is blocked, keep feature off. Roll back by disabling the hotel finder setting, never touching operator inventory or customer records.

### Verified property photographs
The full OSM extract contained three lodging records with explicit Wikimedia Commons file references under its `tourism` categories. Two were verified against the Commons file descriptions, exact OSM way identifiers, locations and license; the third referenced a different hotel name and was excluded. These two photo annotations display only on an exact matching OSM listing and within a conservative coordinate tolerance; otherwise a neutral “No verified property photo” placeholder is shown. Credit and license links accompany each image. Images use Commons-hosted thumbnails without altering the photo, and no Google/OTA image scraping, stock-image misrepresentation or generated property photos is performed. New photos require property and reuse-rights verification.

### Contact enrichment
OSM imports include existing public phone and website tags. Overture's Places schema also exposes websites and phone numbers; newer extracts from either pinned extraction script request these columns. The previously validated 249,035-record Overture CSV did not include contacts and remains compatible (blank optional contact fields). Re-extract official Overture data to populate contact fields; never scrape private numbers or guess a missing contact. Source contact details are unverified and may be outdated.

### Verified December dataset
The complete 27 Dec Geofabrik India PBF passed its publisher MD5 (`994bb4690bf1c46ee93d17be563f5bd5`). The optimized tag-filtered extractor returned 28,683 distinct named OSM objects, including 14,559 hotels, 5,336 hostels and 5,104 guest houses. 2,909 had phone tags and 2,123 had safe website tags. Combined with the independently validated 249,035 Overture records, the raw source total is 277,718; this is not a unique hotel census or live availability guarantee. Both sources were imported into an isolated SQLite DB and tested in 10 cities, with the exact two verified photo IDs present. The OSM subset is independently downloadable under ODbL at `website/hotels/source/india-osm-accommodation-2026-12-27.csv.gz`; no runtime use of the source archive.

The validated contact-enriched December snapshot used `python -m backend.scripts.enrich_overture_contacts_azure original.csv enriched.csv`; all 249,035 original source IDs and original fields were retained. The published source contact columns yielded 179,838 phone-tagged records and 104,849 website-tagged records; missing/unsafe values remain blank. Together with OSM this is 182,747 phone-tagged and 106,972 website-tagged source records before duplicate suppression, not individually verified contact ownership or a promise of availability. Use the enriched CSV in preview and production imports. For the ODbL snapshot, `gzip -dc website/hotels/source/india-osm-accommodation-2026-12-27.csv.gz > india_osm_accommodation.csv`.
