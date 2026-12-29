"""Checks of part of an object: what only(...) and except(...) pick, and the parts of an object a method reads or checks
itself. argument_observations.py asks; the rule is 5 in docs/observability-standards.md.
"""
import re
from collections import Counter, defaultdict
from threading import RLock

from kaname import CHECKED_BY, CONDITIONS, CONSTRAINTS, LEFT_OUT, listed, METHOD_OBSERVER, OBSERVER, parameter_types, Refused, ROOT_PACKAGE, syntax

RULES = 'com.naturalist.observability.Rules'
PICKS = ('only', 'except')


def within(n):
    yield n
    for c in n['children']:
        yield from within(c)


def call(n):
    """(owner, name, what it is called on, arguments) of a method call; None for any other node."""
    if n['kind'] != 'MethodInvocation':
        return None
    named, *arguments = n['children']
    on, named = (named['children'][0], named['children'][-1]) if named['kind'] == 'FieldAccess' else (None, named)
    return named.get('methodOwnerFqn', ''), named.get('methodName', ''), on, arguments


def is_value(n, name):
    return n is not None and n['kind'] == 'Identifier' and n['text'] == name and not n.keys() & {'fieldName', 'methodName', 'typeFqn'}


def first_call(n, name):
    """(owner, method) of the first call in a chain on the value: placement in info.placement().node()."""
    while c := call(n):
        if is_value(c[2], name):
            return c[:2]
        n = c[2] or {'kind': ''}
    return None


def constraint_calls(tree):
    """(constraint, arguments without the pick, the pick's call or None) of every constraint in a method."""
    for n in within(tree):
        c = call(n)
        if c and c[0] == CONSTRAINTS:
            picks = [a for a in c[3] if (call(a) or ('',))[0] == RULES]
            yield c[1].removesuffix('OrNull'), [a for a in c[3] if a not in picks], picks[0] if picks else None


def reads_its_own_name(tree, constraint, reported):
    """Whether every such constraint in the method that reports the name is given the variable of that name."""
    given = [arguments[0] for method, arguments, _ in constraint_calls(tree) if method == constraint.removesuffix('OrNull')
             and len(arguments) > 1 and arguments[1]['text'] == f'"{reported}"']
    return bool(given) and all(is_value(n, reported) for n in given)


def spaced(n):
    return re.sub(r'\s+', '', n['text'])


def not_null(condition):
    """What a condition says is not null, as written without spaces: x in x != null, and both sides of an &&."""
    if condition['kind'] == 'Parenthesized':
        return not_null(condition['children'][0])
    if condition['kind'] != 'Binary':
        return set()
    left, right = condition['children']
    operator = spaced(condition)[len(spaced(left)):-len(spaced(right))]
    if operator == '&&':
        return not_null(left) | not_null(right)
    return {spaced(a) for a, b in ((left, right), (right, left)) if spaced(b) == 'null'} if operator == '!=' else set()


def passed_only_when_present(tree, method, value):
    """Whether every call of the method that is given the value stands in an if statement that says it is not null."""
    value = re.sub(r'\s+', '', value)
    whole, found = re.match(r'\w*', value)[0], []

    def walk(n, guarded):
        c = call(n)
        if c and c[1] == method and any(spaced(a) == value for a in c[3]):
            found.append(guarded)
        if n['kind'] == 'If':
            condition, then, *otherwise = n['children']
            changed = any(a['kind'] == 'Assignment' and spaced(a['children'][0]) == whole for a in within(then))
            walk(condition, guarded)
            walk(then, guarded or value in not_null(condition) and not changed)
            for o in otherwise:
                walk(o, guarded)
        else:
            for child in n['children']:
                walk(child, guarded)

    walk(tree, False)
    return bool(found) and all(found)


def checks_in_entries(tree, name):
    """The constraints that entries(...) puts on the keys and the values of the map of that name."""
    return {constraint for method, arguments, _ in constraint_calls(tree) if method == 'entries' and is_value(arguments[0], name)
            for check in arguments[2:] for constraint, _, _ in constraint_calls(check)}


def named_in_entries(tree):
    """How often each (constraint, name) stands inside entries(...): a name below the map's, and no rule of the type."""
    return Counter((constraint, names[-1]['text'].strip('"')) for method, arguments, _ in constraint_calls(tree) if method == 'entries'
                   for check in arguments[2:] for constraint, names, _ in constraint_calls(check))


def filtered_collections(tree):
    """{collection: (its label, the constraints on each element)} for every validArguments(collection, label, level, check),
    which checks that the collection is there and filters its elements. The label is None when it is no plain string."""
    found = {}
    for n in within(tree):
        c = call(n)
        if c and c[0] in (OBSERVER, METHOD_OBSERVER) and c[1] == 'validArguments':
            given = c[3][c[0] == OBSERVER:]  # an Observer is told the method's name first
            if len(given) == 4 and is_value(given[0], given[0]['text']):
                label = given[1]['text'].strip('"') if given[1]['kind'] == 'Literal' else None
                found[given[0]['text']] = label, {constraint for constraint, _, _ in constraint_calls(given[3])}
    return found


def picked(pick):
    """(only or except, the names picked, the owner of each, how many picks have no name to read)."""
    _, way, _, rules = call(pick)
    named = [r['children'][-1] for r in rules if r['kind'] == 'MemberReference']
    return way, [n['methodName'] for n in named], [n['methodOwnerFqn'] for n in named], [r for r in rules if r['kind'] != 'MemberReference']


class Accessors:
    """Whether a method of ours that takes nothing only answers a part of its object: a record's own accessor, or one that
    returns such a part of a part, as Stakeout.id() returns info.id()."""

    def __init__(self, engine):
        self.engine, self.parts, self.known, self.lock = engine, Parts(engine), {}, RLock()

    def __call__(self, owner, name):
        with self.lock:
            if (owner, name) not in self.known:
                self.known[owner, name] = False  # one that calls itself answers no part
                self.known[owner, name] = name in self.components(owner) or any(
                    self.answers_a_part(t['children'][-1]['children'])
                    for _, t in self.parts.bodies(owner, name))
            return self.known[owner, name]

    def components(self, owner):
        return {c.split()[-1] for c in self.parts.components(owner)}

    def answers_a_part(self, statements):
        """Whether the body is one return, after no more than checks, of a part."""
        if not statements or any(s['kind'] != 'ExpressionStatement' for s in statements[:-1]):
            return False
        statement = statements[-1]
        if statement['kind'] != 'Return' or not statement['children']:
            return False
        n = statement['children'][0]
        while c := call(n):
            if c[3] or c[2] is not None and not self(c[0], c[1]) or c[2] is None and c[1] not in self.components(c[0]):
                return False
            if c[2] is None:
                return True
            n = c[2]
        return 'fieldName' in n


class Parts:
    """What types declare and what their own methods read. It needs engine.constraints, which step 4 sets."""

    def __init__(self, engine):
        self.engine, self.members, self.names = engine, {}, {}
        graph = engine.graph()
        self.source = {n['fqn']: n['sourcePath'] for n in graph['nodes'] if n.get('declaredInSource') and n['sourceSet'] == 'main'}
        self.above, self.below = defaultdict(list), defaultdict(list)
        for edge in graph['edges']:
            if edge['kind'] != 'type_arg':
                self.above[edge['source']].append(edge['target'])
                self.below[edge['target']].append(edge['source'])

    def bodies(self, owner, name):
        """The syntax tree of each method of the name that a type of ours declares with a body."""
        if owner not in self.source:
            return []
        if owner not in self.members:
            found = self.members[owner] = defaultdict(list)

            def walk(types):
                for t in types:
                    if t['fqn'] == owner:
                        for m in t['members']:
                            if m['kind'] == 'method':
                                found[m['name']].append(m)
                    walk(t.get('nestedTypes', []))
            walk(self.engine.outline(fqn=owner)['types'])
        trees = [(m, syntax(self.engine, {'owner': owner, 'line': m['startLine']})) for m in self.members[owner][name]]
        return [(m, t) for m, t in trees if t['children'][-1]['kind'] == 'Block']

    def components(self, owner):
        """The components of a record of ours as it declares them, type and name; none for another type."""
        def each(types):
            for t in types:
                yield t
                yield from each(t.get('nestedTypes', []))
        if owner not in self.source:
            return []
        t = next(t for t in each(self.engine.outline(fqn=owner)['types']) if t['fqn'] == owner)
        if t['kind'] != 'record':
            return []
        return [p for p in listed(t['signature'][t['signature'].index('(') + 1:t['signature'].rindex(')')]) if p]

    def component_types(self, owner):
        return [c.rsplit(None, 1)[0] for c in self.components(owner)]

    def rules(self, fqn):
        """The names of the rules in a type's invariants(), the conditional ones included; those of its subtypes when it
        is an interface that declares none. None when there are none to read or one has no plain name."""
        if fqn not in self.names:
            self.names[fqn] = None
            line = [fqn]
            for f in line:
                line += [a for a in self.above[f] if a not in line]
            owner = next((f for f in line if self.bodies(f, 'invariants')), None)
            if owner:
                self.names[fqn] = self.declared(owner, 'invariants', set())
            else:
                each = [self.rules(b) for b in self.below[fqn]]
                self.names[fqn] = set().union(*each) if each and None not in each else None
        return self.names[fqn]

    def declared(self, owner, name, seen):
        if (owner, name) in seen:
            return set()
        seen.add((owner, name))
        names = set()
        for member, tree in self.bodies(owner, name):
            here = Counter((c.removesuffix('OrNull'), n) for line, c, n in self.engine.constraints[self.source[owner]]
                           if member['startLine'] <= line <= member['endLine'])
            names |= {n for _, n in here - named_in_entries(tree)}
            for n in within(tree):
                if n.get('methodOwnerFqn') in self.source and n['methodOwnerFqn'] in {owner, *self.above[owner]} and n.get('methodName') != name or \
                        n.get('methodName') == 'invariants' and n.get('methodOwnerFqn') in self.above[owner]:
                    inner = self.declared(n['methodOwnerFqn'], n['methodName'], seen)
                    names |= {None} if inner is None else inner
        return None if None in names else names

    def behind(self, owner, name, seen=()):
        """The parts a call reads: the part itself, or those the type's own method of that name reads."""
        if (owner, name) in seen:
            return set()
        bodies = self.bodies(owner, name)
        if not bodies:
            return {name}
        parts = set()
        for _, tree in bodies:
            for n in within(tree['children'][-1]):
                c = call(n)
                if n.get('fieldOwnerFqn') == owner:
                    parts.add(n['fieldName'])
                elif c and c[0] == owner and (c[2] is None or c[2]['text'] == 'this'):
                    parts |= self.behind(owner, c[1], (*seen, (owner, name)))
        return parts

    def reads(self, method, argument, descriptor, seen=()):
        """(owner, name) of every method a method calls on its argument, the private methods it hands it to included."""
        owner = method.split(':', 4)[4].split('#')[0].replace('/', '.')
        tree = self.tree(method)
        found, todo = set(), [tree]
        while todo:
            n = todo.pop()
            c = call(n)
            if c and c[0] == RULES:
                continue  # a pick reads nothing
            todo += n['children']
            if c and is_value(c[2], argument):
                found.add(c[:2])
            elif n['kind'] == 'MemberReference' and is_value(n['children'][0], argument):
                found.add((n['children'][-1]['methodOwnerFqn'], n['children'][-1]['methodName']))
            elif c and c[0] == CONSTRAINTS and len(c[3]) > 1 and is_value(c[3][0], argument) and c[3][1]['kind'] == 'MemberReference':
                found.add((c[3][1]['children'][-1]['methodOwnerFqn'], c[3][1]['children'][-1]['methodName']))
            elif c and c[0] == owner:
                for i, a in enumerate(c[3]):
                    if is_value(a, argument):
                        for other in self.engine.private - {method, *seen}:
                            if other.split(':', 4)[4].startswith(f'{owner}#{c[1]}('):
                                types = parameter_types(other)
                                if len(types) == len(c[3]) and types[i] == descriptor:
                                    name = next(p['name'] for p in self.engine.flow[other]['parameters'] if p['index'] == i)
                                    found |= self.reads(other, name, descriptor, (*seen, method))
        return {(o, n) for o, n in found if o.startswith(ROOT_PACKAGE)}

    def tree(self, method):
        m = self.engine.flow[method]
        return syntax(self.engine, {'owner': method.split(':', 4)[4].split('#')[0].replace('/', '.'), 'line': int(m['method'].rsplit(':', 1)[1])})

    def conditions(self, method, argument):
        """The methods of the argument a condition names by reference: isTrue(view, View::focusFirst, ...) checks that rule."""
        return {a[1]['children'][-1]['methodName'] for constraint, a, _ in constraint_calls(self.tree(method))
                if constraint in CONDITIONS and len(a) > 1 and is_value(a[0], argument) and a[1]['kind'] == 'MemberReference'}

    def found_there(self, method, argument):
        """The parts that isTrue(view, View::hasItsParts, ...) checks for being there, as notNull on each would."""
        named = [a[1]['children'][-1] for constraint, a, _ in constraint_calls(self.tree(method)) if constraint == 'isTrue'
                 and len(a) > 1 and is_value(a[0], argument) and a[1]['kind'] == 'MemberReference']
        return set().union(*(self.requires(n['methodOwnerFqn'], n['methodName']) for n in named))

    def requires(self, owner, name):
        """The parts that are there whenever a type's method answers true: each x of return x != null && y != null."""
        def required(n):
            if n['kind'] == 'Parenthesized':
                return required(n['children'][0])
            if n['kind'] != 'Binary':
                return set()
            left, right = n['children']
            operator = n['text'][len(left['text']):].lstrip()
            if operator.startswith('&&'):
                return required(left) | required(right)
            part = left['children'][-1] if left['kind'] == 'FieldAccess' and left['text'].startswith('this.') else left
            return {part['fieldName']} if operator.startswith('!=') and right['text'] == 'null' and part.get('fieldOwnerFqn') == owner else set()

        bodies = [t['children'][-1]['children'] for _, t in self.bodies(owner, name)]
        if len(bodies) != 1 or len(bodies[0]) != 1 or bodies[0][0]['kind'] != 'Return':
            return set()
        return required(bodies[0][0]['children'][0])

    def checked_by_hand(self, method, argument):
        """{part: constraints} for the parts of the argument the method's own constraints are about."""
        found = defaultdict(set)
        for constraint, arguments, _ in constraint_calls(self.tree(method)):
            if not arguments or constraint in CONDITIONS:
                continue
            first = first_call(arguments[0], argument)
            if not first and is_value(arguments[0], argument) and len(arguments) > 1 and arguments[1]['kind'] == 'MemberReference':
                first = (None, arguments[1]['children'][-1]['methodName'])
            if first:
                found[first[1]].add(constraint)
        return found

    def filtered(self, method, argument, part):
        """Whether the method checks the elements of a part one by one: a chain over it, or a loop, holds an observation."""
        def observes(n):
            return any((call(x) or ('',))[0] in (OBSERVER, METHOD_OBSERVER) for x in within(n))

        for n in within(self.tree(method)):
            c = call(n)
            if c and (first_call(n, argument) or ('', ''))[1] == part and any(map(observes, c[3])):
                return True
            if n['kind'] == 'EnhancedForLoop' and observes(n['children'][-1]) and any(
                    (first_call(x, argument) or ('', ''))[1] == part for c in n['children'][:-1] for x in within(c)):
                return True
        return False

    def checked_one_by_one(self, method, argument, descriptor, is_collection):
        """Whether the method checks that the lists it reads in its argument are there, and then each element of them
        (rule 7). A behavioral collection is such a list itself. Of an object, the method reads nothing else, and
        asks whether a list is there with notNull or with isTrue(catalogue, Surroundings::hasItsParts, ...)."""
        if is_collection:
            return self.filtered(method, argument, 'stream')
        there = {p for p, by in self.checked_by_hand(method, argument).items() if by == {'notNull'}} | self.found_there(method, argument)
        lists = {p for p in there if self.filtered(method, argument, p)}
        read = {name for _, name in self.reads(method, argument, descriptor)}
        return bool(lists) and not read - lists - self.conditions(method, argument)


def undeclared_rules(engine):
    """Every pick in the project, in a check of an argument or of a value, against the rules its type declares."""
    found, unread = [], []
    parts, places = engine.parts, {}
    for way in PICKS:
        try:
            sites = engine.sites('jvm_find_method', ownerFqn=RULES, methodName=way)
        except Refused as e:
            if e.cause != 'THE_TYPE_IS_NOT_IN_THE_REGISTRY':  # a checkout from before there were picks
                raise
            sites = []
        for path, module, line, c in sites:
            owner = c.get('enclosingClassFqn') or path
            if c.get('role') == 'declaration' or module in LEFT_OUT or c.get('position') == 'import' or owner == RULES:
                continue
            if c.get('enclosingMemberSig'):
                places[(module, owner, line)] = {'module': module, 'owner': owner, 'method': c['enclosingMemberSig'].split('(')[0], 'line': line}
            else:
                unread.append(f'{path}:{line}')
    picks, seen = 0, set()
    for row in places.values():
        tree = syntax(engine, row)
        if tree['uuid'] in seen:
            continue
        seen.add(tree['uuid'])
        for constraint, arguments, pick in constraint_calls(tree):
            if not pick:
                continue
            picks += 1
            way, names, owners, nameless = picked(pick)
            # a name handed on, as rule or part, is the caller's to give; anything written here that is no reference has none
            handed_on = [r['text'] for r in nameless if r['kind'] == 'Identifier']
            unread += [f'{parts.source[row["owner"]]}:{row["line"]} {r}' for r in handed_on]
            missing = ['(lambda)'] * (len(nameless) - len(handed_on))
            for name, owner in zip(names, owners):
                declared = parts.rules(owner) if owner in parts.source else set()  # Object's and Record's are no rules
                if declared is None:
                    unread.append(f'{parts.source[row["owner"]]}:{row["line"]} {owner}::{name}')
                elif not any(d == name or d.startswith(name + '.') for d in declared):
                    missing.append(name)
            if missing:
                found.append({'rule': 'UNDECLARED_RULE', **row, 'file': f'{row["module"]}/src/main/java/{parts.source[row["owner"]]}',
                              'value': arguments[0]['text'], 'pickedBy': f'{constraint}:{way}', 'undeclared': missing})
    return picks, found, unread


def unpicked_parts(engine):
    """The parts an argument's picks leave out and its method reads, when the type has a rule for them."""
    found, parts = [], engine.parts
    for (method, argument), row in sorted(engine.weighed.items()):
        own = [(a, pick) for _, a, pick in constraint_calls(parts.tree(method)) if pick and is_value(a[0], argument)]
        if not own or any(c in CHECKED_BY[row['kind']] and not pick and len(a) == 2 and is_value(a[0], argument)
                          for c, a, pick in constraint_calls(parts.tree(method))):
            continue  # no pick, or one check of the whole beside it
        ran, left_out = set(), None
        for _, pick in own:
            way, names, _, _ = picked(pick)
            if way == 'only':
                ran |= set(names)
            else:
                left_out = set(names) if left_out is None else left_out & set(names)
        by_hand = {*parts.checked_by_hand(method, argument), *parts.conditions(method, argument), *parts.found_there(method, argument)}
        declared = parts.rules(row['type'])
        if declared is None:
            continue
        missing = set()
        for owner, name in parts.reads(method, argument, row['descriptor']):
            if name in ran or name in by_hand:
                continue
            needed = {name} | parts.behind(owner, name)
            missing |= {p for p in needed - ran - by_hand if any(d == p or d.startswith(p + '.') for d in declared)
                        and (left_out is None or p in left_out)}
        if missing:
            found.append({'rule': 'READS_UNPICKED_PART', **row['found'], 'unpicked': sorted(missing)})
    return found
