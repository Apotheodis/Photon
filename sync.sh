#!/usr/bin/env bash
# Push every branch (except the monorepo's integration main) and all tags to a remote.
# Usage: ./sync.sh [github|gitlab|both]   (default: both)
set -euo pipefail

GITHUB_URL="https://github.com/Apotheodis/Photonics-26.3.git"
GITLAB_URL="https://gitlab.com/leonardo.devrkart/photonics-ports.git"

mirror() {
  local label="$1" url="$2"
  local -a specs=()
  while read -r b; do
    [ "$b" = "main" ] && continue
    specs+=("refs/heads/${b}:refs/heads/${b}")
  done < <(git for-each-ref --format='%(refname:short)' refs/heads/)
  while read -r t; do
    specs+=("refs/tags/${t}:refs/tags/${t}")
  done < <(git for-each-ref --format='%(refname:short)' refs/tags/)
  if [ ${#specs[@]} -eq 0 ]; then echo "nothing to push to ${label}"; return 0; fi
  git push --force "$url" "${specs[@]}"
  echo "mirrored to ${label}: ${#specs[@]} refs"
}

case "${1:-both}" in
  github) mirror github "$GITHUB_URL" ;;
  gitlab) mirror gitlab "$GITLAB_URL" ;;
  both)   mirror github "$GITHUB_URL"; mirror gitlab "$GITLAB_URL" ;;
  *) echo "usage: $0 [github|gitlab|both]"; exit 2 ;;
esac