#!/usr/bin/env python3
"""把 Theta安全箱_V1.bbmodel 烘焙成模组物品模型，并把「THETA」字面转正到与另外三个箱子一致的约定：

    字面法线 = +y（朝上），字读方向（advance）= +x，字母头顶 = -z。

字面朝向不是猜的：从 THETA 元素的面片上量出纹理 u/v 对应的模型方向，
再配合贴图里 5 个字形的实际排布（沿 +v 堆叠、字形相对纹理逆时针旋转 90° 才正）
解出旋转矩阵。打印所有校验数字，方便复核。

用法:
    python3 tools/bake_theta.py <input.bbmodel> <model.json> <texture.png>
"""

import json
import math
import sys

sys.path.insert(0, __file__.rsplit("/", 1)[0])
import bbmodel_to_mesh as bake


def mat3_mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def mat3_vec(m, v):
    return tuple(sum(m[i][k] * v[k] for k in range(3)) for i in range(3))


def unit(v):
    ln = math.sqrt(sum(c * c for c in v)) or 1.0
    return tuple(c / ln for c in v)


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def dot(a, b):
    return sum(x * y for x, y in zip(a, b))


def main():
    if len(sys.argv) < 4:
        raise SystemExit(__doc__)
    src, out_model, out_texture = sys.argv[1], sys.argv[2], sys.argv[3]

    with open(src, "r", encoding="utf-8") as fh:
        model = json.load(fh)
    texture = bake.load_texture(model)
    tex_w, tex_h = texture.size
    quads = bake.collect_quads(model, tex_w, tex_h)

    # THETA 元素的北脸贴图区：u 114..143，v 0..126；字形实际在 u 120..135，v 41..84。
    # 找一个覆盖字形区、面积最小的面（就是那块字牌的面）。
    gu0, gu1, gv0, gv1 = 120 / tex_w, 135 / tex_w, 41 / tex_h, 84 / tex_h
    best = None
    for pts, uvs in quads:
        u_min, u_max = min(u for u, v in uvs), max(u for u, v in uvs)
        v_min, v_max = min(v for u, v in uvs), max(v for u, v in uvs)
        if u_min - 1e-6 <= gu0 and gu1 <= u_max + 1e-6 and v_min - 1e-6 <= gv0 and gv1 <= v_max + 1e-6:
            area = (u_max - u_min) * (v_max - v_min)
            if best is None or area < best[0]:
                best = (area, pts, uvs)
    if best is None:
        raise SystemExit("找不到覆盖 THETA 字形的面")
    area, pts, uvs = best

    # 量出纹理 +u、+v 方向对应的模型向量
    p0 = pts[0]
    du = dv = None
    for i in range(1, 4):
        ddu = uvs[i][0] - uvs[0][0]
        ddv = uvs[i][1] - uvs[0][1]
        delta = tuple(pts[i][j] - p0[j] for j in range(3))
        if du is None and abs(ddu) > 1e-6 and abs(ddu) > abs(ddv):
            du = unit(tuple(c / ddu for c in delta))
        if dv is None and abs(ddv) > 1e-6 and abs(ddv) > abs(ddu):
            dv = unit(tuple(c / ddv for c in delta))
    print("纹理+u -> 模型 %s   纹理+v -> 模型 %s" % (tuple(round(c, 3) for c in du), tuple(round(c, 3) for c in dv)))

    # 字形在纹理里沿 +v 排读（T-H-E-T-A 从上到下），且整体要逆时针转 90° 才正读，
    # 所以字读方向 advance = 纹理 +v，字母头顶 = 纹理 +u。
    advance = dv
    up = du
    normal = cross(advance, up)
    print("字读方向(模型) %s  字头顶(模型) %s  法线=读x顶 %s"
          % (tuple(round(c, 3) for c in advance), tuple(round(c, 3) for c in up), tuple(round(c, 3) for c in normal)))

    # 目标：advance->+x，up->-z，normal->+y（与 alpha/epsilon/gamma 约定一致）
    target_advance = (1.0, 0.0, 0.0)
    target_up = (0.0, 0.0, -1.0)
    target_normal = (0.0, 1.0, 0.0)
    S = [[advance[i], up[i], normal[i]] for i in range(3)]          # 列向量矩阵
    det = (S[0][0] * (S[1][1] * S[2][2] - S[1][2] * S[2][1])
           - S[0][1] * (S[1][0] * S[2][2] - S[1][2] * S[2][0])
           + S[0][2] * (S[1][0] * S[2][1] - S[1][1] * S[2][0]))
    print("源基向量组行列式 = %.3f（应为 +1）" % det)
    if det < 0.5:
        raise SystemExit("量出的字面基不是右手系，检查字形排布判断")
    # S 是正交阵，S^-1 = S^T；R = T * S^T
    St = [[S[j][i] for j in range(3)] for i in range(3)]
    T = [list(target_advance), list(target_up), list(target_normal)]
    T = [[T[j][i] for j in range(3)] for i in range(3)]             # 目标基按列
    R = mat3_mul(T, St)
    for name, vec in (("advance", advance), ("up", up), ("normal", normal)):
        got = mat3_vec(R, vec)
        want = dict(advance=target_advance, up=target_up, normal=target_normal)[name]
        print("R*%s = %s  (目标 %s, 误差 %.2e)"
              % (name, tuple(round(c, 4) for c in got), want, max(abs(got[i] - want[i]) for i in range(3))))

    rotated = [([mat3_vec(R, p) for p in pts], uvs) for pts, uvs in quads]

    # 缩放到最长边 16、居中 (8,8,8)
    all_pts = [p for pts, _ in rotated for p in pts]
    mins = [min(p[i] for p in all_pts) for i in range(3)]
    maxs = [max(p[i] for p in all_pts) for i in range(3)]
    center = [(mins[i] + maxs[i]) / 2 for i in range(3)]
    scale = 16.0 / max(maxs[i] - mins[i] for i in range(3))
    print("包围盒 %.2f x %.2f x %.2f -> 缩放 %.4f" %
          (maxs[0] - mins[0], maxs[1] - mins[1], maxs[2] - mins[2], scale))

    out_quads = []
    for pts, uvs in rotated:
        flat = []
        for p, uv in zip(pts, uvs):
            flat.append(round((p[0] - center[0]) * scale + 8.0, 4))
            flat.append(round((p[1] - center[1]) * scale + 8.0, 4))
            flat.append(round((p[2] - center[2]) * scale + 8.0, 4))
            flat.append(round(uv[0], 6))
            flat.append(round(uv[1], 6))
        out_quads.append(flat)

    # display 先按默认写，物品栏变换稍后由 gui_icon_fit.py 算好统一替换
    display = {
        "gui": {"rotation": [-30, 45, 0], "translation": [0, 0, 0], "scale": [1.0, 1.0, 1.0]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.4, 0.4, 0.4]},
        "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.8, 0.8, 0.8]},
        "on_shelf": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1.0, 1.0, 1.0]},
        "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1.0, 1.0, 1.0]},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.55, 0.55, 0.55]},
        "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.55, 0.55, 0.55]},
        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.55, 0.55, 0.55]},
        "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.55, 0.55, 0.55]},
    }
    output = {
        "fabric:type": "alpha_secure_case:mesh",
        "textures": {"0": "alpha_secure_case:item/theta_case", "particle": "#0"},
        "gui_light": "front",
        "display": display,
        "quads": out_quads,
    }
    with open(out_model, "w", encoding="utf-8") as fh:
        json.dump(output, fh, separators=(",", ":"))
    if texture.size != (512, 512):
        from PIL import Image
        texture = texture.resize((512, 512), Image.LANCZOS)
    texture.save(out_texture, optimize=True)
    print("wrote %s (%d quads), %s" % (out_model, len(out_quads), out_texture))


if __name__ == "__main__":
    main()
