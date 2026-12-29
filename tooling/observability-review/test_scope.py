#!/usr/bin/env python3
"""Tests of which classes a review looks at. They need no engine:

  python3 tooling/observability-review/test_scope.py
"""
import unittest

from kaname import in_scope

PACKAGE = 'com.naturalist.observability.'


class TheClassesThatObserve(unittest.TestCase):
    """What runs when an argument is checked cannot check its own arguments without calling itself."""

    def test_they_are_left_out(self):
        for name in ('Observer', 'Constraints', 'ConstraintCollection', 'ConstraintSet', 'constraints.NotNullConstraint'):
            self.assertFalse(in_scope('kernels/framework', PACKAGE + name, set()), name)

    def test_their_neighbours_are_not(self):
        for name in ('metrics.MetricsCriteria', 'ConstraintSetReader', 'MeterNames'):
            self.assertTrue(in_scope('kernels/framework', PACKAGE + name, set()), name)


if __name__ == '__main__':
    unittest.main()
