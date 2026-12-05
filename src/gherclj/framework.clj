(ns gherclj.framework)

(defmulti generate-preamble
  "Generate the preamble string for a generated test file (namespace declaration, imports)."
  (fn [config & _] (:framework config)))

(defmulti wrap-feature
  "Wrap scenario blocks in a feature-level container."
  (fn [config & _] (:framework config)))

(defmulti wrap-scenario
  "Wrap step calls in a scenario-level form."
  (fn [config & _] (:framework config)))

(defmulti wrap-pending
  "Generate a pending/skipped scenario form."
  (fn [config & _] (:framework config)))

(defmulti render-step
  "Render a classified step as a framework-specific code string."
  (fn [config _step] (:framework config)))

(defmulti run-specs
  "Execute generated spec files."
  (fn [config] (:framework config)))

(defn table-arg
  "What a helper receives for a classified step's table: the table itself, or,
   for a step that declares rows, a map of word to value in table order. The
   dynamic languages render it with their own map literal."
  [{:keys [table row-table]}]
  (if row-table
    (apply array-map (mapcat identity row-table))
    table))

(defn run-process!
  "Run cmd (a seq of strings) with this process's stdin, stdout and stderr,
   wait for it, and return its exit code. Because the runner writes straight to
   the terminal, its output streams as it runs and it can choose color itself;
   when gherclj's own output is piped, so is the runner's. Throws IOException
   when the executable cannot be started."
  [cmd]
  (flush)
  (binding [*out* *err*] (flush))
  (-> (ProcessBuilder. ^java.util.List (mapv str cmd))
      (.inheritIO)
      (.start)
      (.waitFor)))
