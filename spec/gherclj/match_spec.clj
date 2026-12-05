(ns gherclj.match-spec
  (:require [cheshire.core :as json]
            [clojure.string :as str]
            [gherclj.match :as match]
            [speclj.core :refer :all]))

(def sample-steps
  [{:type :given
    :template "a user {name:string}"
    :regex #"^a user (.+)$"
    :helper-ref 'app-steps/create-adventurer
    :ns 'gherclj.sample.app-steps
    :file "spec/gherclj/sample/app_steps.clj"
    :line 10
    :doc nil
    :bindings [{:name "name" :type "string" :coerce identity}]}
   {:type :when
    :template "the user logs in"
    :regex #"^the user logs in$"
    :helper-ref 'app-steps/perform-login
    :ns 'gherclj.sample.app-steps
    :file "spec/gherclj/sample/app_steps.clj"
    :line 14
    :doc nil
    :bindings []}
   {:type :given
    :template "the heroes:"
    :regex #"^the heroes:$"
    :helper-ref 'table-steps/heroes
    :ns 'gherclj.sample.table-steps
    :file "spec/gherclj/sample/table_steps.clj"
    :line 20
    :doc "Who is in the party."
    :columns [{:name "name" :description "who it is" :required true}
              {:name "hp" :description "hit points" :required false :type :int}]
    :bindings []}
   {:type :given
    :template "a game at the door:"
    :regex #"^a game at the door:$"
    :helper-ref 'row-steps/game
    :ns 'gherclj.sample.row-steps
    :file "spec/gherclj/sample/row_steps.clj"
    :line 19
    :doc "The game the scenario plays."
    :rows [{:name "heroes" :description "who is at the door" :required true}]
    :bindings []}
   {:type :when
    :template "{who} says:"
    :regex #"^(.+) says:$"
    :helper-ref 'row-steps/says
    :ns 'gherclj.sample.row-steps
    :file "spec/gherclj/sample/row_steps.clj"
    :line 25
    :doc "A hero speaks."
    :declared-doc-string "the hero's words"
    :bindings [{:name "who" :type "word" :coerce identity}]}])

(describe "Match"

  (context "usage"

    (it "describes the match subcommand and its options"
      (let [text (match/usage-message)]
        (should (str/includes? text "gherclj match"))
        (should (str/includes? text "--step-namespaces"))
        (should (str/includes? text "--json"))
        (should (str/includes? text "--edn"))
        (should (str/includes? text "--no-color")))))

  (context "parse-phrase"

    (it "strips a leading Given keyword"
      (should= "a user \"alice\""
               (match/parse-phrase "Given a user \"alice\"")))

    (it "strips a leading And keyword"
      (should= "the user logs in"
               (match/parse-phrase "And the user logs in")))

    (it "leaves a bare phrase unchanged"
      (should= "the user logs in"
               (match/parse-phrase "the user logs in"))))

  (context "analyze"

    (it "matches a single registered step regardless of feature-side keyword"
      (let [report (match/analyze sample-steps "Given the user logs in")]
        (should= :matched (:match-status report))
        (should= "the user logs in" (:phrase report))
        (should= 1 (count (:matches report)))
        (should= :when (:type (first (:matches report))))))

    (it "reports no-match when no registered step matches"
      (let [report (match/analyze sample-steps "When the dragon arrives")]
        (should= :no-match (:match-status report))))

    (it "reports ambiguous when more than one stepdef matches the phrase"
      (let [steps [{:name "login-a" :type :given :template "the user logs in" :regex #"^the user logs in$" :ns 'test :file "x" :line 1 :doc nil :bindings []}
                   {:name "login-b" :type :when :template "the user logs in" :regex #"^the user logs in$" :ns 'test :file "x" :line 2 :doc nil :bindings []}]
            report (match/analyze steps "the user logs in")]
        (should= :ambiguous (:match-status report))
        (should= 2 (count (:matches report))))))

  (context "declared columns"

    (it "carries the matched step's columns"
      (let [report (match/analyze sample-steps "Given the heroes:")]
        (should= ["name" "hp"] (mapv :name (get-in report [:matches 0 :columns])))))

    (it "carries no columns for a step that declares none"
      (let [report (match/analyze sample-steps "When the user logs in")]
        (should= [] (get-in report [:matches 0 :columns]))))

    (it "renders the matched step's columns"
      (let [output (match/render (match/build-data (match/analyze sample-steps "Given the heroes:")))]
        (should (str/includes? output (str "Columns:\n"
                                           "  name *  who it is\n"
                                           "  hp      hit points\n"
                                           "          whole number")))))

    (it "wraps the matched step's columns to 80 characters, counting their indent"
      (let [steps [{:name "weather" :type :given :template "the weather:" :regex #"^the weather:$"
                    :ns 'test :file "x" :line 1 :doc nil :bindings []
                    :columns [{:name "sky" :required false
                               :description "what the sky looks like from the door, which the narrator sees"
                               :values ["clear" "cloudy" "overcast" "drizzle" "rain" "downpour" "storm"
                                        "fog" "mist" "snow" "sleet" "hail" "wind"]}]}]
            lines (str/split-lines (match/render (match/build-data (match/analyze steps "the weather:"))))]
        (should (some #{"  sky  what the sky looks like from the door, which the narrator sees"} lines))
        (should (some #{"       one of: clear | cloudy | overcast | drizzle | rain | downpour | storm |"} lines))
        (should (some #{"       fog | mist | snow | sleet | hail | wind"} lines))
        (should (every? #(<= (count %) 80) lines))))

    (it "renders no columns section for a step that declares none"
      (let [output (match/render (match/build-data (match/analyze sample-steps "When the user logs in")))]
        (should-not (str/includes? output "Columns:")))))

  (context "declared rows and doc-string"

    (it "carries the matched step's rows"
      (let [report (match/analyze sample-steps "Given a game at the door:")]
        (should= [{:name "heroes" :description "who is at the door" :required true :type nil :values nil}]
                 (get-in report [:matches 0 :rows]))
        (should-be-nil (get-in report [:matches 0 :doc-string]))))

    (it "carries the matched step's doc-string description"
      (let [report (match/analyze sample-steps "When Finn says:")]
        (should= "the hero's words" (get-in report [:matches 0 :doc-string]))
        (should= [] (get-in report [:matches 0 :rows]))))

    (it "renders the matched step's rows"
      (let [output (match/render (match/build-data (match/analyze sample-steps "Given a game at the door:")))]
        (should (str/includes? output "Rows:\n  heroes *  who is at the door"))
        (should-not (str/includes? output "Doc-string:"))))

    (it "renders the matched step's doc-string description"
      (let [output (match/render (match/build-data (match/analyze sample-steps "When Finn says:")))]
        (should (str/includes? output "Doc-string: the hero's words"))
        (should-not (str/includes? output "Rows:")))))

  (context "build-data"

    (it "builds a matched report with bound values"
      (let [report (match/build-data {:phrase "a user \"alice\""
                                      :match-status :matched
                                      :matches [{:type :given
                                                 :phrase "a user {name:string}"
                                                 :regex false
                                                 :helper-ref "app-steps/create-adventurer"
                                                 :ns 'gherclj.sample.app-steps
                                                 :file "app_steps.clj"
                                                 :line 10
                                                 :doc nil
                                                 :bindings [{:name "name" :type "string" :value "alice"}]}]})]
        (should= "match" (:command report))
        (should= :matched (:match-status report))
        (should= "alice" (get-in report [:matches 0 :bindings 0 :value])))))

  (context "renderers"

    (it "renders pretty json output"
      (let [output (match/render-json {:gherclj-version "1.0.0"
                                       :command "match"
                                       :phrase "a user \"alice\""
                                       :match-status :matched
                                       :matches [{:type :given :phrase "a user {name:string}" :regex false :helper-ref "foo" :ns 'foo :file "app_steps.clj" :line 10 :doc nil :bindings [{:name "name" :type "string" :value "alice"}]}]})
            parsed (json/parse-string output keyword)]
        (should (str/includes? output "\n"))
        (should= "match" (:command parsed))
        (should= "matched" (:match-status parsed))
        (should= "alice" (get-in parsed [:matches 0 :bindings 0 :value]))))

    (it "renders pretty edn output"
      (let [output (match/render-edn {:gherclj-version "1.0.0"
                                      :command "match"
                                      :phrase "a user \"alice\""
                                      :match-status :matched
                                      :matches []})
            parsed (read-string output)]
        (should (str/includes? output "\n"))
        (should= :matched (:match-status parsed))))))
