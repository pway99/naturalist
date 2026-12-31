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
	// `npm run dev` beside the Spring app on 8080 (start it first): the API, photos, molecules, the login pages and the
	// console pages the client links to are its, on one origin, so the session cookie and the CSRF check see the page's own (ADR-030 D8). No changeOrigin.
	server: {
		proxy: Object.fromEntries(
			[
				...['/api', '/photos', '/js', '/css', '/images', '/login', '/logout', '/sign-in'],
				...['/identify', '/garden', '/soil', '/plants', '/arachnids', '/chemistry', '/zones', '/journal', '/clades'],
				...['/insects', '/vertebrates']
			].map((path) => [path, 'http://localhost:8080'])
		)
	},
	test: {
		environment: 'jsdom',
		include: ['src/**/*.test.ts'],
		// Vitest empties stylesheets unless told not to; palette.test.ts reads this one
		css: { include: /app\.css/ }
	}
});
