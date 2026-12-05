;; mutation-tested: 2026-03-25
(ns gherclj.generator
  (:require [clojure.string :as str]
            [gherclj.columns :as columns]
            [gherclj.core :as core]
            [gherclj.framework :as fw]))

;; --- Step classification ---

(defn- with-row-table
  "A step that declares rows reads its table as [word value] pairs, kept as
   :row-table for the framework to render as a map. The cells as written
   (:raw-cells) never reach a helper."
  [{:keys [rows table] :as step}]
  (cond-> step
    (and (seq rows) table) (assoc :row-table (columns/row-pairs table))
    table (update :table dissoc :raw-cells)))

(defn classify-scenario
  "Classify all steps in a scenario against registered steps.
   Returns the scenario with each step augmented with classification data."
  [steps scenario]
  (update scenario :steps
          (fn [step-nodes]
            (mapv (fn [node]
                    (if-let [classified (core/classify-step steps (:text node))]
                      ;; Keep feature-file :line/:text/:table from the IR node.
                      ;; Step-definition location is preserved as :def-file/:def-line
                      ;; so it never masquerades as feature provenance.
                      (with-row-table
                        (merge (dissoc classified :line :file)
                               node
                               {:classified? true
                                :def-file (:file classified)
                                :def-line (:line classified)}))
                      (with-row-table (assoc node :classified? false))))
                  step-nodes))))

(defn- all-classified? [scenario]
  (every? :classified? (:steps scenario)))

;; --- Code generation ---

(defn ns->alias
  "Extract the last segment of a namespace symbol as an alias string."
  [ns-sym]
  (last (str/split (str ns-sym) #"\.")))

(defn call-step-renderer
  "Invoke a classified step's renderer with its args (plus optional table or
   doc-string appended) and return whatever the renderer produces — typically
   a Clojure form for Clojure targets, or a target-language string."
  [{:keys [renderer args table doc-string] :as step}]
  (let [all-args (cond-> (vec args)
                   table (conj (fw/table-arg step))
                   doc-string (conj doc-string))]
    (apply renderer all-args)))

(defn code->string
  "Stringify a step renderer's return value. Forms get pr-str'd; strings pass through."
  [result]
  (if (string? result) result (pr-str result)))

(defmethod fw/render-step :default [_config step]
  (code->string (call-step-renderer step)))

(defn- step-keyword-label [type]
  (case type
    :given "Given"
    :when  "When"
    :then  "Then"
    :and   "And"
    :but   "But"
    (str/capitalize (name type))))

(defn step-label
  "Human-readable Gherkin step label, e.g. \"Then the status is 200\"."
  [{:keys [type text]}]
  (str (step-keyword-label type) " " text))

(defn step-location
  "feature-path or feature-path:line for a step."
  [config {:keys [line]}]
  (let [source (or (:_source config) "unknown")]
    (if line (str source ":" line) source)))

(defn comment-prefix
  "Line-comment introducer for the active framework's target language."
  [framework]
  (case framework
    (:clojure/speclj :clojure/test) ";;"
    (:ruby/rspec :bash/testing :python/pytest) "#"
    ;; javascript, typescript, java, csharp, rust, go, default
    "//"))

(defn provenance-comment-lines
  "Comment lines annotating a step (and optional table rows) with feature location."
  [config step]
  (let [source (or (:_source config) "unknown")
        cmt (comment-prefix (:framework config))
        head (str cmt " " (step-label step) "  (" (step-location config step) ")")
        table (:table step)]
    (if-not table
      [head]
      (let [headers (:headers table)
            header-line (:header-line table)
            row-lines (:row-lines table)
            header-comment
            (when headers
              (str cmt "   | " (str/join " | " headers) " |"
                   (when header-line (str "  (" source ":" header-line ")"))))
            row-comments
            (map-indexed
              (fn [i row]
                (let [rl (get row-lines i)]
                  (str cmt "   | " (str/join " | " row) " |"
                       (when rl (str "  (" source ":" rl ")")))))
              (:rows table))]
        (into [head]
              (concat (when header-comment [header-comment])
                      row-comments))))))

(defn- clojure-framework? [framework]
  (contains? #{:clojure/speclj :clojure/test} framework))

(defn- wrap-with-step [config step call-str]
  (let [label (step-label step)
        source (or (:_source config) "unknown")
        line (:line step)]
    (str "(g/with-step* " (pr-str label) " " (pr-str source) " " (pr-str line)
         " (fn [] " call-str "))")))

(defn render-step-lines
  "Render a step as a sequence of code lines: provenance comments, then the call.
   Clojure frameworks wrap the call in g/with-step* for runtime failure context."
  [config step]
  (let [call (fw/render-step config step)
        call (if (clojure-framework? (:framework config))
               (wrap-with-step config step call)
               call)]
    (concat (provenance-comment-lines config step) [call])))

(defn- render-background [config background]
  (when background
    (assoc background :rendered-steps (->> (:steps background)
                                           (filter :classified?)
                                           (mapcat #(render-step-lines config %))
                                           vec))))

(defn- render-scenario [config scenario]
  (assoc scenario :rendered-steps (->> (:steps scenario)
                                       (mapcat #(render-step-lines config %))
                                       vec)))

(defn- merge-backgrounds
  "Feature Background steps, then Rule Background steps (Cucumber order)."
  [feature-bg rule-bg]
  (let [fsteps (or (:steps feature-bg) [])
        rsteps (or (:steps rule-bg) [])]
    (when (or (seq fsteps) (seq rsteps))
      {:steps (into (vec fsteps) rsteps)})))

(defn- effective-background
  "Background applied to a scenario: feature-level then that scenario's rule background."
  [feature-bg scenario]
  (merge-backgrounds feature-bg (:rule-background scenario)))

(defn- step-namespaces-used
  "Return the set of step namespace symbols that have at least one step
   matching a step in this feature's background, rule backgrounds, or scenarios."
  [feature-bg scenarios]
  (->> (concat (when feature-bg (:steps feature-bg))
               (mapcat (fn [sc]
                         (concat (get-in sc [:rule-background :steps])
                                 (:steps sc)))
                       scenarios))
       (keep :ns)
       (into #{})))

(defn- row-tables-used?
  "True when any step in this feature's background, rule backgrounds, or
   scenarios hands its helper a row table."
  [feature-bg scenarios]
  (boolean
    (some :row-table
          (concat (when feature-bg (:steps feature-bg))
                  (mapcat (fn [sc]
                            (concat (get-in sc [:rule-background :steps])
                                    (:steps sc)))
                          scenarios)))))

(defn source->ns-name
  "Convert a feature source path to a namespace name."
  [source suffix]
  (-> source
      (str/replace #"\.(feature|edn)$" "")
      (str/replace "/" ".")
      (str/replace "_" "-")
      (str suffix)))

;; --- Scenario selection ---

(defn- config-steps [{:keys [step-namespaces extra-steps]}]
  (into (core/collect-steps step-namespaces) extra-steps))

(defn- filter-scenarios
  "The scenarios the config's include/exclude tags select."
  [{:keys [exclude-tags include-tags]} scenarios]
  (cond->> scenarios
    (seq exclude-tags) (remove #(some (set exclude-tags) (:tags %)))
    (seq include-tags) (filter #(some (set include-tags) (:tags %)))))

;; --- Generation problems ---
;; Found before any spec is written: tables and doc-strings that do not fit
;; what their step declares, and steps that match more than one definition.

(defn- outline-location [{:keys [at line message] :as problem} example-line]
  (let [what (case at
               :row "table row"
               :header "table header"
               :table "table"
               :doc-string "doc-string"
               "step")
        where (str " (" what " at line " line ")")]
    (assoc problem
           :line example-line
           :message (if (str/ends-with? message ":")
                      (str (subs message 0 (dec (count message))) where ":")
                      (str message where)))))

(defn- definition-phrase [{:keys [template regex]}]
  (or template (str regex)))

(defn- ambiguity-problem
  "A step that matches more than one definition: its text, then each
   definition with its source file and line, as `gherclj ambiguity` shows
   them."
  [{:keys [text line]} matches]
  {:line line :at :step
   :message (str "\"" text "\" matches more than one step:")
   :detail (str/join "\n" (map (fn [{:keys [file] def-line :line :as step}]
                                 (str (definition-phrase step) "  ("
                                      (when file (.getName (java.io.File. ^String file))) ":" def-line ")"))
                               matches))})

(defn- step-problems [steps example-line node]
  (let [matches (vec (core/classify-all steps (:text node)))
        {:keys [columns rows declared-doc-string] :as step}
        (when (= 1 (count matches)) (first matches))]
    (cond->> (cond
               (> (count matches) 1)
               [(ambiguity-problem node matches)]

               (or (seq columns) (seq rows) declared-doc-string)
               (columns/check-step {:columns columns :rows rows :doc-string declared-doc-string}
                                   (definition-phrase step)
                                   node))
      example-line (map #(outline-location % example-line)))))

(defn generation-problems
  "Check the scenarios the config selects for problems that stop
   generation: a step that matches more than one definition, and a table or
   doc-string given to a step that declares columns, rows or a doc-string
   but does not fit. Returns formatted problems, `source:line: message`, in
   feature order. Steps that declare nothing are not checked; a step that
   matches nothing is left to generate as pending."
  [config {:keys [source scenarios background]}]
  (let [steps (config-steps config)
        selected (filter-scenarios config scenarios)
        bg-nodes (when (seq selected) (:steps background))]
    (->> (concat (mapcat #(step-problems steps nil %) bg-nodes)
                 (mapcat (fn [{:keys [example-line rule-background] :as sc}]
                           (concat (mapcat #(step-problems steps nil %) (:steps rule-background))
                                   (mapcat #(step-problems steps example-line %) (:steps sc))))
                         selected))
         (map #(columns/format-problem source %))
         distinct
         vec)))

;; --- Public generation ---

(defn generate-spec
  "Generate a complete spec file string from a config and feature IR."
  [config ir]
  (let [{:keys [source feature scenarios background]} ir
        steps (config-steps config)
        filtered (filter-scenarios config scenarios)
        classified-scenarios
        (mapv (fn [sc]
                (let [sc (classify-scenario steps sc)]
                  (if-let [rb (:rule-background sc)]
                    (assoc sc :rule-background (classify-scenario steps rb))
                    sc)))
              filtered)]
    (when (seq classified-scenarios)
      (let [classified-bg (when background (classify-scenario steps background))
            used-nses     (step-namespaces-used classified-bg classified-scenarios)
            row-tables?   (row-tables-used? classified-bg classified-scenarios)
            ;; Make used-nses and source available to all framework adapter
            ;; calls. Per-scenario setup registries (e.g. go.testing) look up
            ;; their declarations via :_used-nses; Java derives class names
            ;; from :_source since wrap-feature doesn't otherwise see it.
            ;; :_row-tables? tells the typed frameworks to import their map type.
            config        (cond-> (assoc config :_used-nses used-nses :_source source)
                            row-tables? (assoc :_row-tables? true))
            preamble      (fw/generate-preamble config source used-nses)
            scenario-blocks
            (->> classified-scenarios
                 (map (fn [scenario]
                        (let [eff-bg (render-background
                                       config
                                       (effective-background classified-bg scenario))]
                          (if (and (all-classified? scenario)
                                   (or (nil? (:rule-background scenario))
                                       (all-classified? (:rule-background scenario))))
                            (fw/wrap-scenario config (render-scenario config scenario) eff-bg)
                            (fw/wrap-pending config scenario eff-bg)))))
                 (str/join "\n\n"))]
        (str preamble "\n\n"
             (fw/wrap-feature config feature scenario-blocks))))))
