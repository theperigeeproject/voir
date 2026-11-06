#!/usr/bin/env bash
# Build the uber-jar. Output is teed to build.log (gitignored).
#
# Not a Quarkus app: plain jar + maven-shade-plugin. shade replaces the main
# artifact, so target/voir-<version>.jar IS the runnable uber-jar and
# target/original-voir-<version>.jar is the pre-shade copy.
set -euo pipefail

mvn -B clean package | tee build.log
