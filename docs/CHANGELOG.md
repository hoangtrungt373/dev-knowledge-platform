# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/).

`0.0.1` is the original monolith; `0.0.2` is when the break-up into standalone microservices
began (the full six-service extraction — `ecommerce-service`, `identity-service`, `task-service`,
`social-service`, `content-service`, `ai-service` — plus `gateway`'s routing/CORS consolidation and
the reactor-wide `@ComponentScan` fix); `0.0.3` is `ecommerce-service`'s feature build-out (checkout
shipping/coupon pricing strategies, payment countdown + reconciliation) and its `gui` counterpart
work; `0.0.4` is `dev-utils-service`'s full build-out (the new module itself, its Lorem Generator/QR
Code Generator/Favorites features, its `gui` counterpart, and the code-quality/bug-fix follow-up
passes on top) that accumulated under `[Unreleased]` afterward — each cut into a real release for
the same reason: this file had grown past ~3700 lines under a single ever-growing `[Unreleased]`
section again. Full unabridged entry-by-entry history for all four lives in
[`CHANGELOG-ARCHIVE.md`](CHANGELOG-ARCHIVE.md). New entries start fresh below `[Unreleased]`.

---

## [Unreleased]

### Added

- **`ai-service` test: `InjectionPatternMatcherTest` (3)** — 26 unit tests in total now.

- **`ai-service` tests: `RagPipelineContextTest` (3) and `ChatHistoryMapperTest` (1)** — 23 unit tests in total now.

- **`ai-service`: first unit tests (19)** — `ScoringStageTest`, `EvidenceQualityStageTest`, `QueryAnomalyStageTest` (pin the calibrated thresholds and band behaviour), `RagPipelineRunnerTest` (stage order, stop-on-first-abort) and `ChatModelResolverImplTest` (default fallback, `AI_MODEL_UNSUPPORTED`). Plain JUnit 5/Mockito, no Spring context, DB, Redis or LLM. `ChatRateLimiter` is not covered: it needs a real Redis (Testcontainers) and was left for a later pass.

- **Seed problem: Top K Frequent Elements** (`data/problems/top-k-frequent-elements.md`), MEDIUM,
  fifth in NeetCode 150's "Arrays & Hashing" — `int[] topKFrequent(int[] nums, int k)` with
  `outputOrder: ANY_ORDER`, no judge change needed. Approaches Sorting, Min-Heap of Size k and Bucket
  Sort, each in Java, Python and JavaScript (the JS heap is a small hand-written binary heap; Python
  imports `heapq`). Every case has a unique answer, as the problem promises. Four new starter topics in
  `data/csv/problem_tags.csv` — Divide and Conquer, Bucket Sort, Counting, Quickselect (23 total;
  `ProblemTagSeeder` adds missing names, so existing databases gain them on the next seeded
  startup). Mutation check: a max-heap in place of the min-heap fails 10 of 13 cases.
- **Seed problem: Group Anagrams** (`data/problems/group-anagrams.md`), MEDIUM, tags Array/Hash
  Table/String/Sorting, fourth in NeetCode 150's "Arrays & Hashing" — the first problem using both
  earlier steps: `outputOrder: ANY_ORDER` and the `STRING_LIST_LIST` return type
  (`List<List<String>> groupAnagrams(String[] strs)`). Approaches Sorted Key and Character Count Key
  (counts joined with a separator), each in Java, Python and JavaScript. Hidden cases include traps for
  a set-of-letters key, a sum-of-codes key and a count key without separators
  (`["bdddddddddd","bbbbbbbbbbc"]`). New `ProblemSeederTest#seedsGroupAnagramsAsAnyOrderReturningStringLists`
  pins the seed key (every other file stays `ORDERED`). Mutation checks: an unseparated JS count key
  fails exactly the trap case; removing `outputOrder` makes correct solutions fail.
- **New `ParamType.STRING_LIST_LIST`** (`dev-practice-service` + `gui`), the second step towards
  Group Anagrams: Java `List<List<String>>` (LeetCode's signature), Python `List[List[str]]`,
  JavaScript `string[][]`, usable as parameter and return type. `JsonMini` gained
  `toStringListList` (mutable `ArrayList`s) and a `write` overload; the three `TypeRenderer`s one
  line each, so the template parsers pick it up automatically (`List< List<String> >`,
  `list[list[str]]`, `Array<Array<string>>` all resolve — new `SignatureTemplateParserTest` case).
  `every-param-type` fixtures gained a `k` parameter; goldens regenerated (`every-param-type` ×3
  languages, `two-sum`'s Java program for the embedded `JsonMini`) and reviewed. `LanguageHarnessExecutionIT`
  got a sample value but still can't run without Docker; the generated programs were run under local
  Java/Python/Node instead, plus a `JsonMini` round trip. GUI: the type is in the signature editor's
  type list (`List<List<String>>`).
- **Per-problem output order** (`dev-practice-service` + `gui`), the first step towards "return in
  any order" problems such as Group Anagrams. New `enums.OutputOrder` (`ORDERED`/`ANY_ORDER`) on
  `Problem` (`DKP-0062`: `PROBLEM.OUTPUT_ORDER`, default `ORDERED`, so existing verdicts don't
  change), on create/update requests (update: `null` = unchanged) and `ProblemResponse`.
  `OutputMatcher` canonicalizes both outputs for `ANY_ORDER` (every array level sorted; duplicates
  and regroupings still differ). New `judge.AnswerSpec` (return type + order) replaces the bare
  `ParamType` in `CaseJudge`/`OutputMatcher` and their callers. Changing it bumps
  `contractVersion`; not covered by the signature lock. Seed key `outputOrder`; `ProblemSeederTest`'s
  in-process Java check now compares through `OutputMatcher` too. GUI: an "Accept the answer in any
  order" switch on the admin form's Test cases tab (part of the contract fingerprint and the
  unsaved-changes snapshot), and the learner's sample cases note "Any order is accepted" for such
  problems.
- **Seed problem: Valid Anagram** (`dev-practice-service`, `data/problems/valid-anagram.md`), EASY,
  tags Hash Table/String/Sorting, added to NeetCode 150's "Arrays & Hashing" section after Contains
  Duplicate. The first two-parameter seed problem (`isAnagram(String s, String t)`, pinned by
  `ProblemSeederTest#seedsValidAnagramWithBothParametersInOrder`). Two editorial approaches —
  Sorting and Character Count (a 26-slot counter array) — each in Java, Python and JavaScript, all
  verified by `ProblemSeederTest`'s runners. Hidden cases include traps for common wrong shortcuts
  (comparing letter sets, summing or XOR-ing character codes); a mutation check confirmed each trap
  catches its shortcut.
- **Seed problem: Two Sum** (`data/problems/two-sum.md`), EASY, tags Array/Hash Table, third in
  NeetCode 150's "Arrays & Hashing". `int[] twoSum(int[] nums, int target)`; the description fixes the
  output order (smaller index first), so the judge's ordered comparison applies. Approaches Brute Force
  and Hash Map (One Pass — complement looked up before inserting, so an element never pairs with
  itself), each in Java, Python and JavaScript. Every case has exactly one valid pair: the two
  approaches find pairs in different orders, so they'd disagree — and the seeder test fail — if one
  didn't.

- **Editorial solutions, Phase 1 (backend).** `dev-practice-service`: new `ProblemSolution` (one
  approach — title, Markdown explanation, position) and `ProblemSolutionCode` (links an approach to a
  judge-verified `REFERENCE` submission, one per language), migration `DKP-0061`. Learners only ever
  see code the judge `ACCEPTED` at the problem's current contract version
  (`ProblemSolution#verifiedCode()`). Public `GET /api/v1/public/problems/{slug}/solutions` (published
  problems only; no gateway change). New `ProblemSolutionService` (validated create — this problem's
  reference runs only, one per language — `PROBLEM_SOLUTION_001`/`002`). Problem seed files gained a
  `solutions:` list, now the only place their code lives — the top-level `referenceSolution` was
  retired (a file still using it, or `useReferenceSolution`, fails startup): every implementation is
  submitted as its own REFERENCE run linked to its approach, and for a `PUBLISHED` file the first one
  listed is the single publish-on-accept run (only one, since publishing shares the verdict's
  transaction and two concurrent publishes would roll a verdict back). Contains Duplicate ships
  "Sorting" + "Hash Set", Evaluate Reverse Polish Notation ships "Stack".
  `scripts/purge-seed-data.sql` now truncates all 11 `dev_practice` tables (it had missed the study
  plan and solution tables). `ProblemSeederTest` now compiles and runs every implementation against
  every test case. Explanations can't contain hand-written code: `{{code:LANGUAGE}}` placeholders
  (new `editorial.CodePlaceholders`) are validated on write — commonmark-java (new dependency) rejects
  fenced/indented code blocks (`PROBLEM_SOLUTION_003`), misplaced placeholders (`005`) and
  placeholders for languages the approach has no implementation in (`004`) — and expanded on read
  from the same verified runs the code panel shows (a "being re-verified" note when none). Phase 2
  (`gui`): a **Solution** tab in the problem workspace (Description | Solution | Submissions) —
  `hooks/useProblemSolutions` (loaded on first open, kept across tab switches) +
  `components/SolutionPanel` (soft "Try it yourself first / Show solution" gate unless solved,
  "Approach N" headings, per-language runtime/memory chips, explanation via `MarkdownView` with the
  verified code embedded). Phase 3: admin management — `ProblemSolutionApi`
  (`/api/v1/admin/problems/{problemId}/solutions`: list/create/update/delete/reorder, all through
  `ProblemSolutionService`; link replacement diffs instead of clearing, `PROBLEM_SOLUTION_006` not
  found, `007` order mismatch) and an **Editorial** tab in the admin problem form
  (`components/EditorialManager` + `ApproachFormDialog`: approaches with per-run verified/stale chips,
  learner-view preview, reorder, delete; the dialog picks one ACCEPTED current-contract reference run
  per language and can insert its `{{code:LANGUAGE}}` placeholder). The Solution tab gained a language
  toggle: `GET .../solutions?language=` renders each explanation's code in that language where the
  approach has verified code (the author's language otherwise; an explanation that already names the
  language explicitly renders as written), starting from the learner's editor language. Evaluate
  Reverse Polish Notation's "Stack" approach gained a Python implementation (truncating division done
  on magnitudes, since Python's `//` floors), so the toggle shows for it; `ProblemSeederTest` now runs
  Python implementations as the real `PythonLanguageHarness` program under a local interpreter
  (skipped when none is installed). A JavaScript implementation followed (`Math.trunc(a / b)`), with
  the runner generalised: one `LocalRuntime` record per interpreted language (harness, extension,
  launch commands, version prefix) drives a shared runner, `everyJavaScriptImplementationPassesEveryTestCase`
  runs the real `JavaScriptLanguageHarness` program under local `node`, and
  `everyLanguageHasALocalRunner` replaces the old language allow-list — it fails when a
  `ProgrammingLanguage` is added without a runner. The Stack approach's toggle now offers all three
  languages. The interpreted-language checks then moved onto virtual threads
  (`Executors.newVirtualThreadPerTaskExecutor()`, a `Semaphore` capping live processes at the core
  count; Python 8.8 s → 1.9 s, JavaScript 4.7 s → 1.5 s locally) and report every failing case at once.
  Fixed on the way: the per-process timeout never fired — stdout was read from a pipe first, which
  blocks until the process exits — so output now goes to per-case files and a hung program is killed
  after 10 s. The executor was then replaced by a `StructuredTaskScope.ShutdownOnFailure` (JDK 21
  preview, JEP 453): the first failing case fails the test and interrupts its siblings, whose
  processes are killed (a hanging implementation now costs ~10 s instead of one timeout per wave of
  cases); in exchange only the first failure is reported. `dev-practice-service/pom.xml` enables
  `--enable-preview` for the `default-testCompile` execution and surefire only. `ShutdownOnFailure`
  was then replaced by a custom policy, `CollectFailuresScope` (`handleComplete` over a sealed
  `CaseOutcome`): wrong answers and runtime errors are all collected and reported in case order, while
  a timeout or a crashed subtask still shuts the scope down and the report counts the cancelled cases.
- **Study plans.** `dev-practice-service`: curated, ordered problem lists such as
  "NeetCode 150". New `StudyPlan` → ordered `StudyPlanSection` (free-text chapter) → ordered
  `StudyPlanProblem` (explicit join to `Problem`), migration `DKP-0060`. Read-only public API
  `GET /api/v1/public/study-plans` (summaries with each plan's published problem ids, for
  client-side progress) and `GET /api/v1/public/study-plans/{slug}` (sections with catalog-style
  problem rows; `STUDY_PLAN_001` 404); draft problems are never listed. New
  `service.seed.StudyPlanSeeder` loads `data/study-plans/*.yml` after `ProblemSeeder`; first plan
  `neetcode-150.yml` — "Arrays & Hashing" (Contains Duplicate) and "Stack" (Evaluate Reverse
  Polish Notation). `gateway` routes `/api/v1/public/study-plans/**`. No admin management yet. `gui`: new
  `/practice/plans` (plan cards with "x / y solved") and `/practice/plans/:slug` (sections with
  per-section progress; a one-section plan hides its header), both public; progress comes from the
  existing `useProblemProgress` checked against each plan's problem ids (`utils/planProgress.ts`,
  `components/PlanProgress`). The catalog row was extracted into `components/ProblemTableRow`,
  shared by the catalog and plan pages; the Practice page gained a "Study plans" button; opening a
  problem from a plan passes router state so the workspace's back button returns to the plan. Each
  plan card and the plan page's header have a Start/Continue button (`components/PlanContinueButton`)
  that opens the first unsolved problem in plan order (the
  summary's `problemIds` became `problems: [{id, slug}]` — new `StudyPlanProblemRefResponse` — so the
  card can open it directly); `useProblemProgress` gained a `loaded` flag. Each section header on the
  plan page links to that section's first unsolved problem ("Next: …"), and a remembered "Hide
  solved" switch filters solved rows out of every section (`hooks/useHideSolved`). A finished plan
  shows a "Plan complete" banner on its page, and a "Recently solved" strip lists the plan's last
  three solved problems with relative times — backed by a new `solvedAt` field on
  `GET /api/v1/submissions/progress` (first accepted submission's time; `summarizeByProblem`'s
  `acceptedCount` aggregate became `firstSolvedAt`).
- **Stale-submission sweeper.** `dev-practice-service`: new `sweeper.StaleSubmissionSweepJob`
  (`@Scheduled`, every minute) + `sweeper.StaleSubmissionProcessor` (per-row `@Transactional`) mark
  `PENDING`/`RUNNING` submissions not updated for `app.submissions.sweeper.stale-after` (default
  `PT10M`, new `config.SubmissionSweeperProperties`) as `JUDGE_ERROR` with a "please resubmit" message —
  closing the gap where a crash mid-judging left a row in progress forever. Re-checks each row and
  relies on `@Version` so a concurrently saved verdict wins. `@EnableScheduling` on
  `DevPracticeServiceApplication`; new `SubmissionRepository#findStaleInProgressIds`; migration
  `DKP-0059` adds the partial index `IDX_SUBMISSION_IN_PROGRESS` (`DTE_LAST_MODIFICATION` where status is
  PENDING/RUNNING). New env vars `SUBMISSION_SWEEPER_STALE_AFTER`/`_POLL_INTERVAL`/`_INITIAL_DELAY`.
  `StaleSubmissionProcessorTest` + `StaleSubmissionSweepJobTest` (146 tests).
- **"Beats X%" for accepted submissions.** `dev-practice-service`: new native query
  `SubmissionRepository#rankAgainstOtherUsers` — other users' best accepted run (one per user, same
  problem, language and `contractVersion`) plus the caller's, ranked with `PERCENT_RANK()` slowest-first
  (runtime and memory); new `SubmissionService#rankingOf` + record `SubmissionRanking`;
  `SubmissionResponse` gained `runtimeBeatsPercent`/`memoryBeatsPercent`/`rankedAgainst`, filled only by
  `GET /api/v1/submissions/{id}` (computed on read, null in lists). No migration. SQL verified with an
  H2 (PostgreSQL mode) harness; 3 new `SubmissionServiceImplTest` cases (139 tests). `gui`: new
  `components/PerformanceStats` in the learner's verdict ("Runtime 42 ms · Beats 87.3%", a "first
  accepted solution" note when there's nobody to compare with).
- **Runtime and memory per accepted submission.** `dev-practice-service`: Judge0's `time`/`memory`
  are now requested and read (`Judge0SubmissionResult`/`CaseJudge.CaseResult` gained
  `runtimeMs`/`memoryKb`; CPU seconds parsed as `BigDecimal` to whole ms). An ACCEPTED submission stores
  the slowest test case's runtime and the highest peak memory — new nullable `SUBMISSION.RUNTIME_MS`/
  `MEMORY_KB` columns (`DKP-0058`), exposed on `SubmissionResponse`; any other status leaves them null.
  Tests: `Judge0ClientTest` checks the parsing, two new `SubmissionJudgeEventListenerTest` cases (136
  tests). `gui`: `Submission.runtimeMs`/`memoryKb`, `utils/format.ts` gained `formatRuntime`/
  `formatMemory`/`submissionStats`, shown as "Runtime 12 ms · Memory 40.2 MB" in `SubmissionVerdict`,
  `SubmissionHistory` and the reference panel's result.
- **Judge0 batch submissions (Phase 2 of the Run console work).** `dev-practice-service`:
  `JudgeClient` is now batch-only — `runAll(List<JudgeRequest>)` replaces `run(program, language,
  stdin)`. `Judge0Client` sends chunks of the new `app.judge0.max-batch-size` (default 20, Judge0's own
  limit; `JUDGE0_MAX_BATCH_SIZE`) to `POST /submissions/batch` and polls `GET /submissions/batch` until
  every item is final, matching results by token; a still-unfinished item at the poll ceiling becomes
  `INTERNAL_ERROR` while finished ones keep their result, and an item Judge0 refuses fails the call as
  `JudgeUnavailableException` (with Judge0's field errors in the message). `CaseJudge.runAll` replaces
  `CaseJudge.run`. Graded submissions now send all test cases in one batch (verdict and
  `passedTestCases` unchanged: the first failure in order). Run is at most two batches — the learner's
  code on every case, then the reference on the custom inputs that need an answer (skipped after a
  compile error) — where Phase 1 made up to ten one-by-one round trips. No API, schema or GUI change.
  `Judge0ClientTest` rewritten for the batch protocol (+4 cases), `CodeRunServiceImplTest` rewritten
  around a real `CaseJudge` over a fake lambda `JudgeClient` (+1), `SubmissionJudgeEventListenerTest`
  (+1); 134 tests.
- **Run: expected answers for custom inputs, from the reference solution (Phase 1 of the Run
  console work).** `dev-practice-service`: `CodeRunServiceImpl` now runs the problem's accepted
  reference solution (newest ACCEPTED `REFERENCE` submission at the current contract version, via the
  new `SubmissionRepository#findFirstByProblem_IdAndKindAndStatusAndContractVersionOrderByIdDesc`) on
  every custom input that isn't a sample, and judges the learner's output against it with the new
  `CaseJudge#compare`. New enum `ExpectedSource` (`SAMPLE`/`REFERENCE`/`REFERENCE_FAILED`/`UNAVAILABLE`),
  added to `RunResult.Case` and `RunResponse.CaseResponse` as `expectedSource`. The reference is skipped
  when the learner's code doesn't compile; its source and its own error output are never returned. No
  migration (the lookup uses the existing `IDX_SUBMISSION_ACCEPTED_REFERENCE` partial index). Five new
  `CodeRunServiceImplTest` cases (129 tests total). `gui`: `RunCaseResult.expectedSource`; `RunResultView`
  labels a reference answer and explains a missing one.
- **Run code without submitting (learner Phase 3).** `dev-practice-service`: new
  `POST /api/v1/submissions/run` (`SubmissionApi#run`, `service.CodeRunService` + impl) — runs a
  learner's code synchronously against the published problem's sample cases, or up to 5 custom JSON
  inputs (an input equal to a sample keeps that sample's answer), and saves nothing; new DTOs
  `RunRequest`/`RunResponse`, `service.RunResult`, `SubmissionCommands.Run`, error codes
  `SUBMISSION_RUN_INPUT_INVALID`, `SUBMISSION_RUN_TOO_MANY_INPUTS`, `JUDGE_UNAVAILABLE` (503). The
  per-case judging (Judge0 status mapping + output comparison) moved out of
  `SubmissionJudgeEventListener` into a new `judge.CaseJudge` component both now use. New
  `CodeRunServiceImplTest` (8 tests; 123 total). Covered by the existing gateway route; no migration.
  `gui`: the workspace gets a Testcase/Result console under the editor and a **Run** button next to
  Submit — new `components/RunCaseEditor.tsx`, `components/RunResultView.tsx`, `utils/runCases.ts`
  (`argumentLines` moved there from `SampleTestCases`), types `RunResult`/`RunCaseResult`,
  `practiceApi.run`.
- **Learner progress markers (Phase 2).** `dev-practice-service`: new `GET /api/v1/submissions/progress`
  (`SubmissionApi#progress`) — the caller's `SOLVED`/`ATTEMPTED` status per problem they've submitted
  to, derived by one `GROUP BY` (`SubmissionRepository#summarizeByProblem` with an interface
  projection; existing `IDX_SUBMISSION_USER`, no migration); new `ProblemProgressStatus` enum,
  `service.ProblemProgress` record, `ProblemProgressResponse` DTO, `SubmissionService#listProgress`
  (+1 test, 115 total). Already covered by the gateway's `/api/v1/submissions/**` route. `gui`: new
  `hooks/useProblemProgress` and `components/ProgressMarker`; the practice list gets a status column
  and a solved count, the workspace header a marker that updates when a verdict lands. Also fixed
  `SubmissionApi`'s stale "no judging pipeline yet" Javadoc.
- **`gui`: learner practice pages (Phase 1).** `/practice` — the published-problem catalog, filters
  (search, difficulty, topics) kept in the URL; `/practice/:slug` — a resizable workspace with the
  description, sample cases (`nums = [1,2,3,3]` style) and the learner's own submissions on the
  left, and a Java/Python/JavaScript editor pre-filled with starter code, Submit and a live verdict on
  the right. Public to browse; submitting needs a login. Drafts persist per problem in
  `localStorage`; a "Reset" restores the starter code. New NavBar "Practice" button. New files:
  `api/practiceApi.ts`, `pages/PracticeListPage.tsx`, `pages/ProblemWorkspacePage.tsx`,
  `components/SolutionEditor.tsx`, `SampleTestCases.tsx`, `SubmissionVerdict.tsx`,
  `SubmissionHistory.tsx`, `hooks/useSubmissionPolling.ts`, `hooks/useSolutionDrafts.ts`, type
  `ProblemSummary`. The admin `ReferenceSolutionPanel` now uses the same two hooks and editor instead
  of its own copies. Promoted to `@shared`: `components/MarkdownView.tsx` (extracted from
  `MarkdownField`'s preview, which now uses it) and `components/ResizeHandle.tsx` (moved from `@tasks`).
  No backend change — every endpoint already existed.
- **`dev-practice-service`: second seed problem, Contains Duplicate** (`data/problems/contains-duplicate.md`,
  EASY, `boolean containsDuplicate(int[] nums)`, 16 test cases incl. the empty array and ±10^9, Java
  HashSet `referenceSolution`, `status: PUBLISHED` via publish-on-accept). New `Sorting` topic in
  `problem_tags.csv` (19 now; `ProblemTagSeeder` adds it to an existing database on the next seeded
  startup). `ProblemSeederTest` rewritten to be generic: every seed file's reference is compiled and
  run against its own test cases (arguments converted by `ParamType`, results compared as JSON), so
  later seed files need no test changes (114 tests).
- **`dev-practice-service`: publishing a problem now requires an accepted reference submission
  (backend, Phase 1 of 3).** A problem can only reach `PUBLISHED` once an admin's `REFERENCE`
  submission has been judged `ACCEPTED` against its *current* grading contract. New
  `enums.SubmissionKind` (`USER`/`REFERENCE`); new `Problem.contractVersion` (bumped by
  `ProblemServiceImpl#update` on any signature or test-data change — the sample flag alone
  doesn't count) and `Submission.kind`/`contractVersion` (stamped by
  `SubmissionJudgeEventListener` when judging starts, so a bump makes older references stale with
  no flag to clear). New `ProblemService#isVerified`, new error code `PROBLEM_NOT_VERIFIED` (409),
  new `ProblemResponse.contractVersion`/`verified` (the latter on admin responses only). New admin
  endpoints `ProblemReferenceSubmissionApi` —
  `POST/GET /api/v1/admin/problems/{problemId}/reference-submissions[/{submissionId}]` (allowed on
  `DRAFT` problems; reference submissions never appear through `/api/v1/submissions/**`). New
  migration `DKP-0056` (`PROBLEM.CONTRACT_VERSION`, `SUBMISSION.KIND` + `CKC_SUBMISSION_KIND`,
  `SUBMISSION.CONTRACT_VERSION`, partial index `IDX_SUBMISSION_ACCEPTED_REFERENCE`). New
  `SubmissionServiceImplTest` plus six publish-verification cases in `ProblemServiceImplTest`.
  Seed-file `referenceSolution` + publish-on-accept landed in Phase 3 (below).
- **`dev-practice-service` + `gui`: reference-solution panel on the admin problem form (Phase 2 of
  3).** New `components/ReferenceSolutionPanel.tsx` (edit mode): language toggle + CodeMirror editor
  pre-filled with starter code, "Run reference" submits a REFERENCE submission and polls it until
  judged, then shows the verdict (passed/total, error output), a Verified chip, and the last 5 runs
  (marked current/outdated by `contractVersion`, with "Load code"). New backend endpoint
  `GET /api/v1/admin/problems/{id}/starter-code?language=` (any status — the public one only serves
  published problems). GUI types/API/constants for submissions (`Submission`, `SubmissionStatus`,
  `SubmissionKind`, `StarterCode`, `Problem.contractVersion`/`verified`), new
  `utils/problemForm.ts#contractFingerprint` and `utils/codeLanguages.ts`.
- **`dev-practice-service`: publish-on-accept + seed reference solutions (Phase 3 of 3).** New
  migration `DKP-0057` (`SUBMISSION.PUBLISH_ON_ACCEPT`), `Submission.publishOnAccept`, new
  `ProblemService#publishIfVerified(problemId, judgedContractVersion)`, called by
  `SubmissionJudgeEventListener` for an ACCEPTED publish-on-accept run (no-op unless the problem is
  still `DRAFT` at the judged contract version). `SubmissionService#createReference` gained a
  `publishOnAccept` parameter; `ReferenceSubmissionRequest` gained an optional `publishOnAccept`
  field. Seed files gained `referenceSolution: {language, code}` — required for `status: PUBLISHED`,
  which `ProblemSeeder` now reaches by creating a `DRAFT` and submitting the solution as a
  publish-on-accept reference. Evaluate Reverse Polish Notation carries a Java reference and is
  `status: PUBLISHED` again. `ProblemSeederTest` now compiles that reference with `javax.tools` and
  runs it against every test case (replacing its own copy of the solution); new tests for
  `publishIfVerified` and the listener's publish hook (113 tests total).
- **`gui` reference-solution panel: "Publish if accepted" checkbox.** Shown for draft problems;
  sends the reference request's `publishOnAccept` flag, so verifying and publishing is one step. The
  page refetches the problem afterwards and updates only its saved state and status field, then
  shows whether it was actually published. `SubmissionResponse` gained `publishOnAccept` so the
  panel learns it from the polled submission.

- **New module `dev-practice-service` — a LeetCode/NeetCode-style coding practice platform, Phase 1
  (problem catalog + submission persistence, no judging yet), own port `8088`.** Built directly
  standalone from day one, like `dev-utils-service` — never embedded in `gateway` at all, not part
  of the (closed) microservices-extraction-plan project. Unlike `dev-utils-service`, it persists its
  own schema (`dev_practice`) and verifies JWTs, since a problem catalog and per-user submission
  history are genuine stateful, ownership-scoped data.
  - `entity.Problem` — title, slug (unique, via `infra`'s `SlugService`), description, `difficulty`
    (new local `enums.Difficulty`: EASY/MEDIUM/HARD — deliberately not
    `common.enums.QuestionDifficulty`, a different domain's coincidentally-three-valued enum),
    `status` (reuses `common.enums.ContentStatus` as-is — the same DRAFT/PUBLISHED/ARCHIVED shape
    `content-service`'s `Article`/`QuestionAnswer` already use), `authorUuid` (plain column, no
    `User` FK), `publishedAt`, and a cascaded `testCases` list.
  - `entity.TestCase` — input/expectedOutput pair + `sample` flag (shown as a worked example vs.
    hidden, judge-only).
  - `entity.Submission` — `problem` FK, `userUuid` (plain column), `language`
    (`enums.ProgrammingLanguage`: JAVA/PYTHON/JAVASCRIPT), `sourceCode`, `status`
    (`enums.SubmissionStatus` — the full eventual judging vocabulary defined now; Phase 1 only ever
    produces `PENDING`).
  - `service.ProblemService`/`SubmissionService` (+ `impl/`) — `ProblemService#getPublishedBySlug`
    and `SubmissionService#create` both treat a draft/archived problem as not found, so a caller can
    never confirm the existence of unpublished content; `ProblemMapper#toPublicResponse` strips
    every hidden (`sample = false`) test case before a response ever reaches a public endpoint.
  - `api`/`api.impl` — `ProblemApi` (`/api/v1/admin/problems/**`, `ROLE_ADMIN`), `PublicProblemApi`
    (`/api/v1/public/problems/**`, unauthenticated), `SubmissionApi` (`/api/v1/submissions/**`,
    authenticated, owner-scoped).
  - `exception.DevPracticeErrorCode` — `PROBLEM_*`/`SUBMISSION_*`, implements `common`'s `ErrorCode`.
  - `config.web.WebMvcConfig` — registers `infra`'s shared `CurrentUserIdArgumentResolver` as a
    `HandlerMethodArgumentResolver` (same pattern every other standalone service's own
    `config/web/WebMvcConfig` already follows — `@Import`ing the bean alone isn't sufficient for
    Spring MVC to pick it up).
  - Own Liquibase changelog (`DKP-0052`, a fresh snapshot into the new `dev_practice` schema),
    added to the consolidated `services-liquibase` job (no standalone `*-liquibase.yml` of its own,
    same as `ecommerce-service`/`identity-service`/`content-service`/`ai-service`).
  - `gateway` wiring: `routing.GatewayRoutesConfig` gained a new `devPracticeServiceRoutes()` bean
    and `routing.GatewayServicesProperties` a matching `devPracticeServiceBaseUrl`, in both
    `application.yml` (localhost default) and `application-docker.yml` (Compose DNS name).
    `/api/v1/admin/problems/**`/`/api/v1/public/problems/**` are two more resource segments under
    the already-shared `/api/v1/admin/**`/`/api/v1/public/**` prefixes; `/api/v1/submissions/**` is
    a genuinely new top-level prefix. No `gateway`-side `SecurityConfig` change needed — its
    existing `/api/v1/admin/**`/`/api/v1/public/**` carve-outs already cover the new paths.
  - `docker-compose.apps.yml` gained a `dev-practice-service` container block, a seventh entry in
    `services-liquibase`'s migration loop, and a matching changelog volume mount. Every other
    module's own `Dockerfile` gained a `COPY dev-practice-service/pom.xml
    dev-practice-service/pom.xml` line (needed for Maven to parse the reactor's full `<modules>`
    list, same as every other sibling module's `pom.xml`).
- **`dev-practice-service` Phase 2 — LeetCode-style submission judging via a self-hosted Judge0
  instance.** Submissions are now graded, not just persisted as `PENDING` forever.
  - **Submission format changed to LeetCode-style method signatures** (a `class Solution { public
    int[] twoSum(int[] numbers, int target) { ... } }` method body), not the simpler stdin/stdout
    full-program shape considered in Phase 1 planning — a deliberate, harder choice confirmed
    directly with the user. `entity.Problem` gained `methodName`/`returnType`
    (`enums.ParamType`) and an ordered `parameters` list (new `entity.MethodParameter`, cascade
    `ALL` + `orphanRemoval`, ordered by `position`). `TestCase.input`/`expectedOutput` are now
    documented as JSON-encoded argument/return values (e.g. `[[2,7,11,15], 9]` / `[0,1]`), not raw
    text — no column type change, just a semantic one.
  - `enums.ParamType` — the closed value-shape vocabulary (`INT`/`LONG`/`DOUBLE`/`BOOLEAN`/`STRING`/
    `INT_ARRAY`/`DOUBLE_ARRAY`/`BOOLEAN_ARRAY`/`STRING_ARRAY`/`INT_MATRIX`) every signature and
    every harness is restricted to.
  - `harness.LanguageHarness` (abstract, **Template Method**: `buildProgram` is the fixed
    prelude → user-code → generated-`main` skeleton) + one concrete subclass per
    `ProgrammingLanguage` (`JavaLanguageHarness`, `PythonLanguageHarness`,
    `JavaScriptLanguageHarness`), selected by `harness.LanguageHarnessRegistry` (the **Strategy**
    half of the same design). `JavaLanguageHarness` embeds a hand-rolled `JsonMini` parser/writer
    verbatim into every generated Java program, since Judge0's Java runtime has no application
    classpath (no Jackson) — Python's `json`/JavaScript's native `JSON` need no equivalent.
    **Verified against the real JDK 21 compiler and a real Node runtime in-session**: the actual
    generated `JsonMini` class, a full generated two-sum `Main.java`, and the generated JS harness
    were extracted and compiled/run for real (not just read-through), including a passing two-sum
    test and a quote/backslash JSON escaping round-trip test. The Python harness was not executed
    (its `json`/`typing`-stdlib logic carries much lower risk).
  - `judge.JudgeClient` (**Adapter**, Structural pattern) + `judge.impl.Judge0Client`
    (`RestClient`-backed, `base64_encoded=true` submissions, polls `GET /submissions/{token}` per
    new `config.JudgeClientProperties` — `app.judge0.*`, interval/attempt-bounded) +
    `judge.Judge0Status`/`Judge0SubmissionResult`. Deliberately never sends Judge0's own
    `expected_output` field — pass/fail is this module's own structural JSON comparison
    (`SubmissionJudgeEventListener#matches`, via Jackson's `JsonNode` equality), not Judge0's raw
    string compare, so formatting-only differences like `[0, 1]` vs `[0,1]` don't cause a false
    `WRONG_ANSWER`.
  - `event.SubmissionCreatedEvent` (published by `SubmissionServiceImpl.create`) +
    `event.SubmissionJudgeEventListener` — judges every `TestCase` in order, stopping at the first
    failure. **Uses `@TransactionalEventListener(phase = AFTER_COMMIT)` + explicit
    `@Async("asyncEventExecutor")`, not this reactor's usual `@EventHandler` composed annotation** —
    a real race was caught and fixed during this build: `@EventHandler` fires the instant
    `publishEvent` is called, which could be before the publishing transaction commits, so the
    listener's own separate transaction could fail to see the just-created row under default
    isolation. `AFTER_COMMIT` removes that race entirely. Splits its own work across two short
    `TransactionTemplate` transactions (load-and-mark-`RUNNING`, save-final-outcome) around a long,
    deliberately non-transactional middle (the Judge0 round-trips), rather than holding one open
    transaction (and a DB connection/locks) for the whole judging run.
  - `Submission` gained `passedTestCases`/`totalTestCases`/`errorMessage` (all nullable — unset
    until judging finishes), surfaced on `SubmissionResponse`.
  - New public endpoint `GET /api/v1/public/problems/{slug}/starter-code?language=...` —
    `harness.LanguageHarness#renderStarterCode`'s method-signature stub, for a code editor to
    pre-fill before the user has written anything.
  - New Liquibase changeset `DKP-0053` (additive-only, per this reactor's
    never-edit-an-already-run-changeset convention — `DKP-0052` stays untouched): `PROBLEM` gained
    `METHOD_NAME`/`RETURN_TYPE` (backfilled via a placeholder default then the default dropped,
    since Phase 1 had no method-signature concept at all), new table `METHOD_PARAMETER`
    (`ON DELETE CASCADE` from `PROBLEM`), `SUBMISSION` gained its three new nullable columns.
  - `DevPracticeServiceApplication` gained `@EnableAsync` + `@Import(AsyncEventThreadPoolConfig.class)`
    + `@EnableConfigurationProperties({AsyncEventThreadPoolProperties.class,
    JudgeClientProperties.class})` — this module's first real `AsyncEventHandler` subclass, Phase 1
    had dispatched no events at all.
  - **Self-hosted Judge0 added to `docker-compose.infra.yml`** — `judge0-db`/`judge0-redis`/
    `judge0-server`/`judge0-workers` (own Postgres/Redis, deliberately separate from this reactor's
    own `postgres`/`redis` services), config in new `docker/judge0/judge0.conf`. Authored from
    Judge0's own documented compose/config template, unverified at runtime, same caveat every other
    standalone service's first-landing infra carries in this reactor.
  - **Follow-up, same day: switched the default Judge0 backend to Judge0 CE's hosted RapidAPI
    instance, keeping the self-hosted stack above as a documented fallback rather than the active
    default.** Reason: Judge0's `isolate` sandbox needs real cgroup/namespace control
    (`privileged: true`), which has known friction on Docker Desktop/WSL2 (Windows) — switching
    avoids fighting that while this judging pipeline is still being verified end-to-end, without
    losing the self-hosted option. `config.JudgeClientProperties` gained `rapidApiKey`/
    `rapidApiHost`; `judge.impl.Judge0Client` now adds `X-RapidAPI-Key`/`X-RapidAPI-Host` request
    headers only when `rapidApiKey` is set, so the same class works unmodified against either
    backend. `application.yml`'s `app.judge0.base-url` default changed to
    `https://judge0-ce.p.rapidapi.com`; `docker-compose.apps.yml`'s `dev-practice-service` container
    now reads `JUDGE0_RAPIDAPI_KEY` from the host shell (same pattern as `OPENAI_API_KEY`) instead
    of hardcoding `JUDGE0_BASE_URL` at the local `judge0-server` — repoint `JUDGE0_BASE_URL` at
    `http://judge0-server:2358` and leave `JUDGE0_RAPIDAPI_KEY` unset to switch back. Neither
    backend has actually been exercised against this module's judging pipeline in this session yet.
  - **Follow-up, same day: removed the self-hosted `judge0-*` stack outright**, on request, once
    RapidAPI became the only backend actually in use — no point carrying ~50 lines of never-run
    compose config (`judge0-db`/`judge0-redis`/`judge0-server`/`judge0-workers` in
    `docker-compose.infra.yml`, plus `docker/judge0/judge0.conf`) for a path nothing exercises.
    `judge.impl.Judge0Client`/`config.JudgeClientProperties` are unaffected — they still support a
    self-hosted instance unmodified (leave `rapidApiKey` blank, repoint `baseUrl`), so reintroducing
    one later is a compose/config addition, not a code change.
  - **Follow-up, same day: locked a `PUBLISHED` problem's method signature, but deliberately left
    `testCases` always editable — closing a real correctness gap spotted by the user while reviewing
    `Submission`'s new columns.** `ProblemServiceImpl#update` now rejects (`PROBLEM_SIGNATURE_LOCKED`,
    `409`) any change to `methodName`/`returnType`/`parameters` while a problem is (and stays)
    `PUBLISHED` — comparing the incoming signature against what's currently persisted
    (`signatureChanged`) before mutating anything. Escape hatch: move the problem to
    `DRAFT`/`ARCHIVED` in the same update request (the check only fires when the problem stays
    `PUBLISHED` through the call). `testCases` are intentionally **not** part of this lock — a
    test-case edit never invalidates already-submitted `sourceCode`, only what counts as correct
    going forward, so there's no correctness reason to require unpublishing first (real judges add
    test cases to live problems routinely). What's enforced instead, unconditionally, on every
    create/update: `ProblemServiceImpl#validateTestCaseArity` — every `TestCase.input` must parse as
    a JSON array whose length matches the final `parameters` list's size
    (`PROBLEM_TEST_CASE_ARITY_MISMATCH`, `400`, via a new `ObjectMapper` dependency injected into
    `ProblemServiceImpl`) — this is what actually protects a test case from silently drifting out of
    sync with a (possibly frozen) signature now that the two aren't locked together. New
    `DevPracticeErrorCode.PROBLEM_003`/`PROBLEM_004`. Accepted, explicitly-not-solved trade-off:
    editing/removing a `TestCase` never retroactively re-judges any `Submission` already graded
    against the old set (`passedTestCases`/`totalTestCases`/`status` are a one-time snapshot from
    whenever `SubmissionJudgeEventListener` ran) — same behavior every real competitive-judge
    platform has.
  - **Follow-up, same day: moved Judge0's `language_id` mapping off `ProgrammingLanguage` and into
    configuration — a vendor-coupling smell spotted by the user while reviewing the enum.**
    `ProgrammingLanguage` previously carried its own hardcoded `judge0LanguageId` field
    (`JAVA(62), PYTHON(71), JAVASCRIPT(63)`); a Judge0-specific implementation detail leaking into a
    domain enum used well beyond the judge subsystem (`Submission.language`, DTOs,
    `LanguageHarnessRegistry`), and something a future different-judge-backend swap would have had
    to touch, defeating the point of `JudgeClient` being an Adapter. Reverted to a plain
    `JAVA`/`PYTHON`/`JAVASCRIPT` enum with zero vendor detail — the same discipline `Judge0Status`
    already applies in the other direction for submission statuses. The mapping moved to
    `config.JudgeClientProperties#getLanguageIds()` (`app.judge0.language-ids.*`, a
    `Map<ProgrammingLanguage, Integer>`, bound from `application.yml`'s
    `language-ids: {java: ..., python: ..., javascript: ...}` with per-entry env-var overrides
    `JUDGE0_LANGUAGE_ID_JAVA`/`_PYTHON`/`_JAVASCRIPT`) — since these ids are already known to be
    per-deployment and unverified, a wrong one is now fixable with an env var, not a code change and
    redeploy. `judge.impl.Judge0Client`'s constructor fails fast at startup
    (`IllegalStateException`) if the configured map is missing an entry for any
    `ProgrammingLanguage` constant, rather than letting a missing id surface later as a confusing
    per-submission failure.
  - Not built this phase (deliberately deferred, not rejected): the webhook-callback alternative to
    polling, admin GUI/seed data for authoring problems, and any GUI code-editor/submission flow.
    See `dev-practice-service/CLAUDE.md`'s "Phase 2" section for the full list.

- **`dev-practice-service`'s first tests.** `harness.LanguageHarnessGoldenTest` (snapshot: every
  fixture's starter code + full generated program per language, byte-compared to checked-in
  `src/test/resources/harness/golden/**` files; `-Dharness.golden.update=true` regenerates them),
  `harness.LanguageHarnessExecutionIT` (Testcontainers — compiles/runs every generated program in
  Judge0 CE's own runtime versions, `openjdk:13-jdk-slim`/`python:3.8-slim`/`node:12-slim`, including
  an `identity(T) -> T` round-trip for every `ParamType` in every language; skipped without Docker,
  and excluded from plain `mvn test` by its `IT` suffix), and `judge.OutputMatcherTest`. New test
  dependency `org.testcontainers:junit-jupiter`. The goldens were captured from the pre-refactor
  code first, so the refactor below is proven byte-identical rather than assumed.
- `judge.OutputMatcher` — the submission-vs-expected-output comparison, extracted from
  `SubmissionJudgeEventListener`'s private `matches` into its own `@Component` so it's unit-testable
  and the execution IT can judge with the exact production logic.

- **`dev-practice-service`: judge-side failure handling.** New `SubmissionStatus.JUDGE_ERROR`
  (changeset `DKP-0054` widens `CKC_SUBMISSION_STATUS`), new `judge.JudgeUnavailableException`
  (part of `JudgeClient`'s contract — Spring's `RestClientException`s no longer cross the Adapter),
  new `config.Judge0RestClientConfig` (builds the Judge0 `RestClient`), new `app.judge0.*`
  properties `connect-timeout`/`read-timeout`/`retry.{max-attempts,initial-interval,multiplier,
  max-interval}` (with `JUDGE0_*` env overrides), new dependency `org.springframework.retry:spring-retry`,
  and new tests `judge.impl.Judge0ClientTest` (`MockRestServiceServer` as a scripted fake Judge0) and
  `event.SubmissionJudgeEventListenerTest`.

- **`infra`: shared polling component `polling.PollingTemplate`, built on Resilience4j Retry.** A
  blocking "call, check, wait, repeat" loop (template-callback style, like `JdbcTemplate`): the
  caller supplies a probe and a completion predicate, the template owns the attempt budget, fixed
  wait and interrupt handling, using Resilience4j's result-based retry (`retryOnResult`) with
  exceptions deliberately not retried. Supporting types: `PollingPolicy` (record: name, maxAttempts,
  interval; one name must always mean one policy, and a conflicting re-registration fails fast),
  `PollOutcome` (sealed: `Completed`/`TimedOut` — running out of attempts is a normal outcome, not
  an exception), `PollingInterruptedException`. Works around a real Resilience4j 2.1.0 quirk: an
  interrupted result-based wait surfaces as a `NullPointerException` with the interrupt flag lost;
  the template translates it and restores the flag. New dependency
  `io.github.resilience4j:resilience4j-retry` on `infra` (version from `spring-cloud-dependencies`,
  2.1.0). New test `polling.PollingTemplateTest` (`infra`'s first test class). Registered only via explicit
  `@Import(PollingTemplate.class)` — `dev-practice-service` is its first consumer.

- **`gui`: new `@dev-practice` feature — admin screens for `dev-practice-service`'s problem
  catalog** (`/admin/problems`, `/admin/problems/new`, `/admin/problems/:id/edit`, under the
  `ADMIN`-guarded `AdminLayout`; new "Dev Practice → Problems" sidebar group and dashboard card).
  `pages/ProblemListPage` (search, difficulty/status filters, status/difficulty chips, delete via
  `ConfirmDialog`, `TablePagination`) and `pages/ProblemFormPage` (one page for create/edit: title,
  Markdown description, method signature, test cases, difficulty/status sidebar).
  `components/MethodSignatureEditor` (method name, return type, ordered parameters with up/down
  reorder, a live signature preview, type picker showing a JSON example per `ParamType`),
  `components/TestCaseEditor` (inline card per test case, "N of M arguments" hint, sample switch),
  `components/JsonCodeField` (small CodeMirror JSON field). `utils/problemForm.ts` mirrors the
  backend's rules client-side — test-case arity (`PROBLEM_TEST_CASE_ARITY_MISMATCH`) and the
  published-signature lock (`PROBLEM_SIGNATURE_LOCKED`, with a Revert action) — plus two the
  backend doesn't enforce: method/parameter names must be valid identifiers, parameter names must
  be unique. New `@dev-practice/*` path alias (`tsconfig.json` + `vite.config.ts`).
- **`dev-practice-service`: new `dto.AdminProblemSummaryResponse`** (id, slug, title, difficulty,
  status, publishedAt, createdAt) + `ProblemMapper#toAdminSummaryResponse`.
- **`gui`: shared form "Tags" section — `@shared/components/TagPicker` +
  `@shared/hooks/useStagedTagPicker`.** The tag picker logic moved out of
  `@ecommerce/hooks/useProductTags` into a generic hook (tag type generic; `loadTags`/`createTag`
  injected by the caller), and the section markup ("Existing tags" chip cloud + "New tags" queue,
  created only on save) out of `ProductFormPage` into a presentational `TagPicker`.
  `useProductTags` is now a thin wrapper (same result shape, so `ProductFormPage`'s submit logic is
  unchanged; its section is now `<TagPicker>`, ~77 lines removed). `ProblemFormPage`'s Tags panel
  uses the same pair, gaining the "New tags" queue: queued names are created right before the
  problem is saved, after validation passes.
- **`dev-practice-service`: `scripts/purge-seed-data.sql`** — dev utility mirroring
  `ecommerce-service`'s: `TRUNCATE ... RESTART IDENTITY CASCADE` of all 6 `dev_practice` tables
  (`PROBLEM`, `TEST_CASE`, `METHOD_PARAMETER`, `PROBLEM_TAG`, `PROBLEM_TAG_ASSIGNMENT`,
  `SUBMISSION`) so the name/slug-idempotent seeders reseed edited seed files. Wipes real submission
  history too; local/dev databases only.
- **`dev-practice-service`: problem seeding + the first seeded problem, Evaluate Reverse Polish
  Notation.** New `service.seed.ProblemSeeder` (implements `infra`'s `Seeder`) and
  `DevPracticeDataSeedingRunner` (gated by new `app.seed.enabled` / `APP_SEED_ENABLED`, default
  `false`; `true` in `application-local.yml`), reading `resources/data/problems/*.md` — the same
  front-matter-plus-Markdown file shape as `content-service`'s Q&A seeds. The signature is parsed
  from the file's Java code template by `SignatureTemplateParserRegistry`, and the problem is
  created through `ProblemService.create`, so seed data passes every normal validation; idempotent
  by slug. New `ProblemTagRepository#findByNameIgnoreCase`. **Plus `ProblemTagSeeder`** (extends
  `infra`'s `CsvSeeder`, same shape as `ecommerce-service`'s `ProductTagSeeder`): the 18 starter
  topics from new `data/csv/problem_tags.csv`, idempotent by name, created through
  `ProblemTagService.create`; the runner calls it before `ProblemSeeder` (which resolves tags by
  name). Replaces the `INSERT` that had been in `DKP-0055` — one source for the starter list, and
  editing it no longer needs a migration. New test `ProblemTagSeederTest`; `ProblemSeederTest` now
  only resolves tag names present in that CSV. New seed file
  `evaluate-reverse-polish-notation.md` (MEDIUM; Array/Math/Stack; `int evalRPN(String[] tokens)`;
  18 test cases, 2 shown as samples, every expected output computed by a reference
  implementation). New test `ProblemSeederTest` (runs every seeded test case through a reference
  solution).
- **Code-template signature import — paste a LeetCode-style template, get the method signature
  (`dev-practice-service` + `gui`).** E.g. `class Solution { public int evalRPN(String[] tokens) {} }`
  → `evalRPN`, `INT`, `[tokens: STRING_ARRAY]`.
  - **Backend:** new `POST /api/v1/admin/problems/parse-template` (`{language, code}` →
    `ParsedSignatureResponse`; nothing persisted — the structured signature stays the source of
    truth, and starter code for every language is still generated from it). New `harness`
    Strategy `SignatureTemplateParser` with `JavaSignatureTemplateParser` (real AST via new
    dependency `com.github.javaparser:javaparser-core:3.28.2`), `PythonSignatureTemplateParser`
    (type hints required) and `JavaScriptSignatureTemplateParser` (JSDoc `@param`/`@return`
    required), selected by `SignatureTemplateParserRegistry` (fails startup if a language lacks
    one). Types resolve through `TypeDeclarationIndex`, which inverts each language's own
    `TypeRenderer` — so parsing and starter rendering can't disagree, and a spelling that's
    ambiguous in that language (Python `int` = INT/LONG; JS `number` = INT/LONG/DOUBLE, `number[]`
    = INT_ARRAY/DOUBLE_ARRAY) returns the most common type plus `alternatives`. New error code
    `PROBLEM_TEMPLATE_INVALID` (`PROBLEM_008`) with a fix-it message (no method, several methods,
    method outside `Solution`, missing hint/JSDoc, unsupported type + the supported list). New test
    `SignatureTemplateParserTest`, including a round trip of every harness's own starter code.
  - **`gui`:** new `components/CodeTemplateImporter` above the signature editor in
    `ProblemFormPage` (Java/Python/JavaScript toggle, CodeMirror editor, Parse button, inline error;
    disabled while the signature is locked); parsing fills method name/return type/parameters, and
    `MethodSignatureEditor` shows a warning under any type that was a guess until the admin changes
    it. New dependencies `@codemirror/lang-java`, `@codemirror/lang-python`.
- **Problem tags (topics such as Array, Math, Stack) — `dev-practice-service` + `gateway` + `gui`.**
  Mirrors `ecommerce-service`'s Product Tags.
  - **Schema (`DKP-0055`):** `PROBLEM_TAG` (name, slug; case-insensitive name uniqueness via a
    `LOWER(NAME)` unique index) and an explicit `PROBLEM_TAG_ASSIGNMENT` join entity (audit
    columns; cascades from `PROBLEM`, deliberately not from `PROBLEM_TAG`). Schema only — the
    starter topics are seeded by `ProblemTagSeeder` (see the problem-seeding entry; an earlier
    draft of `DKP-0055` inserted them itself, removed before the changeset ever ran anywhere).
  - **Backend:** entities `ProblemTag`/`ProblemTagAssignment` (`Problem.tagAssignments`),
    `ProblemTagRepository`/`ProblemTagAssignmentRepository`, `ProblemTagService` (+ impl),
    `ProblemTagApi` (`/api/v1/admin/problem-tags`: CRUD, paged list, `GET /all`) and
    `PublicProblemTagApi` (`/api/v1/public/problem-tags`). Problem create/update take optional
    `tagIds` (update: `null` = unchanged, `[]` = clear); applied by diffing rather than
    clear-and-rebuild, since Hibernate flushes INSERTs before orphan DELETEs and re-adding an
    existing tag would violate the pair's unique constraint. Problem responses (detail + both list
    rows) embed `tags: [{id, name, slug}]`. Admin and public problem lists take a repeated
    `tagIds` filter (ANY-match, an `EXISTS` subquery). New error codes `PROBLEM_TAG_NOT_FOUND`,
    `PROBLEM_TAG_NAME_CONFLICT`, `PROBLEM_TAG_SLUG_CONFLICT`, `PROBLEM_TAG_IN_USE` (delete refused
    while assigned). New tests `ProblemTagServiceImplTest` + tag cases in `ProblemServiceImplTest`.
  - **`gateway`:** `devPracticeServiceRoutes()` gained `/api/v1/admin/problem-tags/**` and
    `/api/v1/public/problem-tags/**`.
  - **`gui`:** new `/admin/problem-tags` page (`ProblemTagListPage` + `ProblemTagFormDialog`,
    "Dev Practice → Problem Tags" in the sidebar); a chip tag picker in `ProblemFormPage`'s sidebar
    (always sends the full `tagIds` set); a Tags column (first 3 chips + "+N") and a multi-select
    tag filter on `ProblemListPage`.
- **`dev-practice-service`: signature-name validation — `harness.SignatureNameValidator`.** A
  problem's method and parameter names must (1) match `^[A-Za-z][A-Za-z0-9_]*$` (also enforced
  field-level via `@Pattern` on `CreateProblemRequest`/`UpdateProblemRequest`/
  `MethodParameterRequest`; a leading `_` is reserved for the harnesses' own locals), (2) not be
  reserved by *any* language — new `resources/harness/{java,python,javascript}/reserved-names.txt`,
  each language's keywords plus names its generated code depends on (Python `self`; JavaScript
  `require`/`JSON`/`console`, which a `var <methodName>` declaration would otherwise shadow),
  loaded by `LanguageHarness` at construction (new `reservedNames()`), and (3) be unique. New
  error codes `PROBLEM_INVALID_IDENTIFIER` (`PROBLEM_005`), `PROBLEM_DUPLICATE_PARAMETER_NAME`
  (`PROBLEM_006`). New tests `SignatureNameValidatorTest`, `ProblemServiceImplTest`.
- **`dev-practice-service`: deleting a problem with submissions is refused** —
  `ProblemServiceImpl#delete` checks new `SubmissionRepository#countByProblem_Id` first and throws
  new `PROBLEM_HAS_SUBMISSIONS` (`PROBLEM_007`, 409, "archive it instead"). Deliberately no
  `ON DELETE CASCADE` migration: submissions are users' own history.

### Changed

- **`ai-service`: `RagQueryServiceImpl.query()`/`queryStream()` share one private `runPipeline(...)`** (topic guard, context setup, stage run, Micrometer metrics, abort-event publish) instead of ~10 duplicated lines each. Behaviour unchanged; the abort log line now also names the aborting stage.
- **`ai-service`: new `pipeline/InjectionPatternMatcher`** shared by `PromptGuardStage` and `RetrievedContentGuardStage`. Patterns are lowercased once at startup; both stages previously re-lowercased the whole list on every call (once per retrieved chunk in the second).

- **`ai-service`: "which stage aborted" now lives in one place, `RagPipelineContext#getAbortedStage()`** (returns `Optional<String>`). The same span-scan had been copy-pasted into `RagPipelineRunner`, `RagQueryServiceImpl.recordPipelineMetrics` and `PipelineCompletedEventListener`; all three now call it.
- **`ai-service`: chat-history entity→DTO mapping moved from `ChatController` into a MapStruct `mapper/ChatHistoryMapper`** (project rule: never map manually). Added the `org.mapstruct:mapstruct` dependency to `ai-service/pom.xml`; the annotation processor was already configured reactor-wide. Wire format unchanged.
- **Docs:** `ai-service/CLAUDE.md` no longer claims a `DeduplicationStage` exists, points "add a stage" at `RagPipelineRunner` (not `RagQueryServiceImpl`), shows the calibrated `similarity-threshold: 0.50`, and records the no-`@Transactional` and single-abort-source rules. `RagQueryServiceImpl`'s Javadoc no longer lists a "dedup" step.

- **`ai-service`: recalibrated RAG thresholds in `application.yml`** from a 20-question run on a 6-article dev corpus (`text-embedding-3-small`). Real on-topic query-to-chunk scores are 0.55–0.75, not ≥0.82, and the soft anomaly band (0.40) rejected most on-topic questions at an effective 0.82 floor. New defaults: `similarity-threshold` 0.75→0.50, `anomaly-hard` 0.20→0.15, `anomaly-soft` 0.40→0.25, `anomaly-soft-similarity` 0.82→0.60, `evidence-min-chunks` 2→1, `evidence-mean` 0.82→0.55, `conversation-topic-shift` 0.35→0.25, `indexing-coherence` 0.35→0.10. Answer-drift thresholds unchanged (no negative examples to tune against). Dev-corpus values; re-tune from the DEBUG score logs on the real corpus.

- **`ai-service` `ScoringStage` now logs every candidate chunk's raw similarity score (DEBUG) before the threshold is applied** — `Candidate scores (threshold=…): [contentItemId=…:0.7599, …]`. First live RAG run showed the default thresholds (similarity floor 0.75, evidence mean 0.82, anomaly soft-band 0.82) sit above what `text-embedding-3-small` produces for good matches (observed 0.72–0.76), so nearly every question aborted — and nothing logged the scores when all chunks were rejected. Behaviour is unchanged; this is the data needed to calibrate the defaults. Defaults themselves are not yet changed.

- **Shared Template Method base classes for scheduled batch jobs, in `infra.scheduling`.** New
  `BatchJob` (marker), `AbstractBatchJob<ID>` (final `runBatch()`: poll a bounded batch, call
  `processOne(id)` per id, count processed/skipped/failed into a new `BatchRunSummary` record —
  an optimistic-lock conflict counts as skipped, any other failure is logged and retried next run,
  never stopping the batch), and `AbstractGuardedUpdateProcessor<T, ID>` (`@Transactional
  process(id)`: load → `isStillEligible` → `apply` → save; deliberately non-`final` so Spring's
  CGLIB proxy can wrap it). `dev-practice-service`: `StaleSubmissionSweepJob`/
  `StaleSubmissionProcessor` now extend them (`failIfStale(id, cutoff)` → `process(id)`, cutoff
  computed by the processor). `ecommerce-service`: `OrderReconciliationJob`/
  `RefundReconciliationJob`/`OrderReservationExpiryJob` extend `AbstractBatchJob`
  (`reconcileBatch`/`reconcileOne` → `runBatch`/`processOne`), `OrderReservationExpiryProcessor`
  extends `AbstractGuardedUpdateProcessor` (`expireOne` → `process`); `orderstatus.ReconciliationJob`
  and `AbstractReconciliationJob` removed. Behavior change: `OrderReservationExpiryJob` now isolates
  per-order failures (one failing order used to abort the rest of the batch), and every job logs a
  per-run summary. New `AbstractBatchJobTest`/`AbstractGuardedUpdateProcessorTest` in `infra`.

- **`dev-practice-service`: cleanup pass — duplicated rules pulled into one place.** No API or schema
  change. `Problem` gained `isPublished()`/`publish()` (replacing seven of nine
  `ContentStatus.PUBLISHED.equals(...)` checks — the two left compare a requested status value, not a
  problem — and two copies of the "stamp `publishedAt` once" logic).
  New `ProblemService#getPublishedById`; `SubmissionServiceImpl` and `CodeRunServiceImpl` now go through
  `ProblemService` instead of `ProblemRepository` plus their own status check, so the "a draft is not
  found" rule exists once. New package-private `api/impl/SortParams` replaces four copies of
  `buildSort` (the same helper is still copied in ~12 controllers of other services; not moved to
  `common` until a second module adopts it). New `ProblemCommands.MethodParameterInput.inOrder`
  replaces the index-as-position code duplicated in `ProblemController` and `ProblemSeeder`. Removed
  dead code in `ProblemServiceImpl#create` (a `publishedAt` ternary that could never be true). Tests:
  `SubmissionServiceImplTest`/`CodeRunServiceImplTest` now run against a real `ProblemServiceImpl` over
  the mocked repository; two new `ProblemServiceImplTest` cases (re-publishing keeps the original
  `publishedAt`; the published-by-id lookup hides a draft). 125 tests pass.
- **`gui`: `@dev-practice` cleanup — duplication extracted, the two largest pages split.** No
  behavior change apart from small visual alignments. New components `DifficultyChip`, `TagChips`
  (max N + "+N" tooltip), `TagFilterSelect`, `SubmissionStatusChip`, `CodeBlock` (the monospace
  `pre` block used five times), `LanguageToggle`, `ConsoleResult`, `ProblemFormSidebar`; new hooks
  `useCodeRun` (Run state), `usePublishedProblem`, `useFormTab` (`?tab=` param); new
  `utils/format.ts` (`formatDate`/`formatDateTime`, replacing five local copies); `codeLanguages.ts`
  gained `editorChrome`/`useCodeMirrorTheme` (three editors had their own copy). Pure rules moved into
  `utils/problemForm.ts`: `publishBlockedReason`, `signatureFromTemplate`, and the `TypeHint`/
  `SignatureTypeHints` types (out of `MethodSignatureEditor`). Both API files use the shared
  `@shared/utils/queryString#buildQueryString` instead of a local `buildQuery`/hand-built query
  strings; `ProblemListPage` uses `@shared/hooks/useDebouncedValue`; `MAX_TAG_CHIPS`/`MAX_RUN_CASES`
  moved to `constants.ts`; `problemForm.ts` reuses `runCases#orderedParameters`. Nested ternaries
  in `ReferenceSolutionPanel`/`RunResultView` became named helpers. `ProblemFormPage` 546 → 427
  lines, `ProblemWorkspacePage` 412 → 312; 19 files changed, net −299 lines before the 12 new files.
  Visible differences: sample cases now use the same Input/Expected blocks as the Run result, and the
  reference panel's status chips are as wide as the learner history's (120px).
- **`gui`: unsaved-changes warning on the admin problem form, plus a data router.** New shared
  `@shared/hooks/useUnsavedChangesGuard` (React Router `useBlocker` for in-app navigation — pathname
  changes only, so `?tab=` switches pass — plus a `beforeunload` prompt for reload/close) and
  `@shared/components/UnsavedChangesDialog` ("Leave without saving?", on `ConfirmDialog`).
  `ProblemFormPage` decides dirtiness with new `utils/problemForm.ts#formSnapshot`/
  `snapshotFieldsOf` against the last loaded/saved problem and shows an "Unsaved changes" hint.
  `main.tsx` moved from `<BrowserRouter>` to `createBrowserRouter` + `RouterProvider` with one
  catch-all route rendering the existing `<App/>` — required by `useBlocker`; `App.tsx`'s
  `<Routes>` are unchanged.
- **`gui` admin problem form is tabbed.** `ProblemFormPage`'s main column splits into Details /
  Signature / Test cases (n) / Reference solution tabs (MUI `Tabs`); the Settings/Tags/Details
  sidebar stays always visible. Hidden tabs stay mounted, so a running reference keeps being polled
  and editors keep their contents. The open tab is kept in `?tab=`; tabs holding a validation error
  get a red marker and a failed save opens the first one; the Reference tab shows a verified icon.
  Creating a problem now lands on its Reference tab. New `utils/problemForm.ts` helpers `FORM_TABS`,
  `isFormTab`, `tabsWithErrors`, `firstTabWithErrors`.
- **`dev-practice-service`: a published problem's test cases are no longer freely editable.**
  Changing the signature *or* the test data of a `PUBLISHED` problem is now refused with
  `PROBLEM_NOT_VERIFIED` — save it as `DRAFT`, run a reference solution, then publish again. Creating
  a problem directly as `PUBLISHED` is refused too. Problems already published before `DKP-0056` stay
  live until their contract is next edited. Until the Phase 2 GUI panel exists, the admin form's
  Publish action returns 409 for any problem without a reference. Deleting a problem now ignores
  (and removes) its `REFERENCE` submissions; only `USER` submissions block a delete. The seeded
  Evaluate Reverse Polish Notation problem was seeded as `DRAFT` until Phase 3 restored
  `PUBLISHED` via publish-on-accept.
- **`gui` admin problem form: publishing is gated and saving no longer leaves the page.** The
  Published status option is disabled (with the reason shown under it) until the saved problem is
  verified and the form has no unsaved signature/test-case changes, which replaces the Phase 1 "409 on
  Publish" gap. Creating a problem now opens its edit page (to run a reference next), and saving an
  existing problem stays on the page instead of returning to the list. `CodeTemplateImporter` now
  takes its language list and CodeMirror language map from shared `constants.ts`/`utils/codeLanguages.ts`.

- **`dev-practice-service`: `GET /api/v1/admin/problems` now returns `AdminProblemSummaryResponse`
  rows instead of `ProblemSummaryResponse`** — the admin list needed `status`; the public list
  (`/api/v1/public/problems`) keeps the lean `ProblemSummaryResponse` unchanged.
- **`gui`: `MarkdownField` moved from `@content/components/` to `@shared/components/`** — its
  second consumer (`@dev-practice`'s problem description) arrived; same promotion precedent as
  `TableStatusRow`. `QuestionAnswerFormPage`'s import updated; component unchanged.

- **`dev-practice-service`: `Judge0Client` moved onto `infra`'s `PollingTemplate` and Resilience4j,
  replacing its hand-written poll loop and Spring Retry.** Status polling now goes through
  `PollingTemplate` (policy `judge0-submission-status`, from the unchanged
  `app.judge0.poll-interval-ms`/`max-poll-attempts`); per-call transient-failure retry is a
  Resilience4j `Retry` (`judge0-call`, same `app.judge0.retry.*` settings, same retried failure
  set). The two policies are nested, not merged: the poll policy never retries exceptions, the call
  policy never retries results. Behavior is unchanged except that no wait happens after the final
  poll attempt anymore. Dependency `org.springframework.retry:spring-retry` removed from
  `dev-practice-service`, replaced by `io.github.resilience4j:resilience4j-retry`.
  `Judge0Client`'s constructor takes a `PollingTemplate`; `DevPracticeServiceApplication` now
  imports it.

- **`dev-practice-service` harness refactor: program skeletons moved to JMustache templates, per-type
  syntax moved to `TypeRenderer` strategies.** `LanguageHarness`'s abstract
  `renderPrelude`/`renderMain`/`renderStarterCode` steps are gone; each language's
  prelude/main/starter now lives in `src/main/resources/harness/{java,python,javascript}/*.mustache`,
  and Java's embedded `JsonMini` helper is a plain `harness/java/JsonMini.java` resource instead of a
  double-escaped text block. The per-`ParamType` switch statements previously scattered through each
  harness (`javaType`/`toMethod`/`typeHint`/`jsType`) are consolidated into one exhaustive switch
  per language (`JavaTypeRenderer`/`PythonTypeRenderer`/`JavaScriptTypeRenderer`, returning a
  `TypeSyntax` record), keeping the compile-time "every harness supports every `ParamType`" check.
  The three harness subclasses are now constructor-only. `language()` is now `final` on the base
  class. New dependency `com.samskivert:jmustache` (used directly, not via
  `spring-boot-starter-mustache`, to avoid an unneeded HTML view resolver). Root `.gitattributes`
  pins the harness resources and golden files to `eol=lf`.

### Fixed

- **`ai-service`: corpus centroids are now cleared when their content type has no embeddings left.** `CorpusStatisticsServiceImpl.refresh()` used to skip a centroid whose recomputation returned nothing, so after the last article was deleted `CENTROID_ALL`/`CENTROID_ARTICLE` kept the average of the deleted content (in `SYS_PARAM` and in memory), and `QueryAnomalyStage` kept comparing queries against it. It now deletes the stored row (new `SysParamService#delete`) and reloads the cache as empty. Covered by `CorpusStatisticsServiceImplTest` (2); 28 unit tests in total.

- **`ai-service`: `RagQueryServiceImpl` no longer runs inside a transaction.** A blanket `@Transactional(rollbackFor = Throwable.class)` sweep had put it on the class, contradicting the class Javadoc ("no `@Transactional`… the DB connection is released before the LLM HTTP call"). A pooled DB connection was held for the whole request, including the contextualization and generation LLM calls. Repositories keep their own short transactions.

- **`gateway`: `POST /api/v1/chat` (non-streaming chat) is now routed to `ai-service`.** `GatewayRoutesConfig` only routed `/api/v1/chat/sessions/**` (and `ChatStreamProxyController` relays `/stream`), so the bare path returned a gateway-level `404` although `ai-service` serves it. Found while testing chat through port 8080; the GUI only uses `/sessions` and `/stream`, so it was not affected.

- **`infra`: added `kotlin-stdlib`, fixing `gateway` startup (`NoClassDefFoundError: kotlin/jvm/internal/Intrinsics`).** MinIO's OkHttp 4.x needs the Kotlin stdlib at runtime, but Maven resolved only `kotlin-stdlib-common` through `minio → okhttp → okio`; `MinioClient.builder()` therefore failed when `StorageConfig` built the bean. `ai-service` only worked because langchain4j pulls the stdlib in. Declared in `infra/pom.xml` (version from Spring Boot's BOM) so every service that includes `infra` gets it.

- **`common`: a downstream outage now returns `503`, not a generic `500`.** `GlobalExceptionHandler` gains a `ResourceAccessException` handler (connection refused / DNS / timeout on a `RestClient` call) mapping to `503` with `SERVER_003`. Found when `content-service` was down and `ai-service`'s admin indexing/embedding calls returned `500 SERVER_001`. Applies to every service importing the handler; the downstream host is logged, not exposed in the body.

- **`ai-service` pipeline-metrics summary always returned zeros.** `PipelineMetricsRepository.fetchSummary`'s native query used snake_case aliases, but Spring Data matches native-query aliases to interface-projection getters by exact name, so every getter returned `null` and `PipelineMetricsSummaryServiceImpl` turned that into 0. Aliases are now quoted camelCase. (Rows were being written correctly all along.) Not yet re-run against a live service.
- **`ai-service` OpenAI chat calls failed with `Unsupported parameter: 'max_tokens'`** (default model `gpt-5.4-mini` only accepts `max_completion_tokens`). Every request burned ~5 s in retries during contextualization, and answer generation would have failed the same way. `langchain4j.version` bumped `0.33.0` → `0.36.2` (the last 0.x release; keeps the existing `ChatLanguageModel`/`StreamingResponseHandler` API, so no code migration), and `AiServiceConfig` now sets `maxCompletionTokens` on both OpenAI builders. Compiles; not yet verified against the live API. The 1.x line renames the core chat types and is deliberately left as a separate migration.
- **Unknown URLs returned 500 instead of 404** (`common`'s `GlobalExceptionHandler`, so every service). Spring 6.1 throws `NoResourceFoundException`, not `NoHandlerFoundException`, for an unmatched path; it fell through to the generic handler. Added a 404 handler.

- **`ai-service` no longer fails to start without an Anthropic API key** — first-ever boot of the
  extracted service failed binding `app.ai.chat-models.profiles[1].apiKey` ("must not be blank"),
  because `ChatModelProfile.apiKey` was `@NotBlank` for every profile while `.env.example` documents
  `ANTHROPIC_API_KEY` as optional. `apiKey` is no longer `@NotBlank`;
  `AiServiceConfig#usableProfiles` skips (with a warning) any profile without a key, so the model is
  simply not selectable (`AI_MODEL_UNSUPPORTED`), and fails fast with a clear message if the
  *default* model's profile has no key.
- **`ai-service` local profile now sends the Redis password** — first boot after the model-profile fix
  failed in `RedisConfig#bucket4jRedisConnection` with `NOAUTH`, because `docker-compose.infra.yml`
  runs Redis with `--requirepass password` while the base `application.yml` defaults
  `spring.data.redis.password` to empty and `application-local.yml` claimed no override was needed.
  `application-local.yml` now sets `${REDIS_PASSWORD:password}` (the base default stays empty so a
  real deployment must supply its own).
- **`docker-compose.infra.yml`: the `minio` service now runs `rustfs/rustfs:latest`** — `minio/minio`
  was removed from Docker Hub and `quay.io/minio/minio` (any tag) returns 401 anonymously, so
  `docker-compose up` failed on the pull. Service/container name, ports (9000 S3, 9001 console), and
  `minioadmin` credentials are unchanged, so no app config or `io.minio` client code changed; volume
  renamed `minio_data` → `rustfs_data` (old MinIO-format data is not reused — re-upload any local
  avatars/product images). Healthcheck is now `curl /health` (no `mc` in the image).
- **`dev-practice-service`: every judging run failed on a real database** with `JpaSystemException: A
  collection with cascade="all-delete-orphan" was no longer referenced by the owning entity instance:
  Problem.parameters`. `SubmissionJudgeEventListener#loadAndMarkRunning` replaced the managed
  problem's orphan-removal `parameters` collection with a copied list to keep it readable after
  detaching; Hibernate refuses to commit a swapped orphan-removal collection, so the transaction rolled
  back and the submission stayed `PENDING`. Unit tests (mocked repository) couldn't see it; it surfaced
  on the first real run, the Phase 3 seeder's reference submission. Now initialized in place
  (`Hibernate.initialize`); `SubmissionJudgeEventListenerTest` asserts the collection instance is
  unchanged.
- **Keycloak crash-looped on a fresh database: `docker/keycloak/realm-export.json` used
  `hideOnLoginPage`**, a field name Keycloak 26 (`quay.io/keycloak/keycloak:26.0`) no longer knows
  — its importer fails on unknown fields (`Unrecognized field "hideOnLoginPage"`). Renamed to
  `hideOnLogin`. Went unnoticed because `--import-realm` skips an already-existing realm; it only
  ran (and failed) once the `keycloak` schema was empty. `docker/keycloak/README.md` updated.

- **`dev-practice-service`: `PROBLEM_TEST_CASE_ARITY_MISMATCH`'s API message was the raw test-case
  input JSON**, not an explanation — `Validator.isTrue(..., testCase.input())` passed a lone
  `String`, which binds to the `isTrue(..., String message)` overload and replaces the error code's
  template. Now passes the input *and* the expected count, against a new template ("Test case input
  {0} must be a JSON array with exactly {1} value(s), one per parameter").

- **`dev-practice-service`: a correct `DOUBLE`/`DOUBLE_ARRAY` answer could be judged
  `WRONG_ANSWER`.** Comparison was Jackson `JsonNode.equals`, which is numeric-type-sensitive:
  JavaScript's `JSON.stringify(2.0)` prints `2` where Java/Python print `2.0`, so no single
  `expectedOutput` could pass in all three languages; floating-point rounding (`0.1 + 0.2`) also
  failed outright. `OutputMatcher` now compares floating-point return types within `1e-5` (absolute,
  or relative above 1 — LeetCode's own convention) and every other numeric type by exact
  `BigDecimal` value (so `2` and `2.0` now also match for an integral return type).
- **`dev-practice-service`: a Java `long` argument beyond 2^53 was silently rounded.** `JsonMini`
  parsed every JSON number as a `Double` before `toLong` narrowed it; integral literals now parse as
  `Long`. (JavaScript's own `JSON.parse` has the same limit natively — unchanged, same as LeetCode's
  JS judge.)
- **`dev-practice-service`: a Java `String` answer containing a newline (or any control character)
  was judged `WRONG_ANSWER`.** `JsonMini.write(String)` escaped only `"`/`\`, so control characters
  were printed raw — invalid JSON. It now escapes `\n \r \t \b \f`, every other control character,
  and all non-ASCII as `\uXXXX` (pure-ASCII output, independent of the sandbox JVM's default
  charset). `JsonMini.parseString` gained the matching `\r \b \f \uXXXX` decoding (it previously
  turned `é` into the literal text `u00e9`), and the generated `Main` now reads stdin as
  explicit UTF-8 — Judge0's JDK 13 predates JDK 18's UTF-8-by-default, so a raw non-ASCII test
  input depended on the sandbox locale. `LanguageHarnessExecutionIT`'s `STRING` sample now covers
  all of these.
- **`dev-practice-service`: calls to Judge0 had no timeouts.** A hung connection could block a
  judging thread indefinitely — the poll ceiling only counts completed polls. Connect/read timeouts
  are now configured on the Judge0 `RestClient` (defaults 5s/15s).
- **`dev-practice-service`: any Judge0 HTTP error left the submission stuck in `RUNNING` forever.**
  The exception escaped to `AsyncEventHandler#handle`, which only logs it, so the final status was
  never saved. Transient failures (429 — likely on RapidAPI's free tier — 502/503/504, I/O errors)
  are now retried with configurable exponential backoff, and whatever still fails — or any
  unexpected bug during judging — ends as `JUDGE_ERROR` with a generic, user-safe message
  (operator detail is logged only).
- **`dev-practice-service`: Judge0 response decoding used the strict base64 decoder.** Judge0 (Ruby
  `Base64.encode64`) is expected to line-wrap its base64 output, which `Base64.getDecoder()`
  rejects; responses now use `Base64.getMimeDecoder()`. Not yet confirmed against a live Judge0
  response — the MIME decoder is correct either way.

- Reactor version bumped `0.0.3-SNAPSHOT` → `0.0.4-SNAPSHOT` (root `pom.xml`'s `<revision>`), and
  `docs/CHANGELOG.md`'s `[Unreleased]` section (everything accumulated since the `0.0.3` cut —
  entirely `dev-utils-service`'s build-out) was cut into a real `[0.0.4]` release and archived to
  `docs/CHANGELOG-ARCHIVE.md`, following the exact same pattern as the `0.0.2`/`0.0.3` cuts. See
  root `CLAUDE.md`'s Documentation Protocol section note for the updated version history.

## [0.0.4] — 2026-09-17

Retroactive cut of everything that had accumulated under `[Unreleased]` since the `0.0.3` cut —
entirely `dev-utils-service`'s build-out: the new module itself (JSON format/validate, YAML↔JSON
conversion, HTML beautify), its Lorem Generator, QR Code Generator, and Favorites features, the
`gui` counterpart work for all of it, and the several code-quality analysis passes and bug-fix
follow-ups that accumulated on top — cut into a real release for the same reason `0.0.2`/`0.0.3`
were: this file had grown past ~3700 lines under a single ever-growing `[Unreleased]` section
again. See [`CHANGELOG-ARCHIVE.md`](CHANGELOG-ARCHIVE.md) for the complete, unabridged
entry-by-entry history.

---

## [0.0.3] — 2026-09-07

Retroactive cut of everything that had accumulated under `[Unreleased]` since the `0.0.2` cut —
almost entirely `ecommerce-service`'s feature build-out (shipping/coupon pricing strategies,
payment countdown + reconciliation job) and its `gui` counterpart work. See
[`CHANGELOG-ARCHIVE.md`](CHANGELOG-ARCHIVE.md) for the complete, unabridged entry-by-entry history.

---

## [0.0.2] — 2026-08-11

Retroactive cut of everything that had accumulated under `[Unreleased]` up to this point — the
start of the microservices break-up. See [`CHANGELOG-ARCHIVE.md`](CHANGELOG-ARCHIVE.md) for the
complete, unabridged entry-by-entry history.

---

## [0.0.1] — Initial release

The original monolith. See [`CHANGELOG-ARCHIVE.md`](CHANGELOG-ARCHIVE.md) for the full entry.
