(ns gherclj.parser-spec
  (:require [speclj.core :refer :all]
            [clojure.java.io :as io]
            [gherclj.parser :as parser]))

(defn- tmp-root [name]
  (str (System/getProperty "java.io.tmpdir") "/gherclj-parser-spec-" name))

(defn- cleanup [& dirs]
  (doseq [dir dirs]
    (doseq [f (reverse (file-seq (io/file dir)))]
      (.delete f))))

(describe "Parser"

  (context "basic parsing"

    (it "parses all step keyword types"
      (let [ir (parser/parse-feature
                 (str "Feature: Keywords\n"
                      "\n"
                      "  Scenario: All types\n"
                      "    Given a precondition\n"
                      "    And another precondition\n"
                      "    But not this one\n"
                      "    When an action\n"
                      "    Then a result\n"
                      "    And another result\n"))]
        (should= 6 (count (:steps (first (:scenarios ir)))))
        (should= :given (:type (nth (:steps (first (:scenarios ir))) 0)))
        (should= :and (:type (nth (:steps (first (:scenarios ir))) 1)))
        (should= :but (:type (nth (:steps (first (:scenarios ir))) 2)))
        (should= :when (:type (nth (:steps (first (:scenarios ir))) 3)))
        (should= :then (:type (nth (:steps (first (:scenarios ir))) 4)))
        (should= :and (:type (nth (:steps (first (:scenarios ir))) 5)))))

    (it "parses a data table attached to a step"
      (let [ir (parser/parse-feature
                 (str "Feature: Tables\n"
                      "\n"
                      "  Scenario: With table\n"
                      "    Given users:\n"
                      "      | name  | role  |\n"
                      "      | alice | admin |\n"
                      "      | bob   | guest |\n"))
            table (:table (first (:steps (first (:scenarios ir)))))]
        (should= ["name" "role"] (:headers table))
        (should= [["alice" "admin"] ["bob" "guest"]] (:rows table))))

    (it "records 1-based line numbers on scenarios and steps"
      (let [ir (parser/parse-feature
                 (str "Feature: Login\n"
                      "\n"
                      "  Scenario: Successful login\n"
                      "    Given a valid user\n"
                      "    When the user logs in\n"
                      "    Then the user sees the dashboard\n"))
            scenario (first (:scenarios ir))
            steps (:steps scenario)]
        (should= 3 (:line scenario))
        (should= 4 (:line (nth steps 0)))
        (should= 5 (:line (nth steps 1)))
        (should= 6 (:line (nth steps 2)))))

    (it "records header and data-row line numbers on tables"
      (let [ir (parser/parse-feature
                 (str "Feature: Tables\n"
                      "\n"
                      "  Scenario: With table\n"
                      "    Given users:\n"
                      "      | name  | role  |\n"
                      "      | alice | admin |\n"
                      "      | bob   | guest |\n"))
            table (:table (first (:steps (first (:scenarios ir)))))]
        (should= 4 (:line (first (:steps (first (:scenarios ir))))))
        (should= 5 (:header-line table))
        (should= [6 7] (:row-lines table))))

    (it "drops comment columns, whose header starts with #, from a step's table"
      (let [ir (parser/parse-feature
                 (str "Feature: Tables\n"
                      "\n"
                      "  Scenario: With comments\n"
                      "    Given users:\n"
                      "      | #note  | name  | #why     | role  |\n"
                      "      | first  | alice | the boss | admin |\n"
                      "      | second | bob   | a guest  | guest |\n"))
            table (:table (first (:steps (first (:scenarios ir)))))]
        (should= ["name" "role"] (:headers table))
        (should= [["alice" "admin"] ["bob" "guest"]] (:rows table))
        (should= 5 (:header-line table))
        (should= [6 7] (:row-lines table))))

    (it "keeps the cells as written when dropping comment columns changes the table"
      (let [ir (parser/parse-feature
                 (str "Feature: Tables\n"
                      "\n"
                      "  Scenario: A row table\n"
                      "    Given the door:\n"
                      "      | color  | #fff |\n"
                      "      | scenes | 3    |\n"))
            table (:table (first (:steps (first (:scenarios ir)))))]
        (should= ["color"] (:headers table))
        (should= [["scenes"]] (:rows table))
        (should= [["color" "#fff"] ["scenes" "3"]] (:raw-cells table))))

    (it "keeps the cells as written when a row is wider or narrower than the header"
      (let [ir (parser/parse-feature
                 (str "Feature: Tables\n"
                      "\n"
                      "  Scenario: A ragged table\n"
                      "    Given the door:\n"
                      "      | heroes | Finn |\n"
                      "      | scenes | 3 | 4 |\n"
                      "      | says |\n"))
            table (:table (first (:steps (first (:scenarios ir)))))]
        (should= [["scenes" "3"] ["says" ""]] (:rows table))
        (should= [["heroes" "Finn"] ["scenes" "3" "4"] ["says"]] (:raw-cells table))))

    (it "keeps no separate cells when every line fits the header"
      (let [ir (parser/parse-feature
                 (str "Feature: Tables\n"
                      "\n"
                      "  Scenario: Plain\n"
                      "    Given users:\n"
                      "      | name  | role  |\n"
                      "      | alice | admin |\n"))
            table (:table (first (:steps (first (:scenarios ir)))))]
        (should-not (contains? table :raw-cells))))

    (it "keeps a table whose headers are all ordinary words unchanged"
      (let [ir (parser/parse-feature
                 (str "Feature: Tables\n"
                      "\n"
                      "  Scenario: No comments\n"
                      "    Given users:\n"
                      "      | name  | ro#le |\n"
                      "      | alice | admin |\n"))
            table (:table (first (:steps (first (:scenarios ir)))))]
        (should= ["name" "ro#le"] (:headers table))
        (should= [["alice" "admin"]] (:rows table))))

    (it "records line numbers on background steps"
      (let [ir (parser/parse-feature
                 (str "Feature: BG\n"
                      "\n"
                      "  Background:\n"
                      "    Given setup\n"
                      "    And more setup\n"
                      "\n"
                      "  Scenario: Test\n"
                      "    When action\n"))
            bg-steps (:steps (:background ir))]
        (should= 4 (:line (nth bg-steps 0)))
        (should= 5 (:line (nth bg-steps 1)))))
    (it "parses a background section"
      (let [ir (parser/parse-feature
                 (str "Feature: BG\n"
                      "\n"
                      "  Background:\n"
                      "    Given setup\n"
                      "\n"
                      "  Scenario: Test\n"
                      "    When action\n"))]
        (should-not-be-nil (:background ir))
        (should= 1 (count (:steps (:background ir))))
        (should= "setup" (:text (first (:steps (:background ir)))))))

    (it "parses a feature description"
      (let [ir (parser/parse-feature
                 (str "Feature: Described\n"
                      "\n"
                      "  This is a description.\n"
                      "  Second line.\n"
                      "\n"
                      "  Scenario: Test\n"
                      "    Given something\n"))]
        (should= "This is a description.\nSecond line." (:description ir))))

    (it "parses a step followed by a table then another step"
      (let [ir (parser/parse-feature
                 (str "Feature: TableFlush\n"
                      "\n"
                      "  Scenario: Table then step\n"
                      "    Given users:\n"
                      "      | name  |\n"
                      "      | alice |\n"
                      "    Then something happens\n"))]
        (should= 2 (count (:steps (first (:scenarios ir)))))
        (let [table (:table (first (:steps (first (:scenarios ir)))))]
          (should= ["name"] (:headers table))
          (should= [["alice"]] (:rows table)))
        (should= "something happens"
                 (:text (second (:steps (first (:scenarios ir))))))))

    (it "parses background with table line"
      (let [ir (parser/parse-feature
                 (str "Feature: BG Table\n"
                      "\n"
                      "  Background:\n"
                      "    Given users:\n"
                      "      | name  |\n"
                      "      | alice |\n"
                      "\n"
                      "  Scenario: Test\n"
                      "    When action\n"))]
        (let [table (:table (first (:steps (:background ir))))]
          (should= ["name"] (:headers table))
          (should= [["alice"]] (:rows table)))))

    (it "parses multiple scenarios"
      (let [ir (parser/parse-feature
                 (str "Feature: Multi\n"
                      "\n"
                      "  Scenario: First\n"
                      "    Given one\n"
                      "\n"
                      "  Scenario: Second\n"
                      "    Given two\n"))]
        (should= 2 (count (:scenarios ir)))
        (should= "First" (:scenario (first (:scenarios ir))))
        (should= "Second" (:scenario (second (:scenarios ir)))))))

  (context "step keyword edge cases"

    (it "parses But keyword"
      (let [ir (parser/parse-feature
                 (str "Feature: But\n"
                      "\n"
                      "  Scenario: Test\n"
                      "    Given precondition\n"
                      "    But not this\n"))]
        (should= :but (:type (second (:steps (first (:scenarios ir)))))))))

  (context "doc-strings"

    (it "attaches a doc-string to a step"
      (let [ir (parser/parse-feature
                 (str "Feature: Docs\n"
                      "\n"
                      "  Scenario: Has doc-string\n"
                      "    Given a feature file containing:\n"
                      "      \"\"\"\n"
                      "      hello world\n"
                      "      \"\"\"\n"
                      "    Then something happens\n"))]
        (should= "hello world"
                 (:doc-string (first (:steps (first (:scenarios ir))))))))

    (it "preserves multi-line doc-string content"
      (let [ir (parser/parse-feature
                 (str "Feature: Docs\n"
                      "\n"
                      "  Scenario: Multi-line\n"
                      "    Given input:\n"
                      "      \"\"\"\n"
                      "      line one\n"
                      "      line two\n"
                      "      line three\n"
                      "      \"\"\"\n"))]
        (should= "line one\nline two\nline three"
                 (:doc-string (first (:steps (first (:scenarios ir))))))))

    (it "records the feature line of the doc-string's opening quotes"
      (let [ir (parser/parse-feature
                 (str "Feature: Docs\n"
                      "\n"
                      "  Scenario: Has doc-string\n"
                      "    Given a document:\n"
                      "      \"\"\"\n"
                      "      Hello\n"
                      "      \"\"\"\n"))]
        (should= 5 (:doc-string-line (first (:steps (first (:scenarios ir))))))))

    (it "does not add doc-string to steps without one"
      (let [ir (parser/parse-feature
                 (str "Feature: No docs\n"
                      "\n"
                      "  Scenario: Plain\n"
                      "    Given something\n"
                      "    Then something else\n"))]
        (should-be-nil (:doc-string (first (:steps (first (:scenarios ir)))))))))

  (context "tags"

    (it "parses scenario tags into :tags vector"
      (let [ir (parser/parse-feature
                 (str "Feature: Tagged\n"
                      "\n"
                      "  @smoke\n"
                      "  Scenario: Fast\n"
                      "    Given something\n"))]
        (should= ["smoke"] (:tags (first (:scenarios ir))))))

    (it "parses multiple tags on a scenario"
      (let [ir (parser/parse-feature
                 (str "Feature: Multi\n"
                      "\n"
                      "  @smoke @fast\n"
                      "  Scenario: Quick\n"
                      "    Given something\n"))]
        (should= ["smoke" "fast"] (:tags (first (:scenarios ir))))))

    (it "does not add :tags to untagged scenarios"
      (let [ir (parser/parse-feature
                 (str "Feature: Plain\n"
                      "\n"
                      "  Scenario: No tags\n"
                      "    Given something\n"))]
        (should-be-nil (:tags (first (:scenarios ir))))))

    (it "parses feature-level tags"
      (let [ir (parser/parse-feature
                 (str "@api\n"
                      "Feature: API\n"
                      "\n"
                      "  Scenario: Test\n"
                      "    Given something\n"))]
        (should= ["api"] (:tags ir))
        (should= ["api"] (:tags (first (:scenarios ir))))))

    (it "merges feature and scenario tags"
      (let [ir (parser/parse-feature
                 (str "@api\n"
                      "Feature: API\n"
                      "\n"
                      "  @slow\n"
                      "  Scenario: Test\n"
                      "    Given something\n"))]
        (should= ["api" "slow"] (:tags (first (:scenarios ir))))))

    (it "uses :tags instead of :wip"
      (let [ir (parser/parse-feature
                 (str "Feature: WIP\n"
                      "\n"
                      "  @wip\n"
                      "  Scenario: Not ready\n"
                      "    Given something\n"))]
        (should= ["wip"] (:tags (first (:scenarios ir))))
        (should-be-nil (:wip (first (:scenarios ir)))))))

  (context "rules"

    (it "attaches rule name and line to scenarios under a Rule"
      (let [ir (parser/parse-feature
                 (str "Feature: Highlander\n"
                      "\n"
                      "  Rule: There can be only One\n"
                      "\n"
                      "    Scenario: Only One\n"
                      "      Given one ninja\n"))
            sc (first (:scenarios ir))]
        (should= "There can be only One" (:rule sc))
        (should= 3 (:rule-line sc))
        (should= "Only One" (:scenario sc))))

    (it "parses a nested Rule Background onto rule scenarios"
      (let [ir (parser/parse-feature
                 (str "Feature: Overdue\n"
                      "\n"
                      "  Rule: Notify\n"
                      "\n"
                      "    Background:\n"
                      "      Given overdue tasks\n"
                      "\n"
                      "    Scenario: First use\n"
                      "      When I open the app\n"))
            sc (first (:scenarios ir))]
        (should= "Notify" (:rule sc))
        (should= ["overdue tasks"] (mapv :text (:steps (:rule-background sc))))
        (should= 6 (:line (first (:steps (:rule-background sc)))))))

    (it "keeps feature Background separate from rule Background"
      (let [ir (parser/parse-feature
                 (str "Feature: Nested\n"
                      "\n"
                      "  Background:\n"
                      "    Given global\n"
                      "\n"
                      "  Rule: Client\n"
                      "\n"
                      "    Background:\n"
                      "      Given client\n"
                      "\n"
                      "    Scenario: Post\n"
                      "      When posting\n"))]
        (should= ["global"] (mapv :text (:steps (:background ir))))
        (should= ["client"] (mapv :text (:steps (:rule-background (first (:scenarios ir))))))))

    (it "merges rule tags into scenario tags"
      (let [ir (parser/parse-feature
                 (str "Feature: Tagged\n"
                      "\n"
                      "  @billing\n"
                      "  Rule: Invoices\n"
                      "\n"
                      "    @wip\n"
                      "    Scenario: Draft\n"
                      "      Given a draft\n"))
            sc (first (:scenarios ir))]
        (should= ["billing" "wip"] (:tags sc)))))

  (context "error reporting"

    (it "throws on missing Feature keyword"
      (should-throw RuntimeException
        (parser/parse-feature "Scenario: No feature\n  Given something\n")))

    (it "throws on empty input"
      (should-throw RuntimeException
        (parser/parse-feature ""))))

  (context "source qualification"

    (it "preserves bare :source for a single root"
      (let [features-dir (tmp-root "single")
            feature-file (io/file features-dir "auth/login.feature")]
        (io/make-parents feature-file)
        (spit feature-file "Feature: Login\n\n  Scenario: User logs in\n    Given a user\n")
        (try
          (let [irs (parser/parse-features-dir features-dir)
                ir (first irs)
                scenario (first (:scenarios ir))
                step (first (:steps scenario))]
            (should= 1 (count irs))
            (should= "Login" (:feature ir))
            (should= "auth/login.feature" (:source ir))
            (should= "User logs in" (:scenario scenario))
            (should= :given (:type step))
            (should= "a user" (:text step))
            (should= 3 (:line scenario))
            (should= 4 (:line step)))
          (finally
            (cleanup features-dir)))))

    (it "qualifies :source with the root path when multiple roots are parsed"
      (let [base-root (tmp-root "multi-base")
            module-root (tmp-root "multi-module")
            base-file (io/file base-root "auth/login.feature")
            module-file (io/file module-root "auth/login.feature")]
        (io/make-parents base-file)
        (io/make-parents module-file)
        (spit base-file "Feature: Base\n\n  Scenario: Login\n    Given a user\n")
        (spit module-file "Feature: Module\n\n  Scenario: SSO login\n    Given an SSO user\n")
        (try
          (should= [(str base-root "/auth/login.feature")
                    (str module-root "/auth/login.feature")]
                   (mapv :source (parser/parse-features-dir [base-root module-root])))
          (finally
            (cleanup base-root module-root))))))

  (context "scenario outlines"

    (it "expands outline to concrete scenarios"
      (let [ir (parser/parse-feature
                 (str "Feature: Login\n"
                      "\n"
                      "  Scenario Outline: Login with role\n"
                      "    Given a user \"<name>\" with role \"<role>\"\n"
                      "\n"
                      "    Examples:\n"
                      "      | name  | role  |\n"
                      "      | alice | admin |\n"
                      "      | bob   | guest |\n"))]
        (should= 2 (count (:scenarios ir)))
        (should= "Login with role — alice, admin" (:scenario (first (:scenarios ir))))
        (should= "Login with role — bob, guest" (:scenario (second (:scenarios ir))))
        (should= "a user \"alice\" with role \"admin\""
                 (:text (first (:steps (first (:scenarios ir))))))))

    (it "applies tags to all expanded scenarios"
      (let [ir (parser/parse-feature
                 (str "Feature: WIP\n"
                      "\n"
                      "  @wip\n"
                      "  Scenario Outline: Not ready\n"
                      "    Given value is <val>\n"
                      "\n"
                      "    Examples:\n"
                      "      | val |\n"
                      "      | one |\n"
                      "      | two |\n"))]
        (should= 2 (count (:scenarios ir)))
        (should= ["wip"] (:tags (first (:scenarios ir))))
        (should= ["wip"] (:tags (second (:scenarios ir))))))

    (it "substitutes placeholders in a step's table headers and cells"
      (let [ir (parser/parse-feature
                 (str "Feature: Tables\n"
                      "\n"
                      "  Scenario Outline: Check the <part>\n"
                      "    Then the report matches:\n"
                      "      | key | <column> |\n"
                      "      | <field> | <value> |\n"
                      "\n"
                      "    Examples:\n"
                      "      | part | column | field  | value |\n"
                      "      | hull | actual | status | sound |\n"))
            table (:table (first (:steps (first (:scenarios ir)))))]
        (should= ["key" "actual"] (:headers table))
        (should= [["status" "sound"]] (:rows table))))

    (it "substitutes placeholders in the cells as written, when the table keeps them"
      (let [ir (parser/parse-feature
                 (str "Feature: Tables\n"
                      "\n"
                      "  Scenario Outline: Arrive\n"
                      "    Given the door:\n"
                      "      | heroes    | #<who>  |\n"
                      "      | <setting> | <value> |\n"
                      "\n"
                      "    Examples:\n"
                      "      | who  | setting | value |\n"
                      "      | Finn | scenes  | 3     |\n"))
            table (:table (first (:steps (first (:scenarios ir)))))]
        (should= [["heroes" "#Finn"] ["scenes" "3"]] (:raw-cells table))))

    (it "records the feature line of the Examples row each scenario came from"
      (let [ir (parser/parse-feature
                 (str "Feature: Login\n"
                      "\n"
                      "  Scenario Outline: Login with role\n"
                      "    Given a user \"<name>\"\n"
                      "\n"
                      "    Examples:\n"
                      "      | name  |\n"
                      "      | alice |\n"
                      "      | bob   |\n"))]
        (should= [8 9] (mapv :example-line (:scenarios ir)))))

    (it "substitutes placeholders in a step's doc-string"
      (let [ir (parser/parse-feature
                 (str "Feature: Docs\n"
                      "\n"
                      "  Scenario Outline: Send <part>\n"
                      "    When the payload is sent:\n"
                      "      \"\"\"\n"
                      "      {\"part\": \"<part>\"}\n"
                      "      \"\"\"\n"
                      "\n"
                      "    Examples:\n"
                      "      | part |\n"
                      "      | hull |\n"))]
        (should= "{\"part\": \"hull\"}"
                 (:doc-string (first (:steps (first (:scenarios ir))))))))))
