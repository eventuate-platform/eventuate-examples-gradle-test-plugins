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

## Usage

```groovy
plugins {
    id 'java'
    id 'io.eventuate.plugins.gradle.testing.integration-tests' version 'VERSION'
    id 'io.eventuate.plugins.gradle.testing.component-tests' version 'VERSION'
    id 'io.eventuate.plugins.gradle.testing.end-to-end-tests' version 'VERSION'
}
```

## Task Execution Order

The plugins configure tasks to run in this order:

```
test -> integrationTest -> componentTest -> endToEndTest
```

All test tasks are wired to the `check` task.
