;; Copyright (c) 2015-2016 Andrey Antukh <niwi@niwi.nz>
;; All rights reserved.
;;
;; Redistribution and use in source and binary forms, with or without
;; modification, are permitted provided that the following conditions are met:
;;
;; * Redistributions of source code must retain the above copyright notice, this
;;   list of conditions and the following disclaimer.
;;
;; * Redistributions in binary form must reproduce the above copyright notice,
;;   this list of conditions and the following disclaimer in the documentation
;;   and/or other materials provided with the distribution.
;;
;; THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
;; AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
;; IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
;; DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
;; FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
;; DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
;; SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
;; CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
;; OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
;; OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.

(ns datoteka.tests.test-core
  (:require [clojure.spec.alpha :as s]
            [clojure.test :as t]
            [clojure.java.io :as jio]
            [datoteka.io :as io]
            [datoteka.fs :as fs]))

(t/deftest predicates-test
  (t/is (fs/path? (fs/path ".")))

  (t/is (fs/absolute? (fs/path "/tmp")))
  (t/is (not (fs/absolute? (fs/path "tmp"))))

  (t/is (fs/executable? "/bin/sh"))
  (t/is (not (fs/executable? "/proc/cpuinfo")))

  (t/is (fs/exists? "/tmp"))
  (t/is (not (fs/exists? "/foobar")))

  (t/is (fs/directory? "/tmp"))
  (t/is (not (fs/directory? "/foobar")))

  (t/is (fs/regular-file? "/proc/cpuinfo"))
  (t/is (not (fs/regular-file? "/tmp")))

  (t/is (fs/hidden? ".bashrc"))
  (t/is (not (fs/hidden? "bashrc")))

  (t/is (fs/readable? "/proc/cpuinfo"))
  (t/is (not (fs/readable? "/proc/cpuinfo2")))

  (t/is (fs/writable? "/tmp"))
  (t/is (not (fs/writable? "/proc/cpuinfo")))
  )

(t/deftest coercions
  (t/is (fs/file? (jio/as-file (fs/path "/tmp/foobar.txt"))))
  (t/is (fs/path? (fs/path (jio/as-file "/tmp/foobar.txt")))))

(t/deftest path-manipulation-test
  (t/is (= (fs/path "/foo") (fs/parent "/foo/bar")))
  (t/is (= "bar.txt" (fs/name "/foo/bar.txt")))
  (t/is (= ["/foo/bar" ".txt"] (fs/split-ext "/foo/bar.txt")))
  (t/is (= fs/*home* (fs/normalize "~")))
  (t/is (= fs/*cwd* (fs/normalize ".")))
  (t/is (= (fs/path "/foo/bar") (fs/path "/foo" "bar")))
  (t/is (fs/file? (fs/file "foobar")))
  )

(t/deftest io-copy-test-1
  (let [input  (byte-array [1 2 3 4 5 6 7 8 9 10])
        output (with-open [is (io/bytes-input-stream input)]
                 (with-open [os (io/bytes-output-stream 10)]
                   (io/copy is os :size -1)
                   (with-open [is' (io/input-stream os)]
                     (io/read is'))))]

    (t/is (= (seq input)
             (seq output)))))

(t/deftest io-copy-test-2
  (let [input  (byte-array [1 2 3 4 5 6 7 8 9 10])
        output (with-open [is (io/bytes-input-stream input)]
                 (with-open [os (io/bytes-output-stream 10)]
                   (io/copy is os :offset 2)
                   (with-open [is' (io/input-stream os)]
                     (io/read is'))))]

    (t/is (= (vec output)
             [3 4 5 6 7 8 9 10]))))

(t/deftest read-1
  (let [input  (byte-array [1 2 3 4 5 6 7 8 9 10])
        output (with-open [input (io/bytes-input-stream input)]
                 (io/read input))]

    (t/is (= (vec input)
             (vec output)))))

(t/deftest read-2
  (let [input  (byte-array [1 2 3 4 5 6 7 8 9 10])
        output (with-open [input (io/bytes-input-stream input)]
                 (io/read input :size 4))]

    (t/is (= (vec output)
             [1 2 3 4]))))

(t/deftest read-3
  (let [input  (byte-array [1 2 3 4 5 6 7 8 9 10])
        output (with-open [input (io/bytes-input-stream input)]
                 (io/skip input 4)
                 (io/read input :size 2))]
    (t/is (= (vec output)
             [5 6]))))

;; --- Filesystem primitives (temp-dir fixtures) ---

(defn- write-temp-file
  [dir name ^bytes content]
  (let [path (fs/join dir name)]
    (java.nio.file.Files/write path content
                                 (into-array java.nio.file.OpenOption []))
    path))

(defn- symlink
  [link target]
  (fs/create-symlink link target))

(t/deftest delete-non-recursive-test
  (let [dir (fs/create-tempdir)]
    (try
      (let [file (write-temp-file dir "file.txt" (byte-array [1 2 3]))]
        (t/is (true? (fs/delete file {:recursive? false})))
        (t/is (not (fs/exists? file)))
        (t/is (false? (fs/delete file {:recursive? false}))))

      (let [target (write-temp-file dir "target.txt" (byte-array [9]))
            link   (fs/join dir "link.txt")]
        (symlink link target)
        (t/is (true? (fs/delete link {:recursive? false})))
        (t/is (not (fs/exists? link)))
        (t/is (fs/exists? target)))

      (let [sub  (fs/join dir "sub")
            _    (fs/create-dir sub)
            kid  (write-temp-file sub "kid.txt" (byte-array [7]))]
        (t/is (thrown? java.nio.file.DirectoryNotEmptyException
                       (fs/delete sub {:recursive? false})))
        (t/is (fs/exists? sub))
        (t/is (fs/exists? kid))
        ;; The default (no options) keeps deleting the tree.
        (fs/delete sub)
        (t/is (not (fs/exists? sub))))

      (let [empty (fs/join dir "empty")]
        (fs/create-dir empty)
        (t/is (true? (fs/delete empty {:recursive? false})))
        (t/is (not (fs/exists? empty))))
      (finally
        (fs/delete dir)))))

(t/deftest list-dir-entries-test
  (let [dir (fs/create-tempdir)]
    (try
      (t/is (= [] (fs/list-dir-entries dir)))

      (let [a   (write-temp-file dir "a.txt" (byte-array [1]))
            b   (write-temp-file dir "b.bin" (byte-array [2]))
            sub (fs/join dir "sub")
            _   (fs/create-dir sub)
            _   (write-temp-file sub "nested.txt" (byte-array [3]))]
        (t/is (= #{a b sub} (set (fs/list-dir-entries dir))))
        (t/is (= [a] (fs/list-dir-entries dir "*.txt"))))
      (finally
        (fs/delete dir)))))

(t/deftest list-dir-entries-closes-stream-test
  (let [closed (atom false)
        stream (proxy [java.nio.file.DirectoryStream] []
                 (close [] (reset! closed true))
                 (iterator [] (.iterator [(fs/path "/a") (fs/path "/b")])))
        entries (#'fs/directory-stream->vec stream)]
    (t/is (= [(fs/path "/a") (fs/path "/b")] entries))
    (t/is @closed))

  (let [closed (atom false)
        stream (proxy [java.nio.file.DirectoryStream] []
                 (close [] (reset! closed true))
                 (iterator [] (throw (ex-info "boom" {}))))]
    (t/is (thrown? clojure.lang.ExceptionInfo
                   (#'fs/directory-stream->vec stream)))
    (t/is @closed)))

(t/deftest input-stream-nofollow-links-test
  (let [dir (fs/create-tempdir)]
    (try
      (let [file (write-temp-file dir "real.txt" (byte-array [1 2 3 4]))]
        (t/is (= [1 2 3 4]
                 (vec (with-open [input (io/input-stream file :nofollow-links true)]
                        (io/read input))))))

      (let [target (write-temp-file dir "target.txt" (byte-array [5 6]))
            link   (fs/join dir "link.txt")]
        (symlink link target)
        ;; Without the option the link is followed, as before.
        (t/is (= [5 6]
                 (vec (with-open [input (io/input-stream link)]
                        (io/read input)))))
        ;; With :nofollow-links the open itself is rejected.
        (t/is (thrown? java.io.IOException
                       (io/input-stream link :nofollow-links true))))

      ;; A missing path still surfaces NoSuchFileException.
      (t/is (thrown? java.nio.file.NoSuchFileException
                     (io/input-stream (fs/join dir "missing.txt")
                                      :nofollow-links true)))
      (finally
        (fs/delete dir)))))

(t/deftest usable-space-test
  (let [dir (fs/create-tempdir)]
    (try
      (let [space (fs/usable-space dir)]
        (t/is (integer? space))
        (t/is (<= 0 space)))
      (t/is (thrown? java.io.IOException
                     (fs/usable-space (fs/join dir "missing"))))
      (finally
        (fs/delete dir)))))

(t/deftest copy-test
  (let [dir (fs/create-tempdir)]
    (try
      (let [src (write-temp-file dir "src.txt" (byte-array [4 5 6]))
            dst (fs/join dir "dst.txt")]
        (t/is (= dst (fs/copy src dst)))
        (t/is (fs/exists? src))
        (t/is (= [4 5 6] (vec (io/read* dst))))
        ;; Without :replace, copying onto an existing file fails.
        (t/is (thrown? java.nio.file.FileAlreadyExistsException
                       (fs/copy src dst)))
        ;; With :replace it overwrites the target.
        (write-temp-file dir "changed.txt" (byte-array [7]))
        (fs/copy (fs/join dir "changed.txt") dst #{:replace})
        (t/is (= [7] (vec (io/read* dst)))))
      (finally
        (fs/delete dir)))))

(t/deftest create-file-test
  (let [dir (fs/create-tempdir)]
    (try
      (let [file (fs/join dir "new.txt")]
        (t/is (= file (fs/create-file file)))
        (t/is (fs/regular-file? file))
        (t/is (= 0 (fs/size file)))
        (t/is (thrown? java.nio.file.FileAlreadyExistsException
                       (fs/create-file file))))
      (finally
        (fs/delete dir)))))

(t/deftest symlink-helpers-test
  (let [dir (fs/create-tempdir)]
    (try
      (let [target (write-temp-file dir "target.txt" (byte-array [1]))
            link   (fs/join dir "link.txt")]
        (t/is (= link (fs/create-symlink link target)))
        (t/is (fs/link? link))
        (t/is (= target (fs/read-link link))))
      ;; A dangling link can be created and read back.
      (let [link    (fs/join dir "dangling.txt")
            missing (fs/join dir "missing.txt")]
        (fs/create-symlink link missing)
        (t/is (= missing (fs/read-link link))))
      (finally
        (fs/delete dir)))))

(t/deftest space-helpers-test
  (let [dir (fs/create-tempdir)]
    (try
      (t/is (pos? (fs/total-space dir)))
      (t/is (<= 0 (fs/unallocated-space dir)))
      (t/is (<= 0 (fs/usable-space dir)))
      (finally
        (fs/delete dir)))))

(t/deftest uri-test
  (t/is (= (java.net.URI. "file:///tmp")
           (fs/uri "file:///tmp")))
  (let [uri (java.net.URI. "file:///tmp")]
    (t/is (identical? uri (fs/uri uri))))
  (t/is (= (.toUri (fs/path "/tmp/foo"))
           (fs/uri (fs/path "/tmp/foo"))))
  (t/is (= (.toURI (java.io.File. "/tmp/foo"))
           (fs/uri (java.io.File. "/tmp/foo"))))
  (t/is (= (fs/path "/tmp") (fs/path (fs/uri (fs/path "/tmp"))))))

(t/deftest path-prefix-suffix-test
  (t/is (fs/starts-with? "/foo/bar" "/foo"))
  (t/is (not (fs/starts-with? "/foo/bar" "/foo/ba")))
  (t/is (fs/ends-with? "/foo/bar" "bar"))
  (t/is (not (fs/ends-with? "/foo/bar" "ar")))
  (t/is (fs/starts-with? (fs/path "/foo/bar") (fs/path "/foo"))))

(t/deftest same-file-test
  (let [dir (fs/create-tempdir)]
    (try
      (let [a      (write-temp-file dir "a.txt" (byte-array [1]))
            b      (write-temp-file dir "b.txt" (byte-array [2]))
            via    (fs/join dir "via-a.txt")]
        (symlink via a)
        (t/is (fs/same-file? a a))
        (t/is (fs/same-file? via a))
        (t/is (not (fs/same-file? a b))))
      (finally
        (fs/delete dir)))))

;; --- Exhaustive coverage: datoteka.fs ---

(t/deftest path-coercions-test
  (t/is (= (fs/path "/tmp") (fs/path (java.net.URI. "file:///tmp"))))
  (t/is (= (fs/path "/tmp") (fs/path (java.net.URL. "file:///tmp"))))
  (t/is (= (fs/path "/tmp/foo") (fs/path ["/tmp" "foo"])))
  (t/is (= (fs/path "/tmp/foo") (fs/path (list "/tmp" "foo"))))
  (t/is (= (fs/path "/tmp/foo") (fs/path (java.io.File. "/tmp/foo"))))
  (t/is (fs/path? (fs/path "/tmp")))
  (t/is (not (fs/path? "/tmp")))
  (t/is (thrown-with-msg? IllegalArgumentException #"empty"
                          (fs/path [])))
  (t/is (fs/file? (fs/file "/tmp"))))

(t/deftest predicate-variants-test
  (t/is (fs/relative? "tmp"))
  (t/is (not (fs/relative? "/tmp")))
  (t/is (fs/absolute? (fs/absolute "tmp")))
  (t/is (fs/starts-with? (fs/absolute "tmp") fs/*cwd*)))

(t/deftest path-manipulation-variants-test
  (t/is (= "/" (str (fs/parent "/foo"))))
  (t/is (nil? (fs/parent "/")))
  (t/is (= "" (fs/name "/")))
  (t/is (= "bar" (fs/name "/foo/bar/")))
  (t/is (= ["/foo/bar" nil] (fs/split-ext "/foo/bar")))
  (t/is (= ["/foo" ".txt"] (fs/split-ext "/foo.txt")))
  ;; Dots in directory names are not extensions.
  (t/is (= ["/tmp/v1.2/file" nil] (fs/split-ext "/tmp/v1.2/file")))
  (t/is (nil? (fs/ext "/tmp/v1.2/file")))
  ;; Dotfiles have no extension.
  (t/is (= ["/home/u/.bashrc" nil] (fs/split-ext "/home/u/.bashrc")))
  (t/is (nil? (fs/ext "/home/u/.bashrc")))
  (t/is (= "txt" (fs/ext "/foo/bar.txt")))
  (t/is (= "/foo/bar" (fs/base "/foo/bar.txt")))
  (t/is (= "/foo/bar" (fs/base "/foo/bar")))
  (t/is (= (fs/path "/foo/bar/baz") (fs/join "/foo" "bar" "baz")))
  (t/is (= (fs/path "/foo") (fs/join "/foo/bar" "..")))
  (t/is (= (fs/path "/bar") (fs/join "/foo" "/bar")))
  ;; relativize: resolving the result against base yields other.
  (t/is (= (fs/path "bar") (fs/relativize "/foo" "/foo/bar")))
  (t/is (= (fs/path "..") (fs/relativize "/foo/bar" "/foo")))
  (t/is (= (fs/path "/foo/bar")
           (fs/join "/foo" (fs/relativize "/foo" "/foo/bar")))))

(t/deftest normalize-variants-test
  (t/is (= (fs/join fs/*home* "sub") (fs/normalize "~/sub")))
  ;; Only the leading ~ is home; later tildes are literal name chars.
  (t/is (= (fs/join fs/*home* "a~b") (fs/normalize "~/a~b")))
  (t/is (= (fs/join fs/*cwd* "sub") (fs/normalize "sub")))
  (t/is (= (fs/path "/b") (fs/normalize "/a/../b")))
  (let [dir (fs/create-tempdir)]
    (try
      (t/is (= (fs/join dir "x") (binding [fs/*cwd* dir] (fs/normalize "x"))))
      (finally
        (fs/delete dir)))))

(t/deftest dynamic-vars-test
  (t/is (string? fs/*sep*))
  (t/is (= (System/getProperty "file.separator") fs/*sep*))
  (t/is (string? fs/*os-name*))
  (t/is (contains? #{:unix :dos} fs/*system*))
  (t/is (fs/directory? fs/*home*))
  (t/is (fs/directory? fs/*tmp-dir*))
  (t/is (fs/directory? fs/*cwd*)))

(t/deftest metadata-test
  (let [dir (fs/create-tempdir)]
    (try
      (let [before (System/currentTimeMillis)
            file   (write-temp-file dir "data.bin" (byte-array [1 2 3 4 5]))
            after  (System/currentTimeMillis)
            mtime  (fs/last-modified-time file)]
        (t/is (= 5 (fs/size file)))
        (t/is (instance? java.nio.file.attribute.FileTime mtime))
        ;; Filesystem timestamps may be truncated, so allow slack.
        (t/is (<= (- before 5000) (.toMillis ^java.nio.file.attribute.FileTime mtime) (+ after 5000)))
        (t/is (= (fs/real dir) (fs/real dir)))
        (t/is (fs/starts-with? (fs/real file) (fs/real dir))))
      (let [link (fs/join dir "dir-link")]
        (fs/create-symlink link dir)
        (t/is (= (fs/real dir) (fs/real link))))
      (finally
        (fs/delete dir)))))

(t/deftest permissions-test
  (let [dir (fs/create-tempdir)]
    (try
      (let [file (fs/create-file (fs/join dir "secret.txt") :perms "rw-------")]
        (t/is (= "rw-------" (fs/permissions file)))
        (t/is (= "rw-------" (fs/permissions file {:nofollow-links true}))))
      (let [attrs (fs/make-permissions "rwxr-xr-x")]
        (t/is (= 1 (alength attrs)))
        (t/is (instance? java.nio.file.attribute.FileAttribute (aget attrs 0))))
      (finally
        (fs/delete dir)))))

(t/deftest nofollow-predicate-params-test
  (let [dir (fs/create-tempdir)]
    (try
      (let [link (fs/join dir "dangling")]
        (fs/create-symlink link (fs/join dir "missing"))
        (t/is (not (fs/exists? link)))
        (t/is (fs/exists? link {:nofollow-links true})))
      (finally
        (fs/delete dir)))))

(t/deftest list-dir-lazy-test
  (let [dir (fs/create-tempdir)]
    (try
      (t/is (= [] (vec (fs/list-dir dir))))
      (let [a (write-temp-file dir "a.txt" (byte-array [1]))
            b (write-temp-file dir "b.bin" (byte-array [2]))]
        (t/is (= #{a b} (set (fs/list-dir dir))))
        (t/is (= [a] (vec (fs/list-dir dir "*.txt")))))
      (finally
        (fs/delete dir)))))

(t/deftest create-dir-test
  (let [dir (fs/create-tempdir)]
    (try
      (let [nested (fs/join dir "a/b/c")]
        (fs/create-dir nested)
        (t/is (fs/directory? nested))
        ;; Idempotent: creating again does not throw.
        (fs/create-dir nested)
        (t/is (fs/directory? nested)))
      (finally
        (fs/delete dir)))))

(t/deftest move-test
  (let [dir (fs/create-tempdir)]
    (try
      (let [src (write-temp-file dir "src.txt" (byte-array [8 8]))
            dst (fs/join dir "dst.txt")]
        (t/is (= dst (fs/move src dst)))
        (t/is (not (fs/exists? src)))
        (t/is (= [8 8] (vec (io/read* dst))))
        ;; The default flags include :replace.
        (let [src2 (write-temp-file dir "src2.txt" (byte-array [3]))]
          (fs/move src2 dst)
          (t/is (= [3] (vec (io/read* dst)))))
        ;; Without :replace the target must not exist.
        (let [src3 (write-temp-file dir "src3.txt" (byte-array [4]))]
          (t/is (thrown? java.nio.file.FileAlreadyExistsException
                         (fs/move src3 dst #{})))))
      (finally
        (fs/delete dir)))))

(t/deftest temp-creation-test
  (let [dir (fs/create-tempdir)]
    (try
      (let [sub (fs/create-tempdir :prefix "dt-" :dir dir)]
        (t/is (fs/directory? sub))
        (t/is (fs/starts-with? sub dir))
        (t/is (.startsWith (fs/name sub) "dt-")))
      (let [tmp (fs/create-tempfile :prefix "dt-" :suffix ".txt" :dir dir)]
        (t/is (fs/regular-file? tmp))
        (t/is (fs/starts-with? tmp dir))
        (t/is (.startsWith (fs/name tmp) "dt-"))
        (t/is (.endsWith (fs/name tmp) ".txt")))
      (finally
        (fs/delete dir))))
  ;; Defaults: prefix/suffix in the system temp dir.
  (let [tmp (fs/create-tempfile :prefix "dt-" :suffix ".bin")]
    (try
      (t/is (fs/regular-file? tmp))
      (finally
        (fs/delete tmp {:recursive? false})))))

(t/deftest delete-default-variants-test
  (let [dir (fs/create-tempdir)]
    (try
      (let [file (write-temp-file dir "f.txt" (byte-array [1]))]
        (t/is (true? (fs/delete file)))
        (t/is (not (fs/exists? file))))
      ;; Default delete of a missing path propagates the NIO error.
      (t/is (thrown? java.nio.file.NoSuchFileException
                     (fs/delete (fs/join dir "missing"))))
      (finally
        (fs/delete dir)))))

(t/deftest delete-on-exit-test
  (let [dir (fs/create-tempdir)
        file (write-temp-file dir "bye.txt" (byte-array [1]))]
    (t/is (nil? (fs/delete-on-exit! file)))
    (fs/delete dir)))

(t/deftest print-and-data-readers-test
  (t/is (= "#java.nio/path \"/tmp/foo\"" (pr-str (fs/path "/tmp/foo"))))
  (t/is (= "#java.io/file \"/tmp/foo\"" (pr-str (fs/file "/tmp/foo"))))
  (t/is (= "#java.nio/path \"/tmp/foo\""
           (with-out-str (print-dup (fs/path "/tmp/foo") *out*))))
  (t/is (= (fs/path "/tmp/foo") (read-string "#java.nio/path \"/tmp/foo\"")))
  (t/is (= (fs/file "/tmp/foo") (read-string "#java.io/file \"/tmp/foo\"")))
  ;; Round-trip must survive characters that need escaping.
  (doseq [s ["/tmp/a\"b\\c" "/tmp/with\nnewline"]]
    (t/is (= (fs/path s) (read-string (pr-str (fs/path s)))))
    (t/is (= (fs/file s) (read-string (pr-str (fs/file s)))))))

(t/deftest path-spec-test
  (t/is (= (fs/path "/tmp") (s/conform :datoteka.fs/path "/tmp")))
  (t/is (= (fs/path "/tmp") (s/conform :datoteka.fs/path (fs/path "/tmp"))))
  (t/is (= :clojure.spec.alpha/invalid (s/conform :datoteka.fs/path 42)))
  (t/is (= "/tmp" (s/unform :datoteka.fs/path (fs/path "/tmp")))))

(t/deftest path-iofactory-test
  (let [dir (fs/create-tempdir)]
    (try
      (let [file (write-temp-file dir "io.txt" (byte-array (.getBytes "hello" "UTF-8")))]
        (t/is (= "hello" (slurp (io/reader file))))
        (t/is (= "hello" (slurp file)))
        (t/is (= [104 101 108 108 111] (vec (io/read* file))))
        ;; Writers coerce Path and truncate by default.
        (with-open [w (io/writer file)]
          (.write ^java.io.Writer w "new"))
        (t/is (= "new" (slurp file)))
        (with-open [in (jio/input-stream file)]
          (t/is (= "new" (slurp in))))
        ;; :append is honored by both Path writer paths.
        (with-open [w (io/writer file :append true)]
          (.write ^java.io.Writer w "!"))
        (t/is (= "new!" (slurp file)))
        (with-open [out (io/output-stream file :append true)]
          (.write ^java.io.OutputStream out (.getBytes "?" "UTF-8")))
        (t/is (= "new!?" (String. (io/read* file) "UTF-8"))))
      (finally
        (fs/delete dir)))))

;; --- Exhaustive coverage: datoteka.io ---

(t/deftest io-predicates-test
  (t/is (= 8192 io/default-buffer-size))
  (t/is (io/coercible? (fs/path "/tmp")))
  (t/is (io/coercible? (io/bytes-input-stream (byte-array [1]))))
  ;; clojure.java.io registers a default IOFactory impl for Object,
  ;; so arbitrary values (even nil) satisfy the protocol nominally
  ;; and fail only when actually used as streams.
  (t/is (io/coercible? (Object.)))
  (t/is (io/coercible? nil))
  (with-open [in (io/bytes-input-stream (byte-array [1]))]
    (t/is (io/input-stream? in))
    (t/is (not (io/output-stream? in)))
    (with-open [din (io/data-input-stream in)]
      (t/is (io/data-input-stream? din))))
  (with-open [out (io/bytes-output-stream)]
    (t/is (io/output-stream? out))
    (t/is (not (io/input-stream? out)))
    (with-open [dout (io/data-output-stream out)]
      (t/is (io/data-output-stream? dout))))
  (t/is (not (io/data-input-stream? (Object.))))
  (t/is (not (io/data-output-stream? (Object.)))))

(t/deftest io-resource-test
  (let [url (io/resource "data_readers.clj")]
    (t/is (some? url))
    (t/is (.endsWith (str url) "data_readers.clj"))))

(t/deftest io-stream-variants-test
  (let [data (byte-array [1 2 3 4 5 6])]
    ;; bytes-input-stream with offset/size options.
    (t/is (= [3 4 5]
             (vec (with-open [in (io/bytes-input-stream data :offset 2 :size 3)]
                    (io/read in)))))
    ;; bytes-output-stream with :size.
    (with-open [out (io/bytes-output-stream :size 16)]
      (t/is (instance? org.apache.commons.io.output.UnsynchronizedByteArrayOutputStream out))
      (.write ^java.io.OutputStream out (byte-array [7 8]))
      (t/is (= [7 8] (vec (.toByteArray ^org.apache.commons.io.output.UnsynchronizedByteArrayOutputStream out)))))
    ;; buffered-input-stream (unsynchronized variant).
    (with-open [in (io/buffered-input-stream (io/bytes-input-stream data) :buffer-size 4)]
      (t/is (instance? org.apache.commons.io.input.UnsynchronizedBufferedInputStream in))
      (t/is (= (vec data) (vec (io/read in)))))
    ;; buffered-output-stream over a JDK byte-array output.
    (let [baos (java.io.ByteArrayOutputStream.)]
      (with-open [out (io/buffered-output-stream baos :buffer-size 4)]
        (t/is (instance? java.io.BufferedOutputStream out))
        (.write ^java.io.OutputStream out (byte-array [9 9]))
        (.flush ^java.io.OutputStream out))
      (t/is (= [9 9] (vec (.toByteArray baos)))))
    ;; bounded-input-stream truncates the read at the bound.
    (t/is (= [1 2 3]
             (vec (with-open [in (io/bounded-input-stream (io/bytes-input-stream data) 3)]
                    (io/read in)))))))

(t/deftest io-data-streams-test
  (let [baos (java.io.ByteArrayOutputStream.)]
    (with-open [dout (io/data-output-stream baos)]
      (.writeInt ^java.io.DataOutputStream dout 42)
      (.flush ^java.io.DataOutputStream dout))
    (with-open [din (io/data-input-stream (java.io.ByteArrayInputStream. (.toByteArray baos)))]
      (t/is (= 42 (.readInt ^java.io.DataInputStream din))))))

(t/deftest io-close-flush-test
  (with-open [out (io/bytes-output-stream)]
    (t/is (nil? (io/flush out))))
  (let [in (io/bytes-input-stream (byte-array [1]))]
    (t/is (nil? (io/close in))))
  (t/is (nil? (io/close nil))))

(t/deftest io-write-variants-test
  (let [data (byte-array [1 2 3 4 5])]
    ;; String content.
    (with-open [out (io/bytes-output-stream)]
      (io/write out "héllo" :encoding "UTF-8")
      (t/is (= "héllo" (String. (.toByteArray ^org.apache.commons.io.output.UnsynchronizedByteArrayOutputStream out) "UTF-8"))))
    ;; InputStream content.
    (with-open [out (io/bytes-output-stream)]
      (with-open [in (io/bytes-input-stream data)]
        (io/write out in))
      (t/is (= (vec data)
               (vec (.toByteArray ^org.apache.commons.io.output.UnsynchronizedByteArrayOutputStream out)))))
    ;; Byte array with :offset/:size.
    (with-open [out (io/bytes-output-stream)]
      (io/write out data :offset 1 :size 3)
      (t/is (= [2 3 4]
               (vec (.toByteArray ^org.apache.commons.io.output.UnsynchronizedByteArrayOutputStream out)))))
    ;; dst must be an OutputStream.
    (t/is (thrown? AssertionError (io/write (Object.) data)))))

(t/deftest io-write-star-and-output-stream-test
  (let [dir (fs/create-tempdir)]
    (try
      (let [file (fs/join dir "out.txt")]
        ;; write* coerces the destination (a Path) and closes it.
        (io/write* file "content")
        (t/is (= "content" (slurp file)))
        ;; output-stream on a Path truncates/creates.
        (with-open [out (io/output-stream file)]
          (.write ^java.io.OutputStream out (.getBytes "xy" "UTF-8")))
        (t/is (= "xy" (String. (io/read* file) "UTF-8"))))
      ;; writer/reader round-trip through a Path, with encoding.
      (let [file (fs/join dir "enc.txt")]
        (io/write* file "niño" :encoding "UTF-8")
        (t/is (= "niño" (slurp (io/reader file :encoding "UTF-8")))))
      (finally
        (fs/delete dir)))))

(t/deftest io-read-to-buffer-test
  (with-open [in (io/bytes-input-stream (byte-array [1 2 3 4 5]))]
    (let [buffer (byte-array 6)]
      (t/is (= 5 (io/read-to-buffer in buffer :offset 1)))
      (t/is (= [0 1 2 3 4 5] (vec buffer)))
      ;; At EOF this stream type signals 0 bytes read (not -1).
      (t/is (= 0 (io/read-to-buffer in buffer :size 2))))))

(t/deftest io-copy-buffer-size-test
  (with-open [in (io/bytes-input-stream (byte-array [1 2 3 4 5]))]
    (with-open [out (io/bytes-output-stream)]
      (io/copy in out :buffer-size 2)
      (t/is (= [1 2 3 4 5]
               (vec (.toByteArray ^org.apache.commons.io.output.UnsynchronizedByteArrayOutputStream out)))))))

(t/deftest io-factory-extensions-test
  ;; JDK ByteArrayOutputStream can be coerced back to an input stream.
  (let [baos (doto (java.io.ByteArrayOutputStream.)
               (.write (byte-array [3 1 4])))]
    (t/is (= [3 1 4] (vec (io/read* baos)))))
  ;; datoteka.io replaces InputStream's IOFactory impl with an
  ;; unsynchronized buffered variant.
  (with-open [in (io/input-stream (java.io.ByteArrayInputStream. (byte-array [1 2])))]
    (t/is (instance? org.apache.commons.io.input.UnsynchronizedBufferedInputStream in))
    (t/is (= [1 2] (vec (io/read in)))))
  ;; Reader over the extended buffered-input-stream impl honors :encoding.
  (t/is (= "niño"
           (slurp (io/reader (io/buffered-input-stream
                              (io/bytes-input-stream (.getBytes "niño" "UTF-8")))
                             :encoding "UTF-8")))))

(t/deftest move-cross-store-test
  (let [tmp-dir (fs/create-tempdir)
        cwd-dir (fs/create-tempdir :dir fs/*cwd*)]
    (try
      (let [src   (write-temp-file tmp-dir "cross.txt" (byte-array [1 2]))
            dst   (fs/join cwd-dir "cross.txt")
            other (write-temp-file cwd-dir "other.txt" (byte-array [3]))]
        (when (not= (java.nio.file.Files/getFileStore (fs/path tmp-dir))
                    (java.nio.file.Files/getFileStore (fs/path cwd-dir)))
          ;; Different file stores: explicit :atomic must propagate,
          ;; while the 2-arity default falls back and succeeds.
          (t/is (thrown? java.nio.file.AtomicMoveNotSupportedException
                         (fs/move src dst #{:atomic})))
          (fs/move src dst)
          (t/is (not (fs/exists? src)))
          (t/is (= [1 2] (vec (io/read* dst))))
          (t/is (fs/exists? other))))
      (finally
        (fs/delete tmp-dir)
        (fs/delete cwd-dir)))))

(t/deftest io-write-close-test
  (let [dir (fs/create-tempdir)]
    (try
      (let [path (fs/join dir "close.txt")
            fos  (java.io.FileOutputStream. (fs/file path))]
        (t/is (= 5 (io/write fos "hello" :close true)))
        (t/is (thrown? java.io.IOException (.write fos 65)))
        (t/is (= "hello" (slurp path))))
      (let [path (fs/join dir "open.txt")
            fos  (java.io.FileOutputStream. (fs/file path))]
        (io/write fos (byte-array [104 105]) :close false)
        ;; Still open: writing more works, then close it ourselves.
        (.write fos 33)
        (.close fos)
        (t/is (= "hi!" (slurp path))))
      ;; A failing write still closes when :close true. The piped
      ;; stream fails on write because its read end is closed; the
      ;; proxy only intercepts close to record that it happened.
      (let [closed (atom false)
            pin    (java.io.PipedInputStream.)
            out    (proxy [java.io.PipedOutputStream] []
                     (close [] (reset! closed true)))]
        (.connect pin out)
        (.close pin)
        (t/is (thrown? java.io.IOException (io/write out (byte-array [1]) :close true)))
        (t/is @closed))
      (finally
        (fs/delete dir)))))




