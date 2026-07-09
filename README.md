# An Eventuate project

<img class="img-responsive" src="https://eventuate.io/i/logo.gif">

This project is part of [Eventuate](http://eventuate.io), which is a microservices collaboration platform.

# eventuate-examples-gradle-test-plugins

Gradle plugins for configuring integration, component, and end-to-end test source sets with proper task ordering.

## Plugins

| Plugin ID | Description |
|-----------|-------------|
| `io.eventuate.plugins.gradle.testing.integration-tests` | Configures `integrationTest` source set and task |
| `io.eventuate.plugins.gradle.testing.component-tests` | Configures `componentTest` source set and task |
| `io.eventuate.plugins.gradle.testing.end-to-end-tests` | Configures `endToEndTest` source set and task |
| `io.eventuate.plugins.gradle.testing.unit-tests` | Configures unitTestImplementation and unitTestRuntimeOnly configurations that route to the test source set only (do not leak into integrationTest/componentTest/endToEndTest classpaths) |

## Usage

```groovy
plugins {
    id 'java'
    id 'io.eventuate.plugins.gradle.testing.integration-tests' version 'VERSION'
    id 'io.eventuate.plugins.gradle.testing.component-tests' version 'VERSION'
    id 'io.eventuate.plugins.gradle.testing.end-to-end-tests' version 'VERSION'
    id 'io.eventuate.plugins.gradle.testing.unit-tests' version 'VERSION'
}
```

### Isolated unit-test dependencies

Use `unitTestImplementation` for dependencies that must reach only the `test` source set and never leak into the `integrationTest`/`componentTest`/`endToEndTest` classpaths — for example, a Spring starter needed only by unit tests:

```groovy
dependencies {
    unitTestImplementation 'io.eventuate.tram.core:eventuate-tram-spring-events-publisher-starter'
}
```

## Task Execution Order

The plugins configure tasks to run in this order:

```
test -> integrationTest -> componentTest -> endToEndTest
```

All test tasks are wired to the `check` task.
