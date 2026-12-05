(ns gherclj.frameworks.go.testing-spec
  (:require [gherclj.framework :as fw]
            [gherclj.frameworks.go.testing]
            [gherclj.frameworks.table-compile :as tc]
            [speclj.core :refer :all]))

(def config {:framework :go/testing :output-dir "tmp/generated"})

(def party-table {:headers ["name" "says"] :rows [["Finn" "say \"hi\""]] :header-line 4 :row-lines [5]})

(def door-step
  "A row table step whose value holds quotes and a backslash."
  {:name "door" :args []
   :table {:headers ["heroes" "Finn, Sola"] :rows [["says" "say \"hi\" at C:\\door"]] :header-line 4 :row-lines [5]}
   :row-table [["heroes" "Finn, Sola"] ["says" "say \"hi\" at C:\\door"]]})

(describe "Go testing framework"

  (context "render-step with a table"

    (it "passes the table as a [][]string with the header as row 0"
      (should= "Party([][]string{{\"name\", \"says\"}, {\"Finn\", \"say \\\"hi\\\"\"}})"
               (fw/render-step config {:name "party" :args [] :table party-table})))

    (it "puts the table after the step's other args"
      (should= "Acts(\"Finn\", [][]string{{\"does\"}, {\"attacks\"}})"
               (fw/render-step config {:name "acts" :args ["Finn"] :table {:headers ["does"] :rows [["attacks"]]}})))

    (it "escapes backslashes in cells"
      (should= "Party([][]string{{\"path\"}, {\"C:\\\\dungeon\"}})"
               (fw/render-step config {:name "party" :args [] :table {:headers ["path"] :rows [["C:\\dungeon"]]}}))))

  (context "render-step with a row table"

    (it "passes the words and values as a map[string]string, escaping quotes and backslashes"
      (should= "Door(map[string]string{\"heroes\": \"Finn, Sola\", \"says\": \"say \\\"hi\\\" at C:\\\\door\"})"
               (fw/render-step config door-step))))

  (context "compiling a generated table step"
    (tags :slow)

    (it "type-checks with go vet against a helper taking table [][]string"
      (tc/when-toolchain "go"
        (tc/should-succeed
          (tc/run-in {"go.mod"        "module party\n\ngo 1.18\n"
                      "party.go"      "package party\n\nfunc Party(table [][]string) {}\n"
                      "party_test.go" (tc/generate :go/testing :config {:go-package "party"})}
                     ["go" "vet" "./..."]))))

    (it "type-checks a row table step with go vet against a helper taking words map[string]string"
      (tc/when-toolchain "go"
        (tc/should-succeed
          (tc/run-in {"go.mod"       "module door\n\ngo 1.18\n"
                      "door.go"      "package door\n\nfunc Door(words map[string]string) {}\n"
                      "door_test.go" (tc/generate :go/testing :ir tc/door-ir :config {:go-package "door"})}
                     ["go" "vet" "./..."])))))

  (context "run-specs"

    (it "runs go test against the output directory, passthrough options first"
      (let [captured (atom nil)]
        (with-redefs [fw/run-process! (fn [cmd] (reset! captured cmd) 0)]
          (fw/run-specs (assoc config :framework-opts ["-v"])))
        (should= ["go" "test" "-v" "./tmp/generated/..."] @captured)))

    (it "returns 0 when go test passes"
      (should= 0 (with-redefs [fw/run-process! (constantly 0)]
                   (fw/run-specs config))))

    (it "throws with the exit code when go test fails"
      (let [e (try (with-redefs [fw/run-process! (constantly 1)]
                     (fw/run-specs config))
                   nil
                   (catch clojure.lang.ExceptionInfo e e))]
        (should= "go test failed" (ex-message e))
        (should= 1 (:exit (ex-data e)))))))
