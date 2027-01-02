#!/bin/bash
# Host-only check: KOTLINC = folder of the Kotlin compiler, LIBS = folder with junit-4.13.2.jar and hamcrest-core-1.3.jar
set -eu
H=$(cd "$(dirname "$0")" && pwd); O=$(mktemp -d); CP=$LIBS/junit-4.13.2.jar:$LIBS/hamcrest-core-1.3.jar
"$KOTLINC"/bin/kotlinc "$H"/main/*.kt "$H"/test/*.kt -cp "$CP" -d "$O"
java -cp "$O:$CP:$KOTLINC/lib/kotlin-stdlib.jar" org.junit.runner.JUnitCore com.sole.cinevault.glasses.engine.GlassesEngineTest
