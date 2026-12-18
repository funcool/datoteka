# datoteka #

A filesystem & path toolset for Clojure

The purpose of this library:

- work with paths (creating and manipulating).
- work with the filesystem (files and directories crud and many predicates).
- IO (clojure.java.io implementation for paths and other utilities,
  and reexports all existing API for convencience).

See the [API documentation](https://funcool.github.io/datoteka/latest/) for
more detailed information.


## Install

```clojure
funcool/datoteka
{:git/tag "4.2.0"
 :git/sha "e6e3fa3"
 :git/url "https://github.com/funcool/datoteka.git"}

;; OR

nz.niwi/datoteka {:mvn/version "4.2.0-97"}
```

## Getting Started

The path and filesystem helper functions are all exposed under the
`datoteka.fs` namespace, so let's import it:

```clojure
(require '[datoteka.fs :as fs])
```

This library uses JVM NIO, so under the hood, the `java.nio.file.Path`
is used instead of classical `java.io.File`.  You have many ways to
create a *path* instance. The basic one is just using the `path`
function:

```clojure
(fs/path "/tmp")
;; => #java.nio/path "/tmp"
```

As you can observe, the path properly prints with a *data reader*, so
once you have imported the library, you can use the `#java.nio/path "/tmp"`
syntax to create paths.

The paths also can be created from a various kind of objects (such as
URI, URL, String and seq's):

```clojure
(fs/path (java.net.URI. "file:///tmp"))
;; => #java.nio/path "/tmp"

(fs/path (java.net.URL. "file:///tmp"))
;; => #java.nio/path "/tmp"

(fs/path ["/tmp" "foo"])
;; => #java.nio/path "/tmp/foo"
```

The `path` function is also variadic, so you can pass multiple
arguments to it:

```clojure
(fs/path "/tmp" "foo")
;; => #java.nio/path "/tmp/foo"

(fs/path (java.net.URI. "file:///tmp") "foo")
;; => #java.nio/path "/tmp/foo"
```

And for convenience, you can use the `clojure.java.io` api with paths
in the same way as you have done it with `java.io.File`:

```clojure
(require '[clojure.java.io :as io])

(io/reader (fs/path "/etc/inputrc"))
;; => #object[java.io.BufferedReader 0x203dc326 "java.io.BufferedReader@203dc326"]

(subs (slurp (fs/path "/etc/inputrc")) 0 20)
;; => "# do not bell on tab"
```

## API

The public API is split between `datoteka.fs` (paths and filesystem) and `datoteka.io` (streams and IO on top of `clojure.java.io`), and most `fs` functions accept any value coercible to a path (string, `Path`, `File`, `URI`, `URL`, or a sequential of those) through the `IPath` protocol. The generated [API documentation](https://funcool.github.io/datoteka/latest/) lists every function with its signature.

### Paths and coercion

- Build paths with `fs/path` (see Getting Started), convert back with `fs/file`, and coerce to a URI with `fs/uri` (via the `IUri` protocol, for `Path`, `File`, `URI` and string values); test types with `fs/path?` and `fs/file?`.
- Loading `datoteka.fs` registers the `#java.nio/path` and `#java.io/file` data readers, `#print-method`/`print-dup` for `Path`/`File`, and the `::datoteka.fs/path` spec, which conforms strings and paths to a `Path` (and unforms them back to strings).

### Predicates and metadata

- Existence and type: `fs/exists?`, `fs/directory?`, `fs/regular-file?`, `fs/link?` and `fs/hidden?`, plus `fs/executable?`, `fs/readable?` and `fs/writable?`; several accept an optional params map, and `{:nofollow-links true}` makes e.g. `fs/exists?` report a dangling symlink as existing instead of following it to its missing target.
- Absolute/relative and identity: `fs/absolute?`/`fs/relative?`, and `fs/same-file? a b`, which throws an `IOException` if either path does not exist.
- Metadata: `fs/size`, `fs/permissions` (POSIX permissions as a string such as `"rwxr-xr-x"`, with optional `{:nofollow-links true}` params; build the attribute with `fs/make-permissions`), `fs/last-modified-time` (a `java.nio.file.attribute.FileTime`), and `fs/absolute`/`fs/real` to absolutize or canonicalize a path (resolving links).
- Space: `(fs/usable-space path)` returns, as a long number of bytes, the usable space reported by the file store holding the path (`Files/getFileStore` + `FileStore/getUsableSpace`); this is neither total capacity nor a guaranteed quota, and NIO errors (for example, a non-existent path) are propagated instead of reported as zero. The sibling helpers `fs/total-space` (total capacity) and `fs/unallocated-space` (unallocated space, without accounting for space inaccessible to this JVM) complete the `FileStore` trio.

### Path manipulation

- Pieces: `fs/parent` (the parent path, `nil` for the root), `fs/name` (the file name as a string, `""` for the root), and `fs/ext`/`fs/base`/`fs/split-ext`: `(fs/split-ext "/foo/bar.txt") ;; => ["/foo/bar" ".txt"]`, `(fs/ext "/foo/bar.txt") ;; => "txt"` — only dots in the file name count, so `(fs/ext "/tmp/v1.2/file") ;; => nil` and dotfiles such as `"/home/u/.bashrc"` have no extension.
- Normalizing and joining: `fs/normalize` expands `~` against `fs/*home*` and relative paths against `fs/*cwd*` (dynamic vars captured at load time, rebindable with `binding`), and `fs/join` resolves and normalizes, variadically: `(fs/join "/foo" "bar" "baz") ;; => #java.nio/path "/foo/bar/baz"`.
- Relativizing and comparing: `fs/relativize base other` returns the relative path from `base` to `other` (as in `Path.relativize`), so `(fs/relativize "/foo" "/foo/bar") ;; => #java.nio/path "bar"` and resolving the result against `base` yields `other`; `fs/starts-with?`/`fs/ends-with?` compare by path name elements, so `"/foo/bar"` starts with `"/foo"` but not `"/foo/ba"`.

### Creating, copying, moving and deleting

- Create entries with `fs/create-dir` (creates parents too, optional `:perms`), `fs/create-file` (creates an empty file and fails with `FileAlreadyExistsException` if it exists), `fs/create-tempdir` (`:prefix`, `:dir`, `:perms`) and `fs/create-tempfile` (`:prefix`, `:suffix`, `:dir`, `:perms`), the latter two returning the created path.
- Copy with `fs/copy src dst` — by default it fails if the target exists and leaves the source untouched, pass flags such as `#{:replace}` to overwrite (note `datoteka.io/copy` is the unrelated stream-to-stream copy) — and move with `fs/move src dst`, which defaults to `#{:atomic :replace}` — the two-argument form retries once without `:atomic` when the platform rejects it (e.g. moving between filesystems), while flags passed explicitly are honored strictly and `:atomic` failures propagate; copy options are `:atomic`, `:replace` and `:copy-attributes`.
- Delete a single entry with `(fs/delete path {:recursive? false})`: this deletes only the entry itself (via `Files/deleteIfExists`), returning `true` when it was deleted and `false` when it did not exist; a symbolic link is deleted instead of its target, an empty directory can be deleted, and a non-empty directory is rejected with `DirectoryNotEmptyException` leaving its children untouched. Called without options (or with `{:recursive? true}`), `fs/delete` keeps its historical behavior and deletes directory trees recursively; unknown option keys are ignored, so a typo in `:recursive?` silently keeps the recursive default. `fs/delete-on-exit!` registers a file for deletion at JVM exit instead.
- Symbolic links: `(fs/create-symlink link target)` creates a link whose target does not need to exist, and `(fs/read-link link)` returns the target path it points to.

### Listing directories

- `fs/list-dir` returns a lazy seq of direct children (optionally matching a glob such as `"*.txt"`) over an open directory stream: the seq must be fully realized (for example with `vec`) for the stream to be released, and the order is not guaranteed.
- `fs/list-dir-entries` is the closed variant: `(fs/list-dir-entries path)` or `(fs/list-dir-entries path "*.txt")` returns a vector of the direct children (unordered), having fully realized and closed the directory stream before returning.

### Streams and IO (`datoteka.io`)

- `datoteka.io` wraps `clojure.java.io`: `io/input-stream`, `io/output-stream`, `io/reader`, `io/writer` and `io/resource` forward the usual opts, `io/coercible?` checks the `IOFactory` protocol, and `Path` values work directly with `clojure.java.io` (`slurp`, `spit`, `reader`, …) thanks to the `IOFactory`/`Coercions` implementations registered by `datoteka.fs`. For `Path` writers and output streams, `:append true` is honored instead of truncating.
- Refusing to follow links: passing `:nofollow-links true` to `io/input-stream` (or `clojure.java.io/input-stream`) on a `Path` passes `LinkOption/NOFOLLOW_LINKS` to the NIO open itself, with no prior check and no fallback — opening a symbolic link is rejected, while a missing path still raises `NoSuchFileException`. The option is only honored for `java.nio.file.Path` input streams; other coercible types (`File`, strings, already-open streams, …) ignore it, and readers, writers, and write operations are unchanged.
- Reading and writing bytes: `io/read` and `io/write` operate on already-open streams and do not close them (`write` always flushes, and also closes the destination when passed `:close true`), while `io/read*` and `io/write*` coerce any `IOFactory` value (a path, file, byte array, …) and close it when done, e.g. `(io/write* (fs/path "/tmp/x") "text" :encoding "UTF-8")` and `(io/read* (fs/path "/tmp/x")) ;; => byte-array`; `io/read-to-buffer` reads into a caller-provided byte array at an `:offset`, `io/copy` copies stream to stream, and `io/skip`, `io/close` and `io/flush` round out the basics.
- Stream constructors: `io/bytes-input-stream` (with `:offset`/`:size`), `io/bytes-output-stream`, `io/buffered-input-stream`/`io/buffered-output-stream`, `io/bounded-input-stream` (reads at most a given size), `io/data-input-stream`/`io/data-output-stream`, with the predicates `io/input-stream?`, `io/output-stream?`, `io/data-input-stream?` and `io/data-output-stream?`.
- One global side effect to know: requiring `datoteka.io` replaces the `IOFactory` implementation for `InputStream` itself (and for the unsynchronized Commons IO stream types) so plain `clojure.java.io` calls return unsynchronized buffered streams JVM-wide — requiring it changes behavior for unrelated code in the same process.
