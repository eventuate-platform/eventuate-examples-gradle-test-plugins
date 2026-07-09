package io.eventuate.plugins.gradle.testing

import org.gradle.api.Plugin
import org.gradle.api.Project

class UnitTestsPlugin implements Plugin<Project> {

    @Override
    void apply(Project project) {

        project.configurations {
            unitTestImplementation
            unitTestRuntimeOnly
        }

        project.sourceSets {
            test {
                compileClasspath += project.configurations.unitTestImplementation
                runtimeClasspath += project.configurations.unitTestImplementation +
                                    project.configurations.unitTestRuntimeOnly
            }
        }
    }
}
