#!/usr/bin/env python3
"""Invariant definitions: whether a record declares what makes it valid, which every check of the whole relies on.

Step 0  refresh the engine's model of the checkout, when it is stale or missing.
Step 1  list every record that declares no invariants, because it is of no framework kind. A named value is of one:
        it says by isValid() whether it is valid.
          NO_INVARIANTS  a record of a console module is left out, since no other module can see it, and so is a private
                         one, since only its own class can
Step 2  among the others, list every part that the record's invariants never read. A primitive boolean is left out: it
        cannot be missing, and neither of its values is wrong. So is a part that may be null and is text or an enum
        constant: any text is fine as a note, and there is no wrong constant.
          PART_NOT_COVERED
Step 3  among the parts they read, list those of a framework kind, or holding one, that no constraint asks whether it is
        valid.
          PART_CONSTRAINT_TOO_WEAK  with the constraints that read it in checkedWith
With --base, only the findings in records the checkout changed since that commit are reported, uncommitted and
untracked files included.
        Rules: docs/observability-standards.md

The findings go to stdout as JSON, the same for the same code; timings go to stderr.
"""
import re
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor

from kaname import AT_ONCE, CHECKED_BY, CHECKS_ELEMENTS, in_scope, kinds_and_constraints, listed, run, test_classes

OBSERVABLE, VIEWS = 'com.naturalist.observability.Observable', re.compile(r'.*-console$')
ASKS = set().union(*CHECKED_BY.values())


def bare(text):
    """Java source without its comments and strings."""
    return re.sub(r'"(?:\\.|[^"\\])*"|//[^\n]*|/\*.*?\*/', ' ', text, flags=re.S)


def calls(text):
    """(name, arguments) of every call, the nested ones too."""
    for m in re.finditer(r'\b(\w+)\(', text):
        depth, end = 1, m.end()
        while depth and end < len(text):
            depth += (text[end] == '(') - (text[end] == ')')
            end += 1
        yield m[1], text[m.end():end - 1]


def without_annotations(text):
    while m := re.search(r'@[\w.]+\s*', text):
        end, depth = m.end(), 0
        if text[end:end + 1] == '(':
            while True:
                depth += (text[end] == '(') - (text[end] == ')')
                end += 1
                if not depth:
                    break
        text = text[:m.start()] + text[end:]
    return text.strip()


class Types:
    """The records in scope, and what the invariants of each read."""

    def __init__(self, engine):
        self.engine, self.above, self.by_name = engine, defaultdict(list), defaultdict(set)
        tests, files = test_classes(engine), set()
        self.kinds, _ = kinds_and_constraints(engine)
        self.node = {n['fqn']: n for n in engine.graph()['nodes'] if n.get('declaredInSource') and n['language'] == 'java' and n['sourceSet'] == 'main'}
        for edge in engine.graph()['edges']:
            if edge['kind'] in ('extends', 'implements'):
                self.above[edge['source']].append(edge['target'])
        for n in self.node.values():
            self.by_name[n['simpleName']].add(n['fqn'])
        self.records = [n for n in self.node.values() if n['kind'] == 'record'
                        and in_scope(n['subprojectId'], n['sourcePath'][:-5].replace('/', '.'), tests)]
        self.observable = {n['fqn'] for n in self.records if OBSERVABLE in self.ancestors(n['fqn'])}
        for fqn in self.observable:
            files |= {self.file(f) for f in [fqn, *self.ancestors(fqn)] if f in self.node}
        files |= {self.file(n['fqn']) for n in self.records}
        self.types, self.source = {}, {}
        with ThreadPoolExecutor(AT_ONCE) as pool:
            for file, (outline, source) in zip(sorted(files), pool.map(self.read, sorted(files))):
                self.source[file] = source.split('\n')
                self.walk(outline['types'])
        self.inside_methods = sorted(n['fqn'] for n in self.records if n['fqn'] not in self.types)
        self.records = [n for n in self.records if n['fqn'] in self.types]
        self.observable &= set(self.types)

    def file(self, fqn):
        return f'{self.node[fqn]["subprojectId"]}/src/main/java/{self.node[fqn]["sourcePath"]}'

    def read(self, file):
        outline = self.engine.outline(path=file)
        last = max(t['endLine'] for t in outline['types'])
        return outline, self.engine.call('java_class_source', fqn=outline['types'][0]['fqn'], startLine=1, endLine=last)['source']

    def walk(self, types):
        for t in types:
            self.types[t['fqn']] = t
            self.walk(t.get('nestedTypes', []))

    def ancestors(self, fqn):
        found = []
        for a in self.above[fqn]:
            found += [a, *self.ancestors(a)]
        return found

    def invariants(self, fqn):
        """The code that says what the record's invariants read: its own method or the nearest one it inherits, and the
        methods of its own and of its supertypes that it calls."""
        line = [f for f in [fqn, *self.ancestors(fqn)] if f in self.types]
        members, text, read, names = defaultdict(list), '', set(), ['invariants']
        for f in line:
            for m in self.types[f]['members']:
                if m['kind'] == 'method' and not ('abstract' in m['signature'] or (f != fqn and m['name'] in members and m['name'] != 'invariants')):
                    members[m['name']].append((f, m))
        for name in names:
            if name in read:
                continue
            read.add(name)
            for f, m in members[name] if name != 'invariants' else members[name][:1]:
                code = bare('\n'.join(self.source[self.file(f)][m['startLine'] - 1:m['endLine']]))
                text += code
                names += [n for n in re.findall(r'\b(\w+)\(|::(\w+)', code) for n in n if n in members]
                if 'super.invariants' in code:
                    for g, s in members['invariants'][1:]:
                        text += bare('\n'.join(self.source[self.file(g)][s['startLine'] - 1:s['endLine']]))
        return text

    def kind(self, type_name, fqn):
        """The framework kind a type named in a record's header has, if every type of that name has the same."""
        found = {self.kinds.get(f) for f in self.by_name.get(type_name.split('.')[-1], ())}
        return found.pop() if len(found) == 1 else None

    def is_enum(self, type_name, fqn):
        """Whether a type named in a record's header is an enum of ours; one nested in the record goes before others."""
        simple = type_name.split('.')[-1]
        found = {f for f in self.by_name.get(simple, ()) if f == f'{fqn}.{simple}'} or self.by_name.get(simple, set())
        return bool(found) and all(self.node[f]['kind'] == 'enum' for f in found)

    def parts(self, fqn):
        """(name, type, whether it may be null) of each part, from the header's source: the outline runs its comments in."""
        t = self.types[fqn]
        code = bare('\n'.join(self.source[self.file(fqn)][t['startLine'] - 1:t['endLine']]))
        header = next(arguments for name, arguments in calls(re.sub(r'<[^()]*?>\s*\(', '(', code[code.index(f'record {t["name"]}'):])) if name == t['name'])
        for part in filter(None, listed(header)):
            words = without_annotations(part)
            type_name, name = words.rsplit(None, 1)
            yield name, re.sub(r'\s+', ' ', type_name), '@Nullable' in part

    def at(self, fqn):
        return {'module': self.node[fqn]['subprojectId'], 'file': self.file(fqn), 'record': fqn, 'line': self.types[fqn]['startLine'],
                'lastLine': self.types[fqn]['endLine']}


def undeclared(engine):
    """Step 1."""
    engine.records = t = Types(engine)
    plain = [n for n in t.records if n['fqn'] not in t.observable and not t.kinds.get(n['fqn']) and list(t.parts(n['fqn']))]
    shown = [n for n in plain if not VIEWS.match(n['subprojectId'])]
    private = {n['fqn'] for n in shown if re.search(r'\bprivate\b', t.types[n['fqn']]['signature'].split('record')[0])}
    found = [{'rule': 'NO_INVARIANTS', **t.at(n['fqn']), 'parts': [p[0] for p in t.parts(n['fqn'])]} for n in shown if n['fqn'] not in private]
    found.sort(key=lambda r: (r['file'], r['line']))
    return {'counts': {'records': len(t.records), 'viewRecords': len(plain) - len(shown), 'privateRecords': len(private), 'NO_INVARIANTS': len(found)}, 'found': found}


def uncovered(engine):
    """Steps 2 and 3."""
    t, found, parts, nothing_wrong = engine.records, [], 0, 0
    for fqn in sorted(t.observable):
        text = t.invariants(fqn)
        asked = list(calls(text))
        for name, type_name, may_be_null in t.parts(fqn):
            if type_name == 'boolean':
                continue
            parts += 1
            reads = re.compile(rf'(?<![\w.]){name}\b(?!\s*->)')
            about = {'part': name, 'type': type_name, 'mayBeNull': may_be_null}
            free = may_be_null and (type_name == 'String' or t.is_enum(type_name, fqn))
            if free and not reads.search(text) and not re.search(rf'::{name}\b', text):
                nothing_wrong += 1
                continue
            if not reads.search(text) and not re.search(rf'::{name}\b', text):
                found.append({'rule': 'PART_NOT_COVERED', **t.at(fqn), **about})
                continue
            inside = [] if type_name.startswith('Class<') else re.findall(r'[\w.]+', type_name)
            kinds = [k for k in (t.kind(n, fqn) for n in inside) if k]
            if not kinds:
                continue
            used = sorted({c for c, arguments in asked if reads.search(arguments) and c != 'invariants'})
            used += sorted({c for name, arguments in asked if name == 'entries' and reads.search(listed(arguments)[0])
                            for c, _ in calls(arguments)} - set(used))
            asks = {c.removesuffix('OrNull') for c in used}
            held = len(inside) > 1
            if not asks & ((ASKS | CHECKS_ELEMENTS) if held else ASKS) and not {c for c in asks if re.search('(Collection|Set|Map|List)$', c) and c != 'notEmptyCollection'}:
                found.append({'rule': 'PART_CONSTRAINT_TOO_WEAK', **t.at(fqn), **about, 'checkedWith': used})
    found.sort(key=lambda r: (r['rule'], r['file'], r['line'], r['part']))
    return {'counts': {'records': len(t.observable), 'parts': parts, 'optionalPartsWithNothingWrong': nothing_wrong, **Counter(r['rule'] for r in found)}, 'found': found}


def look(engine, step):
    return {'records': step('step 1', undeclared)['found'], 'parts': step('steps 2 and 3', uncovered)['found'],
            'cannotSee': {'recordsInsideMethods': engine.records.inside_methods}}


if __name__ == '__main__':
    run(__doc__, look)
