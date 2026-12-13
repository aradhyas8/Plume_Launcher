#!/bin/sh
# pr-rules.sh BASE: checks a pull request against the rules in CONTRIBUTING, from the git diff BASE...HEAD.
# Fails on a new library, a new permission or a new third-party import in the app; only warns on a missing
# CHANGELOG entry, since not every change to the app is one a user sees. Writes a table to $GITHUB_STEP_SUMMARY
# when it is set.
base=${1:?usage: pr-rules.sh BASE}
summary=${GITHUB_STEP_SUMMARY:-/dev/null}
added() { git diff "$base"...HEAD -- "$@" | grep '^+[^+]'; }
fail=0

deps=$(added '*.gradle.kts' | grep -E '^\+\s*(implementation|api|compileOnly|runtimeOnly|ksp|kapt|annotationProcessor)\(|^\+\s*id\(')
perms=$(added '*AndroidManifest.xml' | grep -E 'uses-permission|<permission')
# A third-party import in the app is a dependency Gradle never saw. `static` covers Kotlin's Java constants.
# org.json is allowed: it ships inside android.jar, so it is platform, not a dependency.
imports=$(added 'app/src/main/*.kt' | sed -n 's/^+import[[:space:]]\{1,\}\(.*\)/\1/p' |
    grep -v -E '^(static[[:space:]]+)?(android|java|javax|kotlin|org\.json|dev\.plume)(\.|$)' || true)
changed=$(git diff --name-only "$base"...HEAD -- app/src/main)
notes=$(git diff "$base"...HEAD -- CHANGELOG.md | grep -c '^+- ')

{
    echo "### Plume rules"
    echo "| Rule | Result |"
    echo "|---|---|"
} >> "$summary"

if [ -n "$deps" ]; then
    echo "::error::New library or plugin. Plume has no dependencies on purpose; discuss it in an issue first."
    printf '%s\n' "$deps"
    echo "| No new library | ❌ new library or plugin |" >> "$summary"
    fail=1
else
    echo "| No new library | ✅ |" >> "$summary"
fi

if [ -n "$perms" ]; then
    echo "::error::New permission in a manifest. Discuss it in an issue first."
    printf '%s\n' "$perms"
    echo "| No new permission | ❌ new permission |" >> "$summary"
    fail=1
else
    echo "| No new permission | ✅ |" >> "$summary"
fi

if [ -n "$imports" ]; then
    echo "::error::New third-party import in app/src/main. Plume imports only android.*, java.*, javax.*, kotlin.*, dev.plume.*; a new one is a hidden dependency. Discuss it in an issue first."
    printf '%s\n' "$imports"
    echo "| Component independence | ❌ third-party import |" >> "$summary"
    fail=1
else
    echo "| Component independence | ✅ |" >> "$summary"
fi

if [ -n "$changed" ] && [ "$notes" -eq 0 ]; then
    echo "::warning::The app changed but CHANGELOG.md has no new entry. Add one under ## Unreleased if users see the change."
    echo "| CHANGELOG entry | ⚠️ none, needed if users see the change |" >> "$summary"
else
    echo "| CHANGELOG entry | ✅ |" >> "$summary"
fi

exit $fail
