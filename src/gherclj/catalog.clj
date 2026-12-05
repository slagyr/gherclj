;; mutation-tested: 2026-04-24
(ns gherclj.catalog
  (:refer-clojure :exclude [run!])
  (:require [cheshire.core :as json]
            [clojure.java.io :as io]
            [clojure.pprint :as pprint]
            [clojure.string :as str]
            [gherclj.columns :as columns]
            [gherclj.core :as core]
            [gherclj.pipeline :as pipeline]))

(def version (str/trim (slurp (io/resource "gherclj/VERSION"))))

(def ^:private ordered-types [[:given "Given:"]
                              [:when "When:"]
                              [:then "Then:"]])

(def ^:private ansi-reset "\u001b[0m")

(defn- ansi [code text]
  (str "\u001b[" code "m" text ansi-reset))

(defn- color-enabled? [{:keys [no-color]}]
  (not no-color))

(defn usage-message []
  (str "\nUsage:  gherclj steps [option]...\n\n"
       "List registered step definitions grouped by type.\n\n"
        "  -s, --step-namespaces NS          Step namespace (repeatable, supports globs)\n"
        "      --given                       Show Given steps\n"
        "      --when                        Show When steps\n"
        "      --then                        Show Then steps\n"
        "      --json                        Emit machine-readable JSON\n"
        "      --edn                         Emit machine-readable EDN\n"
        "      --no-color                    Disable ANSI color output\n"
        "  -h, --help                        Show usage\n"))

(defn- step-text [{:keys [template regex]}]
  (or template (some-> regex str)))

(defn- source-location [{:keys [file line]}]
  (str (.getName (io/file file)) ":" line))

(defn- style-header [text color?]
  (if color? (ansi "1;36" text) text))

(defn- style-location [text color?]
  (if color? (ansi "2;90" text) text))

(defn- style-doc [text color?]
  (if color? (ansi "3;33" text) text))

(def ^:private declared-indent "    ")

(defn- render-declared [heading declared]
  (when (seq declared)
    (str "\n  " heading
         (apply str (map #(str "\n" declared-indent %)
                         (columns/column-lines declared (- columns/line-width (count declared-indent))))))))

(def ^:private doc-string-label "  doc-string  ")

(defn- render-doc-string [description]
  (when description
    (let [indent (apply str (repeat (count doc-string-label) " "))
          [first-line & more] (columns/wrap-text description (- columns/line-width (count indent)))]
      (str "\n" doc-string-label first-line
           (apply str (map #(str "\n" indent %) more))))))

(def ^:private doc-indent "  ")

(defn- render-doc
  "A step's docstring under its phrase, wrapped at 80 counting its indent."
  [doc color?]
  (when doc
    (apply str (map #(str "\n" doc-indent (style-doc % color?))
                    (columns/wrap-text doc (- columns/line-width (count doc-indent)))))))

(defn- render-step [{:keys [doc] :as step} color?]
  (str (step-text step) "  " (style-location (str "(" (source-location step) ")") color?)
       (render-doc doc color?)
       (render-declared "columns" (:columns step))
       (render-declared "rows" (:rows step))
       (render-doc-string (:declared-doc-string step))))

(defn- type-filter [{:keys [given then] when-flag :when}]
  (let [selected (cond-> #{}
                   given (conj :given)
                   when-flag (conj :when)
                   then (conj :then))]
    (when (seq selected) selected)))

(defn- matches-keyword?
  "The keyword appears in the step's phrase, its docstring, or the name of
   a word its table declares: not in their descriptions, allowed values or
   a doc-string's description."
  [{:keys [doc] :as step} keyword]
  (let [needle (str/lower-case keyword)
        haystacks [(some-> step step-text str/lower-case)
                   (some-> doc str/lower-case)]]
    (boolean
      (or (some #(and % (str/includes? % needle)) haystacks)
          (columns/mentions? (:columns step) keyword)
          (columns/mentions? (:rows step) keyword)))))

(defn filter-steps [steps {:keys [keyword types]}]
  (->> steps
       (filter #(or (nil? types) (contains? types (:type %))))
       (filter #(or (nil? keyword) (matches-keyword? % keyword)))
       vec))

(defn- sort-steps [steps]
  (sort-by (juxt #(str (:ns %)) :line) steps))

(defn- step-phrase [{:keys [template regex]}]
  (or template (some-> regex .pattern)))

(defn- step-entry [{:keys [type helper-ref ns file line doc bindings] :as step}]
  {:type type
   :phrase (step-phrase step)
   :regex (not (contains? step :template))
   :helper-ref (str helper-ref)
   :ns ns
   :file file
   :line line
   :doc doc
   :bindings (mapv #(select-keys % [:name :type]) (or bindings []))
   :columns (columns/data (:columns step))
   :rows (columns/data (:rows step))
   :doc-string (:declared-doc-string step)})

(defn build-data [steps {:keys [keyword] :as config}]
  {:gherclj-version version
   :command "steps"
   :steps (->> (filter-steps steps {:keyword keyword :types (type-filter config)})
               sort-steps
               (mapv step-entry))})

(defn- json-step-entry [step]
  (-> step
      (assoc :type (name (:type step))
             :ns (str (:ns step)))))

(defn- json-ready [value]
  (cond
    (map? value) (into (array-map)
                       (for [k (sort-by name (keys value))]
                         [k (json-ready (get value k))]))
    (vector? value) (mapv json-ready value)
    :else value))

(defn render-json [data]
  (json/generate-string (json-ready (update data :steps #(mapv json-step-entry %))) {:pretty true}))

(defn render-edn [data]
  (with-out-str
    (pprint/pprint data)))

(defn render
  ([steps]
   (render steps {:color? true}))
  ([steps {:keys [color?] :or {color? true}}]
   (->> ordered-types
        (map (fn [[step-type header]]
               (let [group-lines (->> steps
                                      (filter #(= step-type (:type %)))
                                      (map #(render-step % color?)))]
                 (when (seq group-lines)
                   (str (style-header header color?) "\n" (str/join "\n" group-lines))))))
        (remove nil?)
        (str/join "\n\n"))))

(defn run! [config args]
  (let [step-namespaces (pipeline/load-step-namespaces! (:step-namespaces config))
        steps (core/collect-steps step-namespaces)
        config (assoc config :keyword (first args))
        filtered (filter-steps steps {:keyword (:keyword config)
                                      :types (type-filter config)})
        data (build-data steps config)]
    (println (cond
               (:json config) (render-json data)
               (:edn config) (render-edn data)
               :else (render filtered {:color? (color-enabled? config)})))))
