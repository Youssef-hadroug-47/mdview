#!/bin/bash
export GRAALVM_HOME="/home/youssefhadroug/.sdkman/candidates/java/21.0.2-graalce"
export JAVA_HOME="$GRAALVM_HOME"
export PATH="$GRAALVM_HOME/bin:$PATH"
./gradlew nativeCompile --no-daemon
cp build/native/nativeCompile/mdview ~/.local/bin/mdview
