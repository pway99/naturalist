#!/usr/bin/env python3
"""Tests of how rule 5 passes an argument whose lists a method checks one element at a time. They need no engine:

  python3 tooling/observability-review/test_one_by_one.py
"""
import unittest

from kaname import METHOD_OBSERVER
from picked_rules import Parts
from test_entries import constraint, literal, name

VIEW = 'Surroundings'


def invoke(on, method, *arguments, owner=VIEW):
    called = {'kind': 'Identifier', 'text': method, 'methodOwnerFqn': owner, 'methodName': method, 'children': []}
    return {'kind': 'MethodInvocation', 'text': f'{on["text"]}.{method}()', 'children': [
        {'kind': 'FieldAccess', 'text': f'{on["text"]}.{method}', 'children': [on, called]}, *arguments]}


def has_its_parts(argument):
    asked = {'kind': 'Identifier', 'text': 'hasItsParts', 'methodOwnerFqn': VIEW, 'methodName': 'hasItsParts', 'children': []}
    return constraint('isTrue', name(argument), {'kind': 'MemberReference', 'text': '', 'children': [name(VIEW), asked]},
                      literal('hasItsParts'))


def filtering(stream):
    return invoke(stream, 'filter', invoke(name('methodObserver'), 'validArguments', owner=METHOD_OBSERVER), owner='Stream')


def streaming(on):
    return invoke(on, 'stream', owner='BehavioralCollection')


def passes(*body, reads=(), is_collection=False):
    parts = Parts.__new__(Parts)
    parts.tree = lambda method: {'kind': 'Block', 'text': '', 'children': list(body)}
    parts.requires = lambda owner, method: {'nodes', 'relations'}
    parts.reads = lambda method, argument, descriptor: {(VIEW, r) for r in reads}
    return parts.checked_one_by_one('of', 'given', VIEW, is_collection)


class OneByOne(unittest.TestCase):

    def test_a_behavioral_collection_whose_elements_are_filtered(self):
        self.assertTrue(passes(constraint('notNull', name('given'), literal('given')), filtering(streaming(name('given'))), is_collection=True))

    def test_a_behavioral_collection_checked_for_null_only(self):
        self.assertFalse(passes(constraint('notNull', name('given'), literal('given')), streaming(name('given')), is_collection=True))

    def test_lists_asked_for_by_a_question_and_filtered(self):
        lists = [filtering(streaming(invoke(name('given'), part))) for part in ('nodes', 'relations')]
        self.assertTrue(passes(has_its_parts('given'), *lists, reads=('hasItsParts', 'nodes', 'relations')))

    def test_one_of_the_lists_is_not_filtered(self):
        lists = [filtering(streaming(invoke(name('given'), 'nodes'))), streaming(invoke(name('given'), 'relations'))]
        self.assertFalse(passes(has_its_parts('given'), *lists, reads=('hasItsParts', 'nodes', 'relations')))

    def test_another_part_is_read_unchecked(self):
        lists = [filtering(streaming(invoke(name('given'), part))) for part in ('nodes', 'relations')]
        self.assertFalse(passes(has_its_parts('given'), *lists, reads=('hasItsParts', 'nodes', 'relations', 'focus')))


if __name__ == '__main__':
    unittest.main()
