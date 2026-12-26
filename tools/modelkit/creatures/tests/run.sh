#!/bin/sh
# Runs the creature unit tests. src/test belongs to QA and sync.py clears unknown files there, so the sources live here.
cd "$(dirname "$0")/../../../.." || exit 1
mkdir -p src/test/java/com/thelasttrain/creatures
cp tools/modelkit/creatures/tests/*.java src/test/java/com/thelasttrain/creatures/
JAVA_HOME="${JAVA_HOME:-C:/Program Files/Java/jdk-21}" ./gradlew --init-script tools/qa/junit.init.gradle test --tests 'com.thelasttrain.creatures.*' --console=plain -q 2>&1 |
  grep -E "error:|FAILED|Test.*>" -A4
grep -ho '<testsuite [^>]*errors="[0-9]*"' build/test-results/test/TEST-com.thelasttrain.creatures*.xml
