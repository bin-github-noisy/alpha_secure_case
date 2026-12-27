#!/usr/bin/env python3
"""把 Gamma安全箱 .bbmodel 烘焙成模组物品模型。

Gamma 安全箱的朝向与 alpha/epsilon/kappa/theta/lambda 一致：
字面法线 = +y（朝上）、字读方向 = +x、字母头顶 = -z，
但这份工程在 Blockbench 里摆得和旧模组模型不同，烘焙后还要做一次
刚体旋转把顶点对到既有约定上：

    (x, y, z) -> (16 - x, 16 - z, 16 - y)

（等价于绕 (0, 1, -1) 轴转 180°，行列式 +1，不会镜像贴图。）
物品栏 display 沿用旧版 gamma_case 的一套，模型姿态没变就不必重算。

新版 AI 草稿与旧 V1 的元素/分组完全相同，只是重新展开了 UV，
贴图从 1024 提到 2048 并画了更多做旧金属与警示黄条，
这里默认按 1024 输出（--size 可改）。

用法:
    python3 tools/bake_gamma.py <input.bbmodel> <model.json> <texture.png>
        [--size 1024]
"""

import json
import sys

from PIL import Image

sys.path.insert(0, __file__.rsplit("/", 1)[0])
import bbmodel_to_mesh as bake

DISPLAY = {
    "gui": {"rotation": [70.0, 0.0, -20.0], "translation": [0.0, 0.06, 0], "scale": [0.9297, 0.9297, 0.9297]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.4, 0.4, 0.4]},
    "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.8, 0.8, 0.8]},
    "on_shelf": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1.0, 1.0, 1.0]},
    "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1.0, 1.0, 1.0]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.55, 0.55, 0.55]},
    "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.55, 0.55, 0.55]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.55, 0.55, 0.55]},
    "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.55, 0.55, 0.55]},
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
            rx, ry, rz = 16.0 - x, 16.0 - z, 16.0 - y
            flat.extend([round(rx, 4), round(ry, 4), round(rz, 4),
                         round(uv[0], 6), round(uv[1], 6)])
        out_quads.append(flat)

    output = {
        "fabric:type": "alpha_secure_case:mesh",
        "textures": {"0": "alpha_secure_case:item/gamma_case", "particle": "#0"},
        "gui_light": "front",
        "display": DISPLAY,
        "quads": out_quads,
    }
    with open(out_model, "w", encoding="utf-8") as fh:
        json.dump(output, fh, separators=(",", ":"))

    rgba = texture.convert("RGBA")
    if size > 0 and rgba.size != (size, size):
        print("贴图 %s -> (%d, %d)" % (rgba.size, size, size))
        rgba = rgba.resize((size, size), Image.LANCZOS)
    rgba.save(out_texture, optimize=True)
    print("wrote %s (%d quads), %s %s"
          % (out_model, len(out_quads), out_texture, rgba.size))


if __name__ == "__main__":
    main()
