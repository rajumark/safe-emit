#!/usr/bin/env python3
"""A syntactic baseline, standing in for an AST lint rule (Detekt/ktlint style).

It flags emit(/emitAll( calls that sit lexically inside the braces of withContext/launch/async/runBlocking/
collectLatest, and emit( calls inside a try block that has a catch clause. No types, no resolution, no
interprocedural reasoning. Usage: lexical_baseline.py <testData dir>
"""
import re, sys, pathlib

SWITCH = re.compile(r'\b(withContext|launch|async|runBlocking|collectLatest|Dispatchers\.\w+)\s*(\([^{}]*\))?\s*\{')
EMIT = re.compile(r'\b(emit|emitAll)\s*\(')
IDS = ("FLOW_EMIT_CONTEXT_VIOLATION", "FLOW_EMIT_FROM_OTHER_COROUTINE", "FLOW_EMIT_AFTER_CAUGHT_EMISSION", "FLOW_EXCEPTION_TRANSPARENCY")

def strip_comments(src):
    return re.sub(r'//[^\n]*', lambda m: ' ' * len(m.group(0)), src)

def block_end(src, open_idx):
    depth = 0
    for i in range(open_idx, len(src)):
        if src[i] == '{': depth += 1
        elif src[i] == '}':
            depth -= 1
            if depth == 0: return i
    return len(src)

def flagged_lines(src):
    code = strip_comments(src)
    ranges = []
    for m in SWITCH.finditer(code):
        ranges.append((m.end() - 1, block_end(code, m.end() - 1)))
    for m in re.finditer(r'\btry\s*\{', code):
        start = m.end() - 1; end = block_end(code, start)
        if re.match(r'\s*catch\b', code[end + 1:]): ranges.append((start, end))
    lines = set()
    for m in EMIT.finditer(code):
        if any(a < m.start() < b for a, b in ranges):
            lines.add(code.count('\n', 0, m.start()) + 1)
    return lines

def main(root):
    tp = fp = fn = 0
    rows = []
    for f in sorted(pathlib.Path(root).rglob('*.kt')):
        src = f.read_text()
        bugs = {i + 1 for i, l in enumerate(src.splitlines())
                if any(f'// expect: {x}' in l or f'// known-miss: {x}' in l for x in IDS)}
        got = flagged_lines(src)
        tp += len(bugs & got); fp += len(got - bugs); fn += len(bugs - got)
        rows.append((str(f.relative_to(root)), len(bugs & got), len(got - bugs), len(bugs - got)))
    for r in rows:
        if r[2] or r[3]: print(f"{r[0]}: caught={r[1]} false_alarms={r[2]} missed={r[3]}")
    prec = tp / (tp + fp) if tp + fp else 0; rec = tp / (tp + fn) if tp + fn else 0
    print(f"baseline: caught={tp} false_alarms={fp} missed={fn} precision={prec:.1%} recall={rec:.1%}")

if __name__ == '__main__':
    main(sys.argv[1])
