#!/usr/bin/env python3
"""Tests of rule 6 for a method handed the rule it picks. They need no engine:

  python3 tooling/observability-review/test_picked_rule_name.py
"""
import unittest
from types import SimpleNamespace
from unittest.mock import patch

import argument_observations
from argument_observations import constraints_and_names, PICKED_RULE

FILE = 'insects/src/main/java/InsectsController.java'


def findings(descriptor):
    """refused(insect, second), whose one check is readModel(insect, "insect", only(second)) on line 2."""
    method = f'main:InsectsController#refused(Lcom/naturalist/insects/Insect;{descriptor})Z'
    used = [{'kind': 'CAPTURED', 'line': 2}]
    engine = SimpleNamespace(
        checks=[{'id': method, 'file': FILE, 'line': 1, 'arguments': ['insect', 'second'], 'checkLine': 2, 'spans': [(2, 2)]}],
        given={}, flow={method: {'parameters': [{'name': n, 'index': i, 'uses': used} for i, n in enumerate(('insect', 'second'))]}})
    with patch.object(argument_observations, 'kinds_and_constraints', lambda e: ({}, {'InsectsController.java': [(2, 'readModel', 'insect')]})), \
            patch.object(argument_observations, 'Parts', lambda e: None):
        return [(f['rule'], f['argument']) for f in constraints_and_names(engine)['found']]


class PickedRuleName(unittest.TestCase):

    def test_a_rule_that_is_picked_has_no_name_to_report(self):
        self.assertEqual([], findings(PICKED_RULE))

    def test_any_other_argument_reported_under_another_name_is_found(self):
        self.assertEqual([('REPORTED_UNDER_ANOTHER_NAME', 'second')], findings('Ljava/lang/String;'))


if __name__ == '__main__':
    unittest.main()
