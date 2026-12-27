#!/usr/bin/env python3
"""QEM 网格减面：把细分过密的 bbmodel 部件逐件减面，保留 UV 角点与整体轮廓。

原件会被 Blockbench 细分成几万个面，直接烘焙会让物品每帧提交十几万顶点。
这里对每个封闭部件做经典的二次误差度量（Garland-Heckbert）边折叠：
用三角面累加每个顶点的平面误差矩阵，每次挑代价最小的边，把一个端点合并到另一个端点，
保留原始顶点位置与每个面的 UV 角点（UV 不随折叠变化，因此贴图不会重排）。

只做逐部件独立简化，部件之间不焊接，所以不会跨件拉丝。
"""

import heapq
import math


def plane_quadric(p0, p1, p2, area):
    """三角面的平面二次型（10 个对称系数）。"""
    ux, uy, uz = p1[0] - p0[0], p1[1] - p0[1], p1[2] - p0[2]
    vx, vy, vz = p2[0] - p0[0], p2[1] - p0[1], p2[2] - p0[2]
    nx = uy * vz - uz * vy
    ny = uz * vx - ux * vz
    nz = ux * vy - uy * vx
    length = math.sqrt(nx * nx + ny * ny + nz * nz)
    if length <= 1e-12:
        return None
    nx, ny, nz = nx / length, ny / length, nz / length
    d = -(nx * p0[0] + ny * p0[1] + nz * p0[2])
    return (nx * nx * area, nx * ny * area, nx * nz * area, nx * d * area,
            ny * ny * area, ny * nz * area, ny * d * area,
            nz * nz * area, nz * d * area,
            d * d * area)


def add_quadric(a, b):
    return tuple(x + y for x, y in zip(a, b))


ZERO = (0.0,) * 10


def evaluate(q, p):
    x, y, z = p
    return (q[0] * x * x + 2 * q[1] * x * y + 2 * q[2] * x * z + 2 * q[3] * x
            + q[4] * y * y + 2 * q[5] * y * z + 2 * q[6] * y
            + q[7] * z * z + 2 * q[8] * z + q[9])


def face_normal(p0, p1, p2):
    ux, uy, uz = p1[0] - p0[0], p1[1] - p0[1], p1[2] - p0[2]
    vx, vy, vz = p2[0] - p0[0], p2[1] - p0[1], p2[2] - p0[2]
    nx = uy * vz - uz * vy
    ny = uz * vx - ux * vz
    nz = ux * vy - uy * vx
    length = math.sqrt(nx * nx + ny * ny + nz * nz)
    if length <= 1e-12:
        return None
    return (nx / length, ny / length, nz / length)


def simplify_triangles(positions, tris, target_triangles,
                       min_cos=0.15, max_edge_length=None):
    """把三角网格减到 `target_triangles` 个三角以内。

    positions: {gid: [x,y,z]}，tris: [(g0,g1,g2,uv0,uv1,uv2)]。
    返回 (positions, tris)，gid 已重排为 0..n-1。
    """
    pos = {g: list(p) for g, p in positions.items()}
    quads = {g: ZERO for g in pos}
    faces = []
    vert_faces = {g: set() for g in pos}
    for tri in tris:
        g0, g1, g2 = tri[0], tri[1], tri[2]
        p0, p1, p2 = pos[g0], pos[g1], pos[g2]
        nx, ny, nz = (p1[0] - p0[0], p1[1] - p0[1], p1[2] - p0[2])
        ax, ay, az = (p2[0] - p0[0], p2[1] - p0[1], p2[2] - p0[2])
        cx, cy, cz = ny * az - nz * ay, nz * ax - nx * az, nx * ay - ny * ax
        area = 0.5 * math.sqrt(cx * cx + cy * cy + cz * cz)
        if area <= 1e-12:
            continue
        index = len(faces)
        faces.append([tri[0], tri[1], tri[2], tri[3], tri[4], tri[5], True])
        for g in (g0, g1, g2):
            vert_faces[g].add(index)
        q = plane_quadric(p0, p1, p2, area)
        if q is not None:
            for g in (g0, g1, g2):
                quads[g] = add_quadric(quads[g], q)
    alive_pos = {g: p for g, p in pos.items()}
    version = {g: 0 for g in pos}

    def neighbors(g):
        out = set()
        for fi in vert_faces[g]:
            f = faces[fi]
            if not f[6]:
                continue
            for h in (f[0], f[1], f[2]):
                if h != g:
                    out.add(h)
        return out

    def collapse_cost(u, v):
        """把 u 合并进 v（v 的位置不动）的几何误差。"""
        q = add_quadric(quads[u], quads[v])
        p = alive_pos[v]
        cost = evaluate(q, p)
        if max_edge_length is not None:
            edge = math.dist(alive_pos[u], alive_pos[v])
            if edge > max_edge_length:
                return math.inf
        return max(cost, 0.0) + math.dist(alive_pos[u], alive_pos[v]) * 1e-6

    heap = []
    seen_edges = set()
    for g, p in pos.items():
        for fi in vert_faces[g]:
            f = faces[fi]
            for h in (f[0], f[1], f[2]):
                if h == g:
                    continue
                key = (min(g, h), max(g, h))
                if key in seen_edges:
                    continue
                seen_edges.add(key)
                for src, dst in ((key[0], key[1]), (key[1], key[0])):
                    cost = collapse_cost(src, dst)
                    if math.isfinite(cost):
                        heapq.heappush(heap, (cost, src, dst, version[src], version[dst]))

    triangle_count = sum(1 for f in faces if f[6])
    while heap and triangle_count > target_triangles:
        cost, u, v, vu, vv = heapq.heappop(heap)
        if u not in alive_pos or v not in alive_pos:
            continue
        if version[u] != vu or version[v] != vv:
            continue
        shared = [fi for fi in vert_faces[u] & vert_faces[v] if faces[fi][6]]
        if not shared:
            continue
        if len(shared) > 2:
            continue
        # 折叠后 u 和 v 的公共邻居不能超过 2 个，否则会产生非流形边
        common = neighbors(u) & neighbors(v)
        if len(common) > 2:
            continue
        # 检查与 u 相连、不同时含 v 的面在折叠后不翻面、不退化
        ok = True
        for fi in vert_faces[u]:
            f = faces[fi]
            if not f[6] or fi in shared:
                continue
            corner = f.index(u)
            others = [f[(corner + 1) % 3], f[(corner + 2) % 3]]
            if v in others:
                ok = False
                break
            old_n = face_normal(alive_pos[f[0]], alive_pos[f[1]], alive_pos[f[2]])
            new_pts = [alive_pos[v] if g == u else alive_pos[g] for g in f[:3]]
            new_n = face_normal(new_pts[0], new_pts[1], new_pts[2])
            if old_n is None or new_n is None:
                ok = False
                break
            if old_n[0] * new_n[0] + old_n[1] * new_n[1] + old_n[2] * new_n[2] < min_cos:
                ok = False
                break
            # 新三角不能退化成面积 0
            if math.dist(new_pts[0], new_pts[1]) < 1e-9 or \
                    math.dist(new_pts[1], new_pts[2]) < 1e-9 or \
                    math.dist(new_pts[0], new_pts[2]) < 1e-9:
                ok = False
                break
        if not ok:
            continue
        # 执行折叠：删掉公共面（折叠后它们退化成一条线），u 的其余面改用 v
        for fi in shared:
            faces[fi][6] = False
        triangle_count -= len(shared)
        for fi in list(vert_faces[u]):
            f = faces[fi]
            if not f[6]:
                continue
            f[f.index(u)] = v
            vert_faces[v].add(fi)
        # 合并顶点
        quads[v] = add_quadric(quads[v], quads[u])
        del alive_pos[u]
        vert_faces[u] = set()
        version[v] += 1
        version[u] += 1
        # 重新给 v 的邻边推入堆
        for w in neighbors(v):
            for src, dst in ((v, w), (w, v)):
                c = collapse_cost(src, dst)
                if math.isfinite(c):
                    heapq.heappush(heap, (c, src, dst, version[src], version[dst]))

    # 汇总结果并重排顶点编号
    remap = {}
    out_pos = {}
    out_tris = []
    for f in faces:
        if not f[6]:
            continue
        tri = []
        for g in f[:3]:
            if g not in remap:
                remap[g] = len(remap)
                out_pos[remap[g]] = alive_pos[g]
            tri.append(remap[g])
        out_tris.append((tri[0], tri[1], tri[2], f[3], f[4], f[5]))
    return out_pos, out_tris
