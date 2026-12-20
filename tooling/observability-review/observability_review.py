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
Step 6  among the arguments those checks read, list the ones the method uses before it checks them.
          ARGUMENT_USED_BEFORE_CHECK
        An argument Spring itself supplies to an endpoint (Model, request, response, redirect attributes) is
        not an argument to observe in steps 1 and 3; in any other method it is. Nor are the arguments Spring
        injects when the app starts: those of a bean class's constructor and of a @Bean method.
With --base, only the findings in methods the checkout changed since that commit are reported, uncommitted and
untracked files included.
        Rules: docs/observability-standards-next.md

The findings go to stdout as JSON, the same for the same code; timings go to stderr.
"""
import argparse
import glob
import http.client
import json
import os
import re
import subprocess
import sys
import threading
import time
from collections import Counter, defaultdict
from concurrent.futures import Future, ThreadPoolExecutor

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
# The classes Spring constructs; @DomainService is ours, registered by DomainServiceScan. Spring binds the arguments of
# a @ConfigurationProperties class from configuration, where a value may be missing, so those are still observed.
BEANS = ['org.springframework.stereotype.' + n for n in ('Component', 'Service', 'Controller', 'Repository')] + [
         'org.springframework.web.bind.annotation.' + n for n in ('RestController', 'ControllerAdvice', 'RestControllerAdvice')] + [
         'org.springframework.context.annotation.Configuration', 'org.springframework.boot.autoconfigure.SpringBootApplication',
         'com.naturalist.infrastructure.DomainService']
INJECTED = ['org.springframework.context.annotation.Bean', 'org.springframework.beans.factory.annotation.Autowired']
# What runs when an argument is checked cannot check its own without calling itself. Prefixes: a class, or a package.
OBSERVING = tuple(f'com.naturalist.observability.{n}.' for n in ('Observer', 'MethodObserver', 'Constraints',
                  'InvariantObservation', 'Metric', 'constraints'))
JUNIT = {'org.junit.jupiter.api.' + n for n in ('Test', 'RepeatedTest', 'TestFactory', 'TestTemplate', 'BeforeEach',
         'AfterEach', 'BeforeAll', 'AfterAll')} | {'org.junit.jupiter.params.ParameterizedTest'}
# Build tooling, test tooling and operator tools. The *-repository-test, *-test-context and *-mock stand-ins stay in.
LEFT_OUT = {'tooling/naturalist-rewrite', 'kernels/framework-test', 'kernels/persistence-test', 'kernels/observation-test',
            'adapters/spring-console-test', 'adapters/spring-test-data', 'apps/test-db-seeder', 'apps/eol-importer'}
METRICS_CAP, PACKED, FLOW_BATCH = 500, 700, 2500
AT_ONCE = 6  # engine calls running together, whichever step asks
# Each call starts a JVM that lives a quarter of a second, too short for the optimizing compiler to pay for itself.
QUICK_START = {**os.environ, 'KECLI_OPTS': f'-XX:TieredStopAtLevel=1 {os.environ.get("KECLI_OPTS", "")}'.strip()}


def parameter_types(signature):
    return re.findall(r'\[*(?:L[^;]+;|[BCDFIJSZ])', signature.split('#', 1)[1].split(')')[0].split('(')[1])


class Refused(Exception):
    def __init__(self, tool, cause, body, stderr):
        super().__init__(f'{tool}: {stderr.strip()[:400]}')
        self.cause, self.body = cause, body


class Unanswered(Exception):
    """The open connection gave no plain answer; kecli is asked instead."""


class Connection:
    """The engine server on this machine, asked over HTTP as the Kaname plugin asks it: no JVM to start for each call.

    The plugin's own helper hands over the header the server admits a caller by, and only for the address the running
    engine recorded as its own. It is held in memory: never printed, never written."""

    def __init__(self):
        self.port, self.each = int(os.environ.get('KANAME_SERVER_PORT') or 8765), threading.local()
        helpers = glob.glob(os.path.expanduser('~/.claude/plugins/cache/kaname/kaname-engine/*/bin/token-header'))
        if not helpers:
            raise Unanswered('the Kaname plugin is not installed')
        newest = max(helpers, key=lambda h: [int(n) for n in re.findall(r'\d+', h.split('/')[-3])])
        r = subprocess.run(['sh', newest, '--dial', f'http://127.0.0.1:{self.port}'], capture_output=True, text=True, timeout=10)
        if r.returncode:
            raise Unanswered(r.stderr.strip()[:300])
        self.headers = {**json.loads(r.stdout), 'Content-Type': 'application/json', 'Accept': 'application/json, text/event-stream'}
        opened, session = self.post('initialize', {'protocolVersion': '2025-06-18', 'capabilities': {},
                                                   'clientInfo': {'name': 'observability-review', 'version': '1'}}, 10)
        self.headers['MCP-Protocol-Version'] = opened['protocolVersion']
        if session:
            self.headers['Mcp-Session-Id'] = session
        self.post('notifications/initialized', None, 10)

    def post(self, method, params, timeout):
        message = {'jsonrpc': '2.0', 'method': method}
        if params is not None:
            message |= {'id': 1, 'params': params}
        kept = hasattr(self.each, 'http')
        try:
            if not kept:
                self.each.http = http.client.HTTPConnection('127.0.0.1', self.port)
            line = self.each.http
            line.timeout = timeout
            if line.sock:
                line.sock.settimeout(timeout)
            line.request('POST', '/mcp', json.dumps(message), self.headers)
            response = line.getresponse()
            body = response.read()
            if response.status not in (200, 202):
                raise Unanswered(f'{method}: HTTP {response.status}')
            if 'event-stream' in (response.getheader('Content-Type') or ''):  # a long call: progress, then the answer
                body = [line[5:] for line in body.decode().splitlines() if line.startswith('data:')][-1]
            answer = json.loads(body) if body else {}
        except (OSError, http.client.HTTPException, ValueError, IndexError) as e:
            if hasattr(self.each, 'http'):
                self.each.http.close()
                del self.each.http
            if kept and isinstance(e, (ConnectionError, http.client.RemoteDisconnected)):
                return self.post(method, params, timeout)  # the server had closed the idle line: once more on a new one
            raise Unanswered(f'{method}: {type(e).__name__}') from None
        if 'error' in answer:
            raise Unanswered(f'{method}: {answer["error"].get("message", "")[:300]}')
        return answer.get('result'), response.getheader('Mcp-Session-Id')

    def ask(self, tool, timeout, args):
        result, _ = self.post('tools/call', {'name': tool, 'arguments': args}, timeout)
        answer = result.get('structuredContent')
        if result.get('isError') or not isinstance(answer, dict):
            raise Unanswered(f'{tool}: no structured answer')
        whole = (answer.get('answerBudget') or {}).get('answerUri')
        if not whole:
            return answer
        # past the server's limit the lists come folded; the whole answer is read page by page
        pages, total = [], None
        while whole:
            page, _ = self.post('resources/read', {'uri': whole}, timeout)
            pages.append(page['contents'][0]['text'])
            total, whole = page['_meta']['total'], page['_meta'].get('nextUri')
        text = ''.join(pages)
        if len(text.encode('utf-16-le')) // 2 != total:  # the server counts as Java does
            raise Unanswered(f'{tool}: the pages hold {len(text)} of {total} characters')
        return json.loads(text)


class Engine:
    def __init__(self, root):
        self.connection, self.by_kecli = None, 0
        try:
            self.connection = Connection()
        except (Unanswered, OSError, ValueError, KeyError, subprocess.TimeoutExpired) as e:
            print(f'asking through kecli, which is slower: {type(e).__name__} {e if isinstance(e, Unanswered) else ""}', file=sys.stderr)
        self.root, self.envelope, self.calls, self.unknown, self.asked = root, None, 0, [], {}
        self.lock, self.running = threading.Lock(), threading.Semaphore(AT_ONCE)

    def call(self, tool, timeout=40, **args):
        """The engine's answer. Once step 0 has fixed the model, a question asked twice is put to the engine once."""
        if not self.envelope:
            return self.ask(tool, timeout, args)
        args['envelope'] = self.envelope  # never an answer about another checkout
        question = json.dumps([tool, args], sort_keys=True)
        with self.lock:
            answer, first = self.asked.get(question), question not in self.asked
            if first:
                answer = self.asked[question] = Future()
        if first:
            try:
                answer.set_result(self.ask(tool, timeout, args))
            except BaseException as e:
                answer.set_exception(e)
        return answer.result()

    def ask(self, tool, timeout, args):
        with self.running:
            self.calls += 1
            if self.connection:
                try:
                    answer = self.connection.ask(tool, timeout, args)
                    if 'refusal' not in answer:
                        return answer
                    raise Refused(tool, answer['refusal'].get('cause', ''), answer, json.dumps(answer['refusal']))
                except (Unanswered, KeyError, ValueError) as e:
                    print(f'asked again through kecli: {e}', file=sys.stderr)
            self.by_kecli += 1
            r = subprocess.run(['kecli', tool, json.dumps(args), '--whole', '--timeout-seconds', str(timeout)],
                               capture_output=True, text=True, cwd=self.root, env=QUICK_START)
        if r.returncode:
            body = json.loads(r.stdout) if r.stdout.startswith('{') else {}
            raise Refused(tool, body.get('refusal', {}).get('cause', ''), body, r.stderr)
        return json.loads(r.stdout)

    def graph(self):
        """Every type, what it extends and implements, and every type argument with its tree position."""
        return self.call('class_graph', view='full', edgeKinds=['extends', 'implements', 'type_arg'], sites=True,
                         includeTypes=True, basePackages=[ROOT_PACKAGE])

    def sites(self, tool, **args):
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

    def parameters(self, methods):
        while methods:
            try:
                return self.call('java_parameter_flow', methods=methods, sourceSet='main', view='full')['methods']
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
    done = None
    if engine.connection:
        # re-reads the files that changed and those that depend on them; the engine builds in full when it must
        try:
            built = engine.connection.ask('envelope_build', 600, {'projectRoot': engine.root, 'incremental': True})
        except Unanswered as e:
            print(f'step 0: {e}; building through kaname', file=sys.stderr)
        else:
            if 'refusal' in built:  # a build is running, a session is open: not ours to work around
                raise SystemExit(f'step 0: the model is {before} and could not be refreshed: {json.dumps(built["refusal"])[:1500]}')
            part = built.get('incrementalRefresh') or {}
            done = (f'{part["differing"]} changed files and {part["dependents"]} that depend on them re-read' if part.get('refreshed')
                    else f'rebuilt in full ({part.get("cause", "no model to refresh")})')
    if not done:  # kecli does not offer the refresh
        built = subprocess.run(['kaname', 'analyze', engine.root], capture_output=True, text=True, cwd=engine.root)
        if built.returncode:
            raise SystemExit(f'step 0: the model is {before} and could not be rebuilt.\n{(built.stderr or built.stdout).strip()[-1500:]}')
        done = 'rebuilt in full'
    found = recorded()
    after = verdict(found[0]) if len(found) == 1 else 'MISSING'
    if after != 'FRESH':
        raise SystemExit(f'step 0: the model is still {after} after it was {done}')
    engine.envelope = found[0]
    return f'model was {before}: {done}'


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
    pool = ThreadPoolExecutor(AT_ONCE)
    def calls(owner, *names):
        return [pool.submit(engine.sites, 'jvm_find_method', ownerFqn=owner, methodName=n) for n in names]

    by_observer, by_method_observer = calls(OBSERVER, *ARGUMENT_CHECKS), calls(METHOD_OBSERVER, *ARGUMENT_CHECKS)
    creating = calls(OBSERVER, 'forMethod')
    testing = pool.submit(annotation_sites, engine, JUNIT)
    serving = pool.submit(annotation_sites, engine, ENDPOINT)
    beans, injected = pool.submit(annotation_sites, engine, BEANS), pool.submit(annotation_sites, engine, INJECTED)
    every = [n for n in engine.graph()['nodes'] if n.get('declaredInSource') and n['language'] == 'java']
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
    methods, supplied, at, flow = {}, {}, defaultdict(list), {}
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
            flow[row['id']] = m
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
    at_startup = set()
    for path, module, line, c in injected.result():
        owner, member = c.get('enclosingClassFqn') or path, c.get('enclosingMemberSig')
        declared = [r for r in at[(module, owner, '<init>' if member == owner.split('.')[-1] else member)] if r['line'] >= line]
        if c.get('position') == 'annotation' and declared:
            at_startup.add(min(declared, key=lambda r: r['line'])['id'])
    for path, module, _, c in beans.result():
        constructors = at[(module, c.get('enclosingClassFqn') or path, '<init>')]
        if c.get('position') == 'annotation' and len(constructors) == 1:  # of several, Spring takes the @Autowired one
            at_startup.add(constructors[0]['id'])
    for i in at_startup:
        methods[i].update(arguments=[], unnamedArguments=0)
    source = {n['fqn']: n['sourcePath'] for n in classes}
    tests = {(module, path) for path, module, _, c in testing.result() if c.get('position') != 'import'}
    having = [r for r in methods.values() if r['arguments'] or r['unnamedArguments'] or r['id'] in at_startup & (direct | through)]
    tested = [r for r in having if (r['module'], source[r['owner']][:-5].replace('/', '.')) not in tests]
    subject = [r for r in tested if not f'{r["owner"]}.'.startswith(OBSERVING)]
    findings = sorted(({'rule': rule(r), **r} for r in subject if rule(r)), key=lambda r: (r['module'], r['owner'], r['line'], r['id']))
    at_fault = {r['id'] for r in findings}
    engine.flow = flow
    passed = {r['id']: r for r in subject if r['id'] not in at_fault}
    engine.checks = [{**passed[i], 'file': f'{passed[i]["module"]}/src/main/java/{source[passed[i]["owner"]]}', 'checkLine': line}
                     for i, line in checks if i in passed]
    return {'counts': {'methods': len(methods), 'withArguments': len(having), 'inJUnitClasses': len(having) - len(tested), 'suppliedAtStartup': len(at_startup), 'doTheObserving': len(tested) - len(subject), 'observed': len(subject) - len(findings), 'unobserved': len(findings), **Counter(r['rule'] for r in findings)},
            'cannotSee': {'anonymousClassMethods': sorted(anonymous), 'classesNotInRegistry': sorted(set(engine.unknown)), 'observationsNotPlaced': sorted(unplaced)},
            'unobserved': [{**r, 'file': f'{r["module"]}/src/main/java/{source[r["owner"]]}'} for r in findings]}


def observation_calls(engine):
    """Every call that begins an observation or continues one, by file, in the order the source has them."""
    starts = set()
    for observer in (OBSERVER, METHOD_OBSERVER):
        declared = next(t for t in engine.call('java_file_outline', fqn=observer)['types'] if t['fqn'] == observer)
        starts |= {(observer, m['name']) for m in declared['members'] if m['kind'] == 'method' and 'private' not in m['signature'].split('(')[0]
                   and (OBSERVATION.split('.')[-1] in m['signature'].split('(')[0] or m['name'] in ARGUMENT_CHECKS)}
    names = sorted(starts | {(OBSERVATION, n) for n in USES_RESULT | {'observe'}})
    by_file = defaultdict(list)
    with ThreadPoolExecutor(AT_ONCE) as pool:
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
    flow = engine.flow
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


def kinds_and_constraints(engine):
    """The framework kind of every type, and every constraint call by file: (line of its name string, constraint, name)."""
    naming = engine.call('java_string_values', methods=[CONSTRAINTS + '#*'], parameter='name', view='full', depth=0)
    below = defaultdict(set)
    for edge in engine.graph()['edges']:
        if edge['kind'] != 'type_arg':
            below[edge['target']].add(edge['source'])
    kind_of = {}
    for kind in CHECKED_BY:
        reached = [kind]
        for name in reached:
            reached += below[name] - set(reached)
        for name in reached:
            kind_of.setdefault(name, kind)
    constraints = defaultdict(list)
    for site in naming['sites']:
        source = site['at'].rsplit(':', 1)[0]
        for value in site['values']:
            for place in value['from']:
                at, line = place.rsplit(':', 1)
                if at == source:
                    constraints[source].append((int(line), site['method'].split('#')[1], None if value.get('holes') else value['value']))
    return kind_of, constraints


def constraints_and_names(engine):
    """Step 4. Pairs each argument a check reads with the constraint that reads it, by the line its name string is on."""
    kind_of, constraints = kinds_and_constraints(engine)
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


def node(uuid):
    return uuid[:-13], int(uuid.split('-')[-1], 16)


def declared(engine, fqn, **narrowed):
    try:
        return engine.call('jvm_find_type', fqn=fqn, sourceSet='main', siteKind='signature', mode='sites', lines='none', **narrowed)['files']
    except Refused as e:
        if e.cause == 'THE_TYPE_IS_NOT_IN_THE_REGISTRY':
            return []
        raise


def type_arguments(engine):
    """Every type argument in the project with its tree position, and the declarations naming each container."""
    with ThreadPoolExecutor(AT_ONCE) as pool:
        return engine.graph(), list(pool.map(lambda c: declared(engine, c), CONTAINERS))


def held_types(engine, owners):
    """For every method of engine.flow: {(signature, parameter index): [the types its collection holds]}.

    The engine numbers a file's tree nodes in source order, so what a container holds follows it directly. The methods
    whose containers do not line up with their descriptors are the second answer."""
    containers, held, by_member = defaultdict(dict), defaultdict(dict), defaultdict(list)
    graph, declarations = type_arguments(engine)
    for container, files in zip(CONTAINERS, declarations):
        for f in files:
            for s in f['sites']:
                unit, n = node(s['uuid'])
                containers[unit][n] = container
                by_member[(f['subprojectId'], s['context'].get('enclosingClassFqn') or f['path'], s['context'].get('enclosingMemberSig'))].append((unit, n))
    source = {n['fqn']: n['sourcePath'][:-5].replace('/', '.') for n in graph['nodes'] if n.get('sourcePath')}
    cut = defaultdict(set)
    for edge in graph['edges']:
        if edge['kind'] != 'type_arg':
            continue
        for s in edge['sites']:
            unit, n = node(s['nodeId'])
            held[unit][n] = edge['target']
        if edge['sitesOmitted'] and edge['target'] in engine.kind_of and edge['source'] in owners:
            cut[edge['target']].add(source[edge['source']])  # the graph lists ten sites an edge: ask for the rest
    with ThreadPoolExecutor(AT_ONCE) as pool:
        targets = sorted(cut)
        for target, files in zip(targets, pool.map(lambda t: declared(engine, t, files=sorted(cut[t])), targets)):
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
    methods = defaultdict(list)
    for check in engine.checks:
        methods[check['id']].append(check)
    # only a collection that no constraint covers whole needs to be looked into
    holds, apart = held_types(engine, {methods[m][0]['owner'] for (m, _), by in engine.reading.items() if not by & CHECKS_ELEMENTS
                                       and any(t[1:-1].replace('/', '.') in CONTAINERS for t in parameter_types(m))})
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
    with ThreadPoolExecutor(AT_ONCE) as pool:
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


def used_before_check(engine):
    """Step 6. A use inside any check of the method is not one: a check may read several arguments."""
    methods, findings = defaultdict(list), []
    for check in engine.checks:
        methods[check['id']].append(check)
    for method, checks in methods.items():
        spans = [s for c in checks for s in c.get('spans', [])]
        row = {k: v for k, v in checks[0].items() if k not in ('checkLine', 'spans')}
        for p in engine.flow[method]['parameters']:
            if p['name'] not in row['arguments']:
                continue
            first = min((a for a, b in spans for u in p['uses'] if u['kind'] == 'CAPTURED' and a <= u['line'] <= b), default=None)
            early = sorted({u['line'] for u in p['uses'] if first and row['line'] <= u['line'] < first
                            and not any(a <= u['line'] <= b for a, b in spans)})
            if early:
                findings.append({'rule': 'ARGUMENT_USED_BEFORE_CHECK', **row, 'argument': p['name'], 'usedAt': early, 'checkLine': first})
    findings.sort(key=lambda r: (r['file'], r['line'], r['id'], r['argument']))
    return {'counts': {'ARGUMENT_USED_BEFORE_CHECK': len(findings)}, 'found': findings}


def changed_lines(root, base):
    """By file, the line ranges the checkout changed since it left base. A range (n, n + 1) stands for lines deleted
    between the two: a method holds it only when it holds both."""
    def git(*args):
        r = subprocess.run(['git', '-C', root, '-c', 'core.quotePath=false', *args], capture_output=True, text=True)
        if r.returncode:
            raise SystemExit(f'--base {base}: {r.stderr.strip()}')
        return r.stdout

    changed, path = defaultdict(list), None
    start = git('merge-base', base, 'HEAD').strip()
    for line in git('diff', '-U0', '-M', '--no-ext-diff', '--no-color', '--src-prefix=a/', '--dst-prefix=b/', start, '--', '*.java').splitlines():
        if line.startswith('+++ '):
            path = line[6:].rstrip('\t') if line.startswith('+++ b/') else None
        hunk = re.match(r'@@ -\S+ \+(\d+)(?:,(\d+))? @@', line)
        if hunk and path:
            first, count = int(hunk[1]), int(hunk[2] or 1)
            changed[path].append((first, first + count - 1) if count else (first, first + 1, 'deleted'))
    for path in git('ls-files', '--others', '--exclude-standard', '--', '*.java').splitlines():
        changed[path].append((1, sys.maxsize))
    return changed


def only_changed(engine, found, changed):
    """Keeps the findings in methods that hold a changed line, the method's own comment and annotations included."""
    lists = [k for k, v in found.items() if isinstance(v, list)]
    files = sorted({r['file'] for k in lists for r in found[k]} & set(changed))
    members = defaultdict(list)

    def walk(file, types):
        for t in types:
            members[file] += [(m['startLine'], m['endLine']) for m in t['members'] if m['kind'] != 'field']
            walk(file, t.get('nestedTypes', []))

    with ThreadPoolExecutor(AT_ONCE) as pool:
        for file, outline in zip(files, pool.map(lambda f: engine.call('java_file_outline', path=f), files)):
            walk(file, outline['types'])

    def touched(r):
        around = [m for m in members[r['file']] if m[0] <= r['line'] <= m[1]]
        if not around:
            return r['file'] in changed  # no outline to tell by: report it rather than lose it
        first, last = min(around, key=lambda m: m[1] - m[0])
        return any(first <= c[0] and c[1] <= last if len(c) == 3 else c[0] <= last and first <= c[1] for c in changed[r['file']])

    for k in lists:
        found[k] = [r for r in found[k] if r['file'] in changed and touched(r)]
    return {'filesChanged': len(changed), 'findings': sum(len(found[k]) for k in lists)}


if __name__ == '__main__':
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument('checkout', help='path of the checkout to review')
    p.add_argument('--base', metavar='COMMIT', help='report only what changed since the checkout left this commit or branch')
    options = p.parse_args()
    root = os.path.realpath(options.checkout)
    changed = changed_lines(root, options.base) if options.base else None
    engine = Engine(root)

    began = time.time()

    def step(number, work, say):
        start = time.time()
        result = work(engine)
        print(f'step {number}: {say(result)} ({time.time() - start:.1f}s)', file=sys.stderr)
        return result

    step(0, refresh_model, str)
    # what the later steps ask whatever step 1 finds; each step then finds its answers waiting
    ahead = ThreadPoolExecutor(3)
    for load in (observation_calls, kinds_and_constraints, type_arguments):
        ahead.submit(load, engine)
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
    early = step(6, used_before_check, lambda r: r['counts'])
    found['counts'].update(early['counts'])
    found['usedBeforeCheck'] = early['found']
    if options.base:
        found['change'] = {'base': options.base, **step(7, lambda e: only_changed(e, found, changed), str)}
    json.dump(found, sys.stdout, indent=1)
    print(f'done in {time.time() - began:.1f}s, {engine.calls} engine calls, {engine.by_kecli} through kecli', file=sys.stderr)
