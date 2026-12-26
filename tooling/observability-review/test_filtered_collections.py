#!/usr/bin/env python3
"""Tests of how the scripts read validArguments(collection, label, level, check). They need no engine:

  python3 tooling/observability-review/test_filtered_collections.py
"""
import unittest
from types import SimpleNamespace
from unittest.mock import patch

import argument_observations
from argument_observations import arguments_left_out, constraints_and_names, unchecked_elements, used_before_check
from kaname import METHOD_OBSERVER, OBSERVER
from picked_rules import filtered_collections
from test_entries import constraint, literal, name
from test_one_by_one import invoke

FILE = 'insects/src/main/java/InsectsRelations.java'
REF = 'com.naturalist.catalog.EntityRef'
METHOD = 'main:insects:java:x:InsectsRelations#describe(Ljava/util/Set;)Ljava/util/List;'


def filtering(label='refs', check='valueObject', owner=METHOD_OBSERVER):
    named = [literal('describe')] if owner == OBSERVER else []
    each = {'kind': 'Lambda', 'text': '', 'children': [constraint(check, name('ref'), literal('ref'))]}
    return invoke(name('observer'), 'validArguments', *named, name('refs'), literal(label), name('WARN'), each, owner=owner)


def engine(tree, *read_before, owner='InsectsRelations', method='describe'):
    """describe(refs), whose one check is on line 3."""
    uses = [{'kind': 'READ', 'line': line} for line in (*read_before, 3)]
    made = SimpleNamespace(
        checks=[{'id': METHOD, 'file': FILE, 'line': 1, 'owner': owner, 'method': method, 'arguments': ['refs'], 'unnamedArguments': 0,
                 'checkLine': 3, 'spans': [(3, 3)]}],
        flow={METHOD: {'parameters': [{'name': 'refs', 'index': 0, 'uses': uses}]}},
        filtering={METHOD}, private=set(), needs_no_check=lambda row: set())
    constraints = {'InsectsRelations.java': [(3, 'valueObject', 'ref')]}
    with patch.object(argument_observations, 'syntax', lambda e, row: tree), \
            patch.object(argument_observations, 'kinds_and_constraints', lambda e: ({REF: 'com.naturalist.ddd.ValueObject'}, constraints)), \
            patch.object(argument_observations, 'held_types', lambda e, owners: ({(METHOD, 0): [REF]}, set())), \
            patch.object(argument_observations, 'Parts', lambda e: None):
        return [f['rule'] for f in (*arguments_left_out(made)['leftOut'], *constraints_and_names(made)['found'],
                                    *unchecked_elements(made)['found'], *used_before_check(made)['found'])]


class FilteredCollections(unittest.TestCase):

    def test_the_collection_its_label_and_the_check_of_each_element_are_read(self):
        for owner in (METHOD_OBSERVER, OBSERVER):
            self.assertEqual({'refs': ('refs', {'valueObject'})}, filtered_collections(filtering(owner=owner)))

    def test_the_filter_without_a_collection_is_not_one(self):
        self.assertEqual({}, filtered_collections(invoke(name('observer'), 'validArguments', name('WARN'), name('check'), owner=METHOD_OBSERVER)))

    def test_a_filtered_collection_has_no_finding(self):
        self.assertEqual([], engine(filtering()))

    def test_another_label_is_found(self):
        self.assertEqual(['REPORTED_UNDER_ANOTHER_NAME'], engine(filtering(label='entries')))

    def test_elements_checked_for_null_only_are_found(self):
        self.assertEqual(['ELEMENTS_NOT_CHECKED'], engine(filtering(check='notNull')))

    def test_the_elements_a_dbo_maps_are_the_consumers_to_check(self):
        self.assertEqual([], engine(filtering(check='notNull'), owner='InsectOrderDbo', method='toEntity'))

    def test_another_method_of_a_dbo_and_another_types_to_entity_are_not_passed(self):
        for owner, method in (('InsectOrderDbo', 'from'), ('InsectsRelations', 'toEntity')):
            self.assertEqual(['ELEMENTS_NOT_CHECKED'], engine(filtering(check='notNull'), owner=owner, method=method))

    def test_a_use_before_the_filter_is_found(self):
        self.assertEqual(['ARGUMENT_USED_BEFORE_CHECK'], engine(filtering(), 2))


if __name__ == '__main__':
    unittest.main()
