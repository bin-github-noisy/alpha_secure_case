#!/usr/bin/env python3
"""把 Alpha 安全箱 .bbmodel 烘焙成模组物品模型。

Alpha 安全箱（原件模型名 Alpha_Secured_Container）的铭牌面法线 = +y（朝上），
但字读方向是 -x、字母头顶 = +z，和物品栏展示要的朝向差半圈：直接上机时
铭牌上的 ALPHA 会上下颠倒。烘焙时把顶点整体绕 Y 轴转 180°：

    (x, y, z) -> (-x, y, -z)

（刚体旋转，行列式 +1，不会镜像贴图），文字就正过来了；随后等比缩放到
最长边 16 并居中到 (8, 8, 8)。

物品栏 gui 参数由 tools/compute_gui_display.py 按 azimuth=20、elevation=20、
fit=15 算出（rotation [70, 0, -20]），其余 display 槽位沿用旧版 alpha_case
的一套：模型姿态没变，手持与展示角度保持不变。

新版 V2 与 V1 的元素/分组完全相同（163 元素、2364 面、22 个带旋转的
元素、分组无旋转），只是重新展开了 UV、贴图从朴素色块升级成做旧金属
与铭牌，所以这里直接按 1024 输出（--size 可改）。

用法:
    python3 tools/bake_alpha.py <input.bbmodel> <model.json> <texture.png>
        [--size 1024]
"""

import json
import sys

from PIL import Image

sys.path.insert(0, __file__.rsplit("/", 1)[0])
import bbmodel_to_mesh as bake

# gui 由 compute_gui_display.py 按 azimuth=20 / elevation=20 / fit=15 算出
# （模型已绕 Y 轴转 180°）。
GUI = {
    "rotation": [70.0, 0.0, -20.0],
    "translation": [-0.13, -0.06, 0],
    "scale": [0.8686, 0.8686, 0.8686],
}

DISPLAY = {
    "gui": GUI,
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

    # 绕 Y 轴转 180°，把铭牌文字转正
    quads = [([(-p[0], p[1], -p[2]) for p in pts], uvs) for pts, uvs in quads]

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
            flat.append(round((p[0] - center[0]) * scale + 8.0, 4))
            flat.append(round((p[1] - center[1]) * scale + 8.0, 4))
            flat.append(round((p[2] - center[2]) * scale + 8.0, 4))
            flat.append(round(uv[0], 6))
            flat.append(round(uv[1], 6))
        out_quads.append(flat)

    output = {
        "fabric:type": "alpha_secure_case:mesh",
        "textures": {"0": "alpha_secure_case:item/alpha_case", "particle": "#0"},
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
