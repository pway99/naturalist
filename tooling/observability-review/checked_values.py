"""Which values a method passes to a command or a repository were already checked, though no check in the method names
them. state_observations.py asks; the rule is 9 in docs/observability-standards.md. Two kinds are, and no other:

- what a private method of the same class hands back, when every value it returns was checked there;
- a collection that holds only checked values: copied or filtered from one, or built by adding them.

It reads the method's syntax tree. What it cannot follow counts as not checked, so that it is reported.
"""
from kaname import CHECKED_BY, CHECKS_ELEMENTS, CONSTRAINTS, METHOD_OBSERVER, OBSERVER, USES_RESULT
from picked_rules import call, within

ASKS = CHECKS_ELEMENTS.union(*CHECKED_BY.values())
OBSERVERS = (OBSERVER, METHOD_OBSERVER)
FILTERS = {'validState', 'validArguments'}
# What the JDK's collections, streams, maps and Optional hand on as it is.
HANDS_ON = {'stream', 'get', 'orElseThrow', 'iterator', 'keySet', 'values', 'entrySet', 'getKey', 'getValue', 'toList', 'collect',
            'distinct', 'sorted', 'limit', 'skip', 'findFirst', 'findAny', 'getFirst', 'getLast', 'peek', 'subList', 'boxed'}
GATHERS = {'toSet', 'toList', 'toUnmodifiableSet', 'toUnmodifiableList', 'toCollection'}
MAPS = {'map', 'flatMap'}
EACH = {'forEach', 'ifPresent', 'forEachOrdered'}  # what these hand to a lambda is what they are called on
ADDS = {'add', 'addAll', 'addFirst', 'addLast', 'put', 'putAll', 'putIfAbsent', 'addAllFirst'}
SUPPLIED = {'whenValid', 'otherwise'}
FILLS_OTHERWISE = {'computeIfAbsent', 'compute', 'merge', 'replaceAll', 'set', 'computeIfPresent', 'replace'}
OF = {'of', 'copyOf', 'ofNullable', 'empty', 'entry'}


def simple(name):
    return name.rsplit('.', 1)[-1]


class Method:
    """One method's syntax tree, with each node's parent and what the method was called with, when it is a private one."""

    def __init__(self, tree, given=None):
        self.tree, self.above = tree, {}
        line = [tree]
        for n in line:
            for c in n['children']:
                self.above[id(c)] = n
            line += n['children']
        self.parameters = [declared(p) for p in tree['children'] if p['kind'] == 'VariableDeclaration']
        self.given = given  # [(the caller, the argument)] by position; None for a method that answers for its own

    def parents(self, n):
        while n := self.above.get(id(n)):
            yield n


def declared(declaration):
    """The name a VariableDeclaration gives; None for one of several names."""
    named = [n for n in declaration['children'] if n['kind'] == 'NamedVariable']
    return named[0]['children'][0]['text'] if len(named) == 1 else None


def first_value(declaration):
    named = next(n for n in declaration['children'] if n['kind'] == 'NamedVariable')
    return next((n['children'][0] for n in named['children'] if n['kind'] == 'Initializer'), None)


def plain(n):
    """Whether the node is a variable's name, and not a field's, a method's or a type's."""
    return n['kind'] == 'Identifier' and not n.keys() & {'fieldName', 'methodName', 'typeFqn'}


def parameters(lam):
    return [declared(d) for p in lam['children'] if p['kind'] == 'Parameter' for d in p['children'] if d['kind'] == 'VariableDeclaration']


class CheckedValues:
    """methods: {name: [syntax tree]} of the private methods of the class. hands_on(owner, name) says whether a method of
    ours that takes nothing only answers a part. kinds: the types that are of a framework kind."""

    def __init__(self, methods, hands_on, kinds):
        self.methods, self.hands_on, self.kinds, self.busy = methods, hands_on, kinds, set()

    def passed(self, tree, method, position, line):
        """Whether every call of the method on the line is given a checked value at the position."""
        here, found = Method(tree), []
        for n in within(tree):
            c = call(n)
            if c and c[1] == method and n['line'] <= line <= n['lastLine'] and position < len(c[3]):
                found.append(self.value(here, c[3][position]))
        return bool(found) and all(found)

    def value(self, here, n):
        kind, of = n['kind'], n['children']
        if kind == 'Parenthesized':
            return self.value(here, of[0])
        if kind == 'TypeCast':
            return self.value(here, of[-1])
        if kind == 'Ternary':
            return self.value(here, of[1]) and self.value(here, of[2])
        if kind == 'Literal' or 'fieldName' in n:
            return True
        if kind == 'FieldAccess':
            return 'fieldName' in of[-1]
        if plain(n):
            return self.named(here, n)
        if kind == 'NewClass':
            return self.made(here, n)
        return kind == 'MethodInvocation' and self.answered(here, n)

    def made(self, here, n):
        """A copy of a collection; or a carrier of our own, which is no value of a framework kind."""
        types = [t['typeFqn'] for t in within(n['children'][0]) if 'typeFqn' in t]
        if not types or any(c['kind'] == 'Block' for c in n['children']) or types[0] in self.kinds:
            return False
        return (types[0].startswith('java.util.') or types[0].startswith('com.naturalist.')) and all(self.value(here, a) for a in n['children'][1:])

    def answered(self, here, n):
        owner, name, on, arguments = call(n)
        if owner in OBSERVERS and name in FILTERS:  # validState(collection, label, level, check) answers the valid ones
            return len(arguments) >= 4 and asks(arguments[-1])
        if name in SUPPLIED and arguments:  # whenValid(() -> ...).otherwise(() -> ...)
            return (name != 'otherwise' or self.value(here, on)) and all(self.supplied(here, a) for a in arguments)
        if owner.startswith('java.util.'):
            if on is None or 'typeFqn' in on:  # Set.of(...), Optional.empty()
                return name in OF and all(self.value(here, a) for a in arguments)
            if name == 'filter':
                return any(call(a) and call(a)[0] in OBSERVERS and call(a)[1] in FILTERS and asks(a) for a in arguments) or self.value(here, on)
            if name == 'collect' and not gathers(arguments[0]):
                return False
            if name in ('orElse', 'getOrDefault'):
                return self.value(here, on) and self.value(here, arguments[-1])
            if name in MAPS:
                return self.value(here, on) and self.mapped(here, arguments[0])
            return name in HANDS_ON and self.value(here, on)
        if on is None or on['text'] == 'this':
            return self.handed_back(here, name, arguments)
        return not arguments and self.hands_on(owner, name) and self.value(here, on)

    def supplied(self, here, supplier):
        """Whether what a supplier gives is checked: Optional::empty, or a lambda's one expression."""
        last = supplier['children'][-1]
        if supplier['kind'] == 'MemberReference':
            return last.get('methodOwnerFqn') == 'java.util.Optional' and last.get('methodName') == 'empty'
        return supplier['kind'] == 'LambdaExpression' and last['kind'] != 'Block' and self.value(here, last)

    def mapped(self, here, function):
        """Whether what a stream maps to is still a checked value: a part of it, itself under another type, or its elements."""
        if function['kind'] == 'MemberReference':
            to = function['children'][-1]
            owner, name = to.get('methodOwnerFqn', ''), to.get('methodName', '')
            return owner.startswith('java.util.') and name in HANDS_ON or (owner, name) == ('java.lang.Class', 'cast') or self.hands_on(owner, name)
        return function['kind'] == 'LambdaExpression' and function['children'][-1]['kind'] != 'Block' and self.value(here, function['children'][-1])

    def handed_back(self, here, name, arguments):
        """Whether every value a private method of the class returns was checked, by it or by its caller."""
        trees = self.methods.get(name, [])
        trees = [t for t in trees if sum(c['kind'] == 'VariableDeclaration' for c in t['children']) == len(arguments)]
        if len(trees) != 1:
            return False
        if id(trees[0]) in self.busy:  # it calls itself: what it returns besides decides
            return True
        there = Method(trees[0], [(here, a) for a in arguments])
        returned = [n for n in within(trees[0]) if n['kind'] == 'Return' and not any(p['kind'] == 'LambdaExpression' for p in there.parents(n))]
        self.busy.add(id(trees[0]))
        try:
            return bool(returned) and all(n['children'] and self.value(there, n['children'][0]) for n in returned)
        finally:
            self.busy.discard(id(trees[0]))

    def named(self, here, n):
        """Whether the variable was checked before this use, or can only hold checked values."""
        name = n['text']
        if self.checked(here, n):
            return True
        child = n
        for parent in here.parents(n):
            if parent['kind'] == 'LambdaExpression' and name in parameters(parent):
                c = call(here.above[id(parent)])
                return bool(c) and c[0].startswith('java.util.') and c[1] in EACH | MAPS and self.value(here, c[2])
            if parent['kind'] == 'EnhancedForLoop' and child is parent['children'][-1] and declared(parent['children'][0]) == name:
                return self.value(here, parent['children'][1])
            if parent['kind'] == 'Block':
                before = parent['children'][:next(i for i, c in enumerate(parent['children']) if c is child)]
                made = next((d for d in before if d['kind'] == 'VariableDeclaration' and declared(d) == name), None)
                if made:
                    return self.local(here, parent, name, first_value(made))
            child = parent
        if name in here.parameters:
            return here.given is None or self.value(*here.given[here.parameters.index(name)])
        return False

    def local(self, here, block, name, value):
        """A local variable: every value it is given is checked, and everything added to it."""
        given = [value] if value else []
        for n in within(block):
            if n['kind'] == 'Assignment' and plain(n['children'][0]) and n['children'][0]['text'] == name:
                given.append(n['children'][-1])
            if n['kind'] == 'MemberReference' and plain(n['children'][0]) and n['children'][0]['text'] == name and n['children'][-1].get('methodName') in ADDS:
                c = call(here.above[id(n)])
                if not c or not c[0].startswith('java.util.') or c[1] not in EACH:
                    return False
                given.append(c[2])
            c = call(n)
            if not c:
                continue
            if c[2] is not None and plain(c[2]) and c[2]['text'] == name:
                if c[1] in FILLS_OTHERWISE:
                    return False
                given += c[3] if c[1] in ADDS else []
            # another method of the class may add to a collection it is handed
            if c[2] is None and c[1] in self.methods and value and value['kind'] == 'NewClass' and any(plain(a) and a['text'] == name for a in c[3]):
                return False
        key = (id(block), name)
        if key in self.busy:  # it is given what it holds already: what it is given besides decides
            return True
        if not given:
            return False
        self.busy.add(key)
        try:
            return all(self.value(here, g) for g in given)
        finally:
            self.busy.discard(key)

    def checked(self, here, use):
        """Whether a check whose result is used asked the variable whether it is valid, before the use and where it can see it."""
        for n in within(here.tree):
            if n['start'] >= use['start']:
                continue
            c = call(n)
            if not c or not c[3] or not plain(c[3][0]) or c[3][0]['text'] != use['text']:
                continue
            if c[0] == CONSTRAINTS and c[1].removesuffix('OrNull') in ASKS and len(c[3]) == 2 and self.decides(here, n, use):
                return True
        return False

    def decides(self, here, constraint, use):
        """Whether the observation the constraint is in stops what follows it, or skips it, when the value is not valid."""
        observation = next((p for p in here.parents(constraint) if call(p) and call(p)[0] in OBSERVERS), None)
        if observation is None or call(observation)[1] in FILTERS or any(
                call(p) and call(p)[0] == CONSTRAINTS and call(p)[1] in ('when', 'whenNotNull') for p in here.parents(constraint)):
            return False
        n, used = observation, False
        for parent in here.parents(observation):
            if parent['kind'] not in ('FieldAccess', 'MethodInvocation') or parent['children'][0] is not n:
                break
            used = used or bool(call(parent)) and call(parent)[1] in USES_RESULT
            n = parent
        # the use is in the block of the check, or in one inside it
        block = next((p for p in here.parents(n) if p['kind'] == 'Block'), None)
        return used and block is not None and any(p is block for p in here.parents(use))


def asks(check):
    """Whether a filter's check asks the element whether it is valid."""
    return any(c and c[0] == CONSTRAINTS and c[1] in ASKS for c in map(call, within(check)))


def gathers(collector):
    c = call(collector)
    return bool(c) and simple(c[0]) == 'Collectors' and c[1] in GATHERS
