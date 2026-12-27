#!/usr/bin/env python3
"""把带分组层级的 .bbmodel（Blockbench free-format，cube + mesh）烘焙成模组物品模型。

同时兼容两种分组写法：
- format 4.10：outliner 里的分组节点直接带 rotation / origin，children 在节点里；
- format 5.0：outliner 分组节点只存 uuid，rotation / origin 记在顶层 groups 里。

组旋转按「从根到叶」依次施加到面顶点上（元素自身的旋转由 bbmodel_to_mesh 处理）。
贴图取自 .bbmodel 内嵌贴图，按 --size 缩放后另存。

坐标约定：Blockbench y 向上、-z 为正面，与 Minecraft 物品模型一致；
自动等比缩放到最长边 16 格并居中到 (8, 8, 8)。

用法:
    python3 tools/bake_grouped_mesh.py <input.bbmodel> <model.json> <texture.png>
        [--size 1024] [--azimuth 20] [--elevation 20]
        [--profile backpack|compact]

profile:
- backpack（默认）：背包/挎包用，带 on_shelf / head 和 gui_light=front；
- compact：胸挂类老样式，ground 抬高 4、fixed 转 180 度缩 0.85，不写 gui_light。
"""

import json
import sys
from pathlib import Path

from PIL import Image

sys.path.insert(0, __file__.rsplit("/", 1)[0])
import bbmodel_to_mesh as bake
from bake_lolkek import gui_display


def collect_grouped_quads(model, tex_w, tex_h):
    """按 outliner 层级收集面，并把父级分组的旋转依次作用到顶点上。"""
    groups = {g["uuid"]: g for g in (model.get("groups") or [])}
    elements = {e["uuid"]: e for e in model.get("elements", [])}
    quads = []
    seen = set()

    def visit(node, parents):
        if isinstance(node, dict):
            group = groups.get(node.get("uuid"))
            if group is not None:
                rotation = group.get("rotation") or [0, 0, 0]
                origin = group.get("origin") or [0, 0, 0]
                children = node.get("children") or group.get("children") or []
            else:
                rotation = node.get("rotation") or [0, 0, 0]
                origin = node.get("origin") or [0, 0, 0]
                children = node.get("children") or []
            if node.get("export") is False or (group and group.get("export") is False):
                return
            chain = parents + [(rotation, origin)] if any(abs(v) > 1e-9 for v in rotation) else parents
            for child in children:
                visit(child, chain)
            return
        group = groups.get(node)
        if group is not None:
            if group.get("export") is False:
                return
            rotation = group.get("rotation") or [0, 0, 0]
            origin = group.get("origin") or [0, 0, 0]
            chain = parents + [(rotation, origin)] if any(abs(v) > 1e-9 for v in rotation) else parents
            for child in group.get("children", []):
                visit(child, chain)
            return
        element = elements.get(node)
        if element is None or element.get("export") is False:
            return
        seen.add(node)
        for points, uv in bake.collect_quads({"elements": [element]}, tex_w, tex_h):
            pts = list(points)
            for rotation, origin in reversed(parents):
                pts = [bake.apply_rotation(rotation, origin, p, relative=False) for p in pts]
            quads.append((pts, uv))

    for node in model.get("outliner", []):
        visit(node, [])
    missing = [uuid for uuid in elements if uuid not in seen and elements[uuid].get("export") is not False]
    if missing:
        raise SystemExit(f"有 {len(missing)} 个元素没进入模型分组")
    return quads


def display_block(quads, profile):
    if profile == "compact":
        contexts = [
            ("ground", [0, 0, 0], [0, 4, 0], 0.40),
            ("fixed", [0, 180, 0], [0, 0, 0], 0.85),
            ("thirdperson_righthand", [30, 225, 0], [0, 2.5, 0], 0.55),
            ("thirdperson_lefthand", [30, 225, 0], [0, 2.5, 0], 0.55),
            ("firstperson_righthand", [0, 225, 0], [0, 0, 0], 0.55),
            ("firstperson_lefthand", [0, 135, 0], [0, 0, 0], 0.55),
        ]
        display = {}
        for context, rotation, shift, size in contexts:
            display[context] = {"rotation": rotation, "translation": shift, "scale": [size] * 3}
    else:
        contexts = [
            ("ground", [0, 0, 0], [0, 3, 0], 0.40),
            ("fixed", [0, 0, 0], [0, 0, 0], 0.80),
            ("on_shelf", [0, 180, 0], [0, 0, 0], 1.00),
            ("head", [0, 0, 0], [0, 0, 0], 1.00),
            ("thirdperson_righthand", [30, 225, 0], [0, 2.5, 0], 0.55),
            ("thirdperson_lefthand", [30, 225, 0], [0, 2.5, 0], 0.55),
            ("firstperson_righthand", [0, 225, 0], [0, 0, 0], 0.55),
            ("firstperson_lefthand", [0, 135, 0], [0, 0, 0], 0.55),
        ]
        display = {}
        for context, rotation, shift, size in contexts:
            display[context] = {"rotation": rotation, "translation": shift, "scale": [size] * 3}
    return display


def main():
    args = sys.argv[1:]
    if len(args) < 3:
        raise SystemExit(__doc__)
    source, model_path, texture_path = map(Path, args[:3])
    options = {"size": 1024, "azimuth": 20.0, "elevation": 20.0, "profile": "backpack"}
    for flag, key in (("--size", "size"), ("--azimuth", "azimuth"), ("--elevation", "elevation")):
        if flag in args:
            value = args[args.index(flag) + 1]
            options[key] = int(value) if key == "size" else float(value)
    if "--profile" in args:
        options["profile"] = args[args.index("--profile") + 1]

    model = json.loads(source.read_text(encoding="utf-8"))
    texture = bake.load_texture(model)
    tex_w, tex_h = texture.size
    quads = collect_grouped_quads(model, tex_w, tex_h)
    if not quads:
        raise SystemExit("模型里没有可导出的面")

    all_pts = [p for pts, _ in quads for p in pts]
    mins = [min(p[i] for p in all_pts) for i in range(3)]
    maxs = [max(p[i] for p in all_pts) for i in range(3)]
    center = [(mins[i] + maxs[i]) / 2 for i in range(3)]
    scale = 16.0 / max(maxs[i] - mins[i] for i in range(3))
    print("元素 %d 个，面 %d 个，贴图 %dx%d"
          % (len(model.get("elements", [])), len(quads), tex_w, tex_h))
    print("包围盒 %.2f x %.2f x %.2f -> 缩放 %.4f，归一化后 %.2f x %.2f x %.2f"
          % (maxs[0] - mins[0], maxs[1] - mins[1], maxs[2] - mins[2], scale,
             *[(maxs[i] - mins[i]) * scale for i in range(3)]))

    out_quads = []
    for pts, uvs in quads:
        flat = []
        for p, uv in zip(pts, uvs):
            flat.append(round((p[0] - center[0]) * scale + 8.0, 4))
            flat.append(round((p[1] - center[1]) * scale + 8.0, 4))
            flat.append(round((p[2] - center[2]) * scale + 8.0, 4))
            flat.append(round(uv[0], 6))
            flat.append(round(uv[1], 6))
        out_quads.append(flat)

    display = display_block(out_quads, options["profile"])
    display["gui"] = gui_display(out_quads, azimuth=options["azimuth"], elevation=options["elevation"])
    print("gui display =", json.dumps(display["gui"], ensure_ascii=False))
    output = {"fabric:type": "alpha_secure_case:mesh"}
    if options["profile"] != "compact":
        output["gui_light"] = "front"
    output["textures"] = {
        "0": "alpha_secure_case:item/" + model_path.stem,
        "particle": "#0",
    }
    output["display"] = display
    output["quads"] = out_quads
    model_path.write_text(json.dumps(output, separators=(",", ":")) + "\n", encoding="utf-8")

    if options["size"] > 0 and (tex_w, tex_h) != (options["size"], options["size"]):
        texture = texture.resize((options["size"], options["size"]), Image.LANCZOS)
    texture.save(texture_path, optimize=True)
    print(f"quads={len(out_quads)} texture={texture_path} {texture.size}")


if __name__ == "__main__":
    main()
