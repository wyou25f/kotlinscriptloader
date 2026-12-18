#!/usr/bin/env bash
set -euo pipefail

usage() {
  cat <<'USAGE'
Usage: scripts/compatibility-diff.sh [base-branch] [compat-branch]

Compare changes on the base branch since the branches' merge base and export a
focused review patch for API, DSL, and standard-library files.

Example:
  scripts/compatibility-diff.sh main compat/mc-1.16.5-1.21
USAGE
}

if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
  usage
  exit 0
fi

base_branch="${1:-main}"
compat_branch="${2:-compat/mc-1.16.5-1.21}"

git check-ref-format --branch "$base_branch" >/dev/null
git check-ref-format --branch "$compat_branch" >/dev/null

repo_root="$(git rev-parse --show-toplevel)"
cd "$repo_root"

git fetch --no-tags origin \
  "+refs/heads/$base_branch:refs/remotes/origin/$base_branch" \
  "+refs/heads/$compat_branch:refs/remotes/origin/$compat_branch"

base_ref="refs/remotes/origin/$base_branch"
compat_ref="refs/remotes/origin/$compat_branch"
merge_base="$(git merge-base "$base_ref" "$compat_ref")"

safe_name="$(printf '%s' "$compat_branch" | tr '/:' '--' | tr -cd '[:alnum:]._-')"
report_dir="$repo_root/build-reports/compatibility"
mkdir -p "$report_dir"
patch_file="$report_dir/$safe_name-main-api.patch"
report_file="$report_dir/$safe_name.md"

read -r behind ahead < <(git rev-list --left-right --count "$base_ref...$compat_ref")

{
  printf '# Compatibility review: %s → %s\n\n' "$base_branch" "$compat_branch"
  printf -- '- Base: `%s`\n- Compatibility: `%s`\n- Merge base: `%s`\n' "$base_ref" "$compat_ref" "$merge_base"
  printf -- '- Commits only on base: %s\n- Commits only on compatibility branch: %s\n\n' "$behind" "$ahead"
  printf '## Main-only changes in portable source areas\n\n'
  git diff --name-status "$compat_ref...$base_ref" -- \
    src/main/kotlin/ru/privateserver/ksl/api \
    src/main/kotlin/ru/privateserver/ksl/dsl \
    src/main/kotlin/ru/privateserver/ksl/std \
    src/test/kotlin/ru/privateserver/ksl/api \
    src/test/kotlin/ru/privateserver/ksl/std
  printf '\n## Diff summary\n\n'
  git diff --stat "$compat_ref...$base_ref" -- \
    src/main/kotlin/ru/privateserver/ksl/api \
    src/main/kotlin/ru/privateserver/ksl/dsl \
    src/main/kotlin/ru/privateserver/ksl/std \
    src/test/kotlin/ru/privateserver/ksl/api \
    src/test/kotlin/ru/privateserver/ksl/std
  printf '\n## Whitespace validation\n\n'
  if git diff --check "$compat_ref...$base_ref" -- \
    src/main/kotlin/ru/privateserver/ksl/api \
    src/main/kotlin/ru/privateserver/ksl/dsl \
    src/main/kotlin/ru/privateserver/ksl/std \
    src/test/kotlin/ru/privateserver/ksl/api \
    src/test/kotlin/ru/privateserver/ksl/std; then
    printf 'No whitespace errors found.\n'
  fi
} | tee "$report_file"

git diff --binary "$compat_ref...$base_ref" -- \
  src/main/kotlin/ru/privateserver/ksl/api \
  src/main/kotlin/ru/privateserver/ksl/dsl \
  src/main/kotlin/ru/privateserver/ksl/std \
  src/test/kotlin/ru/privateserver/ksl/api \
  src/test/kotlin/ru/privateserver/ksl/std > "$patch_file"

printf '\nReport: %s\nPatch:  %s\n' "$report_file" "$patch_file"
