#!/usr/bin/env python3
"""给已经烘焙好的 mesh 物品模型（models/item/*.json）再加一份低模。

模组里的胸挂 / 头盔在拾荒者、UN 士兵身上画的是低模（见 MeshUnbakedModel.LowDetail），
以前是加载时按面积从原网格里抓大面拼，面数少是少，但大平面被撕得七零八落、破洞一堆，
FCPC 这种细节多的胸挂糊成一团。这里改成把低模在烘焙阶段就算好：

- 先把同一位置的顶点焊起来（模型坐标 0..16，按 0.001 取整），拆成三角面；
- 再用 qem_simplify 的二次误差边折叠把整份网格减到目标三角面数，保留轮廓与每个面的 UV 角点；
- 写回模型 JSON 的 "low" 字段（格式与 "quads" 相同，三角面的第四角重复第三角）。

加载时 MeshUnbakedModel 优先用这份预先算好的低模，没有 "low" 的老模型 / 附加包模型
才退回原来的按面积挑面。面数本来就少（不超过目标面数、也低于 MeshUnbakedModel 的低模上限）的
模型不用减面，写的时候顺手把多余的 "low" 删掉，让它直接画完整网格。

目标面数取 2000：拾荒者 / UN 士兵身上的胸挂离远看和完整模型几乎看不出区别，
FCPC 这种一万多面的模型砍掉八成面，而局部密度闸门让附近同时最多三两只，帧率压力可以忽略。

写回时顺手把坐标/UV 的小数位收到 3 位 / 5 位（0.001 模型像素、十万分之一贴图，
肉眼看不出差别）：FCPC 完整网格本身就有 1.9 MB，再带上低模会超过 2 MB，
有些工具读不了这么大的 JSON。

用法：python3 tools/bake_low_detail.py <model.json> [target_tris]
"""

import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from qem_simplify import simplify_triangles

TARGET_TRIANGLES = 2000
# 模型 JSON 里坐标与 UV 保留的小数位（见上面的说明）
POSITION_DECIMALS = 3
UV_DECIMALS = 5


def load_mesh(model):
    """把模型 JSON 的 quads 拆成三角面并焊接顶点。"""
    positions = {}
    index_of = {}

    def vertex(point):
        key = (round(point[0] * 1000), round(point[1] * 1000), round(point[2] * 1000))
        gid = index_of.get(key)
        if gid is None:
            gid = len(index_of)
            index_of[key] = gid
            positions[gid] = [point[0], point[1], point[2]]
        return gid

    tris = []
    for quad in model["quads"]:
        ids = []
        uvs = []
        for corner in range(4):
            base = corner * 5
            ids.append(vertex((quad[base], quad[base + 1], quad[base + 2])))
            uvs.append((quad[base + 3], quad[base + 4]))
        for tri in ((0, 1, 2), (0, 2, 3)):
            i, j, k = tri
            if ids[i] == ids[j] or ids[j] == ids[k] or ids[i] == ids[k]:
                continue
            tris.append((ids[i], ids[j], ids[k], uvs[i], uvs[j], uvs[k]))
    return positions, tris


def pack(positions, tris):
    """三角面重新打包成模型 JSON 的 quad 格式：第四角重复第三角。"""
    quads = []
    for g0, g1, g2, uv0, uv1, uv2 in tris:
        packed = []
        for gid, uv in ((g0, uv0), (g1, uv1), (g2, uv2), (g2, uv2)):
            point = positions[gid]
            packed.extend((round(point[0], POSITION_DECIMALS),
                           round(point[1], POSITION_DECIMALS),
                           round(point[2], POSITION_DECIMALS),
                           round(uv[0], UV_DECIMALS), round(uv[1], UV_DECIMALS)))
        quads.append(packed)
    return quads


def compact(quads):
    """把已有的面（完整网格）也按同样的精度取整，省文件体积。"""
    out = []
    for quad in quads:
        row = []
        for corner in range(4):
            base = corner * 5
            row.extend((round(quad[base], POSITION_DECIMALS),
                        round(quad[base + 1], POSITION_DECIMALS),
                        round(quad[base + 2], POSITION_DECIMALS),
                        round(quad[base + 3], UV_DECIMALS),
                        round(quad[base + 4], UV_DECIMALS)))
        out.append(row)
    return out


def main(model_path, target=TARGET_TRIANGLES):
    model = json.loads(model_path.read_text(encoding="utf-8"))
    positions, tris = load_mesh(model)
    if len(tris) <= target:
        if "low" in model:
            del model["low"]
            model["quads"] = compact(model["quads"])
            model_path.write_text(json.dumps(model, separators=(",", ":")) + "\n", encoding="utf-8")
            print(f"{model_path.name}: 只有 {len(tris)} 个三角面，不用再减（已删掉多余的 low）")
        else:
            print(f"{model_path.name}: 只有 {len(tris)} 个三角面，不用再减")
        return
    simplified_positions, simplified = simplify_triangles(positions, tris, target)
    if not simplified:
        raise SystemExit(f"{model_path.name}: 减面失败")
    model["quads"] = compact(model["quads"])
    model["low"] = pack(simplified_positions, simplified)
    model_path.write_text(json.dumps(model, separators=(",", ":")) + "\n", encoding="utf-8")
    print(f"{model_path.name}: 三角面 {len(tris)} -> {len(simplified)}，"
          f"写入 {len(model['low'])} 条（文件 {model_path.stat().st_size // 1024} KB）")


if __name__ == "__main__":
    if len(sys.argv) < 2:
        raise SystemExit(__doc__)
    path = Path(sys.argv[1])
    triangles = int(sys.argv[2]) if len(sys.argv) > 2 else TARGET_TRIANGLES
    main(path, triangles)
