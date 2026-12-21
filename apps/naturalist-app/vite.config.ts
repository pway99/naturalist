import adapter from '@sveltejs/adapter-static';
import { sveltekit } from '@sveltejs/kit/vite';
import { svelteTesting } from '@testing-library/svelte/vite';
import { defineConfig } from 'vitest/config';

// The client is static files served by the Spring app under /app (ADR-030 D2, D6). No page is
// prerendered: every path under /app answers index.html, and the router takes it from there.
export default defineConfig({
	plugins: [
		sveltekit({
			adapter: adapter({ fallback: 'index.html' }),
			paths: { base: '/app' },
			// Runes only (ADR-030 D2): a component written in the legacy syntax fails to compile.
			compilerOptions: { runes: true }
		}),
		svelteTesting()
	],
	test: {
		environment: 'jsdom',
		include: ['src/**/*.test.ts']
	}
});
