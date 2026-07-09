# UnitTestsPlugin — Platform Capability Specification

**Idea type:** C — Platform / infrastructure capability
**Related documents:**
- `UnitTestsPlugin-idea.md` (refined idea)
- `UnitTestsPlugin-discussion.md` (Q&A, classification rationale)

---

## 1. Purpose and Context

### 1.1 Purpose

Provide a Gradle plugin — `UnitTestsPlugin` — that lets an Eventuate Tram Spring Boot service declare dependencies that are visible only to code in the standard `test` source set (unit tests) and are guaranteed NOT to appear on the `integrationTest`, `componentTest`, or `endToEndTest` classpaths.

### 1.2 Background

This repository already publishes three Gradle plugins that add non-standard test source sets:

| Plugin ID | Class | Source set / task |
|---|---|---|
| `io.eventuate.plugins.gradle.testing.integration-tests` | `IntegrationTestsPlugin` | `integrationTest` |
| `io.eventuate.plugins.gradle.testing.component-tests` | `ComponentTestsPlugin` | `componentTest` |
| `io.eventuate.plugins.gradle.testing.end-to-end-tests` | `EndToEndTestsPlugin` | `endToEndTest` |

Each of those plugins wires its `*Implementation` configuration to `extendsFrom testImplementation` (see e.g. `ComponentTestsPlugin.groovy:31-33`), so any dependency declared via `testImplementation` transitively appears on all three broader test classpaths.

That inheritance is the source of a concrete production failure: an integration test for a CQRS view consumer using `DirectToKafkaDomainEventPublisher` breaks because `io.eventuate.tram.core:eventuate-tram-spring-events-publisher-starter` — declared as `testImplementation` for the unit tests — leaks onto the integration-test classpath and forces the Spring context to require a `MessageProducer` bean it does not have.

The current workaround (`@Import(OrderHistoryEventConsumerConfiguration.class)` in the failing test) is a symptom fix. The root fix is to provide a build-time mechanism for expressing "this dependency is for unit tests only" that Gradle can honour cleanly.

### 1.3 Context boundary

- The plugin lives in this repository (`eventuate-examples-gradle-test-plugins`) and is published via the existing `EventuatePublish` path.
- The plugin is purely additive: it does not modify the three existing plugins and does not change the current semantics of `testImplementation` (which continues to leak into `integrationTest`/`componentTest`/`endToEndTest` classpaths).

---

## 2. Consumers

| Consumer | Interaction |
|---|---|
| Eventuate Tram Spring Boot service authors | Apply the plugin in a service `build.gradle` and declare dependencies via `unitTestImplementation` / `unitTestRuntimeOnly` when isolation from the broader test classpaths is required. |
| `test-project/` inside this repo | Applies the plugin as the plugin's own verification harness. |
| Eventuate `EventuatePublish` pipeline | Publishes the plugin JAR + plugin marker artifact alongside the existing three plugins. |

**Non-consumers:** end users of the deployed services; runtime Spring components; production application code. The plugin affects build-time only.

---

## 3. Capabilities and Behaviors

### 3.1 Capability C1 — Define isolated unit-test configurations

When the plugin is applied to a project, it MUST create exactly two Gradle configurations on that project:

- `unitTestImplementation`
- `unitTestRuntimeOnly`

Neither configuration `extendsFrom` any other configuration. Neither is `extendsFrom`-referenced by `testImplementation`, `testRuntimeOnly`, `integrationTest*`, `componentTest*`, or `endToEndTest*`.

### 3.2 Capability C2 — Route to the `test` source set only

The plugin MUST add both configurations to the `test` source set's classpaths, using file-collection concatenation (not `extendsFrom`):

```groovy
sourceSets.test {
    compileClasspath += configurations.unitTestImplementation
    runtimeClasspath += configurations.unitTestImplementation +
                        configurations.unitTestRuntimeOnly
}
```

Rationale: because these additions happen on `sourceSets.test.compileClasspath` / `.runtimeClasspath` (a `FileCollection`), and NOT via `extendsFrom` on `testImplementation` or `testRuntimeOnly`, the `integrationTestImplementation.extendsFrom testImplementation` chain in the three existing plugins cannot pull `unitTest*` dependencies into their classpaths.

### 3.3 Capability C3 — Order-independence with the other three plugins

The plugin MUST work correctly whether it is applied before, after, or between the other three test plugins in a project. Since `UnitTestsPlugin` never touches `testImplementation`, `integrationTest*`, `componentTest*`, or `endToEndTest*`, no ordering constraint exists.

### 3.4 Explicit non-capabilities

The plugin MUST NOT:

- Auto-apply the `java` (or `java-library`) plugin. It relies on the user having applied `java` first, matching the existing three plugins.
- Inject any dependency (in particular, MUST NOT add `org.junit.platform:junit-platform-launcher` to `unitTestRuntimeOnly`).
- Configure the `test` task (no `useJUnitPlatform()`, no `reports.html.destination`, no `shouldRunAfter`, no `check.dependsOn` wiring).
- Modify `IntegrationTestsPlugin`, `ComponentTestsPlugin`, or `EndToEndTestsPlugin` behavior.
- Define a `unitTestRuntime` or `unitTestCompileOnly` configuration.

---

## 4. High-level APIs, Contracts, and Integration Points

### 4.1 Plugin identity (public contract)

| Attribute | Value |
|---|---|
| Plugin ID | `io.eventuate.plugins.gradle.testing.unit-tests` |
| Implementation class | `io.eventuate.plugins.gradle.testing.UnitTestsPlugin` |
| Language | Groovy |
| Location | `src/main/groovy/io/eventuate/plugins/gradle/testing/UnitTestsPlugin.groovy` |
| Registration | Added to `gradlePlugin { plugins { unitTestsPlugin { id = '...'; implementationClass = '...' } } }` in this repo's `build.gradle` |

### 4.2 Configurations exposed to consumers

| Configuration | Purpose | Test source-set classpath contribution |
|---|---|---|
| `unitTestImplementation` | Deps needed to compile and run unit tests | `test.compileClasspath` + `test.runtimeClasspath` |
| `unitTestRuntimeOnly` | Deps needed only at unit-test runtime | `test.runtimeClasspath` |

### 4.3 Consumer usage (public contract)

```groovy
plugins {
    id 'java'
    id 'io.eventuate.plugins.gradle.testing.integration-tests'
    id 'io.eventuate.plugins.gradle.testing.component-tests'
    id 'io.eventuate.plugins.gradle.testing.end-to-end-tests'
    id 'io.eventuate.plugins.gradle.testing.unit-tests'
}

dependencies {
    // Shared across all test source sets (leaks via extendsFrom):
    testImplementation 'org.junit.jupiter:junit-jupiter:5.10.0'
    testRuntimeOnly    'org.junit.platform:junit-platform-launcher'

    // Unit-test-only — will NOT appear on integration/component/e2e classpaths:
    unitTestImplementation 'io.eventuate.tram.core:eventuate-tram-spring-events-publisher-starter'
}
```

### 4.4 Publication contract

The plugin is published together with the existing three by the `EventuatePublish` plugin already applied in the repo `build.gradle`. No changes to publication configuration are required beyond adding the new plugin's block to `gradlePlugin { plugins { ... } }`.

---

## 5. Non-functional Requirements

| ID | Requirement |
|---|---|
| NF1 | Plugin application MUST NOT introduce Gradle deprecation warnings on the Gradle version currently used by this repo (`8.14.3` per the wrapper). |
| NF2 | Plugin application MUST complete in the project configuration phase — no `afterEvaluate` blocks required (contrast: the existing three plugins use `afterEvaluate` for cross-project task ordering; this plugin does not need that because it does no task wiring). |
| NF3 | Applying the plugin MUST NOT change the outputs or timing of the `test`, `integrationTest`, `componentTest`, `endToEndTest`, or `check` tasks in a project that declares no `unitTest*` dependencies (zero cost when unused). |
| NF4 | The plugin's Groovy source MUST target the same Groovy/Java level as the existing three plugins in `src/main/groovy/io/eventuate/plugins/gradle/testing/`. |
| NF5 | The plugin MUST be idempotent: applying it twice to the same project MUST NOT fail and MUST NOT double-count classpath entries (standard Gradle behavior for configuration declarations and `sourceSets` blocks). |

No SLAs beyond "works when applied"; this is a build-time plugin, not a runtime service.

---

## 6. Scenarios and Workflows

### 6.1 Primary end-to-end scenario — Isolation verified in `test-project`

**Actor:** the `test-plugins.sh` verification harness in this repo.
**Precondition:** `test-project/` applies all four plugins (`integration-tests`, `component-tests`, `end-to-end-tests`, `unit-tests`) and declares a marker dependency `unitTestImplementation 'com.google.guava:guava:33.0.0-jre'`.
**Steps:**
1. `test-plugins.sh` runs `./gradlew check` against `test-project/` and it MUST succeed.
2. The script inspects `sourceSets.test.compileClasspath` and asserts a file starting with `guava-` is present.
3. The script inspects `sourceSets.test.runtimeClasspath` and asserts a file starting with `guava-` is present.
4. The script inspects `sourceSets.integrationTest.compileClasspath`, `sourceSets.componentTest.compileClasspath`, `sourceSets.endToEndTest.compileClasspath` and asserts NO file starting with `guava-` is present in any of them.
5. The script inspects `sourceSets.integrationTest.runtimeClasspath`, `sourceSets.componentTest.runtimeClasspath`, `sourceSets.endToEndTest.runtimeClasspath` and asserts NO file starting with `guava-` is present in any of them.
6. The existing task-ordering assertions in `test-plugins.sh` (`:test → :integrationTest → :componentTest → :endToEndTest`) MUST continue to pass unchanged.

**Postcondition:** the script exits 0 iff C1 + C2 hold.

**Implementation note for the classpath inspection step:** the additions are made via `+=` on the source set's `FileCollection`, so `./gradlew dependencies --configuration testCompileClasspath` will NOT show them; the script must inspect the resolved source-set classpath (e.g. via a small `showClasspaths` task or by using `./gradlew -q :configurations` alternatives). The exact mechanism is left to the implementation but must inspect the same collections the compile/test tasks use.

### 6.2 Consumer workflow — Migrating a leaky dependency

**Actor:** an Eventuate service author whose integration test fails because a `testImplementation` dep leaks.
**Steps:**
1. Bump the version of `io.eventuate.plugins.gradle.testing:*` in the service's `plugins { }` block to the version that includes `UnitTestsPlugin`.
2. Add `id 'io.eventuate.plugins.gradle.testing.unit-tests'` to the service's `plugins { }` block.
3. Move the offending dependency line from `testImplementation` to `unitTestImplementation`.
4. Remove any `@Import(...)` workaround introduced in the affected integration test.
5. Run `./gradlew integrationTest` — it MUST now pass without the workaround.

**Postcondition:** the integration test no longer sees the unit-test-only dependency; unit tests continue to see it.

### 6.3 Consumer workflow — Fresh service with unit-test isolation from day one

**Actor:** an author scaffolding a new Eventuate service.
**Steps:**
1. Apply `java`, `integration-tests`, `component-tests`, `end-to-end-tests`, and `unit-tests` plugins.
2. Declare shared test utilities (`junit-jupiter`, `assertj`, `mockito`, etc.) via `testImplementation` — these remain shared across all four test source sets (existing behavior, unchanged).
3. Declare unit-test-only Spring starters or in-memory adapters via `unitTestImplementation`.
4. Declare integration/component/e2e specific deps via `integrationTestImplementation` / `componentTestImplementation` / `endToEndTestImplementation`.

**Postcondition:** each layer of tests has exactly the classpath it needs.

---

## 7. Constraints and Assumptions

### 7.1 Constraints

- The plugin MUST use only public Gradle API (no internal/incubating classes).
- The plugin MUST be written in Groovy (not Kotlin), matching the existing three plugins.
- The plugin MUST NOT change existing plugin behavior — no edits to `IntegrationTestsPlugin.groovy`, `ComponentTestsPlugin.groovy`, or `EndToEndTestsPlugin.groovy`.
- The plugin MUST NOT change the semantics of `testImplementation`. Dependencies declared via `testImplementation` continue to appear on `integrationTest`/`componentTest`/`endToEndTest` classpaths (that inheritance is preserved for backward compatibility).

### 7.2 Assumptions

- Consumers apply the `java` (or `java-library`) plugin before applying `UnitTestsPlugin`. If they do not, plugin application fails at configuration time with a Gradle error referencing missing `sourceSets.test`. This matches the failure mode of the three existing plugins.
- Consumers configure the `test` task (`useJUnitPlatform()`, JVM args, etc.) themselves. The plugin does not do this.
- The `EventuatePublish` machinery already used by this repo publishes the new plugin's marker artifact automatically once the plugin is declared in the `gradlePlugin { plugins { ... } }` block.
- The verification approach in section 6.1 assumes the `test-project/` in this repo remains the sole Gradle test-plugins verification harness.

---

## 8. Acceptance Criteria

The capability is accepted iff ALL of the following hold:

| ID | Criterion | How verified |
|---|---|---|
| A1 | `UnitTestsPlugin.groovy` exists at `src/main/groovy/io/eventuate/plugins/gradle/testing/UnitTestsPlugin.groovy` and defines a `Plugin<Project>` class. | File exists; `./gradlew build` compiles. |
| A2 | The plugin is registered with ID `io.eventuate.plugins.gradle.testing.unit-tests` and implementation class `io.eventuate.plugins.gradle.testing.UnitTestsPlugin` in this repo's root `build.gradle`. | Inspect `build.gradle`. |
| A3 | Applying the plugin creates `unitTestImplementation` and `unitTestRuntimeOnly` configurations on the target project. | `test-project/` applies the plugin and declares deps in both. |
| A4 | A `unitTestImplementation` dependency appears on `sourceSets.test.compileClasspath` and `sourceSets.test.runtimeClasspath`. | `test-plugins.sh` assertion (marker `guava-*.jar` present on both). |
| A5 | A `unitTestImplementation` dependency does NOT appear on `sourceSets.integrationTest.compileClasspath`, `sourceSets.integrationTest.runtimeClasspath`, `sourceSets.componentTest.compileClasspath`, `sourceSets.componentTest.runtimeClasspath`, `sourceSets.endToEndTest.compileClasspath`, or `sourceSets.endToEndTest.runtimeClasspath`. | `test-plugins.sh` assertions (marker absent on all six). |
| A6 | Applying the plugin does NOT change task-execution ordering. The existing ordering check (`:test → :integrationTest → :componentTest → :endToEndTest`) continues to pass. | Existing `test-plugins.sh` ordering assertion. |
| A7 | `./gradlew check` in `test-project/` succeeds with the plugin applied. | `test-plugins.sh` runs `../gradlew check`. |
| A8 | `README.md` at the repo root lists the new plugin in the Plugins table (`io.eventuate.plugins.gradle.testing.unit-tests`) with a one-line description. | Inspect `README.md`. |
| A9 | No new Gradle deprecation warnings are introduced by the plugin. | `./gradlew --warning-mode all check` in `test-project/` shows no new warnings attributable to `UnitTestsPlugin`. |
| A10 | The plugin's source contains no `afterEvaluate` block, no `project.plugins.apply('java')` call, no `Test` task registration, and no dependency injection (`project.dependencies { unitTestRuntimeOnly ... }`). | Source review; grep. |

---

## 9. Out of Scope

Explicitly not delivered by this capability:

- Any change to `IntegrationTestsPlugin`, `ComponentTestsPlugin`, or `EndToEndTestsPlugin`.
- A "shared test utilities" bucket separate from `testImplementation`; users continue to use `testImplementation` for that.
- Automated migration of existing services; teams migrate one dependency at a time as issues surface.
- A `unitTestCompileOnly` or `unitTestAnnotationProcessor` configuration.
- Kotlin DSL parity beyond what standard Gradle plugin ID resolution provides (a Kotlin-DSL `plugins { id("...") }` block already resolves any published Gradle plugin).
- ProjectBuilder / Gradle TestKit unit tests inside `src/test/groovy/`.
