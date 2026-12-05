(ns gherclj.frameworks.rust.rustc-test-spec
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [gherclj.framework :as fw]
            [gherclj.frameworks.rust.rustc-test :as rust]
            [gherclj.frameworks.table-compile :as tc]
            [speclj.core :refer :all]))

(rust/scenario-setup! "let mut subject = sample_app::SampleAppSteps::new();")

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

(describe "Rust rustc-test framework"

  (context "generate-preamble"

    (it "generates Rust preamble from step namespace registrations"
      (let [result (fw/generate-preamble {:framework :rust/rustc-test}
                                         "features/auth.feature"
                                         ['gherclj.sample.rust-app-steps])]
        (should (str/includes? result "generated from features/auth.feature"))
        (should (str/includes? result "mod sample_app;"))
        (should (str/includes? result "#[path = \"../../../../lib/sample_app.rs\"]"))))

    (it "omits module imports when step namespace has none"
      (let [result (fw/generate-preamble {:framework :rust/rustc-test}
                                         "features/auth.feature"
                                         [])]
        (should (str/includes? result "generated from features/auth.feature"))
        (should-not (str/includes? result "mod ")))))

  (context "render-step"

    (it "renders a step as a snake_case method call"
      (let [step {:name "subject.create-adventurer" :args ["alice"] :ns 'myapp.steps}]
        (should= "subject.create_adventurer(\"alice\");" (fw/render-step {:framework :rust/rustc-test} step))))

    (it "renders a no-arg step with parentheses"
      (let [step {:name "subject.enter-the-realm" :args [] :ns 'myapp.steps}]
        (should= "subject.enter_the_realm();" (fw/render-step {:framework :rust/rustc-test} step))))

    (it "renders integer args as Rust literals"
      (let [step {:name "subject.verify-outcome" :args [200] :ns 'myapp.steps}]
        (should= "subject.verify_outcome(200);" (fw/render-step {:framework :rust/rustc-test} step))))

    (it "escapes quotes and backslashes in string args"
      (let [step {:name "say" :args ["say \"hi\" from C:\\dungeon"] :ns 'myapp.steps}]
        (should= "say(\"say \\\"hi\\\" from C:\\\\dungeon\");" (fw/render-step {:framework :rust/rustc-test} step)))))

  (context "render-step with a table"

    (it "passes the table as a &[&[&str]] with the header as row 0"
      (let [table {:headers ["name" "says"] :rows [["Finn" "say \"hi\""]] :header-line 4 :row-lines [5]}]
        (should= "party(&[&[\"name\", \"says\"], &[\"Finn\", \"say \\\"hi\\\"\"]]);"
                 (fw/render-step {:framework :rust/rustc-test} {:name "party" :args [] :table table}))))

    (it "puts the table after the step's other args"
      (should= "acts(\"Finn\", &[&[\"does\"], &[\"attacks\"]]);"
               (fw/render-step {:framework :rust/rustc-test} {:name "acts" :args ["Finn"] :table {:headers ["does"] :rows [["attacks"]]}})))

    (it "escapes backslashes in cells"
      (should= "party(&[&[\"path\"], &[\"C:\\\\dungeon\"]]);"
               (fw/render-step {:framework :rust/rustc-test} {:name "party" :args [] :table {:headers ["path"] :rows [["C:\\dungeon"]]}}))))

  (context "wrap-scenario"

    (it "wraps pre-rendered lines in a Rust #[test] function"
      (let [scenario {:scenario "User can log in"
                      :rendered-steps ["seed_user(\"alice\")"
                                       "log_in()"]}
            result (fw/wrap-scenario {:framework :rust/rustc-test} scenario nil)]
        (should (str/includes? result "#[test]"))
        (should (str/includes? result "fn user_can_log_in() {"))
        (should (str/includes? result "seed_user(\"alice\")"))
        (should (str/includes? result "log_in()"))))

    (it "includes scenario setup and background steps before scenario steps"
      (let [background {:rendered-steps ["clean_db();"]}
            scenario {:scenario "User can log in"
                      :_used-nses ['gherclj.frameworks.rust.rustc-test-spec]
                      :rendered-steps ["log_in();"]}
            result (fw/wrap-scenario {:framework :rust/rustc-test :_used-nses ['gherclj.frameworks.rust.rustc-test-spec]} scenario background)]
        (should (str/includes? result "let mut subject = sample_app::SampleAppSteps::new();"))
        (should (str/includes? result "clean_db();"))
        (should (str/includes? result "log_in();")))))

  (context "render-step with a row table"

    (it "passes the words and values as a &HashMap, escaping quotes and backslashes"
      (should= "door(&HashMap::from([(\"heroes\", \"Finn, Sola\"), (\"says\", \"say \\\"hi\\\" at C:\\\\door\")]));"
               (fw/render-step {:framework :rust/rustc-test}
                               {:name "door" :args []
                  :table {:headers ["heroes" "Finn, Sola"] :rows [["says" "say \"hi\" at C:\\door"]] :header-line 4 :row-lines [5]}
                  :row-table [["heroes" "Finn, Sola"] ["says" "say \"hi\" at C:\\door"]]}))))

  (context "generate-preamble for a row table"

    (it "uses std::collections::HashMap when the feature hands a helper a row table"
      (should (str/includes? (fw/generate-preamble {:framework :rust/rustc-test :_row-tables? true} "door.feature" #{})
                             "use std::collections::HashMap;")))

    (it "leaves HashMap out otherwise"
      (should-not (str/includes? (fw/generate-preamble {:framework :rust/rustc-test} "party.feature" #{})
                                 "HashMap"))))

  (context "compiling a generated table step"
    (tags :slow)

    (it "compiles with rustc --test against a helper taking table: &[&[&str]]"
      (tc/when-toolchain "rustc"
        (tc/should-succeed
          (tc/run-in {"party_test.rs" (tc/generate :rust/rustc-test)
                      "check.rs"      "fn party(_table: &[&[&str]]) {}\n\ninclude!(\"party_test.rs\");\n"}
                     ["rustc" "--edition=2021" "--test" "check.rs" "-o" "check"]))))

    (it "compiles a row table step with rustc --test against a helper taking words: &HashMap<&str, &str>"
      (tc/when-toolchain "rustc"
        (tc/should-succeed
          (tc/run-in {"door_test.rs" (tc/generate :rust/rustc-test :ir tc/door-ir)
                      ;; The generated file brings HashMap into scope for the helper too.
                      "check.rs"     "include!(\"door_test.rs\");\n\nfn door(_words: &HashMap<&str, &str>) {}\n"}
                     ["rustc" "--edition=2021" "--test" "check.rs" "-o" "check"])))))

  (context "run-specs"

    (it "compiles and runs each generated Rust test file with rustc --test"
      (let [tmp-dir (str (System/getProperty "java.io.tmpdir") "/gherclj-rust-framework-spec")
            output-dir (io/file tmp-dir "generated")
            target-dir (io/file tmp-dir "target")
            a-test (io/file output-dir "a_test.rs")
            b-test (io/file output-dir "b_test.rs")
            captured (atom [])]
        (io/make-parents a-test)
        (io/make-parents (io/file target-dir "dummy"))
        (spit a-test "#[test] fn a() {}")
        (spit b-test "#[test] fn b() {}")
        (try
          (with-redefs [fw/run-process! (fn [args]
                                                (swap! captured conj args)
                                                0)]
            (fw/run-specs {:framework :rust/rustc-test
                           :output-dir (str output-dir)
                           :rust-target-dir (str target-dir)}))
          (should= ["rustc" "--edition=2021" "--test" (str a-test) "-o" (str (io/file target-dir "a_test"))]
                   (first @captured))
          (should= [(str (io/file target-dir "a_test"))]
                   (second @captured))
          (finally
            (.delete a-test)
            (.delete b-test)
            (.delete (io/file target-dir "a_test"))
            (.delete (io/file target-dir "b_test"))
            (.delete output-dir)
            (.delete target-dir)
            (.delete (io/file tmp-dir))))))

    (it "returns 0 when each Rust test compiles and passes"
      (with-output-files "gherclj-rust-framework-exit" {"a_test.rs" "#[test] fn a() {}"}
        (fn [output-dir]
          (should= 0 (with-redefs [fw/run-process! (constantly 0)]
                       (fw/run-specs {:framework :rust/rustc-test :output-dir (str output-dir) :rust-target-dir (str (io/file output-dir "target"))}))))))

    (it "throws with the exit code and file when rustc fails"
      (with-output-files "gherclj-rust-framework-exit" {"a_test.rs" "#[test] fn a() {}"}
        (fn [output-dir]
          (let [e (try (with-redefs [fw/run-process! (constantly 1)]
                         (fw/run-specs {:framework :rust/rustc-test :output-dir (str output-dir) :rust-target-dir (str (io/file output-dir "target"))}))
                       nil
                       (catch clojure.lang.ExceptionInfo e e))]
            (should= "rustc failed" (ex-message e))
            (should= 1 (:exit (ex-data e)))
            (should= (str (io/file output-dir "a_test.rs")) (:file (ex-data e)))))))

    (it "throws with the exit code and file when the Rust test binary fails"
      (with-output-files "gherclj-rust-framework-exit" {"a_test.rs" "#[test] fn a() {}"}
        (fn [output-dir]
          (let [e (try (with-redefs [fw/run-process! (fn [cmd] (if (= "rustc" (first cmd)) 0 101))]
                         (fw/run-specs {:framework :rust/rustc-test :output-dir (str output-dir) :rust-target-dir (str (io/file output-dir "target"))}))
                       nil
                       (catch clojure.lang.ExceptionInfo e e))]
            (should= "rust test binary failed" (ex-message e))
            (should= 101 (:exit (ex-data e)))
            (should= (str (io/file output-dir "a_test.rs")) (:file (ex-data e)))))))))
