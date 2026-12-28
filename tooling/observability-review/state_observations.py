#!/usr/bin/env python3
"""State observations: whether a method checks what it obtained or built before a call relies on it.

Step 0  refresh the engine's model of the checkout, when it is stale or missing.
Step 1  for every call of a command or a repository, find where each value of a framework kind passed to it came from,
        and list the values the method did not check first. A value the method was given is its argument, which
        argument_observations.py covers; a constant or a field is not checked here. A value
        that the private method handing it over checked passes, and so does a collection of checked values
        (checked_values.py). Each finding carries one rule:
          VALUE_NOT_CHECKED    no check reads the value before the call
          VALUE_CHECK_IGNORED  a check reads it, and the call is made whatever the check says
        and says how the method came by the value:
          OBTAINED  another method returned it, or the method built it
          PART      it was read from something else, named in partOf, by its accessors or a stream over it: a check of
                    the whole covers its parts
          ELEMENT   it is an element of a loop or a stream
Step 2  among the values step 1 passes, list the ones whose check does not ask the value whether it is valid.
          VALUE_CONSTRAINT_TOO_WEAK  only its presence or a condition is checked, or null is let through to a call
                                     that does not allow it
Step 3  list the parts an object allows to be null that are passed to a call that does not allow it, though the whole
        was checked: an object is valid without them. A call made only inside if (part != null) is not listed.
          PART_MAY_BE_NULL  nullTests gives the other if statements before the call that name the part
Step 4  among the checks of the values step 1 passes, list the ones that report the value under another name.
          REPORTED_UNDER_ANOTHER_NAME  reads is the variable the check reads, reported the name it gives. An argument
                                       converted to a variable is reported under the argument's name (rule 4)
With --base, only the findings in methods the checkout changed since that commit are reported, uncommitted and
untracked files included.
        Rules: docs/observability-standards.md

The agent that runs this judges each finding; the script only applies the rule the same way everywhere. The findings
go to stdout as JSON, the same for the same code; timings go to stderr.
"""
import re
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor

from kaname import (AT_ONCE, CHECKED_BY, CHECKS_ELEMENTS, CONDITIONS, CONSTRAINTS, CONTAINERS, kinds_and_constraints,
                    LEFT_OUT, listed, METHOD_OBSERVER, observation_calls, ROOT_PACKAGE, run, syntax, test_classes)
from checked_arguments import CheckedArguments, private_methods
from checked_values import CheckedValues
from picked_rules import Accessors, checks_in_entries, passed_only_when_present, reads_its_own_name

FILTERS = {'validState', 'validArguments'}
SHORTCUTS = ('entityName', 'namedEntity', 'observable')  # MethodObserver's own checks of one value
MOST_ARGUMENTS = 20
ASKS_THE_VALUE = CHECKS_ELEMENTS.union(*CHECKED_BY.values())
# A name, then accessors or a stream over it. The engine gives the reason LIBRARY_RETURN to a record's accessor, an
# Optional and a stream; a method of ours that calculates something is DEPTH, and its answer is a value of its own.
READ_FROM = re.compile(r'^([a-z]\w*)\s*\.\s*\w+\(')
MAKES = re.compile(r'\bnew\s+[A-Z]|(\.|::)\s*(of|create)\b|::\s*new\b')  # a stream that makes new values reads no parts


def read_from(expression):
    read = READ_FROM.match(expression.strip())
    return read[1] if read and not MAKES.search(expression) else None


def parts_read(expression):
    """The accessors an expression reads its value through; none for one that leaves nulls out or makes a new value."""
    if not read_from(expression) or re.search(r'nonNull|!= null', expression):
        return []
    outer, depth = '', 0
    for ch in re.sub(r'\bmap\(\s*[\w.]+::(\w+)\s*\)', r'\1()', expression):  # what another call is given is not the value
        depth -= ch == ')'
        outer += ch if not depth else ''
        depth += ch == '('
    return re.findall(r'\.\s*(\w+)\(\)', outer)


def origins(engine, methods, position):
    """Every call of the methods, with where its argument at this position came from: {file, line, method, from}.

    The engine's reader of string values follows any argument back to the expression that made it. A value that is no
    string it leaves open, naming the expression, its line and the reason it stopped there."""
    answer = engine.call('java_string_values', methods=methods, argument=position, view='full', depth=0)
    if answer['notFound'] and len(answer['notFound']) == len(methods):
        raise SystemExit(f'no method found among {methods[:3]}')
    for s in answer['sites']:
        file, line = s['at'].rsplit(':', 1)
        holes = [(h['cause'], h['at'].rsplit(':', 1)[0], int(h['at'].rsplit(':', 1)[1]), h['expression'])
                 for v in s['values'] for h in v.get('holes', [])]
        yield file, int(line), s['method'], holes


def relied_on(engine):
    """The types whose calls are covered: every command and repository an api module declares, and what they extend."""
    graph = engine.graph()
    above = defaultdict(set)
    for edge in graph['edges']:
        if edge['kind'] != 'type_arg' and edge['target'].startswith(ROOT_PACKAGE):
            above[edge['source']].add(edge['target'])
    found = [n['fqn'] for n in graph['nodes'] if n.get('declaredInSource') and n['subprojectId'].endswith('-api')
             and re.search(r'(Command|Repository)(\.\w+)*$', n['fqn']) and n['kind'].lower() == 'interface']
    for name in found:
        found += sorted(above[name] - set(found))
    return sorted(found)


def all_calls(engine):
    """{(file, line, method): {position: where the argument came from}} for every call of those types."""
    methods, calls = [t + '#*' for t in relied_on(engine)], defaultdict(dict)
    for position in range(MOST_ARGUMENTS):
        some = False
        for file, line, method, holes in origins(engine, methods, position):
            some = True
            calls[(file, line, method)].setdefault(position, []).extend(holes)
        if not some:
            return calls
    raise SystemExit(f'a call has more than {MOST_ARGUMENTS} arguments')


def reported_names(engine):
    """{(file, line, constraint): the names its calls there report, in order}; None for a name that is put together."""
    names = defaultdict(list)
    for methods, parameter in (([CONSTRAINTS + '#*'], 'name'), ([f'{METHOD_OBSERVER}#{n}' for n in SHORTCUTS], 'label')):
        for s in engine.call('java_string_values', methods=methods, parameter=parameter, view='full', depth=0)['sites']:
            file, line = s['at'].rsplit(':', 1)
            given = {None if v.get('holes') else v['value'] for v in s['values']}
            names[(file, int(line), s['method'].split('#')[1])].append(given.pop() if len(given) == 1 else None)
    return names


def all_checks(engine):
    """Every value a check reads, by file: its origin, the check's line and constraint, and the name it reports."""
    checks, reported, met = defaultdict(list), reported_names(engine), Counter()
    for owner, names in ((CONSTRAINTS, ['*']), (METHOD_OBSERVER, SHORTCUTS)):
        for file, line, method, holes in origins(engine, [f'{owner}#{n}' for n in names], 0):
            place = (file, line, method.split('#')[1])
            name = reported[place][met[place]] if met[place] < len(reported[place]) else None
            met[place] += 1
            for cause, _, at, expression in holes:
                checks[file].append({'line': line, 'constraint': place[2], 'cause': cause, 'at': at,
                                     'expression': expression, 'name': name})
    return checks


class Body:
    """One method's statements, and what they say of its names."""

    def __init__(self, engine, file, member, digest):
        self.file, self.member = file, member
        self.parameters = set(re.findall(r'(\w+)\s*(?=,|\)(?:\s*throws\b|\s*$))', member['signature'][member['signature'].find('('):]))
        self.statements = engine.call('statement_outline', fqn=member['owner'], declarationId=member['nodeId'],
                                      unitDigest=digest).get('statements', [])
        self.by_id = {s['nodeId']: s for s in self.statements}

    def holding(self, line):
        """The innermost statement over the line."""
        return min((s for s in self.statements if s['startLine'] <= line <= s['endLine'] and s['kind'] != 'BlockTree'),
                   key=lambda s: (s['endLine'] - s['startLine'], -s['depth']), default=None)

    def declaring(self, name, line):
        """The last statement before the line that gives the name a value, where the line can see it."""
        found = None
        for s in self.statements:
            parent = self.by_id.get(s['parentId'])
            if s['startLine'] <= line and (not parent or parent['startLine'] <= line <= parent['endLine']) and (
                    s['kind'] == 'VariableDeclarationTree' and re.match(r'[^=]*?\b' + name + r'\s*(=|$)', s['text'])
                    or s['kind'] == 'EnhancedForLoopTree' and re.match(r'for \([^:]*\b' + name + r'\s*:', s['text'])):
                found = s
        return found

    def variable(self, check):
        """The variable a check reads: the one its origin was put in, or the loop's or lambda's own."""
        if re.fullmatch(r'[a-z]\w*', check['expression']):
            return check['expression']
        made = self.holding(check['at'])
        given = made and not made['startLine'] <= check['line'] <= made['endLine'] and re.match(r'[^=(]*?(\w+)\s*=(?!=)', made['text'])
        return given[1] if given else None

    def testing(self, whole, parts, line):
        """The if statements begun by the line that name the part."""
        part = re.compile(r'\b' + whole + r'\b.*?\.\s*' + parts[-1] + r'\(\)')
        return [s['startLine'] for s in self.statements if s['kind'] == 'IfTree' and s['startLine'] <= line and part.search(s['text'])]


def same(text, start):
    """Whether the statement's text goes on with the expression: the engine cuts both short and spaces them its own way."""
    text, start = (re.sub(r'\s+|…|\.\.\.$', '', t) for t in (text, start))
    return not text or text.startswith(start[:40]) or start.startswith(text[:40])


class File:
    """The checks of one source file, each with whether its result is used."""

    def __init__(self, engine, path, module, checks, observations):
        self.path, self.module, self.engine, self.bodies = path, module, engine, {}
        outline = engine.outline(path=f'{module}/src/main/java/{path}')
        self.digest, self.members = outline['unitDigest'], []

        def walk(types):
            for t in types:
                self.members += [{**m, 'owner': t['fqn']} for m in t.get('members', [])]
                walk(t.get('nestedTypes', []))

        walk(outline['types'])
        self.fields = {m['name'] for m in self.members if m['kind'] == 'field'}
        self.checks = []
        starts = [i for i, c in enumerate(observations) if c['starts']]
        for check in checks:
            begun = [i for i in starts if observations[i]['at'][0] <= check['line']]
            self.checks.append({**check, 'used': bool(begun) and self.used(observations, begun[-1]),
                                'filter': bool(begun) and observations[begun[-1]]['name'] in FILTERS,
                                'from': observations[begun[-1]]['at'][0] if begun else check['line']})

    @staticmethod
    def used(observations, i):
        if observations[i]['name'] in FILTERS:
            return True
        after = next((c for c in observations[i + 1:] if c['name'] != 'observe'), None)
        return bool(after) and not after['starts'] and after['method'] == observations[i]['method']

    def body(self, line):
        member = min((m for m in self.members if m['startLine'] <= line <= m['endLine']),
                     key=lambda m: m['endLine'] - m['startLine'], default=None)
        if not member:
            return None
        if member['nodeId'] not in self.bodies:
            self.bodies[member['nodeId']] = Body(self.engine, self.path, member, self.digest)
        return self.bodies[member['nodeId']]

    def reading(self, body, origin, before):
        """The checks, begun by the line, that read the value made there."""
        _, at, expression = origin
        return [c for c in self.checks if c['from'] <= before and c['at'] == at and c['expression'] == expression
                and body.member['startLine'] <= c['line'] <= body.member['endLine']]

    def filtering(self, first, last):
        return [c for c in self.checks if c['filter'] and first <= c['from'] <= last]

    def trace(self, body, origin, before, seen=()):
        """(how the method came by the value, what it was read from, the checks that cover it); None for a value that is
        the method's own argument, a constant or a field."""
        cause, at, expression = origin
        if cause in ('PARAMETER', 'UNBOUND', 'FIELD'):
            return None
        checks, whole = self.reading(body, origin, before), None
        statement = body.holding(at)
        if cause == 'LAMBDA_PARAMETER':  # which stream hands it over is not read: only a check of itself covers it
            return 'ELEMENT', None, checks
        if cause == 'LOOP_ELEMENT':
            loop = body.declaring(expression, before)
            over = re.match(r'for \([^:]*:\s*([a-z]\w*)\b', loop['text']) if loop else None
            whole = over and over[1]
            how = 'ELEMENT'
        else:
            whole, how = read_from(expression) if cause == 'LIBRARY_RETURN' else None, 'OBTAINED'
            if statement and 'stream' in expression:
                inside = statement['startLine'] <= before <= statement['endLine']
                if not inside or 'filter(' in expression:
                    checks = checks + self.filtering(at, statement['endLine'])
        if whole and whole not in seen:
            covered = self.name(body, whole, before, (*seen, whole))
            if covered == 'ARGUMENT':
                return None if not checks else (how if how == 'ELEMENT' else 'PART', whole, checks)
            if covered is not None:
                return how if how == 'ELEMENT' else 'PART', whole, checks + covered
        return how, None, checks

    def name(self, body, name, before, seen):
        """The checks that cover what the name holds; ARGUMENT for the method's own; None for a field or a type."""
        if name in body.parameters:
            return 'ARGUMENT'
        statement = body.declaring(name, before)
        if statement and statement['kind'] == 'VariableDeclarationTree':
            first, last = statement['startLine'], statement['endLine']
            value = statement['text'].split('=', 1)[1] if '=' in statement['text'] else ''
            checks = [c for c in self.checks if c['from'] <= before and first <= c['at'] <= last and same(value, c['expression'])]
            read = read_from(value)
            if 'stream' in value:
                checks += self.filtering(first, last)
            if read and read not in seen:
                covered = self.name(body, read, first, (*seen, read))
                if covered == 'ARGUMENT':
                    return checks or 'ARGUMENT'
                checks += covered or []
            return checks
        # a lambda's parameter or a loop's: the engine names it as itself
        elements = [c for c in self.checks if c['cause'] in ('LAMBDA_PARAMETER', 'LOOP_ELEMENT') and c['expression'] == name
                    and c['from'] <= before and body.member['startLine'] <= c['at'] <= before]
        nearest = max((c['at'] for c in elements), default=None)
        if statement:
            over = re.match(r'for \([^:]*:\s*([a-z]\w*)\b', statement['text'])
            covered = self.name(body, over[1], statement['startLine'], (*seen, over[1])) if over and over[1] not in seen else []
            elements = [c for c in elements if c['at'] == statement['startLine']]
            return (elements or 'ARGUMENT') if covered == 'ARGUMENT' else elements + (covered or [])
        if elements:
            return [c for c in elements if c['at'] == nearest]
        return None if name in self.fields else []  # a lambda's parameter that no check reads


def parameters_of(engine, types):
    """{method: {number of parameters: [(type names, parameter name) by position]}}, from the declarations."""
    found = defaultdict(dict)

    def walk(declared):
        for t in declared:
            for m in t.get('members', []):
                if m['kind'] != 'method':
                    continue
                erased = re.findall(r'\[*(?:L[^;]+;|[BCDFIJSZ])', m['erasedDescriptor'].split(')')[0])
                parts = listed(m['signature'][m['signature'].index(m['name'] + '(') + len(m['name']) + 1:m['signature'].rindex(')')])
                for i, (e, p) in enumerate(zip(erased, parts)):
                    found[f'{t["fqn"]}#{m["name"]}'].setdefault(i, []).append((e, p))
            walk(t.get('nestedTypes', []))

    with ThreadPoolExecutor(AT_ONCE) as pool:
        for outline in pool.map(lambda t: engine.outline(fqn=t), types):
            walk(outline['types'])
    return found


def of_framework_kind(parameter, kinds, simple):
    """Whether the declared parameter takes a value of a framework kind, or a collection of them. A type variable does:
    in these types it stands for the entity or its name."""
    erased, declared = parameter
    name = erased[1:-1].replace('/', '.')
    if name in CONTAINERS:
        return any(w in simple or re.fullmatch(r'[A-Z][A-Z0-9_]*', w) for w in re.findall(r'\w+', declared.split('<', 1)[-1].rsplit('>', 1)[0]))
    return name in kinds or name in ('java.lang.Object', 'com.naturalist.ddd.Named')


def unchecked_values(engine):
    """Step 1."""
    with ThreadPoolExecutor(AT_ONCE) as pool:
        ahead = [pool.submit(f, engine) for f in (all_calls, all_checks, observation_calls, kinds_and_constraints)]
        testing = pool.submit(test_classes, engine)
        calls, checks, observations, (kinds, _) = [f.result() for f in ahead]
        tests = testing.result()
    types = relied_on(engine)
    parameters, simple = parameters_of(engine, types), {k.rsplit('.', 1)[-1] for k in kinds}
    modules = defaultdict(set)
    for n in engine.graph()['nodes']:
        if n.get('declaredInSource') and n.get('sourcePath'):
            modules[n['sourcePath']].add(n['subprojectId'])
    work, unplaced, counts = defaultdict(list), [], Counter()
    for (file, line, method), passed in calls.items():
        here = modules[file] - LEFT_OUT
        if not modules[file]:
            continue  # the graph holds every class of src/main: this one is a test
        if len(modules[file]) > 1:
            unplaced.append(f'{file}:{line}')
        elif here and (next(iter(here)), file[:-5].replace('/', '.')) not in tests:
            work[(next(iter(here)), file)].append((line, method, passed))

    accessors, engine.passed = Accessors(engine), []

    def answered_for(row, position):
        tree, methods = syntax(engine, row), defaultdict(list)
        for t in engine.trees[row['owner']].values():
            if any(m['kind'] == 'Modifier' and m['text'].endswith('private') for m in t['children']):
                methods[next(n['methodName'] for n in t['children'] if 'methodName' in n)].append(t)
        return CheckedValues(methods, accessors, kinds).passed(tree, row['call'].split('#')[1], position, row['callLine'])

    def look(item):
        (module, path), lines = item
        source = File(engine, path, module, checks[path], observations[(module, path[:-5].replace('/', '.'))])
        found, tally, lost = [], Counter(), []
        for line, method, passed in sorted(lines, key=lambda x: (x[0], x[1])):
            tally['calls'] += 1
            for position, holes in sorted(passed.items()):
                declared = parameters[method].get(position, [])
                if not any(of_framework_kind(p, kinds, simple) for p in declared):
                    tally['plainValues'] += 1
                    continue
                for cause, file, at, expression in dict.fromkeys(holes):
                    body = source.body(line)
                    if not body or file != path or not body.member['startLine'] <= at <= body.member['endLine']:
                        lost.append(f'{path}:{line} {expression}')
                        continue
                    tally['values'] += 1
                    traced = source.trace(body, (cause, at, expression), line)
                    parts = parts_read(expression)
                    if traced is None:
                        tally['argumentsConstantsAndFields'] += 1
                        if not parts:
                            continue
                    how, whole, read_by = traced or ('PART', read_from(expression), [])
                    read_by = sorted({(c['line'], c['constraint'], c['used'], c['name'] or '', body.variable(c) or '') for c in read_by})
                    used = [c for _, c, used, _, _ in read_by if used]
                    tally['checked'] += bool(used) and traced is not None
                    member = body.member
                    found.append({'rule': None if used or traced is None else 'VALUE_CHECK_IGNORED' if read_by else 'VALUE_NOT_CHECKED', 'module': module,
                                  'owner': member['owner'], 'method': member['name'], 'line': member['nameLine'],
                                  'file': f'{module}/src/main/java/{path}', 'call': method[len(ROOT_PACKAGE) + 1:], 'callLine': line,
                                  'parameter': declared[0][1].split()[-1], 'value': expression, 'valueLine': at, 'came': how,
                                  **({'partOf': whole} if whole else {}),
                                  'checks': [{'line': n, 'constraint': c, 'used': u, 'reported': name, 'reads': variable}
                                             for n, c, u, name, variable in read_by],
                                  'mayBeNull': any('@Nullable' in p for _, p in declared),
                                  **({} if traced else {'argument': True}), **({'reads': {
                                      'parts': parts, 'lines': [at, (body.holding(at) or {'endLine': at})['endLine']],
                                      'checks': [c['constraint'] for c in source.reading(body, (cause, at, expression), line) if c['used']],
                                      'tests': body.testing(read_from(expression), parts, line)}} if parts else {})})
                    if found[-1]['rule'] == 'VALUE_NOT_CHECKED' and answered_for(found[-1], position):
                        tally['checkedElsewhere'] += 1
                        engine.passed.append(found.pop())
        return found, tally, lost

    findings = []
    with ThreadPoolExecutor(AT_ONCE) as pool:
        for found, tally, lost in pool.map(look, sorted(work.items())):
            findings += found
            counts += tally
            unplaced += lost
    findings.sort(key=lambda r: (r['file'], r['callLine'], r['call'], r['parameter'], r['valueLine'], r['value']))
    passed = [r for r in findings if not r['rule']]
    engine.parts = [r for r in passed if 'reads' in r]
    engine.checked = [{k: v for k, v in r.items() if k != 'reads'} for r in passed if 'argument' not in r]
    findings = [{k: v for k, v in r.items() if k != 'reads'} for r in findings if r['rule']]
    return {'counts': {**counts, 'found': len(findings), **Counter(r['rule'] for r in findings), **Counter(r['came'] for r in findings)},
            'cannotSee': {'valuesNotPlaced': sorted(set(unplaced))}, 'values': findings}


def weakly_checked(engine):
    """Step 2. The compiler lets a constraint read only the kind it is for, so what is left to ask is whether it reads
    the value's own invariants at all."""
    def asks(value, check):
        name, may_be_null = check['constraint'], value['mayBeNull']
        if name == 'entries':
            return check['used'] and bool(ASKS_THE_VALUE & checks_in_entries(syntax(engine, value), check['reads'] or value['value']))
        return check['used'] and name.removesuffix('OrNull') in ASKS_THE_VALUE and (may_be_null or not name.endswith('OrNull'))

    weak = [{**r, 'rule': 'VALUE_CONSTRAINT_TOO_WEAK'} for r in engine.checked
            if not any(asks(r, c) for c in r['checks'])]
    return {'counts': {'checked': len(engine.checked), 'VALUE_CONSTRAINT_TOO_WEAK': len(weak)}, 'found': weak}


def nullable_parts(engine, names):
    """{(record, part)} for the parts of those names that may be null: the record declares them so, or its invariants do."""
    _, constraints = kinds_and_constraints(engine)
    files = sorted({f'{n["subprojectId"]}/src/main/java/{n["sourcePath"]}' for n in engine.graph()['nodes']
                    if n['kind'].lower() == 'record' and n.get('declaredInSource') and n.get('sourcePath')})
    found = set()

    def walk(file, types):
        for t in types:
            if t['kind'] == 'record':
                declared = listed(t['signature'][t['signature'].index('(') + 1:t['signature'].rindex(')')])
                found.update((t['fqn'], p.split()[-1]) for p in declared if '@Nullable' in p)
                found.update((t['fqn'], name) for line, constraint, name in constraints[file.split('/src/main/java/')[1]]
                             if constraint.endswith('OrNull') and t['startLine'] <= line <= t['endLine'])
            walk(file, t.get('nestedTypes', []))

    with ThreadPoolExecutor(AT_ONCE) as pool:
        for file, outline in zip(files, pool.map(lambda f: engine.outline(path=f), files)):
            walk(file, outline['types'])
    return sorted(p for p in found if p[1] in names)


def parts_that_may_be_null(engine):
    """Step 3. The engine says which record each accessor belongs to, by the line that calls it."""
    asked = [r for r in engine.parts if not r['mayBeNull'] and not any(
        c.removesuffix('OrNull') == c and c in ASKS_THE_VALUE | {'notNull', 'isPresent'} for c in r['reads']['checks'])]
    parts, read_at = nullable_parts(engine, {p for r in asked for p in r['reads']['parts']}), defaultdict(set)

    def sites(part):
        return engine.sites('jvm_find_method', ownerFqn=part[0], methodName=part[1])

    with ThreadPoolExecutor(AT_ONCE) as pool:
        for part, found in zip(parts, pool.map(sites, parts)):
            for path, module, line, context in found:
                if context.get('role') != 'declaration':
                    read_at[(f'{module}/src/main/java/{path.replace(".", "/")}.java', line)].add(part)
    findings, guarded = [], 0
    for r in asked:
        first, last = r['reads']['lines']
        null = sorted({f'{owner.rsplit(".", 1)[-1]}.{name}' for line in range(first, last + 1)
                       for owner, name in read_at[(r['file'], line)] if name in r['reads']['parts']})
        if null and passed_only_when_present(syntax(engine, r), r['call'].split('#')[1], r['value']):
            guarded += 1
        elif null:
            findings.append({**{k: v for k, v in r.items() if k not in ('reads', 'argument')}, 'rule': 'PART_MAY_BE_NULL',
                             'allowsNull': null, 'nullTests': r['reads']['tests']})
    return {'counts': {'partsPassed': len(asked), 'onlyWhenPresent': guarded, 'PART_MAY_BE_NULL': len(findings),
                       'withANullTest': sum(bool(r['nullTests']) for r in findings)}, 'found': findings}


def misnamed(engine):
    """Step 4. Once for each check, however many calls rely on it. The engine follows a variable set from x ? a : b back
    to a or b, so what the check itself is given decides."""
    found, met, named = [], set(), 0
    for r in engine.checked:
        for c in r['checks']:
            place = (r['file'], c['line'], c['reported'], c['reads'])
            if place in met or c['constraint'] in CONDITIONS or not c['reported'] or not c['reads']:
                continue
            met.add(place)
            named += 1
            if c['reported'].split('.')[0] != c['reads'] and not reads_its_own_name(syntax(engine, r), c['constraint'], c['reported']) \
                    and not CheckedArguments(private_methods(engine.trees[r['owner']].values())).converted_from(
                        syntax(engine, r), c['reported'].split('.')[0], c['reads']):
                found.append({'rule': 'REPORTED_UNDER_ANOTHER_NAME', **{k: r[k] for k in ('module', 'owner', 'method', 'line', 'file')}, 'check': c})
    return {'counts': {'checksNamed': named, 'REPORTED_UNDER_ANOTHER_NAME': len(found)}, 'found': found}


def look(engine, step):
    found = step('step 1', unchecked_values)
    found['constraints'] = step('step 2', weakly_checked)['found']
    found['nullParts'] = step('step 3', parts_that_may_be_null)['found']
    found['names'] = step('step 4', misnamed)['found']
    return found


if __name__ == '__main__':
    run(__doc__, look)
