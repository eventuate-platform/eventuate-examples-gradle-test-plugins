Now I have enough context. This is a Type C (Platform/infrastructure capability) idea. The project has an existing Gradle build with three registered plugins, a `test-project/` verification harness, and CircleCI CI. I'll produce the plan.

```markdown
# UnitTestsPlugin — Steel-Thread Implementation Plan

## Idea Type

**Type C — Platform / infrastructure capability.**
The deliverable is a fourth Gradle plugin (`UnitTestsPlugin`) that lets Eventuate Tram services declare unit-test-only dependencies that do NOT leak into `integrationTest`/`componentTest`/`endToEndTest` classpaths. It is purely additive: no changes to the three existing plugins, no runtime behavior changes.

## Instructions for Coding Agent

- IMPORTANT: Use simple commands that you have permission to execute. Avoid complex commands that may fail due to permission issues.

### Required Skills

Use these skills by invoking them before the relevant action:

| Skill | When to Use |
|-------|-------------|
| `idea-to-code:plan-tracking` | ALWAYS - track task completion in the plan file |
| `idea-to-code:tdd` | When implementing code - write failing tests first |
| `idea-to-code:commit-guidelines` | Before creating any git commit |
| `idea-to-code:incremental-development` | When writing multiple similar files (tests, classes, configs) |
| `idea-to-code:testing-scripts-and-infrastructure` | When building shell scripts or test infrastructure |
| `idea-to-code:dockerfile-guidelines` | When creating or modifying Dockerfiles |
| `idea-to-code:file-organization` | When moving, renaming, or reorganizing files |
| `idea-to-code:debugging-ci-failures` | When investigating CI build failures |
| `idea-to-code:test-runner-java-gradle` | When running tests in Java/Gradle projects |

### TDD Requirements

- NEVER write production code (`src/main/java/**/*.java`) without first writing a failing test
- Before using Write on any `.java` file in `src/main/`, ask: "Do I have a failing test?" If not, write the test first
- When task direction changes mid-implementation, return to TDD PLANNING state and write a test first

### Verification Requirements

- Hard rule: NEVER git commit, git push, or open a PR unless you have successfully run the project's test command and it exits 0
- Hard rule: If running tests is blocked for any reason (including permissions), ALWAYS STOP immediately. Print the failing command, the exact error output, and the permission/path required
- Before committing, ALWAYS print a Verification section containing the exact test command (NOT an ad-hoc command - it must be a proper test command such as `./test-scripts/*.sh`, `./scripts/test.sh`, or `./gradlew build`/`./gradlew check`), its exit code, and the last 20 lines of output

---

## Context notes for the coding agent

- **Baseline precondition (run before starting Thread 1).** Confirm `./gradlew build` and `./test-plugins.sh` both exit 0 on `master` before writing any code. If either fails on the untouched baseline, STOP and report the failure — subsequent threads assume the pre-existing three-plugin build is green.
- **The repo already has a working build and CI.** The plugin project builds via `./gradlew build` and is validated end-to-end by `./test-plugins.sh` (which builds/applies the plugins against `test-project/` and asserts task ordering). CircleCI (`.circleci/config.yml`) runs `./test-plugins.sh && ./gradlew build publishEventuateArtifacts`. Do NOT recreate CI. Do NOT add `.github/workflows/ci.yml`.
- **The three existing plugins are frozen.** Do NOT edit `IntegrationTestsPlugin.groovy`, `ComponentTestsPlugin.groovy`, or `EndToEndTestsPlugin.groovy`.
- **All work is additive.** Add a new plugin class, register it in `build.gradle`, apply it in `test-project/build.gradle`, and extend `test-plugins.sh` with new assertions. Do not remove or rename anything that already passes.
- **All paths in this plan are relative to the project root** (`/Users/cer/src/eventuate/eventuate-examples-gradle-test-plugins/`, i.e. the current working directory).
- **Follow TDD.** For each task, add the failing verification assertion (either an extended block in `test-plugins.sh` or an inline `test-project` task) BEFORE writing the plugin code that satisfies it.
- **Steps are implemented using TDD.** A separate skill governs how to progress; the plan itself does not restate TDD mechanics.

---

## Steel Thread 1: `unitTestImplementation` deps reach the `test` classpath only — no leakage into other test source sets, plugin is warning-free
Deliver Scenario 6.1 and Acceptance Criteria A5, A9, and A10 together as one user-visible outcome. A dep declared via `unitTestImplementation` MUST appear on `sourceSets.test.compileClasspath` and `sourceSets.test.runtimeClasspath` and MUST NOT appear on any of the six `{integrationTest,componentTest,endToEndTest}.{compileClasspath,runtimeClasspath}` slots. Ship the audit script (no deprecation warnings, no forbidden constructs) in this same thread so the plugin is never merged in a state that violates A9/A10.

- [x] **Task 1.1: `unitTestImplementation` dep appears on `sourceSets.test.compileClasspath` and `sourceSets.test.runtimeClasspath` AND is absent from `integrationTest`/`componentTest`/`endToEndTest` classpaths**
  - TaskType: OUTCOME
  - Entrypoint: `./test-plugins.sh`
  - Observable: After the existing `../gradlew check` passes, a new assertion block in `test-plugins.sh` prints `OK: guava on test.compileClasspath`, `OK: guava on test.runtimeClasspath`, and six `OK: guava absent from <sourceSet>.<classpathKind>` lines (for `integrationTest`/`componentTest`/`endToEndTest` × `compile`/`runtime`). Script exits 0. If ANY of the six other classpaths contains a `guava-*` file, the script prints `FAIL: guava leaked into <sourceSet>.<classpathKind>` and exits 1.
  - Evidence: ``./test-plugins.sh` exits 0; grep of its stdout finds both `OK: guava on test.*` lines and all six `OK: guava absent ...` lines. Assertions call `../gradlew -q showClasspath -PsourceSet=<name> -PclasspathKind=<kind>` inside `test-project/`. Regression check: if you temporarily change the `UnitTestsPlugin` wiring to `configurations.unitTestImplementation.extendsFrom testImplementation` and re-run, the script MUST fail with `FAIL: guava leaked into ...` — confirming the assertion actually catches leakage. Revert before committing.`
  - Steps:
    - [x] In `test-project/build.gradle`, add a `showClasspath` task that resolves and prints, one per line, `project.sourceSets[project.findProperty('sourceSet')][project.findProperty('classpathKind') == 'compile' ? 'compileClasspath' : 'runtimeClasspath'].files*.name`. This is the classpath-inspection mechanism noted in `docs/ideas/active/UnitTestsPlugin/UnitTestsPlugin-spec.md:168`.
    - [x] In `test-plugins.sh`, append a new section titled `Verifying UnitTestsPlugin classpath wiring...` that (a) invokes `../gradlew -q showClasspath -PsourceSet=test -PclasspathKind=compile` and greps for `^guava-`, printing `OK: guava on test.compileClasspath` on success and `FAIL: guava missing from test.compileClasspath` on failure with `exit 1`, and (b) does the same for `-PclasspathKind=runtime`. Then loop over the six `(sourceSet, classpathKind)` pairs `integrationTest/compile`, `integrationTest/runtime`, `componentTest/compile`, `componentTest/runtime`, `endToEndTest/compile`, `endToEndTest/runtime`; for each, grep for `^guava-` and print `OK: guava absent from <sourceSet>.<classpathKind>` if grep finds nothing (else `FAIL` and `exit 1`). Run `./test-plugins.sh` and confirm the presence assertions FAIL (guava is not yet on the classpath because the plugin does not exist).
    - [x] Create `src/main/groovy/io/eventuate/plugins/gradle/testing/UnitTestsPlugin.groovy` implementing `Plugin<Project>`. In `apply(Project project)`: (1) create configurations `unitTestImplementation` and `unitTestRuntimeOnly` with NO `extendsFrom`; (2) inside a `project.sourceSets { test { ... } }` block, do `compileClasspath += project.configurations.unitTestImplementation` and `runtimeClasspath += project.configurations.unitTestImplementation + project.configurations.unitTestRuntimeOnly`. Do NOT: apply the `java` plugin, add any dependency (no `junit-platform-launcher`), configure the `test` task, use `afterEvaluate`, or edit the other three plugin classes.
    - [x] In the project root `build.gradle`, add a fourth entry to `gradlePlugin { plugins { ... } }` with `id = 'io.eventuate.plugins.gradle.testing.unit-tests'` and `implementationClass = 'io.eventuate.plugins.gradle.testing.UnitTestsPlugin'`.
    - [x] In `test-project/build.gradle`, add `id 'io.eventuate.plugins.gradle.testing.unit-tests'` to the `plugins { }` block (after the other three test-plugin ids) and add `unitTestImplementation 'com.google.guava:guava:33.0.0-jre'` to the `dependencies { }` block as the marker dep from Scenario 6.1.
    - [x] Run `./test-plugins.sh` and confirm exit 0 with the two `OK: guava on test.*` lines, all six `OK: guava absent ...` lines, and the pre-existing `Task order verification PASSED` line all present in stdout.
    - [x] Perform the leakage regression check inline: temporarily edit `UnitTestsPlugin.groovy` to add `configurations.unitTestImplementation.extendsFrom project.configurations.testImplementation`, run `./test-plugins.sh`, confirm it exits non-zero with `FAIL: guava leaked into integrationTest.compileClasspath` (or similar), then revert the edit and re-run to confirm exit 0. Do NOT commit the temporary edit.
- [x] **Task 1.2: `UnitTestsPlugin` produces no deprecation warnings and its source contains no forbidden constructs**
  - TaskType: INFRA
  - Entrypoint: `./test-scripts/test-unit-tests-plugin-audit.sh`
  - Observable: The audit script (created by this task) exits 0. It runs `./gradlew --warning-mode all check` in `test-project/`, greps its output for the substrings `deprecated` and `will be removed`, and prints `OK: no deprecation warnings` if none are found (else `FAIL` and `exit 1`). It also greps `src/main/groovy/io/eventuate/plugins/gradle/testing/UnitTestsPlugin.groovy` for `afterEvaluate`, `apply plugin: 'java'`, `plugins.apply('java')`, `Test)` (the `Test` task type), and `unitTestRuntimeOnly ` (an injected dependency line inside a `dependencies` block), and asserts NONE are present; prints `OK: no forbidden constructs in UnitTestsPlugin.groovy` on success (else `FAIL` and `exit 1`).
  - Evidence: `Run `./test-scripts/test-unit-tests-plugin-audit.sh`; assert exit 0 and both `OK:` lines present in stdout. Regression check: temporarily add `project.afterEvaluate { }` to `UnitTestsPlugin.groovy`, re-run the audit, confirm it fails with `FAIL: forbidden construct 'afterEvaluate' found`, then revert.`
  - Steps:
    - [x] Create `test-scripts/test-unit-tests-plugin-audit.sh` that (a) `cd`s to `test-project/`, runs `../gradlew --warning-mode all check`, captures stdout+stderr, and greps for `deprecated` / `will be removed`; (b) greps `src/main/groovy/io/eventuate/plugins/gradle/testing/UnitTestsPlugin.groovy` for the forbidden constructs listed above. Make it executable (`chmod +x`).
    - [x] Run `./test-scripts/test-unit-tests-plugin-audit.sh` and confirm exit 0.
    - [x] Perform the regression check: temporarily add `project.afterEvaluate { }` to `UnitTestsPlugin.groovy`, re-run the audit, confirm non-zero exit with `FAIL: forbidden construct 'afterEvaluate' found`, then revert and re-run to confirm exit 0. Do NOT commit the temporary edit.
    - [x] Append `./test-scripts/test-unit-tests-plugin-audit.sh` invocation to the tail of `test-plugins.sh` (after all classpath assertions) so CircleCI runs it as part of the existing `./test-plugins.sh && ./gradlew build publishEventuateArtifacts` chain from `.circleci/config.yml:10`. Re-run `./test-plugins.sh` and confirm exit 0.
## Steel Thread 2: `unitTestRuntimeOnly` reaches `sourceSets.test.runtimeClasspath` only (not `compileClasspath`) and remains isolated

Cover the second configuration (`unitTestRuntimeOnly`) and validate its runtime-only routing per section 4.2 of the spec. This proves the plugin's separation of implementation vs runtime deps behaves like Gradle's `testImplementation`/`testRuntimeOnly` split for the isolated bucket.

- [x] **Task 2.1: `unitTestRuntimeOnly` marker appears on `test.runtimeClasspath`, not on `test.compileClasspath`, and not on any other-source-set classpath**
  - TaskType: OUTCOME
  - Entrypoint: `./test-plugins.sh`
  - Observable: A new assertion block prints `OK: commons-lang3 on test.runtimeClasspath`, `OK: commons-lang3 absent from test.compileClasspath`, and six `OK: commons-lang3 absent from <sourceSet>.<classpathKind>` lines (for `integrationTest`/`componentTest`/`endToEndTest` × `compile`/`runtime`). Script exits 0.
  - Evidence: Run `./test-plugins.sh`; grep stdout for all eight `OK: commons-lang3 ...` lines and assert exit 0. Regression check: if you temporarily replace `unitTestRuntimeOnly` with `unitTestImplementation` for the marker in `test-project/build.gradle`, the `absent from test.compileClasspath` assertion MUST fail (because implementation deps DO reach compileClasspath). Revert before committing.
  - Steps:
    - [x] Add a second, distinct marker dep to `test-project/build.gradle`: `unitTestRuntimeOnly 'org.apache.commons:commons-lang3:3.14.0'`. Use a different artifact than guava so grep patterns don't collide.
    - [x] In `test-plugins.sh`, append a section titled `Verifying UnitTestsPlugin runtimeOnly routing...` that: (1) asserts `commons-lang3-` IS present on `test.runtimeClasspath`; (2) asserts `commons-lang3-` is ABSENT from `test.compileClasspath`; (3) asserts `commons-lang3-` is ABSENT from each of the six `{integrationTest,componentTest,endToEndTest}.{compile,runtime}Classpath` classpaths. On any violation, print `FAIL: ...` and `exit 1`.
    - [x] Run `./test-plugins.sh` and confirm exit 0 with all eight new `OK: commons-lang3 ...` lines present, and all previous `OK: guava ...` and `Task order verification PASSED` lines still present.
    - [x] Perform the regression check: temporarily change the marker line in `test-project/build.gradle` from `unitTestRuntimeOnly` to `unitTestImplementation`, run `./test-plugins.sh`, confirm it fails with `FAIL: commons-lang3 leaked into test.compileClasspath` (or the equivalent), then revert the change and re-run to confirm exit 0. Do NOT commit the temporary edit.

---

## Steel Thread 3: `README.md` documents the fourth plugin so consumers can adopt it

Fulfil acceptance criterion A8: the Plugins table in `README.md` MUST list `io.eventuate.plugins.gradle.testing.unit-tests` with a one-line description, and the Usage example MUST show it applied.

- [x] **Task 3.1: `README.md` lists `UnitTestsPlugin` in the Plugins table and Usage example**
  - TaskType: INFRA
  - Entrypoint: `./test-plugins.sh`
  - Observable: `README.md` contains a Plugins-table row for `io.eventuate.plugins.gradle.testing.unit-tests` with the description `Configures unitTestImplementation and unitTestRuntimeOnly configurations that route to the test source set only (do not leak into integrationTest/componentTest/endToEndTest classpaths)`. The Usage code block in `README.md` includes `id 'io.eventuate.plugins.gradle.testing.unit-tests' version 'VERSION'`. `./test-plugins.sh` continues to exit 0.
  - Evidence: Grep `README.md` for the exact strings `io.eventuate.plugins.gradle.testing.unit-tests` (twice — once in the table row, once in the usage block) and for the description substring `route to the test source set only`. Run `./test-plugins.sh` after the README edit and confirm exit 0 (this catches accidental breakage of the plugin/harness from copy-paste errors elsewhere).
  - Steps:
    - [x] Extend the Plugins table in `README.md` with a fourth row for `io.eventuate.plugins.gradle.testing.unit-tests` and the one-line description above.
    - [x] Extend the Usage code block in `README.md` to include `id 'io.eventuate.plugins.gradle.testing.unit-tests' version 'VERSION'` as the fourth plugin id.
    - [x] Add a short subsection under Usage titled `Isolated unit-test dependencies` with a two-to-three-line example showing `unitTestImplementation` used for a Spring starter that must not leak into other test classpaths (mirror the example in `docs/ideas/active/UnitTestsPlugin/UnitTestsPlugin-spec.md:113`).
    - [x] Run `./test-plugins.sh` and confirm exit 0.

---

## Change History
### 2026-07-09 17:26 - replace-thread
Merge original Threads 2 and 3 into one thread (positive + isolation assertions of unitTestImplementation are one user goal, not two) and absorb Thread 6's audit as a second task in this thread so quality gates travel with the plugin change.

### 2026-07-09 17:26 - delete-thread
Original Thread 3 (isolation-only assertions) is absorbed into Thread 2; a steel thread should implement an entire user goal, not split implementation from its regression check.

### 2026-07-09 17:26 - delete-thread
Audit thread absorbed as Task 2.2. Quality constraints (no deprecation warnings, no forbidden constructs) are NFRs on the plugin implementation — they must travel with every thread that touches the plugin, not sit at the end where the plugin exists in a violating state between merge points.

### 2026-07-09 17:26 - delete-thread
Baseline is not a user goal — it produces no code change and no deliverable. Moved to the Context notes as a one-line precondition: 'Before starting, confirm ./test-plugins.sh exits 0 on master.'

### 2026-07-09 19:00 - mark-task-complete
Added test-scripts/test-unit-tests-plugin-audit.sh; audit passes; regression check verified; appended to test-plugins.sh

### 2026-07-09 19:03 - mark-task-complete
Added unitTestRuntimeOnly commons-lang3:3.14.0 marker; test-plugins.sh now asserts routing to test.runtimeClasspath only; regression check verified.

### 2026-07-09 19:05 - mark-task-complete
README updated: fourth-plugin table row, usage-block id, and Isolated unit-test dependencies subsection; ./test-plugins.sh exit 0
