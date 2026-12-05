(ns gherclj.sample.async-typescript-steps
  "Fixture for the TypeScript run scenarios in features/async_steps.feature.
   Routes five door steps to lib/door.ts, a module each scenario writes into
   the pipeline steps' sandbox directory. The import is registered with the
   module's absolute path there (without the extension, which tsx resolves),
   so the generated spec finds it wherever the JVM was started."
  (:require [gherclj.core :as g :refer [defgiven defwhen defthen]]))

(def sandbox-dir
  (str (System/getProperty "java.io.tmpdir") "/gherclj-pipeline-test"))

(when-not (some #{(str sandbox-dir "/lib/door")} (g/helper-imports-in-ns 'gherclj.sample.async-typescript-steps))
  (g/register-helper-import! 'gherclj.sample.async-typescript-steps (str sandbox-dir "/lib/door")))

(defgiven "the door opens slowly" door.open-slowly)
(defwhen  "the door closes" door.close)
(defthen  "the door log should be {log:string}" door.log-should-be)
(defwhen  "the door jams after a delay" door.jam-later)
(defwhen  "the door never settles" door.never-settle)
