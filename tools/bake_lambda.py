#!/usr/bin/env python3
"""把 Lambda.bbmodel 烘焙成模组物品模型（Lambda 安全箱：3×3 主格 + 1×3 侧袋）。

三件事一起做：

1. **姿态**：与 alpha/epsilon/gamma/theta 相同的约定——字面法线 = +y（朝上）、
   字读方向 advance = +x、字母头顶 = -z。朝向不是猜的：从名字牌元素的面片上量出
   纹理 +u/+v 对应的模型方向解出旋转矩阵，再等比缩放到最长边 16、居中 (8,8,8)。

2. **铭牌文字**：用户给的 Lambda 工程是直接复制 Theta 工程的，内嵌贴图与
   theta_case.png 逐像素相同（脚本会核对并打印），牌子上还写着「THETA」。
   所以这里把铭牌区擦成同一块牌子的做旧底漆（用牌子自身的干净行镜像取样，
   保住渐变和噪点），再按原字形度量重画「LAMBDA」：
   字高 16 像素（u 120..135）、字宽 7 像素、横笔 3 行、竖笔 2 列，
   6 个字沿 v 36..89 排开，中心仍落在铭牌中心 v=63；
   油墨直接从原「THETA」字形像素里取样（含原有磨损色差），并做 4% 崩角。
   文字在贴图里仍是躺倒的（字头顶朝 +u、读向朝 +v），跟原图一致。

3. **前面那块牌**：工程里还有一张 1024×1024 的贴图
   Lambda_Alpha_Secured_Container.png，只有元素 `alpha`（立在铭牌前面的标签牌，
   粉红「LAMBDA SECURED CONTAINER」+ 米白「TERRAGROUP」）在用。物品模型只吃一张
   贴图，早先的版本把引用它的 6 个面全丢了，游戏里这块牌根本不显示。现在改成
   并图集：把牌用到的三块 UV 区域（铭牌 97×137、两条 1 像素边条）原样剪进
   lambda_case.png 下方那块全透明的空档（高的那块转 90° 才塞得进 120 像素高的带子），
   四周复制一像素防止缩放串色，再把这 6 个面的 UV 改写成图集坐标。
   裁片逐像素和原图一致才算通过；空档是用「原本不透明 / 有任何面 UV 扫过」的
   占用图 + 前缀和找出来的，放不下直接报错。
   注意：这块牌在模型里正好完整盖住箱体自己那面 LAMBDA 铭牌（牌在 y=10.43，
   铭牌在 y=10.29），所以物品栏里看到的是牌上的字，箱体铭牌的字被挡在下面。

用法:
    python3 tools/bake_lambda.py <input.bbmodel> <model.json> <texture.png>
"""

import base64
import hashlib
import io
import json
import math
import sys

from PIL import Image

sys.path.insert(0, __file__.rsplit("/", 1)[0])
import bbmodel_to_mesh as bake

# ---- 铭牌文字区度量（从 theta_case.png 里量出来的，不是拍的） ----
PLATE_U = (114, 143)          # 铭牌正面 UV 的 u 范围
PLATE_V = (0, 126)
GLYPH_U = (120, 135)          # 字形高度方向（16 像素）
OLD_TEXT_V = (41, 85)         # 「THETA」占的 v 范围
ERASE = (117, 139, 33, 94)    # 擦除矩形 u0,u1,v0,v1（比旧字大一圈）
GLYPH_TOP_U = 135             # 第一行（row 0）对应的 u
LETTER_W = 7
LETTER_STARTS_V = [36, 45, 55, 64, 74, 83]

# 每个字形 16 行 × 7 列，'#' 是油墨。字高/笔画粗细照抄牌子原有的 THETA：
# 横笔 3 行、竖笔 2 列（A 直接照抄原图里那个 A）。
FONTS = {
    "L": [
        "##.....", "##.....", "##.....", "##.....", "##.....", "##.....",
        "##.....", "##.....", "##.....", "##.....", "##.....", "##.....",
        "##.....", "#######", "#######", "#######",
    ],
    "A": [
        ".#####.", ".#####.", "#######", "#######", "#######",
        "##...##", "##...##", "##...##", "#######", "#######", "#######",
        "##...##", "##...##", "##...##", "##...##", "##...##",
    ],
    "M": [
        "###.###", "###.###", "###.###", "###.###",
        "##.#.##", "##.#.##", "##.#.##", "##.#.##",
        "##...##", "##...##", "##...##", "##...##",
        "##...##", "##...##", "##...##", "##...##",
    ],
    "B": [
        "#######", "#######", "#######", "##...##", "##...##", "##...##", "##...##",
        "######.", "######.", "######.", "##...##", "##...##", "##...##", "##...##",
        "#######", "#######",
    ],
    "D": [
        "######.", "######.", "######.", "##...##", "##...##", "##...##", "##...##",
        "##...##", "##...##", "##...##", "##...##", "##...##", "##...##", "##...##",
        "######.", "######.",
    ],
}
WORD = "LAMBDA"


def mat3_mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def mat3_vec(m, v):
    return tuple(sum(m[i][k] * v[k] for k in range(3)) for i in range(3))


def unit(v):
    ln = math.sqrt(sum(c * c for c in v)) or 1.0
    return tuple(c / ln for c in v)


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def lum(rgb):
    return 0.299 * rgb[0] + 0.587 * rgb[1] + 0.114 * rgb[2]


def load_texture_index(model, index):
    """取 bbmodel 里第 index 张内嵌贴图（0 是箱体主贴图，1 是前面那块牌的标签贴图）。"""
    textures = model.get("textures") or []
    if index >= len(textures):
        raise SystemExit("工程里没有第 %d 张贴图" % index)
    src = textures[index].get("source") or ""
    if not src.startswith("data:"):
        raise SystemExit("第 %d 张贴图不是内嵌的，脚本没法直接读" % index)
    return Image.open(io.BytesIO(base64.b64decode(src.split(",", 1)[1]))).convert("RGBA")


def collect_quads(model, tex_sizes):
    """收所有贴图上的面，返回 (pts, uvs, 贴图序号) 列表，uvs 按各自贴图尺寸归一化。

    模组物品模型只吃一张贴图，所以第二张贴图上的面不能像旧版本那样直接丢掉，
    也不能照原样写 UV（按 1024 归一化的数值进游戏会采到箱体贴图的垃圾）；
    这里先带着「我是第几张贴图」的标记收集，后面统一并进图集再改写 UV。
    """
    quads = []
    for e in model.get("elements", []):
        origin = e.get("origin", [0, 0, 0])
        rot = e.get("rotation", [0, 0, 0])
        if e.get("type") == "cube":
            inflate = e.get("inflate", 0)
            x0, y0, z0 = [c - inflate for c in e["from"]]
            x1, y1, z1 = [c + inflate for c in e["to"]]
            geo = bake.cube_face_geometry(x0, y0, z0, x1, y1, z1)
            for direction, face in (e.get("faces") or {}).items():
                if direction not in geo or face.get("texture") is None:
                    continue
                uv = face.get("uv", [0, 0, 0, 0])
                if uv[0] == uv[2] and uv[1] == uv[3]:
                    continue
                t = face.get("texture")
                if t >= len(tex_sizes):
                    raise SystemExit("元素 %s 引用了不存在的贴图 %s" % (e.get("name"), t))
                tw, th = tex_sizes[t]
                u1, v1, u2, v2 = uv
                pts = [bake.apply_rotation(rot, origin, p, False) for p in geo[direction]]
                uvs = [(u / tw, v / th) for u, v in [(u1, v1), (u1, v2), (u2, v2), (u2, v1)]]
                quads.append((pts, uvs, t))
        elif e.get("type") == "mesh":
            vertices = e.get("vertices", {})
            for _, face in (e.get("faces") or {}).items():
                if face.get("texture") is None:
                    continue
                names = face.get("vertices", [])
                if len(names) < 3:
                    continue
                t = face.get("texture")
                if t >= len(tex_sizes):
                    raise SystemExit("元素 %s 引用了不存在的贴图 %s" % (e.get("name"), t))
                tw, th = tex_sizes[t]
                uv_map = face.get("uv", {})
                pts = [bake.apply_rotation(rot, origin, vertices[n], True) for n in names]
                uvs = [(uv_map.get(n, [0, 0])[0] / tw, uv_map.get(n, [0, 0])[1] / th)
                       for n in names]
                if len(pts) == 3:
                    pts = pts + [pts[2]]
                    uvs = uvs + [uvs[2]]
                elif len(pts) > 4:
                    pts = pts[:4]
                    uvs = uvs[:4]
                quads.append((pts, uvs, t))
    return quads


def fix_plate_uvs(model, tex_size):
    """修复前面那块标签牌（alpha）残留的旧坐标 UV。

    Lambda-3 工程里已经把标签牌的正面并进了 512 主贴图（右下角），alpha 的
    up 面 UV 也改成了新位置；但 4 条 1px 边条和背面 down 还留着旧版 1024
    贴图的像素坐标（超出 512，在游戏里会串到箱体的贴图上）。
    这里按正面 up 面的 UV 量出牌面矩形，把越界的面重指到新贴图里牌旁
    那块纯粉底（边条）和正面反向矩形（背面）。
    """
    tw, th = tex_size
    alpha = next((e for e in model.get("elements", [])
                  if e.get("name") == "alpha" and e.get("type") == "cube"), None)
    if alpha is None:
        return []
    faces = alpha.get("faces") or {}
    up = (faces.get("up") or {}).get("uv")
    if not up or (faces.get("up") or {}).get("texture") != 0:
        return []
    x0, x1 = sorted((int(round(up[0])), int(round(up[2]))))
    y0, y1 = sorted((int(round(up[1])), int(round(up[3]))))
    if x0 < 0 or y0 < 0 or x1 > tw or y1 > th:
        return []

    # 牌面右侧的纯粉底带（新贴图里就是牌旁的空档）
    pink_x0 = min(x1 + 1, tw - 2)
    pink_x1 = min(tw - 1, pink_x0 + (x1 - x0))          # 比牌面略窄一圈，留 1px
    pink_y1 = min(th - 1, y0 + (y1 - y0))

    fixed = []
    for name, face in faces.items():
        if (face or {}).get("texture") != 0:
            continue
        uv = (face or {}).get("uv")
        if not isinstance(uv, list) or len(uv) != 4:
            continue
        if all(-0.5 <= c <= max(tw, th) + 0.5 for c in uv):
            continue                                          # 没越界的不动
        if name == "down":                                    # 背面：正面反向
            face["uv"] = [x0, y0, x1, y1]
        elif name in ("north", "south"):                      # 横边条
            face["uv"] = [pink_x0, y0, pink_x1, y0 + 1]
        elif name in ("east", "west"):                        # 竖边条
            face["uv"] = [pink_x0, y0, pink_x0 + 1, pink_y1]
        else:
            continue
        fixed.append((name, uv, face["uv"]))
    if fixed:
        print("修复标签牌越界 UV 的面：")
        for name, old, new in fixed:
            print("  %-5s %s -> %s" % (name, old, new))
    return fixed


def merge_source_rects(rects):
    """把互相接触的面 UV 框并成几块：同一次贴的东西合成一张裁片，省图集位置。"""
    boxes = [[int(min(r[0], r[2])), int(min(r[1], r[3])),
              int(max(r[0], r[2])), int(max(r[1], r[3]))] for r in rects]

    def touch(a, b):
        return a[0] - 1 <= b[2] and b[0] - 1 <= a[2] and a[1] - 1 <= b[3] and b[1] - 1 <= a[3]

    merged = []
    for b in boxes:
        put = True
        for m in merged:
            if touch(m, b):
                m[0] = min(m[0], b[0]); m[1] = min(m[1], b[1])
                m[2] = max(m[2], b[2]); m[3] = max(m[3], b[3])
                put = False
                break
        if put:
            merged.append(list(b))
    again = True
    while again:                        # 合并后可能又有新的接触，反复到稳定
        again = False
        out = []
        for b in merged:
            put = True
            for m in out:
                if touch(m, b):
                    m[0] = min(m[0], b[0]); m[1] = min(m[1], b[1])
                    m[2] = max(m[2], b[2]); m[3] = max(m[3], b[3])
                    put = False
                    again = True
                    break
            if put:
                out.append(list(b))
        merged = out
    return merged


def plan_patches(canvas_img, quads, tex1_index, tex1_size):
    """给第二张贴图上的每个区域在物品贴图里找一块落脚的地方。

    返回 (裁片列表, 整块占用区). 每个裁片：source 框、是否转 90°、在画布上的绝对位置。
    只往「原本全透明、且没有任何面 UV 扫过」的空档里放，放不下就直接报错。
    """
    canvas = canvas_img.convert("RGBA")
    cw, ch = canvas.size
    rects = []
    for _, uvs, t in quads:
        if t != tex1_index:
            continue
        us = [u * tex1_size[0] for u, _ in uvs]
        vs = [v * tex1_size[1] for _, v in uvs]
        rects.append((round(min(us), 6), round(min(vs), 6), round(max(us), 6), round(max(vs), 6)))
    if not rects:
        return [], None
    boxes = [[int(a[0]), int(a[1]), int(a[2]), int(a[3])]
             for a in merge_source_rects(rects)]

    # 占用区：箱体那张贴图本身不透明的地方 + 任何面 UV 矩形扫过的地方（含 1 像素余量）
    occ = [[0] * cw for _ in range(ch)]
    for _, uvs, t in quads:
        if t != 0:
            continue
        us = [u * cw for u, _ in uvs]
        vs = [v * ch for _, v in uvs]
        x0 = max(0, int(min(us)) - 1)
        x1 = min(cw - 1, int(max(us)) + 1)
        y0 = max(0, int(min(vs)) - 1)
        y1 = min(ch - 1, int(max(vs)) + 1)
        for y in range(y0, y1 + 1):
            row = occ[y]
            for x in range(x0, x1 + 1):
                row[x] = 1
    ap = list(canvas.split()[3].getdata())
    for y in range(ch):
        row = occ[y]
        base = y * cw
        for x in range(cw):
            if ap[base + x] != 0:
                row[x] = 1

    # 竖着排：高的那块转 90°，细边条不转
    patches = []
    for b in sorted(boxes, key=lambda b: -(b[2] - b[0]) * (b[3] - b[1])):
        w, h = b[2] - b[0], b[3] - b[1]
        rot = h > w + 8
        pw, ph = (h, w) if rot else (w, h)
        patches.append({"source": b, "rot": rot, "pw": pw, "ph": ph})
    gap = 3
    y = 1
    for p in patches:
        p["ox"], p["oy"] = 1, y
        y += p["ph"] + 1 + gap
    sheet_w = max(p["pw"] for p in patches) + 2
    sheet_h = y
    for p in patches:
        p["x1"], p["y1"] = p["ox"] + p["pw"] + 1, p["oy"] + p["ph"] + 1

    # 前缀和找空位（优先贴着画布下沿的空档）
    pref = [[0] * (cw + 1) for _ in range(ch + 1)]
    for yy in range(ch):
        run = 0
        for xx in range(cw):
            run += occ[yy][xx]
            pref[yy + 1][xx + 1] = pref[yy][xx + 1] + run
    def blocked(x0, y0, w, h):
        return (pref[y0 + h][x0 + w] - pref[y0][x0 + w]
                - pref[y0 + h][x0] + pref[y0][x0]) != 0

    if sheet_w > cw or sheet_h > ch:
        raise SystemExit("要并进来的裁片比画布还大（%dx%d）" % (sheet_w, sheet_h))
    spot = None
    for y0 in range(ch - sheet_h, -1, -1):
        if spot:
            break
        for x0 in range(0, cw - sheet_w + 1):
            if not blocked(x0, y0, sheet_w, sheet_h):
                spot = (x0, y0)
                break
    if spot is None:
        raise SystemExit("物品贴图里找不到 %dx%d 的空档放铭牌裁片" % (sheet_w, sheet_h))
    sx, sy = spot
    for p in patches:
        p["ax"], p["ay"] = sx + p["ox"], sy + p["oy"]
        p["x1"] += sx
        p["y1"] += sy
    return patches, (sx, sy, sx + sheet_w, sy + sheet_h)


def install_patches(canvas_img, tex1_img, patches):
    """把裁片贴进物品贴图，四周再复制一像素防止缩放时串色；返回贴了多少像素。"""
    total = 0
    repaired_total = 0
    for p in patches:
        bx0, by0, bx1, by1 = p["source"]
        crop = tex1_img.crop((bx0, by0, bx1, by1))
        cp = crop.load()
        # 牌子反面多取的那一行是透明的，用旁边的像素补上，免得模型里出现一条透光的缝
        repaired = 0
        for yy in range(crop.height):
            for xx in range(crop.width):
                if cp[xx, yy][3] != 0:
                    continue
                src = None
                for dx, dy in ((0, -1), (-1, 0), (1, 0), (0, 1)):
                    nx, ny = xx + dx, yy + dy
                    if 0 <= nx < crop.width and 0 <= ny < crop.height and cp[nx, ny][3] != 0:
                        src = cp[nx, ny]
                        break
                if src is not None:
                    cp[xx, yy] = src
                    repaired += 1
        p["repaired"] = repaired
        repaired_total += repaired
        if p["rot"]:
            crop = crop.transpose(Image.ROTATE_270)     # 顺时针 90°：137 宽 97 高
        W, H = crop.width, crop.height
        if (W, H) != (p["pw"], p["ph"]):
            raise SystemExit("裁片转完尺寸对不上：%s vs %s" % ((W, H), (p["pw"], p["ph"])))
        q = crop.load()
        out = canvas_img.load()
        ax, ay = p["ax"], p["ay"]
        if ax - 1 < 0 or ay - 1 < 0 or p["x1"] + 1 >= canvas_img.width or p["y1"] + 1 >= canvas_img.height:
            raise SystemExit("裁片贴到画布外面去了")
        for yy in range(-1, H + 1):                     # 含 1 像素复制边
            for xx in range(-1, W + 1):
                sx = min(max(xx, 0), W - 1)
                sy = min(max(yy, 0), H - 1)
                out[ax + xx, ay + yy] = q[sx, sy]
                total += 1
        p["crop"] = crop
    return total, repaired_total


def make_tex1_remapper(patches, tex1_size, canvas_size):
    """第二张贴图上的 UV -> 物品图集 UV。"""
    tw, th = tex1_size
    cw, ch = canvas_size
    def remap(u, v):
        sx, sy = u * tw, v * th
        for p in patches:
            bx0, by0, bx1, by1 = p["source"]
            if not (bx0 - 1e-6 <= sx <= bx1 + 1e-6 and by0 - 1e-6 <= sy <= by1 + 1e-6):
                continue
            if p["rot"]:
                ax = p["ax"] + (by1 - sy)
                ay = p["ay"] + (sx - bx0)
            else:
                ax = p["ax"] + (sx - bx0)
                ay = p["ay"] + (sy - by0)
            return (ax / cw, ay / ch)
        raise SystemExit("这块牌的 UV 落进了没登记的区域：(%s, %s)" % (round(sx, 2), round(sy, 2)))
    return remap


def verify_patches(canvas_img, patches):
    """逐个像素比对：图集里贴进去的必须和裁片（含转置方向）一模一样。"""
    ap = canvas_img.load()
    bad = checked = border_ok = 0
    for p in patches:
        q = p["crop"].load()
        W, H = p["pw"], p["ph"]
        for yy in range(H):
            for xx in range(W):
                checked += 1
                if ap[p["ax"] + xx, p["ay"] + yy] != q[xx, yy]:
                    bad += 1
        # 复制边也得真的等于相邻的内部像素
        for xx in range(W):
            if ap[p["ax"] + xx, p["ay"] - 1] != q[xx, 0] or ap[p["ax"] + xx, p["ay"] + H] != q[xx, H - 1]:
                bad += 1
            else:
                border_ok += 2
        for yy in range(H):
            if ap[p["ax"] - 1, p["ay"] + yy] != q[0, yy] or ap[p["ax"] + W, p["ay"] + yy] != q[W - 1, yy]:
                bad += 1
            else:
                border_ok += 2
    return checked, border_ok, bad


def verify_uv_rooms(quads, patches, canvas_size):
    """确认新占的地方原来没被别的面 UV 扫到（贴完不会串台）。"""
    cw, ch = canvas_size
    hits = []
    for i, (_, uvs, t) in enumerate(quads):
        if t != 0:
            continue
        us = [u * cw for u, _ in uvs]
        vs = [v * ch for _, v in uvs]
        for p in patches:
            if max(us) > p["ax"] - 1 and min(us) < p["x1"] + 1 \
                    and max(vs) > p["ay"] - 1 and min(vs) < p["y1"] + 1:
                hits.append(i)
    return hits


def hash2(u, v):
    """确定性的伪随机（同一坐标每次烘焙结果一致，方便复核）。"""
    d = hashlib.sha256(("%d:%d" % (u, v)).encode()).digest()
    return int.from_bytes(d[:8], "big")


def retitle(image, theta_pixels):
    """擦掉旧铭牌文字、画上 LAMBDA，返回统计数字。"""
    px = image.load()
    u0, u1, v0, v1 = ERASE
    erased = 0
    for v in range(v0, v1 + 1):
        for u in range(u0, u1 + 1):
            # 镜像取样：擦除区上半从上面那截干净牌子取，下半从下面那截取，接缝处连续
            if v <= 62:
                src = 65 - v          # v=33 -> u 同、v=32；v=62 -> v=3
            else:
                src = v + 31          # v=63 -> v=94
            px[u, v] = px[u, src]
            erased += 1

    pool = list(theta_pixels) or [(223, 211, 186, 255)]
    inked = chipped = 0
    for letter, start_v in zip(WORD, LETTER_STARTS_V):
        rows = FONTS[letter]
        for r, row in enumerate(rows):
            u = GLYPH_TOP_U - r
            for c, ch in enumerate(row):
                if ch != "#":
                    continue
                v = start_v + c
                h = hash2(u, v)
                if h % 100 < 4:       # 4% 崩角，露出底漆
                    chipped += 1
                    continue
                px[u, v] = pool[h % len(pool)]
                inked += 1
    return erased, inked, chipped


def gui_display(out_quads, azimuth=20.0, elevation=20.0, fit=15.0):
    """物品栏显示变换：和 tools/compute_gui_display.py 同一套算法（方位 20°、俯角 20°）。

    字面基向量用的是解算后的目标系：字读方向 +x、字头 -z、字面法线 +y，
    也就是 alpha/epsilon/gamma/theta 四个箱子物品栏图标的同一角度。
    """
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
    # M 分解成 display 用的 [x, y, z]，满足 M = Rx(x) * Ry(y) * Rz(z)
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
    fix_plate_uvs(model, (tex_w, tex_h))
    tex_names = [t.get("name") for t in model.get("textures", [])]
    print("工程里的贴图：%s" % tex_names)
    tex1_img = load_texture_index(model, 1) if len(tex_names) > 1 else None
    tex_sizes = [texture.size] + ([tex1_img.size] if tex1_img is not None else [])
    quads = collect_quads(model, tex_sizes)
    extra = {}
    for _, _, t in quads:
        extra[t] = extra.get(t, 0) + 1
    print("收到的面：按贴图分 %s" % extra)
    if tex1_img is not None:
        for e in model.get("elements", []):
            ts = {(f or {}).get("texture") for f in (e.get("faces") or {}).values()}
            if 1 in ts:
                print("  第 2 张贴图上的元素：%s  from %s to %s rot %s origin %s"
                      % (e.get("name"), e.get("from"), e.get("to"), e.get("rotation"), e.get("origin")))

    # ---- 1. 核对内嵌贴图是不是就是 Theta 那张（是的话才需要改字） ----
    try:
        reference = Image.open("src/main/resources/assets/alpha_secure_case/textures/item/theta_case.png").convert("RGBA")
    except OSError:
        reference = None
    if reference is not None and reference.size == texture.size:
        same = list(reference.getdata()) == list(texture.convert("RGBA").getdata())
        print("内嵌贴图与 theta_case.png 逐像素一致：%s" % same)
    print("内嵌贴图名：%s" % (model.get("textures", [{}])[0].get("name")))

    # ---- 2. 找出名字牌的那一面，量出纹理轴向 ----
    gu0, gu1, gv0, gv1 = (GLYPH_U[0] / tex_w, GLYPH_U[1] / tex_w,
                          OLD_TEXT_V[0] / tex_h, OLD_TEXT_V[1] / tex_h)
    best = None
    for pts, uvs, t in quads:
        if t != 0:
            continue                                  # 轴向只按箱体那张铭牌量
        u_min, u_max = min(u for u, v in uvs), max(u for u, v in uvs)
        v_min, v_max = min(v for u, v in uvs), max(v for u, v in uvs)
        if u_min - 1e-6 <= gu0 and gu1 <= u_max + 1e-6 and v_min - 1e-6 <= gv0 and gv1 <= v_max + 1e-6:
            area = (u_max - u_min) * (v_max - v_min)
            if best is None or area < best[0]:
                best = (area, pts, uvs)
    if best is None:
        raise SystemExit("找不到覆盖铭牌字形的面")
    _, pts, uvs = best
    p0 = pts[0]
    du = dv = None
    for i in range(1, 4):
        ddu = uvs[i][0] - uvs[0][0]
        ddv = uvs[i][1] - uvs[0][1]
        delta = tuple(pts[i][j] - p0[j] for j in range(3))
        if du is None and abs(ddu) > 1e-6 and abs(ddu) > abs(ddv):
            du = unit(tuple(c / ddu for c in delta))
        if dv is None and abs(ddv) > 1e-6 and abs(ddv) > abs(ddu):
            dv = unit(tuple(c / ddv for c in delta))
    print("纹理+u -> 模型 %s   纹理+v -> 模型 %s"
          % (tuple(round(c, 3) for c in du), tuple(round(c, 3) for c in dv)))

    advance = dv          # 字形沿 +v 排列（THETA 从上往下）
    up = du               # 字母头顶朝 +u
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

    # ---- 3. 顺带确认没有别的面共用铭牌文字区，改字不会串台 ----
    eu0, eu1, ev0, ev1 = ERASE
    shared = 0
    for pts2, uvs2, t2 in quads:
        if t2 != 0:
            continue
        u_min = min(u for u, v in uvs2) * tex_w
        u_max = max(u for u, v in uvs2) * tex_w
        v_min = min(v for u, v in uvs2) * tex_h
        v_max = max(v for u, v in uvs2) * tex_h
        if u_max > eu0 and u_min < eu1 and v_max > ev0 and v_min < ev1:
            shared += 1
    print("UV 与铭牌擦除区有交叠的面数：%d（应为 1，就是那块牌子）" % shared)

    rotated = [([mat3_vec(R, p) for p in pts], uvs, t) for pts, uvs, t in quads]

    # ---- 3.5 改铭牌文字 + 把前面那块牌的贴图并进来（物品模型只吃一张贴图） ----
    rgba = texture.convert("RGBA")
    rp = rgba.load()
    theta_ink = [rp[u, v] for v in range(OLD_TEXT_V[0], OLD_TEXT_V[1] + 1)
                 for u in range(GLYPH_U[0], GLYPH_U[1] + 1)
                 if lum(rp[u, v][:3]) > 180]
    print("取样的旧字形油墨像素：%d 个，平均色 %s"
          % (len(theta_ink),
             tuple(round(sum(c[i] for c in theta_ink) / len(theta_ink)) for i in range(3))))
    erased, inked, chipped = retitle(rgba, theta_ink)
    print("擦除 %d 像素，重画油墨 %d 像素，崩角 %d 像素" % (erased, inked, chipped))

    remap = None
    if tex1_img is not None:
        patches, sheet = plan_patches(rgba, quads, 1, tex1_img.size)
        print("并进来的裁片：占用区 %s" % (sheet,))
        clash = verify_uv_rooms(quads, patches, rgba.size)
        print("和裁片抢地方的原有面：%d（应为 0）" % len(clash))
        if clash:
            raise SystemExit("裁片位置会被别的面串台")
        pasted, repaired = install_patches(rgba, tex1_img, patches)
        for p in patches:
            bx0, by0, bx1, by1 = p["source"]
            print("  原图 (%d,%d)-(%d,%d) %dx%d -> 图集 (%d,%d) %dx%d%s，补透明 %d 像素"
                  % (bx0, by0, bx1, by1, bx1 - bx0, by1 - by0, p["ax"], p["ay"],
                     p["pw"], p["ph"], "，转 90°" if p["rot"] else "", p["repaired"]))
        checked, border_ok, bad = verify_patches(rgba, patches)
        print("贴了 %d 像素；逐像素校验 %d 个、复制边 %d 个，不一致 %d 个"
              % (pasted, checked, border_ok, bad))
        if bad:
            raise SystemExit("裁片贴进图集后和原图对不上")
        remap = make_tex1_remapper(patches, tex1_img.size, rgba.size)

    # ---- 4. 缩放居中 ----
    all_pts = [p for pts, _, _ in rotated for p in pts]
    mins = [min(p[i] for p in all_pts) for i in range(3)]
    maxs = [max(p[i] for p in all_pts) for i in range(3)]
    center = [(mins[i] + maxs[i]) / 2 for i in range(3)]
    scale = 16.0 / max(maxs[i] - mins[i] for i in range(3))
    print("包围盒 %.2f x %.2f x %.2f -> 缩放 %.4f，中心 (%.2f,%.2f,%.2f)"
          % (maxs[0] - mins[0], maxs[1] - mins[1], maxs[2] - mins[2], scale, *center))
    sizes = [maxs[i] - mins[i] for i in range(3)]
    print("缩放后尺寸 %.2f x %.2f x %.2f" % tuple(s * scale for s in sizes))

    # 字面朝上、字头朝 -z 之后，检查箱体是不是「立着」的（竖直方向应该最短或相当）
    print("旋转后 模型轴上的字读方向 %s / 字头顶 %s / 字面法线 %s"
          % (tuple(round(c, 4) for c in mat3_vec(R, advance)),
             tuple(round(c, 4) for c in mat3_vec(R, up)),
             tuple(round(c, 4) for c in mat3_vec(R, normal))))

    out_quads = []
    moved = 0
    for pts, uvs, t in rotated:
        flat = []
        for p, uv in zip(pts, uvs):
            if t == 0:
                au, av = uv
            else:
                au, av = remap(uv[0], uv[1])         # 改写成图集里的 UV
                moved += 1
            flat.append(round((p[0] - center[0]) * scale + 8.0, 4))
            flat.append(round((p[1] - center[1]) * scale + 8.0, 4))
            flat.append(round((p[2] - center[2]) * scale + 8.0, 4))
            flat.append(round(au, 6))
            flat.append(round(av, 6))
        out_quads.append(flat)
    print("并进图集的面数：%d（顶点 UV 全部改写）" % moved)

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
        "textures": {"0": "alpha_secure_case:item/lambda_case", "particle": "#0"},
        "gui_light": "front",
        "display": display,
        "quads": out_quads,
    }
    with open(out_model, "w", encoding="utf-8") as fh:
        json.dump(output, fh, separators=(",", ":"))

    if rgba.size != (512, 512):
        rgba = rgba.resize((512, 512), Image.LANCZOS)
    rgba.save(out_texture, optimize=True)
    print("wrote %s (%d quads), %s" % (out_model, len(out_quads), out_texture))


if __name__ == "__main__":
    main()
