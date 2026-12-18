# datoteka — agent notes

A Clojure filesystem/path library on JVM NIO (`java.nio.file.Path`, not `java.io.File`); the only runtime dependency in `deps.edn` is `commons-io/commons-io` (Clojure itself comes from `:dev` or the consumer).

## Commands (verified locally)

- Full test suite: `clojure -M:dev -m user` — there is no `:test` alias; `test/user.clj` is both the REPL helper namespace and the `-main` runner, and it exits non-zero only when `fail > 0` (test *errors* alone do not set the exit code, so check the printed summary too).
- Focused test: `clojure -M:dev -e "(require 'user) (user/run-test 'datoteka.tests.test-core/read-1)"` (var symbol for one test, namespace symbol for the whole namespace; the var path (`test-vars`) is silent on success).
- REPL: `./scripts/repl` (= `clojure -M:dev:repl -m rebel-readline.main`, heap capped at 128 MB).
- Build jar: `clojure -T:build jar` (tools.build via `:build` alias → `build.clj`, emits `target/datoteka-4.0.0-<git-rev-count>.jar`); `clojure -T:build clean` deletes `target/`.
- Docs: `make -C doc doc` (codox via `doc.clj`, output to gitignored `doc/dist/latest/`); avoid the Makefile `github` target, which pushes `gh-pages`.
- Do not run `clojure -T:build clojars` casually: it shells out to `mvn deploy:deploy-file` and needs Maven plus Clojars credentials.
- Release (git tag + Clojars + README refresh in one go): `./scripts/release.sh [--dry-run] [--push] [--docs] [VERSION]` — reads/bumps the canonical `VERSION` file, runs the tests, builds and publishes `nz.niwi/datoteka <VERSION>-<revcount>`, tags the code commit, rewrites the README install snippet, pushes only with `--push`, and with `--docs` regenerates the codox API docs and publishes them to `gh-pages` (`make -C doc github`, needs `ghp-import`); it requires Maven and `~/.m2/settings.xml` (server id `clojars`) and a clean tree on `master`.
- There is no CI, lint, formatter, or typecheck configuration in this repo — verification is compiling (see reflection below) + the test suite + optionally building the jar; do not invent a lint step.
- The `:dev` alias pins `org.clojure/clojure 1.12.0-beta1` but leaves `tools.namespace`, `criterium`, and `cuerdas` at `RELEASE`, so a cold run resolves/downloads drifting versions and needs network or a warm `.cpcache`.

## Layout and boundaries

- `src/datoteka/proto.clj` — tiny coercion protocols `IPath/-path` and `IUri/-uri`; almost everything else coerces through `pt/-path`.
- `src/datoteka/fs.clj` — the main public API (`datoteka.fs`): path creation/manipulation, predicates, CRUD, temp files, a `::path` spec conformer, and `print-method`/`print-dup` for `Path`/`File`.
- `src/datoteka/io.clj` — public `datoteka.io` wrapper/re-export over `clojure.java.io` plus Commons IO streams.
- `src/data_readers.clj` (classpath root of `src`, not inside `datoteka/`) — maps `#java.nio/path` → `datoteka.fs/path` and `#java.io/file` → `datoteka.fs/file`; it must ship at the jar root (the build copies all of `src/`).
- `test/datoteka/tests/test_core.clj` — the only test namespace (8 tests); `test/user.clj` (on the classpath only via `:dev`) holds `run-test` plus criterium benchmarks (`run-bench*`).

## Gotchas an agent would otherwise miss

- Global side effects on load: `datoteka.fs` extends `IPath` for `String`/`Path`/`File`/`URI`/`URL`/sequentials and extends `clojure.java.io` `Coercions`/`IOFactory` for `Path`; `datoteka.io` additionally **replaces** the `IOFactory` impl for `InputStream` itself (and for the unsynchronized Commons IO stream types) so plain `clojure.java.io` calls return unsynchronized buffered streams JVM-wide — requiring `datoteka.io` changes behavior for unrelated code in the same process.
- `io/read` and `io/write` work on already-open streams and do not close them (`write` only flushes in `finally`); the coercing, closing variants are `io/read*` and `io/write*` (they `with-open` a `jio/make-input-stream`/`make-output-stream`).
- `fs/list-dir` returns a lazy seq over an open `Files/newDirectoryStream` that is only closed when the seq is exhausted — fully realize it (e.g. `vec`) or the stream leaks.
- `fs/*cwd*`, `*home*`, `*tmp-dir*`, `*sep*`, `*os-name*`, and `*system*` are `^:dynamic` vars captured once at namespace load; `fs/normalize` (including `~` expansion) uses those captured values, not the process's current directory at call time.
- Both `fs.clj` and `io.clj` set `*warn-on-reflection*` to `true` — keep type hints on interop calls and treat new reflection warnings as failures.
- Recent filesystem primitives: `fs/delete` still deletes recursively by default and only deletes one entry with `{:recursive? false}` (returns `Files/deleteIfExists`'s boolean, rejects non-empty directories); prefer `fs/list-dir-entries` (vector, stream closed before returning) over lazy `fs/list-dir` when the caller should not own a stream; `:nofollow-links true` is honored only for `Path` input streams (`make-input-stream`), not for readers/writers or other coercible types; `fs/usable-space` reports JVM usable bytes, not total capacity or a quota, and propagates NIO errors.
- Completed NIO pairs/singletons added beside them: `fs/copy` (path-to-path, no `:replace` by default; do not confuse with stream `io/copy`), `fs/create-file`, `fs/create-symlink`/`fs/read-link` (backed by `Files/readSymbolicLink`), the `FileStore` trio `total-space`/`unallocated-space`/`usable-space` (Java has no `getFreeSpace`), `fs/uri` (the previously unreachable `IUri` coercion), `fs/starts-with?`/`ends-with?` (by name elements), and `fs/same-file?`.
- Bug fixes locked by the exhaustive suite (do not revert): `fs/relativize` now follows `Path.relativize` argument order (base → other); `fs/split-ext` only considers the file name (dots in directories and dotfiles are not extensions); `fs/list-dir` on an empty directory returns an empty seq instead of `[nil]` and closes the stream; `io/read-to-buffer`'s default size accounts for `:offset`.
- The tests are host-dependent, not hermetic beyond the temp-dir fixtures: they assert against the real filesystem (`/tmp`, `/bin/sh` executable, `/proc/cpuinfo`, hidden `.bashrc`, POSIX perms), so failures on non-Unix or unusual hosts may be environmental rather than regressions.
- Two coordinates by design (do not "unify" them): the README installs the git dep `funcool/datoteka` at git tag `4.0.0` (tag points at `3372f3a`), while `build.clj` builds the Maven/Clojars jar as `nz.niwi/datoteka` `4.0.0-<git-rev-count>` (the Maven coordinate deliberately moved from `funcool/` to `nz.niwi/` in `11bcbcf`, and the README dropped its Maven alternative in `ce1cd56` when 4.0 shipped) — trust `build.clj` for the jar, treat a root-level `pom.xml` as generated/untracked (the real POM is written to `target/classes/META-INF/maven/nz.niwi/datoteka/pom.xml`), and bump `VERSION` (the canonical version file that `build.clj` reads) together with the git tag on each release, copying its content into the README `:git/tag`.
- New source files follow the existing convention of a BSD-2-Clause copyright header (see any file under `src/` or `test/`).
