import js from '@eslint/js';
import svelte from 'eslint-plugin-svelte';
import globals from 'globals';
import ts from 'typescript-eslint';

export default ts.config(
	{ ignores: ['build/', '.svelte-kit/', 'node_modules/', 'src/lib/api/schema.d.ts'] },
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
			],
			// The generated types are read through #lib/api, never the schema itself (ADR-030 D5).
			'no-restricted-imports': [
				'error',
				{
					patterns: [
						{
							group: ['**/api/schema', '**/api/schema.d.ts', '#lib/api/schema*'],
							message: 'Import API types from #lib/api.'
						}
					]
				}
			]
		}
	},
	{
		files: ['vite.config.ts', 'eslint.config.js'],
		languageOptions: { globals: { ...globals.node } }
	}
);
