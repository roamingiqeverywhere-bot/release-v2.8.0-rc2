"""Extract lodging from a complete, checksum-verified Geofabrik India PBF.

Offline batch only: no API keys or public Overpass traffic. The extract's
polygon determines coverage; it is not a legal claim about borders. Retain
OSM records separately (ODbL). Use source/nearby settlement labels where known.
Install osmium for this offline script, not the web server.
"""
import argparse
import collections
import csv
from datetime import date
import math
from pathlib import Path
import os

from backend.app.services.hotel_discovery import OSM_FIELDS, OSM_CATEGORIES, clean_osm


def extract(pbf, output, release):
    import osmium
    date.fromisoformat(release)
    properties = {}
    places = collections.defaultdict(list)
    place_types={"city","town","village","hamlet","suburb","neighbourhood"}
    def cell(lat,lon): return math.floor(lat*10),math.floor(lon*10)
    def capture(tags, sid, lat, lon):
        cat=tags.get("tourism","")
        if cat not in OSM_CATEGORIES or not tags.get("name") or not(6<=lat<=38 and 67<=lon<=98): return
        # Do not claim explicit non-India addresses, even within extract border.
        if tags.get("addr:country", "IN").upper() not in {"IN", "INDIA"}: return
        if any(tags.get(k) in {"yes","true","1"} for k in ("disused","abandoned","demolished","closed")): return
        locality=next((tags.get(k) for k in ("addr:city","addr:town","addr:village","addr:suburb","addr:district") if tags.get(k)), "")
        addr=", ".join(tags.get(k) for k in ("addr:housenumber","addr:street","addr:suburb","addr:full") if tags.get(k))
        properties[sid]=dict(source_id=sid,name=tags.get("name"),category=cat,locality=locality,region=tags.get("addr:state",""),address=addr,postcode=tags.get("addr:postcode",""),latitude=lat,longitude=lon,website=tags.get("contact:website") or tags.get("website",""),phone=tags.get("contact:phone") or tags.get("phone",""),source_release=release,country="IN")
    class Handler(osmium.SimpleHandler):
        def node(self,n):
            if not n.location.valid(): return
            lat,lon=n.location.lat,n.location.lon
            if n.tags.get("place") in place_types and n.tags.get("name") and 6<=lat<=38 and 67<=lon<=98:
                places[cell(lat,lon)].append((lat,lon,n.tags.get("name")))
            capture(n.tags,f"node/{n.id}",lat,lon)
        def way(self,w):
            if w.tags.get("tourism", "") not in OSM_CATEGORIES or not w.tags.get("name"): return
            coords=[(n.location.lat,n.location.lon) for n in w.nodes if n.location.valid()]
            if coords:
                # Use an actual member node closest to mean; no synthetic location outside geometry.
                a=sum(p[0] for p in coords)/len(coords); b=sum(p[1] for p in coords)/len(coords)
                lat,lon=min(coords,key=lambda p:(p[0]-a)**2+(p[1]-b)**2)
                capture(w.tags,f"way/{w.id}",lat,lon)
        def area(self,a):
            if a.from_way() or a.tags.get("tourism", "") not in OSM_CATEGORIES or not a.tags.get("name"): return
            coords=[(n.location.lat,n.location.lon) for ring in a.outer_rings() for n in ring if n.location.valid()]
            if coords:
                x=sum(p[0] for p in coords)/len(coords); y=sum(p[1] for p in coords)/len(coords)
                lat,lon=min(coords,key=lambda p:(p[0]-x)**2+(p[1]-y)**2)
                capture(a.tags,f"relation/{a.orig_id()}",lat,lon)
    handler=Handler()
    processor=(osmium.FileProcessor(str(pbf)).with_locations("flex_mem")
               .with_areas(osmium.filter.KeyFilter("tourism"))
               .with_filter(osmium.filter.KeyFilter("tourism","place")))
    for entry in processor:
        kind=entry.type_str()
        if kind=="n": handler.node(entry)
        elif kind=="w": handler.way(entry)
        elif kind=="a": handler.area(entry)
    # If the locality tag is missing, attach a clearly marked nearest named
    # settlement from the same dataset, only within 10km; never infer address.
    for row in properties.values():
        if row["locality"]: continue
        lat,lon=row["latitude"],row["longitude"]; i,j=cell(lat,lon)
        scale=math.cos(math.radians(lat))
        nearby=[p for x in range(i-2,i+3) for y in range(j-2,j+3) for p in places.get((x,y),[])]
        if nearby:
            p=min(nearby,key=lambda p:(p[0]-lat)**2+((p[1]-lon)*scale)**2)
            if math.hypot(p[0]-lat,(p[1]-lon)*scale)*111<=10:
                row["locality"]="Near "+p[2]
    if not properties: raise ValueError("No named lodging found; refusing empty snapshot")
    temp=output.with_suffix(".partial")
    with temp.open("w",encoding="utf-8",newline="") as f:
        writer=csv.DictWriter(f,fieldnames=(*OSM_FIELDS,"country"));writer.writeheader()
        for row in sorted(properties.values(),key=lambda r:r["source_id"]):
            writer.writerow(dict(zip(OSM_FIELDS,clean_osm(row)))|{"country":"IN"})
    os.replace(temp,output)
    print(f"Extracted {len(properties)} distinct named OSM entities ({release}); not verified available rooms.")

if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("pbf",type=Path);parser.add_argument("output",type=Path);parser.add_argument("--release",required=True)
    a=parser.parse_args();extract(a.pbf,a.output,a.release)
