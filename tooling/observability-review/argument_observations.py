#!/usr/bin/env python3
"""Argument observations: whether every method observes its arguments, the first of the observability scripts.

Step 0  refresh the engine's model of the checkout, when it is stale or missing.
Step 1  list every non-JUnit method whose arguments are not observed under its own name. A private method or private
        constructor need not observe them, and may be handed a MethodObserver. Each finding carries one rule:
          TAKES_METHOD_OBSERVER   it is handed a MethodObserver
          SHARED_METHOD_OBSERVER  it observes its arguments through a MethodObserver it did not create
          ARGUMENTS_NOT_OBSERVED  it has arguments and observes none of them. Where a private method checks some of them for
                                  it, through the MethodObserver it is handed, only the others are listed
Step 2  among the methods step 1 passes, list every argument check whose result is ignored: the failure
        is counted, and nothing throws, filters or branches on it.
          ARGUMENT_RESULT_IGNORED
Step 3  among the same methods, list every argument that none of the method's checks reads, private methods aside.
        An argument passes when a private method of the class checks it through the MethodObserver it is handed, and a text
        or an upload when what the method converts it to is checked with arguments(...). So does a text it
        cannot read and answers null for, and one whose parse throws when the catch counts it under its name.
        So does an argument of a yes/no question that has an answer for null, and a @Nullable text, number, time or
        constant of an enum when null has an answer of its own. So does an argument of a factory that only builds a value
        that has rules, and leaves a null for them to see, or that a text tells which type to build.
          ARGUMENT_LEFT_OUT
Step 4  among the arguments those checks read, list the ones checked with the wrong constraint or under another name.
          CONSTRAINT_TOO_WEAK     the constraint does not ask the argument's type whether it is valid
          PARTS_CHECKED_BY_HAND   the same, and the method checks parts of it itself instead of picking their rules with
                                  only(...) or except(...); a list it filters, or a behavioral collection, is checked
                                  so (rule 7) and passes
          REPORTED_UNDER_ANOTHER_NAME  the name given to the constraint is not the argument's; a Rule handed to
                                  only(...) or except(...) is the question asked, not a value checked, and has none
Step 5  among the same arguments, list the collections whose elements are not checked. A Dbo's toEntity is passed: what
        is stored flows out as it is, and the consumer checks it.
          ELEMENTS_NOT_CHECKED
Step 6  among the arguments those checks read, list the ones the method uses before it checks them.
          ARGUMENT_USED_BEFORE_CHECK
Step 7  list what is wrong with the rules that only(...) and except(...) pick, in a check of a value as of an argument.
          UNDECLARED_RULE         no rule in the type's invariants() has the name, or the pick is a lambda and has none
          READS_UNPICKED_PART     the method reads a part of the argument whose rule its picks leave out
        An argument needs no check in steps 1 and 3 for one of rule 4's three reasons:
          1 someone else answers for it: Spring supplies it to an endpoint (Model, request, response, redirect
            attributes) or when the app starts (a @Bean method, the constructor of a bean class or of a class that only
            such code creates); a framework passes it to a method of ours that implements one of its own; AbstractEntityRepository,
            AbstractEntityCommand or Transaction checked it before it called one of its hooks; the method only hands it,
            as it is, to a constructor of ours; the method only calls an overload of its own that checks it, or that has no
            body and leaves it to those that implement it; or a constructor keeps it, as it is, in a type that declares invariants()
          2 the method does not work on it: it never reads it, only compares it to answer true or false, or is an
            exception's constructor that only records it
          3 no value of it is wrong: that of equals(Object), a primitive boolean, or a text that a method looks up in a
            fixed list and answers empty or null when it does not know it
With --base, only the findings in methods the checkout changed since that commit are reported, uncommitted and
untracked files included.
        Rules: docs/observability-standards.md

The findings go to stdout as JSON, the same for the same code; timings go to stderr.
"""
import re
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor

from checked_arguments import CheckedArguments, overload_called, private_methods as private_trees
from kaname import (annotation_sites, ARGUMENT_CHECKS, AT_ONCE, BEANS, CHECKED_BY, CHECKS_ELEMENTS, CONDITIONS, CONTAINERS,
                    innermost, JUNIT, kinds_and_constraints, LEFT_OUT, METHOD_OBSERVER, observation_calls, OBSERVER,
                    OBSERVING, parameter_types, Refused, ROOT_PACKAGE, run, Startup, statements, syntax)
from picked_rules import checks_in_entries, filtered_collections, Parts, undeclared_rules, unpicked_parts

ENDPOINT = ['org.springframework.web.bind.annotation.' + n for n in ('GetMapping', 'PostMapping', 'PutMapping',
            'PatchMapping', 'DeleteMapping', 'RequestMapping', 'ExceptionHandler')]
OURS, PRIMITIVE = ROOT_PACKAGE + '.', set('BCDFIJSZ')
SUPPLIED = {'Lorg/springframework/ui/Model;', 'Lorg/springframework/web/servlet/mvc/support/RedirectAttributes;',
            'Ljakarta/servlet/http/HttpServletRequest;', 'Ljakarta/servlet/http/HttpServletResponse;'}
INJECTED = ['org.springframework.context.annotation.Bean', 'org.springframework.beans.factory.annotation.Autowired']
COPIES = re.compile('with[A-Z]')
PICKED_RULE = 'Lcom/naturalist/observability/Rule;'
HOOKS = {f'com.naturalist.data.{owner}#{name}' for owner, names in {
    'AbstractEntityRepository': ('doGetByName', 'doGetByNameSet', 'doGetPage', 'doInsert', 'doUpdate', 'doSave'),
    'AbstractEntityCommand': ('doInsert', 'doUpdate', 'doSave'),
    'Transaction': ('doExecute',)}.items() for name in names}
NULL_SAFE = {('java.lang.String', 'formatted'), ('com.naturalist.ddd.NamedValues', 'value')}
METRICS_CAP, PACKED, FLOW_BATCH = 500, 700, 2500


def supplied_by_the_caller(engine, module, path):
    """The methods of a file that implement one a framework declares, so that the framework supplies their arguments,
    those that implement a hook of ours, so that the base class has checked them, and those that are equals(Object)
    itself, for which no argument is invalid."""
    callbacks, hooks, equality = set(), set(), set()

    def walk(types):
        for t in types:
            for m in t.get('members', []):
                family = (m.get('users') or {}).get('family') or {}
                overridden = [o['member'] for o in family.get('overrides', [])]
                if not overridden:
                    continue
                method = (module, t['fqn'], m['name'] + m['erasedDescriptor'])
                if any(not o.startswith((ROOT_PACKAGE, 'java.')) for o in overridden):
                    callbacks.add(method)
                if any(o.split('(')[0] in HOOKS for o in overridden):
                    hooks.add(method)
                if any(o.startswith('java.lang.Object#equals(') for o in overridden):
                    equality.add(method)
            walk(t.get('nestedTypes', []))

    walk(engine.outline(path=f'{module}/src/main/java/{path}', withUsers=True)['types'])
    return callbacks, hooks, equality


def private_methods(engine, module, path):
    """The private methods and private constructors a file declares (Pat, 2026-12-20: a private constructor is exempt
    as a private method is)."""
    def walk(types):
        for t in types:
            for m in t.get('members', []):
                if m['kind'] in ('method', 'constructor') and re.search(r'\bprivate\b', m['signature'].split(m['name'] + '(')[0]):
                    name = '<init>' if m['kind'] == 'constructor' or m['name'] == t['name'] else m['name']
                    yield module, t['fqn'], name + m['erasedDescriptor']
            yield from walk(t.get('nestedTypes', []))

    return set(walk(engine.outline(path=f'{module}/src/main/java/{path}')['types']))


def only_records(engine, row):
    """Whether an exception's constructor does nothing with its arguments that could throw: it keeps them, joins them to
    its message, or hands them to its super(...) or this(...), to a method of its own class, which checks its own
    arguments, or to one that takes null."""
    def harmless(n, around):
        if n['kind'] == 'Identifier' and n['text'] in row['arguments'] and not n.keys() & {'fieldName', 'methodName', 'typeFqn'}:
            if around['kind'] != 'MethodInvocation':
                return around['kind'] in ('Assignment', 'Binary', 'ConditionalExpression', 'Parenthesized')
            called = around['children'][0]
            called = called['children'][-1] if called['kind'] == 'FieldAccess' else called
            return called['methodName'] == '<init>' or called['methodOwnerFqn'] == row['owner'] or \
                (called['methodOwnerFqn'], called['methodName']) in NULL_SAFE
        return all(harmless(c, n) for c in n['children'])

    body = syntax(engine, row)['children'][-1]
    return not row['unnamedArguments'] and harmless(body, body)


def called_by(n):
    """The name node of a method call: its owner is methodOwnerFqn, its name methodName."""
    return n['children'][0]['children'][-1] if n['children'][0]['kind'] == 'FieldAccess' else n['children'][0]


def uses(n, argument, around=()):
    """(use, the nodes around it) for each place a tree names an argument."""
    if n['kind'] == 'Identifier' and n['text'] == argument and not n.keys() & {'fieldName', 'methodName', 'typeFqn'}:
        yield n, around
    for c in n['children']:
        yield from uses(c, argument, (*around, n))


def compares(n, around, primitive):
    """Whether a use only compares the argument: with ==, != or equals(...), in a switch, or, for a primitive, which is
    never null, with < or >."""
    outer = around[-1]
    if outer['kind'] == 'Binary':
        left, right = (c['text'] for c in outer['children'][:2])
        operator = outer['text'][len(left):len(outer['text']) - len(right)].strip()
        return operator in ('==', '!=') or primitive and operator in ('<', '<=', '>', '>=')
    if outer['kind'] == 'MethodInvocation':
        return called_by(outer).get('methodName') == 'equals'
    return any(o['kind'] in ('Switch', 'SwitchExpression') for o in around[-2:]) and \
        outer['kind'] in ('Switch', 'SwitchExpression', 'Parenthesized', 'ControlParentheses')


def hands_on(n, around):
    """Whether a use hands the argument, as it is, to a constructor of ours, super(...) and this(...) included."""
    outer = around[-1]
    if outer['kind'] == 'MethodInvocation':
        return called_by(outer).get('methodName') == '<init>'
    if outer['kind'] != 'NewClass':
        return False
    built = outer['children'][0]
    built = built['children'][0] if built['kind'] == 'ParameterizedType' else built
    return built is not n and (built.get('typeFqn') or '').startswith(OURS)


def needs_no_check(engine, row, kinds):
    """The arguments of a method that need no check, by what its body does with them (rule 4): it hands them on or keeps
    them for invariants() to judge, never reads them, only compares them, or looks a text up in a fixed list."""
    method = syntax(engine, row)
    body, signature = method['children'][-1], row['id'].split('#', 1)[1]
    if body['kind'] != 'Block':
        return set()
    types, answers = dict(row['types']), signature.rsplit(')', 1)[1]
    may_answer_nothing = answers == 'Ljava/util/Optional;' or any(
        c['kind'] in ('Modifier', 'Annotation') and c['text'].startswith('@Nullable') for c in method['children'])

    def free(argument):
        found = list(uses(body, argument))
        only_compared = all(compares(n, around, types[argument] in PRIMITIVE) for n, around in found)
        if not found or only_compared and (answers == 'Z' or may_answer_nothing and types[argument] == 'Ljava/lang/String;'):
            return True
        handed_on = any(hands_on(n, around) for n, around in found)
        kept = row['method'] == '<init>' and (handed_on or row['owner'] in kinds)
        return all(hands_on(n, around) or kept and around[-1]['kind'] == 'Assignment' and around[-1]['children'][1] is n
                   for n, around in found)

    return {a for a in row['arguments'] if free(a)}


def leaves_nulls(engine, row):
    """Whether each statement of a record's compact constructor changes a part only when it is there, so that a null
    stays null: part = part == null ? null : ..., or if (part != null) { part = ...; }."""
    def null_test(n, operator):  # the part it tests
        if n['kind'] == 'Binary' and n['children'][1]['text'] == 'null' and operator in n['text']:
            return n['children'][0]['text']
        blank = n['kind'] == 'MethodInvocation' and operator == '!=' and n['children'][0]['children'][-1:]
        return n['children'][1]['text'] if blank and blank[0].get('methodName') == 'isNotBlank' else None

    def assigned(n):
        return {n['children'][0]['text']} if n['kind'] == 'Assignment' else set().union(*map(assigned, n['children']))

    def keeps_null(statement):
        n = statement['children'][0] if statement['children'] else statement
        if statement['kind'] == 'If':
            return len(statement['children']) == 2 and assigned(statement) == {null_test(n['children'][0], '!=')}
        if n['kind'] != 'Assignment' or n['children'][1]['kind'] != 'ConditionalExpression':
            return False
        test, when_null, _ = n['children'][1]['children']
        return when_null['text'] == 'null' and n['children'][0]['text'] == null_test(test, '==')

    return all(map(keeps_null, syntax(engine, row)['children'][-1]['children']))


def checked_elsewhere(engine, row, arguments):
    """Which of a method's arguments are checked though it hands them to no arguments(...) call itself (rule 4)."""
    tree = syntax(engine, row)
    checked = CheckedArguments(private_trees(engine.trees[row['owner']].values()), engine.enums, engine.kinds)
    return {a for a in arguments if checked.checked(tree, a)}


def left_to_an_overload(engine, rows, overloads, observing):
    """Which of the methods only call an overload of their own that observes the arguments, or that leaves them to the next
    in the same way (rule 4). One without a body leaves them to the methods that implement it, which are listed themselves
    when they do not observe them."""
    def observed(row, seen=()):
        tree, rows_of = syntax(engine, row), {id(syntax(engine, r)): r for r in overloads(row)}
        there = overload_called(tree, [t for t in engine.trees[row['owner']].values() if t is not tree
                                       and any(n.get('methodName') == row['method'] for n in t['children'])])
        if there is None or id(there) in seen:
            return False
        if there['children'][-1]['kind'] != 'Block':
            return True
        next_one = rows_of.get(id(there))
        return next_one is not None and (next_one['id'] in observing or observed(next_one, (*seen, id(tree))))

    return {r['id'] for r in rows if observed(r)}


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
    starting = pool.submit(Startup, engine)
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
        d, names = engine.outline(fqn=fqn), set()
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
    methods, supplied, typed, at, flow = {}, {}, {}, defaultdict(list), {}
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
            typed[row['id']] = [(p['name'], types[p['index']]) for p in m['parameters']]
            row['arguments'] = [name for name, type_name in typed[row['id']] if type_name != 'Z']  # neither value is wrong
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

    source = {n['fqn']: n['sourcePath'] for n in classes}
    declaring = {(r['module'], source[r['owner']]) for r in methods.values() if r['arguments']}
    hidden = set().union(*pool.map(lambda f: private_methods(engine, *f), sorted(declaring)))
    engine.enums = enums = {n['fqn'] for n in classes if n['kind'] == 'enum'}  # whose constructors are private without saying so
    private = {i for i, r in methods.items() if (r['module'], r['owner'], i.split('#', 1)[1]) in hidden
               or r['method'] == '<init>' and r['owner'] in enums}

    def rule(r):
        if f'L{METHOD_OBSERVER.replace(".", "/")};' in r['id'].split('#', 1)[1].split(')')[0]:
            return None if r['id'] in private else 'TAKES_METHOD_OBSERVER'
        if r['id'] in through and r['id'] not in creates:
            return 'SHARED_METHOD_OBSERVER'
        return None if r['id'] in direct | through | private else 'ARGUMENTS_NOT_OBSERVED'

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
    startup = starting.result()
    unchecked = {owner: constructors for (module, owner, name), constructors in at.items() if name == '<init>'
                 and (module, owner) not in startup.constructed and any(rule(r) for r in constructors if r['arguments'])}
    at_startup.update(r['id'] for owner in sorted(unchecked) if startup.only_wired(owner) for r in unchecked[owner])
    records = {n['fqn'] for n in classes if n['kind'] == 'record'}
    overriding = {(f['subprojectId'], f'{f["path"].replace(".", "/")}.java') for f in
                  engine.call('jvm_find_type', fqn='java.lang.Override', sourceSet='main', mode='counts')['files']}
    in_question = overriding & {(r['module'], source[r['owner']]) for r in methods.values() if r['arguments']}
    implementing = list(pool.map(lambda f: supplied_by_the_caller(engine, *f), sorted(in_question)))
    callbacks, hooks, equality = (set().union(*(found[kind] for found in implementing)) for kind in range(3))
    called_back = {i for i, r in methods.items() if (r['module'], r['owner'], i.split('#', 1)[1]) in callbacks}
    hooked = {i for i, r in methods.items() if (r['module'], r['owner'], i.split('#', 1)[1]) in hooks
              or f'{r["owner"]}#{r["method"]}' in HOOKS}
    comparing = {i for i, r in methods.items() if (r['module'], r['owner'], i.split('#', 1)[1]) in equality}
    exceptions = {t['fqn'] for t in engine.call('java_find_subtypes', fqn='java.lang.Throwable', sourceSet='main', maxSubtypes=100_000)['subtypes']}
    in_doubt = [r for i, r in sorted(methods.items()) if r['arguments'] and rule(r)]
    raised = [r for r in in_doubt if r['method'] == '<init>' and r['owner'] in exceptions]
    recording = {r['id'] for r, only in zip(raised, pool.map(lambda r: only_records(engine, r), raised)) if only}
    kinds, _ = kinds_and_constraints(engine)
    engine.kinds = kinds
    engine.needs_no_check = lambda r: needs_no_check(engine, {**r, 'types': typed[r['id']]}, kinds)
    rest = [r for r in in_doubt if rule(r) == 'ARGUMENTS_NOT_OBSERVED' and r['id'] not in recording]
    by_their_use = {r['id'] for r, free in zip(rest, pool.map(engine.needs_no_check, rest)) if free == set(r['arguments'])}
    rest = [r for r in rest if r['id'] not in by_their_use]
    overloading = left_to_an_overload(engine, rest, lambda r: at[(r['module'], r['owner'], r['method'])], direct | through)
    rest = [r for r in rest if r['id'] not in overloading]
    partly = {r['id']: a for r, a in zip(rest, pool.map(lambda r: checked_elsewhere(engine, r, r['arguments']), rest)) if a}
    for i, checked in partly.items():
        free = engine.needs_no_check(methods[i])
        methods[i]['arguments'] = [a for a in methods[i]['arguments'] if a not in checked | free]
    compact = [r for r in methods.values() if r['unnamedArguments'] and r['owner'] in records and rule(r)]
    keeping = {r['id'] for r, only in zip(compact, pool.map(lambda r: leaves_nulls(engine, r), compact)) if only}
    for i in at_startup | keeping | called_back | hooked - direct - through | comparing | recording | by_their_use | overloading:
        methods[i].update(arguments=[], unnamedArguments=0)
    tests = {(module, path) for path, module, _, c in testing.result() if c.get('position') != 'import'}
    having = [r for r in methods.values() if r['arguments'] or r['unnamedArguments'] or r['id'] in at_startup & (direct | through)]
    tested = [r for r in having if (r['module'], source[r['owner']][:-5].replace('/', '.')) not in tests]
    subject = [r for r in tested if not f'{r["owner"]}.'.startswith(OBSERVING)]
    findings = sorted(({'rule': rule(r), **r} for r in subject if rule(r)), key=lambda r: (r['module'], r['owner'], r['line'], r['id']))
    at_fault = {r['id'] for r in findings}
    engine.flow, engine.private = flow, private
    passed = {r['id']: r for r in subject if r['id'] not in at_fault}
    engine.checks = [{**passed[i], 'file': f'{passed[i]["module"]}/src/main/java/{source[passed[i]["owner"]]}', 'checkLine': line}
                     for i, line in checks if i in passed]
    return {'counts': {'methods': len(methods), 'withArguments': len(having), 'inJUnitClasses': len(having) - len(tested), 'suppliedAtStartup': len(at_startup), 'suppliedByAFramework': len(called_back), 'hooks': len(hooked), 'equalsObject': len(comparing), 'needNoCheckByTheirUse': len(by_their_use), 'checkedElsewhere': len(partly), 'leftToAnOverload': len(overloading), 'exceptionsOnlyRecord': len(recording), 'recordsLeaveNulls': len(keeping), 'doTheObserving': len(tested) - len(subject), 'privateNotObserving': sum(r['id'] in private - direct - through for r in subject), 'observed': sum(r['id'] not in at_fault | private - direct - through for r in subject), 'unobserved': len(findings), **Counter(r['rule'] for r in findings)},
            'cannotSee': {'anonymousClassMethods': sorted(anonymous), 'classesNotInRegistry': sorted(set(engine.unknown)), 'observationsNotPlaced': sorted(unplaced)},
            'unobserved': [{**r, 'file': f'{r["module"]}/src/main/java/{source[r["owner"]]}'} for r in findings]}


def ignored_results(engine):
    """Step 2. A check's result is used when the next call after it, observe(Level) aside, is one that uses a result."""
    calls, findings, unfound = observation_calls(engine), [], []
    engine.filtering = set()
    for check in engine.checks:
        path = check['file'].split('/src/main/java/')[1][:-5].replace('/', '.')
        here = calls[(check['module'], path)]
        on_line = [i for i, c in enumerate(here) if c['at'][0] == check['checkLine'] and c['name'] in ARGUMENT_CHECKS and c['starts']]
        if not on_line:
            unfound.append(f'{check["file"]}:{check["checkLine"]}')
            continue
        if any(here[i]['name'] == 'validArguments' for i in on_line):
            engine.filtering.add(check['id'])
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
    """Step 3. A check reads an argument inside its lambda, so the engine calls that use CAPTURED. A collection handed to
    validArguments(collection, label, level, check) is checked by that call: engine.given has each one."""
    methods = defaultdict(list)
    for check in engine.checks:
        methods[check['id']].append(check)
    flow = engine.flow
    engine.given = {(method, name): how for method in engine.filtering
                    for name, how in filtered_collections(syntax(engine, methods[method][0])).items()}
    findings, unnamed, engine.checked_elsewhere = [], [], []
    for method, checks in methods.items():
        spans = [s for c in checks for s in c.get('spans', [])]
        checked = {p['name'] for p in flow[method]['parameters'] for u in p['uses']
                   if (u['kind'] == 'CAPTURED' or (method, p['name']) in engine.given) and any(first <= u['line'] <= last for first, last in spans)}
        row = {k: v for k, v in checks[0].items() if k not in ('checkLine', 'spans')}
        left_out = [a for a in row['arguments'] if a not in checked]
        if left_out and method not in engine.private:
            free = engine.needs_no_check(row)
            left_out = [a for a in left_out if a not in free]
        if left_out and method not in engine.private:
            elsewhere = checked_elsewhere(engine, row, left_out)
            engine.checked_elsewhere += [(row['owner'], row['method'], a) for a in left_out if a in elsewhere]
            left_out = [a for a in left_out if a not in elsewhere]
        if left_out and method not in engine.private:
            findings.append({'rule': 'ARGUMENT_LEFT_OUT', **row, 'leftOut': left_out})
        if row['unnamedArguments']:
            unnamed.append(f'{row["file"]}:{row["line"]}')
    findings.sort(key=lambda r: (r['file'], r['line'], r['id']))
    return {'counts': {'methods': len(methods), 'withArgumentsLeftOut': len(findings), 'argumentsLeftOut': sum(len(f['leftOut']) for f in findings),
                       'argumentsCheckedElsewhere': len(engine.checked_elsewhere)},
            'cannotSee': sorted(unnamed), 'leftOut': findings}


def changes_a_collection(kind_of, method, components=lambda owner: ()):
    """Whether a method is a withX(...) that answers a changed copy of the collection it is on, or of the type that holds
    one: it keeps an invalid argument for the consumer to observe, and only has to check that it is there (Pat, 2026-12-23
    and 2026-12-28). A record's own withX(...), which replaces a component, puts nothing into a collection."""
    owner, signature = re.sub(r'[/$]', '.', method.split(':')[-1]).split('#', 1)
    if not COPIES.match(signature) or signature.rsplit(')L', 1)[-1] != f'{owner};':
        return False
    if kind_of.get(owner) == 'com.naturalist.ddd.BehavioralCollection':
        return True
    held = [re.sub(r'@\w+\s*', '', c) for c in components(owner)]
    given = {t[1:-1].replace('/', '.').replace('$', '.').split('.')[-1] for t in parameter_types(method)}
    return any(holds_many(kind_of, c) for c in held) and not given & {re.sub('<.*', '', c).split('.')[-1] for c in held}


def holds_many(kind_of, component):
    """Whether a component, by its declared type, is a collection."""
    plain = re.sub('<.*', '', component)
    return plain.split('.')[-1] in ('List', 'Set', 'Collection') or any(
        kind == 'com.naturalist.ddd.BehavioralCollection' and f'.{fqn}'.endswith(f'.{plain}') for fqn, kind in kind_of.items())


def constraints_and_names(engine):
    """Step 4. Pairs each argument a check reads with the constraint that reads it, by the line its name string is on."""
    kind_of, constraints = kinds_and_constraints(engine)
    engine.kind_of, engine.constraints, engine.reading, engine.weighed = kind_of, constraints, {}, {}
    engine.parts = Parts(engine)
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
            if not reading and (method, argument) in engine.given:
                paired += 1
                engine.reading[(method, argument)] = {'notNull'}
                label, _ = engine.given[(method, argument)]
                if label and label.split('.')[0] != argument:
                    findings.append({'rule': 'REPORTED_UNDER_ANOTHER_NAME', **row, 'argument': argument, 'checkedBy': [f'validArguments:{label}']})
                continue
            if not reading:
                if unclear:
                    unpaired.append(f'{row["file"]}:{row["line"]} {argument}')
                continue
            paired += 1
            by = engine.reading[(method, argument)] = {c[1].removesuffix('OrNull') for c in reading}
            if 'entries' in by:
                by |= checks_in_entries(engine.parts.tree(method), argument)
            found = {**row, 'argument': argument, 'checkedBy': sorted(f'{c[1]}:{c[2]}' for c in reading)}
            declared = types[p['index']]
            type_name = declared[1:-1].replace('/', '.').replace('$', '.')
            kind = kind_of.get(type_name) if declared[0] == 'L' else None
            if kind:
                engine.weighed[(method, argument)] = {'kind': kind, 'type': type_name, 'descriptor': declared, 'found': found}
            kept = kind and engine.reading[(method, argument)] == {'notNull'} and changes_a_collection(kind_of, method, engine.parts.component_types)
            if kind and not kept and not engine.reading[(method, argument)] & CHECKED_BY[kind]:
                if not engine.parts.checked_one_by_one(method, argument, declared, kind == 'com.naturalist.ddd.BehavioralCollection'):
                    parts = sorted(part for part, by in engine.parts.checked_by_hand(method, argument).items()
                                   if by != {'notNull'} or not engine.parts.filtered(method, argument, part))
                    findings.append({'rule': 'PARTS_CHECKED_BY_HAND' if parts else 'CONSTRAINT_TOO_WEAK', **found, 'kind': kind.split('.')[-1],
                                     'expected': sorted(CHECKED_BY[kind]), **({'parts': parts} if parts else {})})
            named = [c[2] for c in reading if c[1] not in CONDITIONS]
            if declared != PICKED_RULE and named and None not in named and argument not in {n.split('.')[0] for n in named}:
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
            if row['method'] == 'toEntity' and row['owner'].endswith('Dbo'):
                continue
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
            if (method, p['name']) in engine.given:
                _, elementwise = engine.given[(method, p['name'])]
                if not elementwise & fitting:
                    findings.append({**found, 'elementsCheckedBy': sorted(elementwise)})
                continue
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


def handed_to_super(engine, row):
    """The lines of a constructor's super(...) call in a class that inherits its observer: the observer does not exist
    before that call, so what it is handed is checked right after it. A class with a static observer of its own can
    check first (Pat, 2026-12-20, narrowed 2026-12-23)."""
    if has_static_observer(engine, row):
        return []
    return [(st['startLine'], st['endLine']) for st in statements(engine, row) if st['text'].lstrip().startswith('super(')]


def has_static_observer(engine, row):
    """Whether the class a method is in declares a static Observer itself."""
    def around(types):
        for t in types:
            if t['startLine'] <= row['line'] <= t['endLine']:
                yield t
                yield from around(t.get('nestedTypes', []))
    *_, own = around(engine.outline(fqn=row['owner'])['types'])
    return any(m['kind'] == 'field' and m.get('typeName') == OBSERVER and 'static' in m['signature'].split() for m in own['members'])


def used_before_check(engine):
    """Step 6. A use inside any check of the method is not one: a check may read several arguments, and nor is an
    argument handed to super(...) where the class inherits its observer."""
    methods, findings = defaultdict(list), []
    for check in engine.checks:
        methods[check['id']].append(check)
    for method, checks in methods.items():
        spans = [s for c in checks for s in c.get('spans', [])]
        row = {k: v for k, v in checks[0].items() if k not in ('checkLine', 'spans')}
        for p in engine.flow[method]['parameters']:
            if p['name'] not in row['arguments']:
                continue
            first = min((a for a, b in spans for u in p['uses']
                         if (u['kind'] == 'CAPTURED' or (method, p['name']) in engine.given) and a <= u['line'] <= b), default=None)
            early = sorted({u['line'] for u in p['uses'] if first and row['line'] <= u['line'] < first
                            and not any(a <= u['line'] <= b for a, b in spans)})
            if early and '<init>' in method:
                early = [line for line in early if not any(a <= line <= b for a, b in handed_to_super(engine, row))]
            if early:
                findings.append({'rule': 'ARGUMENT_USED_BEFORE_CHECK', **row, 'argument': p['name'], 'usedAt': early, 'checkLine': first})
    findings.sort(key=lambda r: (r['file'], r['line'], r['id'], r['argument']))
    return {'counts': {'ARGUMENT_USED_BEFORE_CHECK': len(findings)}, 'found': findings}


def picks(engine):
    """Step 7."""
    count, findings, unread = undeclared_rules(engine)
    findings += unpicked_parts(engine) if count else []
    findings.sort(key=lambda r: (r['rule'], r['file'], r['line'], r.get('argument', ''), r.get('value', '')))
    return {'counts': {'picks': count, **Counter(f['rule'] for f in findings)}, 'cannotSee': sorted(unread), 'found': findings}


def look(engine, step):
    found = step('step 1', unobserved_arguments)
    ignored = step('step 2', ignored_results)
    found['counts'].update(ignoredResults=ignored['counts']['ignored'])
    found['cannotSee']['checksNotFound'] = ignored['cannotSee']
    found['ignoredResults'] = ignored['ignored']
    left_out = step('step 3', arguments_left_out)
    found['counts'].update({k: v for k, v in left_out['counts'].items() if k != 'methods'})
    found['cannotSee']['compactConstructors'] = left_out['cannotSee']
    found['argumentsLeftOut'] = left_out['leftOut']
    described = step('step 4', constraints_and_names)
    found['counts'].update(described['counts'])
    found['cannotSee']['argumentsNotPaired'] = described['cannotSee']
    found['constraintsAndNames'] = described['found']
    elements = step('step 5', unchecked_elements)
    found['counts'].update(elements['counts'])
    found['cannotSee']['elementsNotRead'] = elements['cannotSee']
    found['elementsNotChecked'] = elements['found']
    early = step('step 6', used_before_check)
    found['counts'].update(early['counts'])
    found['usedBeforeCheck'] = early['found']
    picked = step('step 7', picks)
    found['counts'].update(picked['counts'])
    found['cannotSee']['picksNotRead'] = picked['cannotSee']
    found['picks'] = picked['found']
    return found


if __name__ == '__main__':
    run(__doc__, look, ahead=(observation_calls, kinds_and_constraints, type_arguments))
