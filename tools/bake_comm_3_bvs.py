#!/usr/bin/env python3
"""将原版 COMM 3 BVS Blockbench 素材导出为游戏使用的网格和贴图。"""

import json
import sys
from pathlib import Path

import bbmodel_to_mesh as bake
from bake_lolkek import gui_display


def main(source, model_path, texture_path):
    model = json.loads(source.read_text(encoding="utf-8"))
    groups = {group["uuid"]: group for group in model["groups"]}
    elements = {element["uuid"]: element for element in model["elements"]}
    texture = bake.load_texture(model)
    quads = []
    seen = set()

    def visit(node, parents):
        if isinstance(node, dict):
            group = groups[node["uuid"]]
            if group.get("export", True):
                transforms = parents + [(group["rotation"], group["origin"])] if any(group["rotation"]) else parents
                for child in node["children"]:
                    visit(child, transforms)
            return
        element = elements[node]
        seen.add(node)
        if not element.get("export", True):
            return
        for points, uv in bake.collect_quads({"elements": [element]}, *texture.size):
            for rotation, origin in reversed(parents):
                points = [bake.apply_rotation(rotation, origin, point, relative=False) for point in points]
            quads.append((points, uv))

    for node in model["outliner"]:
        visit(node, [])
    assert seen == elements.keys(), "有元素未进入模型分组"

    mins = [min(p[i] for points, _ in quads for p in points) for i in range(3)]
    maxs = [max(p[i] for points, _ in quads for p in points) for i in range(3)]
    center = [(lo + hi) / 2 for lo, hi in zip(mins, maxs)]
    scale = 16 / max(hi - lo for lo, hi in zip(mins, maxs))
    packed = [
        [coord for p, uv in zip(points, uvs)
         for coord in [*(round((p[i] - center[i]) * scale + 8, 4) for i in range(3)),
                       *(round(t, 6) for t in uv)]]
        for points, uvs in quads
    ]
    display = {"gui": gui_display(packed, azimuth=24, elevation=13)}
    for context, rotation, shift, size in [
        ("ground", [0, 0, 0], [0, 4, 0], .40),
        ("fixed", [0, 180, 0], [0, 0, 0], .85),
        ("thirdperson_righthand", [30, 225, 0], [0, 2.5, 0], .55),
        ("thirdperson_lefthand", [30, 225, 0], [0, 2.5, 0], .55),
        ("firstperson_righthand", [0, 225, 0], [0, 0, 0], .55),
        ("firstperson_lefthand", [0, 135, 0], [0, 0, 0], .55),
    ]:
        display[context] = {"rotation": rotation, "translation": shift, "scale": [size] * 3}
    output = {
        "fabric:type": "alpha_secure_case:mesh",
        "textures": {"0": "alpha_secure_case:item/comm_3_bvs", "particle": "#0"},
        "display": display,
        "quads": packed,
    }
    model_path.write_text(json.dumps(output, separators=(",", ":")) + "\n", encoding="utf-8")
    texture.save(texture_path, optimize=True)
    print(f"已导出 {len(packed)} 个面，贴图 {texture.size}，原始轴范围 {mins} 至 {maxs}")


if __name__ == "__main__":
    main(*map(Path, sys.argv[1:]))
