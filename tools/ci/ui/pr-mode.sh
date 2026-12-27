#!/bin/sh
# Classifies a pull request for ui-integration.yml and prints the job outputs
# (mode=..., matrix=...). Usage: pr-mode.sh BASE DRAFT, where DRAFT is the
# pull_request.draft value from the event payload.
#   none:  draft, documentation-only, or no changes
#   smoke: ready change touching only non-default translation strings
#   full:  everything else, including unknown or shared dependency files
set -u
base=${1:?usage: pr-mode.sh BASE DRAFT}
draft=${2:-false}

if [ "$draft" = "true" ]; then
    mode=none
else
    files=$(git diff --name-only "$base"...HEAD) || exit 1
    saw_major=0
    saw_translation=0

    is_docs() {
        case "$1" in
            docs/*|*.md|LICENSE) return 0 ;;
            *) return 1 ;;
        esac
    }

    is_translation() {
        case "$1" in
            app/src/main/res/values-*/strings.xml) ;;
            *) return 1 ;;
        esac
        printf '%s\n' "$1" | grep -Eq '^app/src/main/res/values-[a-z][a-z](-r[A-Z][A-Z])?/strings\.xml$'
    }

    while IFS= read -r file; do
        [ -n "$file" ] || continue
        is_docs "$file" && continue
        if is_translation "$file"; then
            saw_translation=1
        else
            saw_major=1
        fi
    done <<EOF
$files
EOF

    if [ "$saw_major" = 1 ]; then
        mode=full
    elif [ "$saw_translation" = 1 ]; then
        mode=smoke
    else
        mode=none
    fi
fi

case $mode in
    full)
        matrix='{"include":[{"api":30,"checks":"home"},{"api":30,"checks":"themes"},{"api":31,"checks":"smoke"}]}'
        ;;
    *)
        # none skips the emulator job; smoke runs only this leg.
        matrix='{"include":[{"api":31,"checks":"smoke"}]}'
        ;;
esac

printf 'mode=%s\nmatrix=%s\n' "$mode" "$matrix"
