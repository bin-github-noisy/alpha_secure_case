"""算一遍每件胸挂穿在玩家躯干上的实际落点（方块单位，躯干 y 0=肩 0.75=腰，z -0.125=胸面 +0.125=背面）。"""
import json
from pathlib import Path

BACK_Z = 0.140625
DATA = Path("src/main/resources/data/alpha_secure_case/chest_rig")
MODELS = Path("src/main/resources/assets/alpha_secure_case/models/item")


def bbox(path):
    d = json.loads(path.read_text(encoding="utf-8"))
    xs, ys, zs = [], [], []
    for q in d["quads"]:
        for i in range(4):
            xs.append(q[i * 5] / 16.0)
            ys.append(q[i * 5 + 1] / 16.0)
            zs.append(q[i * 5 + 2] / 16.0)
    return min(xs), max(xs), min(ys), max(ys), min(zs), max(zs)


for cfg in sorted(DATA.glob("*.json")):
    d = json.loads(cfg.read_text(encoding="utf-8"))
    m = d.get("mount", {})
    scale = m.get("scale", 0.75)
    cx = m.get("center_x", 0.0)
    cy = m.get("center_y", 0.375)
    model = MODELS / (d.get("model", cfg.stem) + ".json") if (MODELS / (d.get("model", cfg.stem) + ".json")).exists() else MODELS / (cfg.stem + ".json")
    x0, x1, y0, y1, z0, z1 = bbox(model)
    # 模型以 0..1 为中心原点（NO_TRANSFORM 减 0.5）；绕 Z 转 180 度：x、y 取反，z 不变
    if "center_z" in m:
        cz = m["center_z"]
        how = "fixed center_z"
    elif "anchor_z" in m:
        cz = BACK_Z - m["anchor_z"] * scale
        how = f"anchor_z={m['anchor_z']}"
    else:
        cz = BACK_Z - (z1 - 0.5) * scale
        how = "auto back"
    # body 空间：z 直接用；y = cy - (模型 y-0.5)*scale（180 度绕 z 翻转 y）
    front = cz + (z0 - 0.5) * scale
    back = cz + (z1 - 0.5) * scale
    top = cy - (y1 - 0.5) * scale
    bottom = cy - (y0 - 0.5) * scale
    left = cx - (x1 - 0.5) * scale
    right = cx + (x0 - 0.5) * scale
    print(f"{cfg.stem:22s} scale={scale:<5} {how:22s} "
          f"胸面前方={-front:+.3f}（>+0.015 才算露出） 背面={back:+.3f} "
          f"竖直={top:+.3f}~{bottom:+.3f} 横向={left:+.3f}~{right:+.3f} 厚度={(back-front):.3f} 高={(bottom-top):.3f}")
