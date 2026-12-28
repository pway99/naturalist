"""Which arguments of a method were checked, though no arguments(...) call in the method names them. argument_observations.py
asks; the rule is 4 in docs/observability-standards.md. Two kinds are, and no other:

- one handed, as it is, to a private method of the same class that checks it through the MethodObserver it was handed;
- a text or an uploaded file the method converts to another variable, which it checks with arguments(...) too.

It reads the method's syntax tree. What it cannot follow counts as not checked, so that it is reported.
"""
import re
from collections import defaultdict

from checked_values import ASKS, declared, FILTERS, first_value, Method, OBSERVERS, plain
from kaname import CONDITIONS, CONSTRAINTS, METHOD_OBSERVER, ROOT_PACKAGE, USES_RESULT
from picked_rules import call, within

# The arguments that only say how a value is written. An id or a name says nothing about what is found with it.
WRITTEN = re.compile(r'(@\w+(\([^()]*\))?\s+|final\s+)*(List<)?(String|MultipartFile)\b')
LOOKS_UP = re.compile(r'(Query|Command|Repository|Transaction|Source|Service)$')
NESTS = {'whenNotNull', 'when'}


class CheckedArguments:
    """methods: {name: [syntax tree]} of the private methods of the class; enums: the names of our enums, whose constants
    have no rules, so that being there is all one can be asked."""

    def __init__(self, methods, enums=()):
        self.methods, self.enums = methods, enums

    def checked(self, tree, argument):
        declaration = next(d for d in tree['children'] if d['kind'] == 'VariableDeclaration' and declared(d) == argument)
        return self.by(tree, argument, bool(WRITTEN.match(declaration['text'])), None, ())

    def converted_from(self, tree, argument, variable):
        """Whether the variable is a text or an uploaded file, the method's own argument, converted: it is reported under
        the argument's name."""
        return any(d['kind'] == 'VariableDeclaration' and declared(d) == argument and WRITTEN.match(d['text'])
                   for d in tree['children']) and variable in self.read_from(tree, argument)

    def by(self, tree, name, written, observer, busy):
        """Whether the method checks what it is handed under the name. observer: the MethodObserver parameter its checks
        have to go through, for a private method; None for the method in question, whose own checks are known already."""
        here = Method(tree)
        if id(tree) in busy:
            return False
        if observer and any(self.asks(here, n, {name}, ('arguments',), observer, any_check=True) for n in within(tree)):
            return True
        handed = [name]
        if written:
            read = self.read_from(tree, name)
            handed += [r for r, ours in read.items() if not ours]  # still a text or an upload, or a list of them
            if any(self.asks(here, n, {r}, ('arguments',), observer, any_check=not ours) for r, ours in read.items() for n in within(tree)):
                return True
        return any(self.helper(n, h, written, busy + (id(tree),)) for h in handed for n in within(tree))

    def helper(self, n, name, written, busy):
        c = call(n)
        if not c or c[2] is not None and c[2]['text'] != 'this' or c[1] not in self.methods:
            return False
        trees = [t for t in self.methods[c[1]] if len(Method(t).parameters) == len(c[3])]
        if len(trees) != 1:
            return False
        parameters = Method(trees[0]).parameters
        observers = [p for p, d in zip(parameters, (d for d in trees[0]['children'] if d['kind'] == 'VariableDeclaration'))
                     if type_of(d) == METHOD_OBSERVER]
        # a check of its own name would not say which method was handed the bad value
        return len(observers) == 1 and any(self.by(trees[0], p, written, observers[0], busy)
                                           for p, a in zip(parameters, c[3]) if plain(a) and a['text'] == name)

    def read_from(self, tree, name):
        """{variable: whether it is of one of our types} for each that is read from the argument alone, step by step."""
        read, types = {name: False}, {declared(d): type_of(d) for d in within(tree) if d['kind'] == 'VariableDeclaration'}
        while True:
            found = {}
            for n in within(tree):
                if n['kind'] == 'VariableDeclaration' and declared(n):
                    to, value = declared(n), first_value(n)
                elif n['kind'] == 'EnhancedForLoop':
                    to, value = declared(n['children'][0]), n['children'][1]
                elif n['kind'] == 'Assignment' and plain(n['children'][0]):
                    to, value = n['children'][0]['text'], n['children'][-1]
                else:
                    continue
                if value and to not in read and any(plain(x) and x['text'] in read for x in within(value)) and self.only_reads(value, ()):
                    found[to] = (types.get(to) or '').startswith(ROOT_PACKAGE) and types[to] not in self.enums
            if not found:
                del read[name]
                return read
            read.update(found)

    def only_reads(self, value, busy):
        """Whether an expression makes its value of what it is given: it asks no query, command or repository, and no
        observer, whose answer is a decision."""
        for n in within(value):
            c = call(n)
            if not c:
                continue
            if LOOKS_UP.search(re.split(r'[.$]', c[0])[-1]) or c[0] in OBSERVERS:
                return False
            if (c[2] is None or c[2]['text'] == 'this') and c[1] in self.methods and c[1] not in busy \
                    and not all(self.only_reads(t['children'][-1], busy + (c[1],)) for t in self.methods[c[1]]):
                return False
        return True

    @staticmethod
    def asks(here, n, names, checks, observer, any_check):
        """Whether the node is a constraint on one of the names, in an observation whose result is used. any_check: for a
        value of a plain type, any constraint will do; one of ours has to be asked whether it is valid."""
        c = call(n)
        if not c or c[0] != CONSTRAINTS or c[1] in NESTS or not c[3]:
            return False
        about = [x for x in (within(c[3][0]) if c[1] in CONDITIONS and any_check else [c[3][0]]) if plain(x) and x['text'] in names]
        if not about or not any_check and c[1].removesuffix('OrNull') not in ASKS:
            return False
        observation = next((p for p in here.parents(n) if call(p) and call(p)[0] in OBSERVERS), None)
        if observation is None or call(observation)[1] not in checks:
            return observation is not None and call(observation)[1] in FILTERS and not observer
        if observer and not (call(observation)[2] and call(observation)[2]['text'] == observer):
            return False
        last = observation
        for parent in here.parents(observation):
            if parent['kind'] not in ('FieldAccess', 'MethodInvocation') or parent['children'][0] is not last:
                return False
            if call(parent) and call(parent)[1] in USES_RESULT:
                return True
            last = parent
        return False


def private_methods(trees):
    """{name: [syntax tree]} of the private ones among the methods of a class."""
    private = defaultdict(list)
    for t in trees:
        if any(m['kind'] == 'Modifier' and m['text'].endswith('private') for m in t['children']):
            private[next(n['methodName'] for n in t['children'] if 'methodName' in n)].append(t)
    return private


def type_of(declaration):
    """The name of the type a VariableDeclaration gives, its own annotations aside."""
    return next((t['typeFqn'] for c in declaration['children'] if c['kind'] not in ('Annotation', 'Modifier', 'NamedVariable')
                 for t in within(c) if 'typeFqn' in t), None)
