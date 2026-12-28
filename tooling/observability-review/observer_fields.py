#!/usr/bin/env python3
"""Observer fields: every Observer.forClass(...) made in a method.

Step 0  refresh the engine's model of the checkout, when it is stale or missing.
Step 1  list every call in a method, or in a constructor that does not keep the result in a field.
          OBSERVER_MADE_IN_A_METHOD
        The recipe ObserverFieldStaticFinal checks the fields themselves.
With --base, only the findings in methods the checkout changed since that commit are reported, uncommitted and
untracked files included.
        Rules: docs/observability-standards.md

The findings go to stdout as JSON, the same for the same code; timings go to stderr.
"""
from collections import Counter

from kaname import in_scope, OBSERVER, run, syntax, test_classes

CREATE = 'forClass'


def within(n):
    yield n
    for c in n['children']:
        yield from within(c)


def creates(n):
    called = n['children'][0] if n['kind'] == 'MethodInvocation' else None
    called = called['children'][-1] if called and called['kind'] == 'FieldAccess' else called
    return bool(called) and called.get('methodOwnerFqn') == OBSERVER and called.get('methodName') == CREATE


def fills_a_field(tree, line):
    """Whether the call on the line is, as it is, what a field is set to."""
    return any(n['kind'] == 'Assignment' and creates(n['children'][-1]) and n['line'] <= line <= n['lastLine'] and
               any('fieldName' in x for x in within(n['children'][0])) for n in within(tree))


def observer_fields(engine):
    """Step 1."""
    tests, made, findings = test_classes(engine), 0, []
    for path, module, line, c in engine.sites('jvm_find_method', ownerFqn=OBSERVER, methodName=CREATE):
        if c.get('role') == 'declaration' or c.get('position') == 'import' or not in_scope(module, path, tests):
            continue
        made += 1
        owner, member = c.get('enclosingClassFqn') or path, (c.get('enclosingMemberSig') or '').split('(')[0]
        row = {'module': module, 'file': f'{module}/src/main/java/{path.replace(".", "/")}.java', 'owner': owner,
               'member': f'{owner.rsplit(".", 1)[-1]}#{member}', 'line': line}
        if not member:  # a field
            continue
        constructor = member == owner.rsplit('.', 1)[-1]
        if not constructor or not fills_a_field(syntax(engine, {**row, 'method': '<init>'}), line):
            findings.append({'rule': 'OBSERVER_MADE_IN_A_METHOD', **row})
    findings.sort(key=lambda r: (r['file'], r['line']))
    return {'counts': {'observers': made, **Counter(r['rule'] for r in findings)}, 'found': findings}


def look(engine, step):
    return {'observerFields': step('step 1', observer_fields)['found']}


if __name__ == '__main__':
    run(__doc__, look)
