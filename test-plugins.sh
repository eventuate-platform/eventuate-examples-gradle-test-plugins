#!/bin/bash

set -e

cd "$(dirname "$0")/test-project"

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
