#!/usr/bin/env python3
"""按物品 display 变换渲染自定义 mesh 模型，用于自查物品栏图标的朝向。

用法:
    python3 tools/mesh_preview.py <item_model.json> <texture.png> [选项]

选项:
    --context gui|fixed|ground      取哪个 display 变换（默认 gui）
    --rotation "x,y,z"              覆盖 display 旋转
    --scale "sx,sy,sz"              覆盖 display 缩放
    --translation "tx,ty,tz"        覆盖 display 位移
    --out preview.png               输出 PNG（默认不输出）
    --ascii WxH                     打印字符图（默认 64x32）
    --px N                          渲染分辨率像素（默认 256）

投影约定与 Minecraft 物品栏一致（用原版 block.json 的 gui 旋转 [30,225,0] 校准过）：
    显示旋转矩阵 M = Rx(a) * Ry(b) * Rz(c)（先绕 Z、再绕 Y、最后绕 X 施加到向量），
    屏幕上：右 = +x_view，上 = +y_view，朝向观察者 = +z_view（z 大者在前）。
"""

import json
import math
import struct
import sys
import zlib
from collections import deque

from PIL import Image


def parse_vec(text):
    return [float(v) for v in text.replace(" ", "").split(",")]


def rot_x(d):
    r = math.radians(d)
    c, s = math.cos(r), math.sin(r)
    return [[1, 0, 0], [0, c, -s], [0, s, c]]


def rot_y(d):
    r = math.radians(d)
    c, s = math.cos(r), math.sin(r)
    return [[c, 0, s], [0, 1, 0], [-s, 0, c]]


def rot_z(d):
    r = math.radians(d)
    c, s = math.cos(r), math.sin(r)
    return [[c, -s, 0], [s, c, 0], [0, 0, 1]]


def mat_mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def mat_vec(m, v):
    return tuple(sum(m[i][k] * v[k] for k in range(3)) for i in range(3))


def display_matrix(rotation, scale):
    m = mat_mul(rot_x(rotation[0]), mat_mul(rot_y(rotation[1]), rot_z(rotation[2])))
    for i in range(3):
        for j in range(3):
            m[i][j] *= scale[j]
    return m


def load_quads(path):
    data = json.load(open(path, encoding="utf-8"))
    quads = []
    for q in data["quads"]:
        pos = [(q[i * 5], q[i * 5 + 1], q[i * 5 + 2]) for i in range(4)]
        uv = [(q[i * 5 + 3], q[i * 5 + 4]) for i in range(4)]
        quads.append((pos, uv))
    return data, quads


def render(quads, tex, matrix, translation, px):
    """返回 (rgb, depth) 两个 px*px 的列表，屏幕坐标 y 向下。"""
    cx = cy = 0.5
    img = [(0, 0, 0)] * (px * px)
    depth = [float("-inf")] * (px * px)
    tw, th = tex.size
    tp = tex.load()
    # 先算所有变换后顶点的包围范围用于等比铺满画面
    view = []
    for pos, uv in quads:
        vs = []
        for p in pos:
            v = mat_vec(matrix, (p[0] / 16.0 - cx, p[1] / 16.0 - cy, p[2] / 16.0 - cy))
            vs.append(v)
        view.append((vs, uv))
    allv = [v for vs, _ in view for v in vs]
    ext = max(max(abs(v[i]) for v in allv) for i in range(2)) or 1.0
    k = (px / 2.0) / (ext * 1.02)
    pc = px / 2.0

    def raster(a, b, c, va, vb, vc, za, zb, zc, nrm):
        xs = [a[0], b[0], c[0]]
        ys = [a[1], b[1], c[1]]
        x0 = max(0, int(min(xs) * k + pc))
        x1 = min(px - 1, int(math.ceil(max(xs) * k + pc)) + 1)
        y0 = max(0, int(min(ys) * k + pc))
        y1 = min(px - 1, int(math.ceil(max(ys) * k + pc)) + 1)
        if x1 < x0 or y1 < y0:
            return
        denom = (b[1] - c[1]) * (a[0] - c[0]) + (c[0] - b[0]) * (a[1] - c[1])
        if abs(denom) < 1e-12:
            return
        for pyy in range(y0, y1 + 1):
            fy = (pyy + 0.5 - pc) / k
            for pxx in range(x0, x1 + 1):
                fx = (pxx + 0.5 - pc) / k
                w1 = ((b[1] - c[1]) * (fx - c[0]) + (c[0] - b[0]) * (fy - c[1])) / denom
                w2 = ((c[1] - a[1]) * (fx - c[0]) + (a[0] - c[0]) * (fy - c[1])) / denom
                w3 = 1 - w1 - w2
                if w1 < -0.002 or w2 < -0.002 or w3 < -0.002:
                    continue
                z = w1 * za + w2 * zb + w3 * zc
                idx = pyy * px + pxx
                if z <= depth[idx]:
                    continue
                u = w1 * va[0] + w2 * vb[0] + w3 * vc[0]
                v = w1 * va[1] + w2 * vb[1] + w3 * vc[1]
                tx = min(tw - 1, max(0, int(u * tw)))
                ty = min(th - 1, max(0, int(v * th)))
                r, g, b2, alpha = tp[tx, ty]
                if alpha < 128:
                    continue
                nz = nrm[2]
                light = 0.62 + 0.38 * max(0.0, min(1.0, nz))
                img[idx] = (min(255, int(r * light)), min(255, int(g * light)),
                            min(255, int(b2 * light)))
                depth[idx] = z

    for vs, uv in view:
        # 细分四边形为两个三角形；顶点用世界坐标（已含 scale/rotation）
        scr = [(v[0], -v[1]) for v in vs]   # 屏幕 y 向下
        zz = [v[2] for v in vs]
        # 面法线（视图空间）
        ax = vs[1][0] - vs[0][0]; ay = vs[1][1] - vs[0][1]; az = vs[1][2] - vs[0][2]
        bx = vs[2][0] - vs[0][0]; by = vs[2][1] - vs[0][1]; bz = vs[2][2] - vs[0][2]
        nx = ay * bz - az * by; ny = az * bx - ax * bz; nz = ax * by - ay * bx
        L = max(1e-9, math.sqrt(nx * nx + ny * ny + nz * nz))
        nx, ny, nz = nx / L, ny / L, nz / L
        if nz <= 0.0:
            continue
        for tri in ((0, 1, 2), (0, 2, 3)):
            i, j, m2 = tri
            raster(scr[i], scr[j], scr[m2], uv[i], uv[j], uv[m2],
                   zz[i], zz[j], zz[m2], (nx, ny, nz))
    return img, depth


def ascii_art(img, px, w, h):
    chars = " .:-=+*#%@"
    out = []
    for y in range(h):
        line = ""
        for x in range(w):
            x0 = x * px // w; x1 = max(x0 + 1, (x + 1) * px // w)
            y0 = y * px // h; y1 = max(y0 + 1, (y + 1) * px // h)
            tot = [0, 0, 0]; n = 0
            for yy in range(y0, y1):
                for xx in range(x0, x1):
                    r, g, b = img[yy * px + xx]
                    tot[0] += r; tot[1] += g; tot[2] += b; n += 1
            lum = (0.299 * tot[0] + 0.587 * tot[1] + 0.114 * tot[2]) / max(1, n)
            line += chars[min(9, int(lum * 10 / 256))]
        out.append(line)
    return out


def write_png(path, px, img):
    raw = bytearray()
    for y in range(px):
        raw.append(0)
        for x in range(px):
            r, g, b = img[y * px + x]
            raw += bytes((r, g, b, 255))

    def chunk(kind, data):
        return (struct.pack(">I", len(data)) + kind + data
                + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF))

    png = b"\x89PNG\r\n\x1a\n"
    png += chunk(b"IHDR", struct.pack(">IIBBBBB", px, px, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(bytes(raw), 9))
    png += chunk(b"IEND", b"")
    open(path, "wb").write(png)


def main():
    args = sys.argv[1:]
    if not args:
        raise SystemExit(__doc__)
    model_path = args[0]
    tex_path = args[1]
    ctx = "gui"
    rotation = scale = translation = None
    out = None
    aw, ah = 64, 32
    px = 256
    if "--context" in args:
        ctx = args[args.index("--context") + 1]
    if "--rotation" in args:
        rotation = parse_vec(args[args.index("--rotation") + 1])
    if "--scale" in args:
        scale = parse_vec(args[args.index("--scale") + 1])
    if "--translation" in args:
        translation = parse_vec(args[args.index("--translation") + 1])
    if "--out" in args:
        out = args[args.index("--out") + 1]
    if "--ascii" in args:
        aw, ah = (int(v) for v in args[args.index("--ascii") + 1].split("x"))
    if "--px" in args:
        px = int(args[args.index("--px") + 1])

    data, quads = load_quads(model_path)
    disp = data.get("display", {}).get(ctx, {})
    rotation = rotation or disp.get("rotation", [0, 0, 0])
    scale = scale or disp.get("scale", [1, 1, 1])
    translation = translation if translation is not None else disp.get("translation", [0, 0, 0])
    tex = Image.open(tex_path).convert("RGBA")
    matrix = display_matrix(rotation, scale)
    img, _ = render(quads, tex, matrix, translation, px)
    print("context=%s rotation=%s scale=%s translation=%s" % (ctx, rotation, scale, translation))
    for line in ascii_art(img, px, aw, ah):
        print("|" + line + "|")
    if out:
        write_png(out, px, img)
        print("wrote", out)


if __name__ == "__main__":
    main()
