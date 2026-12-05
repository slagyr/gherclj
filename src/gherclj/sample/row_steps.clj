(ns gherclj.sample.row-steps
  "Fixture for features/row_tables_and_doc_strings.feature: a step that
   declares rows, a step that declares a doc-string, and one step that
   declares nothing. Each helper prints what it receives, map keys sorted."
  (:require [clojure.string :as str]
            [gherclj.core :refer [defgiven defwhen doc-string helper! row]]))

(helper! gherclj.sample.row-steps)

(defn game [words]
  (println (str "game got: " (str/join "; " (map (fn [[k v]] (str k "=" v)) (sort words))))))

(defn says [_who text]
  (println (str "says got: " text)))

(defn notes [text]
  (println (str "notes got: " text)))

(defgiven "a game at the door:" row-steps/game
  "The game the scenario plays."
  (row "heroes" "who is at the door" :required)
  (row "telling" "how it is told" :one-of ["full" "streamlined" "balanced"])
  (row "scenes" "how long it runs" :int))

(defwhen "{who} says:" row-steps/says
  "A hero speaks."
  (doc-string "the hero's words"))

(defgiven "the notes:" row-steps/notes)
