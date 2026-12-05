(ns gherclj.core-spec
  (:require [speclj.core :refer :all]
            [clojure.string :as str]
            [gherclj.core :as core :refer [defgiven defwhen defthen helper! column row doc-string]]
            [gherclj.lifecycle :as lifecycle]))

(helper! gherclj.core-spec)

;; Sample helpers (real defns) and step routing entries

(defn setup-project [_slug _timeout] :setup-result)
(defn documented-setup [] :documented-setup-result)
(defn check-zombies [] :action-result)
(defn poll-docs [] :documented-action-result)
(defn assert-zombie [_session-id _reason] :assert-result)
(defn assert-docs [] :documented-assert-result)
(defn assert-headers [_headers-str] :regex-result)

(defgiven "a project {slug:string} with timeout {timeout:int}" core-spec/setup-project)
(defgiven "a documented project step" core-spec/documented-setup
  "Sets project state in memory.")
(defwhen  "checking for zombies" core-spec/check-zombies)
(defwhen  "waiting for the project docs" core-spec/poll-docs
  "Polls for up to 2s.")
(defthen  "session {session-id:string} should be a zombie with reason {reason:string}" core-spec/assert-zombie)
(defthen  "the project docs should match" core-spec/assert-docs
  "Matches within 2s timeout.")
(defthen  #"^the output should contain headers (.+)$" core-spec/assert-headers)

(defn take-party [_table] :party)
(defn take-turn [_who _table] :turn)
(defn take-loot [_table] :loot)

(def creature-columns [(column "name" "who it is" :required)
                       (column "hp" "hit points" :int)])

(defgiven "the party:" core-spec/take-party
  "Who is in the party."
  creature-columns
  (column "kind" "what sort of hero"))
(defwhen  "{who} takes a turn:" core-spec/take-turn
  "What a hero does."
  (column "does" "what is done" :required :one-of ["moves" "attacks"]))
(defthen  "the loot should be:" core-spec/take-loot
  (column "item" "what was found"))

(defn take-door [_words] :door)
(defn take-words [_who _text] :words)

(defgiven "a game at the door:" core-spec/take-door
  "The game the scenario plays."
  (row "heroes" "who is at the door" :required)
  (row "scenes" "how long it runs" :int))
(defwhen  "{who} says:" core-spec/take-words
  "A hero speaks."
  (doc-string "the hero's words"))

(defn- root-message
  "The message of the innermost cause of what f throws, or nil."
  [f]
  (try (f)
       nil
       (catch Throwable t
         (loop [t t]
           (if-let [cause (.getCause t)] (recur cause) (.getMessage t))))))

(describe "Core"

  (context "defgiven"

    (it "registers a :given step keyed by helper-ref"
      (let [steps (core/steps-in-ns 'gherclj.core-spec)
            step (first (filter #(= 'core-spec/setup-project (:helper-ref %)) steps))]
        (should-not-be-nil step)
        (should= :given (:type step))
        (should= "a project {slug:string} with timeout {timeout:int}" (:template step))
        (should-be-nil (:doc step))))

    (it "stores an optional docstring on the registered step"
      (let [steps (core/steps-in-ns 'gherclj.core-spec)
            step (first (filter #(= 'core-spec/documented-setup (:helper-ref %)) steps))]
        (should-not-be-nil step)
        (should= "Sets project state in memory." (:doc step)))))

  (context "defwhen"

    (it "registers a :when step"
      (let [steps (core/steps-in-ns 'gherclj.core-spec)
            step (first (filter #(= 'core-spec/check-zombies (:helper-ref %)) steps))]
        (should-not-be-nil step)
        (should= :when (:type step))))

    (it "stores an optional docstring for a :when step"
      (let [steps (core/steps-in-ns 'gherclj.core-spec)
            step (first (filter #(= 'core-spec/poll-docs (:helper-ref %)) steps))]
        (should-not-be-nil step)
        (should= "Polls for up to 2s." (:doc step)))))

  (context "defthen"

    (it "registers a :then step"
      (let [steps (core/steps-in-ns 'gherclj.core-spec)
            step (first (filter #(= 'core-spec/assert-zombie (:helper-ref %)) steps))]
        (should-not-be-nil step)
        (should= :then (:type step))))

    (it "stores an optional docstring for a :then step"
      (let [steps (core/steps-in-ns 'gherclj.core-spec)
            step (first (filter #(= 'core-spec/assert-docs (:helper-ref %)) steps))]
        (should-not-be-nil step)
        (should= "Matches within 2s timeout." (:doc step)))))

  (context "column declarations"

    (it "registers no columns for a step that declares none"
      (let [step (first (filter #(= 'core-spec/setup-project (:helper-ref %))
                                (core/steps-in-ns 'gherclj.core-spec)))]
        (should-be-nil (:columns step))))

    (it "registers the columns declared after the docstring"
      (let [step (first (filter #(= 'core-spec/take-turn (:helper-ref %))
                                (core/steps-in-ns 'gherclj.core-spec)))]
        (should= "What a hero does." (:doc step))
        (should= [{:name "does" :description "what is done" :required true
                   :values ["moves" "attacks"]}]
                 (:columns step))))

    (it "flattens a shared group of columns into the step's list"
      (let [step (first (filter #(= 'core-spec/take-party (:helper-ref %))
                                (core/steps-in-ns 'gherclj.core-spec)))]
        (should= ["name" "hp" "kind"] (mapv :name (:columns step)))))

    (it "accepts columns without a docstring"
      (let [step (first (filter #(= 'core-spec/take-loot (:helper-ref %))
                                (core/steps-in-ns 'gherclj.core-spec)))]
        (should-be-nil (:doc step))
        (should= ["item"] (mapv :name (:columns step))))))

  (context "row and doc-string declarations"

    (it "registers the rows declared after the docstring"
      (let [step (first (filter #(= 'core-spec/take-door (:helper-ref %))
                                (core/steps-in-ns 'gherclj.core-spec)))]
        (should= "The game the scenario plays." (:doc step))
        (should= [{:name "heroes" :description "who is at the door" :required true}
                  {:name "scenes" :description "how long it runs" :required false :type :int}]
                 (:rows step))
        (should-be-nil (:columns step))
        (should-be-nil (:declared-doc-string step))))

    (it "registers a declared doc-string's description"
      (let [step (first (filter #(= 'core-spec/take-words (:helper-ref %))
                                (core/steps-in-ns 'gherclj.core-spec)))]
        (should= "the hero's words" (:declared-doc-string step))
        (should-be-nil (:rows step))))

    (it "registers no rows or doc-string for a step that declares none"
      (let [step (first (filter #(= 'core-spec/setup-project (:helper-ref %))
                                (core/steps-in-ns 'gherclj.core-spec)))]
        (should-not (contains? step :rows))
        (should-not (contains? step :declared-doc-string))))

    (it "refuses a step declaring both columns and rows when its namespace loads"
      (should= "\"a muddle:\" declares columns and rows; a step takes one or the other"
               (root-message
                 #(load-string
                    (str "(ns gherclj.core-spec.both-kinds"
                         "  (:require [gherclj.core :refer [defgiven column row]]))"
                         "(defgiven \"a muddle:\" both-kinds/muddle"
                         "  (column \"name\" \"who it is\")"
                         "  (row \"scenes\" \"how long it runs\"))"))))
      (should= [] (core/steps-in-ns 'gherclj.core-spec.both-kinds)))

    (it "refuses a step declaring a column twice when its namespace loads, naming the step"
      (should= "\"{who} acts:\" declares column \"to\" twice"
               (root-message
                 #(load-string
                    (str "(ns gherclj.core-spec.twice"
                         "  (:require [gherclj.core :refer [defwhen column]]))"
                         "(defwhen \"{who} acts:\" twice/acts"
                         "  (column \"to\" \"a target\")"
                         "  (column \"to\" \"a square\"))"))))
      (should= [] (core/steps-in-ns 'gherclj.core-spec.twice)))

    (it "refuses a column whose description is missing when its namespace loads"
      (should= "column \"a\": the description is missing (it comes before the options)"
               (root-message
                 #(load-string
                    (str "(ns gherclj.core-spec.no-description"
                         "  (:require [gherclj.core :refer [defgiven column]]))"
                         "(defgiven \"the as:\" no-description/as"
                         "  (column \"a\" :required))"))))))

  (context "loading a step namespace twice"

    (it "registers each step and helper once"
      (let [source (str "(ns gherclj.core-spec.reloaded"
                        "  (:require [gherclj.core :refer [defgiven defwhen helper!]]))"
                        "(helper! gherclj.core-spec.reloaded)"
                        "(defgiven \"a door\" reloaded/door)"
                        "(defwhen #\"^the door opens$\" reloaded/opens)")]
        (load-string source)
        (load-string source)
        (should= ["a door" "^the door opens$"]
                 (mapv #(or (:template %) (str (:regex %))) (core/steps-in-ns 'gherclj.core-spec.reloaded)))
        (should= ['gherclj.core-spec.reloaded] (core/helper-imports-in-ns 'gherclj.core-spec.reloaded))))

    (it "keeps two steps that share a phrase on different lines, so ambiguity is still found"
      (load-string (str "(ns gherclj.core-spec.same-phrase"
                        "  (:require [gherclj.core :refer [defgiven]]))\n"
                        "(defgiven \"a door\" same-phrase/door)\n"
                        "(defgiven \"a door\" same-phrase/other-door)"))
      (should= 2 (count (core/steps-in-ns 'gherclj.core-spec.same-phrase))))

    (it "records the line each step is defined on, with or without a docstring"
      (load-string (str "(ns gherclj.core-spec.lines"
                        "  (:require [gherclj.core :refer [defgiven defwhen defthen]]))\n"
                        "(defgiven \"a door\" lines/door)\n"
                        "(defwhen \"it opens\" lines/opens \"Opens it.\")\n"
                        "(defthen \"it is open\" lines/open?)"))
      (should= [2 3 4] (mapv :line (core/steps-in-ns 'gherclj.core-spec.lines))))

    (it "adds a registry value once"
      (should= ["a"] (core/conj-once nil "a"))
      (should= ["a" "b"] (core/conj-once ["a" "b"] "a"))
      (should= ["a" "b"] (core/conj-once ["a"] "b"))))

  (context "raw regex escape hatch"

    (it "accepts a regex pattern instead of a template string"
      (let [steps (core/steps-in-ns 'gherclj.core-spec)
            step (first (filter #(= 'core-spec/assert-headers (:helper-ref %)) steps))]
        (should-not-be-nil step)
        (should-be-nil (:template step))
        (should-not-be-nil (:regex step)))))

  (context "step renderer"

    (it "produces a form invoking the helper-ref with matched args"
      (let [steps (core/collect-steps ['gherclj.core-spec])
            classified (core/classify-step steps "a project \"alpha\" with timeout 300")
            renderer (:renderer classified)]
        (should= '(core-spec/setup-project "alpha" 300)
                 (apply renderer (:args classified))))))

  (context "helper imports"

    (it "records the namespace declared via helper!"
      (should (some #{'gherclj.core-spec} (core/helper-imports-in-ns 'gherclj.core-spec)))))

  (context "classify-step"

    (it "returns all matches for an ambiguous phrase without throwing"
      (let [steps [{:name "greet-any" :regex #"^hello (\S+)$"
                    :bindings [{:name "name" :type "word" :coerce identity}]
                    :ns 'test :type :given}
                   {:name "greet-world" :regex #"^hello world$"
                    :ns 'test :type :given}]
            matches (core/classify-all steps "hello world")]
        (should= ["greet-any" "greet-world"] (mapv :name matches))))

    (it "matches type-blind — Cucumber-style — so the keyword on the registration is narrative only"
      (let [steps [{:name "login" :regex #"^the user logs in$" :ns 'test :type :given}]]
        (should= "login" (:name (core/classify-step steps "the user logs in")))))

    (it "treats two registrations of the same phrase as ambiguous regardless of type"
      (let [steps [{:name "login-state" :regex #"^the user logs in$" :ns 'test :type :given}
                   {:name "perform-login" :regex #"^the user logs in$" :ns 'test :type :when}]]
        (should-throw RuntimeException
          (core/classify-step steps "the user logs in"))))

    (it "matches step text to a registered step and extracts args"
      (let [steps (core/collect-steps ['gherclj.core-spec])
            result (core/classify-step steps "a project \"alpha\" with timeout 300")]
        (should-not-be-nil result)
        (should= 'gherclj.core-spec (:ns result))
        (should= 'core-spec/setup-project (:helper-ref result))
        (should= ["alpha" 300] (:args result))))

    (it "returns nil for unrecognized step text"
      (let [steps (core/collect-steps ['gherclj.core-spec])
            result (core/classify-step steps "something completely unrecognized")]
        (should-be-nil result)))

    (it "throws on ambiguous matches"
      (let [steps [{:name "greet-any" :regex #"^hello (\S+)$"
                    :bindings [{:name "name" :coerce identity}]
                    :ns 'test :type :given}
                   {:name "greet-world" :regex #"^hello world$"
                    :ns 'test :type :given}]]
        (should-throw RuntimeException
          (core/classify-step steps "hello world")))))

   (context "state management"

     (before (core/reset!))

    (it "starts empty after reset"
      (should= {} (core/get)))

    (it "assoc! sets a key-value"
      (core/assoc! :name "alice")
      (should= "alice" (core/get :name)))

    (it "assoc! sets multiple key-values"
      (core/assoc! :a 1 :b 2)
      (should= 1 (core/get :a))
      (should= 2 (core/get :b)))

    (it "get with default returns default when key missing"
      (should= :nope (core/get :missing :nope)))

    (it "assoc-in! sets nested values"
      (core/assoc-in! [:user :name] "bob")
      (should= "bob" (core/get-in [:user :name])))

    (it "update! applies function to value"
      (core/assoc! :count 0)
      (core/update! :count inc)
      (should= 1 (core/get :count)))

    (it "update-in! applies function to nested value"
      (core/assoc-in! [:stats :hits] 5)
      (core/update-in! [:stats :hits] + 3)
      (should= 8 (core/get-in [:stats :hits])))

    (it "dissoc! removes a key"
      (core/assoc! :temp true)
      (core/dissoc! :temp)
      (should-be-nil (core/get :temp)))

    (it "swap! applies function to entire state"
      (core/swap! merge {:x 1 :y 2})
      (should= 1 (core/get :x))
      (should= 2 (core/get :y)))

     (it "uses the currently bound state atom"
       (let [outer (atom {})
             inner (atom {})]
         (binding [core/*state* outer]
           (core/assoc! :scope :outer)
           (binding [core/*state* inner]
             (core/assoc! :scope :inner)
             (should= :inner (core/get :scope)))
           (should= :outer (core/get :scope)))
         (should= {:scope :outer} @outer)
         (should= {:scope :inner} @inner)))

     (it "reset clears only the currently bound state atom"
       (let [outer (atom {:scope :outer})
             inner (atom {:scope :inner})]
         (binding [core/*state* outer]
           (binding [core/*state* inner]
             (core/reset!)
             (should= {} @inner))
           (should= {:scope :outer} @outer)))))

   (context "framework management"

     (it "stores the active framework outside the scenario state"
       (binding [core/*state* (atom {:user "alice"})
                 core/*framework* nil]
         (core/set-framework! :clojure/test)
         (should= {:user "alice"} (core/get))
         (should= nil (core/get :_framework))
         (should= :clojure/test core/*framework*))))

  (context "lifecycle hooks"

    (before
      (lifecycle/clear!))

    (it "runs registered hooks in registration order"
      (let [events (atom [])
            record! #(swap! events conj %)]
        (core/before-feature (fn [] (record! :first)))
        (core/before-feature (fn [] (record! :second)))

        (lifecycle/run-before-feature-hooks!)

        (should= [:first :second] @events)))

    (it "does not clear registered lifecycle hooks on state reset"
      (let [events (atom [])]
        (core/after-scenario #(swap! events conj :cleanup))

        (core/reset!)
        (lifecycle/run-after-scenario-hooks!)

        (should= [:cleanup] @events))))

  (context "should-include"

    (around [it]
      (binding [core/*framework* nil]
        (it)))

    (it "passes when a string contains the expected substring"
      (core/should-include "Feature" "Missing Feature keyword"))

    (it "fails with expected/actual wording when substring is missing"
      (let [err (try
                  (core/should-include "FeatureXYZ" "Missing Feature keyword")
                  nil
                  (catch Throwable e e))]
        (should-not-be-nil err)
        (should (str/includes? (.getMessage err) "Expected to include:"))
        (should (str/includes? (.getMessage err) "FeatureXYZ"))
        (should (str/includes? (.getMessage err) "Missing Feature keyword"))))

    (it "passes when a collection contains the expected element"
      (core/should-include :b [:a :b :c]))

    (it "should-not-include fails when the substring is present"
      (let [err (try
                  (core/should-not-include "Feature" "Missing Feature keyword")
                  nil
                  (catch Throwable e e))]
        (should-not-be-nil err)
        (should (str/includes? (.getMessage err) "Expected not to include:"))
        (should (str/includes? (.getMessage err) "Feature")))))

  (context "should form capture"

    (around [it]
      (binding [core/*framework* nil]
        (it)))

    (it "includes the expression in the failure message"
      (let [err (try
                  (core/should (= 1 2))
                  nil
                  (catch Throwable e e))]
        (should-not-be-nil err)
        (should (str/includes? (.getMessage err) "Expected truthy:"))
        (should (str/includes? (.getMessage err) "(= 1 2)"))
        (should (str/includes? (.getMessage err) "got: false")))))

  (context "failure provenance"

    ;; Use default assertion methods (not speclj's) so failures throw and can be inspected.
    (around [it]
      (binding [core/*framework* nil]
        (it)))

    (it "with-step* prefixes assertion failures with step text and location"
      (let [err (try
                  (core/with-step* "Then the status is 200" "features/auth.feature" 12
                    (fn [] (throw (AssertionError. "Expected: 200\n     got: 401"))))
                  (catch AssertionError e e))]
        (should (str/includes? (.getMessage err) "Then the status is 200"))
        (should (str/includes? (.getMessage err) "features/auth.feature:12"))
        (should (str/includes? (.getMessage err) "Expected: 200"))))

    (it "should-table= reports the mismatched cell coordinates"
      (let [expected {:headers ["name" "role"]
                      :rows [["alice" "admin"]
                             ["bob" "guest"]]
                      :row-lines [14 15]}
            actual {:headers ["name" "role"]
                    :rows [["alice" "admin"]
                           ["bob" "member"]]}
            err (try
                  (core/should-table= expected actual)
                  nil
                  (catch Throwable e e))]
        (should-not-be-nil err)
        (should (str/includes? (.getMessage err) "row 2"))
        (should (str/includes? (.getMessage err) "role"))
        (should (str/includes? (.getMessage err) "line 15"))
        (should (str/includes? (.getMessage err) "guest"))
        (should (str/includes? (.getMessage err) "member"))))

    (it "each-row binds row context so should= names the failing row"
      (let [table {:headers ["name" "role"]
                   :rows [["alice" "admin"]
                          ["bob" "guest"]]
                   :row-lines [14 15]}
            err (try
                  (core/each-row table
                    (fn [row]
                      (when (= "bob" (row "name"))
                        (core/should= "admin" (row "role")))))
                  nil
                  (catch Throwable e e))]
        (should-not-be-nil err)
        (should (str/includes? (.getMessage err) "row 2"))
        (should (str/includes? (.getMessage err) "line 15"))))))
