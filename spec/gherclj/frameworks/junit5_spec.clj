(ns gherclj.frameworks.java.junit5-spec
  (:require [gherclj.framework :as fw]
            [gherclj.frameworks.java.junit5]
            [speclj.core :refer :all]))

(def config {:framework :java/junit5})

(describe "JUnit 5 framework"

  (context "run-specs"

    (it "runs mvn test with the passthrough options"
      (let [captured (atom nil)]
        (with-redefs [fw/run-process! (fn [cmd] (reset! captured cmd) 0)]
          (fw/run-specs (assoc config :framework-opts ["-q"])))
        (should= ["mvn" "test" "-q"] @captured)))

    (it "returns 0 when mvn test passes"
      (should= 0 (with-redefs [fw/run-process! (constantly 0)]
                   (fw/run-specs config))))

    (it "throws with the exit code when mvn test fails"
      (let [e (try (with-redefs [fw/run-process! (constantly 1)]
                     (fw/run-specs config))
                   nil
                   (catch clojure.lang.ExceptionInfo e e))]
        (should= "mvn test failed" (ex-message e))
        (should= 1 (:exit (ex-data e)))))))
