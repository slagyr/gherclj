(ns gherclj.frameworks.clojure.speclj
  (:require [clojure.string :as str]
            [gherclj.core :as g]
            [gherclj.framework :as fw]
            [gherclj.generator :as gen]
            [gherclj.lifecycle :as lifecycle]
            [speclj.cli :as speclj]
            [speclj.components :as components]
            [speclj.core :as sc]))

(defmethod fw/generate-preamble :clojure/speclj
  [_config source used-nses]
  (let [ns-name (str (gen/source->ns-name source "-spec"))
        helper-imports (->> used-nses
                            (mapcat g/helper-imports-in-ns)
                            distinct)
        helper-reqs (->> helper-imports
                         sort
                         (map #(str "            [" % " :as " (gen/ns->alias %) "]")))]
    (str "(ns " ns-name "\n"
         "  (:require [speclj.core :refer :all]\n"
         "            [gherclj.core :as g]\n"
         "            [gherclj.lifecycle :as lifecycle]"
         (when (seq helper-reqs)
           (str "\n" (str/join "\n" helper-reqs)))
         "))")))

(defmethod fw/wrap-feature :clojure/speclj
  [_config feature-name scenario-blocks]
  (str "(describe \"" feature-name "\"\n\n"
       "  (around [it]\n"
       "    (binding [g/*state* (atom {})]\n"
       "      (lifecycle/run-before-feature-hooks!)\n"
       "      (try\n"
       "        (it)\n"
       "        (finally\n"
       "          (lifecycle/run-after-feature-hooks!)))))\n\n"
       "  (around [it]\n"
       "    (binding [g/*state* (atom @g/*state*)]\n"
       "      (lifecycle/run-before-scenario-hooks!)\n"
       "      (try\n"
       "        (it)\n"
       "        (finally\n"
       "          (lifecycle/run-after-scenario-hooks!)))))\n\n"
       scenario-blocks ")\n"))

(defmethod fw/wrap-scenario :clojure/speclj
  [_config scenario background]
  (let [title      (:scenario scenario)
        bg-calls   (:rendered-steps background)
        step-calls (:rendered-steps scenario)
        body       (->> (concat bg-calls step-calls)
                        (map #(str "    " %))
                        (str/join "\n"))]
    (str "  (it \"" title "\"\n"
         body ")")))

(defmethod fw/wrap-pending :clojure/speclj
  [_config scenario background]
  (let [title (:scenario scenario)
        step-comments (->> (concat (when background
                                     (map (fn [s] (str ";; " (name (:type s)) " " (:text s)))
                                          (:steps background)))
                                   (map (fn [s] (str ";; " (name (:type s)) " " (:text s)))
                                        (:steps scenario)))
                           (map #(str "    " %))
                           (str/join "\n"))]
    (str "  (it \"" title "\"\n"
         step-comments "\n"
         "    (pending \"not yet implemented\"))")))

(defn run-args
  [{:keys [output-dir framework-opts]
    :or {output-dir "target/gherclj/generated"}}]
  (into ["-c" output-dir "-s" "src"] (or framework-opts [])))

(defmethod fw/run-specs :clojure/speclj
  [config]
  (binding [g/*framework* :clojure/speclj]
    (let [args (run-args config)]
      (lifecycle/run-before-all-hooks!)
      (try
        (apply speclj/run args)
        (finally
          (lifecycle/run-after-all-hooks!))))))

(defn- count-assertion! []
  (components/inc-assertions!))

(defmethod g/should= :clojure/speclj [expected actual] (sc/should= expected actual))

(defmethod g/assert-truthy :clojure/speclj [form value]
  (count-assertion!)
  (when-not value
    (throw (AssertionError. (str "Expected truthy: " (pr-str form)
                                 "\n     got: " (pr-str value))))))

(defmethod g/assert-falsy :clojure/speclj [form value]
  (count-assertion!)
  (when value
    (throw (AssertionError. (str "Expected falsy: " (pr-str form)
                                 "\n     got: " (pr-str value))))))

(defmethod g/should-be-nil :clojure/speclj [value] (sc/should-be-nil value))
(defmethod g/should-not-be-nil :clojure/speclj [value] (sc/should-not-be-nil value))

(defmethod g/should-include :clojure/speclj [expected actual]
  (count-assertion!)
  ((get-method g/should-include :default) expected actual))

(defmethod g/should-not-include :clojure/speclj [expected actual]
  (count-assertion!)
  ((get-method g/should-not-include :default) expected actual))
