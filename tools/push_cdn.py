#!/usr/bin/env python3
"""把编译好的 jar 推到 GitHub 并给出 CDN（jsDelivr）下载地址。

做法：在 /tmp/cdnpush 里建一个只含 jar 的孤立分支 `dist`（外加同名 tag），
push 到远端（force）。这样和源码同步脚本（只覆盖 main）互不干扰。

用法:
    python3 tools/push_cdn.py              # 推送最新 jar 并校验 CDN 链接
    python3 tools/push_cdn.py --dry-run    # 只打印将要推送的文件与链接
    python3 tools/push_cdn.py --verify-only TAG  # 只校验某个版本链接
"""
import argparse
import glob
import os
import re
import shutil
import subprocess
import sys
import urllib.request

OWNER = "bin-github-noisy"
REPO = "alpha_secure_case"
BRANCH = "dist"
TMP_REPO = "/tmp/cdnpush"

CDN_GH = f"https://cdn.jsdelivr.net/gh/{OWNER}/{REPO}"
RAW_GH = f"https://raw.githubusercontent.com/{OWNER}/{REPO}"
PAGE_GH = f"https://github.com/{OWNER}/{REPO}"


def run(cmd, cwd=None, check=True):
    return subprocess.run(cmd, cwd=cwd, text=True, check=check,
                          capture_output=True)


def latest_jar(root):
    jars = [p for p in glob.glob(os.path.join(root, "build/libs/*.jar"))
            if not p.endswith("-sources.jar")]
    if not jars:
        sys.exit("build/libs 里没有 jar，先编译")
    return max(jars, key=os.path.getmtime)


def remote_url(root):
    url = run(["git", "config", "--get", "remote.origin.url"], cwd=root).stdout.strip()
    if not url:
        sys.exit("工程里找不到 remote.origin.url")
    return url


def tag_of(jar_path):
    m = re.search(r"-r(\d+)\.jar$", jar_path)
    return f"r{m.group(1)}" if m else "latest"


def mask(text):
    return re.sub(r"://[^@]*@", "://***@", text)


def verify(url, expect_size):
    req = urllib.request.Request(url, headers={"User-Agent": "curl/8"})
    try:
        with urllib.request.urlopen(req, timeout=180) as r:
            data = r.read()
        ok = len(data) == expect_size
        print(f"[{'OK' if ok else '大小不符'}] {url} -> {len(data)} bytes")
        return ok
    except Exception as e:
        print(f"[失败] {url} -> {e}")
        return False


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--verify-only", metavar="TAG")
    args = ap.parse_args()

    root = run(["git", "rev-parse", "--show-toplevel"]).stdout.strip() or os.getcwd()
    jar = latest_jar(root)
    name = os.path.basename(jar)
    size = os.path.getsize(jar)
    tag = tag_of(jar)
    print(f"jar: {name}  {size / 1048576:.2f} MB  tag={tag}")

    if args.verify_only:
        verify(f"{CDN_GH}@{args.verify_only}/{name}", size)
        return

    links = [
        f"{CDN_GH}@{tag}/{name}",
        f"{CDN_GH}@{BRANCH}/{name}",
        f"{RAW_GH}/{BRANCH}/{name}",
        f"{PAGE_GH}/tree/{BRANCH}",
    ]
    if args.dry_run:
        for f in (name, "version.json"):
            print("  推送:", BRANCH, "/", f)
        for l in links:
            print("  链接:", l)
        return

    url = remote_url(root)

    if os.path.isdir(TMP_REPO):
        shutil.rmtree(TMP_REPO)
    os.makedirs(TMP_REPO)
    shutil.copy2(jar, os.path.join(TMP_REPO, name))
    # 版本说明文件，方便直接看最新版本与下载地址
    with open(os.path.join(TMP_REPO, "version.json"), "w") as f:
        f.write("{\n")
        f.write(f'  "version": "{tag}",\n')
        f.write(f'  "file": "{name}",\n')
        f.write(f'  "size": {size},\n')
        f.write(f'  "cdn": "{CDN_GH}@{tag}/{name}"\n')
        f.write("}\n")
    with open(os.path.join(TMP_REPO, "README.md"), "w") as f:
        f.write("# alpha_secure_case 模组下载（dist 分支）\n\n")
        f.write(f"最新版本：{tag}\n\n")
        f.write(f"- CDN（jsDelivr）：<{CDN_GH}@{tag}/{name}>\n")
        f.write(f"- 镜像（分支最新）：<{CDN_GH}@{BRANCH}/{name}>\n")
        f.write(f"- 原始文件：<{RAW_GH}/{BRANCH}/{name}>\n\n")
        f.write("下载后放进 `.minecraft/mods/` 即可。\n")

    steps = [
        ["git", "init", "-q", "-b", BRANCH, "."],
        ["git", "config", "user.name", "bin-github-noisy"],
        ["git", "config", "user.email", "bin-github-noisy@users.noreply.github.com"],
        ["git", "add", "-A"],
        ["git", "commit", "-q", "-m", f"模组构建 {tag}"],
    ]
    for s in steps:
        run(s, cwd=TMP_REPO)

    push = run(["git", "-c", "http.postBuffer=157286400", "-c", "http.version=HTTP/1.1",
                "push", "--force", url,
                f"HEAD:refs/heads/{BRANCH}",
                f"HEAD:refs/tags/{tag}"], cwd=TMP_REPO, check=False)
    tail = mask(push.stdout + push.stderr).strip()
    print(tail[-3000:])
    if push.returncode != 0:
        sys.exit("推送失败")

    print("\nCDN 下载地址：")
    for l in links:
        print("  ", l)
    print("\n校验 jsDelivr（首次缓存可能要等一会儿）：")
    verify(f"{CDN_GH}@{tag}/{name}", size)


if __name__ == "__main__":
    main()
