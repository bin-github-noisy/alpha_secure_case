#!/usr/bin/env python3
"""按「字面朝观察者」的目标视向，算出物品模型 gui display 的旋转/缩放/位移。

用法:
    python3 tools/gui_icon_fit.py <models/item/xxx.json> [选项]

选项:
    --azimuth A    方位角（正值让字面朝屏幕右偏，露出字面左侧的侧面），默认 20
    --elevation E  俯角（正值从上往下看，露出箱体顶缘），默认 20
    --fit PX       图标最长边的目标像素，默认 15（物品槽 16 像素）
    --text-frame   模型空间里文字面的基向量 "r;u;n"，默认 "1,0,0;0,0,-1;0,1,0"

坐标系与投影约定（用原版 models/block/block.json 的 gui 旋转 [30,225,0] 校准）：
    display rotation [a,b,c] 的矩阵为 M = Rx(a) * Ry(b) * Rz(c)（先 Z、后 Y、最后 X）；
    视空间里 +x = 屏幕右，+y = 屏幕上，+z = 朝观察者（z 大的在前）。
    模型坐标 0..16；MC 先平移到槽位中心再绕模型中心旋转，位移 JSON 数值约等于像素。
"""

import json
import math
import sys


def rot_x(d):
    r = math.radians(d); c, s = math.cos(r), math.sin(r)
    return [[1, 0, 0], [0, c, -s], [0, s, c]]


def rot_y(d):
    r = math.radians(d); c, s = math.cos(r), math.sin(r)
    return [[c, 0, s], [0, 1, 0], [-s, 0, c]]


def rot_z(d):
    r = math.radians(d); c, s = math.cos(r), math.sin(r)
    return [[c, -s, 0], [s, c, 0], [0, 0, 1]]


def mm(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def mv(m, v):
    return tuple(sum(m[i][k] * v[k] for k in range(3)) for i in range(3))


def parse_frame(text):
    rows = [tuple(float(v) for v in part.strip().split(",")) for part in text.split(";")]
    return rows[0], rows[1], rows[2]


def target_matrix(r, u, n, az_deg, el_deg):
    """把模型空间的文字基 (r,u,n) 映到目标视向的旋转矩阵。"""
    az, el = math.radians(az_deg), math.radians(el_deg)
    rv = (math.cos(az), -math.sin(az) * math.sin(el), -math.sin(az) * math.cos(el))
    uv = (0.0, math.cos(el), -math.sin(el))
    nv = (math.sin(az), math.cos(az) * math.sin(el), math.cos(az) * math.cos(el))
    T = [[rv[0], uv[0], nv[0]], [rv[1], uv[1], nv[1]], [rv[2], uv[2], nv[2]]]
    B = [[r[0], u[0], n[0]], [r[1], u[1], n[1]], [r[2], u[2], n[2]]]
    Bt = [[B[j][i] for j in range(3)] for i in range(3)]
    return mm(T, Bt), (rv, uv, nv)


def euler_from_matrix(m):
    """求 [a,b,c] 使 Rx(a)*Ry(b)*Rz(c) == m。"""
    a = math.degrees(math.atan2(-m[1][2], m[2][2]))
    b = math.degrees(math.asin(max(-1.0, min(1.0, m[0][2]))))
    c = math.degrees(math.atan2(-m[0][1], m[0][0]))
    return [a, b, c]


def fmt(v):
    return "(%.2f,%.2f,%.2f)" % v


def max_err(M, rot):
    rec = mm(rot_x(rot[0]), mm(rot_y(rot[1]), rot_z(rot[2])))
    return max(abs(rec[i][j] - M[i][j]) for i in range(3) for j in range(3))


def main():
    args = sys.argv[1:]
    if not args:
        raise SystemExit(__doc__)
    path = args[0]
    opts = {}
    i = 1
    while i < len(args):
        if args[i].startswith("--"):
            opts[args[i][2:]] = args[i + 1]
            i += 2
        else:
            i += 1
    az = float(opts.get("azimuth", 20))
    el = float(opts.get("elevation", 20))
    fit = float(opts.get("fit", 15))
    r, u, n = parse_frame(opts.get("text-frame", "1,0,0;0,0,-1;0,1,0"))

    data = json.load(open(path, encoding="utf-8"))
    pts = [(q[k * 5], q[k * 5 + 1], q[k * 5 + 2]) for q in data["quads"] for k in range(4)]
    cx = (min(p[0] for p in pts) + max(p[0] for p in pts)) / 2
    cy = (min(p[1] for p in pts) + max(p[1] for p in pts)) / 2
    cz = (min(p[2] for p in pts) + max(p[2] for p in pts)) / 2

    M, (rv, uv, nv) = target_matrix(r, u, n, az, el)
    proj = [mv(M, (p[0] - cx, p[1] - cy, p[2] - cz)) for p in pts]
    xs = [p[0] for p in proj]
    ys = [p[1] for p in proj]
    w = max(xs) - min(xs)
    h = max(ys) - min(ys)
    scale = fit / max(w, h)
    offx = (max(xs) + min(xs)) / 2
    offy = (max(ys) + min(ys)) / 2
    rot = euler_from_matrix(M)

    print("模型: %s" % path)
    print("  模型尺寸 X=%.2f Y=%.2f Z=%.2f, 中心(%.2f,%.2f,%.2f)"
          % (max(p[0] for p in pts) - min(p[0] for p in pts),
             max(p[1] for p in pts) - min(p[1] for p in pts),
             max(p[2] for p in pts) - min(p[2] for p in pts), cx, cy, cz))
    print("  视向 az=%.0f el=%.0f -> 视空间 文字右%s 文字上%s 面法线%s"
          % (az, el, fmt(rv), fmt(uv), fmt(nv)))
    print("  投影 %.2f x %.2f 单位, 缩放 %.4f -> %.1f x %.1f 像素, 居中偏移(%.2f,%.2f)"
          % (w, h, scale, w * scale, h * scale, -offx * scale, -offy * scale))
    print("  旋转重构误差 %.2e" % max_err(M, rot))
    snippet = {"rotation": [round(v, 2) for v in rot],
               "translation": [round(-offx * scale, 2), round(-offy * scale, 2), 0],
               "scale": [round(scale, 4)] * 3}
    print(json.dumps({"gui": snippet}, ensure_ascii=False))


if __name__ == "__main__":
    main()
