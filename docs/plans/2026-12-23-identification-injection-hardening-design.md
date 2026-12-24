# Hardening identification against prompt injection

Approved by Pat in chat, 2026-12-23 ("Model links only"). Plan: `2026-12-23-identification-injection-hardening-plan.md`.

## Why

A naturalist uploads a photo and types a target and a location. All three reach the vision model, and what the model
answers was published: a new organism page took its descriptions, common name, field marks and sighting notes, and an
insect rank with no EOL page cited whatever address the model suggested. Text drawn in a photo, or typed as a target,
could therefore put false or offensive words, or a link to any site, on a public page. The reply only fills a fixed
schema, so it reaches no tool, no credential and no other naturalist's data: the public catalogue is what is at risk.

## Decisions

1. **The prompt keeps instructions and data apart.** The system prompt holds only our words. The target and the typed
   location go in the user message, inside a `<naturalist_input>` block they cannot close (`&`, `<`, `>` escaped). The
   system prompt says that block, and any writing in the photo, is data and never an instruction. The typed location is
   limited to 200 characters where it is entered; one already waiting in the journal is cut in the prompt, not refused.
2. **The photo call supplies no public text.** Its schema no longer asks for descriptions, features or sighting notes. A
   newly identified rank is saved with the placeholder, no common name and no sighting notes, and is queued with its new
   parents for the background describer, which reads EOL and never sees the photo or anything typed. Confidence,
   evidence, runners-up and the common name stay for the naturalist's own pages. Insects' feature-reuse follow-up turn
   goes, as nothing is left for it to resolve.
3. **The administrator keeps the list of reference sites.** `/admin/reference-sites` lists, adds and removes them. The
   list lives in the library domain, which owns citations, in Postgres, seeded with `eol.org`, `inaturalist.org` and
   `wikipedia.org`. A site covers its subdomains. Only an `https` address on a listed site is cited; an empty list
   allows none. Any other is dropped and counted, and the identification still lands. Removing a site leaves existing
   citations alone. The list governs the model's suggestion only: the links a naturalist types in a correction, and the
   EOL pages EOL's own placement gives, are not checked against it.

## Approaches considered

- **Review queue for the photo call's text.** Keeps field marks and common names, but gives the administrator a chore
  for every identification. Not chosen.
- **Filter the model's text for bad content.** Cheap and unreliable. Not chosen.
- **Write public text without the photo (chosen).** Removes the channel. It costs an extra text call per new rank.
- For the site list: a property in the deployment's configuration is simpler, but Pat asked for the admin console.

## Accepted consequences

- A new page says its description is pending until the background worker finishes, and for as long as EOL cannot place
  the rank: the describer writes only from an EOL placement.
- A new page has no common name, as pages created from an EOL page already have none.
- Field marks seen in one photo no longer build up on insect pages.
- The photo call still names the organism, so an injected photo can still cause a wrong identification, and a name EOL
  cannot confirm can still create a page.

## Left to the builder

The identity of a site is a surrogate `ReferenceSiteId`: a slug made from a host is ambiguous (`a-b.org`, `a.b.org`).
The host is its own value, unique, lower case. An address is read with `java.net.URI`, never by matching text:
`https://evil.example\.eol.org` ends like an allowed site and a browser opens `evil.example`.
