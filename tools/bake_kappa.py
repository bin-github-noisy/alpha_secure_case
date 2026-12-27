#!/usr/bin/env python3
"""把 Kappa安全箱_V1.bbmodel 烘焙成模组物品模型（3×5 Kappa 安全箱）。

做两件事：

1. **姿态**：与 alpha/epsilon/gamma/theta/lambda 同一约定——字面法线 = +y（朝上）、
   字读方向 advance = +x、字母头顶 = -z。朝向不是猜的：从 Kappa_serial_plate
   的北脸（箱体正前方那块写着 KAPPA 的铭牌）面片上量出纹理 +u/+v 对应的模型方向，
   解出旋转矩阵，再等比缩放到最长边 16、居中 (8,8,8)。

2. **贴图**：工程内嵌一张 1024×1024 贴图，只用到上半张（v 0..547），
   按 theta/lambda 同样规格用 LANCZOS 缩到 512×512。铭牌上本来就写着 KAPPA，
   不需要重画文字。

用法:
    python3 tools/bake_kappa.py <input.bbmodel> <model.json> <texture.png>
"""

import json
import math
import sys

from PIL import Image

sys.path.insert(0, __file__.rsplit("/", 1)[0])
import bbmodel_to_mesh as bake

# Kappa_serial_plate 北脸上「KAPPA」字形的 UV 范围（从模型面片量出来：515..599 × 446..474）
GLYPH_U = (522, 590)
GLYPH_V = (450, 471)


def mat3_mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def mat3_vec(m, v):
    return tuple(sum(m[i][k] * v[k] for k in range(3)) for i in range(3))


def unit(v):
    ln = math.sqrt(sum(c * c for c in v)) or 1.0
    return tuple(c / ln for c in v)


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def gui_display(out_quads, azimuth=20.0, elevation=20.0, fit=15.0):
    """物品栏显示变换：与 alpha/epsilon/gamma/theta/lambda 同一角度（方位 20°、俯角 20°）。"""
    r = (math.cos(math.radians(azimuth)),
         -math.sin(math.radians(azimuth)) * math.sin(math.radians(elevation)),
         -math.sin(math.radians(azimuth)) * math.cos(math.radians(elevation)))
    u = (0.0, math.cos(math.radians(elevation)), -math.sin(math.radians(elevation)))
    n = (math.sin(math.radians(azimuth)),
         math.cos(math.radians(azimuth)) * math.sin(math.radians(elevation)),
         math.cos(math.radians(azimuth)) * math.cos(math.radians(elevation)))
    frame = [(1.0, 0.0, 0.0), (0.0, 0.0, -1.0), (0.0, 1.0, 0.0)]   # 字右 / 字上 / 法线
    B = [[f[i] for f in frame] for i in range(3)]
    Bt = [[B[j][i] for j in range(3)] for i in range(3)]
    T = [[r[0], u[0], n[0]], [r[1], u[1], n[1]], [r[2], u[2], n[2]]]
    M = mat3_mul(T, Bt)
    b = math.asin(max(-1.0, min(1.0, M[0][2])))
    cb = math.cos(b)
    if abs(cb) < 1e-9:
        a, c = math.atan2(-M[1][2], M[2][2]), 0.0
    else:
        a = math.atan2(-M[1][2] / cb, M[2][2] / cb)
        c = math.atan2(-M[0][1] / cb, M[0][0] / cb)
    rotation = [math.degrees(a), math.degrees(b), math.degrees(c)]

    pts = [(out_quads[i][j * 5] / 16.0 - 0.5, out_quads[i][j * 5 + 1] / 16.0 - 0.5,
            out_quads[i][j * 5 + 2] / 16.0 - 0.5) for i in range(len(out_quads)) for j in range(4)]
    proj = [mat3_vec(M, p) for p in pts]
    xs = [p[0] for p in proj]
    ys = [p[1] for p in proj]
    span = max(max(xs) - min(xs), max(ys) - min(ys))
    s = (fit / 16.0) / span
    offx = (max(xs) + min(xs)) / 2.0
    offy = (max(ys) + min(ys)) / 2.0
    return {"rotation": [round(v, 2) for v in rotation],
            "translation": [round(-offx * 16, 2), round(-offy * 16, 2), 0],
            "scale": [round(s, 4)] * 3}


def main():
    if len(sys.argv) < 4:
        raise SystemExit(__doc__)
    src, out_model, out_texture = sys.argv[1], sys.argv[2], sys.argv[3]

    with open(src, "r", encoding="utf-8") as fh:
        model = json.load(fh)
    texture = bake.load_texture(model)
    tex_w, tex_h = texture.size
    quads = bake.collect_quads(model, tex_w, tex_h)
    print("工程内嵌贴图 %s，%d x %d，元素 %d 个，面 %d 个"
          % (model.get("textures", [{}])[0].get("name"), tex_w, tex_h,
             len(model.get("elements", [])), len(quads)))

    # ---- 1. 找出写着 KAPPA 的铭牌面，量出纹理轴向 ----
    gu0, gu1 = GLYPH_U[0] / tex_w, GLYPH_U[1] / tex_w
    gv0, gv1 = GLYPH_V[0] / tex_h, GLYPH_V[1] / tex_h
    best = None
    for pts, uvs in quads:
        u_min, u_max = min(u for u, v in uvs), max(u for u, v in uvs)
        v_min, v_max = min(v for u, v in uvs), max(v for u, v in uvs)
        if u_min - 1e-6 <= gu0 and gu1 <= u_max + 1e-6 and v_min - 1e-6 <= gv0 and gv1 <= v_max + 1e-6:
            area = (u_max - u_min) * (v_max - v_min)
            if best is None or area < best[0]:
                best = (area, pts, uvs)
    if best is None:
        raise SystemExit("找不到覆盖 KAPPA 铭牌字形的面")
    _, pts, uvs = best
    p0 = pts[0]
    du = dv = None
    for i in range(1, 4):
        ddu = uvs[i][0] - uvs[0][0]
        ddv = uvs[i][1] - uvs[0][1]
        delta = tuple(pts[i][j] - p0[j] for j in range(3))
        if du is None and abs(ddu) > 1e-6 and abs(ddv) < 1e-6:
            du = unit(tuple(c / ddu for c in delta))
        if dv is None and abs(ddv) > 1e-6 and abs(ddu) < 1e-6:
            dv = unit(tuple(c / ddv for c in delta))
    print("纹理+u -> 模型 %s   纹理+v -> 模型 %s"
          % (tuple(round(c, 3) for c in du), tuple(round(c, 3) for c in dv)))

    # KAPPA 是横排字：字读方向 = 纹理 +u，字母头顶 = 纹理 -v
    advance = du
    up = tuple(-c for c in dv)
    normal = cross(advance, up)
    print("字读方向(模型) %s  字头顶(模型) %s  法线=读x顶 %s"
          % (tuple(round(c, 3) for c in advance), tuple(round(c, 3) for c in up),
             tuple(round(c, 3) for c in normal)))

    target_advance, target_up, target_normal = (1.0, 0.0, 0.0), (0.0, 0.0, -1.0), (0.0, 1.0, 0.0)
    S = [[advance[i], up[i], normal[i]] for i in range(3)]
    det = (S[0][0] * (S[1][1] * S[2][2] - S[1][2] * S[2][1])
           - S[0][1] * (S[1][0] * S[2][2] - S[1][2] * S[2][0])
           + S[0][2] * (S[1][0] * S[2][1] - S[1][1] * S[2][0]))
    print("源基向量组行列式 = %.3f（应为 +1）" % det)
    if det < 0.5:
        raise SystemExit("量出的字面基不是右手系，检查字形排布判断")
    St = [[S[j][i] for j in range(3)] for i in range(3)]
    T = [list(target_advance), list(target_up), list(target_normal)]
    T = [[T[j][i] for j in range(3)] for i in range(3)]
    R = mat3_mul(T, St)
    worst = 0.0
    for name, vec in (("advance", advance), ("up", up), ("normal", normal)):
        got = mat3_vec(R, vec)
        want = dict(advance=target_advance, up=target_up, normal=target_normal)[name]
        err = max(abs(got[i] - want[i]) for i in range(3))
        worst = max(worst, err)
        print("R*%s = %s  (目标 %s, 误差 %.2e)"
              % (name, tuple(round(c, 4) for c in got), want, err))
    if worst > 1e-9:
        raise SystemExit("旋转矩阵没把字面解到位")

    rotated = [([mat3_vec(R, p) for p in pts], uvs) for pts, uvs in quads]

    # ---- 2. 缩放居中 ----
    all_pts = [p for pts, _ in rotated for p in pts]
    mins = [min(p[i] for p in all_pts) for i in range(3)]
    maxs = [max(p[i] for p in all_pts) for i in range(3)]
    center = [(mins[i] + maxs[i]) / 2 for i in range(3)]
    scale = 16.0 / max(maxs[i] - mins[i] for i in range(3))
    print("包围盒 %.2f x %.2f x %.2f -> 缩放 %.4f，中心 (%.2f,%.2f,%.2f)"
          % (maxs[0] - mins[0], maxs[1] - mins[1], maxs[2] - mins[2], scale, *center))
    print("缩放后尺寸 %.2f x %.2f x %.2f"
          % tuple((maxs[i] - mins[i]) * scale for i in range(3)))
    print("旋转后 字读方向 %s / 字头顶 %s / 字面法线 %s"
          % (tuple(round(c, 4) for c in mat3_vec(R, advance)),
             tuple(round(c, 4) for c in mat3_vec(R, up)),
             tuple(round(c, 4) for c in mat3_vec(R, normal))))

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

    gui = gui_display(out_quads)
    print("gui display %s" % json.dumps(gui, ensure_ascii=False))

    display = {
        "gui": gui,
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
        "textures": {"0": "alpha_secure_case:item/kappa_case", "particle": "#0"},
        "gui_light": "front",
        "display": display,
        "quads": out_quads,
    }
    with open(out_model, "w", encoding="utf-8") as fh:
        json.dump(output, fh, separators=(",", ":"))

    rgba = texture.convert("RGBA")
    if rgba.size != (512, 512):
        print("贴图 %s -> (512, 512)" % (rgba.size,))
        rgba = rgba.resize((512, 512), Image.LANCZOS)
    rgba.save(out_texture, optimize=True)
    print("wrote %s (%d quads), %s %s"
          % (out_model, len(out_quads), out_texture, rgba.size))


if __name__ == "__main__":
    main()
