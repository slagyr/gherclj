Feature: Table vocabulary

  A step can declare the words its table takes, one `column` per word,
  after its docstring. gherclj checks every table given to that step when
  it generates specs, before any test runs, and names the feature line
  of anything it does not accept. A step that declares nothing is not
  checked.

  The scenarios use the fixture namespace gherclj.sample.table-steps:
  "{who} acts:" declares does (required, one of moves, attacks, dodges),
  to, and roll (int); "the heroes:" and "the monsters:" share a group of
  columns, name (required) and hp (int), and the monsters add kind;
  "the log:" declares nothing. Each helper prints the headers it receives.

  Background:
    Given a features directory containing:
      | file           |
      | battle.feature |

  # --- Checks ---

  Scenario: A table that uses only declared columns generates and runs
    Given the feature "battle.feature" contains:
      """
      Feature: Battle
        Scenario: Finn's turn
          When Finn acts:
            | does    | to   | roll |
            | moves   | 4,3  |      |
            | attacks | Grik | 17   |
      """
    When running gherclj with "-f features -s gherclj.sample.table-steps"
    Then the output should contain "acts got: does, to, roll"
    And the exit code should be zero

  Scenario: An undeclared column fails generation and lists the declared ones
    Given the feature "battle.feature" contains:
      """
      Feature: Battle
        Scenario: Finn's turn
          When Finn acts:
            | does    | to   | rolls |
            | attacks | Grik | 17    |
      """
    When running gherclj with "-f features -s gherclj.sample.table-steps"
    Then the error output should contain lines:
      | battle.feature:4: unknown column "rolls" for "{who} acts:" |
      | Declared columns: does, to, roll                           |
    And the exit code should be non-zero

  Scenario: A missing required column fails generation
    Given the feature "battle.feature" contains:
      """
      Feature: Battle
        Scenario: Finn's turn
          When Finn acts:
            | to   | roll |
            | Grik | 17   |
      """
    When running gherclj with "-f features -s gherclj.sample.table-steps"
    Then the error output should contain lines:
      | battle.feature:4: missing required column "does" for "{who} acts:" |
    And the exit code should be non-zero

  Scenario: An empty cell in a required column fails generation
    Given the feature "battle.feature" contains:
      """
      Feature: Battle
        Scenario: Finn's turn
          When Finn acts:
            | does    | to   |
            | attacks | Grik |
            |         | 4,3  |
      """
    When running gherclj with "-f features -s gherclj.sample.table-steps"
    Then the error output should contain lines:
      | battle.feature:6: empty cell in required column "does" for "{who} acts:" |
    And the exit code should be non-zero

  Scenario: A value outside one-of fails generation and lists the allowed values
    Given the feature "battle.feature" contains:
      """
      Feature: Battle
        Scenario: Finn's turn
          When Finn acts:
            | does  | to   |
            | casts | Grik |
      """
    When running gherclj with "-f features -s gherclj.sample.table-steps"
    Then the error output should contain lines:
      | battle.feature:5: "casts" is not allowed in column "does" for "{who} acts:" |
      | Allowed: moves, attacks, dodges                                             |
    And the exit code should be non-zero

  Scenario: A value that is not a whole number in an int column fails generation
    Given the feature "battle.feature" contains:
      """
      Feature: Battle
        Scenario: Finn's turn
          When Finn acts:
            | does    | roll |
            | attacks | high |
      """
    When running gherclj with "-f features -s gherclj.sample.table-steps"
    Then the error output should contain lines:
      | battle.feature:5: "high" in column "roll" is not a whole number for "{who} acts:" |
    And the exit code should be non-zero

  Scenario: Every problem in a run is reported, not only the first
    Given the feature "battle.feature" contains:
      """
      Feature: Battle
        Scenario: Finn's turn
          When Finn acts:
            | does  | roll |
            | casts | high |
        Scenario: Sola's turn
          When Sola acts:
            | does   | rolls |
            | dodges | 3     |
      """
    When running gherclj with "-f features -s gherclj.sample.table-steps"
    Then the error output should contain lines:
      | battle.feature:5: "casts" is not allowed in column "does"       |
      | battle.feature:5: "high" in column "roll" is not a whole number |
      | battle.feature:8: unknown column "rolls"                        |
    And the exit code should be non-zero

  Scenario: A declared table step given no table fails generation
    Given the feature "battle.feature" contains:
      """
      Feature: Battle
        Scenario: Finn's turn
          When Finn acts:
      """
    When running gherclj with "-f features -s gherclj.sample.table-steps"
    Then the error output should contain lines:
      | battle.feature:3: "{who} acts:" takes a table |
      | Declared columns: does, to, roll              |
    And the exit code should be non-zero

  Scenario: A declared table with a header and no rows fails generation
    Given the feature "battle.feature" contains:
      """
      Feature: Battle
        Scenario: Finn's turn
          When Finn acts:
            | does | to |
      """
    When running gherclj with "-f features -s gherclj.sample.table-steps"
    Then the error output should contain lines:
      | battle.feature:4: the table for "{who} acts:" has a header and no rows |
    And the exit code should be non-zero

  Scenario: A shared group of columns is checked in every step that includes it
    Given the feature "battle.feature" contains:
      """
      Feature: Battle
        Scenario: The fight begins
          Given the heroes:
            | name | hp   |
            | Finn | lots |
          And the monsters:
            | name | hp   | kind   |
            | Grik | many | goblin |
      """
    When running gherclj with "-f features -s gherclj.sample.table-steps"
    Then the error output should contain lines:
      | battle.feature:5: "lots" in column "hp" is not a whole number for "the heroes:"   |
      | battle.feature:8: "many" in column "hp" is not a whole number for "the monsters:" |
    And the exit code should be non-zero

  Scenario: An outline is checked after substitution and names the Examples row
    Given the feature "battle.feature" contains:
      """
      Feature: Battle
        Scenario Outline: A turn
          When Finn acts:
            | does   | roll   |
            | <does> | <roll> |
          Examples:
            | does    | roll |
            | attacks | 17   |
            | casts   | 9    |
      """
    When running gherclj with "-f features -s gherclj.sample.table-steps"
    Then the error output should contain lines:
      | battle.feature:9: "casts" is not allowed in column "does" for "{who} acts:" (table row at line 5) |
    And the error output should not contain "battle.feature:8"
    And the exit code should be non-zero

  Scenario: Comment columns never reach the helper, declared or not
    Given the feature "battle.feature" contains:
      """
      Feature: Battle
        Scenario: Finn's turn
          Given the log:
            | entry  | #why         |
            | opened | for the test |
          When Finn acts:
            | does    | to   | #why            |
            | attacks | Grik | Grik is closest |
      """
    When running gherclj with "-f features -s gherclj.sample.table-steps"
    Then the output should contain lines:
      | log got: entry     |
      | acts got: does, to |
    And the error output should not contain "unknown column"
    And the exit code should be zero

  Scenario: A step that declares nothing is not checked
    Given the feature "battle.feature" contains:
      """
      Feature: Battle
        Scenario: Notes
          Given the log:
            | anything | at all |
            | goes     | here   |
      """
    When running gherclj with "-f features -s gherclj.sample.table-steps"
    Then the output should contain "log got: anything, at all"
    And the exit code should be zero

  # --- Catalog ---

  Scenario: steps shows a table step's columns under its docstring
    When running gherclj with "-s gherclj.sample.table-steps steps"
    Then the catalog output should include:
      """
      {who} acts:  (table_steps.clj:
        What a hero does on their turn, one row per thing done.
        columns
          does *  what is done
                  one of: moves | attacks | dodges
          to      a target or a square
          roll    the die to load
                  whole number
      """

  Scenario: A step that includes a shared group shows its full list
    When running gherclj with "-s gherclj.sample.table-steps steps"
    Then the catalog output should include:
      """
      the monsters:  (table_steps.clj:
        What the party fights.
        columns
          name *  who it is
          hp      hit points
                  whole number
          kind    what sort of monster
      """

  Scenario: steps <word> finds every step whose table takes that word
    When running gherclj with "-s gherclj.sample.table-steps steps hp"
    Then the output should contain "the heroes:"
    And the output should contain "the monsters:"
    And the output should not contain "{who} acts:"

  Scenario: The catalog shows no columns for a step that declares nothing
    When running gherclj with "-s gherclj.sample.table-steps steps log"
    Then the output should contain "the log:"
    And the output should not contain "columns"

  Scenario: steps --edn carries a table step's columns as data
    When running gherclj with "-s gherclj.sample.table-steps steps --edn"
    Then the output should be valid EDN
    And the EDN output for "{who} acts:" should have columns:
      | name | description          | required | type | values                 |
      | does | what is done         | true     |      | moves, attacks, dodges |
      | to   | a target or a square | false    |      |                        |
      | roll | the die to load      | false    | int  |                        |

  Scenario: steps --json carries a table step's columns as data
    When running gherclj with "-s gherclj.sample.table-steps steps --json"
    Then the output should be valid JSON
    And the JSON output for "{who} acts:" should have columns:
      | name | description          | required | type | values                 |
      | does | what is done         | true     |      | moves, attacks, dodges |
      | to   | a target or a square | false    |      |                        |
      | roll | the die to load      | false    | int  |                        |

  Scenario: match shows the matched step's declared columns
    When running gherclj with "-s gherclj.sample.table-steps match When Finn acts:"
    Then the output should contain lines:
      | Pattern: {who} acts: |
      | Columns:             |
      | does *  what is done |
      | to      a target     |
      | roll    the die      |

  Scenario: A header given twice fails generation
    Given the feature "battle.feature" contains:
      """
      Feature: Battle
        Scenario: Finn's turn
          When Finn acts:
            | does    | does  | to   |
            | attacks | moves | Grik |
      """
    When running gherclj with "-f features -s gherclj.sample.table-steps"
    Then the error output should contain lines:
      | features/battle.feature:4: column "does" is given twice for "{who} acts:" |
    And the exit code should be non-zero

  Scenario: An int column with one-of takes a whole number or one of its words
    Given the feature "battle.feature" contains:
      """
      Feature: Battle
        Scenario: Time runs down
          Given the clock:
            | turns |
            | 3     |
            | none  |
      """
    When running gherclj with "-f features -s gherclj.sample.table-steps"
    Then the output should contain "clock got: turns"
    And the exit code should be zero

  Scenario: An int column with one-of refuses anything else and says what it takes
    Given the feature "battle.feature" contains:
      """
      Feature: Battle
        Scenario: Time runs down
          Given the clock:
            | turns |
            | lots  |
      """
    When running gherclj with "-f features -s gherclj.sample.table-steps"
    Then the error output should contain lines:
      | features/battle.feature:5: "lots" is not allowed in column "turns" for "the clock:" |
      | Allowed: a whole number, none                                                      |
    And the exit code should be non-zero

  Scenario: steps wraps a long description and a long list of values at 80 characters
    When running gherclj with "-s gherclj.sample.table-steps steps"
    Then the catalog output should include:
      """
      the weather:  (table_steps.clj:
        What the sky is doing.
        columns
          sky  what the sky looks like from the door, which the narrator mentions when
               a scene opens outdoors
               one of: clear | cloudy | overcast | drizzle | rain | downpour | storm |
               fog | mist | snow | sleet | hail | wind
      """

  Scenario: steps shows an int column with one-of as a whole number or its words
    When running gherclj with "-s gherclj.sample.table-steps steps"
    Then the catalog output should include:
      """
      the clock:  (table_steps.clj:
        How long is left.
        columns
          turns  turns left, or none
                 whole number, or one of: none
      """

  Scenario: steps <word> matches phrases and declared words, not descriptions or values
    When running gherclj with "-s gherclj.sample.table-steps steps sky"
    Then the output should contain "the weather:"
    When running gherclj with "-s gherclj.sample.table-steps steps narrator"
    Then the output should not contain "the weather:"
    When running gherclj with "-s gherclj.sample.table-steps steps drizzle"
    Then the output should not contain "the weather:"

  @wip
  Scenario: steps wraps a long step docstring at 80 characters
    When running gherclj with "-s gherclj.sample.table-steps steps"
    Then the catalog output should include:
      """
      the forecast is read  (table_steps.clj:
        What the narrator says about tomorrow's weather when the party rests, which
        changes nothing in the game but sets the mood for the next scene.
      """

  @wip
  Scenario: A long list of allowed values in a generation problem wraps at 80 characters
    Given the feature "battle.feature" contains:
      """
      Feature: Battle
        Scenario: Setting out
          Given the weather:
            | sky     |
            | thunder |
      """
    When running gherclj with "-f features -s gherclj.sample.table-steps"
    Then the error output should contain lines:
      | features/battle.feature:5: "thunder" is not allowed in column "sky" for "the weather:" |
      | Allowed: clear, cloudy, overcast, drizzle, rain, downpour, storm, fog, mist,         |
      | snow, sleet, hail, wind                                                               |
    And the error output should not contain "mist, snow"
    And the exit code should be non-zero
