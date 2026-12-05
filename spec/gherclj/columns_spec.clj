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

    (it "refuses :one-of without a collection of strings"
      (should-throw IllegalArgumentException "column \"does\": :one-of takes strings"
                    (columns/column "does" "what is done" :one-of "moves"))
      (should-throw IllegalArgumentException "column \"does\": :one-of takes strings"
                    (columns/column "does" "what is done" :one-of [:moves]))
      (should-throw IllegalArgumentException "column \"does\": :one-of takes strings"
                    (columns/column "does" "what is done" :one-of {"moves" "attacks"}))
      (should-throw IllegalArgumentException "column \"does\": :one-of takes strings"
                    (columns/column "does" "what is done" :one-of)))

    (it "refuses an empty :one-of"
      (should-throw IllegalArgumentException "column \"does\": :one-of is empty"
                    (columns/column "does" "what is done" :one-of []))
      (should-throw IllegalArgumentException "column \"does\": :one-of is empty"
                    (columns/column "does" "what is done" :one-of (filter #{"x"} ["moves"]))))

    (it "refuses a :one-of value listed twice"
      (should-throw IllegalArgumentException "column \"does\": :one-of lists \"moves\" twice"
                    (columns/column "does" "what is done" :one-of ["moves" "attacks" "moves"])))

    (it "takes :one-of as a list"
      (should= ["moves" "attacks"]
               (:values (columns/column "does" "what is done" :one-of '("moves" "attacks")))))

    (it "takes :one-of as a set, sorted"
      (should= ["attacks" "dodges" "moves"]
               (:values (columns/column "does" "what is done" :one-of #{"moves" "dodges" "attacks"}))))

    (it "takes :one-of as a computed seq"
      (should= ["moves" "attacks" "dodges"]
               (:values (columns/column "does" "what is done"
                                        :one-of (distinct (concat ["moves" "attacks"] ["attacks" "dodges"]))))))

    (it "refuses a column whose description is missing"
      (should-throw IllegalArgumentException
                    "column \"a\": the description is missing (it comes before the options)"
                    (columns/column "a" :required))
      (should-throw IllegalArgumentException
                    "column \"a\": the description is missing (it comes before the options)"
                    (columns/column "a")))

    (it "refuses a blank description as it refuses a missing one"
      (should-throw IllegalArgumentException
                    "column \"a\": the description is missing (it comes before the options)"
                    (columns/column "a" ""))
      (should-throw IllegalArgumentException
                    "column \"a\": the description is missing (it comes before the options)"
                    (columns/column "a" "   " :required)))

    (it "refuses a numeral in an int column's :one-of, which :int already allows"
      (should-throw IllegalArgumentException
                    "column \"turns\": :one-of lists \"3\", which :int already allows"
                    (columns/column "turns" "turns left" :int :one-of ["3" "none"]))
      (should-throw IllegalArgumentException
                    "column \"turns\": :one-of lists \"-1\", which :int already allows"
                    (columns/column "turns" "turns left" :one-of ["none" "-1"] :int)))

    (it "takes numerals in the :one-of of a column that is not :int"
      (should= ["3" "none"] (:values (columns/column "turns" "turns left" :one-of ["3" "none"])))))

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

    (it "reports a header given twice"
      (should= [{:line 4 :at :header
                 :message "column \"does\" is given twice for \"{who} acts:\""}]
               (check (step-with 4 ["does" "does" "to"] [5] [["attacks" "moves" "Grik"]]))))

    (it "reports an undeclared header given twice once as unknown and once as given twice"
      (should= ["unknown column \"rolls\" for \"{who} acts:\""
                "column \"rolls\" is given twice for \"{who} acts:\""]
               (mapv :message (check (step-with 4 ["does" "rolls" "rolls"] [5] [["attacks" "1" "2"]])))))

    (it "wraps a long list of declared columns at 80, lining up after the label"
      (let [names (map #(str "column-" %) (range 1 11))
            cols (mapv #(columns/column % "a column") names)
            [problem] (columns/check-table cols "the wide table:" (step-with 4 ["nope"] [5] [["x"]]))]
        (should= (str "Declared columns: column-1, column-2, column-3, column-4, column-5, column-6,\n"
                      "                  column-7, column-8, column-9, column-10")
                 (:detail problem))))

    (it "wraps a long list of allowed values at 80, lining up after the label"
      (let [values ["clear" "cloudy" "overcast" "drizzle" "rain" "downpour" "storm"
                    "fog" "mist" "snow" "sleet" "hail" "wind"]
            cols [(columns/column "sky" "the sky" :one-of values)]
            [problem] (columns/check-table cols "the weather:" (step-with 4 ["sky"] [5] [["thunder"]]))]
        (should= (str "Allowed: clear, cloudy, overcast, drizzle, rain, downpour, storm, fog, mist,\n"
                      "         snow, sleet, hail, wind")
                 (:detail problem))))

    (it "takes a whole number or one of its words in an int column with one-of"
      (let [clock [(columns/column "turns" "turns left, or none" :int :one-of ["none"])]]
        (should= [] (columns/check-table clock "the clock:"
                                         (step-with 4 ["turns"] [5 6 7] [["3"] ["none"] ["-1"]])))))

    (it "refuses anything else in an int column with one-of, saying what it takes"
      (let [clock [(columns/column "turns" "turns left, or none" :int :one-of ["none" "all"])]]
        (should= [{:line 5 :at :row
                   :message "\"lots\" is not allowed in column \"turns\" for \"the clock:\""
                   :detail "Allowed: a whole number, none, all"}]
                 (columns/check-table clock "the clock:" (step-with 4 ["turns"] [5] [["lots"]])))))

    (it "accepts any table when nothing is declared"
      (should= [] (columns/check-table [] "the log:" (step-with 4 ["anything"] [5] [["goes"]]))))

    (it "accepts no table when nothing is declared"
      (should= [] (columns/check-table [] "the log:" {:text "the log:" :line 3}))))

  (context "column-lines"

    (it "lines up names and descriptions, marking required words with *, with allowed values on their own line"
      (should= ["does *  what is done"
                "        one of: moves | attacks | dodges"
                "to      a target or a square"
                "roll    the die to load"
                "        whole number"]
               (columns/column-lines acts-columns)))

    (it "shows whole number, or one of the words, when an int column has one-of"
      (should= ["turns  turns left, or none"
                "       whole number, or one of: none"]
               (columns/column-lines [(columns/column "turns" "turns left, or none" :int :one-of ["none"])])))

    (it "keeps a description of exactly the width on one line"
      (let [desc (str "a " (apply str (repeat 75 "x")))
            lines (columns/column-lines [(columns/column "n" desc)])]
        (should= [(str "n  " desc)] lines)
        (should= 80 (count (first lines)))))

    (it "wraps a description one past the width, continuing where the description starts"
      (let [desc (str "a " (apply str (repeat 76 "x")))]
        (should= ["n  a" (str "   " (apply str (repeat 76 "x")))]
                 (columns/column-lines [(columns/column "n" desc)]))))

    (it "keeps a value list of exactly the width on one line"
      (let [values [(apply str (repeat 27 "a")) (apply str (repeat 39 "b"))]
            lines (columns/column-lines [(columns/column "n" "d" :one-of values)])]
        (should= ["n  d" (str "   one of: " (first values) " | " (second values))] lines)
        (should= 80 (count (second lines)))))

    (it "breaks a value list one past the width after a |"
      (let [values [(apply str (repeat 27 "a")) (apply str (repeat 40 "b"))]]
        (should= ["n  d" (str "   one of: " (first values) " |") (str "   " (second values))]
                 (columns/column-lines [(columns/column "n" "d" :one-of values)]))))

    (it "keeps the one-of marker with the first value"
      (let [first-value (apply str (repeat 75 "a"))]
        (should= ["n  d" (str "   one of: " first-value " |") "   b"]
                 (columns/column-lines [(columns/column "n" "d" :one-of [first-value "b"])]))))

    (it "wraps the words of an int column with one-of after the marker"
      (let [values [(apply str (repeat 44 "a")) "b"]]
        (should= ["n  d" "   whole number," (str "   or one of: " (first values) " |") "   b"]
                 (columns/column-lines [(columns/column "n" "d" :int :one-of values)] 60))))

    (it "gives a single value longer than the line a line of its own"
      (let [long-value (apply str (repeat 90 "z"))]
        (should= ["n  d" "   one of: a |" (str "   " long-value " |") "   b"]
                 (columns/column-lines [(columns/column "n" "d" :one-of ["a" long-value "b"])]))))

    (it "wraps to a narrower width when the caller indents the lines"
      (should= ["n  a bb" "   ccc"]
               (columns/column-lines [(columns/column "n" "a bb ccc")] 10)))

    (it "is empty when nothing is declared"
      (should= [] (columns/column-lines []))))

  (context "labelled-list"

    (it "joins the items after the label"
      (should= "Allowed: moves, attacks, dodges"
               (columns/labelled-list "Allowed:" ["moves" "attacks" "dodges"])))

    (it "keeps a list on one line when its printed line is exactly the width"
      (let [items [(apply str (repeat 30 "a")) (apply str (repeat 37 "b"))]
            detail (columns/labelled-list "Allowed:" items)]
        (should= (str "Allowed: " (first items) ", " (second items)) detail)
        (should= 80 (count (str "  " detail)))))

    (it "breaks a list one past the width after a comma, lining up after the label"
      (let [items [(apply str (repeat 30 "a")) (apply str (repeat 38 "b"))]]
        (should= (str "Allowed: " (first items) ",\n"
                      "         " (second items))
                 (columns/labelled-list "Allowed:" items))))

    (it "is the label alone when there are no items"
      (should= "Declared columns:" (columns/labelled-list "Declared columns:" []))))

  (context "data"

    (it "gives every column all five fields"
      (should= [{:name "does" :description "what is done" :required true :type nil
                 :values ["moves" "attacks" "dodges"]}
                {:name "to" :description "a target or a square" :required false :type nil :values nil}
                {:name "roll" :description "the die to load" :required false :type :int :values nil}]
               (columns/data acts-columns))))

  (context "mentions?"

    (it "finds a word among the column names only"
      (should (columns/mentions? acts-columns "roll"))
      (should (columns/mentions? acts-columns "DO"))
      (should-not (columns/mentions? acts-columns "target"))
      (should-not (columns/mentions? acts-columns "dodges"))
      (should-not (columns/mentions? acts-columns "hp"))))

  (context "wrap-words"

    (it "joins words into lines no wider than the width"
      (should= ["a bb" "ccc"] (columns/wrap-words ["a" "bb" "ccc"] 4)))

    (it "gives a word wider than the width a line of its own"
      (should= ["a" "bbbbbb" "c"] (columns/wrap-words ["a" "bbbbbb" "c"] 3))))

  (context "row"

    (it "is a word with a description, as a column is"
      (should= {:name "scenes" :description "how long it runs" :required false :type :int}
               (dissoc (columns/row "scenes" "how long it runs" :int) ::columns/row)))

    (it "names itself a row when it refuses an option"
      (should-throw IllegalArgumentException "row \"hp\": unknown option :float"
                    (columns/row "hp" "hit points" :float)))

    (it "refuses a row whose description is missing"
      (should-throw IllegalArgumentException
                    "row \"a\": the description is missing (it comes before the options)"
                    (columns/row "a" :required))
      (should-throw IllegalArgumentException
                    "row \"a\": the description is missing (it comes before the options)"
                    (columns/row "a")))

    (it "refuses a blank description as it refuses a missing one"
      (should-throw IllegalArgumentException
                    "row \"a\": the description is missing (it comes before the options)"
                    (columns/row "a" ""))
      (should-throw IllegalArgumentException
                    "row \"a\": the description is missing (it comes before the options)"
                    (columns/row "a" "  ")))

    (it "refuses a numeral in an int row's :one-of, which :int already allows"
      (should-throw IllegalArgumentException
                    "row \"scenes\": :one-of lists \"3\", which :int already allows"
                    (columns/row "scenes" "how long it runs" :int :one-of ["none" "3"])))

    (it "checks :one-of as a column does"
      (should-throw IllegalArgumentException "row \"telling\": :one-of takes strings"
                    (columns/row "telling" "how it is told" :one-of "full"))
      (should-throw IllegalArgumentException "row \"telling\": :one-of is empty"
                    (columns/row "telling" "how it is told" :one-of #{}))
      (should-throw IllegalArgumentException "row \"telling\": :one-of lists \"full\" twice"
                    (columns/row "telling" "how it is told" :one-of '("full" "full")))
      (should= ["balanced" "full"]
               (:values (columns/row "telling" "how it is told" :one-of #{"full" "balanced"})))))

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

    (it "refuses columns and rows together, naming the step"
      (should-throw IllegalArgumentException
                    "\"a game at the door:\" declares columns and rows; a step takes one or the other"
                    (columns/declarations "a game at the door:"
                                          [(columns/column "name" "who") (columns/row "scenes" "how long")]))
      (should-throw IllegalArgumentException "a step declares columns and rows; a step takes one or the other"
                    (columns/declarations [(columns/column "name" "who") (columns/row "scenes" "how long")])))

    (it "refuses a doc-string alongside a table"
      (should-throw IllegalArgumentException
                    "\"the door:\" declares rows and a doc-string; a step takes one or the other"
                    (columns/declarations "the door:" [(columns/row "scenes" "how long") (columns/doc-string "words")]))
      (should-throw IllegalArgumentException
                    "\"the door:\" declares columns, rows and a doc-string; a step takes only one of them"
                    (columns/declarations "the door:" [(columns/column "name" "who") (columns/row "scenes" "how long")
                                                       (columns/doc-string "words")])))

    (it "refuses two doc-strings"
      (should-throw IllegalArgumentException "\"{who} says:\" declares a doc-string twice"
                    (columns/declarations "{who} says:" [(columns/doc-string "a") (columns/doc-string "b")])))

    (it "refuses a column declared twice, even through a shared group"
      (should-throw IllegalArgumentException "\"{who} acts:\" declares column \"to\" twice"
                    (columns/declarations "{who} acts:" [(columns/column "to" "a target")
                                                         [(columns/column "does" "what") (columns/column "to" "again")]])))

    (it "refuses a row declared twice"
      (should-throw IllegalArgumentException "\"a game at the door:\" declares row \"heroes\" twice"
                    (columns/declarations "a game at the door:" [game-rows (columns/row "heroes" "again")])))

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

    (it "wraps a long list of declared rows at 80, lining up after the label"
      (let [names (map #(str "row-word-" %) (range 1 9))
            declared (columns/declarations (mapv #(columns/row % "a word") names))
            [problem] (columns/check-step declared "the long game:" (row-step ["nope" "x"]))]
        (should= (str "Declared rows: row-word-1, row-word-2, row-word-3, row-word-4, row-word-5,\n"
                      "               row-word-6, row-word-7, row-word-8")
                 (:detail problem))))

    (it "takes a whole number or one of its words in an int row with one-of"
      (let [declaration (columns/declarations [(columns/row "scenes" "how long it runs" :int :one-of ["none"])])]
        (should= [] (columns/check-step declaration "the door:" (row-step ["scenes" "4"])))
        (should= [] (columns/check-step declaration "the door:" (row-step ["scenes" "none"])))
        (should= [{:line 4 :at :row
                   :message "\"many\" is not allowed in row \"scenes\" for \"the door:\""
                   :detail "Allowed: a whole number, none"}]
                 (columns/check-step declaration "the door:" (row-step ["scenes" "many"])))))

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

    (it "indents every line of a detail that runs over several"
      (should= "a.feature:3: \"x\" matches more than one step:\n  x  (a.clj:1)\n  x  (b.clj:2)"
               (columns/format-problem "a.feature" {:line 3 :message "\"x\" matches more than one step:"
                                                    :detail "x  (a.clj:1)\nx  (b.clj:2)"})))

    (it "keeps a wrapped detail's continuation lines lined up after its label"
      (should= (str "a.feature:5: \"x\" is not allowed\n"
                    "  Allowed: a,\n"
                    "           b")
               (columns/format-problem "a.feature" {:line 5 :message "\"x\" is not allowed"
                                                    :detail "Allowed: a,\n         b"})))

    (it "puts the detail on its own indented line"
      (should= "battle.feature:4: unknown column \"rolls\"\n  Declared columns: does, to"
               (columns/format-problem "battle.feature"
                                       {:line 4 :message "unknown column \"rolls\""
                                        :detail "Declared columns: does, to"})))))
