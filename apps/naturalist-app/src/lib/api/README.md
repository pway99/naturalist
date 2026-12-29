# `src/lib/api/`

The only place the client calls `fetch` (`no-restricted-globals` in `eslint.config.js`), and the only place
that reads the types generated from the API's OpenAPI document (`no-restricted-imports`).

- `schema.ts` is the API's types and routes, written and kept current by a Java test (`OpenApiDocumentTest` in
  `apps/naturalist-rest-api`), like the document `openapi/naturalist-api.json`. Never edit it.
- `index.ts` re-exports the schema's types under the names the screens use, and the calls.
- `client.ts` holds `get`, the one call of the API; `graph.ts` the home page's call.
- `fixtures/` holds answers recorded from the real API, typed with `satisfies` so a schema change breaks them.
