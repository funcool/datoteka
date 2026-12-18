# datoteka — agent notes

A Clojure filesystem/path library on JVM NIO (`java.nio.file.Path`, not `java.io.File`); the only runtime dependency in `deps.edn` is `commons-io/commons-io` (Clojure itself comes from `:dev` or the consumer).

## Commands (verified locally)

- Full test suite: `clojure -M:dev -m user` — there is no `:test` alias; `test/user.clj` is both the REPL helper namespace and the `-main` runner, and it exits non-zero only when `fail > 0` (test *errors* alone do not set the exit code, so check the printed summary too).
- Focused test: `clojure -M:dev -e "(require 'user) (user/run-test 'datoteka.tests.test-core/read-1)"` (var symbol for one test, namespace symbol for the whole namespace; the var path (`test-vars`) is silent on success).
- REPL: `./scripts/repl` (= `clojure -M:dev:repl -m rebel-readline.main`, heap capped at 128 MB).
- Build jar: `clojure -T:build jar` (tools.build via `:build` alias → `build.clj`, emits `target/datoteka-3.2.0-<git-rev-count>.jar`); `clojure -T:build clean` deletes `target/`.
- Docs: `make -C doc doc` (codox via `doc.clj`, output to gitignored `doc/dist/latest/`); avoid the Makefile `github` target, which pushes `gh-pages`.
- Do not run `clojure -T:build clojars` casually: it shells out to `mvn deploy:deploy-file` and needs Maven plus Clojars credentials.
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
- The tests are host-dependent, not hermetic: they assert against the real filesystem (`/tmp`, `/bin/sh` executable, `/proc/cpuinfo`, hidden `.bashrc`, POSIX perms), so failures on non-Unix or unusual hosts may be environmental rather than regressions.
- Identity mismatch worth knowing: `README.md`/`CHANGES.md` describe `funcool/datoteka` **4.0.0**, but `build.clj` emits `nz.niwi/datoteka` version `3.2.0-<git-rev-count>` and writes the real POM to `target/classes/META-INF/maven/...` — trust `build.clj` for the jar, and treat a root-level `pom.xml` as generated/untracked, not source to edit.
- New source files follow the existing convention of a BSD-2-Clause copyright header (see any file under `src/` or `test/`).
