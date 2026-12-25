/** The colour class for a node kind: the console's domain colours. A kind the client has no colour for is grey. */
export function kindClass(kind: string | null | undefined): string {
	switch (kind) {
		case 'insect':
		case 'plant':
		case 'compound':
		case 'product':
		case 'garden-program':
			return `kind-${kind}`;
		default:
			return 'kind-other';
	}
}
