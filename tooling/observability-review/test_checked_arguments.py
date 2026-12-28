#!/usr/bin/env python3
"""Tests of which arguments rule 4 takes for checked though no arguments(...) call in the method names them. They need no
engine:

  python3 tooling/observability-review/test_checked_arguments.py
"""
import unittest

from checked_arguments import CheckedArguments, overload_called
from test_checked_values import block, call, check, CONSTRAINTS, declare, do, lam, loop, new, node, numbered, OBSERVER, OURS, typed, v

RESULT = 'com.naturalist.observability.InvariantObservation'
EOL_PAGE, STRING, COMMAND = 'com.naturalist.EolPageId', 'java.lang.String', 'com.naturalist.EolCommand'


def parameter(name, type_, text=None):
    return node('VariableDeclaration', typed(type_), node('NamedVariable', v(name), text=name), text=text or f'{type_.rsplit(".", 1)[-1]} {name}')


def local(name, type_, value):
    return node('VariableDeclaration', typed(type_), node('NamedVariable', v(name), node('Initializer', value), text=name))


def method(*statements, takes=()):
    return numbered(node('MethodDeclaration', *takes, block(*statements)))


def helper(*statements, takes):
    return method(*statements, takes=(parameter('methodObserver', OBSERVER), *takes))


def arguments(name, constraint='entityId', on='methodObserver', ending='isNotValid'):
    asked = call(CONSTRAINTS, constraint, v('i'), v(name), node('Literal'))
    return do(call(RESULT, ending, call(RESULT, 'observe', call(OBSERVER, 'arguments', v(on), lam('i', asked)))))


def checked(name, tree, **helpers):
    return CheckedArguments({n: [t] for n, t in helpers.items()}).checked(tree, name)


ID, TEXT = parameter('id', EOL_PAGE), parameter('text', STRING)
READ = call(EOL_PAGE, 'of', typed(EOL_PAGE), v('text'))


class ByAHelper(unittest.TestCase):

    def asks(self, there, *more, takes=(ID,)):
        return checked('id', method(do(call(OURS, 'unreadable', None, v('methodObserver'), v('id'), *more)), takes=takes), unreadable=there)

    def test_a_private_method_that_checks_it_through_the_observer_it_is_handed_passes(self):
        self.assertTrue(self.asks(helper(arguments('page'), takes=(parameter('page', EOL_PAGE),))))

    def test_one_that_does_not_check_it_is_reported(self):
        self.assertFalse(self.asks(helper(do(call(OURS, 'show', v('model'), v('page'))), takes=(parameter('page', EOL_PAGE),))))
        self.assertFalse(self.asks(helper(arguments('other'), takes=(parameter('page', EOL_PAGE), parameter('other', EOL_PAGE))), v('other')))

    def test_a_check_whose_result_is_ignored_is_reported(self):
        self.assertFalse(self.asks(helper(arguments('page', ending='toString'), takes=(parameter('page', EOL_PAGE),))))

    def test_a_check_under_the_helpers_own_name_is_reported(self):
        self.assertFalse(self.asks(helper(arguments('page', on='own'), takes=(parameter('page', EOL_PAGE),))))
        self.assertFalse(checked('id', method(do(call(OURS, 'unreadable', None, v('id'))), takes=(ID,)),
                                 unreadable=method(arguments('page'), takes=(parameter('page', EOL_PAGE),))))

    def test_a_helper_of_another_class_is_reported(self):
        tree = method(do(call(OURS, 'unreadable', v('pages'), v('methodObserver'), v('id'))), takes=(ID,))
        self.assertFalse(checked('id', tree, unreadable=helper(arguments('page'), takes=(parameter('page', EOL_PAGE),))))

    def test_a_helper_of_the_helper_passes_and_one_that_calls_itself_ends(self):
        again = helper(do(call(OURS, 'unreadable', None, v('methodObserver'), v('page'))), takes=(parameter('page', EOL_PAGE),))
        self.assertFalse(self.asks(again))
        outer = helper(do(call(OURS, 'inner', None, v('methodObserver'), v('page'))), takes=(parameter('page', EOL_PAGE),))
        tree = method(do(call(OURS, 'outer', None, v('methodObserver'), v('id'))), takes=(ID,))
        self.assertTrue(checked('id', tree, outer=outer, inner=helper(arguments('p'), takes=(parameter('p', EOL_PAGE),))))


class ReadIntoAValue(unittest.TestCase):

    def test_a_text_whose_value_is_checked_passes(self):
        self.assertTrue(checked('text', method(local('page', EOL_PAGE, READ), arguments('page', 'namedValue'), takes=(TEXT,))))

    def test_a_text_whose_value_is_not_checked_is_reported(self):
        self.assertFalse(checked('text', method(local('page', EOL_PAGE, READ), takes=(TEXT,))))
        self.assertFalse(checked('text', method(local('page', EOL_PAGE, READ), arguments('page', 'namedValue', ending='toString'), takes=(TEXT,))))

    def test_a_value_checked_as_state_is_reported(self):
        self.assertFalse(checked('text', method(local('page', EOL_PAGE, READ), check('page', constraint='namedValue'), takes=(TEXT,))))

    def test_a_value_of_ours_has_to_be_asked_whether_it_is_valid(self):
        self.assertFalse(checked('text', method(local('page', EOL_PAGE, READ), arguments('page', 'notNull'), takes=(TEXT,))))

    def test_a_copy_of_the_text_needs_any_check(self):
        trimmed = local('typed', STRING, call('org.apache.commons.lang3.StringUtils', 'trimToNull', typed(STRING), v('text')))
        self.assertTrue(checked('text', method(trimmed, arguments('typed', 'maxLength'), takes=(TEXT,))))

    def test_what_is_found_with_a_text_does_not_check_it(self):
        found = local('page', EOL_PAGE, call(COMMAND, 'pageOf', v('command'), v('text')))
        self.assertFalse(checked('text', method(found, arguments('page', 'namedValue'), takes=(TEXT,))))
        asked = local('page', EOL_PAGE, call(OURS, 'find', None, v('text')))
        self.assertFalse(checked('text', method(asked, arguments('page', 'namedValue'), takes=(TEXT,)),
                                 find=method(node('Return', call(COMMAND, 'pageOf', v('command'), v('text'))), takes=(TEXT,))))

    def test_a_value_made_from_an_argument_of_ours_does_not_check_it(self):
        made = local('page', EOL_PAGE, call(EOL_PAGE, 'next', v('id')))
        self.assertFalse(checked('id', method(made, arguments('page', 'namedValue'), takes=(ID,))))

    def test_an_enum_only_has_to_be_there(self):
        tree = method(local('page', EOL_PAGE, READ), arguments('page', 'notNull'), takes=(TEXT,))
        self.assertTrue(CheckedArguments({}, {EOL_PAGE}).checked(tree, 'text'))
        self.assertFalse(CheckedArguments({}).checked(tree, 'text'))

    def test_a_copy_of_the_text_handed_to_a_private_method_that_checks_it_passes(self):
        there = helper(local('page', EOL_PAGE, READ), arguments('page', 'namedValue'), takes=(TEXT,))
        trimmed = local('typed', STRING, call('org.apache.commons.lang3.StringUtils', 'trimToNull', typed(STRING), v('text')))
        tree = method(trimmed, do(call(OURS, 'found', None, v('methodObserver'), v('typed'))), takes=(TEXT,))
        self.assertTrue(checked('text', tree, found=there))
        self.assertFalse(checked('text', tree, found=helper(local('page', EOL_PAGE, READ), takes=(TEXT,))))

    def test_only_what_an_argument_is_converted_to_may_be_reported_under_its_name(self):
        found = local('stored', EOL_PAGE, call(COMMAND, 'pageOf', v('command'), v('text')))
        tree = method(local('page', EOL_PAGE, READ), found, takes=(TEXT, ID))
        names = CheckedArguments({})
        self.assertTrue(names.converted_from(tree, 'text', 'page'))
        self.assertFalse(names.converted_from(tree, 'text', 'stored'))
        self.assertFalse(names.converted_from(tree, 'id', 'page'))
        self.assertFalse(names.converted_from(tree, 'page', 'page'))

    def test_each_text_of_a_list_passes(self):
        texts = parameter('texts', 'java.util.List', 'List<String> texts')
        body = local('page', EOL_PAGE, READ), arguments('page', 'namedValue')
        self.assertTrue(checked('texts', method(loop('text', v('texts'), *body), takes=(texts,))))
        ids = parameter('texts', 'java.util.List', 'List<EolPageId> texts')
        self.assertFalse(checked('texts', method(loop('text', v('texts'), *body), takes=(ids,))))


NULLABLE = node('Modifier', text='@Nullable')
NOTHING = node('Return', node('Literal', text='null'))
INFO = node('FieldAccess', typed('com.naturalist.observability.Level'), node('Identifier', text='INFO', fieldName='INFO'), text='Level.INFO')


def without(name, then=NOTHING):
    """if (name == null) { return null; }"""
    test = node('Binary', v(name), node('Literal', text='null'), text=f'{name} == null')
    return node('If', node('Parenthesized', test), block(then))


class AnsweredWithNull(unittest.TestCase):
    """NamedValues.read answers null for a text it cannot read as the type, and whoever asked checks the answer."""

    def read(self, *statements, answers=(NULLABLE,), helper=(NULLABLE,)):
        tree = numbered(node('MethodDeclaration', *answers, TEXT, block(*statements)))
        return checked('text', tree, valueOf=numbered(node('MethodDeclaration', *helper, TEXT, block())))

    def setUp(self):
        self.value = local('value', 'java.lang.Object', call(OURS, 'valueOf', None, v('text')))
        self.built = node('Return', call(OURS, 'build', None, v('value')))

    def test_a_text_that_cannot_be_read_and_is_answered_with_null_passes(self):
        self.assertTrue(self.read(without('text'), self.value, without('value'), self.built))

    def test_a_method_that_does_not_say_it_may_answer_null_is_reported(self):
        self.assertFalse(self.read(without('text'), self.value, without('value'), self.built, answers=()))
        self.assertFalse(self.read(without('text'), self.value, without('value'), self.built, helper=()))

    def test_a_value_that_is_used_without_asking_whether_it_was_read_is_reported(self):
        self.assertFalse(self.read(without('text'), self.value, self.built))
        self.assertFalse(self.read(without('text'), self.value, self.built, without('value')))

    def test_a_missing_text_that_is_not_answered_with_null_is_reported(self):
        self.assertFalse(self.read(self.value, without('value'), self.built))
        other = node('Return', node('Literal', text='""'))
        self.assertFalse(self.read(without('text', other), self.value, without('value'), self.built))

    def test_a_text_that_is_used_for_something_else_too_is_reported(self):
        self.assertFalse(self.read(without('text'), self.value, without('value'), do(call(OURS, 'save', v('rows'), v('text'))), self.built))

    def test_a_text_read_by_a_method_of_another_class_is_reported(self):
        value = local('value', 'java.lang.Object', call(OURS, 'valueOf', v('rows'), v('text')))
        self.assertFalse(self.read(without('text'), value, without('value'), self.built))


class AnswersYesOrNo(unittest.TestCase):
    """EntityId.isValid answers false for null, and InsectFamily.belongsToOrder answers true: null is a fair question."""

    def setUp(self):
        self.valid = call(EOL_PAGE, 'isValid', v('id'))
        self.valid['text'] = 'id.isValid()'

    def joined(self, operator, *sides):
        first, *rest = sides
        for side in rest:
            first = node('Binary', first, side, text=f"{first['text']} {operator} {side['text']}")
        return first

    def null(self, operator, name='id'):
        return self.joined(operator, v(name), node('Literal', text='null'))

    def asks(self, *statements, answers='boolean', **helpers):
        kind = node('PrimitiveType' if answers == 'boolean' else 'Identifier', text=answers)
        return checked('id', numbered(node('MethodDeclaration', kind, ID, block(*statements))), **helpers)

    def answer(self, *sides, operator='&&'):
        return node('Return', self.joined(operator, *sides))

    def test_a_question_that_answers_a_missing_argument_first_passes(self):
        self.assertTrue(self.asks(self.answer(self.null('!='), self.valid)))
        self.assertTrue(self.asks(self.answer(self.null('=='), self.valid, operator='||')))
        self.assertTrue(self.asks(self.answer(self.null('==', 'info'), self.null('=='), self.valid, operator='||')))
        self.assertTrue(self.asks(without('id', node('Return', node('Literal', text='true'))), node('Return', self.valid)))

    def test_a_question_without_an_answer_for_null_is_reported(self):
        self.assertFalse(self.asks(node('Return', self.valid)))
        self.assertFalse(self.asks(self.answer(self.valid, self.null('!='))))
        self.assertFalse(self.asks(self.answer(self.null('!=', 'info'), self.valid)))

    def test_one_that_reads_the_argument_when_it_is_null_is_reported(self):
        self.assertFalse(self.asks(self.answer(self.null('!='), self.valid, operator='||')))
        self.assertFalse(self.asks(self.answer(self.null('=='), self.valid)))

    def test_a_method_that_answers_anything_else_is_reported(self):
        self.assertFalse(self.asks(self.answer(self.null('!='), self.valid), answers='String'))

    def test_a_method_that_does_more_than_answer_is_reported(self):
        self.assertFalse(self.asks(do(call(OURS, 'add', v('rows'), v('other'))), self.answer(self.null('!='), self.valid)))
        removed = call(COMMAND, 'remove', v('command'), v('id'))
        self.assertFalse(self.asks(self.answer(self.null('!='), removed)))


class AnswersAMissingOne(unittest.TestCase):
    """EolTraitLists.split answers an empty list for a missing text, and EolTraitTexts.source hands it to a method that does."""

    def setUp(self):
        self.empty = node('Literal', text='""')
        self.length = call(STRING, 'strip', v('text'))

    def text(self, name='text', type_=STRING, nullable=True):
        return node('VariableDeclaration', *([NULLABLE] if nullable else []), typed(type_), node('NamedVariable', v(name), text=name),
                    text=f'@Nullable String {name}')

    def asks(self, *statements, takes=None, answers=(), kinds=(), **helpers):
        tree = numbered(node('MethodDeclaration', *answers, takes or self.text(), block(*statements)))
        return CheckedArguments({n: [t] for n, t in helpers.items()}, kinds=kinds).checked(tree, 'text')

    def choice(self, operator, one, other):
        test = node('Binary', v('text'), node('Literal', text='null'), text=f'text {operator} null')
        return node('Return', node('ConditionalExpression', test, one, other))

    def test_a_missing_text_that_has_its_own_answer_passes(self):
        self.assertTrue(self.asks(without('text', node('Return', self.empty)), node('Return', self.length)))
        self.assertTrue(self.asks(self.choice('==', self.empty, self.length)))
        self.assertTrue(self.asks(self.choice('!=', self.length, self.empty)))

    def test_null_is_an_answer_where_the_method_says_so(self):
        self.assertTrue(self.asks(without('text'), node('Return', self.length), answers=(NULLABLE,)))
        self.assertFalse(self.asks(without('text'), node('Return', self.length)))

    def test_a_text_that_is_not_declared_nullable_is_reported(self):
        self.assertFalse(self.asks(self.choice('==', self.empty, self.length), takes=self.text(nullable=False)))

    def test_a_value_of_our_own_type_or_a_collection_is_reported(self):
        for type_ in (EOL_PAGE, 'java.util.List', 'java.lang.Object'):
            self.assertFalse(self.asks(self.choice('==', self.empty, self.length), takes=self.text(type_=type_)))

    def test_a_text_that_is_read_first_or_answered_with_itself_or_nothing_is_reported(self):
        self.assertFalse(self.asks(do(self.length), without('text', node('Return', self.empty))))
        self.assertFalse(self.asks(self.choice('==', v('text'), self.length)))
        self.assertFalse(self.asks(without('text', node('Return')), do(self.length)))
        self.assertFalse(self.asks(self.choice('!=', self.empty, self.length)))

    def test_something_put_in_the_place_of_null_and_worked_on_is_reported(self):
        self.assertFalse(self.asks(node('Return', call(OURS, 'rules', v('rows'), self.choice('==', self.empty, v('text'))['children'][0]))))

    def test_a_text_converted_to_a_value_with_rules_or_searched_by_is_reported(self):
        missing = without('text', node('Return', self.empty))
        self.assertFalse(self.asks(missing, node('Return', READ), kinds=(EOL_PAGE,)))
        self.assertFalse(self.asks(missing, node('Return', new(EOL_PAGE, v('text'))), kinds=(EOL_PAGE,)))
        self.assertFalse(self.asks(missing, node('Return', call(COMMAND, 'find', v('command'), v('text')))))

    def test_a_private_method_that_answers_it_passes(self):
        handed = node('Return', call(OURS, 'insert', None, v('text'), v('mapper')))
        def there(*statements):
            return numbered(node('MethodDeclaration', NULLABLE, self.text('t'), declare('mapper'), block(*statements)))
        self.assertTrue(self.asks(handed, insert=there(without('t'), do(call(STRING, 'strip', v('t'))))))
        self.assertFalse(self.asks(handed, insert=there(do(call(STRING, 'strip', v('t'))))))
        self.assertFalse(self.asks(handed))


class LeavesANull(unittest.TestCase):
    """EmailAddress.of tidies a text and keeps a null, for the address's own rules to refuse."""

    def setUp(self):
        self.null, self.tidied = node('Literal', text='null'), call(STRING, 'strip', v('text'))

    def asked(self, operator, name='text'):
        return node('Binary', v(name), node('Literal', text='null'), text=f'{name} {operator} null')

    def choice(self, test, one, other):
        return node('ConditionalExpression', test, one, other)

    def asks(self, *parts, kinds=(EOL_PAGE,), before=(), takes=TEXT):
        tree = method(*before, node('Return', new(EOL_PAGE, *parts)), takes=(takes,))
        return CheckedArguments({}, kinds=kinds).checked(tree, 'text')

    def test_a_factory_that_tidies_a_text_and_keeps_a_null_passes(self):
        self.assertTrue(self.asks(self.choice(self.asked('=='), self.null, self.tidied)))
        self.assertTrue(self.asks(self.choice(self.asked('!='), self.tidied, self.null)))
        both = node('Binary', self.asked('!='), self.tidied, text='text != null && ')
        self.assertTrue(self.asks(self.choice(both, self.tidied, self.null)))

    def test_an_enum_whose_name_looks_like_a_repositorys_passes(self):
        source = 'com.naturalist.MetricsCriteria.Source'
        part = self.choice(self.asked('=='), self.null, call(source, 'defaultBy', v('text')))
        tree = method(node('Return', new(EOL_PAGE, v('text'), part)), takes=(parameter('text', source),))
        self.assertTrue(CheckedArguments({}, enums={source}, kinds=(EOL_PAGE,)).checked(tree, 'text'))
        self.assertFalse(CheckedArguments({}, kinds=(EOL_PAGE,)).checked(tree, 'text'))

    def test_a_part_read_out_of_an_argument_that_is_kept_too_passes(self):
        part = call(OURS, 'versionIn', typed(OURS), v('text'))
        self.assertTrue(self.asks(v('text'), part))
        self.assertFalse(self.asks(part))
        self.assertFalse(self.asks(v('text'), call(COMMAND, 'find', v('command'), v('text'))))

    def test_something_put_in_the_place_of_null_is_reported(self):
        self.assertFalse(self.asks(self.choice(self.asked('=='), node('Literal', text='""'), self.tidied)))

    def test_a_text_read_without_asking_whether_it_is_there_is_reported(self):
        self.assertFalse(self.asks(self.tidied))
        self.assertFalse(self.asks(self.choice(self.asked('!=', 'other'), self.tidied, self.null)))

    def test_a_type_without_rules_or_a_method_that_does_more_is_reported(self):
        kept = self.choice(self.asked('=='), self.null, self.tidied)
        self.assertFalse(self.asks(kept, kinds=()))
        self.assertFalse(self.asks(kept, before=(do(call(OURS, 'add', v('rows'), v('text'))),)))

    def test_a_value_of_our_own_type_that_only_gives_a_part_is_reported(self):
        page = parameter('text', EOL_PAGE)
        self.assertFalse(self.asks(self.choice(self.asked('=='), self.null, self.tidied), takes=page))


class PicksWhatToBuild(unittest.TestCase):
    """ArachnidRankName.read answers null for a rank it does not know, and leaves a malformed slug to the name's own rules."""

    ENUMS, RANK = 'com.naturalist.ddd.Enums', 'com.naturalist.LinealRank'

    def setUp(self):
        self.null = node('Literal', text='null')

    def built(self, *handed, type_=EOL_PAGE, by='of'):
        return call(type_, by, typed(type_), *(handed or [v('slug')]))

    def case(self, answer):
        return node('Case', node('ConstantCaseLabel', v('ORDER')), node('RuleBody', answer))

    def asks(self, *answers, argument='slug', by=None, asked=None, unknown=None, before=(), nullable=True, kinds=(EOL_PAGE,), on='picked'):
        looked_up = local('picked', self.RANK, by or call(self.ENUMS, 'named', typed(self.ENUMS), node('FieldAccess', typed(self.RANK)), v('rank')))
        guard = node('If', node('Parenthesized', call(OURS, 'isKnown', None, asked or v('picked'))), block(node('Return', unknown or self.null)))
        switch = node('SwitchExpression', node('Parenthesized', v(on)), *map(self.case, answers or (self.built(), self.null)))
        takes = (*([node('Modifier', text='@Nullable')] if nullable else []), parameter('rank', STRING), parameter('slug', STRING))
        tree = method(looked_up, *before, guard, node('Return', switch), takes=takes)
        return CheckedArguments({}, enums={self.RANK}, kinds=kinds).checked(tree, argument)

    def test_a_factory_that_a_text_tells_which_type_to_build_passes(self):
        self.assertTrue(self.asks(argument='rank'))
        self.assertTrue(self.asks(argument='slug'))

    def test_a_type_without_rules_or_one_that_is_not_made_by_of_is_reported(self):
        self.assertFalse(self.asks(kinds=()))
        self.assertFalse(self.asks(self.built(by='parse'), self.null))
        self.assertFalse(self.asks(self.built(), self.built(type_=COMMAND)))

    def test_an_argument_that_is_worked_on_is_reported(self):
        self.assertFalse(self.asks(self.built(call(STRING, 'strip', v('slug'))), self.null))
        self.assertFalse(self.asks(asked=v('slug')))
        self.assertFalse(self.asks(on='slug'))
        self.assertFalse(self.asks(self.built(v('rank')), self.null, argument='rank'))

    def test_an_unknown_text_that_is_not_answered_with_null_is_reported(self):
        self.assertFalse(self.asks(unknown=self.built()))
        self.assertFalse(self.asks(nullable=False))
        self.assertFalse(self.asks(by=call(COMMAND, 'find', v('command'), v('rank'))))

    def test_a_method_that_does_more_or_builds_nothing_is_reported(self):
        self.assertFalse(self.asks(before=(do(call(OURS, 'add', v('rows'), v('slug'))),)))
        self.assertFalse(self.asks(self.null))


class CallsAnOverload(unittest.TestCase):
    """SnapshotCache.start only adds the retry delay, and calls the start that checks everything."""

    def named(self, *statements, takes, name='start'):
        own = node('Identifier', text=name, methodName=name, methodOwnerFqn=OURS)
        return numbered(node('MethodDeclaration', own, *takes, *([block(*statements)] if statements else [])))

    def setUp(self):
        self.two = self.named(arguments('id'), takes=(ID, parameter('delay', STRING)))
        self.delay = node('Literal', text='"1 s"')

    def calls(self, *handed, name='start', on=None, takes=(ID,), others=None, before=()):
        tree = self.named(*before, node('Return', call(OURS, name, on, *handed)), takes=takes)
        return overload_called(tree, others or [self.two])

    def test_an_overload_handed_the_argument_as_it_is_is_found(self):
        self.assertIs(self.two, self.calls(v('id'), self.delay))
        without_body = self.named(takes=(ID, parameter('delay', STRING)))
        self.assertIs(without_body, self.calls(v('id'), self.delay, others=[without_body]))

    def test_a_varargs_argument_may_be_handed_on_as_a_list(self):
        listed = call('java.util.Arrays', 'asList', typed('java.util.Arrays'), v('ids'))
        ids = parameter('ids', EOL_PAGE, 'EolPageId... ids')
        self.assertIs(self.two, self.calls(listed, self.delay, takes=(ids,)))
        self.assertIsNone(self.calls(listed, self.delay, takes=(parameter('ids', EOL_PAGE),)))

    def test_a_method_that_works_on_the_argument_or_does_more_is_reported(self):
        self.assertIsNone(self.calls(call(EOL_PAGE, 'next', v('id')), self.delay))
        self.assertIsNone(self.calls(v('id'), self.delay, before=(do(call(OURS, 'add', v('rows'), v('id'))),)))

    def test_an_argument_that_is_not_handed_on_is_reported(self):
        self.assertIsNone(self.calls(v('id'), self.delay, takes=(ID, parameter('title', STRING))))

    def test_another_method_or_another_object_is_reported(self):
        self.assertIsNone(self.calls(v('id'), self.delay, name='begin'))
        self.assertIsNone(self.calls(v('id'), self.delay, on=v('delegate')))

    def test_two_overloads_that_fit_are_reported(self):
        self.assertIsNone(self.calls(v('id'), self.delay, others=[self.two, self.named(arguments('page'), takes=(TEXT, ID))]))


class CountedByTheCatch(unittest.TestCase):
    """IdentificationController.identify counts a capturedAt it cannot parse, and carries on with now."""

    def parsed(self, *caught, beside=(), after=(), owner='java.time.Instant', name='parse'):
        assigned = node('Assignment', v('observedOn'), call(owner, name, typed(owner), v('text')))
        tried = node('Try', block(do(assigned), *beside),
                     *(node('Catch', declare('unparsable'), block(*c)) for c in (caught or [()])))
        there = node('Parenthesized', call('org.apache.commons.lang3.StringUtils', 'isNotBlank', typed('StringUtils'), v('text')))
        return checked('text', method(node('If', there, block(tried)), *after, takes=(TEXT,)))

    def refused(self, name='text', level=INFO, ending='observe', check='refused'):
        return do(call(RESULT, ending, call(OBSERVER, check, v('methodObserver'), node('Literal', text=f'"{name}"')), level))

    def test_a_text_the_catch_counts_under_its_name_passes(self):
        self.assertTrue(self.parsed((self.refused(),)))

    def test_a_catch_that_does_not_count_it_is_reported(self):
        self.assertFalse(self.parsed(()))
        self.assertFalse(self.parsed((self.refused(), ), ()))

    def test_one_counted_under_another_name_is_reported(self):
        self.assertFalse(self.parsed((self.refused('readable'),)))
        self.assertFalse(self.parsed((self.refused(check='noticeError'),)))

    def test_one_counted_at_another_level_or_not_at_all_is_reported(self):
        warn = node('FieldAccess', text='Level.WARN')
        self.assertFalse(self.parsed((self.refused(level=warn),)))
        self.assertFalse(self.parsed((self.refused(ending='toString'),)))

    def test_a_catch_that_does_not_carry_on_is_reported(self):
        self.assertFalse(self.parsed((self.refused(), node('Throw', v('unparsable')))))

    def test_a_value_of_ours_still_has_rules_to_check(self):
        self.assertFalse(self.parsed((self.refused(),), owner=EOL_PAGE))

    def test_a_text_that_is_used_for_something_else_too_is_reported(self):
        self.assertFalse(self.parsed((self.refused(),), after=(do(call(OURS, 'save', v('rows'), v('text'))),)))
        self.assertFalse(self.parsed((self.refused(),), beside=(do(call(OURS, 'save', v('rows'))),)))


if __name__ == '__main__':
    unittest.main()
