#!/usr/bin/env python3
"""Generate an original handheld button test using NDK r25c clang/LLVM.
The source and generated noncommercial-logo ROM are CC0.
SPDX-License-Identifier: CC0-1.0
"""
import os
from pathlib import Path
import subprocess
import sys
import tempfile
from native_test_font import alphabet

WIDTH, HEIGHT = 240, 160
ROOT = Path(__file__).resolve().parent
def picture():
    pixels = bytearray(WIDTH * HEIGHT)
    def at(x, y, color):
        pixels[y * WIDTH + x] = color
    def box(x, y, w, h, color, cut=0):
        for i in range(h):
            for j in range(w):
                if min(j, w-j-1) + min(i, h-i-1) >= cut:
                    at(x+j, y+i, color)
    def line(y, x1=14, x2=226, c=5):
        box(x1, y, x2-x1, 1, c)
    def text(x, y, word, ink, scale=1):
        for c in word:
            for row, bits in enumerate(alphabet[c]):
                for col in range(5):
                    if bits & (16 >> col):
                        box(x+col*scale, y+row*scale, scale, scale, ink)
            x += 6*scale
    def center(y, word, ink=1, scale=1):
        text((WIDTH-(len(word)*6-1)*scale)//2, y, word, ink, scale)
    box(6,6, 228,148, 5, 7)
    box(7,7, 226,146, 0, 7)
    text(16,18, "RETROLAN", 2)
    text(194,18, "GBA", 2)
    line(29)
    center(37, "CONTROLLER CHECK", 1)
    # Hardware KEYINPUT order: A, B, Select, Start, Right, Left, Up, Down, R, L.
    keys = [('A',193,91), ('B',164,99), ('-',99,114), ('+',126,114), ('>',63,94),
            ('<',17,94), ('^',40,72), ('v',40,116), ('R',167,56), ('L',19,56)]
    for i, (c,x,y) in enumerate(keys):
        box(x, y, 20,16, 8+i, 3)
        text(x+8,y+4,c,24+i)
    text(91,133,"SELECT",2)
    text(124,133,"START",2)
    center(144,"HOLD L AND R OR PRESS ANY BUTTON", 2)
    return pixels

def main():
    ndk = os.environ.get('ANDROID_NDK_HOME') or os.environ.get('ANDROID_NDK_ROOT') or os.environ.get('NDK')
    if not ndk:
        sys.exit('Set ANDROID_NDK_HOME to Android NDK r25c to assemble the test ROM.')
    bindir = Path(ndk) / 'toolchains/llvm/prebuilt/linux-x86_64/bin'
    output = Path(sys.argv[1] if len(sys.argv) > 1 else 'PadCheck.gba').resolve()
    timeline='--timeline' in sys.argv[2:]
    with tempfile.TemporaryDirectory() as temp:
        Path(temp, 'gba-picture.raw').write_bytes(picture())
        src=ROOT/'native_gba_rom.S'
        if timeline:
            text=src.read_text()
            marker='    mov r7, r0'
            assert text.count(marker)==1
            text=text.replace(marker,'''    /* In the diagnostic variant A toggles a persistent video backdrop bit. */
    tst r0, #1
    beq timeline_no_toggle
    tst r7, #1
    bne timeline_no_toggle
    ldrh r12, [r9]
    eor r12, r12, #0x7c00
    strh r12, [r9]
timeline_no_toggle:
'''+marker)
            src=Path(temp,'timeline.S');src.write_text(text)
        subprocess.run([bindir/'clang', '--target=arm-none-eabi', '-mcpu=arm7tdmi', '-c',
                        src, '-o', 'gbapad.o'], cwd=temp, check=True)
        subprocess.run([bindir/'ld.lld', '-Ttext=0x08000000', '--oformat=binary',
                        'gbapad.o', '-o', 'gbapad.bin'], cwd=temp, check=True)
        data = bytearray(Path(temp, 'gbapad.bin').read_bytes())
    assert data[3] == 0xea and data[0xb2] == 0x96
    data[0xbd] = (-sum(data[0xa0:0xbd])-0x19) & 0xff
    output.write_bytes(data)
    print(f'{output.name}: {len(data)} bytes; original GBA pad diagnostic; CC0')

if __name__ == '__main__':
    main()
