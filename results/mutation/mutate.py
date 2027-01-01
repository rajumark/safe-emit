#!/usr/bin/env python3
"""Plant Flow contract violations into copies of the corpus's main sources.

Usage: mutate.py <corpus> <out> <op>   op in: context, coroutine, transparency
Each statement-level `emit(X)` on its own line is rewritten on the same line (so line numbers stay the same):
  context       -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { emit(X) }
  coroutine     -> kotlinx.coroutines.runBlocking { emit(X) }
  transparency  -> try { emit(X) } catch (e: Exception) { emit(X) }
Writes <out>/<repo>/... and <out>/sites.tsv (repo, file, line).
"""
import os, re, sys, shutil
EXCLUDED = re.compile(r"(^|/)(build|buildSrc|build-logic|\.git|test|tests|testing|testFixtures|test-?utils?|test-fixtures|[A-Za-z]+Test|benchmarks?)(/|$)")
LINE = re.compile(r"^(\s*)emit\((.*)\)\s*$")

def balanced(s):
    d = 0; q = None
    for ch in s:
        if q:
            if ch == q: q = None
            continue
        if ch in "\"'": q = ch
        elif ch == "(": d += 1
        elif ch == ")":
            d -= 1
            if d < 0: return False
    return d == 0 and q is None

def rewrite(op, ind, x):
    if op == "context": return f"{ind}kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {{ emit({x}) }}"
    if op == "coroutine": return f"{ind}kotlinx.coroutines.runBlocking {{ emit({x}) }}"
    if op == "transparency": return f"{ind}try {{ emit({x}) }} catch (e: Exception) {{ emit({x}) }}"
    raise SystemExit("bad op")

corpus, out, op = sys.argv[1:4]
if os.path.exists(out): shutil.rmtree(out)
sites = []
for repo in sorted(os.listdir(corpus)):
    rdir = os.path.join(corpus, repo)
    if not os.path.isdir(rdir): continue
    for root, dirs, files in os.walk(rdir):
        rel = os.path.relpath(root, rdir).replace("\\", "/")
        if rel != "." and EXCLUDED.search(rel + "/"):
            dirs[:] = []; continue
        for f in files:
            if not f.endswith(".kt"): continue
            src = os.path.join(root, f)
            relf = os.path.normpath(os.path.join(rel, f))
            try: text = open(src, encoding="utf-8").read()
            except Exception: continue
            lines = text.split("\n"); changed = False
            for i, l in enumerate(lines):
                m = LINE.match(l)
                if not m or "//" in m.group(2) or not balanced(m.group(2)): continue
                nxt = lines[i + 1].lstrip() if i + 1 < len(lines) else ""
                if nxt.startswith(".") or nxt.startswith("?."): continue
                lines[i] = rewrite(op, m.group(1), m.group(2)); changed = True
                sites.append((repo, relf, i + 1))
            dst = os.path.join(out, repo, relf)
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            open(dst, "w", encoding="utf-8").write("\n".join(lines))
with open(os.path.join(out, "sites.tsv"), "w") as fh:
    for s in sites: fh.write("\t".join(map(str, s)) + "\n")
print(op, len(sites), "sites in", len({s[0] for s in sites}), "repos")
