;; mutation-tested: 2026-03-25
(ns gherclj.pipeline
  (:refer-clojure :exclude [run!])
  (:require [clojure.java.io :as io]
            [clojure.pprint :as pprint]
            [clojure.string :as str]
            [clojure.edn :as edn]
            [gherclj.parser :as parser]
            [gherclj.generator :as gen]
            [gherclj.discovery :as discovery]))

(defn- ensure-framework-loaded!
  "Load the framework namespace for the given framework keyword.
   The keyword is expected to be language-namespaced (e.g. :clojure/speclj,
   :ruby/rspec); the corresponding namespace is gherclj.frameworks.<lang>.<name>."
  [framework]
  (let [lang (namespace framework)
        nm   (name framework)
        fw-ns (if lang
                (symbol (str "gherclj.frameworks." lang "." nm))
                (symbol (str "gherclj.frameworks." nm)))]
    (require fw-ns)))

(defn- scan-namespaces
  "Scan directories for .clj files and derive namespace symbols."
  [dirs]
  (->> dirs
       (mapcat (fn [dir]
                 (let [root (io/file dir)]
                   (when (.exists root)
                     (->> (file-seq root)
                          (filter #(str/ends-with? (.getName %) ".clj"))
                          (map (fn [f]
                                 (let [rel (.relativize (.toPath root) (.toPath f))]
                                   (-> (str rel)
                                       (str/replace #"\.clj$" "")
                                       (str/replace "/" ".")
                                       (str/replace "_" "-")
                                       symbol)))))))))
        vec))

(defn- classpath-roots
  "Return classpath directory entries used for namespace glob resolution."
  []
  (let [classpath (or (System/getProperty "java.class.path") "")
        path-separator (re-pattern (java.util.regex.Pattern/quote (System/getProperty "path.separator")))]
    (or (seq (->> (str/split classpath path-separator)
                  (remove str/blank?)
                  (map io/file)
                  (filter #(.isDirectory %))
                  (map str)
                  distinct
                  vec))
        ["src"])))

(defn load-step-namespaces!
  "Resolve glob patterns and require all step namespaces."
  [step-namespaces]
  (let [has-globs? (some string? step-namespaces)
        resolved (if has-globs?
                   (let [available (scan-namespaces (classpath-roots))]
                      (discovery/resolve-step-namespaces step-namespaces available))
                   (vec step-namespaces))]
    (doseq [ns-sym resolved]
      (require ns-sym))
    resolved))

(defn- source->edn-filename [source]
  (str/replace source #"\.feature$" ".edn"))

(defn- pascal-base
  "PascalCase the basename of a path, preserving any leading directories.
   E.g. \"sub/airlock_exit\" -> \"sub/AirlockExit\"."
  [path]
  (let [parts  (str/split path #"/")
        dir    (when (> (count parts) 1) (str/join "/" (butlast parts)))
        base   (last parts)
        pascal (->> (str/split base #"[_-]")
                    (map #(if (seq %) (str (str/upper-case (subs % 0 1)) (subs % 1)) ""))
                    (apply str))]
    (if dir (str dir "/" pascal) pascal)))

(defn- source->spec-filename [source framework]
  (let [bare (str/replace source #"\.(feature|edn)$" "")]
    (case framework
      :clojure/test         (str bare "_test.clj")
      :bash/testing         (str bare "_test.sh")
      :javascript/node-test (str bare "_test.js")
      :ruby/rspec           (str bare "_spec.rb")
      :python/pytest        (str bare "_test.py")
      :go/testing           (str bare "_test.go")
      :typescript/node-test (str bare "_test.ts")
      :rust/rustc-test      (str bare "_test.rs")
      :csharp/xunit         (str bare "_test.cs")
      :java/junit5          (str "airlock/" (pascal-base bare) "Test.java")
      (str bare "_spec.clj"))))

(defn- write-edn [path data]
  (spit path (with-out-str (pprint/pprint data))))

(defn- log [verbose & args]
  (when verbose (apply println args)))

(defn normalize-path [path]
  (-> path
      (str/replace "\\" "/")
      (str/replace #"^\./" "")))

(defn feature-root-entries [{:keys [features-dirs features-dir root-path]}]
  (let [roots (or features-dirs
                  (some-> features-dir vector)
                  ["features"])
        root-path (or root-path ".")]
    (mapv (fn [root]
            (let [normalized-root (normalize-path root)]
              {:root normalized-root
               :path (if (.isAbsolute (io/file root))
                       root
                       (str (io/file root-path root)))}))
          roots)))

(defn qualify-source [root-entries root relative-source]
  (let [relative-source (normalize-path relative-source)]
    (if (= 1 (count root-entries))
      relative-source
      (str root "/" relative-source))))

(defn- emit-spec-for-ir!
  [config ir source-label]
  (let [{:keys [output-dir framework verbose]} config
        out-name (source->spec-filename (:source ir) framework)
        out-path (str output-dir "/" out-name)
        spec-str (gen/generate-spec config ir)
        out-file (io/file out-path)]
    (io/make-parents out-file)
    (if spec-str
      (do
        (log verbose (str "Generating " out-path " from " source-label))
        (spit out-path spec-str)
        (log verbose (str "  " (count (:scenarios ir)) " scenarios generated")))
      (.delete out-file))))

(defn- scenario-title [trimmed]
  (cond
    (str/starts-with? trimmed "Scenario:") (str/trim (subs trimmed 9))
    (str/starts-with? trimmed "Scenario Outline:") (str/trim (subs trimmed 17))
    :else nil))

(defn- scenario-ranges [feature-file]
  (let [lines (str/split-lines (slurp feature-file))
        count-lines (count lines)
        {:keys [starts]} (reduce (fn [{:keys [in-doc-string starts]} [idx line]]
                                  (let [line-number (inc idx)
                                        trimmed (str/trim line)]
                                    (cond
                                      (= "\"\"\"" trimmed)
                                      {:in-doc-string (not in-doc-string)
                                       :starts starts}

                                      in-doc-string
                                      {:in-doc-string in-doc-string
                                       :starts starts}

                                      :else
                                      {:in-doc-string in-doc-string
                                       :starts (if-let [title (scenario-title trimmed)]
                                                 (conj starts {:scenario title
                                                               :start-line line-number})
                                                 starts)})))
                                {:in-doc-string false :starts []}
                                (map-indexed vector lines))]
    (mapv (fn [idx {:keys [scenario start-line]}]
            (let [next-start (:start-line (nth starts (inc idx) nil))]
              {:scenario scenario
               :start-line start-line
               :end-line (or (some-> next-start dec) count-lines)}))
          (range (count starts))
          starts)))

(defn- prefixed-selector-candidate [root-entries source]
  (let [normalized-source (normalize-path source)]
    (some (fn [{:keys [root path] :as entry}]
            (let [prefix (str root "/")]
              (when (str/starts-with? normalized-source prefix)
                (let [relative (subs normalized-source (count prefix))
                      feature-file (io/file path relative)]
                  (when (.exists feature-file)
                    {:entry entry
                     :relative relative
                     :qualified (qualify-source root-entries root relative)
                     :file feature-file})))))
          root-entries)))

(defn- bare-selector-candidates [root-entries source]
  (let [relative (normalize-path source)]
    (->> root-entries
         (keep (fn [{:keys [root path] :as entry}]
                 (let [feature-file (io/file path relative)]
                   (when (.exists feature-file)
                     {:entry entry
                      :relative relative
                      :qualified (qualify-source root-entries root relative)
                      :file feature-file}))))
         vec)))

(defn- selector-candidates [root-entries source]
  (if-let [prefixed (prefixed-selector-candidate root-entries source)]
    [prefixed]
    (bare-selector-candidates root-entries source)))

(defn- resolve-selector! [root-entries source]
  (let [candidates (selector-candidates root-entries source)]
    (cond
      (empty? candidates)
      (throw (ex-info (str "Feature file not found: " source)
                      {:source source}))

      (= 1 (count candidates))
      (first candidates)

      :else
      (throw (ex-info (str "Ambiguous selector: " source "\n"
                           (str/join "\n" (map :qualified candidates))
                           "\nQualify with the root path")
                      {:source source
                       :candidates (mapv :qualified candidates)})))))

(defn- selected-scenario-name [root-entries {:keys [source line]}]
  (let [{:keys [qualified file]} (resolve-selector! root-entries source)
        scenario (when (.exists file)
                    (->> (scenario-ranges file)
                          (some (fn [{:keys [scenario start-line end-line]}]
                                  (when (<= start-line line end-line)
                                    scenario)))))]
    (when-not scenario
      (throw (ex-info (str "No scenario found for location " source ":" line)
                      {:source source :line line})))
    {:source qualified
     :scenario scenario}))

(defn- selected-scenarios-by-source [root-entries locations]
  (reduce (fn [acc {:keys [source line] :as location}]
            (if line
              (let [{:keys [source scenario]} (selected-scenario-name root-entries location)]
                (if (= :all (get acc source))
                  acc
                  (update acc source (fnil conj #{}) scenario)))
              (let [{:keys [qualified]} (resolve-selector! root-entries source)]
                (assoc acc qualified :all))))
          {}
          locations))

(defn- filter-ir-by-locations [ir selected]
  (let [entry (get selected (:source ir))]
    (cond
      (= :all entry) ir
      (set? entry)
      (update ir :scenarios
              (fn [scenarios]
                (->> scenarios
                     (filter #(contains? entry (:scenario %)))
                     vec)))
      :else (assoc ir :scenarios []))))

(defn- check-tables!
  "Check every declared table step across the IRs before any spec is written.
   Throws with every problem found, so one run reports them all."
  [config irs]
  (let [problems (vec (mapcat #(gen/table-problems config %) irs))]
    (when (seq problems)
      (throw (ex-info (str (str/join "\n" problems) "\n\n"
                           (count problems) " table problem" (when (> (count problems) 1) "s")
                           "; no specs were generated.")
                      {:gherclj/table-problems problems})))))

(defn parse!
  "Parse .feature files into .edn IR files.

   Config keys:
     :features-dirs - directories containing .feature files
      :edn-dir      - directory to write .edn IR files (default: target/gherclj/edn)
      :verbose      - when truthy, print progress to stdout"
  [config]
  (let [{:keys [edn-dir verbose]
          :or {edn-dir "target/gherclj/edn"}} config
        features (parser/parse-features-dir (feature-root-entries config))]
    (doseq [ir features]
      (let [edn-name (source->edn-filename (:source ir))
            edn-path (str edn-dir "/" edn-name)]
        (io/make-parents (io/file edn-path))
        (log verbose (str "Parsing " (:source ir) " -> " edn-path))
        (write-edn edn-path ir)
        (log verbose (str "  " (count (:scenarios ir)) " scenarios parsed"))))))

(defn generate!
  "Generate spec files from .edn IR files.

   Config keys:
      :edn-dir         - directory containing .edn IR files (default: target/gherclj/edn)
      :output-dir      - directory to write generated specs (default: target/gherclj/generated)
      :step-namespaces - vector of namespace symbols containing step definitions
      :framework  - :clojure/speclj or :clojure/test"
  [config]
  (let [{:keys [edn-dir output-dir step-namespaces framework verbose locations]
           :or {edn-dir "target/gherclj/edn"
                output-dir "target/gherclj/generated"}} config
         root-entries (feature-root-entries config)]
    (ensure-framework-loaded! framework)
    (let [resolved-steps (load-step-namespaces! step-namespaces)
          config (assoc config :step-namespaces resolved-steps)
          selected-scenarios (when (seq locations)
                               (selected-scenarios-by-source root-entries locations))
          edn-files (->> (file-seq (io/file edn-dir))
                         (filter #(str/ends-with? (.getName %) ".edn"))
                         (sort-by #(str (.toPath %))))
          irs (mapv (fn [f]
                      (let [parsed-ir (edn/read-string (slurp f))]
                        [f (if selected-scenarios
                             (filter-ir-by-locations parsed-ir selected-scenarios)
                             parsed-ir)]))
                    edn-files)]
      (check-tables! config (map second irs))
      (doseq [[f ir] irs]
        (emit-spec-for-ir! config ir (.getName f))))))

(defn- spec-filename-suffix
  "The tail `source->spec-filename` gives every file for this framework.
   Used to sweep only this framework's generated files — a tree can hold
   another framework's output alongside (`_spec.clj` next to `_test.clj`)."
  [framework]
  (case framework
    :clojure/test         "_test.clj"
    :bash/testing         "_test.sh"
    :javascript/node-test "_test.js"
    :ruby/rspec           "_spec.rb"
    :python/pytest        "_test.py"
    :go/testing           "_test.go"
    :typescript/node-test "_test.ts"
    :rust/rustc-test      "_test.rs"
    :csharp/xunit         "_test.cs"
    :java/junit5          "Test.java"
    "_spec.clj"))

(defn- sweep-orphaned-specs!
  "Delete generated specs no parsed feature accounts for. Runners execute
   whatever sits in :output-dir, so a deleted or renamed .feature would
   otherwise keep running from its leftover spec forever."
  [config features]
  (let [{:keys [output-dir framework verbose]
         :or   {output-dir "target/gherclj/generated"}} config
        suffix   (spec-filename-suffix framework)
        expected (set (map (fn [ir]
                             (.getPath (io/file (str output-dir "/" (source->spec-filename (:source ir) framework)))))
                           features))
        dir      (io/file output-dir)]
    (when (.exists dir)
      (doseq [f (file-seq dir)
              :when (and (.isFile f)
                         (str/ends-with? (.getName f) suffix)
                         (not (contains? expected (.getPath f))))]
        (log verbose (str "Removing orphaned " (.getPath f)))
        (.delete f)))))

(defn run!
  "Run the full pipeline: parse .feature -> .edn -> generated specs.

   Config keys:
     :features-dirs   - directories containing .feature files
      :edn-dir         - directory to write .edn IR files (default: target/gherclj/edn)
      :output-dir      - directory to write generated specs (default: target/gherclj/generated)
      :step-namespaces - vector of namespace symbols containing step definitions
      :framework  - :clojure/speclj or :clojure/test"
  [config]
  (let [{:keys [edn-dir step-namespaces framework verbose locations ir-edn]
          :or {edn-dir "target/gherclj/edn"}} config
         root-entries (feature-root-entries config)
         features (parser/parse-features-dir root-entries)]
     (ensure-framework-loaded! framework)
     (let [resolved-steps (load-step-namespaces! step-namespaces)
           config (assoc config :step-namespaces resolved-steps)
           selected-scenarios (when (seq locations)
                                (selected-scenarios-by-source root-entries locations))
           irs (mapv (fn [parsed-ir]
                       (if selected-scenarios
                         (filter-ir-by-locations parsed-ir selected-scenarios)
                         parsed-ir))
                     features)]
       (check-tables! config irs)
       (doseq [ir irs]
         (when ir-edn
           (let [edn-name (source->edn-filename (:source ir))
                 edn-path (str edn-dir "/" edn-name)]
             (io/make-parents (io/file edn-path))
             (log verbose (str "Parsing " (:source ir) " -> " edn-path))
             (write-edn edn-path ir)
             (log verbose (str "  " (count (:scenarios ir)) " scenarios parsed"))))
         (emit-spec-for-ir! config ir (:source ir)))
       (sweep-orphaned-specs! config features))))
