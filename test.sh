#!/usr/bin/env bash
# Plain-main unit tests, no JUnit: compiles the protocol classes and runs them.
set -euo pipefail
cd "$(dirname "$0")"

if [ -z "${JAVA_HOME:-}" ] && [ -d "$HOME/workspace/toolchain/jdk17" ]; then
  export JAVA_HOME="$HOME/workspace/toolchain/jdk17"
  export PATH="$JAVA_HOME/bin:$PATH"
fi

mkdir -p build/test
javac -encoding UTF-8 -d build/test \
  src/com/pixelspark/freebuds/Protocol.java \
  src/com/pixelspark/freebuds/ConnState.java \
  src/com/pixelspark/freebuds/BatteryHistory.java \
  src/com/pixelspark/freebuds/LowBatteryTracker.java \
  src/com/pixelspark/freebuds/ModelSupport.java \
  src/com/pixelspark/freebuds/VersionCompare.java \
  src/com/pixelspark/freebuds/Privacy.java \
  src/com/pixelspark/freebuds/CustomEqPresets.java \
  test/ProtocolTest.java
java -cp build/test ProtocolTest
