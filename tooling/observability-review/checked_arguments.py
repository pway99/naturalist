"""Which arguments of a method were checked, though no arguments(...) call in the method names them. argument_observations.py
asks; the rule is 4 in docs/observability-standards.md. Two kinds are, and no other:

- one handed, as it is, to a private method of the same class that checks it through the MethodObserver it was handed;
- a text or an uploaded file the method converts to another variable, which it checks with arguments(...) too.

Two texts need no check of what they are read into (Pat, 2026-12-28):

- one the method answers null for when it cannot read it: whoever asked checks the answer;
- one whose parse throws, when the catch counts it under the argument's name at INFO and carries on.

Nor does an argument of a yes/no question that has an answer for null (Pat, 2026-12-28): the method is a boolean, does
nothing but answer, and asks whether the argument is null before it reads it. Nor does a @Nullable text, number, time or
constant of an enum, when null has an answer of its own (Pat, 2026-12-28): the method returns it before it reads the argument
for anything else. A value of our own types has rules, so it is still checked, and so is one the text is converted to.

Nor does an argument of a factory that leaves a null for invariants() to see (Pat, 2026-12-28): it does nothing but build a
value that has rules, and may tidy the argument only when it is there. Nor do the arguments of a factory that a text tells
which type to build (Pat, 2026-12-28): it answers null for a text Enums.named does not know, and hands the others on as they
are.

It reads the method's syntax tree. What it cannot follow counts as not checked, so that it is reported.
"""
import re
from collections import defaultdict

from checked_values import ASKS, declared, FILTERS, first_value, Method, OBSERVERS, plain
from kaname import CONDITIONS, CONSTRAINTS, METHOD_OBSERVER, ROOT_PACKAGE, USES_RESULT
from picked_rules import call, within

# The arguments that only say how a value is written. An id or a name says nothing about what is found with it.
WRITTEN = re.compile(r'(@\w+(\([^()]*\))?\s+|final\s+)*(List<)?(String|MultipartFile)\b')
TEXT = re.compile(r'(@\w+(\([^()]*\))?\s+|final\s+)*String\b')
ASKS_FOR_A_TEXT = {'isNotBlank', 'isBlank', 'isNotEmpty', 'isEmpty'}
LOOKS_UP = re.compile(r'(Query|Command|Repository|Transaction|Source|Service)$')
NO_RULES = re.compile(r'java\.(lang\.(String|Integer|Long|Short|Double|Float|Boolean|Character)|time\.\w+|math\.\w+)$')
NESTS = {'whenNotNull', 'when'}
ENUMS = 'com.naturalist.ddd.Enums'


class CheckedArguments:
    """methods: {name: [syntax tree]} of the private methods of the class; enums: the names of our enums, whose constants
    have no rules, so that being there is all one can be asked; kinds: the types that are of a framework kind, and have
    rules."""

    def __init__(self, methods, enums=(), kinds=()):
        self.methods, self.enums, self.kinds = methods, enums, kinds

    def checked(self, tree, argument):
        declaration = next(d for d in tree['children'] if d['kind'] == 'VariableDeclaration' and declared(d) == argument)
        if TEXT.match(declaration['text']) and (self.answers_null(tree, argument) or counted_by_the_catch(tree, argument)):
            return True
        if self.answers_yes_or_no(tree, argument) or self.answers_a_missing(tree, argument, ()) \
                or self.leaves_a_null(tree, argument) or self.picks_what_to_build(tree, argument):
            return True
        return self.by(tree, argument, bool(WRITTEN.match(declaration['text'])), None, ())

    def answers_null(self, tree, text):
        """Whether the method answers null for a text that is missing or that it cannot read. It does nothing else with the
        text: it returns null when it is null, and hands it to one private method that may answer null, whose answer it
        returns null for in the next statement."""
        if not may_be_null(tree):
            return False
        statements, tested, read = tree['children'][-1]['children'], 0, 0
        for statement, following in zip(statements, [*statements[1:], None]):
            if not reads(statement, text):
                continue
            c = call(first_value(statement) or statement) if statement['kind'] == 'VariableDeclaration' and declared(statement) else None
            if returns_null_without(statement, text):
                tested += 1
            elif c and (c[2] is None or c[2]['text'] == 'this') and all(map(may_be_null, self.methods.get(c[1], [None]))) \
                    and sum(reads(a, text) for a in c[3]) == 1 and any(plain(a) and a['text'] == text for a in c[3]) \
                    and following and returns_null_without(following, declared(statement)):
                read += 1
            else:
                return False
        return tested == read == 1

    def answers_yes_or_no(self, tree, argument):
        """Whether the method is a question with an answer for a missing argument: a boolean whose body is one return,
        after an if (x == null) { return true; } or with x == null || ... or x != null && ... before anything else reads x."""
        if not any(c['kind'] == 'PrimitiveType' and c['text'] == 'boolean' for c in tree['children']):
            return False
        *before, answer = tree['children'][-1]['children'] or [None]
        if not answer or answer['kind'] != 'Return' or len(before) > 1 or not self.only_reads(answer, ()):
            return False
        if before:
            return answers_without(before[0], argument, ('true', 'false'))
        value = answer['children'][0]
        operator = operator_of(value)
        null = {'||': '==', '&&': '!='}.get(operator)
        first = next((o for o in operands(value, operator) if reads(o, argument)), None) if null else None
        return first is not None and re.fullmatch(rf'{re.escape(argument)}\s*{null}\s*null', first['text']) is not None

    def leaves_a_null(self, tree, argument):
        """Whether the method only returns a new value that has rules, and each part it makes of the argument is null when
        the argument is: x == null ? null : ..., or x != null && ... ? ... : null. A part may also be the argument itself;
        another may then be what a method of ours, which answers for its own arguments, reads out of it."""
        statements = tree['children'][-1]['children']
        built = statements[0]['children'][0] if len(statements) == 1 and statements[0]['kind'] == 'Return' and statements[0]['children'] else None
        if not built or built['kind'] != 'NewClass' or built['children'][0].get('typeFqn') not in self.kinds:
            return False
        parts = [p for p in built['children'][1:] if reads(p, argument)]
        kept = any(plain(p) for p in parts)
        if not kept and not self.has_no_rules(tree, argument):
            return False

        def read_out(part):
            c = call(part)
            return bool(c) and kept and c[0].startswith(ROOT_PACKAGE) and not LOOKS_UP.search(re.split(r'[.$]', c[0])[-1]) \
                and not (c[2] and reads(c[2], argument)) and all(plain(a) for a in c[3] if reads(a, argument))

        return bool(parts) and all(plain(p) or read_out(p) or stays_null(p, argument) and self.only_reads(p, ()) for p in parts)

    def picks_what_to_build(self, tree, argument):
        """Whether the method only builds a value of the type a text names: T t = Enums.named(T.class, text);
        if (...) { return null; } return switch (t) { case A -> TypeA.of(other); ... default -> null; }. The if asks only
        about t, and the others are handed on as they are, to types that have rules. The argument is the text or one of the
        others."""
        statements, parameters = tree['children'][-1]['children'], Method(tree).parameters
        if not may_be_null(tree) or [s['kind'] for s in statements] != ['VariableDeclaration', 'If', 'Return']:
            return False
        looked_up, unknown, answer = statements
        c, picked = call(first_value(looked_up) or looked_up), declared(looked_up)
        if not c or c[:2] != (ENUMS, 'named') or type_of(looked_up) not in self.enums or not plain(c[3][-1]):
            return False
        text = c[3][-1]['text']
        then = unknown['children'][1]
        then = then['children'][0] if then['kind'] == 'Block' and len(then['children']) == 1 else then
        if len(unknown['children']) != 2 or then['kind'] != 'Return' or [x['text'] for x in then['children']] != ['null'] \
                or any(reads(unknown['children'][0], p) for p in parameters):
            return False
        switch = answer['children'][0] if answer['children'] else None
        if not switch or switch['kind'] != 'SwitchExpression' or not reads(switch['children'][0], picked) \
                or any(reads(switch['children'][0], p) for p in parameters):
            return False
        others = set()
        for case in switch['children'][1:]:
            body = case['children'][-1]
            if case['kind'] != 'Case' or body['kind'] != 'RuleBody' or len(body['children']) != 1:
                return False
            built = body['children'][0]
            if built['text'] == 'null':
                continue
            c = call(built)
            if not c or c[0] not in self.kinds or c[1] != 'of' or not all(plain(a) and a['text'] in parameters for a in c[3]):
                return False
            others.update(a['text'] for a in c[3])
        return bool(others) and text not in others and argument in {text, *others}

    def has_no_rules(self, tree, argument):
        """Whether the argument's type has none: it is a text, a number, a time or an enum of ours, and no collection."""
        declaration = next(d for d in tree['children'] if d['kind'] == 'VariableDeclaration' and declared(d) == argument)
        types = [t['typeFqn'] for c in declaration['children'] if c['kind'] not in ('Annotation', 'Modifier', 'NamedVariable')
                 for t in within(c) if 'typeFqn' in t]
        return len(types) == 1 and bool(NO_RULES.match(types[0]) or types[0] in self.enums)

    def answers_a_missing(self, tree, argument, busy):
        """Whether the argument is declared @Nullable, its type has no rules, and null has an answer of its own: the first
        statement that reads it is if (x == null) { return ...; }, or return x == null ? ... : ..., or returns what a
        private method that does so answers. A text converted to a value that has rules is not covered, nor is one
        something is found with."""
        declaration = next(d for d in tree['children'] if d['kind'] == 'VariableDeclaration' and declared(d) == argument)
        if id(tree) in busy or not may_be_null(declaration) or not self.has_no_rules(tree, argument) \
                or self.gives_it_rules(tree, argument):
            return False
        first = next((s for s in tree['children'][-1]['children'] if reads(s, argument)), None)
        if not first:
            return False
        answer = answer_without(first, argument)
        if answer:
            return not reads(answer, argument) and (answer['text'] != 'null' or may_be_null(tree))
        c = call(first['children'][0]) if first['kind'] == 'Return' and first['children'] else None
        if not c or c[2] is not None and c[2]['text'] != 'this' or sum(reads(a, argument) for a in c[3]) != 1:
            return False
        there = [t for t in self.methods.get(c[1], ()) if len(Method(t).parameters) == len(c[3])]
        handed = [i for i, a in enumerate(c[3]) if plain(a) and a['text'] == argument]
        return len(there) == len(handed) == 1 and \
            self.answers_a_missing(there[0], Method(there[0]).parameters[handed[0]], busy + (id(tree),))

    def gives_it_rules(self, tree, argument):
        """Whether a value that has rules is made of the argument, or one is found with it."""
        names = {argument, *self.read_from(tree, argument)}
        for n in within(tree['children'][-1]):
            c = call(n)
            if c:
                owner, handed = c[0], c[3]
            elif n['kind'] == 'NewClass':
                owner, handed = next((t['typeFqn'] for t in within(n) if 'typeFqn' in t), ''), n['children'][1:]
            else:
                continue
            if (owner in self.kinds or LOOKS_UP.search(re.split(r'[.$]', owner)[-1])) and any(reads(a, x) for a in handed for x in names):
                return True
        return False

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
            if c[0] not in self.enums and LOOKS_UP.search(re.split(r'[.$]', c[0])[-1]) or c[0] in OBSERVERS:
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


def reads(tree, name):
    return any(plain(n) and n['text'] == name for n in within(tree))


def may_be_null(method):
    """Whether a method is declared to answer null."""
    return method is not None and any(c['kind'] in ('Modifier', 'Annotation', 'AnnotatedType') and c['text'].startswith('@Nullable')
                                      for c in method['children'])


def operator_of(expression):
    """What stands between the two sides of a Binary: '||', '&&' or another; None for any other expression."""
    if expression['kind'] != 'Binary':
        return None
    left, right = expression['children']
    return expression['text'][len(left['text']):len(expression['text']) - len(right['text'])].strip()


def operands(expression, operator):
    """What a chain of one operator joins, in the order it is asked."""
    if operator_of(expression) != operator:
        return [expression]
    return [o for side in expression['children'] for o in operands(side, operator)]


def returns_null_without(statement, name):
    """Whether the statement is if (name == null) { return null; }."""
    return answers_without(statement, name, ('null',))


def answers_without(statement, name, answers):
    """Whether the statement is if (name == null) { return ...; } with one of the answers."""
    answer = answer_without(statement, name) if statement['kind'] == 'If' else None
    return answer is not None and answer['text'] in answers


def answer_without(statement, name):
    """What if (name == null) { return ...; } returns, or return name == null ? ... : ... for a missing one; None for any
    other statement."""
    if statement['kind'] == 'Return' and statement['children'] and statement['children'][0]['kind'] == 'ConditionalExpression':
        test, one, other = statement['children'][0]['children']
        return one if tests_null(test, name, '==') else other if tests_null(test, name, '!=') else None
    if statement['kind'] != 'If' or len(statement['children']) != 2 or not tests_null(statement['children'][0], name, '=='):
        return None
    then = statement['children'][1]
    then = then['children'][0] if then['kind'] == 'Block' and len(then['children']) == 1 else then
    return then['children'][0] if then['kind'] == 'Return' and then['children'] else None


def stays_null(part, name):
    """Whether an expression is null when the name is, and asks that first."""
    if part['kind'] != 'ConditionalExpression':
        return False
    test, one, other = part['children']
    first = operands(test['children'][0] if test['kind'] == 'Parenthesized' else test, '&&')[0]
    return one['text'] == 'null' and tests_null(test, name, '==') or other['text'] == 'null' and tests_null(first, name, '!=')


def tests_null(test, name, operator):
    test = test['children'][0] if test['kind'] == 'Parenthesized' else test
    return test['kind'] == 'Binary' and re.fullmatch(rf'{re.escape(name)}\s*{operator}\s*null', test['text']) is not None


def counted_by_the_catch(tree, text):
    """Whether the text is only parsed into a value of the JDK, which has no rules left to check, in a try whose every catch
    counts it under its own name, with refused("text").observe(Level.INFO), and carries on. Beside that the method may only
    ask whether there is a text."""
    here, parsed = Method(tree), 0
    for n in (n for n in within(tree['children'][-1]) if plain(n) and n['text'] == text):
        around = list(here.parents(n))
        c = call(around[0])
        if not c or not c[3] or c[3][0] is not n:
            return False
        if c[1] in ASKS_FOR_A_TEXT and c[0].endswith('.StringUtils'):
            continue
        body = next((i for i, a in enumerate(around) if a['kind'] == 'Try'), None)
        # the call, the assignment, its statement and the try's block, with nothing else in it
        if c[1] != 'parse' or not c[0].startswith('java.') or len(c[3]) != 1 or body != 4 or around[1]['kind'] != 'Assignment' \
                or len(around[3]['children']) != 1 or around[body]['children'][0] is not around[3]:
            return False
        catches = around[body]['children'][1:]
        if not catches or not all(k['kind'] == 'Catch' and counts_and_carries_on(k['children'][-1], text) for k in catches):
            return False
        parsed += 1
    return parsed == 1


def counts_and_carries_on(block, name):
    if any(n['kind'] in ('Throw', 'Return') for n in within(block)):
        return False
    for statement in block['children']:
        observed = call(statement['children'][0]) if statement['kind'] == 'ExpressionStatement' else None
        refused = call(observed[2]) if observed and observed[1] == 'observe' and observed[2] else None
        if refused and refused[0] in OBSERVERS and refused[1] == 'refused' and refused[3][-1]['text'] == f'"{name}"' \
                and [a['text'] for a in observed[3]] == ['Level.INFO']:
            return True
    return False


def overload_called(tree, others):
    """The overload a method hands all its arguments to, as they are, and does nothing else but add to them; None when it
    does more, or when it does not show which overload that is. A varargs argument may be handed on as Arrays.asList(it).
    others: the syntax trees of the class's other methods of that name."""
    body = tree['children'][-1]
    if body['kind'] != 'Block' or len(body['children']) != 1 or body['children'][0]['kind'] not in ('Return', 'ExpressionStatement') \
            or not body['children'][0]['children']:
        return None
    c = call(body['children'][0]['children'][0])
    name = next(n['methodName'] for n in tree['children'] if 'methodName' in n)
    owner = next(n['methodOwnerFqn'] for n in tree['children'] if 'methodName' in n)
    if not c or c[:2] != (owner, name) or c[2] is not None and c[2]['text'] != 'this':
        return None

    def handed(argument, declaration):
        if plain(argument):
            return argument['text'] == declared(declaration)
        listed = call(argument)
        return '...' in declaration['text'] and bool(listed) and listed[:2] == ('java.util.Arrays', 'asList') \
            and len(listed[3]) == 1 and plain(listed[3][0]) and listed[3][0]['text'] == declared(declaration)

    for d in (d for d in tree['children'] if d['kind'] == 'VariableDeclaration'):
        reading = [a for a in c[3] if reads(a, declared(d))]
        if len(reading) != 1 or not handed(reading[0], d):
            return None
    fitting = [t for t in others if len(Method(t).parameters) == len(c[3])]
    return fitting[0] if len(fitting) == 1 else None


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
