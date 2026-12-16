(ns config.completion-test
  (:require [clojure.string :as s]
            [clojure.test :refer [deftest is testing]]
            [config.cli-spec :as spec]
            [config.completion :as completion]))

(deftest extract-flag-names-test
  (let [flags (completion/extract-flag-names spec/port-spec)]
    (is (some #{"--kill"} flags))
    (is (some #{"-k"} flags))
    (is (some #{"--help"} flags))))

(deftest generate-completions-test
  (let [data {:cmd-info         spec/cmd-info
              :cli-args         spec/cli-args
              :external-plugins ["myext"]}]
    (testing "bash completion"
      (let [out (completion/generate-bash-completion data)]
        (is (s/includes? out "complete -F _tcl_completions tcl"))
        (is (s/includes? out "upgrade"))
        (is (s/includes? out "myext"))
        (is (s/includes? out "--kill"))))

    (testing "zsh completion"
      (let [out (completion/generate-zsh-completion data)]
        (is (s/includes? out "#compdef tcl"))
        (is (s/includes? out "compdef _tcl tcl"))
        (is (s/includes? out "myext:external plugin"))))

    (testing "powershell completion"
      (let [out (completion/generate-powershell-completion data)]
        (is (s/includes? out "Register-ArgumentCompleter -Native -CommandName tcl"))
        (is (s/includes? out "'upgrade'"))
        (is (s/includes? out "'myext'"))))

    (testing "run-completion prints script"
      (let [out (with-out-str (completion/run-completion {:args ["zsh"]} data))]
        (is (s/includes? out "#compdef tcl"))))))
