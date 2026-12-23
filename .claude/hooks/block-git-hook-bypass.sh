#!/bin/sh
# PreToolUse hook for Bash and PowerShell: refuses git commands that skip the repository's git hooks
# (--no-verify, git commit -n) or point git at other hooks (setting or unsetting core.hooksPath),
# wherever the option stands. Reading core.hooksPath stays allowed.
# The command is taken from the tool call's JSON on stdin, with its line breaks read as command separators.
# Each pattern matches within one command of a chain (| ; & or a line break). The -n check ignores quoted text,
# so a commit message such as "fix -name" passes.

command=$(sed -n 's/.*"command"[[:space:]]*:[[:space:]]*"\(\([^"\\]\|\\.\)*\)".*/\1/p' | sed 's/\\n/;/g')
unquoted_command=$(printf '%s' "$command" | sed -e 's/\\"[^"]*\\"//g' -e "s/'[^']*'//g")

if printf '%s' "$command" | grep -Eqi \
    -e 'git[^|;&]*(commit|push)[^|;&]*--no-verify' \
    -e 'git[^|;&]*-c[[:space:]]*core\.hookspath=' \
    -e 'git[^|;&]*config[^|;&]*core\.hookspath[[:space:]]+[^-[:space:]|;&]' \
    -e 'git[^|;&]*config[^|;&]*--unset[^|;&]*core\.hookspath' \
    || printf '%s' "$unquoted_command" | grep -Eq \
    -e 'git[^|;&]*commit[^|;&]*[[:space:]]-[[:alpha:]]*n[[:alpha:]]*([[:space:]]|$)'; then
    echo "Blocked: git hooks must run. Record a review with scripts/review-change.ps1 and fix failing checks instead." >&2
    exit 2
fi
