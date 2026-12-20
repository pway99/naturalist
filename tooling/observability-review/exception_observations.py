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
With --base, only the findings in methods the checkout changed since that commit are reported, uncommitted and
untracked files included.
        Rules: docs/observability-standards-next.md

The agent that runs this judges each finding; the script only applies the rule the same way everywhere. The findings
go to stdout as JSON, the same for the same code; timings go to stderr.
"""
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor

from kaname import AT_ONCE, LEFT_OUT, METHOD_OBSERVER, OBSERVATION, OBSERVER, OBSERVING, run, test_classes, USES_RESULT

RECORDS = [f'{owner}#{name}' for owner in (OBSERVER, METHOD_OBSERVER) for name in ('noticeError', 'refused')]
MOST_HANDLERS = 5000
# What the engine calls each way out of a catch, as our Handling. A thrown call's result may be either.
HANDLING = {'RETHROWS_CAUGHT': {'RETHROWN'}, 'THROWS_OTHER': {'WRAPPED'}, 'MAY_RETHROW_CAUGHT': {'RETHROWN', 'WRAPPED'},
            'RETURNS': {'SWALLOWED'}, 'LEAVES_LOOP': {'SWALLOWED'}, 'FALLS_THROUGH': {'SWALLOWED'}}


def handlers(engine, **narrowed):
    answer = engine.call('java_failure_handling_census', sourceSet='main', mode='sites', maxRows=MOST_HANDLERS, **narrowed)
    if answer['truncated'] or answer['unread']:
        raise SystemExit(f'the engine left handlers out: {answer["rowsListed"]} listed, unread {answer["unread"]}')
    return answer['rows']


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
    return [{**r, 'recording': recording[r['catchNodeId']]} for r in every if r['subprojectId'] not in LEFT_OUT
            and (r['subprojectId'], r['unitFqn']) not in tests and not f'{r["unitFqn"]}.'.startswith(OBSERVING)]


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
    engine.catches, findings = catches(engine), []
    for c in engine.catches:
        recording = [r for r in c['recording'] if records(r, c)]
        if any('through' not in r for r in recording):
            continue
        findings.append({'rule': 'CATCH_OBSERVED_ELSEWHERE' if recording else 'CATCH_NOT_OBSERVED', **place(c), 'ends': c['exit'],
                         **({'through': sorted({r['through'] for r in recording})} if recording else {}),
                         'alsoCalls': sorted({t.split('.')[-1] for t in c['callTargets'] if t.replace('#', '.').startswith(OBSERVING)})})
    findings.sort(key=lambda r: (r['file'], r['line']))
    return {'counts': {'catches': len(engine.catches), **Counter(r['rule'] for r in findings),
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


def look(engine, step):
    found, handling = step('step 1', unobserved_catches), step('step 2', mismatched_handling)
    return {**found, 'handling': handling['found'], 'cannotSee': {'handlingNotRead': handling['cannotSee']}}


if __name__ == '__main__':
    run(__doc__, look)
