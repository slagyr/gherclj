(ns gherclj.sample.table-steps
  "Fixture for features/table_vocabulary.feature: table steps that declare
   their columns, a shared group of columns, an int column with one-of, a
   long description and value list, and one step that declares nothing.
   Each helper prints the headers it receives."
  (:require [clojure.string :as str]
            [gherclj.core :refer [defgiven defwhen column helper!]]))

(helper! gherclj.sample.table-steps)

(defn- print-headers [label {:keys [headers]}]
  (println (str label " got: " (str/join ", " headers))))

(defn acts [_who table] (print-headers "acts" table))
(defn heroes [table] (print-headers "heroes" table))
(defn monsters [table] (print-headers "monsters" table))
(defn log [table] (print-headers "log" table))
(defn clock [table] (print-headers "clock" table))
(defn weather [table] (print-headers "weather" table))

(def creature-columns
  [(column "name" "who it is" :required)
   (column "hp" "hit points" :int)])

(defwhen "{who} acts:" table-steps/acts
  "What a hero does on their turn, one row per thing done."
  (column "does" "what is done" :required :one-of ["moves" "attacks" "dodges"])
  (column "to" "a target or a square")
  (column "roll" "the die to load" :int))

(defgiven "the heroes:" table-steps/heroes
  "Who is in the party."
  creature-columns)

(defgiven "the monsters:" table-steps/monsters
  "What the party fights."
  creature-columns
  (column "kind" "what sort of monster"))

(defgiven "the log:" table-steps/log)

(defgiven "the clock:" table-steps/clock
  "How long is left."
  (column "turns" "turns left, or none" :int :one-of ["none"]))

(defgiven "the weather:" table-steps/weather
  "What the sky is doing."
  (column "sky" "what the sky looks like from the door, which the narrator mentions when a scene opens outdoors"
          :one-of ["clear" "cloudy" "overcast" "drizzle" "rain" "downpour" "storm" "fog" "mist" "snow" "sleet" "hail" "wind"]))
