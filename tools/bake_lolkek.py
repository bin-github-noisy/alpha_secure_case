#!/usr/bin/env python3
"""把 LolKek_3F_旅行_V1.bbmodel 烘焙成模组物品模型（LolKek 3F Transfer 旅行背包）。

模型自带 512×512 内嵌贴图，正面（带 3F 标志和拉链的一面）法线朝 -Z、
字母头顶朝 +Y，与 Minecraft 实体/物品模型“朝北”的约定一致，所以不需要旋转，
只需要等比缩放到最长边 16、居中到 (8, 8, 8)。

display 变换：
- gui 按正面文字坐标系（右 = -X、上 = +Y、法线 = -Z）算出正对观察者偏 20° 的
  3/4 视角，图标最长边占 15 像素（物品槽 16 像素）。
- 手持时把正面转向玩家：第一人称右 [0,225,0]、左 [0,45,0]，
  第三人称 [30,225,0]，缩放沿用其他物品的 0.55。

用法:
    python3 tools/bake_satchel.py <input.bbmodel> <model.json> <texture.png>
"""

import json
import math
import sys

from PIL import Image

sys.path.insert(0, __file__.rsplit("/", 1)[0])
import bbmodel_to_mesh as bake


def mat_mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def mat_vec(m, v):
    return tuple(sum(m[i][k] * v[k] for k in range(3)) for i in range(3))


def transpose(m):
    return [[m[j][i] for j in range(3)] for i in range(3)]


def euler_xyz(m):
    """把旋转矩阵分解成 display JSON 用的 [x, y, z]，满足 M = Rx(x) * Ry(y) * Rz(z)。"""
    b = math.asin(max(-1.0, min(1.0, m[0][2])))
    cb = math.cos(b)
    if abs(cb) < 1e-9:
        a, c = math.atan2(-m[1][2], m[2][2]), 0.0
    else:
        a = math.atan2(-m[1][2] / cb, m[2][2] / cb)
        c = math.atan2(-m[0][1] / cb, m[0][0] / cb)
    return [math.degrees(a), math.degrees(b), math.degrees(c)]


def gui_display(out_quads, azimuth=20.0, elevation=20.0, fit=15.0):
    """让正面文字正对物品栏观察者，返回 display.gui 片段。

    模型空间里文字面的基向量：右 = (-1,0,0)、上 = (0,1,0)、法线 = (0,0,-1)。
    投影约定同 tools/mesh_preview.py（+x 屏幕右、+y 屏幕上、+z 朝观察者）。
    """
    r = (-1.0, 0.0, 0.0)
    u = (0.0, 1.0, 0.0)
    n = (0.0, 0.0, -1.0)
    az, el = math.radians(azimuth), math.radians(elevation)
    rv = (math.cos(az), -math.sin(az) * math.sin(el), -math.sin(az) * math.cos(el))
    uv = (0.0, math.cos(el), -math.sin(el))
    nv = (math.sin(az), math.cos(az) * math.sin(el), math.cos(az) * math.cos(el))
    T = [[rv[0], uv[0], nv[0]], [rv[1], uv[1], nv[1]], [rv[2], uv[2], nv[2]]]
    B = [[r[0], u[0], n[0]], [r[1], u[1], n[1]], [r[2], u[2], n[2]]]
    M = mat_mul(T, transpose(B))
    rotation = euler_xyz(M)

    # 用旋转（不含缩放）算投影范围，再定缩放和居中位移
    pts = [(q[j * 5] / 16.0 - 0.5, q[j * 5 + 1] / 16.0 - 0.5, q[j * 5 + 2] / 16.0 - 0.5)
           for q in out_quads for j in range(4)]
    proj = [mat_vec(M, p) for p in pts]
    xs = [p[0] for p in proj]
    ys = [p[1] for p in proj]
    span = max(max(xs) - min(xs), max(ys) - min(ys))
    scale = (fit / 16.0) / span
    offx = (max(xs) + min(xs)) / 2.0
    offy = (max(ys) + min(ys)) / 2.0
    return {
        "rotation": [round(v, 2) for v in rotation],
        "translation": [round(-offx * 16, 2), round(-offy * 16, 2), 0],
        "scale": [round(scale, 4)] * 3,
    }


def main():
    if len(sys.argv) < 4:
        raise SystemExit(__doc__)
    src, out_model, out_texture = sys.argv[1], sys.argv[2], sys.argv[3]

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

    # 等比缩放到最长边 16，包围盒中心对齐 (8, 8, 8)
    all_pts = [p for pts, _ in quads for p in pts]
    mins = [min(p[i] for p in all_pts) for i in range(3)]
    maxs = [max(p[i] for p in all_pts) for i in range(3)]
    center = [(mins[i] + maxs[i]) / 2 for i in range(3)]
    scale = 16.0 / max(maxs[i] - mins[i] for i in range(3))
    print("包围盒 %.2f x %.2f x %.2f -> 缩放 %.4f，中心 (%.2f,%.2f,%.2f)，缩放后 %.2f x %.2f x %.2f"
          % (maxs[0] - mins[0], maxs[1] - mins[1], maxs[2] - mins[2],
             scale, *center,
             *[(maxs[i] - mins[i]) * scale for i in range(3)]))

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

    gui = gui_display(out_quads)
    print("gui display =", json.dumps(gui, ensure_ascii=False))
    display = {
        "gui": gui,
        "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.4, 0.4, 0.4]},
        "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.8, 0.8, 0.8]},
        "on_shelf": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1.0, 1.0, 1.0]},
        "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1.0, 1.0, 1.0]},
        "thirdperson_righthand": {"rotation": [30, 225, 0], "translation": [0, 2.5, 0],
                                  "scale": [0.55, 0.55, 0.55]},
        "thirdperson_lefthand": {"rotation": [30, 225, 0], "translation": [0, 2.5, 0],
                                 "scale": [0.55, 0.55, 0.55]},
        "firstperson_righthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0],
                                  "scale": [0.55, 0.55, 0.55]},
        "firstperson_lefthand": {"rotation": [0, 135, 0], "translation": [0, 0, 0],
                                 "scale": [0.55, 0.55, 0.55]},
    }
    output = {
        "fabric:type": "alpha_secure_case:mesh",
        "textures": {
            "0": "alpha_secure_case:item/" + out_model.rsplit("/", 1)[-1].rsplit(".", 1)[0],
            "particle": "#0",
        },
        "gui_light": "front",
        "display": display,
        "quads": out_quads,
    }
    with open(out_model, "w", encoding="utf-8") as fh:
        json.dump(output, fh, separators=(",", ":"))
    texture.save(out_texture, optimize=True)
    print(f"quads={len(out_quads)} texture={out_texture} {texture.size}")


if __name__ == "__main__":
    main()
