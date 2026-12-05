(ns gherclj.frameworks.java.junit5-spec
  (:require [gherclj.framework :as fw]
            [gherclj.frameworks.java.junit5]
            [gherclj.frameworks.table-compile :as tc]
            [clojure.string :as str]
            [speclj.core :refer :all]))

(def config {:framework :java/junit5})

(def party-table {:headers ["name" "says"] :rows [["Finn" "say \"hi\""]] :header-line 4 :row-lines [5]})

(def door-step
  "A row table step whose value holds quotes and a backslash."
  {:name "door" :args []
   :table {:headers ["heroes" "Finn, Sola"] :rows [["says" "say \"hi\" at C:\\door"]] :header-line 4 :row-lines [5]}
   :row-table [["heroes" "Finn, Sola"] ["says" "say \"hi\" at C:\\door"]]})

(describe "JUnit 5 framework"

  (context "render-step with a table"

    (it "passes the table as a String[][] with the header as row 0"
      (should= "party(new String[][] {{\"name\", \"says\"}, {\"Finn\", \"say \\\"hi\\\"\"}});"
               (fw/render-step config {:name "party" :args [] :table party-table})))

    (it "puts the table after the step's other args"
      (should= "acts(\"Finn\", new String[][] {{\"does\"}, {\"attacks\"}});"
               (fw/render-step config {:name "acts" :args ["Finn"] :table {:headers ["does"] :rows [["attacks"]]}})))

    (it "escapes backslashes in cells"
      (should= "party(new String[][] {{\"path\"}, {\"C:\\\\dungeon\"}});"
               (fw/render-step config {:name "party" :args [] :table {:headers ["path"] :rows [["C:\\dungeon"]]}}))))

  (context "render-step with a row table"

    (it "passes the words and values as Map.ofEntries, escaping quotes and backslashes"
      (should= "door(Map.ofEntries(Map.entry(\"heroes\", \"Finn, Sola\"), Map.entry(\"says\", \"say \\\"hi\\\" at C:\\\\door\")));"
               (fw/render-step config door-step))))

  (context "generate-preamble"

    (it "imports java.util.Map when the feature hands a helper a row table"
      (should (str/includes? (fw/generate-preamble (assoc config :_row-tables? true) "door.feature" #{})
                             "import java.util.Map;\n")))

    (it "leaves java.util.Map out otherwise"
      (should-not (str/includes? (fw/generate-preamble config "party.feature" #{}) "java.util.Map"))))

  (context "compiling a generated table step"
    (tags :slow)

    (it "compiles with javac against a helper taking String[][] table"
      (tc/when-toolchain "javac"
        (tc/should-succeed
          (tc/run-in {"airlock/PartyTest.java"
                      (tc/generate :java/junit5 :imports ["static airlock.TableHelpers.party"])
                      "airlock/TableHelpers.java"
                      "package airlock;\n\npublic class TableHelpers {\n    public static void party(String[][] table) {}\n}\n"
                      ;; Stand-ins for the JUnit annotations, so no JUnit jar is needed.
                      "org/junit/jupiter/api/Test.java"
                      "package org.junit.jupiter.api;\n\npublic @interface Test {}\n"
                      "org/junit/jupiter/api/DisplayName.java"
                      "package org.junit.jupiter.api;\n\npublic @interface DisplayName { String value(); }\n"}
                     ["javac" "-d" "classes"
                      "airlock/PartyTest.java" "airlock/TableHelpers.java"
                      "org/junit/jupiter/api/Test.java" "org/junit/jupiter/api/DisplayName.java"]))))

    (it "compiles a row table step with javac against a helper taking Map<String, String> words"
      (tc/when-toolchain "javac"
        (tc/should-succeed
          (tc/run-in {"airlock/DoorTest.java"
                      (tc/generate :java/junit5 :ir tc/door-ir :imports ["static airlock.TableHelpers.door"])
                      "airlock/TableHelpers.java"
                      (str "package airlock;\n\nimport java.util.Map;\n\n"
                           "public class TableHelpers {\n    public static void door(Map<String, String> words) {}\n}\n")
                      "org/junit/jupiter/api/Test.java"
                      "package org.junit.jupiter.api;\n\npublic @interface Test {}\n"
                      "org/junit/jupiter/api/DisplayName.java"
                      "package org.junit.jupiter.api;\n\npublic @interface DisplayName { String value(); }\n"}
                     ["javac" "-d" "classes"
                      "airlock/DoorTest.java" "airlock/TableHelpers.java"
                      "org/junit/jupiter/api/Test.java" "org/junit/jupiter/api/DisplayName.java"])))))

  (context "run-specs"

    (it "runs mvn test with the passthrough options"
      (let [captured (atom nil)]
        (with-redefs [fw/run-process! (fn [cmd] (reset! captured cmd) 0)]
          (fw/run-specs (assoc config :framework-opts ["-q"])))
        (should= ["mvn" "test" "-q"] @captured)))

    (it "returns 0 when mvn test passes"
      (should= 0 (with-redefs [fw/run-process! (constantly 0)]
                   (fw/run-specs config))))

    (it "throws with the exit code when mvn test fails"
      (let [e (try (with-redefs [fw/run-process! (constantly 1)]
                     (fw/run-specs config))
                   nil
                   (catch clojure.lang.ExceptionInfo e e))]
        (should= "mvn test failed" (ex-message e))
        (should= 1 (:exit (ex-data e)))))))
