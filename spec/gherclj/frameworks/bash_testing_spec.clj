(ns gherclj.frameworks.bash.testing-spec
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [gherclj.core :refer [helper!]]
            [gherclj.framework :as fw]
            [gherclj.frameworks.bash.testing :as bash]
            [speclj.core :refer :all]))

(helper! "spec/gherclj/frameworks/bash_testing_spec.clj")

(bash/scenario-setup! "subject_new")

(defn- with-output-files
  "Write files (relative path -> content) under a fresh generated dir, call
   (f output-dir), then delete the whole tmp dir."
  [dir-name files f]
  (let [tmp-dir (io/file (System/getProperty "java.io.tmpdir") dir-name)
        output-dir (io/file tmp-dir "generated")]
    (doseq [[path content] files]
      (io/make-parents (io/file output-dir path))
      (spit (io/file output-dir path) content))
    (try
      (f output-dir)
      (finally
        (doseq [file (reverse (file-seq tmp-dir))]
          (.delete file))))))

(describe "Bash testing framework"

  (context "generate-preamble"

    (it "generates Bash preamble from step namespace registrations"
      (let [result (fw/generate-preamble {:framework :bash/testing
                                          :output-dir "target/gherclj/generated"}
                                         "features/auth.feature"
                                         ['gherclj.frameworks.bash.testing-spec])]
        (should (str/includes? result "#!/usr/bin/env bash"))
        (should (str/includes? result "generated from features/auth.feature"))
        (should (str/includes? result "source \"$SCRIPT_DIR/"))))

    (it "omits helper imports when step namespace has none"
      (let [result (fw/generate-preamble {:framework :bash/testing
                                          :output-dir "target/gherclj/generated"}
                                         "features/auth.feature"
                                         [])]
        (should (str/includes? result "#!/usr/bin/env bash"))
        (should-not (str/includes? result "source \"$SCRIPT_DIR/")))))

  (context "render-step"

    (it "renders a step as a snake_case function call"
      (let [step {:name "subject.create-adventurer" :args ["alice"] :ns 'myapp.steps}]
        (should= "subject_create_adventurer 'alice'" (fw/render-step {:framework :bash/testing} step))))

    (it "renders a no-arg step with no parentheses"
      (let [step {:name "subject.enter-the-realm" :args [] :ns 'myapp.steps}]
        (should= "subject_enter_the_realm" (fw/render-step {:framework :bash/testing} step))))

    (it "renders integer args as shell literals"
      (let [step {:name "subject.verify-outcome" :args [200] :ns 'myapp.steps}]
        (should= "subject_verify_outcome 200" (fw/render-step {:framework :bash/testing} step)))))

  (context "render-step with a table"

    (it "passes the table as one argument, a line per row with cells separated by \\x1f"
      (let [table {:headers ["name" "says"] :rows [["Finn" "say \"hi\""]] :header-line 4 :row-lines [5]}]
        (should= "party $'name\\x1fsays\\nFinn\\x1fsay \"hi\"'"
                 (fw/render-step {:framework :bash/testing} {:name "party" :args [] :table table}))))

    (it "puts the table after the step's other args"
      (should= "acts 'Finn' $'does\\nattacks'"
               (fw/render-step {:framework :bash/testing} {:name "acts" :args ["Finn"] :table {:headers ["does"] :rows [["attacks"]]}})))

    (it "escapes backslashes in cells"
      (should= "party $'path\\nC:\\\\dungeon'"
               (fw/render-step {:framework :bash/testing} {:name "party" :args [] :table {:headers ["path"] :rows [["C:\\dungeon"]]}})))

    (it "escapes single quotes in cells"
      (should= "party $'name\\nFinn\\'s cat'"
               (fw/render-step {:framework :bash/testing} {:name "party" :args [] :table {:headers ["name"] :rows [["Finn's cat"]]}})))

    (it "carries a tab in a cell as \\t"
      (should= "party $'says\\nsay\\thi'"
               (fw/render-step {:framework :bash/testing} {:name "party" :args [] :table {:headers ["says"] :rows [["say\thi"]]}})))

    (it "refuses a row cell holding \\x1f, naming the row's feature line"
      (let [table {:headers ["name" "says"] :rows [["Finn" "hi"] ["Jake" "a\u001fb"]] :header-line 4 :row-lines [5 6]}
            e (try (fw/render-step {:framework :bash/testing :_source "party.feature"}
                                   {:name "party" :args [] :line 3 :table table})
                   nil
                   (catch clojure.lang.ExceptionInfo e e))]
        (should= "party.feature:6: a table cell holds \\x1f (the unit separator), which Bash cannot pass to a helper" (ex-message e))))

    (it "refuses a header cell holding \\x1f, naming the header's feature line"
      (let [table {:headers ["na\u001fme"] :rows [["Finn"]] :header-line 4 :row-lines [5]}
            e (try (fw/render-step {:framework :bash/testing :_source "party.feature"}
                                   {:name "party" :args [] :line 3 :table table})
                   nil
                   (catch clojure.lang.ExceptionInfo e e))]
        (should= "party.feature:4: a table cell holds \\x1f (the unit separator), which Bash cannot pass to a helper" (ex-message e))))

    (it "marks the refusal as a table problem, so the CLI reports it without a stack trace"
      (let [table {:headers ["na\u001fme"] :rows [] :header-line 4 :row-lines []}
            e (try (fw/render-step {:framework :bash/testing :_source "party.feature"}
                                   {:name "party" :args [] :line 3 :table table})
                   nil
                   (catch clojure.lang.ExceptionInfo e e))]
        (should= ["party.feature:4: a table cell holds \\x1f (the unit separator), which Bash cannot pass to a helper"]
                 (:gherclj/table-problems (ex-data e))))))

  (context "render-step with a row table"

    (it "passes one argument, a line per word with the value after \\x1f"
      (should= "door $'heroes\\x1fFinn, Sola\\nsays\\x1fsay \"hi\"'"
               (fw/render-step {:framework :bash/testing}
                               {:name "door" :args []
                                :table {:headers ["heroes" "Finn, Sola"] :rows [["says" "say \"hi\""]]}
                                :row-table [["heroes" "Finn, Sola"] ["says" "say \"hi\""]]})))

    (it "escapes backslashes and single quotes inside $'...'"
      (should= "door $'path\\x1fC:\\\\door\\nsays\\x1fFinn\\'s'"
               (fw/render-step {:framework :bash/testing}
                               {:name "door" :args []
                                :table {:headers ["path" "C:\\door"] :rows [["says" "Finn's"]]}
                                :row-table [["path" "C:\\door"] ["says" "Finn's"]]})))

    (it "refuses a value holding the unit separator, naming its feature line"
      (let [e (try (bash/generate-step-call
                     {:name "door" :args [] :line 3
                      :table {:headers ["heroes" "Finn"] :rows [["says" "a\u001fb"]] :header-line 4 :row-lines [5]}
                      :row-table [["heroes" "Finn"] ["says" "a\u001fb"]]}
                     "door.feature")
                   nil
                   (catch clojure.lang.ExceptionInfo e e))]
        (should= "door.feature:5: a table cell holds \\x1f (the unit separator), which Bash cannot pass to a helper" (ex-message e))))

    (it "refuses a word holding the unit separator, naming its feature line"
      (let [e (try (bash/generate-step-call
                     {:name "door" :args [] :line 3
                      :table {:headers ["he\u001froes" "Finn"] :rows [] :header-line 4 :row-lines []}
                      :row-table [["he\u001froes" "Finn"]]}
                     "door.feature")
                   nil
                   (catch clojure.lang.ExceptionInfo e e))]
        (should= "door.feature:4: a table cell holds \\x1f (the unit separator), which Bash cannot pass to a helper" (ex-message e)))))

  (context "wrap-scenario"

    (it "wraps setup and step calls in a scenario function"
      (let [scenario {:scenario "User can log in"
                      :rendered-steps ["log_in"]
                      :steps [{:ns 'gherclj.frameworks.bash.testing-spec}]}
            result (fw/wrap-scenario {:framework :bash/testing} scenario nil)]
        (should (str/includes? result "user_can_log_in() {"))
        (should (str/includes? result "  subject_new"))
        (should (str/includes? result "  log_in"))
        (should (str/includes? result "run_test 'User can log in' user_can_log_in"))))

    (it "includes background steps before scenario steps"
      (let [background {:rendered-steps ["clean_db"]}
            scenario {:scenario "User can log in"
                      :rendered-steps ["log_in"]
                      :steps [{:ns 'gherclj.frameworks.bash.testing-spec}]}
            result (fw/wrap-scenario {:framework :bash/testing} scenario background)]
        (should (str/includes? result "  clean_db"))
        (should (str/includes? result "  log_in")))))

  (context "run-specs"

    (it "executes bash against generated shell test files"
      (let [tmp-dir (str (System/getProperty "java.io.tmpdir") "/gherclj-bash-framework-spec")
            output-dir (io/file tmp-dir "generated")
            a-test (io/file output-dir "a_test.sh")
            b-test (io/file output-dir "b_test.sh")
            captured (atom nil)]
        (io/make-parents a-test)
        (spit a-test "#!/usr/bin/env bash")
        (spit b-test "#!/usr/bin/env bash")
        (try
          (with-redefs [fw/run-process! (fn [args]
                                                (swap! captured conj args)
                                                0)]
            (reset! captured [])
            (fw/run-specs {:framework :bash/testing :output-dir (str output-dir)}))
          (should= [["bash" (str a-test)]
                    ["bash" (str b-test)]]
                   @captured)
          (finally
            (.delete a-test)
            (.delete b-test)
            (.delete output-dir)
            (.delete (io/file tmp-dir))))))

    (it "returns 0 when every bash test passes"
      (with-output-files "gherclj-bash-framework-exit" {"a_test.sh" "#!/usr/bin/env bash"}
        (fn [output-dir]
          (should= 0 (with-redefs [fw/run-process! (constantly 0)]
                       (fw/run-specs {:framework :bash/testing :output-dir (str output-dir)}))))))

    (it "throws with the exit code and file when a bash test fails"
      (with-output-files "gherclj-bash-framework-exit" {"a_test.sh" "#!/usr/bin/env bash"}
        (fn [output-dir]
          (let [e (try (with-redefs [fw/run-process! (constantly 1)]
                         (fw/run-specs {:framework :bash/testing :output-dir (str output-dir)}))
                       nil
                       (catch clojure.lang.ExceptionInfo e e))]
            (should= "bash test failed" (ex-message e))
            (should= 1 (:exit (ex-data e)))
            (should= (str (io/file output-dir "a_test.sh")) (:file (ex-data e)))))))))
