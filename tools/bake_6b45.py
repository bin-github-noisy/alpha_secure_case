#!/usr/bin/env python3
"""把 6B45_防弹胸挂_通用_V2.bbmodel 烘焙成模组物品模型（6B45 通用防弹胸挂）。

原件是 4.10 格式：分组树内联在 outliner 里，元素既有 cube 也有 mesh，
整件胸挂只用一张 512×512 贴图（Ratnik_6B45_Universal.png）。
正面（护板、IFAK、弹匣袋一侧）法线朝 -Z、头顶朝 +Y，与 Minecraft 物品模型约定一致，
所以不需要旋转，只需要按分组树展开各部件（保留分组和元素自带的旋转），
等比缩放到最长边 16、居中到 (8, 8, 8)。

用法：python3 tools/bake_6b45.py <input.bbmodel> <model.json> <texture.png>
"""

import json
import sys
from pathlib import Path

from PIL import Image

import bbmodel_to_mesh as bake
from bake_lolkek import gui_display
from bake_partizan import collect_model_quads

# 整件模型最靠后的 z（rear_armor 背后的拉环），作为贴背的锚点。
REAR_Z = 8.67
# 前后护板本体（front_armor / rear_armor）的纵向中心，用于参考躯干对齐。
BODY_CENTER_Y = 17.4
# 挂载缩放：归一化后护板本体只有 8.66×12.78 像素（最长边 16 是护颈到腰封的整高），
# 玩家躯干是 8×12 像素，所以 1.0 才正好盖住整个躯干；0.8 时护板只有 6.9×10.2 像素，
# 穿在身上明显偏小（侧腰和腰部一大截露在外面）。
MOUNT_SCALE = 1.0
# 挂载纵向中心默认值：胸挂挂在躯干正中（肩 0 到腰 0.75 方块，中心 0.375）。
TRUNK_CENTER_Y = 0.375
# 前护板本体在归一化模型里的 y 范围（像素），换算见下面的打印。
FRONT_ARMOR_NORM_Y = (0.18, 12.96)


def main(source, model_path, texture_path, texture_size=512):
    model = json.loads(source.read_text(encoding="utf-8"))
    texture = bake.load_texture(model)
    if len(model["textures"]) != 1:
        raise ValueError("当前物品模型仅使用一张贴图")
    quads = collect_model_quads(model, (model["resolution"]["width"], model["resolution"]["height"]))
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

    print(f"已导出 {len(packed)} 个面；原始坐标范围 {bounds}；"
          f"中心 {[round(c, 4) for c in center]}；最长边 {max_extent:.4f}")
    print(f"后片锚点 mount.anchor_z = ({REAR_Z} - {center[2]:.4f}) / {max_extent:.4f} = "
          f"{(REAR_Z - center[2]) / max_extent:.5f}")
    body_norm_y = (BODY_CENTER_Y - center[1]) * scale + 8
    mount_center_y = TRUNK_CENTER_Y - (8 - body_norm_y) * MOUNT_SCALE / 16
    print(f"护板本体中心归一化 y = {body_norm_y:.4f}，"
          f"挂载 center_y = {TRUNK_CENTER_Y} - (8 - {body_norm_y:.4f}) * {MOUNT_SCALE} / 16 = "
          f"{mount_center_y:.4f}")
    print(f"挂载 scale = {MOUNT_SCALE}，护板覆盖躯干竖直范围 "
          f"{mount_center_y + (8 - FRONT_ARMOR_NORM_Y[1]) * MOUNT_SCALE / 16:.3f} ~ "
          f"{mount_center_y + (8 - FRONT_ARMOR_NORM_Y[0]) * MOUNT_SCALE / 16:.3f} 方块"
          f"（躯干 0 ~ 0.75）")
    print(f"贴图 {texture.size}")


if __name__ == "__main__":
    args = list(map(Path, sys.argv[1:]))
    main(*args)
