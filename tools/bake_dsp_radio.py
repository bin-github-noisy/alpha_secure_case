#!/usr/bin/env python3
"""把 Digital_secu_AI_草稿_.bbmodel（Digital Secure DSP 无线电收发器）烘焙成模组物品模型。

原件是 4.10 格式，34 个元素（30 个 mesh + 4 个 cube），一张 1024×1024 贴图。
控制面板（DSP / TEST / TX / RX 字面）在模型 -Z 一侧、天线头朝 +Y，
烘焙后绕 Y 轴转 180° 把控制面板对到 +Z，物品栏里正面朝观察者、天线朝上：

    (x, y, z) -> (16 - x, y, 16 - z)

用法：python3 tools/bake_dsp_radio.py <input.bbmodel> <model.json> <texture.png> [--size 1024]
"""

import json
import sys
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
import bbmodel_to_mesh as bake

# 物品栏图标：正面（控制面板）朝观察者，机身斜放、露出一点厚度，让细长的收发器占满图标。
# 数值由 tools/gui_icon_fit.py 的同款投影算出来（视向 az=18 el=10，绕视轴再滚 -25°），
# 最长边 15 像素。
DISPLAY = {
    "gui": {"rotation": [-1.17, 20.48, -26.38], "translation": [0.45, 0.33, 0], "scale": [0.9924, 0.9924, 0.9924]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.4, 0.4, 0.4]},
    "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.85, 0.85, 0.85]},
    "on_shelf": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1.0, 1.0, 1.0]},
    "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1.0, 1.0, 1.0]},
    "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 2.5, 0], "scale": [0.55, 0.55, 0.55]},
    "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 2.5, 0], "scale": [0.55, 0.55, 0.55]},
    "firstperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.55, 0.55, 0.55]},
    "firstperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.55, 0.55, 0.55]},
}


def main():
    if len(sys.argv) < 4:
        raise SystemExit(__doc__)
    src, out_model, out_texture = sys.argv[1], sys.argv[2], sys.argv[3]
    size = 1024
    if "--size" in sys.argv:
        size = int(sys.argv[sys.argv.index("--size") + 1])

    with open(src, "r", encoding="utf-8") as fh:
        model = json.load(fh)
    texture = bake.load_texture(model)
    tex_w, tex_h = texture.size
    quads = bake.collect_quads(model, tex_w, tex_h)
    print("工程内嵌贴图 %s，%d x %d，元素 %d 个，面 %d 个"
          % (model.get("textures", [{}])[0].get("name"), tex_w, tex_h,
             len(model.get("elements", [])), len(quads)))

    all_pts = [p for pts, _ in quads for p in pts]
    mins = [min(p[i] for p in all_pts) for i in range(3)]
    maxs = [max(p[i] for p in all_pts) for i in range(3)]
    center = [(mins[i] + maxs[i]) / 2 for i in range(3)]
    scale = 16.0 / max(maxs[i] - mins[i] for i in range(3))
    print("包围盒 %.2f x %.2f x %.2f -> 缩放 %.4f"
          % (maxs[0] - mins[0], maxs[1] - mins[1], maxs[2] - mins[2], scale))

    out_quads = []
    for pts, uvs in quads:
        flat = []
        for p, uv in zip(pts, uvs):
            x = (p[0] - center[0]) * scale + 8.0
            y = (p[1] - center[1]) * scale + 8.0
            z = (p[2] - center[2]) * scale + 8.0
            rx, ry, rz = 16.0 - x, y, 16.0 - z
            flat.extend([round(rx, 4), round(ry, 4), round(rz, 4),
                         round(uv[0], 6), round(uv[1], 6)])
        out_quads.append(flat)

    output = {
        "fabric:type": "alpha_secure_case:mesh",
        "textures": {"0": "alpha_secure_case:item/dsp_radio", "particle": "#0"},
        "gui_light": "front",
        "display": DISPLAY,
        "quads": out_quads,
    }
    Path(out_model).parent.mkdir(parents=True, exist_ok=True)
    with open(out_model, "w", encoding="utf-8") as fh:
        json.dump(output, fh, separators=(",", ":"))
        fh.write("\n")

    rgba = texture.convert("RGBA")
    if size > 0 and rgba.size != (size, size):
        rgba = rgba.resize((size, size), Image.LANCZOS)
    Path(out_texture).parent.mkdir(parents=True, exist_ok=True)
    rgba.save(out_texture, optimize=True)
    print("wrote %s (%d quads), %s %s"
          % (out_model, len(out_quads), out_texture, rgba.size))


if __name__ == "__main__":
    main()
