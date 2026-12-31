// Written by OpenApiDocumentTest (apps/naturalist-rest-api) from the API's read models. Do not edit.

export type ClueAnswerView = {
	credit: ClueCredit;
	focusable: boolean;
	id: string | null;
	invitation: Description | null;
	label: string;
	records: number;
	says: Description;
	scientificName: string;
	url: string | null;
};

export type ClueCredit = {
	collector: string;
	collectorLink: string | null;
	original: string;
	originalLink: string | null;
	record: string;
};

export type ClueView = {
	answer: ClueAnswerView;
	kind: string;
	prompt: Description;
};

export type CluesView = {
	clues: ClueView[];
	complete: boolean;
	focus: string;
};

export type Description = {
	elementary: string;
	preschool: string;
	secondary: string;
	university: string;
};

export type InsectCardBroods = {
	notes: string | null;
	pattern: string;
};

export type InsectCardDefence = {
	mechanism: string;
	sourceCompounds: string | null;
	warningSignal: string | null;
};

export type InsectCardFieldMarks = {
	label: string;
	marks: string[];
	rank: string;
};

export type InsectCardLink = {
	id: string;
	label: string;
};

export type InsectCardPhoto = {
	added: string;
	observedOn: string | null;
	photo: string;
	yours: boolean;
};

export type InsectCardStage = {
	defence: InsectCardStageDefence | null;
	description: Description;
	kind: string;
	label: string;
};

export type InsectCardStageDefence = {
	compounds: InsectCardLink[];
	note: string | null;
	role: string;
};

export type InsectCardViewer = {
	collected: boolean | null;
	signedIn: boolean;
};

export type InsectCladeStep = {
	betweenRungs: boolean;
	clade: string;
	label: string;
	narrower: InsectTreeStep[];
};

export type InsectOrderCard = {
	commonName: string | null;
	description: Description;
	growth: InsectOrderGrowth | null;
	id: string;
	photo: string | null;
	scientificName: string;
	slug: string;
};

export type InsectOrderGrowth = {
	kind: string;
	label: string;
	stages: string[];
};

export type InsectOrdersView = {
	hasMore: boolean;
	orders: InsectOrderCard[];
	pageNumber: number;
	trees: InsectTrees;
};

export type InsectRankPeer = {
	catalogue: string;
	label: string;
};

export type InsectRankStep = {
	catalogueRoot: boolean;
	clade: string | null;
	genusOrBelow: boolean;
	label: string;
	peers: InsectRankPeer[];
	rank: string;
	slug: string | null;
};

export type InsectSpeciesView = {
	beneficial: boolean;
	broods: InsectCardBroods | null;
	commonName: string;
	defence: InsectCardDefence | null;
	description: Description;
	fieldMarks: InsectCardFieldMarks[];
	guilds: string[];
	id: string;
	kindLabel: string;
	nectarSources: InsectCardLink[];
	photoCount: number;
	photos: InsectCardPhoto[];
	scientificName: string;
	sightingNote: string | null;
	stages: InsectCardStage[];
	trees: InsectTrees;
	viewer: InsectCardViewer;
};

export type InsectTreeStep = {
	clade: string | null;
	eolPage: string | null;
	label: string;
	rank: string | null;
};

export type InsectTrees = {
	clades: InsectCladeStep[];
	gap: string | null;
	lineage: InsectTreeStep[];
	ranks: InsectRankStep[];
};

export type ProblemDetail = {
	detail?: string;
	instance?: string;
	properties?: Record<string, unknown>;
	status?: number;
	title?: string;
	type?: string;
};

export type RelationshipAnswer = {
	id: string;
	inherited: string | null;
	why: Description | null;
};

export type RelationshipLink = {
	from: string;
	inherited: string | null;
	label: string;
	to: string;
	why: Description | null;
};

export type RelationshipNode = {
	description: Description | null;
	focusable: boolean;
	id: string;
	kind: 'insect' | 'arachnid' | 'vertebrate' | 'plant' | 'compound' | 'product' | 'garden-program' | null;
	kindLabel: string;
	known: boolean;
	label: string;
	photo: string | null;
	scientificName: string | null;
	sightingUrl: string | null;
	url: string | null;
};

export type RelationshipQuestion = {
	answers: RelationshipAnswer[];
	key: string;
	why: Description | null;
	words: Description;
};

export type RelationshipView = {
	complete: boolean;
	focus: string;
	links: RelationshipLink[];
	nodes: RelationshipNode[];
	questions: RelationshipQuestion[];
};

/** What each route takes and answers. */
export type Routes = {
	'/api/v1/clues': {
		takes: { query: { focus?: string | null } };
		answer: CluesView;
	};
	'/api/v1/graph': {
		takes: { query: { focus?: string | null } };
		answer: RelationshipView;
	};
	'/api/v1/insects/orders': {
		takes: { query: { page?: number } };
		answer: InsectOrdersView;
	};
	'/api/v1/insects/species/{slug}': {
		takes: { path: { slug: string } };
		answer: InsectSpeciesView;
	};
};
