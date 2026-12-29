#!/usr/bin/env python3
"""Tests of what rule 11 takes for a call made only when the part is there, and of the name rule 12 takes for a check's
own. They need no engine:

  python3 tooling/observability-review/test_parts_and_names.py
"""
import unittest

from argument_observations import changes_a_collection
from picked_rules import passed_only_when_present, reads_its_own_name
from test_entries import constraint, literal, name

NULL = {'kind': 'Literal', 'text': 'null', 'children': []}


def node(kind, *children, text=''):
    return {'kind': kind, 'text': text, 'children': list(children)}


def part(of='described', accessor='order'):
    return node('MethodInvocation', node('FieldAccess', name(of), {**name(accessor), 'methodName': accessor}), text=f'{of}.{accessor}()')


def binary(left, operator, right):
    return node('Binary', left, right, text=f'{left["text"]} {operator} {right["text"]}')


def update(value):
    return node('MethodInvocation', node('FieldAccess', name('orders'), {**name('update'), 'methodName': 'update'}), value)


def when(condition, then, *otherwise):
    return node('If', node('Parenthesized', condition), node('Block', *then), *(node('Else', o) for o in otherwise))


PRESENT = binary(part(), '!=', NULL)


def passes(*statements):
    return passed_only_when_present(node('Block', *statements), 'update', 'described.order()')


class OnlyWhenPresent(unittest.TestCase):

    def test_a_call_inside_the_test_passes(self):
        self.assertTrue(passes(when(PRESENT, [update(part())])))
        self.assertTrue(passes(when(binary(NULL, '!=', part()), [update(part())])))
        self.assertTrue(passes(when(binary(name('ready'), '&&', PRESENT), [update(part())])))

    def test_a_call_without_a_test_or_after_it_is_found(self):
        self.assertFalse(passes(update(part())))
        self.assertFalse(passes(when(PRESENT, []), update(part())))

    def test_a_call_in_the_else_is_found(self):
        self.assertFalse(passes(when(PRESENT, [], update(part()))))

    def test_a_test_that_does_not_say_the_part_is_there_is_found(self):
        for condition in (binary(part(), '==', NULL), binary(name('ready'), '||', PRESENT), binary(part(accessor='family'), '!=', NULL),
                          binary(part(of='other'), '!=', NULL)):
            self.assertFalse(passes(when(condition, [update(part())])))

    def test_one_call_outside_the_test_is_enough_to_be_found(self):
        self.assertFalse(passes(when(PRESENT, [update(part())]), update(part())))

    def test_a_whole_replaced_after_the_test_is_found(self):
        self.assertFalse(passes(when(PRESENT, [node('Assignment', name('described'), name('other')), update(part())])))


class ItsOwnName(unittest.TestCase):

    def test_a_check_given_the_variable_it_names_passes(self):
        self.assertTrue(reads_its_own_name(constraint('namedEntity', name('species'), literal('species')), 'namedEntity', 'species'))

    def test_a_check_given_another_variable_is_found(self):
        self.assertFalse(reads_its_own_name(constraint('namedEntity', name('identified'), literal('species')), 'namedEntity', 'species'))

    def test_one_of_two_given_another_variable_is_found(self):
        both = node('Block', *(constraint('namedEntity', name(n), literal('species')) for n in ('species', 'identified')))
        self.assertFalse(reads_its_own_name(both, 'namedEntity', 'species'))


KINDS = {'a.Beds.BedCollection': 'com.naturalist.ddd.BehavioralCollection', 'a.Bed': 'com.naturalist.ddd.NamedEntity',
         'a.Garden': 'com.naturalist.ddd.Aggregate'}


class ChangesACollection(unittest.TestCase):

    def changes(self, method, *components):
        return changes_a_collection(KINDS, f'x:y:m:{method}', lambda owner: components)

    def test_a_collections_own_copy_passes(self):
        self.assertTrue(self.changes('a/Beds$BedCollection#withReplaced(La/Bed;)La/Beds$BedCollection;'))

    def test_a_copy_of_the_type_that_holds_the_collection_passes(self):
        self.assertTrue(self.changes('a/Garden#withBed(La/Bed;)La/Garden;', 'Aspect', 'BedCollection'))
        self.assertTrue(self.changes('a/Bed#withRecord(La/Record;)La/Bed;', '@Nullable Name', 'List<Record>'))

    def test_a_copy_that_replaces_a_component_is_found(self):
        self.assertFalse(self.changes('a/Garden#withAspect(La/Aspect;)La/Garden;', 'Aspect', 'BedCollection'))

    def test_a_copy_of_a_type_that_holds_no_collection_is_found(self):
        self.assertFalse(self.changes('a/Garden#withBed(La/Bed;)La/Garden;', 'Aspect'))

    def test_a_method_that_answers_something_else_is_found(self):
        self.assertFalse(self.changes('a/Garden#withBed(La/Bed;)La/Bed;', 'BedCollection'))
        self.assertFalse(self.changes('a/Garden#planted(La/Bed;)La/Garden;', 'BedCollection'))


if __name__ == '__main__':
    unittest.main()
