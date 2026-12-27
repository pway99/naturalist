#!/usr/bin/env python3
"""Tests of which values rule 9 takes for checked though no check in the method names them. They need no engine:

  python3 tooling/observability-review/test_checked_values.py
"""
import unittest

from checked_values import CheckedValues

CONSTRAINTS, OBSERVER = 'com.naturalist.observability.Constraints', 'com.naturalist.observability.MethodObserver'
SET, LIST, STREAM, OPTIONAL = 'java.util.Set', 'java.util.List', 'java.util.stream.Stream', 'java.util.Optional'
OURS = 'com.naturalist.Rows'


def node(kind, *children, text='', **more):
    return {'kind': kind, 'text': text, 'children': list(children), **more}


def v(name):
    return node('Identifier', text=name)


def typed(name):
    return node('Identifier', text=name.rsplit('.', 1)[-1], typeFqn=name)


def named(owner, method):
    return node('Identifier', text=method, methodName=method, methodOwnerFqn=owner)


def call(owner, method, on, *arguments):
    return node('MethodInvocation', named(owner, method) if on is None else node('FieldAccess', on, named(owner, method)), *arguments)


def lam(parameter, body):
    return node('LambdaExpression', node('Parameter', declare(parameter)), body)


def declare(name, value=None):
    return node('VariableDeclaration', node('NamedVariable', v(name), *([node('Initializer', value)] if value else []), text=name))


def do(expression):
    return node('ExpressionStatement', expression)


def block(*statements):
    return node('Block', *statements)


def new(type_, *arguments):
    return node('NewClass', typed(type_), *arguments)


def loop(name, over, *body):
    return node('EnhancedForLoop', declare(name), over, block(*body))


def method(*statements, parameters=()):
    return numbered(node('MethodDeclaration', *(declare(p) for p in parameters), block(*statements)))


def numbered(tree):
    """The tree with the places the engine gives: each node starts after the one before it."""
    at = [0]

    def number(n):
        at[0] += 1
        n.update(start=at[0], line=at[0])
        for c in n['children']:
            number(c)
        n['lastLine'] = at[0]
    number(tree)
    return tree


def check(name, ending='throwWhenInvalid', constraint='entityId'):
    state = call(OBSERVER, 'state', v('methodObserver'), lam('s', call(CONSTRAINTS, constraint, v('s'), v(name), node('Literal'))))
    return do(call('com.naturalist.observability.InvariantObservation', ending, state))


def valid(name, constraint='namedEntity'):
    """validState(Level.WARN, (s, name) -> s.constraint(name, "name"))"""
    return call(OBSERVER, 'validState', v('methodObserver'), node('FieldAccess', node('Identifier', fieldName='WARN')),
                lam(name, call(CONSTRAINTS, constraint, v('s'), v(name), node('Literal'))))


def save(value):
    return do(call(OURS, 'save', v('rows'), value))


READ = call(OURS, 'read', v('rows'))


def passes(*statements, helpers=None, parameters=(), hands_on=lambda owner, name: name == 'id', kinds=('com.naturalist.Row',)):
    tree = method(*statements, parameters=parameters)
    methods = {name: [t] for name, t in (helpers or {}).items()}
    return CheckedValues(methods, hands_on, set(kinds)).passed(tree, 'save', 0, tree['lastLine'])


class HandedBack(unittest.TestCase):

    def helper(self, *statements):
        return passes(save(call(OURS, 'found', None)), helpers={'found': method(*statements)})

    def test_a_private_method_that_checks_what_it_returns_passes(self):
        self.assertTrue(self.helper(declare('row', READ), check('row'), node('Return', v('row'))))
        self.assertTrue(self.helper(declare('me', READ), node('Return', call(OPTIONAL, 'filter', v('me'), valid('name', 'identifier')))))
        self.assertTrue(passes(declare('me', call(OURS, 'found', None)), save(call(OPTIONAL, 'get', v('me'))), helpers={
            'found': method(declare('row', READ), check('row'), node('Return', call(OPTIONAL, 'of', typed(OPTIONAL), v('row'))))}))

    def test_one_that_does_not_is_found(self):
        self.assertFalse(self.helper(declare('row', READ), node('Return', v('row'))))
        self.assertFalse(self.helper(declare('row', READ), check('row', 'observe'), node('Return', v('row'))))
        self.assertFalse(self.helper(declare('row', READ), check('row', constraint='notNull'), node('Return', v('row'))))
        self.assertFalse(self.helper(declare('row', READ), node('Return', v('row')), check('row')))

    def test_every_return_counts(self):
        early = node('If', node('Parenthesized', v('ready')), block(node('Return', READ)))
        self.assertFalse(self.helper(declare('row', READ), check('row'), early, node('Return', v('row'))))

    def test_what_the_caller_gave_it_is_as_checked_as_the_caller_left_it(self):
        same = {'same': method(node('Return', v('row')), parameters=['row'])}
        handed = save(call(OURS, 'same', None, v('mine')))
        self.assertTrue(passes(declare('mine', READ), check('mine'), handed, helpers=same))
        self.assertFalse(passes(declare('mine', READ), handed, helpers=same))

    def test_a_method_of_another_class_is_found(self):
        self.assertFalse(passes(save(READ)))

    def test_a_check_in_another_branch_is_found(self):
        self.assertFalse(passes(declare('row', READ), node('If', node('Parenthesized', v('ready')), block(check('row'))), save(v('row'))))


class Collections(unittest.TestCase):
    ROWS = declare('found', call(LIST, 'toList', call(STREAM, 'filter', call(LIST, 'stream', READ), valid('row'))))

    def test_a_set_of_a_checked_value_passes_and_of_another_is_found(self):
        of = save(call(SET, 'of', typed(SET), v('id')))
        self.assertTrue(passes(of, parameters=['id']))
        self.assertTrue(passes(declare('id', READ), check('id'), of))
        self.assertFalse(passes(declare('id', READ), of))

    def test_the_names_of_filtered_rows_pass(self):
        ids = lambda of: save(call(STREAM, 'collect', call(STREAM, 'map', call(LIST, 'stream', v(of)), node('MemberReference', typed('com.naturalist.Row'), named('com.naturalist.Row', 'id'))),
                                   call('java.util.stream.Collectors', 'toSet', typed('java.util.stream.Collectors'))))
        self.assertTrue(passes(self.ROWS, ids('found')))
        self.assertFalse(passes(declare('found', READ), ids('found')))
        self.assertFalse(passes(self.ROWS, ids('found'), hands_on=lambda owner, name: False))

    def test_a_filter_that_does_not_ask_the_row_is_found(self):
        self.assertFalse(passes(save(call(STREAM, 'toList', call(STREAM, 'filter', call(LIST, 'stream', READ), valid('row', 'notNull'))))))

    def test_a_collection_filled_with_checked_values_passes(self):
        empty = declare('ids', new('java.util.HashSet'))
        fill = lambda of, value: loop('row', v(of), do(call(SET, 'add', v('ids'), value)))
        id_ = call('com.naturalist.Row', 'id', v('row'))
        self.assertTrue(passes(self.ROWS, empty, fill('found', id_), save(v('ids'))))
        self.assertFalse(passes(declare('found', READ), empty, fill('found', id_), save(v('ids'))))
        self.assertFalse(passes(self.ROWS, empty, fill('found', id_), do(call(SET, 'add', v('ids'), READ)), save(v('ids'))))

    def test_a_collection_another_method_may_fill_is_found(self):
        empty = declare('ids', new('java.util.HashSet'))
        self.assertFalse(passes(empty, do(call(OURS, 'fill', None, v('ids'))), save(v('ids')), helpers={'fill': method()}))

    def test_a_new_value_is_found(self):
        self.assertFalse(passes(save(new('com.naturalist.Row', v('id'))), parameters=['id']))
        self.assertFalse(passes(declare('row', READ), check('row'), save(call('com.naturalist.Row', 'withName', v('row'), v('row')))))


if __name__ == '__main__':
    unittest.main()
