(ns gherclj.columns
  "Table steps declare the words their table takes: one `column` per word
   across the top, or one `row` per word down the side. A step may instead
   declare that it takes a `doc-string`. This namespace builds those
   declarations and checks a feature step against them. Pure data in,
   problems out: no step registry, no files."
  (:require [clojure.string :as str]))

;; --- Declaring ---

(defn- parse-options [kind col-name options]
  (loop [opts options
         result {:required false}]
    (if-let [opt (first opts)]
      (case opt
        :required (recur (rest opts) (assoc result :required true))
        :int (recur (rest opts) (assoc result :type :int))
        :one-of (let [values (second opts)]
                  (when-not (and (vector? values) (every? string? values))
                    (throw (IllegalArgumentException.
                             (str kind " " (pr-str col-name) ": :one-of takes a vector of strings"))))
                  (recur (nnext opts) (assoc result :values values)))
        (throw (IllegalArgumentException.
                 (str kind " " (pr-str col-name) ": unknown option " (pr-str opt)))))
      result)))

(defn column
  "Declare one word across the top of a step's table: a name, a description
   for the catalog, then any of :required, :int and :one-of [\"a\" \"b\"].

   (column \"does\" \"what is done\" :required :one-of [\"moves\" \"attacks\"])"
  [col-name description & options]
  (merge {:name col-name :description description}
         (parse-options "column" col-name options)))

(defn row
  "Declare one word down the side of a step's table: each line of the table
   is a word and its value. Takes the same options as `column`.

   (row \"telling\" \"how it is told\" :one-of [\"full\" \"streamlined\"])"
  [row-name description & options]
  (merge {:name row-name :description description ::row true}
         (parse-options "row" row-name options)))

(defn doc-string
  "Declare that a step takes a doc-string, with a description for the catalog.

   (doc-string \"the hero's words\")"
  [description]
  {::doc-string description})

(defn- column? [x]
  (and (map? x) (string? (:name x)) (contains? x :description)))

(defn- doc-string? [x]
  (and (map? x) (contains? x ::doc-string)))

(defn- flatten-declarations [items]
  (vec (mapcat (fn [item]
                 (cond
                   (or (column? item) (doc-string? item)) [item]
                   (sequential? item) (flatten-declarations item)
                   :else (throw (IllegalArgumentException.
                                  (str "not a column, row or doc-string: " (pr-str item))))))
               items)))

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

(defn declarations
  "Columns, rows, doc-strings and groups of them (vectors, as from a shared
   `def`) to a step's declaration: {:columns [...] :rows [...] :doc-string
   description}, each in declaration order, empty or nil when absent.
   A step declares columns, rows or a doc-string, never more than one of
   them; anything else throws."
  [items]
  (let [flat (flatten-declarations items)
        doc-strings (keep ::doc-string flat)
        rows (filterv ::row (remove doc-string? flat))
        cols (filterv #(not (::row %)) (remove doc-string? flat))
        kinds (cond-> []
                (seq cols) (conj "columns")
                (seq rows) (conj "rows")
                (seq doc-strings) (conj "a doc-string"))]
    (when (> (count kinds) 1)
      (throw (IllegalArgumentException.
               (str "a step declares " (str/join " or " kinds) ", not both"))))
    (when (> (count doc-strings) 1)
      (throw (IllegalArgumentException. "a step declares one doc-string, not several")))
    {:columns cols
     :rows (mapv #(dissoc % ::row) rows)
     :doc-string (first doc-strings)}))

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

(defn- declared-names
  ([columns] (declared-names "columns" columns))
  ([kinds declared]
   (str "Declared " kinds ": " (str/join ", " (map :name declared)))))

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

(defn- cell-problems [kind {:keys [name required type values]} phrase cell line]
  (let [blank? (str/blank? cell)]
    (cond
      (and blank? required)
      [{:line line :at :row
        :message (str "empty cell in required " kind " " (quoted name) " for " (quoted phrase))}]

      blank?
      []

      :else
      (concat
        (when (and values (not (some #{cell} values)))
          [{:line line :at :row
            :message (str (quoted cell) " is not allowed in " kind " " (quoted name)
                          " for " (quoted phrase))
            :detail (str "Allowed: " (str/join ", " values))}])
        (when (and (= :int type) (not (whole-number? cell)))
          [{:line line :at :row
            :message (str (quoted cell) " in " kind " " (quoted name)
                          " is not a whole number for " (quoted phrase))}])))))

(defn- row-problems [columns phrase {:keys [headers rows row-lines]}]
  (let [by-name (into {} (map (juxt :name identity)) columns)]
    (apply concat
           (map-indexed
             (fn [idx row]
               (let [line (nth row-lines idx nil)]
                 (mapcat (fn [header cell]
                           (when-let [col (get by-name header)]
                             (cell-problems "column" col phrase cell line)))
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

(defn table-lines
  "A table's lines as written, header first, each [cells line-number]. A row
   table has no header, so its first line is a line like the others."
  [{:keys [headers rows header-line row-lines raw-cells]}]
  (map vector
       (or raw-cells (cons headers rows))
       (cons header-line (concat row-lines (repeat nil)))))

(defn row-pairs
  "A row table as [word value] pairs, in table order."
  [table]
  (mapv (fn [[[word value]]] [word (or value "")]) (table-lines table)))

(defn- row-line-problems [by-name declared-rows phrase seen [[word & values] line]]
  (let [row-def (get by-name word)]
    (cond
      (nil? row-def)
      [{:line line :at :row
        :message (str "unknown row " (quoted word) " for " (quoted phrase))
        :detail (declared-names "rows" declared-rows)}]

      (contains? seen word)
      [{:line line :at :row
        :message (str "row " (quoted word) " is given twice for " (quoted phrase)
                      " (first at line " (get seen word) ")")}]

      (not= 1 (count values))
      [{:line line :at :row
        :message (str "row " (quoted word) " has " (count values) " values, not one, for "
                      (quoted phrase))}]

      :else
      (cell-problems "row" row-def phrase (first values) line))))

(defn check-rows
  "Check a table given to a step that declares rows: each line is one
   declared word and one value, and no word appears twice. Returns problems
   as `check-table` does."
  [declared-rows phrase table]
  (let [by-name (into {} (map (juxt :name identity)) declared-rows)
        {:keys [problems seen]}
        (reduce (fn [{:keys [seen] :as acc} [[word] line :as table-line]]
                  (cond-> (update acc :problems into
                                  (row-line-problems by-name declared-rows phrase seen table-line))
                    (and (contains? by-name word) (not (contains? seen word)))
                    (assoc-in [:seen word] line)))
                {:problems [] :seen {}}
                (table-lines table))]
    (vec (concat problems
                 (for [{:keys [name required]} declared-rows
                       :when (and required (not (contains? seen name)))]
                   {:line (:header-line table) :at :table
                    :message (str "missing required row " (quoted name) " for " (quoted phrase))})))))

(defn- table-step-problems
  "A step that declares columns or rows: it takes a table and no doc-string."
  [kinds declared check phrase {:keys [line table doc-string doc-string-line]}]
  (concat
    (when doc-string
      [{:line (or doc-string-line line) :at :doc-string
        :message (str (quoted phrase) " takes a table, not a doc-string")}])
    (cond
      table (check table)
      (not doc-string) [{:line line :at :step
                         :message (str (quoted phrase) " takes a table")
                         :detail (declared-names kinds declared)}])))

(defn- doc-string-step-problems
  "A step that declares a doc-string: it takes one and no table."
  [description phrase {:keys [line table doc-string]}]
  (cond
    table
    [{:line (or (:header-line table) line) :at :table
      :message (str (quoted phrase) " takes a doc-string, not a table")}]

    (nil? doc-string)
    [{:line line :at :step
      :message (str (quoted phrase) " takes a doc-string")
      :detail (str "Declared doc-string: " description)}]))

(defn check-step
  "Check a step node (with its optional :table or :doc-string) against what
   its step declares: {:columns [...] :rows [...] :doc-string description}.
   Returns problems as `check-table` does; :at may also be :table or
   :doc-string. A step that declares nothing is not checked."
  [{:keys [columns rows doc-string]} phrase node]
  (vec
    (cond
      (seq columns)
      (table-step-problems "columns" columns #(check-table columns phrase (assoc node :table %))
                           phrase node)

      (seq rows)
      (table-step-problems "rows" rows #(check-rows rows phrase %) phrase node)

      doc-string
      (doc-string-step-problems doc-string phrase node))))

(defn format-problem
  "One problem as `source:line: message`, with any detail on the next line."
  [source {:keys [line message detail]}]
  (str source ":" line ": " message
       (when detail (str "\n  " detail))))
