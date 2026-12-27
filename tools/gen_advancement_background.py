#!/usr/bin/env python3
"""生成成就页签背景：一块能无缝平铺的暗色锈铁噪点贴图。

平铺是算出来的，不是碰运气：值噪声用取模网格（格点坐标 wrap），所以左右/上下边缘天然连续；
再叠一层同样取模的细颗粒。脚本会打印接缝差值和普通相邻列差值做对比，
接缝差值不显著大于普通差值就说明真的无缝。

用法:
    python3 tools/gen_advancement_background.py <out.png> [size]
"""

import hashlib
import sys

from PIL import Image


def hash2(x, y):
    return int.from_bytes(hashlib.sha256(b"%d,%d" % (x, y)).digest()[:4], "big") / 0xFFFFFFFF


def smooth(t):
    return t * t * (3.0 - 2.0 * t)


def value_noise(x, y, period, freq, seed):
    """周期取模的二维值噪声，保证 (x, y) 与 (x+period, y) 同值。"""
    fx, fy = x * freq, y * freq
    x0, y0 = int(fx) % period, int(fy) % period
    x1, y1 = (int(fx) + 1) % period, (int(fy) + 1) % period
    tx, ty = smooth(fx - int(fx)), smooth(fy - int(fy))
    a = hash2(x0 + seed, y0)
    b = hash2(x1 + seed, y0)
    c = hash2(x0 + seed, y1)
    d = hash2(x1 + seed, y1)
    return (a + (b - a) * tx) * (1 - ty) + (c + (d - c) * tx) * ty


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else "background.png"
    size = int(sys.argv[2]) if len(sys.argv) > 2 else 64
    img = Image.new("RGBA", (size, size))
    px = img.load()
    grid = size // 8                     # 低频噪声的取模周期
    field = []
    for y in range(size):
        row = []
        for x in range(size):
            n = 0.55 * value_noise(x, y, grid, grid / 16.0, 11)
            n += 0.30 * value_noise(x, y, grid, grid / 8.0, 37)
            n += 0.15 * value_noise(x, y, grid, grid / 4.0, 71)
            row.append(n)
        field.append(row)

    for y in range(size):
        for x in range(size):
            n = field[y][x]
            grit = (hash2(x + 977, y + 13) - 0.5) * 0.16          # 细颗粒
            v = 0.30 + 0.52 * n + grit                            # 0.3..0.9
            # 暗锈铁：底色偏冷铁灰，高光往锈棕走
            r = int(28 + 150 * v * v * 1.05)
            g = int(24 + 118 * v * v * 1.05)
            b = int(21 + 92 * v * v * 1.05)
            px[x, y] = (min(255, r), min(255, g), min(255, b), 255)

    img.save(out, optimize=True)

    # 平铺自检：左边缘列与右边缘列相邻时的差值，应该和内部相邻列差值同量级
    def colmean(a, b):
        s = 0.0
        for y in range(size):
            pa, pb = px[a, y][:3], px[b, y][:3]
            s += sum(abs(pa[i] - pb[i]) for i in range(3)) / 3.0
        return s / size

    inner = sum(colmean(x, x + 1) for x in range(size - 1)) / (size - 1)
    seam = colmean(size - 1, 0)
    print("wrote %s %s" % (out, img.size))
    print("内部相邻列平均色差 %.2f，左右接缝列平均色差 %.2f（比值 %.2f，接近 1 即无缝）"
          % (inner, seam, seam / inner))
    lum = [0.299 * px[x, y][0] + 0.587 * px[x, y][1] + 0.114 * px[x, y][2]
           for y in range(size) for x in range(size)]
    lum.sort()
    print("亮度 p5=%d p50=%d p95=%d（页签背景应该整体压暗）" % (lum[len(lum)//20], lum[len(lum)//2], lum[len(lum)*19//20]))


if __name__ == "__main__":
    main()
