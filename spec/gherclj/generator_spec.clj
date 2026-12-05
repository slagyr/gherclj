(ns gherclj.generator-spec
  (:require [speclj.core :refer :all]
   [gherclj.generator :as gen]
   [gherclj.core :as core]
   [gherclj.core :refer [defgiven defwhen defthen helper! column row doc-string]]
   [clojure.string :as str]
   [gherclj.frameworks.clojure.speclj]
   [gherclj.sample.app-steps]))

(helper! gherclj.generator-spec)

;; Sample helpers and step routing

(defn setup-project [_slug _timeout] :setup)
(defn run-action [] :action)
(defn check-result [_expected] :check)
(defn setup-table [_table] :table-setup)

(defgiven "a project {slug:string} with timeout {timeout:int}" generator-spec/setup-project)
(defwhen  "running the action"                                 generator-spec/run-action)
(defthen  "the result should be {expected:string}"             generator-spec/check-result)
(defgiven "a table of projects:"                               generator-spec/setup-table)
(defgiven "the crew:"                                          generator-spec/setup-table
  "Who is aboard."
  (column "name" "who it is" :required)
  (column "age" "years aboard" :int))

(defgiven "the ship:"                                          generator-spec/setup-table
  "What the ship carries."
  (row "name" "what she is called" :required)
  (row "decks" "how many decks" :int))
(defwhen  "the captain logs:"                                  generator-spec/run-action
  "An entry in the log."
  (doc-string "the entry"))

(defn- ship-step
  "A \"the ship:\" step at line, its row table starting on the next line."
  [line & lines]
  {:type :given :text "the ship:" :line line
   :table {:headers (first lines) :rows (vec (rest lines)) :header-line (inc line)
           :row-lines (vec (range (+ 2 line) (+ 1 line (count lines))))}})

(defn- crew-step [line headers & rows]
  {:type :given :text "the crew:" :line line
   :table {:headers headers :rows (vec rows) :header-line (inc line)
           :row-lines (vec (range (+ 2 line) (+ 2 line (count rows))))}})

(defn- problems [ir & [config]]
  (gen/generation-problems (merge {:step-namespaces ['gherclj.generator-spec]} config)
                           (merge {:source "crew.feature" :feature "Crew"} ir)))

(describe "Generator"

  (context "classify-scenario"

    (it "classifies all steps in a scenario"
      (let [steps (core/collect-steps ['gherclj.generator-spec])
            scenario {:scenario "Test scenario"
                      :steps [{:type :given :text "a project \"alpha\" with timeout 300"}
                               {:type :when :text "running the action"}
                              {:type :then :text "the result should be \"ok\""}]}
            result (gen/classify-scenario steps scenario)]
        (should= 3 (count (:steps result)))
        (should (every? :classified? (:steps result)))
         (should= ["alpha" 300] (:args (first (:steps result))))
         (should= [] (:args (second (:steps result))))
         (should= ["ok"] (:args (nth (:steps result) 2)))))

    (it "reads a row step's table as [word value] pairs"
      (let [steps (core/collect-steps ['gherclj.generator-spec])
            result (gen/classify-scenario steps {:scenario "rows"
                                                 :steps [(ship-step 3 ["name" "Finn's Folly"] ["decks" "3"])]})]
        (should= [["name" "Finn's Folly"] ["decks" "3"]] (:row-table (first (:steps result))))))

    (it "reads a row step's table from the cells as written, and keeps them from the helper"
      (let [steps (core/collect-steps ['gherclj.generator-spec])
            step (assoc-in (ship-step 3 ["name"] ["decks"]) [:table :raw-cells] [["name" "#9"] ["decks" "3"]])
            result (first (:steps (gen/classify-scenario steps {:scenario "rows" :steps [step]})))]
        (should= [["name" "#9"] ["decks" "3"]] (:row-table result))
        (should-not (contains? (:table result) :raw-cells))))

    (it "gives a column step no row table"
      (let [steps (core/collect-steps ['gherclj.generator-spec])
            result (gen/classify-scenario steps {:scenario "cols" :steps [(crew-step 3 ["name"] ["Ann"])]})]
        (should-not (contains? (first (:steps result)) :row-table)))))

    )

  (context "generation-problems"

    (it "finds none when every declared table is accepted"
      (should= [] (problems {:scenarios [{:scenario "ok"
                                          :steps [(crew-step 3 ["name" "age"] ["Ann" "4"])]}]})))

    (it "names the feature file and line of each problem"
      (should= ["crew.feature:5: \"old\" in column \"age\" is not a whole number for \"the crew:\""]
               (problems {:scenarios [{:scenario "bad age"
                                       :steps [(crew-step 3 ["name" "age"] ["Ann" "old"])]}]})))

    (it "reports every problem across scenarios and the background"
      (should= ["crew.feature:3: missing required column \"name\" for \"the crew:\""
                "crew.feature:11: \"x\" in column \"age\" is not a whole number for \"the crew:\""
                "crew.feature:22: unknown column \"rank\" for \"the crew:\"\n  Declared columns: name, age"]
               (problems {:background {:steps [(crew-step 2 ["age"] ["1"])]}
                          :scenarios [{:scenario "one" :steps [(crew-step 9 ["name" "age"] ["Ann" "x"])]}
                                      {:scenario "two" :steps [(crew-step 21 ["name" "rank"] ["Bo" "1"])]}]})))

    (it "reports a background problem once, however many scenarios share it"
      (should= 1 (count (problems {:background {:steps [(crew-step 2 ["age"] ["1"])]}
                                   :scenarios [{:scenario "one" :steps []}
                                               {:scenario "two" :steps []}]}))))

    (it "names the Examples row and the table row for an outline scenario"
      (should= ["crew.feature:12: \"x\" in column \"age\" is not a whole number for \"the crew:\" (table row at line 5)"]
               (problems {:scenarios [{:scenario "outline — x" :example-line 12
                                       :steps [(crew-step 3 ["name" "age"] ["Ann" "x"])]}]})))

    (it "names the table header for an outline header problem"
      (should= ["crew.feature:12: missing required column \"name\" for \"the crew:\" (table header at line 4)"]
               (problems {:scenarios [{:scenario "outline — 1" :example-line 12
                                       :steps [(crew-step 3 ["age"] ["1"])]}]})))

    (it "ignores steps that declare nothing and steps that match nothing"
      (should= [] (problems {:scenarios [{:scenario "plain"
                                          :steps [{:type :given :text "a table of projects:" :line 3
                                                   :table {:headers ["anything"] :rows [] :header-line 4}}
                                                  {:type :given :text "an undefined step" :line 5}]}]})))

    (it "checks a row table, naming each problem's line"
      (should= ["crew.feature:5: unknown row \"masts\" for \"the ship:\"\n  Declared rows: name, decks"
                "crew.feature:4: missing required row \"name\" for \"the ship:\""]
               (problems {:scenarios [{:scenario "rows"
                                       :steps [(ship-step 3 ["decks" "3"] ["masts" "2"])]}]})))

    (it "names the Examples row and the table line for an outline row problem"
      (should= ["crew.feature:12: \"x\" in row \"decks\" is not a whole number for \"the ship:\" (table row at line 5)"]
               (problems {:scenarios [{:scenario "outline — x" :example-line 12
                                       :steps [(ship-step 3 ["name" "Folly"] ["decks" "x"])]}]})))

    (it "checks a doc-string step given none, or given a table"
      (should= ["crew.feature:3: \"the captain logs:\" takes a doc-string\n  Declared doc-string: the entry"
                "crew.feature:6: \"the captain logs:\" takes a doc-string, not a table"]
               (problems {:scenarios [{:scenario "docs"
                                       :steps [{:type :when :text "the captain logs:" :line 3}
                                               {:type :when :text "the captain logs:" :line 5
                                                :table {:headers ["entry"] :rows [] :header-line 6}}]}]})))

    (it "names the doc-string's line for an outline doc-string problem"
      (should= ["crew.feature:12: \"the ship:\" takes a table, not a doc-string (doc-string at line 4)"]
               (problems {:scenarios [{:scenario "outline — 1" :example-line 12
                                       :steps [{:type :given :text "the ship:" :line 3
                                                :doc-string "name: Folly" :doc-string-line 4}]}]})))

    (it "skips scenarios that the tags leave out"
      (should= [] (problems {:scenarios [{:scenario "wip" :tags ["wip"]
                                          :steps [(crew-step 3 ["age"] ["1"])]}]}
                            {:exclude-tags ["wip"]})))

    (it "reports a step that matches more than one definition, with each definition's source line"
      (let [twin {:type :when :template "running {what:string}" :regex #"^running (.*)$"
                  :bindings [{:name "what" :type :string :coerce identity}]
                  :file "/somewhere/twin_steps.clj" :line 7}]
        (should= [(str "crew.feature:3: \"running the action\" matches more than one step:\n"
                       "  running the action  (generator_spec.clj:" (:line (first (filter #(= "running the action" (:template %))
                                                                                          (core/steps-in-ns 'gherclj.generator-spec))))
                       ")\n"
                       "  running {what:string}  (twin_steps.clj:7)")]
                 (problems {:scenarios [{:scenario "twins"
                                         :steps [{:type :when :text "running the action" :line 3}]}]}
                           {:extra-steps [twin]}))))

    (it "names the step's line for an ambiguous step in an outline, before the colon"
      (let [twin {:type :when :template "running the action" :regex #"^running the action$"
                  :file "twin_steps.clj" :line 7}]
        (should (str/starts-with?
                  (first (problems {:scenarios [{:scenario "outline — 1" :example-line 12
                                                 :steps [{:type :when :text "running the action" :line 3}]}]}
                                   {:extra-steps [twin]}))
                  "crew.feature:12: \"running the action\" matches more than one step (step at line 3):\n")))))

  (context "call-step-renderer"

    (it "produces a form invoking the helper-ref with matched args"
      (let [steps (core/collect-steps ['gherclj.generator-spec])
            classified (core/classify-step steps "a project \"alpha\" with timeout 300")]
        (should= '(generator-spec/setup-project "alpha" 300)
                 (gen/call-step-renderer classified))))

    (it "appends table when present"
      (let [steps (core/collect-steps ['gherclj.generator-spec])
            classified (assoc (core/classify-step steps "a table of projects:")
                              :table {:headers ["name"] :rows [["alpha"]]})]
        (should= '(generator-spec/setup-table {:headers ["name"] :rows [["alpha"]]})
                 (gen/call-step-renderer classified))))

    (it "appends a row step's table as a map of word to value, in table order"
      (let [steps (core/collect-steps ['gherclj.generator-spec])
            classified (assoc (core/classify-step steps "the ship:")
                              :table {:headers ["name" "Folly"] :rows [["decks" "3"]]}
                              :row-table [["name" "Folly"] ["decks" "3"]])
            form (gen/call-step-renderer classified)]
        (should= '(generator-spec/setup-table {"name" "Folly" "decks" "3"}) form)
        (should= ["name" "decks"] (keys (second form)))))

    (it "appends doc-string when present"
      (let [steps (core/collect-steps ['gherclj.generator-spec])
            classified (assoc (core/classify-step steps "the result should be \"ok\"")
                              :doc-string "some content")]
        (should= '(generator-spec/check-result "ok" "some content")
                 (gen/call-step-renderer classified))))

  (context "generate-spec"

    (it "generates a complete spec string for a feature IR"
      (let [config {:step-namespaces ['gherclj.generator-spec]
                    :framework :clojure/speclj}
            ir {:feature "Sample feature"
                :source "sample.feature"
                :scenarios [{:scenario "Does the thing"
                             :line 3
                             :steps [{:type :given :text "a project alpha with timeout 300" :line 4}
                                     {:type :when :text "running the action" :line 5}
                                     {:type :then :text "the result should be ok" :line 6}]}]}
            result (gen/generate-spec config ir)]
        (should (str/includes? result "(describe \"Sample feature\""))
        (should (str/includes? result "(it \"Does the thing\""))
        (should (str/includes? result "(generator-spec/setup-project \"alpha\" 300)"))
        (should (str/includes? result "(generator-spec/run-action)"))
        (should (str/includes? result "(generator-spec/check-result \"ok\")"))
        (should (str/includes? result "[gherclj.generator-spec :as generator-spec]"))
        (should (str/includes? result "[gherclj.core :as g]"))
        (should (str/includes? result "(binding [g/*state* (atom {})]"))
        (should (str/includes? result "(binding [g/*state* (atom @g/*state*)]"))
        (should (str/includes? result ";; Given a project alpha with timeout 300  (sample.feature:4)"))
        (should (str/includes? result ";; When running the action  (sample.feature:5)"))
        (should (str/includes? result "(g/with-step* \"Given a project alpha with timeout 300\" \"sample.feature\" 4"))))

    (it "returns nil when tag filtering removes every scenario"
      (let [config {:step-namespaces ['gherclj.generator-spec]
                    :exclude-tags ["slow"]
                    :framework :clojure/speclj}
            ir {:feature "Sample feature"
                :source "sample.feature"
                :scenarios [{:scenario "Slow only"
                             :tags ["slow"]
                             :steps [{:type :given :text "a project alpha with timeout 300"}]}]}]
        (should-be-nil (gen/generate-spec config ir))))

    (it "includes wip-tagged scenarios when no tag filters are configured"
      (let [config {:step-namespaces ['gherclj.generator-spec]
                    :framework :clojure/speclj}
            ir {:feature "Sample feature"
                :source "sample.feature"
                :scenarios [{:scenario "Ready"
                             :steps [{:type :given :text "a project alpha with timeout 300"}]}
                            {:scenario "Not ready"
                             :tags ["wip"]
                             :steps [{:type :given :text "a project alpha with timeout 300"}]}]}
            result (gen/generate-spec config ir)]
        (should (str/includes? result "(it \"Ready\""))
        (should (str/includes? result "(it \"Not ready\""))))

    (it "treats wip like any other tag when included"
      (let [config {:step-namespaces ['gherclj.generator-spec]
                    :include-tags ["wip"]
                    :framework :clojure/speclj}
            ir {:feature "Sample feature"
                :source "sample.feature"
                :scenarios [{:scenario "Ready"
                             :steps [{:type :given :text "a project alpha with timeout 300"}]}
                            {:scenario "Not ready"
                             :tags ["wip"]
                             :steps [{:type :given :text "a project alpha with timeout 300"}]}]}
            result (gen/generate-spec config ir)]
        (should-not (str/includes? result "(it \"Ready\""))
        (should (str/includes? result "(it \"Not ready\""))))

    (it "includes helper imports referenced only by background steps"
      (let [config {:step-namespaces ['gherclj.generator-spec 'gherclj.sample.app-steps]
                    :framework :clojure/speclj}
            ir {:feature "Sample feature"
                :source "sample.feature"
                :background {:steps [{:type :given :text "a user \"alice\""}]}
                :scenarios [{:scenario "Does the thing"
                             :steps [{:type :when :text "running the action"}
                                     {:type :then :text "the result should be ok"}]}]}
             result (gen/generate-spec config ir)]
        (should (str/includes? result "[gherclj.sample.app-steps :as app-steps]"))
        (should (str/includes? result "(app-steps/create-adventurer \"alice\")")))))

  (context "rules and nested backgrounds"

    (it "prepends feature then rule background steps for a rule scenario"
      (let [config {:step-namespaces ['gherclj.generator-spec 'gherclj.sample.app-steps]
                    :framework :clojure/speclj}
            ir {:feature "Nested"
                :source "nested.feature"
                :background {:steps [{:type :given :text "a user \"admin\"" :line 3}]}
                :scenarios [{:scenario "Under rule"
                             :rule "Client blogs"
                             :rule-background {:steps [{:type :given :text "a user \"client\"" :line 8}]}
                             :steps [{:type :when :text "running the action" :line 10}
                                     {:type :then :text "the result should be ok" :line 11}]}]}
            result (gen/generate-spec config ir)]
        (should (str/includes? result "create-adventurer \"admin\""))
        (should (str/includes? result "create-adventurer \"client\""))
        (should (str/includes? result "run-action"))
        ;; admin (feature bg) before client (rule bg)
        (should (< (str/index-of result "create-adventurer \"admin\"")
                   (str/index-of result "create-adventurer \"client\""))))))

  (context "generate-spec with tables and doc-strings"

    (it "generates spec with table step"
      (let [config {:step-namespaces ['gherclj.generator-spec]
                    :framework :clojure/speclj}
            ir {:feature "Tables"
                :source "tables.feature"
                :scenarios [{:scenario "With table"
                             :line 3
                             :steps [{:type :given :text "a table of projects:" :line 4
                                      :table {:headers ["name"]
                                              :rows [["alpha"]]
                                              :header-line 5
                                              :row-lines [6]}}]}]}
            result (gen/generate-spec config ir)]
        (should (str/includes? result "setup-table"))
        (should (str/includes? result ":headers"))
        (should (str/includes? result ";; Given a table of projects:  (tables.feature:4)"))
        (should (str/includes? result ";;   | name |  (tables.feature:5)"))
        (should (str/includes? result ";;   | alpha |  (tables.feature:6)"))))

    (it "hands an int column's cells to the helper as strings, never coerced"
      (let [config {:step-namespaces ['gherclj.generator-spec]
                    :framework :clojure/speclj}
            ir {:feature "Crew" :source "crew.feature"
                :scenarios [{:scenario "ages" :steps [(crew-step 3 ["name" "age"] ["Ann" "4"])]}]}
            result (gen/generate-spec config ir)]
        (should (str/includes? result ":rows [[\"Ann\" \"4\"]]"))))

    (it "hands a row step's helper a plain map, no line keys"
      (let [config {:step-namespaces ['gherclj.generator-spec]
                    :framework :clojure/speclj}
            ir {:feature "Ship" :source "ship.feature"
                :scenarios [{:scenario "aboard" :steps [(ship-step 3 ["name" "Folly"] ["decks" "3"])]}]}
            result (gen/generate-spec config ir)]
        (should (str/includes? result "(generator-spec/setup-table {\"name\" \"Folly\", \"decks\" \"3\"})"))
        (should (str/includes? result ";;   | name | Folly |  (ship.feature:4)"))
        (should-not (str/includes? result ":header-line"))))

    (it "generates spec with doc-string step"
      (let [config {:step-namespaces ['gherclj.generator-spec]
                    :framework :clojure/speclj}
            ir {:feature "Docs"
                :source "docs.feature"
                :scenarios [{:scenario "With doc"
                             :steps [{:type :then :text "the result should be ok"
                                      :doc-string "some content"}]}]}
            result (gen/generate-spec config ir)]
        (should (str/includes? result "check-result"))
        (should (str/includes? result "some content"))))))
