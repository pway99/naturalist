# `src/lib/api/`

The only place the client calls `fetch` (lint rule in `eslint.config.js`). From slice 2 it also
holds the types generated from the API's OpenAPI document; nothing else declares an API type.
