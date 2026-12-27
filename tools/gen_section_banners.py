#!/usr/bin/env python3
"""生成创造模式物品栏页签内的分段横幅（162x18，9 列物品格等宽、一行高）。

版式照参考样图复刻：
  * 贴图四周 1 像素边框，左上深灰 #373737、右下白，和原版槽位边一个观感；
  * 内部 160x16 是一条横向街景，天空用棋盘抖动过渡（像素画味）；
  * 标题和它背后的暗色衬底由客户端按文字宽度叠在左侧，所以贴图里不画暗块。

四个分段各一条不同的街景：
  cases      白天港口货场（蓝天白云、集装箱、龙门吊、路面）
  backpacks  晴天小城主街（砖木房、遮阳棚、行道树、斑马线）
  chest_rigs 黄昏木板老街（木屋、烟囱、暖窗、木栅栏）
  misc       暮色残街（残楼剪影、街灯、星点）

脚本最后会打印每个分段左侧场景平均色 x 0.5，就是客户端暗块用的颜色。
用法：python3 tools/gen_section_banners.py
"""
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/alpha_secure_case/textures/gui"
W, H = 162, 18
BORDER_DARK = (55, 55, 55)
BORDER_LIGHT = (255, 255, 255)
# 暗块取左侧场景平均色的这个比例，再以 0xE0 透明度盖上
MASK_SHADE = 0.5
MASK_ALPHA = 0xE0

BAYER = (
    (0, 8, 2, 10),
    (12, 4, 14, 6),
    (3, 11, 1, 9),
    (15, 7, 13, 5),
)


def lerp(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def new_banner():
    img = Image.new("RGB", (W, H), BORDER_DARK)
    px = img.load()
    for x in range(W):
        px[x, H - 1] = BORDER_LIGHT
    for y in range(H):
        px[W - 1, y] = BORDER_LIGHT
    return img, px


def rect(px, x0, y0, x1, y1, color):
    """填充 [x0,x1) x [y0,y1)，只落在内容区 x 1..160 / y 1..16 内。"""
    for y in range(max(1, y0), min(17, y1)):
        for x in range(max(1, x0), min(161, x1)):
            px[x, y] = color


def dither_sky(px, y0, y1, top, bottom):
    """带 4x4 棋盘抖动的竖向渐变天幕，和样图的像素味一致。"""
    stops = (top, lerp(top, bottom, 0.34), lerp(top, bottom, 0.68), bottom)
    span = max(1, y1 - y0 - 1)
    for y in range(max(1, y0), min(17, y1)):
        k = (y - y0) / span * 3.0
        i = min(2, int(k))
        f = k - i
        c0, c1 = stops[i], stops[i + 1]
        for x in range(1, 161):
            threshold = (BAYER[y % 4][x % 4] + 0.5) / 16.0
            px[x, y] = c1 if f > threshold else c0


def cloud(px, x0, y, w, core=(255, 255, 255), shade=(212, 234, 251)):
    """底部宽、顶部收窄的实心白云，底沿压一层浅蓝。"""
    rect(px, x0 + w // 5, y, x0 + w - w // 5, y + 1, core)
    rect(px, x0 + w // 10, y + 1, x0 + w - w // 10, y + 2, core)
    rect(px, x0, y + 2, x0 + w, y + 3, core)
    rect(px, x0 + 1, y + 3, x0 + w - 2, y + 4, shade)
    rect(px, x0 + w // 6, y - 1, x0 + w - w // 6, y, core)


def roof_shape(px, x0, x1, top, roof, light):
    """一点点坡屋顶：中间两行，两边各收一格。"""
    rect(px, x0 + 2, top, x1 - 2, top + 1, roof)
    rect(px, x0, top + 1, x1, top + 2, roof)
    rect(px, x0 + 2, top, x1 - 2, top + 1, light)
    rect(px, x0, top + 2, x1, top + 3, lerp(roof, (0, 0, 0), 0.25))


def house(px, x0, x1, top, wall, roof, win, win_dark, awning=None):
    """一栋街边房：坡屋顶 + 墙面 + 顶光/侧影 + 窗。"""
    rect(px, x0, top, x1, 14, wall)
    roof_shape(px, x0, x1, top - 2, roof, lerp(roof, (255, 255, 255), 0.26))
    rect(px, x0, top, x0 + 1, 14, lerp(wall, (255, 255, 255), 0.16))
    rect(px, x1 - 1, top, x1, 14, lerp(wall, (0, 0, 0), 0.24))
    for wx in range(x0 + 3, x1 - 4, 7):
        rect(px, wx, top + 2, wx + 4, top + 5, win_dark)
        rect(px, wx + 1, top + 2, wx + 3, top + 4, win)
    if awning is not None:
        rect(px, x0 + 1, 13, x1 - 1, 14, awning)
        for sx in range(x0 + 1, x1 - 1, 4):
            rect(px, sx, 13, sx + 2, 14, (244, 238, 226))
        rect(px, x0 + 4, 14, x0 + 9, 16, (98, 68, 46))


def tree(px, x0, top, trunk=(104, 76, 48), leaf=(52, 118, 58),
         leaf_hi=(98, 166, 76), leaf_lo=(40, 92, 48)):
    rect(px, x0 + 1, 9, x0 + 3, 16, trunk)
    rect(px, x0, 9, x0 + 1, 16, lerp(trunk, (255, 255, 255), 0.18))
    rect(px, x0 - 4, top + 2, x0 + 8, top + 7, leaf)
    rect(px, x0 - 2, top, x0 + 6, top + 2, leaf)
    rect(px, x0 - 3, top + 4, x0 + 3, top + 6, leaf_hi)
    rect(px, x0 + 1, top + 1, x0 + 5, top + 3, leaf_hi)
    rect(px, x0 - 4, top + 6, x0 + 8, top + 8, leaf_lo)


def road(px, y, curb, asphalt, dash=None):
    rect(px, 1, y, 161, 17, asphalt)
    rect(px, 1, y, 161, y + 1, curb)
    rect(px, 1, y + 1, 161, y + 2, lerp(curb, asphalt, 0.5))
    if dash is not None:
        for x in range(3, 158, 14):
            rect(px, x, y + 2, x + 7, y + 3, dash)


def banner_cases():
    """白天港口货场：蓝天白云、仓库、集装箱、龙门吊、路面。"""
    img, px = new_banner()
    dither_sky(px, 1, 11, (96, 176, 238), (198, 232, 253))
    cloud(px, 12, 2, 26)
    cloud(px, 66, 4, 30)
    cloud(px, 118, 2, 24)
    cloud(px, 148, 5, 14)
    # 远景仓库群，高矮错开
    for x0, x1, top in ((1, 30, 8), (32, 56, 7), (58, 92, 9), (94, 124, 7),
                        (126, 160, 8)):
        rect(px, x0, top, x1, 14, (92, 114, 142))
        rect(px, x0, top, x1, top + 1, (146, 172, 202))
        rect(px, x1 - 1, top, x1, 14, (70, 90, 116))
    # 龙门吊
    rect(px, 146, 2, 148, 14, (210, 190, 82))
    rect(px, 146, 2, 160, 3, (210, 190, 82))
    rect(px, 158, 2, 160, 14, (210, 190, 82))
    rect(px, 146, 2, 160, 3, (238, 222, 130))
    rect(px, 152, 3, 154, 7, (60, 60, 60))
    # 集装箱排（一层）
    boxes = ((6, 24, (200, 74, 62)), (28, 46, (70, 142, 198)),
             (50, 70, (216, 174, 66)), (74, 92, (74, 154, 112)),
             (96, 116, (198, 88, 60)), (120, 140, (76, 148, 200)))
    for x0, x1, color in boxes:
        rect(px, x0, 9, x1, 14, color)
        rect(px, x0, 9, x1, 10, lerp(color, (255, 255, 255), 0.38))
        rect(px, x0, 13, x1, 14, lerp(color, (0, 0, 0), 0.34))
        for x in range(x0 + 2, x1 - 1, 3):
            rect(px, x, 10, x + 1, 13, lerp(color, (0, 0, 0), 0.15))
    road(px, 14, (152, 166, 182), (92, 106, 124), dash=(228, 216, 170))
    return img


def banner_backpacks():
    """晴天小城主街：砖木房、条纹遮阳棚、行道树、马路。"""
    img, px = new_banner()
    dither_sky(px, 1, 12, (108, 188, 246), (208, 238, 255))
    cloud(px, 18, 2, 24)
    cloud(px, 86, 3, 28)
    cloud(px, 132, 2, 20)
    # 街边房，一栋一色、高矮错开
    house(px, 1, 26, 6, (230, 214, 174), (150, 82, 60), (156, 202, 228),
          (86, 132, 170), awning=(198, 78, 60))
    house(px, 28, 52, 5, (190, 126, 92), (112, 68, 54), (156, 202, 228),
          (86, 132, 170), awning=(74, 128, 168))
    house(px, 54, 80, 7, (212, 200, 168), (106, 112, 132), (156, 202, 228),
          (86, 132, 170))
    house(px, 82, 106, 5, (228, 206, 160), (140, 92, 62), (156, 202, 228),
          (86, 132, 170), awning=(212, 176, 70))
    house(px, 108, 134, 6, (192, 130, 96), (114, 70, 56), (156, 202, 228),
          (86, 132, 170), awning=(122, 154, 96))
    house(px, 136, 160, 7, (216, 204, 172), (110, 116, 136), (156, 202, 228),
          (86, 132, 170))
    tree(px, 25, 2)
    tree(px, 79, 1)
    tree(px, 133, 2)
    road(px, 14, (206, 202, 190), (150, 146, 134), dash=(238, 234, 222))
    # 斑马线
    for x in range(44, 120, 12):
        rect(px, x, 15, x + 6, 16, (238, 236, 228))
    return img


def banner_chest_rigs():
    """黄昏木板老街：木屋、烟囱、暖窗、木栅栏。"""
    img, px = new_banner()
    dither_sky(px, 1, 12, (226, 128, 72), (255, 222, 164))
    # 落日
    rect(px, 126, 4, 134, 7, (255, 236, 170))
    rect(px, 127, 3, 133, 8, (255, 236, 170))
    rect(px, 128, 2, 132, 9, (255, 224, 140))
    cloud(px, 14, 2, 24, (255, 240, 204), (248, 190, 136))
    cloud(px, 78, 4, 26, (255, 240, 204), (248, 190, 136))
    cloud(px, 142, 2, 16, (255, 240, 204), (248, 190, 136))
    houses = (
        (1, 30, 7, (156, 98, 58), (88, 54, 34)),
        (32, 58, 6, (130, 80, 46), (78, 46, 30)),
        (60, 88, 8, (158, 102, 60), (90, 56, 36)),
        (90, 118, 6, (132, 82, 48), (78, 46, 30)),
        (120, 136, 8, (156, 98, 58), (88, 54, 36)),
        (138, 160, 7, (130, 80, 46), (76, 44, 28)),
    )
    for x0, x1, top, wall, roof in houses:
        rect(px, x0, top, x1, 14, wall)
        roof_shape(px, x0, x1, top - 2, roof, lerp(roof, (255, 214, 150), 0.24))
        rect(px, x0, top, x0 + 1, 14, lerp(wall, (255, 226, 170), 0.18))
        rect(px, x1 - 1, top, x1, 14, lerp(wall, (0, 0, 0), 0.26))
        for wx in range(x0 + 3, x1 - 4, 7):
            rect(px, wx, top + 2, wx + 4, top + 5, (255, 210, 116))
            rect(px, wx + 1, top + 2, wx + 3, top + 4, (255, 242, 190))
        # 屋顶烟囱
        rect(px, x0 + 4, top - 4, x0 + 8, top - 1, (74, 44, 28))
        rect(px, x0 + 4, top - 4, x0 + 8, top - 3, (124, 80, 46))
    # 木栅栏
    for x0 in range(2, 160, 6):
        rect(px, x0, 12, x0 + 2, 15, (116, 72, 42))
    rect(px, 1, 12, 161, 13, (146, 96, 54))
    rect(px, 1, 14, 161, 15, (146, 96, 54))
    # 暖灯笼
    for x0 in (28, 94, 134):
        rect(px, x0, 8, x0 + 2, 10, (255, 232, 156))
        rect(px, x0, 8, x0 + 2, 9, (255, 250, 214))
    road(px, 15, (142, 100, 58), (98, 66, 44), dash=(174, 128, 78))
    return img


def banner_misc():
    """暮色残街：残楼剪影、街灯、星点。"""
    img, px = new_banner()
    dither_sky(px, 1, 14, (50, 54, 120), (130, 124, 192))
    for x, y in ((16, 3), (42, 2), (70, 4), (96, 3), (126, 2), (150, 4),
                 (26, 6), (82, 6), (116, 6), (140, 6)):
        rect(px, x, y, x + 1, y + 1, (232, 236, 255))
    # 月牙
    rect(px, 106, 2, 110, 6, (240, 240, 255))
    rect(px, 108, 3, 111, 5, (86, 86, 146))
    # 残楼剪影，顶沿带锯齿缺口
    towers = ((1, 34, 7), (38, 70, 5), (76, 108, 8), (114, 142, 6), (146, 160, 9))
    for x0, x1, top in towers:
        rect(px, x0, top, x1, 14, (46, 48, 92))
        rect(px, x0, top, x1, top + 1, (96, 98, 152))
        rect(px, x1 - 1, top, x1, 14, (34, 36, 74))
        for dx in range(x0, x1):
            k = (dx - x0) // 3 % 3
            if k == 0:
                rect(px, dx, top, dx + 1, top + 1, (52, 56, 122))
            elif k == 2:
                rect(px, dx, top, dx + 1, top + 2, (52, 56, 122))
        for wx in range(x0 + 4, x1 - 3, 8):
            rect(px, wx, top + 3, wx + 3, top + 5, (210, 174, 98))
    # 街灯
    for x0 in (34, 104, 152):
        rect(px, x0, 9, x0 + 1, 14, (78, 80, 124))
        rect(px, x0 - 2, 8, x0 + 3, 10, (255, 210, 124))
        rect(px, x0 - 1, 8, x0 + 2, 9, (255, 244, 198))
    road(px, 14, (88, 88, 140), (40, 42, 78))
    rect(px, 1, 15, 161, 16, (58, 60, 104))
    for x0 in (14, 50, 86, 124):
        rect(px, x0, 15, x0 + 14, 16, (76, 78, 126))
    return img


MAKERS = {
    "cases": banner_cases,
    "backpacks": banner_backpacks,
    "chest_rigs": banner_chest_rigs,
    "misc": banner_misc,
}


def mask_color(img):
    """标题暗块的颜色：左侧（标题会盖住的那一段）场景的平均色压暗一半。"""
    px = img.load()
    rs = gs = bs = n = 0
    for y in range(1, 17):
        for x in range(1, 97):
            r, g, b = px[x, y]
            rs += r
            gs += g
            bs += b
            n += 1
    avg = (rs / n, gs / n, bs / n)
    return tuple(int(round(c * MASK_SHADE)) for c in avg)


def blocks_preview(imgs):
    """4 倍放大的四张横幅拼图。"""
    preview = Image.new("RGB", (W, H * len(imgs)), (0, 0, 0))
    for i, img in enumerate(imgs):
        preview.paste(img, (0, i * H))
    preview.resize((W * 4, H * 4 * len(imgs)), Image.NEAREST).save(
        ROOT / "previews/section_banners_4x.png")


def mock_preview(imgs, masks):
    """模拟界面里的样子：面板灰底 + 横幅 + 暗块 + 白色标题占位。"""
    scale = 4
    panel = (198, 198, 198)
    mock = Image.new("RGB", (W, H * len(imgs)), panel)
    mp = mock.load()
    for i, (img, mask) in enumerate(zip(imgs, masks)):
        y0 = i * H
        for y in range(H):
            for x in range(W):
                src = img.getpixel((x, y))
                # 暗块：高 14，从内容左缘 x+1 起，宽 = 文字宽 27 + 6
                if 2 <= y < 16 and 1 <= x < 1 + 27 + 6:
                    src = tuple(int(round(mask[c] * (MASK_ALPHA / 255)
                                          + src[c] * (1 - MASK_ALPHA / 255)))
                                for c in range(3))
                # 标题占位：3 个 8x8 白色字块，起点 x+4,y+5
                tx, ty = 4, 5
                if ty <= y < ty + 8:
                    for k in range(3):
                        fx = tx + k * 9
                        if fx <= x < fx + 8 and (y in (ty, ty + 7)
                                                 or fx + 3 <= x < fx + 5):
                            src = (255, 255, 255)
                mp[x, y0 + y] = src
    mock.resize((W * scale, H * len(imgs) * scale), Image.NEAREST).save(
        ROOT / "previews/section_banners_mock.png")


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    imgs = []
    masks = []
    for key, maker in MAKERS.items():
        img = maker()
        path = OUT / f"section_{key}.png"
        img.save(path)
        mask = mask_color(img)
        imgs.append(img)
        masks.append(mask)
        argb = (MASK_ALPHA << 24) | (mask[0] << 16) | (mask[1] << 8) | mask[2]
        print(f"written {path.relative_to(ROOT)} {W}x{H}  mask=0x{argb:08X} rgb={mask}")
    blocks_preview(imgs)
    mock_preview(imgs, masks)


if __name__ == "__main__":
    main()
