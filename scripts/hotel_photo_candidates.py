"""Keyless offline review queue. Never writes to the directory or publishes candidates.
python scripts/hotel_photo_candidates.py input.jsonl review.jsonl --limit 20
Feed read-only directory exports with source, source_id, name, latitude, longitude,
locality and optionally OSM tags from an offline extract. The bundled directory
does not include those tags. Reuse the same journal to resume. Failed requests
remain eligible next run. Official galleries are links only unless the owner
has documented a compatible reuse license. Review every candidate visually and
check original file history, credit, license, address and property identity
before adding its exact key and photo metadata to property-photos.js.
"""
import argparse
import html
import json
import re
import subprocess
import time
from pathlib import Path
from urllib.parse import urlencode, unquote

def api(host, **params):
    url='https://'+host+'/w/api.php?'+urlencode(dict(format='json',**params))
    time.sleep(1)
    data=json.loads(subprocess.check_output(['curl','-fsS','--max-time','30','-A',
        'RoamingIQPhotoReview/1.0 (https://roamingiq.in)',url]))
    if 'error' in data:
        raise ValueError(data['error']['code'])
    return data

def identity(row):
    return [row[k] for k in ('source','source_id','name','latitude','longitude')]

def candidates(row):
    tags=row.get('tags',{}) if row['source']=='osm' else {}
    files=set()
    for key in ('image','wikimedia_commons'):
        title=unquote(tags.get(key,'')).removeprefix('https://commons.wikimedia.org/wiki/')
        if title.startswith('File:') and '|' not in title:
            files.add(title)
    q=tags.get('wikidata') or row.get('wikidata','')
    if re.fullmatch('Q[1-9][0-9]*',q):
        claims=api('www.wikidata.org',action='wbgetclaims',entity=q,property='P18')
        for c in claims.get('claims',{}).get('P18',[]):
            name=c['mainsnak'].get('datavalue',{}).get('value')
            if name and c.get('rank')!='deprecated':
                files.add('File:'+name)
    name=re.sub(r'[^\w -]',' ',row['name']).strip()
    city=row.get('locality','')
    if len(name)<3:
        return []
    lookup={'titles':'|'.join(sorted(files)[:5])} if files else dict(generator='search',
        gsrsearch='intitle:"'+name+'" '+(city if city.casefold() not in name.casefold() else ''),
        gsrnamespace=6,gsrlimit=5)
    response=api('commons.wikimedia.org',action='query',prop='imageinfo|coordinates',
        iiprop='url|extmetadata',iiurlwidth=960,**lookup)
    result=[]
    for page in response.get('query',{}).get('pages',{}).values():
        if not page.get('imageinfo'):
            continue
        info=page['imageinfo'][0]
        def field(k):
            value=info.get('extmetadata',{}).get(k,{}).get('value','')
            return html.unescape(re.sub('<[^>]+>','',value)).strip()
        if not re.fullmatch(r'https://creativecommons.org/(licenses/by(-sa)?/[234]\.0|publicdomain/zero/1\.0)/?',field('LicenseUrl')):
            continue
        if not field('Artist') or not info.get('thumburl'):
            continue
        result.append(dict(id=page['pageid'],title=page['title'],file_url=info['descriptionurl'],
            image_url=info['thumburl'],license=field('LicenseShortName'),license_url=field('LicenseUrl'),
            author=field('Artist'),description=field('ImageDescription')[:500],
            camera=[field('GPSLatitude'),field('GPSLongitude')],source='Wikimedia Commons',
            status='needs_review'))
    return result

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('input',type=Path)
    parser.add_argument('journal',type=Path)
    parser.add_argument('--limit',type=int,default=20)
    args=parser.parse_args()
    if not 1<=args.limit<=50 or args.input.resolve()==args.journal.resolve():
        parser.error('Use separate paths and batches of 1 to 50')
    done=set()
    if args.journal.exists():
        for line in args.journal.read_text().splitlines():
            item=json.loads(line)
            done.add(tuple(item['key']))
    attempts=0
    with args.input.open() as src,args.journal.open('a') as out:
        for line in src:
            row=json.loads(line)
            key=tuple(identity(row))
            if key in done:
                continue
            attempts+=1
            try:
                hits=candidates(row)
            except (ValueError,subprocess.CalledProcessError,KeyError) as e:
                print(key[:2],'deferred',type(e).__name__)
            else:
                out.write(json.dumps(dict(key=key,candidates=hits),ensure_ascii=False)+'\n')
                out.flush()
                done.add(key)
                print(key[:2],len(hits))
            if attempts>=args.limit:
                break
if __name__=='__main__':
    main()
