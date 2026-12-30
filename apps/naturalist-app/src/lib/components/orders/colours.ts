/** A card's colour, and the deeper tint of it that fills the wings drawn on the card. */
export interface CardColour {
	card: string;
	wing: string;
}

/** The card colours, in turn down the list: a look, not a meaning. */
const COLOURS: CardColour[] = ['apricot', 'green', 'lilac', 'sky', 'rose'].map((name) => ({
	card: `var(--${name})`,
	wing: `var(--wing-${name})`
}));

export function colourAt(index: number): CardColour {
	return COLOURS[index % COLOURS.length] ?? { card: 'var(--apricot)', wing: 'var(--wing-apricot)' };
}
