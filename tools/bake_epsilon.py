#!/usr/bin/env python3
"""把 Epsilon安全箱 .bbmodel 烘焙成模组物品模型。

Epsilon 与 alpha/gamma/kappa/theta/lambda 是同一套安全箱约定：
字面法线 = +y（朝上）、字读方向 = +x、字母头顶 = -z，
但这份工程在 Blockbench 里的摆放与旧模组模型差一次刚体旋转，烘焙后要把顶点
（已缩放到 16 并居中到 (8,8,8)）再对到既有约定上：

    (x, y, z) -> (16 - x, 16 - z, 16 - y)

（等价于绕 (0, 1, -1) 轴转 180°，行列式 +1，不会镜像贴图。）
这个变换是从旧版 epsilon_case.json 反推并逐面校验过的：用 V1-2 原模型跑同一
变换，1270 个面与新模型逐顶点、逐 UV 完全一致。

新版 V2 与 V1 的元素/分组完全相同（68 元素、1275 面、12 个带旋转的元素，
分组无旋转），只是重新展开了 UV、贴图升级成做旧金属 + EPSILON 铭牌
+ TERRAGROUP 标志，分辨率从 1024x1024 变成 2048x1024（宽高比 2:1）。
非正方形贴图必须等比缩放，默认输出长边 1024（即 1024x512）。

物品栏 display 沿用旧版 epsilon_case 的一套（模型姿态没变，gui 角度/位移/缩放、
手持与展示角度都保持原样）。

用法:
    python3 tools/bake_epsilon.py <input.bbmodel> <model.json> <texture.png>
        [--size 1024]
"""

import json
import sys

from PIL import Image

sys.path.insert(0, __file__.rsplit("/", 1)[0])
import bbmodel_to_mesh as bake

DISPLAY = {
    "gui": {"rotation": [70.0, 0.0, -20.0], "translation": [0.0, 0.05, 0], "scale": [0.9008, 0.9008, 0.9008]},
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
    if not quads:
        raise SystemExit("模型里没有可导出的面")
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
        "textures": {"0": "alpha_secure_case:item/epsilon_case", "particle": "#0"},
        "gui_light": "front",
        "display": DISPLAY,
        "quads": out_quads,
    }
    with open(out_model, "w", encoding="utf-8") as fh:
        json.dump(output, fh, separators=(",", ":"))

    rgba = texture.convert("RGBA")
    if size > 0 and max(rgba.size) != size:
        w, h = rgba.size
        k = size / float(max(w, h))
        new_size = (max(1, int(round(w * k))), max(1, int(round(h * k))))
        print("贴图 %s -> %s" % (rgba.size, new_size))
        rgba = rgba.resize(new_size, Image.LANCZOS)
    rgba.save(out_texture, optimize=True)
    print("wrote %s (%d quads), %s %s"
          % (out_model, len(out_quads), out_texture, rgba.size))


if __name__ == "__main__":
    main()
