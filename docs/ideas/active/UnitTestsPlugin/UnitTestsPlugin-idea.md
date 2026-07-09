# UnitTestsPlugin — Refined Idea

## Problem

The Eventuate example services declare their unit-test-only dependencies via `testImplementation`, e.g.:

```groovy
testImplementation 'io.eventuate.tram.core:eventuate-tram-spring-events-publisher-starter'
```

This dependency is required by the unit tests in `src/test` that publish domain events, but the three existing Gradle test plugins in this repo (`IntegrationTestsPlugin`, `ComponentTestsPlugin`, `EndToEndTestsPlugin`) each configure their own `*Implementation` configuration to extend `testImplementation`:

```groovy
integrationTestImplementation.extendsFrom testImplementation
componentTestImplementation.extendsFrom  testImplementation
endToEndTestImplementation.extendsFrom   testImplementation
```

Consequently, every `testImplementation` dependency leaks into the integrationTest, componentTest, and endToEndTest classpaths. A concrete failure: an integration test for a CQRS view consumer that uses `DirectToKafkaDomainEventPublisher` fails because the `eventuate-tram-spring-events-publisher-starter` starter (only needed for unit tests) also ends up on the integration-test classpath and pulls in a conflicting `MessageProducer` bean requirement. The current workaround is to add `@Import(OrderHistoryEventConsumerConfiguration.class)` to the test — a symptom-level patch, not a fix.

## Solution — `UnitTestsPlugin`

Add a fourth Gradle plugin, `UnitTestsPlugin`, that provides configurations for unit-test-only dependencies that do NOT leak into the other test classpaths.

### Plugin identity

- **Class:** `io.eventuate.plugins.gradle.testing.UnitTestsPlugin` (in `src/main/groovy/...`).
- **Plugin ID:** `io.eventuate.plugins.gradle.testing.unit-tests`.
- Registered in this repo's `build.gradle` `gradlePlugin { plugins { ... } }` block alongside the existing three plugins, published via the existing `EventuatePublish` path.

### Configurations

The plugin defines exactly two new configurations:

- `unitTestImplementation`
- `unitTestRuntimeOnly`

Legacy `unitTestRuntime` (mentioned in the original idea) and `unitTestCompileOnly` are out of scope — this project targets modern Gradle.

### Wiring

The plugin adds the new configurations to the standard `test` source set's classpaths:

```groovy
sourceSets.test {
    compileClasspath += configurations.unitTestImplementation
    runtimeClasspath += configurations.unitTestImplementation +
                        configurations.unitTestRuntimeOnly
}
```

Because these configurations are added via `+=` on the source set's FileCollection (not via `extendsFrom` on a configuration referenced by the other three plugins), the deps do NOT participate in the `integrationTest*` / `componentTest*` / `endToEndTest*` extendsFrom chains, and therefore do not leak.

### Scope — deliberately minimal

The plugin does **not**:

- Auto-apply the `java` plugin (existing three plugins don't either; user is expected to apply `java` first).
- Inject any dependencies (no `unitTestRuntimeOnly 'org.junit.platform:junit-platform-launcher'` — the user's build.gradle already handles that via `testRuntimeOnly`).
- Configure the `test` task (`useJUnitPlatform()`, reports, etc. remain the user's responsibility).
- Modify the three existing plugins. The change is purely additive; `testImplementation` continues to leak into the other test classpaths for backward compatibility. Users migrate a dependency into `unitTestImplementation` only when they need it isolated.

### Verification

Extend the existing `test-project/` + `test-plugins.sh` harness:

1. Apply `io.eventuate.plugins.gradle.testing.unit-tests` in `test-project/build.gradle`.
2. Add a marker dependency (e.g. `unitTestImplementation 'com.google.guava:guava:33.0.0-jre'`) that is otherwise unused by the project.
3. In `test-plugins.sh`, assert:
   - The marker IS present on `sourceSets.test.compileClasspath` and `sourceSets.test.runtimeClasspath`.
   - The marker is NOT present on the corresponding classpaths of `integrationTest`, `componentTest`, or `endToEndTest`.

A one-off inline POC in `test-project/build.gradle` (reverted) confirmed this design works exactly as described: guava appeared only on the `test` classpaths and was absent from the other three.

## Classification

**Type C — Platform / infrastructure capability.** The deliverable is a reusable Gradle plugin consumed by every Eventuate Tram service that applies it; it changes how services are built, not their user-facing behavior. Full rationale in the discussion file.

## Non-goals

- Changing the behavior of `IntegrationTestsPlugin`, `ComponentTestsPlugin`, or `EndToEndTestsPlugin`.
- Providing an "isolated `testImplementation`" — users who want shared test utilities keep using `testImplementation`.
- Auto-migrating existing services; migration is opt-in per dependency.
