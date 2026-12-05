(ns gherclj.frameworks.clojure.test-spec
  (:require [speclj.core :refer :all]
            [gherclj.framework :as fw]
            [gherclj.frameworks.clojure.test]
            [gherclj.core :as g]
            [gherclj.generator :as gen]
            [gherclj.sample.table-render-steps]
            [gherclj.lifecycle :as lifecycle]
            [clojure.string :as str]
            [clojure.java.io :as io]))

(describe "Clojure.test framework"

  (context "render-step with a row table"

    (it "passes the words and values as a plain map, no line keys"
      (let [step (second (g/steps-in-ns 'gherclj.sample.table-render-steps))]
        (should= "(table-render-steps/door {\"heroes\" \"Finn, Sola\", \"says\" \"say \\\"hi\\\" at C:\\\\door\"})"
                 (fw/render-step {:framework :clojure/test}
                                 (assoc step :args []
                                        :table {:headers ["heroes" "Finn, Sola"] :rows [["says" "say \"hi\" at C:\\door"]]
                                                :header-line 4 :row-lines [5]}
                                        :row-table [["heroes" "Finn, Sola"] ["says" "say \"hi\" at C:\\door"]]))))))

  (context "render-step with a table"

    (it "passes the table as a headers-and-rows map, as before"
      (let [step (first (g/steps-in-ns 'gherclj.sample.table-render-steps))]
        (should= "(table-render-steps/party {:headers [\"does\" \"to\"], :rows [[\"attacks\" \"Grik\"]]})"
                 (fw/render-step {:framework :clojure/test}
                                 (assoc step :args [] :table {:headers ["does" "to"] :rows [["attacks" "Grik"]]}))))))

  (context "generate-preamble"

    (around [it]
      (g/register-helper-import! 'ct-preamble-fixture-a 'myapp.steps.auth)
      (g/register-helper-import! 'ct-preamble-fixture-b 'myapp.steps.cart)
      (it))

    (it "emits requires for helper imports declared by the used step namespaces"
      (let [result (fw/generate-preamble {:framework :clojure/test}
                                         "features/auth.feature"
                                         #{'ct-preamble-fixture-a 'ct-preamble-fixture-b})]
        (should (str/includes? result "clojure.test :refer :all"))
        (should (str/includes? result "gherclj.core :as g"))
        (should (str/includes? result "myapp.steps.auth"))
        (should (str/includes? result "myapp.steps.cart"))))

    (it "emits no helper requires when no step namespaces are in scope"
      (let [result (fw/generate-preamble {:framework :clojure/test}
                                         "features/auth.feature"
                                         #{})]
        (should (str/includes? result "clojure.test :refer :all"))
        (should-not (str/includes? result "myapp"))))

    (it "uses -test suffix instead of -spec"
      (let [result (fw/generate-preamble {:framework :clojure/test}
                                         "features/auth.feature"
                                         #{})]
        (should (str/includes? result "auth-test")))))

  (context "wrap-feature"

    (it "generates fixture functions with lifecycle hooks"
      (let [result (fw/wrap-feature {:framework :clojure/test}
                                     "Authentication"
                                     "(deftest login-test)")]
        (should (str/includes? result "feature-fixture"))
        (should (str/includes? result "scenario-fixture"))
        (should (str/includes? result "use-fixtures"))
        (should (str/includes? result "(binding [g/*state* (atom {})]"))
        (should (str/includes? result "(binding [g/*state* (atom @g/*state*)]"))
        (should (str/includes? result "run-before-feature-hooks!"))
        (should (str/includes? result "run-after-feature-hooks!"))
        (should (str/includes? result "run-before-scenario-hooks!"))
        (should (str/includes? result "run-after-scenario-hooks!"))
        (should (str/includes? result "(deftest login-test)")))))

  (context "wrap-scenario"

    (it "wraps pre-rendered step strings in a deftest with slugified name"
      (let [scenario {:scenario "User Can Log In"
                      :rendered-steps ["(steps/summon-hero)"
                                       "(steps/log-in)"]}
            result (fw/wrap-scenario {:framework :clojure/test} scenario nil)]
        (should (str/includes? result "(deftest user-can-log-in"))
        (should (str/includes? result "(testing \"User Can Log In\""))
        (should (str/includes? result "steps/summon-hero"))
        (should (str/includes? result "steps/log-in"))))

    (it "includes background steps before scenario steps"
      (let [background {:rendered-steps ["(steps/clean-db)"]}
            scenario   {:scenario "User can log in"
                        :rendered-steps ["(steps/log-in)"]}
            result (fw/wrap-scenario {:framework :clojure/test} scenario background)]
        (should (str/includes? result "steps/clean-db"))
        (should (str/includes? result "steps/log-in"))))

    (it "slugifies scenario names with special characters"
      (let [scenario {:scenario "User: Login & Logout!"
                      :rendered-steps ["(steps/setup)"]}
            result (fw/wrap-scenario {:framework :clojure/test} scenario nil)]
        (should (str/includes? result "(deftest user-login-logout")))))

  (context "wrap-pending"

    (it "generates a pending deftest with TODO comment"
      (let [scenario {:scenario "Unimplemented feature"
                      :steps [{:type :given :text "something exists"}
                              {:type :when :text "action happens"}]}
            result (fw/wrap-pending {:framework :clojure/test} scenario nil)]
        (should (str/includes? result "(deftest unimplemented-feature"))
        (should (str/includes? result "TODO: not yet implemented"))))

    (it "uses slugified name for pending scenario"
      (let [scenario {:scenario "User Can Sign Up"
                      :steps []}
            result (fw/wrap-pending {:framework :clojure/test} scenario nil)]
        (should (str/includes? result "(deftest user-can-sign-up")))))

  (context "assertion methods"

    (around [it]
      (g/set-framework! :clojure/test)
      (it)
      (g/set-framework! nil))

    (it "should= passes when values are equal"
      ;; ct/do-report :pass does not throw
      (g/should= 42 42))

    (it "should passes for truthy value"
      (g/should true))

    (it "should-not passes for falsy value"
      (g/should-not false))

    (it "should-be-nil passes for nil"
      (g/should-be-nil nil))

    (it "should-not-be-nil passes for non-nil"
      (g/should-not-be-nil :something)))

  (context "assertion method failure paths inside a clojure.test run"

    (around [it]
      (binding [g/*framework* :clojure/test
                clojure.test/*report-counters* (ref clojure.test/*initial-report-counters*)]
        (it)))

    (it "should= reports :fail with message when values differ"
      (let [reported (atom nil)]
        (with-redefs [clojure.test/do-report #(reset! reported %)]
          (g/should= 1 2))
        (should= :fail (:type @reported))
        (should (str/includes? (:message @reported) "Expected"))))

    (it "should reports :fail for falsy value"
      (let [reported (atom nil)]
        (with-redefs [clojure.test/do-report #(reset! reported %)]
          (g/should nil))
        (should= :fail (:type @reported))))

    (it "should-not reports :fail for truthy value"
      (let [reported (atom nil)]
        (with-redefs [clojure.test/do-report #(reset! reported %)]
          (g/should-not :something))
        (should= :fail (:type @reported))))

    (it "should-be-nil reports :fail for non-nil value"
      (let [reported (atom nil)]
        (with-redefs [clojure.test/do-report #(reset! reported %)]
          (g/should-be-nil :not-nil))
        (should= :fail (:type @reported))))

    (it "should-not-be-nil reports :fail for nil"
      (let [reported (atom nil)]
        (with-redefs [clojure.test/do-report #(reset! reported %)]
          (g/should-not-be-nil nil))
        (should= :fail (:type @reported)))))

  (context "assertions outside a clojure.test run"

    (around [it]
      (binding [g/*framework* :clojure/test
                clojure.test/*report-counters* nil]
        (it)))

    (it "should= throws with its message when it fails"
      (should-throw AssertionError "Expected: 1\n  Actual: 2"
                    (g/should= 1 2)))

    (it "should= does not throw when it passes"
      (should-not-throw (g/should= 1 1))))

  (context "run-specs framework scope"

    (with output-dir (str (System/getProperty "java.io.tmpdir") "/gherclj-ct-scope-test"))

    (around [it]
      (io/make-parents (io/file @output-dir "placeholder"))
      (try
        (it)
        (finally
          (doseq [f (reverse (file-seq (io/file @output-dir)))]
            (.delete f)))))

    (it "uses clojure.test for the run and leaves a bound caller framework as it was"
      (let [during (atom nil)]
        (binding [g/*framework* :clojure/speclj]
          (with-redefs [gherclj.lifecycle/run-before-all-hooks! (fn [] (reset! during g/*framework*))
                        gherclj.lifecycle/run-after-all-hooks!  (fn [])]
            (fw/run-specs {:framework :clojure/test :output-dir @output-dir}))
          (should= :clojure/test @during)
          (should= :clojure/speclj g/*framework*))))

    (it "leaves a nil root framework nil"
      (let [root g/*framework*]
        (should-not (thread-bound? #'g/*framework*))
        (alter-var-root #'g/*framework* (constantly nil))
        (try
          (with-redefs [gherclj.lifecycle/run-before-all-hooks! (fn [])
                        gherclj.lifecycle/run-after-all-hooks!  (fn [])]
            (fw/run-specs {:framework :clojure/test :output-dir @output-dir}))
          (should-be-nil g/*framework*)
          (finally
            (alter-var-root #'g/*framework* (constantly root)))))))

  (context "run-specs"

    (it "runs specs from the output directory"
      (let [output-dir (str (System/getProperty "java.io.tmpdir") "/gherclj-ct-run-test")
            captured (atom [])]
        (io/make-parents (io/file output-dir "placeholder"))
        (try
          (with-redefs [gherclj.lifecycle/run-before-all-hooks! (fn [])
                        gherclj.lifecycle/run-after-all-hooks!  (fn [])]
            (fw/run-specs {:framework :clojure/test
                            :output-dir output-dir}))
          ;; No .clj files exist, so run-tests called with empty list — result is a map
          (finally
            (doseq [f (reverse (file-seq (io/file output-dir)))]
              (.delete f))))))

    (it "loads and runs clojure.test files covering read-ns-name and doseq paths"
      (let [output-dir (str (System/getProperty "java.io.tmpdir") "/gherclj-ct-load-test")
            test-file (io/file output-dir "sample_test.clj")]
        (io/make-parents test-file)
        (spit test-file
              (str "(ns gherclj-ct-sample-ns\n"
                   "  (:require [clojure.test :refer :all]))\n"
                   "(deftest sample-pass (is (= 1 1)))"))
        ;; Pre-create namespace so (when (find-ns ns-sym) (remove-ns ...)) path is covered
        (create-ns 'gherclj-ct-sample-ns)
        (try
          (with-redefs [gherclj.lifecycle/run-before-all-hooks! (fn [])
                        gherclj.lifecycle/run-after-all-hooks!  (fn [])]
            (let [result (fw/run-specs {:framework :clojure/test
                                         :output-dir output-dir})]
              (should (pos? (:test result)))))
          (finally
            (doseq [f (reverse (file-seq (io/file output-dir)))] (.delete f))
            (when (find-ns 'gherclj-ct-sample-ns)
              (remove-ns 'gherclj-ct-sample-ns)))))))

    (it "suppresses clojure.test reporter output"
      (let [output-dir (str (System/getProperty "java.io.tmpdir") "/gherclj-ct-quiet-test")
            test-file (io/file output-dir "sample_test.clj")]
        (io/make-parents test-file)
        (spit test-file
              (str "(ns gherclj-ct-sample-ns\n"
                   "  (:require [clojure.test :refer :all]))\n"
                   "(deftest sample-pass (is (= 1 1)))"))
        (try
          (with-redefs [gherclj.lifecycle/run-before-all-hooks! (fn [])
                        gherclj.lifecycle/run-after-all-hooks!  (fn [])]
            (let [output (with-out-str
                           (fw/run-specs {:framework :clojure/test
                                           :output-dir output-dir}))]
              (should= "" output)))
          (finally
            (doseq [f (reverse (file-seq (io/file output-dir)))] (.delete f))
            (when (find-ns 'gherclj-ct-sample-ns)
              (remove-ns 'gherclj-ct-sample-ns)))))))
