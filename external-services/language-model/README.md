# language-model

The language model the application asks to identify a photo and to write text. It is an external service: named for
what it does, with one vendor-neutral API and a client module per provider behind it. (An external *authority*, such
as [`eol`](../../external-authorities/eol/), is named for its one source.)

| Module | What it holds |
|--------|---------------|
| `language-model-api` | The two ports, `VisionService` and `TextGenerationService`, and the value objects that cross them |
| `language-model-anthropic` | The Anthropic client for both ports, the only module that uses the vendor SDK (ADR-028) |
| `language-model-mock` | `VisionServiceMock` and `TextGenerationServiceMock`, the one stand-in every test shares |
| `language-model-test-context` | Registers the mocks with the test graph |

A second provider is a second client module beside `language-model-anthropic`, under the same API.

## The ports

**`VisionService`**: `identify(image, tool, systemPrompt)` runs one turn and returns a `VisionExchange`. Its
`result()` is the tool call of the latest turn, and `respond(toolResultJson, nextTool)` sends a tool result back and
returns the next turn, so a caller can hand the model similar existing features and ask which to reuse.

**`TextGenerationService`**: `generate(tool, systemPrompt, userPrompt)` returns a `ToolResult`. It writes structured
content, such as the four-level Durrell descriptions, from source text.

Both describe their work as tool use (`ToolSchema` in, `ToolResult` out) and hold no domain vocabulary. The API also
ships a `NoOp` of each for a deployment with `naturalist.vision.provider=none`; a call to one is refused.

## Testing

No test writes its own fake of either port. A module whose tests reach the model through the test graph depends on
`language-model-test-context` in test scope; the graph hands every class the one shared mock and refuses a `fake(...)`
of either port. A test outside the graph builds `new VisionServiceMock(database)` or `new TextGenerationServiceMock()`.

The mocks answer from what they are asked, so an ordinary test sets nothing up:

- **`TextGenerationServiceMock`** writes every field the request's tool schema asks for: the first allowed value where
  there is a list of them, null where it may be null, otherwise text naming the prompt's subject, which `written("Araneae", "descriptionPreschool")`
  spells for an assertion.
- **`VisionServiceMock`** identifies the organism the prompt's target words ask for, from
  `vision/catalogued-sightings.json` through `CataloguedSightingTestEntitySource`. `TestVisionIdentifiers` names each
  one. The file holds names alone; the rest of the reply is generated from the tool's schema. A sighting's key is its EOL page, the identifier EOL's mock hierarchy and the organism catalogues use, and
  `CataloguedSightingPlacementTest` holds EOL to placing every reply on that page. Words that match nothing are refused.

For a special case, `fill` and `leaveOut` set one field of the text, `answer` and `answerWhen` set a whole reply, and
`unavailable()` plays an outage. `receivedCalls()` says what the model was asked: text generation always has an answer, so a
test that expects no call must assert that `receivedCalls()` is empty.

## Learn more

- [`docs/briefings/vision-identification.md`](../../docs/briefings/vision-identification.md): the identification
  pipeline, from photo to catalog entry.
- [ADR-028](../../docs/adr/ADR-028-secrets-and-model-spend-protection.md): the model credential and model spend.
