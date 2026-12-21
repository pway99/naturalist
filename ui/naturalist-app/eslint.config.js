import js from '@eslint/js';
import svelte from 'eslint-plugin-svelte';
import globals from 'globals';
import ts from 'typescript-eslint';

export default ts.config(
	{ ignores: ['build/', '.svelte-kit/', 'node_modules/'] },
	js.configs.recommended,
	...ts.configs.strict,
	...svelte.configs.recommended,
	{
		languageOptions: { globals: { ...globals.browser } }
	},
	{
		files: ['**/*.svelte', '**/*.svelte.ts'],
		languageOptions: { parserOptions: { parser: ts.parser } }
	},
	// The API is reached only through src/lib/api/ (design, "Enforcement", rule 2).
	{
		files: ['src/**'],
		ignores: ['src/lib/api/**'],
		rules: {
			'no-restricted-globals': [
				'error',
				{ name: 'fetch', message: 'Call the API only through src/lib/api/.' }
			]
		}
	},
	{
		files: ['vite.config.ts', 'eslint.config.js'],
		languageOptions: { globals: { ...globals.node } }
	}
);
