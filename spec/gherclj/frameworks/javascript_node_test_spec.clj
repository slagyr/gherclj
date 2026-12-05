(ns gherclj.frameworks.javascript.node-test-spec
  (:require [clojure.java.io :as io]
             [clojure.string :as str]
            [gherclj.core :refer [helper!]]
            [gherclj.framework :as fw]
            [gherclj.frameworks.javascript.node-test :as js]
            [speclj.core :refer :all]))

(helper! "spec/gherclj/frameworks/javascript_node_test_spec.clj")

(js/scenario-setup! "const subject = new javascript_app_steps.SampleAppSteps()")

(def ^:private step-base {:type :when :text "it happens" :line 7})

(defn- render [step]
  (fw/render-step {:framework :javascript/node-test :_source "door.feature"} step))

(defn- awaited [call]
  (str "await ghercljStep('When it happens', 'door.feature:7', () => " call ")"))

(describe "JavaScript node:test framework"

  (context "generate-preamble"

    (it "generates JavaScript preamble from step namespace registrations"
      (let [result (fw/generate-preamble {:framework :javascript/node-test
                                          :output-dir "target/gherclj/generated"}
                                         "features/auth.feature"
                                         ['gherclj.frameworks.javascript.node-test-spec])]
        (should (str/includes? result "generated from features/auth.feature"))
        (should (str/includes? result "import test from 'node:test'"))
        (should (str/includes? result "import * as javascript_node_test_spec from "))))

    (it "omits helper imports when step namespace has none"
      (let [result (fw/generate-preamble {:framework :javascript/node-test
                                          :output-dir "target/gherclj/generated"}
                                         "features/auth.feature"
                                         [])]
        (should (str/includes? result "import test from 'node:test'"))
        (should-not (str/includes? result "import * as")))))

  (context "render-step with a row table"

    (it "passes the words and values as an object, escaping quotes and backslashes, no line keys"
      (should= (awaited "door({\"heroes\": 'Finn, Sola', \"says\": 'say \"hi\" at C:\\\\door', \"it\": 'Finn\\'s'})")
               (render (merge step-base
                              {:name "door" :args []
                               :table {:headers ["heroes" "Finn, Sola"] :rows [["says" "say \"hi\" at C:\\door"] ["it" "Finn's"]]
                                       :header-line 4 :row-lines [5 6]}
                               :row-table [["heroes" "Finn, Sola"] ["says" "say \"hi\" at C:\\door"] ["it" "Finn's"]]})))))

  (context "render-step with a table"

    (it "passes the table as a headers-and-rows map, as before"
      (should= (awaited "acts('Finn', {\"headers\": ['does', 'to'], \"rows\": [['attacks', 'Grik']]})")
               (render (merge step-base {:name "acts" :args ["Finn"] :table {:headers ["does" "to"] :rows [["attacks" "Grik"]]}})))))

  (context "render-step"

    (it "renders a step as a camelCase method call"
      (let [step (merge step-base {:name "subject.create-adventurer" :args ["alice"] :ns 'myapp.steps})]
        (should= (awaited "subject.createAdventurer('alice')") (render step))))

    (it "renders a no-arg step with parentheses"
      (let [step (merge step-base {:name "subject.enter-the-realm" :args [] :ns 'myapp.steps})]
        (should= (awaited "subject.enterTheRealm()") (render step))))

    (it "renders integer args as JavaScript literals"
      (let [step (merge step-base {:name "subject.verify-outcome" :args [200] :ns 'myapp.steps})]
        (should= (awaited "subject.verifyOutcome(200)") (render step))))

    (it "awaits the call through ghercljStep, labelled with the step and its feature line"
      (should= "await ghercljStep('Given the door opens slowly', 'door.feature:3', () => door.openSlowly())"
               (render {:type :given :text "the door opens slowly" :line 3 :name "door.open-slowly" :args []})))

    (it "escapes quotes in the step label"
      (should= "await ghercljStep('When Finn\\'s door opens', 'door.feature:4', () => door.open())"
               (render {:type :when :text "Finn's door opens" :line 4 :name "door.open" :args []})))

    (it "gives the feature path alone when the step has no line"
      (should= "await ghercljStep('Then it is open', 'door.feature', () => door.isOpen())"
               (render {:type :then :text "it is open" :name "door.is-open" :args []}))))

  (context "generate-preamble ghercljStep"

    (it "defines ghercljStep once, after the imports"
      (let [result (fw/generate-preamble {:framework :javascript/node-test
                                          :output-dir "target/gherclj/generated"}
                                         "features/auth.feature"
                                         [])]
        (should (str/ends-with? result (str "import test from 'node:test'\n\n" js/step-runner)))
        (should (str/includes? js/step-runner "async function ghercljStep(label, location, call) {"))
        (should (str/includes? js/step-runner "return await call()"))
        (should (str/includes? js/step-runner "throw new Error(`${label}\\n  at ${location}`, { cause: error })")))))

  (context "wrap-scenario"

    (it "wraps setup and step calls in a test block"
      (let [scenario {:scenario "User can log in"
                      :rendered-steps ["logIn()"]
                      :steps [{:ns 'gherclj.frameworks.javascript.node-test-spec}]}
            result (fw/wrap-scenario {:framework :javascript/node-test} scenario nil)]
        (should (str/includes? result "test('User can log in', async () => {"))
        (should (str/includes? result "const subject = new javascript_app_steps.SampleAppSteps()"))
        (should (str/includes? result "logIn()"))))

    (it "includes background steps before scenario steps"
      (let [background {:rendered-steps ["cleanDb()"]}
            scenario {:scenario "User can log in"
                      :rendered-steps ["logIn()"]
                      :steps [{:ns 'gherclj.frameworks.javascript.node-test-spec}]}
            result (fw/wrap-scenario {:framework :javascript/node-test} scenario background)]
        (should (str/includes? result "cleanDb()"))
        (should (str/includes? result "logIn()")))))

  (context "run-specs"

    (it "executes node --test against generated JavaScript files"
      (let [tmp-dir (str (System/getProperty "java.io.tmpdir") "/gherclj-javascript-framework-spec")
            output-dir (io/file tmp-dir "generated")
            a-test (io/file output-dir "a_test.js")
            b-test (io/file output-dir "b_test.js")
            captured (atom nil)]
        (io/make-parents a-test)
        (spit a-test "test('a', () => {})")
        (spit b-test "test('b', () => {})")
        (try
          (with-redefs [fw/run-process! (fn [args]
                                                (reset! captured args)
                                                0)]
            (fw/run-specs {:framework :javascript/node-test :output-dir (str output-dir)}))
          (should= ["node" "--test" (str a-test) (str b-test)] @captured)
          (finally
            (.delete a-test)
            (.delete b-test)
            (.delete output-dir)
            (.delete (io/file tmp-dir))))))

    (it "returns 0 when node --test passes"
      (should= 0 (with-redefs [fw/run-process! (constantly 0)]
                   (fw/run-specs {:framework :javascript/node-test :output-dir "tmp/generated"}))))

    (it "throws with the exit code when node --test fails"
      (let [e (try (with-redefs [fw/run-process! (constantly 1)]
                     (fw/run-specs {:framework :javascript/node-test :output-dir "tmp/generated"}))
                   nil
                   (catch clojure.lang.ExceptionInfo e e))]
        (should= "node --test failed" (ex-message e))
        (should= 1 (:exit (ex-data e)))))))
