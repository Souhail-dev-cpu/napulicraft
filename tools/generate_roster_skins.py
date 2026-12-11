"""Bake the individual roster skins from the resident model's existing 128px UV layout."""
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1] / "src/features/residents/main/resources/assets/napuli/textures/entity"
OUT = ROOT / "roster"
SKIN = [(248,206,167),(232,180,145),(218,161,123),(197,140,109),
        (182,128,95),(160,107,82),(137,91,67),(111,73,55)]
HAIR = [(42,32,28),(83,52,34),(119,79,49),(168,129,76),
        (116,66,48),(109,104,96),(169,164,151),(56,44,41)]
EYES = [(58,42,34),(72,86,62),(68,86,106),(105,76,45),(86,83,78),(58,68,71)]
OUT.mkdir(exist_ok=True)
faces = set()
templates = {}
for i in range(3000):
    role, count = ("passerby",24) if i<1000 else ("shift_worker",3) if i<2000 else ("carabiniere",2)
    key = f"{role}_{i%count}"
    if key not in templates:
        with Image.open(ROOT / (key+".png")) as source:
            templates[key] = source.convert("RGBA")
    source = templates[key]
    n = (i*719)%3000
    skin, hair, eye = SKIN[n%8], HAIR[n//8%8], EYES[n//64%6]
    style = n//384
    old_skin = source.getpixel((8,9))[:3]
    old_hair = source.getpixel((9,8))[:3]
    # Replace the shaded palette across the UV sheet so neck, hands and hair match the face.
    palette = {}
    for original, replacement in [(old_hair,hair),(old_skin,skin)]:
        for shade in (1,.925,.855,.79,.74):
            color = tuple(round(v*shade) for v in original)
            palette[color] = tuple(round(v*shade) for v in replacement)
    img = source.copy()
    img.putdata([(*palette.get(pixel[:3],pixel[:3]),pixel[3]) for pixel in source.getdata()])
    draw = ImageDraw.Draw(img)
    draw.rectangle((8,8,15,15),fill=skin)
    draw.line((8,8,15,8),fill=hair)
    brow = tuple(int(v*.80) for v in hair)
    shade = tuple(int(v*.83) for v in skin)
    lip = tuple(int(v*f) for v,f in zip(skin,(.8,.66,.68)))
    for x in (9,13):
        draw.line((x,10,x+1,10),fill=brow)
        draw.line((x,11,x+1,11),fill=(234,222,205))
    for x in (10,13):
        draw.point((x,11),fill=eye)
    draw.point((12,12),fill=shade)
    draw.line((11,14,13,14),fill=lip)
    if style&1: draw.line((8,9,10,9),fill=hair)
    if style&2: draw.line((14,9,15,9),fill=hair)
    if style&4:
        draw.point((9,13),fill=shade)
        draw.point((14,13),fill=shade)
    face=img.crop((8,8,16,16)).tobytes()
    if face in faces: raise ValueError(f"Duplicate face {i}")
    faces.add(face)
    img.save(OUT / f"{i}.png")
print(f"{len(faces)} distinct faces")
