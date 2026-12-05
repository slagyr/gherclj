@wip
Feature: Row table rendering

  A step that declares rows hands its helper a map of word to value in
  every framework: Go, Java, C# and Rust get their standard library's
  string map; Bash gets one argument, a line per word with the word and
  value separated by the ASCII unit separator (\x1f); the dynamic
  languages get their own map. Order is not promised.

  The scenarios use the fixture namespace gherclj.sample.table-render-steps,
  whose step "the door:" declares rows heroes and says and routes to the
  helper door.

  Background:
    Given step namespaces include pattern "gherclj.sample.table-render-steps"
    And a features directory containing:
      | file         |
      | door.feature |
    And the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Arrival
          Given the door:
            | heroes | Finn, Sola |
            | says   | say "hi"   |
      """
    And the parse stage has run

  Scenario: Go helpers get a map[string]string
    When the generate stage runs with framework :go/testing
    Then "target/gherclj/generated/door_test.go" should exist and:
      | check    | value                                                                  |
      | contains | Door(map[string]string{"heroes": "Finn, Sola", "says": "say \"hi\""}) |

  Scenario: Java helpers get a Map<String, String>
    When the generate stage runs with framework :java/junit5
    Then "target/gherclj/generated/airlock/DoorTest.java" should exist and:
      | check    | value                                                                                   |
      | contains | door(Map.ofEntries(Map.entry("heroes", "Finn, Sola"), Map.entry("says", "say \"hi\""))); |

  Scenario: C# helpers get a Dictionary<string, string>
    When the generate stage runs with framework :csharp/xunit
    Then "target/gherclj/generated/door_test.cs" should exist and:
      | check    | value                                                                                   |
      | contains | Door(new Dictionary<string, string> { ["heroes"] = "Finn, Sola", ["says"] = "say \"hi\"" }); |

  Scenario: Rust helpers get a &HashMap<&str, &str>
    When the generate stage runs with framework :rust/rustc-test
    Then "target/gherclj/generated/door_test.rs" should exist and:
      | check    | value                                                                  |
      | contains | door(&HashMap::from([("heroes", "Finn, Sola"), ("says", "say \"hi\"")])); |

  Scenario: Bash helpers get one argument, a line per word with the value after the unit separator
    When the generate stage runs with framework :bash/testing
    Then "target/gherclj/generated/door_test.sh" should exist and:
      | check    | value                                            |
      | contains | door $'heroes\x1fFinn, Sola\nsays\x1fsay "hi"' |

  Scenario: Python helpers get a dict of word to value
    When the generate stage runs with framework :python/pytest
    Then "target/gherclj/generated/door_test.py" should exist and:
      | check    | value                                                   |
      | contains | door({'heroes': 'Finn, Sola', 'says': 'say "hi"'}) |
