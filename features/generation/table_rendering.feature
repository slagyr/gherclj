@wip
Feature: Table rendering in typed languages

  A step table reaches the helper as data in every framework. Go, Java,
  C# and Rust get a grid of strings from their standard library, with the
  header as row 0; Bash gets one argument, a line per row with cells
  separated by the ASCII unit separator (\x1f). Python, Ruby,
  JavaScript, TypeScript and Clojure keep their headers-and-rows maps.

  The scenarios use the fixture namespace gherclj.sample.table-render-steps,
  whose one step "the party:" routes to the helper party.

  Background:
    Given step namespaces include pattern "gherclj.sample.table-render-steps"
    And a features directory containing:
      | file          |
      | party.feature |
    And the feature "party.feature" contains:
      """
      Feature: Party
        Scenario: Who is here
          Given the party:
            | name | says     |
            | Finn | say "hi" |
      """
    And the parse stage has run

  Scenario: Go helpers get a [][]string with the header as row 0
    When the generate stage runs with framework :go/testing
    Then "target/gherclj/generated/party_test.go" should exist and:
      | check    | value                                                        |
      | contains | Party([][]string{{"name", "says"}, {"Finn", "say \"hi\""}}) |

  Scenario: Java helpers get a String[][] with the header as row 0
    When the generate stage runs with framework :java/junit5
    Then "target/gherclj/generated/airlock/PartyTest.java" should exist and:
      | check    | value                                                               |
      | contains | party(new String[][] {{"name", "says"}, {"Finn", "say \"hi\""}}); |

  Scenario: C# helpers get a string[][] with the header as row 0
    When the generate stage runs with framework :csharp/xunit
    Then "target/gherclj/generated/party_test.cs" should exist and:
      | check    | value                                                                       |
      | contains | Party(new[] { new[] { "name", "says" }, new[] { "Finn", "say \"hi\"" } }); |

  Scenario: Rust helpers get a &[&[&str]] with the header as row 0
    When the generate stage runs with framework :rust/rustc-test
    Then "target/gherclj/generated/party_test.rs" should exist and:
      | check    | value                                                  |
      | contains | party(&[&["name", "says"], &["Finn", "say \"hi\""]]); |

  Scenario: Bash helpers get one argument, a line per row with cells separated by the unit separator
    When the generate stage runs with framework :bash/testing
    Then "target/gherclj/generated/party_test.sh" should exist and:
      | check    | value                                   |
      | contains | party $'name\x1fsays\nFinn\x1fsay "hi"' |

  Scenario: Python helpers keep their headers-and-rows map
    When the generate stage runs with framework :python/pytest
    Then "target/gherclj/generated/party_test.py" should exist and:
      | check    | value                                                                |
      | contains | party({'headers': ['name', 'says'], 'rows': [['Finn', 'say "hi"']] |
