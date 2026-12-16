# Project Structure

## Module layout

```
dev-knowledge-platform/
├── common/           — shared entities, enums, exceptions, base DTOs (PagedResponse, CustomOAuth2User),
│                        the @CurrentUserId annotation; depends on Spring Data JPA (for @Entity), validation,
│                        web, security (all as annotation/type support, not full autoconfiguration)
├── infra/            — shared Spring infrastructure: event base classes, composed annotations, MDC utilities,
│                        SlugService, StorageService (MinIO)
├── gateway/          — security/JWT-filter wiring, Spring Boot entry point. Holds **zero REST
│                        controllers, zero embedded feature modules, and zero Liquibase migrations
│                        of its own** (renamed from `api` once the last controller moved out — see
│                        `docs/CHANGELOG.md`)
└── gui/              — React 18 + TypeScript + MUI frontend (Vite)
```

`content-service/`, `ecommerce-service/`, `identity-service/`, `task-service/`, `social-service/`,
and `ai-service/` are deliberately **not** in the tree above: all six are standalone Spring Boot
applications, not part of this dependency graph at all (own schema, own JWT verification, own
port; `gateway` has no Maven dependency on any of them, each extracted one at a time as a
microservices-study exercise — see their own `## content-service`/`## ecommerce-service`/
`## identity-service`/`## task-service`/`## social-service`/`## ai-service` sections further down
and root `CLAUDE.md`). All six still compile against `common`+`infra` as ordinary library
dependencies. `ai-service` was the sixth and final extraction — `gateway` now has **zero** embedded
feature modules left, closing out the microservices-extraction-plan project (see root `CLAUDE.md`'s
Long-term direction section).

`dev-utils-service/` is also not in the tree above, for a related but distinct reason: it's a
**seventh** standalone Spring Boot application, but a new one, not an eighth extraction — it was
built directly standalone from day one, never embedded in `gateway` at all (see its own `##
dev-utils-service` section further down). It's also the one standalone service with no schema, no
JWT verification, and no Liquibase changelog of any kind — see that section for the full reasoning. `infra`'s Redis cache TTL config (`CacheTtlProperties`/`CacheNames`)
was deleted outright during `ai-service`'s extraction, not moved — see that module's own section
further down for the dead-code finding.

`dev-practice-service/` is an **eighth** standalone Spring Boot application, also new rather than an
extraction — built directly standalone from day one like `dev-utils-service`, but unlike it, this
one *does* persist its own schema (`dev_practice`) and *does* verify JWTs, since its problem catalog
and per-user submission history are genuine stateful, ownership-scoped data (see its own `##
dev-practice-service` section further down).

`ai-service` depends only on `common`+`infra` now — **not** `common` ← `infra` ← `content-service`
← `ai-service` as this file used to describe, nor `gateway` → `ai-service` as it described more
recently. It used to carry a single, real, one-directional Maven dependency on `content-service`
(`ContentEmbedding`'s `@ManyToOne` FK to `ContentItem`, `ContentIngestionService.ingest(...)` taking
a live `ContentItem` parameter, and `PublicContentApi`/`PublicContentController` fronting
`content-service`'s own services) — all three were removed as part of `content-service`'s own
standalone-service extraction, well before `ai-service`'s own extraction (see that module's own
section further down): `ContentEmbedding` now carries a plain `contentItemId` column instead of
a JPA association, `ai-service`'s indexing pipeline calls a `ContentServiceClient` (HTTP, against
`content-service`'s own `/internal/content-items/**` API) instead, and
`PublicContentApi`/`PublicContentController` moved back into `content-service` outright.
`social-service` used to be a parallel sibling here too, depending only on `common`+`infra`, with
its own one-directional dependency on `identity-service` (`UserApi`'s `search`/`getPublicProfile`),
and `task-service` used to be a fourth parallel sibling with its own one-directional dependency on
`content-service` — all removed once the target module became a standalone service and could no
longer be reached in-process, before each was itself extracted in turn (see below). `gateway`
depends only on `common`+`infra` now — **zero embedded feature modules remain**, `ai-service` having
been the last one. The "only module allowed to depend on more than one feature module, reserved for
orchestration with no dependency relationship possible between the two" rule is now doubly moot in
practice — there are zero embedded feature modules left for `gateway` to depend on more than one of
— which is why `gateway` has no REST layer of its own today. `gui` is independent of the whole Java
reactor.

`ai-service` owns its own full vertical slice — entities/services *and* REST controllers, DTOs,
MapStruct mappers — rather than the earlier shape where `api` (now `gateway`) centralized every
controller/DTO/mapper regardless of which module owned the underlying entity. That centralized
shape kept these modules transport-agnostic; the vertical-slice shape trades that away
deliberately, in favor of each module being closer to an independently-deployable unit ahead of an
eventual microservices split (see `docs/CHANGELOG.md`'s `[Unreleased]` entries for the full
rationale and what moved). `content-service`, `identity-service`, `task-service`, `social-service`,
and now `ai-service` itself all own their own full vertical slice too — they just do so as
standalone apps now rather than embedded modules (see their own sections further down).

---

## common

```
common/src/main/java/com/ttg/devknowledgeplatform/common/
├── entity/
│   └── AbstractEntity.java           — audit columns (usrCreation, dteCreation, version, …); the sole entity left
│                                        here — User (+ UserRepository + UserProvider/UserRole/UserStatus) moved
│                                        out to `identity-service` once `gateway` dropped its own local User copy
│                                        and `identity-service` became the sole remaining consumer (see that
│                                        module's section below and `docs/CHANGELOG.md`)
└── exception/
    ├── ApiException.java
    ├── BusinessException.java
    ├── ErrorCode.java                — interface (getCode/getMessage/getHttpStatus); one enum per module owning
    │                                    errors implements it (CommonErrorCode here, ContentErrorCode in
    │                                    content-service, SocialErrorCode in social-service, AiErrorCode and
    │                                    ChatErrorCode in ai-service) — lets ApiException/BusinessException/
    │                                    GlobalExceptionHandler stay module-agnostic without a compile-time
    │                                    dependency back onto every feature module from common
    ├── CommonErrorCode.java          — AUTH_*/OAUTH_*/USER_*/OTP_*/VALIDATION_*/SERVER_*/RESOURCE_*/REQUEST_*/
    │                                    RATE_* codes (everything not owned by a single feature module)
    ├── RateLimitExceededException.java — stays here (not ai-service, its only thrower today) because
    │                                    GlobalExceptionHandler#handleRateLimit needs a compile-time
    │                                    @ExceptionHandler(RateLimitExceededException.class) reference, and
    │                                    GlobalExceptionHandler itself must stay in common
    ├── ResourceNotFoundException.java
    └── Validator.java                — static guard-clause utility (isTrue/isFalse/notNull/isNull/notFound);
                                           collapses the repeated if(!condition){throw ...} shape reactor-wide;
                                           see docs/CHANGELOG.md's [Unreleased] entry
```

Category/Tag/ContentItem/ContentItemTag/QuestionAnswer/Article entities and their enums
(ContentStatus/ContentType/TagStatus/QuestionDifficulty) used to live here; they moved to
`content-service` — see that module's section below and `CHANGELOG.md`. `ChatSession`/`ChatMessage`
(+ `ChatMessageRole`), `ChatProvider`, `SysParam`/`ParamKey`/`SysParamRepository`/`SysParamService`(`Impl`),
and `ConversationContext`/`ConversationTurn` used to live here too — an audit found zero real
consumers outside `ai-service` for any of them (some Javadoc cross-references had implied otherwise),
so they moved there — see that module's section below and `CHANGELOG.md`. `User`/`UserRepository`/
`UserProvider`/`UserRole`/`UserStatus` used to live here too, mapped by both `gateway` (into its own
`product.USER`) and `identity-service` (into `identity.USER`) as a shared-kernel class — moved to
`identity-service` outright once `gateway` retired its own local copy entirely (no REST controllers
ever read it back — see `gateway`'s section below) and `identity-service` became the sole consumer.
`common` no longer maps any `User`-shaped entity to anything.

---

## infra

```
infra/src/main/java/com/ttg/devknowledgeplatform/infra/
├── context/
│   └── MdcKeys.java              — MDC key constants shared across modules: TRACE_ID = "traceId",
│                                    SPAN_ID = "spanId". Only visible in log output where a module's
│                                    own logging.pattern.console renders %X{traceId}/%X{spanId} —
│                                    see tracing/ below.
├── scheduling/
│   ├── BatchJob.java             — marker interface for every @Scheduled batch job ("Find
│   │                                Implementations"); replaces ecommerce's ReconciliationJob
│   ├── AbstractBatchJob.java     — GoF Template Method: final runBatch() polls pollBatch(batchSize())
│   │                                (default 50), calls processOne(id) per id (true = acted);
│   │                                optimistic-lock conflict = skipped, other failure = failed +
│   │                                logged, never stops the batch; onBatchCompleted hook.
│   │                                @Scheduled stays on subclasses. Used by ecommerce's three
│   │                                order/refund jobs and dev-practice's StaleSubmissionSweepJob
│   ├── BatchRunSummary.java      — record(polled, processed, skipped, failed) + isNoteworthy()
│   └── AbstractGuardedUpdateProcessor.java — GoF Template Method for the per-item bean:
│                                    @Transactional process(id) = findById → isStillEligible →
│                                    apply → save. process is deliberately non-final (a CGLIB
│                                    proxy can't wrap a final method). Used by
│                                    OrderReservationExpiryProcessor/StaleSubmissionProcessor
├── polling/
│   ├── PollingTemplate.java      — @Component (explicit @Import only); blocking poll loop built on
│   │                                Resilience4j Retry's result-based retry: poll(policy, probe,
│   │                                isComplete) → PollOutcome. Probe exceptions are never retried
│   │                                (callers nest their own exception Retry). Uses the app's
│   │                                RetryRegistry bean if present, else a private one. Translates
│   │                                Resilience4j 2.1.0's interrupted-wait NPE into
│   │                                PollingInterruptedException and restores the interrupt flag.
│   │                                Used by dev-practice-service's Judge0Client.
│   ├── PollingPolicy.java        — record(name, maxAttempts, interval); validated; one name = one
│   │                                policy (a conflicting re-registration fails fast)
│   ├── PollOutcome.java          — sealed interface: Completed(value, attempts) |
│   │                                TimedOut(lastValue, attempts)
│   └── PollingInterruptedException.java — interrupted while waiting or probing
├── tracing/
│   ├── TraceContext.java         — record(traceId, spanId, sampled) implementing the W3C Trace
│   │                                Context traceparent header shape (version-traceid-spanid-flags);
│   │                                parse(String)/fresh()/withNewSpan()/toHeaderValue(); no Spring
│   │                                dependency, pure parsing/formatting logic
│   └── TraceContextFilter.java   — OncePerRequestFilter, @Component; binds a TraceContext to
│                                    MDC for every inbound request, rewrites the request's own
│                                    traceparent header to carry this app's own span (so Gateway
│                                    Server MVC's default header-forwarding proxy behavior carries
│                                    it downstream automatically — no GatewayRoutesConfig change
│                                    needed), and logs one structured access-log line
│                                    (method/path/status/latency) per request. Auto-registered in
│                                    all seven of this reactor's Spring Boot apps via component
│                                    scan — gateway ROADMAP.md item #1. Does not propagate across
│                                    an @Async boundary (MDC is thread-local) — see ai-service's own
│                                    TraceparentClientHttpRequestInterceptor and its CLAUDE.md for
│                                    the one place this matters today.
├── event/
│   ├── ApplicationEventHandler.java  — marker interface; Find Implementations = full event bus registry across modules
│   ├── EventHandler.java             — composed @EventListener + @Async("asyncEventExecutor"); enforces async on
│   │                                    every listener and pins dispatch to a dedicated pool (bulkhead vs sseStreamExecutor)
│   └── AsyncEventHandler.java        — abstract base class (Template Method); provides async dispatch via @EventHandler,
│                                        MDC TRACE_ID binding (opt-in via resolveTraceId()), timing, and exception safety;
│                                        subclasses implement doHandle(); subclasses that need DB writes declare @Transactional themselves
├── config/
│   ├── storage/{StorageConfig,StorageProperties}.java — MinioClient bean + app.storage.* properties;
│   │                                    moved here from gateway (named api at the time) alongside
│   │                                    StorageService below
│   (no cache/ package anymore — CacheNames/CacheTtlProperties were deleted outright, not moved,
│    during ai-service's standalone extraction: they backed gateway's old RedisCacheConfig, and a
│    reactor-wide grep for @Cacheable/@CacheEvict/@CachePut found zero real usages anywhere in the
│    codebase — see ai-service/CLAUDE.md's Rules section for the full dead-code finding)
│   ├── thread/{AsyncEventThreadPoolConfig,AsyncEventThreadPoolProperties}.java — the
│   │                                    asyncEventExecutor bean (app.threads.async-event.*); moved
│   │                                    here from gateway since this module's own event/ framework
│   │                                    (below) is what actually owns this pool's purpose. The
│   │                                    sseStreamExecutor pool (a separate bulkhead) no longer lives
│   │                                    in gateway either — it moved to ai-service's own
│   │                                    config/thread/ once that module went standalone.
│   └── json/JacksonConfig.java       — shared ObjectMapper customization (JavaTimeModule,
│                                        tolerant deserialization, ISO-8601 dates); moved here from
│                                        gateway once every standalone service's own
│                                        @SpringBootApplication was widened with an explicit
│                                        @ComponentScan reaching this sibling package — before that,
│                                        this bean only ever reached gateway's own (nonexistent)
│                                        REST layer, while every one of the six standalone services
│                                        silently fell back to Spring Boot's un-customized default
│                                        ObjectMapper. See the gateway section's config/ note below
│                                        for the full component-scan fix this move depended on.
├── security/
│   ├── KeycloakRealmRoleConverter.java — Converter<Jwt, Collection<GrantedAuthority>>; maps a JWT's
│   │                                    realm_access.roles claim to ROLE_*-prefixed authorities.
│   │                                    Moved here from seven near-identical per-service copies —
│   │                                    zero module-specific logic, used by all seven services now.
│   ├── KeycloakJwtAuthenticationConverter.java — Converter<Jwt, AbstractAuthenticationToken>; builds
│   │                                    a CustomOAuth2User principal straight from the verified
│   │                                    JWT's claims (sub → userUuid), zero database access. Moved
│   │                                    here from five near-identical per-service copies —
│   │                                    gateway/ecommerce-service/task-service/content-service/
│   │                                    ai-service all use this shared bean now. identity-service
│   │                                    and social-service keep their own local converter of the
│   │                                    same class name in their own security package instead (both
│   │                                    JIT-provision a real local row — identity.USER/
│   │                                    social.PROFILE — which is genuine divergent logic, not
│   │                                    duplication) — see those modules' own sections. Both of
│   │                                    those two still delegate to this shared
│   │                                    KeycloakRealmRoleConverter for the role-mapping half.
│   │                                    Requires spring-boot-starter-oauth2-resource-server on this
│   │                                    module's own pom.xml — adds nothing new to any consumer's
│   │                                    classpath, since every service already declares it itself.
│   ├── CurrentUserResolver.java      — resolveUserUuid(Principal): reads CustomOAuth2User.getUserUuid()
│   │                                    straight off the principal, zero database access. Moved
│   │                                    here from task-service/content-service/ai-service's own
│   │                                    identical copies (which differed only in method name —
│   │                                    resolveOwnerUuid/resolveAuthorUuid/resolveUserUuid — matching
│   │                                    each module's own column vocabulary); CurrentUserIdArgumentResolver
│   │                                    (below) calls this shared method. Not used by
│   │                                    social-service (resolves a real local SocialProfile numeric
│   │                                    PK via a repository lookup) or identity-service (resolves via
│   │                                    @AuthenticationPrincipal directly in the controller instead).
│   │                                    ecommerce-service had no @CurrentUserId consumer in Epic 1
│   │                                    but gained one for Epic 2's cart.
│   ├── CurrentUserIdArgumentResolver.java — resolves @CurrentUserId String-annotated controller
│   │                                    parameters via CurrentUserResolver.resolveUserUuid. Moved
│   │                                    here from four near-identical per-service copies
│   │                                    (content-service/task-service/ai-service/ecommerce-service —
│   │                                    byte-identical logic, differing only in Javadoc wording).
│   │                                    Each consuming module's own WebMvcConfig/ChatMvcConfig still
│   │                                    registers it locally via addArgumentResolvers — only the
│   │                                    resolver class itself moved. Not used by social-service (own
│   │                                    Integer-PK copy, genuinely divergent) or identity-service/
│   │                                    gateway (never had one).
│   └── JsonAuthenticationEntryPoint.java — returns a JSON 401 body instead of Spring Security's
│                                        default redirect/HTML response. Moved here from
│                                        gateway's/ai-service's byte-identical copies (the only two
│                                        services with an explicit exceptionHandling() entry point
│                                        wired up); no other change needed. The other five services
│                                        still fall back to Spring Security's own default 401
│                                        behavior for a resource server.
└── service/
    ├── SlugService.java              — toSlug(String), generateUniqueSlug(...) (two overloads: create vs
    │                                    update-excluding-self); lives here (not content-service) because it's a
    │                                    generic utility content-service's services need but gateway can't be the
    │                                    home for, since content-service cannot depend on gateway
    ├── StorageService.java (+ impl/) — MinIO upload/presigned-URL/delete; moved here from gateway
    │                                    because both `social-service` (`FriendMapper`/`MessagingMapper`)
    │                                    and `identity-service` (`UserMapper`, avatar upload) need it and
    │                                    neither can depend on the other
    ├── impl/
    │   └── SlugServiceImpl.java      — diacritic-stripping + incrementing-counter uniqueness resolution
    └── seed/
        └── CsvSeeder.java            — Template Method for flat, single-file CSV sources (read/iterate/
                                         skip-or-insert loop; subclasses supply alreadyExists()/buildEntity()/
                                         persist()); moved here from content-service once social-service's
                                         UserBlockSeeder needed it too — content-service and social-service are
                                         independent siblings that can't depend on each other, so the shared
                                         template moved to infra, which both already depend on (same reasoning
                                         as SlugService above). Used by content-service's CategorySeeder/
                                         TagSeeder and social-service's UserBlockSeeder — not by any
                                         UserSeeder: gateway's own UserSeeder was deleted outright once
                                         product.USER was dropped, and identity-service never needed one
                                         (a seeded demo account has no matching Keycloak identity, so
                                         identity.USER only ever fills via real JIT-provisioning).
        └── CsvReader.java           — code-quality-audit follow-up: the shared classpath-CSV-read
                                         step underneath CsvSeeder.seed() (now calls this internally
                                         instead of its own inline try-with-resources), and directly
                                         usable by any seeder whose per-row shape doesn't fit
                                         CsvSeeder's template — e.g. ecommerce-service's own
                                         ProductSeeder/ProductCategoryAttributeSeeder, which each
                                         used to carry a byte-identical private readCsv method
```

---

## content-service

**Standalone Spring Boot application** (own entry point, own `content` schema, own port `8085`) —
see root `CLAUDE.md`'s Long-term direction section and the `project-microservices-extraction-plan`
memory for the full 8-step extraction history (the hardest of the five microservices-study
extractions so far, since `ai-service`'s coupling to it was real, deep, and bidirectional rather
than a removable leftover).

```
content-service/src/main/java/com/ttg/devknowledgeplatform/content/
├── ContentServiceApplication.java — @SpringBootApplication + @ConfigurationPropertiesScan entry
│                                     point; no @EntityScan/@EnableJpaRepositories — this module
│                                     never touches common.entity.User/common.repository.UserRepository
├── security/
│   ├── SecurityConfig.java        — this module's own filter chain: /api/v1/public/** and
│   │                                 /internal/** permitAll, /actuator/** permitAll,
│   │                                 /api/v1/admin/** hasRole(ADMIN), everything else authenticated
│   │                                 (mirrors gateway's old three-way rule set for these same paths)
│   │   (no local KeycloakRealmRoleConverter.java/KeycloakJwtAuthenticationConverter.java
│   │    anymore — both moved to infra.security as shared beans, see infra section above;
│   │    picked up via this module's existing @ComponentScan reaching infra)
│   (no local CurrentUserResolver.java anymore — uses the shared
│    infra.security.CurrentUserResolver.resolveUserUuid(...) instead, see infra section above)
├── config/web/
│   └── WebMvcConfig.java          — registers infra's shared CurrentUserIdArgumentResolver
│                                     (assigns the resolveUserUuid result to this module's own
│                                     authorUuid vocabulary) — no local resolver class of this
│                                     module's own anymore, see infra section above
├── entity/
│   ├── Category.java              — hierarchical; parent/children self-join; seedId (nullable) for CategorySeeder idempotency
│   ├── Tag.java                   — status (TagStatus); seedId (nullable) for TagSeeder idempotency
│   ├── ContentItem.java           — base content record (type, status, title, slug, category, viewCount,
│   │                                 publishedAt, qualityScore, authorUuid); seedId (nullable) for
│   │                                 QuestionAnswerSeeder idempotency. authorUuid is a plain String
│   │                                 column (the Keycloak JWT's sub claim), never a @ManyToOne User FK
│   │                                 — see the "No local User copy" rule below
│   ├── ContentItemTag.java        — join entity for content ↔ tag
│   ├── QuestionAnswer.java        — general dev-knowledge Q&A, not only interview prep;
│   │                                 difficulty/isCommon are nullable interview-specific metadata
│   └── Article.java               — body text; backs both ContentType.ARTICLE and .BLOG_POST
│   (none of these six entities hardcode @Table(schema="product") anymore — they resolve via this
│   app's own hibernate.default_schema: content)
├── enums/
│   └── TagStatus.java             — ACTIVE, INACTIVE (only enum still local to this module — no
│                                     consumer outside it; ContentStatus/ContentType/QuestionDifficulty
│                                     moved to common's enums/ package — see that module's CLAUDE.md)
├── event/
│   └── ContentPublishedEvent.java — carries a ContentItem; currently has no publisher wired up (scaffold for a
│                                     future auto-index-on-publish flow — today indexing is admin-triggered via
│                                     ai-service's IngestionController). ai-service used to carry a listener for
│                                     this event (ContentPublishedEventListener) but it was deleted as dead code
│                                     during this module's extraction — never fired (no publisher exists),
│                                     and an in-process Spring event can't cross a service boundary anyway
├── repository/
│   ├── CategoryRepository.java / TagRepository.java / ContentItemRepository.java / ContentItemTagRepository.java
│   │   / QuestionAnswerRepository.java / ArticleRepository.java
│   └── spec/
│       └── CategorySpecification.java / TagSpecification.java / QuestionAnswerSpecification.java /
│           ArticleSpecification.java / ContentItemSpecification.java (filters directly on ContentItem
│           itself — distinct from the other three, which join through it; backs InternalContentService)
├── service/
│   ├── CategoryService.java / TagService.java / QuestionAnswerService.java / ArticleService.java — return
│   │   entities, not REST DTOs — this module's own Category/Tag/QuestionAnswer/ArticleMapper (below) do
│   │   entity→response mapping (same split as social-service's FriendService → its own FriendMapper, and
│   │   ai-service's RagQueryService → its own ChatResponse). Article/QuestionAnswerService.create()
│   │   take a String authorUuid, not an Integer authorId
│   ├── CategoryTreeNode.java      — record (Category + resolved children) returned by CategoryService.listTree();
│   │                                 this module's own CategoryMapper.toTreeNodeResponse() flattens it into CategoryTreeNodeResponse
│   ├── QuestionAnswerCommands.java / ArticleCommands.java — Create/Update input records mirroring this
│   │   module's own Create*Request/Update*Request field-for-field, without REST/validation annotations —
│   │   the controllers below translate request DTOs into these before calling the service, keeping the
│   │   service layer decoupled from the REST/JSON contract even though both now live in the same module
│   ├── seed/                      — startup data seeding; format chosen per content shape
│   │   ├── CategorySeeder.java        — data/csv/categories.csv; identity by seedId; extends infra's CsvSeeder
│   │   ├── TagSeeder.java             — data/csv/tags.csv; identity by seedId; extends infra's CsvSeeder
│   │   ├── QuestionAnswerSeeder.java  — data/question-answers/*.md (YAML front matter + markdown body);
│   │   │                                 does not extend CsvSeeder (one-file-per-record, different iteration shape)
│   │   └── DataSeedingRunner.java     — this module's own; orchestrates the three seeders above in
│   │                                     dependency order, moved here from gateway's once that app
│   │                                     could no longer import these classes across the module boundary
│   └── impl/
│       └── CategoryServiceImpl.java / TagServiceImpl.java / QuestionAnswerServiceImpl.java / ArticleServiceImpl.java
├── exception/
│   └── ContentErrorCode.java      — CATEGORY_*/TAG_*/QA_*/ARTICLE_*/CONTENT_ITEM_* codes, implements
│                                     common's ErrorCode interface
├── api/                           — admin CRUD REST layer (moved in from `gateway`, named `api` at
│                                     the time — see CHANGELOG)
│   ├── CategoryApi.java / TagApi.java / ArticleApi.java / QuestionAnswerApi.java — Article/
│   │   QuestionAnswerApi.create() take @CurrentUserId String authorUuid, not
│   │   @AuthenticationPrincipal CustomOAuth2User
│   ├── PublicContentApi.java      — /api/v1/public/**, read-only published-content browsing;
│   │                                 moved back here from ai-service — it only ever fronted this
│   │                                 module's own services, never anything ai-service-specific
│   ├── InternalContentApi.java    — /internal/content-items/**, server-to-server only (see below)
│   └── impl/                      — CategoryController / TagController / ArticleController /
│                                     QuestionAnswerController / PublicContentController /
│                                     InternalContentController
├── mapper/                        — MapStruct: CategoryMapper / TagMapper / ArticleMapper / QuestionAnswerMapper
│                                     (entity ↔ dto/*); ArticleMapper/QuestionAnswerMapper are used by this
│                                     module's own PublicContentController above
│                                     InternalContentItemMapper — ContentItem + QuestionAnswer/Article → dto/internal
├── dto/
│   ├── (flat, not nested under dto/content/): CategoryResponse/CreateCategoryRequest/
│   │   UpdateCategoryRequest, CategoryTreeNodeResponse, TagResponse/CreateTagRequest/
│   │   UpdateTagRequest, ArticleResponse/CreateArticleRequest/UpdateArticleRequest,
│   │   QuestionAnswerResponse/CreateQuestionAnswerRequest/UpdateQuestionAnswerRequest
│   └── internal/                  — InternalContentItemResponse (flattened ContentItem +
│       QuestionAnswer/Article, incl. categoryName/tagNames) / UpdateQualityScoreRequest
└── config/
    ├── InternalApiProperties.java — app.internal-api.key (shared secret for /internal/**)
    └── security/InternalApiKeyFilter.java — rejects any /internal/** request missing/mismatching
        the X-Internal-Api-Key header; this module's own SecurityConfig (above) marks /internal/**
        permitAll so this filter (not Spring Security) is what actually enforces it

content-service/src/main/java/com/ttg/devknowledgeplatform/content/database/
└── sql/
    ├── content-service.xml            — this module's own master changelog; includeAll over
    │                                     2026/0.0.2/, same shape as task-service's/social-service's
    │                                     own changelog trees. Applied via the consolidated
    │                                     services-liquibase job in docker-compose.apps.yml — this
    │                                     module has no standalone content-service-liquibase.yml
    │                                     file of its own, unlike task-service/social-service (see
    │                                     root CLAUDE.md's Migrations — Liquibase section);
    │                                     spring.liquibase.enabled stays false on app boot, same
    │                                     convention as every other standalone service
    └── 2026/0.0.2/
        └── DKP-0031__add_content_service_tables.sql — fresh snapshot of CATEGORY/TAG/CONTENT_ITEM/
            CONTENT_ITEM_TAG/QUESTION_ANSWER/ARTICLE into a new `content` schema (not a replay of
            gateway's incremental DKP-0001..0018 history); AUTHOR_UUID (VARCHAR(36)) replaces
            gateway's plain AUTHOR_ID INTEGER outright — edited in place before this changeset ever
            ran against a real database, mirroring task-service's own ownerId→ownerUuid correction

content-service/
├── Dockerfile                     — multi-stage build, port 8085, mirrors task-service's exactly
└── src/main/resources/
    ├── application.yml            — server.port 8085, hibernate.default_schema: content,
    │                                 app.internal-api.key, app.seed.enabled
    └── data/
        ├── csv/categories.csv, csv/tags.csv — moved here from gateway's own resources
        └── question-answers/*.md  — 100 files, moved here from gateway's own resources
```

The indexing/RAG orchestration layer (`ContentIndexingService`, `IndexingQualityService`,
`EmbeddingIndexService`, `IngestionApi`/`Controller`) lives in `ai-service` — see that module's section.
It used to also host `PublicContentApi`/`Controller` (the read-only public content-browsing endpoints)
and `ContentPublishedEventListener`, back when `ai-service` depended on `content-service` for `ContentItem`
and it was the one module (besides `gateway`) that could already see both. Both moved/were deleted as part
of `content-service`'s own standalone-service extraction: `PublicContentApi`/`Controller` moved
back here (see `api/` above), and `ContentPublishedEventListener` was deleted outright as dead code (its
event never had a publisher). The indexing orchestration itself stays in `ai-service` — it's that module's
own pipeline, now reaching this module over HTTP (`ContentServiceClient` → `InternalContentApi`) instead of
a live JPA entity.

**No local `User` copy** — `ArticleApi`/`QuestionAnswerApi`'s `create()` endpoints take
`@CurrentUserId String authorUuid` directly, resolved by `infra`'s shared
`security.CurrentUserIdArgumentResolver`/`CurrentUserResolver` with zero database access.
This replaced an earlier design where `ArticleController`/`QuestionAnswerController` resolved the
author via `common`'s `UserRepository.findByEmail(...).map(User::getId)` — reverted once this
module was extracted, since that lookup only ever needed "who is the caller," and `authorId`/
`authorUuid` is write-once at creation, never read back or joined through anywhere in this module
(see the `project-microservices-extraction-plan` memory's "Option C" discussion).

Why the service layer was redesigned rather than just relocated: `CategoryService`/`TagService`/
`QuestionAnswerService`/`ArticleService` used to accept and return `gateway`'s own REST DTOs directly
(`CreateCategoryRequest`, `CategoryResponse`, `PagedResponse<...>`) back when this module's REST layer still
lived there. Moving them into `content-service` as-is would have made `content-service` depend on
`gateway`'s DTOs while `gateway` depends on `content-service` — circular. Every method now takes plain
params or a content-service-owned command record and returns an entity or `Page<Entity>`, matching the
`FriendService` precedent; this module's own controllers build the command from the request DTO and its
mappers convert the returned entity back to a response DTO.

---

## social-service

Friend graph (search visibility, requests, friendships, blocking) plus chat (groups/channels, 1:1
DMs). **Now a standalone Spring Boot application, not part of the monolith** — the fourth module
pulled out, following the `ecommerce-service`/`identity-service`/`task-service` precedent (see the
`project-microservices-extraction-plan` memory for the full history).

**Extraction (done):** own `SocialServiceApplication` entry point, own `social` Postgres schema,
own JWT verification *and* its own full WebSocket/STOMP transport (`security/WebSocketConfig`/
`StompAuthChannelInterceptor` — relocated here from `gateway` in full; this is the only one of the
four extractions so far that had to bring real-time transport with it, not just REST), own port
(`8084`), own Liquibase changelog + `social-service-liquibase.yml` docker-compose file, own test
suite (relocated from `gateway`, see below). `gateway` no longer has a Maven dependency on this
module — it never called into this module's Java classes in-process to begin with (`FriendApi`/
`GroupApi`/`DmApi`/`UserApi` were already this module's own REST layer), but `gateway`'s
`WebSocketConfig`/`StompAuthChannelInterceptor`/`CurrentUserIdMessageArgumentResolver` *did* wire
this module's `GroupMessagingController`/`DmMessagingController` into a running broker — all three
were deleted from `gateway` outright once relocated here, since chat was `gateway`'s only STOMP use
case. **Not yet built:** the `gateway`-side HTTP proxy to this service — until that exists, it's
only reachable directly on its own port, same limitation `ecommerce-service`/`identity-service`/
`task-service` have.

**No coupling to `common.entity.User`, unlike `gateway`/`identity-service`** — a deliberate design
decision, not the default extraction pattern. This module genuinely needs a real local identity row
(unlike `ecommerce-service`/`task-service`'s claims-based "Option C" shape), since it searches/
lists/joins across *other* users' profile data — but instead of reusing the shared
`common.entity.User` class, it persists its own **lean, module-local** `entity.SocialProfile`
(table `social.PROFILE`) carrying only the columns this module's own code actually reads/writes
(verified by grepping real usages): `profileUuid`/`keycloakSubjectId`/`email` for JIT-provisioning
lookup, `username`/`firstName`/`lastName`/`profilePicture`/`status` for search/display, `seedId`
for the demo-data seeders — no `password`, OAuth `provider`, `role`, `emailVerified`, or `enabled`.
`role`/`provider`/`emailVerified` were also trimmed out of the public `UserInfoResponse` API shape
(previously riding along via MapStruct's auto-mapping) after confirming via `gui` grep that nothing
reads them off a friend's public profile — only off the *logged-in user's own* account dashboard,
an entirely different endpoint on `identity-service`. See `social-service/CLAUDE.md`'s "No coupling
to `common.entity.User`" rule for the full reasoning.

```
social-service/src/main/java/com/ttg/devknowledgeplatform/social/
├── SocialServiceApplication.java  — @SpringBootApplication entry point; sitting at this package
│                                     (not the shared root gateway's main class uses) keeps
│                                     content-service/ai-service/identity-service/task-service/
│                                     ecommerce-service out of this app's component scan (no Maven
│                                     dependency on any of them anyway). No @EntityScan/
│                                     @EnableJpaRepositories — this module doesn't touch
│                                     common.entity.User/common.repository.UserRepository at all;
│                                     default scanning already covers this module's own entity/
│                                     repository packages
├── security/
│   ├── SecurityConfig.java            — this app's own filter chain: everything requires auth
│   │                                     except /api/v1/users/public/** (public profile lookup),
│   │                                     the /ws/** handshake, and /actuator/**
│   ├── (no local KeycloakRealmRoleConverter.java anymore — uses the shared
│   │    infra.security.KeycloakRealmRoleConverter bean instead, see infra section above)
│   ├── KeycloakJwtAuthenticationConverter.java — kept local (one of only two in the reactor doing
│   │                                     real divergent work, identity-service's is the other):
│   │                                     JIT-provisions/refreshes this app's own local
│   │                                     SocialProfile row directly via SocialProfileRepository
│   │                                     (find by keycloakSubjectId, fallback email, write only if
│   │                                     changed) — inlined here (like the shared converter's own
│   │                                     shape used to be), not delegated (unlike identity-service's).
│   │                                     Delegates role-mapping to infra's shared
│   │                                     KeycloakRealmRoleConverter rather than duplicating it.
│   ├── CurrentUserResolver.java        — resolves the authenticated CustomOAuth2User principal's
│   │                                     UUID to this app's own local SocialProfile numeric PK
│   ├── WebSocketConfig.java            — relocated from gateway in full: registers /ws (no SockJS
│   │                                     fallback), simple broker on /topic + /queue, /app prefix,
│   │                                     wires StompAuthChannelInterceptor +
│   │                                     CurrentUserIdMessageArgumentResolver
│   └── StompAuthChannelInterceptor.java — relocated from gateway: CONNECT authenticates via this
│                                          module's own KeycloakJwtAuthenticationConverter;
│                                          SUBSCRIBE to /topic/channels/{id} authorizes via this
│                                          module's own GroupService.isChannelMember
├── config/web/
│   ├── WebMvcConfig.java               — registers CurrentUserIdArgumentResolver
│   ├── CurrentUserIdArgumentResolver.java — REST resolver, duplicated from gateway's, resolves
│   │                                     against this module's own SocialProfileRepository
│   └── CurrentUserIdMessageArgumentResolver.java — STOMP resolver, duplicated from gateway's,
│                                        same resolution target
├── entity/
│   ├── SocialProfile.java         — this module's own lean projection of a Keycloak identity —
│   │                                 see the module-level note above for the full column list and
│   │                                 why it isn't a copy of common.entity.User
│   ├── FriendRequest.java         — requester/addressee (SocialProfile), status (FriendRequestStatus)
│   ├── Friendship.java            — user1/user2 (SocialProfile), canonically ordered (user1.id < user2.id)
│   │                                 so each pair has exactly one row regardless of who sent the original request
│   ├── UserBlock.java             — blocker/blocked (SocialProfile); directional, independent of Friendship/FriendRequest
│   ├── Group.java                 — name only; maps to table MESSAGE_GROUP (GROUP is a reserved word in
│   │                                 PostgreSQL). No ownerId column — the owner is whichever GroupMember row
│   │                                 holds role = OWNER, a single source of truth instead of a duplicated ref
│   ├── GroupMember.java           — group/user (Group/SocialProfile), role (GroupMemberRole); one row per (group, user) pair
│   ├── Channel.java                — group (Group), name; unique per group, not globally. Every group member can
│   │                                 see every channel in this MVP — no private/restricted channel concept yet
│   ├── DmThread.java               — user1/user2 (SocialProfile), canonically ordered exactly like Friendship;
│   │                                 lastMessageAt (denormalized, same reasoning as ChatSession.lastActivityAt —
│   │                                 avoids a MAX(dteCreation) aggregate to render "my DMs, most recent first")
│   ├── DmMessage.java              — dmThread, sender (SocialProfile), messageType (MessageType), content + 4 nullable
│   │                                 attachment columns (attachmentObjectKey is a MinIO object key, not a URL —
│   │                                 same pattern as avatar images). content and the attachment columns are
│   │                                 independently nullable, so a message can carry text, an attachment, or both.
│   │                                 Ordered by dteCreation (inherited), not an explicit turn-index like
│   │                                 ChatMessage.turnIndex — that counter exists there to guarantee strict
│   │                                 single-writer USER/ASSISTANT alternation, which doesn't apply here
│   └── ChannelMessage.java         — same field shape as DmMessage, FKs to Channel instead of DmThread. Kept as
│                                     a separate table rather than unifying with DmMessage under one generic
│                                     "conversation" concept — mirrors keeping Friendship/UserBlock separate
│                                     rather than one generic "relationship" table (see CHANGELOG for the fork)
├── enums/
│   ├── ProfileStatus.java         — ONLINE, OFFLINE, AWAY, BUSY; SocialProfile's presence enum —
│   │                                 deliberately not a reuse of common.enums.UserStatus, since
│   │                                 this module no longer maps common.entity.User at all
│   ├── FriendRequestStatus.java   — PENDING, ACCEPTED, REJECTED, CANCELLED
│   ├── RelationshipStatus.java    — STRANGER, REQUEST_SENT, REQUEST_RECEIVED, FRIENDS, BLOCKED; computed
│   │                                 (not persisted) per profile/search-result view from the viewer's perspective
│   ├── GroupMemberRole.java       — OWNER, ADMIN, MEMBER; exactly one OWNER per group
│   └── MessageType.java           — TEXT, IMAGE, FILE; tags the primary content for rendering only — text and
│                                     an attachment may coexist on one row regardless of this value
├── repository/
│   ├── SocialProfileRepository.java  — this module's own repository over SocialProfile; the
│   │                                    replacement for common's shared UserRepository, which this
│   │                                    module no longer uses at all
│   ├── FriendRequestRepository.java  — findPendingBetween (status-scoped); existsBetween (any status, either
│   │                                    direction — FriendGraphSeeder's idempotency guard)
│   ├── FriendshipRepository.java  — findFriendUserIds() used by the service for mutual-friend-count set intersection
│   ├── UserBlockRepository.java   — existsEitherDirection (UserBlockSeeder's idempotency guard)
│   ├── GroupRepository.java       — findAllForUser (joins through GroupMember; ordered by group id — no "recent
│   │                                 activity" definition locked for groups yet, unlike DmThread's lastMessageAt)
│   ├── GroupMemberRepository.java — findByGroupAndUser/existsByGroupAndUser — the membership+role lookup behind
│   │                                 every group/channel permission check
│   ├── ChannelRepository.java     — findByGroup; existsByGroupAndName (pre-check before create)
│   ├── DmThreadRepository.java    — findByUser1AndUser2 (canonicalized pair, same convention as
│   │                                 FriendshipRepository); findAllForUser ordered by lastMessageAt DESC
│   ├── DmMessageRepository.java   — findByDmThreadOrderByDteCreationDesc, paginated
│   ├── ChannelMessageRepository.java — findByChannelOrderByDteCreationDesc, paginated
│   └── spec/
│       └── UserSpecification.java — now specified over SocialProfile, not common.entity.User; fuzzy
│                                     username/name match, exact email match, excludes any user
│                                     blocked in either direction relative to the viewer
├── event/
│   ├── FriendRequestSentEvent.java     — record; published right after a pending FriendRequest is created
│   ├── FriendRequestAcceptedEvent.java — record; published when a Friendship is created (explicit accept
│   │                                      or mutual auto-accept)
│   ├── FriendRequestSentEventListener.java     — moved in from gateway; currently just logs (seam for a
│   │                                      future in-app/email notification)
│   └── FriendRequestAcceptedEventListener.java — moved in from gateway; currently just logs
├── service/
│   ├── FriendService.java           — sendRequest, accept/reject/cancelRequest, unfriend, block/unblock,
│   │                                   getRelationshipStatus, countMutualFriends, listFriends/Incoming/Outgoing/
│   │                                   BlockedUsers, searchUsers; returns entities, not REST DTOs — this
│   │                                   module's own FriendMapper does entity→response mapping
│   ├── DmService.java               — sendMessage (lazy DmThread creation, friend-gated via
│   │                                   FriendService.getRelationshipStatus — collapses "not friends" and
│   │                                   "blocked" into the same rejection, never revealing which), listMyThreads,
│   │                                   listMessages (same not-found error whether the thread doesn't exist or
│   │                                   the caller isn't a participant)
│   ├── GroupService.java            — createGroup, addMember (open add, idempotent), removeMember (owner
│   │                                   protected; only the owner can remove an admin), leaveGroup (owner
│   │                                   blocked — no ownership-transfer story yet), changeRole (owner-only;
│   │                                   ownership itself not reassignable), createChannel, postMessage, plus
│   │                                   listMyGroups/listChannels/listMessages/isChannelMember (pure boolean
│   │                                   membership check, used by this module's own StompAuthChannelInterceptor
│   │                                   to authorize a channel-topic subscription before the broker admits it)
│   ├── MessageAttachmentInput.java  — record: objectKey/mimeType/fileName/fileSize; shared optional-attachment
│   │                                   input for both DmService.sendMessage and GroupService.postMessage
│   ├── impl/
│   │   ├── FriendServiceImpl.java   — mutual-request auto-accept; block cascades (removes friendship + pending
│   │   │                              request between the pair before recording the block); mutual invisibility
│   │   │                              (a lookup of a user who has blocked the viewer throws USER_NOT_FOUND, same
│   │   │                              as a nonexistent UUID, never a distinguishable "blocked" error)
│   │   ├── DmServiceImpl.java       — resolveOrCreateThread canonicalizes the pair then find-or-creates; updates
│   │   │                              DmThread.lastMessageAt via DateUtils.getCurrentDateTime() on every send
│   │   └── GroupServiceImpl.java    — requireManagementRole/resolveMembership are the shared permission-check
│   │                                   helpers behind every group/channel method; requireManagementRole is a
│   │                                   Java 21 exhaustive switch (no default) over GroupMemberRole, same
│   │                                   technique FriendServiceImpl.requirePending uses for FriendRequestStatus —
│   │                                   standing in for a full State-pattern class hierarchy at a scale that
│   │                                   doesn't justify one
│   └── seed/                        — sample social-graph data for the Friend Management GUI (see
│       │                              docs/SEED_DATA_AUTHORING_GUIDE.md)
│       ├── SocialProfileSeeder.java — this module's own copy of the demo-user seeder, reading this
│       │                              module's own data/csv/users.csv (duplicated from gateway's
│       │                              file, same id/seed-key values) — necessary because seed
│       │                              accounts have no real Keycloak identity to JIT-provision
│       │                              from, and this module has no access to gateway's
│       │                              resources/classpath at runtime anymore
│       ├── FriendGraphSeeder.java   — data/csv/friend-requests.csv (requesterId, addresseeId, status); an
│       │                              ACCEPTED row also inserts the matching Friendship, canonically ordered,
│       │                              mirroring FriendServiceImpl.acceptRequest's production behavior. Does
│       │                              NOT extend infra's CsvSeeder — an ACCEPTED row persists two entities,
│       │                              which doesn't fit CsvSeeder's one-entity-per-row shape
│       ├── UserBlockSeeder.java     — data/csv/user-blocks.csv (blockerId, blockedId); extends infra's CsvSeeder
│       ├── DmThreadSeeder.java      — one random lorem-ipsum DM conversation per existing Friendship row
│       └── DataSeedingRunner.java   — this module's own seeding orchestrator (ApplicationRunner,
│                                      app.seed.enabled-gated), running SocialProfileSeeder →
│                                      FriendGraphSeeder → UserBlockSeeder → DmThreadSeeder — not a
│                                      continuation of gateway's runner, which no longer references
│                                      any of these three seeders after this module's extraction
├── exception/
│   └── SocialErrorCode.java         — FRIEND_*/DM_*/GROUP_*/CHANNEL_* codes, implements common's ErrorCode
│                                       interface (moved out of common's CommonErrorCode). Renamed from
│                                       FriendErrorCode once this module grew beyond just the friend graph — one
│                                       enum per module (not per sub-domain), same shape as content-service's
│                                       ContentErrorCode holding CATEGORY_*/TAG_*/QA_*/ARTICLE_* together
├── api/                              — REST + STOMP layer (moved in from `gateway`, named `api` at
│   │                                    the time — see CHANGELOG)
│   ├── FriendApi.java / GroupApi.java / DmApi.java — REST
│   ├── GroupMessagingApi.java / DmMessagingApi.java — STOMP counterparts (send-path only; reads stay REST)
│   ├── UserApi.java                  — GET /public/{userUuid}, GET /search — a **second** `UserApi`,
│   │                                    distinct from `identity-service`'s own (same `/api/v1/users` base
│   │                                    mapping, different two methods: `updateProfile`/`uploadAvatar` live
│   │                                    there instead, on a separate standalone app now). Resolves the base
│   │                                    profile lookup directly via this module's own
│   │                                    `SocialProfileRepository` and this module's own
│   │                                    `FriendMapper.toUserInfo` (a local `UserInfoResponse`
│   │                                    DTO, duplicated from `identity-service`'s equivalent, minus
│   │                                    the `role`/`provider`/`emailVerified` fields) before applying
│   │                                    `FriendService` relationship enrichment
│   └── impl/                         — FriendController / GroupController / DmController /
│                                        GroupMessagingController / DmMessagingController / UserController
├── mapper/                           — MapStruct: FriendMapper, MessagingMapper (both abstract classes —
│                                        need an injected `infra`-owned `StorageService` for presigned avatar
│                                        URLs, and MapStruct interfaces can't hold instance fields);
│                                        `MessagingMapper` uses `FriendMapper` for SocialProfile → UserSummaryResponse
└── dto/
    ├── friend/                       — Java records: UserSummaryResponse, UserSearchResultResponse,
    │                                    FriendRequestResponse, FriendSummaryResponse, UserInfoResponse
    │                                    (the last trimmed of role/provider/emailVerified — see above)
    └── messaging/                    — GroupResponse/CreateGroupRequest, GroupMemberResponse, ChannelResponse/
                                         CreateChannelRequest, ChangeRoleRequest, ChannelMessageResponse,
                                         DmMessageResponse, DmThreadResponse, SendMessageRequest,
                                         MessageAttachmentRequest/Response, WsErrorResponse (STOMP error payload)
```

`GroupService` and `DmService` are deliberately two services, not one — they gate access differently
(open-add + role checks vs. friend-required) and share no entities, so combining them would mix two
unrelated authorization models in one class. `DmService` depends on `FriendService` as a collaborator
(reusing its relationship lookup) rather than querying `FriendshipRepository`/`UserBlockRepository`
directly, avoiding a second implementation of the canonicalization + mutual-invisibility logic.
REST layer: this module's own `GroupApi`/`GroupController` and `DmApi`/`DmController`, DTOs in
`dto/messaging/`, `MessagingMapper` — see `api/` above. No upload endpoint yet for message attachments;
`MessageAttachmentRequest.objectKey` assumes the client already has a MinIO object key from
somewhere else.

**Liquibase:** own changelog tree (`database/sql/social-service.xml` + `2026/0.0.2/*.sql`), applied
via the standalone `social-service-liquibase.yml` docker-compose file. `DKP-0029` adds
`social.PROFILE`; `DKP-0030` adds a fresh snapshot of the friend-graph + chat tables — the final
shape `gateway`'s old `DKP-0015`/`DKP-0019` reached — with every FK repointed at `social.PROFILE`
instead of `product.USER`. Those `gateway`-tree changesets are untouched (frozen, already-run
history) but now describe an orphaned table set `gateway`'s own Spring context no longer maps any
entity to.

**Test suite:** `src/test/java/.../ws/` — `AbstractStompIntegrationTest` (Testcontainers Postgres/
MinIO/Keycloak — no Redis, unlike `gateway`'s original version of this suite, since this module has
no Redis-backed bean of its own) + `DmMessagingStompIntegrationTest`, relocated from `gateway` now
that this module has its own `@SpringBootApplication` to boot them against.

**Compiles cleanly** (full reactor including the extraction changes; needs `JAVA_HOME` pointed at a
JDK 21 install) but hasn't been run against a real Postgres yet — same unverified-at-runtime caveat
as `ecommerce-service`/`identity-service`/`task-service`.

---

## ai-service

RAG pipeline (embedding, vector search, LLM generation via LangChain4j), the RAG-chat REST feature,
and the content-indexing orchestration layer. **Now a standalone Spring Boot application, not part
of the monolith** — the sixth and final module pulled out, following the
`ecommerce-service`/`identity-service`/`task-service`/`social-service`/`content-service` precedent
(see the `project-microservices-extraction-plan` memory for the full history of all six). `gateway`
has **zero** embedded feature modules remaining after this extraction. Concretely: its own
`AiServiceApplication` entry point (`@SpringBootApplication` + `@ConfigurationPropertiesScan` +
`@EnableAsync`, no `@EntityScan`/`@EnableJpaRepositories` — this module never touches
`common.entity.User`), its own `ai` Postgres schema (same `dev-premier` database, its own
`hibernate.default_schema: ai`), its own port (`8086`), and its own Liquibase changelog
(`database/sql/ai-service.xml` + `DKP-0032`, a fresh snapshot of `CONTENT_EMBEDDING`/`CHAT_SESSION`/
`CHAT_MESSAGE`/`SYS_PARAM`/`PIPELINE_METRICS`, not a replay of `gateway`'s incremental history — same
convention every other standalone service's changelog already follows). Unlike `content-service`'s
extraction, this one needed no HTTP rewrite of its own — `ai-service` already had zero Maven
dependency on `content-service` going into this extraction (severed during *that* module's own
extraction, not this one); the work here was giving `ai-service` its own app shell/security/schema
and severing `gateway`'s Maven dependency on `ai-service`, plus relocating the runtime
infrastructure `ai-service`'s own controllers/services actually use (`sseStreamExecutor`, the
Bucket4j Redis connection) out of `gateway`. Its own `Dockerfile` and
`docker-compose.apps.yml`/`ai-service-liquibase.yml` wiring are in place now
(port `8086`); `gateway`-side HTTP proxying for end-user traffic to this service is not built yet,
same as every other standalone service in this reactor.

```
ai-service/src/main/java/com/ttg/devknowledgeplatform/ai/
├── AiServiceApplication.java  — @SpringBootApplication + @ConfigurationPropertiesScan (required —
│                                 this module no longer rides on gateway's scan) + @EnableAsync;
│                                 no @EntityScan/@EnableJpaRepositories (no common.entity.User usage)
├── security/                  — this app's own filter chain (mirrors content-service's/
│   │                             task-service's exactly): SecurityConfig (@EnableWebSecurity +
│   │                             @EnableMethodSecurity — needed here since IngestionApi is the only
│   │                             @PreAuthorize("hasRole('ADMIN')") method left in the whole reactor;
│   │                             rules: /actuator/** permitAll, /api/v1/admin/** hasRole(ADMIN),
│   │                             everything else authenticated). No local KeycloakRealmRoleConverter/
│   │                             KeycloakJwtAuthenticationConverter classes anymore — both are
│   │                             shared infra.security beans now (builds CustomOAuth2User straight
│   │                             from JWT claims — sub → userUuid, no DB read/write at all — see
│   │                             infra section above). No local CurrentUserResolver either — uses
│   │                             infra.security.CurrentUserResolver.resolveUserUuid(...). No local
│   │                             JsonAuthenticationEntryPoint either — also a shared infra.security
│   │                             bean now (byte-identical to gateway's own former copy). No CorsConfig here anymore (used to
│   │                             be narrowed to just /api/v1/chat/stream, then deleted outright
│   │                             once gateway's own ChatStreamProxyController landed) — every
│   │                             request this module receives now comes from another server, not
│   │                             a browser, so SecurityConfig dropped its .cors(...) wiring too
├── api/                       — REST layer, moved in from `gateway` (named `api` at the time —
│   │                             content+AI orchestration and the self-contained chat feature are
│   │                             both owned here now — see ai-service/CLAUDE.md for why the old
│   │                             "stays in gateway" rule no longer applies to this specific module pairing)
│   ├── ChatApi.java           — /api/v1/chat: chat(), chatStream() (SSE), listSessions(), getSessionHistory()
│   ├── IngestionApi.java      — /api/v1/admin/indexing: index(), indexAll(), deleteIndex(), refreshCorpus(); class-level @PreAuthorize("hasRole('ADMIN')")
│   ├── EmbeddingIndexApi.java — /api/v1/admin/embeddings: list() — paged, filterable content+embedding-stats view
│   ├── PipelineMetricsApi.java — /api/v1/admin/pipeline-metrics: getSummary(MetricsPeriod)
│   └── impl/
│       ├── ChatController.java            — orchestrates RagQueryService + ChatSessionService + SseStreamTemplate; history entity→DTO via ChatHistoryMapper
│       ├── IngestionController.java       — delegates to ContentIndexingService + CorpusStatisticsService
│       ├── EmbeddingIndexController.java  — delegates to EmbeddingIndexService
│       └── PipelineMetricsController.java — delegates to PipelineMetricsSummaryService
│   (PublicContentApi/PublicContentController used to live here — moved back to content-service in
│   that module's extraction step 5; see content-service's own api/ section above)
├── config/
│   ├── sse/
│   │   ├── SseStreamTemplate.java  — reusable SSE-endpoint helper; owns SSE_TIMEOUT_MS (60_000L) —
│   │   │                             this module's own config/web/ChatMvcConfig.configureAsyncSupport
│   │   │                             reads this constant locally now (gateway's WebMvcConfig, the old
│   │   │                             reader, was deleted outright once this module went standalone)
│   │   └── SseEmitterWriter.java   — guards every SSE write: disconnect check, IOException handling, double-complete guard
│   ├── chat/
│   │   ├── ChatSessionProperties.java — @ConfigurationProperties at app.chat.session.*; ttlHours,
│   │   │                                 summaryThresholdPairs, summaryTriggerIntervalPairs, summaryRecentWindowPairs
│   │   ├── ChatRateLimiter.java        — per-user Bucket4j token bucket (Redis-backed via
│   │   │                                 LettuceBasedProxyManager), moved in from gateway alongside
│   │   │                                 ChatController — co-locates rate limiting with the endpoint
│   │   │                                 it protects
│   │   └── RateLimitProperties.java    — @ConfigurationProperties at app.ai.rate-limit; requestsPerMinute
│   │                                     (10), requestsPerHour (100), bucketExpiration (PT2H)
│   ├── web/
│   │   ├── ChatRateLimitInterceptor.java     — HandlerInterceptor; consumes one ChatRateLimiter token
│   │   │                                        per POST /api/v1/chat/** request
│   │   └── ChatMvcConfig.java                 — this module's own WebMvcConfigurer bean, registers
│   │                                            ChatRateLimitInterceptor (addInterceptors) AND
│   │                                            infra's shared CurrentUserIdArgumentResolver
│   │                                            (addArgumentResolvers — a local copy of this class
│   │                                            existed briefly after this module's standalone
│   │                                            extraction, then moved to infra.security once
│   │                                            byte-identical to content-service's/task-service's
│   │                                            own copies) — Spring composes every WebMvcConfigurer
│   │                                            in the context automatically, so this module doesn't
│   │                                            need any gateway-hosted WebMvcConfig to register
│   │                                            either on its behalf (gateway has none left at all)
│   ├── thread/
│   │   ├── ThreadPoolProperties.java — @ConfigurationProperties at app.threads.*; sseExecutor:
│   │   │                                corePoolSize (10), maxPoolSize (50), queueCapacity (100),
│   │   │                                awaitTerminationSeconds (30); moved here **verbatim** from
│   │   │                                gateway's now-deleted config/thread/ThreadPoolProperties
│   │   └── ThreadPoolConfig.java      — Factory Method: creates sseStreamExecutor (SSE/MVC async
│   │                                     dispatch), registered with ExecutorServiceMetrics
│   │                                     (Micrometer Decorator); moved here **verbatim** from
│   │                                     gateway's now-deleted config/thread/ThreadPoolConfig — no
│   │                                     behavioral change, ChatController/SseStreamTemplate already
│   │                                     lived here
│   ├── RedisConfig.java       — this module's own Redis wiring, moved in from gateway's
│   │                             RedisCacheConfig. Only the bucket4jRedisConnection bean
│   │                             (StatefulRedisConnection<String,byte[]> for ChatRateLimiter's
│   │                             binary bucket state) made the move — RedisCacheConfig's other two
│   │                             beans (cacheManager, baseRedisCacheConfiguration — the
│   │                             @EnableCaching machinery) were found to have zero
│   │                             @Cacheable/@CacheEvict/@CachePut consumers anywhere in the reactor
│   │                             during this extraction, so they were deleted outright rather than
│   │                             moved (see the dead-code bullet in ai-service/CLAUDE.md's Rules
│   │                             section) — infra's CacheTtlProperties/CacheNames, which backed
│   │                             those two beans, were deleted in the same pass, now fully orphaned
│   ├── AiServiceConfig.java   — builds Map<String,ChatLanguageModel> + Map<String,StreamingChatLanguageModel>,
│   │                             one entry per ChatModelsConfig.ChatModelProfile (OpenAI or Anthropic builder
│   │                             depending on provider), keyed by profile id; injects OkHttpProperties for timeout
│   ├── ModelConfig.java       — @ConfigurationProperties at app.ai.embedding-model.* (embedding settings only)
│   │                             fields: apiKey, model, dimensions
│   ├── ChatModelsConfig.java  — @ConfigurationProperties at app.ai.chat-models.*
│   │                             fields: defaultModel, profiles (List<ChatModelProfile>: id, provider,
│   │                             apiKey, maxTokens, temperature, maxRetries) — each profile self-contained;
│   │                             the profile list is the request-time allow-list for ChatRequest.chatModel
│   ├── OkHttpProperties.java  — @ConfigurationProperties at app.ai.okhttp.*; timeout (default 60s); passed to LangChain4j builders
│   ├── IndexingConfig.java    — @ConfigurationProperties at app.ai.indexing.*
│   │                             fields: chunkSize, chunkOverlap, centroidRefreshInterval, indexingCoherenceThreshold
│   ├── RetrievalConfig.java   — @ConfigurationProperties at app.ai.retrieval.*
│   │                             fields: topK, similarityThreshold, oversampleFactor, mmrLambda, outlierGapThreshold
│   ├── GuardConfig.java       — @ConfigurationProperties at app.ai.guards.*
│   ├── MonitoringConfig.java  — @ConfigurationProperties at app.ai.monitoring.*;
│   │                             slowRequestThresholdMs (default 5000), highCostThresholdUsd (default 0.01); 0 = disabled
│   │                             fields: anomaly thresholds, evidence thresholds, answer thresholds,
│   │                             conversationTopicShiftThreshold, outOfScopeAnswer, evidenceInsufficientAnswer,
│   │                             injectionDetection (nested: maxQueryLength, patterns, prototypes,
│   │                             similarityThreshold, rejectionMessage)
│   ├── PricingConfig.java     — @ConfigurationProperties at app.ai.pricing.*
│   │                             fields: embeddingCostPerToken (flat), chatModels (Map<String,ChatModelPricing>
│   │                             keyed by chat model id: inputCostPerToken, outputCostPerToken);
│   │                             consumed by PipelineCompletedEventListener#computeEstimatedCost();
│   │                             update whenever a profile is added to ChatModelsConfig or a provider's rates change
│   ├── LabelsConfig.java      — @ConfigurationProperties at app.ai.labels.*
│   │                             fields: contextSummaryLabel, contextFollowUpLabel, historySummaryLabel,
│   │                             historySummaryAck, compressionPreviousSummaryLabel, compressionTurnsLabel
│   ├── LoadedPrompts.java     — record holding 6 prompt strings loaded from classpath at startup
│   ├── PromptsLoader.java     — @Configuration that reads prompts/*.txt and produces LoadedPrompts bean
│   └── ContentServiceClientProperties.java — @ConfigurationProperties at app.content-service.*;
│                                 fields: baseUrl, internalApiKey (must match content-service's own
│                                 app.internal-api.key) — consumed by ContentServiceClientImpl
├── converter/
│   ├── FloatArrayToVectorConverter.java  — JPA AttributeConverter for pgvector column type;
│   │                                        any field using it also needs @JdbcType(PgVectorJdbcType.class)
│   │                                        (see ContentEmbedding.embedding) or writes fail — a plain
│   │                                        varchar-typed bind doesn't implicitly cast to vector, and
│   │                                        @JdbcTypeCode(SqlTypes.OTHER) does NOT work as a substitute
│   │                                        (resolves to VarbinaryJdbcType for this Hibernate+PG combo)
│   └── PgVectorJdbcType.java             — custom JdbcType binding via setObject(index, value, Types.OTHER);
│                                            required companion to FloatArrayToVectorConverter, see its javadoc
├── dto/
│   ├── AnswerQualityVerdict.java          — record: boolean drifted, float contextSimilarity, float querySimilarity; skipped() sentinel
│   ├── EmbedResult.java                   — record: float[] vector + int tokenCount; return type of EmbeddingService.embed()
│   ├── MetricsPeriod.java                 — enum: LAST_24H / LAST_7_DAYS / LAST_30_DAYS; each holds Duration getLookback()
│   ├── PipelineMetricsSummary.java        — record: aggregated cost/latency response; nested TokenUsageSummary record
│   ├── PipelineMetricsSummaryProjection.java — Spring Data JPA interface projection for native aggregate query
│   ├── EmbeddingStatsProjection.java      — interface projection: contentItemId, chunkCount, totalTokens, modelName, lastIndexedAt;
│   │                                        returned by ContentEmbeddingRepository.findStatsByContentItemIds for admin embedding list
│   ├── RagAnswer.java                     — answer text + List<RagSource>
│   ├── RagSource.java                     — contentItemId, sourceType, title, chunkText, similarity
│   ├── ScoredChunk.java                   — record: ContentEmbedding + float score (post-scoring candidates)
│   ├── StageSpan.java                     — record: stage name, durationMs, aborted flag; one per pipeline stage per request
│   ├── ConversationContext.java           — rolling summary + recent verbatim turns; primary RAG context type;
│   │                                        moved in from common — audit found zero real consumers outside this module
│   ├── ConversationTurn.java              — role (ChatMessageRole) + content record for a single message; moved in
│   │                                        from common alongside ConversationContext, same reason
│   ├── admin/
│   │   └── EmbeddingIndexItemResponse.java — @Builder DTO: contentItemId, title, contentType, contentStatus,
│   │                                          qualityScore, chunkCount, totalTokens, modelName, lastIndexedAt, indexed
│   ├── client/
│   │   └── ContentItemDto.java             — this module's own deserialized copy of content-service's
│   │                                          InternalContentItemResponse JSON shape (duplicated, not shared —
│   │                                          same "duplicate a cross-service DTO rather than share it"
│   │                                          convention identity-service's/social-service's own local
│   │                                          KeycloakJwtAuthenticationConverter still follows, even
│   │                                          though the claims-only variant is a shared infra bean now);
│   │                                          returned by ContentServiceClient
│   └── chat/
│       ├── ChatRequest.java              — record: question, sessionId, sourceTypes, categoryId, tags, chatModel
│       ├── ChatResponse.java             — record: answer, List<RagSource>, sessionId; from(RagAnswer, sessionId)
│       ├── ChatSessionHistoryDto.java    — record: sessionId, List<MessageDto>; nested MessageDto(role, content, turnIndex)
│       └── ChatSessionSummaryDto.java    — record: sessionId, title, lastActivityAt, messageCount
├── enums/
│   ├── ChatMessageRole.java   — USER, ASSISTANT; moved in from common alongside ChatMessage/ConversationTurn
│   ├── ChatProvider.java      — OPENAI, ANTHROPIC; selects LangChain4j builder family per chat model profile;
│   │                            moved in from common — only AiServiceConfig/ChatModelsConfig ever used it
│   └── ParamKey.java          — typed keys for SYS_PARAM.NAME; renaming a constant requires a DB migration;
│                                includes PROMPT_INJECTION_PROTOTYPE_EMBEDDINGS (fingerprinted vector-list cache
│                                for PromptGuardStage below); moved in from common alongside SysParam/SysParamService
├── event/                                     — ContentPublishedEventListener used to live here (moved in
│                                                 from gateway) but was deleted as dead code in content-service's
│                                                 extraction step 5 — its event never had a publisher wired up
│   ├── PipelineCompletedEvent.java         — record event published by RagQueryServiceImpl after each pipeline execution;
│   │                                        carries RagPipelineContext + AnswerQualityVerdict
│   └── PipelineCompletedEventListener.java — extends AsyncEventHandler<PipelineCompletedEvent>; @Transactional;
│                                            maps event → PipelineMetrics entity; resolveTraceId() binds MDC for logging
├── entity/
│   ├── ContentEmbedding.java         — embedding vector (1536-dim), chunkText, sourceType,
│   │                                    chunkIndex, modelName, tokenCount, contentItemId (plain
│   │                                    column, not a @ManyToOne FK — ContentItem lives in
│   │                                    content-service's own database, a genuinely separate
│   │                                    process/schema now; see root CLAUDE.md's Long-term direction),
│   │                                    metadata (JSONB: categoryId, categoryName, tagIds, tagNames)
│   ├── PipelineMetrics.java          — append-only analytics entity (no AbstractEntity); columns: traceId, createdAt,
│   │                                    abortedAt, candidateCount, afterScoringCount, selectedCount,
│   │                                    evidenceMeanScore, effectiveSimThreshold, answerContextSim, answerQuerySim, answerDrifted;
│   │                                    latency: contextualizationMs, embeddingMs, retrievalMs, llmGenerationMs, totalPipelineMs;
│   │                                    tokens: contextualizationInputTokens, contextualizationOutputTokens, embeddingTokens,
│   │                                    qualityEmbeddingTokens, generationInputTokens, generationOutputTokens, estimatedCostUsd;
│   │                                    attribution: userUuid (plain String column, no FK — claims-based, mirroring
│   │                                    task-service's ownerUuid/content-service's authorUuid; renamed from userId:
│   │                                    Integer during this module's standalone extraction, USER_ID → USER_UUID in
│   │                                    DKP-0032 — analytics rows must survive user deletion regardless),
│   │                                    chatModel (id of the resolved chat model profile; NULL pre-DKP-0012 rows)
│   ├── ChatSession.java              — userUuid (plain String column, renamed from userId: Integer during this
│   │                                    module's standalone extraction, same claims-based reasoning as PipelineMetrics
│   │                                    above), title, lastActivityAt, summary (TEXT); parent of ChatMessage rows;
│   │                                    moved in from common — its repository (below) already lived here
│   ├── ChatMessage.java              — role (ChatMessageRole), content, turnIndex; child of ChatSession; moved in
│   │                                    from common alongside ChatSession
│   └── SysParam.java                 — @Entity for SYS_PARAM; fields: name (ParamKey), value (TEXT), computedAt;
│                                        moved in from common — audit found zero real consumers outside this module
├── exception/
│   ├── RagQueryException.java
│   ├── AiErrorCode.java              — AI_* codes, implements common's ErrorCode interface (moved out of
│   │                                    common's CommonErrorCode)
│   └── ChatErrorCode.java            — CHAT_* codes (CHAT_SESSION_NOT_FOUND), owned by ChatSessionServiceImpl;
│                                        implements common's ErrorCode interface, same pattern as AiErrorCode
├── mapper/
│   └── ChatHistoryMapper.java        — MapStruct: ChatMessage → ChatSessionHistoryDto.MessageDto (role as enum name)
├── pipeline/                         — Pipes-and-Filters RAG pipeline (Pipes-and-Filters pattern)
│   ├── RagPipelineContext.java       — mutable per-request carrier: inputs, stage outputs, abort state;
│   │                                    trace: traceId (UUID), spans (List<StageSpan>), elapsedMs();
│   │                                    cost/latency: llmGenerationMs, contextualizationInput/OutputTokens,
│   │                                    embeddingTokens, qualityEmbeddingTokens, generationInput/OutputTokens;
│   │                                    attribution: userUuid (nullable String, renamed from userId: Integer)
│   ├── RagPipelineStage.java         — @FunctionalInterface: process(ctx) + default execute(ctx) (Template Method: times process + records span)
│   ├── RagPipelineRunner.java        — assembles ordered stages, stops on abort; emits PIPELINE_TRACE log after every run
│   ├── VectorUtils.java              — package-private: dotProduct, toVectorString
│   ├── PromptGuardStage.java         — FIRST stage: user-input injection guard (length + lexical + semantic similarity); runs before any LLM call;
│   │                                   caches prototype embeddings in SYS_PARAM (via SysParamService) keyed by a SHA-256
│   │                                   fingerprint of the embedding model + prototype list, so restarts skip re-embedding
│   │                                   until either config value actually changes
│   ├── ContextualizationStage.java   — LLM enrichment: resolves pronouns → STANDALONE (for embedding) + CONTEXT/TASK/CONSTRAINTS/OUTPUT_FORMAT (for generation)
│   ├── EmbeddingStage.java           — OpenAI embed of contextualized question
│   ├── QueryAnomalyStage.java        — cosine similarity vs L2-normalised corpus centroid; hard abort or soft threshold raise
│   ├── RetrievalStage.java           — pgvector ANN search + eager-load; always oversamples topK×oversampleFactor
│   ├── ScoringStage.java             — AND-compose filter predicates from RagFilter + dot-product + threshold (effectiveSimilarityThreshold takes precedence); aborts if empty
│   ├── RetrievalAnomalyStage.java    — largest-gap pruning of scored chunks; removes relative outliers before MMR
│   ├── MmrStage.java                 — greedy MMR selection of topK from scored chunks; handles diversity
│   ├── InjectionPatternMatcher.java  — shared case-insensitive injection-phrase matcher (patterns lowercased once at startup); used by PromptGuardStage and RetrievedContentGuardStage
│   ├── RetrievedContentGuardStage.java — pre-MMR corpus data-channel guard: lexical scan of scoredChunks; removes infected chunks so MMR fills every topK slot from safe candidates
│   ├── EvidenceQualityStage.java     — post-MMR hallucination guard: mean score + min chunk count; aborts if either fails
│   └── MessageBuildingStage.java     — assembles List<ChatMessage> + List<RagSource>
├── filter/                           — dynamic post-retrieval filter package
│   └── RagFilter.java                — Java 21 record: sourceTypes, tags, categoryId
├── repository/
│   ├── ContentEmbeddingRepository.java   — findTopSimilarIds (pgvector <=>), findAllById (plain
│   │                                       JpaRepository method now — no eager join needed since
│   │                                       contentItemId is a plain column), findDistinctContentItemIds
│   │                                       (backs EmbeddingIndexServiceImpl's indexed filter, see below),
│   │                                       findStatsByContentItemIds(List<Integer>) → List<EmbeddingStatsProjection>
│   │                                       (JPQL: COUNT/SUM/MAX grouped by content item ID),
│   │                                       computeGlobalCentroid(), computeCentroidBySourceType(String) —
│   │                                       its 3 native queries' hardcoded product.content_embedding
│   │                                       table prefix was fixed to ai.content_embedding during this
│   │                                       module's standalone extraction (a plain @Table(schema=...)
│   │                                       removal doesn't touch a hand-written native query's own
│   │                                       schema-qualified table name)
│   ├── PipelineMetricsRepository.java    — JpaRepository<PipelineMetrics, Integer>; append-only analytics writes;
│   │                                        fetchSummary(Instant) — native query using percentile_cont WITHIN GROUP;
│   │                                        its hardcoded product.PIPELINE_METRICS table prefix was fixed to
│   │                                        ai.PIPELINE_METRICS during this module's standalone extraction, same
│   │                                        reasoning as ContentEmbeddingRepository above
│   ├── ChatSessionRepository.java        — findByIdAndUserUuid (ownership check, renamed from
│   │                                        findByIdAndUserId during this module's standalone
│   │                                        extraction), findSessionSummariesByUserUuid (renamed from
│   │                                        findSessionSummariesByUserId; JPQL "new" projection into
│   │                                        ChatSessionSummaryDto, COUNT(m) join)
│   ├── ChatMessageRepository.java        — findByChatSession_IdOrderByTurnIndexAsc/Desc, findMaxTurnIndexBySessionId
│   └── SysParamRepository.java           — JpaRepository<SysParam, Integer>; findByName(ParamKey); moved in
│                                            from common — audit found zero real consumers outside this module
└── service/
    ├── ContentIngestionService.java             — chunks text + stores embeddings; ingest() takes
    │                                               Integer contentItemId, ContentType sourceType
    │                                               (not a live ContentItem — see entity/ above)
    ├── ContentServiceClient.java                 — interface: getById/listByStatus/list/updateQualityScore
    │                                               against content-service's /internal/content-items/**
    │                                               API; replaces the direct ContentItemRepository/
    │                                               QuestionAnswerRepository/ArticleRepository injections
    │                                               ContentIndexingServiceImpl/EmbeddingIndexServiceImpl
    │                                               used before the content-service extraction's step 4
    ├── SysParamService.java                     — interface: getValue(ParamKey), upsert(ParamKey, String);
    │                                               string-in/string-out, no opinion on value encoding; moved in
    │                                               from common — its only two callers (CorpusStatisticsServiceImpl,
    │                                               PromptGuardStage below) were always in this module
    ├── ConversationSummarisationService.java    — compresses old turns into a rolling summary (LLM)
    ├── CorpusStatisticsService.java             — interface: getCentroidFor(RagFilter), refresh(); in ai-service so stages can inject it
    ├── EmbeddingService.java                    — wraps OpenAI embedding API; embed() returns EmbedResult
    ├── AnswerQualityService.java                — post-generation drift detection: answer vs context centroid + answer vs query
    ├── ChatModelResolver.java                   — interface: resolveBlocking(modelId), resolveStreaming(modelId),
    │                                               resolveModelId(modelId); null modelId falls back to ChatModelsConfig.defaultModel;
    │                                               throws BusinessException(AiErrorCode.AI_MODEL_UNSUPPORTED) for an unconfigured id
    ├── ConversationTopicGuardService.java       — pre-pipeline topic shift guard: embeds question + history fingerprint; strips recent turns on shift
    ├── PipelineMetricsSummaryService.java       — interface: getSummary(MetricsPeriod); returns PipelineMetricsSummary
    ├── RagQueryService.java                     — interface: query() + queryStream();
    │                                               primary overloads accept ConversationContext + RagFilter + userUuid + chatModel
    │                                               (renamed from userId: Integer during this module's standalone extraction)
    ├── RagStreamHandler.java                    — SSE callback interface
    ├── ChatSessionService.java                  — interface: getOrCreateSessionId, getRecentTurns, getConversationContext,
    │                                               addTurn, listSessions, getHistory (session lifecycle + rolling summarisation)
    ├── ContentIndexingService.java               — interface: index/indexAll/reindex/deleteIndex a ContentItem into the RAG store
    ├── IndexingQualityService.java               — interface: assess(contentItemId, contentType) → QualityVerdict
    │                                                (centroid-distance quality check at indexing time)
    ├── QualityVerdict.java                       — record: lowQuality, score; pass()/flag()/skipped() factories
    ├── EmbeddingIndexService.java                — interface: list() — paged content items + embedding stats for admin UI
    └── impl/
        ├── AnswerQualityServiceImpl.java             — embeds answer; computes normalised context centroid from selectedChunks;
        │                                               evaluates contextSimilarity + querySimilarity; logs WARN on drift
        ├── ChatModelResolverImpl.java                 — looks up Map<String,ChatLanguageModel> / Map<String,StreamingChatLanguageModel>
        │                                                (built by AiServiceConfig) by resolved model id
        ├── ConversationSummarisationServiceImpl.java — ChatLanguageModel-backed summarisation
        ├── ConversationTopicGuardServiceImpl.java    — embedBatch(question + historyFingerprint); strips recentTurns on shift
        ├── PipelineMetricsSummaryServiceImpl.java    — @Transactional(readOnly=true); calls fetchSummary(); maps projection to record
        ├── RagQueryServiceImpl.java                  — thin orchestrator: resolve chat model (before any pipeline work) →
        │                                                topicGuard → pipeline → recordPipelineMetrics() (6 Micrometer instruments)
        │                                                → LLM call + timing + token capture → assessAnswerQuality()
        │                                                → publishEvent(PipelineCompletedEvent)
        ├── ChatSessionServiceImpl.java                — lazy session-expiry enforcement (24h TTL); addTurn() safe from
        │                                                background threads; rolling summarisation via ChatSessionProperties triggers
        ├── ContentServiceClientImpl.java               — RestClient-backed; base-url + shared
        │                                                 X-Internal-Api-Key from ContentServiceClientProperties,
        │                                                 plus TraceparentClientHttpRequestInterceptor
        │                                                 registered via .requestInterceptor(...)
        ├── TraceparentClientHttpRequestInterceptor.java — stamps traceparent per-call from the
        │                                                 current thread's MDC (infra's TraceContext);
        │                                                 falls back to a fresh, disconnected trace on
        │                                                 the async indexing pipeline's own worker
        │                                                 thread, where MDC doesn't propagate — known,
        │                                                 documented gap, not solved here
        ├── ContentIndexingServiceImpl.java            — resolves question/article text from ContentServiceClient's
        │                                                flattened ContentItemDto → ContentIngestionService.ingest();
        │                                                also runs IndexingQualityService and persists the quality
        │                                                score back via ContentServiceClient.updateQualityScore
        ├── IndexingQualityServiceImpl.java             — mean cosine similarity of chunk embeddings vs corpus centroid
        │                                                (CorpusStatisticsService), compared against IndexingConfig threshold
        ├── EmbeddingIndexServiceImpl.java              — two-query pattern: ContentServiceClient.list() (HTTP) +
        │                                                 batch stats query; `indexed` filter reads this module's own
        │                                                 embedded-id set first (findDistinctContentItemIds), then
        │                                                 passes it as ids=/excludeIds= to content-service's query
        │                                                 (a cross-service EXISTS join is no longer possible)
        ├── CorpusStatisticsServiceImpl.java            — moved in from `gateway` (was left behind when the rest of the
        │                                                  indexing/RAG orchestration layer moved here — pure oversight, it
        │                                                  had zero gateway-specific dependencies even before this move);
        │                                                  @PostConstruct loads centroids from SYS_PARAM; @Scheduled refresh
        │                                                  recomputes via SQL avg(embedding); volatile float[] cache;
        │                                                  persistence delegated to this module's own SysParamService
        └── SysParamServiceImpl.java                    — find-or-create-and-save upsert pattern; moved in from common
                                                           alongside SysParamService/SysParamRepository/SysParam
```

---

## task-service

Personal task/project management (MVP, built in phases — see `docs/CHANGELOG.md`). Single-user for
now: every `Project`/`Task` has an `ownerUuid`, no shared membership yet. **Now a standalone Spring
Boot application, not part of the monolith** — the third module pulled out, following the
`ecommerce-service`/`identity-service` precedent (see the `project-microservices-extraction-plan`
memory for the full history).

**Extraction (done):** own `TaskServiceApplication` entry point, own `task` Postgres schema
(separate from the monolith's `product` schema), own JWT verification (`security/` — verifies
tokens issued by Keycloak, never issues its own), own port (`8083`), own Liquibase changelog +
`task-service-liquibase.yml` docker-compose file. `gateway` no longer has a Maven dependency on
this module — it never called into task-service's Java classes in-process to begin with
(`ProjectApi`/`TaskApi` were already this module's own REST layer, just riding on `gateway`'s
Spring context via the Maven dependency), so this was a pure `pom.xml` removal, no rewritten call
sites. **Not yet built:** the `gateway`-side HTTP proxy to this service — until that exists, it's
only reachable directly on its own port, same limitation `ecommerce-service`/`identity-service`
have.

**No local `User` copy, unlike `gateway`/`identity-service`** (see below) — mirroring
`ecommerce-service`'s "Option C" shape, just for a different concrete reason: `Project.ownerUuid`/
`Task.ownerUuid` are plain columns compared directly against the caller's verified JWT `sub` claim,
never a `@ManyToOne User` foreign key. Every ownership check this module does only ever answers "is
this row's owner the caller," never "show me someone else's profile" — so there's no cross-service
`User` duplication to justify, no `@EntityScan`/`@EnableJpaRepositories` widening onto
`common.entity`/`common.repository`, and no database access at all in the current-user resolution
path. (An earlier revision of this module briefly gave it its own JIT-provisioned `task.USER` table
plus both annotations, on the assumption that a real relational owner reference meant it needed a
real local `User` row — reverted once that distinction became clear; see
`task-service/CLAUDE.md`'s "No local `User` copy" rule.)

```
task-service/src/main/java/com/ttg/devknowledgeplatform/task/
├── TaskServiceApplication.java        — @SpringBootApplication entry point; sitting at this package
│                                        (not the shared root gateway's main class uses) keeps
│                                        content-service/social-service/ai-service/identity-service
│                                        out of this app's component scan (no Maven dependency on any
│                                        of them anyway). No @EntityScan/@EnableJpaRepositories —
│                                        this module doesn't touch common.entity.User/
│                                        common.repository.UserRepository at all; default scanning
│                                        already covers this module's own entity/repository packages
├── security/
│   ├── SecurityConfig.java            — this app's own filter chain (everything requires auth
│   │                                     except `/actuator/**` — no public/admin surface, single-
│   │                                     user personal task tracker); pure OAuth2 resource server,
│   │                                     verifies bearer tokens against Keycloak's JWKS
│   │   (no local KeycloakRealmRoleConverter.java/KeycloakJwtAuthenticationConverter.java
│   │    anymore — both moved to infra.security as shared beans, see infra section above;
│   │    picked up via this module's existing @ComponentScan reaching infra)
│   (no local CurrentUserResolver.java anymore — uses the shared
│    infra.security.CurrentUserResolver.resolveUserUuid(...) instead, see infra section above)
├── config/web/
│   └── WebMvcConfig.java               — registers infra's shared CurrentUserIdArgumentResolver,
│                                         assigning the resolveUserUuid result to this module's own
│                                         ownerUuid vocabulary — no local resolver class of this
│                                         module's own anymore, see infra section above (no STOMP
│                                         transport here, so no message-argument-resolver
│                                         counterpart needed)
├── entity/
│   ├── Project.java                  — name, description, ownerUuid (String, plain column — see
│   │                                    above), status (ProjectStatus)
│   └── Task.java                     — project (Project, @ManyToOne, nullable — standalone tasks allowed),
│                                        ownerUuid (String, plain column), title, description, status
│                                        (TaskStatus, default TODO), priority (TaskPriority, default
│                                        MEDIUM), dueDate (Instant, nullable), parentTask (Task,
│                                        @ManyToOne, nullable — self-FK, capped at one level deep) +
│                                        subtasks (List<Task>, @OneToMany, cascade ALL + orphanRemoval)
├── enums/
│   ├── ProjectStatus.java             — ACTIVE, ARCHIVED
│   ├── TaskPriority.java              — LOW, MEDIUM, HIGH, URGENT
│   └── TaskStatus.java                — TODO, IN_PROGRESS, DONE; canTransitionTo(target) guards only the
│                                         no-op case (target == this) — deliberately permissive otherwise
├── repository/
│   ├── ProjectRepository.java         — JpaRepository<Project, Integer> + findByOwnerUuid(String, Pageable)
│   ├── TaskRepository.java            — JpaRepository<Task, Integer> + JpaSpecificationExecutor<Task>
│   └── spec/
│       └── TaskSpecification.java     — withFilters(ownerUuid, projectId, status, priority, dueBefore, dueAfter);
│                                         ownerUuid and "parentTask IS NULL" (top-level only) are always applied,
│                                         the rest are optional equality/range predicates
├── service/
│   ├── ProjectService.java (+ impl/)  — CRUD; every method ownership-checked via a private
│   │                                     resolveOwnedProject(ownerUuid, projectId) helper
│   ├── TaskService.java (+ impl/)     — CRUD + changeStatus(ownerUuid, taskId, newStatus) (uses
│   │                                     TaskStatus.canTransitionTo, throws TASK_INVALID_STATUS_TRANSITION
│   │                                     on a no-op) + listSubtasks(ownerUuid, parentTaskId) (unpaginated —
│   │                                     nesting capped at one level)
│   ├── ProjectCommands.java           — Create/Update records (name, description)
│   ├── TaskCommands.java              — Create/Update records (title, description, projectId, priority,
│   │                                     dueDate, parentTaskId); Update fully replaces these fields
│   └── TaskFilter.java                — optional query-filter record for TaskService.listTasks
├── exception/
│   └── TaskErrorCode.java             — PROJECT_NOT_FOUND, TASK_NOT_FOUND,
│                                         TASK_INVALID_STATUS_TRANSITION, TASK_INVALID_PARENT (self-parent,
│                                         parent-is-itself-a-subtask, or task-already-has-subtasks); a
│                                         project/task owned by a different user reuses the same *_NOT_FOUND
│                                         as a missing id (mutual-invisibility-style, no separate 403)
├── dto/
│   ├── ProjectResponse.java           — record: id, name, description, status, createdAt
│   ├── CreateProjectRequest.java / UpdateProjectRequest.java — @Data, name (@NotBlank), description
│   ├── TaskResponse.java              — record: id, projectId (flat Integer, not nested), title,
│   │                                     description, status, priority, dueDate, parentTaskId
│   │                                     (flat Integer), createdAt
│   ├── CreateTaskRequest.java / UpdateTaskRequest.java — @Data, title (@NotBlank), description,
│   │                                     projectId, priority (default MEDIUM), dueDate, parentTaskId
│   └── ChangeTaskStatusRequest.java   — @Data, status (@NotNull)
├── mapper/
│   ├── ProjectMapper.java             — plain MapStruct interface (no injected fields needed)
│   └── TaskMapper.java                — projectId/parentTaskId mapped via null-safe expressions
│                                         (task.getProject()/getParentTask() != null ? ... : null)
└── api/ (+ api/impl/)
    ├── ProjectApi.java (+ ProjectController.java) — /api/v1/projects: create, getById, list,
    │                                     update, POST /{id}/archive; every method takes
    │                                     @CurrentUserId String ownerUuid
    └── TaskApi.java (+ TaskController.java)       — /api/v1/tasks: create, getById, list (+
                                          projectId/status/priority/dueBefore/dueAfter filters, always
                                          top-level only), update, POST /{id}/status,
                                          GET /{id}/subtasks, delete (cascades to subtasks)
```

Depends on `common` + `infra` only — no dependency on `content-service`; `Task` used to carry an
optional `@ManyToOne` FK to `content-service`'s `ContentItem`, removed as unused (see
`docs/CHANGELOG.md`'s `[Unreleased]` entry). **Historical:** while still embedded in the monolith,
this module's tables migrated from `gateway`'s changelog tree — `DKP-0020` (`PROJECT`/`TASK`, both
`product` schema, in its *original* shape including `CONTENT_ITEM_ID`, `OWNER_ID` as a real FK to
`product.USER` — it had already executed against a real DB by the time both follow-on changes came
up, so it stayed frozen as-is) plus `DKP-0021` (added `TASK.PARENT_TASK_ID`/`FK_TASK_PARENT`/
`IDX_TASK_PARENT`) and `DKP-0022` (dropped `TASK.CONTENT_ITEM_ID`/`FK_TASK_CONTENT_ITEM`/
`IDX_TASK_CONTENT_ITEM`). Those `gateway`-tree migrations are untouched (already-run history, per
this repo's frozen-changeset convention) but now describe an orphaned `product.PROJECT`/
`product.TASK` pair `gateway`'s own Spring context no longer maps any entity to.

**Now (post-extraction):** this module migrates its own `task` schema from its own changelog tree
(`task-service/.../database/sql/task-service.xml` + `2026/0.0.2/*.sql`), applied via the standalone
`task-service-liquibase.yml` docker-compose file at the repo root — the same pattern
`ecommerce-service`/`identity-service` established. `DKP-0028` is the *only* migration in this
tree — it adds `task.PROJECT`/`task.TASK` as a fresh snapshot of the *final* shape those tables
reached in `gateway`'s tree (post-`DKP-0022` — no `CONTENT_ITEM_ID` column at all, `PARENT_TASK_ID`
present from the start), not a replay of `DKP-0020`→`DKP-0021`→`DKP-0022`'s incremental history,
with one deliberate deviation: `OWNER_UUID` (`VARCHAR(36)`, indexed, no FK) replaces `OWNER_ID`
entirely — there is no `task.USER` table (see the "no local `User` copy" note above; an earlier
revision of this migration briefly added one as `DKP-0028`, with the `PROJECT`/`TASK` tables as a
second changeset `DKP-0029` — both were collapsed back into this single migration once the `USER`
table was found to be unnecessary). Any further `PROJECT`/`TASK` schema change gets its own new
changeset in *this* module's tree now, per the same frozen-changeset convention — see
`task-service/CLAUDE.md`'s Liquibase rule.

`Task.parentTask`/`subtasks` mirror `content-service`'s `Category` self-referential parent/child
tree, capped at one level deep instead of Category's arbitrary depth (see `task-service/CLAUDE.md`
for the full reasoning and the delete/status/listing behavior that intentionally diverges from
Category's).

**Compiles cleanly** (full reactor including the extraction changes; needs `JAVA_HOME` pointed at a
JDK 21 install) but hasn't been run against a real Postgres yet — same unverified-at-runtime caveat
as `ecommerce-service`/`identity-service`.

---

## identity-service

Keycloak now owns login/password/OTP/OAuth2-brokering entirely (see `docs/CHANGELOG.md`'s Keycloak
migration entries) — this module narrowed to JIT-syncing a local `User` row from a verified
Keycloak identity, the authenticated user's own profile, and — reintroduced in a later
`docs/CHANGELOG.md` `[Unreleased]` entry — **registration**, now implemented as a server-side call
to Keycloak's own Admin REST API (`KeycloakAdminService`) rather than local password hashing, since
Keycloak's token endpoint can only authenticate an existing user, never create one. **Now a
standalone Spring Boot application, not part of the monolith** — see the
`project-microservices-extraction-plan` memory for the full extraction history.

**Extraction (done):** own `IdentityServiceApplication` entry point, own `identity` Postgres schema
(separate from the monolith's `product` schema), own JWT verification (`security/` — verifies
tokens issued by Keycloak, never issues its own), own port (`8082`), own Liquibase changelog
applied via the consolidated `services-liquibase` job in `docker-compose.apps.yml` (no standalone
`identity-service-liquibase.yml` file — see root `CLAUDE.md`'s Migrations section). `gateway` no
longer has a Maven dependency on this module, and vice versa was never true. **Not yet built:** the
`gateway`-side HTTP proxy to this service — until that exists, it's only reachable directly on its
own port, same limitation `ecommerce-service` has.

**Now also the sole owner of `User`/`UserRepository`/`UserProvider`/`UserRole`/`UserStatus`** — all
five moved here outright from `common` once `gateway` retired its own local `User` copy entirely
(see `gateway`'s section below and `docs/CHANGELOG.md`). `IdentityServiceApplication` dropped its
`@EntityScan`/`@EnableJpaRepositories` overrides as a direct result — default Spring Boot component
scanning now covers this module's own `entity`/`repository` packages without help, since they're no
longer off in `common`.

```
identity-service/src/main/java/com/ttg/devknowledgeplatform/identity/
├── IdentityServiceApplication.java    — @SpringBootApplication entry point; sitting at this package
│                                        (not the shared root gateway's main class uses) keeps
│                                        content-service/social-service/ai-service/task-service out
│                                        of this app's component scan (no Maven dependency on any of
│                                        them anyway). No @EntityScan/@EnableJpaRepositories anymore
│                                        — used to widen JPA scanning to reach common.entity/
│                                        common.repository when User/UserRepository lived there;
│                                        default scanning already covers this app's own entity/
│                                        repository packages now that both moved here
├── entity/
│   └── User.java                      — userUuid, email, username, password, firstName, lastName,
│                                        profilePicture, provider (UserProvider), role (UserRole),
│                                        providerId, emailVerified, status (UserStatus, presence),
│                                        enabled, seedId (unused today — this module needs no seed
│                                        data of its own), keycloakSubjectId. The sole system-of-
│                                        record for user identity in this reactor now — moved here
│                                        from `common` outright, not re-exported. `@Table`
│                                        deliberately still carries no hardcoded schema — this app's
│                                        own `hibernate.default_schema: identity` resolves it to
│                                        `identity.USER` at runtime, same convention every entity in
│                                        this reactor follows
├── enums/
│   ├── UserProvider.java
│   ├── UserRole.java
│   └── UserStatus.java
├── repository/
│   └── UserRepository.java            — JpaRepository<User, Integer> + JpaSpecificationExecutor<User>;
│                                        moved here from `common` alongside `User`. The
│                                        JpaSpecificationExecutor capability has no real consumer
│                                        today (it used to back social-service's dynamic user search
│                                        before that module moved to its own SocialProfile/
│                                        SocialProfileRepository) — kept rather than silently dropped
├── api/
│   ├── AuthApi.java                   — GET /api/v1/auth/user (renamed from OAuth2Api once every
│   │                                     other pre-Keycloak endpoint was deleted — Keycloak's own
│   │                                     /userinfo doesn't cover this app's avatar/username shape)
│   │                                     + POST /api/v1/auth/register (added back later — creates
│   │                                     the Keycloak account via KeycloakAdminService; the one
│   │                                     endpoint on this module that's `permitAll`, no token yet)
│   ├── UserApi.java                   — PUT /me, POST /me/avatar ONLY — pure profile mutation. GET
│   │   │                                 /public/{userUuid} and GET /search live in `social-service`'s
│   │   │                                 own `UserApi` instead (see that section) since they need
│   │   │                                 `FriendService` for relationship enrichment — that module
│   │   │                                 now resolves the base lookup itself rather than reaching
│   │   │                                 into this now-standalone service
│   │   └── impl/                      — AuthController / UserController
├── mapper/
│   └── UserMapper.java                — entity → dto/UserInfoResponse
├── config/
│   ├── KeycloakAdminProperties.java   — server-url/realm/client-id/client-secret for Keycloak's
│   │                                    Admin REST API (identity-service-admin confidential
│   │                                    client's service account, manage-users role — see
│   │                                    docker/keycloak/realm-export.json). Needs its own explicit
│   │                                    @Import on IdentityServiceApplication (plain
│   │                                    @ConfigurationProperties, no @Component stereotype)
│   └── KeycloakAdminConfig.java       — the Keycloak admin-client bean (client_credentials grant);
│                                        no explicit @Import needed, default scanning covers it
├── dto/
│   ├── UserInfoResponse.java
│   ├── user/UpdateProfileRequest.java
│   └── auth/{RegisterRequest,RegisterResponse}.java — request/response for POST /register;
│                                        RegisterResponse matches gui's own RegisterResponse type
│                                        exactly, since the account is created pre-verified and gui
│                                        logs the user in itself afterward (no tokens in this response)
├── exception/
│   └── IdentityErrorCode.java         — this module's first ErrorCode enum: EMAIL_ALREADY_EXISTS,
│                                        KEYCLOAK_USER_CREATE_FAILED, EMAIL_ALREADY_VERIFIED,
│                                        VERIFICATION_EMAIL_SEND_FAILED, KEYCLOAK_USER_UPDATE_FAILED
└── security/
    ├── SecurityConfig.java            — everything requires auth except `/actuator/**` and
    │                                    `POST /api/v1/auth/register` (a brand-new user has no token
    │                                    yet) — no admin surface here, unlike
    │                                    content-service/ecommerce-service; pure OAuth2 resource
    │                                    server, verifies bearer tokens against Keycloak's JWKS
    ├── (no local KeycloakRealmRoleConverter.java anymore — uses the shared
    │    infra.security.KeycloakRealmRoleConverter bean instead, see infra section above)
    ├── KeycloakJwtAuthenticationConverter.java — kept local (one of only two in the reactor doing
    │                                    real divergent work, social-service's is the other); the
    │                                    one converter in the reactor that still *delegates* its
    │                                    JIT-provisioning rather than inlining it: calls this
    │                                    module's own in-process
    │                                    `service/UserService.findOrCreateFromKeycloak` directly,
    │                                    since both live in this same standalone app. Delegates
    │                                    role-mapping to infra's shared KeycloakRealmRoleConverter
    │                                    too, rather than duplicating that half of the work.
    └── service/                       — UserService/Impl, narrowed to findOrCreateFromKeycloak
                                          (KeycloakUserInfo carrier record, same package),
                                          resolveCurrentUser, findByEmail/
                                          findByUserUuid(Optional)/findById, updateStatus,
                                          updateProfile (renames the user in Keycloak first via
                                          KeycloakAdminService.updateUsername when the username
                                          actually changed, before writing the local row — Keycloak
                                          re-syncs preferred_username into this row on every
                                          request, so a local-only rename would just be reverted on
                                          the caller's next call), updateAvatar; plus
                                          KeycloakAdminService/Impl — createUser(RegisterRequest)
                                          derives username from the email's local part
                                          (deriveUsernameBase, sanitized to [a-z0-9_], capped at 30
                                          chars) with numeric-suffix collision retry (withSuffix,
                                          up to 50 attempts, only on an actual username conflict —
                                          an email conflict still fails as EMAIL_ALREADY_EXISTS);
                                          resendVerificationEmail; updateUsername/
                                          assignDerivedUsername (the latter for a brand-new
                                          Google/Facebook login's Keycloak-default username==email)
                                          share a private applyUsername rename-attempt helper,
                                          mapping a Keycloak 409 to
                                          CommonErrorCode.USER_USERNAME_ALREADY_EXISTS
```

**Deleted outright** (all superseded by Keycloak): `security/JwtTokenProvider`,
`security/jwt/{TokenClaims,AccessTokenClaims,RefreshTokenClaims}`, `security/PasswordEncoderConfig`,
`security/service/{CustomOAuth2UserService,CustomOidcUserService}`,
`security/handler/OAuth2LoginSuccessHandler`, `security/service/StateTokenService`(`Impl`),
`security/service/RefreshTokenBlacklistService`(`Impl`), `service/{OtpService,EmailService}`(`Impl`),
the original `dto/auth/*`/`dto/RegisterRequest` (password-confirmation/OTP-oriented — a new, smaller
`dto/auth/{RegisterRequest,RegisterResponse}` pair came back later for the revived `register`
endpoint, see the tree above; not the same classes),
`dto/{OAuth2UserInfo,GoogleOAuth2UserInfo,FacebookOAuth2UserInfo,OAuth2UserInfoFactory}`, and (as
part of this extraction) `service/seed/UserSeeder` — relocated to `gateway` at the time, since it
only ever wrote via `common`'s `UserRepository` directly and `gateway` still needed to seed its own
`product.USER` for the modules still embedded there. `UserSeeder` was later deleted outright in
`gateway` too, once `product.USER` itself was dropped (see `gateway`'s section below) — it has no
home anywhere in this reactor anymore. This module needs no seed data of its own — a seeded demo
account has no matching Keycloak identity, so this module's own `identity.USER` table only ever
fills via JIT-provisioning on a real login. The Keycloak-migration pom cleanup (JJWT,
Redis-for-blacklist, mail-for-OTP — all left over from before those classes were deleted) happened
alongside this extraction too.

`gateway`'s own `KeycloakJwtAuthenticationConverter` used to inline this same find-or-create logic
directly via `common`'s `UserRepository`, JIT-provisioning its own local `User` copy into
`product.USER`, once calling into this module's `UserService.findOrCreateFromKeycloak` across a
module boundary stopped being possible. It has since dropped that entirely — `gateway` now uses
`infra`'s shared, claims-only `KeycloakJwtAuthenticationConverter`, same shape as `ecommerce-service`'s/`task-service`'s/
`content-service`'s/`ai-service`'s converters, since nothing in `gateway` ever read that row back
(zero REST controllers). **This module (`identity-service`) is now the sole deployable in the whole
reactor that persists a `User` row at all** — see root `CLAUDE.md`'s Security section.

**Compiles cleanly** (full reactor; needs `JAVA_HOME` pointed at a JDK 21 install) but hasn't been
run against a real Postgres yet — same unverified-at-runtime caveat as `ecommerce-service`.

---

## ecommerce-service

Study-project e-commerce vertical slice, **and now a standalone Spring Boot application, not part
of the monolith**. Full scope/rationale for all five epics lives in `docs/user-stories/`
(`README.md` + `01-catalog-search.md` through `05-reviews-recommendations.md`).
**Epic 1 (Catalog & Search)** is fully built (all 7 user stories): admin
CRUD for `ProductCategory`/`Product` including independent variant/image add-remove-reorder, the
outbox relay, and a public browse/search/detail surface with attribute-value filtering.
**Epic 2 (Cart & Checkout) is now fully built** — the cart half (US-2.1–2.4), showcasing this
epic's own locked pattern (Redis as a *primary* store, not a cache), and checkout (US-2.5–2.7,
`Address`/`Order`/`OrderLine`/`CheckoutService`) on top of it.

**Extraction (done):** own `EcommerceServiceApplication` entry point, own `ecommerce` Postgres
schema (same `dev-premier` database as the monolith, not a separate database instance —
per-service-per-schema, see root `CLAUDE.md`'s Database Conventions), own JWT verification
(`security/` — verifies tokens issued elsewhere, never issues its own), own port (`8081`), own
Liquibase changelog applied via the consolidated `services-liquibase` job — **this module has no
standalone `ecommerce-service-liquibase.yml` file of its own** (an earlier revision of this
section wrongly claimed one existed; only `task-service`/`social-service` have that leftover
single-service compose file, see root `CLAUDE.md`'s Database Conventions section). `gateway` no
longer has a Maven dependency on this module, but **does now proxy external client traffic to it**
— `GatewayRoutesConfig`'s `ecommerceServiceRoutes()` bean routes `/api/v1/admin/products/**`,
`/api/v1/admin/product-categories/**`, `/api/v1/admin/orders/**`, `/api/v1/public/products/**`,
`/api/v1/public/product-categories/**`, `/api/v1/cart/**`, `/api/v1/checkout/**`, and
`/api/v1/orders/**` (an earlier revision of this section said this proxy wasn't built yet, and a
later one only listed the first three routes; all eight exist now — see root `CLAUDE.md`'s Routing
section and `GatewayRoutesConfig`'s own Javadoc for the current, authoritative list).

**Compiles cleanly** (full reactor including the extraction changes; needs `JAVA_HOME` pointed at
a JDK 21 install) but hasn't been run against a real Postgres yet — the Liquibase migration
against the `ecommerce` schema, the native SQL in `ProductSearchViewRepository.search`, and the JWT
verification path are all still unverified at runtime.

**Does not persist a `User` row at all** — none of this module's own entities have a foreign key
onto a user, so `infra`'s shared, claims-only `KeycloakJwtAuthenticationConverter` only ever needs
"who is the caller, and are they an admin," both fully answerable from the verified JWT's claims. An earlier revision briefly
added `@EntityScan`/`@EnableJpaRepositories` plus an `ecommerce.USER` table (found alongside a real
bug: neither annotation existed, so `common.repository.UserRepository` would never have become a
bean and this app would have failed to start) — reverted once it became clear this module never
actually needed a persisted `User` copy in the first place. See the `## identity-service` section
above and the `project-microservices-extraction-plan` memory for the full "Option C" reasoning.

```
ecommerce-service/src/main/java/com/ttg/devknowledgeplatform/ecommerce/
├── EcommerceServiceApplication.java — @SpringBootApplication + @EnableScheduling entry point;
│                                       sitting at this package (not the shared root gateway's main
│                                       class uses) keeps content-service/social-service/ai-service/
│                                       task-service/identity-service out of this app's component
│                                       scan. No @EntityScan/@EnableJpaRepositories — this module
│                                       never touches common.entity.User/common.repository.
│                                       UserRepository (see above), and default scanning already
│                                       covers this module's own entity/repository packages
├── entity/
│   ├── ProductCategory.java    — taxonomy (table PRODUCT_CATEGORY, not CATEGORY — avoids colliding
│   │                              with content-service's Category in the shared schema); supports
│   │                              an optional parent/child hierarchy (self-referential parent/
│   │                              children, DKP-0037) — same adjacency-list shape as
│   │                              content-service's own Category
│   ├── Product.java            — name/description/slug/active; ManyToOne ProductCategory; always
│   │                              has ≥1 ProductVariant
│   ├── ProductImage.java       — ordered gallery; storageKey references a MinIO object (infra's
│   │                              StorageService); sortOrder unique per product
│   ├── ProductVariant.java     — sku/price/stockQuantity/reservedQuantity; attributes is a
│   │                              Map<String,String> stored as JSONB (@JdbcTypeCode(SqlTypes.JSON),
│   │                              same approach as ai-service's ContentEmbedding.metadata); DB CHECK
│   │                              enforces 0 <= reservedQuantity <= stockQuantity
│   ├── ProductTag.java         — flat, free-form label (name/slug only, no status — unlike
│   │                              content-service's own Tag); many-to-many with Product via
│   │                              ProductTagAssignment (DKP-0038)
│   ├── ProductTagAssignment.java — explicit join entity (not @ManyToMany/@JoinTable), mirroring
│   │                              content-service's ContentItemTag — carries its own audit columns;
│   │                              lifecycle owned by Product.productTagAssignments (cascade ALL,
│   │                              orphanRemoval), unlike Product's variants/images collections
│   ├── ProductAttribute.java   — "Option B" global attribute registry (DKP-0047), e.g. "color" —
│   │                              name matched literally/case-sensitively against a
│   │                              ProductVariant.attributes map key (no id to look up by inside that
│   │                              map); owns ProductAttributeValue by cascade (ALL/orphanRemoval,
│   │                              ordered by displayOrder — a value's list position, not a
│   │                              caller-supplied number)
│   ├── ProductAttributeValue.java — one controlled-vocabulary entry (e.g. "Red"), cascade-owned by
│   │                              ProductAttribute.values, never written independently
│   ├── ProductCategoryAttribute.java — many-to-many join declaring a ProductCategory expects a
│   │                              given ProductAttribute, plus a per-assignment required flag —
│   │                              explicit join entity mirroring ProductTagAssignment exactly;
│   │                              lifecycle owned by ProductCategory.categoryAttributes (cascade
│   │                              ALL/orphanRemoval); enforced against ProductVariant.attributes by
│   │                              ProductServiceImpl.validateAttributesAgainstCategory once a
│   │                              category has at least one assignment (zero assignments stays
│   │                              free-form, unchanged from before this feature)
│   ├── ProductSearchView.java  — CQRS read model for browse/search/filter; one denormalized row per
│   │                              Product; SEARCH_VECTOR (tsvector) is DB-generated from SEARCH_TEXT
│   │                              and deliberately not mapped as a Java field; written only by
│   │                              ProductChangedOutboxEventHandler (service/impl/, below)
│   ├── OutboxEvent.java        — shared transactional-outbox table every future epic will reuse;
│   │                              status (OutboxEventStatus: PENDING/PROCESSING/PROCESSED/FAILED)
│   │                              is the relay's claim/dispatch signal, attemptCount/lastError
│   │                              make a poison message diagnosable; aggregateType is an enum
│   │                              (OutboxAggregateType, DB CHECK-backed — small, slow-growing set);
│   │                              eventType stays a plain string — one Java field can only be one
│   │                              enum type, and every future epic keeps adding its own event
│   │                              types to this same shared table
│   ├── Address.java            — @Embeddable value object (fullName/phone/email/line1/line2/city/
│   │                              state/postalCode/country), embedded on Order — no standalone
│   │                              table; frozen at purchase time regardless of whether the shopper
│   │                              chose a SavedAddress or a fresh one-off entry at checkout (below).
│   │                              phone (DKP-0045)/email (DKP-0046) are both nullable at the DB
│   │                              level only — pre-existing rows had nothing to backfill them from
│   │                              — but required going forward at the application layer
│   │                              (CheckoutServiceImpl.resolveAddress's own imperative check, same
│   │                              as fullName/line1). email is the invoice/order-confirmation
│   │                              recipient, deliberately independent of the caller's Keycloak
│   │                              login email (the JWT's own email claim) — the two can legitimately
│   │                              differ, per request
│   ├── Order.java               — table CUSTOMER_ORDER, not ORDER (a reserved SQL keyword in
│   │                              PostgreSQL, same reason social-service's Group maps to
│   │                              MESSAGE_GROUP); ownerUuid is a plain claims-based column, never
│   │                              a User FK; shippingAddress/subtotal/shippingFee/total are all
│   │                              snapshotted at creation; lines/statusHistory both cascade
│   │                              ALL/orphanRemoval. Epic 3 (docs/user-stories/
│   │                              03-order-lifecycle-inventory.md) added idempotencyKey (US-3.3,
│   │                              nullable, stamped at PENDING->PAYMENT_PROCESSING),
│   │                              paymentProcessingStartedAt (US-3.4's reconciliation clock), and
│   │                              cancelRequested (US-3.6's queued-cancel-mid-payment flag).
│   │                              Follow-up (DKP-0040): originalShippingFee — what shippingFee
│   │                              would have been absent any promotional waiver, equal to
│   │                              shippingFee whenever nothing was waived (see
│   │                              shipping.ShippingFeeQuote) — lets OrderDetailPage show a waived
│   │                              fee the same way the checkout preview already does. Coupon
│   │                              feature Phase 2 (DKP-0042): subtotalDiscountAmount (its own
│   │                              column, since subtotal itself is never reduced) plus
│   │                              subtotalCouponCode/shippingCouponCode (the redeemed codes,
│   │                              nullable) — the shipping discount needed no amount column of its
│   │                              own, reusing the existing shippingFee/originalShippingFee pair
│   ├── OrderLine.java           — productVariantId is a plain column, deliberately not a
│   │                                ProductVariant FK (ProductServiceImpl.removeVariant can
│   │                                hard-delete a variant outright); sku/productName/unitPrice are
│   │                                copied at purchase time for the same reason; no stored
│   │                                lineTotal — derived at read time by CheckoutMapper
│   ├── OrderStatusHistory.java  — Epic 3, US-3.5: one row per Order lifecycle transition
│   │                                (fromStatus/toStatus/optional reason); fromStatus is null only
│   │                                for the very first row; DTE_CREATION doubles as the
│   │                                "occurred at" timestamp, so there's no separate column for it
│   ├── SavedAddress.java        — AddressBook feature (DKP-0039): a full first-class entity, own
│   │                                create/edit/delete/set-default lifecycle, unlike Address
│   │                                above (still a lifecycle-less @Embeddable). ownerUuid is a
│   │                                plain claims-based column, same shape as Order.ownerUuid;
│   │                                defaultAddress (not isDefault, to keep Lombok's generated
│   │                                accessors unambiguous) is enforced unique-per-owner by a
│   │                                partial DB index (WHERE IS_DEFAULT = TRUE) plus
│   │                                SavedAddressServiceImpl's own unset-then-set app logic.
│   │                                phone (DKP-0045)/email (DKP-0046) are both nullable at the DB
│   │                                level, same reasoning as Address.phone/email above, but
│   │                                @NotBlank (email also @Email) on both Create/
│   │                                UpdateSavedAddressRequest for every fresh write
│   ├── Coupon.java              — "ProductDiscount" feature (DKP-0041), Phase 1: code-driven
│   │                                discount, code normalized to uppercase before persisting (a
│   │                                plain UNIQUE constraint is then correctly case-insensitive,
│   │                                no functional index needed unlike ProductTag.name). target
│   │                                (CouponTarget: SUBTOTAL/SHIPPING_FEE) x type (CouponType:
│   │                                PERCENTAGE/FIXED_AMOUNT) as two small orthogonal enums, not
│   │                                four separate Strategy classes; code is immutable after
│   │                                creation (no rename via update, unlike ProductTag.name).
│   │                                Follow-up (DKP-0043): maxDiscountAmount (caps a single
│   │                                redemption's discount, e.g. "20% off, up to $20" — applied
│   │                                uniformly to both CouponType values in
│   │                                CouponRedemptionServiceImpl.calculateDiscount) and
│   │                                description (purely presentational, for a future gui
│   │                                coupon-picker dialog — never read by redemption logic), both
│   │                                nullable. Follow-up (DKP-0044): imageUrl — a promo banner/icon
│   │                                for that same future dialog, a permanent StorageService.
│   │                                uploadPublicImage URL (not presigned — a Coupon has no
│   │                                access-control concern the way a Product does), also nullable
│   ├── CouponRedemption.java    — the ledger Coupon.maxRedemptions/maxRedemptionsPerUser are
│   │                                enforced against, written by CouponRedemptionServiceImpl.redeem
│   │                                once Phase 2's CheckoutServiceImpl.confirm saves the order;
│   │                                real @ManyToOne FKs to both Coupon and Order (neither can ever
│   │                                be hard-deleted out from under a redemption row)
│   ├── Payment.java             — Epic 4 Phase 1 (US-4.2, DKP-0048): one payment attempt per
│   │                                Order, written PENDING before payment.PaymentGatewayPort#charge
│   │                                is ever called, in the same transaction as
│   │                                orderstatus.PaymentHandoffService#startPaymentProcessing's own
│   │                                order transition — what Epic 3's reconciliation job (US-3.4)
│   │                                now has a real row to query against on a crash. Real @ManyToOne
│   │                                FK to Order (same reasoning as CouponRedemption's own FK);
│   │                                idempotencyKey is denormalized from Order.idempotencyKey
│   │                                (unique). gatewayReference/failureCategory/
│   │                                gatewayFailureMessage are nullable, populated by later Epic 4
│   │                                phases (a real gateway adapter; US-4.7's decline-category
│   │                                mapping). gatewayReference also carries a partial unique index
│   │                                (Phase 5, DKP-0050, WHERE NOT NULL) — the webhook's own
│   │                                correlation key back to exactly one row
│   └── StripeWebhookEvent.java  — Epic 4 Phase 5 (US-4.5, DKP-0050): at-least-once Stripe
│                                    webhook-delivery dedup ledger — stripeEventId unique; one row
│                                    per already-processed event id, checked then inserted inside
│                                    the same transaction as the Payment/Order update it guards.
│                                    Its own small table, not folded into Payment — a single
│                                    Payment row can legitimately receive more than one distinct
│                                    Stripe event over its lifetime
├── enums/
│   ├── OutboxEventStatus.java     — PENDING, PROCESSING, PROCESSED, FAILED
│   ├── OutboxAggregateType.java   — PRODUCT, PAYMENT (Epic 4 Phase 4, DKP-0049) — widen only when
│   │                                  a later epic adds a new aggregate root
│   ├── CouponTarget.java          — SUBTOTAL, SHIPPING_FEE — what a Coupon reduces
│   ├── CouponType.java            — PERCENTAGE, FIXED_AMOUNT — how a Coupon's value is interpreted
│   ├── OrderStatus.java           — Epic 3's full 8-value state machine (PENDING,
│   │                                  PAYMENT_PROCESSING, CONFIRMED, EXPIRED, FAILED, CANCELLED,
│   │                                  SHIPPED, DELIVERED), added in one pass since the whole state
│   │                                  machine is fully specified by that epic's own user stories —
│   │                                  unlike OutboxAggregateType's incremental, one-per-epic growth
│   ├── PaymentStatus.java         — Epic 4 Phase 1: PENDING, SUCCEEDED, DECLINED, REFUNDED — not
│   │                                  the same enum as payment.PaymentOutcome despite the
│   │                                  vocabulary overlap; see its own Javadoc for why the two
│   │                                  PENDINGs mean different things
│   └── PaymentFailureCategory.java — Epic 4 Phase 1: INSUFFICIENT_FUNDS, CARD_DECLINED,
│                                       GATEWAY_ERROR; populated by payment.StripeFailureCategoryMapper
│                                       (Phase 2) and exposed via dto.OrderResponse (Phase 7, US-4.7)
│                                       — each constant carries its own shopperMessage field, a
│                                       small, non-technical, server-owned string mirroring
│                                       common.exception.ErrorCode's own getMessage() convention
├── exception/
│   └── EcommerceErrorCode.java  — PRODUCT_CATEGORY_*/PRODUCT_*/PRODUCT_VARIANT_*/PRODUCT_IMAGE_*/
│                                    CART_*/CHECKOUT_* codes, implements common's ErrorCode interface
├── repository/
│   ├── ProductCategoryRepository.java / ProductRepository.java / ProductVariantRepository.java
│   │   (plus, since Epic 3, reserve(variantId, qty)/release(variantId, qty)/
│   │   confirmSale(variantId, qty)/restock(variantId, qty) — atomic conditional @Modifying
│   │   UPDATEs, same claim-style shape as OutboxEventRepository.claim, so two checkouts racing the
│   │   same variant can't both oversell it) / ProductImageRepository.java /
│   │   OutboxEventRepository.java (findIdsByStatus + an atomic claim(id, from, to) conditional
│   │   UPDATE) / ProductSearchViewRepository.java
│   │   (findByProductId/deleteByProductId + a native search() query — tsvector+trgm keyword
│   │   match, category/price-range/inStock filters, all via the "(:param IS NULL OR ...)" idiom
│   │   for one static query covering every optional-filter combination) / OrderRepository.java
│   │   (plain JpaRepository plus findIdsByStatusAndDteCreationBefore/
│   │   findIdsByStatusAndPaymentProcessingStartedAtBefore, the expiry/reconciliation jobs' own
│   │   poll queries (Epic 3 Phases 3–4), findByOwnerUuidOrderByIdDesc since Phase 5 — "list
│   │   my orders", backed by a new IDX_CUSTOMER_ORDER_OWNER_UUID index — and, since a post-Epic-3
│   │   follow-up, JpaSpecificationExecutor<Order> for the admin fulfillment queue's optional
│   │   status filter) / SavedAddressRepository.java (AddressBook feature: findByIdAndOwnerUuid
│   │   for ownership-scoped lookups, findByOwnerUuidOrderByDefaultAddressDescIdDesc for "list
│   │   mine, default-first", and clearDefaultForOwner — a bulk @Modifying UPDATE unsetting any
│   │   existing default in one statement, so the partial unique index never sees two defaults
│   │   for one owner at once even transiently) / PaymentRepository.java (Epic 4 Phase 1:
│   │   findByOrderId — one payment attempt per order today, not schema-enforced; Phase 2's own
│   │   findByIdempotencyKey; Phase 5's findByGatewayReference — the webhook's own correlation
│   │   lookup, backed by a partial unique index; a code-quality-audit follow-up's own
│   │   findIdsByStatusAndOrderStatus — RefundReconciliationJob's poll query, below) /
│   │   StripeWebhookEventRepository.java (Epic 4
│   │   Phase 5: existsByStripeEventId, the whole dedup mechanism)
│   └── spec/
│       └── ProductCategorySpecification.java / ProductSpecification.java / OrderSpecification.java
│           (withFilters(OrderStatus) — the admin order-fulfillment queue's own dynamic filtering,
│           US-3.7/3.8, same single-optional-filter shape as ProductCategorySpecification's own)
├── outbox/                      — generic outbox mechanism, reusable by every future epic
│   ├── OutboxEventHandler.java     — Strategy interface: eventType() + handle(OutboxEvent)
│   ├── OutboxEventDispatcher.java  — Map<String, OutboxEventHandler> built from every handler bean
│   ├── OutboxEventProcessor.java   — claims + dispatches one event, @Transactional; kept as its
│   │                                  own bean (not a 2nd method on OutboxRelay) to avoid Spring's
│   │                                  @Transactional self-invocation proxy pitfall
│   └── OutboxRelay.java            — @Scheduled poller (app.ecommerce.outbox.relay.poll-interval,
│                                        default PT5S); @EnableScheduling lives on this module's
│                                        own EcommerceServiceApplication now
├── orderstatus/                 — Epic 3 Phase 3's GoF State pattern, same self-contained-mechanism
│   │                                shape as outbox/ above
│   ├── OrderStatusHandler.java     — Strategy interface: status() + expire/cancel/ship/deliver,
│   │                                   each defaulting to ORDER_INVALID_STATUS_TRANSITION so a
│   │                                   concrete handler only overrides what's valid from its status
│   ├── OrderStatusTransitions.java — static helpers (releaseReservations/restockSoldLines/
│   │                                   transitionTo) shared by the handlers below; not a shared
│   │                                   abstract base — PaymentProcessingOrderStatusHandler needs no
│   │                                   ProductVariantRepository at all
│   ├── PendingOrderStatusHandler.java / PaymentProcessingOrderStatusHandler.java /
│   │   ConfirmedOrderStatusHandler.java / ShippedOrderStatusHandler.java — one per non-terminal
│   │   OrderStatus; no handler class exists for EXPIRED/FAILED/CANCELLED/DELIVERED (no outgoing
│   │   transitions at all — see OrderStatusHandlerRegistry's own Javadoc for why that's by design)
│   ├── OrderStatusHandlerRegistry.java — Map<OrderStatus, OrderStatusHandler> built from every
│   │                                       handler bean (same shape as OutboxEventDispatcher);
│   │                                       a status with no registered handler falls back to one
│   │                                       with no overrides, rejecting every action identically
│   ├── OrderReservationExpiryJob.java / OrderReservationExpiryProcessor.java — US-3.2's
│   │   poller/single-item-processor split (same shape as OutboxRelay/OutboxEventProcessor) —
│   │   extend infra's AbstractBatchJob / AbstractGuardedUpdateProcessor (process(id), formerly
│   │   expireOne; eligibility = still PENDING);
│   │   app.ecommerce.order.reservation-timeout (default PT15M) / .expiry-check.poll-interval
│   │   (default PT1M)
│   ├── PaymentHandoffService.java — US-3.3's two independent @Transactional steps for the
│   │   charge lifecycle only (the cancellation/refund lifecycle split out to
│   │   PaymentCancellationService.java below, per a code-quality-audit God-class fix — see that
│   │   entry): startPaymentProcessing(orderId, callerUuid) commits PENDING -> PAYMENT_PROCESSING
│   │   before any gateway call; resolvePayment(orderId, result) applies the verdict afterward in a
│   │   second transaction — a crash between the two must leave the order durably
│   │   PAYMENT_PROCESSING, not silently roll back and risk a double charge on retry. Epic 4
│   │   Phase 3 (US-4.2/4.3): startPaymentProcessing also writes the entity.Payment row (PENDING)
│   │   in the same transaction as the order's own transition; resolvePayment now takes the full
│   │   payment.PaymentResult (not just the bare outcome) and updates that same row's
│   │   status/gatewayReference/failureCategory/gatewayFailureMessage in the same transaction as
│   │   the order's CONFIRMED/FAILED transition — the Payment row's status always reflects what
│   │   the gateway actually decided, independent of the order's own final status (a queued cancel
│   │   racing a gateway success still records SUCCEEDED, since the money really was captured).
│   │   Epic 4 Phase 4 (US-4.4): resolvePayment also publishes a PAYMENT_SUCCEEDED/PAYMENT_FAILED
│   │   OutboxEvent in that same transaction, right alongside the Payment row update
│   ├── PaymentCancellationService.java — split out of PaymentHandoffService (see above) once that
│   │   class had grown into a God class spanning three unrelated payment lifecycles. Epic 4 Phase
│   │   6 (US-4.6): applyCancellation(orderId, callerUuid)/applyRefundResult(paymentId, result) —
│   │   the identical durable-step/gateway-call/durable-step shape PaymentHandoffService already
│   │   established, applied to refunds; service.impl.OrderServiceImpl#cancel calls
│   │   applyCancellation (transitions to CANCELLED, reports whether a refund is owed via a nested
│   │   CancellationResult record), then, only if one is, calls payment.PaymentGatewayPort#refund
│   │   outside any transaction, then applyRefundResult (Payment -> REFUNDED + PAYMENT_REFUNDED
│   │   outbox publish). No new intermediate status/durable "refund in flight" marker was added —
│   │   StripePaymentGateway's own refund idempotency key is deterministic, so retrying the whole
│   │   operation after a crash can't double-refund, unlike a charge retried with a fresh key.
│   │   Scoped to US-4.6's own literal case (cancelling an already-CONFIRMED order) — the rarer
│   │   race in PaymentProcessingOrderStatusHandler#confirmPayment (a queued cancel beating a
│   │   gateway success) still isn't wired to a refund. The Option A follow-up's
│   │   applyGatewayCancellation(orderId, result) — voiding a still-unconfirmed Stripe
│   │   PaymentIntent at the gateway — takes a one-directional dependency on
│   │   PaymentHandoffService for its ALREADY_RESOLVED branch only (delegates straight to
│   │   PaymentHandoffService#resolvePayment, a different bean, so it still goes through Spring's
│   │   proxy correctly and joins the caller's already-open transaction); PaymentHandoffService has
│   │   no dependency back the other way
│   ├── OrderReconciliationJob.java — US-3.4, extends infra's AbstractBatchJob, @Scheduled:
│   │   pollBatch() queries OrderRepository.findIdsByStatusAndPaymentProcessingStartedAtBefore for
│   │   orders stuck in PAYMENT_PROCESSING past app.ecommerce.order.reconciliation.grace-period
│   │   (default PT2M); processOne() calls payment.PaymentGatewayPort.checkStatus for the ground
│   │   truth (never assumes an outcome), applies it via PaymentHandoffService.resolvePayment — a
│   │   poison order's exception is now caught/logged by the shared base class, not this class's own
│   │   try/catch
│   ├── RefundReconciliationJob.java — code-quality-audit follow-up, extends infra's
│   │   AbstractBatchJob: pollBatch() queries a new
│   │   PaymentRepository.findIdsByStatusAndOrderStatus(SUCCEEDED,
│   │   CANCELLED, pageable) for the one combination that can only mean an unrefunded capture (a
│   │   normal cancel-with-refund already turns that row REFUNDED) — closes the "queued cancel
│   │   loses the race to a gateway success" money gap PaymentProcessingOrderStatusHandler's own
│   │   Javadoc used to document as deliberately unrecovered, and incidentally also catches
│   │   OrderServiceImpl#cancel's own synchronous refund call failing. Calls
│   │   payment.PaymentGatewayPort.refund outside any transaction, then
│   │   PaymentCancellationService.applyRefundResult; app.ecommerce.order.
│   │   refund-reconciliation.poll-interval (default PT5M)
│   ├── PaymentSucceededOutboxEventHandler.java / PaymentFailedOutboxEventHandler.java — Epic 4
│   │   Phase 4 (US-4.4): the PAYMENT_SUCCEEDED/PAYMENT_FAILED OutboxEventHandlers, published by
│   │   PaymentHandoffService#resolvePayment in the same transaction as the Payment row's own
│   │   status update. Deliberate, documented placeholder consumers — each just logs a structured
│   │   audit line (no real email/Slack/analytics integration exists yet) — chosen over the
│   │   opposite "don't publish until there's a real consumer" call this module made for
│   │   ORDER_CREATED, since US-4.4/US-4.6 name these events as real acceptance criteria
│   └── PaymentRefundedOutboxEventHandler.java — Epic 4 Phase 4: the PAYMENT_REFUNDED handler,
│       built alongside its two siblings for symmetry; Phase 6 (US-4.6) gave it its publisher —
│       PaymentCancellationService#applyRefundResult, once a refund actually succeeds
├── config/                      — code-quality-audit follow-up: this module's own
│   │                                @ConfigurationProperties classes, registered via
│   │                                @EnableConfigurationProperties on EcommerceServiceApplication
│   │                                (this reactor's own established preference over a
│   │                                @ConfigurationPropertiesScan)
│   ├── PaymentProperties.java      — app.ecommerce.payment.* (gateway, nested Stripe:
│   │                                    secretKey/publishableKey/currency/webhookSecret) —
│   │                                    consolidates 5 @Value fields previously scattered across
│   │                                    StripeWebhookService/StripePaymentGateway/
│   │                                    api.impl.PaymentConfigController. A Java 21 record; its
│   │                                    compact constructor (and Stripe's own) null-coalesce every
│   │                                    field to its old @Value(...:default), including the nested
│   │                                    Stripe record itself when no app.ecommerce.payment.stripe.*
│   │                                    property is set at all (Spring Boot's relaxed binding
│   │                                    otherwise leaves a nested constructor-bound record null)
│   └── OrderJobProperties.java     — app.ecommerce.order.* (reservationTimeout, nested
│                                        reconciliation.gracePeriod) — consolidates 2 @Value fields
│                                        from OrderReservationExpiryJob/OrderReconciliationJob, same
│                                        shape as PaymentProperties above. Each poller's own
│                                        poll-interval deliberately stays a raw ${...} placeholder on
│                                        its own @Scheduled annotation instead — Spring's scheduler
│                                        reads that directly off the environment, not off a bound
│                                        properties instance
├── util/
│   └── NameNormalizer.java      — code-quality-audit follow-up: null-safe trim(), deduplicating a
│                                    byte-identical private normalizeName from
│                                    ProductCategoryServiceImpl/ProductTagServiceImpl/
│                                    ProductAttributeServiceImpl (service/impl/, below)
├── payment/                     — Epic 4's home; seeded in Epic 3 Phase 4 as just the
│   │                                Adapter interface, now (Phase 1-2) has a real Strategy pair
│   ├── PaymentGatewayPort.java     — GoF Adapter (Structural): charge(idempotencyKey, amount) /
│   │                                    checkStatus(idempotencyKey) -> PaymentResult;
│   │                                    refund(gatewayReference, amount) -> RefundResult (Phase 2,
│   │                                    keyed by the gateway's own charge id, not this module's
│   │                                    internal paymentId)
│   ├── PaymentOutcome.java         — SUCCEEDED / DECLINED / PENDING (always carried inside a
│   │                                    PaymentResult now, not returned bare)
│   ├── PaymentResult.java          — Phase 2: record(outcome, gatewayReference, failureCategory,
│   │                                    gatewayFailureMessage, clientSecret) — widens the bare
│   │                                    PaymentOutcome Epic 3 originally returned; clientSecret
│   │                                    (Option A follow-up) carries a fresh PENDING PaymentIntent's
│   │                                    client secret back to the one HTTP response that needs it,
│   │                                    never persisted onto Payment
│   ├── RefundOutcome.java / RefundResult.java — Phase 2: SUCCEEDED/FAILED/PENDING, mirroring
│   │                                    PaymentOutcome/PaymentResult for the refund vocabulary —
│   │                                    deliberately not the same enum/record (a refund failure
│   │                                    isn't a charge decline)
│   ├── PaymentGatewayException.java — Phase 2: unchecked, thrown for a genuine gateway/network/API
│   │                                    error (never for a card decline, which is a definitive
│   │                                    PaymentResult.declined/RefundResult.failed instead)
│   ├── MockPaymentGateway.java     — Phase 2: the default active PaymentGatewayPort bean
│   │                                    (app.ecommerce.payment.gateway=mock, the default);
│   │                                    deterministically declines one magic amount (13.13),
│   │                                    supersedes Epic 3's old always-succeed
│   │                                    NoOpPaymentGatewayPort (deleted outright)
│   ├── StripePaymentGateway.java   — Phase 2: real stripe-java SDK calls against Stripe's
│   │                                    test-mode API (app.ecommerce.payment.gateway=stripe +
│   │                                    a real STRIPE_SECRET_KEY). Option A follow-up: charge()
│   │                                    creates an unconfirmed PaymentIntent (automaticPaymentMethods,
│   │                                    no confirm/paymentMethod/offSession) and returns its
│   │                                    client_secret — the shopper's own browser confirms it via
│   │                                    stripe.confirmPayment (see gui/CLAUDE.md), so no card ever
│   │                                    reaches this backend; checkStatus has no native
│   │                                    Stripe endpoint, so it replays the original charge request
│   │                                    under the same Idempotency-Key header instead — the one
│   │                                    reason this class depends on PaymentRepository (this replay
│   │                                    is also what makes OrderService.initiatePayment safe to
│   │                                    call again for the same order before the shopper confirms)
│   └── StripeFailureCategoryMapper.java — Phase 5: the Stripe decline-code -> PaymentFailureCategory
│       translation, extracted out of StripePaymentGateway (its original Phase 2 home) once
│       webhook.StripeWebhookService needed the identical mapping for an async decline — one
│       shared source of truth instead of two copies that could drift apart
├── api/PaymentConfigApi.java + api/impl/PaymentConfigController.java — Option A follow-up:
│   GET /api/v1/public/payment-config (permitAll, no business logic) — tells the checkout gui
│   which gateway is active and, for stripe, its publishable key (never the secret key) to hand
│   loadStripe(); publishableKey is null whenever gateway is mock. Reads config.PaymentProperties
│   (a code-quality-audit follow-up consolidating what used to be two separate @Value fields here,
│   plus three more across StripePaymentGateway/webhook.StripeWebhookService — see config/, below)
├── webhook/                     — Epic 4 Phase 5 (US-4.5): Stripe webhook handling, exposed
│   │                                directly on this service's own origin (never gateway-routed —
│   │                                see root CLAUDE.md's Routing section)
│   └── StripeWebhookService.java — one @Transactional handleWebhook(byte[] rawPayload, String
│       signatureHeader): verifies the signature (com.stripe.net.Webhook.constructEvent), ignores
│       any event type other than payment_intent.succeeded/payment_intent.payment_failed, then
│       delegates to package-private applyPaymentIntentEvent(...) — plain Java primitives/enums,
│       not Stripe's own Event/PaymentIntent types, which is what makes the dedup/correlate/resolve
│       logic unit-testable at all. Atomicity comes from transaction propagation, not manual
│       orchestration: applyPaymentIntentEvent calls orderstatus.PaymentHandoffService#resolvePayment
│       (a different bean's own @Transactional method), which joins this method's already-open
│       transaction instead of starting a new one, so the dedup-ledger insert, the Payment/Order
│       update, and the PAYMENT_SUCCEEDED/PAYMENT_FAILED outbox publish (Phase 4) all commit or
│       roll back together
├── shipping/                    — the checkout shipping-fee pricing seam, same "interface today,
│   │                                swap the implementation later" shape as payment/ above
│   ├── ShippingFeeCalculator.java     — GoF Strategy (Behavioral): calculate(lines, subtotal) ->
│   │                                       ShippingFeeQuote; CheckoutServiceImpl depends on this
│   │                                       interface only, never a concrete pricing rule
│   ├── ShippingFeeQuote.java           — record(fee, originalFee) — originalFee is what would
│   │                                       have been charged absent any promotional waiver, equal
│   │                                       to fee whenever nothing was waived; lets the GUI show
│   │                                       "was $5.00, now free" instead of a bare $0.00
│   ├── FreeOverThresholdShippingFeeCalculator.java — the active @Component bean today; free
│   │                                                   shipping once subtotal reaches
│   │                                                   app.ecommerce.checkout.free-shipping-threshold
│   │                                                   (default 50.00), else the same flat fee
│   │                                                   FlatRateShippingFeeCalculator always charged
│   └── FlatRateShippingFeeCalculator.java — the original strategy; a single fee regardless of cart
│                                              contents via app.ecommerce.checkout.flat-shipping-fee.
│                                              Kept as a reference implementation but carries no
│                                              @Component anymore (avoids two ambiguous candidates
│                                              for the same interface — re-add it, and remove it
│                                              from whichever strategy is active, to switch back)
├── security/                    — this app's own filter chain, independent of gateway's; pure
│   │                                OAuth2 resource server (Keycloak-backed, same as every other
│   │                                deployable — the old JJWT-based JwtVerifier/
│   │                                JwtAuthenticationFilter shown in earlier revisions of this doc
│   │                                are gone, see docs/CHANGELOG.md's Keycloak migration entries)
│   ├── SecurityConfig.java          — /api/v1/public/** permitAll, /api/v1/admin/** hasRole(ADMIN),
│   │                                    stateless, .oauth2ResourceServer(...) verifying bearer
│   │                                    tokens against Keycloak's JWKS — never issues tokens itself
│   │   (no local KeycloakRealmRoleConverter.java/KeycloakJwtAuthenticationConverter.java
│   │    anymore — both moved to infra.security as shared beans, see infra section above;
│   │    picked up via this module's existing @ComponentScan reaching infra. The shared
│   │    KeycloakJwtAuthenticationConverter builds the CustomOAuth2User principal directly
│   │    from the verified JWT's claims — sub stands in for userUuid — persists nothing.) This
│                                        module's own entities have no foreign key onto a user, so
│                                        the only real need was resolving the caller's identity/role,
│                                        fully answerable from the token alone (see this module's
│                                        own CLAUDE.md for the "Option C" reasoning)
├── config/web/WebMvcConfig.java  — registers infra's shared CurrentUserIdArgumentResolver — new
│                                    for Epic 2's cart (this module's first @CurrentUserId
│                                    consumer; Epic 1 had no entity with an owner column). No local
│                                    resolver class of this module's own — a local copy existed
│                                    briefly before moving to infra.security, see infra section above
├── service/
│   ├── ProductCategoryService.java / ProductService.java / ProductSearchService.java — return
│   │   entities, not REST DTOs; this module's own mapper/ does entity→response mapping (same
│   │   split as content-service)
│   ├── ProductCommands.java     — Create/Update input records (incl. nested VariantInput/
│   │   ImageInput) mirroring content-service's QuestionAnswerCommands
│   ├── ProductDescriptionSanitizer.java — plain @Component (no interface) wrapping OWASP Java
│   │   HTML Sanitizer; ProductServiceImpl.create/.update sanitize Product.description down to a
│   │   BLOCKS+FORMATTING+LINKS+IMAGES+TABLES allowlist before persisting — chosen over Markdown
│   │   (content-service's Article/QuestionAnswer format) since a shopper-facing description needs
│   │   layout Markdown can't do; sanitized on write, not read
│   └── impl/
│       ├── ProductCategoryServiceImpl.java / ProductServiceImpl.java — the latter enforces
│       │   at-least-one-variant, no duplicate SKU/sortOrder within a request, no SKU conflict
│       │   against existing variants, and consistent attribute keys across a product's variants;
│       │   publishes a PRODUCT_CHANGED OutboxEvent after every create/update/deactivate; sanitizes
│       │   description via ProductDescriptionSanitizer before every save
│       ├── ProductSearchServiceImpl.java — thin: trigram-threshold constant, blank-q handling,
│       │   calls the repository with an unsorted PageRequest (the native query bakes in its own
│       │   ORDER BY)
│       └── ProductChangedOutboxEventHandler.java — the PRODUCT_CHANGED handler; re-derives
│           ProductSearchView from current Product/ProductVariant state; deletes the row (rather
│           than updating it) when the product is deactivated or missing, since ProductSearchView
│           has no active column of its own
├── service/{Cart,CartLine,CartService}.java — Epic 2's cart (US-2.1–2.4): Cart/CartLine are plain
│   │   domain records, not entities (no table backs a cart — it lives entirely in Redis)
│   ├── impl/CartServiceImpl.java — one Redis hash per cart (cart:{userUuid}, variantId->quantity
│   │   via StringRedisTemplate); addItem increments (HINCRBY, not read-then-write); setQuantity's
│   │   0 branch removes the line and skips availability validation; 30-day TTL refreshed on every
│   │   mutation, never a read (US-2.4's deliberate abandoned-cart cleanup)
│   └── {CheckoutCommands,CheckoutPreview,CheckoutResult,CheckoutService}.java — Epic 2's checkout
│       half (US-2.5–2.7), a two-step preview+confirm flow on top of CartService; impl/
│       CheckoutServiceImpl.java re-validates fresh on confirm (never trusts a client-cached
│       preview), shares one requireCheckoutableCart guard (empty cart / all-lines-unavailable)
│       between preview and confirm, and clears the Redis cart only after orderRepository.save
│       succeeds; the shipping fee itself now comes from the injected shipping.ShippingFeeCalculator
│       seam (see that package above) rather than a flatShippingFee field on this class.
│       Epic 3 Phase 2 (US-3.1): confirm now calls ProductVariantRepository.reserve per line
│       before building the Order, in the same transaction — insufficient stock throws
│       ORDER_INSUFFICIENT_STOCK and rolls back the whole request; confirm also appends the
│       order's first OrderStatusHistory row (fromStatus null, toStatus PENDING). AddressBook
│       follow-up: confirm's shipping address now comes from a new CheckoutCommands.
│       AddressSelection (savedAddressId / adHocAddress / saveAddress / label) instead of a bare
│       AddressInput — resolveAddress prefers an existing SavedAddress (ownership re-checked),
│       otherwise validates the ad-hoc fields imperatively (no longer @NotBlank-enforceable);
│       maybeSaveAddressForFuture persists a "save for next time" address only after the order
│       already saved, wrapped in try/catch so a failure there can never roll back a real order.
│       Coupon feature Phase 2: preview/confirm both gained subtotalCouponCode/shippingCouponCode
│       params; new private resolveDiscounts calls CouponRedemptionService.resolve+
│       calculateDiscount for each non-null code independently before totals are built — preview
│       never redeems, confirm calls CouponRedemptionService.redeem for each non-null coupon only
│       after orderRepository.save succeeds (Mockito.inOrder-verified, same discipline as the
│       existing save-then-clear-cart ordering)
├── service/{SavedAddressCommands,SavedAddressService}.java / impl/SavedAddressServiceImpl.java —
│   the AddressBook feature: every method scoped to one owner (ownerUuid, the JWT sub claim,
│   mirroring OrderService's own convention — someone else's address id behaves exactly like a
│   nonexistent one). create() auto-defaults a caller's very first address regardless of the
│   makeDefault flag; delete() auto-promotes the most-recently-created remaining address when the
│   deleted one was the default; update() never touches the default flag at all (that's
│   setDefault()'s own dedicated job)
├── service/{CouponCommands,CouponService}.java / impl/CouponServiceImpl.java (ProductDiscount
│   feature, Phase 1: admin CRUD only, no redemption/validation yet). validateValue rejects a
│   non-positive value and, for PERCENTAGE coupons, a value over 100; validateDateRange rejects
│   endAt not after startAt when both are given (both imperative via Validator, not Bean
│   Validation, since they're cross-field rules). Code is normalized to uppercase and checked for
│   conflicts on create only; update has no code field at all (immutable after creation)
├── service/CouponRedemptionService.java / impl/CouponRedemptionServiceImpl.java (ProductDiscount
│   feature, Phase 2 — checkout-side eligibility/arithmetic/redemption, called by
│   CheckoutServiceImpl, no REST endpoint of its own). resolve(code, target, ownerUuid, subtotal)
│   normalizes the code then checks active/target-match/date-range/min-subtotal/global-and-per-user
│   redemption-count limits in order; calculateDiscount(coupon, baseAmount) is a separate method
│   since the discount is computed against a target-specific base amount (subtotal vs. shipping
│   fee) while minSubtotal is always checked against the cart subtotal regardless of target — the
│   raw calculation is then clamped to coupon.maxDiscountAmount (if set, DKP-0043 follow-up) before
│   the existing base-amount clamp, uniformly for both CouponType values;
│   redeem(coupon, order, ownerUuid, discountAmount) persists a CouponRedemption row — called only
│   by confirm, never preview, and only after the order itself has already saved. Follow-up:
│   listAvailable(target, ownerUuid) — the coupon-picker dialog's own backing query; active/
│   date-range/redemption-limit filtering, deliberately NOT minSubtotal (a browsable list shows
│   every offered coupon with its own condition rather than hiding ineligible ones)
├── service/CouponImageService.java / impl/CouponImageServiceImpl.java (ProductDiscount feature,
│   DKP-0044 follow-up) — not part of CouponService, mirroring ProductDescriptionImageService's own
│   split from ProductService: touches no existing Coupon row, so it works in create mode too;
│   delegates to infra's StorageService.uploadPublicImage and returns a permanent URL
├── service/OrderService.java / impl/OrderServiceImpl.java — Epic 3 Phases 3–5 (US-3.6–3.8, 3.3,
│   │   3.5): thin cancel(orderId, callerUuid)/ship(orderId)/deliver(orderId) wrappers around
│   │   orderstatus.OrderStatusHandlerRegistry (find-or-404, dispatch, save); cancel hides
│   │   ownership the same way ProductService.getActiveBySlug hides a deactivated slug. Also
│   │   initiatePayment(orderId, callerUuid) — orchestrates orderstatus.PaymentHandoffService's two
│   │   transactional steps around a payment.PaymentGatewayPort.charge call; deliberately not
│   │   itself @Transactional (a class-level annotation would let a crash mid-gateway-call roll
│   │   back the PAYMENT_PROCESSING marker OrderReconciliationJob depends on). Phase 5 added
│   │   getOrder(orderId, callerUuid)/listOrders(callerUuid, pageable), both @Transactional(readOnly).
│   │   A post-Epic-3 follow-up added listAllOrders(status, pageable) — the admin fulfillment
│   │   queue's own query (repository.spec.OrderSpecification-backed, no ownership check, unlike
│   │   listOrders)
├── service/seed/                — starter sample catalog (developer-swag theme), gated by
│   │                                app.seed.enabled
│   ├── ProductCategorySeeder.java  — extends infra's CsvSeeder<ProductCategory>; idempotency key
│   │                                    (and parent reference) is name itself (not a decoupled
│   │                                    seedId like content-service's seeders — a fixed-sample-
│   │                                    dataset simplification); CSV gained an optional
│   │                                    parentName column once ProductCategory gained hierarchy
│   │                                    support — seed data nests the 5 original categories under
│   │                                    2 new roots (Wearables, Desk & Drinkware)
│   ├── ProductTagSeeder.java       — extends infra's CsvSeeder<ProductTag>; mirrors
│   │                                    ProductCategorySeeder (name is the idempotency key, no
│   │                                    seedId, direct-repository persist, no ProductTagService
│   │                                    involved — tag creation has no outbox event to trigger)
│   ├── ProductAttributeSeeder.java — extends infra's CsvSeeder<ProductAttribute>; mirrors
│   │                                    ProductTagSeeder (name is the idempotency key, direct-
│   │                                    repository persist); values column is semicolon-joined,
│   │                                    list position becomes each value's displayOrder
│   ├── ProductCategoryAttributeSeeder.java — implements Seeder directly (one unit of work is a
│   │                                    whole category's complete schema, not one CSV row — mirrors
│   │                                    ProductSeeder's own "doesn't fit CsvSeeder" reasoning);
│   │                                    assigns size/color to Apparel, color/capacity to Drinkware,
│   │                                    packSize to Stickers — Office/Accessories deliberately left
│   │                                    unassigned (their sample variants' own "size"-like key
│   │                                    doesn't share one vocabulary with Apparel's); must run
│   │                                    before ProductSeeder, since a category's schema is enforced
│   │                                    against every variant seeded into it from that point on
│   ├── ProductSeeder.java          — implements Seeder directly (joins products.csv +
│   │                                    product_variants.csv by name); routes through
│   │                                    ProductService.create/deactivate, not a bare repository
│   │                                    save, so PRODUCT_CHANGED fires and ProductSearchView gets
│   │                                    populated; products.csv's optional tagNames column
│   │                                    (semicolon-joined names) resolves to ProductTag ids via
│   │                                    ProductTagRepository.findByNameIgnoreCase and feeds
│   │                                    ProductCommands.Create.tagIds — no separate assignment
│   │                                    seeder exists, assignment rides along with product creation
│   ├── ProductImageSeeder.java     — extends CsvSeeder<Void>; generates placeholder JPEGs
│   │                                    (PlaceholderImageGenerator, java.awt/ImageIO) and uploads
│   │                                    them through ProductService.uploadImage via a new
│   │                                    InMemoryMultipartFile (byte-array-backed MultipartFile —
│   │                                    Spring's MockMultipartFile is spring-test-scoped only)
│   ├── CouponSeeder.java           — extends infra's CsvSeeder<Coupon>; mirrors ProductTagSeeder
│   │                                    (code is the idempotency key — already the entity's own
│   │                                    real natural key, normalized to uppercase before the
│   │                                    existence check — no seedId, direct-repository persist, no
│   │                                    CouponService involved). 8 sample coupons covering every
│   │                                    CouponRedemptionService.resolve eligibility branch —
│   │                                    percentage/fixed, both CouponTarget values, min-subtotal,
│   │                                    redemption caps, an active and an expired date range, and
│   │                                    an inactive one
│   └── EcommerceDataSeedingRunner.java — ApplicationRunner, @ConditionalOnProperty
│                                           ("app.seed.enabled"), explicit
│                                           categories→tags→products→images→coupons order (tags
│                                           must exist before products.csv's tagNames column can
│                                           reference them by name; coupons are independent of
│                                           everything else here and run last by convention only),
│                                           same shape as content-service's/social-service's own
│                                           runners
├── mapper/                      — MapStruct: ProductCategoryMapper / ProductMapper (an abstract
│                                    class, not a plain interface — injects infra's StorageService
│                                    to resolve each ProductImage.storageKey into a presigned url
│                                    via @AfterMapping, same pattern as identity-service's
│                                    UserMapper; also maps ProductVariant→ProductVariantResponse
│                                    and ProductImage→ProductImageResponse for ProductResponse's
│                                    nested lists) / ProductSearchViewMapper (also an abstract class
│                                    now, resolving primaryImageStorageKey into a presigned
│                                    primaryImageUrl the same way — without it the storefront grid
│                                    would have nothing but an unusable private MinIO key to render)
│                                    / CartMapper (hand-written, not MapStruct — computes
│                                    subtotal/itemCount across only the available lines, real
│                                    aggregation logic MapStruct's per-field model doesn't fit;
│                                    toLineResponse(CartLine) extracted as its own public method
│                                    so CheckoutMapper can reuse it) / CheckoutMapper (also
│                                    hand-written, injects CartMapper for every cart-line shape it
│                                    surfaces — a preview's lines, and any lines dropped at confirm;
│                                    Epic 3 Phase 5 moved its OrderLine/Address mapping logic into
│                                    OrderMapper's public statics instead of a private copy)
│                                    / OrderMapper (Epic 3 Phase 5, hand-written — toResponse reads
│                                    Order.lines/statusHistory, relying on the default
│                                    spring.jpa.open-in-view=true the same way ProductMapper relies
│                                    on it for Product.variants/images) / ProductTagMapper (plain
│                                    MapStruct interface, no @AfterMapping needed) / SavedAddressMapper
│                                    (same shape, AddressBook feature) / AddressMapper (plain MapStruct
│                                    interface, code-quality-audit follow-up: toAddress(AddressInput)/
│                                    toAddress(SavedAddress) both need zero @Mapping overrides, since
│                                    both source shapes carry the identical nine fields in the
│                                    identical order as Address itself — replaces two hand-written
│                                    static toAddress copies CheckoutServiceImpl used to carry)
├── api/                         — REST layer
│   ├── ProductCategoryApi.java / ProductApi.java — admin CRUD (/api/v1/admin/**), incl.
│   │                                 GET /tree (roots with nested children, sorted by name —
│   │                                 mirrors content-service's CategoryApi#tree), plus
│   │                                 POST/DELETE .../variants/{id} and
│   │                                 POST/DELETE/PATCH .../images/{id} for independent
│   │                                 variant/image mutation (US-1.6), plus
│   │                                 POST .../images/upload (multipart file+sortOrder) — the real
│   │                                 upload path, backed by infra's StorageService; addImage
│   │                                 still exists for a caller that already knows a storage key
│   ├── ProductSearchApi.java    — public browse/search + GET /{slug} detail
│   │                                 (/api/v1/public/products, US-1.1/1.2/1.3/1.4)
│   ├── PublicProductCategoryApi.java — GET /api/v1/public/product-categories, a read-only
│   │                                 counterpart to ProductCategoryApi's admin-gated list — added
│   │                                 for the storefront's category filter rail, which a
│   │                                 non-admin/logged-out shopper can't reach the admin endpoint
│   │                                 for; delegates to the same ProductCategoryService.list(null)
│   ├── ProductTagApi.java        — /api/v1/admin/product-tags, admin-gated CRUD (paginated list,
│   │                                 unlike ProductCategoryApi's unpaginated one); assignment
│   │                                 itself travels with ProductApi's own create/update
│   │                                 (tagIds), not a dedicated attach/detach endpoint here
│   ├── ProductAttributeApi.java  — /api/v1/admin/product-attributes (DKP-0047, "Option B" global
│   │                                 attribute registry), admin-gated CRUD (paginated, mirrors
│   │                                 ProductTagApi's shape); category assignment travels with
│   │                                 ProductCategoryApi's own create/update (attributes field), not
│   │                                 a dedicated attach/detach endpoint here either
│   ├── CartApi.java              — /api/v1/cart (US-2.1–2.4), authenticated-only — no new
│   │                                 SecurityConfig rule needed (falls under the existing default
│   │                                 anyRequest().authenticated()); every mutating method returns
│   │                                 the freshly-resolved CartResponse, not just 200
│   ├── CheckoutApi.java          — /api/v1/checkout (US-2.5–2.7), authenticated-only, same rule as
│   │                                 CartApi; GET /preview (review) + POST /confirm (creates the
│   │                                 order, 201) — confirm's AddressRequest carries either an
│   │                                 existing SavedAddress id or a fresh one-off address
│   │                                 (AddressBook feature, DKP-0039). Coupon feature Phase 2:
│   │                                 preview gained subtotalCouponCode/shippingCouponCode query
│   │                                 params, AddressRequest gained matching body fields for
│   │                                 confirm — both optional, one per CouponTarget
│   ├── SavedAddressApi.java      — /api/v1/addresses (AddressBook feature), authenticated-only,
│   │                                 same rule as CartApi — but never admin-gated at all, unlike
│   │                                 every ProductTag/ProductCategory-style resource: an
│   │                                 AddressBook entry has exactly one legitimate owner. GET
│   │                                 (list mine, default-first), POST (create), PUT /{id},
│   │                                 DELETE /{id}, POST /{id}/set-default
│   ├── CouponApi.java             — /api/v1/admin/coupons (ProductDiscount feature, Phase 1),
│   │                                 admin-gated (existing /api/v1/admin/** rule, no SecurityConfig
│   │                                 change needed). CRUD only today: POST, PUT /{id}, DELETE
│   │                                 /{id}, GET /{id}, GET (paginated, q/active/target filters via
│   │                                 CouponSpecification) — no redemption/validation endpoint yet
│   ├── CouponImageApi.java       — POST /api/v1/admin/coupons/images/upload (DKP-0044 follow-up),
│   │                                 a separate resource from CouponApi (no couponId needed, works
│   │                                 in create mode too), nested under /api/v1/admin/coupons purely
│   │                                 so gateway's existing route already covers it — mirrors
│   │                                 ProductDescriptionImageApi's identical split from ProductApi
│   ├── CouponPickerApi.java      — GET /api/v1/coupons/available?target=&subtotal= (coupon-picker
│   │                                 follow-up) — a NEW top-level prefix (/api/v1/coupons/**,
│   │                                 distinct from admin's /api/v1/admin/coupons/**),
│   │                                 authenticated-shopper-facing (default anyRequest()
│   │                                 .authenticated() rule, no admin gate) — mirrors the
│   │                                 OrderApi/AdminOrderApi split; gateway gained a matching
│   │                                 /api/v1/coupons/** route in the same change
│   ├── StripeWebhookApi.java     — POST /webhooks/stripe (Epic 4 Phase 5, US-4.5) — a fresh
│   │                                 top-level prefix outside /api/v1/** entirely (Stripe's own
│   │                                 server calling us, never an end-user/admin client, no JWT);
│   │                                 permitAll() in SecurityConfig, never gateway-routed (see root
│   │                                 CLAUDE.md's Routing section). payload bound as byte[], not
│   │                                 String, so no HttpMessageConverter re-encodes the exact bytes
│   │                                 Stripe's HMAC signature was computed over
│   ├── OrderApi.java             — /api/v1/orders (Epic 3 Phase 5, US-3.3/3.5/3.6), authenticated-
│   │                                 only, same rule as CartApi; GET (list mine, paginated, most
│   │                                 recent first), GET /{id} (full status timeline),
│   │                                 POST /{id}/cancel, POST /{id}/pay (initiatePayment)
│   ├── AdminOrderApi.java        — /api/v1/admin/orders (Epic 3 Phase 5, US-3.7/3.8);
│   │                                 POST /{id}/ship, POST /{id}/deliver — a separate interface
│   │                                 from OrderApi, mirroring the ProductCategoryApi/
│   │                                 PublicProductCategoryApi split (same resource, different
│   │                                 audience/security rule). GET (list, optional ?status= filter,
│   │                                 sorted oldest-first) added as a post-Epic-3 follow-up once the
│   │                                 admin fulfillment GUI needed a way to find orders to act on —
│   │                                 no gateway change needed, /api/v1/admin/orders/** already
│   │                                 covers the bare GET the same way /api/v1/admin/products/**
│   │                                 already covers ProductApi.list
│   └── impl/                    — ProductCategoryController / ProductController /
│                                    ProductTagController (admin-gated automatically via this
│                                    module's own security/SecurityConfig /api/v1/admin/** rule) /
│                                    ProductSearchController / PublicProductCategoryController
│                                    (both public via that same config's /api/v1/public/** rule) /
│                                    CartController / CheckoutController / SavedAddressController /
│                                    OrderController / AdminOrderController (admin-gated the same
│                                    way ProductController is)
└── dto/                         — ProductCategoryResponse/CreateProductCategoryRequest/
                                     UpdateProductCategoryRequest/ProductCategoryTreeNodeResponse
                                     (all now parentId-aware), ProductResponse/
                                     CreateProductRequest/UpdateProductRequest,
                                     ProductVariantRequest/ProductVariantResponse,
                                     ProductImageRequest/ProductImageResponse,
                                     CartResponse/CartLineResponse/AddCartItemRequest/
                                     UpdateCartItemRequest,
                                     AddressRequest/AddressResponse/OrderLineResponse/
                                     CheckoutPreviewResponse/CheckoutConfirmResponse
                                     (AddressRequest now carries an optional savedAddressId/
                                     saveAddress/addressLabel — AddressBook feature, DKP-0039 —
                                     plus subtotalCouponCode/shippingCouponCode — Coupon feature
                                     Phase 2; CheckoutPreviewResponse gained a matching
                                     subtotalDiscountAmount field),
                                     UpdateProductImageSortOrderRequest,
                                     ProductSearchResponse,
                                     OrderStatusHistoryResponse/OrderResponse (Epic 3 Phase 5;
                                     OrderResponse gained subtotalDiscountAmount/
                                     subtotalCouponCode/shippingCouponCode — Coupon feature Phase 2;
                                     paymentStatus/paymentFailureCategory/paymentFailureMessage —
                                     Epic 4 Phase 7, US-4.7, a live OrderMapper lookup of the
                                     order's own Payment row; paymentFailureMessage is
                                     PaymentFailureCategory's own server-owned shopper copy, never
                                     the gateway's raw decline string),
                                     ProductTagResponse/CreateProductTagRequest/
                                     UpdateProductTagRequest,
                                     SavedAddressResponse/CreateSavedAddressRequest/
                                     UpdateSavedAddressRequest (AddressBook feature),
                                     CouponResponse/CreateCouponRequest/UpdateCouponRequest
                                     (ProductDiscount feature Phase 1; all three gained
                                     maxDiscountAmount/description in a DKP-0043 follow-up, then
                                     imageUrl in a DKP-0044 follow-up),
                                     CouponImageResponse (url only, mirrors
                                     ProductDescriptionImageResponse),
                                     AvailableCouponResponse (coupon-picker follow-up — leaner than
                                     CouponResponse, plus a request-computed eligible field)
```

Liquibase migrations: `ecommerce-service/.../database/sql/2026/0.0.2/202608040001__0.0.2__DKP-0023__add_ecommerce_catalog_tables.sql`
under this module's **own** changelog tree now (not `gateway`'s) — `PRODUCT_CATEGORY`, `PRODUCT`,
`PRODUCT_IMAGE`, `PRODUCT_VARIANT`, `PRODUCT_SEARCH_VIEW`, `OUTBOX_EVENT` (with its
`STATUS`/`ATTEMPT_COUNT`/`LAST_ERROR` columns), plus `CREATE SCHEMA ecommerce`, the `pg_trgm`
extension, and GIN indexes for `tsvector`/trigram/JSONB containment search on
`PRODUCT_SEARCH_VIEW`; `202608240001__0.0.2__DKP-0034__add_ecommerce_order_tables.sql` —
`CUSTOMER_ORDER` (named to dodge the `ORDER` reserved keyword, with the embedded `Address`
columns inline) and `ORDER_LINE`; and (Epic 3 Phase 1)
`202608300001__0.0.2__DKP-0035__add_order_reservation_and_status_history.sql` — widens
`CUSTOMER_ORDER.STATUS`'s `CHECK` to the full 8-value state machine, adds `IDEMPOTENCY_KEY`
(partial-unique-indexed)/`PAYMENT_PROCESSING_STARTED_AT`/`CANCEL_REQUESTED`, a
`(STATUS, DTE_CREATION)` index for the Phase-2 expiry/reconciliation jobs' poll queries, and the
new `ORDER_STATUS_HISTORY` table; and (Epic 3 Phase 5)
`202608300002__0.0.2__DKP-0036__add_customer_order_owner_uuid_index.sql` — adds
`IDX_CUSTOMER_ORDER_OWNER_UUID`, deferred until the "list my orders" query that actually needs it
was built; `202608310001__0.0.2__DKP-0037__add_product_category_parent_id.sql` — adds a
nullable, self-referential `PARENT_CATEGORY_ID` FK (+ index) to `PRODUCT_CATEGORY`, the
adjacency-list hierarchy support (see the entity note above); and
`202609010001__0.0.2__DKP-0038__add_product_tag_tables.sql` — adds `PRODUCT_TAG` and the explicit
join table `PRODUCT_TAG_ASSIGNMENT` (`UNIQUE(PRODUCT_ID, PRODUCT_TAG_ID)`), the Product Tags
many-to-many support (see the entity note above); and
`202609020001__0.0.2__DKP-0039__add_saved_address_table.sql` — adds `SAVED_ADDRESS` (own
`SAVED_ADDRESS_SEQ`, a plain btree index on `OWNER_UUID`, and a partial unique index
`WHERE IS_DEFAULT = TRUE` enforcing at most one default per owner), the AddressBook feature (see
the entity note above). All seven applied via the consolidated `services-liquibase` job in
`docker-compose.apps.yml` — see the Liquibase note above.

**Epic 3 (Order Lifecycle & Inventory) is now fully built — all 6 phases**, including the REST
surface (`OrderApi`/`AdminOrderApi`, Phase 5) — see `ecommerce-service/CLAUDE.md`'s own Epic 3
section for the full phase-by-phase detail. **Epic 4 (Payments) is now fully built too — all 8
phases**, including the real Stripe gateway adapter, outbox publishing, webhook handling, refund
on cancellation, user-facing failure reasons, and the `gui` wiring for the last one — see that
same file's own Epic 4 section. Not yet built: `ProductCategory` delete, and Epic 5
(reviews/recommendations). The `gateway`-side HTTP proxy, variant/image add/remove/reorder
endpoints, and Epic 2's checkout half (all listed as not yet built in earlier revisions of this
section) are all done now — see above.

**Test suite:** `src/test/java/.../service/impl/` (`ProductCategoryServiceImplTest`,
`ProductServiceImplTest`, `ProductSearchServiceImplTest`, `ProductChangedOutboxEventHandlerTest`,
`CheckoutServiceImplTest`) and `src/test/java/.../outbox/` (`OutboxEventDispatcherTest`,
`OutboxEventProcessorTest`) — plain JUnit 5/Mockito/AssertJ unit tests, 137 passing (Epic 3 Phase 2
added stock-reservation cases to `CheckoutServiceImplTest`; Phase 3 added a full `orderstatus/`
package test suite — one class per handler, plus registry/expiry-job/`OrderServiceImpl` tests;
Phase 4 added `payment/`'s own tests plus `PaymentHandoffServiceTest`/`OrderReconciliationJobTest`
and more cases on the Phase 3 handler/registry/`OrderServiceImpl` tests; Phase 5 added
`GetOrder`/`ListOrders` cases to `OrderServiceImplTest`, no dedicated mapper/controller tests —
matches this module's existing convention; Phase 6 added
`orderstatus/OrderLifecycleIntegrationTest`, driving the real `OrderStatusHandlerRegistry` wired
with every real handler through 6 multi-step scenarios — the one gap every other test's
one-handler-at-a-time isolation couldn't cover; a post-Epic-3 follow-up added
`OrderServiceImplTest.ListAllOrders` for the admin fulfillment queue), no Docker
needed. Plus
`src/test/java/.../repository/ProductSearchViewRepositoryIT` — a real Postgres Testcontainers
integration test for US-1.3/1.4's native `tsvector`/`pg_trgm`/JSONB-containment search matching,
which a mock can't verify. See `ecommerce-service/CLAUDE.md`'s test-suite note for the full
reasoning and the Docker caveat.

Compiles against `common` + `infra` as ordinary library dependencies; has **no** Maven dependency
on any other feature module, and none of them (including `gateway`) depend on it either — see
root `CLAUDE.md`'s dependency-order section for why Epic 5's originally-planned dependency on
`ai-service` needs rethinking now that this module is standalone. See `ecommerce-service/CLAUDE.md`
for the rules this module follows.

---

## dev-utils-service

A stateless developer-utility API — JSON format/validate, YAML↔JSON conversion, HTML/CSS/LESS/SCSS/
JS/ERB beautify+minify, XML validate/beautify+minify, JSON↔CSV conversion, SQL format+minify,
PHP↔JSON conversion, String Case Converter, Base64/URL/HTML-entity/PHP-serialize/ASCII↔Hex
encode/decode, Hash Generator, JWT Debugger, RegExp Tester, URL Parser, Cron Job Parser, Text Diff
Checker, Unix Time Converter, HTML Preview, Markdown Preview, HTML to TSX, Color Converter, and SVG
to CSS (`HtmlPreviewOperation`/`MarkdownPreviewOperation` — sanitize raw HTML, or Markdown converted
to HTML via commonmark-java, via a shared `service.impl.support.HtmlSanitizer` (jsoup's own
`Cleaner`/`Safelist`) so either is safe to render live in the GUI's sandboxed preview iframe;
`HtmlToTsxOperation`/`service.impl.support.HtmlToTsxConverter` — converts HTML into JSX-flavored
markup (branded "TSX," its own file-extension/naming choice — see that class's own Javadoc), no
sanitization, since its output is plain text, never rendered; `ColorConverterOperation`/
`service.impl.support.ColorConverter` — a hex/`rgb(...)`/`hsl(...)` color into HEX/RGB/HSL/a CSS
variable/Swift/Android at once, the one `OperationGroup.WEB` operation with a real invalid-input
failure path (`DevUtilsErrorCode.INVALID_COLOR`); `SvgToCssOperation` — SVG markup into a
`background-image: url("data:image/svg+xml,...")` CSS rule, percent-encoded via the same technique
`UrlEncodeOperation` uses; the six `OperationGroup.WEB` operations), and Lorem Ipsum Generator
(`LoremIpsumGeneratorOperation` — 1-20 paragraphs of classic placeholder text, always opening with
the traditional "Lorem ipsum dolor sit amet, consectetur adipiscing elit." sentence; the first
`OperationGroup.GENERATORS` operation with a real backend component — a client-side-only QR Code
Reader/Generator also lives in this group on the GUI side, with no operation class here at all).
This list has grown well past this file's own ASCII tree below in places — re-derive the exact
current operation set from `service/impl/*Operation.java` rather than trusting this tree's own
completeness for every entry.
**A standalone Spring Boot application built directly as standalone, not an extraction** — unlike
every module in the six sections above, this one never lived inside `gateway` at all, so there was
nothing to pull out (see root `CLAUDE.md`'s Long-term direction section). It's also the one
deployable in the whole reactor with genuinely nothing to persist and no authenticated caller.

```
dev-utils-service/src/main/java/com/ttg/devknowledgeplatform/devutils/
├── DevUtilsServiceApplication.java — @SpringBootApplication(exclude =
│                                      {DataSourceAutoConfiguration.class,
│                                      HibernateJpaAutoConfiguration.class}) +
│                                      @Import({JacksonConfig.class, TraceContextFilter.class,
│                                      GlobalExceptionHandler.class}). No Keycloak-related import,
│                                      no CurrentUserIdArgumentResolver — no authenticated
│                                      principal exists to resolve. The exclude isn't optional —
│                                      common's non-optional spring-boot-starter-data-jpa
│                                      dependency makes Spring Boot try to build a DataSource
│                                      regardless of entities mapped; left un-excluded, this app
│                                      failed to boot at all (found via a real @SpringBootTest).
├── security/
│   └── SecurityConfig.java        — deliberately permissive: .anyRequest().permitAll(), CSRF
│                                     disabled, stateless session policy. Exists specifically so
│                                     Spring Boot's autoconfigured default (HTTP Basic + a
│                                     generated per-boot password) never applies — this module
│                                     still needs spring-boot-starter-security on its classpath
│                                     regardless of authenticating no one, since common's shared
│                                     GlobalExceptionHandler needs spring-security-core's
│                                     AccessDeniedException/AuthenticationException classes
│                                     resolvable at context startup (see that class's own Javadoc).
│                                     No oauth2-resource-server/oauth2-client dependency at all —
│                                     nothing here ever verifies a JWT.
├── exception/
│   ├── DevUtilsErrorCode.java     — INVALID_JSON/INVALID_YAML/INVALID_XML/INVALID_CSV/
│   │                                 INVALID_PHP only. No INVALID_HTML/INVALID_CSS/INVALID_LESS/
│   │                                 INVALID_SCSS/INVALID_JS/INVALID_SQL — jsoup's parser
│   │                                 (HTML/ERB) and the shared CurlyBraceFormatter (CSS/LESS/
│   │                                 SCSS/JS)/SqlFormatter (SQL) are all deliberately lenient and
│   │                                 never throw on malformed input; StringCaseOperation is the
│   │                                 same story for a different reason (a pure text transform with
│   │                                 no notion of "invalid" input at all). XmlOperation/
│   │                                 CsvToJsonOperation/PhpToJsonOperation are the exceptions,
│   │                                 backed by real parsers (JAXP, Jackson's CsvMapper, this
│   │                                 module's own PhpArrayParser). JsonToCsvOperation/
│   │                                 JsonToPhpOperation both reuse INVALID_JSON — their input is
│   │                                 JSON either way.
│   └── ParsingExceptionMessages.java — friendlyMessage(JsonProcessingException): builds a clean,
│                                     noise-free message (getOriginalMessage() + the structured
│                                     getLocation(), never string-parsed off getMessage()) for the
│                                     3 JSON/YAML operations' catch blocks below to hand to
│                                     BusinessException — fixes a real bug where the raw Jackson
│                                     exception text (parser-internals diagnostics included) used
│                                     to leak straight to API callers; see dev-utils-service/
│                                     CLAUDE.md's own note for the full fix and gui/CLAUDE.md's
│                                     dev-utils section for the client-side story this started from.
├── config/
│   └── YamlMapperConfig.java      — a YAMLMapper @Bean, the YAML-side counterpart to infra's
│                                     shared ObjectMapper (JacksonConfig). Lives here, not infra —
│                                     this module is the only consumer today. Builder overrides 3
│                                     YAMLGenerator.Feature flags (WRITE_DOC_START_MARKER disabled,
│                                     MINIMIZE_QUOTES/INDENT_ARRAYS_WITH_INDICATOR enabled) — fixes
│                                     a real bug where YAMLMapper.builder().build()'s own stock
│                                     defaults diverged from conventional YAML output (a leading
│                                     "---", every string quoted regardless of need, a block
│                                     sequence's "-" at the same column as its parent key instead
│                                     of indented under it); see this class's own Javadoc.
├── service/
│   ├── DevUtilOperation.java      — one abstract method, group(): OperationGroup, plus the same
│   │                                 "Find Implementations" role infra's ApplicationEventHandler/
│   │                                 Seeder already play. Still deliberately not a shared
│   │                                 execute(...) signature — an earlier revision forced one
│   │                                 (execute(String, boolean)), which broke down once a genuinely
│   │                                 different-shaped future operation (Unix Time Converter, Number
│   │                                 Base Converter) was considered; nothing dispatches through this
│   │                                 interface polymorphically, so each operation still declares
│   │                                 whatever execute(...) shape fits it — group() is the one
│   │                                 exception, closer to Object#toString() than to a Strategy's
│   │                                 own execute(...). Deliberately abstract, not default — a
│   │                                 default OperationGroup group() { return FORMATTERS; } would
│   │                                 let a future non-formatter operation silently inherit the
│   │                                 wrong group if its author forgot to override it.
│   ├── OperationGroup.java        — enum (FORMATTERS/ENCODERS_DECODERS/INSPECTORS/WEB/GENERATORS),
│   │                                 each with a Title-Case getLabel() (the GUI applies CSS
│   │                                 text-transform, matching the existing "Tools" sidebar caption
│   │                                 convention). 18 operations declare FORMATTERS (16 original +
│   │                                 DateTimeToUnixOperation/UnixToDateTimeOperation — a
│   │                                 descriptively-named bidirectional pair like PhpToJson/
│   │                                 JsonToPhp, not ENCODERS_DECODERS's encode/decode vocabulary,
│   │                                 which doesn't read naturally for "convert a date into a
│   │                                 timestamp"); Base64Encode/
│   │                                 DecodeOperation, UrlEncode/DecodeOperation,
│   │                                 HtmlEntityEncode/DecodeOperation, PhpSerialize/
│   │                                 UnserializeOperation, and AsciiToHex/HexToAsciiOperation
│   │                                 declare ENCODERS_DECODERS instead — the concrete example
│   │                                 that group's own Javadoc named ahead of use ("a Base64/URL
│   │                                 encoder") landing for real, all five pairs, plus
│   │                                 HashGeneratorOperation (moved here from INSPECTORS per direct
│   │                                 request — a hash digest reads as a one-way encoding of a
│   │                                 value more than an "inspection" of one).
│   │                                 JwtDebuggerOperation/RegexTesterOperation/UrlParserOperation/
│   │                                 CronParserOperation/TextDiffOperation all declare
│   │                                 INSPECTORS — reads/tests a value rather than transforming it,
│   │                                 fulfilling that group's own "a JWT decoder" worked example
│   │                                 (UrlParserOperation originally declared WEB, moved here per
│   │                                 direct request; the other four were never WEB). HtmlPreview/
│   │                                 MarkdownPreview/HtmlToTsx/ColorConverter/SvgToCssOperation all
│   │                                 declare WEB (see this file's own dev-utils-service intro
│   │                                 paragraph above). GENERATORS now has
│   │                                 LoremIpsumGeneratorOperation, its own worked example
│   │                                 ("a future UUID/Lorem Ipsum generator") landing for real — the
│   │                                 GUI also has a client-side-only QR Code Reader/Generator in
│   │                                 this same group, but that one has no backend operation class
│   │                                 at all (see gui/CLAUDE.md's own dev-utils section).
│   └── impl/
│       ├── JsonFormatOperation.java     — execute(String input, boolean minify); validates +
│       │                                   pretty-prints (or, minified, compact-serializes) in one
│       │                                   pass (doubles as "JSON validate")
│       ├── YamlToJsonOperation.java     — execute(String input, boolean minify); injects both
│       │                                   shared mapper beans (ObjectMapper for its JSON output,
│       │                                   YAMLMapper for its YAML input)
│       ├── JsonToYamlOperation.java     — execute(String input) — no minify parameter at all;
│       │                                   jackson-dataformat-yaml has no single-line/flow-style
│       │                                   toggle, so there's nothing to accept
│       ├── HtmlBeautifyOperation.java   — execute(String input, boolean minify);
│       │                                   Jsoup.parseBodyFragment (not a full document) — a
│       │                                   snippet in yields a snippet out; minify maps to jsoup's
│       │                                   own prettyPrint(false) mode
│       ├── CssOperation.java            — execute(String input, boolean minify); delegates
│       │                                   entirely to support/CurlyBraceFormatter
│       ├── LessOperation.java           — same shape as CssOperation; reformats only — does not
│       │                                   compile LESS to plain CSS (variables/nesting/mixins
│       │                                   pass through as literal text)
│       ├── ScssOperation.java           — same shape as LessOperation, for SCSS's own extensions
│       ├── JsOperation.java             — same shape as CssOperation; see CurlyBraceFormatter's
│       │                                   own Javadoc for its Automatic Semicolon Insertion (ASI)
│       │                                   safety guarantee
│       ├── ErbOperation.java            — execute(String input, boolean minify); reuses
│       │                                   HtmlBeautifyOperation's jsoup approach, with every
│       │                                   <%...%> tag extracted to a random alphanumeric
│       │                                   placeholder before jsoup ever parses the input (jsoup
│       │                                   HTML-escapes text-node content on serialization, which
│       │                                   would otherwise corrupt the tag's own delimiters), then
│       │                                   restored verbatim afterward
│       ├── XmlOperation.java            — execute(String input, boolean minify); the one
│       │                                   operation in this batch backed by a real grammar parser
│       │                                   (JAXP, built into the JDK) — strips whitespace-only text
│       │                                   nodes then re-serializes via Transformer's indent mode;
│       │                                   XXE-hardened (disallows <!DOCTYPE> outright, disables
│       │                                   external entities/DTD loading, per the OWASP XXE
│       │                                   Prevention Cheat Sheet's JAXP baseline) since this is a
│       │                                   fully public, unauthenticated endpoint
│       ├── JsonToCsvOperation.java      — execute(String input) — no minify; JSON array of flat
│       │                                   objects (or a single object) → CSV, header = union of
│       │                                   every row's own field names in first-seen order, a
│       │                                   nested value is written as its own compact JSON string
│       │                                   in the cell (CSV can't represent nesting losslessly).
│       │                                   CsvMapper built with CsvGenerator.Feature
│       │                                   .STRICT_CHECK_FOR_QUOTING — Jackson's own default
│       │                                   quoting check is overly conservative (quotes a value
│       │                                   for containing any char below ASCII 45, e.g. a plain
│       │                                   space); this switches to RFC 4180-minimal quoting
│       ├── CsvToJsonOperation.java      — execute(String input, boolean minify); first row = the
│       │                                   header (Jackson CsvMapper); every cell comes back as a
│       │                                   JSON string — deliberately never infers a number — with
│       │                                   one narrow, direct-request exception: a cell that's
│       │                                   exactly true/false (case-insensitive) becomes a real
│       │                                   JSON boolean, via a new toCellValue helper; minify
│       │                                   controls pretty vs. compact JSON
│       ├── SqlFormatOperation.java      — execute(String input, boolean minify); delegates
│       │                                   entirely to support/SqlFormatter
│       ├── PhpToJsonOperation.java      — execute(String input, boolean minify); delegates the
│       │                                   actual parsing to support/PhpArrayParser (a real,
│       │                                   validating recursive-descent parser, not a lenient
│       │                                   reformatter), then serializes the resulting value tree
│       │                                   via the shared ObjectMapper
│       ├── JsonToPhpOperation.java      — execute(String input, boolean minify); delegates the
│       │                                   actual rendering to support/PhpArrayWriter; reuses
│       │                                   INVALID_JSON rather than its own error code
│       ├── StringCaseOperation.java     — execute(String input): StringCaseResponse — the one
│       │                                   operation in this batch whose return type isn't a
│       │                                   plain String; delegates entirely to
│       │                                   support/StringCaseConverter
│       ├── Base64EncodeOperation.java   — execute(String input); java.util.Base64's standard
│       │                                   (not URL-safe) encoder, UTF-8 bytes; the first operation
│       │                                   to declare OperationGroup.ENCODERS_DECODERS instead of
│       │                                   FORMATTERS; never throws (every string has a valid
│       │                                   encoding)
│       ├── Base64DecodeOperation.java   — execute(String input); java.util.Base64's standard
│       │                                   decoder (deliberately not the lenient MIME decoder —
│       │                                   never silently drops invalid characters), input
│       │                                   String#strip()ped first; throws BusinessException
│       │                                   wrapping INVALID_BASE64 (DEVUTILS_006) on malformed
│       │                                   input
│       ├── UrlEncodeOperation.java      — execute(String input); URLEncoder.encode(input, UTF_8)
│       │                                   with its own `+`-for-space divergence corrected to
│       │                                   `%20`; the second operation to declare
│       │                                   OperationGroup.ENCODERS_DECODERS; never throws (every
│       │                                   string has a valid percent-encoding)
│       ├── UrlDecodeOperation.java      — execute(String input); URLDecoder.decode(input, UTF_8);
│       │                                   throws BusinessException wrapping
│       │                                   INVALID_URL_ENCODING (DEVUTILS_007) on malformed
│       │                                   percent-encoding
│       ├── HtmlEntityEncodeOperation.java — execute(String input); escapes only & < > " ' into
│       │                                   &amp; &lt; &gt; &quot; &#39; (char-by-char, not
│       │                                   sequential String#replace calls); deliberately leaves
│       │                                   every other character (incl. non-ASCII, e.g. ©)
│       │                                   untouched — not a full named-entity table encoder;
│       │                                   never throws
│       ├── HtmlEntityDecodeOperation.java — execute(String input); one regex replaceAll pass
│       │                                   decoding the inverse set (plus &apos;/&#x27; as
│       │                                   alternate apostrophe spellings) exactly one level deep;
│       │                                   an unrecognized &...; sequence passes through
│       │                                   untouched; never throws — the one pair in this module
│       │                                   where neither direction has a matching
│       │                                   DevUtilsErrorCode
│       ├── HashGeneratorOperation.java — execute(String input): HashResponse — SHA-1/256/384/512
│       │                                   over the input's raw UTF-8 bytes (MessageDigest,
│       │                                   HexFormat.of() lowercase hex); declares
│       │                                   OperationGroup.ENCODERS_DECODERS (moved here from
│       │                                   INSPECTORS per direct request); never throws (all four
│       │                                   algorithms are guaranteed on every JDK)
│       ├── PhpSerializeOperation.java   — execute(String input); JSON → PHP's own serialize()
│       │                                   wire format (a:N:{...}) via support/PhpSerializeWriter;
│       │                                   reuses INVALID_JSON (same choice JsonToPhpOperation
│       │                                   makes) — genuinely distinct from PhpToJsonOperation/
│       │                                   JsonToPhpOperation's own array-literal-source-code
│       │                                   converters
│       ├── PhpUnserializeOperation.java — execute(String input); the inverse via
│       │                                   support/PhpSerializeParser; throws BusinessException
│       │                                   wrapping INVALID_PHP_SERIALIZED (DEVUTILS_008) on
│       │                                   malformed input; JSON output always pretty-printed, no
│       │                                   minify (deliberately, so a shared Minify control
│       │                                   wouldn't affect only one of the pair's two actions)
│       ├── AsciiToHexOperation.java     — execute(String input); the input's own UTF-8 bytes as
│       │                                   lowercase, space-separated hex pairs via
│       │                                   HexFormat.ofDelimiter(" "); never throws
│       ├── HexToAsciiOperation.java     — execute(String input); the inverse — strips whitespace,
│       │                                   parses via HexFormat.of().parseHex(...) (tolerant of
│       │                                   space-separated or unseparated hex); throws
│       │                                   BusinessException wrapping INVALID_HEX (DEVUTILS_009)
│       │                                   on an odd digit count or a non-hex character
│       ├── JwtDebuggerOperation.java    — execute(String input, boolean minify); the first
│       │                                   operation to declare OperationGroup.INSPECTORS. Splits
│       │                                   input on "." into exactly 3 segments (header/payload/
│       │                                   signature, RFC 7515 §3.1); Base64URL-decodes the first
│       │                                   two as UTF-8 JSON and re-embeds each as a real nested
│       │                                   object in the result; the signature segment is carried
│       │                                   through verbatim, never decoded or verified — this
│       │                                   module holds no key material, and this is a debugging
│       │                                   aid (mirroring jwt.io's own "Decoded" panel), not an
│       │                                   authentication check. Throws BusinessException wrapping
│       │                                   INVALID_JWT (DEVUTILS_010) on the wrong segment count,
│       │                                   an invalid-Base64URL segment, or a segment that decodes
│       │                                   to invalid JSON
│       ├── RegexTesterOperation.java   — execute(String pattern, String flags, String testText);
│       │                                   the second operation to declare
│       │                                   OperationGroup.INSPECTORS. Compiles pattern (translating
│       │                                   JS-style flags to Java's own Pattern constants; "g" is
│       │                                   handled separately as a loop-vs-single-match decision,
│       │                                   not a compile flag), then runs the actual match loop on
│       │                                   a dedicated virtual-thread executor with a 2-second
│       │                                   timeout (Future#get) — java.util.regex has no built-in
│       │                                   cancellation, and a confirmed-real (not theoretical)
│       │                                   ReDoS risk on this fully public endpoint needed an
│       │                                   explicit guard; see this class's own Javadoc for the
│       │                                   harness that found a genuinely exploitable pattern once
│       │                                   the textbook "evil regex" examples turned out not to
│       │                                   reproduce on a modern JDK. Every match returned
│       │                                   blank-line separated, or "No matches found." Throws
│       │                                   BusinessException wrapping INVALID_REGEX (DEVUTILS_011)
│       │                                   on a pattern that fails to compile, or REGEX_TIMEOUT
│       │                                   (DEVUTILS_012) on a timeout
│       ├── UrlParserOperation.java     — execute(String input, boolean minify); declares
│       │                                   OperationGroup.INSPECTORS (moved from WEB per direct
│       │                                   request). Backed by java.net.URI (a real parser, not a
│       │                                   hand-rolled split);
│       │                                   field names/shapes mirror the browser's own URL object
│       │                                   (protocol/username/password/hostname/port/pathname/
│       │                                   search/hash/origin) plus a `query` field that object
│       │                                   doesn't have (search parsed into a real JSON object).
│       │                                   port/origin both normalize away a scheme's own default
│       │                                   port (443 https, 80 http, etc.), matching every
│       │                                   browser's own URL.port/URL.origin; origin is the opaque
│       │                                   literal "null" for a non-network scheme. Throws
│       │                                   BusinessException wrapping INVALID_URL (DEVUTILS_013)
│       │                                   on a malformed URI or one with no scheme/host
│       ├── CronParserOperation.java    — execute(String input); declares
│       │                                   OperationGroup.INSPECTORS. Translates a standard
│       │                                   5-field cron expression into a plain-English
│       │                                   description; resolves each field to its concrete set
│       │                                   of matching values first (wildcard/range/step/list all
│       │                                   collapse to the same set when equivalent), classifies
│       │                                   the set via a sealed FieldValue interface + exhaustive
│       │                                   switch (Every/Single/ContiguousRange/SteppedRange/
│       │                                   ListOf), then composes minute+hour into one time
│       │                                   clause and day-of-month/month/day-of-week into their
│       │                                   own — day-of-month and day-of-week, when both
│       │                                   restricted, are joined with "or" (real POSIX OR
│       │                                   semantics). No minify (reuses TextRequest). Throws
│       │                                   BusinessException wrapping INVALID_CRON (DEVUTILS_014)
│       │                                   on the wrong field count or a malformed/out-of-range
│       │                                   field
│       ├── TextDiffOperation.java      — execute(String original, String updated):
│       │                                   TextDiffResponse; declares OperationGroup.INSPECTORS.
│       │                                   A classic bottom-up LCS (Longest Common Subsequence)
│       │                                   dynamic-programming diff — the same class of algorithm
│       │                                   git diff itself uses (a variant of Myers' algorithm) —
│       │                                   reconstructing a real CONTEXT/ADDED/REMOVED line
│       │                                   sequence, not a naive "every original line removed,
│       │                                   every updated line added" comparison. Rejects input
│       │                                   over MAX_LINES = 2000 lines (either side) before ever
│       │                                   running the O(n×m) algorithm — a cheap upfront
│       │                                   line-count check, unlike RegexTesterOperation's
│       │                                   own runtime-timeout mitigation (regex pattern cost isn't
│       │                                   knowable in advance the way input size is). Throws
│       │                                   BusinessException wrapping DIFF_INPUT_TOO_LARGE
│       │                                   (DEVUTILS_015) over that cap
│       ├── DateTimeToUnixOperation.java — execute(String dateTime, String zoneId):
│       │                                   TimestampResponse; declares OperationGroup.FORMATTERS
│       │                                   (a descriptively-named pair with UnixToDateTimeOperation
│       │                                   below, like PhpToJson/JsonToPhp, not
│       │                                   ENCODERS_DECODERS). dateTime accepted in
│       │                                   DateTimeFormatter.ISO_LOCAL_DATE_TIME shape — the exact
│       │                                   value an HTML <input type="datetime-local"> already
│       │                                   produces. zoneId resolved via
│       │                                   support/TimeZones#parse (blank defaults to UTC). Throws
│       │                                   BusinessException wrapping INVALID_DATE_TIME
│       │                                   (DEVUTILS_016) on a malformed dateTime, or
│       │                                   INVALID_TIME_ZONE (DEVUTILS_018) on an unrecognized
│       │                                   zoneId
│       ├── UnixToDateTimeOperation.java — execute(String timestamp, String zoneId):
│       │                                   DateTimeResponse; declares OperationGroup.FORMATTERS.
│       │                                   timestamp's own unit (seconds vs. milliseconds)
│       │                                   auto-detected by magnitude (< 10,000,000,000 → seconds,
│       │                                   else milliseconds) rather than a caller-supplied flag.
│       │                                   Renders one resolved instant 7 different ways at once
│       │                                   (local/UTC/ISO 8601/RFC 1123/SQL/relative/day-of-week)
│       │                                   plus the resolved epoch in both units — a real
│       │                                   departure from every other operation's single-
│       │                                   representation output. The relative-time phrase (e.g.
│       │                                   "3 hours ago") is a small bucketed algorithm
│       │                                   (formatRelative, package-private for direct test
│       │                                   access), not a library dependency. Throws
│       │                                   BusinessException wrapping INVALID_TIMESTAMP
│       │                                   (DEVUTILS_017) on an unparseable/out-of-range value, or
│       │                                   INVALID_TIME_ZONE (DEVUTILS_018) on an unrecognized
│       │                                   zoneId
│       └── support/
│           ├── CurlyBraceFormatter.java — beautify(String)/minify(String), static utility (not a
│           │                               DevUtilOperation itself). Shared by Css/Less/Scss/
│           │                               JsOperation — a lenient, brace/semicolon-driven textual
│           │                               reformatter (tracks brace-nesting depth, statement-
│           │                               ending semicolons, and keeps comments/string literals
│           │                               atomic), not a real per-language grammar parser — no
│           │                               single grammar exists across all four languages a Java
│           │                               library could parse uniformly. Never throws. See its own
│           │                               Javadoc for the full reasoning, including its JS/ASI
│           │                               line-break-safety guarantee, a running parenDepth
│           │                               counter + forward lookahead that spaces a declaration's
│           │                               `:` (`color:red` → `color: red`) while leaving a
│           │                               selector's own `:` untouched (`.a:hover`/`&:hover`
│           │                               stay unspaced), a same-line space normalized after `,`
│           │                               (`darken(@brand,10%)` → `darken(@brand, 10%)`), and a
│           │                               blank line inserted (via beginLine, tracking per-depth
│           │                               "has this block already emitted content" — not just
│           │                               depth 0) before any nested rule that follows other
│           │                               content in its own block, at any nesting depth
│           ├── SqlFormatter.java        — beautify(String)/minify(String), static utility, shared
│           │                               only by SqlFormatOperation today — a lenient, keyword-
│           │                               driven pretty-printer, not a real SQL-grammar parser or
│           │                               a specific dialect. Every recognized keyword uppercases
│           │                               (TOP_LEVEL_CLAUSE/BODY_BREAK/INLINE roles — see its own
│           │                               Javadoc); TOP_LEVEL_CLAUSE keywords (SELECT/FROM/WHERE/
│           │                               etc.) get their own fresh line with an indented body;
│           │                               BODY_BREAK (JOIN variants, AND, OR) breaks within that
│           │                               body's own indent, not a new top-level line; a comma
│           │                               now splits a list one item per line, scoped to the
│           │                               current clause's own base paren depth (so a function
│           │                               call's own argument-list comma stays inline). A function
│           │                               name (COUNT/SUM/AVG/...) is never uppercased — it's an
│           │                               identifier, not a keyword. Never throws. See its own
│           │                               Javadoc for the full reasoning, including why `(` never
│           │                               gets a leading space and the one known, accepted
│           │                               imprecision (a scalar subquery inside a SELECT list)
│           ├── PhpArrayParser.java      — parse(String): Object, a real recursive-descent parser
│           │                               (bracket `[...]` or legacy `array(...)` syntax) into a
│           │                               plain Map/List/String/Number/Boolean/null value tree;
│           │                               throws PhpParseException (nested static class, message
│           │                               already carries a "(line N, column M)" location) on
│           │                               malformed input. Tolerates a full <?php ... ; snippet,
│           │                               not just the bare array literal
│           ├── PhpArrayWriter.java      — write(JsonNode, boolean minify): String, the JSON→PHP
│           │                               counterpart — renders a JsonNode tree as a <?php
│           │                               return ...; snippet PhpArrayParser can read back in
│           ├── PhpSerializeWriter.java  — write(JsonNode): String — JSON → PHP's serialize()
│           │                               wire format (a:N:{...}/s:L:"..."/i:N;/d:N;/b:0-1;/N;),
│           │                               not PHP source code (unlike PhpArrayWriter); string
│           │                               lengths counted in UTF-8 bytes, not Java chars
│           ├── PhpSerializeParser.java  — parse(String): Object, the exact inverse; walks a
│           │                               string's own declared byte length one Unicode code
│           │                               point at a time (not one char) so a surrogate pair
│           │                               isn't split; throws PhpSerializeParseException (a real
│           │                               line/column location) on malformed input
│           ├── StringCaseConverter.java — convert(String): StringCaseResponse, shared only by
│           │                               StringCaseOperation today — splits text into words
│           │                               (delimiter- and camelCase/acronym-boundary-aware) and
│           │                               re-joins them into all 7 case variants. Never throws
│           ├── JsonNodeIo.java          — readTree(ObjectMapper, String, ErrorCode): JsonNode /
│           │                               write(ObjectMapper, Object, boolean minify, ErrorCode):
│           │                               String, two static helpers factoring out duplicated
│           │                               "parse JSON, clean-message on failure" / "pretty vs.
│           │                               minify serialize" blocks that used to be copy-pasted
│           │                               across 7 operation classes
│           ├── ConventionalJsonPrettyPrinter.java — a DefaultPrettyPrinter used by JsonNodeIo.write
│                                           in place of writerWithDefaultPrettyPrinter(), fixing 4
│                                           ways Jackson's own default diverges from conventional
│                                           JSON formatting (space on both sides of `:`, single-line
│                                           space-padded arrays, `[ ]`/`{ }` for empty containers,
│                                           and a platform-dependent CRLF/LF line ending) — the one
│                                           support class in this module with its own dedicated test
│                                           file, since it carries real logic worth testing directly
│           ├── TextScanning.java        — indexOfOrEnd(String, String, int)/indexOfOrEnd(String,
│           │                               char, int), package-private (used only within this same
│           │                               support package) — the "find needle, or the end of the
│           │                               string if it's never found" pair CurlyBraceFormatter/
│           │                               SqlFormatter/PhpArrayParser had each defined
│           │                               independently before this extraction
│           ├── ParserLocations.java     — locationSuffix(String, int): String, package-private —
│           │                               the "(line N, column M)" line/column-counting loop
│           │                               PhpArrayParser/PhpSerializeParser had each defined
│           │                               independently in their own errorAt before this
│           │                               extraction
│           └── TimeZones.java           — parse(String zoneId): ZoneId, public (not package-
│                                           private — called directly by DateTimeToUnixOperation/
│                                           UnixToDateTimeOperation one package up, the same
│                                           visibility CurlyBraceFormatter/SqlFormatter already
│                                           have for the same reason). Blank/null defaults to UTC;
│                                           a real IANA id resolves normally; anything else throws
│                                           INVALID_TIME_ZONE (DEVUTILS_018). Extracted the moment
│                                           the second call site landed (both operations need the
│                                           identical resolution), not pre-emptively for one
├── dto/
│   ├── DevUtilsLimits.java        — MAX_INPUT_LENGTH = 100_000, shared by every request DTO's
│   │                                 @Size constraint — the one fully public, unauthenticated
│   │                                 endpoint in the reactor, so a finite input-size bound matters
│   ├── MinifiableTextRequest.java — input (@NotBlank @Size(max=MAX_INPUT_LENGTH))/minify; backs
│   │                                 every operation with a real minify concept (json/format,
│   │                                 yaml-to-json, html/beautify, css/beautify, less/beautify,
│   │                                 scss/beautify, js/beautify, erb/beautify, xml/beautify,
│   │                                 csv-to-json, sql/format, php-to-json, json-to-php, jwt/debug,
│   │                                 url/parse)
│   ├── TextRequest.java           — input only (same @Size cap); backs every operation with no
│   │                                 minify concept: json-to-yaml/json-to-csv, string-case/convert/
│   │                                 hash/generate, every Encoders/Decoders encode/decode pair
│   │                                 (base64/url/html-entity/php-serialize/hex), and cron/parse —
│   │                                 none of which has a distinct "compact form" to toggle
│   ├── RegexTestRequest.java      — pattern/flags/testText (@Size(max=16) on flags, @NotBlank
│   │                                 @Size(max=MAX_INPUT_LENGTH) on the other two) — the first
│   │                                 request DTO with 3 genuinely separate fields rather than
│   │                                 "text in, a minify flag"; backs regexp/test only
│   ├── TextDiffRequest.java       — original/updated (@Size(max=MAX_INPUT_LENGTH) each,
│   │                                 deliberately no @NotBlank on either — comparing against a
│   │                                 blank/absent value is a legitimate, common diff); backs
│   │                                 text-diff/compare only
│   ├── DateTimeToTimestampRequest.java — dateTime/zoneId (dateTime @NotBlank @Size(max=64);
│   │                                 zoneId @Size(max=64), deliberately no @NotBlank — blank
│   │                                 defaults to UTC via support/TimeZones); backs
│   │                                 datetime-to-timestamp only
│   ├── TimestampToDateTimeRequest.java — timestamp/zoneId (timestamp @NotBlank @Size(max=32);
│   │                                 zoneId same no-@NotBlank shape as above); backs
│   │                                 timestamp-to-datetime only
│   ├── DevUtilResponse.java       — output; shared by every single-string-output operation, not a
│   │                                 rule going forward
│   ├── StringCaseResponse.java    — camelCase/pascalCase/snakeCase/kebabCase/constantCase/
│   │                                 titleCase/sentenceCase — the first operation whose output was
│   │                                 genuinely richer than one string, so it got its own type
│   │                                 instead of being forced into DevUtilResponse
│   ├── HashResponse.java          — sha1/sha256/sha384/sha512, the second operation with a
│   │                                 genuinely richer-than-one-string response
│   ├── TextDiffResponse.java      — lines (List<DiffLine>)/addedCount/removedCount/
│   │                                 unchangedCount, with a nested DiffLineType enum
│   │                                 (CONTEXT/ADDED/REMOVED) and DiffLine record (type/text) — the
│   │                                 third operation with a genuinely richer-than-one-string
│   │                                 response, needed here specifically to avoid lossily
│   │                                 formatting a real line-by-line structure into a string only
│   │                                 to re-parse it apart again on the GUI side
│   ├── TimestampResponse.java     — epochSeconds/epochMillis, the same real-world instant in both
│   │                                 units at once
│   └── DateTimeResponse.java      — local/utc/iso8601/rfc1123/sql/relative/dayOfWeek/
│                                     epochSeconds/epochMillis — the fourth operation with a
│                                     genuinely richer-than-one-string response, and a real
│                                     departure from every other operation's single-representation
│                                     output (one resolved instant rendered 7 different ways at
│                                     once)
└── api/
    ├── DevUtilsApi.java           — POST /api/v1/dev-utils/{json/format,yaml-to-json,
    │                                 json-to-yaml,html/beautify,css/beautify,less/beautify,
    │                                 scss/beautify,js/beautify,erb/beautify,xml/beautify,
    │                                 json-to-csv,csv-to-json,sql/format,php-to-json,json-to-php,
    │                                 string-case/convert,base64/encode,base64/decode,url/encode,
    │                                 url/decode,html-entity/encode,html-entity/decode,
    │                                 hash/generate,php-serialize/serialize,
    │                                 php-serialize/unserialize,hex/encode,hex/decode,
    │                                 jwt/debug,regexp/test,url/parse,cron/parse,
    │                                 text-diff/compare,datetime-to-timestamp,
    │                                 timestamp-to-datetime}. Every endpoint
    │                                 is public — no @CurrentUserId, no authenticated principal
    │                                 at all.
    └── impl/DevUtilsController.java — implements DevUtilsApi; injects each operation by its
                                        concrete type (no enum-keyed registry — one fixed endpoint
                                        per operation leaves no runtime dispatch decision to make)

dev-utils-service/
├── Dockerfile                     — multi-stage build, port 8087, mirrors the other six services'
│                                     shape exactly (same poms-only-then-sources COPY pattern)
└── src/main/resources/
    └── application.yml            — server.port 8087, no datasource/Keycloak config of any kind
```

No schema, no Liquibase changelog, no entry in `services-liquibase`'s migration loop, no
`depends_on` in its own `docker-compose.apps.yml` block at all. `gateway`'s own `SecurityConfig`
needed a matching `.requestMatchers("/api/v1/dev-utils/**").permitAll()` carve-out (this app gates
`/api/v1/**` behind `.anyRequest().authenticated()` before ever proxying anywhere, so a public
downstream service needs its own carve-out at that layer too) — see `gateway/CLAUDE.md`'s
`routing/` section. Full detail, including the two-layer public-endpoint reasoning and the
`common.exception.GlobalExceptionHandler` classpath dependency that makes
`spring-boot-starter-security` unavoidable here despite authenticating no one: `dev-utils-service/CLAUDE.md`.

---

## dev-practice-service

A LeetCode/NeetCode-style coding practice platform: a problem catalog with an admin-managed test
suite, plus LeetCode-style method-signature submission judging via a self-hosted Judge0 instance
(Phase 1 — catalog + persistence; Phase 2 — actual judging — both now built). **Built directly as a
standalone Spring Boot application from day one, like `dev-utils-service`** — never embedded in
`gateway`, so not part of the (closed) microservices-extraction-plan project — but unlike
`dev-utils-service`, it does persist its own schema and does verify JWTs, since a problem catalog
and per-user submission history are genuine stateful, ownership-scoped data. Own
`DevPracticeServiceApplication` entry point, own `dev_practice` Postgres schema, own port (`8088`),
own Liquibase changelog (`DKP-0052` Phase 1, `DKP-0053` Phase 2, additive-only). Routed through
`gateway`'s `routing/GatewayRoutesConfig` (`devPracticeServiceRoutes()`) —
`/api/v1/admin/problems/**` and `/api/v1/public/problems/**` (incl. `/starter-code`) are two more
resource segments under the already-shared `/api/v1/admin/**`/`/api/v1/public/**` prefixes;
`/api/v1/submissions/**` is a genuinely new top-level prefix.

**No local `User` copy** — same "Option C" shape as `task-service`/`content-service`/`ai-service`:
`Problem.authorUuid`/`Submission.userUuid` are plain columns compared directly against the caller's
verified JWT `sub` claim, never a `@ManyToOne User` foreign key.

**Submissions are LeetCode-style method bodies, not full stdin/stdout programs** — a deliberate,
harder-than-necessary choice confirmed directly with the user over the simpler competitive-
programming-judge shape (see the `project_dev_practice_service_module` memory). This is why
`Problem` carries a `methodName`/`returnType`/ordered `parameters` signature and why
`TestCase.input`/`expectedOutput` are JSON-encoded argument/return values.

```
dev-practice-service/src/main/java/com/ttg/devknowledgeplatform/devpractice/
├── DevPracticeServiceApplication.java — @SpringBootApplication + @EnableAsync;
│                                        @Import({JacksonConfig, TraceContextFilter, SlugServiceImpl,
│                                        KeycloakRealmRoleConverter, KeycloakJwtAuthenticationConverter,
│                                        CurrentUserIdArgumentResolver, GlobalExceptionHandler,
│                                        AsyncEventThreadPoolConfig, PollingTemplate});
│                                        @EnableConfigurationProperties({AsyncEventThreadPoolProperties,
│                                        JudgeClientProperties}) — no broad @ComponentScan into infra
│                                        (see root CLAUDE.md's "Post-extraction hardening");
│                                        AsyncEventThreadPoolConfig/@EnableAsync added in Phase 2 once
│                                        SubmissionJudgeEventListener became this module's first real
│                                        AsyncEventHandler subclass (Phase 1 dispatched no events)
├── security/
│   └── SecurityConfig.java            — this app's own filter chain: /api/v1/public/** permits
│                                         all, /api/v1/admin/** requires ROLE_ADMIN, everything
│                                         else (/api/v1/submissions/**) requires authentication
│                                         only — ownership, not role, scopes a caller to their own
│                                         submissions
├── config/
│   ├── web/WebMvcConfig.java          — registers infra's shared CurrentUserIdArgumentResolver as
│   │                                     a HandlerMethodArgumentResolver (a WebMvcConfigurer bean,
│   │                                     not just an @Import) so @CurrentUserId parameters resolve
│   ├── Judge0RestClientConfig.java    — @Bean RestClient judge0RestClient: base URL, connect/read
│   │                                     timeouts (ClientHttpRequestFactories), RapidAPI headers
│   │                                     only when a key is set — transport wiring kept out of
│   │                                     Judge0Client so tests can bind a MockRestServiceServer
│   ├── SubmissionSweeperProperties.java — record, app.submissions.sweeper.stale-after (default
│   │                                     PT10M); poll-interval/initial-delay stay @Scheduled placeholders
│   └── JudgeClientProperties.java     — app.judge0.* (base-url, rapid-api-key, rapid-api-host,
│                                         max-batch-size (default 20 = Judge0's own limit),
│                                         poll-interval-ms, max-poll-attempts,
│                                         cpu-time-limit-seconds, connect-timeout, read-timeout,
│                                         retry.{max-attempts, initial-interval, multiplier,
│                                         max-interval} — equal intervals = fixed backoff,
│                                         max < initial rejected at startup — and language-ids: a
│                                         Map<ProgrammingLanguage, Integer> of Judge0 language_ids —
│                                         externalized here rather than hardcoded on
│                                         ProgrammingLanguage itself, both to keep that domain enum
│                                         vendor-neutral and because these ids are per-deployment
│                                         and unverified, so a wrong one is fixable via env var)
├── entity/
│   ├── Problem.java                   — title, slug (unique, via infra's SlugService), description
│   │                                     (TEXT), difficulty (Difficulty), status; domain methods
│   │                                     isPublished() and publish() (stamps publishedAt once)
│   │                                     (common.enums.ContentStatus — reused as-is, same
│   │                                     DRAFT/PUBLISHED/ARCHIVED shape content-service's
│   │                                     Article/QuestionAnswer already use), authorUuid (String,
│   │                                     plain column), publishedAt (Instant, nullable),
│   │                                     methodName (String), returnType (ParamType), parameters
│   │                                     (List<MethodParameter>, @OneToMany, cascade ALL +
│   │                                     orphanRemoval, ordered by position), testCases
│   │                                     (List<TestCase>, same cascade shape, ordered by id),
│   │                                     contractVersion (Integer, default 1 — bumped on any
│   │                                     signature/test-data change; not the @Version column)
│   ├── MethodParameter.java           — problem (@ManyToOne), name (String), type (ParamType),
│   │                                     position (Integer) — a signature's parameter order is
│   │                                     semantically load-bearing, hence explicit position over
│   │                                     insertion-id ordering
│   ├── TestCase.java                  — problem (@ManyToOne), input (TEXT — JSON array of argument
│   │                                     values in Problem.parameters order), expectedOutput (TEXT
│   │                                     — single JSON-encoded value of Problem.returnType's
│   │                                     shape), sample (Boolean — true = shown as a worked
│   │                                     example, false = hidden, judge-only)
│   ├── ProblemTag.java                — topic tag (Array, Math, ...): name (case-insensitively
│   │                                     unique via a LOWER(NAME) index), slug. Flat, no
│   │                                     back-reference collection (nothing navigates tag → problems)
│   ├── ProblemTagAssignment.java      — explicit join entity problem ↔ tag (audit columns), owned
│   │                                     by Problem.tagAssignments (cascade ALL, orphanRemoval);
│   │                                     @BatchSize on problemTag so a page of problems resolves
│   │                                     its tags in one IN (...) query
│   ├── ProblemSolution.java           — one editorial approach: problem, title, explanation (Markdown,
│   │                                     TEXT), position; codes (cascade, orphanRemoval);
│   │                                     verifiedCode() = REFERENCE + ACCEPTED + current
│   │                                     contractVersion runs, by language — the learner filter
│   ├── ProblemSolutionCode.java       — explicit join approach ↔ REFERENCE submission (code is
│   │                                     linked, never copied); @BatchSize on submission
│   ├── StudyPlan.java                 — aggregate root: name, slug (unique), description (TEXT),
│   │                                     position (overview order); sections (@OrderBy position,
│   │                                     cascade ALL, orphanRemoval); addSection() numbers 0..n-1
│   ├── StudyPlanSection.java          — free-text chapter (title, description, position) — not a
│   │                                     ProblemTag link (plans group by topic/week/day); problems
│   │                                     (ordered, cascade); addProblem(); publishedProblems() is
│   │                                     the one "never show drafts" filter
│   ├── StudyPlanProblem.java          — explicit join section ↔ problem with its own position;
│   │                                     @BatchSize on problem (one IN (...) query per plan)
│   └── Submission.java                — problem (@ManyToOne), userUuid (String, plain column),
│                                         language (ProgrammingLanguage), sourceCode (TEXT), status
│                                         (SubmissionStatus, default PENDING — transitions once
│                                         SubmissionJudgeEventListener judges it), passedTestCases/
│                                         totalTestCases (Integer, nullable), errorMessage (TEXT,
│                                         nullable), kind (SubmissionKind, default USER),
│                                         contractVersion (Integer, nullable — the problem's
│                                         contractVersion stamped when judging starts),
│                                         publishOnAccept (Boolean, default false — REFERENCE: publish
│                                         the DRAFT problem once ACCEPTED), runtimeMs/memoryKb
│                                         (Integer, nullable — ACCEPTED only: slowest test's CPU ms /
│                                         highest peak memory KB, from Judge0's time/memory)
├── enums/
│   ├── Difficulty.java                — EASY, MEDIUM, HARD; deliberately not
│   │                                     common.enums.QuestionDifficulty
│   │                                     (BEGINNER/INTERMEDIATE/ADVANCED) — a coincidental
│   │                                     three-value shape from a different domain
│   ├── OutputOrder.java               — ORDERED, ANY_ORDER (DKP-0062): whether the judge sorts
│   │                                     every array level of both outputs before comparing
│   ├── ParamType.java                 — INT, LONG, DOUBLE, BOOLEAN, STRING, INT_ARRAY,
│   │                                     DOUBLE_ARRAY, BOOLEAN_ARRAY, STRING_ARRAY, INT_MATRIX,
│   │                                     STRING_LIST_LIST (Java List<List<String>>) —
│   │                                     the closed value-shape vocabulary every method signature
│   │                                     and every harness.LanguageHarness is restricted to
│   ├── ProgrammingLanguage.java        — plain JAVA/PYTHON/JAVASCRIPT, no vendor-specific detail —
│   │                                     Judge0's own language_id mapping was moved out to
│   │                                     config.JudgeClientProperties#getLanguageIds()
│   │                                     (app.judge0.language-ids.*) once it became clear a
│   │                                     Judge0-specific id didn't belong on a domain enum used
│   │                                     well beyond the judge subsystem — see the enum's own
│   │                                     Javadoc and Judge0Client's own Javadoc
│   ├── SubmissionStatus.java           — PENDING, RUNNING, ACCEPTED, WRONG_ANSWER, COMPILE_ERROR,
│   │                                     RUNTIME_ERROR, TIME_LIMIT_EXCEEDED, JUDGE_ERROR (the judge
│   │                                     backend failed — not a verdict on the code) — Phase 2's
│   │                                     SubmissionJudgeEventListener now actually produces every
│   │                                     value, not just PENDING
│   ├── SubmissionKind.java             — USER (learner attempt) / REFERENCE (admin verification
│   │                                     run; allowed on DRAFT, hidden from the user API)
│   ├── ProblemProgressStatus.java      — ATTEMPTED / SOLVED: a learner's standing on a problem,
│   │                                     derived from their USER submissions, never stored
│   └── ExpectedSource.java             — SAMPLE / REFERENCE / REFERENCE_FAILED / UNAVAILABLE: where a
│                                         Run case's expected answer came from (or why there's none)
├── harness/
│   ├── LanguageHarness.java            — abstract; final buildProgram(problem, userCode) is the fixed
│   │                                     prelude → user-code → generated-main skeleton; the
│   │                                     prelude/main/starter parts are JMustache templates loaded
│   │                                     from resources/harness/{language}/ and compiled once at
│   │                                     construction (fail-fast at startup); user code is
│   │                                     concatenated, never passed through Mustache; per-type
│   │                                     syntax comes from the subclass's TypeRenderer
│   ├── TypeRenderer.java                — Strategy interface: ParamType → TypeSyntax for one
│   │                                     language; implementations use an exhaustive switch (no
│   │                                     default) so a new ParamType is a compile error until
│   │                                     every language handles it
│   ├── TypeSyntax.java                  — record(declaration, jsonConverter) — jsonConverter is
│   │                                     Java-only (JsonMini.toIntArray etc.), null elsewhere
│   ├── JavaTypeRenderer.java / PythonTypeRenderer.java / JavaScriptTypeRenderer.java
│   │                                   — one line per ParamType per language
│   ├── JavaLanguageHarness.java         — constructor-only: JAVA + JavaTypeRenderer + the
│   │                                     `jsonMini` include (resources/harness/java/JsonMini.java,
│   │                                     embedded verbatim — Judge0's Java runtime has no
│   │                                     application classpath, so no Jackson); generates JsonMini +
│   │                                     user's `class Solution` (non-public, matches Judge0's
│   │                                     one-public-class-per-file requirement) + `public class Main`
│   ├── PythonLanguageHarness.java       — constructor-only; stdlib json/typing, no embedded helper
│   ├── JavaScriptLanguageHarness.java   — constructor-only; native JSON.parse/JSON.stringify;
│   │                                     follows real LeetCode's own `var fn = function(){}`
│   │                                     convention; its starter template switches delimiters to
│   │                                     <% %> so JSDoc's {type} braces don't collide with Mustache
│   ├── LanguageHarnessRegistry.java     — Map<ProgrammingLanguage, LanguageHarness> built from every
│   │                                     LanguageHarness @Component Spring finds
│   ├── SignatureNameValidator.java      — @Component; method/parameter names must match
│   │                                     IDENTIFIER_REGEX (ASCII letter first — `_` prefix is the
│   │                                     harnesses' own namespace), not be in ANY harness's
│   │                                     reservedNames() (loaded from reserved-names.txt), and be
│   │                                     unique → PROBLEM_INVALID_IDENTIFIER /
│   │                                     PROBLEM_DUPLICATE_PARAMETER_NAME; run by ProblemServiceImpl
│   │                                     on create/update
│   ├── SignatureTemplateParser.java     — Strategy interface: read a code template's signature
│   │                                     (method name, return type, parameters) → ParsedSignature
│   ├── JavaSignatureTemplateParser.java — JavaParser AST (full class or bare method; exactly one
│   │                                     non-static method; must be in class Solution). Note:
│   │                                     JavaParser 3.28 wraps a bare method in a synthetic
│   │                                     `$COMPACT_CLASS` (compact source file), treated as "no class"
│   ├── PythonSignatureTemplateParser.java — `def name(self, a: T) -> R:` regex + bracket-aware
│   │                                     splitting; type hints required; list[...]/typing. accepted
│   ├── JavaScriptSignatureTemplateParser.java — `var f = function(..)`/`function f(..)`/arrow +
│   │                                     the JSDoc @param/@return tags before it (types required);
│   │                                     Array<T> accepted
│   ├── TypeDeclarationIndex.java        — package-private: inverts a TypeRenderer (spelling →
│   │                                     ParamTypes), so parser and harness share one type mapping;
│   │                                     an ambiguous spelling (Python int, JS number/number[])
│   │                                     returns its first ParamType + alternatives
│   ├── ParsedSignature.java             — record (methodName, TypeChoice returnType, parameters);
│   │                                     TypeChoice(type, alternatives)
│   ├── TemplateParsing.java             — package-private helpers: invalid() → PROBLEM_TEMPLATE_INVALID,
│   │                                     splitTopLevel (commas outside brackets)
│   └── SignatureTemplateParserRegistry.java — @Component; parser per ProgrammingLanguage, fails
│                                         startup if a language has none
├── judge/
│   ├── AnswerSpec.java                  — record(returnType, outputOrder) + of(Problem): the
│   │                                     parameter object every judging path compares with
│   ├── JudgeClient.java                 — Adapter interface, batch-only: runAll(List<JudgeRequest>)
│   │                                     → one Judge0SubmissionResult per request, same order,
│   │                                     blocking (polls internally); JudgeRequest(program,
│   │                                     language, stdin)
│   ├── Judge0Status.java                — Judge0's status vocabulary narrowed to IN_QUEUE/
│   │                                     PROCESSING/ACCEPTED/WRONG_ANSWER/TIME_LIMIT_EXCEEDED/
│   │                                     COMPILATION_ERROR/RUNTIME_ERROR (folds Judge0's 6 distinct
│   │                                     runtime-error subtypes into one)/INTERNAL_ERROR/
│   │                                     EXEC_FORMAT_ERROR; ACCEPTED here never means "matched
│   │                                     expected output" — see its own Javadoc
│   ├── Judge0SubmissionResult.java      — record: status, stdout, stderr, compileOutput, message
│   ├── CaseJudge.java                   — @Component: runAll(List<CaseRequest>, AnswerSpec) → one
│   │                                     CaseResult (status, stdout, diagnostic) per request, in one
│   │                                     batch; Judge0 status mapping + output compare (skipped when
│   │                                     expectedOutput is null); compare(result, expected) judges a
│   │                                     run against an answer found later. Shared by
│   │                                     SubmissionJudgeEventListener and CodeRunService
│   ├── OutputMatcher.java               — @Component: structural, return-type-aware JSON compare of
│   │                                     stdout vs. TestCase.expectedOutput — DOUBLE/DOUBLE_ARRAY
│   │                                     within 1e-5 (abs, or relative above 1), every other numeric
│   │                                     type by exact BigDecimal value (2 == 2.0, longs unrounded);
│   │                                     ANY_ORDER canonicalizes (sorts every array level) first
│   ├── JudgeUnavailableException.java   — the judge backend itself failed (unreachable, rate-limited
│   │                                     past retries, rejected the request); part of
│   │                                     JudgeClient's contract, so no Spring RestClientException
│   │                                     ever crosses the Adapter boundary
│   └── impl/Judge0Client.java           — uses Judge0RestClientConfig's RestClient; works unmodified
│                                         against Judge0 CE's hosted RapidAPI instance (default) or
│                                         a self-hosted one: POST /submissions/batch in chunks of
│                                         max-batch-size, then polls GET /submissions/batch?tokens=
│                                         until every item is final (results matched by token; an
│                                         item still unfinished at the poll ceiling →
│                                         INTERNAL_ERROR, finished ones keep theirs; an item Judge0
│                                         refuses → JudgeUnavailableException), base64_encoded=true,
│                                         decodes responses with the MIME base64 decoder (Judge0's
│                                         Ruby Base64.encode64 line-wraps), never sends
│                                         expected_output, polls via infra's PollingTemplate
│                                         (JudgeClientProperties' interval/attempt bounds); every
│                                         HTTP call runs under a Resilience4j Retry "judge0-call"
│                                         (exponential backoff, only 429/502/503/504 + I/O
│                                         errors, nested inside the poll policy), and any final failure
│                                         becomes JudgeUnavailableException; constructor fails
│                                         fast if JudgeClientProperties.languageIds is missing an
│                                         entry for any ProgrammingLanguage constant
├── editorial/
│   └── CodePlaceholders.java          — {{code:LANGUAGE}} placeholders in solution explanations:
│                                         validate (commonmark AST: no fenced/indented code blocks,
│                                         placeholder = own paragraph + implemented language) and
│                                         render (placeholder line → fenced block of verified code,
│                                         indentation kept, fence longer than any backtick run;
│                                         "being re-verified" note when no verified run)
├── sweeper/
│   ├── StaleSubmissionSweepJob.java   — extends infra's AbstractBatchJob; @Scheduled (fixedDelay,
│   │                                     default every minute) → runBatch(): ids of
│   │                                     PENDING/RUNNING submissions not modified for stale-after
│   │                                     (≤50 per tick) → StaleSubmissionProcessor, one at a time; an
│   │                                     optimistic-lock conflict (judge saved a verdict meanwhile) or
│   │                                     any other failure skips that id, never the batch
│   └── StaleSubmissionProcessor.java    — extends infra's AbstractGuardedUpdateProcessor; inherited
│                                         @Transactional process(id): re-checks the row is
│                                         still in progress and stale, then JUDGE_ERROR + "please
│                                         resubmit" (passedTestCases cleared); @Version guards the race
│                                         with the judge listener. Separate bean so @Transactional applies
├── event/
│   ├── SubmissionCreatedEvent.java      — record(submissionId), published by
│   │                                     SubmissionServiceImpl.create
│   └── SubmissionJudgeEventListener.java — extends infra.event.AsyncEventHandler, but listens via
│                                         @TransactionalEventListener(phase = AFTER_COMMIT) +
│                                         explicit @Async("asyncEventExecutor"), NOT this reactor's
│                                         usual @EventHandler — @EventHandler fires immediately on
│                                         publish, which would race the still-open publishing
│                                         transaction (caught as a real bug during this build, see
│                                         the class's own Javadoc); sends every TestCase to the
│                                         judge in one batch, verdict = the first failure in order;
│                                         splits its own work across
│                                         two short TransactionTemplate transactions
│                                         (load-and-mark-RUNNING, save-final-outcome) around a long
│                                         non-transactional middle (the Judge0 round-trips) rather
│                                         than holding one open transaction for the whole run
├── repository/
│   ├── ProblemRepository.java         — JpaRepository<Problem, Integer> + JpaSpecificationExecutor
│   │                                     + existsBySlug/existsBySlugAndIdNot/findBySlug
│   ├── SubmissionRepository.java      — JpaRepository<Submission, Integer> +
│   │                                     findByUserUuidAndKind/findByUserUuidAndKindAndProblem_Id/
│   │                                     findByProblem_IdAndKind (paged), countByProblem_IdAndKind
│   │                                     (USER count guards ProblemService#delete),
│   │                                     existsByProblem_IdAndKindAndStatusAndContractVersion
│   │                                     (isVerified), deleteByProblem_IdAndKind (REFERENCE cleanup),
│   │                                     summarizeByProblem (@Query GROUP BY problem → first accepted time,
│   │                                     ProblemAttemptSummary projection; backs listProgress) +
│   │                                     rankAgainstOtherUsers (native SQL: other users' best accepted
│   │                                     run per user, same problem/language/contractVersion, plus the
│   │                                     caller's run, ranked with PERCENT_RANK() slowest-first →
│   │                                     RankingRow{runtimeBeats, memoryBeats, compared}; "Beats X%") +
│   │                                     findStaleInProgressIds(statuses, cutoff, Pageable) (sweeper)
│   ├── ProblemTagRepository.java      — existsBySlug/…AndIdNot, existsByNameIgnoreCase/…AndIdNot,
│   │                                     findByNameContainingIgnoreCase(Pageable)
│   ├── ProblemTagAssignmentRepository.java — countByProblemTag_Id (guards tag delete)
│   ├── StudyPlanRepository.java       — existsBySlug, findBySlug, findAllByOrderByPositionAscNameAsc
│   ├── ProblemSolutionRepository.java — findByProblem_IdOrderByPositionAscIdAsc, countByProblem_Id
│   └── spec/
│       └── ProblemSpecification.java  — withFilters(difficulty, status, q, tagIds) — tagIds is
│                                         an ANY-match via an EXISTS subquery on
│                                         ProblemTagAssignment (no join, so no duplicate rows and no
│                                         distinct needed for paging/count)
├── service/
│   ├── ProblemService.java (+ impl/)  — create/update/delete/getById + getPublishedBySlug /
│   │                                     getPublishedById (throw PROBLEM_NOT_FOUND for a draft/
│   │                                     archived problem too — never a distinguishable "found but
│   │                                     not visible"; SubmissionService and CodeRunService use
│   │                                     getPublishedById rather than the repository) + list.
│   │                                     ProblemServiceImpl#update rejects any methodName/
│   │                                     returnType/parameters change while the problem is (and
│   │                                     stays) PUBLISHED (signatureChanged, PROBLEM_SIGNATURE_LOCKED)
│   │                                     — and any signature or test-data change bumps
│   │                                     contractVersion; publishing (or staying published through a
│   │                                     contract change) needs isVerified (PROBLEM_NOT_VERIFIED).
│   │                                     publishIfVerified(id, judgedVersion) publishes a DRAFT for a
│   │                                     publish-on-accept run (no-op if no longer DRAFT or stale).
│   │                                     validateTestCaseArity always checks every
│   │                                     TestCase.input parses as a JSON array matching the final
│   │                                     parameters list's size (PROBLEM_TEST_CASE_ARITY_MISMATCH),
│   │                                     on both create and update
│   ├── SubmissionRanking.java          — record: runtimeBeatsPercent, memoryBeatsPercent (0–100, null
│   │                                     when nobody to compare with), comparedWith
│   ├── SubmissionService.java (+ impl/) — rankingOf(submission) → Optional<SubmissionRanking> (USER +
│   │                                     ACCEPTED + measured only; computed on read, never stored);
│   │                                     create (validates the target problem is PUBLISHED, same
│   │                                     non-leaking posture as getPublishedBySlug; publishes
│   │                                     SubmissionCreatedEvent after saving) + getSubmission
│   │                                     (ownership-checked, same resolveOwnedX pattern as
│   │                                     task-service's ProjectService) + listSubmissions (USER
│   │                                     only) + createReference(admin, command, publishOnAccept)
│   │                                     (no publish check) /
│   │                                     listReferenceSubmissions / getReferenceSubmission (must
│   │                                     belong to the path's problem) + listProgress(user) →
│   │                                     List<ProblemProgress> (service record: problemId, status)
│   ├── CodeRunService.java (+ impl/)  — run(SubmissionCommands.Run) → RunResult: samples or custom
│   │                                     inputs (≤5, arity-checked; one equal to a sample keeps its
│   │                                     answer, any other is answered by the problem's accepted
│   │                                     reference solution run on it — a test oracle), sequential
│   │                                     via CaseJudge (+ CaseJudge#compare), nothing persisted,
│   │                                     read-only TransactionTemplate load then no connection held
│   ├── ProblemSolutionService.java (+ impl/, ProblemSolutionCommands) — listPublishedBySlug,
│   │                                     listForAdmin, create/update (validates: this problem's
│   │                                     REFERENCE runs, one per language, explanation placeholders;
│   │                                     verdict not required at link time), delete (renumbers),
│   │                                     reorder (exactly the problem's ids)
│   ├── StudyPlanService.java (+ impl/) — read-only: listAll (overview order), getBySlug
│   │                                     (STUDY_PLAN_NOT_FOUND); no write path yet (seed-only)
│   ├── ProblemTagService.java (+ impl/) — tag catalog CRUD + listAll (sorted by name); delete
│   │                                     refused while in use (PROBLEM_TAG_IN_USE)
│   ├── ProblemCommands.java           — Create/Update records (+ tagIds: Create null = none;
│   │                                     Update null = unchanged, empty = clear) + nested
│   │                                     TestCaseInput/MethodParameterInput records
│   │                                     (MethodParameterInput.inOrder: position = list index, used
│   │                                     by the controller and the seeder). ProblemServiceImpl
│   │                                     applies tagIds by diffing (replaceTags), not clear-and-
│   │                                     rebuild — Hibernate flushes INSERTs before orphan DELETEs,
│   │                                     which would trip UK_PROBLEM_TAG_ASSIGNMENT_PAIR
│   ├── SubmissionCommands.java        — Create record (problemId, language, sourceCode)
│   └── seed/
│       ├── ProblemSeeder.java         — Seeder: data/problems/*.md (YAML front matter + Markdown
│       │                                description) → signature via SignatureTemplateParserRegistry
│       │                                (Java templates only — no ambiguous types) → ProblemService
│       │                                .create (all normal validation); idempotent by slug; tags
│       │                                by name; author = all-zero placeholder UUID
│       ├── ProblemTagSeeder.java      — CsvSeeder<String>: data/csv/problem_tags.csv (name), idempotent
│       │                                by name, each via ProblemTagService.create
│       ├── StudyPlanSeeder.java       — Seeder: data/study-plans/*.yml (name, description, position,
│       │                                ordered sections of problem slugs) → StudyPlanRepository;
│       │                                idempotent by slug (skipped whole); fails naming the file on
│       │                                unknown/duplicate problem slugs or missing fields
│       └── DevPracticeDataSeedingRunner.java — ApplicationRunner, @ConditionalOnProperty
│                                        app.seed.enabled (APP_SEED_ENABLED; true in application-local.yml);
│                                        ProblemTagSeeder, ProblemSeeder (tags resolved by name), then
│                                        StudyPlanSeeder (problems resolved by slug)
├── exception/
│   └── DevPracticeErrorCode.java       — PROBLEM_SOLUTION_INVALID_REFERENCE/_DUPLICATE_LANGUAGE/
│                                         _RAW_CODE_BLOCK/_PLACEHOLDER_WITHOUT_CODE/_PLACEHOLDER_MISPLACED/
│                                         _ORDER_MISMATCH (400), PROBLEM_SOLUTION_NOT_FOUND (404),
│                                         STUDY_PLAN_NOT_FOUND (404), PROBLEM_NOT_FOUND, PROBLEM_SLUG_CONFLICT,
│                                         PROBLEM_SIGNATURE_LOCKED, PROBLEM_TEST_CASE_ARITY_MISMATCH,
│                                         PROBLEM_INVALID_IDENTIFIER, PROBLEM_DUPLICATE_PARAMETER_NAME,
│                                         PROBLEM_HAS_SUBMISSIONS (409 — delete refused; archive
│                                         instead), PROBLEM_NOT_VERIFIED (409 — publish without an
│                                         ACCEPTED reference at the current contractVersion),
│                                         SUBMISSION_NOT_FOUND, SUBMISSION_RUN_INPUT_INVALID (400),
│                                         SUBMISSION_RUN_TOO_MANY_INPUTS (400), JUDGE_UNAVAILABLE (503)
├── dto/
│   ├── RunRequest.java                — problemId, language, sourceCode, customInputs (optional
│   │                                     JSON argument arrays)
│   ├── RunResponse.java               — record: cases (CaseResponse: input, expectedOutput,
│   │                                     actualOutput, status, passed, diagnostic, expectedSource)
│   ├── ProblemResponse.java           — record: id, slug, title, description, difficulty, status,
│   │                                     methodName, returnType, parameters
│   │                                     (List<MethodParameterResponse>), testCases
│   │                                     (List<TestCaseResponse>), publishedAt, createdAt,
│   │                                     contractVersion, verified (Boolean, admin responses only —
│   │                                     omitted when null) — used
│   │                                     by both admin (all test cases) and public (sample-only,
│   │                                     via ProblemMapper#toPublicResponse)
│   ├── ProblemSummaryResponse.java    — record: id, slug, title, difficulty (public list row shape)
│   ├── ParseTemplateRequest.java / ParsedSignatureResponse.java — code-template parsing; the
│   │                                     response flattens each TypeChoice to type + alternatives
│   ├── ProblemTagResponse.java / ProblemTagSummaryResponse.java / ProblemTagRequest.java — tag
│   │                                     DTOs; the summary {id, name, slug} is embedded as `tags`
│   │                                     in ProblemResponse and both list-row DTOs (not ids-only)
│   ├── AdminProblemSummaryResponse.java — record: ProblemSummaryResponse's fields + status,
│   │                                     publishedAt, createdAt (admin list row shape, own type so
│   │                                     the public list never gains admin-only fields; no
│   │                                     test-case/parameter counts — lazy collections, N+1)
│   ├── MethodParameterResponse.java / MethodParameterRequest.java — request carries no position
│   │                                     field; derived from the request list's own index
│   ├── TestCaseResponse.java / TestCaseRequest.java
│   ├── CreateProblemRequest.java / UpdateProblemRequest.java — @Data; parameters/testCases are
│   │                                     both nested, inline lists (real content, not an id
│   │                                     reference — unlike content-service's tag-id-list
│   │                                     pattern); both replace-all on update
│   ├── SubmissionResponse.java        — record: id, problemId, problemTitle, language, sourceCode,
│   │                                     status, passedTestCases, totalTestCases, errorMessage,
│   │                                     submittedAt, kind, contractVersion, publishOnAccept,
│   │                                     runtimeMs, memoryKb, runtimeBeatsPercent, memoryBeatsPercent,
│   │                                     rankedAgainst (the last three only on GET by id, via
│   │                                     withRanking; null in lists)
│   ├── CreateSubmissionRequest.java   — @Data: problemId, language, sourceCode
│   └── StarterCodeResponse.java       — record: language, code
├── mapper/
│   ├── ProblemSolutionMapper.java      — approach → ProblemSolutionResponse; codes always via
│   │                                     verifiedCode() → SolutionCodeResponse; explanation's
│   │                                     placeholders expanded from the same verified code
│   ├── StudyPlanMapper.java            — uses ProblemMapper; sections' problems and the overview's
│   │                                     problems ({id, slug} refs) come from StudyPlanSection.publishedProblems()
│   ├── ProblemMapper.java              — toResponse/toSummaryResponse/toResponse(MethodParameter)
│   │                                      (MapStruct) + toPublicResponse (default method: filters
│   │                                      testCases to sample = true only — the one place a hidden
│   │                                      test case's expected output could otherwise leak to a
│   │                                      public caller)
│   └── SubmissionMapper.java          — problemId/problemTitle mapped from the nested Problem;
│                                         passedTestCases/totalTestCases/errorMessage auto-map by
│                                         matching field names, no explicit @Mapping needed
└── api/ (+ api/impl/)
    ├── impl/SortParams.java                                  — package-private: allow-listed
    │                                     sortBy/sortDir → Sort, shared by the four list controllers
    ├── ProblemApi.java (+ ProblemController.java)             — /api/v1/admin/problems: create,
    │                                     update, delete, getById, list (difficulty/status/q/tagIds
    │                                     filters — tagIds repeated: ?tagIds=1&tagIds=2), and
    │                                     POST /parse-template {language, code} → ParsedSignatureResponse
    │                                     (nothing persisted; 400 PROBLEM_TEMPLATE_INVALID says what to fix),
    │                                     GET /{id}/starter-code?language= (any status — the public one is
    │                                     published-only; pre-fills the admin reference-solution editor)
    ├── ProblemTagApi.java (+ ProblemTagController.java)       — /api/v1/admin/problem-tags:
    │                                     create, update (rename), delete, list (paged, q), GET /all
    ├── PublicProblemTagApi.java (+ PublicProblemTagController.java) — /api/v1/public/problem-tags:
    │                                     every tag as {id, name, slug}, sorted by name (topic filter)
    ├── ProblemSolutionApi.java (+ ProblemSolutionController.java) — /api/v1/admin/problems/{problemId}/
    │                                     solutions: list, create, PUT /{id}, DELETE /{id}, PUT /order —
    │                                     AdminProblemSolutionResponse (raw + rendered explanation, every
    │                                     linked run as AdminSolutionCodeResponse with verified flag);
    │                                     ProblemSolutionRequest / ProblemSolutionOrderRequest
    ├── PublicStudyPlanApi.java (+ PublicStudyPlanController.java) — /api/v1/public/study-plans:
    │                                     list (StudyPlanSummaryResponse: sectionCount + published
    │                                     problems as {id, slug} — client-side progress + "Continue"), GET /{slug}
    │                                     (StudyPlanResponse → sections → ProblemSummaryResponse rows)
    ├── PublicProblemApi.java (+ PublicProblemController.java) — /api/v1/public/problems: list
    │                                     (hardcodes ContentStatus.PUBLISHED, same convention as
    │                                     content-service's PublicContentController), getBySlug,
    │                                     GET /{slug}/starter-code?language=... (renders a
    │                                     LanguageHarness#renderStarterCode stub — no test-case
    │                                     wrapping, just the signature), GET /{slug}/solutions
    │                                     ?language= (editorial approaches; verified code only, in the
    │                                     learner's language where an approach has it)
    └── SubmissionApi.java (+ SubmissionController.java)        — /api/v1/submissions: create,
                                          getById, list — every method takes @CurrentUserId String
                                          userUuid; USER submissions only; GET /progress →
                                          List<ProblemProgressResponse> {problemId, status, solvedAt};
                                          POST /run → RunResponse (synchronous, unsaved)
    ├── ProblemReferenceSubmissionApi.java (+ ProblemReferenceSubmissionController.java) —
                                          /api/v1/admin/problems/{problemId}/reference-submissions:
                                          create (201, ReferenceSubmissionRequest), getById, list
                                          (paged, newest first) — ROLE_ADMIN

dev-practice-service/scripts/purge-seed-data.sql — dev utility (not a migration): TRUNCATE ...
RESTART IDENTITY CASCADE of all 6 dev_practice tables, incl. SUBMISSION, so the seeders reseed

dev-practice-service/src/main/resources/data/csv/problem_tags.csv — the 23 starter topics
(Array, String, Hash Table, Sorting, Two Pointers, … Math, Bit Manipulation, Divide and Conquer,
Bucket Sort, Counting, Quickselect)

dev-practice-service/src/main/resources/data/problems/
├── contains-duplicate.md — EASY, tags Array/Hash Table/Sorting, Java template
│   `boolean containsDuplicate(int[] nums)`, 16 test cases (2 samples; empty array, non-adjacent
│   duplicate, ±x not duplicates, ±10^9 extremes), HashSet reference solution
├── valid-anagram.md — EASY, tags Hash Table/String/Sorting, Java template
│   `boolean isAnagram(String s, String t)` (the first two-parameter seed problem), 17 test cases
│   (3 samples; length mismatch, same letter set with different counts, equal code sums, XOR-zero
│   pairs, all 26 letters); approaches Sorting and Character Count, each in Java/Python/JavaScript
├── two-sum.md — EASY, tags Array/Hash Table, Java template `int[] twoSum(int[] nums, int target)`,
│   14 test cases (3 samples; same element twice, equal neighbours, negatives, zeros, ±10^7); output
│   order fixed (smaller index first); approaches Brute Force and Hash Map (One Pass), each in
│   Java/Python/JavaScript
├── group-anagrams.md — MEDIUM, tags Array/Hash Table/String/Sorting, Java template
│   `List<List<String>> groupAnagrams(String[] strs)`, outputOrder ANY_ORDER, 13 test cases
│   (3 samples; repeated and empty words, different lengths, set-of-letters / sum-of-codes /
│   unseparated-count-key traps); approaches Sorted Key and Character Count Key, each in
│   Java/Python/JavaScript
├── top-k-frequent-elements.md — MEDIUM, 8 tags (Array … Quickselect), Java template
│   `int[] topKFrequent(int[] nums, int k)`, outputOrder ANY_ORDER, 13 test cases (2 samples; most
│   frequent first/last, negatives, k = all distinct, frequency order ≠ value order, ±1000); every
│   case has a unique answer; approaches Sorting, Min-Heap of Size k, Bucket Sort, each in
│   Java/Python/JavaScript (JS heap hand-written — Node has no priority queue)
└── evaluate-reverse-polish-notation.md — MEDIUM, tags Array/Math/Stack, Java template
    `int evalRPN(String[] tokens)`, 18 test cases (2 samples; truncation-toward-zero, operand
    order, single operand, deep stack, ±200 extremes)

dev-practice-service/src/main/resources/harness/
├── java/       prelude.mustache, main.mustache, starter.mustache, JsonMini.java (verbatim include),
│               reserved-names.txt
├── python/     prelude.mustache, main.mustache, starter.mustache, reserved-names.txt
└── javascript/ prelude.mustache (empty), main.mustache, starter.mustache, reserved-names.txt
                (reserved-names.txt: one name per line, # comments — the language's keywords plus
                names that harness's generated code depends on, e.g. Python `self`, JS `require`)

dev-practice-service/src/test/
├── java/.../harness/
│   ├── HarnessFixtures.java             — in-memory Problem fixtures (two-sum, every-param-type,
│   │                                     identity(T)) + all three harnesses, no Spring context
│   ├── LanguageHarnessGoldenTest.java   — snapshot test: starter code + full program per fixture ×
│   │                                     language, byte-compared to resources/harness/golden/;
│   │                                     regenerate with -Dharness.golden.update=true
│   └── LanguageHarnessExecutionIT.java  — Testcontainers (openjdk:13 / python:3.8 / node:12 —
│                                         Judge0 CE's own runtime versions): compiles/runs every
│                                         fixture + an identity round-trip per ParamType per
│                                         language, judged via the real OutputMatcher; skipped
│                                         without Docker; *IT, so not part of a plain `mvn test`
├── java/.../harness/SignatureTemplateParserTest.java — the evalRPN template in all 3 languages;
│                                         every harness's own starter code (two-sum, every-param-type)
│                                         parses back to the same signature; accepted variations;
│                                         admin-facing error messages
├── java/.../harness/SignatureNameValidatorTest.java — against the real harnesses/resource files:
│                                         shape, per-language keywords, harness-owned names,
│                                         case-sensitivity, duplicates
├── java/.../service/seed/ProblemSeederTest.java — loads the real seed files: signature from the
│                                         template, tags, sample count, created as DRAFT + a
│                                         publish-on-accept run (exactly one per problem: the first
│                                         implementation listed); every Java (in-process), Python and
│                                         JavaScript (real harness program under a local interpreter
│                                         via one LocalRuntime-driven runner, cases as subtasks of
│                                         a custom StructuredTaskScope (CollectFailuresScope: all
│                                         wrong answers reported, stops on a timeout) — preview API,
│                                         enabled for
│                                         test compile/surefire only in this module's pom — skipped
│                                         if none)
│                                         solutions[].implementations
│                                         entry compiled (javax.tools) and run against every test
│                                         case of every seed file (arguments typed by the signature,
│                                         compared as JSON); solutions linked to their own runs;
│                                         retired referenceSolution key rejected; skip-if-exists
├── java/.../service/impl/ProblemServiceImplTest.java — delete refused with submissions,
│                                         reserved-name rejection on create, arity error message;
│                                         publish verification (create-as-PUBLISHED refused, draft →
│                                         published needs a current reference, live contract edit
│                                         refused, draft edit bumps contractVersion, sample-flag
│                                         toggle doesn't)
├── java/.../service/impl/CodeRunServiceImplTest.java — samples judged against answers (all of
│                                         them), hidden ones never run, custom inputs judged against
│                                         the reference's answer (or a sample's when equal; none
│                                         without a reference or when it fails), reference skipped
│                                         after a compile error, stop after compile error,
│                                         arity/JSON/count validation, draft = not found, judge
│                                         unavailable → JUDGE_UNAVAILABLE
├── java/.../service/impl/SubmissionServiceImplTest.java — user vs. reference: no user
│                                         submissions to drafts, references judged on drafts, references
│                                         invisible via the user API, reference/problem path mismatch
├── java/.../judge/OutputMatcherTest.java — tolerance/exactness/structural cases
├── java/.../judge/impl/Judge0ClientTest.java — MockRestServiceServer as a scripted fake Judge0:
│                                         batch submit/poll, order kept when Judge0 lists results
│                                         differently, chunking by max-batch-size, a refused item,
│                                         partial results at the poll ceiling, line-wrapped base64,
│                                         retry of 429/503/I/O only, no retry of 401, give-up →
│                                         JudgeUnavailableException
├── java/.../event/SubmissionJudgeEventListenerTest.java — final-status bookkeeping; judge
│                                         failures and unexpected bugs end as JUDGE_ERROR, never
│                                         RUNNING
└── resources/harness/
    ├── fixtures/{two-sum,every-param-type}/solution.{java,py,js}
    └── golden/{fixture}/{java,python,javascript}/{starter,program}.*.golden
```

Harness resources and golden files are pinned `eol=lf` in the root `.gitattributes` (this checkout
uses `core.autocrlf=true`, which would otherwise rewrite them and break byte comparison); both the
harness loader and the golden test also normalize CRLF defensively.

**Liquibase:** own changelog tree (`dev-practice-service/.../database/sql/dev-practice-service.xml`
+ `2026/0.0.4/202609170001__0.0.4__DKP-0052__add_dev_practice_tables.sql` (Phase 1 — fresh-snapshot
`PROBLEM`/`TEST_CASE`/`SUBMISSION`) +
`2026/0.0.4/202609180001__0.0.4__DKP-0053__add_dev_practice_method_signature_and_judging_columns.sql`
(Phase 2 — additive-only, per this reactor's never-edit-an-already-run-changeset convention:
`PROBLEM.METHOD_NAME`/`RETURN_TYPE`, new table `METHOD_PARAMETER`, `SUBMISSION`'s three new nullable
judging-result columns) +
`2026/0.0.4/202609240001__0.0.4__DKP-0054__add_submission_judge_error_status.sql` (drops and
re-creates `CKC_SUBMISSION_STATUS` to allow `JUDGE_ERROR`) +
`2026/0.0.4/202610010001__0.0.4__DKP-0055__add_problem_tag_tables.sql` (`PROBLEM_TAG` +
`PROBLEM_TAG_ASSIGNMENT`, assignment cascades from `PROBLEM` but not from `PROBLEM_TAG`; schema
only — the starter topics come from `ProblemTagSeeder`) +
`2026/0.0.4/202610020001__0.0.4__DKP-0056__add_problem_verification_columns.sql`
(`PROBLEM.CONTRACT_VERSION`, `SUBMISSION.KIND` + `CKC_SUBMISSION_KIND`, nullable
`SUBMISSION.CONTRACT_VERSION`, partial index `IDX_SUBMISSION_ACCEPTED_REFERENCE` on
`(PROBLEM_ID, CONTRACT_VERSION) WHERE KIND = 'REFERENCE' AND STATUS = 'ACCEPTED'`) +
`2026/0.0.4/202610030001__0.0.4__DKP-0057__add_submission_publish_on_accept.sql`
(`SUBMISSION.PUBLISH_ON_ACCEPT BOOLEAN NOT NULL DEFAULT FALSE`) +
`2026/0.0.4/202610090001__0.0.4__DKP-0058__add_submission_runtime_memory.sql`
(`SUBMISSION.RUNTIME_MS`/`MEMORY_KB INTEGER`, nullable — NULL = not measured) +
`2026/0.0.4/202610120001__0.0.4__DKP-0059__add_submission_in_progress_index.sql` (partial index
`IDX_SUBMISSION_IN_PROGRESS` on `DTE_LAST_MODIFICATION WHERE STATUS IN ('PENDING','RUNNING')`) +
`2026/0.0.4/202610130001__0.0.4__DKP-0060__add_study_plan_tables.sql` (`STUDY_PLAN`/
`STUDY_PLAN_SECTION`/`STUDY_PLAN_PROBLEM`; sections and entries cascade from their parent, entries
also cascade from `PROBLEM`; no unique `POSITION` constraints) +
`2026/0.0.4/202610130002__0.0.4__DKP-0061__add_problem_solution_tables.sql` (`PROBLEM_SOLUTION`/
`PROBLEM_SOLUTION_CODE`; cascade from `PROBLEM` and, for code links, from `SUBMISSION`) +
`2026/0.0.4/202610140001__0.0.4__DKP-0062__add_problem_output_order.sql` (`PROBLEM.OUTPUT_ORDER`
`VARCHAR(20) NOT NULL DEFAULT 'ORDERED'` + `CKC_PROBLEM_OUTPUT_ORDER`)), applied via the consolidated `services-liquibase` job in
`docker-compose.apps.yml` — no standalone single-service `*-liquibase.yml` file of its own (same as
`ecommerce-service`/`identity-service`/`content-service`/`ai-service`). `TEST_CASE`/
`METHOD_PARAMETER` both cascade from `PROBLEM` (`ON DELETE CASCADE`); `SUBMISSION`'s FK to `PROBLEM`
deliberately carries no cascade rule — a submission is a historical record of what a user actually
ran and should never silently disappear when a problem is edited.

**Compiles cleanly against the reactor's existing conventions** (needs `JAVA_HOME` pointed at a JDK
21 install to verify) but the Liquibase changesets haven't been run against a real Postgres, and
`judge.impl.Judge0Client` hasn't been exercised against a real Judge0 instance, in this session —
same unverified-at-runtime caveat every other standalone service's first changelog/first-landing
infra has carried at this stage in this reactor. **The `harness` code generation itself is covered
by real tests** (see the test tree above): `LanguageHarnessGoldenTest`, `OutputMatcherTest`,
`Judge0ClientTest`, and `SubmissionJudgeEventListenerTest` pass under `mvn test` —
`Judge0ClientTest` covers `Judge0Client`'s protocol against a scripted fake, not a live Judge0. `LanguageHarnessExecutionIT` compiles, but was not run with Docker when it was
added (no Docker daemon available); its exact case list was instead executed against local
runtimes (JDK 21, Python 3.6, Node 24), all 36 cases passing — so Judge0's exact older versions
(OpenJDK 13, Python 3.8, Node 12) are still only covered once the IT runs somewhere with Docker.

**Judge0 backend: hosted RapidAPI, no self-hosted stack scaffolded in this repo right now**
(`https://judge0-ce.p.rapidapi.com`, `JUDGE0_RAPIDAPI_KEY` read from the host shell same as
`OPENAI_API_KEY`) — chosen specifically to avoid Judge0's `isolate` sandbox's known
Docker-Desktop-on-Windows/WSL2 cgroup friction while this judging pipeline is still being verified.
A self-hosted `judge0-*` stack (`judge0-db`/`judge0-redis`/`judge0-server`/`judge0-workers`,
`docker/judge0/judge0.conf`) was added to `docker-compose.infra.yml` and then removed outright once
RapidAPI became the only backend actually in use — `judge.impl.Judge0Client` still supports a
self-hosted instance unmodified (leave `rapidApiKey` blank, repoint `baseUrl`), so reintroducing one
later is a compose/config addition, not a code change; see `dev-practice-service/CLAUDE.md`'s
"Phase 2" section. **Not exercised against a live Judge0 API call of either kind in this session** —
the `judge.impl.Judge0Client`/harness code itself *was* verified (see above), just never against a
real Judge0 response.

**Not built, deliberately deferred (not rejected):** the webhook-callback alternative to polling
result delivery, admin GUI/seed data for authoring problems, any GUI code-editor/submission flow,
and LeetCode-style structural types beyond `ParamType`'s current vocabulary (linked lists, trees,
generic objects). See `dev-practice-service/CLAUDE.md`'s "Phase 2" section and the
`project_dev_practice_service_module` memory for the full discussion.

---

## gateway

Renamed from `api` once its last REST controller (`UserApi.search`/`getPublicProfile`) moved to
`social-service` (see `docs/CHANGELOG.md`) — this module holds **zero REST controllers of its own**
today. Still the Spring Boot entry point and, nominally, "the one module allowed to depend on more
than one feature module" — but that's now **doubly** moot: `ai-service`'s own extraction removed the
last embedded feature module, so `gateway` depends on nothing but `common`+`infra` and has **zero**
embedded feature modules left to depend on more than one of. This closes out the
microservices-extraction-plan project — see root `CLAUDE.md`'s Long-term direction section.

**Now the single entry point for external clients** — proxies HTTP traffic to all six standalone
services extracted from the monolith, plus `dev-utils-service` (built standalone from day one, see
its own section above), via Spring Cloud Gateway Server MVC (`routing/GatewayRoutesConfig`, below)
— the first thing this module has gained since losing its last embedded feature module, not
another extraction.

```
gateway/src/main/java/com/ttg/devknowledgeplatform/
├── routing/
│   ├── GatewayRoutesConfig.java       — one RouterFunction<ServerResponse> @Bean per backend
│   │                                    service (GatewayRouterFunctions.route +
│   │                                    GatewayRequestPredicates.path + HandlerFunctions.http),
│   │                                    23 routes total across the six services. Paths forwarded
│   │                                    unchanged — no prefix stripping. Three top-level prefixes
│   │                                    (/api/v1/users, /api/v1/public, /api/v1/admin) are shared
│   │                                    by more than one service and need resource-specific
│   │                                    patterns one segment deeper to disambiguate — see the
│   │                                    class's own Javadoc for the full table and root
│   │                                    CLAUDE.md's Architecture → Routing section for a summary.
│   │                                    content-service's /internal/content-items/** is
│   │                                    deliberately not routed (service-to-service only).
│   │                                    ai-service's /api/v1/chat/stream isn't routed through
│   │                                    this class either, but it IS still proxied by this app —
│   │                                    see ChatStreamProxyController below.
│   │                                    /api/v1/chat/sessions/** (plain REST) is routed normally.
│   ├── ChatStreamProxyController.java — hand-rolled proxy for just /api/v1/chat/stream, bypassing
│   │                                    Gateway Server MVC's RouterFunction DSL, which has real,
│   │                                    documented problems proxying Server-Sent Events. Plain
│   │                                    @RestController using the JDK's own HttpClient (not
│   │                                    Spring's RestClient — needs the upstream status code
│   │                                    available before committing to stream the body, which
│   │                                    RestClient.exchange()'s callback-scoped API doesn't fit).
│   │                                    Relays bytes with an explicit flush() after every read.
│   │                                    Forwards Authorization/Content-Type/Accept verbatim, plus
│   │                                    traceparent (optional) — the one route needing an explicit
│   │                                    forwarding parameter for it, since the other 22 get it
│   │                                    automatically via Gateway MVC's default header-forwarding.
│   ├── StreamingProxyAsyncConfig.java — async-dispatch wiring StreamingResponseBody needs (a
│   │                                    60s timeout matching ai-service's own
│   │                                    SseStreamTemplate.SSE_TIMEOUT_MS, plus a dedicated
│   │                                    bounded ThreadPoolTaskExecutor, streamRelayExecutor,
│   │                                    rather than Spring MVC's default unbounded per-request
│   │                                    thread creator). Named for the mechanism, not today's one
│   │                                    caller — configureAsyncSupport's setTaskExecutor sets the
│   │                                    one default for the whole app, so a future second
│   │                                    streaming-proxy endpoint would use this same bean
│   │                                    regardless of its name
│   └── GatewayServicesProperties.java — app.services.* — each service's base URL
│                                         (localhost:<port> by default, overridden in
│                                         application-docker.yml to Compose DNS names)
├── (no config/ package anymore — JacksonConfig, the last class left under it, moved to infra's own
│    config/json/JacksonConfig.java once every standalone service's @SpringBootApplication was
│    widened with an explicit @ComponentScan reaching infra's sibling package (see the note below
│    and each service's own entry-point Javadoc) — living in infra now means all seven apps in this
│    reactor pick up the shared ObjectMapper customization automatically, not just gateway's
│    (nonexistent) one. Chat-specific rate limiting (ChatRateLimiter/RateLimitProperties/
│    ChatRateLimitInterceptor), the sseStreamExecutor pool (config/thread/), the SSE/@CurrentUserId
│    MVC wiring (config/web/), and the Bucket4j Redis connection (config/cache/RedisCacheConfig) had
│    already moved out earlier — to ai-service, the only module left with an SSE endpoint, a chat
│    rate limit to enforce, or a REST controller to resolve @CurrentUserId for.
│    RedisCacheConfig's other two beans (cacheManager, baseRedisCacheConfiguration — the
│    @EnableCaching machinery) did NOT move anywhere: a reactor-wide grep for
│    @Cacheable/@CacheEvict/@CachePut during ai-service's extraction found zero real usages anywhere
│    in the codebase, so they were deleted outright as dead code instead, along with infra's
│    CacheTtlProperties/CacheNames (now fully orphaned) — see ai-service/CLAUDE.md's Rules section
│    for the full finding.
│
│    Fixed alongside the JacksonConfig move: none of the six standalone services' entry-point
│    classes actually widened their component scan to reach infra's sibling package before this —
│    Spring Boot's default @ComponentScan is rooted at the @SpringBootApplication class's own
│    package and does not recurse into a sibling like infra. This meant several already-shipping
│    beans (identity-service's/social-service's StorageService injection,
│    ecommerce-service's/content-service's SlugService injection, social-service's/ai-service's
│    AsyncEventThreadPoolConfig-backed @EventHandler dispatch) would have failed to resolve at
│    Spring context startup. social-service was additionally missing @EnableAsync entirely, which
│    doesn't error — Spring silently runs @Async methods synchronously instead — so its two
│    FriendRequest*EventListener classes had been dispatching on the calling thread instead of the
│    dedicated asyncEventExecutor pool the whole time. All six entry-point classes now carry an
│    explicit @ComponentScan(basePackages = {"<own-package>", "com.ttg.devknowledgeplatform.infra"})
│    (see each service's own section below and its class-level Javadoc), and social-service gained
│    @EnableAsync.
├── (no database/ package anymore — this app's whole Liquibase changelog tree was deleted outright
│    once its last live table, product.USER, was dropped and every other table in it was already
│    orphaned history from the six embedded-module extractions; see the Database section below.
│    liquibase-core was removed from pom.xml alongside it, and the keycloak-schema bootstrap that
│    tree used to own (DKP-0024) moved to the repo root's docker/postgres/init.sql instead)
├── (no event/ package — every listener moved into the module that owns the event it reacts to:
│    FriendRequestSentEventListener/FriendRequestAcceptedEventListener → social-service, before
│    that module's own later extraction; ContentPublishedEventListener also moved to ai-service on
│    the same reasoning, then was later deleted outright as dead code during content-service's own
│    extraction — its event never had a publisher wired up; none ever had a gateway-specific
│    dependency)
├── security/                         — OAuth2-resource-server verification (edge concerns); Keycloak
│   │                                    is the identity provider — this app never issues tokens,
│   │                                    only verifies them. No WebSocket/STOMP transport here
│   │                                    anymore — see below. **No caller-identity persistence of
│   │                                    any kind anymore either** — see the converter's own entry
│   ├── SecurityConfig.java           — .oauth2ResourceServer(jwt -> ...) verifying bearer tokens
│   │                                    against Keycloak's JWKS (spring.security.oauth2.
│   │                                    resourceserver.jwt.issuer-uri); no .oauth2Login() anymore
│   │   (no local KeycloakRealmRoleConverter.java/KeycloakJwtAuthenticationConverter.java of this
│   │    app's own left at all — both moved to infra.security as shared beans, see infra section
│   │    above, picked up via this app's existing @ComponentScan reaching infra. infra's shared
│   │    KeycloakJwtAuthenticationConverter builds CustomOAuth2User straight from the token's
│   │    claims — jwt.getSubject() standing in for userUuid — no database read or write at all.
│   │    Used to JIT-provision/refresh this app's own local product.USER row directly via
│   │    common's UserRepository even earlier still; retired to claims-only once it became clear
│   │    nothing in this app ever read that row back (zero REST controllers, and the authorization
│   │    decision was always driven by the token's own claims, never the row) — and by that point
│   │    was already byte-for-byte identical to ecommerce-service's/task-service's/
│   │    content-service's/ai-service's own copies, which is exactly why all five now share the one
│   │    infra bean instead of five separate files. identity-service (and social-service) are the
│   │    two deployables that still keep a local converter, since both persist a real row —
│   │    identity.USER/social.PROFILE respectively — see those modules' own sections.)
│   └── CorsConfig.java
│       (no local JsonAuthenticationEntryPoint.java anymore either — moved to infra.security as a
│       shared bean, see infra section above; picked up via this app's existing @ComponentScan
│       reaching infra. **No `CurrentUserResolver` here anymore** — it read the JIT-provisioned row back to
│       resolve an Integer PK, but its only two callers had already moved to other modules in
│       earlier extractions, leaving zero real callers — confirmed via grep before deleting.
│       **No `WebSocketConfig`/`StompAuthChannelInterceptor` here either** — both relocated to
│       `social-service`'s own `security/` package once that module became a standalone app owning
│       the whole WebSocket/STOMP transport for chat; this app never had a second use for it)
```

**No `service/` package here anymore.** `service/seed/{UserSeeder,DataSeedingRunner}` — this app's
last seeder — was deleted outright once `product.USER` itself was dropped: `UserSeeder` had nothing
left to seed, `DataSeedingRunner` had nothing left to orchestrate. `gateway/src/main/resources/data/`
is gone in its entirety alongside them — `data/csv/users.csv` (the seeder's own input) and
`data/init-admin-user.sql` (a standalone script that inserted directly into `product.USER`, never
wired into `DataSeedingRunner` or any other mechanism) both had nowhere left to write to.
`categories.csv`/`tags.csv`/`question-answers/*.md` had already moved to `content-service`'s own
resources in an earlier extraction.

Everything that used to live flat here — every feature's REST controllers, DTOs, and MapStruct
mappers, including the one composed `UserApi.search`/`getPublicProfile` endpoint (moved to
`social-service`, which used to reach into `identity-service` for the base lookup before both
modules became standalone — it resolves the base lookup itself now, against its own entity) —
moved into the owning module, each now standalone (`content-service`, `ai-service`, `social-service`,
`identity-service`); see those modules' sections and `docs/CHANGELOG.md`'s `[Unreleased]` entries for
the full move and its rationale. Chat-specific rate limiting
(`ChatRateLimiter`/`RateLimitProperties`/`ChatRateLimitInterceptor`), the `sseStreamExecutor` pool,
the Bucket4j Redis connection, and the SSE/`@CurrentUserId` MVC wiring all moved out too, to
`ai-service` — the last module with any of those runtime concerns left to serve — and the
`asyncEventExecutor` thread pool moved to `infra` in an earlier extraction; see those modules'
sections. What's left here is transport/security edge infra (`SecurityConfig`, JWT filter — **no
STOMP wiring, no SSE/thread-pool config, no cache config, and no local user persistence of any kind
anymore**, see above) plus the new `routing/` package proxying all six services' traffic (see the
tree above). **This app has no Liquibase migrations left at all**, not even
frozen ones — the whole changelog tree was deleted outright, see the Database section below.

**This module currently has no test suite of its own** — its only tests
(`ws/AbstractStompIntegrationTest.java`/`ws/DmMessagingStompIntegrationTest.java`, plus
`application-test.yml`/`keycloak/test-realm-export.json`) were relocated to `social-service` in
full once that module got its own `@SpringBootApplication` to boot them against (see that module's
own section) — they existed here only because `WebSocketConfig`/`StompAuthChannelInterceptor` and
`social-service`'s `DmMessagingController` used to get wired together exclusively in this app.

---

## Request flow

```
GUI (React)
  └─→ ChatController (POST /api/v1/chat[/stream])
        getConversationContext (summary + recent turns)
        builds RagFilter from request fields
        └─→ RagQueryServiceImpl
              creates RagPipelineContext
              └─→ RagPipelineRunner (Pipes-and-Filters)
                    PromptGuardStage        — user-input injection guard: length + lexical + semantic prototype similarity
                    ContextualizationStage  — LLM enrichment (STANDALONE + Context+Task+Constraints+OutputFormat)
                    EmbeddingStage          — OpenAI text-embedding-3-small
                    QueryAnomalyStage       — cosine sim vs corpus centroid; hard abort or soft threshold raise
                    RetrievalStage          — pgvector ANN (HNSW <=>); always oversamples topK×oversampleFactor
                    ScoringStage            — AND-compose RagFilter predicates + dotProduct + threshold
                    RetrievalAnomalyStage   — largest-gap pruning; removes relative outliers from scored chunks
                    RetrievedContentGuardStage — corpus data-channel guard: lexical scan of scoredChunks; removes infected chunks before MMR
                    MmrStage                — greedy MMR topK selection from clean candidate pool; handles cross-doc + within-doc diversity
                    EvidenceQualityStage    — post-MMR hallucination guard: mean score + min chunk count
                    MessageBuildingStage    — List<ChatMessage> + List<RagSource>
              └─→ ChatLanguageModel (blocking) OR StreamingChatLanguageModel (SSE)
```

---

## Content domains

The platform is not limited to dev knowledge — additional knowledge domains (e.g. legal, medical) are
expected over time, and are modelled as data, not schema:

- A "domain" is a **root-level `Category` node** (e.g. "Dev Knowledge"), not a `ContentType` or schema
  concept. `Category`'s existing hierarchy (parent/children self-join, cycle-checked by
  `CategoryServiceImpl.validateParentAssignment`) already covers this with zero code change.
- `ContentType` (`QUESTION_ANSWER`, `ARTICLE`, `BLOG_POST`) discriminates content *shape*
  (which JOINed subtype table + `ContentIndexingServiceImpl` ingestion path applies), never subject
  matter. `QuestionAnswer` was originally named `InterviewQuestion` and scoped to dev-interview prep;
  it was broadened (see `CHANGELOG.md`) once it became clear the same question/answer shape is
  useful general dev-knowledge content across any domain, not just interview prep — `difficulty`/
  `isCommon` are now nullable, interview-specific metadata rather than defining characteristics.
- Adding a domain is a pure data operation: create a root `Category`, publish `Article`/`BlogPost`
  rows under it. No migration, no enum change, no new subtype table.
- Scoping retrieval/chat to one domain is a query-time filter, not new plumbing —
  `RagFilter.categoryId` already selects a category subtree independently of `sourceTypes`/`tags`.
- Revisit this convention only if a future domain needs its own structured fields (a genuinely new
  content *shape*, not just a new subject) — that's when `ContentType`'s closed-enum + JOINed-table
  model would need to become extensible (e.g. Strategy pattern over ingestion, open type registry).

---

## Database

- Schema: `product` — now holds **zero live tables**. Every table it ever held (`USER` included,
  its last holdout) was dropped outright by `DKP-0033` once nothing in this reactor mapped any of
  them anymore; see below. The schema container itself is left in place, just empty.
- Sequences: one per table (`TABLE_NAME_SEQ`)
- Audit columns on every entity via `AbstractEntity`
- pgvector HNSW index on `ai.content_embedding.embedding` (cosine distance, `vector_cosine_ops`) —
  lives in `ai-service`'s own `ai` schema now, not `product`
- `SYS_PARAM` — general-purpose key-value table; stores corpus centroid vectors and future AI/config
  parameters — also relocated to `ai-service`'s own `ai` schema (see below)
- **Historical, dropped:** `CATEGORY` / `TAG` / `CONTENT_ITEM` / `CONTENT_ITEM_TAG` /
  `QUESTION_ANSWER` / `ARTICLE` (`DKP-0001`-`0004`/`0009`/`0013`/`0014`/`0018`) used to back
  `content-service`'s entities of the same names while that module was still embedded. Every
  changeset that created them stays untouched (frozen, already-run history), but the tables
  themselves no longer physically exist — `DKP-0033` dropped them alongside every other `product`
  table (see below). `content-service` migrates a fresh snapshot of this same shape into its own
  `content` schema instead (`DKP-0031` in that module's own tree), with `AUTHOR_UUID` (a plain
  Keycloak-subject-id column) replacing `AUTHOR_ID` entirely — see that module's `CLAUDE.md`.
- **Historical, dropped:** `FRIEND_REQUEST` / `FRIENDSHIP` / `USER_BLOCK` (`DKP-0015`) and
  `MESSAGE_GROUP` / `GROUP_MEMBER` / `CHANNEL` / `DM_THREAD` / `DM_MESSAGE` / `CHANNEL_MESSAGE`
  (`DKP-0019`) used to back `social-service`'s entities of the same names while that module was
  still embedded. Both changesets stay untouched (frozen, already-run history, per this repo's
  never-edit-an-executed-changeset convention), but the tables themselves no longer physically
  exist — `DKP-0033` dropped them too. `social-service` migrates a fresh snapshot of this same
  shape into its own `social` schema instead (`DKP-0029`/`DKP-0030` in that module's own tree),
  with every FK repointed at `social.PROFILE` (that module's own lean entity) instead of
  `product.USER`, and no `SEED_ID` on the pair tables for either — see that module's `CLAUDE.md` for
  why (a pair's identity has no editable-field equivalent to `NAME`/`EMAIL` that could invalidate a
  pair-based idempotency check).
- **Historical, dropped:** `CONTENT_EMBEDDING` / `CHAT_SESSION` / `CHAT_MESSAGE` / `SYS_PARAM` /
  `PIPELINE_METRICS` (`DKP-0005`/`DKP-0006`/`DKP-0007`/`DKP-0008`/`DKP-0010`/`DKP-0011`/`DKP-0012`)
  used to back `ai-service`'s entities of the same names while that module was still embedded — the
  last module to leave this list, closing out `gateway`'s embedded-feature-module history entirely.
  All changesets stay untouched (frozen, already-run history), but the tables no longer physically
  exist — `DKP-0033` dropped them too. `ai-service` migrates a fresh snapshot of this same shape
  into its own `ai` schema instead (`DKP-0032` in that module's own tree), with
  `CHAT_SESSION.USER_UUID`/`PIPELINE_METRICS.USER_UUID` (plain Keycloak-subject-id columns)
  replacing `USER_ID` entirely — see `ai-service/CLAUDE.md`.
- **Historical, dropped:** `PROJECT` / `TASK` (`DKP-0020`-`0022`) used to back `task-service`'s
  entities of the same names while that module was still embedded — same treatment, `DKP-0033`
  dropped them too. `task-service` migrates its own fresh snapshot instead (`DKP-0028` in that
  module's own tree), with a plain `OWNER_UUID` column replacing the old `OWNER_ID` FK entirely.
- **`USER` (`DKP-0002`, plus `DKP-0016`'s `SEED_ID`/`DKP-0017`'s index/`DKP-0025`'s
  `KEYCLOAK_SUBJECT_ID`) — dropped too, the last of the 23 tables `product` ever held.** Unlike the
  four bullets above, this wasn't an artifact of an earlier extraction — `gateway` mapped this one
  directly, right up until `DKP-0033`. `identity-service`'s own `User` entity (moved there from
  `common`, see that module's section and root `CLAUDE.md`'s Security section) is the sole entity in
  this whole reactor mapped to a `USER` table today, into `identity.USER` — a fresh, independent
  table, not a migration of `product.USER`'s actual rows.
- **`DKP-0033`** — the changeset that dropped all 23 `product` tables above in a single statement
  (naming every table, `CASCADE` for the FKs between them — safe here specifically because every
  possible dependent is inside the same drop list, confirmed via a reactor-wide grep for
  `REFERENCES product.`). Each table's sequence dropped automatically alongside it (`ALTER SEQUENCE
  ... OWNED BY`, declared back in each table's own creating changeset) — no separate `DROP
  SEQUENCE` needed. The `product` schema container itself is left in place, just empty.
- **`gateway` has no Liquibase changelog tree left at all** — every changeset described above
  (including `DKP-0033` itself) was deleted outright rather than left as frozen history, once
  nothing in this reactor needed any of it anymore. `liquibase-core` was removed from
  `gateway/pom.xml`, `spring.liquibase.*` removed from its `application*.yml` files, and the
  `<build><resources>` block that used to expose changelog XML/SQL on the classpath removed too.
  The one genuinely-still-needed thing this tree used to bootstrap — the `keycloak` Postgres schema
  itself (`DKP-0024`; Keycloak's own internal migration assumes its schema already exists and fails
  otherwise) — moved to the repo root's `docker/postgres/init.sql` instead (`CREATE SCHEMA IF NOT
  EXISTS keycloak`), which already runs automatically before Postgres reports healthy, which every
  service's `depends_on` already waits on. `content-service`'s, `social-service`'s,
  `task-service`'s, `identity-service`'s, `ecommerce-service`'s, and `ai-service`'s tables were
  never here — each standalone service migrates its own schema from its own changelog tree, see
  above.
  - Naming: `YYYY/VERSION/YYYYMMDDHHMI__VERSION__TICKET__description.sql`

---

## Deployment

Nine independently-runnable Spring Boot processes exist today — `gateway` (now a bare
JWT-verification shell with zero embedded feature modules, zero local user persistence, and zero
Liquibase migrations of its own),
`ecommerce-service`, `identity-service`, `task-service`, `social-service`, `content-service`, and
`ai-service` (the latter six standalone microservices-study extractions, `ai-service` the sixth and
final), plus `dev-utils-service` and `dev-practice-service` (two new modules built directly
standalone from day one — not extractions, see their own sections above) — each with its own
`Dockerfile` (multi-stage: `maven:3.9.9-eclipse-temurin-21` build stage
running `mvn -pl <module> -am package` against the full reactor, `eclipse-temurin:21-jre-jammy`
runtime stage). All nine Dockerfiles use the **repo root** as their build context, since the Maven
reactor build needs sibling-module sources (`docker build -f gateway/Dockerfile .`, not
`docker build gateway/`). `gateway`'s `Dockerfile` only `COPY`s the sources of modules it actually
depends on (`common`/`infra`) plus every module's `pom.xml` (needed for Maven to parse the reactor's
full `<modules>` list even for modules it won't build) — it does not copy `identity-service`,
`ecommerce-service`, `task-service`, `social-service`, `content-service`, `ai-service`,
`dev-utils-service`, or `dev-practice-service` sources.

`docker-compose.apps.yml` (repo root) brings up all nine app containers plus
**one consolidated `services-liquibase` container** that runs all seven schema-owning standalone
services' migrations sequentially in a single `sh -c` loop (`ecommerce-service` → `identity-service`
→ `task-service` → `social-service` → `content-service` → `ai-service` → `dev-practice-service`,
each its own `liquibase ... update` invocation against its own mounted changelog directory) —
replaces what used to be six separate inline services (`ecommerce-liquibase`, `identity-liquibase`,
`task-liquibase`, `social-liquibase`, `content-liquibase`, `ai-liquibase`), one container per
service, before `dev-practice-service` joined the same loop as its seventh entry. Each of the seven
app containers' `depends_on` now points at this one `services-liquibase` service instead of its own
dedicated runner. Sequential execution is a deliberate improvement over the old shape, not just a
consolidation: all seven changelogs share one Postgres instance and one Liquibase
`DATABASECHANGELOG`/`DATABASECHANGELOGLOCK` tracking pair regardless of container count, so seven
containers starting in parallel (as they could before, since none of them depended on each other)
could contend for that lock; one container running them one at a time never contends with itself.
Only `task-service-liquibase.yml` and `social-service-liquibase.yml` — the two standalone
single-service compose files that predate this consolidation, for running just one service's
migration against Postgres's host-exposed port (`host.docker.internal`) outside the combined
apps-compose flow — are unaffected; `ecommerce-service`, `identity-service`, `content-service`,
`ai-service`, and `dev-practice-service` never got an equivalent standalone file of their own, so
the consolidated job is their only migration path (a doc/reality mismatch caught and fixed
2026-08-16 — several `CLAUDE.md`/`pom.xml`/`application.yml` comments across this reactor used to
claim all six of the original set had one). `gateway` has no migration runner of its own at all
(neither the old `dkp-liquibase` nor a slot in the new consolidated loop), since it has no Liquibase
changelog left to run; the one thing that runner used to do beyond `gateway`'s own concerns
(bootstrapping the `keycloak` schema, `DKP-0024`) now happens in `docker/postgres/init.sql`
instead. It has no infra containers of its own — it
must be run combined with `docker-compose.infra.yml` in one command, since that's
what puts every container in a single Compose project/network so service-name DNS
(`postgres`/`redis`/`minio`/`keycloak`) resolves:

```bash
docker compose -f docker-compose.infra.yml \
                -f docker-compose.apps.yml \
                up -d --build
```

`ecommerce-service`, `identity-service`, `task-service`, `social-service`, `content-service`,
`ai-service`, and `dev-practice-service` share the same `dev-premier` Postgres database as
`gateway`, each in its own schema
(`ecommerce`/`identity`/`task`/`social`/`content`/`ai`/`dev_practice` vs. `gateway`'s `product`,
which now holds no live tables at all — see the Database section above) — per-service-per-schema,
not per-service-per-database (see root `CLAUDE.md`'s Database Conventions and the
`project-microservices-extraction-plan` memory for why). **`dev-utils-service` shares none of
this** — its own `docker-compose.apps.yml` container block has no `SPRING_DATASOURCE_*`/
`KEYCLOAK_ISSUER_URI` env vars and no `depends_on` at all (not even `services-liquibase`), since it
has no database connection, no schema, and no JWT verification of any kind — see its own section
above. `task-service` and `social-service` are
the only two with their own standalone single-service `*-liquibase.yml` compose file at the repo
root for migrating outside the combined apps-compose flow (`task-service-liquibase.yml`,
`social-service-liquibase.yml`) — see the Migration Runners note above for why the other four don't
have one despite older docs claiming otherwise. `social-service` additionally needs a real MinIO connection at runtime
(`app.storage.*`, for avatar/attachment presigned URLs via `infra`'s `StorageService`) — the only one
of the six standalone extractions with that requirement, since none of the others ever mapped
avatar/attachment data. `ai-service`'s own container is the one with a genuine inter-service runtime
dependency on another standalone service today: `CONTENT_SERVICE_BASE_URL`/`INTERNAL_API_KEY` point
its `ContentServiceClient` at `content-service`'s Compose service name
(`http://content-service:8085`) — this used to be `gateway`'s container that carried these env vars,
back when `ai-service` was still embedded there; they moved to `ai-service`'s own container block
alongside `OPENAI_API_KEY`, `REDIS_HOST`/`REDIS_PASSWORD`, and an `ANTHROPIC_API_KEY` (optional) once
it went standalone. `gateway`'s own container was simplified in the same step — it no longer needs
any of those env vars or a `redis`/`content-service` `depends_on`, just
`SPRING_PROFILES_ACTIVE`/`KEYCLOAK_ISSUER_URI`/`FRONTEND_URL`, depending only on `minio`'s
healthcheck now that its own `dkp-liquibase` dependency is gone too.

`common`, `infra`, and the root `pom.xml` needed no changes for any of this — they already function
as this repo's shared-foundation modules (proven by `ecommerce-service` already depending on
`common`+`infra` as ordinary library jars, with zero Maven dependency on `gateway`, before
`identity-service`, `task-service`, `social-service`, `content-service`, and `ai-service` followed
the same pattern). `infra` did lose two classes as a direct result of `ai-service`'s extraction,
though: `CacheTtlProperties`/`CacheNames` were deleted as dead code once `gateway`'s
`RedisCacheConfig` (their only consumer) was found to have zero real `@Cacheable` usages anywhere in
the reactor and was deleted rather than moved — see `ai-service/CLAUDE.md`'s Rules section for the
full finding. Kafka/RabbitMQ messaging and a `kubernetes/` directory are not part of this yet — see
`docs/CHANGELOG.md`'s `[Unreleased]` entry for current scope.
