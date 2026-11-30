import bpy, json, sys
rig = bpy.data.objects["Dash Rig"]
out = {"rig": rig.name, "bones": []}
for b in rig.data.bones:
    m = b.matrix_local
    out["bones"].append({
        "name": b.name,
        "parent": b.parent.name if b.parent else None,
        "matrix_local": [m[r][c] for r in range(4) for c in range(4)],
        "head": list(b.head_local), "tail": list(b.tail_local),
    })
path = sys.argv[sys.argv.index("--") + 1]
open(path, "w", encoding="utf-8").write(json.dumps(out, indent=1))
print("wrote", path, len(out["bones"]), "bones")
