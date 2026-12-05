(ns gherclj.columns-spec
  (:require [gherclj.columns :as columns]
            [speclj.core :refer :all]))

(def acts-columns
  [(columns/column "does" "what is done" :required :one-of ["moves" "attacks" "dodges"])
   (columns/column "to" "a target or a square")
   (columns/column "roll" "the die to load" :int)])

(defn- step-with [header-line headers row-lines rows]
  {:text "Finn acts:"
   :line (dec header-line)
   :table {:headers headers :rows rows :header-line header-line :row-lines row-lines}})

(defn- check [step]
  (columns/check-table acts-columns "{who} acts:" step))

(def game-rows
  [(columns/row "heroes" "who is at the door" :required)
   (columns/row "telling" "how it is told" :one-of ["full" "streamlined" "balanced"])
   (columns/row "scenes" "how long it runs" :int)])

(def game-declaration (columns/declarations game-rows))

(defn- row-step
  "A step at line 3 whose row table starts at line 4, one line per cells."
  [& lines]
  {:text "a game at the door:" :line 3
   :table {:headers (first lines) :rows (vec (rest lines)) :header-line 4
           :row-lines (vec (range 5 (+ 4 (count lines))))}})

(defn- check-game [step]
  (columns/check-step game-declaration "a game at the door:" step))

(def says-declaration (columns/declarations [(columns/doc-string "the hero's words")]))

(defn- check-says [step]
  (columns/check-step says-declaration "{who} says:" step))

(describe "Columns"

  (context "column"

    (it "is a plain word with a description"
      (should= {:name "to" :description "a target or a square" :required false}
               (columns/column "to" "a target or a square")))

    (it "may be required"
      (should= true (:required (columns/column "does" "what is done" :required))))

    (it "may take only whole numbers"
      (should= :int (:type (columns/column "roll" "the die to load" :int))))

    (it "may allow only certain values"
      (should= ["moves" "attacks"]
               (:values (columns/column "does" "what is done" :one-of ["moves" "attacks"]))))

    (it "combines options in any order"
      (should= {:name "does" :description "what is done" :required true :values ["moves"]}
               (columns/column "does" "what is done" :one-of ["moves"] :required)))

    (it "refuses an option it does not know"
      (should-throw IllegalArgumentException "column \"hp\": unknown option :float"
                    (columns/column "hp" "hit points" :float)))

    (it "refuses :one-of without a list of values"
      (should-throw IllegalArgumentException "column \"does\": :one-of takes a vector of strings"
                    (columns/column "does" "what is done" :one-of "moves"))))

  (context "flatten-columns"

    (it "accepts columns and groups of columns, in order"
      (let [name-col (columns/column "name" "who it is" :required)
            hp-col (columns/column "hp" "hit points" :int)
            kind-col (columns/column "kind" "what sort of monster")]
        (should= [name-col hp-col kind-col]
                 (columns/flatten-columns [[name-col hp-col] kind-col]))))

    (it "is empty when nothing is declared"
      (should= [] (columns/flatten-columns [])))

    (it "refuses something that is not a column"
      (should-throw IllegalArgumentException "not a column: \"hp\""
                    (columns/flatten-columns ["hp"]))))

  (context "check-table"

    (it "accepts a table that uses only declared columns"
      (should= [] (check (step-with 4 ["does" "to" "roll"] [5 6]
                                    [["moves" "4,3" ""] ["attacks" "Grik" "17"]]))))

    (it "reports an undeclared column at the header line"
      (should= [{:line 4 :at :header
                 :message "unknown column \"rolls\" for \"{who} acts:\""
                 :detail "Declared columns: does, to, roll"}]
               (check (step-with 4 ["does" "to" "rolls"] [5] [["attacks" "Grik" "17"]]))))

    (it "reports a missing required column"
      (should= [{:line 4 :at :header
                 :message "missing required column \"does\" for \"{who} acts:\""}]
               (check (step-with 4 ["to" "roll"] [5] [["Grik" "17"]]))))

    (it "reports an empty cell in a required column at its row"
      (should= [{:line 6 :at :row
                 :message "empty cell in required column \"does\" for \"{who} acts:\""}]
               (check (step-with 4 ["does" "to"] [5 6] [["attacks" "Grik"] ["" "4,3"]]))))

    (it "reports a value outside one-of and lists the allowed values"
      (should= [{:line 5 :at :row
                 :message "\"casts\" is not allowed in column \"does\" for \"{who} acts:\""
                 :detail "Allowed: moves, attacks, dodges"}]
               (check (step-with 4 ["does" "to"] [5] [["casts" "Grik"]]))))

    (it "reports a value that is not a whole number in an int column"
      (should= [{:line 5 :at :row
                 :message "\"high\" in column \"roll\" is not a whole number for \"{who} acts:\""}]
               (check (step-with 4 ["does" "roll"] [5] [["attacks" "high"]]))))

    (it "accepts negative whole numbers and leaves empty optional cells alone"
      (should= [] (check (step-with 4 ["does" "roll"] [5 6] [["attacks" "-2"] ["moves" ""]]))))

    (it "reports every problem in a table, row by row and column by column"
      (should= [5 5 6]
               (mapv :line (check (step-with 4 ["does" "roll"] [5 6]
                                             [["casts" "high"] ["dodges" "x"]])))))

    (it "reports a declared step given no table at the step line"
      (should= [{:line 3 :at :step
                 :message "\"{who} acts:\" takes a table"
                 :detail "Declared columns: does, to, roll"}]
               (check {:text "Finn acts:" :line 3})))

    (it "reports a table with a header and no rows"
      (should= [{:line 4 :at :header
                 :message "the table for \"{who} acts:\" has a header and no rows"}]
               (check (step-with 4 ["does" "to"] nil []))))

    (it "accepts any table when nothing is declared"
      (should= [] (columns/check-table [] "the log:" (step-with 4 ["anything"] [5] [["goes"]]))))

    (it "accepts no table when nothing is declared"
      (should= [] (columns/check-table [] "the log:" {:text "the log:" :line 3}))))

  (context "column-lines"

    (it "lines up names, descriptions and allowed values, marking required words with *"
      (should= ["does *  what is done          moves | attacks | dodges"
                "to      a target or a square"
                "roll    the die to load       whole number"]
               (columns/column-lines acts-columns)))

    (it "shows both allowed values and whole number when a column has both"
      (should= ["n  a count  1 | 2  whole number"]
               (columns/column-lines [(columns/column "n" "a count" :int :one-of ["1" "2"])])))

    (it "is empty when nothing is declared"
      (should= [] (columns/column-lines []))))

  (context "data"

    (it "gives every column all five fields"
      (should= [{:name "does" :description "what is done" :required true :type nil
                 :values ["moves" "attacks" "dodges"]}
                {:name "to" :description "a target or a square" :required false :type nil :values nil}
                {:name "roll" :description "the die to load" :required false :type :int :values nil}]
               (columns/data acts-columns))))

  (context "mentions?"

    (it "finds a word among the column names, descriptions and allowed values"
      (should (columns/mentions? acts-columns "roll"))
      (should (columns/mentions? acts-columns "target"))
      (should (columns/mentions? acts-columns "dodges"))
      (should-not (columns/mentions? acts-columns "hp"))))

  (context "row"

    (it "is a word with a description, as a column is"
      (should= {:name "scenes" :description "how long it runs" :required false :type :int}
               (dissoc (columns/row "scenes" "how long it runs" :int) ::columns/row)))

    (it "names itself a row when it refuses an option"
      (should-throw IllegalArgumentException "row \"hp\": unknown option :float"
                    (columns/row "hp" "hit points" :float))))

  (context "declarations"

    (it "splits columns, rows and a doc-string, in declaration order"
      (should= {:columns [] :rows [{:name "heroes" :description "who is at the door" :required true}]
                :doc-string nil}
               (columns/declarations [(columns/row "heroes" "who is at the door" :required)]))
      (should= ["name" "hp"] (mapv :name (:columns (columns/declarations
                                                     [[(columns/column "name" "who")]
                                                      (columns/column "hp" "hit points")]))))
      (should= "the hero's words" (:doc-string says-declaration)))

    (it "is empty when nothing is declared"
      (should= {:columns [] :rows [] :doc-string nil} (columns/declarations [])))

    (it "flattens a shared group of rows"
      (should= ["heroes" "telling" "scenes"] (mapv :name (:rows (columns/declarations [game-rows])))))

    (it "refuses columns and rows together"
      (should-throw IllegalArgumentException "a step declares columns or rows, not both"
                    (columns/declarations [(columns/column "name" "who") (columns/row "scenes" "how long")])))

    (it "refuses a doc-string alongside a table"
      (should-throw IllegalArgumentException "a step declares rows or a doc-string, not both"
                    (columns/declarations [(columns/row "scenes" "how long") (columns/doc-string "words")])))

    (it "refuses two doc-strings"
      (should-throw IllegalArgumentException "a step declares one doc-string, not several"
                    (columns/declarations [(columns/doc-string "a") (columns/doc-string "b")])))

    (it "refuses something that is not a declaration"
      (should-throw IllegalArgumentException "not a column, row or doc-string: \"hp\""
                    (columns/declarations ["hp"]))))

  (context "row-pairs"

    (it "reads every line of a row table as a word and its value, in table order"
      (should= [["heroes" "Finn, Sola"] ["scenes" "3"]]
               (columns/row-pairs (:table (row-step ["heroes" "Finn, Sola"] ["scenes" "3"])))))

    (it "reads the cells as written when the parser kept them"
      (should= [["color" "#fff"] ["scenes" "3"]]
               (columns/row-pairs {:headers ["color"] :rows [["scenes"]] :header-line 4 :row-lines [5]
                                   :raw-cells [["color" "#fff"] ["scenes" "3"]]}))))

  (context "check-step with rows"

    (it "accepts a table whose lines are declared words and values"
      (should= [] (check-game (row-step ["heroes" "Finn, Sola"] ["telling" "streamlined"] ["scenes" "3"]))))

    (it "reports an undeclared word at its line and lists the declared ones"
      (should= [{:line 5 :at :row
                 :message "unknown row \"turns\" for \"a game at the door:\""
                 :detail "Declared rows: heroes, telling, scenes"}]
               (check-game (row-step ["heroes" "Finn"] ["turns" "3"]))))

    (it "reports a missing required word at the table's first line"
      (should= [{:line 4 :at :table
                 :message "missing required row \"heroes\" for \"a game at the door:\""}]
               (check-game (row-step ["telling" "full"] ["scenes" "3"]))))

    (it "reports an empty value in a required word"
      (should= [{:line 4 :at :row
                 :message "empty cell in required row \"heroes\" for \"a game at the door:\""}]
               (check-game (row-step ["heroes" ""] ["scenes" "3"]))))

    (it "reports a word given twice and names its first line"
      (should= [{:line 6 :at :row
                 :message "row \"heroes\" is given twice for \"a game at the door:\" (first at line 4)"}]
               (check-game (row-step ["heroes" "Finn"] ["scenes" "3"] ["heroes" "Sola"]))))

    (it "reports a line with more than one value, or none"
      (should= ["row \"heroes\" has 2 values, not one, for \"a game at the door:\""
                "row \"scenes\" has 0 values, not one, for \"a game at the door:\""]
               (mapv :message (check-game {:text "a game at the door:" :line 3
                                           :table {:headers ["heroes"] :rows [["scenes"]]
                                                   :header-line 4 :row-lines [5]
                                                   :raw-cells [["heroes" "Finn" "Sola"] ["scenes"]]}}))))

    (it "reports a value outside one-of and lists the allowed values"
      (should= [{:line 5 :at :row
                 :message "\"epic\" is not allowed in row \"telling\" for \"a game at the door:\""
                 :detail "Allowed: full, streamlined, balanced"}]
               (check-game (row-step ["heroes" "Finn"] ["telling" "epic"]))))

    (it "reports a value that is not a whole number in an int word"
      (should= [{:line 5 :at :row
                 :message "\"many\" in row \"scenes\" is not a whole number for \"a game at the door:\""}]
               (check-game (row-step ["heroes" "Finn"] ["scenes" "many"]))))

    (it "leaves an empty optional value alone"
      (should= [] (check-game (row-step ["heroes" "Finn"] ["scenes" ""]))))

    (it "reports a row step given no table at the step line"
      (should= [{:line 3 :at :step
                 :message "\"a game at the door:\" takes a table"
                 :detail "Declared rows: heroes, telling, scenes"}]
               (check-game {:text "a game at the door:" :line 3})))

    (it "reports a row step given a doc-string at the doc-string's line"
      (should= [{:line 4 :at :doc-string
                 :message "\"a game at the door:\" takes a table, not a doc-string"}]
               (check-game {:text "a game at the door:" :line 3 :doc-string "heroes: Finn" :doc-string-line 4}))))

  (context "check-step with columns"

    (it "checks the table as check-table does"
      (should= (check (step-with 4 ["does" "to" "rolls"] [5] [["attacks" "Grik" "17"]]))
               (columns/check-step {:columns acts-columns} "{who} acts:"
                                   (step-with 4 ["does" "to" "rolls"] [5] [["attacks" "Grik" "17"]]))))

    (it "reports a column step given no table as check-table does"
      (should= (check {:text "Finn acts:" :line 3})
               (columns/check-step {:columns acts-columns} "{who} acts:" {:text "Finn acts:" :line 3})))

    (it "reports a column step given a doc-string"
      (should= [{:line 4 :at :doc-string :message "\"{who} acts:\" takes a table, not a doc-string"}]
               (columns/check-step {:columns acts-columns} "{who} acts:"
                                   {:text "Finn acts:" :line 3 :doc-string "x" :doc-string-line 4}))))

  (context "check-step with a doc-string"

    (it "accepts a doc-string"
      (should= [] (check-says {:text "Finn says:" :line 3 :doc-string "We go in." :doc-string-line 4})))

    (it "reports a step given no doc-string and shows its description"
      (should= [{:line 3 :at :step
                 :message "\"{who} says:\" takes a doc-string"
                 :detail "Declared doc-string: the hero's words"}]
               (check-says {:text "Finn says:" :line 3})))

    (it "reports a step given a table at the table's first line"
      (should= [{:line 4 :at :table
                 :message "\"{who} says:\" takes a doc-string, not a table"}]
               (check-says {:text "Finn says:" :line 3
                            :table {:headers ["words"] :rows [["hi"]] :header-line 4 :row-lines [5]}}))))

  (context "check-step with nothing declared"

    (it "accepts a table, a doc-string or neither"
      (let [nothing (columns/declarations [])]
        (should= [] (columns/check-step nothing "the notes:" {:text "the notes:" :line 3}))
        (should= [] (columns/check-step nothing "the notes:" {:text "the notes:" :line 3 :doc-string "x"}))
        (should= [] (columns/check-step nothing "the notes:" (row-step ["any" "thing"]))))))

  (context "format-problem"

    (it "names the file and line"
      (should= "battle.feature:5: missing required column \"does\" for \"{who} acts:\""
               (columns/format-problem "battle.feature"
                                       {:line 5 :message "missing required column \"does\" for \"{who} acts:\""})))

    (it "puts the detail on its own indented line"
      (should= "battle.feature:4: unknown column \"rolls\"\n  Declared columns: does, to"
               (columns/format-problem "battle.feature"
                                       {:line 4 :message "unknown column \"rolls\""
                                        :detail "Declared columns: does, to"})))))
