#!/usr/bin/env python3
"""把 SS LV-119 的黑色贴图换成「国家应急」配色，生成变种的贴图与模型。

做法：
1. 原贴图（ss_lv119.png，512×512 的 UV 图集）按亮度重映射成救援橙红织物——
   亮暗关系保留，所以原来的褶皱、磨损、缝线细节都还在；
2. 胸口那块 BLACK DIVISION 章改画成国家应急章（红底、白字、白边）；
3. 借着模型四边形的 UV→三维坐标对应关系，在腰围高度绕一圈银灰反光条，
   只有 UV 与高度对得上的像素才画，避免串到别的部件上；
4. 同时写出变种模型 JSON（几何与原件完全一致，只换贴图引用）。

用法：python3 tools/recolor_lv119.py [模型.json] [贴图.png] [输出模型.json] [输出贴图.png]
"""

import json
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

# 亮度 → 颜色的映射表：救援橙红织物，暗部偏深红、亮部发白橙
RAMP = [
    (0, (52, 16, 10)),
    (20, (104, 30, 16)),
    (40, (176, 56, 26)),
    (55, (210, 78, 36)),
    (70, (230, 102, 52)),
    (90, (241, 136, 84)),
    (115, (247, 170, 126)),
    (140, (250, 205, 180)),
    (180, (250, 250, 250)),
]

# 胸口贴章矩形（原图 512 坐标系）
PATCH = (185, 280, 242, 313)
PATCH_FIELD = (198, 40, 32)
PATCH_EDGE = (136, 22, 18)
PATCH_INK = (245, 245, 245)

# 反光条：模型归一化 y（0 底部 .. 16 顶部）高度与半 ширины
BAND_Y = 4.3
BAND_HALF = 0.55
BAND_COLOR = (222, 228, 232)


def ramp_color(lum):
    if lum <= RAMP[0][0]:
        return RAMP[0][1]
    for (l0, c0), (l1, c1) in zip(RAMP, RAMP[1:]):
        if lum <= l1:
            t = (lum - l0) / (l1 - l0)
            return tuple(round(a + (b - a) * t) for a, b in zip(c0, c1))
    return RAMP[-1][1]


def recolor(image):
    image = image.convert("RGBA")
    px = image.load()
    w, h = image.size
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a <= 10:
                continue
            lum = (r + g + b) / 3
            px[x, y] = (*ramp_color(lum), a)
    return image


def paint_patch(image):
    """国家应急章：红底白字，外圈深红描边。"""
    x0, y0, x1, y1 = PATCH
    draw = ImageDraw.Draw(image)
    draw.rectangle([x0, y0, x1, y1], fill=PATCH_FIELD, outline=PATCH_EDGE)
    draw.rectangle([x0 + 1, y0 + 1, x1 - 1, y1 - 1], outline=PATCH_EDGE)
    font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 8)
    max_w = (x1 - x0) - 5
    for text, cy in (("NATIONAL", y0 + 4), ("EMERGENCY", y0 + 16)):
        box = draw.textbbox((0, 0), text, font=font)
        tw, th = box[2] - box[0], box[3] - box[1]
        stamp = Image.new("RGBA", (tw, th), (0, 0, 0, 0))
        ImageDraw.Draw(stamp).text((-box[0], -box[1]), text, font=font, fill=PATCH_INK)
        if tw > max_w:  # 太长就横向压一点，保证落在章面里
            stamp = stamp.resize((max_w, th), Image.LANCZOS)
        image.alpha_composite(stamp, (round(x0 + (x1 - x0 - stamp.width) / 2), cy))
    return image


def quad_y_map(model_path, size):
    """UV 像素 → 该处对应的模型归一化 y 列表（多个部件共用同一块 UV 时会有多个值）。"""
    model = json.loads(Path(model_path).read_text(encoding="utf-8"))
    w, h = size
    table = {}

    def sample(p0, p1, p2, p3, u0, v0, u1, v1, u2, v2, u3, v3, y0, y1, y2, y3):
        # 沿四边形两条对角线插值，覆盖全部内部像素
        steps = 64
        for i in range(steps + 1):
            t = i / steps
            # 两条边：p0->p1 与 p3->p2 之间插值
            for j in range(steps + 1):
                s = j / steps
                u = (1 - t) * ((1 - s) * u0 + s * u1) + t * ((1 - s) * u3 + s * u2)
                v = (1 - t) * ((1 - s) * v0 + s * v1) + t * ((1 - s) * v3 + s * v2)
                y = (1 - t) * ((1 - s) * y0 + s * y1) + t * ((1 - s) * y3 + s * y2)
                ix, iy = int(u * w), int(v * h)
                if 0 <= ix < w and 0 <= iy < h:
                    table.setdefault((ix, iy), []).append(y)

    for quad in model["quads"]:
        pts = [quad[i * 5:i * 5 + 5] for i in range(4)]
        (x0, y0, z0, u0, v0), (x1, y1, z1, u1, v1), (x2, y2, z2, u2, v2), (x3, y3, z3, u3, v3) = pts
        sample(None, None, None, None, u0, v0, u1, v1, u2, v2, u3, v3, y0, y1, y2, y3)
    return table


def paint_band(image, model_path):
    """在腰围高度绕一圈银灰反光条（UV 与三维高度对不上的像素不画）。"""
    w, h = image.size
    table = quad_y_map(model_path, (w, h))
    px = image.load()
    painted = 0
    for (ix, iy), ys in table.items():
        if len(ys) > 12:
            lo, hi = min(ys), max(ys)
            if hi - lo > BAND_HALF * 2.2:
                continue  # 同一像素对应前后差很远的部件，跳过免得串色
        else:
            lo, hi = min(ys), max(ys)
        if abs((lo + hi) / 2 - BAND_Y) <= BAND_HALF:
            r, g, b, a = px[ix, iy]
            if a <= 10:
                continue
            shade = 0.80 + 0.20 * min(1.0, (r + g + b) / 3 / 200)
            px[ix, iy] = (*(round(c * shade) for c in BAND_COLOR), a)
            painted += 1
    return painted


def main(model_in="src/main/resources/assets/alpha_secure_case/models/item/ss_lv119.json",
         tex_in="src/main/resources/assets/alpha_secure_case/textures/item/ss_lv119.png",
         model_out="src/main/resources/assets/alpha_secure_case/models/item/ss_lv119_emergency.json",
         tex_out="src/main/resources/assets/alpha_secure_case/textures/item/ss_lv119_emergency.png",
         band=True):
    image = Image.open(tex_in)
    image = recolor(image)
    image = paint_patch(image)
    if band:
        n = paint_band(image, model_in)
        print(f"反光条像素 {n}")
    image.save(tex_out, optimize=True)
    model = json.loads(Path(model_in).read_text(encoding="utf-8"))
    model["textures"]["0"] = f"alpha_secure_case:item/{Path(tex_out).stem}"
    model["textures"]["particle"] = "#0"
    Path(model_out).write_text(json.dumps(model, separators=(",", ":")) + "\n", encoding="utf-8")
    print(f"写出 {tex_out}（{image.size}）与 {model_out}")


if __name__ == "__main__":
    args = list(sys.argv[1:])
    if args and args[-1] in ("--no-band", "band=0"):
        args.pop()
        band = False
    else:
        band = True
    main(*map(Path, args) if args else [], band=band)
