#!/usr/bin/env python3
"""Tests of how the scripts read entries(map, name, key check, value check). They need no engine:

  python3 tooling/observability-review/test_entries.py
"""
import unittest
from types import SimpleNamespace

from invariant_definitions import uncovered
from kaname import CONSTRAINTS
from picked_rules import checks_in_entries, Parts
from state_observations import weakly_checked

MAP = 'Map<RankName, EolPageId>'
KINDS = {'RankName': 'com.naturalist.ddd.EntityName', 'EolPageId': 'com.naturalist.ddd.NamedValue'}


def name(text):
    return {'kind': 'Identifier', 'text': text, 'children': []}


def literal(text):
    return {'kind': 'Literal', 'text': f'"{text}"', 'children': []}


def constraint(method, *arguments, on='i'):
    called = {'kind': 'Identifier', 'text': method, 'methodOwnerFqn': CONSTRAINTS, 'methodName': method, 'children': []}
    return {'kind': 'MethodInvocation', 'text': method, 'children': [
        {'kind': 'FieldAccess', 'text': f'{on}.{method}', 'children': [name(on), called]}, *arguments]}


def entries(on_map, key_check, value_check):
    return constraint('entries', name(on_map), literal(on_map),
                      *({'kind': 'Lambda', 'text': '', 'children': [constraint(c, name(p), literal(p), on='c')]}
                        for c, p in ((key_check, 'rank'), (value_check, 'page'))))


class ChecksInEntries(unittest.TestCase):
    """Rule 7: what a method's entries(...) asks of the keys and the values of an argument."""

    def test_both_sides_are_read(self):
        self.assertEqual({'identifier', 'namedValue'}, checks_in_entries(entries('pages', 'identifier', 'namedValueOrNull'), 'pages'))

    def test_another_map_is_not(self):
        self.assertEqual(set(), checks_in_entries(entries('others', 'identifier', 'namedValue'), 'pages'))

    def test_a_check_for_null_asks_nothing_more(self):
        self.assertEqual({'notNull'}, checks_in_entries(entries('pages', 'notNull', 'notNull'), 'pages'))


class DeclaredRules(unittest.TestCase):
    """Rule 5: only(...) and except(...) pick a map by its own name; its keys and values are no rules of the record."""

    def test_the_map_is_a_rule_and_its_keys_and_values_are_not(self):
        parts = Parts.__new__(Parts)
        parts.source, parts.above = {'Identification': 'Identification.java'}, {'Identification': []}
        parts.engine = SimpleNamespace(constraints={'Identification.java': [
            (2, 'namedValue', 'page'), (3, 'entries', 'pages'), (4, 'identifier', 'rank'), (5, 'namedValue', 'page')]})
        tree = {'kind': 'Block', 'text': '', 'children': [
            constraint('namedValue', name('page'), literal('page')), entries('pages', 'identifier', 'namedValue')]}
        parts.bodies = lambda owner, method: [({'startLine': 1, 'endLine': 6}, tree)]
        self.assertEqual({'page', 'pages'}, parts.declared('Identification', 'invariants', set()))


class RecordParts(unittest.TestCase):
    """Rules 19 and 20: a record's part that entries(...) reads."""

    @staticmethod
    def rules(invariants):
        record = SimpleNamespace(observable={'Identification'}, invariants=lambda fqn: invariants, is_enum=lambda *_: False,
                                 parts=lambda fqn: [('parentPages', MAP, False)], kind=lambda type_name, fqn: KINDS.get(type_name),
                                 at=lambda fqn: {'file': 'Identification.java', 'line': 1})
        return [f['rule'] for f in uncovered(SimpleNamespace(records=record))['found']]

    def test_keys_and_values_asked_whether_they_are_valid(self):
        self.assertEqual([], self.rules('i.entries(parentPages, , (c, rank) -> c.identifier(rank, ), (c, page) -> c.namedValue(page, ))'))

    def test_keys_and_values_checked_for_null_only(self):
        self.assertEqual(['PART_CONSTRAINT_TOO_WEAK'],
                         self.rules('i.entries(parentPages, , (c, rank) -> c.notNull(rank, ), (c, page) -> c.notNull(page, ))'))

    def test_another_map_says_nothing_of_this_one(self):
        self.assertEqual(['PART_CONSTRAINT_TOO_WEAK'], self.rules(
            'i.notNull(parentPages, ).entries(others, , (c, rank) -> c.identifier(rank, ), (c, page) -> c.namedValue(page, ))'))


class ValuesHandedOn(unittest.TestCase):
    """Rule 10: a map a method checks with entries(...) before it hands it to a command."""

    @staticmethod
    def rules(tree):
        check = {'line': 3, 'constraint': 'entries', 'used': True, 'reported': 'pages', 'reads': 'pages'}
        value = {'owner': 'Writer', 'line': 1, 'value': 'pages', 'mayBeNull': False, 'checks': [check]}
        engine = SimpleNamespace(checked=[value], trees={'Writer': {'write': tree}}, outline=lambda **_: {'types': [{'members': [
            {'kind': 'method', 'startLine': 1, 'endLine': 9, 'nodeId': 'write'}]}]})
        return [f['rule'] for f in weakly_checked(engine)['found']]

    def test_its_keys_and_values_asked_whether_they_are_valid(self):
        self.assertEqual([], self.rules(entries('pages', 'identifier', 'namedValue')))

    def test_its_keys_and_values_checked_for_null_only(self):
        self.assertEqual(['VALUE_CONSTRAINT_TOO_WEAK'], self.rules(entries('pages', 'notNull', 'notNull')))


if __name__ == '__main__':
    unittest.main()
