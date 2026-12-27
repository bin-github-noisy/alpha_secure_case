#!/usr/bin/env python3
"""把 USSOCOM_SATL_AI_草稿_.bbmodel 烘焙成模组物品模型（USSOCOM SATL Bridger 突击背包）。

原件是 4.10 格式：分组树内联在 outliner 里，元素既有 cube 也有 mesh，
整只包只用一张 2048×1024 贴图（2:1）。正面（顶盖与主仓拉链一侧）法线朝 -Z、
字母头顶朝 +Y，与 Minecraft 物品模型约定一致，所以不需要旋转，
只需要按分组树展开各部件（保留分组和元素自带的旋转），
等比缩放到最长边 16、居中到 (8, 8, 8)。

贴图是 2:1 的非正方形尺寸，为了避免图集里的非方形贴图问题，
把它下采样到 1024×512 后贴进 1024×1024 方形图集的上半部分，
UV 的 v 分量同步乘 0.5，图案不拉伸、不变形。

用法：python3 tools/bake_ussocom_satl.py <input.bbmodel> <model.json> <texture.png>
"""

import json
import sys
from pathlib import Path

from PIL import Image

import bbmodel_to_mesh as bake
from bake_lolkek import gui_display
from bake_partizan import collect_model_quads

ATLAS_SIZE = 1024


def main(source, model_path, texture_path):
    model = json.loads(source.read_text(encoding="utf-8"))
    texture = bake.load_texture(model)
    if len(model["textures"]) != 1:
        raise ValueError("当前物品模型仅使用一张贴图")
    quads = collect_model_quads(model, (model["resolution"]["width"], model["resolution"]["height"]))

    # 2:1 贴图下采样后放进方形图集的上半部分，再按图集比例缩放 UV。
    art_width = ATLAS_SIZE
    art_height = texture.height * ATLAS_SIZE // texture.width
    atlas = Image.new("RGBA", (ATLAS_SIZE, ATLAS_SIZE), (0, 0, 0, 0))
    atlas.paste(texture.resize((art_width, art_height), Image.LANCZOS), (0, 0))
    uv_scale_u = art_width / ATLAS_SIZE
    uv_scale_v = art_height / ATLAS_SIZE

    points = [p for corners, _ in quads for p in corners]
    bounds = [(min(p[i] for p in points), max(p[i] for p in points)) for i in range(3)]
    center = [(lo + hi) / 2 for lo, hi in bounds]
    max_extent = max(hi - lo for lo, hi in bounds)
    scale = 16 / max_extent
    packed = [
        [coord for p, uv in zip(corners, uvs)
         for coord in [*(round((p[i] - center[i]) * scale + 8, 4) for i in range(3)),
                       round(uv[0] * uv_scale_u, 6), round(uv[1] * uv_scale_v, 6)]]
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
    atlas.save(texture_path, optimize=True)
    panel_z = 5.78
    print(f"已导出 {len(packed)} 个面；原始坐标范围 {bounds}；"
          f"中心 {[round(c, 4) for c in center]}；最长边 {max_extent:.4f}")
    print(f"靠背板锚点 mountZ = ({panel_z} - {center[2]:.4f}) / {max_extent:.4f} = "
          f"{(panel_z - center[2]) / max_extent:.5f}")
    print(f"贴图 {atlas.size}（图案区 {art_width}×{art_height}）")


if __name__ == "__main__":
    args = list(map(Path, sys.argv[1:]))
    main(*args)
