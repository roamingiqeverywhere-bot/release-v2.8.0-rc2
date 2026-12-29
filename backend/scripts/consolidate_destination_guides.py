"""Consolidate reviewed same-name guides. Dry-run by default; run after alias-aware backend is deployed.

Archive source records, preserve full original guide payloads, and atomically remap scoped references.
Never merge different towns or shared attractions across legitimate regional guides.
"""
import argparse
import json
import re
import time
from backend.app.core.db import connect, connect_write_tx

# Reviewed explicit pairs, including a spelling variant and expanded city guide.
PAIRS = [
 ("dest_bhandara","dest_bhandara_lakes"),("dest_bhandardara","dest_bhandardara_camping"),
 ("dest_bhusawal","dest_bhusrwal"),("dest_dharashiv","dest_dharashiv_heritage"),
 ("dest_gadchiroli","dest_gadchiroli_tribal"),("dest_gondia","dest_gondia_forests"),
 ("dest_hingoli","dest_hingoli_temples"),("dest_igatpuri","dest_igatpuri_monsoon"),
 ("dest_lonavala","dest_lonavala_expanded"),("dest_matheran","dest_matheran_heritage_train"),
 ("dest_panchgani","dest_panchgani_tableland"),("dest_satara","dest_satara_valley"),
 ("dest_trimbakeshwar","dest_trimbakeshwar_jyotirlinga"),("dest_wardha_sevagram","dest_wardha"),
 ("dest_washim","dest_washim_spiritual"),("dest_yavatmal_wildlife","dest_yavatmal"),
 ("dest_mahabaleshwar","dest_mahabaleshwar_hills")
]
ARRAY_COLUMNS=("highlights_json","categories_json","tags_json","gallery_json","top_attractions_json",
               "famous_foods_json","popular_stay_areas_json","local_experiences_json","safety_tips_json")
def parse(raw,default):
    if not raw: return default
    return json.loads(raw) if isinstance(raw,str) else raw

def norm(value):
    return re.sub(r"[^\w]+"," ",str(value or "").casefold()).strip()

def identity(value):
    if isinstance(value,dict):
        return norm(value.get("name") or value.get("title") or value.get("id")) or json.dumps(value,sort_keys=True)
    return norm(value)

def genuine(item):
    url=str(item.get("image_url") or "")
    return bool(url and item.get("image_rights")!="AI_GENERATED" and "ai-illustrations" not in url and "unsplash" not in url)

def combine(left,right):
    out={}
    for item in [*left,*right]:
        k=identity(item)
        if k not in out:
            out[k]=item
        elif isinstance(item,dict) and isinstance(out[k],dict):
            old=out[k]
            merged={**item,**{a:b for a,b in old.items() if b not in ("",None,[],{})}}
            # Preserve genuine image provenance as one bundle, never mix credits.
            if genuine(item) and not genuine(old):
                for field in set(old)|set(item):
                    if field.startswith("image_"):
                        merged.pop(field,None)
                        if field in item: merged[field]=item[field]
            out[k]=merged
    return list(out.values())

def merge_guides(a,b):
    # Better day plan wins; keep the other plan as an explicitly separate alternative.
    result={**b,**{k:v for k,v in a.items() if v not in (None,"",[],{})}}
    for key in ("rich_attractions","stay_recommendations","local_food_guide","safety_tips","travel_tips","highlights"):
        x,y=a.get(key),b.get(key)
        if isinstance(x,list) or isinstance(y,list):
            result[key]=combine(x if isinstance(x,list) else [],y if isinstance(y,list) else [])
    x,y=a.get("day_itinerary",[]),b.get("day_itinerary",[])
    if isinstance(x,list) and isinstance(y,list):
        primary,alternate=(y,x) if len(y)>len(x) else (x,y)
        result["day_itinerary"]=primary
        if alternate and alternate!=primary:
            result["alternate_itineraries"]=list(a.get("alternate_itineraries") or [])+[alternate]
    for key in ("transport_guide",):
        if isinstance(a.get(key),dict) and isinstance(b.get(key),dict):
            result[key]={**b[key],**a[key]}
    return result

def consolidate(c, apply=False):
    report=[]
    for target,source in PAIRS:
        rows=c.execute("SELECT * FROM destinations WHERE id IN (?,?)",(target,source)).fetchall()
        records={r["id"]:dict(r) for r in rows}
        if target not in records or source not in records: raise ValueError("Missing reviewed row: "+source)
        a,b=records[target],records[source]
        ag,bg=parse(a["guide_json"],{}),parse(b["guide_json"],{})
        if b["status"]=="ARCHIVED" and bg.get("canonical_destination_id")==target: continue
        if a["state"]!=b["state"] or a["status"]!="PUBLISHED": raise ValueError("Review canonical destination: "+target)
        merged=merge_guides(ag,bg)
        report.append({"keep":target,"archive":source,"attractions_before":[len(ag.get("rich_attractions",[])),len(bg.get("rich_attractions",[]))],"attractions_after":len(merged.get("rich_attractions",[]))})
        if not apply: continue
        # Preserve both original snapshots. The archived guide retains its original content.
        backup="destination_merge_backup:"+source
        c.execute("INSERT INTO platform_settings(key,value_json,updated_at) VALUES (?,?,?) ON CONFLICT(key) DO NOTHING",
                  (backup,json.dumps({"canonical":a,"duplicate":b}),time.time()))
        updates={"guide_json":json.dumps(merged),"updated_at":time.time()}
        for key in ARRAY_COLUMNS:
            updates[key]=json.dumps(combine(parse(a.get(key),[]),parse(b.get(key),[])))
        for key in ("cover_image_url","overview","description","history_culture","best_seasons","weather_notes","transport_access","source_url","license_attribution"):
            if not a.get(key) and b.get(key): updates[key]=b[key]
        c.execute("UPDATE destinations SET "+",".join(k+"=?" for k in updates)+" WHERE id=?",(*updates.values(),target))
        # Remap scoped pass bookings; never change amounts, transaction IDs or booking history.
        c.execute("UPDATE bookings SET sub_item_id=? WHERE category='MEMBERSHIP' AND item_id='plan_daily' AND sub_item_id=?",(target,source))
        # Do not overwrite existing saved/legacy items with conflicting uniqueness constraints.
        for table,idcol,extra in (("saved_items","item_id"," AND item_type='DESTINATION'"),("user_unlocks","destination_id","")):
            conflicts=c.execute("SELECT COUNT(*) AS n FROM "+table+" a WHERE a."+idcol+"=?"+(" AND a.item_type='DESTINATION'" if extra else "")+" AND EXISTS(SELECT 1 FROM "+table+" b WHERE b.user_id=a.user_id AND b."+idcol+"=?"+(" AND b.item_type='DESTINATION'" if extra else "")+")",(source,target)).fetchone()["n"]
            if conflicts: raise ValueError("Reference conflict; review "+table+" for "+source)
            c.execute("UPDATE "+table+" SET "+idcol+"=? WHERE "+idcol+"=?"+extra,(target,source))
        bg["canonical_destination_id"]=target
        c.execute("UPDATE destinations SET guide_json=?,status='ARCHIVED',is_published=0,updated_at=? WHERE id=?",(json.dumps(bg),time.time(),source))
    return report

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--apply",action="store_true")
    args=p.parse_args()
    if args.apply:
        with connect_write_tx() as c: report=consolidate(c,True)
    else:
        with connect() as c: report=consolidate(c)
    print(json.dumps({"applied":args.apply,"pairs":report},indent=2))
if __name__=="__main__": main()
