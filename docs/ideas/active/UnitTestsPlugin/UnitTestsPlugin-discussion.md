# UnitTestsPlugin — Discussion

## Codebase Context (analyzed before questions)

- Three existing plugins in `src/main/groovy/io/eventuate/plugins/gradle/testing/`:
  - `IntegrationTestsPlugin` (id: `io.eventuate.plugins.gradle.testing.integration-tests`)
  - `ComponentTestsPlugin` (id: `io.eventuate.plugins.gradle.testing.component-tests`)
  - `EndToEndTestsPlugin` (id: `io.eventuate.plugins.gradle.testing.end-to-end-tests`)
- Each plugin creates a source set (`integrationTest` / `componentTest` / `endToEndTest`) and a `Test` task.
- Each plugin extends `testImplementation` into its own `*Implementation` configuration — this is the source of the leak described in the idea:
  ```
  integrationTestImplementation.extendsFrom testImplementation
  componentTestImplementation.extendsFrom  testImplementation
  endToEndTestImplementation.extendsFrom   testImplementation
  ```
- Each plugin also injects `org.junit.platform:junit-platform-launcher` into its `*RuntimeOnly` and sets `duplicatesStrategy = 'include'` on the corresponding `process*Resources` task.

---

## Q&A

### Q1 — Scope of the change

**Question:** The idea proposes a new `UnitTestsPlugin` with `unitTestImplementation` that is added to the `test` classpath but is NOT inherited by the other test types. What scope of change do you want?

**Options presented:**
- **Additive-only** — Add `UnitTestsPlugin` with `unitTestImplementation`; leave the existing three plugins alone.
- **Also stop inheritance** — Add `UnitTestsPlugin` AND modify the three existing plugins so integrationTest/componentTest/endToEndTest no longer extend `testImplementation`.
- **Additive + docs** — Additive plugin plus a documented convention distinguishing `testImplementation` (shared) from `unitTestImplementation` (unit-only).

**Answer:** **Additive-only**

The existing three plugins keep their `extendsFrom testImplementation` behavior. `UnitTestsPlugin` adds a brand-new pair of configurations that flow only into the `test` source set, so users can migrate the leaky deps (e.g. `eventuate-tram-spring-events-publisher-starter`) into `unitTestImplementation` without touching anything else.

### Q2 — Which configurations to define

**Question:** The idea file mentions `unitTestImplementation`, `unitTestRuntimeOnly`, and `unitTestRuntime`. `runtime` is legacy Gradle (removed in Gradle 7+). Which configurations should the plugin define?

**Options presented:**
- **impl + runtimeOnly** — Only `unitTestImplementation` and `unitTestRuntimeOnly`. Matches modern Gradle.
- **+ compileOnly** — Also `unitTestCompileOnly`.
- **All three from idea** — Verbatim from idea file, including legacy `unitTestRuntime`.

**Answer:** **impl + runtimeOnly**

The plugin defines two configurations only:
- `unitTestImplementation` — added to `test` compileClasspath and runtimeClasspath.
- `unitTestRuntimeOnly` — added to `test` runtimeClasspath.

Legacy `unitTestRuntime` and `unitTestCompileOnly` are out of scope. The idea file will be corrected accordingly.

### Q3 — Plugin ID and location

**Question:** What plugin ID should the new plugin use, and where does it live?

**Options presented:**
- **Same repo, `unit-tests`** — `io.eventuate.plugins.gradle.testing.unit-tests`, added to this repo.
- **Same repo, other name** — Same repo, different ID.
- **Separate repo** — Publish from a different repo.

**Answer:** **Same repo, `unit-tests`**

- Class: `io.eventuate.plugins.gradle.testing.UnitTestsPlugin` (in `src/main/groovy/...`).
- Plugin ID: `io.eventuate.plugins.gradle.testing.unit-tests`.
- Registered in this repo's `build.gradle` `gradlePlugin { plugins { ... } }` alongside the existing three.

### Q4 — Handling the `java` plugin dependency

**Question:** How should `UnitTestsPlugin` handle its dependency on the `java` plugin (which creates the `test` source set)?

**Options presented:**
- **Auto-apply java** — Call `project.plugins.apply('java')` inside the plugin.
- **Require java** — Fail (or defer via `withPlugin`) if java isn't applied.
- **Match existing plugins** — Follow whatever the existing three do.

**Answer:** **Match existing plugins**

The existing three plugins directly reference `project.sourceSets { integrationTest { ... } }` etc. without applying `java` or guarding with `pluginManager.withPlugin`. They rely on the user having applied `java` (or `java-library`) first, and would fail with a Gradle error otherwise. `UnitTestsPlugin` follows the same implicit convention — no auto-apply, no explicit check.

### Q5 — Scope of plugin work

**Question:** Beyond defining `unitTestImplementation`/`unitTestRuntimeOnly` and wiring them into the `test` source set classpath, should `UnitTestsPlugin` do anything else?

**Options presented:**
- **Minimal** — Only define and wire the two configurations.
- **Also junit-launcher** — Also inject `junit-platform-launcher` into `unitTestRuntimeOnly`.
- **Full parity** — Match the existing plugins: inject launcher, configure `useJUnitPlatform()`, set `reports.html.destination`.

**Answer:** **Minimal**

The plugin only:
1. Defines `unitTestImplementation` and `unitTestRuntimeOnly` configurations.
2. Adds them to `sourceSets.test.compileClasspath` / `runtimeClasspath`.

No dependency injection, no `test` task configuration (`useJUnitPlatform()`, reports, etc.), no `check` wiring. The user's build.gradle is responsible for the `test` task setup — the plugin's job is strictly isolation of unit-test-only dependencies.

### Q6 — Testing the plugin

**Question:** How should `UnitTestsPlugin` be tested?

**Options presented:**
- **Extend existing test-project** — Apply the new plugin to `test-project/build.gradle`, add a marker `unitTestImplementation` dep, and extend `test-plugins.sh` to verify presence on `test` classpath and absence on the three other classpaths.
- **Separate test-project** — Add a dedicated second project + script.
- **Groovy unit tests** — Use ProjectBuilder / TestKit assertions in `src/test/groovy/`.

**Answer:** **Extend existing test-project**

- Apply `io.eventuate.plugins.gradle.testing.unit-tests` in `test-project/build.gradle`.
- Add a marker dep (e.g. `unitTestImplementation 'com.google.guava:guava:33.0.0-jre'`) that isn't otherwise on any classpath, so its presence/absence is a reliable isolation signal.
- Add assertions to `test-plugins.sh` that inspect the four `*RuntimeClasspath` (and/or `*CompileClasspath`) configurations and verify:
  1. The marker dep IS on `testRuntimeClasspath` / `testCompileClasspath`.
  2. The marker dep is NOT on `integrationTestRuntimeClasspath`, `componentTestRuntimeClasspath`, or `endToEndTestRuntimeClasspath` (nor their compile counterparts).
- Existing task-ordering checks in `test-plugins.sh` remain unchanged (unit tests already run first as `test`).

---

## Classification

**Type C — Platform/infrastructure capability.**

**Rationale:**
- The deliverable is a reusable Gradle plugin published from this repo's `gradlePlugin` block, consumed by every Eventuate Tram Spring Boot service that applies it. That is infrastructure — it changes how services are built, not how end users interact with them.
- It is not (A) user-facing: no end-user-visible behavior; the audience is Eventuate service authors.
- It is not (B) an architecture POC: the design is well-understood Gradle configuration-inheritance mechanics; no novel architectural risk to validate.
- It is not (D) an example/educational repo: although this repo is small, its output (plugins on the Gradle Plugin Portal / Eventuate Maven repo) is production infrastructure used by real services.
- It sits alongside `IntegrationTestsPlugin`, `ComponentTestsPlugin`, and `EndToEndTestsPlugin` — all clearly platform-tier build tooling — and shares their publication path via `EventuatePublish`.
