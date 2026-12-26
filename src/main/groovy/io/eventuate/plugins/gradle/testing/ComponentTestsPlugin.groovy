package io.eventuate.plugins.gradle.testing

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.Copy
import org.gradle.api.tasks.testing.Test

class ComponentTestsPlugin implements Plugin<Project> {

    @Override
    void apply(Project project) {

        def copyDockerfile = project.tasks.register("copyDockerfile", Copy) {
            from(project.projectDir)
            include("Dockerfile")
            into(project.layout.buildDirectory.dir("generated/sources/dockerfiles"))
        }

        project.sourceSets {
            componentTest {
                java {
                    compileClasspath += main.output + test.output
                    runtimeClasspath += main.output + test.output
                    srcDir project.file('src/componentTest/java')
                }
                resources.srcDir project.file('src/componentTest/resources')
                resources.srcDir copyDockerfile
            }
        }

        CompileAllPlugin.addToCompileAll(project, 'componentTestClasses')

        project.configurations {
            componentTestImplementation.extendsFrom testImplementation
            componentTestRuntimeOnly.extendsFrom runtimeOnly
            componentTestRuntime.extendsFrom testRuntime
        }

        project.dependencies {
            componentTestRuntimeOnly "org.junit.platform:junit-platform-launcher"
        }

        project.task("componentTest", type: Test) {
            testClassesDirs = project.sourceSets.componentTest.output.classesDirs
            classpath = project.sourceSets.componentTest.runtimeClasspath
            shouldRunAfter("test")
            // Ensures that JAR is built prior to building images
            dependsOn("assemble")
            systemProperty "eventuate.servicecontainer.serviceimage.version", project.version
            useJUnitPlatform()
        }

        // Configure componentTest to run after all integrationTest and test tasks across all projects
        project.afterEvaluate {
            def componentTestTask = project.tasks.componentTest
            project.rootProject.allprojects.each { sub ->
                def subTest = sub.tasks.findByName("test")
                if (subTest) {
                    componentTestTask.shouldRunAfter(subTest)
                }
                def subIntegrationTest = sub.tasks.findByName("integrationTest")
                if (subIntegrationTest) {
                    componentTestTask.shouldRunAfter(subIntegrationTest)
                }
                def subComponentTest = sub.tasks.findByName("componentTest")
                if (subComponentTest && subComponentTest != componentTestTask) {
                    componentTestTask.shouldRunAfter(subComponentTest)
                }
            }
        }

        project.tasks.findByName("check").dependsOn(project.tasks.componentTest)

        project.tasks.withType(Test) {
            reports.html.destination = project.file("${project.reporting.baseDir}/${name}")
        }

        project.tasks.processComponentTestResources {
            duplicatesStrategy = 'include'
        }
    }
}
