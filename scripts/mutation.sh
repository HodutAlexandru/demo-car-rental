#!/usr/bin/env bash
set -euo pipefail

./mvnw test-compile org.pitest:pitest-maven:mutationCoverage
