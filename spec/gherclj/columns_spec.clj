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
