(ns plugins.loader-test
  (:require [babashka.fs :as fs]
            [clojure.string :as s]
            [clojure.test :refer [deftest is testing]]
            [cmd.core :as core]
            [plugins.loader :as loader]
            [util.os :as os]))

(deftest parse-plugin-name-test
  (testing "Unix plugin names"
    (is (= {:name "hello" :type :executable} (loader/parse-plugin-name "tcl-hello" false)))
    (is (= {:name "fmt" :type :babashka} (loader/parse-plugin-name "tcl-fmt.bb" false)))
    (is (nil? (loader/parse-plugin-name "other-tool" false)))
    (is (nil? (loader/parse-plugin-name "tcl-" false)))
    (is (nil? (loader/parse-plugin-name ".tcl-hidden" false))))

  (testing "Windows plugin names"
    (is (= {:name "hello" :type :executable} (loader/parse-plugin-name "tcl-hello.exe" true)))
    (is (= {:name "hello" :type :executable} (loader/parse-plugin-name "TCL-hello.CMD" true)))
    (is (= {:name "task" :type :powershell} (loader/parse-plugin-name "tcl-task.ps1" true)))
    (is (= {:name "fmt" :type :babashka} (loader/parse-plugin-name "tcl-fmt.bb" true)))
    (is (nil? (loader/parse-plugin-name "tcl-readme.txt" true)))))

(deftest discover-plugins-and-cmd-test
  (let [tmp-dir     (fs/create-temp-dir {:prefix "tcl-plugin-test"})
        plugins-dir (fs/path tmp-dir "plugins")
        path-dir    (fs/path tmp-dir "path-bin")]
    (try
      (fs/create-dirs plugins-dir)
      (fs/create-dirs path-dir)
      (spit (str (fs/path plugins-dir "tcl-hello")) "#!/bin/sh\necho hi\n")
      (spit (str (fs/path plugins-dir "tcl-list")) "#!/bin/sh\necho shadow\n")
      (spit (str (fs/path plugins-dir "tcl-nonexec")) "#!/bin/sh\necho no\n")
      (spit (str (fs/path path-dir "tcl-hello")) "#!/bin/sh\necho from-path\n")
      (spit (str (fs/path path-dir "tcl-extra.bb")) "(println :ok)\n")
      (when-not (fs/windows?)
        (fs/set-posix-file-permissions (fs/path plugins-dir "tcl-hello") "rwxr-xr-x")
        (fs/set-posix-file-permissions (fs/path plugins-dir "tcl-list") "rwxr-xr-x")
        (fs/set-posix-file-permissions (fs/path path-dir "tcl-hello") "rwxr-xr-x"))

      (let [found (loader/discover-plugins
                   [{:dir plugins-dir :source :plugins-dir}
                    {:dir path-dir :source :path}]
                   {:builtin-cmds  #{"list" "plugin"}
                    :windows?      false
                    :which-fn      #(= % "bb")
                    :executable-fn #(fs/executable? %)})]
        (is (= ["extra" "hello"] (mapv :name found)))
        (is (= :babashka (:type (first found))))
        (is (= :plugins-dir (:source (second found))))
        (is (= ["bb" (str (fs/absolutize (fs/path path-dir "tcl-extra.bb"))) "arg1"]
               (loader/build-plugin-cmd (first found) ["arg1"]))))
      (finally
        (fs/delete-tree tmp-dir)))))

(deftest dispatch-external-plugin-test
  (when-not (fs/windows?)
    (let [tmp-dir     (fs/create-temp-dir {:prefix "tcl-plugin-exec"})
          plugins-dir (fs/path tmp-dir "plugins")
          script      (fs/path plugins-dir "tcl-greet")
          fail-script (fs/path plugins-dir "tcl-fail")]
      (try
        (fs/create-dirs plugins-dir)
        (spit (str script) "#!/bin/sh\nexit 0\n")
        (spit (str fail-script) "#!/bin/sh\nexit 7\n")
        (fs/set-posix-file-permissions script "rwxr-xr-x")
        (fs/set-posix-file-permissions fail-script "rwxr-xr-x")

        (with-redefs [os/env-path (constantly tmp-dir)]
          (is (= 0 (core/dispatch-cli ["greet" "world"])))
          (is (= 7 (core/dispatch-cli ["fail"])))
          (let [out (with-out-str (is (= 0 (core/dispatch-cli ["--help"]))))]
            (is (s/includes? out "External plugins:"))
            (is (s/includes? out "greet"))))
        (finally
          (fs/delete-tree tmp-dir))))))
