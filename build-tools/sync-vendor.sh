#!/usr/bin/env bash
set -euo pipefail

# Safe vendor sync for the arm64-v8a super-repo.
#
# For every upstream component this script:
#   1. downloads the archive into a private work directory (curl -f / wget);
#   2. validates the ZIP and extracts it completely;
#   3. replays the tracked local patches from build-tools/vendor-patches/<component>;
#   4. only after every component has been staged successfully, swaps it into place,
#      keeping a backup until all swaps succeed so a failure can roll back.
#
# The existing vendor directories are never deleted before the replacement has been
# downloaded, extracted and patched. If upstream changed code that a patch touches,
# the patch check fails and the repository is left untouched.

ROOT="${VENDOR_SYNC_ROOT:-$(cd "$(dirname "$0")/.." && pwd)}"
PATCH_ROOT="${VENDOR_PATCH_ROOT:-$ROOT/build-tools/vendor-patches}"

# Upstream default branches. KataGo uses "master"; clvk and OpenCL-Headers use "main".
KATAGO_BRANCH="${KATAGO_BRANCH:-master}"
CLVK_BRANCH="${CLVK_BRANCH:-main}"
OPENCL_HEADERS_BRANCH="${OPENCL_HEADERS_BRANCH:-main}"

KATAGO_URL="${KATAGO_URL:-https://github.com/lightvector/KataGo/archive/refs/heads/${KATAGO_BRANCH}.zip}"
CLVK_URL="${CLVK_URL:-https://github.com/kpet/clvk/archive/refs/heads/${CLVK_BRANCH}.zip}"
OPENCL_HEADERS_URL="${OPENCL_HEADERS_URL:-https://github.com/KhronosGroup/OpenCL-Headers/archive/refs/heads/${OPENCL_HEADERS_BRANCH}.zip}"

# Keep the work directory on the same filesystem as ROOT so the final directory
# renames are cheap and rollback is reliable.
WORK="$ROOT/.vendor-sync-work.$$"
COMPONENT_NAMES=()
COMPONENT_PATHS=()
COMPONENT_STAGES=()
INSTALLED=()

log() { printf '[vendor-sync] %s\n' "$*"; }
die() { printf '[vendor-sync] ERROR: %s\n' "$*" >&2; exit 1; }

cleanup() {
  local status=$?
  trap - EXIT
  if [ -n "${WORK:-}" ] && [ -d "$WORK" ]; then
    rm -rf -- "$WORK" || true
  fi
  exit "$status"
}
trap cleanup EXIT

run_git_apply() {
  local stage="$1"
  shift
  # Prevent Git from discovering a parent repository when the staging directory
  # lives inside the super-repo worktree.
  (
    cd "$stage"
    GIT_CEILING_DIRECTORIES="$WORK" git apply "$@"
  )
}

apply_patches() {
  local name="$1"
  local stage="$2"
  local patch_dir="$3"
  local count=0
  local patch_file base

  if [ ! -d "$patch_dir" ]; then
    log "$name: no local patch directory (using pristine upstream)"
    return 0
  fi

  while IFS= read -r -d '' patch_file; do
    count=$((count + 1))
    base="$(basename "$patch_file")"
    log "$name: applying local patch $base"
    if command -v git >/dev/null 2>&1; then
      if ! run_git_apply "$stage" --check --whitespace=nowarn "$patch_file"; then
        die "$name: local patch '$base' does not apply cleanly to this upstream snapshot. Update $patch_dir and retry; existing vendor files were NOT modified."
      fi
      run_git_apply "$stage" --whitespace=nowarn "$patch_file" || die "$name: git apply failed for '$base'; existing vendor files were NOT modified."
    elif command -v patch >/dev/null 2>&1; then
      if ! patch -p1 --batch --forward --dry-run --directory="$stage" < "$patch_file" >/dev/null; then
        die "$name: local patch '$base' does not apply cleanly. Update $patch_dir and retry; existing vendor files were NOT modified."
      fi
      patch -p1 --batch --forward --directory="$stage" < "$patch_file" || die "$name: patch failed for '$base'; existing vendor files were NOT modified."
    else
      die "$name: neither 'git' nor 'patch' is available to apply local patches."
    fi
  done < <(find "$patch_dir" -maxdepth 1 -type f -name '*.patch' -print0 | sort -z)

  if [ "$count" -eq 0 ]; then
    log "$name: patch directory is empty (using pristine upstream)"
  else
    log "$name: applied $count local patch file(s)"
  fi
}

download_file() {
  local name="$1"
  local url="$2"
  local out="$3"

  mkdir -p "$(dirname "$out")"
  log "$name: downloading $url"
  if command -v curl >/dev/null 2>&1; then
    # -f makes HTTP 4xx/5xx a hard failure (never saves an error page as .zip).
    curl --fail --location --silent --show-error \
      --retry 3 --retry-delay 2 --connect-timeout 20 \
      --speed-limit 1024 --speed-time 30 \
      --output "$out" "$url" || die "$name: download failed: $url"
  elif command -v wget >/dev/null 2>&1; then
    wget --quiet --tries=3 --timeout=30 --output-document="$out" "$url" || die "$name: download failed: $url"
  else
    die "$name: need curl or wget to download upstream archives"
  fi
  [ -s "$out" ] || die "$name: downloaded archive is empty"
}

stage_component() {
  local name="$1"
  local url="$2"
  local relative_path="$3"
  local patch_subdir="$4"
  local work="$WORK/stage-$name"
  local archive="$work/upstream.zip"
  local extract="$work/extract"
  local stage="$work/$name"
  local top=""

  mkdir -p "$work" "$extract" "$stage"
  download_file "$name" "$url" "$archive"

  if command -v unzip >/dev/null 2>&1; then
    unzip -tq "$archive" >/dev/null || die "$name: downloaded file is not a valid ZIP archive"
    unzip -q "$archive" -d "$extract" || die "$name: extraction failed"
  else
    die "$name: 'unzip' is required"
  fi

  # GitHub archives contain exactly one top-level directory. Use a shell glob
  # instead of `find | head` so pipefail/SIGPIPE can never turn this into a
  # spurious failure.
  for candidate in "$extract"/*/; do
    if [ -d "$candidate" ]; then
      top="${candidate%/}"
      break
    fi
  done
  [ -n "$top" ] && [ -d "$top" ] || die "$name: could not locate extracted top-level directory"
  (shopt -s dotglob nullglob; mv "$top"/* "$stage"/) || die "$name: could not stage extracted files"
  [ -n "$(find "$stage" -mindepth 1 -maxdepth 1 -print -quit)" ] || die "$name: extracted tree is empty"

  apply_patches "$name" "$stage" "$PATCH_ROOT/$patch_subdir"

  COMPONENT_NAMES+=("$name")
  COMPONENT_PATHS+=("$relative_path")
  COMPONENT_STAGES+=("$stage")
  log "$name: staged at $stage"
}

rollback_installed() {
  local backup_root="$1"
  local j index target backup
  for ((j = ${#INSTALLED[@]} - 1; j >= 0; j--)); do
    index="${INSTALLED[$j]}"
    target="$ROOT/${COMPONENT_PATHS[$index]}"
    backup="$backup_root/${COMPONENT_PATHS[$index]}"
    rm -rf -- "$target" || true
    if [ -e "$backup" ]; then
      mv "$backup" "$target" || log "rollback warning: could not restore ${COMPONENT_PATHS[$index]}"
    fi
  done
}

install_staged() {
  local backup_root="$WORK/backup"
  local i name target backup
  mkdir -p "$backup_root"

  for ((i = 0; i < ${#COMPONENT_NAMES[@]}; i++)); do
    name="${COMPONENT_NAMES[$i]}"
    target="$ROOT/${COMPONENT_PATHS[$i]}"
    backup="$backup_root/${COMPONENT_PATHS[$i]}"
    mkdir -p "$(dirname "$target")" "$(dirname "$backup")"

    if [ -e "$target" ]; then
      log "$name: moving existing copy to backup"
      mv "$target" "$backup" || { rollback_installed "$backup_root"; die "$name: could not back up existing directory; restored previously replaced components"; }
    fi
    if ! mv "${COMPONENT_STAGES[$i]}" "$target"; then
      if [ -e "$backup" ] && [ ! -e "$target" ]; then
        mv "$backup" "$target" || true
      fi
      rollback_installed "$backup_root"
      die "$name: could not install staged tree; rollback attempted"
    fi
    INSTALLED+=("$i")
    log "$name: installed -> $target"
  done
}

[ -d "$ROOT" ] || die "repository root does not exist: $ROOT"
[ -d "$ROOT/KataGO_Android" ] || die "VENDOR_SYNC_ROOT does not look like the super-repo (KataGO_Android missing): $ROOT"
[ ! -e "$WORK" ] || die "work directory already exists: $WORK"
mkdir -p "$WORK"

# Stage everything first. No repository file is touched in this phase.
stage_component "KataGo" "$KATAGO_URL" "KataGo" "katago"
stage_component "clvk" "$CLVK_URL" "vulkan-build/clvk" "clvk"
stage_component "OpenCL-Headers" "$OPENCL_HEADERS_URL" "build-tools/opencl-headers" "opencl-headers"

# Every download, extraction and patch application succeeded: swap atomically with backups.
install_staged

echo "=== done ==="
echo "KataGo branch: $KATAGO_BRANCH"
echo "clvk branch: $CLVK_BRANCH"
echo "OpenCL-Headers branch: $OPENCL_HEADERS_BRANCH"
echo "Local patches replayed from: $PATCH_ROOT"

if command -v git >/dev/null 2>&1 && git -C "$ROOT" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  echo "Review changes with:"
  echo "  git -C \"$ROOT\" status --short -- KataGo vulkan-build/clvk build-tools/opencl-headers"
  ignored_count="$(git -C "$ROOT" ls-files --others --ignored --exclude-standard -- KataGo vulkan-build/clvk build-tools/opencl-headers | wc -l | tr -d '[:space:]')"
  if [ "$ignored_count" != "0" ]; then
    echo "[note] $ignored_count new upstream-tracked files are hidden by nested .gitignore rules."
    echo "       If you commit the sync, force-add them first, e.g.:"
    echo "       git -C \"$ROOT\" ls-files -z --others --ignored --exclude-standard -- KataGo vulkan-build/clvk build-tools/opencl-headers | xargs -0 git -C \"$ROOT\" add -f --"
  fi
fi
