#!/usr/bin/env python3
"""Export the existing phone-controller SVG mark without changing its geometry."""
import re
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

root=Path(__file__).resolve().parent.parent
page=(root/'app/src/main/assets/index.html').read_text()
logo=re.search(r'<div class="logo">\s*<svg[^>]*viewBox="0 0 28 28"[^>]*>\s*<path d="([^"]+)"',page)
if not logo:raise SystemExit('Cannot find original RetroLAN logo')
path=logo.group(1)
front='#adf4c2';back='#151a23'
outer=[(3,3),(20,3),(20,6),(24,6),(24,16),(19,16),(19,19),(22,19),(22,22),(25,22),(25,25),(17,25),(17,22),(14,22),(14,18),(9,18),(9,25),(3,25),(3,14),(8,14),(8,10),(3,10)]
hole=[(10,8),(10,13),(18,13),(18,8)]
canon='M3 3h17v3h4v10h-5v3h3v3h3v3h-8v-3h-3v-4H9v7H3V14h5v-4H3zM10 8v5h8V8Z'
if path!=canon:raise SystemExit('Original logo geometry changed; update the raster rendering path coordinates')
dest=root/'assets';dest.mkdir(parents=True,exist_ok=True)
artifacts=root/'build/branding';artifacts.mkdir(parents=True,exist_ok=True)
(dest/'retrolan-logo.svg').write_text(
    f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 28 28" role="img" aria-label="RetroLAN R">\n'
    f'  <rect width="28" height="28" rx="6" fill="{back}"/>\n  <path d="{path}" fill="{front}" fill-rule="evenodd"/>\n</svg>\n')
def make_icon(size):
    n=size*4
    im=Image.new('RGBA',(n,n));d=ImageDraw.Draw(im)
    d.rounded_rectangle((0,0,n-1,n-1),radius=n*6/28,fill=back)
    def draw(points,color):
        d.polygon([(round(x*n/28),round(y*n/28)) for x,y in points],fill=color)
    draw(outer,front);draw(hole,back)
    return im.resize((size,size),Image.Resampling.LANCZOS)
make_icon(512).save(artifacts/'retrolan-icon.png',optimize=True)
for density,size in [('mdpi',48),('hdpi',72),('xhdpi',96),('xxhdpi',144),('xxxhdpi',192)]:
    folder=root/f'app/src/main/res/mipmap-{density}';folder.mkdir(exist_ok=True)
    make_icon(size).save(folder/'retrolan.png',optimize=True)
preview=Image.new('RGB',(1280,640),back);d=ImageDraw.Draw(preview)
d.rounded_rectangle((42,42,1238,598),radius=36,fill='#11151d',outline='#303845',width=2)
tile=make_icon(300);preview.paste(tile,(160,170),tile)
font_folder=Path('/usr/share/fonts/truetype/dejavu')
title=ImageFont.truetype(str(font_folder/'DejaVuSans-Bold.ttf'),101)
normal=ImageFont.truetype(str(font_folder/'DejaVuSans.ttf'),30)
d.text((518,242),'Retro',font=title,fill='#f5f7fa',anchor='lt')
d.text((518+int(d.textlength('Retro',font=title)),242),'LAN',font=title,fill=front,anchor='lt')
d.text((521,380),'Retro games. Wireless phone controller.',font=normal,fill='#b5bfcb',anchor='lt')
preview.save(artifacts/'retrolan-social-preview.png',optimize=True)
