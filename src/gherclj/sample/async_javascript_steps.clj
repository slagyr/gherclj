(ns gherclj.sample.async-javascript-steps
  "Fixture for the JavaScript run scenarios in features/async_steps.feature.
   Routes five door steps to lib/door.js, a module each scenario writes into
   the pipeline steps' sandbox directory. The import is registered with the
   module's absolute path there, so the generated spec finds it wherever the
   JVM was started."
  (:require [gherclj.core :as g :refer [defgiven defwhen defthen]]))

(def sandbox-dir
  (str (System/getProperty "java.io.tmpdir") "/gherclj-pipeline-test"))

(when-not (some #{(str sandbox-dir "/lib/door.js")} (g/helper-imports-in-ns 'gherclj.sample.async-javascript-steps))
  (g/register-helper-import! 'gherclj.sample.async-javascript-steps (str sandbox-dir "/lib/door.js")))

(defgiven "the door opens slowly" door.open-slowly)
(defwhen  "the door closes" door.close)
(defthen  "the door log should be {log:string}" door.log-should-be)
(defwhen  "the door jams after a delay" door.jam-later)
(defwhen  "the door never settles" door.never-settle)
