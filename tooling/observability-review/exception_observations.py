#!/usr/bin/env python3
"""Exception observations: whether the method where an exception is caught records it.

Step 0  refresh the engine's model of the checkout, when it is stale or missing.
Step 1  list every catch that does not itself record what it caught, with noticeError(...) or refused(...). Whether the
        code that threw the exception recorded it already makes no difference. Each finding carries one rule:
          CATCH_NOT_OBSERVED       nothing records it
          CATCH_OBSERVED_ELSEWHERE only a helper the catch calls records it, named in through
        and says what was caught, how the catch ends, and what else it observes.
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


def unobserved_catches(engine):
    """Step 1."""
    engine.catches, findings = catches(engine), []
    for c in engine.catches:
        recording = [r for r in c['recording'] if records(r, c)]
        if any('through' not in r for r in recording):
            continue
        findings.append({'rule': 'CATCH_OBSERVED_ELSEWHERE' if recording else 'CATCH_NOT_OBSERVED', 'module': c['subprojectId'],
                         'member': c['enclosingMember'], 'line': c['line'],
                         'file': f'{c["subprojectId"]}/src/main/java/{c["sourcePath"]}',
                         'caught': c['caughtTypes'], 'ends': c['exit'],
                         **({'through': sorted({r['through'] for r in recording})} if recording else {}),
                         'alsoCalls': sorted({t.split('.')[-1] for t in c['callTargets'] if t.replace('#', '.').startswith(OBSERVING)})})
    findings.sort(key=lambda r: (r['file'], r['line']))
    return {'counts': {'catches': len(engine.catches), **Counter(r['rule'] for r in findings),
                       'ourOwnExceptions': sum(all(t.startswith('com.naturalist') for t in r['caught']) for r in findings)},
            'catches': findings}


def look(engine, step):
    return step('step 1', unobserved_catches)


if __name__ == '__main__':
    run(__doc__, look)
