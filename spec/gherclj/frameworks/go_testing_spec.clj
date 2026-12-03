(ns gherclj.frameworks.go.testing-spec
  (:require [gherclj.framework :as fw]
            [gherclj.frameworks.go.testing]
            [speclj.core :refer :all]))

(def config {:framework :go/testing :output-dir "tmp/generated"})

(describe "Go testing framework"

  (context "run-specs"

    (it "runs go test against the output directory, passthrough options first"
      (let [captured (atom nil)]
        (with-redefs [fw/run-process! (fn [cmd] (reset! captured cmd) 0)]
          (fw/run-specs (assoc config :framework-opts ["-v"])))
        (should= ["go" "test" "-v" "./tmp/generated/..."] @captured)))

    (it "returns 0 when go test passes"
      (should= 0 (with-redefs [fw/run-process! (constantly 0)]
                   (fw/run-specs config))))

    (it "throws with the exit code when go test fails"
      (let [e (try (with-redefs [fw/run-process! (constantly 1)]
                     (fw/run-specs config))
                   nil
                   (catch clojure.lang.ExceptionInfo e e))]
        (should= "go test failed" (ex-message e))
        (should= 1 (:exit (ex-data e)))))))
