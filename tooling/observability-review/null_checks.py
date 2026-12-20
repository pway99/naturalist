#!/usr/bin/env python3
"""Null checks: every Objects.requireNonNull(...), which records nothing.

Step 0  refresh the engine's model of the checkout, when it is stale or missing.
Step 1  list every call. Each finding carries one rule:
          NULL_CHECK_AT_STARTUP    in the constructor of a class that only Spring, or code Spring runs to start the app,
                                   creates: remove it, since Spring names a missing bean itself and does not start
          NULL_CHECK_NOT_OBSERVED  anywhere else: observe the value instead, in arguments(...) or state(...)
        with the code it checks in checks.
With --base, only the findings in methods the checkout changed since that commit are reported, uncommitted and
untracked files included.
        Rules: docs/observability-standards-next.md

The findings go to stdout as JSON, the same for the same code; timings go to stderr.
"""
import re
from collections import Counter

from kaname import in_scope, run, Startup, test_classes

CHECK = 'requireNonNull'


def checked(root, file, line, column):
    """The first argument of the call that starts on the line."""
    with open(f'{root}/{file}') as source:
        text = ''.join(source.readlines()[line - 1:line + 4])
    at = text.index(CHECK, max(column - 1 - len('Objects.'), 0)) + len(CHECK) + 1
    depth, end = 0, at
    while depth or text[end] not in ',)':
        depth += (text[end] in '([{') - (text[end] in ')]}')
        end += 1
    return re.sub(r'\s+', ' ', text[at:end]).strip()


def null_checks(engine):
    """Step 1."""
    tests, startup, findings = test_classes(engine), Startup(engine), []
    for path, module, line, c in engine.sites('jvm_find_method', ownerFqn='java.util.Objects', methodName=CHECK):
        if c.get('position') == 'import' or not in_scope(module, path, tests):
            continue
        owner, member = c.get('enclosingClassFqn') or path, (c.get('enclosingMemberSig') or '').split('(')[0]
        file = f'{module}/src/main/java/{path.replace(".", "/")}.java'
        constructor = member in ('<init>', owner.rsplit('.', 1)[-1])
        wired = constructor and startup.runs(module, owner, member)
        findings.append({'rule': 'NULL_CHECK_AT_STARTUP' if wired else 'NULL_CHECK_NOT_OBSERVED', 'module': module, 'file': file,
                         'member': f'{owner.rsplit(".", 1)[-1]}#{member}', 'line': line, 'column': c['column'],
                         'checks': checked(engine.root, file, line, c['column'])})
    findings.sort(key=lambda r: (r['rule'], r['file'], r['line'], r['column']))
    return {'counts': {'classes': len({(r['file'], r['member']) for r in findings}), **Counter(r['rule'] for r in findings)}, 'found': findings}


def look(engine, step):
    return {'nullChecks': step('step 1', null_checks)['found']}


if __name__ == '__main__':
    run(__doc__, look)
