package io.eventuate.plugins.gradle.testing

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test

class IntegrationTestsPlugin implements Plugin<Project> {

    @Override
    void apply(Project project) {

        project.sourceSets {
            integrationTest {
                java {
                    compileClasspath += main.output + test.output
                    runtimeClasspath += main.output + test.output
                    srcDir project.file('src/integrationTest/java')
                }
                resources.srcDir project.file('src/integrationTest/resources')
            }
        }

        CompileAllPlugin.addToCompileAll(project, 'integrationTestClasses')

        project.configurations {
            integrationTestImplementation.extendsFrom testImplementation
            integrationTestRuntimeOnly.extendsFrom runtimeOnly
            integrationTestRuntime.extendsFrom testRuntime
        }

        project.dependencies {
            integrationTestRuntimeOnly "org.junit.platform:junit-platform-launcher"
        }

        project.task("integrationTest", type: Test) {
            testClassesDirs = project.sourceSets.integrationTest.output.classesDirs
            classpath = project.sourceSets.integrationTest.runtimeClasspath
            shouldRunAfter("test")
            useJUnitPlatform()
        }
        project.tasks.findByName("check").dependsOn(project.tasks.integrationTest)

        // Configure integrationTest to run after all test tasks across all projects
        project.afterEvaluate {
            def integrationTestTask = project.tasks.integrationTest
            project.rootProject.allprojects.each { sub ->
                if (sub != project) {
                    def subTest = sub.tasks.findByName("test")
                    if (subTest) {
                        integrationTestTask.shouldRunAfter(subTest)
                    }
                }
            }
        }

        project.tasks.withType(Test) {
            reports.html.destination = project.file("${project.reporting.baseDir}/${name}")
        }

        // Configure processIntegrationTestResources to handle duplicates
        project.tasks.processIntegrationTestResources {
            duplicatesStrategy = 'include'
        }
    }
}
