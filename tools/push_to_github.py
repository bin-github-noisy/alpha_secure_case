#!/usr/bin/env python3
"""把工程源码同步到 https://github.com/bin-github-noisy/alpha_secure_case （main 分支）。

做法：在临时目录 /tmp/ghpush 里建一个干净的提交（只含源码、资源、tools、previews 和
构建文件，不含平台脚手架与构建产物），再用 git push 推上去。不碰本工程的 .git 历史。

用法:
    python3 tools/push_to_github.py            # 同步并覆盖远端 main
    python3 tools/push_to_github.py --dry-run   # 只列出会同步的文件
    python3 tools/push_to_github.py --list-remote  # 用 API 查看远端 main 的文件数
"""
import argparse
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.request

OWNER = "bin-github-noisy"
REPO = "alpha_secure_case"
BRANCH = "main"
TMP_REPO = "/tmp/ghpush"
MSG = "同步 alpha_secure_case 工程源码"

INCLUDE_PREFIX = ("src/", "tools/", "previews/")
INCLUDE_EXACT = {
    ".gitignore",
    "LICENSE",
    "README.md",
    "build.gradle",
    "gradle.properties",
    "settings.gradle",
}
SKIP = re.compile(
    r"(^|/)(\.blockforge-|TARGET\.md|MINECRAFT_DEVKIT\.md|devkit-examples/|"
    r"\.automods/|\.tmp_javap/|dist/|build/|\.git/)"
)


def run(cmd, cwd=None, check=True):
    return subprocess.run(cmd, cwd=cwd, text=True, check=check,
                          capture_output=True)


def project_files(root):
    # 已跟踪的文件 + 新增但还没提交的文件（新写的源码也要同步上去）
    tracked = run(["git", "ls-files", "-z"], cwd=root).stdout.split("\0")
    untracked = run(["git", "ls-files", "--others", "--exclude-standard", "-z"],
                    cwd=root).stdout.split("\0")
    out = sorted({f for f in tracked + untracked if f})
    sel = [f for f in out
           if not SKIP.search(f)
           and (f in INCLUDE_EXACT or f.startswith(INCLUDE_PREFIX))]
    return sel


def remote_url(root):
    url = run(["git", "config", "--get", "remote.origin.url"], cwd=root).stdout.strip()
    if not url:
        sys.exit("工程里找不到 remote.origin.url")
    return url


def find_token(url):
    m = re.search(r"https://[^:/@]+:([^@]+)@", url)
    return m.group(1) if m else None


def list_remote(token):
    req = urllib.request.Request(
        f"https://api.github.com/repos/{OWNER}/{REPO}/git/trees/{BRANCH}?recursive=1")
    req.add_header("Authorization", f"Bearer {token}")
    req.add_header("Accept", "application/vnd.github+json")
    with urllib.request.urlopen(req, timeout=60) as r:
        data = json.load(r)
    blobs = [e for e in data["tree"] if e["type"] == "blob"]
    print(f"远端 {OWNER}/{REPO}@{BRANCH}: {len(blobs)} 个文件")
    return blobs


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--list-remote", action="store_true")
    ap.add_argument("--message", default=MSG)
    args = ap.parse_args()

    root = run(["git", "rev-parse", "--show-toplevel"]).stdout.strip() or os.getcwd()
    files = project_files(root)
    total = sum(os.path.getsize(os.path.join(root, f)) for f in files)
    print(f"待同步 {len(files)} 个文件，合计 {total / 1048576:.2f} MB")

    if args.dry_run:
        for f in files:
            print("  ", f)
        return

    url = remote_url(root)
    token = find_token(url)

    if args.list_remote:
        list_remote(token)
        return

    if os.path.isdir(TMP_REPO):
        shutil.rmtree(TMP_REPO)
    os.makedirs(TMP_REPO)
    for f in files:
        src = os.path.join(root, f)
        dst = os.path.join(TMP_REPO, f)
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        shutil.copy2(src, dst)

    steps = [
        ["git", "init", "-q", "-b", BRANCH, "."],
        ["git", "config", "user.name", "bin-github-noisy"],
        ["git", "config", "user.email", "bin-github-noisy@users.noreply.github.com"],
        ["git", "add", "-A"],
        ["git", "commit", "-q", "-m", args.message],
    ]
    for s in steps:
        run(s, cwd=TMP_REPO)

    push = run(["git", "-c", "http.postBuffer=157286400", "push", "--force",
                url, f"HEAD:refs/heads/{BRANCH}"], cwd=TMP_REPO, check=False)
    tail = (push.stdout + push.stderr)
    tail = re.sub(r"://[^@]*@", "://***@", tail).strip()
    print(tail)
    if push.returncode != 0:
        sys.exit("推送失败")
    print("同步完成:", f"https://github.com/{OWNER}/{REPO}")
    if token:
        try:
            list_remote(token)
        except Exception as e:
            print("校验跳过:", e)


if __name__ == "__main__":
    main()
