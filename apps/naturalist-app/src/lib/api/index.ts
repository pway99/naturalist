import type { components } from './schema';

// The API's types under the names the screens use. They come only from the generated schema (ADR-030 D5); nothing
// outside src/lib/api/ imports the schema itself.
export type RelationshipView = components['schemas']['RelationshipView'];
export type GraphNode = components['schemas']['RelationshipNode'];
export type GraphLink = components['schemas']['RelationshipLink'];
export type Description = components['schemas']['Description'];
export type Problem = components['schemas']['ProblemDetail'];
export type InsectSpeciesView = components['schemas']['InsectSpeciesView'];
export type InsectCardPhoto = components['schemas']['InsectCardPhoto'];
export type InsectCardStage = components['schemas']['InsectCardStage'];
export type InsectCardLink = components['schemas']['InsectCardLink'];
export type InsectTrees = components['schemas']['InsectTrees'];
export type InsectTreeStep = components['schemas']['InsectTreeStep'];
export type InsectCladeStep = components['schemas']['InsectCladeStep'];
export type InsectRankStep = components['schemas']['InsectRankStep'];
export type InsectOrdersView = components['schemas']['InsectOrdersView'];
export type InsectOrderCard = components['schemas']['InsectOrderCard'];
export type InsectOrderGrowth = components['schemas']['InsectOrderGrowth'];

export { loadGraph, type GraphAnswer } from './graph';
export { loadStructure } from './structures';
export { loadInsectOrders, loadInsectSpecies, type OrdersAnswer, type SpeciesAnswer } from './insects';
