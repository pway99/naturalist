// The API's types under the names the screens use. They come only from the generated schema (ADR-030 D5); nothing
// outside src/lib/api/ imports the schema itself.
export type {
	RelationshipView,
	RelationshipNode as GraphNode,
	RelationshipLink as GraphLink,
	RelationshipQuestion,
	RelationshipAnswer,
	CluesView,
	ClueView as Clue,
	Description,
	ProblemDetail as Problem,
	InsectSpeciesView,
	InsectCardPhoto,
	InsectCardStage,
	InsectCardLink,
	InsectTrees,
	InsectTreeStep,
	InsectCladeStep,
	InsectRankStep,
	InsectOrdersView,
	InsectOrderCard,
	InsectOrderGrowth
} from './schema';

export { isPartial, loadGraph, type GraphAnswer } from './graph';
export { webs, Webs } from './webs';
export { loadStructure } from './structures';
export { loadInsectOrders, loadInsectSpecies, type OrdersAnswer, type SpeciesAnswer } from './insects';
