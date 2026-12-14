#!/usr/bin/env python3
"""Generate an original NES joypad/audio test. No proprietary assets or tools.
Run: python3 tests/native_rom.py PadCheck.nes
SPDX-License-Identifier: CC0-1.0
"""
import sys
from pathlib import Path
from struct import pack

from native_test_font import alphabet

timeline='--timeline' in sys.argv[2:]

tiles = []
def tile(rows):
    data = bytes(sum(((c >> n) & 1) << (7-x) for x,c in enumerate(row))
                 for n in (0,1) for row in rows)
    assert len(data)==16
    if data not in tiles:
        tiles.append(data)
    return tiles.index(data)

def glyph(letter, ink=3):
    return tile([[ink if b & (1 << (5-x)) else 0 for x in range(6)] + [0,0]
                 for b in alphabet[letter] + [0]])

def keycap(letter, active):
    img = []
    for y in range(24):
        row = []
        for x in range(24):
            i, j = min(x,23-x), min(y,23-y)
            color = (2 if active else 1) if i+j >= 5 and i and j else 0
            if 7 <= x < 17 and 5 <= y < 19 and alphabet[letter][(y-5)//2] & (16 >> ((x-7)//2)):
                color = 0 if active else 3
            row.append(color)
        img.append(row)
    return [tile([r[x:x+8] for r in img[y:y+8]]) for y in (0,8,16) for x in (0,8,16)]

name = bytearray(1024)
assert glyph(' ') == 0
def text(row, x, s, ink=3):
    name[row*32+x:row*32+x+len(s)] = bytes(glyph(c,ink) for c in s)
def center(row, s, ink=3):
    text(row, (32-len(s))//2, s, ink)
def rule(row):
    t = tile([[1 if y==3 else 0]*8 for y in range(8)])
    name[row*32+3:row*32+29] = bytes([t]*26)

text(3,3,'RETROLAN',2)
text(3,26,'NES',2)
rule(5)
center(7,'CONTROLLER TEST')
text(20,9,'SELECT',1)
text(20,18,'START',1)
rule(25)
center(27,'A TOGGLES STATE' if timeline else 'PRESS ANY BUTTON',2)
# ROM serial bus order: A, B, Select, Start, Up, Down, Left, Right.
keys = [('A',25,12),('B',21,14),('-',10,21),('+',19,21),
        ('^',6,10),('v',6,16),('<',3,13),('>',9,13)]
updates = []
for letter, x, y in keys:
    idle, hit = keycap(letter,False), keycap(letter,True)
    updates.append((x,y,idle,hit))
    for dy in range(3):
        pos=(y+dy)*32+x
        name[pos:pos+3]=bytes(idle[3*dy:3*dy+3])
assert len(tiles)<=256
chr_data=b''.join(tiles).ljust(8192,b'\0')

prg=bytearray()
def op(*args):
    prg.extend(args)
def addr(a): op(a&255, a>>8)
def absop(opcode, a): op(opcode);addr(a)
def pc(): return 0xc000+len(prg)
def branch(opcode, where):
    d=where-pc()-2
    assert -128<=d<128
    op(opcode, d&255)
def load(n): op(0xa9,n)
def store(a): absop(0x8d,a)
def put(a,n): load(n);store(a)
def ppu(a): put(0x2006,a>>8);put(0x2006,a&255)
def wait():
    loop=pc()
    absop(0x2c,0x2002)  # BIT PPUSTATUS
    branch(0x10,loop)
op(0x78,0xd8,0xa2,0xff,0x9a)  # SEI, CLD, LDX, TXS
for a in (0x2000,0x2001,0x4010,0x4015): put(a,0)
put(0x4017,0x40)
put(8,0)
if timeline:
    put(11,0);put(12,0)
absop(0x2c,0x2002)
wait();wait()
ppu(0x3f00)
for v in (0x0f,0x11,0x2b,0x30): put(0x2007,v)
ppu(0x2000)
for page in range(4):
    op(0xa2,0)
    here=pc()
    absop(0xbd,0xe000+256*page)
    store(0x2007)
    op(0xe8)
    branch(0xd0,here)
put(0x2005,0);put(0x2005,0);put(0x2001,0x0a)
frame=pc()
wait()
if timeline:
    ppu(0x3f00)
    op(0xa5,12) # Persistent bit in zero page.
    op(0xf0,4)  # If clear, draw black instead of the red background.
    load(0x16);op(0xd0,2);load(0x0f);store(0x2007)
put(0x4016,1);put(0x4016,0)
load(0);op(0x85,9)
lookup=bytearray()
for n,(x,y,idle,hit) in enumerate(updates):
    absop(0xad,0x4016)
    op(0x29,1,0x85,n,0xaa) # AND #1; STA n; TAX
    absop(0x8d,0x6000+n)   # battery-backed copy for persistence test
    op(0x05,9,0x85,9)
    for dy in range(3):
        ppu(0x2000+(y+dy)*32+x)
        for dx in range(3):
            absop(0xbd,0xe400+len(lookup))
            store(0x2007)
            i=dy*3+dx
            lookup.extend((idle[i],hit[i]))
if timeline:
    op(0xa5,0,0xf0,10)  # A is down.
    op(0xa5,11,0xd0,6)  # It was previously up.
    op(0xa5,12,0x49,1,0x85,12)
    op(0xa5,0,0x85,11)
put(0x2005,0);put(0x2005,0)
# Start a quiet square wave only on a new press; silence it on release.
op(0xa5,9,0xc5,8)         # LDA any; CMP prev
jump=pc();op(0xf0,0)
op(0x85,8);store(0x4015)
for a,v in enumerate((0xb3,0,0xd3,8),0x4000): put(a,v)
prg[jump-0xc000+1]=pc()-jump-2
absop(0x4c,frame)
irq=pc();op(0x40)
assert len(prg)<=0x2000
prg=prg.ljust(0x2000,b'\xea')+name+lookup
prg=prg.ljust(0x3ffa,b'\xea')+pack('<HHH',irq,0xc000,irq)
data=b'NES\x1a'+bytes((1,1,2))+bytes(9)+prg+chr_data
out=Path(sys.argv[1] if len(sys.argv)>1 else 'PadCheck.nes')
out.write_bytes(data)
print(f'{out.name}: {len(data)} bytes; original NROM diagnostic; CC0')
