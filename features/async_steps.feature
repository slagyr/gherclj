@wip
Feature: Asynchronous steps

  A TypeScript or JavaScript helper may return a promise. The generated
  scenario is an async test that awaits each step, so a step starts only
  when the one before it has settled, and a rejection fails the scenario
  at that step. A helper that returns a plain value runs as before:
  awaiting a value that is not a promise gives back the value.

  Each step goes through ghercljStep, a small function generated at the
  top of the spec. When a step throws or its promise rejects, ghercljStep
  rethrows an error that names the step and its feature line, with the
  original as its cause. That holds even when the promise rejects from a
  timer or callback, where the JavaScript stack no longer reaches the
  generated call.

  A step that never settles is stopped by the runner's own timeout. Node
  has none by default; pass one after --, for example
  -- --test-timeout=5000. The report names the scenario that timed out.

  The run scenarios use the fixture namespaces
  gherclj.sample.async-javascript-steps (helper lib/door.js) and
  gherclj.sample.async-typescript-steps (helper lib/door.ts). Both route
  the same five steps: "the door opens slowly" to door.open-slowly,
  "the door closes" to door.close, "the door log should be {log:string}"
  to door.log-should-be, "the door jams after a delay" to door.jam-later
  and "the door never settles" to door.never-settle. The Background
  writes both helpers: openSlowly waits 50ms before it writes to the
  log, and jamLater rejects from a timer after 50ms.

  Background:
    Given a features directory containing:
      | file         |
      | door.feature |
    And the file "package.json" contains:
      """
      {"type": "module"}
      """
    And the file "lib/door.js" contains:
      """
      const log = []
      const later = (ms) => new Promise((resolve) => setTimeout(resolve, ms))

      export async function openSlowly() {
        await later(50)
        log.push('opened')
      }

      export function close() {
        log.push('closed')
      }

      export function logShouldBe(expected) {
        const actual = log.join(',')
        if (actual !== expected) throw new Error(`expected the log to be ${expected} but it was ${actual}`)
      }

      export function jamLater() {
        return new Promise((_, reject) => setTimeout(() => reject(new Error('the door jammed')), 50))
      }

      export function neverSettle() {
        return new Promise(() => {})
      }
      """
    And the file "lib/door.ts" contains:
      """
      const log: string[] = []
      const later = (ms: number): Promise<void> => new Promise((resolve) => setTimeout(resolve, ms))

      export async function openSlowly(): Promise<void> {
        await later(50)
        log.push('opened')
      }

      export function close(): void {
        log.push('closed')
      }

      export function logShouldBe(expected: string): void {
        const actual = log.join(',')
        if (actual !== expected) throw new Error(`expected the log to be ${expected} but it was ${actual}`)
      }

      export function jamLater(): Promise<void> {
        return new Promise((_, reject) => setTimeout(() => reject(new Error('the door jammed')), 50))
      }

      export function neverSettle(): Promise<void> {
        return new Promise(() => {})
      }
      """

  # --- The generated shape ---

  Scenario: A generated JavaScript scenario awaits each step through ghercljStep
    Given step namespace "gherclj.sample.javascript-app-steps"
    And a feature named "Login" from source "login.feature"
    And a scenario "Valid credentials" with steps:
      | type  | text                                  |
      | given | a JavaScript user "alice"             |
      | when  | the JavaScript user logs in           |
      | then  | the JavaScript response should be 200 |
    When generating the spec with framework :javascript/node-test
    Then the generated code should be:
      """
      // generated from login.feature
      import test from 'node:test'
      import * as javascript_app_steps from '../../../lib/javascript_app_steps.js'

      async function ghercljStep(label, location, call) {
        try {
          return await call()
        } catch (error) {
          throw new Error(`${label}\n  at ${location}`, { cause: error })
        }
      }

      test('Valid credentials', async () => {
        const subject = new javascript_app_steps.SampleAppSteps()
        // Given a JavaScript user "alice"  (login.feature)
        await ghercljStep('Given a JavaScript user "alice"', 'login.feature', () => subject.createAdventurer('alice'))
        // When the JavaScript user logs in  (login.feature)
        await ghercljStep('When the JavaScript user logs in', 'login.feature', () => subject.enterTheRealm())
        // Then the JavaScript response should be 200  (login.feature)
        await ghercljStep('Then the JavaScript response should be 200', 'login.feature', () => subject.verifyOutcome(200))
      })
      """

  Scenario: A generated TypeScript scenario awaits each step through ghercljStep
    Given step namespace "gherclj.sample.typescript-app-steps"
    And a feature named "Login" from source "login.feature"
    And a scenario "Valid credentials" with steps:
      | type  | text                                  |
      | given | a TypeScript user "alice"             |
      | when  | the TypeScript user logs in           |
      | then  | the TypeScript response should be 200 |
    When generating the spec with framework :typescript/node-test
    Then the generated code should be:
      """
      // generated from login.feature
      import { beforeEach, describe, test } from 'node:test'
      import * as typescript_app_steps from '../../../lib/typescript_app_steps'

      async function ghercljStep<T>(label: string, location: string, call: () => T | PromiseLike<T>): Promise<T> {
        try {
          return await call()
        } catch (error) {
          throw new Error(`${label}\n  at ${location}`, { cause: error })
        }
      }

      describe('Login', () => {
        let subject: typescript_app_steps.SampleAppSteps
        beforeEach(() => {
          subject = new typescript_app_steps.SampleAppSteps()
        })


        test('Valid credentials', async () => {
          // Given a TypeScript user "alice"  (login.feature)
          await ghercljStep('Given a TypeScript user "alice"', 'login.feature', () => subject.createAdventurer('alice'))
          // When the TypeScript user logs in  (login.feature)
          await ghercljStep('When the TypeScript user logs in', 'login.feature', () => subject.enterTheRealm())
          // Then the TypeScript response should be 200  (login.feature)
          await ghercljStep('Then the TypeScript response should be 200', 'login.feature', () => subject.verifyOutcome(200))
        })
      })
      """

  # --- Running JavaScript specs ---

  Scenario: A step that returns a promise finishes before the next step starts
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Opening, then closing
          When the door opens slowly
          And the door closes
          Then the door log should be "opened,closed"
      """
    When running gherclj with "-s gherclj.sample.async-javascript-steps -F javascript/node-test"
    Then "target/gherclj/generated/door_test.js" should exist and:
      | check    | value                                                                                      |
      | contains | test('Opening, then closing', async () => {                                                |
      | contains | await ghercljStep('When the door opens slowly', 'door.feature:3', () => door.openSlowly()) |
    And the output should contain "✔ Opening, then closing"
    And the exit code should be zero

  Scenario: A synchronous helper runs as before
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Closing
          When the door closes
          Then the door log should be "closed"
      """
    When running gherclj with "-s gherclj.sample.async-javascript-steps -F javascript/node-test"
    Then the output should contain "✔ Closing"
    And the exit code should be zero

  Scenario: A promise that rejects after a delay fails the scenario at that step
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Jammed
          When the door jams after a delay
          Then the door log should be "never checked"
      """
    When running gherclj with "-s gherclj.sample.async-javascript-steps -F javascript/node-test"
    Then the output should contain lines:
      | ✖ Jammed                         |
      | When the door jams after a delay |
      | at door.feature:3                |
      | the door jammed                  |
    And the output should not contain "expected the log to be"
    And the exit code should be non-zero

  Scenario: Background steps and Scenario Outline steps are awaited too
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Background:
          Given the door opens slowly

        Scenario Outline: Closing after opening
          When the door closes
          Then the door log should be "<log>"

          Examples:
            | log           |
            | opened,closed |
      """
    When running gherclj with "-s gherclj.sample.async-javascript-steps -F javascript/node-test"
    Then "target/gherclj/generated/door_test.js" should exist and:
      | check    | value                                                                                       |
      | contains | await ghercljStep('Given the door opens slowly', 'door.feature:3', () => door.openSlowly()) |
    And the output should contain "✔ Closing after opening"
    And the exit code should be zero

  Scenario: A step that never settles fails by the runner's timeout, naming the scenario
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Stuck
          When the door never settles
      """
    When running gherclj with "-s gherclj.sample.async-javascript-steps -F javascript/node-test -- --test-timeout=500"
    Then the output should contain lines:
      | ✖ Stuck                    |
      | test timed out after 500ms |
    And the exit code should be non-zero

  # --- Running TypeScript specs ---

  Scenario: A TypeScript step that returns a promise finishes before the next step starts
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Opening, then closing
          When the door opens slowly
          And the door closes
          Then the door log should be "opened,closed"
      """
    When running gherclj with "-s gherclj.sample.async-typescript-steps -F typescript/node-test"
    Then "target/gherclj/generated/door_test.ts" should exist and:
      | check    | value                                                                                      |
      | contains | test('Opening, then closing', async () => {                                                |
      | contains | await ghercljStep('When the door opens slowly', 'door.feature:3', () => door.openSlowly()) |
    And the output should contain "✔ Opening, then closing"
    And the exit code should be zero

  Scenario: A synchronous TypeScript helper typed void runs as before
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Closing
          When the door closes
          Then the door log should be "closed"
      """
    When running gherclj with "-s gherclj.sample.async-typescript-steps -F typescript/node-test"
    Then the output should contain "✔ Closing"
    And the exit code should be zero

  Scenario: A TypeScript promise that rejects after a delay fails the scenario at that step
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Jammed
          When the door jams after a delay
          Then the door log should be "never checked"
      """
    When running gherclj with "-s gherclj.sample.async-typescript-steps -F typescript/node-test"
    Then the output should contain lines:
      | ✖ Jammed                         |
      | When the door jams after a delay |
      | at door.feature:3                |
      | the door jammed                  |
    And the output should not contain "expected the log to be"
    And the exit code should be non-zero

  Scenario: TypeScript Background steps and Scenario Outline steps are awaited too
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Background:
          Given the door opens slowly

        Scenario Outline: Closing after opening
          When the door closes
          Then the door log should be "<log>"

          Examples:
            | log           |
            | opened,closed |
      """
    When running gherclj with "-s gherclj.sample.async-typescript-steps -F typescript/node-test"
    Then "target/gherclj/generated/door_test.ts" should exist and:
      | check    | value                                                                                       |
      | contains | await ghercljStep('Given the door opens slowly', 'door.feature:3', () => door.openSlowly()) |
    And the output should contain "✔ Closing after opening"
    And the exit code should be zero

  Scenario: A TypeScript step that never settles fails by the runner's timeout, naming the scenario
    Given the feature "door.feature" contains:
      """
      Feature: Door
        Scenario: Stuck
          When the door never settles
      """
    When running gherclj with "-s gherclj.sample.async-typescript-steps -F typescript/node-test -- --test-timeout=500"
    Then the output should contain lines:
      | ✖ Stuck                    |
      | test timed out after 500ms |
    And the exit code should be non-zero
