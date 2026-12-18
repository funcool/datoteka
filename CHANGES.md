# Changelog #

## Version 4.2 ##

- Fix bugs found by auditing the full public `fs`/`io` API, preserving compatibility:
  - `Path`/`File` printing now escapes the path string, so printed `#java.nio/path`/`#java.io/file` literals containing quotes, backslashes or newlines read back as the same value.
  - `fs/normalize` only expands a leading `~` (later tildes are literal name characters) and detects absolute paths on the `Path` itself instead of by string prefix.
  - The `clojure -M:dev -m user` test runner now exits with `fail + error` instead of ignoring errors.
- Honor options that were previously accepted but silently ignored:
  - `io/write` closes the destination when passed `:close true` (the destination is always flushed, as before).
  - Writers and output streams on a `Path` honor `:append true` instead of truncating.
- Extend `fs/uri` to `Path` and `java.io.File` values (previously only `URI` and strings), keeping the existing behavior for those.
- Make the two-argument `fs/move` work across filesystems: when the platform rejects the default atomic move, it retries once without `:atomic`; an explicit `#{:atomic}` still propagates the failure.
- Clarify misleading documentation without changing behavior: `io/coercible?` (nominally true for every value via `clojure.java.io`'s default `IOFactory` implementation), `io/output-stream`, `fs/name`, and that unknown option keys in `fs/delete` are ignored (so a typo in `:recursive?` keeps the recursive default).
- Harden the build, docs and release tooling: the jar and generated API documentation no longer carry over stale files from previous runs, and `scripts/release.sh` now verifies before publishing that the remote `master` is an ancestor of `HEAD` and that the rewritten README snippet contains the expected tag, sha and Maven version.
- Minor guards: `io/close` on `nil` is now a no-op, and coercing an empty sequential to a path reports a clear `IllegalArgumentException`.

## Version 4.1 ##

- Add filesystem primitives to `datoteka.fs`:
  - `fs/delete` accepts `{:recursive? false}` to delete a single entry: returns `true` when deleted and `false` when missing, deletes the link itself instead of its target, and rejects non-empty directories; the no-option behavior is unchanged.
  - Add `fs/list-dir-entries`, which returns a vector of direct children with the directory stream closed before returning.
  - Support `:nofollow-links true` when opening a `Path` as an input stream (via `datoteka.io/input-stream` or `clojure.java.io/input-stream`), passing `LinkOption/NOFOLLOW_LINKS` to the NIO open itself.
  - Add `fs/usable-space`, `fs/total-space` and `fs/unallocated-space` for the `FileStore` holding a path.
- Add convenience helpers to `datoteka.fs`: `fs/copy`, `fs/create-file`, `fs/create-symlink`/`fs/read-link`, `fs/uri`, `fs/starts-with?`/`fs/ends-with?` and `fs/same-file?`.
- Simplify `io/read` size handling by using the `IOUtils/toByteArray` overload that takes a size.
- Fix bugs uncovered by expanding the test suite to the full public `fs`/`io` API:
  - `fs/relativize` now follows `Path.relativize` argument order (from base to other); this changes its previous (inverted) result.
  - `fs/split-ext` only considers dots in the file name, so dots in directories and dotfiles are no longer mistaken for extensions.
  - `fs/list-dir` on an empty directory returns an empty seq instead of `[nil]`, and closes the stream.
  - `io/read-to-buffer` now accounts for `:offset` when computing its default size.
- Tooling: the build now reads the canonical version from the `VERSION` file, and `scripts/release.sh` automates tagging, Clojars publishing and the README install snippet.

## Version 4.0 ##

- Stabilize datoteka.io API:
  - Remove `!` from functions for make it similar to clojure.java.io api
  - Reorder some parameters for make the api consistent
  - Replace syncrhonized Input and Output streams with unsynchronizedd
    version from apache commons-io

## Version 3.1 ##

- Add the ability to pass directory to `create-tempfile` and `tempfile`
- Add print-dup impl for File and Path
- Fix reflection warnings
- Change create-dir call signature, it now accepts named options (only
  affects if you pass perms)
- Remove `tempfile`, you should be using `create-tempfile`
- Add `delete-on-exit!` helper
- Add `io/coercible?` helper for check if something is implementing
  jio/IOFactory protocol
- Add `io/reader` and `io/writer` convencience API.
- Expose `io/bytes-output-stream`, `io/buffered-input-stream` and
  `io/buffered-output-stream` (that internally uses commons-io impl of
  them that are unsynchronized, more friendly for virtual threads)
- Replace `io/write-to-file!` with more generic `io/write!`.
- Make `io/read-as-bytes` more generic and allow to pass size and offset.
- Add the ability to coerce ByteArrayOutputStream to InputStream for
  to be able to read it again.

## Version 3.0.64 ##

Date: 2022-06-22

- Add `size` helper.

## Version 3.0.63 ##

Date: 2022-06-21

- Remove `slurp-bytes`; it is inconsistent and does not make sense to have it.
  Can be replaced with https://github.com/clj-commons/byte-streams:
  Example: `(-> some-path io/input-stream bs/to-byte-array)`
- Return unbuffered input streams on clojure.java.io protocols.
- New helper: `tempfile` returns a tempfile candidate (without creating it).


## Version 2.0.0 ##

Date: 2021-04-27

- Code cleaning.
- Remove storage abstractions.


## Version 1.2.0 ##

Date: 2020-01-10

- Add proper coersions from Path to File.
- Add proper coersions from File to Path.
- Minor tooling update.
- Update deps.


## Version 1.1.0 ##

Date: 2019-07-09

- Dependencies updates.
- Convert to Clojure CLI Tools


## Version 1.0.0 ##

Date: 2017-02-07

- First release
