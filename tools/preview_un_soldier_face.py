#!/usr/bin/env python3
"""正视图/侧视图合成「UN 士兵皮肤的头 + 佩戴的 UN 头盔低模」，按皮肤 texel 打印遮挡图。

头盔模型是个整体罩到颧骨以下的盔壳，皮肤上画的脸到底露出多少，光看贴图说了不算：
这里用和 preview_worn_helmet 同一套正交投影 + z-buffer，把头正面/侧面各 8×8 个
texel 逐个判定「被盔壳挡住」还是「皮肤可见」，ASCII 打出来
（@=头盔挡住，.=皮肤可见，#=头盔贴图透明处漏出来的皮肤）。
这样调 WORN_CENTER_Y 上移几像素、眼睛画在第几行，全都有数字依据。

用法：
    python3 tools/preview_un_soldier_face.py [--dy 0] [--scale 0.78]
"""

import argparse
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from PIL import Image

import preview_worn_helmet as P

ROOT = Path(__file__).resolve().parent.parent
MODEL = ROOT / "src/main/resources/assets/alpha_secure_case/models/item/un_helmet.json"
HELMET_TEX = ROOT / "src/main/resources/assets/alpha_secure_case/textures/item/un_helmet.png"

PPM = 8.0  # 每皮肤像素 8 个屏幕点；采样取格心，一个格就是贴图上 1 个 texel
CELLS = 8


def raster(quads, texture, scale, dy, axis):
    """正交投影头盔（整体再上移 dy 像素），返回 (zbuf, cbuf, cx, cy, size)。

    axis='front'：沿 z 看（脸朝外），屏幕右 = +x；
    axis='right' ：沿 x 看，屏幕右 = +z（模型里 -z 是脸面，所以屏幕右 = 后脑方向）；
    axis='left'  ：沿 -x 看，屏幕右 = -z（脸在屏幕右侧）。
    """
    size = int(CELLS * PPM * 2.6)
    cx = cy = size / 2.0
    zbuf = [[float("inf")] * size for _ in range(size)]
    cbuf = [(0, 0, 0, 0)] * (size * size)
    px = texture.load()
    tw, th = texture.size

    def project(p):
        x, y, z = p[0] * scale, (p[1] + dy) * scale, p[2] * scale
        if axis == "front":
            return (cx + x * PPM, cy - y * PPM, -z)
        if axis == "right":
            return (cx + z * PPM, cy - y * PPM, x)
        return (cx - z * PPM, cy - y * PPM, -x)

    for pts, uvs in quads:
        sp = [project(p) for p in pts]
        su = [(u * (tw - 1), v * (th - 1)) for u, v in uvs]
        for (a, b, c) in ((0, 1, 2), (0, 2, 3)):
            pa, pb, pc = sp[a], sp[b], sp[c]
            ua, ub, uc = su[a], su[b], su[c]
            edge = max(abs(pb[0] - pa[0]), abs(pc[0] - pa[0]),
                       abs(pb[1] - pa[1]), abs(pc[1] - pa[1]))
            n = max(4, int(edge * 3))
            for i in range(n + 1):
                for j in range(n - i + 1):
                    w0, w1 = i / n, j / n
                    w2 = 1 - w0 - w1
                    sx = pa[0] * w2 + pb[0] * w0 + pc[0] * w1
                    sy = pa[1] * w2 + pb[1] * w0 + pc[1] * w1
                    sz = pa[2] * w2 + pb[2] * w0 + pc[2] * w1
                    ix, iy = int(sx), int(sy)
                    if not (0 <= ix < size and 0 <= iy < size) or sz >= zbuf[iy][ix]:
                        continue
                    zbuf[iy][ix] = sz
                    tu = int(ua[0] * w2 + ub[0] * w0 + uc[0] * w1)
                    tv = int(ua[1] * w2 + ub[1] * w0 + uc[1] * w1)
                    cbuf[iy * size + ix] = px[tu, tv]
    return zbuf, cbuf, cx, cy, size


def visible_map(buffers, axis):
    """8×8 网格：True = 该 texel 中心没被头盔挡住（皮肤可见）。"""
    zbuf, cbuf, cx, cy, size = buffers
    out = []
    for gy in range(CELLS):
        row = []
        for gx in range(CELLS):
            off = (gx - CELLS / 2 + 0.5) * PPM
            vert = (gy - CELLS / 2 + 0.5) * PPM
            ix, iy = int(cx + off), int(cy + vert)
            hit = 0 <= ix < size and 0 <= iy < size and zbuf[iy][ix] < float("inf")
            opaque = hit and cbuf[iy * size + ix][3] > 127
            row.append(not opaque)
        out.append(row)
    return out


def show(title, grid, columns):
    print(f"--- {title}（{'，'.join(columns)}）")
    for gy, row in enumerate(grid):
        print(f"row{gy}: " + " ".join("." if v else "@" for v in row))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--dy", type=float, default=0.0, help="相对当前佩戴位置上移的像素数")
    ap.add_argument("--scale", type=float, default=0.78)
    args = ap.parse_args()

    quads = P.load_quads(MODEL)
    tex = Image.open(HELMET_TEX).convert("RGBA")

    print(f"== dy=+{args.dy}px scale={args.scale}（@=被头盔挡住 . =皮肤可见）==")
    front = visible_map(raster(quads, tex, args.scale, args.dy, "front"), "front")
    show("正面 head_front 皮肤 x=8..15 → 屏幕列 7..0（镜像）", front,
         ["列=屏幕左→右"])
    right = visible_map(raster(quads, tex, args.scale, args.dy, "right"), "right")
    show("右侧面 head_right 皮肤 x=0..7 → 屏幕列 7..0", right, ["屏幕右=后脑"])
    left = visible_map(raster(quads, tex, args.scale, args.dy, "left"), "left")
    show("左侧面 head_left 皮肤 x=16..23 → 屏幕列 0..7", left, ["屏幕右=脸"])


if __name__ == "__main__":
    main()
