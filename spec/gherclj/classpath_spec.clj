(ns gherclj.classpath-spec
  "A project that depends on gherclj gets deps.edn :paths. gherclj's own
   specs, sample steps and feature steps must not be on it: their phrases
   would collide with the project's steps."
  (:require [clojure.edn :as edn]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [speclj.core :refer :all]))

(defn- ns-name-of [file]
  (second (re-find #"\(ns\s+([^\s()]+)" (slurp file))))

(defn- src-namespaces []
  (->> (file-seq (io/file "src"))
       (filter #(re-find #"\.cljc?$" (.getName %)))
       (keep ns-name-of)))

(describe "The classpath gherclj gives a project"

  (it "is gherclj's source and resources only"
    (should= ["src" "resources"] (:paths (edn/read-string (slurp "deps.edn")))))

  (it "holds no sample or feature step namespace under src"
    (let [names (src-namespaces)]
      (should (seq names))
      (should= [] (filter #(or (str/starts-with? % "gherclj.sample")
                               (str/starts-with? % "gherclj.features"))
                          names)))))
