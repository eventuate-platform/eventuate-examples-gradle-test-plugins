#!/bin/bash

set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
PLUGIN_FILE="$PROJECT_ROOT/src/main/groovy/io/eventuate/plugins/gradle/testing/UnitTestsPlugin.groovy"

cd "$PROJECT_ROOT/test-project"

set +e
gradle_output=$(../gradlew --warning-mode all check 2>&1)
gradle_exit=$?
set -e

if [ $gradle_exit -ne 0 ]; then
    echo "FAIL: ../gradlew --warning-mode all check exited $gradle_exit"
    echo "$gradle_output"
    exit 1
fi

# Filter out known pre-existing deprecation warnings from the three frozen plugins
# (IntegrationTestsPlugin, ComponentTestsPlugin, EndToEndTestsPlugin) which cannot be
# edited per plan constraint. Aligns with spec A9: no NEW warnings attributable to
# UnitTestsPlugin.
new_warnings=$(echo "$gradle_output" \
    | grep -E "deprecated|will be removed" \
    | grep -v "ReportingExtension.getBaseDir()" \
    | grep -v "Report.destination property" \
    || true)

if [ -n "$new_warnings" ]; then
    echo "FAIL: deprecation warnings found in gradle output"
    echo "$new_warnings"
    exit 1
fi
echo "OK: no deprecation warnings"

check_forbidden() {
    pattern="$1"
    label="$2"
    if grep -F -q "$pattern" "$PLUGIN_FILE"; then
        echo "FAIL: forbidden construct '$label' found"
        exit 1
    fi
}

check_forbidden "afterEvaluate" "afterEvaluate"
check_forbidden "apply plugin: 'java'" "apply plugin: 'java'"
check_forbidden "plugins.apply('java')" "plugins.apply('java')"
check_forbidden "Test)" "Test)"
check_forbidden "unitTestRuntimeOnly " "unitTestRuntimeOnly "

echo "OK: no forbidden constructs in UnitTestsPlugin.groovy"
