"""Validate the Blockbench exports from tools/blockbench/flotta.js and link them to item displays."""
import base64
import json
from pathlib import Path

repo = Path(__file__).resolve().parents[2]
assets = repo / "src/features/world/main/resources/assets/napuli"
for name in "gozzo motoscafo mercantile traghetto canadair elicottero_vvf rotore_vvf autopompa".split():
    project = json.loads((repo / f"tools/blockbench/models/{name}.bbmodel").read_text(encoding="utf8"))
    model = json.loads((assets / f"models/item/{name}.json").read_text())
    texture = (assets / f"textures/item/{name}.png").read_bytes()
    assert base64.b64decode(project["textures"][0]["source"].split(",")[1]) == texture, name
    assert model["textures"]["0"] == f"napuli:item/{name}", name
    assert len(model["elements"]) == len(project["elements"]) > 0, name
    for cube in model["elements"]:
        assert all(-16 <= a < b <= 32 for a,b in zip(cube["from"],cube["to"])), (name,cube["name"])
        assert all(face["texture"] == "#0" for face in cube["faces"].values()), name
    link = {"model": {"type": "minecraft:model", "model": f"napuli:item/{name}"}}
    (assets / f"items/{name}.json").write_text(json.dumps(link,separators=(",",":")) + chr(10))
    print(name,len(model["elements"]))
