(ns user
  (:require
   [clojure.pprint :refer [pprint]]
   [clojure.test :as test]
   [clojure.tools.namespace.repl :as repl]
   [clojure.walk :refer [macroexpand-all]]
   [datoteka.fs :as fs]))

;; Criterium is required lazily by the benchmark macros below, so
;; loading this namespace for tests/REPL does not pull it in (and
;; does not trigger its JVM blackhole-flag warning); it is only
;; loaded when a benchmark macro is actually used.
(defmacro run-quick-bench
  [& exprs]
  `(do (require 'criterium.core)
       (criterium.core/with-progress-reporting
        (criterium.core/quick-bench (do ~@exprs) :verbose))))

(defmacro run-quick-bench'
  [& exprs]
  `(do (require 'criterium.core)
       (criterium.core/quick-bench (do ~@exprs))))

(defmacro run-bench
  [& exprs]
  `(do (require 'criterium.core)
       (criterium.core/with-progress-reporting
        (criterium.core/bench (do ~@exprs) :verbose))))

(defmacro run-bench'
  [& exprs]
  `(do (require 'criterium.core)
       (criterium.core/bench (do ~@exprs))))

;; --- Development Stuff

(defn run-test
  ([] (run-test #"^datoteka.tests.*"))
  ([o]
   (repl/refresh)
   (cond
     (instance? java.util.regex.Pattern o)
     (test/run-all-tests o)

     (symbol? o)
     (if-let [sns (namespace o)]
       (do (require (symbol sns))
           (test/test-vars [(resolve o)]))
       (test/test-ns o)))))

(defn -main
  [& args]
  (require 'datoteka.tests.test-core)
  (let [{:keys [fail]} (test/run-all-tests #"^datoteka.tests.*")]
    (if (pos? fail)
      (System/exit fail)
      (System/exit 0))))
