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
# The methods of InvariantObservation that act on the result or answer it; observe(Level) only counts.
ACTS = {'throwWhenInvalid', 'whenValid', 'whenNotValid'}
ANSWERS = {'isNotValid', 'violations', 'violationNames', 'violationNamesRemovingPrefix'}
# What runs when an argument is checked cannot check its own without calling itself. Prefixes: a class, or a package.
OBSERVING = tuple(f'com.naturalist.observability.{n}.' for n in ('Observer', 'MethodObserver', 'Constraints',
                  'InvariantObservation', 'Metric', 'constraints'))
JUNIT = {'org.junit.jupiter.api.' + n for n in ('Test', 'RepeatedTest', 'TestFactory', 'TestTemplate', 'BeforeEach',
         'AfterEach', 'BeforeAll', 'AfterAll')} | {'org.junit.jupiter.params.ParameterizedTest'}
# Build tooling, test tooling and operator tools. The *-repository-test, *-test-context and *-mock stand-ins stay in.
LEFT_OUT = {'tooling/naturalist-rewrite', 'kernels/framework-test', 'kernels/persistence-test', 'kernels/observation-test',
            'adapters/spring-console-test', 'adapters/spring-test-data', 'apps/test-db-seeder', 'apps/eol-importer'}
METRICS_CAP, PACKED, FLOW_BATCH = 500, 700, 2500


class Refused(Exception):
    def __init__(self, tool, cause, body, stderr):
        super().__init__(f'{tool}: {stderr.strip()[:400]}')
        self.cause, self.body = cause, body


class Engine:
    def __init__(self, root):
        self.root, self.envelope, self.calls, self.unknown = root, None, 0, []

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
        found, total = [], None
        while True:
            d = self.call(tool, sourceSet='main', mode='sites', **args)
            total = d['totalMatches'] if total is None else total
            found += [(f['path'], f['subprojectId'], s['line'], s['context']) for f in d['files'] for s in f.get('sites', [])]
            if not d.get('nextCursor'):
                break
            args['cursor'] = d['nextCursor']
        if len(found) != total:
            raise SystemExit(f'{tool} {args}: {len(found)} of {total} sites')
        return found

    def parameters(self, methods):
        while methods:
            try:
                return self.call('java_parameter_flow', methods=methods, sourceSet='main')['methods']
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


def junit_sites(engine):
    used = set()
    for package in sorted({a.rsplit('.', 1)[0] for a in JUNIT}):
        try:
            used |= {t['fqn'] for t in engine.call('jvm_find_type', package=package, sourceSet='main')['types']}
        except Refused as e:
            print(f'junit package {package}: {e.cause}', file=sys.stderr)
            used |= {a for a in JUNIT if a.startswith(package)}
    return [s for a in sorted(used & JUNIT) for s in engine.sites('jvm_find_type', fqn=a)]


def unobserved_arguments(engine):
    """Step 1."""
    pool = ThreadPoolExecutor(4)
    def calls(owner, *names):
        return [pool.submit(engine.sites, 'jvm_find_method', ownerFqn=owner, methodName=n) for n in names]

    by_observer, by_method_observer = calls(OBSERVER, *ARGUMENT_CHECKS), calls(METHOD_OBSERVER, *ARGUMENT_CHECKS)
    creating = calls(OBSERVER, 'forMethod')
    testing = pool.submit(junit_sites, engine)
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
    methods, at = {}, defaultdict(list)
    for batch in pool.map(engine.parameters, [names[i:i + FLOW_BATCH] for i in range(0, len(names), FLOW_BATCH)]):
        for m in batch:
            _, _, module, _, rest = m['signature'].split(':', 4)
            if module in LEFT_OUT:
                continue
            name, line = m['method'].split('#')[1].rsplit(':', 1)
            row = {'module': module, 'owner': rest.split('#')[0].replace('/', '.'), 'method': name, 'line': int(line),
                   'arguments': [p['name'] for p in m['parameters']], 'unnamedArguments': m.get('parametersUnread', 0), 'id': m['signature']}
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


def masked(java):
    """The source with comments, strings and characters blanked, every offset and line kept."""
    return re.sub(r'//[^\n]*|/\*.*?\*/|"""(?:\\.|.)*?"""|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])+\'',
                  lambda m: re.sub(r'[^\n]', ' ', m.group()), java, flags=re.S)


def after_group(text, i):
    """The offset after the bracket that closes the one at i."""
    depth = 0
    while True:
        depth += (text[i] in '([{') - (text[i] in ')]}')
        i += 1
        if not depth:
            return i


def result_of(text, call, opening):
    """What becomes of the check whose '.arguments' starts at call: used, ignored, or None when it is handed on."""
    end, chain = after_group(text, opening), []
    while (link := re.compile(r'\s*\.\s*(?:<[^()]*?>\s*)?(\w+)\s*(?=\()').match(text, end)):
        chain.append(link.group(1))
        end = after_group(text, link.end())
    if ACTS & set(chain):
        return 'used'
    start, depth = call, 0
    while True:  # back to where the expression's statement, or the bracket around it, begins
        c = text[start - 1]
        if not depth and c in ';{}([,':
            break
        depth += (c in ')]') - (c in '([')
        start -= 1
    before, follows = text[start:call], text[end:].lstrip()[:1]
    answered = bool(ANSWERS & set(chain)) or text[call:opening].strip(' .\n') == 'validArguments'
    bare = text[start - 1] in ';{}' and follows == ';'
    held = re.match(r'\s*(?:final\s+)?(?:[\w.<>?,\s\[\]]+\s)?(\w+)\s*=(?!=)', before) if bare else None
    if held:
        rest, depth, stop = text[end:], 0, end
        while depth >= 0 and stop < len(text):
            depth += (text[stop] == '{') - (text[stop] == '}')
            stop += 1
        rest, name = text[end:stop], held.group(1)
        if answered:
            return 'used' if re.search(rf'\b{name}\b', rest) else 'ignored'
        if re.search(rf'\b{name}\s*\.\s*(?:observe\s*\([^()]*\)\s*\.\s*)?(?:{"|".join(sorted(ACTS | ANSWERS))})\b', rest):
            return 'used'
        return None if re.search(rf'\b{name}\b(?!\s*\.)', rest) else 'ignored'
    if bare and re.match(r'\s*[\w.]+(?:\([^()]*\))?\s*$', before) and not re.match(r'\s*(return|throw|yield)\b', before):
        return 'ignored'
    return 'used' if answered else None


def ignored_results(engine):
    """Step 2. Reads each check from the line the engine gives; step 0 made sure the lines are current."""
    sources, seen, findings, undecided = {}, Counter(), [], []
    for check in sorted(engine.checks, key=lambda c: (c['file'], c['checkLine'], c['id'])):
        if check['file'] not in sources:
            with open(os.path.join(engine.root, check['file']), encoding='utf-8') as f:
                text = masked(f.read())
            sources[check['file']] = text, [0] + [m.end() for m in re.finditer('\n', text)]
        text, starts = sources[check['file']]
        place = check['file'], check['checkLine']
        calls = re.finditer(rf'\.\s*(?:{"|".join(ARGUMENT_CHECKS)})\s*(?=\()', text[starts[check['checkLine'] - 1]:])
        call = next((m for n, m in enumerate(calls) if n == seen[place]), None)
        seen[place] += 1
        base = starts[check['checkLine'] - 1]
        result = result_of(text, base + call.start(), base + call.end()) if call else None
        if result == 'ignored':
            findings.append({'rule': 'ARGUMENT_RESULT_IGNORED', **check})
        elif not result:
            undecided.append(f'{check["file"]}:{check["checkLine"]}')
    return {'counts': {'checks': len(engine.checks), 'ignored': len(findings), 'undecided': len(undecided)},
            'cannotSee': undecided, 'ignored': findings}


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
    found['cannotSee']['resultsHandedOn'] = ignored['cannotSee']
    found['ignoredResults'] = ignored['ignored']
    json.dump(found, sys.stdout, indent=1)
