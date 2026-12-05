(ns gherclj.sample.table-render-steps
  "Fixture for features/generation/table_rendering.feature and
   row_rendering.feature: a column table step, \"the party:\", routed to the
   helper party, and a row table step, \"the door:\", routed to the helper
   door. The steps name no receiver and declare no imports or setup, so
   every framework renders the bare call with the table as its only argument."
  (:require [gherclj.core :refer [defgiven row]]))

(defn party [_table])

(defn door [_words])

(defgiven "the party:" table-render-steps/party)

(defgiven "the door:" table-render-steps/door
  "Who is at the door, and what they say."
  (row "heroes" "who is at the door")
  (row "says" "what they say"))
