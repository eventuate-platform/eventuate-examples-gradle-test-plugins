package io.eventuate.plugins.gradle.testing

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test

class EndToEndTestsPlugin implements Plugin<Project> {

    @Override
    void apply(Project project) {

        project.sourceSets {
            endToEndTest {
                java {
                    compileClasspath += project.sourceSets.main.output + project.sourceSets.test.output
                    runtimeClasspath += project.sourceSets.main.output + project.sourceSets.test.output
                    srcDir project.file('src/endToEndTest/java')
                }
                resources.srcDir project.file('src/endToEndTest/resources')
            }
        }

        CompileAllPlugin.addToCompileAll(project, 'endToEndTestClasses')

        project.configurations {
            endToEndTestImplementation.extendsFrom testImplementation
            endToEndTestRuntimeOnly.extendsFrom runtimeOnly
            endToEndTestRuntime.extendsFrom testRuntime
        }

        project.dependencies {
            endToEndTestRuntimeOnly "org.junit.platform:junit-platform-launcher"
        }

        project.task("endToEndTest", type: Test) {
            testClassesDirs = project.sourceSets.endToEndTest.output.classesDirs
            classpath = project.sourceSets.endToEndTest.runtimeClasspath
            systemProperty "eventuate.servicecontainer.serviceimage.version", project.version
            useJUnitPlatform()
        }

        project.tasks.findByName("check").dependsOn(project.tasks.endToEndTest)

        project.tasks.withType(Test) {
            reports.html.destination = project.file("${project.reporting.baseDir}/${name}")
        }

        // Configure endToEndTest to run after all componentTest, integrationTest, and test tasks across all projects
        project.afterEvaluate {
            def endToEndTestTask = project.tasks.endToEndTest
            project.rootProject.allprojects.each { sub ->
                def subTest = sub.tasks.findByName("test")
                if (subTest) {
                    endToEndTestTask.shouldRunAfter(subTest)
                }
                def subIntegrationTest = sub.tasks.findByName("integrationTest")
                if (subIntegrationTest) {
                    endToEndTestTask.shouldRunAfter(subIntegrationTest)
                }
                def subComponentTest = sub.tasks.findByName("componentTest")
                if (subComponentTest) {
                    endToEndTestTask.shouldRunAfter(subComponentTest)
                }
                def subEndToEndTest = sub.tasks.findByName("endToEndTest")
                if (subEndToEndTest && subEndToEndTest != endToEndTestTask) {
                    endToEndTestTask.shouldRunAfter(subEndToEndTest)
                }
            }
        }

        // Configure processEndToEndTestResources to handle duplicates
        project.tasks.processEndToEndTestResources {
            duplicatesStrategy = 'include'
        }
    }
}
