Feature: Row tables and doc-strings

  A step can declare the words of a table that runs down the side, one
  `row` per word, or that it takes a doc-string. gherclj checks both when
  it generates specs, the way it checks `column` tables, and names the
  feature line of anything it does not accept. A row table reaches the
  helper as a map of word to value.

  The scenarios use the fixture namespace gherclj.sample.row-steps:
  "a game at the door:" declares rows heroes (required), telling (one of
  full, streamlined, balanced) and scenes (int); "{who} says:" declares a
  doc-string; "the notes:" declares nothing. Each helper prints what it
  receives, map keys sorted.

  Background:
    Given a features directory containing:
      | file         |
      | door.feature |

  # --- Row tables ---

  Scenario: A row table reaches the helper as a map of word to value
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Arrival
          Given a game at the door:
            | heroes  | Finn, Sola  |
            | telling | streamlined |
            | scenes  | 3           |
      """
    When running gherclj with "-f features -s gherclj.sample.row-steps"
    Then the output should contain "game got: heroes=Finn, Sola; scenes=3; telling=streamlined"
    And the exit code should be zero

  Scenario: An undeclared word fails generation and lists the declared ones
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Arrival
          Given a game at the door:
            | heroes | Finn |
            | turns  | 3    |
      """
    When running gherclj with "-f features -s gherclj.sample.row-steps"
    Then the error output should contain lines:
      | door.feature:5: unknown row "turns" for "a game at the door:" |
      | Declared rows: heroes, telling, scenes                        |
    And the exit code should be non-zero

  Scenario: A missing required word fails generation
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Arrival
          Given a game at the door:
            | telling | full |
            | scenes  | 3    |
      """
    When running gherclj with "-f features -s gherclj.sample.row-steps"
    Then the error output should contain lines:
      | door.feature:4: missing required row "heroes" for "a game at the door:" |
    And the exit code should be non-zero

  Scenario: An empty value in a required word fails generation
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Arrival
          Given a game at the door:
            | heroes |   |
            | scenes | 3 |
      """
    When running gherclj with "-f features -s gherclj.sample.row-steps"
    Then the error output should contain lines:
      | door.feature:4: empty cell in required row "heroes" for "a game at the door:" |
    And the exit code should be non-zero

  Scenario: A word given twice fails generation and names the first line
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Arrival
          Given a game at the door:
            | heroes | Finn |
            | scenes | 3    |
            | heroes | Sola |
      """
    When running gherclj with "-f features -s gherclj.sample.row-steps"
    Then the error output should contain lines:
      | door.feature:6: row "heroes" is given twice for "a game at the door:" (first at line 4) |
    And the exit code should be non-zero

  Scenario: A line with more than one value fails generation
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Arrival
          Given a game at the door:
            | heroes | Finn | Sola |
      """
    When running gherclj with "-f features -s gherclj.sample.row-steps"
    Then the error output should contain lines:
      | door.feature:4: row "heroes" has 2 values, not one, for "a game at the door:" |
    And the exit code should be non-zero

  Scenario: A value outside one-of fails generation and lists the allowed values
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Arrival
          Given a game at the door:
            | heroes  | Finn |
            | telling | epic |
      """
    When running gherclj with "-f features -s gherclj.sample.row-steps"
    Then the error output should contain lines:
      | door.feature:5: "epic" is not allowed in row "telling" for "a game at the door:" |
      | Allowed: full, streamlined, balanced                                            |
    And the exit code should be non-zero

  Scenario: A value that is not a whole number in an int word fails generation
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Arrival
          Given a game at the door:
            | heroes | Finn |
            | scenes | many |
      """
    When running gherclj with "-f features -s gherclj.sample.row-steps"
    Then the error output should contain lines:
      | door.feature:5: "many" in row "scenes" is not a whole number for "a game at the door:" |
    And the exit code should be non-zero

  Scenario: An outline is checked after substitution, words included, and names the Examples row
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario Outline: Arrival
          Given a game at the door:
            | heroes    | Finn    |
            | <setting> | <value> |
          Examples:
            | setting | value |
            | scenes  | 3     |
            | turns   | 2     |
      """
    When running gherclj with "-f features -s gherclj.sample.row-steps"
    Then the error output should contain lines:
      | door.feature:9: unknown row "turns" for "a game at the door:" (table row at line 5) |
    And the error output should not contain "door.feature:8"
    And the exit code should be non-zero

  Scenario: A declared row step given no table fails generation
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Arrival
          Given a game at the door:
      """
    When running gherclj with "-f features -s gherclj.sample.row-steps"
    Then the error output should contain lines:
      | door.feature:3: "a game at the door:" takes a table |
      | Declared rows: heroes, telling, scenes              |
    And the exit code should be non-zero

  # --- Doc-strings ---

  Scenario: A doc-string reaches the helper as text
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Arrival
          When Finn says:
            \"\"\"
            We go in together.
            \"\"\"
      """
    When running gherclj with "-f features -s gherclj.sample.row-steps"
    Then the output should contain "says got: We go in together."
    And the exit code should be zero

  Scenario: A declared doc-string step given none fails generation
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Arrival
          When Finn says:
      """
    When running gherclj with "-f features -s gherclj.sample.row-steps"
    Then the error output should contain lines:
      | door.feature:3: "{who} says:" takes a doc-string |
      | Declared doc-string: the hero's words            |
    And the exit code should be non-zero

  Scenario: A declared doc-string step given a table fails generation
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Arrival
          When Finn says:
            | words |
            | hi    |
      """
    When running gherclj with "-f features -s gherclj.sample.row-steps"
    Then the error output should contain lines:
      | door.feature:4: "{who} says:" takes a doc-string, not a table |
    And the exit code should be non-zero

  Scenario: A declared table step given a doc-string fails generation
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Arrival
          Given a game at the door:
            \"\"\"
            heroes: Finn
            \"\"\"
      """
    When running gherclj with "-f features -s gherclj.sample.row-steps"
    Then the error output should contain lines:
      | door.feature:4: "a game at the door:" takes a table, not a doc-string |
    And the exit code should be non-zero

  Scenario: A step that declares nothing takes a doc-string unchecked
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Arrival
          Given the notes:
            \"\"\"
            anything at all
            \"\"\"
      """
    When running gherclj with "-f features -s gherclj.sample.row-steps"
    Then the output should contain "notes got: anything at all"
    And the exit code should be zero

  # --- Catalog ---

  Scenario: steps shows a row step's words under its docstring
    When running gherclj with "-s gherclj.sample.row-steps steps"
    Then the catalog output should include:
      """
      a game at the door:  (row_steps.clj:
        The game the scenario plays.
        rows
          heroes *  who is at the door
          telling   how it is told
                    one of: full | streamlined | balanced
          scenes    how long it runs
                    whole number
      """

  Scenario: steps shows a doc-string step's description
    When running gherclj with "-s gherclj.sample.row-steps steps"
    Then the catalog output should include:
      """
      {who} says:  (row_steps.clj:
        A hero speaks.
        doc-string  the hero's words
      """

  Scenario: steps <word> finds a step whose rows take that word
    When running gherclj with "-s gherclj.sample.row-steps steps scenes"
    Then the output should contain "a game at the door:"
    And the output should not contain "{who} says:"

  Scenario: steps --edn carries rows and the doc-string as data
    When running gherclj with "-s gherclj.sample.row-steps steps --edn"
    Then the output should be valid EDN
    And the EDN output for "a game at the door:" should have rows:
      | name    | description        | required | type | values                      |
      | heroes  | who is at the door | true     |      |                             |
      | telling | how it is told     | false    |      | full, streamlined, balanced |
      | scenes  | how long it runs   | false    | int  |                             |
    And the EDN output for "{who} says:" should have doc-string "the hero's words"

  Scenario: steps --json carries rows and the doc-string as data
    When running gherclj with "-s gherclj.sample.row-steps steps --json"
    Then the output should be valid JSON
    And the JSON output for "a game at the door:" should have rows:
      | name    | description        | required | type | values                      |
      | heroes  | who is at the door | true     |      |                             |
      | telling | how it is told     | false    |      | full, streamlined, balanced |
      | scenes  | how long it runs   | false    | int  |                             |
    And the JSON output for "{who} says:" should have doc-string "the hero's words"

  Scenario: match shows the matched step's rows or doc-string
    When running gherclj with "-s gherclj.sample.row-steps match Given a game at the door:"
    Then the output should contain lines:
      | Pattern: a game at the door: |
      | Rows:                        |
      | heroes *  who is at the door |
    When running gherclj with "-s gherclj.sample.row-steps match When Finn says:"
    Then the output should contain "Doc-string: the hero's words"
