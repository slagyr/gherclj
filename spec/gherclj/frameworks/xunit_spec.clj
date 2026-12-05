(ns gherclj.frameworks.csharp.xunit-spec
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [gherclj.sample.csharp-app-steps]
            [gherclj.framework :as fw]
            [gherclj.frameworks.csharp.xunit :as xunit]
            [gherclj.frameworks.table-compile :as tc]
            [speclj.core :refer :all]))

(xunit/project-reference! "lib/SampleApp.csproj")
(xunit/scenario-setup! "var subject = new SampleAppSteps();")

(defn- with-output-files
  "Write files (relative path -> content) under a fresh generated dir, call
   (f output-dir), then delete the whole tmp dir."
  [dir-name files f]
  (let [tmp-dir (io/file (System/getProperty "java.io.tmpdir") dir-name)
        output-dir (io/file tmp-dir "generated")]
    (doseq [[path content] files]
      (io/make-parents (io/file output-dir path))
      (spit (io/file output-dir path) content))
    (try
      (f output-dir)
      (finally
        (doseq [file (reverse (file-seq tmp-dir))]
          (.delete file))))))

(describe "xUnit framework"

  (context "generate-preamble"

    (it "generates C# preamble from step namespace registrations"
      (let [result (fw/generate-preamble {:framework :csharp/xunit}
                                         "features/auth.feature"
                                         ['gherclj.sample.csharp-app-steps])]
        (should (str/includes? result "generated from features/auth.feature"))
        (should (str/includes? result "using SampleApp;"))
        (should (str/includes? result "using Xunit;"))
        (should (str/includes? result "namespace Generated"))))

    (it "omits custom using lines when step namespace has none"
      (let [result (fw/generate-preamble {:framework :csharp/xunit}
                                         "features/auth.feature"
                                         [])]
        (should (str/includes? result "using Xunit;"))
        (should-not (str/includes? result "using SampleApp;")))))

  (context "render-step"

    (it "renders a camelCase helper ref as a PascalCase method call"
      (let [step {:name "subject.createAdventurer" :args ["alice"] :ns 'myapp.steps}]
        (should= "subject.CreateAdventurer(\"alice\");" (fw/render-step {:framework :csharp/xunit} step))))

    (it "renders a no-arg step with parentheses"
      (let [step {:name "subject.enterTheRealm" :args [] :ns 'myapp.steps}]
        (should= "subject.EnterTheRealm();" (fw/render-step {:framework :csharp/xunit} step))))

    (it "renders integer args as C# literals"
      (let [step {:name "subject.verifyOutcome" :args [200] :ns 'myapp.steps}]
        (should= "subject.VerifyOutcome(200);" (fw/render-step {:framework :csharp/xunit} step))))

    (it "escapes quotes and backslashes in string args"
      (let [step {:name "say" :args ["say \"hi\" from C:\\dungeon"] :ns 'myapp.steps}]
        (should= "Say(\"say \\\"hi\\\" from C:\\\\dungeon\");" (fw/render-step {:framework :csharp/xunit} step)))))

  (context "render-step with a table"

    (it "passes the table as a string[][] with the header as row 0"
      (let [table {:headers ["name" "says"] :rows [["Finn" "say \"hi\""]] :header-line 4 :row-lines [5]}]
        (should= "Party(new[] { new[] { \"name\", \"says\" }, new[] { \"Finn\", \"say \\\"hi\\\"\" } });"
                 (fw/render-step {:framework :csharp/xunit} {:name "party" :args [] :table table}))))

    (it "puts the table after the step's other args"
      (should= "Acts(\"Finn\", new[] { new[] { \"does\" }, new[] { \"attacks\" } });"
               (fw/render-step {:framework :csharp/xunit} {:name "acts" :args ["Finn"] :table {:headers ["does"] :rows [["attacks"]]}})))

    (it "escapes backslashes in cells"
      (should= "Party(new[] { new[] { \"path\" }, new[] { \"C:\\\\dungeon\" } });"
               (fw/render-step {:framework :csharp/xunit} {:name "party" :args [] :table {:headers ["path"] :rows [["C:\\dungeon"]]}}))))

  (context "wrap-scenario"

    (it "wraps pre-rendered lines in a Fact method"
      (let [scenario {:scenario "User can log in"
                      :rendered-steps ["SeedUser(\"alice\");"
                                       "LogIn();"]}
            result (fw/wrap-scenario {:framework :csharp/xunit} scenario nil)]
        (should (str/includes? result "[Fact]"))
        (should (str/includes? result "public void UserCanLogIn()"))
        (should (str/includes? result "SeedUser(\"alice\");"))
        (should (str/includes? result "LogIn();"))))

    (it "includes scenario setup and background steps before scenario steps"
      (let [background {:rendered-steps ["CleanDb();"]}
            scenario {:scenario "User can log in"
                      :rendered-steps ["LogIn();"]}
            result (fw/wrap-scenario {:framework :csharp/xunit
                                      :_used-nses ['gherclj.frameworks.csharp.xunit-spec]}
                                     scenario background)]
        (should (str/includes? result "var subject = new SampleAppSteps();"))
        (should (str/includes? result "CleanDb();"))
        (should (str/includes? result "LogIn();")))))

  (context "render-step with a row table"

    (it "passes the words and values as a Dictionary<string, string>, escaping quotes and backslashes"
      (should= "Door(new Dictionary<string, string> { [\"heroes\"] = \"Finn, Sola\", [\"says\"] = \"say \\\"hi\\\" at C:\\\\door\" });"
               (fw/render-step {:framework :csharp/xunit}
                               {:name "door" :args []
                  :table {:headers ["heroes" "Finn, Sola"] :rows [["says" "say \"hi\" at C:\\door"]] :header-line 4 :row-lines [5]}
                  :row-table [["heroes" "Finn, Sola"] ["says" "say \"hi\" at C:\\door"]]}))))

  (context "generate-preamble for a row table"

    (it "uses System.Collections.Generic when the feature hands a helper a row table"
      (should (str/includes? (fw/generate-preamble {:framework :csharp/xunit :_row-tables? true} "door.feature" #{})
                             "using System.Collections.Generic;")))

    (it "leaves System.Collections.Generic out otherwise"
      (should-not (str/includes? (fw/generate-preamble {:framework :csharp/xunit} "party.feature" #{})
                                 "System.Collections.Generic"))))

  (context "compiling a generated table step"
    (tags :slow)

    (it "builds with dotnet against a helper taking string[][] table"
      (tc/when-toolchain "dotnet"
        (let [sdk-major (first (str/split (str/trim (:out (clojure.java.shell/sh "dotnet" "--version"))) #"\."))]
          (tc/should-succeed
            (tc/run-in {"Party.csproj"
                        (str "<Project Sdk=\"Microsoft.NET.Sdk\">\n"
                             "  <PropertyGroup><TargetFramework>net" sdk-major ".0</TargetFramework></PropertyGroup>\n"
                             "</Project>\n")
                        "party_test.cs"
                        (tc/generate :csharp/xunit :imports ["static Generated.TableHelpers"])
                        "TableHelpers.cs"
                        "namespace Generated\n{\n    public static class TableHelpers\n    {\n        public static void Party(string[][] table) {}\n    }\n}\n"
                        ;; A stand-in for xUnit's [Fact], so no package restore is needed.
                        "Xunit.cs"
                        "namespace Xunit\n{\n    public class FactAttribute : System.Attribute { public string Skip { get; set; } }\n}\n"}
                       ["dotnet" "build" "--nologo"])))))

    (it "builds a row table step with dotnet against a helper taking Dictionary<string, string> words"
      (tc/when-toolchain "dotnet"
        (let [sdk-major (first (str/split (str/trim (:out (clojure.java.shell/sh "dotnet" "--version"))) #"\."))]
          (tc/should-succeed
            (tc/run-in {"Door.csproj"
                        (str "<Project Sdk=\"Microsoft.NET.Sdk\">\n"
                             "  <PropertyGroup><TargetFramework>net" sdk-major ".0</TargetFramework></PropertyGroup>\n"
                             "</Project>\n")
                        "door_test.cs"
                        (tc/generate :csharp/xunit :ir tc/door-ir :imports ["static Generated.TableHelpers"])
                        "TableHelpers.cs"
                        (str "using System.Collections.Generic;\n\n"
                             "namespace Generated\n{\n    public static class TableHelpers\n    {\n"
                             "        public static void Door(Dictionary<string, string> words) {}\n    }\n}\n")
                        "Xunit.cs"
                        "namespace Xunit\n{\n    public class FactAttribute : System.Attribute { public string Skip { get; set; } }\n}\n"}
                       ["dotnet" "build" "--nologo"]))))))

  (context "run-specs"

    (it "creates a generated xUnit project and runs dotnet test against it"
      (let [tmp-dir (str (System/getProperty "java.io.tmpdir") "/gherclj-csharp-framework-spec")
            output-dir (io/file tmp-dir "generated")
            test-file (io/file output-dir "a_test.cs")
            captured (atom nil)]
        (io/make-parents test-file)
        (spit test-file "public class A {}")
        (try
          (with-redefs [fw/run-process! (fn [args]
                                                (reset! captured args)
                                                0)]
            (fw/run-specs {:framework :csharp/xunit
                           :output-dir (str output-dir)
                           :_used-nses ['gherclj.frameworks.csharp.xunit-spec]}))
          (should= ["dotnet" "test" (str (io/file output-dir "gherclj.generated.csproj")) "--nologo"] @captured)
          (should (.exists (io/file output-dir "gherclj.generated.csproj")))
          (finally
            (.delete test-file)
            (.delete (io/file output-dir "gherclj.generated.csproj"))
            (.delete output-dir)
            (.delete (io/file tmp-dir))))))

    (it "returns 0 when dotnet test passes"
      (with-output-files "gherclj-csharp-framework-exit" {"a_test.cs" "public class A {}"}
        (fn [output-dir]
          (should= 0 (with-redefs [fw/run-process! (constantly 0)]
                       (fw/run-specs {:framework :csharp/xunit :output-dir (str output-dir) :_used-nses ['gherclj.frameworks.csharp.xunit-spec]}))))))

    (it "throws with the exit code when dotnet test fails"
      (with-output-files "gherclj-csharp-framework-exit" {"a_test.cs" "public class A {}"}
        (fn [output-dir]
          (let [e (try (with-redefs [fw/run-process! (constantly 1)]
                         (fw/run-specs {:framework :csharp/xunit :output-dir (str output-dir) :_used-nses ['gherclj.frameworks.csharp.xunit-spec]}))
                       nil
                       (catch clojure.lang.ExceptionInfo e e))]
            (should= "dotnet test failed" (ex-message e))
            (should= 1 (:exit (ex-data e)))))))))
