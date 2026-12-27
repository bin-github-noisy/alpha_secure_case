#!/usr/bin/env python3
"""把 Partizan的包_AI_草稿_.bbmodel 烘焙成模组物品模型（老游击队员挎包）。

这份 Blockbench 原件是 4.10 格式：分组树内联在 outliner 里，元素既有 cube 也有 mesh，
整只包只用一张 1024×1024 贴图。正面（文件袋与徽章一侧）法线朝 -Z、
字母头顶朝 +Y，与 Minecraft 物品模型约定一致，所以不需要旋转，
只需要按分组树展开各部件（保留分组和元素自带的旋转），
等比缩放到最长边 16、居中到 (8, 8, 8)，贴图下采样到 512 存盘。

用法：python3 tools/bake_partizan.py <input.bbmodel> <model.json> <texture.png>
"""

import json
import sys
from pathlib import Path

from PIL import Image

import bbmodel_to_mesh as bake
from bake_lolkek import gui_display


def collect_model_quads(model, texture_size):
    """按 Blockbench 4 的内联分组树导出，保留各部件的局部坐标和 UV。"""
    elements = {element["uuid"]: element for element in model["elements"]}
    seen = set()

    def visit(node, parents, enabled=True):
        if isinstance(node, dict):
            rotation = node.get("rotation", [0, 0, 0])
            if any(rotation):
                parents = (*parents, (rotation, node["origin"]))
            for child in node["children"]:
                yield from visit(child, parents, enabled and node.get("export", True))
            return
        if node in seen:
            raise ValueError("模型分组树里有重复元素")
        seen.add(node)
        element = elements[node]
        if enabled and element.get("export", True):
            for points, uvs in bake.collect_quads({"elements": [element]}, *texture_size):
                for rotation, origin in reversed(parents):
                    points = [bake.apply_rotation(rotation, origin, p, relative=False) for p in points]
                yield points, uvs

    quads = [quad for node in model["outliner"] for quad in visit(node, ())]
    if seen != elements.keys() or not quads:
        raise ValueError("未能完整导出模型")
    return quads


def main(source, model_path, texture_path, texture_size=512):
    model = json.loads(source.read_text(encoding="utf-8"))
    texture = bake.load_texture(model)
    if len(model["textures"]) != 1:
        raise ValueError("当前物品模型仅使用一张贴图")
    quads = collect_model_quads(model, (model["resolution"]["width"], model["resolution"]["height"]))
    points = [p for corners, _ in quads for p in corners]
    bounds = [(min(p[i] for p in points), max(p[i] for p in points)) for i in range(3)]
    center = [(lo + hi) / 2 for lo, hi in bounds]
    scale = 16 / max(hi - lo for lo, hi in bounds)
    packed = [
        [coord for p, uv in zip(corners, uvs)
         for coord in [*(round((p[i] - center[i]) * scale + 8, 4) for i in range(3)),
                       *(round(t, 6) for t in uv)]]
        for corners, uvs in quads
    ]

    display = {"gui": gui_display(packed, azimuth=24, elevation=15)}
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
        "textures": {"0": f"alpha_secure_case:item/{model_path.stem}", "particle": "#0"},
        "display": display,
        "quads": packed,
    }
    model_path.write_text(json.dumps(output, separators=(",", ":")) + "\n", encoding="utf-8")
    if texture.size != (texture_size, texture_size):
        texture = texture.resize((texture_size, texture_size), Image.LANCZOS)
    texture.save(texture_path, optimize=True)
    print(f"已导出 {len(packed)} 个面；原始坐标范围 {bounds}；贴图 {texture.size}")


if __name__ == "__main__":
    args = list(map(Path, sys.argv[1:]))
    main(*args)
