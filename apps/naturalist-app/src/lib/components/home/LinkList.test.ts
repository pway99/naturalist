import { render, screen } from '@testing-library/svelte';
import { describe, expect, it } from 'vitest';
import { pipevine } from '#lib/api/fixtures/pipevine.ts';
import { pipevineWithUnknown } from '#lib/api/fixtures/variants.ts';
import Legend from './Legend.svelte';
import LinkList from './LinkList.svelte';

function items() {
	return screen.getAllByRole('listitem').map((item) => item.textContent?.replace(/\s+/g, ' ').trim());
}

describe('LinkList', () => {
	it("lists every link once, the focus's first", () => {
		render(LinkList, { view: pipevine });

		expect(items()).toEqual([
			"Pipevine Swallowtail larva eats California Dutchman's pipe",
			"California Dutchman's pipe makes Aristolochic Acid I",
			"California Dutchman's pipe makes Aristolochic Acid II",
			"California Dutchman's pipe protected by Pipevine larval monitoring",
			"California Dutchman's pipe protected by Pipevine pesticide exclusion",
			'Pipevine Swallowtail stores as armour Aristolochic Acid I',
			'Pipevine Swallowtail stores as armour Aristolochic Acid II'
		]);
	});

	it('says when a link is inherited', () => {
		render(LinkList, { view: pipevineWithUnknown });

		expect(items()).toContain(
			"Papilio zelicaon is warned off by California Dutchman's pipe (inherited from Papilionidae)"
		);
	});
});

describe('Legend', () => {
	it("names the payload's kinds, in its words, and the uncatalogued", () => {
		render(Legend, { view: pipevine });

		expect(items()).toEqual(['Plant', 'Insect', 'Compound', 'Garden program', 'Not catalogued yet']);
	});
});
