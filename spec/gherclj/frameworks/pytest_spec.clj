(ns gherclj.frameworks.python.pytest-spec
  (:require [gherclj.framework :as fw]
            [gherclj.frameworks.python.pytest]
            [speclj.core :refer :all]))

(def config {:framework :python/pytest :output-dir "tmp/generated"})

(describe "pytest framework"

  (context "render-step"

    (it "escapes backslashes, single quotes and newlines in a string arg"
      (should= "say('C:\\\\door', 'Finn\\'s', 'one\\ntwo')"
               (fw/render-step {:framework :python/pytest}
                               {:name "say" :args ["C:\\door" "Finn's" "one\ntwo"]}))))

  (context "render-step with a row table"

    (it "passes the words and values as a dict, escaping quotes and backslashes, no line keys"
      (should= "door({'heroes': 'Finn, Sola', 'says': 'say \"hi\" at C:\\\\door', 'it': 'Finn\\'s'})"
               (fw/render-step {:framework :python/pytest}
                               {:name "door" :args []
                                :table {:headers ["heroes" "Finn, Sola"] :rows [["says" "say \"hi\" at C:\\door"] ["it" "Finn's"]]
                                        :header-line 4 :row-lines [5 6]}
                                :row-table [["heroes" "Finn, Sola"] ["says" "say \"hi\" at C:\\door"] ["it" "Finn's"]]}))))

  (context "render-step with a table"

    (it "passes the table as a headers-and-rows map, as before"
      (should= "acts('Finn', {'headers': ['does', 'to'], 'rows': [['attacks', 'Grik']]})"
               (fw/render-step {:framework :python/pytest}
                               {:name "acts" :args ["Finn"] :table {:headers ["does" "to"] :rows [["attacks" "Grik"]]}}))))

  (context "run-specs"

    (it "runs python -m pytest against the output directory, passthrough options first"
      (let [captured (atom nil)]
        (with-redefs [fw/run-process! (fn [cmd] (reset! captured cmd) 0)]
          (fw/run-specs (assoc config :framework-opts ["-q"])))
        (should= ["-m" "pytest" "-q" "tmp/generated"] (rest @captured))))

    (it "falls back to the next interpreter when one cannot be started"
      (let [tried (atom [])]
        (with-redefs [fw/run-process! (fn [cmd]
                                        (swap! tried conj (first cmd))
                                        (if (= "python3" (first cmd))
                                          0
                                          (throw (java.io.IOException. "not found"))))]
          (should= 0 (fw/run-specs config)))
        (should= "python3" (last @tried))
        (should= "python" (last (butlast @tried)))))

    (it "throws IOException when no interpreter can be started"
      (with-redefs [fw/run-process! (fn [_] (throw (java.io.IOException. "not found")))]
        (should-throw java.io.IOException "No Python interpreter found"
          (fw/run-specs config))))

    (it "returns 0 when pytest passes"
      (should= 0 (with-redefs [fw/run-process! (constantly 0)]
                   (fw/run-specs config))))

    (it "throws with the exit code when pytest fails"
      (let [e (try (with-redefs [fw/run-process! (constantly 1)]
                     (fw/run-specs config))
                   nil
                   (catch clojure.lang.ExceptionInfo e e))]
        (should= "pytest failed" (ex-message e))
        (should= 1 (:exit (ex-data e)))))))
