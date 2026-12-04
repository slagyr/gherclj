(ns gherclj.sample.table-render-steps
  "Fixture for features/generation/table_rendering.feature: one table step,
   \"the party:\", routed to the helper party. The step names no receiver and
   declares no imports or setup, so every framework renders the bare call
   with the table as its only argument."
  (:require [gherclj.core :refer [defgiven]]))

(defn party [_table])

(defgiven "the party:" table-render-steps/party)
