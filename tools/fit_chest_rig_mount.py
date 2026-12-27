"""算胸挂在躯干上的「贴体」摆放：给定目标占用深度，看每件胸挂压缩前后的落点。

约定（与 ChestRigRenderLayer 一致）：
  模型存成 0..1（最长边=1 方块、几何中心在 0.5），提交前 NO_TRANSFORM 已减 0.5 居中；
  body 空间 z 负为胸前、正为背，躯干占 -0.125..+0.125，衣服外沿 BACK_Z=0.140625。
  当前规则：把 mount.anchor_z（模型最靠后的点，居中坐标）放到 BACK_Z。
"""
import json
from pathlib import Path

BACK_Z = 0.140625
TORSO = 0.125
DATA = Path("src/main/resources/data/alpha_secure_case/chest_rig")
MODELS = Path("src/main/resources/assets/alpha_secure_case/models/item")


def quads(name):
    d = json.loads((MODELS / f"{name}.json").read_text(encoding="utf-8"))
    out = []
    for q in d["quads"]:
        p = [(q[i * 5] / 16, q[i * 5 + 1] / 16, q[i * 5 + 2] / 16) for i in range(4)]
        out.append(p)
    return out


def zrange(qs):
    zs = [c for _, _, c in (p for q in qs for p in q)]
    return min(zs), max(zs)


def cavity(qs, N=40):
    """在躯干正中通道里找最长的一段空腔（模型留给身体的位置）。"""
    band = []
    for q in qs:
        xs = [a for a, _, _ in q]; ys = [b for _, b, _ in q]; zs = [c for _, _, c in q]
        cx = sum(xs) / 4; cy = sum(ys) / 4
        if abs(cx - 0.5) < 0.2 and 0.25 < cy < 0.85:
            band.append((min(zs), max(zs)))
    if not band:
        return None
    zmin, zmax = zrange(qs)
    prof = []
    for k in range(N):
        lo = zmin + (zmax - zmin) * k / N
        hi = lo + (zmax - zmin) / N
        prof.append(sum(1 for a, b in band if a < hi and b > lo))
    thr = max(2, max(prof) * 0.08)
    best = (0, 0, 0); run = None
    for k in range(N + 1):
        if k < N and prof[k] <= thr:
            if run is None:
                run = k
        else:
            if run is not None:
                if k - run > best[0]:
                    best = (k - run, run, k)
                run = None
    return (zmin + (zmax - zmin) * best[1] / N, zmin + (zmax - zmin) * best[2] / N)


for cfg in sorted(DATA.glob("*.json")):
    d = json.loads(cfg.read_text(encoding="utf-8"))
    m = d.get("mount", {})
    scale = m.get("scale", 0.75)
    qs = quads(cfg.stem)
    zmin, zmax = zrange(qs)
    anchor = m.get("anchor_z")
    back = anchor if anchor is not None else zmax - 0.5
    front = zmin - 0.5
    natural = (back - front) * scale
    cav = cavity(qs)
    print(f"\n{cfg.stem:20s} scale={scale} anchor_z={anchor} 自然深度={natural:.3f}  "
          f"前片最外={front * scale:+.3f} 后片最外={back * scale:+.3f}（相对模型中心）")
    if cav:
        print(f"  躯干空腔 raw {cav[0]:.3f}..{cav[1]:.3f} → 居中 {(cav[0]-0.5):+.3f}..{(cav[1]-0.5):+.3f}"
              f"  空腔厚={(cav[1]-cav[0]) * scale:.3f} 方块（躯干 0.250）")
    for depth in (0.34, 0.39, 0.44):
        q = min(1.0, depth / natural)
        cz = BACK_Z - back * scale * q
        fo = cz + front * scale * q
        if cav:
            ic = cz + (cav[0] - 0.5) * scale * q
            oc = cz + (cav[1] - 0.5) * scale * q
        else:
            ic = oc = float("nan")
        print(f"  深度{depth}: q={q:.3f} 前片外露={-fo - TORSO:+.3f}方块({(-fo-TORSO)*16:+.1f}px) "
              f"后片外露={oc if False else (BACK_Z and 0)} 空腔={ic:+.3f}..{oc:+.3f} "
              f"前隙={ic + TORSO:+.3f} 后隙={TORSO - oc:+.3f}")
