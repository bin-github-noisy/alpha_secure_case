#!/usr/bin/env python3
"""把 Ferro_Concepts_FCPC_V5_插_V1-2.bbmodel 烘焙成模组物品模型（FCPC V6 防弹胸挂）。

原件是 4.10 格式：分组树内联在 outliner 里，455 个元素全是 mesh，
整件胸挂只用一张 1024×1024 贴图（FCPC_V5_Black_Legion.png）。正面（弹匣袋与胸挂前片一侧）
法线朝 -Z、头顶朝 +Y，与 Minecraft 物品模型约定一致，所以不需要旋转，
只需要按分组树展开各部件（保留分组自带的旋转），
等比缩放到最长边 16、居中到 (8, 8, 8)。

V1-2 是细分过的高模（30664 个面、59224 个三角面，是工程里最重模型的三倍多），
直接烘焙会让物品每帧提交十几万顶点。这里逐部件做 QEM 减面（见 qem_simplify.py），
把三角面压到目标数量后再输出；顶点位置取自原网格、UV 保留每个面的角点，
所以贴图不会重排。缩放用的包围盒取自未简化的原模型，保证穿在身上的位置不漂。

用法：python3 tools/bake_fcpc.py <input.bbmodel> <model.json> <texture.png> [target_tris]
"""

import json
import sys
from pathlib import Path

import bbmodel_to_mesh as bake
from bake_lolkek import gui_display
from qem_simplify import simplify_triangles

# Rear_Bag 分组最靠后的 z（原模型坐标），作为贴背的锚点。
REAR_Z = 4.985
TARGET_TRIANGLES = 12000
MIN_TRIANGLES_PER_ELEMENT = 12
# 这些部件上有印字（背面 FCPC 字牌），保留原始三角面，免得文字被减面压糊。
PROTECTED_PREFIXES = ("Placard", "Rear_Bag_box15")


def collect_elements(model):
    """按 Blockbench 4 的内联分组树，返回每个导出元素的世界坐标顶点与三角面。

    返回值元素形如 (positions, tris)：
    positions 是 {顶点序号: [x, y, z]}，tris 是 [(i0, i1, i2, uv0, uv1, uv2)]。
    """
    elements = {element["uuid"]: element for element in model["elements"]}
    result = []
    seen = set()

    def visit(node, parents, enabled=True):
        if isinstance(node, dict):
            rotation = node.get("rotation", [0, 0, 0])
            if any(rotation):
                parents = (*parents, (rotation, node["origin"]))
            for child in node["children"]:
                visit(child, parents, enabled and node.get("export", True))
            return
        if node in seen:
            raise ValueError("模型分组树里有重复元素")
        seen.add(node)
        element = elements[node]
        if not (enabled and element.get("export", True)):
            return
        names = list(element.get("vertices", {}).keys())
        index_of = {name: i for i, name in enumerate(names)}
        rotation = element.get("rotation", [0, 0, 0])
        origin = element.get("origin", [0, 0, 0])
        positions = {}
        for i, name in enumerate(names):
            point = element["vertices"][name][:3]
            point = bake.apply_rotation(rotation, origin, point, relative=True)
            for parent_rotation, parent_origin in reversed(parents):
                point = bake.apply_rotation(parent_rotation, parent_origin, point, relative=False)
            positions[i] = point
        tris = []
        for face in element.get("faces", {}).values():
            corners = face["vertices"]
            uvs = [tuple(face["uv"][name]) for name in corners]
            ids = [index_of[name] for name in corners]
            if len(ids) == 3:
                tris.append((ids[0], ids[1], ids[2], uvs[0], uvs[1], uvs[2]))
            elif len(ids) >= 4:
                tris.append((ids[0], ids[1], ids[2], uvs[0], uvs[1], uvs[2]))
                tris.append((ids[0], ids[2], ids[3], uvs[0], uvs[2], uvs[3]))
        if tris:
            result.append((element.get("name", ""), positions, tris))

    for node in model["outliner"]:
        visit(node, ())
    if seen != elements.keys() or not result:
        raise ValueError("未能完整导出模型")
    return result


def element_targets(counts, target_total, protected):
    """按各部件三角面数等比分配目标：受保护部件原样保留，其余每件至少留一个下限。"""
    if sum(counts) <= target_total:
        return list(counts)
    floors = [c if keep else min(c, MIN_TRIANGLES_PER_ELEMENT)
              for c, keep in zip(counts, protected)]
    lo, hi = 0.0, 1.0
    for _ in range(60):
        mid = (lo + hi) / 2
        got = sum(c if keep else min(c, max(f, round(c * mid)))
                  for c, f, keep in zip(counts, floors, protected))
        if got > target_total:
            hi = mid
        else:
            lo = mid
    return [c if keep else min(c, max(f, round(c * lo)))
            for c, f, keep in zip(counts, floors, protected)]


def main(source, model_path, texture_path, target_triangles=TARGET_TRIANGLES):
    model = json.loads(source.read_text(encoding="utf-8"))
    texture = bake.load_texture(model)
    if len(model["textures"]) != 1:
        raise ValueError("当前物品模型仅使用一张贴图")
    tex_w, tex_h = texture.size

    parts = collect_elements(model)
    all_points = [p for _, positions, _ in parts for p in positions.values()]
    bounds = [(min(p[i] for p in all_points), max(p[i] for p in all_points)) for i in range(3)]
    center = [(lo + hi) / 2 for lo, hi in bounds]
    max_extent = max(hi - lo for lo, hi in bounds)
    scale = 16 / max_extent

    protected = [name.startswith(PROTECTED_PREFIXES) for name, _, _ in parts]
    targets = element_targets([len(tris) for _, _, tris in parts], target_triangles, protected)
    packed = []

    def flat(point, uv):
        # 物品模型坐标（最长边 16 像素）与归一化 UV，三角面的第四角重复第三角
        return [*(round((point[i] - center[i]) * scale + 8, 3) for i in range(3)),
                round(uv[0] / tex_w, 5), round(uv[1] / tex_h, 5)]

    before = after = 0
    for (_, positions, tris), target in zip(parts, targets):
        before += len(tris)
        simplified_positions, simplified = simplify_triangles(positions, tris, target)
        after += len(simplified)
        for i0, i1, i2, uv0, uv1, uv2 in simplified:
            p0, p1, p2 = (simplified_positions[i] for i in (i0, i1, i2))
            packed.append(flat(p0, uv0) + flat(p1, uv1) + flat(p2, uv2) + flat(p2, uv2))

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
    texture.save(texture_path, optimize=True)

    print(f"已导出 {len(packed)} 个面（三角面 {before} -> {after}，受保护字牌原样保留）；"
          f"原始坐标范围 {bounds}；中心 {[round(c, 4) for c in center]}；最长边 {max_extent:.4f}")
    print(f"后壳锚点 mountZ = ({REAR_Z} - {center[2]:.4f}) / {max_extent:.4f} = "
          f"{(REAR_Z - center[2]) / max_extent:.5f}")
    print(f"贴图 {texture.size}")


if __name__ == "__main__":
    args = [Path(value) for value in sys.argv[1:]]
    target = int(sys.argv[4]) if len(args) > 3 else TARGET_TRIANGLES
    main(args[0], args[1], args[2], target)
