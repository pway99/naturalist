#!/usr/bin/env python3
"""Deterministic observability review. Reads the code through the Kaname Engine only.

Step 0  refresh the engine's model of the checkout, when it is stale or missing.
Step 1  list every non-JUnit method, private ones included, whose arguments are not observed under its
        own name. Each finding carries one rule:
          TAKES_METHOD_OBSERVER   it is handed a MethodObserver
          SHARED_METHOD_OBSERVER  it observes its arguments through a MethodObserver it did not create
          ARGUMENTS_NOT_OBSERVED  it has arguments and observes none of them
Step 2  among the methods step 1 passes, list every argument check whose result is ignored: the failure
        is counted, and nothing throws, filters or branches on it.
          ARGUMENT_RESULT_IGNORED
Step 3  among the same methods, list every argument that none of the method's checks reads.
          ARGUMENT_LEFT_OUT
Step 4  among the arguments those checks read, list the ones checked with the wrong constraint or under another name.
          CONSTRAINT_TOO_WEAK     the constraint does not ask the argument's type whether it is valid
          REPORTED_UNDER_ANOTHER_NAME  the name given to the constraint is not the argument's
Step 5  among the same arguments, list the collections whose elements are not checked.
          ELEMENTS_NOT_CHECKED
        An argument Spring itself supplies to an endpoint (Model, request, response, redirect attributes) is
        not an argument to observe in steps 1 and 3; in any other method it is.
        Rules: docs/observability-standards-next.md

The findings go to stdout as JSON, the same for the same code; timings go to stderr.
"""
import argparse
import json
import os
import re
import subprocess
import sys
import time
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor

ROOT_PACKAGE = 'com.naturalist'
OBSERVER = 'com.naturalist.observability.Observer'
METHOD_OBSERVER = 'com.naturalist.observability.MethodObserver'
ARGUMENT_CHECKS = ('arguments', 'validArguments')
OBSERVATION = 'com.naturalist.observability.InvariantObservation'
CONSTRAINTS = 'com.naturalist.observability.Constraints'
# The constraints that check a value of each framework kind, an ...OrNull form counting as its plain one. A type is of
# the first kind it belongs to.
CHECKED_BY = {
    'com.naturalist.ddd.EntityName': {'entityName', 'identifier'},
    'com.naturalist.ddd.EntityId': {'entityId', 'identifier'},
    'com.naturalist.ddd.NamedValue': {'namedValue', 'emailAddress', 'webAddress', 'valueObject', 'observable'},
    'com.naturalist.ddd.BehavioralCollection': {'behavioralCollection', 'observable', 'observableCollection'},
    'com.naturalist.ddd.Named': {'namedEntity', 'observable'},
    'com.naturalist.ddd.ReadModel': {'readModel', 'observable'},
    'com.naturalist.ddd.Aggregate': {'aggregate', 'namedEntity', 'observable'},
    'com.naturalist.ddd.ValueObject': {'valueObject', 'observable'},
    'com.naturalist.observability.Observable': {'observable', 'namedEntity', 'readModel', 'valueObject', 'aggregate', 'identifier'}}
# The constraints that check every element of a collection.
CHECKS_ELEMENTS = {'identifierSet', 'entityNameCollection', 'entityNameSet', 'observableCollection', 'valueObjectCollection',
                   'behavioralCollection'}
CONTAINERS = ['java.util.' + n for n in ('Set', 'List', 'Collection', 'Map', 'SequencedMap', 'SequencedSet',
              'SequencedCollection', 'SortedSet', 'Optional')] + ['java.util.stream.Stream', 'java.lang.Iterable']
# Their names say what the condition is, not which argument it reads.
CONDITIONS = {'isTrue', 'isFalse', 'isPresent'}
# The methods of InvariantObservation that use the result; observe(Level) only counts.
USES_RESULT = {'throwWhenInvalid', 'whenValid', 'whenNotValid', 'isNotValid', 'violations', 'violationNames',
               'violationNamesRemovingPrefix'}
ENDPOINT = ['org.springframework.web.bind.annotation.' + n for n in ('GetMapping', 'PostMapping', 'PutMapping',
            'PatchMapping', 'DeleteMapping', 'RequestMapping', 'ExceptionHandler')]
SUPPLIED = {'Lorg/springframework/ui/Model;', 'Lorg/springframework/web/servlet/mvc/support/RedirectAttributes;',
            'Ljakarta/servlet/http/HttpServletRequest;', 'Ljakarta/servlet/http/HttpServletResponse;'}
# What runs when an argument is checked cannot check its own without calling itself. Prefixes: a class, or a package.
OBSERVING = tuple(f'com.naturalist.observability.{n}.' for n in ('Observer', 'MethodObserver', 'Constraints',
                  'InvariantObservation', 'Metric', 'constraints'))
JUNIT = {'org.junit.jupiter.api.' + n for n in ('Test', 'RepeatedTest', 'TestFactory', 'TestTemplate', 'BeforeEach',
         'AfterEach', 'BeforeAll', 'AfterAll')} | {'org.junit.jupiter.params.ParameterizedTest'}
# Build tooling, test tooling and operator tools. The *-repository-test, *-test-context and *-mock stand-ins stay in.
LEFT_OUT = {'tooling/naturalist-rewrite', 'kernels/framework-test', 'kernels/persistence-test', 'kernels/observation-test',
            'adapters/spring-console-test', 'adapters/spring-test-data', 'apps/test-db-seeder', 'apps/eol-importer'}
METRICS_CAP, PACKED, FLOW_BATCH = 500, 700, 2500


def parameter_types(signature):
    return re.findall(r'\[*(?:L[^;]+;|[BCDFIJSZ])', signature.split('#', 1)[1].split(')')[0].split('(')[1])


class Refused(Exception):
    def __init__(self, tool, cause, body, stderr):
        super().__init__(f'{tool}: {stderr.strip()[:400]}')
        self.cause, self.body = cause, body


class Engine:
    def __init__(self, root):
        self.root, self.envelope, self.calls, self.unknown, self.asked = root, None, 0, [], {}

    def call(self, tool, timeout=40, **args):
        self.calls += 1
        if self.envelope:  # never an answer about another checkout
            args['envelope'] = self.envelope
        r = subprocess.run(['kecli', tool, json.dumps(args), '--whole', '--timeout-seconds', str(timeout)],
                           capture_output=True, text=True, cwd=self.root)
        if r.returncode:
            body = json.loads(r.stdout) if r.stdout.startswith('{') else {}
            raise Refused(tool, body.get('refusal', {}).get('cause', ''), body, r.stderr)
        return json.loads(r.stdout)

    def sites(self, tool, **args):
        asked = json.dumps([tool, args], sort_keys=True)
        if asked not in self.asked:
            self.asked[asked] = self.read_sites(tool, **args)
        return self.asked[asked]

    def read_sites(self, tool, **args):
        found, total = [], None
        while True:
            d = self.call(tool, sourceSet='main', mode='sites', lines='window', **args)
            total = d['totalMatches'] if total is None else total
            found += [(f['path'], f['subprojectId'], s['line'], {**s['context'], 'column': s.get('column') or 0}) for f in d['files'] for s in f.get('sites', [])]
            if not d.get('nextCursor'):
                break
            args['cursor'] = d['nextCursor']
        if len(found) != total:
            raise SystemExit(f'{tool} {args}: {len(found)} of {total} sites')
        return found

    def parameters(self, methods, view='summary'):
        while methods:
            try:
                return self.call('java_parameter_flow', methods=methods, sourceSet='main', view=view)['methods']
            except Refused as e:  # one class the registry lacks refuses the batch: leave it out and say so
                if e.cause != 'THE_TYPE_IS_NOT_IN_THE_REGISTRY':
                    raise
                name = e.body['refusal']['detail'].split(' ')[0]
                kept = [m for m in methods if m.split('#')[0] != name]
                if len(kept) == len(methods):
                    raise
                self.unknown.append(name)
                methods = kept
        return []


def refresh_model(engine):
    """Step 0. Returns what was done; stops the run when the model cannot be made current."""
    def recorded():
        return [p['envelope'] for p in engine.call('list_projects')['projects']
                if p.get('sourceRoot') and os.path.realpath(p['sourceRoot']) == engine.root]

    def verdict(envelope):
        d = engine.call('envelope_staleness', envelope=envelope, projectRoot=engine.root)
        # Markdown edits do not touch what the engine knows about Java
        return 'FRESH' if d['verdict'] == 'STALE' and d.get('staleOnlyFor') == ['MARKDOWN'] else d['verdict']

    found = recorded()
    if len(found) > 1:
        raise SystemExit(f'step 0: several models record {engine.root}: {found}')
    before = verdict(found[0]) if found else 'MISSING'
    if before == 'FRESH':
        engine.envelope = found[0]
        return 'model fresh'
    # kecli does not offer the engine's incremental refresh, so this is a full build
    built = subprocess.run(['kaname', 'analyze', engine.root], capture_output=True, text=True, cwd=engine.root)
    if built.returncode:
        raise SystemExit(f'step 0: the model is {before} and could not be rebuilt.\n{(built.stderr or built.stdout).strip()[-1500:]}')
    found = recorded()
    after = verdict(found[0]) if len(found) == 1 else 'MISSING'
    if after != 'FRESH':
        raise SystemExit(f'step 0: the model is still {after} after a rebuild')
    engine.envelope = found[0]
    return f'model was {before}, rebuilt'


def annotation_sites(engine, annotations):
    used, annotations = set(), set(annotations)
    for package in sorted({a.rsplit('.', 1)[0] for a in annotations}):
        try:
            used |= {t['fqn'] for t in engine.call('jvm_find_type', package=package, sourceSet='main')['types']}
        except Refused as e:
            print(f'package {package}: {e.cause}', file=sys.stderr)
            used |= {a for a in annotations if a.startswith(package)}
    return [s for a in sorted(used & annotations) for s in engine.sites('jvm_find_type', fqn=a)]


def unobserved_arguments(engine):
    """Step 1."""
    pool = ThreadPoolExecutor(4)
    def calls(owner, *names):
        return [pool.submit(engine.sites, 'jvm_find_method', ownerFqn=owner, methodName=n) for n in names]

    by_observer, by_method_observer = calls(OBSERVER, *ARGUMENT_CHECKS), calls(METHOD_OBSERVER, *ARGUMENT_CHECKS)
    creating = calls(OBSERVER, 'forMethod')
    testing = pool.submit(annotation_sites, engine, JUNIT)
    serving = pool.submit(annotation_sites, engine, ENDPOINT)
    every = [n for n in engine.call('class_graph', view='full', edgeKinds=[], basePackages=[ROOT_PACKAGE])['nodes'] if n['language'] == 'java']
    classes = [n for n in every if n['subprojectId'] not in LEFT_OUT]
    in_file = defaultdict(list)
    for n in classes:
        in_file[(n['subprojectId'], n['sourcePath'])].append(n['fqn'])
    anonymous = []

    def by_package(package):  # uncapped, constructors aside
        try:
            d = engine.call('java_failure_paths', entries={'package': package}, reporters=[METHOD_OBSERVER + '#noticeError'], sourceSet='main', maxRows=1)
        except Refused as e:
            if e.cause == 'THE_ENTRIES_SELECT_NO_METHOD':
                return set()
            raise
        if len(d['entries']) != d['entryCount']:
            raise SystemExit(f'{package}: {len(d["entries"])} of {d["entryCount"]} methods')
        names = set()
        for e in d['entries']:
            module, source = e['file'].split('/src/main/java/')
            if module in LEFT_OUT:
                continue
            owner, method = e['entry'].rsplit(':', 1)[0].split('#')
            owners = [f for f in in_file[(module, source)] if f.endswith('.' + owner)]
            if not owners:
                anonymous.append(e['entry'])
            names |= {f'{o}#{method}' for o in owners}
        return names

    def by_metrics(packages):  # cheaper, at most METRICS_CAP rows
        d = engine.call('java_method_metrics', basePackages=packages, maxRows=METRICS_CAP)
        if d['rowsOmitted']:
            return set().union(*map(by_package, packages))
        return {f'{r["owner"]}#{r["name"]}' for r in d['rows'] if r['subprojectId'] not in LEFT_OUT and r['name'] != r['owner'].split('.')[-1]}

    def by_file(fqn):
        d, names = engine.call('java_file_outline', fqn=fqn), set()
        def walk(types):
            for t in types:
                names.update(f'{t["fqn"]}#{m["name"]}' for m in t['members'] if m['kind'] == 'method' and m['name'] != t['name'])
                walk(t.get('nestedTypes', []))
        walk(d['types'])
        return names

    size = Counter()
    for n in every:
        size['.'.join(n['packageName'].split('.')[:3])] += n['memberCount']
    size.pop(ROOT_PACKAGE, None)
    work, packed = [], []
    for package, members in sorted(size.items(), key=lambda x: (-x[1], x[0])):
        if members > 900:
            work.append(pool.submit(by_package, package))
            continue
        home = next((b for b in packed if b[0] + members <= PACKED), None)
        if home:
            home[0] += members
            home[1].append(package)
        else:
            packed.append([members, [package]])
    work += [pool.submit(by_metrics, b[1]) for b in packed]
    work += [pool.submit(by_file, n['fqn']) for n in classes if n['packageName'] == ROOT_PACKAGE and n['fqn'].count('.') == 2]
    names = sorted(set().union({f'{n["fqn"]}#<init>' for n in classes}, *(w.result() for w in work)))
    methods, supplied, at = {}, {}, defaultdict(list)
    for batch in pool.map(engine.parameters, [names[i:i + FLOW_BATCH] for i in range(0, len(names), FLOW_BATCH)]):
        for m in batch:
            _, _, module, _, rest = m['signature'].split(':', 4)
            if module in LEFT_OUT:
                continue
            name, line = m['method'].split('#')[1].rsplit(':', 1)
            row = {'module': module, 'owner': rest.split('#')[0].replace('/', '.'), 'method': name, 'line': int(line),
                   'arguments': [p['name'] for p in m['parameters']], 'unnamedArguments': m.get('parametersUnread', 0), 'id': m['signature']}
            types = parameter_types(row['id'])
            supplied[row['id']] = {p['name'] for p in m['parameters'] if types[p['index']] in SUPPLIED}
            methods[row['id']] = row
            at[(module, row['owner'], name)].append(row)
    unplaced, checks = [], []

    def callers(searches, keep=False):
        found = set()
        for path, module, line, c in (s for f in searches for s in f.result()):
            if c.get('role') == 'declaration' or module in LEFT_OUT:
                continue
            owner, member = c.get('enclosingClassFqn') or path, c.get('enclosingMemberSig') or ''
            rows = [r for n in {member, '<init>' if member == owner.split('.')[-1] else member}
                    for r in at[(module, owner, n)] if r['line'] <= line]
            if rows:
                found.add(max(rows, key=lambda r: r['line'])['id'])
                if keep:
                    checks.append((max(rows, key=lambda r: r['line'])['id'], line))
            else:
                unplaced.append(f'{path}:{line}')
        return found

    direct, through, creates = callers(by_observer, True), callers(by_method_observer, True), callers(creating)

    def rule(r):
        if f'L{METHOD_OBSERVER.replace(".", "/")};' in r['id'].split('#', 1)[1].split(')')[0]:
            return 'TAKES_METHOD_OBSERVER'
        if r['id'] in through and r['id'] not in creates:
            return 'SHARED_METHOD_OBSERVER'
        return None if r['id'] in direct | through else 'ARGUMENTS_NOT_OBSERVED'

    for path, module, line, c in serving.result():
        owner = c.get('enclosingClassFqn') or path
        declared = [r for r in at[(module, owner, c.get('enclosingMemberSig'))] if r['line'] >= line]
        if c.get('position') == 'annotation' and declared:  # an annotation on the class serves no request itself
            endpoint = min(declared, key=lambda r: r['line'])
            endpoint['arguments'] = [a for a in endpoint['arguments'] if a not in supplied[endpoint['id']]]
    source = {n['fqn']: n['sourcePath'] for n in classes}
    tests = {(module, path) for path, module, _, c in testing.result() if c.get('position') != 'import'}
    having = [r for r in methods.values() if r['arguments'] or r['unnamedArguments']]
    tested = [r for r in having if (r['module'], source[r['owner']][:-5].replace('/', '.')) not in tests]
    subject = [r for r in tested if not f'{r["owner"]}.'.startswith(OBSERVING)]
    findings = sorted(({'rule': rule(r), **r} for r in subject if rule(r)), key=lambda r: (r['module'], r['owner'], r['line'], r['id']))
    at_fault = {r['id'] for r in findings}
    passed = {r['id']: r for r in subject if r['id'] not in at_fault}
    engine.checks = [{**passed[i], 'file': f'{passed[i]["module"]}/src/main/java/{source[passed[i]["owner"]]}', 'checkLine': line}
                     for i, line in checks if i in passed]
    return {'counts': {'methods': len(methods), 'withArguments': len(having), 'inJUnitClasses': len(having) - len(tested), 'doTheObserving': len(tested) - len(subject), 'observed': len(subject) - len(findings), 'unobserved': len(findings), **Counter(r['rule'] for r in findings)},
            'cannotSee': {'anonymousClassMethods': sorted(anonymous), 'classesNotInRegistry': sorted(set(engine.unknown)), 'observationsNotPlaced': sorted(unplaced)},
            'unobserved': [{**r, 'file': f'{r["module"]}/src/main/java/{source[r["owner"]]}'} for r in findings]}


def observation_calls(engine):
    """Every call that begins an observation or continues one, by file, in the order the source has them."""
    starts = set()
    for observer in (OBSERVER, METHOD_OBSERVER):
        declared = next(t for t in engine.call('java_file_outline', fqn=observer)['types'] if t['fqn'] == observer)
        starts |= {(observer, m['name']) for m in declared['members'] if m['kind'] == 'method'
                   and (OBSERVATION.split('.')[-1] in m['signature'].split('(')[0] or m['name'] in ARGUMENT_CHECKS)}
    names = sorted(starts | {(OBSERVATION, n) for n in USES_RESULT | {'observe'}})
    by_file = defaultdict(list)
    with ThreadPoolExecutor(4) as pool:
        for (owner, name), sites in zip(names, pool.map(lambda n: engine.sites('jvm_find_method', ownerFqn=n[0], methodName=n[1]), names)):
            for path, module, line, c in sites:
                if c.get('role') != 'declaration':
                    by_file[(module, path)].append({'at': (line, c['column']), 'name': name, 'starts': owner != OBSERVATION,
                                                    'method': (c.get('enclosingClassFqn') or path, c.get('enclosingMemberSig'))})
    for calls in by_file.values():
        calls.sort(key=lambda c: c['at'])
    return by_file


def ignored_results(engine):
    """Step 2. A check's result is used when the next call after it, observe(Level) aside, is one that uses a result."""
    calls, findings, unfound = observation_calls(engine), [], []
    for check in engine.checks:
        path = check['file'].split('/src/main/java/')[1][:-5].replace('/', '.')
        here = calls[(check['module'], path)]
        on_line = [i for i, c in enumerate(here) if c['at'][0] == check['checkLine'] and c['name'] in ARGUMENT_CHECKS and c['starts']]
        if not on_line:
            unfound.append(f'{check["file"]}:{check["checkLine"]}')
            continue
        check['spans'], ignored = [], False
        for i in on_line:
            after = [c for c in here[i + 1:i + 2] if c['method'] == here[i]['method']]
            check['spans'].append((check['checkLine'], after[0]['at'][0] if after else check['checkLine']))
            following = next((c for c in here[i + 1:] if c['name'] != 'observe'), None)
            # a filter's predicate is the result itself
            ignored |= here[i]['name'] == 'arguments' and not (
                following and not following['starts'] and following['method'] == here[i]['method'])
        if ignored:
            findings.append({'rule': 'ARGUMENT_RESULT_IGNORED', **{k: v for k, v in check.items() if k != 'spans'}})
    findings.sort(key=lambda r: (r['file'], r['checkLine'], r['id']))
    return {'counts': {'checks': len(engine.checks), 'ignored': len(findings)}, 'cannotSee': sorted(unfound), 'ignored': findings}


def arguments_left_out(engine):
    """Step 3. A check reads an argument inside its lambda, so the engine calls that use CAPTURED."""
    methods = defaultdict(list)
    for check in engine.checks:
        methods[check['id']].append(check)
    engine.flow = flow = {m['signature']: m for m in engine.parameters(sorted({f'{c["owner"]}#{c["method"]}' for c in engine.checks}), 'full')}
    findings, unnamed = [], []
    for method, checks in methods.items():
        spans = [s for c in checks for s in c.get('spans', [])]
        checked = {p['name'] for p in flow[method]['parameters'] for u in p['uses']
                   if u['kind'] == 'CAPTURED' and any(first <= u['line'] <= last for first, last in spans)}
        row = {k: v for k, v in checks[0].items() if k not in ('checkLine', 'spans')}
        left_out = [a for a in row['arguments'] if a not in checked]
        if left_out:
            findings.append({'rule': 'ARGUMENT_LEFT_OUT', **row, 'leftOut': left_out})
        if row['unnamedArguments']:
            unnamed.append(f'{row["file"]}:{row["line"]}')
    findings.sort(key=lambda r: (r['file'], r['line'], r['id']))
    return {'counts': {'methods': len(methods), 'withArgumentsLeftOut': len(findings), 'argumentsLeftOut': sum(len(f['leftOut']) for f in findings)},
            'cannotSee': sorted(unnamed), 'leftOut': findings}


def constraints_and_names(engine):
    """Step 4. Pairs each argument a check reads with the constraint that reads it, by the line its name string is on."""
    def subtypes(kind):
        d = engine.call('java_find_subtypes', fqn=kind, maxSubtypes=5000, view='full')
        if d['truncated']:
            raise SystemExit(f'{kind}: {d["returned"]} of {d["subtypeCount"]} subtypes')
        return [kind] + [s['fqn'] for s in d['subtypes']]

    with ThreadPoolExecutor(4) as pool:
        naming = pool.submit(engine.call, 'java_string_values', methods=[CONSTRAINTS + '#*'], parameter='name', view='full', depth=0)
        kind_of = {}
        for kind, names in zip(CHECKED_BY, pool.map(subtypes, CHECKED_BY)):
            for name in names:
                kind_of.setdefault(name, kind)
    constraints = defaultdict(list)
    for site in naming.result()['sites']:
        source = site['at'].rsplit(':', 1)[0]
        for value in site['values']:
            for place in value['from']:
                at, line = place.rsplit(':', 1)
                if at == source:
                    constraints[source].append((int(line), site['method'].split('#')[1], None if value.get('holes') else value['value']))
    engine.kind_of, engine.constraints, engine.reading = kind_of, constraints, {}
    methods = defaultdict(list)
    for check in engine.checks:
        methods[check['id']].append(check)
    findings, unpaired, paired = [], [], 0
    for method, checks in methods.items():
        row = {k: v for k, v in checks[0].items() if k not in ('checkLine', 'spans')}
        types, spans = parameter_types(method), [s for c in checks for s in c.get('spans', [])]
        here = constraints[row['file'].split('/src/main/java/')[1]]
        for p in engine.flow[method]['parameters']:
            argument = p['name']
            if argument not in row['arguments']:
                continue
            reading, unclear = set(), False
            for use in p['uses']:
                end = next((last for first, last in spans if first <= use['line'] <= last), None)
                if use['kind'] != 'CAPTURED' or end is None:
                    continue
                after = [c for c in here if use['line'] <= c[0] <= end]
                nearest = [c for c in after if c[0] == min(a[0] for a in after)]
                same = [c for c in nearest if c[2] and (c[2] == argument or c[2].startswith(argument + '.'))]
                unclear |= not same and len(nearest) != 1
                reading |= set(same or (nearest if len(nearest) == 1 else []))
            if not reading:
                if unclear:
                    unpaired.append(f'{row["file"]}:{row["line"]} {argument}')
                continue
            paired += 1
            engine.reading[(method, argument)] = {c[1].removesuffix('OrNull') for c in reading}
            found = {**row, 'argument': argument, 'checkedBy': sorted(f'{c[1]}:{c[2]}' for c in reading)}
            declared = types[p['index']]
            kind = kind_of.get(declared[1:-1].replace('/', '.').replace('$', '.')) if declared[0] == 'L' else None
            if kind and not {c[1].removesuffix('OrNull') for c in reading} & CHECKED_BY[kind]:
                findings.append({'rule': 'CONSTRAINT_TOO_WEAK', **found, 'kind': kind.split('.')[-1], 'expected': sorted(CHECKED_BY[kind])})
            named = [c[2] for c in reading if c[1] not in CONDITIONS]
            if named and None not in named and argument not in {n.split('.')[0] for n in named}:
                findings.append({'rule': 'REPORTED_UNDER_ANOTHER_NAME', **found})
    findings.sort(key=lambda r: (r['rule'], r['file'], r['line'], r['id'], r['argument']))
    return {'counts': {'argumentsPaired': paired, **Counter(f['rule'] for f in findings)}, 'cannotSee': sorted(unpaired), 'found': findings}


def held_types(engine):
    """For every method of engine.flow: {(signature, parameter index): [the types its collection holds]}.

    The engine numbers a file's tree nodes in source order, so what a container holds follows it directly. The methods
    whose containers do not line up with their descriptors are the second answer."""
    def node(uuid):
        return uuid[:-13], int(uuid.split('-')[-1], 16)

    def declared(fqn, **narrowed):
        try:
            return engine.call('jvm_find_type', fqn=fqn, sourceSet='main', siteKind='signature', mode='sites', lines='none', **narrowed)['files']
        except Refused as e:
            if e.cause == 'THE_TYPE_IS_NOT_IN_THE_REGISTRY':
                return []
            raise

    containers, held, by_member = defaultdict(dict), defaultdict(dict), defaultdict(list)
    with ThreadPoolExecutor(4) as pool:
        graph = pool.submit(engine.call, 'class_graph', view='full', edgeKinds=['type_arg'], sites=True, includeTypes=True, basePackages=[ROOT_PACKAGE])
        for container, files in zip(CONTAINERS, pool.map(declared, CONTAINERS)):
            for f in files:
                for s in f['sites']:
                    unit, n = node(s['uuid'])
                    containers[unit][n] = container
                    by_member[(f['subprojectId'], s['context'].get('enclosingClassFqn') or f['path'], s['context'].get('enclosingMemberSig'))].append((unit, n))
        source = {n['fqn']: n['sourcePath'][:-5].replace('/', '.') for n in graph.result()['nodes'] if n.get('sourcePath')}
        owners, cut = {c['owner'] for c in engine.checks}, defaultdict(set)
        for edge in graph.result()['edges']:
            for s in edge['sites']:
                unit, n = node(s['nodeId'])
                held[unit][n] = edge['target']
            if edge['sitesOmitted'] and edge['target'] in engine.kind_of and edge['source'] in owners:
                cut[edge['target']].add(source[edge['source']])  # the graph lists ten sites an edge: ask for the rest
        targets = sorted(cut)
        for target, files in zip(targets, pool.map(lambda t: declared(t, files=sorted(cut[t])), targets)):
            for f in files:
                for s in f['sites']:
                    unit, n = node(s['uuid'])
                    if n not in containers[unit]:
                        held[unit].setdefault(n, target)

    families = defaultdict(list)
    for signature, m in engine.flow.items():
        name, line = m['method'].split('#')[1].rsplit(':', 1)
        _, _, module, _, rest = signature.split(':', 4)
        families[(module, rest.split('#')[0].replace('/', '.'), name)].append((int(line), signature))
    answer, apart = {}, set()
    for (module, owner, name), overloads in families.items():
        outer, last = [], None
        for unit, n in sorted(by_member[(module, owner, owner.split('.')[-1] if name == '<init>' else name)]):
            if last and last[0] == unit and n <= last[1]:
                continue  # inside the container before it
            holds, end, k = [], n, n + 1
            while k - end <= 2:  # a nested container or a wildcard takes one position of its own
                if k in containers[unit] or k in held[unit]:
                    holds.append(held[unit].get(k) or containers[unit][k])
                    end = k
                k += 1
            outer.append((containers[unit][n], holds))
            last = unit, end
        expected = []
        for _, signature in sorted(overloads):
            for i, t in [(None, signature.rsplit(')', 1)[1])] + list(enumerate(parameter_types(signature))):
                if t[1:-1].replace('/', '.') in CONTAINERS:
                    expected.append(((signature, i), t[1:-1].replace('/', '.')))
        if [c for _, c in expected] != [c for c, _ in outer]:
            apart |= {signature for _, signature in overloads}
            continue
        answer.update({key: holds for (key, _), (_, holds) in zip(expected, outer)})
    return answer, apart


def statements(engine, row):
    asked = {'fqn': row['owner'], 'member': row['owner'].split('.')[-1] if row['method'] == '<init>' else row['method'], 'sourceSet': 'main'}
    try:
        return engine.call('statement_outline', **asked)['statements']
    except Refused as e:
        if e.cause != 'THE_MEMBER_IS_OVERLOADED':
            raise
    def members(types):
        for t in types:
            yield from t.get('members', [])
            yield from members(t.get('nestedTypes', []))
    unit = engine.call('java_file_outline', fqn=row['owner'])
    one = next(m for m in members(unit['types']) if m['kind'] in ('method', 'constructor') and m['startLine'] <= row['line'] <= m['endLine'])
    return engine.call('statement_outline', fqn=row['owner'], declarationId=one['nodeId'], unitDigest=unit['unitDigest'], sourceSet='main')['statements']


def innermost(body, line):
    around = [s for s in body if s['startLine'] <= line <= s['endLine'] and s['kind'] != 'BlockTree']
    return min(around, key=lambda s: (s['endLine'] - s['startLine'], -s['depth']), default=None)


def header_end(body, statement):
    """The last line that works on what the statement reads: an if's condition says nothing about its branches."""
    if statement['kind'] != 'IfTree':
        return statement['endLine']
    return min((s['startLine'] for s in body if s['parentId'] == statement['nodeId']), default=statement['endLine'])


def unchecked_elements(engine):
    """Step 5. A collection's elements are checked by a constraint on the whole of it, by a filter, or in a loop over it."""
    holds, apart = held_types(engine)
    methods = defaultdict(list)
    for check in engine.checks:
        methods[check['id']].append(check)
    open_questions, findings, unread, collections = defaultdict(list), [], [], 0
    for method, checks in methods.items():
        row = {k: v for k, v in checks[0].items() if k not in ('checkLine', 'spans')}
        types = parameter_types(method)
        for p in engine.flow[method]['parameters']:
            if p['name'] not in row['arguments'] or types[p['index']][1:-1].replace('/', '.') not in CONTAINERS:
                continue
            collections += 1
            if method in apart:
                unread.append(f'{row["file"]}:{row["line"]} {p["name"]}')
                continue
            kinds = {engine.kind_of[t] for t in holds[(method, p['index'])] if t in engine.kind_of}
            constraints = engine.reading.get((method, p['name']))
            fitting = set().union(*(CHECKED_BY[k] for k in kinds))
            if not kinds or constraints is None or constraints & (CHECKS_ELEMENTS | fitting):
                continue
            found = {'rule': 'ELEMENTS_NOT_CHECKED', **row, 'argument': p['name'],
                     'holds': [t for t in holds[(method, p['index'])] if t in engine.kind_of], 'checkedBy': sorted(constraints)}
            reads = {u['line'] for u in p['uses'] if u['kind'] == 'READ'}
            later = sorted({c['checkLine'] for c in checks if any(r <= c['checkLine'] for r in reads)})
            if later:
                open_questions[method].append((found, reads, later, fitting))
            else:
                findings.append(found)
    with ThreadPoolExecutor(4) as pool:
        asked = list(open_questions.values())
        for questions, body in zip(asked, pool.map(lambda q: statements(engine, q[0][0]), asked)):
            for found, reads, later, fitting in questions:
                here = engine.constraints[found['file'].split('/src/main/java/')[1]]
                elementwise = set()
                # the statements that read the collection: a chain over it, or a loop whose header names it
                reading = [innermost(body, r) for r in reads]
                for line in later:
                    if any(s and s['startLine'] <= line <= header_end(body, s) for s in reading):
                        end = min([innermost(body, line)['endLine']] + [n - 1 for n in later if n > line])
                        elementwise |= {c[1].removesuffix('OrNull') for c in here if line <= c[0] <= end}
                if not elementwise & fitting:
                    findings.append({**found, 'elementsCheckedBy': sorted(elementwise)})
    findings.sort(key=lambda r: (r['file'], r['line'], r['id'], r['argument']))
    return {'counts': {'collectionArguments': collections, 'ELEMENTS_NOT_CHECKED': len(findings)}, 'cannotSee': sorted(unread), 'found': findings}


if __name__ == '__main__':
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument('checkout', help='path of the checkout to review')
    engine = Engine(os.path.realpath(p.parse_args().checkout))

    def step(number, work, say):
        start, calls = time.time(), engine.calls
        result = work(engine)
        print(f'step {number}: {say(result)} ({time.time() - start:.1f}s, {engine.calls - calls} engine calls)', file=sys.stderr)
        return result

    step(0, refresh_model, str)
    found = step(1, unobserved_arguments, lambda r: r['counts'])
    ignored = step(2, ignored_results, lambda r: r['counts'])
    found['counts'].update(ignoredResults=ignored['counts']['ignored'])
    found['cannotSee']['checksNotFound'] = ignored['cannotSee']
    found['ignoredResults'] = ignored['ignored']
    left_out = step(3, arguments_left_out, lambda r: r['counts'])
    found['counts'].update({k: v for k, v in left_out['counts'].items() if k != 'methods'})
    found['cannotSee']['compactConstructors'] = left_out['cannotSee']
    found['argumentsLeftOut'] = left_out['leftOut']
    described = step(4, constraints_and_names, lambda r: r['counts'])
    found['counts'].update(described['counts'])
    found['cannotSee']['argumentsNotPaired'] = described['cannotSee']
    found['constraintsAndNames'] = described['found']
    elements = step(5, unchecked_elements, lambda r: r['counts'])
    found['counts'].update(elements['counts'])
    found['cannotSee']['elementsNotRead'] = elements['cannotSee']
    found['elementsNotChecked'] = elements['found']
    json.dump(found, sys.stdout, indent=1)
