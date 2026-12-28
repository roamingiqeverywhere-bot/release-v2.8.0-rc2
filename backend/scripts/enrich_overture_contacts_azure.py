"""Enrich the exact pinned December Overture lodging snapshot with source phone/website.

Reads only the official GeoParquet ID and contact columns on overlapping row groups,
joins on immutable source ID, validates all input IDs were found, and writes atomically.
No third-party API keys. Keep output detached from sellable inventory.
"""
import argparse, asyncio, csv, pathlib, tempfile
import pyarrow.parquet as pq
from backend.scripts import extract_india_accommodation_azure as az
from backend.app.services.accommodation_directory import clean, COLUMNS

async def enrich(source, output):
    with source.open(encoding='utf-8',newline='') as f:
        reader=csv.DictReader(f);fields=list(reader.fieldnames);rows=list(reader)
    if not rows or {r['source_release'] for r in rows}!={'2026-12-16.0'}:
        raise ValueError('Only the full pinned December snapshot is supported')
    ids={r['source_id'] for r in rows}
    if len(ids)!=len(rows):raise ValueError('Duplicate source IDs')
    with tempfile.TemporaryDirectory(prefix='overture-contact-') as temp:
        az.WORKDIR=pathlib.Path(temp)
        for n,(size,name) in az.PARTS.items(): az.prepare(n,size,name)
        parts=[az.Part(n,*s) for n,s in az.PARTS.items()]
        try:
            # Read candidate group IDs first; avoid unnecessary phone/website pages.
            await az.download(parts,[(p,*p.region(n,'id')) for p in parts for n in p.candidates],'source IDs')
            selected={};found=set()
            for p in parts:
                reader=pq.ParquetFile(p.file);selected[p.n]=[]
                for n in p.candidates:
                    row_ids=reader.read_row_group(n,columns=['id']).column('id').to_pylist()
                    match=ids.intersection(row_ids)
                    if match:
                        found.update(match);selected[p.n].append(n)
                print(p.n,'matching row groups',len(selected[p.n]),flush=True)
            if found!=ids:raise ValueError(f'Source ID coverage mismatch: {len(found)}/{len(ids)}')
            keys=['websites.list.element','phones.list.element']
            jobs=[]
            for p in parts:
                for n in selected[p.n]:
                    jobs.extend((p,*rng) for rng in az.merge([p.region(n,k) for k in keys]))
            await az.download(parts,jobs,'contact fields')
            contacts={}
            for p in parts:
                reader=pq.ParquetFile(p.file)
                for n in selected[p.n]:
                    for r in reader.read_row_group(n,columns=['id',*keys]).to_pylist():
                        if r['id'] not in ids:continue
                        contacts[r['id']]=((r.get('websites') or [''])[0],(r.get('phones') or [''])[0])
            if set(contacts)!=ids: raise ValueError('Contact IDs incomplete')
            for key in ('website','phone'):
                if key not in fields: fields.append(key)
            tmp=output.with_suffix('.partial');counts={'website':0,'phone':0}
            with tmp.open('w',encoding='utf-8',newline='') as f:
                w=csv.DictWriter(f,fieldnames=fields);w.writeheader()
                for r in rows:
                    r['website'],r['phone']=contacts[r['source_id']]
                    checked=dict(zip(COLUMNS,clean(r)))
                    for k in counts:r[k]=checked[k];counts[k]+=bool(r[k])
                    w.writerow(r)
            tmp.replace(output)
            print('Validated',len(rows),'source IDs;',counts,flush=True)
        finally:
            for p in parts:az.os.close(p.fd)

if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('snapshot',type=pathlib.Path);parser.add_argument('output',type=pathlib.Path)
    a=parser.parse_args();asyncio.run(enrich(a.snapshot,a.output))
