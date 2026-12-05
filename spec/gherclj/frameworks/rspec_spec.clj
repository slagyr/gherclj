(ns gherclj.frameworks.ruby.rspec-spec
  (:require [clojure.string :as str]
            [gherclj.framework :as fw]
            [gherclj.frameworks.ruby.rspec :as rspec]
            [speclj.core :refer :all]))

(rspec/file-setup! "require File.expand_path('lib/space_airlock', Dir.pwd)")
(rspec/describe-setup! "subject { SpaceAirlock.new }")

(describe "RSpec framework"

  (context "generate-preamble"

    (it "generates Ruby preamble from step namespace registrations"
      (let [result (fw/generate-preamble {:framework :ruby/rspec}
                                         "features/auth.feature"
                                         ['gherclj.frameworks.ruby.rspec-spec])]
        (should (str/includes? result "generated from features/auth.feature"))
        (should (str/includes? result "require File.expand_path('lib/space_airlock', Dir.pwd)"))
        (should (str/includes? result "RSpec.describe 'Auth' do"))
        (should (str/includes? result "subject { SpaceAirlock.new }"))))

    (it "omits setup block when step namespace has none"
      (let [result (fw/generate-preamble {:framework :ruby/rspec}
                                         "features/auth.feature"
                                         [])]
        (should (str/includes? result "require 'rspec'"))
        (should (str/includes? result "RSpec.describe 'Auth' do"))
        (should-not (str/includes? result "subject")))))

  (context "render-step with a row table"

    (it "passes the words and values as a hash, escaping quotes and backslashes, no line keys"
      (should= "door({'heroes' => 'Finn, Sola', 'says' => 'say \"hi\" at C:\\\\door', 'it' => 'Finn\\'s'})"
               (fw/render-step {:framework :ruby/rspec}
                               {:name "door" :args []
                                :table {:headers ["heroes" "Finn, Sola"] :rows [["says" "say \"hi\" at C:\\door"] ["it" "Finn's"]]
                                        :header-line 4 :row-lines [5 6]}
                                :row-table [["heroes" "Finn, Sola"] ["says" "say \"hi\" at C:\\door"] ["it" "Finn's"]]}))))

  (context "render-step with a table"

    (it "passes the table as a headers-and-rows map, as before"
      (should= "acts('Finn', {'headers' => ['does', 'to'], 'rows' => [['attacks', 'Grik']]})"
               (fw/render-step {:framework :ruby/rspec}
                               {:name "acts" :args ["Finn"] :table {:headers ["does" "to"] :rows [["attacks" "Grik"]]}}))))

  (context "render-step"

    (it "renders a step as a bare snake_case method call"
      (let [step {:name "create-adventurer" :args ["alice"] :ns 'myapp.steps}]
        (should= "create_adventurer('alice')" (fw/render-step {:framework :ruby/rspec} step))))

    (it "renders a no-arg step without parentheses"
      (let [step {:name "enter-the-realm" :args [] :ns 'myapp.steps}]
        (should= "enter_the_realm" (fw/render-step {:framework :ruby/rspec} step))))

    (it "renders integer args as Ruby literals"
      (let [step {:name "verify-outcome" :args [200] :ns 'myapp.steps}]
        (should= "verify_outcome(200)" (fw/render-step {:framework :ruby/rspec} step)))))

  (context "wrap-scenario"

    (it "wraps pre-rendered Ruby lines in an it block"
      (let [scenario {:scenario "User can log in"
                      :rendered-steps ["seed_user('alice')"
                                       "log_in"]}
            result (fw/wrap-scenario {:framework :ruby/rspec} scenario nil)]
        (should (str/includes? result "it 'User can log in' do"))
        (should (str/includes? result "seed_user('alice')"))
        (should (str/includes? result "log_in"))))

    (it "includes background steps before scenario steps"
      (let [background {:rendered-steps ["clean_db"]}
            scenario   {:scenario "User can log in"
                        :rendered-steps ["log_in"]}
            result (fw/wrap-scenario {:framework :ruby/rspec} scenario background)]
        (should (str/includes? result "clean_db"))
        (should (str/includes? result "log_in")))))

  (context "run-specs"

    (it "executes bundle exec rspec with tty against the output directory"
      (let [captured (atom nil)]
        (with-redefs [fw/run-process! (fn [args]
                                              (reset! captured args)
                                              0)]
          (fw/run-specs {:framework :ruby/rspec :output-dir "tmp/generated"}))
        (should= ["bundle" "exec" "rspec" "--tty" "tmp/generated"] @captured)))

    (it "returns 0 when rspec passes"
      (should= 0 (with-redefs [fw/run-process! (constantly 0)]
                   (fw/run-specs {:framework :ruby/rspec :output-dir "tmp/generated"}))))

    (it "throws with the exit code when rspec fails"
      (let [e (try (with-redefs [fw/run-process! (constantly 1)]
                     (fw/run-specs {:framework :ruby/rspec :output-dir "tmp/generated"}))
                   nil
                   (catch clojure.lang.ExceptionInfo e e))]
        (should= "rspec failed" (ex-message e))
        (should= 1 (:exit (ex-data e)))))))
