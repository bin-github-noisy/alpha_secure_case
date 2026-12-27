#!/usr/bin/env python3
"""算出让「有字的一面正对物品栏观察者」的 display 变换，并打印可直接写进模型 JSON 的片段。

用法:
    python3 tools/compute_gui_display.py <item_model.json> [选项]

选项:
    --azimuth A    绕屏幕竖轴再转的角度（正值多露出观察侧的一侧面），默认 24
    --elevation E  俯视角（正值从上往下看，能看到箱体顶缘），默认 20
    --fit F        图标最长边占多少像素，默认 15（物品槽 16 像素）
    --text-frame   指定文字面基向量（模型空间 r,u,n），默认 "1,0,0; 0,0,-1; 0,1,0"

约定：文字面基向量为 (r=文字右, u=文字上, n=面朝外法线)，模型空间。
投影约定同 mesh_preview.py，用原版 block.json 的 gui 旋转 [30,225,0] 校准。
"""

import json
import math
import sys


def parse_frame(text):
    parts = [p.strip() for p in text.split(";")]
    vecs = [tuple(float(v) for v in p.replace(" ", "").split(",")) for p in parts]
    return vecs


def mat_mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def transpose(m):
    return [[m[j][i] for j in range(3)] for i in range(3)]


def mat_vec(m, v):
    return tuple(sum(m[i][k] * v[k] for k in range(3)) for i in range(3))


def euler_xyz(m):
    """把旋转矩阵分解成 display JSON 用的 [x, y, z]，满足 M = Rx(x) * Ry(y) * Rz(z)。"""
    b = math.asin(max(-1.0, min(1.0, m[0][2])))
    cb = math.cos(b)
    if abs(cb) < 1e-9:
        a = math.atan2(-m[1][2], m[2][2])
        c = 0.0
    else:
        a = math.atan2(-m[1][2] / cb, m[2][2] / cb)
        c = math.atan2(-m[0][1] / cb, m[0][0] / cb)
    return [math.degrees(a), math.degrees(b), math.degrees(c)]


def main():
    args = sys.argv[1:]
    if not args:
        raise SystemExit(__doc__)
    model_path = args[0]
    azimuth = 24.0
    elevation = 20.0
    fit = 15.0
    frame = "1,0,0; 0,0,-1; 0,1,0"
    for flag, name in (("--azimuth", "az"), ("--elevation", "el"), ("--fit", "fit")):
        if flag in args:
            v = float(args[args.index(flag) + 1])
            if name == "az":
                azimuth = v
            elif name == "el":
                elevation = v
            else:
                fit = v
    if "--text-frame" in args:
        frame = args[args.index("--text-frame") + 1]

    r, u, n = parse_frame(frame)
    az, el = math.radians(azimuth), math.radians(elevation)
    # 目标：文字右 -> 屏幕右，文字上 -> 屏幕上偏里，面朝法线 -> 朝观察者偏下
    rv = (math.cos(az), -math.sin(az) * math.sin(el), -math.sin(az) * math.cos(el))
    uv = (0.0, math.cos(el), -math.sin(el))
    nv = (math.sin(az), math.cos(az) * math.sin(el), math.cos(az) * math.cos(el))
    T = [[rv[0], uv[0], nv[0]], [rv[1], uv[1], nv[1]], [rv[2], uv[2], nv[2]]]
    B = [[r[0], u[0], n[0]], [r[1], u[1], n[1]], [r[2], u[2], n[2]]]
    M = mat_mul(T, transpose(B))
    rotation = euler_xyz(M)

    # 用旋转（不含缩放）算投影范围，再定缩放和居中位移
    data = json.load(open(model_path, encoding="utf-8"))
    pts = [(q[i * 5] / 16.0 - 0.5, q[i * 5 + 1] / 16.0 - 0.5, q[i * 5 + 2] / 16.0 - 0.5)
           for q in data["quads"] for i in range(4)]
    proj = [mat_vec(M, p) for p in pts]
    xs = [p[0] for p in proj]
    ys = [p[1] for p in proj]
    span = max(max(xs) - min(xs), max(ys) - min(ys))
    scale_v = (fit / 16.0) / span
    offx = (max(xs) + min(xs)) / 2.0
    offy = (max(ys) + min(ys)) / 2.0
    print("azimuth=%.1f elevation=%.1f" % (azimuth, elevation))
    print("gui rotation    = [%.2f, %.2f, %.2f]" % tuple(rotation))
    print("gui scale       = [%.4f, %.4f, %.4f]" % (scale_v, scale_v, scale_v))
    print("gui translation = [%.2f, %.2f, 0]   (水平偏移 %.2fpx, 垂直偏移 %.2fpx)"
          % (-offx * 16, -offy * 16, -offx * 16, -offy * 16))
    print("投影尺寸: %.2f x %.2f 模型单位 -> 缩放后 %.1f x %.1f 像素"
          % (max(xs) - min(xs), max(ys) - min(ys),
             (max(xs) - min(xs)) * scale_v * 16, (max(ys) - min(ys)) * scale_v * 16))
    snippet = {"rotation": [round(v, 2) for v in rotation],
               "translation": [round(-offx * 16, 2), round(-offy * 16, 2), 0],
               "scale": [round(scale_v, 4)] * 3}
    print(json.dumps({"gui": snippet}, ensure_ascii=False))


if __name__ == "__main__":
    main()
