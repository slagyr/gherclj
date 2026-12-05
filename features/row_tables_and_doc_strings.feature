@wip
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
