#!/usr/bin/env python3
"""Transform the two upstream CC BY-SA DAT snapshots into lower-memory compressed TSV.
Usage: build-cover-catalog.py path/to/nes.dat path/to/gba.dat output_directory
Exact SHA-1 and size only; drop ambiguous entries. Never bundle covers or ROMs.
"""
import gzip
import re
import sys
from pathlib import Path

GAME = re.compile(r"^game\s*\(\s*\n(.*?)^\)", re.M | re.S)
NAME = re.compile(r'^\s*name\s+"((?:\\.|[^"\\])*)"', re.M)
REGION = re.compile(r'^\s*region\s+"([^"]+)"', re.M)
ROM = re.compile(r"^\s*rom\s*\(([^\n]+)", re.M)
DIGEST = re.compile(r"\bsize (\d+)\s+crc [\da-fA-F]+(?:\s+md5 [\da-fA-F]+)?\s+sha1 ([\da-fA-F]{40})\b")
def rows(source):
    out = {}
    for block in GAME.findall(source):
        match=NAME.search(block)
        if not match:continue
        title=re.sub(r'\\(["\\])', r'\1', match.group(1)).strip()
        if not title or any(c in title for c in '\t\n\r'): continue
        country=REGION.search(block)
        country=country.group(1) if country else ''
        region={'Japan':'jp','USA':'us','Europe':'eu'}.get(country,'')
        for rom in ROM.findall(block):
            row=DIGEST.search(rom)
            if not row:continue
            key=(row.group(2).lower(),int(row.group(1)))
            value=(title,region)
            if key not in out:out[key]=value
            elif out[key]!=value:out[key]=None
    return [(key,value) for key,value in sorted(out.items()) if value]

if __name__=='__main__':
    dest=Path(sys.argv[3]);dest.mkdir(parents=True,exist_ok=True)
    for platform, filename in zip(('nes','gba'),sys.argv[1:3]):
        records=rows(Path(filename).read_text(encoding='utf-8'))
        if len(records)<500: raise SystemExit('Unexpectedly small database: '+platform)
        data=''.join('%s\t%d\t%s\t%s\n'%(key[0],key[1],value[1],value[0]) for key,value in records).encode()
        (dest/(platform+'.tsv.gz')).write_bytes(gzip.compress(data,compresslevel=9,mtime=0))
        print(platform,len(records),'unique keys')
