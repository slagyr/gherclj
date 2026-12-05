(ns gherclj.frameworks.typescript.node-test-spec
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [gherclj.framework :as fw]
            [gherclj.frameworks.typescript.node-test :as ts]
            [speclj.core :refer :all]))

(ts/describe-setup! "let subject: typescript_app_steps.SampleAppSteps")
(ts/describe-setup! "beforeEach(() => {\n  subject = new typescript_app_steps.SampleAppSteps()\n})")

(def ^:private step-base {:type :when :text "it happens" :line 7})

(defn- render [step]
  (fw/render-step {:framework :typescript/node-test :_source "door.feature"} step))

(defn- awaited [call]
  (str "await ghercljStep('When it happens', 'door.feature:7', () => " call ")"))

(describe "TypeScript node:test framework"

  (context "generate-preamble"

    (it "generates TypeScript preamble from step namespace registrations"
      (let [result (fw/generate-preamble {:framework :typescript/node-test}
                                         "features/auth.feature"
                                         ['gherclj.frameworks.typescript.node-test-spec])]
        (should (str/includes? result "generated from features/auth.feature"))
        (should (str/includes? result "import { beforeEach, describe, test } from 'node:test'"))
        (should (str/includes? result "describe('Auth', () => {"))
        (should (str/includes? result "let subject: typescript_app_steps.SampleAppSteps"))))

    (it "omits describe setup when step namespace has none"
      (let [result (fw/generate-preamble {:framework :typescript/node-test}
                                         "features/auth.feature"
                                         [])]
        (should (str/includes? result "import { beforeEach, describe, test } from 'node:test'"))
        (should (str/includes? result "describe('Auth', () => {"))
        (should-not (str/includes? result "let subject"))))

    (it "defines ghercljStep once, after the imports and before the describe block"
      (let [result (fw/generate-preamble {:framework :typescript/node-test}
                                         "features/auth.feature"
                                         [])]
        (should (str/includes? result (str "import { beforeEach, describe, test } from 'node:test'\n\n"
                                           ts/step-runner
                                           "\n\ndescribe('Auth', () => {")))
        (should (str/includes? ts/step-runner "async function ghercljStep<T>(label: string, location: string, call: () => T | PromiseLike<T>): Promise<T> {"))
        (should (str/includes? ts/step-runner "return await call()"))
        (should (str/includes? ts/step-runner "throw new Error(`${label}\\n  at ${location}`, { cause: error })")))))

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

    (it "renders integer args as TypeScript literals"
      (let [step (merge step-base {:name "subject.verify-outcome" :args [200] :ns 'myapp.steps})]
        (should= (awaited "subject.verifyOutcome(200)") (render step))))

    (it "awaits the call through ghercljStep, labelled with the step and its feature line"
      (should= "await ghercljStep('Given the door opens slowly', 'door.feature:3', () => door.openSlowly())"
               (render {:type :given :text "the door opens slowly" :line 3 :name "door.open-slowly" :args []})))

    (it "escapes quotes in the step label"
      (should= "await ghercljStep('When Finn\\'s door opens', 'door.feature:4', () => door.open())"
               (render {:type :when :text "Finn's door opens" :line 4 :name "door.open" :args []}))))

  (context "wrap-scenario"

    (it "wraps pre-rendered lines in a test block"
      (let [scenario {:scenario "User can log in"
                      :rendered-steps ["seedUser('alice')"
                                       "logIn()"]}
            result (fw/wrap-scenario {:framework :typescript/node-test} scenario nil)]
        (should (str/includes? result "test('User can log in', async () => {"))
        (should (str/includes? result "seedUser('alice')"))
        (should (str/includes? result "logIn()"))))

    (it "includes background steps before scenario steps"
      (let [background {:rendered-steps ["cleanDb()"]}
            scenario {:scenario "User can log in"
                      :rendered-steps ["logIn()"]}
            result (fw/wrap-scenario {:framework :typescript/node-test} scenario background)]
        (should (str/includes? result "cleanDb()"))
        (should (str/includes? result "logIn()")))))

  (context "run-specs"

    (it "executes tsx against generated TypeScript files"
      (let [tmp-dir (str (System/getProperty "java.io.tmpdir") "/gherclj-typescript-framework-spec")
            output-dir (io/file tmp-dir "generated")
            a-test (io/file output-dir "a_test.ts")
            b-test (io/file output-dir "b_test.ts")
            captured (atom nil)]
        (io/make-parents a-test)
        (spit a-test "test('a', () => {})")
        (spit b-test "test('b', () => {})")
        (try
          (with-redefs [fw/run-process! (fn [args]
                                                (reset! captured args)
                                                0)]
            (fw/run-specs {:framework :typescript/node-test :output-dir (str output-dir)}))
          (should= ["npx" "tsx" "--test" (str a-test) (str b-test)] @captured)
          (finally
            (.delete a-test)
            (.delete b-test)
            (.delete output-dir)
            (.delete (io/file tmp-dir))))))

    (it "returns 0 when tsx passes"
      (should= 0 (with-redefs [fw/run-process! (constantly 0)]
                   (fw/run-specs {:framework :typescript/node-test :output-dir "tmp/generated"}))))

    (it "throws with the exit code when tsx fails"
      (let [e (try (with-redefs [fw/run-process! (constantly 1)]
                     (fw/run-specs {:framework :typescript/node-test :output-dir "tmp/generated"}))
                   nil
                   (catch clojure.lang.ExceptionInfo e e))]
        (should= "tsx failed" (ex-message e))
        (should= 1 (:exit (ex-data e)))))))
