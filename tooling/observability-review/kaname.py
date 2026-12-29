"""What the observability scripts share: the Kaname Engine, and the answers more than one script needs.

Step 0 of every script is refresh_model. A script reads the code through the engine only.
"""
import argparse
from bisect import bisect_left
import glob
import http.client
import json
import os
import re
import subprocess
import sys
import threading
import time
from collections import defaultdict
from concurrent.futures import Future, ThreadPoolExecutor

ROOT_PACKAGE = 'com.naturalist'
OBSERVER = 'com.naturalist.observability.Observer'
METHOD_OBSERVER = 'com.naturalist.observability.MethodObserver'
ARGUMENT_CHECKS = ('arguments', 'validArguments')
OBSERVATION = 'com.naturalist.observability.InvariantObservation'
CONSTRAINTS = 'com.naturalist.observability.Constraints'
# The constraints that check a value of each framework kind, an ...OrNull form counting as its plain one. A type is of
# the first kind it belongs to, and observable is for a type of none of the others.
CHECKED_BY = {
    'com.naturalist.ddd.EntityName': {'entityName', 'identifier'},
    'com.naturalist.ddd.EntityId': {'entityId', 'identifier'},
    'com.naturalist.ddd.NamedValue': {'namedValue', 'emailAddress', 'webAddress', 'valueObject'},
    'com.naturalist.ddd.BehavioralCollection': {'behavioralCollection', 'observableCollection'},
    'com.naturalist.ddd.Named': {'namedEntity'},
    'com.naturalist.ddd.ReadModel': {'readModel'},
    'com.naturalist.ddd.Aggregate': {'aggregate', 'namedEntity'},
    'com.naturalist.ddd.Criteria': {'criteria'},
    'com.naturalist.ddd.Request': {'request'},
    'com.naturalist.ddd.DomainEvent': {'domainEvent'},
    'com.naturalist.ddd.ValueObject': {'valueObject'},
    'com.naturalist.observability.Observable': {'observable', 'namedEntity', 'readModel', 'criteria', 'request', 'domainEvent', 'valueObject',
                                                'aggregate', 'identifier'}}
# The constraints that check every element of a collection.
CHECKS_ELEMENTS = {'identifierSet', 'entityNameCollection', 'entityNameSet', 'entityIdCollection', 'namedValueCollection',
                   'observableCollection', 'valueObjectCollection', 'behavioralCollection'}
# Their names say what the condition is, not which value it reads.
CONDITIONS = {'isTrue', 'isFalse', 'isPresent'}
CONTAINERS = ['java.util.' + n for n in ('Set', 'List', 'Collection', 'Map', 'SequencedMap', 'SequencedSet',
              'SequencedCollection', 'SortedSet', 'Optional')] + ['java.util.stream.Stream', 'java.lang.Iterable']
# The methods of InvariantObservation that use the result; observe(Level) only counts.
USES_RESULT = {'throwWhenInvalid', 'whenValid', 'whenNotValid', 'isNotValid', 'violations', 'violationNames',
               'violationNamesRemovingPrefix'}
# What runs when an argument is checked cannot check its own without calling itself. Prefixes: a class, or a package.
OBSERVING = tuple(f'com.naturalist.observability.{n}.' for n in ('Observer', 'MethodObserver', 'Constraints',
                  'ConstraintCollection', 'ConstraintSet', 'Rule', 'Rules',
                  'InvariantObservation', 'Metric', 'constraints'))
JUNIT = {'org.junit.jupiter.api.' + n for n in ('Test', 'RepeatedTest', 'TestFactory', 'TestTemplate', 'BeforeEach',
         'AfterEach', 'BeforeAll', 'AfterAll')} | {'org.junit.jupiter.params.ParameterizedTest'}
# Build tooling, test tooling and operator tools. The *-repository-test, *-test-context and *-mock stand-ins stay in.
LEFT_OUT = {'tooling/naturalist-rewrite', 'kernels/framework-test', 'kernels/persistence-test', 'kernels/observation-test',
            'adapters/spring-console-test', 'adapters/spring-test-data', 'apps/test-db-seeder', 'apps/eol-importer'}
# The classes Spring constructs; @DomainService is ours, registered by DomainServiceScan. Spring binds the arguments of
# a @ConfigurationProperties class from configuration, where a value may be missing, so it is not one of them.
CONFIGURATION = ['org.springframework.context.annotation.Configuration',
                 'org.springframework.boot.autoconfigure.SpringBootApplication']
BEANS = CONFIGURATION + ['com.naturalist.infrastructure.DomainService'] + [
         'org.springframework.stereotype.' + n for n in ('Component', 'Service', 'Controller', 'Repository')] + [
         'org.springframework.web.bind.annotation.' + n for n in ('RestController', 'ControllerAdvice', 'RestControllerAdvice')]
PROPERTIES = 'org.springframework.boot.context.properties.ConfigurationProperties'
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
        self.trees = {}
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
                whole = self.ask(tool, timeout, args)
                if whole.get('degradedTo'):  # what it left out would read as code that is not there
                    raise RuntimeError(f'{tool} answered with a {whole["degradedTo"]} only: {args}')
                answer.set_result(whole)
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

    def outline(self, **unit):
        """What a file declares, members included. Not naming the view gets a big class answered without its members."""
        return self.call('java_file_outline', view='model', **unit)

    def graph(self):
        """Every type, what it extends and implements, and every type argument with its tree position."""
        return self.call('class_graph', view='full', edgeKinds=['extends', 'implements', 'type_arg'], sites=True,
                         includeTypes=True, basePackages=[ROOT_PACKAGE])

    def sites(self, tool, **args):
        """Every place. Without maxMatchesPerFile the engine lists 50 to a file."""
        found, total = [], None
        while True:
            d = self.call(tool, sourceSet='main', mode='sites', lines='window', maxMatchesPerFile=100_000, **args)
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


def test_classes(engine):
    """(module, file as a dotted name) of every class under src/main that contains JUnit tests."""
    return {(module, path) for path, module, _, c in annotation_sites(engine, JUNIT) if c.get('position') != 'import'}


def observation_calls(engine):
    """Every call that begins an observation or continues one, by file, in the order the source has them."""
    starts = set()
    for observer in (OBSERVER, METHOD_OBSERVER):
        declared = next(t for t in engine.outline(fqn=observer)['types'] if t['fqn'] == observer)
        starts |= {(observer, m['name']) for m in declared['members'] if m['kind'] == 'method' and 'private' not in m['signature'].split('(')[0]
                   and (OBSERVATION.split('.')[-1] in m['signature'].split('(')[0] or m['name'] in (*ARGUMENT_CHECKS, 'validState'))}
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


def declaration(engine, row):
    """The outline of the file a method is in, and the method's own entry there, found by its line."""
    def members(types):
        for t in types:
            yield from t.get('members', [])
            yield from members(t.get('nestedTypes', []))
    unit = engine.outline(fqn=row['owner'])
    return unit, next(m for m in members(unit['types'])
                      if m['kind'] in ('method', 'constructor') and m['startLine'] <= row['line'] <= m['endLine'])


def syntax(engine, row):
    """A method's syntax tree as the compiler resolved it: each node's kind, children, text and lines, with the owner and the
    name of what it calls (methodOwnerFqn, methodName), reads (fieldOwnerFqn, fieldName) or names (typeFqn)."""
    if row['owner'] not in engine.trees:  # one for every method of the class
        read, declared, open_nodes = engine.call('java_class_source', fqn=row['owner'], includeRanges=True), {}, []
        text = read['text'].encode('utf-16-le')  # the engine counts as Java does
        ends = [i for i in range(0, len(text), 2) if text[i:i + 2] == b'\n\0']
        for n in read['ranges']:  # a node comes after the nodes inside it
            first = len(open_nodes)
            while first and open_nodes[first - 1]['start'] >= n['start']:
                first -= 1
            whole = text[2 * n['start']:2 * n['end']].decode('utf-16-le')
            begins = 2 * (n['start'] + len(whole) - len(whole.lstrip()))
            n = {**n, 'children': open_nodes[first:], 'text': whole.strip(), 'line': bisect_left(ends, begins) + 1,
                 'lastLine': bisect_left(ends, 2 * n['end'] - 1) + 1}
            open_nodes[first:] = [n]
            if n['kind'] == 'MethodDeclaration':
                declared[n['uuid']] = n
        engine.trees[row['owner']] = declared
    return engine.trees[row['owner']][declaration(engine, row)[1]['nodeId']]


def statements(engine, row):
    asked = {'fqn': row['owner'], 'member': row['owner'].split('.')[-1] if row['method'] == '<init>' else row['method'], 'sourceSet': 'main'}
    try:
        return engine.call('statement_outline', **asked)['statements']
    except Refused as e:
        if e.cause != 'THE_MEMBER_IS_OVERLOADED':
            raise
    unit, one = declaration(engine, row)
    return engine.call('statement_outline', fqn=row['owner'], declarationId=one['nodeId'], unitDigest=unit['unitDigest'], sourceSet='main')['statements']


def innermost(body, line):
    around = [s for s in body if s['startLine'] <= line <= s['endLine'] and s['kind'] != 'BlockTree']
    return min(around, key=lambda s: (s['endLine'] - s['startLine'], -s['depth']), default=None)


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


def listed(text):
    """The entries of a declaration's list of parameters, split at its own commas."""
    depth, parts = 0, ['']
    for ch in text:
        depth += (ch in '<(') - (ch in '>)')
        if ch == ',' and not depth:
            parts.append('')
        else:
            parts[-1] += ch
    return [p.strip() for p in parts]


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
        for file, outline in zip(files, pool.map(lambda f: engine.outline(path=f), files)):
            walk(file, outline['types'])

    def touched(r):
        if 'lastLine' in r:  # a record, not a method
            return any(c[0] <= r['lastLine'] and r['line'] <= c[1] for c in changed[r['file']])
        around = [m for m in members[r['file']] if m[0] <= r['line'] <= m[1]]
        if not around:
            return r['file'] in changed  # no outline to tell by: report it rather than lose it
        first, last = min(around, key=lambda m: m[1] - m[0])
        return any(first <= c[0] and c[1] <= last if len(c) == 3 else c[0] <= last and first <= c[1] for c in changed[r['file']])

    for k in lists:
        found[k] = [r for r in found[k] if r['file'] in changed and touched(r)]
    return {'filesChanged': len(changed), 'findings': sum(len(found[k]) for k in lists)}


def in_scope(module, unit, tests):
    return module not in LEFT_OUT and (module, unit) not in tests and not f'{unit}.'.startswith(OBSERVING)


class Startup:
    """The code that runs only while the app starts: what leaves it stops the start. That is the methods of a
    @Configuration class, and the constructors of a bean, of a @ConfigurationProperties class and of a class that only
    such code creates."""

    def __init__(self, engine):
        def annotated(names):
            return {(module, c.get('enclosingClassFqn') or path) for path, module, _, c in annotation_sites(engine, names)
                    if c.get('position') == 'annotation'}
        self.engine, self.configuring, self.constructed, self.wired = engine, annotated(CONFIGURATION), annotated([*BEANS, PROPERTIES]), {}

    def runs(self, module, owner, member):
        return (module, owner) in self.configuring or (
            member in ('<init>', owner.rsplit('.', 1)[-1]) and ((module, owner) in self.constructed or self.only_wired(owner)))

    def uses(self, owner, method):
        """Where a method or constructor is called or referred to: the module, class and member of each place."""
        return [(module, c.get('enclosingClassFqn') or path, (c.get('enclosingMemberSig') or '').split('(')[0])
                for path, module, _, c in self.engine.sites('jvm_find_method', ownerFqn=owner, methodName=method)
                if c.get('role') != 'declaration' and module not in LEFT_OUT]

    def only_wired(self, owner):
        if owner not in self.wired:
            self.wired[owner] = False  # two classes that only create each other are created by nothing
            places, simple = [], owner.rsplit('.', 1)[-1]
            for module, creator, member in self.uses(owner, '<init>'):
                if creator != owner or not member:  # one made in a field has no member, and may be made at any time
                    places.append((module, creator, member))
                elif member != simple:  # a factory method of its own; a constructor calling another is no creator
                    places += self.uses(owner, member) or [('', '', '?')]  # called through an interface, perhaps
            self.wired[owner] = bool(places) and all(self.runs(*p) for p in places)
        return self.wired[owner]


def run(description, look, ahead=()):
    """A script's command line: the checkout, and --base to report only what changed. look(engine, step) returns the
    findings; what ahead lists is asked at once, so that the steps find their answers waiting."""
    p = argparse.ArgumentParser(description=description, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument('checkout', help='path of the checkout to review')
    p.add_argument('--base', metavar='COMMIT', help='report only what changed since the checkout left this commit or branch')
    options = p.parse_args()
    root = os.path.realpath(options.checkout)
    changed = changed_lines(root, options.base) if options.base else None
    engine, began = Engine(root), time.time()

    def step(name, work, say=lambda r: r['counts']):
        start = time.time()
        result = work(engine)
        print(f'{name}: {say(result)} ({time.time() - start:.1f}s)', file=sys.stderr)
        return result

    step('step 0', refresh_model, str)
    pool = ThreadPoolExecutor(3)
    for load in ahead:
        pool.submit(load, engine)
    found = look(engine, step)
    if options.base:
        found['change'] = {'base': options.base, **step('changed', lambda e: only_changed(e, found, changed), str)}
    json.dump(found, sys.stdout, indent=1)
    print(f'done in {time.time() - began:.1f}s, {engine.calls} engine calls, {engine.by_kecli} through kecli', file=sys.stderr)
