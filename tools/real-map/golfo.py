"""Print artwork for the fixed, south-facing newsroom signs."""
from pathlib import Path
import json
from PIL import Image, ImageDraw, ImageFont

root = Path(__file__).resolve().parents[2] / "src/features/world/main/resources/assets/napuli"
navy, cream, gold, sky = "#102a44", "#fff8e4", "#e7b463", "#6db5cf"

def lettering(x, y, title, size, ink=cream, font="arialbd"):
    draw.text((x, y), title, font=ImageFont.truetype(font+".ttf", size), anchor="mm", fill=ink)

def publish(name, width, height):
    art.save(root / f"textures/item/{name}.png")
    tex = "napuli:item/"+name
    shape = {"textures":{"0":tex, "particle":tex}, "elements":[{
        "from":[8-width/2,8-height/2,7.97], "to":[8+width/2,8+height/2,8.03],
        "faces":{side:{"texture":"#0","uv":[0,0,16,16]} for side in ("south","north")}}]}
    (root/f"models/item/{name}.json").write_text(json.dumps(shape))
    (root/f"items/{name}.json").write_text(json.dumps({"model":{"type":"minecraft:model","model":tex}}))

art = Image.new("RGB",(512,64),navy)
draw = ImageDraw.Draw(art)
for y in (2,60):
    draw.rectangle((0,y,511,y+1), gold)
draw.ellipse((41,12,59,30),gold)
draw.polygon([(9,39),(31,20),(39,25),(47,22),(68,39)],fill=cream)
for y in [43,49]:
    draw.line([(10,y),(25,y-1),(38,y+1),(50,y-1),(67,y)],fill=sky,width=3)
lettering(196,30,"IL GOLFO",44,cream,"georgiab")
draw.line((318,12,318,51),gold,2)
lettering(414,22,"QUOTIDIANO",17)
lettering(414,43,"D I   N A P O L I",15,sky)
publish("golfo_testata",16,2)

art = Image.new("RGB",(128,160),cream)
draw = ImageDraw.Draw(art)
draw.rectangle((0,0,127,7),navy)
lettering(64,22,"Il Golfo",24,navy,"georgiab")
draw.line((4,36,123,36),navy,2)
lettering(64,47,"NAPOLI DAL MARE",12,navy)
draw.rectangle((6,57,121,106),sky)
draw.polygon([(6,83),(30,77),(64,61),(77,67),(90,65),(121,83)],fill=navy)
draw.rectangle((6,83,121,106),"#2b7286")
for x,y in [(15,91),(66,94),(95,86)]:
    draw.polygon([(x,y),(x+18,y),(x+15,y+4),(x+4,y+4)],cream)
    draw.polygon([(x+3,y-2),(x+9,y-14),(x+9,y-2)],cream)
for x in [6,46,86]:
    for j in range(10):
        draw.line((x,111+j*4,x+35-(j*3%7),111+j*4),navy,1)
draw.rectangle((0,154,127,159),navy)
publish("golfo_copia",12,15)

# Il Vicolo: the laundry line and terracotta buildings of the old town.
wine, brick, ink = "#721f2d", "#bf5842", "#342322"
art = Image.new("RGB",(512,64),wine)
draw = ImageDraw.Draw(art)
for y in (3,59):
    draw.line((4,y,507,y),gold,2)
for x,h in [(14,33),(28,24),(48,38),(62,29)]:
    draw.rectangle((x,51-h,x+12,51),cream)
    for yy in range(54-h,48,8):
        for xx in (x+2,x+8):draw.rectangle((xx,yy,xx+2,yy+4),wine)
lettering(196,29,"Il Vicolo",52,cream,"georgiaz")
draw.line((318,12,318,51),gold,2)
lettering(414,22,"CRONACHE",17)
lettering(414,43,"DI QUARTIERE",15,gold)
publish("vicolo_testata",16,2)
art = Image.new("RGB",(128,160),cream)
draw = ImageDraw.Draw(art)
lettering(64,17,"Il Vicolo",24,wine,"georgiaz")
draw.line((5,34,123,34),wine,3)
lettering(64,46,"VOCI DAI VICOLI",12,ink)
draw.rectangle((6,56,121,112),sky)
for x,h in [(6,55),(26,40),(45,32),(65,27),(84,34),(103,51)]:
    draw.rectangle((x,112-h,x+18,112),brick if x%2 else gold)
    for yy in range(116-h,109,11):
        for xx in (x+3,x+12):draw.rectangle((xx,yy,xx+3,yy+6),ink)
draw.line((17,64,68,77,112,65),ink,1)
for x,y in [(34,69),(47,72),(82,74)]:
    draw.rectangle((x,y,x+8,y+12),cream)
for x in [6,46,86]:
    for j in range(9): draw.line((x,117+j*4,x+35-(j*3%7),117+j*4),ink,1)
draw.rectangle((0,154,127,159),wine)
publish("vicolo_copia",12,15)
