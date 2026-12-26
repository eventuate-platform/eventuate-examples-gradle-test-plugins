package io.eventuate.plugins.gradle.testing

import org.gradle.api.Plugin
import org.gradle.api.Project

class CompileAllPlugin implements Plugin<Project> {

    private static final String COMPILE_ALL = 'compileAll'

    @Override
    void apply(Project project) {

        if (!project.tasks.names.contains(COMPILE_ALL)) {
            project.tasks.register(COMPILE_ALL) {
                group = 'build'
                description = 'Compiles the main classes and all test classes'
            }
        }

        project.pluginManager.withPlugin('java') {
            addDependency(project, 'testClasses')
        }
    }

    // Waits until the build script has been evaluated, because it might define its own compileAll task
    static void addToCompileAll(Project project, String classesTaskName) {
        project.afterEvaluate {
            project.pluginManager.apply(CompileAllPlugin)
            addDependency(project, classesTaskName)
        }
    }

    private static void addDependency(Project project, String classesTaskName) {
        project.tasks.named(COMPILE_ALL) {
            dependsOn(classesTaskName)
        }
    }
}
