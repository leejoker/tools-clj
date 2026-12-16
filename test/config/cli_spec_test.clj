(ns config.cli-spec-test
  (:require [babashka.fs :as fs]
            [clojure.string :as s]
            [clojure.test :refer [deftest is testing]]
            [cmd.core :as core]
            [config.cli-spec :as spec]
            [config.config-cmd :as cfg-cmd]
            [util.os :as os]))

(deftest pkg-spec-clean-alias-test
  (is (= :c (get-in spec/pkg-spec [:clean :alias])))
  (is (nil? (get-in spec/pkg-spec [:clean :alisas]))))

(deftest dispatch-cli-test
  (testing "version and help flags return 0"
    (let [v-out (with-out-str (is (= 0 (core/dispatch-cli ["--version"]))))]
      (is (s/includes? v-out "tcl 0.0.2")))
    (let [v-short (with-out-str (is (= 0 (core/dispatch-cli ["-v"]))))]
      (is (s/includes? v-short "tcl 0.0.2")))
    (let [h-out (with-out-str (is (= 0 (core/dispatch-cli ["--help"]))))]
      (is (s/includes? h-out "Global options:")))
    (let [pkg-h (with-out-str (is (= 0 (core/dispatch-cli ["pkg" "--help"]))))]
      (is (s/includes? pkg-h "--clean"))))

  (testing "unknown command returns 1"
    (let [err-w (java.io.StringWriter.)]
      (binding [*err* err-w]
        (with-out-str
          (is (= 1 (core/dispatch-cli ["nonexistent-cmd"])))))
      (is (s/includes? (str err-w) "Unknown command:")))))

(deftest config-subcommands-test
  (let [tmp-dir (fs/create-temp-dir {:prefix "tcl-cfg-test"})]
    (try
      (with-redefs [os/env-path (constantly tmp-dir)]
        (let [path-out (s/trim (with-out-str (is (= 0 (core/dispatch-cli ["config" "path"])))))]
          (is (s/ends-with? path-out ".tclrc")))
        (with-out-str (is (= 0 (core/dispatch-cli ["config" "init"]))))
        (is (= "70" (s/trim (with-out-str (is (= 0 (core/dispatch-cli ["config" "get" "filenameMaxWidth"])))))))
        (with-out-str (is (= 0 (core/dispatch-cli ["config" "set" "debug" "true"]))))
        (is (= "true" (s/trim (with-out-str (is (= 0 (core/dispatch-cli ["config" "get" "debug"])))))))
        (with-out-str (is (= 0 (core/dispatch-cli ["config" "set" "gitProxy" "https://ghproxy.test/"]))))
        (is (= "https://ghproxy.test/" (os/load-config :gitProxy "")))
        (is (= 70 (cfg-cmd/parse-config-value "70")))
        (is (true? (cfg-cmd/parse-config-value "true")))
        (is (false? (cfg-cmd/parse-config-value "false"))))
      (finally
        (fs/delete-tree tmp-dir)))))

(deftest p3-subcommands-cli-test
  (testing "completion and plugin subcommands"
    (let [bash-out (with-out-str (is (= 0 (core/dispatch-cli ["completion" "bash"]))))]
      (is (s/includes? bash-out "_tcl_completions")))
    (let [tmp-dir (fs/create-temp-dir {:prefix "tcl-p3-cli"})]
      (try
        (with-redefs [os/env-path (constantly tmp-dir)]
          (let [path-out (s/trim (with-out-str (is (= 0 (core/dispatch-cli ["plugin" "path"])))))]
            (is (s/ends-with? path-out "plugins"))))
        (finally
          (fs/delete-tree tmp-dir)))))

  (testing "help output for clip, port, and upgrade"
    (doseq [cmd ["clip" "port" "upgrade"]]
      (let [out (with-out-str (is (= 0 (core/dispatch-cli [cmd "--help"]))))]
        (is (s/includes? out (str "Usage: tcl " cmd)))))))
