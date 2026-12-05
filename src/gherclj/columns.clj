(ns gherclj.columns
  "Table steps declare the words their table takes: one `column` per word
   across the top, or one `row` per word down the side. A step may instead
   declare that it takes a `doc-string`. This namespace builds those
   declarations and checks a feature step against them. Pure data in,
   problems out: no step registry, no files."
  (:require [clojure.string :as str]))

;; --- Declaring ---
;; A mistake in a declaration throws when the step namespace loads, naming
;; the word (and the step, once the step is known).

(defn- declaration-error [message]
  (IllegalArgumentException. ^String message))

(defn- duplicate
  "The first value that appears more than once, in order, or nil."
  [values]
  (let [counts (frequencies values)]
    (some #(when (> (counts %) 1) %) values)))

(defn- one-of-values
  "Any collection of strings (vector, list, set, a computed seq), as a
   vector. A set has no order of its own, so it is sorted."
  [label values]
  (when-not (and (coll? values) (not (map? values)) (every? string? values))
    (throw (declaration-error (str label ": :one-of takes strings"))))
  (when (empty? values)
    (throw (declaration-error (str label ": :one-of is empty"))))
  (when-let [twice (duplicate values)]
    (throw (declaration-error (str label ": :one-of lists " (pr-str twice) " twice"))))
  (if (set? values) (vec (sort values)) (vec values)))

(defn- whole-number? [s]
  (boolean (re-matches #"-?\d+" s)))

(defn- check-int-one-of!
  "An int word's :one-of lists the words it takes besides whole numbers; a
   numeral there is already allowed by :int, and probably a mistake."
  [label {:keys [type values] :as word}]
  (when (= :int type)
    (when-let [numeral (first (filter whole-number? values))]
      (throw (declaration-error (str label ": :one-of lists " (pr-str numeral)
                                     ", which :int already allows")))))
  word)

(defn- parse-options [kind word-name options]
  (let [label (str kind " " (pr-str word-name))]
    (loop [opts options
           result {:required false}]
      (if-let [opt (first opts)]
        (case opt
          :required (recur (rest opts) (assoc result :required true))
          :int (recur (rest opts) (assoc result :type :int))
          :one-of (recur (nnext opts) (assoc result :values (one-of-values label (second opts))))
          (throw (declaration-error (str label ": unknown option " (pr-str opt)))))
        (check-int-one-of! label result)))))

(defn- missing-description [kind word-name]
  (declaration-error (str kind " " (pr-str word-name)
                          ": the description is missing (it comes before the options)")))

(defn- word [kind word-name description options]
  (when-not (and (string? description) (not (str/blank? description)))
    (throw (missing-description kind word-name)))
  (merge {:name word-name :description description}
         (parse-options kind word-name options)))

(defn column
  "Declare one word across the top of a step's table: a name, a description
   for the catalog, then any of :required, :int and :one-of [\"a\" \"b\"].
   :one-of takes any collection of strings; with :int, a cell may be a whole
   number or one of those words.

   (column \"does\" \"what is done\" :required :one-of [\"moves\" \"attacks\"])"
  ([col-name] (throw (missing-description "column" col-name)))
  ([col-name description & options]
   (word "column" col-name description options)))

(defn row
  "Declare one word down the side of a step's table: each line of the table
   is a word and its value. Takes the same options as `column`.

   (row \"telling\" \"how it is told\" :one-of [\"full\" \"streamlined\"])"
  ([row-name] (throw (missing-description "row" row-name)))
  ([row-name description & options]
   (assoc (word "row" row-name description options) ::row true)))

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

(defn- step-name [phrase]
  (if phrase (str "\"" phrase "\"") "a step"))

(defn- check-twice! [phrase kind declared]
  (when-let [twice (duplicate (map :name declared))]
    (throw (declaration-error (str (step-name phrase) " declares " kind " " (pr-str twice) " twice")))))

(defn- and-list [items]
  (if (> (count items) 2)
    (str (str/join ", " (butlast items)) " and " (last items))
    (str/join " and " items)))

(defn declarations
  "Columns, rows, doc-strings and groups of them (vectors, as from a shared
   `def`) to a step's declaration: {:columns [...] :rows [...] :doc-string
   description}, each in declaration order, empty or nil when absent.
   A step declares columns, rows or a doc-string, never more than one of
   them, and no word twice; anything else throws, naming the step's phrase
   when given."
  ([items] (declarations nil items))
  ([phrase items]
   (let [flat (flatten-declarations items)
         doc-strings (keep ::doc-string flat)
         rows (filterv ::row (remove doc-string? flat))
         cols (filterv #(not (::row %)) (remove doc-string? flat))
         kinds (cond-> []
                 (seq cols) (conj "columns")
                 (seq rows) (conj "rows")
                 (seq doc-strings) (conj "a doc-string"))]
     (when (> (count kinds) 1)
       (throw (declaration-error
                (str (step-name phrase) " declares " (and-list kinds) "; a step takes "
                     (if (= 2 (count kinds)) "one or the other" "only one of them")))))
     (when (> (count doc-strings) 1)
       (throw (declaration-error (str (step-name phrase) " declares a doc-string twice"))))
     (check-twice! phrase "column" cols)
     (check-twice! phrase "row" rows)
     {:columns cols
      :rows (mapv #(dissoc % ::row) rows)
      :doc-string (first doc-strings)})))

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
  "True when keyword appears (case-insensitively) in a declared word's name.
   Descriptions and allowed values are not searched: common words there
   would match far too many steps."
  [columns keyword]
  (let [needle (str/lower-case keyword)]
    (boolean (some #(str/includes? (str/lower-case (:name %)) needle) columns))))

(def line-width
  "The width the catalog wraps descriptions and value lists to."
  80)

(defn- spaces [n]
  (apply str (repeat n " ")))

(defn wrap-words
  "Words joined by single spaces into lines no wider than width. A word
   wider than width gets a line of its own rather than being broken."
  [words width]
  (reduce (fn [lines w]
            (let [line (peek lines)]
              (if (and line (<= (+ (count line) 1 (count w)) width))
                (conj (pop lines) (str line " " w))
                (conj lines w))))
          []
          words))

(defn wrap-text
  "Text as lines no wider than width, broken between words."
  [text width]
  (wrap-words (remove str/blank? (str/split (str/trim (str text)) #"\s+")) width))

(defn- label [{:keys [name required]}]
  (if required (str name " *") name))

(defn- value-words
  "A word's :one-of values as words to wrap: joined by ` | `, so a line
   breaks only after a ` |`, the first carrying the `one of:` marker."
  [marker values]
  (let [words (concat (map #(str % " |") (butlast values)) [(last values)])]
    (cons (str marker " " (first words)) (rest words))))

(defn- value-lines
  "What a word's cells may hold, marked so it does not read as more
   description: `whole number` for an int word, `one of: a | b` for its
   :one-of values, or `whole number, or one of: a | b` for both. Nil when
   the word takes anything."
  [{:keys [type values]} width]
  (let [int? (= :int type)]
    (cond
      (and int? (seq values)) (wrap-words (cons "whole number," (value-words "or one of:" values)) width)
      int? ["whole number"]
      (seq values) (wrap-words (value-words "one of:" values) width))))

(defn column-lines
  "Lines showing declared words, for the catalog: name (* when required)
   and description, then what the cells may hold (`one of: a | b`, `whole
   number`, or `whole number, or one of: a | b`) on a line of their own. Descriptions and value lists wrap to width (default 80, the
   caller's indent subtracted), continuation lines starting where the
   description starts."
  ([columns] (column-lines columns line-width))
  ([columns width]
   (if (empty? columns)
     []
     (let [label-width (+ 2 (apply max (map (comp count label) columns)))
           text-width (- width label-width)
           indent (spaces label-width)]
       (vec (mapcat (fn [col]
                      (let [[first-line & more] (concat (or (seq (wrap-text (:description col) text-width)) [""])
                                                        (value-lines col text-width))]
                        (cons (str/trimr (str (label col) (spaces (- label-width (count (label col)))) first-line))
                              (map #(str indent %) more))))
                    columns))))))

;; --- Checking ---

(defn- quoted [s] (str "\"" s "\""))

(def ^:private problem-indent
  "How far `format-problem` indents a problem's detail."
  "  ")

(defn labelled-list
  "A label and items joined by `, `, wrapped so each printed line, indented
   as `format-problem` indents a detail, is no wider than width (default
   80). A line breaks only after a comma, and continuation lines line up
   after the label."
  ([label items] (labelled-list label items line-width))
  ([label items width]
   (if (empty? items)
     label
     (let [prefix (str label " ")
           words (concat (map #(str % ",") (butlast items)) [(last items)])
           [first-line & more] (wrap-words words (- width (count problem-indent) (count prefix)))]
       (str/join "\n" (cons (str prefix first-line)
                            (map #(str (spaces (count prefix)) %) more)))))))

(defn- declared-names
  ([columns] (declared-names "columns" columns))
  ([kinds declared]
   (labelled-list (str "Declared " kinds ":") (map :name declared))))

(defn- header-problems [columns phrase {:keys [headers header-line]}]
  (let [declared (set (map :name columns))
        given (set headers)
        counts (frequencies headers)]
    (concat
      (for [header (distinct headers)
            :when (not (contains? declared header))]
        {:line header-line :at :header
         :message (str "unknown column " (quoted header) " for " (quoted phrase))
         :detail (declared-names columns)})
      (for [header (distinct headers)
            :when (> (counts header) 1)]
        {:line header-line :at :header
         :message (str "column " (quoted header) " is given twice for " (quoted phrase))})
      (for [{:keys [name required]} columns
            :when (and required (not (contains? given name)))]
        {:line header-line :at :header
         :message (str "missing required column " (quoted name) " for " (quoted phrase))}))))

(defn- not-allowed [kind name phrase cell line allowed-values]
  {:line line :at :row
   :message (str (quoted cell) " is not allowed in " kind " " (quoted name)
                 " for " (quoted phrase))
   :detail (labelled-list "Allowed:" allowed-values)})

(defn- value-problems
  "A filled cell against the word's type and :one-of. An int word with
   :one-of takes a whole number or one of those words."
  [kind {:keys [name type values]} phrase cell line]
  (let [int? (= :int type)
        listed? (some #{cell} values)]
    (cond
      (and int? values)
      (when-not (or listed? (whole-number? cell))
        [(not-allowed kind name phrase cell line (cons "a whole number" values))])

      (and values (not listed?))
      [(not-allowed kind name phrase cell line values)]

      (and int? (not (whole-number? cell)))
      [{:line line :at :row
        :message (str (quoted cell) " in " kind " " (quoted name)
                      " is not a whole number for " (quoted phrase))}])))

(defn- cell-problems [kind {:keys [name required] :as word} phrase cell line]
  (let [blank? (str/blank? cell)]
    (cond
      (and blank? required)
      [{:line line :at :row
        :message (str "empty cell in required " kind " " (quoted name) " for " (quoted phrase))}]

      blank?
      []

      :else
      (vec (value-problems kind word phrase cell line)))))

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
  "One problem as `source:line: message`, with any detail indented on the
   lines that follow."
  [source {:keys [line message detail]}]
  (str source ":" line ": " message
       (when detail (str "\n" problem-indent (str/replace detail "\n" (str "\n" problem-indent))))))
