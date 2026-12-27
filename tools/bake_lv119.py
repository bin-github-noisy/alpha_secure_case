#!/usr/bin/env python3
"""把 Spiritus_Sys_V2.bbmodel 烘焙成模组物品模型（SS LV-119 插板胸挂）。

原件是 4.10 格式：分组树内联在 outliner 里，元素既有 cube 也有 mesh，
整件胸挂只用一张 1024×1024 贴图（LV119_Black_Division.png）。
正面（前片与弹匣挂板一侧）法线朝 -Z、头顶朝 +Y，与 Minecraft 物品模型约定一致，
所以不需要旋转，只需要按分组树展开各部件（保留分组和元素自带的旋转），
等比缩放到最长边 16、居中到 (8, 8, 8)，贴图下采样到 512 存盘。

用法：python3 tools/bake_lv119.py <input.bbmodel> <model.json> <texture.png>
"""

import json
import sys
from pathlib import Path

from PIL import Image

import bbmodel_to_mesh as bake
from bake_lolkek import gui_display
from bake_partizan import collect_model_quads

# 前后片所在分组：用来量本体（不含肩带）贴到躯干上的覆盖范围。
BODY_GROUPS = ("front_bag", "back_bag")
# 后片分组最靠后的 z（原模型坐标），作为贴背的锚点。
REAR_GROUP = "back_bag"
# 挂载缩放：模型从肩带顶到底部挂袋共 16 像素高，0.75 正好覆盖玩家躯干
# （肩 0 到腰 0.75 方块，12 像素）。
MOUNT_SCALE = 0.75
# 胸挂挂在躯干正中（肩 0 到腰 0.75 方块，中心 0.375）。
TRUNK_CENTER_Y = 0.375


def group_quads(model, group_names, texture_size):
    """只导出指定顶层分组下的面，坐标已应用分组链上的旋转。"""
    elements = {element["uuid"]: element for element in model["elements"]}
    found = set()

    def visit(node, parents, enabled=True, inside=False):
        if isinstance(node, dict):
            rotation = node.get("rotation", [0, 0, 0])
            if any(rotation):
                parents = (*parents, (rotation, node["origin"]))
            hit = inside or node.get("name") in group_names
            if hit and node.get("name") in group_names:
                found.add(node["name"])
            for child in node.get("children", []):
                yield from visit(child, parents, enabled and node.get("export", True), hit)
            return
        if not inside:
            return
        element = elements[node]
        if enabled and element.get("export", True):
            for points, uvs in bake.collect_quads({"elements": [element]}, *texture_size):
                for rotation, origin in reversed(parents):
                    points = [bake.apply_rotation(rotation, origin, p, relative=False) for p in points]
                yield points, uvs

    quads = []
    for node in model["outliner"]:
        quads.extend(visit(node, ()))
    missing = set(group_names) - found
    if missing:
        raise ValueError(f"模型里找不到分组 {sorted(missing)}")
    return quads


def main(source, model_path, texture_path, texture_size=512):
    model = json.loads(source.read_text(encoding="utf-8"))
    texture = bake.load_texture(model)
    if len(model["textures"]) != 1:
        raise ValueError("当前物品模型仅使用一张贴图")
    tex_size = (model["resolution"]["width"], model["resolution"]["height"])
    quads = collect_model_quads(model, tex_size)
    points = [p for corners, _ in quads for p in corners]
    bounds = [(min(p[i] for p in points), max(p[i] for p in points)) for i in range(3)]
    center = [(lo + hi) / 2 for lo, hi in bounds]
    max_extent = max(hi - lo for lo, hi in bounds)
    scale = 16 / max_extent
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

    body = group_quads(model, BODY_GROUPS, tex_size)
    body_points = [p for corners, _ in body for p in corners]
    body_norm_y = [(p[1] - center[1]) * scale + 8 for p in body_points]
    rear = group_quads(model, (REAR_GROUP,), tex_size)
    rear_z = max(p[2] for corners, _ in rear for p in corners)
    body_center_norm_y = (min(body_norm_y) + max(body_norm_y)) / 2
    anchor_z = (rear_z - center[2]) / max_extent
    mount_center_y = TRUNK_CENTER_Y - (8 - body_center_norm_y) * MOUNT_SCALE / 16
    coverage_top = mount_center_y - (max(body_norm_y) - 8) * MOUNT_SCALE / 16
    coverage_bottom = mount_center_y - (min(body_norm_y) - 8) * MOUNT_SCALE / 16

    print(f"已导出 {len(packed)} 个面；原始坐标范围 {bounds}；"
          f"中心 {[round(c, 4) for c in center]}；最长边 {max_extent:.4f}")
    print(f"后片锚点 mount.anchor_z = ({rear_z:.4f} - {center[2]:.4f}) / {max_extent:.4f} = {anchor_z:.5f}")
    print(f"前后片本体归一化 y = {min(body_norm_y):.3f} ~ {max(body_norm_y):.3f}（中心 {body_center_norm_y:.3f}）")
    print(f"若按本体居中：mount.center_y = {TRUNK_CENTER_Y} - (8 - {body_center_norm_y:.4f}) * "
          f"{MOUNT_SCALE} / 16 = {mount_center_y:.4f}，"
          f"本体覆盖躯干 {coverage_top:.3f} ~ {coverage_bottom:.3f} 方块（躯干 0 ~ 0.75）")
    print(f"若按缺省 center_y={TRUNK_CENTER_Y}：本体覆盖 "
          f"{TRUNK_CENTER_Y - (max(body_norm_y) - 8) * MOUNT_SCALE / 16:.3f} ~ "
          f"{TRUNK_CENTER_Y - (min(body_norm_y) - 8) * MOUNT_SCALE / 16:.3f} 方块")
    print(f"贴图 {texture.size}")


if __name__ == "__main__":
    args = list(map(Path, sys.argv[1:]))
    main(*args)
