#!/usr/bin/env python3
"""Exception observations: whether the method where an exception is caught records it.

Step 0  refresh the engine's model of the checkout, when it is stale or missing.
Step 1  list every catch that does not itself record what it caught, with noticeError(...) or refused(...). Whether the
        code that threw the exception recorded it already makes no difference. Each finding carries one rule:
          CATCH_NOT_OBSERVED       nothing records it
          CATCH_OBSERVED_ELSEWHERE only a helper the catch calls records it, named in through
        and says what was caught, how the catch ends, and what else it observes.
Step 2  among the catches that call noticeError themselves, compare the Handling they give with how the catch ends.
          HANDLING_DOES_NOT_MATCH  it gives a Handling no path through the catch has
          ENDING_NOT_RECORDED      a path ends in a way that no Handling given, and no refused(...), covers
          CAUSE_DROPPED            it gives WRAPPED, and the new exception is not handed the caught one
Step 3  among the same catches, look at the names they record the failure under.
          RECORDED_UNDER_ANOTHER_METHOD  the method named is not the one that holds the catch
          SAME_NAME_FOR_ANOTHER_TRY      another try of the method, at alsoAt, records its failures under the name too
          NAME_UNLIKE_THE_CALL           the name and the code tried, given in tried, have no word in common
Step 4  list every exception thrown outside a catch other than by an observation's own throwWhenInvalid(...).
          THROW_NOT_OBSERVED  throws is the statement, or the line of an orElseThrow; checkedAt the lines before it in
                              the method where an observation's result is used, one of which may rule the throw out
        Steps 1 and 4 leave out a failure that stops the app from starting, where no metric would ever be collected: one
        that leaves a method of a @Configuration class, or the constructor of a bean or of a @ConfigurationProperties
        class. A catch there that does not throw is still listed: the app starts, and nothing tells of the failure.
With --base, only the findings in methods the checkout changed since that commit are reported, uncommitted and
untracked files included.
        Rules: docs/observability-standards-next.md

The agent that runs this judges each finding; the script only applies the rule the same way everywhere. The findings
go to stdout as JSON, the same for the same code; timings go to stderr.
"""
import re
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor

from kaname import (annotation_sites, AT_ONCE, BEANS, CONFIGURATION, LEFT_OUT, METHOD_OBSERVER, OBSERVATION,
                    observation_calls, OBSERVER, OBSERVING, Refused, run, test_classes, USES_RESULT)

RECORDS = [f'{owner}#{name}' for owner in (OBSERVER, METHOD_OBSERVER) for name in ('noticeError', 'refused')]
MOST_HANDLERS = 5000
PROPERTIES = 'org.springframework.boot.context.properties.ConfigurationProperties'
# What the engine calls each way out of a catch, as our Handling. A thrown call's result may be either.
HANDLING = {'RETHROWS_CAUGHT': {'RETHROWN'}, 'THROWS_OTHER': {'WRAPPED'}, 'MAY_RETHROW_CAUGHT': {'RETHROWN', 'WRAPPED'},
            'RETURNS': {'SWALLOWED'}, 'LEAVES_LOOP': {'SWALLOWED'}, 'FALLS_THROUGH': {'SWALLOWED'}}


def handlers(engine, **narrowed):
    answer = engine.call('java_failure_handling_census', sourceSet='main', mode='sites', maxRows=MOST_HANDLERS, **narrowed)
    if answer['truncated'] or answer['unread']:
        raise SystemExit(f'the engine left handlers out: {answer["rowsListed"]} listed, unread {answer["unread"]}')
    return answer['rows']


def in_scope(module, unit, tests):
    return module not in LEFT_OUT and (module, unit) not in tests and not f'{unit}.'.startswith(OBSERVING)


def catches(engine):
    """Every catch in scope, with the calls that could record what it caught."""
    with ThreadPoolExecutor(AT_ONCE) as pool:
        tests, every = pool.submit(test_classes, engine), pool.submit(handlers, engine)
        tests, every = tests.result(), every.result()
        called = {t for r in every for t in r['callTargets']}  # the engine refuses a target no handler calls
        asked = [t for t in RECORDS if t in called]
        recording = defaultdict(list)
        for rows in pool.map(lambda t: handlers(engine, callTarget=t), asked):
            for r in rows:
                calls = {c['nodeId']: c for c in r['calls'] if c['target'] in RECORDS}
                recording[r['catchNodeId']] = list(calls.values())
    return [{**r, 'recording': recording[r['catchNodeId']]} for r in every if in_scope(r['subprojectId'], r['unitFqn'], tests)]


class Startup:
    """The code that runs while the app starts: what leaves it stops the start."""

    def __init__(self, engine):
        def annotated(names):
            return {(module, c.get('enclosingClassFqn') or path) for path, module, _, c in annotation_sites(engine, names)
                    if c.get('position') == 'annotation'}
        self.configuring, self.constructed = annotated(CONFIGURATION), annotated([*BEANS, PROPERTIES])

    def runs(self, module, owner, member):
        return (module, owner) in self.configuring or (
            (module, owner) in self.constructed and member in ('<init>', owner.rsplit('.', 1)[-1]))

    def stopped_by(self, catch):
        """Whether every way out of the catch is a throw that leaves startup code."""
        simple, member = catch['enclosingMember'].rsplit('#', 1)
        owner = f'{catch["unitFqn"].rsplit(".", 1)[0]}.{simple}'
        kinds = {x['kind'] for x in catch['exits']} | {catch['exit']}
        return catch['exit'] != 'MIXED' and all('THROW' in k for k in kinds) and self.runs(catch['subprojectId'], owner, member)


def records(call, catch):
    """noticeError records the exception it is handed; refused(...) counts once its result is asked for or observed."""
    if call['target'].endswith('#noticeError'):
        return call['receivesCaught']
    return any(f'{OBSERVATION}#{n}' in catch['callTargets'] for n in USES_RESULT | {'observe'})


def place(catch):
    return {'module': catch['subprojectId'], 'member': catch['enclosingMember'], 'line': catch['line'],
            'file': f'{catch["subprojectId"]}/src/main/java/{catch["sourcePath"]}', 'caught': catch['caughtTypes']}


def unobserved_catches(engine):
    """Step 1."""
    engine.catches, engine.startup, findings, stopping = catches(engine), Startup(engine), [], 0
    for c in engine.catches:
        recording = [r for r in c['recording'] if records(r, c)]
        if any('through' not in r for r in recording):
            continue
        if engine.startup.stopped_by(c):
            stopping += 1
            continue
        findings.append({'rule': 'CATCH_OBSERVED_ELSEWHERE' if recording else 'CATCH_NOT_OBSERVED', **place(c), 'ends': c['exit'],
                         **({'through': sorted({r['through'] for r in recording})} if recording else {}),
                         'alsoCalls': sorted({t.split('.')[-1] for t in c['callTargets'] if t.replace('#', '.').startswith(OBSERVING)})})
    findings.sort(key=lambda r: (r['file'], r['line']))
    return {'counts': {'catches': len(engine.catches), 'stopTheStart': stopping, **Counter(r['rule'] for r in findings),
                       'ourOwnExceptions': sum(all(t.startswith('com.naturalist') for t in r['caught']) for r in findings)},
            'catches': findings}


def mismatched_handling(engine):
    """Step 2."""
    findings, compared, unread = [], 0, []
    for c in engine.catches:
        notices = [r for r in c['recording'] if r['target'].endswith('#noticeError') and 'through' not in r and records(r, c)]
        given = {v['value'].rsplit('.', 1)[-1] for r in notices for v in r['constants'] if v['kind'] == 'ENUM_CONSTANT'}
        if not notices:
            continue
        if not given:
            unread.append(f'{c["sourcePath"]}:{c["line"]}')
            continue
        compared += 1
        kinds = {x['kind'] for x in c['exits']} | ({c['exit']} & set(HANDLING))
        if c['exit'] == 'MIXED' and all('THROW' in k for k in kinds):
            kinds.add('FALLS_THROUGH')  # the engine lists the throws, returns and jumps; running off the end is none of them
        refuses = any(r['target'].endswith('#refused') and records(r, c) for r in c['recording'])
        found = {**place(c), 'given': sorted(given), 'ends': sorted(kinds)}
        possible = set().union(*(HANDLING[k] for k in kinds))
        uncovered = sorted(k for k in kinds if not HANDLING[k] & given)
        if given - possible:
            findings.append({'rule': 'HANDLING_DOES_NOT_MATCH', **found})
        elif uncovered and not refuses:
            findings.append({'rule': 'ENDING_NOT_RECORDED', **found, 'notRecorded': uncovered})
        dropped = [x for x in c['exits'] if x['kind'] == 'THROWS_OTHER' and not x['causeKept']]
        if 'WRAPPED' in given and dropped:
            findings.append({'rule': 'CAUSE_DROPPED', **found})
    findings.sort(key=lambda r: (r['rule'], r['file'], r['line']))
    return {'counts': {'compared': compared, **Counter(r['rule'] for r in findings)}, 'cannotSee': sorted(unread), 'found': findings}


def words(text):
    return {w.lower() for w in re.findall(r'[A-Z]?[a-z]+|[A-Z]+(?![a-z])', text)}


def methods_named(engine):
    """{(file, line): the method name given to forMethod there}; None for one that is put together."""
    named = {}
    for s in engine.call('java_string_values', methods=[f'{OBSERVER}#forMethod'], argument=0, view='full', depth=0)['sites']:
        file, line = s['at'].rsplit(':', 1)
        named[(file, int(line))] = None if len(s['values']) != 1 or s['values'][0].get('holes') else s['values'][0]['value']
    return named


class Names:
    """The names one method's catches record their failures under."""

    def __init__(self, engine, unit, catches):
        self.engine, self.catches = engine, catches
        outline = engine.outline(path=f'{unit[0]}/src/main/java/{unit[1]}')
        self.digest, self.members = outline['unitDigest'], members_of(outline)

    def tried(self, catch):
        """The member that holds the catch, and the first and last line of what it guards."""
        line = catch['line']
        member = min((m for m in self.members if m['startLine'] <= line <= m['endLine']), key=lambda m: m['endLine'] - m['startLine'])
        body = self.engine.call('statement_outline', fqn=member['owner'], declarationId=member['nodeId'],
                                unitDigest=self.digest)['statements']
        around = max((s for s in body if s['kind'] == 'TryTree' and s['startLine'] <= line <= s['endLine']), key=lambda s: s['depth'])
        first = min([c['line'] for c in self.catches if around['startLine'] <= c['line'] <= line
                     and not any(s['kind'] == 'TryTree' and around['startLine'] < s['startLine'] <= c['line'] <= s['endLine'] for s in body)])
        return member, around['startLine'], first

    def source(self, member, first, last):
        text = self.engine.call('java_class_source', fqn=member['owner'], startLine=first, endLine=last)['source']
        text = re.sub(r'//[^\n]*|/\*.*?\*/', ' ', text, flags=re.S)
        return re.sub(r'\s+', ' ', re.sub(r'^\s*(\}\s*)?try\b|\}\s*catch\s*\(.*$', '', text, flags=re.S)).strip(' {')

    def findings(self, named):
        found, at = [], defaultdict(list)
        for c in self.catches:
            notices = [r for r in c['recording'] if r['target'].endswith('#noticeError') and 'through' not in r and records(r, c)]
            if not notices:
                continue
            member, first, last = self.tried(c)
            own = 'constructor' if member['name'] == member['owner'].rsplit('.', 1)[-1] else member['name']
            given = {g for (f, line), g in named.items() if f == c['sourcePath'] and member['startLine'] <= line <= member['endLine']}
            names = set()
            for r in notices:
                constants, direct = {v['at']: v['value'].strip('"') for v in r['constants']}, r['target'].startswith(f'{OBSERVER}#')
                if direct:
                    given.add(constants.get(0))
                names.add(constants.get(1 if direct else 0))
            if given - {own, None}:
                found.append({'rule': 'RECORDED_UNDER_ANOTHER_METHOD', **place(c), 'given': sorted(given - {own, None})})
            for name in names - {None}:
                at[(member['nodeId'], name)].append((first, c))
                source = self.source(member, first, last)
                if not words(name) & words(source):
                    found.append({'rule': 'NAME_UNLIKE_THE_CALL', **place(c), 'name': name, 'tried': source[:300]})
        for (_, name), places in at.items():
            for first, c in places:
                others = sorted({x['line'] for other, x in places if other != first})
                if others:
                    found.append({'rule': 'SAME_NAME_FOR_ANOTHER_TRY', **place(c), 'name': name, 'alsoAt': others})
        return found


def names_of_failures(engine):
    """Step 3."""
    files, named = defaultdict(list), methods_named(engine)
    for c in engine.catches:
        files[(c['subprojectId'], c['sourcePath'])].append(c)
    with ThreadPoolExecutor(AT_ONCE) as pool:
        found = [f for fs in pool.map(lambda x: Names(engine, *x).findings(named), sorted(files.items())) for f in fs]
    found.sort(key=lambda r: (r['rule'], r['file'], r['line'], r.get('name', '')))
    return {'counts': dict(Counter(r['rule'] for r in found)), 'found': found}


def members_of(outline):
    """Every member a file declares, each with the type that holds it."""
    def walk(types):
        for t in types:
            yield from ({**m, 'owner': t['fqn']} for m in t.get('members', []))
            yield from walk(t.get('nestedTypes', []))
    return list(walk(outline['types']))


def thrown(engine, file):
    """The throw statements of one file, and its members."""
    outline, found = engine.outline(path=file), []
    members = members_of(outline)
    for m in members:
        if m['kind'] == 'field':
            continue
        try:
            body = engine.call('statement_outline', fqn=m['owner'], declarationId=m['nodeId'], unitDigest=outline['unitDigest'])
        except Refused as e:
            if e.cause != 'THE_OWNER_HAS_NO_BODY':
                raise
            continue
        found += [(s['startLine'], s['text'], s['nodeId']) for s in body['statements'] if s['kind'] == 'ThrowTree']
    return file, members, found


def unobserved_throws(engine):
    """Step 4."""
    tests, used = test_classes(engine), defaultdict(list)
    for (module, unit), calls in observation_calls(engine).items():
        used[f'{module}/src/main/java/{unit.replace(".", "/")}.java'] = [c['at'][0] for c in calls if c['name'] in USES_RESULT]
    in_catch = {x['nodeId'] for c in engine.catches for x in c['exits']}
    files = sorted({f'{n["subprojectId"]}/src/main/java/{n["sourcePath"]}' for n in engine.graph()['nodes']
                    if n.get('declaredInSource') and n.get('sourcePath') and in_scope(n['subprojectId'], n['sourcePath'][:-5].replace('/', '.'), tests)})
    empty = defaultdict(list)
    for path, module, line, context in engine.sites('jvm_find_method', ownerFqn='java.util.Optional', methodName='orElseThrow'):
        if context.get('role') != 'declaration' and in_scope(module, path, tests):
            empty[f'{module}/src/main/java/{path.replace(".", "/")}.java'].append((line, 'orElseThrow', None))
    findings, stopping = [], 0
    with ThreadPoolExecutor(AT_ONCE) as pool:
        for file, members, throws in pool.map(lambda f: thrown(engine, f), files):
            for line, text, node in sorted(throws + empty[file], key=lambda x: x[:2]):
                if node in in_catch:
                    continue
                held = min((m for m in members if m['startLine'] <= line <= m['endLine']), key=lambda m: m['endLine'] - m['startLine'])
                if engine.startup.runs(file.split('/src/main/java/')[0], held['owner'], held['name']):
                    stopping += 1
                    continue
                findings.append({'rule': 'THROW_NOT_OBSERVED', 'module': file.split('/src/main/java/')[0], 'file': file,
                                 'member': f'{held["owner"].rsplit(".", 1)[-1]}#{held["name"]}', 'line': line, 'throws': text,
                                 'checkedAt': sorted({n for n in used[file] if held['startLine'] <= n < line})})
    findings.sort(key=lambda r: (r['file'], r['line'], r['throws']))
    return {'counts': {'files': len(files), 'stopTheStart': stopping, 'THROW_NOT_OBSERVED': len(findings),
                       'orElseThrow': sum(r['throws'] == 'orElseThrow' for r in findings)}, 'found': findings}


def look(engine, step):
    found, handling = step('step 1', unobserved_catches), step('step 2', mismatched_handling)
    return {**found, 'handling': handling['found'], 'names': step('step 3', names_of_failures)['found'],
            'throws': step('step 4', unobserved_throws)['found'],
            'cannotSee': {'handlingNotRead': handling['cannotSee']}}


if __name__ == '__main__':
    run(__doc__, look, ahead=(observation_calls,))
