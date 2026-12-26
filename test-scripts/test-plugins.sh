#!/bin/bash

set -e

cd "$(dirname "$0")/../test-project"

echo "Building test-project..."
../gradlew check

echo ""
echo "Verifying plugin task execution order..."

output=$(../gradlew check --dry-run 2>&1)

# Extract task order (line numbers)
test_line=$(echo "$output" | grep -n "^:test SKIPPED" | cut -d: -f1)
integration_line=$(echo "$output" | grep -n "^:integrationTest SKIPPED" | cut -d: -f1)
component_line=$(echo "$output" | grep -n "^:componentTest SKIPPED" | cut -d: -f1)
endtoend_line=$(echo "$output" | grep -n "^:endToEndTest SKIPPED" | cut -d: -f1)

errors=0

if [ -z "$test_line" ]; then
    echo "FAIL: :test task not found"
    errors=$((errors + 1))
fi

if [ -z "$integration_line" ]; then
    echo "FAIL: :integrationTest task not found"
    errors=$((errors + 1))
fi

if [ -z "$component_line" ]; then
    echo "FAIL: :componentTest task not found"
    errors=$((errors + 1))
fi

if [ -z "$endtoend_line" ]; then
    echo "FAIL: :endToEndTest task not found"
    errors=$((errors + 1))
fi

if [ $errors -gt 0 ]; then
    echo "$output"
    exit 1
fi

# Verify order
if [ "$test_line" -ge "$integration_line" ]; then
    echo "FAIL: :test ($test_line) should run before :integrationTest ($integration_line)"
    errors=$((errors + 1))
fi

if [ "$integration_line" -ge "$component_line" ]; then
    echo "FAIL: :integrationTest ($integration_line) should run before :componentTest ($component_line)"
    errors=$((errors + 1))
fi

if [ "$component_line" -ge "$endtoend_line" ]; then
    echo "FAIL: :componentTest ($component_line) should run before :endToEndTest ($endtoend_line)"
    errors=$((errors + 1))
fi

if [ $errors -gt 0 ]; then
    echo ""
    echo "Task order verification FAILED"
    exit 1
fi

echo "OK: :test ($test_line) -> :integrationTest ($integration_line) -> :componentTest ($component_line) -> :endToEndTest ($endtoend_line)"
echo "Task order verification PASSED"

echo ""
echo "Verifying compileAll..."

assert_compile_all_runs() {
    compileAllTask="$1"
    shift
    compile_all_output=$(../gradlew "$compileAllTask" --dry-run 2>&1) || { echo "$compile_all_output"; echo "FAIL: ${compileAllTask} could not be run"; exit 1; }
    for classesTask in "$@"; do
        if echo "$compile_all_output" | grep -q "^${classesTask} SKIPPED"; then
            echo "OK: ${compileAllTask} runs ${classesTask}"
        else
            echo "FAIL: ${compileAllTask} does not run ${classesTask}"
            exit 1
        fi
    done
}

assert_compile_all_runs :unit-tests-only:compileAll :unit-tests-only:testClasses
assert_compile_all_runs :own-compile-all:compileAll :own-compile-all:testClasses :own-compile-all:integrationTestClasses :own-compile-all:componentTestClasses :own-compile-all:endToEndTestClasses
assert_compile_all_runs :compileAll :testClasses :integrationTestClasses :componentTestClasses :endToEndTestClasses

echo ""
echo "Verifying UnitTestsPlugin classpath wiring..."

assert_present() {
    sourceSet="$1"
    classpathKind="$2"
    depLabel="${3:-guava}"
    depPattern="${4:-^guava-}"
    classpath_output=$(../gradlew -q showClasspath -PsourceSet="$sourceSet" -PclasspathKind="$classpathKind")
    if echo "$classpath_output" | grep -q "$depPattern"; then
        echo "OK: ${depLabel} on ${sourceSet}.${classpathKind}Classpath"
    else
        echo "FAIL: ${depLabel} missing from ${sourceSet}.${classpathKind}Classpath"
        exit 1
    fi
}

assert_absent() {
    sourceSet="$1"
    classpathKind="$2"
    depLabel="${3:-guava}"
    depPattern="${4:-^guava-}"
    classpath_output=$(../gradlew -q showClasspath -PsourceSet="$sourceSet" -PclasspathKind="$classpathKind")
    if echo "$classpath_output" | grep -q "$depPattern"; then
        echo "FAIL: ${depLabel} leaked into ${sourceSet}.${classpathKind}Classpath"
        exit 1
    else
        echo "OK: ${depLabel} absent from ${sourceSet}.${classpathKind}Classpath"
    fi
}

assert_present test compile
assert_present test runtime

for sourceSet in integrationTest componentTest endToEndTest; do
    for classpathKind in compile runtime; do
        assert_absent "$sourceSet" "$classpathKind"
    done
done

echo ""
echo "Verifying UnitTestsPlugin runtimeOnly routing..."

assert_present test runtime commons-lang3 "^commons-lang3-"
assert_absent test compile commons-lang3 "^commons-lang3-"

for sourceSet in integrationTest componentTest endToEndTest; do
    for classpathKind in compile runtime; do
        assert_absent "$sourceSet" "$classpathKind" commons-lang3 "^commons-lang3-"
    done
done

echo ""
echo "Verifying UnitTestsPlugin quality gates (no deprecations, no forbidden constructs)..."
../test-scripts/test-unit-tests-plugin-audit.sh
