(ns gherclj.catalog-spec
  (:require [cheshire.core :as json]
            [clojure.string :as str]
             [gherclj.catalog :as catalog]
             [speclj.core :refer :all]))

(describe "Catalog"

  (context "usage"

    (it "describes the steps subcommand and its options"
      (let [text (catalog/usage-message)]
        (should (str/includes? text "gherclj steps"))
        (should (str/includes? text "--given"))
        (should (str/includes? text "--when"))
        (should (str/includes? text "--then"))
        (should (str/includes? text "--json"))
        (should (str/includes? text "--edn"))
        (should (str/includes? text "--no-color"))
        (should (str/includes? text "--step-namespaces")))))

  (context "render-output"

    (it "groups steps by type and prints source locations"
      (let [output (catalog/render [{:type :when
                                     :template "the user logs in"
                                     :file "/tmp/app_steps.clj"
                                     :line 8}
                                    {:type :given
                                     :template "a user {name:string}"
                                     :file "/tmp/app_steps.clj"
                                     :line 4}
                                    {:type :then
                                     :template "the response should be {status:int}"
                                     :file "/tmp/app_steps.clj"
                                     :line 12}]
                                   {:color? false})]
        (should (str/includes? output "Given:"))
        (should (str/includes? output "When:"))
        (should (str/includes? output "Then:"))
        (should (str/includes? output "a user {name:string}  (app_steps.clj:4)"))
        (should (str/includes? output "the user logs in  (app_steps.clj:8)"))
        (should (str/includes? output "the response should be {status:int}  (app_steps.clj:12)"))))

    (it "prints a docstring on the line after the entry"
      (let [output (catalog/render [{:type :given
                                     :template "a bare step with no doc"
                                     :file "/tmp/step_docstrings.clj"
                                     :line 5}
                                    {:type :given
                                     :template "a documented step"
                                     :doc "Sets :crew atom - does NOT write disk."
                                     :file "/tmp/step_docstrings.clj"
                                     :line 8}]
                                   {:color? false})]
        (should (str/includes? output "a documented step  (step_docstrings.clj:8)\n  Sets :crew atom - does NOT write disk."))
        (should (str/includes? output "a bare step with no doc  (step_docstrings.clj:5)\na documented step  (step_docstrings.clj:8)"))))

    (it "filters steps by keyword against phrase and docstring"
      (let [steps [{:type :given :template "a user {name:string}" :file "/tmp/app_steps.clj" :line 4}
                   {:type :when :template "the user logs in" :file "/tmp/app_steps.clj" :line 8}
                   {:type :given :template "a documented step"
                    :doc "Sets :crew atom - does NOT write disk."
                    :file "/tmp/step_docstrings.clj" :line 11}]]
        (should= ["a user {name:string}" "the user logs in"]
                 (mapv :template (catalog/filter-steps steps {:keyword "user"})))
        (should= ["a documented step"]
                 (mapv :template (catalog/filter-steps steps {:keyword "disk"})))))

    (it "prints a table step's columns under its docstring"
      (let [output (catalog/render [{:type :given
                                     :template "the heroes:"
                                     :doc "Who is in the party."
                                     :columns [{:name "name" :description "who it is" :required true}
                                               {:name "hp" :description "hit points" :required false :type :int}]
                                     :file "/tmp/table_steps.clj"
                                     :line 20}]
                                   {:color? false})]
        (should= (str "Given:\n"
                      "the heroes:  (table_steps.clj:20)\n"
                      "  Who is in the party.\n"
                      "  columns\n"
                      "    name *  who it is\n"
                      "    hp      hit points\n"
                      "            whole number")
                 output)))

    (it "prints no columns section for a step that declares none"
      (let [output (catalog/render [{:type :given :template "the log:"
                                     :file "/tmp/table_steps.clj" :line 30}]
                                   {:color? false})]
        (should-not (str/includes? output "columns"))))

    (it "filters steps by keyword against declared columns"
      (let [steps [{:type :given :template "the heroes:" :file "/tmp/t.clj" :line 4
                    :columns [{:name "hp" :description "hit points" :required false}]}
                   {:type :given :template "the log:" :file "/tmp/t.clj" :line 8}]]
        (should= ["the heroes:"]
                 (mapv :template (catalog/filter-steps steps {:keyword "hp"})))))

    (it "carries each step's columns in the structured data"
      (let [data (catalog/build-data [{:type :given :template "the heroes:" :helper-ref 'h/heroes
                                       :ns 'h :file "h.clj" :line 4
                                       :columns [{:name "hp" :description "hit points" :required false :type :int}]}
                                      {:type :given :template "the log:" :helper-ref 'h/log
                                       :ns 'h :file "h.clj" :line 8}]
                                     {})]
        (should= [[{:name "hp" :description "hit points" :required false :type :int :values nil}] []]
                 (mapv :columns (:steps data)))))

    (it "renders columns in json machine output"
      (let [output (catalog/render-json {:command "steps"
                                         :steps [{:type :given :phrase "the heroes:" :ns 'h
                                                  :columns [{:name "hp" :description "hit points"
                                                             :required false :type :int :values nil}]}]})
            parsed (json/parse-string output keyword)]
        (should= [{:name "hp" :description "hit points" :required false :type "int" :values nil}]
                 (get-in parsed [:steps 0 :columns]))))

    (it "prints a row step's words under its docstring"
      (let [output (catalog/render [{:type :given
                                     :template "a game at the door:"
                                     :doc "The game the scenario plays."
                                     :rows [{:name "heroes" :description "who is at the door" :required true}
                                            {:name "scenes" :description "how long it runs" :required false :type :int}]
                                     :file "/tmp/row_steps.clj"
                                     :line 20}]
                                   {:color? false})]
        (should= (str "Given:\n"
                      "a game at the door:  (row_steps.clj:20)\n"
                      "  The game the scenario plays.\n"
                      "  rows\n"
                      "    heroes *  who is at the door\n"
                      "    scenes    how long it runs\n"
                      "              whole number")
                 output)))

    (it "prints a doc-string step's description under its docstring"
      (let [output (catalog/render [{:type :when
                                     :template "{who} says:"
                                     :doc "A hero speaks."
                                     :declared-doc-string "the hero's words"
                                     :file "/tmp/row_steps.clj"
                                     :line 26}]
                                   {:color? false})]
        (should= (str "When:\n"
                      "{who} says:  (row_steps.clj:26)\n"
                      "  A hero speaks.\n"
                      "  doc-string  the hero's words")
                 output)))

    (it "filters steps by keyword against declared rows, not doc-string descriptions"
      (let [steps [{:type :given :template "a game at the door:" :file "/tmp/t.clj" :line 4
                    :rows [{:name "scenes" :description "how long it runs" :required false}]}
                   {:type :when :template "{who} says:" :file "/tmp/t.clj" :line 8
                    :declared-doc-string "the hero's words"}]]
        (should= ["a game at the door:"]
                 (mapv :template (catalog/filter-steps steps {:keyword "scenes"})))
        (should= []
                 (mapv :template (catalog/filter-steps steps {:keyword "words"})))))

    (it "filters steps by keyword against declared names, not their descriptions or allowed values"
      (let [steps [{:type :given :template "the weather:" :file "/tmp/t.clj" :line 4
                    :columns [{:name "sky" :description "what the narrator sees" :required false
                               :values ["clear" "drizzle"]}]}]]
        (should= ["the weather:"] (mapv :template (catalog/filter-steps steps {:keyword "SKY"})))
        (should= [] (mapv :template (catalog/filter-steps steps {:keyword "narrator"})))
        (should= [] (mapv :template (catalog/filter-steps steps {:keyword "drizzle"})))))

    (it "wraps a long doc-string description at 80 characters"
      (let [output (catalog/render [{:type :when :template "{who} says:"
                                     :declared-doc-string (str "the hero's words, which the narrator reads aloud "
                                                               "in the voice the hero was given at the start")
                                     :file "/tmp/row_steps.clj" :line 26}]
                                   {:color? false})]
        (should= (str "When:\n"
                      "{who} says:  (row_steps.clj:26)\n"
                      "  doc-string  the hero's words, which the narrator reads aloud in the voice the\n"
                      "              hero was given at the start")
                 output)))

    (it "keeps a step docstring of exactly 80 characters, counting its indent, on one line"
      (let [doc (str "a " (apply str (repeat 76 "x")))
            lines (str/split-lines (catalog/render [{:type :given :template "the forecast is read" :doc doc
                                                     :file "/tmp/t.clj" :line 4}]
                                                   {:color? false}))]
        (should= [(str "  " doc)] (drop 2 lines))
        (should= 80 (count (nth lines 2)))))

    (it "wraps a step docstring one past 80 characters at its indent"
      (let [doc (str "a " (apply str (repeat 77 "x")))]
        (should= (str "Given:\n"
                      "the forecast is read  (t.clj:4)\n"
                      "  a\n"
                      "  " (apply str (repeat 77 "x")))
                 (catalog/render [{:type :given :template "the forecast is read" :doc doc
                                   :file "/tmp/t.clj" :line 4}]
                                 {:color? false}))))

    (it "styles every line of a wrapped step docstring"
      (let [doc (str "a " (apply str (repeat 77 "x")))
            output (catalog/render [{:type :given :template "the forecast is read" :doc doc
                                     :file "/tmp/t.clj" :line 4}]
                                   {:color? true})]
        (should (str/includes? output "\n  \u001b[3;33ma\u001b[0m\n"))
        (should (str/includes? output (str "\n  \u001b[3;33m" (apply str (repeat 77 "x")) "\u001b[0m")))))

    (it "wraps declared words to 80 characters, counting their indent"
      (let [output (catalog/render [{:type :given :template "the weather:"
                                     :columns [{:name "sky" :required false
                                                :description (str "what the sky looks like from the door, which the "
                                                                  "narrator mentions when a scene opens outdoors")}]
                                     :file "/tmp/t.clj" :line 4}]
                                   {:color? false})
            lines (str/split-lines output)]
        (should= "    sky  what the sky looks like from the door, which the narrator mentions when"
                 (nth lines 3))
        (should= 80 (count (nth lines 3)))
        (should= "         a scene opens outdoors" (nth lines 4))))

    (it "carries each step's rows and doc-string in the structured data"
      (let [data (catalog/build-data [{:type :given :template "a game at the door:" :helper-ref 'h/game
                                       :ns 'h :file "h.clj" :line 4
                                       :rows [{:name "scenes" :description "how long it runs" :required false :type :int}]}
                                      {:type :when :template "{who} says:" :helper-ref 'h/says
                                       :ns 'h :file "h.clj" :line 8 :declared-doc-string "the hero's words"}]
                                     {})]
        (should= [[{:name "scenes" :description "how long it runs" :required false :type :int :values nil}] []]
                 (mapv :rows (:steps data)))
        (should= [nil "the hero's words"] (mapv :doc-string (:steps data)))))

    (it "filters steps by selected types additively"
      (let [steps [{:type :given :template "a user {name:string}" :file "/tmp/app_steps.clj" :line 4}
                   {:type :when :template "the user logs in" :file "/tmp/app_steps.clj" :line 8}
                   {:type :then :template "the response should be {status:int}" :file "/tmp/app_steps.clj" :line 12}]]
        (should= ["a user {name:string}"]
                 (mapv :template (catalog/filter-steps steps {:types #{:given}})))
        (should= ["a user {name:string}" "the user logs in"]
                 (mapv :template (catalog/filter-steps steps {:types #{:given :when}})))
        (should= ["a user {name:string}" "the user logs in" "the response should be {status:int}"]
                 (mapv :template (catalog/filter-steps steps {})))))

    (it "colorizes catalog output by default"
      (let [output (catalog/render [{:type :given
                                     :template "a documented step"
                                     :doc "Sets :crew atom - does NOT write disk."
                                     :file "/tmp/app_steps.clj"
                                     :line 4}])]
        (should (re-find #"\u001b\[[0-9;]*m" output))))

    (it "disables color codes when requested"
      (let [output (catalog/render [{:type :given
                                     :template "a documented step"
                                     :doc "Sets :crew atom - does NOT write disk."
                                     :file "/tmp/app_steps.clj"
                                     :line 4}]
                                    {:color? false})]
        (should-not (re-find #"\u001b\[[0-9;]*m" output))))

    (it "builds structured catalog data with sorted step entries"
      (let [data (catalog/build-data [{:type :when
                                       :template "the user logs in"
                                       :helper-ref 'app-steps/enter-the-realm
                                       :ns 'gherclj.sample.app-steps
                                       :file "spec/gherclj/sample/app_steps.clj"
                                       :line 11
                                       :bindings []}
                                      {:type :given
                                       :template "a user {name:string}"
                                       :helper-ref 'app-steps/create-adventurer
                                       :ns 'gherclj.sample.app-steps
                                       :file "spec/gherclj/sample/app_steps.clj"
                                       :line 10
                                       :bindings [{:name "name" :type "string"}]}]
                                     {})]
        (should= "steps" (:command data))
        (should= [:given :when] (mapv :type (:steps data)))
        (should= [{:name "name" :type "string"}] (:bindings (first (:steps data))))))

    (it "renders pretty json machine output"
      (let [output (catalog/render-json {:gherclj-version "1.0.0"
                                         :command "steps"
                                         :steps [{:type :given
                                                  :phrase "a user {name:string}"
                                                  :regex false
                                                  :helper-ref "app-steps/create-adventurer"
                                                  :ns "gherclj.sample.app-steps"
                                                  :file "spec/gherclj/sample/app_steps.clj"
                                                  :line 10
                                                  :doc nil
                                                  :bindings [{:name "name" :type "string"}]}]})
            parsed (json/parse-string output keyword)]
        (should (str/includes? output "\n"))
        (should= "steps" (:command parsed))
        (should= "given" (get-in parsed [:steps 0 :type]))))

    (it "renders pretty edn machine output"
      (let [output (catalog/render-edn {:gherclj-version "1.0.0"
                                        :command "steps"
                                        :steps [{:type :given :phrase "a user {name:string}"}]})
            parsed (read-string output)]
        (should (str/includes? output "\n"))
        (should= "steps" (:command parsed))
        (should= :given (get-in parsed [:steps 0 :type]))))))
