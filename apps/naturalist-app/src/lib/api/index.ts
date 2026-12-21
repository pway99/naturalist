import type { components } from './schema';

// The API's types under the names the screens use. They come only from the generated schema (ADR-030 D5); nothing
// outside src/lib/api/ imports the schema itself.
export type RelationshipView = components['schemas']['RelationshipView'];
export type GraphNode = components['schemas']['RelationshipNode'];
export type GraphLink = components['schemas']['RelationshipLink'];
export type Description = components['schemas']['Description'];
export type Problem = components['schemas']['ProblemDetail'];

export { loadGraph, type GraphAnswer } from './graph';
