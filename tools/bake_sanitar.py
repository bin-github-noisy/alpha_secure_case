#!/usr/bin/env python3
"""把 Sanitar医生的医疗包 .bbmodel 烘焙成模组物品模型。

这份 Blockbench 原件每张贴图一个材质（V6 是 13 张、AI_草稿 是 15 张，
分辨率 512×512），而物品网格模型只吃一张贴图，所以这里把各张贴图
下采样到 256×256，排进一张 4×4（1024×1024）图集，并把每个面的 UV
重新映射到对应格子（每格 256×256）。

同时兼容两种分组写法：
- format 4.10：outliner 里的分组节点直接带 rotation / origin 和 children；
- format 5.0：outliner 分组节点只存 uuid，rotation / origin 记在顶层 groups 里。

原件正面（正面急救袋一侧）朝 +Z，与 Minecraft 物品模型约定相反，
烘焙时整体绕 Y 轴转 180°，正面朝 -Z、文字右方向 -X，
这样 gui_display 的默认文字坐标系（右=-X、上=+Y、法线=-Z）直接适用。

用法：python3 tools/bake_sanitar.py <input.bbmodel> <model.json> <texture.png>
"""

import base64
import io
import json
import sys
from pathlib import Path

from PIL import Image

import bbmodel_to_mesh as bake
from bake_lolkek import gui_display


def decode_texture(entry):
    raw = base64.b64decode(entry["source"].split(",", 1)[1])
    return Image.open(io.BytesIO(raw)).convert("RGBA")


def build_atlas(model, tile=None, columns=4):
    textures = model["textures"]
    if len(textures) > columns * columns:
        raise ValueError("贴图数量超出图集格子")
    if tile is None:
        tile = 256
    rows = (len(textures) + columns - 1) // columns
    atlas = Image.new("RGBA", (columns * tile, rows * tile), (0, 0, 0, 0))
    placements = []
    for index, entry in enumerate(textures):
        image = decode_texture(entry).resize((tile, tile), Image.LANCZOS)
        col, row = index % columns, index // columns
        atlas.paste(image, (col * tile, row * tile))
        placements.append((col, row))
    return atlas, placements, columns, tile


def collect_model_quads(model):
    """按分组树导出面：返回 [(points, uvs, texture_index)]。"""
    groups = {group["uuid"]: group for group in (model.get("groups") or [])}
    elements = {element["uuid"]: element for element in model["elements"]}
    seen = set()
    quads = []

    def visit(node, parents, enabled):
        if isinstance(node, dict):
            group = groups.get(node.get("uuid"))
            if group is not None:
                rotation = group.get("rotation") or [0, 0, 0]
                origin = group.get("origin") or [0, 0, 0]
                children = node.get("children") or group.get("children") or []
                child_enabled = enabled and group.get("export", True)
            else:
                rotation = node.get("rotation") or [0, 0, 0]
                origin = node.get("origin") or [0, 0, 0]
                children = node.get("children") or []
                child_enabled = enabled and node.get("export", True)
            inner = ((*parents, (rotation, origin))
                     if any(abs(v) > 1e-9 for v in rotation) else parents)
            for child in children:
                visit(child, inner, child_enabled)
            return
        group = groups.get(node)
        if group is not None:
            rotation = group.get("rotation") or [0, 0, 0]
            origin = group.get("origin") or [0, 0, 0]
            inner = ((*parents, (rotation, origin))
                     if any(abs(v) > 1e-9 for v in rotation) else parents)
            for child in group.get("children", []):
                visit(child, inner, enabled and group.get("export", True))
            return
        if node in seen:
            raise ValueError("模型分组树里有重复元素")
        seen.add(node)
        element = elements[node]
        if not (enabled and element.get("export", True)):
            return
        for face in element.get("faces", {}).values():
            texture_index = face.get("texture")
            names = face.get("vertices", [])
            if texture_index is None or len(names) < 3:
                continue
            vertices = element["vertices"]
            uvs_px = face.get("uv", {})
            rotation = element.get("rotation", [0, 0, 0])
            origin = element.get("origin", [0, 0, 0])
            points = [bake.apply_rotation(rotation, origin, vertices[name], relative=True)
                      for name in names]
            # 整体绕 Y 轴转 180°，正面朝 -Z
            points = [(-p[0], p[1], -p[2]) for p in points]
            for rot, org in reversed(parents):
                points = [bake.apply_rotation(rot, org, p, relative=False) for p in points]
            uvs_px = [uvs_px[name] for name in names]
            if len(points) == 3:
                points.append(points[2])
                uvs_px.append(uvs_px[2])
            elif len(points) > 4:
                points = points[:4]
                uvs_px = uvs_px[:4]
            quads.append((points, uvs_px, texture_index))

    for node in model["outliner"]:
        visit(node, (), True)
    if seen != elements.keys() or not quads:
        raise ValueError("未能完整导出模型")
    return quads


def main(source, model_path, texture_path):
    model = json.loads(source.read_text(encoding="utf-8"))
    atlas, placements, columns, tile = build_atlas(model)
    source_w = model["resolution"]["width"]
    source_h = model["resolution"]["height"]
    atlas_w, atlas_h = atlas.size
    quads = collect_model_quads(model)

    points_all = [p for points, _, _ in quads for p in points]
    bounds = [(min(p[i] for p in points_all), max(p[i] for p in points_all)) for i in range(3)]
    center = [(lo + hi) / 2 for lo, hi in bounds]
    scale = 16 / max(hi - lo for lo, hi in bounds)
    packed = []
    for points, uvs_px, texture_index in quads:
        col, row = placements[texture_index]
        flat = []
        for point, (u, v) in zip(points, uvs_px):
            u_in_tile = max(0.0, min(1.0, u / source_w))
            v_in_tile = max(0.0, min(1.0, v / source_h))
            au = (col + u_in_tile) * tile / atlas_w
            av = (row + v_in_tile) * tile / atlas_h
            flat.extend(round((point[i] - center[i]) * scale + 8, 4) for i in range(3))
            flat.extend((round(au, 6), round(av, 6)))
        packed.append(flat)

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
    atlas.save(texture_path, optimize=True)
    print(f"已导出 {len(packed)} 个面；原始轴范围 {bounds}；图集 {atlas.size}（{len(placements)} 张，每格 {tile}px）")


if __name__ == "__main__":
    main(*map(Path, sys.argv[1:]))
