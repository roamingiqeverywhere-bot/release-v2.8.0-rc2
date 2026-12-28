"""Retrieve the December 2026 India lodging directory via the official Azure mirror.

The two partitions and file sizes are from Overture's published STAC records.
Download only fully validated Parquet column chunks, never use sparse files
as complete databases. No credentials, paid API, or production database.
Requires pyarrow and aiohttp.
"""
import argparse, asyncio, aiohttp, os, pyarrow.parquet as pq, pyarrow.compute as pc, csv, pathlib, time, struct, tempfile
from urllib.request import Request, urlopen
from collections import Counter
from dataclasses import dataclass

WORKDIR = None
OUTPUT = None

BASE="https://overturemapswestus2.blob.core.windows.net/release/2026-12-16.0/theme=places/type=place/"
PARTS={12:(799520870,"part-00012-f053aff0-1e3d-5802-b17e-c77ff8b7145b-c000.zstd.parquet"),14:(809963904,"part-00014-eaca0026-27cc-5d1d-8b78-6c053ff70ca1-c000.zstd.parquet")}
COUNTRY="addresses.list.element.country"
FIELDS=['id','confidence','addresses.list.element.freeform','addresses.list.element.locality','addresses.list.element.postcode','addresses.list.element.region',COUNTRY,'names.primary','operating_status','taxonomy.primary','taxonomy.hierarchy.list.element','bbox.xmin','bbox.ymin','websites.list.element','phones.list.element']
KEYS="source_id name category locality region address postcode latitude longitude confidence operating_status website phone source_release country".split()
def chunk(col):
 starts=[v for v in (col.data_page_offset,col.dictionary_page_offset) if v and v>0]
 start=min(starts);return start,start+col.total_compressed_size-1
def merge(parts,gap=50000):
 out=[]
 for a,b in sorted(parts):
  if out and a<=out[-1][1]+gap:
   out[-1]=(out[-1][0],max(b,out[-1][1]))
  else:out.append((a,b))
 return out
@dataclass
class Part:
 n:int
 size:int
 fn:str
 def __post_init__(self):
  self.file=str(WORKDIR / f'part{self.n}.parquet')
  self.fd=os.open(self.file,os.O_RDWR)
  self.md=pq.ParquetFile(self.file).metadata
  self.idx={self.md.row_group(0).column(i).path_in_schema:i for i in range(self.md.num_columns)}
  self.candidates=[]
  for n in range(self.md.num_row_groups):
   g=self.md.row_group(n)
   def passes(field,lo,hi):
    s=g.column(self.idx[field]).statistics
    return s is None or not s.has_min_max or (s.min<=hi and s.max>=lo)
   if passes('bbox.xmin',67,98) and passes('bbox.ymin',6,38) and passes(COUNTRY,'IN','IN'):
    self.candidates.append(n)
  self.url=BASE+self.fn
 def region(self,n,key):return chunk(self.md.row_group(n).column(self.idx[key]))
async def download(parts,requests,phase):
 # Direct publisher Azure host; no credentials. Verify every response before writing.
 timeout=aiohttp.ClientTimeout(total=120,sock_read=90)
 connector=aiohttp.TCPConnector(limit=12)
 done=0; volume=0; start=time.monotonic()
 jobs=asyncio.Queue()
 for job in requests:jobs.put_nowait(job)
 print(phase,len(requests),'ranges',sum(b-a+1 for p,a,b in requests)//1_000_000,'MB',flush=True)
 async with aiohttp.ClientSession(timeout=timeout,connector=connector,trust_env=True) as session:
  async def worker():
   nonlocal done,volume
   while not jobs.empty():
    try:p,a,b=jobs.get_nowait()
    except asyncio.QueueEmpty:return
    for attempt in range(3):
     try:
      async with session.get(p.url,headers={'Range':f'bytes={a}-{b}'}) as response:
       if response.status in (401,403):raise PermissionError(f'Remote access denied: {response.status}')
       if response.status!=206:raise RuntimeError(f'Range HTTP {response.status}')
       if response.headers.get('Content-Range')!=f'bytes {a}-{b}/{p.size}':raise RuntimeError('range mismatch')
       data=await response.read()
       if len(data)!=b-a+1:raise RuntimeError('length mismatch')
       os.pwrite(p.fd,data,a)
       done+=1;volume+=len(data)
       if done%50==0 or done==len(requests):
        print(phase,done,'/',len(requests),round(volume/1_000_000,1),'MB',int(time.monotonic()-start),'s',flush=True)
       break
     except PermissionError:raise
     except (aiohttp.ClientError,asyncio.TimeoutError,RuntimeError) as err:
      if attempt==2:raise
      await asyncio.sleep(2**attempt)
  await asyncio.gather(*(worker() for _ in range(12)))
async def main():
 parts=[Part(n,*s) for n,s in PARTS.items()]
 country_jobs=[]
 for p in parts:
  for n in p.candidates:
   country_jobs.append((p,*p.region(n,COUNTRY)))
 await download(parts,country_jobs,'country')
 chosen={}
 for p in parts:
  reader=pq.ParquetFile(p.file)
  selected=[]
  for n in p.candidates:
   arr=reader.read_row_group(n,columns=[COUNTRY]).column('addresses').to_pylist()
   if any(any(a and a.get('country')=='IN' for a in (addrs or [])) for addrs in arr):selected.append(n)
  chosen[p.n]=selected
  print(p.n,'country-confirmed groups',len(selected),flush=True)
 data_jobs=[]
 for p in parts:
  for n in chosen[p.n]:
   data_jobs.extend((p,*r) for r in merge([p.region(n,f) for f in FIELDS if f!=COUNTRY]))
 await download(parts,data_jobs,'lodging data')
 result={}
 for p in parts:
  reader=pq.ParquetFile(p.file)
  for n in chosen[p.n]:
   table=reader.read_row_group(n,columns=FIELDS)
   hierarchy=table.column('taxonomy').combine_chunks().field('hierarchy')
   matches=pc.equal(pc.list_flatten(hierarchy),'lodging')
   ids=pc.unique(pc.filter(pc.list_parent_indices(hierarchy),pc.fill_null(matches,False)))
   if len(ids)==0:continue
   table=table.take(ids)
   for row in table.to_pylist():
    name=(row['names'] or {}).get('primary')
    tax=row['taxonomy'] or {}
    co=row['confidence'];status=row['operating_status'] or 'unknown'
    bbox=row['bbox'] or {};lon=bbox.get('xmin');lat=bbox.get('ymin')
    addr=next((a for a in (row['addresses'] or []) if a and a.get('country')=='IN'),None)
    if not addr or not name or not name.strip() or not tax.get('primary') or 'lodging' not in (tax.get('hierarchy') or []):continue
    if co is None or not 0<co<=1 or status=='permanently_closed' or lat is None or lon is None or not (6<=lat<=38 and 67<=lon<=98):continue
    postcode=addr.get('postcode') or ''
    if len(postcode.strip())>30:postcode=''
    values=dict(zip(KEYS,[row['id'],name,tax['primary'],addr.get('locality') or '',addr.get('region') or '',addr.get('freeform') or '',postcode,lat,lon,co,status,(row.get('websites') or [''])[0],(row.get('phones') or [''])[0],'2026-12-16.0','IN']))
    if not values['source_id']:continue
    if values['source_id'] not in result or co>result[values['source_id']]['confidence']:result[values['source_id']]=values
  print(p.n,'completed; cumulative records',len(result),flush=True)
 if not result:raise RuntimeError('No valid records')
 output=OUTPUT
 with output.with_suffix('.partial').open('w',newline='',encoding='utf-8') as f:
  writer=csv.DictWriter(f,fieldnames=KEYS);writer.writeheader();writer.writerows(result.values())
 output.with_suffix('.partial').replace(output)
 print('DONE',len(result),Counter(v['category'] for v in result.values()),flush=True)
 for p in parts:os.close(p.fd)
def prepare(n, size, filename):
    url=BASE+filename
    def get(start,end):
        with urlopen(Request(url,headers={'Range':f'bytes={start}-{end}'}),timeout=90) as response:
            if response.status!=206 or response.headers.get('Content-Range')!=f'bytes {start}-{end}/{size}':
                raise RuntimeError('Unexpected source response')
            data=response.read()
            if len(data)!=end-start+1:raise RuntimeError('Incorrect source response size')
            return data
    tail=get(size-8,size-1)
    if tail[-4:]!=b'PAR1':raise RuntimeError('Not a Parquet file')
    length=struct.unpack('<I',tail[:4])[0]
    if not 8<length<16*1024*1024:raise RuntimeError('Unexpected footer size')
    footer=get(size-8-length,size-1)
    with (WORKDIR/f'part{n}.parquet').open('wb') as f:
        f.write(b'PAR1');f.seek(size-len(footer));f.write(footer)
    print(n,'validated footer',len(footer),'bytes',flush=True)

if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output',required=True,type=pathlib.Path)
    args=parser.parse_args()
    OUTPUT=args.output.resolve()
    with tempfile.TemporaryDirectory(prefix='roamingiq-lodging-') as temp:
        WORKDIR=pathlib.Path(temp)
        for n, (size, filename) in PARTS.items():prepare(n,size,filename)
        asyncio.run(main())
