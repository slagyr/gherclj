(ns gherclj.columns
  "Table steps declare the words their table takes, one `column` per word.
   This namespace builds those declarations and checks a feature table
   against them. Pure data in, problems out: no step registry, no files."
  (:require [clojure.string :as str]))

;; --- Declaring ---

(defn- parse-options [col-name options]
  (loop [opts options
         result {:required false}]
    (if-let [opt (first opts)]
      (case opt
        :required (recur (rest opts) (assoc result :required true))
        :int (recur (rest opts) (assoc result :type :int))
        :one-of (let [values (second opts)]
                  (when-not (and (vector? values) (every? string? values))
                    (throw (IllegalArgumentException.
                             (str "column " (pr-str col-name) ": :one-of takes a vector of strings"))))
                  (recur (nnext opts) (assoc result :values values)))
        (throw (IllegalArgumentException.
                 (str "column " (pr-str col-name) ": unknown option " (pr-str opt)))))
      result)))

(defn column
  "Declare one word across the top of a step's table: a name, a description
   for the catalog, then any of :required, :int and :one-of [\"a\" \"b\"].

   (column \"does\" \"what is done\" :required :one-of [\"moves\" \"attacks\"])"
  [col-name description & options]
  (merge {:name col-name :description description}
         (parse-options col-name options)))

(defn- column? [x]
  (and (map? x) (string? (:name x)) (contains? x :description)))

(defn flatten-columns
  "Columns and groups of columns (vectors, as from a shared `def`) to a flat
   vector of columns, in declaration order."
  [items]
  (vec (mapcat (fn [item]
                 (cond
                   (column? item) [item]
                   (sequential? item) (flatten-columns item)
                   :else (throw (IllegalArgumentException.
                                  (str "not a column: " (pr-str item))))))
               items)))

;; --- Showing ---

(defn data
  "Columns as catalog data: every column carries name, description,
   required, type and values (nil when absent)."
  [columns]
  (mapv (fn [{:keys [name description required type values]}]
          {:name name :description description :required (boolean required)
           :type type :values values})
        columns))

(defn mentions?
  "True when keyword appears (case-insensitively) in a column's name,
   description or allowed values."
  [columns keyword]
  (let [needle (str/lower-case keyword)]
    (boolean
      (some (fn [{:keys [name description values]}]
              (some #(str/includes? (str/lower-case %) needle)
                    (concat [name (or description "")] values)))
            columns))))

(defn- pad [s width]
  (apply str s (repeat (- width (count s)) " ")))

(defn- label [{:keys [name required]}]
  (if required (str name " *") name))

(defn- allowed [{:keys [type values]}]
  (str/join "  " (cond-> []
                   (seq values) (conj (str/join " | " values))
                   (= :int type) (conj "whole number"))))

(defn column-lines
  "One aligned line per column: name (* when required), description, then
   the allowed values or `whole number`."
  [columns]
  (if (empty? columns)
    []
    (let [label-width (+ 2 (apply max (map (comp count label) columns)))
          desc-width (+ 2 (apply max (map (comp count str :description) columns)))]
      (mapv (fn [col]
              (str/trimr (str (pad (label col) label-width)
                              (pad (str (:description col)) desc-width)
                              (allowed col))))
            columns))))

;; --- Checking ---

(defn- quoted [s] (str "\"" s "\""))

(defn- declared-names [columns]
  (str "Declared columns: " (str/join ", " (map :name columns))))

(defn- header-problems [columns phrase {:keys [headers header-line]}]
  (let [declared (set (map :name columns))
        given (set headers)]
    (concat
      (for [header headers
            :when (not (contains? declared header))]
        {:line header-line :at :header
         :message (str "unknown column " (quoted header) " for " (quoted phrase))
         :detail (declared-names columns)})
      (for [{:keys [name required]} columns
            :when (and required (not (contains? given name)))]
        {:line header-line :at :header
         :message (str "missing required column " (quoted name) " for " (quoted phrase))}))))

(defn- whole-number? [s]
  (boolean (re-matches #"-?\d+" s)))

(defn- cell-problems [{:keys [name required type values]} phrase cell line]
  (let [blank? (str/blank? cell)]
    (cond
      (and blank? required)
      [{:line line :at :row
        :message (str "empty cell in required column " (quoted name) " for " (quoted phrase))}]

      blank?
      []

      :else
      (concat
        (when (and values (not (some #{cell} values)))
          [{:line line :at :row
            :message (str (quoted cell) " is not allowed in column " (quoted name)
                          " for " (quoted phrase))
            :detail (str "Allowed: " (str/join ", " values))}])
        (when (and (= :int type) (not (whole-number? cell)))
          [{:line line :at :row
            :message (str (quoted cell) " in column " (quoted name)
                          " is not a whole number for " (quoted phrase))}])))))

(defn- row-problems [columns phrase {:keys [headers rows row-lines]}]
  (let [by-name (into {} (map (juxt :name identity)) columns)]
    (apply concat
           (map-indexed
             (fn [idx row]
               (let [line (nth row-lines idx nil)]
                 (mapcat (fn [header cell]
                           (when-let [col (get by-name header)]
                             (cell-problems col phrase cell line)))
                         headers
                         (concat row (repeat "")))))
             rows))))

(defn check-table
  "Check a step node (with its optional :table) against declared columns.
   Returns a vector of problems, each {:line :at :message} plus an optional
   :detail. :at is :step, :header or :row. A step that declares no columns
   is not checked."
  [columns phrase {:keys [line table]}]
  (vec
    (cond
      (empty? columns)
      []

      (nil? table)
      [{:line line :at :step
        :message (str (quoted phrase) " takes a table")
        :detail (declared-names columns)}]

      (empty? (:rows table))
      (concat (header-problems columns phrase table)
              [{:line (:header-line table) :at :header
                :message (str "the table for " (quoted phrase) " has a header and no rows")}])

      :else
      (concat (header-problems columns phrase table)
              (row-problems columns phrase table)))))

(defn format-problem
  "One problem as `source:line: message`, with any detail on the next line."
  [source {:keys [line message detail]}]
  (str source ":" line ": " message
       (when detail (str "\n  " detail))))
