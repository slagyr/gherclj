(ns gherclj.frameworks.table-compile
  "Compile checks for table steps. Generates a spec file for the fixture step
   \"the party:\" (a column table) or \"the door:\" (a row table), writes it
   into a fresh temp directory beside a helper that takes the table, and runs
   the language's own toolchain over it. Each check
   runs only when its toolchain is on the PATH. The checks are tagged :slow:
   `bb spec` skips them, `bb spec-slow` and `bb test-all` run them."
  (:require [clojure.java.io :as io]
            [clojure.java.shell :as shell]
            [clojure.string :as str]
            [gherclj.core :as core]
            [gherclj.generator :as gen]
            [gherclj.sample.table-render-steps]
            [speclj.core :refer [pending should-fail should=]]))

(def party-ir
  "A feature with one table step; its cells hold quotes and a backslash."
  {:source "party.feature"
   :feature "Party"
   :scenarios [{:scenario "Who is here"
                :steps [{:type :given :text "the party:" :line 3
                         :table {:headers ["name" "says"]
                                 :rows [["Finn" "say \"hi\""]
                                        ["Jake" "C:\\dungeon"]]
                                 :header-line 4
                                 :row-lines [5 6]}}]}]})

(def door-ir
  "A feature with one row table step; its values hold quotes and a backslash."
  {:source "door.feature"
   :feature "Door"
   :scenarios [{:scenario "Who is at the door"
                :steps [{:type :given :text "the door:" :line 3
                         :table {:headers ["heroes" "Finn, Sola"]
                                 :rows [["says" "say \"hi\" at C:\\door"]]
                                 :header-line 4
                                 :row-lines [5]}}]}]})

(defn on-path?
  "True when an executable named cmd is in a directory on the PATH."
  [cmd]
  (let [dirs (str/split (or (System/getenv "PATH") "")
                        (re-pattern (java.util.regex.Pattern/quote java.io.File/pathSeparator)))]
    (boolean (some #(.canExecute (io/file % cmd)) (remove str/blank? dirs)))))

(defn generate
  "Generate the party spec (or, given :ir door-ir, the door spec) for
   framework. The fixture's steps are routed through a namespace of their own
   for each framework and feature, so imports for one check reach neither the
   fixture nor another check."
  [framework & {:keys [imports config ir] :or {ir party-ir}}]
  (let [ns-sym (symbol (str "gherclj.table-compile." (namespace framework) "."
                            (str/lower-case (:feature ir))))
        steps (mapv #(assoc % :ns ns-sym) (core/steps-in-ns 'gherclj.sample.table-render-steps))]
    (doseq [import imports
            :when (not (some #{import} (core/helper-imports-in-ns ns-sym)))]
      (core/register-helper-import! ns-sym import))
    (gen/generate-spec (merge {:framework framework :step-namespaces [] :extra-steps steps} config)
                       ir)))

(defn- delete-tree [dir]
  (doseq [file (reverse (file-seq dir))]
    (.delete file)))

(defn run-in
  "Write files (relative path -> content) into a fresh temp directory, run
   cmd there, delete the directory, and return the shell result."
  [files cmd]
  (let [dir (.toFile (java.nio.file.Files/createTempDirectory
                       "gherclj-table-compile"
                       (into-array java.nio.file.attribute.FileAttribute [])))]
    (try
      (doseq [[path content] files]
        (io/make-parents (io/file dir path))
        (spit (io/file dir path) content))
      (apply shell/sh (concat cmd [:dir (str dir)
                                   :env (merge (into {} (System/getenv))
                                               {"DOTNET_CLI_TELEMETRY_OPTOUT" "1"
                                                "DOTNET_NOLOGO" "1"
                                                "DOTNET_SKIP_FIRST_TIME_EXPERIENCE" "1"})]))
      (finally
        (delete-tree dir)))))

(defn should-succeed
  "Assert the toolchain exited 0; on failure, show its output."
  [{:keys [exit out err]}]
  (if (zero? exit)
    (should= 0 exit)
    (should-fail (str "exit " exit "\n" out err))))

(defmacro when-toolchain
  "Run body when tool is on the PATH; otherwise mark the example pending,
   saying which tool is missing."
  [tool & body]
  `(if (on-path? ~tool)
     (do ~@body)
     (pending (str ~tool " is not on the PATH, so this compile check is skipped"))))
