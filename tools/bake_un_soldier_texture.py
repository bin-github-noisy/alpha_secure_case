#!/usr/bin/env python3
"""【已停用】程序化重画 UN 士兵皮肤的头部区域——皮肤现由用户手绘，别再跑这个脚本。

生效贴图来自用户上传的那张，原样备份在 tools/reference/un_soldier_upload.png，
直接覆盖 src/main/resources/assets/alpha_secure_case/textures/entity/un_soldier.png。
透明掩码和原来的 64x64 玩家布局逐格一致，所以不需要改模型或渲染层；
五官位置也按头盔面窗核对过（tools/preview_un_soldier_face.py，佩戴位对应 --dy 2）：
皮肤行 3–4 的眼睛正好落在面窗里。

本脚本只作历史留档。要重新程序化画一遍必须显式加 --force，
默认直接退出，免得把用户的美术覆盖掉。

---- 以下为原说明 ----

重画 UN 士兵皮肤（64×64 玩家同款布局）的头部区域：把脸画出来。

背景：士兵头上永远戴着 UN 头盔低模，头盔盔壳压到眉骨、下巴带箍在下巴，
正视图里皮肤真正露出的只有头盔面窗那一条（详见 tools/preview_un_soldier_face.py）：

    正面 r3.1–r4.0（眼睛区）  r5.1（鼻下）  r6.0–r6.1（嘴）  r7 两侧（下颌）

所以五官按这个窗口来摆：
  * 眼睛画在皮肤行 3–4（y=11–12）：深色 2×2 眼斑，正好落在面窗里；
  * 鼻子阴影画在行 5（y=13），嘴画在行 6（y=14），下颌胡茬画在行 7；
  * 行 0–2 是盔壳压住的额头，画头发，保证头盔掉落/没戴时整个头也不光秃；
  * 侧面行 4–6 画耳朵（被盔体耳罩压住一部分，摘盔后可见），行 7 画颈侧阴影。

身体（UN 蓝制服）保持原贴图不动，本脚本只重写 head 6 个面和 hat 层 4 个面
（hat 层清空——三维头盔已经戴在头上，不再在皮肤层画第二个盔）。
颜色噪声用 md5 按坐标生成，脚本可重复运行、结果逐位一致。

用法：python3 tools/bake_un_soldier_texture.py [png路径]
"""

import hashlib
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
DEFAULT = ROOT / "src/main/resources/assets/alpha_secure_case/textures/entity/un_soldier.png"

# ---- 调色板：中等棕色皮肤（和蓝色盔体拉开对比）----
SKIN = (176, 132, 94)
SKIN_HI = (188, 146, 106)
SKIN_LO = (152, 110, 78)
SKIN_EDGE = (134, 96, 68)
HAIR = (56, 40, 30)
HAIR_HI = (74, 54, 40)
EYE = (44, 32, 28)
EYE_CORE = (22, 16, 14)
MOUTH = (122, 70, 60)
NOSE = (142, 100, 70)
EAR = (164, 118, 84)
EAR_SH = (120, 82, 58)


def noise(x, y, scale=10):
    """坐标哈希出的 ±scale 抖动，逐位可复现。"""
    h = hashlib.md5(f"un-soldier:{x}:{y}".encode()).digest()
    return (h[0] % (2 * scale + 1)) - scale


def mix(c, d=0):
    return (max(0, min(255, c[0] + d)), max(0, min(255, c[1] + d)), max(0, min(255, c[2] + d)))


class Painter:
    def __init__(self, img):
        self.img = img
        self.px = img.load()

    def set(self, x, y, c, d=8):
        v = noise(x, y, d)
        self.px[x, y] = mix(c, v) + (255,)

    def rect(self, x0, y0, x1, y1, c, d=8):
        for y in range(y0, y1):
            for x in range(x0, x1):
                self.set(x, y, c, d)

    def clear(self, x0, y0, x1, y1):
        for y in range(y0, y1):
            for x in range(x0, x1):
                self.px[x, y] = (0, 0, 0, 0)


def paint_front(p):
    """head_front：皮肤 x=8..15, y=8..15，列 0..7 = 皮肤左→右。"""
    X, Y = 8, 8

    def at(col, row, c, d=8):
        p.set(X + col, Y + row, c, d)

    # 底色：整张脸皮肤，额头亮、两侧收暗
    for row in range(8):
        for col in range(8):
            if row <= 1:
                c = HAIR  # 行 0–1 头发（盔壳压住，摘盔后不秃顶）
            elif row == 2:
                c = HAIR_HI if col in (1, 6) else HAIR  # 刘海碎发
            elif col == 0 or col == 7:
                c = SKIN_EDGE
            elif row == 3 and col in (0, 1, 6, 7):
                c = SKIN_LO  # 鬓角下行
            else:
                c = SKIN_HI if row == 3 else SKIN
            p.set(X + col, Y + row, mix(c, 0), 8)

    # 眼睛：行 3–4、列 1–2 与 5–6 的深色眼斑（面窗正好盖在这两行）
    for col in (1, 2, 5, 6):
        at(col, 3, EYE, 4)
        at(col, 4, EYE_CORE if col in (2, 5) else EYE, 4)

    # 鼻影：行 5 中央两格，鼻底再压深一线
    at(3, 5, NOSE, 4)
    at(4, 5, NOSE, 4)
    at(3, 6, mix(NOSE, -18), 3)
    at(4, 6, mix(NOSE, -18), 3)

    # 嘴：行 6 列 2–5，中间深两端浅（下巴带压住嘴角上缘，露出主线条）
    at(2, 6, mix(MOUTH, 16), 3)
    at(3, 6, MOUTH, 3)
    at(4, 6, MOUTH, 3)
    at(5, 6, mix(MOUTH, 16), 3)

    # 下颌胡茬：行 7 两角（中段被下巴带挡住，摘盔后才看得到）
    for col in (1, 2, 3, 4, 5, 6):
        at(col, 7, SKIN_LO if col in (0, 7) else mix(SKIN_LO, -14), 6)
    at(0, 7, SKIN_EDGE, 6)
    at(7, 7, SKIN_EDGE, 6)


def paint_side(p, x0, front_at_high_col):
    """侧面贴片：行 0–3 头发（前缘露太阳穴）、行 4–6 耳朵、行 7 颈侧收暗。

    玩家皮肤绕头一圈是连续卷开的：head_right(x0=0) 列序 = 后→前，
    head_left(x0=16) 列序 = 前→后，所以两边要用 front_at_high_col 镜像，
    否则鬓角会跑到一边朝前一边朝后。b = 「越接近脸越大」的坐标。
    """
    Y = 8

    def col_of(b):
        return b if front_at_high_col else 7 - b

    for row in range(8):
        for b in range(8):
            col = col_of(b)
            if row <= 2:
                c = HAIR if not (row == 2 and b in (2, 5)) else HAIR_HI
            elif row == 3:
                c = SKIN if b >= 6 else HAIR  # 前缘露太阳穴，其余是鬓发
            elif b in (3, 4) and row == 4:
                c = EAR  # 耳廓上缘
            elif b in (3, 4) and row == 5:
                c = EAR_SH  # 耳廓内阴影
            elif b in (3, 4) and row == 6:
                c = EAR  # 耳垂
            elif b <= 1 and row in (4, 5):
                c = HAIR if b == 0 else mix(HAIR, 10)  # 耳后发脚
            elif row == 7:
                c = SKIN_EDGE if b >= 5 else SKIN_LO  # 下颌到颈的收暗
            else:
                c = SKIN
            p.set(x0 + col, Y + row, c, 8)


def paint_top_back(p):
    """head_top(y=0..7) 全头发；head_back(x=24..31) 上 5 行头发、下面颈后皮肤。"""
    p.rect(8, 0, 16, 8, HAIR, 10)
    for x in range(8):
        p.set(8 + x, 2, HAIR_HI, 6)  # 头顶一道高光，摘盔后不发闷
    for row in range(8):
        for col in range(8):
            if row <= 4:
                c = HAIR if row != 4 or col in (0, 7) else HAIR_HI
            elif row == 5:
                c = SKIN_LO
            else:
                c = SKIN_EDGE
            p.set(24 + col, 8 + row, c, 8)


def main(target=DEFAULT):
    if target == DEFAULT and "--force" not in sys.argv[1:]:
        raise SystemExit(
            "已停用：entity/un_soldier.png 现在是用户手绘的皮肤"
            "（备份在 tools/reference/un_soldier_upload.png）。\n"
            "确实要用程序重画头部，请再带 --force。")
    img = Image.open(target).convert("RGBA")
    if img.size != (64, 64):
        raise SystemExit(f"意外尺寸 {img.size}，本脚本按 64x64 玩家布局写死")
    p = Painter(img)

    paint_front(p)
    paint_side(p, 0, True)    # head_right：列序 后→前，高列号朝脸
    paint_side(p, 16, False)  # head_left ：列序 前→后，低列号朝脸
    paint_top_back(p)

    # hat 层：全清空，脸和盔交给三维头盔模型，皮肤层不再画第二顶帽子
    p.clear(32, 0, 64, 16)

    img.save(target, optimize=True)
    print(f"已重写头部区域并保存 {target}")
    # 回读校验：打印正面 8x8 主色亮度图，供无图环境下核对五官位置
    px = img.load()
    print("head_front（行=y8..15，#=深色 O=中等 .=亮）:")
    for y in range(8, 16):
        row = []
        for x in range(8, 16):
            lum = sum(px[x, y][:3]) / 3
            row.append("#" if lum < 90 else ("O" if lum < 150 else "."))
        print(f" y{y}: " + " ".join(row))


if __name__ == "__main__":
    paths = [a for a in sys.argv[1:] if not a.startswith("--")]
    main(Path(paths[0]) if paths else DEFAULT)
