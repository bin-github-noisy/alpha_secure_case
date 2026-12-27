#!/usr/bin/env python3
"""按佩戴变换渲染「UN 头盔戴在 8×8×8 头上」的正视图和侧视图，用于自查头盔大小。

头盔的佩戴尺寸是纯几何问题：模型按最长边 16 归一化，佩戴时再乘 WORN_SCALE，
挂在头部骨骼中心。这里把这套变换复刻一遍，配上原版头部的 8×8×8 方块，
输出 PNG 让你一眼看出盔壳有没有罩住头、溢出多少。

用法：
    python3 tools/preview_worn_helmet.py <item_model.json> <texture.png> \
        --scales 0.635,0.78 [--out preview.png]
"""

import argparse
import json
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

HEAD = 8.0  # 原版头部方块边长（像素）


def load_quads(model_path):
    data = json.loads(Path(model_path).read_text(encoding="utf-8"))
    quads = []
    for face in data["quads"]:
        pts, uvs = [], []
        for i in range(0, 20, 5):
            # 居中到 0，y 向上、-z 为正面，和佩戴时绕 Z 转 180 度后的视觉方向一致
            pts.append((face[i] - 8.0, face[i + 1] - 8.0, face[i + 2] - 8.0))
            uvs.append((face[i + 3], face[i + 4]))
        quads.append((pts, uvs))
    return quads


def bary(p, a, b, c):
    """点 p 在三角形 a,b,c 里的重心坐标，返回 (u, v) 或 None（在外）。"""
    v0, v1, v2 = (c[0] - a[0], c[1] - a[1], c[2] - a[2]), (b[0] - a[0], b[1] - a[1], b[2] - a[2]), (p[0] - a[0], p[1] - a[1], p[2] - a[2])
    d00, d01, d02 = dot(v0, v0), dot(v0, v1), dot(v0, v2)
    d11, d12, d22 = dot(v1, v1), dot(v1, v2), dot(v2, v2)
    den = d00 * d11 - d01 * d01
    if abs(den) < 1e-12:
        return None
    u = (d11 * d02 - d01 * d12) / den
    v = (d00 * d12 - d01 * d02) / den
    return (u, v) if (u >= -1e-6 and v >= -1e-6 and u + v <= 1 + 1e-6) else None


def dot(a, b):
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def render(quads, texture, scale, axis, size=170, ppm=6.0):
    """axis: 'front' 沿 z 看（脸朝外）、'side' 沿 x 看。返回 RGBA 图。"""
    img = Image.new("RGBA", (size, size), (24, 26, 30, 255))
    zbuf = [[float("inf")] * size for _ in range(size)]
    px, uvmap = texture.load(), texture.size
    tw, th = uvmap
    cx = cy = size / 2.0

    def project(p):
        x, y, z = (p[0] * scale, p[1] * scale, p[2] * scale)
        if axis == "front":
            return (cx + x * ppm, cy - y * ppm, -z)  # 屏幕右 = +x，上 = +y，近 = -z
        return (cx + z * ppm, cy - y * ppm, x)  # 侧视：屏幕右 = 深度 z

    # 头部方块（先画，头盔盖在上面）
    draw = ImageDraw.Draw(img)
    hs = HEAD * ppm / 2.0  # 头部永远是 8 像素见方，与头盔缩放无关
    draw.rectangle([cx - hs, cy - hs, cx + hs, cy + hs], fill=(96, 74, 56, 255), outline=(210, 210, 210, 255))
    if axis == "front":  # 在脸上标出眼睛一行，方便看头盔是否压到眼睛
        es = ppm * 2.2
        draw.rectangle([cx - es, cy - ppm * 0.2, cx - es + ppm, cy - ppm * 0.2 + ppm], fill=(30, 30, 40, 255))
        draw.rectangle([cx + es - ppm, cy - ppm * 0.2, cx + es, cy - ppm * 0.2 + ppm], fill=(30, 30, 40, 255))

    for pts, uvs in quads:
        sp = [project(p) for p in pts]
        su = [((u * (tw - 1)), (v * (th - 1))) for u, v in uvs]
        xs = [s[0] for s in sp]
        ys = [s[1] for s in sp]
        w = max(xs) - min(xs)
        hgt = max(ys) - min(ys)
        # 四边形拆两个三角形，按屏幕分辨率网格采样后写 z-buffer
        for (a, b, c) in ((0, 1, 2), (0, 2, 3)):
            pa, pb, pc = sp[a], sp[b], sp[c]
            ua, ub, uc = su[a], su[b], su[c]
            edge = max(abs(pb[0] - pa[0]), abs(pc[0] - pa[0]), abs(pb[1] - pa[1]), abs(pc[1] - pa[1]))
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
                    tu = ua[0] * w2 + ub[0] * w0 + uc[0] * w1
                    tv = ua[1] * w2 + ub[1] * w0 + uc[1] * w1
                    img.putpixel((ix, iy), px[int(tu), int(tv)])
    return img, hs


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("model")
    ap.add_argument("texture")
    ap.add_argument("--scales", default="0.635,0.78")
    ap.add_argument("--out", default="previews/un_helmet_worn.png")
    args = ap.parse_args()

    quads = load_quads(args.model)
    texture = Image.open(args.texture).convert("RGBA")
    scales = [float(s) for s in args.scales.split(",")]
    panels = []
    for s in scales:
        front, _ = render(quads, texture, s, "front")
        side, _ = render(quads, texture, s, "side")
        panels += [(f"scale={s:.3f} 正视", front), (f"scale={s:.3f} 侧视", side)]
    pad, w, h = 14, panels[0][1].width, panels[0][1].height
    sheet = Image.new("RGBA", (w * len(panels) + pad * (len(panels) + 1), h + pad * 4), (12, 13, 15, 255))
    draw = ImageDraw.Draw(sheet)
    try:
        font = ImageFont.load_default(size=16)
    except TypeError:
        font = ImageFont.load_default()
    for i, (label, im) in enumerate(panels):
        x = pad + i * (w + pad)
        sheet.paste(im, (x, pad * 3))
        draw.text((x, pad), label, fill=(225, 225, 225, 255), font=font)
    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(out)
    print(f"已输出 {out}（{sheet.size[0]}x{sheet.size[1]}）；白框是 8x8x8 的原版头部方块")
    for s in scales:
        pts = [(p[0] * s, p[1] * s, p[2] * s) for q in quads for p in q[0]]
        print(f"scale={s:.3f}: 含下巴带 {max(p[0] for p in pts) - min(p[0] for p in pts):.2f}"
              f"×{max(p[1] for p in pts) - min(p[1] for p in pts):.2f}"
              f"×{max(p[2] for p in pts) - min(p[2] for p in pts):.2f} 像素")


if __name__ == "__main__":
    main()
