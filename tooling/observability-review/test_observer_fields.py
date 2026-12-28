#!/usr/bin/env python3
"""Tests of rule 29: where an Observer is made. They need no engine:

  python3 tooling/observability-review/test_observer_fields.py
"""
import unittest
from types import SimpleNamespace
from unittest.mock import patch

import observer_fields
from observer_fields import observer_fields as look_for, OBSERVER


def node(kind, *children, **more):
    return {'kind': kind, 'children': list(children), 'line': 1, 'lastLine': 1, **more}


CREATED = node('MethodInvocation', node('FieldAccess', node('Identifier'), node('Identifier', methodName='forClass', methodOwnerFqn=OBSERVER)))
CHAINED = node('MethodInvocation', node('FieldAccess', CREATED, node('Identifier', methodName='forMethod', methodOwnerFqn=OBSERVER)))
KEPT, LOCAL = node('Identifier', fieldName='observer'), node('Identifier')


def rules(member=None, body=None):
    """The rules broken by the one call of a type."""
    place = ('com.naturalist.Foo', 'kernels/a', 1, {'enclosingClassFqn': 'com.naturalist.Foo', 'enclosingMemberSig': member, 'role': 'invocation'})
    engine = SimpleNamespace(sites=lambda *a, **k: [place])
    with patch.object(observer_fields, 'test_classes', lambda e: set()), patch.object(observer_fields, 'syntax', lambda e, r: body):
        return [r['rule'] for r in look_for(engine)['found']]


class ObserverFields(unittest.TestCase):

    def test_one_made_in_a_method_is_found(self):
        self.assertEqual(['OBSERVER_MADE_IN_A_METHOD'], rules('of()'))

    def test_one_made_in_a_field_passes(self):
        self.assertEqual([], rules())

    def test_a_constructor_passes_only_when_it_keeps_the_observer_in_a_field(self):
        self.assertEqual([], rules('Foo()', node('Block', node('Assignment', KEPT, CREATED))))
        self.assertEqual(['OBSERVER_MADE_IN_A_METHOD'], rules('Foo()', node('Block', node('Assignment', LOCAL, CREATED))))
        self.assertEqual(['OBSERVER_MADE_IN_A_METHOD'], rules('Foo()', node('Block', node('Assignment', KEPT, CHAINED))))


if __name__ == '__main__':
    unittest.main()
