# Language model as an external service

Agreed with Pat, 2026-12-19. First of two changes; the second dissolves the `identification` kernel into the
identification domain.

**Problem.** Vision and text generation were kernels with Anthropic adapters, though both are one outside system. With
no shared mock, each test wrote its own fake of either port.

**Decision.** `external-services/` sits beside `external-authorities/`. An authority is one named source (EOL). A
service is a capability several providers can serve behind one API, so it is named for the capability. Vision and text
generation are one service, `language-model`: they share a provider, a credential, a switch
(`naturalist.vision.provider`) and their value objects.

| Module | From |
|--------|------|
| `language-model-api` | `kernels/vision`, `kernels/text-generation` |
| `language-model-anthropic` | `adapters/anthropic-vision`, `adapters/anthropic-text-generation` |
| `language-model-mock` | new: `VisionServiceMock`, `TextGenerationServiceMock` |
| `language-model-test-context` | new: registers the mocks with the test graph, which then refuses a test's own fake |

**The mocks answer from their input** (Pat, 2026-12-19). Text generation writes every field the request's schema asks
for, naming the prompt's subject. Vision answers from a JSON catalogue through a `TestEntitySource`, keyed by the EOL
page that EOL's mock hierarchy and the organism catalogues share; a test holds the two mocks to agreeing.

**Kept as they were.** Java packages (`com.naturalist.vision`, `com.naturalist.textgeneration`), the provider property,
the resilience strategy names, the models and all runtime behaviour.

**Finished by the second change.** The `identification` kernel moved into the identification domain, and with it the
last hand-written fake went: `RankDescriptionWriterImplTest` in `identification-core` uses the shared mock.
