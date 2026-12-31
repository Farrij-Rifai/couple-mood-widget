#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build/test-classes
javac -d build/test-classes android/src/id/couplemood/pairing/Pairing.java tests/PairingTest.java
java -classpath build/test-classes id.couplemood.pairing.PairingTest
node --test tests/relay.test.mjs
