#!/usr/bin/env python3
"""Score the mutation runs: which planted violations did Safe Emit report at the planted line?"""
import re, sys, collections
RULE = {"context": "FLOW_EMIT_CONTEXT_VIOLATION", "coroutine": "FLOW_EMIT_FROM_OTHER_COROUTINE",
        "transparency": "FLOW_EMIT_AFTER_CAUGHT_EMISSION"}
HEAD = re.compile(r"^### (\S+) — (.+):(\d+) \[(\w+)\]")
rep = sys.argv[1]  # usage: score.py <corpus report dir> <mutated corpora dir>
for op in ["context", "coroutine", "transparency"]:
    sites = [tuple(l.rstrip("\n").split("\t")) for l in open(f"{sys.argv[2]}/{op}/sites.tsv")]
    found = collections.defaultdict(set)
    try:
        for l in open(f"{rep}/corpus-findings-mut-{op}.md"):
            m = HEAD.match(l)
            if m: found[(m.group(1), m.group(2), m.group(3))].add(m.group(4))
    except FileNotFoundError:
        print(op, "not run yet"); continue
    hit = [s for s in sites if RULE[op] in found.get(s, set())]
    other = [s for s in sites if s in found and RULE[op] not in found[s]]
    miss = [s for s in sites if s not in found]
    siteset = set(sites)
    extra = [k for k in found if k not in siteset]
    per = collections.Counter(s[0] for s in sites); perhit = collections.Counter(s[0] for s in hit)
    print(f"{op}: sites={len(sites)} detected={len(hit)} ({100*len(hit)/len(sites):.1f}%) other-rule={len(other)} missed={len(miss)} reports-elsewhere={len(extra)}")
    with open(f"missed-{op}.tsv", "w") as fh:
        for s in miss: fh.write("\t".join(s) + "\n")
    with open(f"perrepo-{op}.tsv", "w") as fh:
        for r in sorted(per): fh.write(f"{r}\t{per[r]}\t{perhit[r]}\n")
