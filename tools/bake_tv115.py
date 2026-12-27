#!/usr/bin/env python3
"""把 TV-115B防弹胸挂.bbmodel 烘焙成模组物品模型（TV-115B 防弹胸挂）。

原件是 4.10 格式：分组树内联在 outliner 里，元素既有 cube 也有 mesh，
整件胸挂只用一张 1024×1024 贴图。正面（插板袋与胸挂前片一侧）法线朝 -Z、
字母头顶朝 +Y，与 Minecraft 物品模型约定一致，所以不需要旋转，
只需要按分组树展开各部件（保留分组和元素自带的旋转），
等比缩放到最长边 16、居中到 (8, 8, 8)，贴图下采样到 512 存盘。

用法：python3 tools/bake_tv115.py <input.bbmodel> <model.json> <texture.png>
"""

import json
import sys
from pathlib import Path

from PIL import Image

import bbmodel_to_mesh as bake
from bake_lolkek import gui_display
from bake_partizan import collect_model_quads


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

    # 给角色穿在胸甲槽时的渲染层算锚点：
    # 后壳（Rear_shell_box1，原模型 z≈6.51~8.09）贴在玩家后背，前片与弹匣袋朝前。
    rear_z = 8.09
    print(f"已导出 {len(packed)} 个面；原始坐标范围 {bounds}；"
          f"中心 {[round(c, 4) for c in center]}；最长边 {max_extent:.4f}")
    print(f"后壳锚点 mountZ = ({rear_z} - {center[2]:.4f}) / {max_extent:.4f} = "
          f"{(rear_z - center[2]) / max_extent:.5f}")
    print(f"贴图 {texture.size}")


if __name__ == "__main__":
    args = list(map(Path, sys.argv[1:]))
    main(*args)
