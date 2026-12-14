#!/usr/bin/env python3
"""Build conservative GBA code and artwork indices from Libretro DAT + thumbnail tree.
Usage: build-gba-cover-fallback.py gba.dat tree.json assets/catalog
No ROM data or cover images are included. Output is separate from the exact SHA-1 catalog.
"""
import gzip
import json
import re
import sys
from collections import defaultdict
from pathlib import Path
from urllib.parse import unquote

BLOCK=re.compile(r"^game\s*\(\s*\n(.*?)^\)",re.M|re.S)
NAME=re.compile(r'^\s*name\s+"((?:\\.|[^"\\])*)"',re.M)
SERIAL=re.compile(r'^\s*serial\s+"([A-Z0-9]{4})"\s*$',re.M)
REGION=re.compile(r'^\s*region\s+"([^"]+)"',re.M)
SKIP=re.compile(r'\((?:Beta|Proto|Demo|Kiosk|Sample|Preview|Non-Game|Unl|Aftermarket|Switch|Virtual Console|Debug|Unreleased|Program|Test)[^)]*\)',re.I)
REV=re.compile(r' \(Rev (\d+)\)$',re.I)
REGIONS={'USA':'us','Europe':'eu','Japan':'jp','Korea':'kr','China':'cn','Australia':'au'}
REWRITE=str.maketrans({c:'_' for c in '&*/:`<>?\\|"'})
def main():
    text=Path(sys.argv[1]).read_text(encoding='utf-8')
    tree=json.loads(Path(sys.argv[2]).read_text(encoding='utf-8'))
    if tree.get('truncated'):raise SystemExit('Incomplete thumbnail directory')
    prefix='Named_Boxarts/'
    known={x['path'][len(prefix):-4] for x in tree['tree']
           if x['path'].startswith(prefix) and x['path'].endswith('.png') and '/' not in x['path'][len(prefix):]}
    source=[]
    for b in BLOCK.findall(text):
        m=NAME.search(b)
        if not m:continue
        title=re.sub(r'\\(["\\])',r'\1',m.group(1))
        rg=REGION.search(b); region=rg.group(1) if rg else ''
        se=SERIAL.search(b)
        if '\t' in title or '\n' in title:continue
        source.append((title,region,se.group(1) if se else ''))
    groups=defaultdict(list)
    for title,region,serial in source:
        stem=title.translate(REWRITE)
        base=REV.sub('',stem)
        if stem in known and not SKIP.search(title):groups[(region,base)].append(stem)
    art={}
    serials=defaultdict(list)
    for title,region,serial in source:
        stem=title.translate(REWRITE);base=REV.sub('',stem)
        choices=groups.get((region,base),[])
        pick=stem if stem in known else base if base in choices else (min(choices,key=lambda v:(len(v),v)) if choices else '')
        if pick:art[title]=pick
        if serial and serial not in ('AAAA','XXXX','AGB0','0000') and region and not SKIP.search(title):
            serials[serial].append((base,region,title,pick))
    codes={}
    for code,entries in serials.items():
        variants={x[:2] for x in entries}
        if len(variants)!=1:continue
        with_art=[x for x in entries if x[3]]
        if not with_art:continue
        base,region,title,pick=min(with_art,key=lambda x:(len(x[2]),x[2]))
        codes[code]=(REGIONS.get(region,''),title,pick)
    out=Path(sys.argv[3]);out.mkdir(parents=True,exist_ok=True)
    for file,lines in [('gba-art.tsv.gz',(f'{title}\t{name}\n' for title,name in sorted(art.items()))),
                       ('gba-codes.tsv.gz',('\t'.join((code,*v))+'\n' for code,v in sorted(codes.items())))]:
        data=''.join(lines).encode();(out/file).write_bytes(gzip.compress(data,compresslevel=9,mtime=0))
    print(f'{len(art)} listed GBA covers; {len(codes)} unambiguous cartridge codes; filesystem tree {tree["sha"]}')
if __name__=='__main__':main()
