#!/usr/bin/env python3
"""把 Blockbench free-format .bbmodel（cube + mesh）转换成模组自定义 mesh 物品模型。

用法:
    python3 tools/bbmodel_to_mesh.py <input.bbmodel> <model.json> <texture.png> [size]

坐标约定：Blockbench y 向上、-z 为正面，与 Minecraft 物品模型一致；
自动等比缩放到最长边 16 格并居中到 (8, 8, 8)。
"""

import base64
import io
import json
import math
import sys

from PIL import Image


def rotation_matrix(rot):
    rx, ry, rz = [math.radians(a) for a in rot]

    def mul(a, b):
        return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]

    cx, sx = math.cos(rx), math.sin(rx)
    cy, sy = math.cos(ry), math.sin(ry)
    cz, sz = math.cos(rz), math.sin(rz)
    rx_m = [[1, 0, 0], [0, cx, -sx], [0, sx, cx]]
    ry_m = [[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]
    rz_m = [[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]
    return mul(mul(ry_m, rx_m), rz_m)


def apply_rotation(rot, origin, point, relative):
    """relative=True 用于 mesh 局部坐标（相对 origin），False 用于 cube 绝对坐标。"""
    r = rotation_matrix(rot)
    if relative:
        v = point
    else:
        v = [point[i] - origin[i] for i in range(3)]
    w = [sum(r[i][j] * v[j] for j in range(3)) for i in range(3)]
    return [w[i] + origin[i] for i in range(3)]


def load_texture(model, fallback_path=None):
    textures = model.get("textures") or []
    if textures and isinstance(textures[0].get("source"), str) and textures[0]["source"].startswith("data:"):
        raw = base64.b64decode(textures[0]["source"].split(",", 1)[1])
        return Image.open(io.BytesIO(raw)).convert("RGBA")
    if fallback_path:
        return Image.open(fallback_path).convert("RGBA")
    raise SystemExit("bbmodel 里没有内嵌贴图，请提供贴图路径")


def cube_face_geometry(x0, y0, z0, x1, y1, z1):
    return {
        "north": [(x1, y1, z0), (x1, y0, z0), (x0, y0, z0), (x0, y1, z0)],
        "south": [(x0, y1, z1), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1)],
        "east": [(x1, y1, z1), (x1, y0, z1), (x1, y0, z0), (x1, y1, z0)],
        "west": [(x0, y1, z0), (x0, y0, z0), (x0, y0, z1), (x0, y1, z1)],
        "up": [(x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)],
        "down": [(x0, y0, z1), (x0, y0, z0), (x1, y0, z0), (x1, y0, z1)],
    }


def collect_quads(model, tex_w, tex_h):
    """返回 (positions[4][3], uvs[4][2]) 列表，坐标为 Blockbench 世界坐标。"""
    quads = []
    for element in model.get("elements", []):
        origin = element.get("origin", [0, 0, 0])
        rotation = element.get("rotation", [0, 0, 0])
        if element.get("type") == "cube":
            inflate = element.get("inflate", 0)
            x0, y0, z0 = [c - inflate for c in element["from"]]
            x1, y1, z1 = [c + inflate for c in element["to"]]
            geometry = cube_face_geometry(x0, y0, z0, x1, y1, z1)
            for direction, face in element.get("faces", {}).items():
                if direction not in geometry:
                    continue
                if face.get("texture") is None:
                    continue
                uv = face.get("uv", [0, 0, 0, 0])
                if uv[0] == uv[2] and uv[1] == uv[3]:
                    continue
                u1, v1, u2, v2 = uv
                uv_corners = [(u1, v1), (u1, v2), (u2, v2), (u2, v1)]
                pts = [apply_rotation(rotation, origin, p, relative=False) for p in geometry[direction]]
                quads.append((pts, [(u / tex_w, v / tex_h) for u, v in uv_corners]))
        elif element.get("type") == "mesh":
            vertices = element.get("vertices", {})
            for face in element.get("faces", {}).values():
                if face.get("texture") is None:
                    continue
                names = face.get("vertices", [])
                if len(names) < 3:
                    continue
                uv_map = face.get("uv", {})
                pts = [apply_rotation(rotation, origin, vertices[n], relative=True) for n in names]
                uvs = []
                for n in names:
                    u, v = uv_map.get(n, [0, 0])
                    uvs.append((u / tex_w, v / tex_h))
                if len(pts) == 3:
                    pts = pts + [pts[2]]
                    uvs = uvs + [uvs[2]]
                elif len(pts) > 4:
                    pts = pts[:4]
                    uvs = uvs[:4]
                quads.append((pts, uvs))
    return quads


def main():
    if len(sys.argv) < 4:
        raise SystemExit(__doc__)
    src, out_model, out_texture = sys.argv[1], sys.argv[2], sys.argv[3]
    tex_size = int(sys.argv[4]) if len(sys.argv) > 4 else 512
    display_override = None
    if "--display" in sys.argv:
        display_override = json.loads(sys.argv[sys.argv.index("--display") + 1])

    with open(src, "r", encoding="utf-8") as fh:
        model = json.load(fh)
    texture = load_texture(model)
    tex_w, tex_h = texture.size
    raw_quads = collect_quads(model, tex_w, tex_h)
    if not raw_quads:
        raise SystemExit("模型里没有可导出的面")

    # 缩放到 16 并居中到 (8, 8, 8)
    all_pts = [p for pts, _ in raw_quads for p in pts]
    mins = [min(p[i] for p in all_pts) for i in range(3)]
    maxs = [max(p[i] for p in all_pts) for i in range(3)]
    center = [(mins[i] + maxs[i]) / 2 for i in range(3)]
    scale = 16.0 / max(maxs[i] - mins[i] for i in range(3))

    out_quads = []
    for pts, uvs in raw_quads:
        flat = []
        for p, uv in zip(pts, uvs):
            flat.append(round((p[0] - center[0]) * scale + 8.0, 3))
            flat.append(round((p[1] - center[1]) * scale + 8.0, 3))
            flat.append(round((p[2] - center[2]) * scale + 8.0, 3))
            flat.append(round(uv[0], 5))
            flat.append(round(uv[1], 5))
        out_quads.append(flat)

    display = display_override or {
        "gui": {"rotation": [-30, 45, 0], "translation": [0, 0, 0], "scale": [1.0, 1.0, 1.0]},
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
        "textures": {"0": "alpha_secure_case:item/" + out_model.rsplit("/", 1)[-1].rsplit(".", 1)[0],
                     "particle": "#0"},
        "gui_light": "front",
        "display": display,
        "quads": out_quads,
    }
    with open(out_model, "w", encoding="utf-8") as fh:
        json.dump(output, fh, separators=(",", ":"))

    if tex_size > 0 and (tex_w, tex_h) != (tex_size, tex_size):
        texture = texture.resize((tex_size, tex_size), Image.LANCZOS)
    texture.save(out_texture, optimize=True)
    print(f"quads={len(out_quads)} scale={scale:.6f} texture={out_texture} {texture.size}")


if __name__ == "__main__":
    main()
