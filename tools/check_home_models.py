"""Check the unrotated cuboids of residential models. Run from any directory."""
from itertools import combinations
import json
from pathlib import Path

FEATURES = Path(__file__).resolve().parents[1] / "src/features"
ROOTS = [FEATURES / name / "main/resources/assets/napuli/models" for name in ("homes", "food")]


def inspect(path):
    model = json.loads(path.read_text(encoding="utf-8"))
    parent = model.get("parent", "")
    if parent.startswith("napuli:"):
        base = path.parent.parent / (parent.split(":")[1] + ".json")
        original = json.loads(base.read_text(encoding="utf-8"))
        used = {face["texture"] for part in original["elements"] for face in part["faces"].values()}
        for name in model.get("textures", {}):
            if name != "particle" and "#" + name not in used:
                yield f"unused state texture {name}"
    boxes = model.get("elements", [])
    if not boxes:
        return
    if any("rotation" in box for box in boxes):
        yield "rotated parts require a separate geometry check"
        return
    # Loose accessories may be separate islands provided each rests on the same base.
    base = min(box["from"][1] for box in boxes)
    supported = {i for i, box in enumerate(boxes) if box["from"][1] == base}
    neighbors = [set() for _ in boxes]
    for i, box in enumerate(boxes):
        if not all(-16 <= lo < hi <= 32 for lo, hi in zip(box["from"], box["to"], strict=True)):
            yield f"invalid bounds on {i}"
        for face in box["faces"].values():
            name = face["texture"]
            if name.startswith("#") and name[1:] not in model["textures"]:
                yield f"unknown texture {name} on {i}"
    for i, j in combinations(range(len(boxes)), 2):
        a, b = boxes[i], boxes[j]
        overlap = [min(a["to"][k], b["to"][k]) - max(a["from"][k], b["from"][k]) for k in range(3)]
        if min(overlap) < -1e-6 or sum(v > 1e-6 for v in overlap) < 2:
            continue
        neighbors[i].add(j)
        neighbors[j].add(i)
        if min(overlap) <= 1e-6:
            continue
        for edge, sides in (("from", ("west", "down", "north")), ("to", ("east", "up", "south"))):
            for axis, side in enumerate(sides):
                if a[edge][axis] != b[edge][axis]:
                    continue
                faces = [box["faces"].get(side) for box in (a, b)]
                if all(faces) and faces[0]["texture"] != faces[1]["texture"]:
                    yield f"coplanar materials on {side} of {i} and {j}"
    pending = list(supported)
    while pending:
        for index in neighbors[pending.pop()] - supported:
            supported.add(index)
            pending.append(index)
    if len(supported) != len(boxes):
        yield f"detached parts {sorted(set(range(len(boxes))) - supported)}"


if __name__ == "__main__":
    files = sorted(ROOTS[0].glob("*/*.json"))
    files += sorted(p for p in FEATURES.glob("*/main/resources/assets/napuli/models/block/*.json") if p.parent.parent != ROOTS[0])
    errors = [f"{path.name}: {issue}" for path in files for issue in inspect(path)]
    print(f"{len(files)} model files, {len(errors)} issues")
    if errors:
        raise SystemExit("\n".join(errors))
