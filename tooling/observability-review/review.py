#!/usr/bin/env python3
"""The observability review: runs every script on a checkout, together, and puts their findings in one list.

  review.py CHECKOUT --base COMMIT    what changed since the checkout left the commit or branch, uncommitted work included
  review.py CHECKOUT PATH...          everything in these files or directories
  review.py CHECKOUT                  everything

Each finding carries the number of its rule in docs/observability-standards.md as standard and, with --base, whether
the change touched a line it names as onChangedLine. The findings go to stdout as JSON; what was run goes to stderr.
"""
import argparse
import json
import os
import subprocess
import sys
import time
from collections import Counter

from kaname import changed_lines, Engine, refresh_model

SCRIPTS = ['argument_observations', 'state_observations', 'exception_observations', 'null_checks', 'invariant_definitions',
           'observer_fields']
STANDARD = {
    'ARGUMENTS_NOT_OBSERVED': 1, 'TAKES_METHOD_OBSERVER': 2, 'SHARED_METHOD_OBSERVER': 2, 'ARGUMENT_RESULT_IGNORED': 3,
    'ARGUMENT_LEFT_OUT': 4, 'CONSTRAINT_TOO_WEAK': 5, 'PARTS_CHECKED_BY_HAND': 5,
    'UNDECLARED_RULE': 5, 'READS_UNPICKED_PART': 5, 'REPORTED_UNDER_ANOTHER_NAME': 6, 'ELEMENTS_NOT_CHECKED': 7,
    'ARGUMENT_USED_BEFORE_CHECK': 8, 'VALUE_NOT_CHECKED': 9, 'VALUE_CHECK_IGNORED': 9, 'VALUE_CONSTRAINT_TOO_WEAK': 10,
    'PART_MAY_BE_NULL': 11, 'CATCH_NOT_OBSERVED': 13, 'CATCH_OBSERVED_ELSEWHERE': 13, 'HANDLING_DOES_NOT_MATCH': 14,
    'ENDING_NOT_RECORDED': 14, 'CAUSE_DROPPED': 14, 'RECORDED_UNDER_ANOTHER_METHOD': 15, 'SAME_NAME_FOR_ANOTHER_TRY': 15,
    'NAME_UNLIKE_THE_CALL': 15, 'THROW_NOT_OBSERVED': 16, 'NULL_CHECK_AT_STARTUP': 17, 'NULL_CHECK_NOT_OBSERVED': 17,
    'NO_INVARIANTS': 18, 'PART_NOT_COVERED': 19, 'PART_CONSTRAINT_TOO_WEAK': 20,
    'OBSERVER_MADE_IN_A_METHOD': 29}
LINES = ('line', 'checkLine', 'callLine', 'valueLine')


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument('checkout')
    p.add_argument('paths', nargs='*', help='files or directories of the checkout, relative to it')
    p.add_argument('--base', metavar='COMMIT')
    options = p.parse_args()
    root, began = os.path.realpath(options.checkout), time.time()
    paths = [os.path.normpath(x) for x in options.paths]
    for path in paths:
        if not os.path.exists(os.path.join(root, path)):
            raise SystemExit(f'no such path in the checkout: {path}')
    changed = changed_lines(root, options.base) if options.base else {}
    print(refresh_model(Engine(root)), file=sys.stderr)  # once, before the scripts ask for it together
    here = os.path.dirname(os.path.abspath(__file__))
    running = {s: subprocess.Popen([sys.executable, f'{here}/{s}.py', root, *(['--base', options.base] if options.base else [])],
                                   stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True) for s in SCRIPTS}
    findings, unseen = [], {}
    for script, process in running.items():
        out, err = process.communicate()
        if process.returncode:
            raise SystemExit(f'{script} failed:\n{err}')
        answer = json.loads(out)
        unseen[script] = {k: v for k, v in answer.get('cannotSee', {}).items() if v}
        for r in (r for v in answer.values() if isinstance(v, list) for r in v):
            if paths and not any(r['file'] == x or r['file'].startswith(f'{x}/') for x in paths if x != '.') and '.' not in paths:
                continue
            number = 12 if script == 'state_observations' and r['rule'] == 'REPORTED_UNDER_ANOTHER_NAME' else STANDARD[r['rule']]
            touched = {'onChangedLine': any(len(c) == 2 and c[0] <= r[k] <= c[1] for k in LINES if k in r for c in changed[r['file']])} if options.base else {}
            findings.append({'standard': number, **touched, **{k: v for k, v in r.items() if k not in ('id', 'module')}})
    findings.sort(key=lambda r: (r['file'], r['line'], r['standard'], json.dumps(r, sort_keys=True)))
    production = sorted(f for f in changed if '/src/main/java/' in f)
    json.dump({**({'base': options.base, 'productionFilesChanged': production} if options.base else {}),
               'counts': dict(sorted(Counter(r['rule'] for r in findings).items())), 'findings': findings,
               **({} if options.base or paths else {'cannotSee': unseen})}, sys.stdout, indent=1)
    print(f'{len(findings)} findings in {time.time() - began:.1f}s', file=sys.stderr)


if __name__ == '__main__':
    main()
