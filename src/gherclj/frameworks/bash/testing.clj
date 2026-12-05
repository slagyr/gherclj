(ns gherclj.frameworks.bash.testing
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [gherclj.core :as core]
            [gherclj.framework :as fw]))

(defonce scenario-setup-registry (atom {}))

(defmacro scenario-setup! [line]
  `(swap! scenario-setup-registry update '~(ns-name *ns*) gherclj.core/conj-once ~line))

(defn shell-string [s]
  (str "'" (str/replace (str s) #"'" "'\"'\"'") "'"))

(defn shell-literal [value]
  (cond
    (string? value) (shell-string value)
    (keyword? value) (shell-string (name value))
    (symbol? value) (shell-string (name value))
    (true? value) "true"
    (false? value) "false"
    (nil? value) "''"
    (integer? value) (str value)
    (float? value) (str value)
    :else (shell-string value)))

(def unit-separator
  "The ASCII unit separator, which splits the cells of a Bash table line.
   Unlike a tab, `read` does not treat it as whitespace, so empty cells survive."
  \u001f)

(defn- ansi-c-string
  "Render a string as a Bash $'...' word, escaping what $'...' interprets."
  [s]
  (str "$'" (str/escape s {\\ "\\\\", \' "\\'", \tab "\\t", \newline "\\n", unit-separator "\\x1f"}) "'"))

(defn- refuse-separators!
  "A cell holding the unit separator can't be told from the separator between
   cells, so refuse it, naming the feature line of the row that holds it."
  [source step-line {:keys [headers rows header-line row-lines]}]
  (doseq [[cells line] (map vector (cons headers rows) (cons header-line (concat row-lines (repeat nil))))]
    (when (some #(str/includes? (str %) (str unit-separator)) cells)
      (let [line (or line step-line)
            location (if line (str source ":" line) source)
            problem (str location ": a table cell holds \\x1f (the unit separator), which Bash cannot pass to a helper")]
        (throw (ex-info problem {:gherclj/table-problems [problem]}))))))

(defn bash-table
  "Render a step table as one $'...' argument: a line per row, the header
   first, cells separated by the unit separator (\\x1f)."
  [{:keys [headers rows]}]
  (ansi-c-string (str/join "\n" (map #(str/join unit-separator %) (cons headers rows)))))

(defn bash-row-table
  "Render a row table as one $'...' argument: a line per word, the word and
   its value separated by the unit separator (\\x1f)."
  [row-table]
  (ansi-c-string (str/join "\n" (map #(str/join unit-separator %) row-table))))

(defn- snake-case [s]
  (-> s
      (str/replace #"\." "_")
      (str/replace #"-" "_")))

(defn generate-step-call
  "Generate a Bash command line from a classified step. `source` names the
   feature file in the error for a table cell Bash cannot carry."
  ([step] (generate-step-call step "unknown"))
  ([{:keys [name args table row-table doc-string line]} source]
   (when table
     (refuse-separators! source line (cond-> table
                                       row-table (assoc :headers (first row-table)
                                                        :rows (vec (rest row-table))))))
   (let [words (cond-> (mapv shell-literal args)
                 table      (conj (if row-table (bash-row-table row-table) (bash-table table)))
                 doc-string (conj (shell-literal doc-string)))
         cmd (snake-case name)]
     (if (seq words)
       (str cmd " " (str/join " " words))
       cmd))))

(defmethod fw/render-step :bash/testing [config step]
  (generate-step-call step (or (:_source config) "unknown")))

(defn- source->spec-filename [source]
  (-> source
      (str/replace #"\.(feature|edn)$" "")
      (str "_test.sh")))

(defn- normalize-path [path]
  (str/replace path "\\" "/"))

(defn- relative-import [output-dir source import-val]
  (let [spec-path (-> (io/file output-dir (source->spec-filename source)) .getAbsoluteFile .toPath)
        spec-dir (.getParent spec-path)
        target-path (-> (io/file (str import-val)) .getAbsoluteFile .toPath)]
    (normalize-path (str (.relativize spec-dir target-path)))))

(defn- source-line [config source import-val]
  (str "source \"$SCRIPT_DIR/"
       (relative-import (:output-dir config "target/gherclj/generated") source import-val)
       "\""))

(defn- slugify [title]
  (-> title
      str/lower-case
      (str/replace #"[^a-z0-9]+" "_")
      (str/replace #"^_|_$" "")))

(defn- collect-scenario-setup [used-nses]
  (->> used-nses
       (mapcat #(get @scenario-setup-registry % []))
       distinct))

(defn- scenario-used-nses [scenario background]
  (into #{}
        (keep :ns)
        (concat (:steps background) (:steps scenario))))

(defmethod fw/generate-preamble :bash/testing
  [config source used-nses]
  (let [helper-imports (->> used-nses
                            (mapcat core/helper-imports-in-ns)
                            distinct
                            (map #(source-line config source %)))
        lines (concat ["#!/usr/bin/env bash"
                       (str "# generated from " source)
                       "set -uo pipefail"
                       "SCRIPT_DIR=\"$(cd \"$(dirname \"${BASH_SOURCE[0]}\")\" && pwd)\""]
                      helper-imports
                      [""
                       "failures=0"
                       ""
                       "run_test() {"
                       "  local name=\"$1\""
                       "  shift"
                       "  if \"$@\"; then"
                       "    printf 'ok - %s\\n' \"$name\""
                       "  else"
                       "    printf 'not ok - %s\\n' \"$name\" >&2"
                       "    failures=$((failures + 1))"
                       "  fi"
                       "}"])]
    (str/join "\n" lines)))

(defmethod fw/wrap-feature :bash/testing
  [_config _feature-name scenario-blocks]
  (str scenario-blocks "\nexit \"$failures\"\n"))

(defmethod fw/wrap-scenario :bash/testing
  [config scenario background]
  (let [used-nses (or (seq (:_used-nses config))
                      (scenario-used-nses scenario background)
                      #{})
        setup-lines (collect-scenario-setup used-nses)
        bg-calls (:rendered-steps background)
        step-calls (:rendered-steps scenario)
        body-lines (concat setup-lines bg-calls step-calls)
        fn-name (slugify (:scenario scenario))]
    (str fn-name "() {\n"
         (str/join "\n" (map #(str "  " %) body-lines)) "\n"
         "}\n\n"
         "run_test " (shell-string (:scenario scenario)) " " fn-name)))

(defmethod fw/wrap-pending :bash/testing
  [_config scenario _background]
  (str "printf 'skip - " (:scenario scenario) " # not yet implemented\\n'"))

(defmethod fw/run-specs :bash/testing
  [config]
  (let [output-dir (or (:output-dir config) "target/gherclj/generated")
        opts (or (:framework-opts config) [])
        test-files (->> (file-seq (io/file output-dir))
                        (filter #(.isFile %))
                        (filter #(str/ends-with? (.getName %) "_test.sh"))
                        (sort-by #(.getPath %))
                        (map str))]
    (doseq [test-file test-files]
      (let [exit (fw/run-process! (concat ["bash" test-file] opts))]
        (when-not (zero? exit)
          (throw (ex-info "bash test failed" {:exit exit :file test-file})))))
    0))
