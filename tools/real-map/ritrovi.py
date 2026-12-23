"""Block and item models for roadworks and neighbourhood games."""
import json
from pathlib import Path

root = Path(__file__).resolve().parents[2] / "src/features/world/main/resources/assets/napuli"


def save(path, data):
    target = root / (path + ".json")
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(data, separators=(",", ":")) + chr(10))


def model(name, boxes, block=False):
    key = ("block/" if block else "item/") + name
    parts = []
    for x, y, z, w, h, d, material in boxes:
        face = {"texture": "#" + material, "uv": [0, 0, 16, 16]}
        parts.append({"from": [x,y,z], "to": [x+w,y+h,z+d],
                      "faces": dict.fromkeys("up down north south east west".split(), face)})
    textures = {b[-1]: "minecraft:block/" + b[-1] for b in boxes}
    textures["particle"] = "#" + boxes[0][-1]
    save("models/" + key, {"textures": textures, "elements": parts})
    save("items/" + name, {"model": {"type": "minecraft:model", "model": "napuli:" + key}})
    if block:
        save("blockstates/" + name, {"variants": {"facing=" + side: {"model": "napuli:" + key, "y": i*90}
                for i, side in enumerate(["north", "east", "south", "west"])}})


bars = [(0,5,7.6,16,1,.8,"iron_block")]
for x in [1,14]:
    bars.extend([(x-1,0,4,3,1,8,"black_concrete"), (x,1,7.5,1,14,1,"iron_block"),
                 (x-.5,15,7,2,1.5,2,"orange_concrete")])
for i in range(8):
    bars.append((2*i,9,7,2,4,2,("red_concrete","white_concrete")[i%2]))
model("transenna_comunale",bars,True)
model("buca_stradale",[(0,0,0,16,9,16,"gravel"),(0,9,0,16,1,16,"gray_concrete"),
      (0,10,0,3,5,9,"gray_concrete"),(3,10,0,13,4,2,"gray_concrete"),
      (13,10,2,3,5,12,"gray_concrete"),(0,10,12,8,4,4,"gray_concrete"),
      (8,10,14,8,5,2,"gray_concrete"),(4,10,3,7,.25,7,"black_terracotta")],True)
for i,color in enumerate(["red_concrete","blue_concrete","white_concrete"]):
    a=1.65 if i<2 else .85
    model("boccia_"+str(i),[(8-a,8-a*.63,8-a*.75,2*a,1.26*a,1.5*a,color),
        (8-a*.75,8-a,8-a*.65,1.5*a,2*a,1.3*a,color),(8-a*.7,8-a*.65,8-a,1.4*a,1.3*a,2*a,color)])
for i,color in enumerate(["red_concrete","black_concrete"]):
    model("pedina_"+str(i),[(7.35,7.8,7.35,1.3,.4,1.3,color)])
for i,color in enumerate(["yellow_concrete","red_concrete","green_concrete","blue_concrete"]):
    for rank in range(1,11):
        marks=[(7.23+(n%2)*1.02,8.06,6.42+(n//2)*.65,.53,.06,.52,color) for n in range(rank)]
        model("carta_"+str(10*i+rank-1),[(6.85,7.94,6,2.3,.12,4,"sandstone_top")]+marks)

model("scacchiera_circolo",[(.832+x*1.792,7.88,.832+z*1.792,1.792,.24,1.792,
        ("birch_planks","spruce_planks")[(x+z)%2]) for x in range(8) for z in range(8)])

for count in range(1,4):
    hand=[]
    for i in range(count):
        x=6+(i-(count-1)/2)*2.1
        z=7.6+i*.25
        hand.extend([(x,6,z,4,6,.22,"sandstone_top"),(x+.35,6.35,z-.03,3.3,5.3,.04,"blue_concrete"),
                     (x+.5,10,z+.22,1,1.35,.04,("red_concrete","green_concrete","yellow_concrete")[i])])
    model("mano_scopa_"+str(count),hand)

for side,wood in enumerate(["birch_planks","dark_oak_planks"]):
    for kind in "prnbqk":
        boxes=[]
        def part(y,size,h,off=0):
            boxes.append((8-size/2,8+y,8+off-size/2,size,h,size,wood))
        part(0,1.42,.34)
        part(.34,.8,.69 if kind=="p" else 1.24)
        if kind=="p":
            part(1.03,1,.76)
        elif kind=="n":
            part(1.58,1,.86)
            part(1.67,.88,.57,.53 if side==0 else -.53)
        elif kind=="r":
            part(1.58,1.4,.51)
            for x in [7.3,8.3]:
                for z in [7.3,8.3]:
                    boxes.append((x,10.09,z,.4,.35,.4,wood))
        elif kind=="b":
            part(1.58,1.24,.4)
            part(1.98,.8,.61)
            part(2.59,.45,.28)
        else:
            part(1.58,1,.64)
            part(2.22,1.4,.5)
            if kind=="k":
                part(2.72,.35,1.05)
                boxes.append((7.47,11.06,7.83,1.06,.32,.34,wood))
            else:
                part(2.72,.67,.41)
        model("scacchi_"+kind+str(side),boxes)
