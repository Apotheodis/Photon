#!/usr/bin/env bash
# Mirror every Photonics branch and tag to a remote.
# Usage: ./sync.sh [github|gitlab|both]   (default: both)
#
# The full branch set lives under refs/remotes/gitlab/history/photonics-26.3-fabric/
# (flat names on GitHub, monorepo-style on GitLab). Local branches are included too.
set -euo pipefail

GITHUB_URL="https://github.com/Apotheodis/Photonics-26.3.git"
GITLAB_URL="https://gitlab.com/leonardo.devrkart/photonics-ports.git"
PREFIX="refs/remotes/gitlab/history/photonics-26.3-fabric/"

build_specs() {
  local dest_prefix="${1:-}"
  local -a specs=()
  local -A seen=()
  local ref short dest
  add() { # add <src> <dest>
    dest="$2"
    [ -n "${seen[$dest]:-}" ] && return 0
    seen[$dest]=1
    specs+=("$1:$2")
  }
  # local branches first (most current)
  while read -r ref; do
    short="${ref#refs/heads/}"
    [ "$short" = "main" ] && [ -n "$dest_prefix" ] && continue   # never overwrite monorepo main
    add "$ref" "refs/heads/${dest_prefix}${short}"
  done < <(git for-each-ref --format='%(refname)' refs/heads/)
  # history branches with flat names, skipping any dest already added
  while read -r ref; do
    case "$ref" in */HEAD) continue;; esac
    short="${ref#$PREFIX}"
    [ "$short" = "$ref" ] && continue
    [ "$short" = "main" ] && [ -n "$dest_prefix" ] && continue
    add "$ref" "refs/heads/${dest_prefix}${short}"
  done < <(git for-each-ref --format='%(refname)' "$PREFIX")
  # tags
  while read -r ref; do
    add "$ref" "$ref"
  done < <(git for-each-ref --format='%(refname)' refs/tags/)
  printf '%s\n' "${specs[@]}"
}

mirror() {
  local label="$1" url="$2" prefix="${3:-}"
  local -a specs
  mapfile -t specs < <(build_specs "$prefix")
  if [ ${#specs[@]} -eq 0 ]; then echo "nothing to push to ${label}"; return 0; fi
  git push --force "$url" "${specs[@]}"
  echo "mirrored to ${label}: ${#specs[@]} refs"
}

case "${1:-both}" in
  github) mirror github "$GITHUB_URL" ;;
  gitlab) mirror gitlab "$GITLAB_URL" "history/photonics-26.3-fabric/" ;;
  both)   mirror github "$GITHUB_URL"; mirror gitlab "$GITLAB_URL" "history/photonics-26.3-fabric/" ;;
  *) echo "usage: $0 [github|gitlab|both]"; exit 2 ;;
esac