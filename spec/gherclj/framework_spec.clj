(ns gherclj.framework-spec
  (:require [gherclj.framework :as fw]
            [speclj.core :refer :all]))

(describe "framework"

  (context "run-process!"

    (it "runs the command to completion and returns its exit code"
      (should= 3 (fw/run-process! ["sh" "-c" "exit 3"])))

    (it "returns 0 when the command succeeds"
      (should= 0 (fw/run-process! ["sh" "-c" "true"])))

    (it "accepts any seq of arguments, not only a vector"
      (should= 0 (fw/run-process! (concat ["sh" "-c"] ["exit 0"]))))

    (it "throws IOException when the executable does not exist"
      (should-throw java.io.IOException
        (fw/run-process! ["gherclj-no-such-executable-2k5q"])))))
