(ns gherclj.frameworks.clojure.speclj-spec
  (:require [gherclj.frameworks.clojure.speclj :as speclj-fw]
            [gherclj.core :as g]
            [gherclj.framework :as fw]
            [gherclj.generator :as gen]
            [gherclj.sample.table-render-steps]
            [gherclj.lifecycle :as lifecycle]
            [clojure.string :as str]
            [speclj.core :refer :all]))

(describe "Speclj framework"

  (context "render-step with a row table"

    (it "passes the words and values as a plain map, no line keys"
      (let [step (second (g/steps-in-ns 'gherclj.sample.table-render-steps))]
        (should= "(table-render-steps/door {\"heroes\" \"Finn, Sola\", \"says\" \"say \\\"hi\\\" at C:\\\\door\"})"
                 (fw/render-step {:framework :clojure/speclj}
                                 (assoc step :args []
                                        :table {:headers ["heroes" "Finn, Sola"] :rows [["says" "say \"hi\" at C:\\door"]]
                                                :header-line 4 :row-lines [5]}
                                        :row-table [["heroes" "Finn, Sola"] ["says" "say \"hi\" at C:\\door"]]))))))

  (context "render-step with a table"

    (it "passes the table as a headers-and-rows map, as before"
      (let [step (first (g/steps-in-ns 'gherclj.sample.table-render-steps))]
        (should= "(table-render-steps/party {:headers [\"does\" \"to\"], :rows [[\"attacks\" \"Grik\"]]})"
                 (fw/render-step {:framework :clojure/speclj}
                                 (assoc step :args [] :table {:headers ["does" "to"] :rows [["attacks" "Grik"]]}))))))

  (context "run-args"
    (it "appends framework options to the default generated spec args"
      (should= ["-c" "tmp/generated" "-s" "src" "-f" "documentation" "-c" "-P"]
               (speclj-fw/run-args {:output-dir     "tmp/generated"
                                    :framework-opts ["-f" "documentation" "-c" "-P"]})))

    (it "uses default output-dir and empty opts when none provided"
      (should= ["-c" "target/gherclj/generated" "-s" "src"]
               (speclj-fw/run-args {}))))

  (context "generate-preamble"

    (around [it]
      (g/register-helper-import! 'preamble-fixture-a 'myapp.steps.auth)
      (g/register-helper-import! 'preamble-fixture-b 'myapp.steps.cart)
      (it))

    (it "emits requires for helper imports declared by the used step namespaces"
      (let [result (fw/generate-preamble {:framework :clojure/speclj}
                                         "features/auth.feature"
                                         #{'preamble-fixture-a 'preamble-fixture-b})]
        (should (str/includes? result "speclj.core :refer :all"))
        (should (str/includes? result "gherclj.core :as g"))
        (should (str/includes? result "myapp.steps.auth"))
        (should (str/includes? result "myapp.steps.cart"))))

    (it "emits no helper requires when no step namespaces are in scope"
      (let [result (fw/generate-preamble {:framework :clojure/speclj}
                                         "features/auth.feature"
                                         #{})]
        (should (str/includes? result "speclj.core :refer :all"))
        (should-not (str/includes? result "myapp")))))

  (context "wrap-feature"

    (it "wraps scenario blocks in a describe with lifecycle hooks"
      (let [result (fw/wrap-feature {:framework :clojure/speclj}
                                     "Authentication"
                                     "  (it \"test\")")]
        (should (str/includes? result "(describe \"Authentication\""))
        (should (str/includes? result "(around [it]"))
        (should (str/includes? result "(binding [g/*state* (atom {})]"))
        (should (str/includes? result "(binding [g/*state* (atom @g/*state*)]"))
        (should (str/includes? result "(it \"test\")")))))

  (context "wrap-scenario"

    (it "wraps pre-rendered step strings in an it block"
      (let [scenario {:scenario "User can log in"
                      :rendered-steps ["(steps/summon-hero)"
                                       "(steps/log-in)"]}
            result (fw/wrap-scenario {:framework :clojure/speclj} scenario nil)]
        (should (str/includes? result "(it \"User can log in\""))
        (should (str/includes? result "steps/summon-hero"))
        (should (str/includes? result "steps/log-in"))))

    (it "includes background steps before scenario steps"
      (let [background {:rendered-steps ["(steps/clean-db)"]}
            scenario   {:scenario "User can log in"
                        :rendered-steps ["(steps/log-in)"]}
            result (fw/wrap-scenario {:framework :clojure/speclj} scenario background)]
        (should (str/includes? result "steps/clean-db"))
        (should (str/includes? result "steps/log-in")))))

  (context "wrap-pending"

    (it "generates a pending it block with step comments"
      (let [scenario {:scenario "Unimplemented feature"
                      :steps [{:type :given :text "something exists"}
                              {:type :when :text "action happens"}]}
            result (fw/wrap-pending {:framework :clojure/speclj} scenario nil)]
        (should (str/includes? result "(it \"Unimplemented feature\""))
        (should (str/includes? result "pending"))
        (should (str/includes? result ";; given something exists"))
        (should (str/includes? result ";; when action happens"))))

    (it "includes background step comments when background is provided"
      (let [background {:steps [{:type :given :text "db is clean"}]}
            scenario {:scenario "Unimplemented feature"
                      :steps [{:type :when :text "action happens"}]}
            result (fw/wrap-pending {:framework :clojure/speclj} scenario background)]
        (should (str/includes? result ";; given db is clean"))
        (should (str/includes? result ";; when action happens")))))

  (context "assertion methods"

    (around [it]
      (g/set-framework! :clojure/speclj)
      (it)
      (g/set-framework! nil))

    (it "should= passes when values are equal"
      (g/should= 42 42))

    (it "should passes for truthy value"
      (g/should true))

    (it "should-not passes for falsy value"
      (g/should-not false))

    (it "should-be-nil passes for nil"
      (g/should-be-nil nil))

    (it "should-not-be-nil passes for non-nil"
      (g/should-not-be-nil :something)))

  (context "run-specs"

    (it "appends framework options to the default generated spec args"
      (let [captured (atom nil)]
        (with-redefs [speclj.cli/run                     (fn [& args]
                                                           (reset! captured args)
                                                           0)
                      gherclj.lifecycle/run-before-all-hooks! (fn [])
                      gherclj.lifecycle/run-after-all-hooks!  (fn [])]
          (fw/run-specs {:framework :clojure/speclj
                          :output-dir     "tmp/generated"
                          :framework-opts ["-f" "documentation" "-c" "-P"]}))

        (should= ["-c" "tmp/generated" "-s" "src" "-f" "documentation" "-c" "-P"]
                 @captured)))

    (it "uses speclj for the run and leaves a bound caller framework as it was"
      (let [during (atom nil)]
        (binding [g/*framework* :clojure/test]
          (with-redefs [speclj.cli/run                          (fn [& _] (reset! during g/*framework*) 0)
                        gherclj.lifecycle/run-before-all-hooks! (fn [])
                        gherclj.lifecycle/run-after-all-hooks!  (fn [])]
            (fw/run-specs {:framework :clojure/speclj :output-dir "tmp/generated"}))
          (should= :clojure/speclj @during)
          (should= :clojure/test g/*framework*))))

    (it "leaves a nil root framework nil"
      (let [root g/*framework*]
        (should-not (thread-bound? #'g/*framework*))
        (alter-var-root #'g/*framework* (constantly nil))
        (try
          (with-redefs [speclj.cli/run                          (fn [& _] 0)
                        gherclj.lifecycle/run-before-all-hooks! (fn [])
                        gherclj.lifecycle/run-after-all-hooks!  (fn [])]
            (fw/run-specs {:framework :clojure/speclj :output-dir "tmp/generated"}))
          (should-be-nil g/*framework*)
          (finally
            (alter-var-root #'g/*framework* (constantly root))))))

    (it "still runs after-all hooks when speclj/run throws"
      (let [after-called (atom false)]
        (with-redefs [speclj.cli/run                     (fn [& _] (throw (RuntimeException. "runner error")))
                      gherclj.lifecycle/run-before-all-hooks! (fn [])
                      gherclj.lifecycle/run-after-all-hooks!  (fn [] (reset! after-called true))]
          (should-throw RuntimeException
                        (fw/run-specs {:framework :clojure/speclj
                                        :output-dir     "tmp/generated"})))
        (should @after-called)))))
