#!/usr/bin/env bash
# Run the built uber-jar. Output is teed to run.log (gitignored).
#
# Voir is NOT a Quarkus app and reads NO properties file: every setting is a
# CLI argument, passed straight through to the jar. Build first with ./build.sh.
#
#   ./run.sh -sender -server [-port 5069] [-threads N] [-superkey WIN|MAC|AUTO] [-readonly]
#   ./run.sh -sender -client -host HOST [-port 5069] [-readonly]
#   ./run.sh -viewer -client -host HOST [-port 5069] [-readonly]
#   ./run.sh -viewer -server [-port 5069] [-readonly]
#
# With no arguments the jar prints its usage and exits.
set -euo pipefail

if [[ $# -eq 0 ]]; then
    echo "voir: no arguments given, printing usage" >&2
    echo "  ./run.sh <-sender|-viewer> <-server|-client> [-host HOST] [-port PORT] [-threads N] [-superkey WIN|MAC|AUTO]" >&2
fi

# Version-agnostic: shade output replaces the main artifact, so this is the
# uber-jar. The glob deliberately excludes original-voir-<version>.jar.
java -jar target/voir-*.jar "$@" | tee run.log
