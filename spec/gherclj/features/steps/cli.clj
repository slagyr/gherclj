(ns gherclj.features.steps.cli
  (:require [cheshire.core :as json]
            [gherclj.core :as g :refer [defgiven defwhen defthen helper!]]
             [gherclj.frameworks.clojure.speclj :as speclj-fw]
             [gherclj.main :as main]
             [gherclj.config :as config]
             [clojure.edn :as edn]
             [clojure.java.io :as io]
            [clojure.java.shell :as shell]
            [clojure.string :as str]
            [gherclj.framework :as fw]))

(helper! gherclj.features.steps.cli)

(defn cli-config-file! [doc-string]
  (g/assoc! :cli-config (edn/read-string doc-string)))

(defn generated-specs-dir! [dir]
  (g/assoc! :generated-specs-dir dir))

(defn- pipeline-base-dir []
  (let [pipeline-dir (g/get :pipeline-dir)]
    (when pipeline-dir
      (if (g/get :features-dirs)
        pipeline-dir
        (some-> pipeline-dir io/file .getParent)))))

(defn- absolute-path? [path]
  (.isAbsolute (io/file path)))

(defn- absolutize-under [base-dir path]
  (if (or (nil? path) (absolute-path? path))
    path
    (str (io/file base-dir path))))

(defn- rewrite-sandbox-path-options [args]
  (if-let [base-dir (pipeline-base-dir)]
    (loop [remaining args
           rewritten []
           seen #{}]
      (if-let [token (when-not (= "--" (first remaining)) (first remaining))]
        (if (#{"-f" "--features-dir" "-e" "--edn-dir" "-o" "--output-dir"} token)
          (let [value (second remaining)
                 path (case token
                        ("-f" "--features-dir") value
                        ("-e" "--edn-dir") (absolutize-under base-dir value)
                        ("-o" "--output-dir") (absolutize-under base-dir value))]
             (recur (nnext remaining)
                    (conj rewritten token path)
                    (conj seen token)))
          (recur (next remaining) (conj rewritten token) seen))
        (let [missing-features? (not (or (contains? seen "-f") (contains? seen "--features-dir")))
              missing-edn? (not (or (contains? seen "-e") (contains? seen "--edn-dir")))
              missing-output? (not (or (contains? seen "-o") (contains? seen "--output-dir")))]
          ;; Defaults go before any `--`: what follows it belongs to the runner.
          (-> (cond-> rewritten
                missing-features? (into ["-f" "features"])
                missing-edn? (into ["-e" (str (io/file base-dir "target/gherclj/edn"))])
                missing-output? (into ["-o" (str (io/file base-dir "target/gherclj/generated"))]))
              (into remaining)))))
    args))

(defn- with-sandbox-defaults [args]
  (rewrite-sandbox-path-options args))

(defn- run-process-captured!
  "Stands in for fw/run-process! while a scenario runs gherclj: the runner
   (node, tsx, …) writes to *out* and *err*, which the step captures,
   instead of straight to the terminal."
  [cmd]
  (let [{:keys [exit out err]} (apply shell/sh (map str cmd))]
    (print out)
    (flush)
    (binding [*out* *err*]
      (print err)
      (flush))
    exit))

(defn run-gherclj! [args]
  (let [arg-vec (mapv #(str/replace % #"\\\"" "\"") (str/split args #"\s+"))
        {:keys [options help errors]} (main/parse-args arg-vec)
        file-config (or (g/get :cli-config) {})
        run-args (with-sandbox-defaults arg-vec)
        sandbox-dir (pipeline-base-dir)
        previous-dir (System/getProperty "user.dir")]
    (try
      (when sandbox-dir
        (System/setProperty "user.dir" sandbox-dir))
      (let [merged (when-not (seq errors) (main/resolve-run-config file-config options))]
        (when-not (seq errors)
          (g/assoc! :loaded-config merged))
        (when (or help sandbox-dir (= :steps (:subcommand options)) (= :unused (:subcommand options)) (= :ambiguity (:subcommand options)) (= :match (:subcommand options)) (seq errors) (config/invalid? merged))
          (let [previous-framework g/*framework*
                stdout (java.io.StringWriter.)
                stderr (java.io.StringWriter.)
                exit-code (binding [*out* stdout *err* stderr]
                            (try
                              (with-redefs [config/raw-config (fn [& _] file-config)
                                            fw/run-process! run-process-captured!]
                                (main/run run-args))
                              (catch RuntimeException e
                                (binding [*out* *err*]
                                  (println (.getMessage e)))
                                1)
                              (finally
                                (g/set-framework! previous-framework))))]
            (g/assoc! :cli-output (str stdout)
                      :cli-error-output (str stderr)
                      :cli-exit-code exit-code))))
      (finally
        (System/setProperty "user.dir" previous-dir)))))

(defn run-speclj-with-framework-options! [opts]
  (g/assoc! :speclj-run-args
            (speclj-fw/run-args {:output-dir (g/get :generated-specs-dir)
                                 :framework-opts (edn/read-string opts)})))

(defn framework-should-receive [opts]
  (g/should= (edn/read-string opts) (:framework-opts (g/get :loaded-config))))

(defn speclj-should-receive-args [args]
  (g/should= (edn/read-string args) (g/get :speclj-run-args)))

(defn output-should-be-valid-edn []
  (g/assoc! :cli-edn-output (edn/read-string (g/get :cli-output ""))))

(defn output-should-be-valid-json []
  (g/assoc! :cli-json-output (json/parse-string (g/get :cli-output "") keyword)))

(defn output-should-span-multiple-lines []
  (g/should (>= (count (str/split-lines (g/get :cli-output ""))) 2)))

(defn- table->lookup [table]
  (into {} (map (fn [[field value]] [field value]) (:rows table))))

(defn- parse-expected-value [value]
  (cond
    (= "true" value) true
    (= "false" value) false
    (str/starts-with? value ":") (keyword (subs value 1))
    (re-matches #"^-?\d+$" value) (Long/parseLong value)
    :else value))

(defn- machine-output-step-matches? [step expected]
  (every? (fn [[field value]]
            (= (parse-expected-value value) (get step (keyword field))))
          expected))

(defn edn-output-should-include-step-with [table]
  (let [steps (:steps (or (g/get :cli-edn-output) (edn/read-string (g/get :cli-output ""))))]
    (g/should (some #(machine-output-step-matches? % (table->lookup table)) steps))))

(defn json-output-should-include-step-with [table]
  (let [steps (:steps (or (g/get :cli-json-output) (json/parse-string (g/get :cli-output "") keyword)))]
    (g/should (some #(machine-output-step-matches? % (table->lookup table)) steps))))

(defn every-step-entry-in-json-output-has-type [step-type]
  (let [steps (:steps (or (g/get :cli-json-output) (json/parse-string (g/get :cli-output "") keyword)))]
    (doseq [step steps]
      (g/should= step-type (:type step)))))

(defn- column-row [{:keys [name description required type values]}]
  {"name" name
   "description" description
   "required" (str (boolean required))
   "type" (if type (clojure.core/name type) "")
   "values" (str/join ", " values)})

(defn- step-declared-should-be [report phrase kind table]
  (let [step (first (filter #(= phrase (:phrase %)) (:steps report)))
        expected (mapv #(zipmap (:headers table) %) (:rows table))]
    (g/should-not-be-nil step)
    (g/should= expected (mapv column-row (get step kind)))))

(defn- edn-report []
  (or (g/get :cli-edn-output) (edn/read-string (g/get :cli-output ""))))

(defn- json-report []
  (or (g/get :cli-json-output) (json/parse-string (g/get :cli-output "") keyword)))

(defn edn-output-should-have-columns [phrase table]
  (step-declared-should-be (edn-report) phrase :columns table))

(defn json-output-should-have-columns [phrase table]
  (step-declared-should-be (json-report) phrase :columns table))

(defn edn-output-should-have-rows [phrase table]
  (step-declared-should-be (edn-report) phrase :rows table))

(defn json-output-should-have-rows [phrase table]
  (step-declared-should-be (json-report) phrase :rows table))

(defn- step-doc-string-should-be [report phrase text]
  (let [step (first (filter #(= phrase (:phrase %)) (:steps report)))]
    (g/should-not-be-nil step)
    (g/should= text (:doc-string step))))

(defn edn-output-should-have-doc-string [phrase text]
  (step-doc-string-should-be (edn-report) phrase text))

(defn json-output-should-have-doc-string [phrase text]
  (step-doc-string-should-be (json-report) phrase text))

(defn edn-report-should-include [table]
  (let [report (or (g/get :cli-edn-output) (edn/read-string (g/get :cli-output "")))]
    (doseq [[field value] (:rows table)]
      (g/should= (parse-expected-value value) (get report (keyword field))))))

(defn json-report-should-include [table]
  (let [report (or (g/get :cli-json-output) (json/parse-string (g/get :cli-output "") keyword))]
    (doseq [[field value] (:rows table)]
      (g/should= (parse-expected-value value) (get report (keyword field))))))

(defn unused-steps-list-should-contain-step-with-phrase [phrase]
  (let [report (or (g/get :cli-edn-output)
                   (g/get :cli-json-output)
                   (edn/read-string (g/get :cli-output "")))
        steps (:unused-steps report)]
    (g/should (some #(= phrase (:phrase %)) steps))))

(defn- unescape-quoted-text [text]
  (str/replace text #"\\\"" "\""))

(defn ambiguities-list-should-contain-entry-with-phrase [phrase]
  (let [report (or (g/get :cli-edn-output)
                   (g/get :cli-json-output)
                   (edn/read-string (g/get :cli-output "")))
        entries (:ambiguities report)
        expected (unescape-quoted-text phrase)]
    (g/should (some #(= expected (:phrase %)) entries))))

(defn matches-list-should-contain-entry-with-phrase [phrase]
  (let [report (or (g/get :cli-edn-output)
                   (g/get :cli-json-output)
                   (edn/read-string (g/get :cli-output "")))
        entries (:matches report)
        expected (unescape-quoted-text phrase)]
    (g/should (some #(= expected (:phrase %)) entries))))

(defn exit-code-should-be-zero []
  (g/should= 0 (or (g/get :cli-exit-code) 0)))

(defn exit-code-should-be-non-zero []
  (g/should (pos? (or (g/get :cli-exit-code) 0))))

(defn error-output-should-mention [text]
  (g/should-include text (g/get :cli-error-output "")))

(defn error-output-should-contain-lines [table]
  (let [output (g/get :cli-error-output "")]
    (doseq [line (concat (:headers table) (mapcat identity (:rows table)))]
      (g/should-include line output))))

(defn error-output-should-not-contain [text]
  (g/should-not (str/includes? (g/get :cli-error-output "") text)))

(defgiven "a config file:" cli/cli-config-file!
  "Stores EDN config in :cli-config state. NOT written to disk — used as file-config override when 'running gherclj with' executes.")

(defgiven "generated specs in {dir:string}" cli/generated-specs-dir!)

(defwhen "running gherclj with {args:string}" cli/run-gherclj!
  "Invokes main/run in a sandbox. Rewrites -f/-e/-o paths to be relative to the temp pipeline dir. Captures output to :cli-output when pipeline-base-dir exists or when the command is a subcommand or help call.")

(defwhen "speclj runs with framework options {opts:string}" cli/run-speclj-with-framework-options!)

(defthen "the framework should receive options {opts:string}" cli/framework-should-receive)

(defthen "speclj should receive args {args:string}" cli/speclj-should-receive-args)

(defthen "the output should be valid EDN" cli/output-should-be-valid-edn)

(defthen "the output should be valid JSON" cli/output-should-be-valid-json)

(defthen "the output should span multiple lines" cli/output-should-span-multiple-lines)

(defthen "the EDN output should include a step with:" cli/edn-output-should-include-step-with)

(defthen "the JSON output should include a step with:" cli/json-output-should-include-step-with)

(defthen "the EDN output for {phrase:string} should have columns:" cli/edn-output-should-have-columns
  "Finds the step entry whose :phrase is phrase and compares its :columns, in order, with the table. Cells: required is true/false; an empty type or values cell means none; values are comma-separated.")

(defthen "the JSON output for {phrase:string} should have columns:" cli/json-output-should-have-columns
  "As the EDN variant, against the JSON output.")

(defthen "the EDN output for {phrase:string} should have rows:" cli/edn-output-should-have-rows
  "Finds the step entry whose :phrase is phrase and compares its :rows, in order, with the table. Cells as for columns.")

(defthen "the JSON output for {phrase:string} should have rows:" cli/json-output-should-have-rows
  "As the EDN variant, against the JSON output.")

(defthen "the EDN output for {phrase:string} should have doc-string {text:string}" cli/edn-output-should-have-doc-string
  "Finds the step entry whose :phrase is phrase and compares its :doc-string description with text.")

(defthen "the JSON output for {phrase:string} should have doc-string {text:string}" cli/json-output-should-have-doc-string
  "As the EDN variant, against the JSON output.")

(defthen "every step entry in the JSON output has type {step-type:string}" cli/every-step-entry-in-json-output-has-type)

(defthen "the EDN report should include:" cli/edn-report-should-include)

(defthen "the JSON report should include:" cli/json-report-should-include)

(defthen "the :unused-steps list should contain a step with phrase {phrase:string}" cli/unused-steps-list-should-contain-step-with-phrase)

(defthen "the :ambiguities list should contain an entry with phrase {phrase:string}" cli/ambiguities-list-should-contain-entry-with-phrase)

(defthen "the :matches list should contain an entry with phrase {phrase:string}" cli/matches-list-should-contain-entry-with-phrase)

(defthen "the exit code should be zero" cli/exit-code-should-be-zero)

(defthen "the exit code should be non-zero" cli/exit-code-should-be-non-zero)

(defthen "the error output should mention {text:string}" cli/error-output-should-mention)
(defthen "the error output should contain lines:" cli/error-output-should-contain-lines
  "Each table cell (header row included) must appear somewhere in stderr.")
(defthen "the error output should not contain {text:string}" cli/error-output-should-not-contain)
