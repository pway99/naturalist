# Stand-ins in test code: review

Read from `main` at `d57ff8487` by a text scan (anonymous classes, named classes in `src/test`, JDK proxies, `@Fake`
fields), then by reading the sites that stand in for a port, repository or core class. Nothing was built or run. A
lambda passed inline as a port would not show up in the scan.

**The rule (Pat, 2026-12-20):** faking an object is an anti-pattern. A test uses the real instance over its mock
repository. If only a fake can produce a scenario, the need for the test is questioned first.

## 1. A stand-in where the real thing could be used: replace

| Stand-in | Used by | Replace with |
|---|---|---|
| `EcologyScriptedIdentificationCommand` | 4 test classes in ecology-core, 2 in ecology-console, through both ecology test contexts | the real `IdentificationCommand` and organism cores over the shared model mock. No Maven cycle: no organism core or test context reaches ecology |
| `EcologyTestCatalog`, and the contributions and relations in `JournalControllerTestConfig` | 8 test classes in ecology-core; the ecology-console tests | the real in-memory catalog over the organism domains' own contributions |
| `Recording` in `PendingIdentificationJobsTest` | management-console | ecology's real command; its "throws when told to" case belongs to group 3 |
| `ReadsAs` in `NaturalistUserDetailsServiceFailClosedTest` | management-console | to be read further: it may belong to group 4 |

`EcologyIdentifiedSightingTest` and `EcologyPendingIdentificationCommandImplTest` use the scripted command only to assert
that it was never called. The model mock's own request list shows the same thing.

`EcologyIdentificationWorkerTest` (22 tests on main) and `EcologyIdentificationWorkerChargedSettleTest` (2): 21 of the 24
can run on the real command. The shared image store's hooks stage a discard, a shutdown, a timeout and a full store while the
request is being worked. Three exist only because of a fake: a correction's refusal reaching the worker, the catalogue failing
during the journal write, and a settle that throws. Test by test:
[the ecology plan](../plans/2026-12-20-ecology-real-domains-plan.md).

## 2. A stand-in forced by the module graph: needs a design decision

| Stand-in | Why it exists |
|---|---|
| `IdentificationReceiverMock` (identification-core) | The real receivers are in the organism cores, whose tests depend on identification-core. Using them here is a Maven cycle |
| `EcologyRecordingSharedPhotoReceivers` (ecology-core) | The three real receivers are in management-console, which ecology-core cannot see |

## 3. A wrapper that makes a real object fail

`ThrowingOnInsert`, `ThrowingOnDelete`, `ThrowingOnRelease`, `FailingVisibility`, `MissesTheNameOnce`,
`ReleaseFailingBudget`, `FailingCatalog`, the failing correction transaction and the failing-lookup stand-ins, in: photos-core
`PhotoCommandImplTest`; zone-core `ZoneCommandImplTest`, `ZonePhotoCommandImplTest`; ecology-core
`EcologyPhotoCommandImplTest`, `EcologySightingCommandImplTest` and the two worker tests; identification-core
`IdentificationCommandImplTest`; insects-core `InsectViewFactoryTest`; clades-core `TreeOfLifeQueryImplTest`; eol-core
`ReleaseWatchTest`; management-console `PasswordResetCommandTest`; and the `*DegradeTest` classes of ecology-console and zone-console.

Many of these prove that a command undoes its earlier steps. A resumable process needs less of that: an interrupted
process is a stored state, so a resume test starts from stored rows and needs nothing to fail. The rest are
candidates for deletion, one by one.

## 4. A wrapper that returns data the mock repository refuses to hold

ecology-core `EcologySightingCommandImplTest`, `EcologyTimelineQueryImplTest`; `PhotoCommandImplTest` (`InvalidRows`);
`ZoneCommandImplTest` (`InvalidGallery`); `ArachnidQueryImplTest`; the three `*EolPageQueryImplTest`;
`InsectCitationQueryImplTest`; `IdentificationCommandImplTest` (`commandPlacing`); `InsectsRankPagePartsTest`,
`InsectsControllerUnknownCladeTest`, `ArachnidsImagesOfTest`, `CladesControllerTest`, `JournalControllerDegradeTest`,
`PhotoReviewControllerDegradeTest`.

They test the guards against an invalid stored record. `TestEntitySource` refuses an invalid entity on insert, update and
save. Deleting such a test does not mean deleting its guard.

## 5. A wrapper that counts or records calls on the real object

`EcologyConditionQueryImplTest`, `EcologyPatternQueryImplTest`, `TreeOfLifeQueryImplTest`, `InsectRankDescriberTest`,
`CladesControllerTest`, and `EcologyRecordingJournalCommand` / `EcologyRecordingJournalQuery` (used by the identify page and
the organism consoles). The N+1 gate already fails a repeated select in a core. What it does not show is that a signed-out page
read nothing. The outcome, not the call, is the better assertion where there is one.

## 6. Not a problem, in my judgment

- Toy domains that test a kernel's own extension points (`EntityReferences`, `EntityRelations`, `CatalogContribution` in
  catalog and catalog-inmem; `TestEntitySource`, `EntityName` and similar in framework).
- The outside world: the clock, mail, the metrics store, the model, the release feed, load and timeouts (`Resilience`).
- Recording MyBatis mappers in the five `*TransactionProxyTest` areas, which test Spring's transaction proxy.

Small leftovers to read when their module is worked on: `ParticipantRefCodec` (2 sites), `EntityRefResolver` (2 sites),
`CurrentNaturalist` (1).

## Proposed order

1. Ecology: delete `EcologyScriptedIdentificationCommand` and `EcologyTestCatalog` (group 1). The R1 end-to-end test needs
   exactly this graph, and R1 then no longer needs a `delegateTo` on the scripted command.
2. The two design decisions in group 2.
3. Groups 3 to 5, one module at a time, deleting a test only on Pat's ruling.
