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
{:git/tag "4.0.0"
 :git/sha "3372f3a"
 :git/url "https://github.com/funcool/datoteka.git"}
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

## Filesystem operations

- Delete a single entry with `(fs/delete path {:recursive? false})`: this deletes only the entry itself (via `Files/deleteIfExists`), returning `true` when it was deleted and `false` when it did not exist; a symbolic link is deleted instead of its target, an empty directory can be deleted, and a non-empty directory is rejected with `DirectoryNotEmptyException` leaving its children untouched. Called without options (or with `{:recursive? true}`), `fs/delete` keeps its historical behavior and deletes directory trees recursively.
- List a directory with the stream already closed by using `(fs/list-dir-entries path)` or `(fs/list-dir-entries path "*.txt")`: it returns a vector of the direct children (unordered), having fully realized and closed the directory stream before returning. This differs from `fs/list-dir`, which returns a lazy seq that keeps the stream open until it is fully realized.
- Refuse to follow links when opening a file by passing `:nofollow-links true`: `(datoteka.io/input-stream path :nofollow-links true)` (equivalently `clojure.java.io/input-stream` on a `Path`) passes `LinkOption/NOFOLLOW_LINKS` to the NIO open itself, with no prior check and no fallback — opening a symbolic link is rejected, while a missing path still raises `NoSuchFileException`. The option is only honored for `java.nio.file.Path` input streams; other coercible types (`File`, strings, already-open streams, …) ignore it, and readers, writers, and write operations are unchanged.
- Check available space with `(fs/usable-space path)`: it returns, as a long number of bytes, the usable space reported by the file store holding the path (`Files/getFileStore` + `FileStore/getUsableSpace`). This is neither the total capacity of the filesystem nor a guaranteed quota, and NIO errors (for example, a non-existent path) are propagated instead of being reported as zero. The sibling helpers `(fs/total-space path)` (total capacity) and `(fs/unallocated-space path)` (unallocated space, without accounting for space inaccessible to this JVM) complete the `FileStore` trio.
- Copy and create entries with `(fs/copy src dst)` (fails if the target exists unless passed `#{:replace}`; unlike `datoteka.io/copy`, this copies paths, not streams), `(fs/create-file path)` (creates an empty file and fails if it already exists), and the symbolic-link pair `(fs/create-symlink link target)` / `(fs/read-link link)`, where the target does not need to exist.
- Compare and coerce paths with `(fs/starts-with? path prefix)` / `(fs/ends-with? path suffix)` (by path name elements, so `"/foo/bar"` starts with `"/foo"` but not `"/foo/ba"`), `(fs/same-file? a b)` (throws an `IOException` if either path does not exist), and `(fs/uri value)` (coerces `URI` and string values to a URI via the `IUri` protocol).

