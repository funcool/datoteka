#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."

usage() {
  cat <<'EOF'
Usage: scripts/release.sh [--dry-run] [--push] [--docs] [VERSION]

Prepare and publish a release of datoteka:

  1. Preflight: clean tree on master, tag does not exist yet,
     CHANGES.md has an entry for the version, Maven and Clojars
     credentials (~/.m2/settings.xml, server id "clojars") present.
  2. Run the test suite.
  3. Write VERSION and commit it ("Release X.Y.Z"), unless VERSION
     already contains the target version.
  4. Build the jar (clojure -T:build jar); the Maven version is
     "X.Y.Z-<git rev count>".
  5. Publish the jar to Clojars (clojure -T:build clojars).
  6. Tag the code commit with X.Y.Z.
  7. Rewrite the README install snippet (:git/tag, :git/sha and the
     nz.niwi/datoteka :mvn/version line) and commit it.
  8. Push branch and tag only when --push is given.
  9. With --docs: regenerate the codox API documentation and
     publish it to the gh-pages branch (make -C doc github;
     needs ghp-import). This pushes gh-pages even without --push.

VERSION defaults to the current contents of the VERSION file.
--dry-run prints the plan and makes no changes (tests still run).
EOF
}

die() {
  printf 'error: %s\n' "$*" >&2
  exit 1
}

log() {
  printf '\n==> %s\n' "$*"
}

DRY_RUN=false
PUSH=false
DOCS=false
VERSION_ARG=""
for arg in "$@"; do
  case "$arg" in
    --dry-run) DRY_RUN=true ;;
    --push) PUSH=true ;;
    --docs) DOCS=true ;;
    -h|--help) usage; exit 0 ;;
    -*) die "unknown option: $arg (see --help)" ;;
    *) [ -z "$VERSION_ARG" ] || die "unexpected extra argument: $arg"
       VERSION_ARG="$arg" ;;
  esac
done

VERSION="${VERSION_ARG:-$(tr -d '[:space:]' < VERSION)}"
[[ "$VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] \
  || die "version must look like X.Y.Z, got: $VERSION"

CURRENT_VERSION="$(tr -d '[:space:]' < VERSION)"
MAJOR_MINOR="${VERSION%.*}"

log "Preflight for release $VERSION"
[ -z "$(git status --porcelain)" ] \
  || die "working tree is not clean (commit or stash changes first; a generated root pom.xml is gitignored)"
[ "$(git branch --show-current)" = "master" ] \
  || die "releases must run from the master branch"
git rev-parse -q --verify "refs/tags/$VERSION" >/dev/null \
  && die "tag $VERSION already exists locally"
[ -z "$(git ls-remote --tags origin "$VERSION" 2>/dev/null || true)" ] \
  || die "tag $VERSION already exists on origin"
if [ "$DRY_RUN" = true ]; then
  printf 'would fetch origin and check that origin/master is an ancestor of HEAD\n'
else
  git fetch origin \
    || die "git fetch origin failed (network or origin unreachable); not publishing"
  git merge-base --is-ancestor origin/master HEAD \
    || die "origin/master is not an ancestor of HEAD (update local master first); not publishing"
fi
grep -Eq "^## Version ${VERSION}([[:space:]]|$)" CHANGES.md \
  || grep -Eq "^## Version ${MAJOR_MINOR}([[:space:].]|$)" CHANGES.md \
  || die "CHANGES.md has no entry for $VERSION (expected a '## Version $VERSION' or '## Version $MAJOR_MINOR' heading)"

if ! command -v mvn >/dev/null 2>&1; then
  msg="mvn not found in PATH; install Maven to publish to Clojars"
  if [ "$DRY_RUN" = true ]; then printf 'warning: %s\n' "$msg"; else die "$msg"; fi
fi
if [ ! -f "$HOME/.m2/settings.xml" ]; then
  msg="missing $HOME/.m2/settings.xml: create it with a <server> whose <id> is clojars and your Clojars username/token"
  if [ "$DRY_RUN" = true ]; then printf 'warning: %s\n' "$msg"; else die "$msg"; fi
fi
if [ "$DOCS" = true ]; then
  if ! command -v ghp-import >/dev/null 2>&1; then
    msg="ghp-import not found in PATH; install it (pip install ghp-import) to publish the API documentation"
    if [ "$DRY_RUN" = true ]; then printf 'warning: %s\n' "$msg"; else die "$msg"; fi
  fi
  if ! command -v make >/dev/null 2>&1; then
    msg="make not found in PATH; install make to generate the API documentation"
    if [ "$DRY_RUN" = true ]; then printf 'warning: %s\n' "$msg"; else die "$msg"; fi
  fi
fi

log "Running tests"
clojure -M:dev -e "(require 'datoteka.tests.test-core) (let [{:keys [fail error]} (clojure.test/run-tests 'datoteka.tests.test-core)] (System/exit (if (zero? (+ fail error)) 0 1)))"

NEEDS_VERSION_COMMIT=false
if [ "$CURRENT_VERSION" != "$VERSION" ]; then
  NEEDS_VERSION_COMMIT=true
fi

if [ "$DRY_RUN" = true ]; then
  if [ "$NEEDS_VERSION_COMMIT" = true ]; then
    printf 'would write "%s" to VERSION and commit it as "Release %s"\n' "$VERSION" "$VERSION"
    EFFECTIVE_COUNT=$(( $(git rev-list --count HEAD) + 1 ))
    RELEASE_SHA="(commit created by this script)"
  else
    printf 'VERSION already contains %s; no version commit needed\n' "$VERSION"
    EFFECTIVE_COUNT=$(git rev-list --count HEAD)
    RELEASE_SHA=$(git rev-parse --short=7 HEAD)
  fi
  MAVEN_VERSION="$VERSION-$EFFECTIVE_COUNT"
  printf 'would build target/datoteka-%s.jar and publish it to Clojars as nz.niwi/datoteka %s\n' "$MAVEN_VERSION" "$MAVEN_VERSION"
  printf 'would tag %s as %s\n' "$RELEASE_SHA" "$VERSION"
  printf 'would update README.md snippet to :git/tag "%s", :git/sha "%s" and nz.niwi/datoteka {:mvn/version "%s"}, committed as "Update readme"\n' "$VERSION" "$RELEASE_SHA" "$MAVEN_VERSION"
  if [ "$PUSH" = true ]; then
    printf 'would push master and tag %s to origin\n' "$VERSION"
  else
    printf 'not pushing (pass --push to push master and the tag)\n'
  fi
  if [ "$DOCS" = true ]; then
    printf 'would generate the codox API documentation (make -C doc doc) and publish it to gh-pages (ghp-import + push origin gh-pages)\n'
  fi
  printf '\nDry run complete; nothing was changed.\n'
  exit 0
fi

if [ "$NEEDS_VERSION_COMMIT" = true ]; then
  log "Writing VERSION and committing"
  printf '%s\n' "$VERSION" > VERSION
  git add VERSION
  git commit -m "Release $VERSION"
fi

REV_COUNT=$(git rev-list --count HEAD)
MAVEN_VERSION="$VERSION-$REV_COUNT"
RELEASE_SHA=$(git rev-parse --short=7 HEAD)
JAR_FILE="target/datoteka-$MAVEN_VERSION.jar"

log "Building $JAR_FILE"
clojure -T:build jar
[ -f "$JAR_FILE" ] || die "expected jar was not built: $JAR_FILE"

log "Publishing nz.niwi/datoteka $MAVEN_VERSION to Clojars"
clojure -T:build clojars

log "Tagging $RELEASE_SHA as $VERSION"
git tag "$VERSION"

log "Updating README.md install snippet"
RELEASE_VERSION="$VERSION" RELEASE_SHA="$RELEASE_SHA" RELEASE_MVN="$MAVEN_VERSION" \
clojure -M -e '
(require (quote [clojure.string :as str]))
(let [v  (System/getenv "RELEASE_VERSION")
      s  (System/getenv "RELEASE_SHA")
      m  (System/getenv "RELEASE_MVN")
      before (slurp "README.md")
      after  (-> before
                 (str/replace-first #":git/tag \"[^\"]+\"" (str ":git/tag \"" v "\""))
                 (str/replace-first #":git/sha \"[^\"]+\"" (str ":git/sha \"" s "\"")))]
  (spit "README.md"
        (if (str/includes? after ":mvn/version")
          (str/replace-first after #":mvn/version \"[^\"]+\"" (str ":mvn/version \"" m "\""))
          (str/replace-first after
                             #":git/url \"https://github\.com/funcool/datoteka\.git\"\}\n```"
                             (str ":git/url \"https://github.com/funcool/datoteka.git\"}\n\n;; OR\n\nnz.niwi/datoteka {:mvn/version \"" m "\"}\n```")))))
'
grep -qF ":git/tag \"$VERSION\"" README.md \
  || die "README rewrite failed: expected :git/tag \"$VERSION\" in README.md (snippet format changed?)"
grep -qF ":git/sha \"$RELEASE_SHA\"" README.md \
  || die "README rewrite failed: expected :git/sha \"$RELEASE_SHA\" in README.md (snippet format changed?)"
grep -qF ":mvn/version \"$MAVEN_VERSION\"" README.md \
  || die "README rewrite failed: expected :mvn/version \"$MAVEN_VERSION\" in README.md (snippet format changed?)"
git add README.md
git commit -m "Update readme"

if [ "$PUSH" = true ]; then
  log "Pushing master and tag $VERSION"
  git push origin master "$VERSION"
else
  log "Not pushing (pass --push to push master and tag $VERSION)"
fi

if [ "$DOCS" = true ]; then
  log "Generating and publishing API documentation to gh-pages"
  make -C doc github
fi

printf '\nRelease %s ready: nz.niwi/datoteka %s on Clojars, git tag %s.\n' "$VERSION" "$MAVEN_VERSION" "$VERSION"
