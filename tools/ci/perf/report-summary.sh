#!/bin/sh
# Turns the key=value metrics file into a markdown table for GITHUB_STEP_SUMMARY.
# usage: sh tools/ci/perf/report-summary.sh metrics.env
set -eu

f=${1:?usage: report-summary.sh metrics.env}

echo '### Device metrics (Android TV emulator)'
echo ''
echo '| metric | value |'
echo '|---|---|'
awk -F= '/^[a-z]/ {printf "| %s | %s |\n", $1, $2}' "$f"
echo ''
echo 'Trend measurements on a SwiftShader emulator — see docs/performance-ci.md.'
